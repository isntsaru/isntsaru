package com.soarclient.mixin.mixins.minecraft.client.gui;

import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.client.texture.ResourceTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.opengl.GL11;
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
    @Shadow @Final private boolean reloading;
    @Shadow @Final private Consumer<Optional<Throwable>> exceptionHandler;
    @Unique private long soar_animationStartTime = -1L;
    @Unique private long soar_reloadStartTime = -1L;
    @Unique private static final long MAX_RELOAD_TIME = 15_000L;
    @Unique private static final Identifier CUSTOM_LOGO = Identifier.of("soar", "logo.png");
    @Unique private static final int LOGO_ACTUAL_SIZE = 1080;
    @Unique private static final float LOGO_SCALE = 0.15f;
    @Unique private static final long ANIMATION_TOTAL_TIME = 4500L;
    @Unique private static final long FADE_DURATION = 500L;
    @Unique private static final int PROGRESS_BAR_HEIGHT = 2;
    @Unique private static final int PROGRESS_BAR_BASE_COLOR = 0xFFFFFF;
    @Unique private static final int PROGRESS_BAR_BG_BASE_COLOR = 0x303030;
    @Unique private int lastWindowWidth = -1;
    @Unique private int lastWindowHeight = -1;
    @Unique private boolean skipNextFrame = false;

    @Unique
    private void ensureLogoTexture() {
        var tm = this.client.getTextureManager();
        if (tm.getTexture(CUSTOM_LOGO) == null) {
            tm.registerTexture(CUSTOM_LOGO, new ResourceTexture(CUSTOM_LOGO));
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void soar_takeOverAndRender(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        if (lastWindowWidth != -1 && lastWindowHeight != -1 &&
            (width != lastWindowWidth || height != lastWindowHeight)) {
            skipNextFrame = true;
        }

        lastWindowWidth = width;
        lastWindowHeight = height;

        if (skipNextFrame || width <= 0 || height <= 0) {
            skipNextFrame = false;
            return;
        }

        ensureLogoTexture();

        if (this.reloading) {
            if (this.soar_reloadStartTime == -1L) this.soar_reloadStartTime = Util.getMeasuringTimeMs();
            this.soar_animationStartTime = -1L;

            long reloadElapsed = Util.getMeasuringTimeMs() - this.soar_reloadStartTime;
            if (reloadElapsed > MAX_RELOAD_TIME) {
                try {
                    this.client.setOverlay(null);
                    this.exceptionHandler.accept(Optional.empty());
                } catch (Exception ignored) {
                }
                this.soar_reloadStartTime = -1L;
                return;
            }

            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            try {
                context.fill(0, 0, width, height, 0xFF000000);

                int scaledSize = (int) (LOGO_ACTUAL_SIZE * LOGO_SCALE);
                int logoX = (width - scaledSize) / 2;
                int logoY = (height - scaledSize) / 2;
                context.drawTexture(
                        RenderPipelines.GUI_TEXTURED,
                        CUSTOM_LOGO,
                        logoX,
                        logoY,
                        0.0f,
                        0.0f,
                        scaledSize,
                        scaledSize,
                        LOGO_ACTUAL_SIZE,
                        LOGO_ACTUAL_SIZE
                );

                long cycle = 1500L;
                float p = (float) (Util.getMeasuringTimeMs() % cycle) / (float) cycle;
                int barWidth = Math.max(1, width / 3);
                int start = (int) ((width + barWidth) * p) - barWidth;
                int end = start + barWidth;

                int bgColor = (0xFF << 24) | PROGRESS_BAR_BG_BASE_COLOR;
                int progressBarY = height - PROGRESS_BAR_HEIGHT;
                context.fill(0, progressBarY, width, height, bgColor);

                int fgColor = (0xFF << 24) | PROGRESS_BAR_BASE_COLOR;
                context.fill(Math.max(0, start), progressBarY, Math.min(width, end), height, fgColor);
            } finally {
                GlStateManager._disableBlend();
            }
            return;
        }

        this.soar_reloadStartTime = -1L;
        if (this.soar_animationStartTime == -1L) {
            this.soar_animationStartTime = Util.getMeasuringTimeMs();
        }

        long timePassed = Util.getMeasuringTimeMs() - this.soar_animationStartTime;
        if (timePassed >= ANIMATION_TOTAL_TIME) {
            try {
                this.client.setOverlay(null);
                this.exceptionHandler.accept(Optional.empty());
            } catch (Exception ignored) {
            }
            this.soar_animationStartTime = -1L;
            return;
        }

        float alpha = 1f;
        long fadeStartTime = ANIMATION_TOTAL_TIME - FADE_DURATION;
        if (timePassed > fadeStartTime) {
            long fadeTimePassed = timePassed - fadeStartTime;
            alpha = 1f - (float) fadeTimePassed / FADE_DURATION;
        }
        alpha = Math.max(0f, alpha);

        GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        try {
            context.fill(0, 0, width, height, 0xFF000000);

            int scaledSize = (int) (LOGO_ACTUAL_SIZE * LOGO_SCALE);
            int logoX = (width - scaledSize) / 2;
            int logoY = (height - scaledSize) / 2;
            context.drawTexture(
                    RenderPipelines.GUI_TEXTURED,
                    CUSTOM_LOGO,
                    logoX,
                    logoY,
                    0.0f,
                    0.0f,
                    scaledSize,
                    scaledSize,
                    LOGO_ACTUAL_SIZE,
                    LOGO_ACTUAL_SIZE
            );

            float progress = Math.min(1f, (float) timePassed / ANIMATION_TOTAL_TIME);
            int progressBarY = height - PROGRESS_BAR_HEIGHT;
            int progressWidth = (int) (width * progress);

            int bgColor = (0xFF << 24) | PROGRESS_BAR_BG_BASE_COLOR;
            context.fill(0, progressBarY, width, height, bgColor);

            int fgColor = ((int) (alpha * 255f) << 24) | PROGRESS_BAR_BASE_COLOR;
            context.fill(0, progressBarY, progressWidth, height, fgColor);
        } finally {
            GlStateManager._disableBlend();
        }
    }
}
