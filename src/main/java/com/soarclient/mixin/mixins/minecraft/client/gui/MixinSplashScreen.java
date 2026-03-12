package com.soarclient.mixin.mixins.minecraft.client.gui;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.resource.ResourceReload;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import java.util.function.Consumer;

@Mixin(SplashOverlay.class)
public abstract class MixinSplashScreen {

    @Shadow @Final private MinecraftClient client;
    @Shadow @Final private ResourceReload reload;
    @Shadow @Final private Consumer<Optional<Throwable>> exceptionHandler;

    @Unique private static final Identifier CUSTOM_LOGO = Identifier.of("soar", "logo.png");
    @Unique private static final int LOGO_ACTUAL_SIZE = 1080;
    @Unique private static final float LOGO_SCALE = 0.15f;
    @Unique private static final int BACKGROUND_COLOR = 0xFF000000;
    @Unique private static final int PROGRESS_BAR_COLOR = 0xFFFFFFFF;
    @Unique private static final int PROGRESS_BAR_BG_COLOR = 0xFF303030;
    @Unique private static final int PROGRESS_BAR_HEIGHT = 2;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void soar_render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        if (this.reload.isComplete()) {
            soar_finishReload();
            ci.cancel();
            return;
        }

        ci.cancel();
        soar_restoreOverlayState();
        context.fill(0, 0, width, height, BACKGROUND_COLOR);
        soar_renderLogo(context, width, height);
        soar_renderProgressBar(context, width, height, clamp(this.reload.getProgress()));
        soar_restoreOverlayState();
    }

    @Unique
    private void soar_renderLogo(DrawContext context, int width, int height) {
        int maxLogoSize = Math.max(64, Math.min(width, height) - 48);
        int scaledSize = Math.min((int) (LOGO_ACTUAL_SIZE * LOGO_SCALE), maxLogoSize);
        int logoX = (width - scaledSize) / 2;
        int logoY = Math.max(16, (height - scaledSize) / 2 - 12);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, CUSTOM_LOGO, logoX, logoY,
            0.0F, 0.0F, scaledSize, scaledSize, LOGO_ACTUAL_SIZE, LOGO_ACTUAL_SIZE);
    }

    @Unique
    private void soar_renderProgressBar(DrawContext context, int width, int height, float progress) {
        int barWidth = Math.max(80, Math.min(width - 32, width / 3));
        int barLeft = (width - barWidth) / 2;
        int barTop = Math.max(12, height - 26);
        int barBottom = barTop + PROGRESS_BAR_HEIGHT;
        int progressWidth = Math.round(barWidth * clamp(progress));

        context.fill(barLeft, barTop, barLeft + barWidth, barBottom, PROGRESS_BAR_BG_COLOR);
        if (progressWidth > 0) {
            context.fill(barLeft, barTop, barLeft + progressWidth, barBottom, PROGRESS_BAR_COLOR);
        }
    }

    @Unique
    private void soar_finishReload() {
        try {
            this.reload.throwException();
            this.exceptionHandler.accept(Optional.empty());
        } catch (Throwable throwable) {
            this.exceptionHandler.accept(Optional.of(throwable));
        } finally {
            this.client.setOverlay(null);
        }
    }

    @Unique
    private void soar_restoreOverlayState() {
        GlStateManager._disableScissorTest();
        GlStateManager._disableDepthTest();
        GlStateManager._colorMask(true, true, true, true);
    }

    @Unique
    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}