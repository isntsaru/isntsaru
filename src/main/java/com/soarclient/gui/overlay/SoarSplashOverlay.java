package com.soarclient.gui.overlay;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Overlay;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.ResourceReload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.function.Consumer;

public class SoarSplashOverlay extends Overlay {

    private static final Identifier CUSTOM_LOGO = Identifier.of("soar", "dynamic/loadingicon");
    private static final String CUSTOM_LOGO_RESOURCE_PATH = "/assets/soar/loadingicon.png";
    private static final float LOGO_SCREEN_RATIO = 0.24f;
    private static final int LOGO_MIN_SIZE = 112;
    private static final int LOGO_MAX_SIZE = 256;
    private static final int BACKGROUND_COLOR = 0xFF000000;
    private static final int PROGRESS_BAR_COLOR = 0xFFFFFFFF;
    private static final int PROGRESS_BAR_BG_COLOR = 0xFF4A4A4A;
    private static final int PROGRESS_BAR_HEIGHT = 10;
    private static final long MIN_VISIBLE_DURATION_MS = 500L;
    private static final long COMPLETE_HOLD_DURATION_MS = 250L;

    private final MinecraftClient client;
    private final ResourceReload reload;
    private final Consumer<Optional<Throwable>> exceptionHandler;

    private long firstRenderTime = -1L;
    private long reloadCompleteTime = -1L;
    private boolean reloadHandled;
    private float displayProgress;
    private boolean logoLoaded;
    private int logoTextureWidth = 1024;
    private int logoTextureHeight = 1024;

    public SoarSplashOverlay(MinecraftClient client, ResourceReload reload,
                             Consumer<Optional<Throwable>> exceptionHandler, boolean reloading) {
        this.client = client;
        this.reload = reload;
        this.exceptionHandler = exceptionHandler;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        long now = Util.getMeasuringTimeMs();
        if (this.firstRenderTime < 0L) {
            this.firstRenderTime = now;
        }

        float progress = clamp(this.reload.getProgress());
        this.displayProgress = Math.max(this.displayProgress, progress);
        if (this.reload.isComplete()) {
            this.displayProgress = 1.0F;
            if (!this.reloadHandled) {
                this.reloadHandled = true;
                this.reloadCompleteTime = now;
                finishReload(width, height);
            }
        }

        restoreOverlayState();
        context.createNewRootLayer();
        context.fill(0, 0, width, height, BACKGROUND_COLOR);
        renderLogo(context, width, height);
        renderProgressBar(context, width, height, this.displayProgress);
        restoreOverlayState();

        if (this.reloadHandled && canCloseOverlay(now)) {
            this.client.setOverlay(null);
        }
    }

    @Override
    public boolean pausesGame() {
        return true;
    }

    private void renderLogo(DrawContext context, int width, int height) {
        ensureLogoTexture();

        int scaledSize = Math.max(LOGO_MIN_SIZE,
            Math.min((int) (Math.min(width, height) * LOGO_SCREEN_RATIO), LOGO_MAX_SIZE));
        int logoX = (width - scaledSize) / 2;
        int logoY = (height - scaledSize) / 2;

        if (this.logoLoaded) {
            context.drawTexture(RenderPipelines.GUI_TEXTURED, CUSTOM_LOGO, logoX, logoY,
                0.0F, 0.0F, scaledSize, scaledSize, this.logoTextureWidth, this.logoTextureHeight);
            return;
        }

        int fallbackInset = Math.max(10, scaledSize / 6);
        context.fill(logoX, logoY, logoX + scaledSize, logoY + scaledSize, 0x22FFFFFF);
        context.fill(logoX + fallbackInset, logoY + fallbackInset,
            logoX + scaledSize - fallbackInset, logoY + scaledSize - fallbackInset, 0xFFFFFFFF);
    }

    private void renderProgressBar(DrawContext context, int width, int height, float progress) {
        int barTop = Math.max(0, height - PROGRESS_BAR_HEIGHT);
        int progressWidth = Math.round(width * clamp(progress));

        context.fill(0, barTop, width, height, PROGRESS_BAR_BG_COLOR);
        if (progressWidth > 0) {
            context.fill(0, barTop, progressWidth, height, PROGRESS_BAR_COLOR);
        }
    }

    private void ensureLogoTexture() {
        if (this.logoLoaded) {
            return;
        }

        try (InputStream stream = SoarSplashOverlay.class.getResourceAsStream(CUSTOM_LOGO_RESOURCE_PATH)) {
            if (stream == null) {
                return;
            }

            NativeImage image = NativeImage.read(stream);
            this.logoTextureWidth = image.getWidth();
            this.logoTextureHeight = image.getHeight();
            this.client.getTextureManager().registerTexture(CUSTOM_LOGO,
                new NativeImageBackedTexture(() -> "soar_loading_icon", image));
            this.logoLoaded = true;
        } catch (IOException ignored) {
        }
    }

    private void finishReload(int width, int height) {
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

    private void restoreOverlayState() {
        GlStateManager._disableScissorTest();
        GlStateManager._disableDepthTest();
        GlStateManager._colorMask(true, true, true, true);
    }

    private boolean canCloseOverlay(long now) {
        long visibleFor = now - this.firstRenderTime;
        long completeFor = this.reloadCompleteTime < 0L ? 0L : now - this.reloadCompleteTime;
        return visibleFor >= MIN_VISIBLE_DURATION_MS && completeFor >= COMPLETE_HOLD_DURATION_MS;
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
