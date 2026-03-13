package com.soarclient.mixin.mixins.minecraft.client.gui;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.ResourceReload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.function.Consumer;

@Mixin(SplashOverlay.class)
public abstract class MixinSplashScreen {

    @Shadow @Final private MinecraftClient client;
    @Shadow @Final private ResourceReload reload;
    @Shadow @Final private Consumer<Optional<Throwable>> exceptionHandler;

    @Unique private static final Identifier CUSTOM_LOGO = Identifier.of("soar", "dynamic/loadingicon");
    @Unique private static final String CUSTOM_LOGO_RESOURCE_PATH = "/assets/soar/loadingicon.png";
    @Unique private static final float LOGO_SCREEN_RATIO = 0.24f;
    @Unique private static final int LOGO_MIN_SIZE = 112;
    @Unique private static final int LOGO_MAX_SIZE = 256;
    @Unique private static final int BACKGROUND_COLOR = 0xFF000000;
    @Unique private static final int PROGRESS_BAR_COLOR = 0xFFFFFFFF;
    @Unique private static final int PROGRESS_BAR_BG_COLOR = 0xFF4A4A4A;
    @Unique private static final int PROGRESS_BAR_HEIGHT = 10;
    @Unique private static final long MIN_VISIBLE_DURATION_MS = 500L;
    @Unique private static final long COMPLETE_HOLD_DURATION_MS = 250L;

    @Unique private long soar_firstRenderTime = -1L;
    @Unique private long soar_reloadCompleteTime = -1L;
    @Unique private boolean soar_reloadHandled;
    @Unique private float soar_displayProgress;
    @Unique private boolean soar_logoLoaded;
    @Unique private int soar_logoTextureWidth = 1024;
    @Unique private int soar_logoTextureHeight = 1024;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void soar_render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        ci.cancel();
        long now = Util.getMeasuringTimeMs();
        if (this.soar_firstRenderTime < 0L) {
            this.soar_firstRenderTime = now;
        }

        float progress = clamp(this.reload.getProgress());
        this.soar_displayProgress = Math.max(this.soar_displayProgress, progress);
        if (this.reload.isComplete()) {
            this.soar_displayProgress = 1.0F;
            if (!this.soar_reloadHandled) {
                this.soar_reloadHandled = true;
                this.soar_reloadCompleteTime = now;
                soar_finishReload(width, height);
            }
        }

        soar_restoreOverlayState();
        context.createNewRootLayer();
        context.fill(0, 0, width, height, BACKGROUND_COLOR);
        soar_renderLogo(context, width, height);
        soar_renderProgressBar(context, width, height, this.soar_displayProgress);
        soar_restoreOverlayState();

        if (this.soar_reloadHandled && soar_canCloseOverlay(now)) {
            this.client.setOverlay(null);
        }
    }

    @Unique
    private void soar_renderLogo(DrawContext context, int width, int height) {
        soar_ensureLogoTexture();

        int scaledSize = Math.max(LOGO_MIN_SIZE, Math.min((int) (Math.min(width, height) * LOGO_SCREEN_RATIO), LOGO_MAX_SIZE));
        int logoX = (width - scaledSize) / 2;
        int logoY = (height - scaledSize) / 2;
        if (this.soar_logoLoaded) {
            context.drawTexture(RenderPipelines.GUI_TEXTURED, CUSTOM_LOGO, logoX, logoY,
                0.0F, 0.0F, scaledSize, scaledSize, this.soar_logoTextureWidth, this.soar_logoTextureHeight);
            return;
        }

        int fallbackInset = Math.max(10, scaledSize / 6);
        context.fill(logoX, logoY, logoX + scaledSize, logoY + scaledSize, 0x22FFFFFF);
        context.fill(logoX + fallbackInset, logoY + fallbackInset, logoX + scaledSize - fallbackInset, logoY + scaledSize - fallbackInset, 0xFFFFFFFF);
    }

    @Unique
    private void soar_renderProgressBar(DrawContext context, int width, int height, float progress) {
        int barTop = Math.max(0, height - PROGRESS_BAR_HEIGHT);
        int progressWidth = Math.round(width * clamp(progress));

        context.fill(0, barTop, width, height, PROGRESS_BAR_BG_COLOR);
        if (progressWidth > 0) {
            context.fill(0, barTop, progressWidth, height, PROGRESS_BAR_COLOR);
        }
    }

    @Unique
    private void soar_ensureLogoTexture() {
        if (this.soar_logoLoaded) {
            return;
        }

        try (InputStream stream = MixinSplashScreen.class.getResourceAsStream(CUSTOM_LOGO_RESOURCE_PATH)) {
            if (stream == null) {
                return;
            }

            NativeImage image = NativeImage.read(stream);
            this.soar_logoTextureWidth = image.getWidth();
            this.soar_logoTextureHeight = image.getHeight();
            this.client.getTextureManager().registerTexture(CUSTOM_LOGO,
                new NativeImageBackedTexture(() -> "soar_loading_icon", image));
            this.soar_logoLoaded = true;
        } catch (IOException ignored) {
        }
    }

    @Unique
    private void soar_finishReload(int width, int height) {
        try {
            this.reload.throwException();
            this.exceptionHandler.accept(Optional.empty());
        } catch (Throwable throwable) {
            this.exceptionHandler.accept(Optional.of(throwable));
        }

        if (this.client.currentScreen != null) {
            this.client.currentScreen.init(this.client, width, height);
        }
    }

    @Unique
    private void soar_restoreOverlayState() {
        GlStateManager._disableScissorTest();
        GlStateManager._disableDepthTest();
        GlStateManager._colorMask(true, true, true, true);
    }

    @Unique
    private boolean soar_canCloseOverlay(long now) {
        long visibleFor = now - this.soar_firstRenderTime;
        long completeFor = this.soar_reloadCompleteTime < 0L ? 0L : now - this.soar_reloadCompleteTime;
        return visibleFor >= MIN_VISIBLE_DURATION_MS && completeFor >= COMPLETE_HOLD_DURATION_MS;
    }

    @Unique
    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
