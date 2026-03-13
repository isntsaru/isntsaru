package com.soarclient.gui.api;

import com.soarclient.skia.Skia;
import com.soarclient.skia.context.SkiaContext;
import com.soarclient.utils.render.GlStateSnapshot;
import com.soarclient.utils.render.WorldRenderStateRestorer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class SimpleSoarGui {

    protected MinecraftClient client = MinecraftClient.getInstance();
    private boolean mcScale;
    private int lastWindowWidth = -1;
    private int lastWindowHeight = -1;
    private int lastScaledWidth = -1;
    private int lastScaledHeight = -1;
    private int lastFramebufferWidth = -1;
    private int lastFramebufferHeight = -1;

    public SimpleSoarGui(boolean mcScale) {
        this.mcScale = mcScale;
    }

    public void init() {
    }

    public void tick() {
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

    public void resize(int width, int height) {
        init();
    }

    public Screen build() {
        return new Screen(Text.empty()) {

            @Override
            public void init() {
                SimpleSoarGui.this.updateViewportCache();
                SimpleSoarGui.this.init();
            }

            @Override
            public void tick() {
                SimpleSoarGui.this.tick();

                if (SimpleSoarGui.this instanceof SoarGui soarGui) {
                    soarGui.tickPendingScreenChange();
                }
            }

            @Override
            public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
                // Soar screens render in the normal screen pass to avoid resuming the world
                // from inside renderBackground's earlier root-layer phase.
            }

            @Override
            public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
                if (client.getOverlay() != null) {
                    return;
                }

                SimpleSoarGui.this.syncViewportState();

                GlStateSnapshot state = GlStateSnapshot.capture();
                try {
                    double scaledMouseX = mcScale ? mouseX : client.mouse.getX();
                    double scaledMouseY = mcScale ? mouseY : client.mouse.getY();
                    boolean skipUiRender = SimpleSoarGui.this instanceof SoarGui soarGui && soarGui.shouldSkipUiRender();

                    if (!skipUiRender) {
                        SkiaContext.draw((skiaContext) -> {
                            Skia.save();

                            if (mcScale) {
                                Skia.scale((float) client.getWindow().getScaleFactor());
                            }

                            SimpleSoarGui.this.draw(scaledMouseX, scaledMouseY);
                            Skia.restore();
                        });
                    }

                    super.render(context, mouseX, mouseY, deltaTicks);

                    if (!skipUiRender) {
                        SimpleSoarGui.this.drawAfterSkia(context, scaledMouseX, scaledMouseY);
                    }
                } finally {
                    state.restore();
                    WorldRenderStateRestorer.restoreAfterUiFrame();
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
            public void resize(MinecraftClient client, int width, int height) {
                this.client = client;
                this.width = width;
                this.height = height;
                SimpleSoarGui.this.syncViewportState(true);
            }

            @Override
            public boolean shouldPause() {
                return false;
            }
        };
    }

    private void syncViewportState() {
        syncViewportState(false);
    }

    private void syncViewportState(boolean force) {
        if (client == null) {
            return;
        }

        int windowWidth = Math.max(1, client.getWindow().getWidth());
        int windowHeight = Math.max(1, client.getWindow().getHeight());
        int scaledWidth = Math.max(1, client.getWindow().getScaledWidth());
        int scaledHeight = Math.max(1, client.getWindow().getScaledHeight());
        int framebufferWidth = Math.max(1, client.getWindow().getFramebufferWidth());
        int framebufferHeight = Math.max(1, client.getWindow().getFramebufferHeight());

        if (!force && windowWidth == lastWindowWidth && windowHeight == lastWindowHeight
                && scaledWidth == lastScaledWidth && scaledHeight == lastScaledHeight
                && framebufferWidth == lastFramebufferWidth && framebufferHeight == lastFramebufferHeight) {
            return;
        }

        lastWindowWidth = windowWidth;
        lastWindowHeight = windowHeight;
        lastScaledWidth = scaledWidth;
        lastScaledHeight = scaledHeight;
        lastFramebufferWidth = framebufferWidth;
        lastFramebufferHeight = framebufferHeight;
        resize(scaledWidth, scaledHeight);
    }

    private void updateViewportCache() {
        if (client == null) {
            return;
        }

        lastWindowWidth = Math.max(1, client.getWindow().getWidth());
        lastWindowHeight = Math.max(1, client.getWindow().getHeight());
        lastScaledWidth = Math.max(1, client.getWindow().getScaledWidth());
        lastScaledHeight = Math.max(1, client.getWindow().getScaledHeight());
        lastFramebufferWidth = Math.max(1, client.getWindow().getFramebufferWidth());
        lastFramebufferHeight = Math.max(1, client.getWindow().getFramebufferHeight());
    }
}
