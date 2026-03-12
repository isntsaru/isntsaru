package com.soarclient.skia.context;

import java.util.function.Consumer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30C;

import com.mojang.blaze3d.opengl.GlConst;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.soarclient.utils.render.GlStateSnapshot;

import io.github.humbleui.skija.BackendRenderTarget;
import io.github.humbleui.skija.Canvas;
import io.github.humbleui.skija.ColorSpace;
import io.github.humbleui.skija.ColorType;
import io.github.humbleui.skija.DirectContext;
import io.github.humbleui.skija.Surface;
import io.github.humbleui.skija.SurfaceOrigin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.texture.GlTexture;

public class SkiaContext {

	private static DirectContext context = null;
	private static Surface surface;
	private static BackendRenderTarget renderTarget;
	private static int currentFramebufferId = -1;
	private static int currentFramebufferWidth = -1;
	private static int currentFramebufferHeight = -1;

	public static Canvas getCanvas() {
		return surface != null ? surface.getCanvas() : null;
	}

	private static int resolveMinecraftFramebufferId() {
		int framebufferId = 0;
		var framebuffer = MinecraftClient.getInstance().getFramebuffer();
		if (framebuffer.getColorAttachment() instanceof GlTexture colorTexture
				&& RenderSystem.getDevice() instanceof GlBackend backend) {
			framebufferId = colorTexture.getOrCreateFramebuffer(backend.getBufferManager(), framebuffer.getDepthAttachment());
		}
		return framebufferId;
	}

	private static int resolveRenderTargetFramebufferId() {
		return resolveMinecraftFramebufferId();
	}

	private static int[] resolveRenderTargetSize() {
		MinecraftClient client = MinecraftClient.getInstance();
		int width = Math.max(1, client.getWindow().getFramebufferWidth());
		int height = Math.max(1, client.getWindow().getFramebufferHeight());
		return new int[] { width, height };
	}

	private static void ensureSurface() {
		int[] targetSize = resolveRenderTargetSize();
		int width = targetSize[0];
		int height = targetSize[1];
		int framebufferId = resolveRenderTargetFramebufferId();

		if (surface == null || renderTarget == null || context == null
				|| currentFramebufferId != framebufferId
				|| currentFramebufferWidth != width
				|| currentFramebufferHeight != height) {
			createSurface(width, height, framebufferId);
		}
	}

	public static void createSurface(int width, int height) {
		createSurface(width, height, resolveRenderTargetFramebufferId());
	}

	private static void createSurface(int width, int height, int framebufferId) {

		if (context == null) {
			context = DirectContext.makeGL();
		}

		if (surface != null) {
			surface.close();
			surface = null;
		}

		if (renderTarget != null) {
			renderTarget.close();
			renderTarget = null;
		}

		renderTarget = BackendRenderTarget.makeGL(width, height, 0, 8, framebufferId, GL11.GL_RGBA8);
		surface = Surface.wrapBackendRenderTarget(context, renderTarget, SurfaceOrigin.BOTTOM_LEFT,  
        ColorType.RGBA_8888, ColorSpace.getSRGB());
		currentFramebufferId = framebufferId;
		currentFramebufferWidth = width;
		currentFramebufferHeight = height;
	}

	public static void draw(Consumer<Canvas> drawingLogic) {
		ensureSurface();

		if (getCanvas() == null) {
			return;
		}

		GlStateSnapshot state = GlStateSnapshot.capture();
		try {
			int[] targetSize = resolveRenderTargetSize();
			int targetFramebufferId = resolveRenderTargetFramebufferId();
			GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, targetFramebufferId);
			GlStateManager._viewport(0, 0, targetSize[0], targetSize[1]);

			GlStateManager._pixelStore(GlConst.GL_UNPACK_ROW_LENGTH, 0);
			GlStateManager._pixelStore(GlConst.GL_UNPACK_SKIP_PIXELS, 0);
			GlStateManager._pixelStore(GlConst.GL_UNPACK_SKIP_ROWS, 0);
			GlStateManager._pixelStore(GlConst.GL_UNPACK_ALIGNMENT, 4);
			if (context != null) {
				context.resetGLAll();
			}
			Canvas canvas = getCanvas();
			if (canvas != null) {
				drawingLogic.accept(canvas);
			}
			if (context != null) {
				context.flushAndSubmit(false);
			}
		} finally {
			state.restore();
		}
	}

	public static DirectContext getContext() {
		return context;
	}
}
