package com.soarclient.gui.api;

import com.soarclient.shader.impl.KawaseBlur;
import com.soarclient.skia.Skia;
import com.soarclient.skia.context.SkiaContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class SimpleSoarGui {

    protected MinecraftClient client = MinecraftClient.getInstance();
    private boolean mcScale;

    public SimpleSoarGui(boolean mcScale) {
        this.mcScale = mcScale;
    }

    public void init() {
    }

    public void draw(double mouseX, double mouseY) {
    }

    public void drawAfterSkia(DrawContext context, double mouseX, double mouseY) {
    }

    public void mousePressed(double mouseX, double mouseY, int button) {
    }

    public void mouseReleased(double mouseX, double mouseY, int button) {
    }

    public void mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
    }

    public void charTyped(char chr, int modifiers) {
    }

    public void keyPressed(int keyCode, int scanCode, int modifiers) {
    }

    public Screen build() {
        return new Screen(Text.empty()) {

            private int lastWindowWidth = -1;
            private int lastWindowHeight = -1;
            private int lastFramebufferWidth = -1;
            private int lastFramebufferHeight = -1;

            private void captureWindowMetrics() {
                lastWindowWidth = client.getWindow().getWidth();
                lastWindowHeight = client.getWindow().getHeight();
                lastFramebufferWidth = client.getWindow().getFramebufferWidth();
                lastFramebufferHeight = client.getWindow().getFramebufferHeight();
            }

            private boolean hasWindowMetricsChanged() {
                return lastWindowWidth != client.getWindow().getWidth()
                        || lastWindowHeight != client.getWindow().getHeight()
                        || lastFramebufferWidth != client.getWindow().getFramebufferWidth()
                        || lastFramebufferHeight != client.getWindow().getFramebufferHeight();
            }

            private void syncIfWindowChanged() {
                if (!hasWindowMetricsChanged()) {
                    return;
                }

                int framebufferWidth = Math.max(1, client.getWindow().getFramebufferWidth());
                int framebufferHeight = Math.max(1, client.getWindow().getFramebufferHeight());
                SkiaContext.createSurface(framebufferWidth, framebufferHeight);

                boolean worldRenderingAvailable = client.getOverlay() == null && client.world != null && client.player != null;
                KawaseBlur.GUI_BLUR.clearDisplayAndCapture();
                if (worldRenderingAvailable) {
                    KawaseBlur.INGAME_BLUR.markCaptureDirtyRetainDisplay();
                } else {
                    KawaseBlur.INGAME_BLUR.clearDisplayAndCapture();
                }

                this.resize(client, client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight());
            }

            @Override
            public void init() {
                captureWindowMetrics();
                SimpleSoarGui.this.init();
            }

            @Override
            public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
                if (client.getOverlay() != null) {
                    return;
                }

                syncIfWindowChanged();

                double scaledMouseX = mcScale ? mouseX : client.mouse.getX();
                double scaledMouseY = mcScale ? mouseY : client.mouse.getY();

                SkiaContext.draw((skiaContext) -> {

                    Skia.save();

                    if (mcScale) {
                        Skia.scale((float) client.getWindow().getScaleFactor());
                    }

                    SimpleSoarGui.this.draw(scaledMouseX, scaledMouseY);
                    Skia.restore();
                });

                SimpleSoarGui.this.drawAfterSkia(context, scaledMouseX, scaledMouseY);

                if (SimpleSoarGui.this instanceof SoarGui soarGui) {
                    soarGui.applyPendingScreenChange();
                }
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                SimpleSoarGui.this.mousePressed(mcScale ? mouseX : client.mouse.getX(),
                        mcScale ? mouseY : client.mouse.getY(), button);
                return true;
            }

            @Override
            public boolean mouseReleased(double mouseX, double mouseY, int button) {
                SimpleSoarGui.this.mouseReleased(mcScale ? mouseX : client.mouse.getX(),
                        mcScale ? mouseY : (int) client.mouse.getY(), button);
                return true;
            }

            @Override
            public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
                SimpleSoarGui.this.mouseScrolled(mcScale ? mouseX : client.mouse.getX(),
                        mcScale ? mouseY : (int) client.mouse.getY(), horizontalAmount, verticalAmount);
                return true;
            }

            @Override
            public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
                SimpleSoarGui.this.keyPressed(keyCode, scanCode, modifiers);
                return true;
            }

            @Override
            public boolean charTyped(char chr, int modifiers) {
                SimpleSoarGui.this.charTyped(chr, modifiers);
                return true;
            }

            @Override
            public boolean shouldPause() {
                return false;
            }

            @Override
            public void resize(MinecraftClient client, int width, int height) {
                captureWindowMetrics();
                super.resize(client, width, height);
            }
        };
    }
}

