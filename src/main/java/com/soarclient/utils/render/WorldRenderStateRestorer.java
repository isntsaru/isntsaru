package com.soarclient.utils.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.texture.GlTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33;

public final class WorldRenderStateRestorer {

    private static final int UI_TEXTURE_UNIT_COUNT = 12;

    private WorldRenderStateRestorer() {
    }

    public static void restoreForWorldResume() {
        MinecraftClient client = MinecraftClient.getInstance();
        int framebufferWidth = Math.max(1, client.getWindow().getFramebufferWidth());
        int framebufferHeight = Math.max(1, client.getWindow().getFramebufferHeight());
        int framebufferId = resolveMinecraftFramebufferId();

        if (framebufferId > 0) {
            GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, framebufferId);
            GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, framebufferId);
            GL11.glDrawBuffer(GL30C.GL_COLOR_ATTACHMENT0);
            GL11.glReadBuffer(GL30C.GL_COLOR_ATTACHMENT0);
        } else {
            GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, 0);
            GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, 0);
            GL11.glDrawBuffer(GL11.GL_BACK);
            GL11.glReadBuffer(GL11.GL_BACK);
        }

        GlStateManager._viewport(0, 0, framebufferWidth, framebufferHeight);
        GlStateManager._disableScissorTest();
        GlStateManager._disableBlend();
        GlStateManager._enableDepthTest();
        GL11.glDepthMask(true);
        GL11.glClearColor(0F, 0F, 0F, 0F);
        GL11.glColorMask(true, true, true, true);
        GlStateManager._enableCull();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }

    public static void restoreAfterUiFrame() {
        restoreForWorldResume();
        GlStateManager._glUseProgram(0);

        for (int i = 0; i < UI_TEXTURE_UNIT_COUNT; i++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(0);
            GL33.glBindSampler(i, 0);
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }

    private static int resolveMinecraftFramebufferId() {
        var framebuffer = MinecraftClient.getInstance().getFramebuffer();
        if (framebuffer.getColorAttachment() instanceof GlTexture colorTexture
                && RenderSystem.getDevice() instanceof GlBackend backend) {
            return colorTexture.getOrCreateFramebuffer(backend.getBufferManager(), framebuffer.getDepthAttachment());
        }
        return 0;
    }
}
