package com.soarclient.shader;

import static org.lwjgl.opengl.GL11C.GL_LINEAR;
import static org.lwjgl.opengl.GL11C.GL_RGBA;
import static org.lwjgl.opengl.GL11C.GL_RGBA8;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_2D;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MAG_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_MIN_FILTER;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_S;
import static org.lwjgl.opengl.GL11C.GL_TEXTURE_WRAP_T;
import static org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL12C.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL30C.GL_COLOR_ATTACHMENT0;
import static org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30C;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.util.Window;

public class Framebuffer {

	private static final class GlFramebufferState {
		private final int drawFramebufferBinding;
		private final int readFramebufferBinding;
		private final int drawBuffer;
		private final int readBuffer;
		private final int[] viewport;
		private final int activeTexture;
		private final int activeTextureBinding;
		private final int texture0Binding;
		private final float[] clearColor;
		private final int unpackSwapBytes;
		private final int unpackLsbFirst;
		private final int unpackRowLength;
		private final int unpackImageHeight;
		private final int unpackSkipRows;
		private final int unpackSkipPixels;
		private final int unpackSkipImages;
		private final int unpackAlignment;

		private GlFramebufferState(int drawFramebufferBinding, int readFramebufferBinding, int drawBuffer,
				int readBuffer, int[] viewport, int activeTexture, int activeTextureBinding, int texture0Binding,
				float[] clearColor, int unpackSwapBytes, int unpackLsbFirst, int unpackRowLength, int unpackImageHeight,
				int unpackSkipRows, int unpackSkipPixels, int unpackSkipImages, int unpackAlignment) {
			this.drawFramebufferBinding = drawFramebufferBinding;
			this.readFramebufferBinding = readFramebufferBinding;
			this.drawBuffer = drawBuffer;
			this.readBuffer = readBuffer;
			this.viewport = viewport;
			this.activeTexture = activeTexture;
			this.activeTextureBinding = activeTextureBinding;
			this.texture0Binding = texture0Binding;
			this.clearColor = clearColor;
			this.unpackSwapBytes = unpackSwapBytes;
			this.unpackLsbFirst = unpackLsbFirst;
			this.unpackRowLength = unpackRowLength;
			this.unpackImageHeight = unpackImageHeight;
			this.unpackSkipRows = unpackSkipRows;
			this.unpackSkipPixels = unpackSkipPixels;
			this.unpackSkipImages = unpackSkipImages;
			this.unpackAlignment = unpackAlignment;
		}
	}

	private int id;
	public int texture;
	public double sizeMulti = 1;
	public int width, height;

	public Framebuffer(double sizeMulti) {
		this.sizeMulti = sizeMulti;
		init();
	}

	public Framebuffer() {
		init();
	}

	private void init() {
		GlFramebufferState state = captureState();
		try {
			Window window = MinecraftClient.getInstance().getWindow();

			id = GlStateManager.glGenFramebuffers();
			bind();

			texture = GlStateManager._genTexture();
			ShaderHelper.bindTexture(texture);
			ShaderHelper.defaultPixelStore();

			ShaderHelper.textureParam(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
			ShaderHelper.textureParam(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
			ShaderHelper.textureParam(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
			ShaderHelper.textureParam(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

			width = Math.max(1, (int) (window.getFramebufferWidth() * sizeMulti));
			height = Math.max(1, (int) (window.getFramebufferHeight() * sizeMulti));

			ShaderHelper.textureImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, null);
			ShaderHelper.framebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
			GL11.glDrawBuffer(GL_COLOR_ATTACHMENT0);
			GL11.glReadBuffer(GL_COLOR_ATTACHMENT0);

			if (GL30C.glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL30C.GL_FRAMEBUFFER_COMPLETE) {
				throw new IllegalStateException(
						"Failed to create blur framebuffer: " + GL30C.glCheckFramebufferStatus(GL_FRAMEBUFFER));
			}

			GL11.glClearColor(0F, 0F, 0F, 0F);
			GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
		} finally {
			restoreState(state);
		}
	}

	public void bind() {
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, id);
	}

	public int getId() {
		return id;
	}

	public void setViewport() {
		ShaderHelper.viewport(0, 0, width, height);
	}

	public void unbind() {
		int framebufferId = resolveMinecraftFramebufferId();
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, framebufferId);
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, framebufferId);

		Window window = MinecraftClient.getInstance().getWindow();
		ShaderHelper.viewport(0, 0, window.getFramebufferWidth(), window.getFramebufferHeight());
	}

	public void resize() {
		GlStateManager._glDeleteFramebuffers(id);
		GlStateManager._deleteTexture(texture);

		init();
	}

	private static GlFramebufferState captureState() {
		int drawFramebufferBinding = GL11.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int readFramebufferBinding = GL11.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int drawBuffer = GL11.glGetInteger(GL11.GL_DRAW_BUFFER);
		int readBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int activeTextureBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		GlStateManager._activeTexture(GL13.GL_TEXTURE0);
		int texture0Binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		GlStateManager._activeTexture(activeTexture);
		float[] clearColor = new float[4];
		GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);
		return new GlFramebufferState(drawFramebufferBinding, readFramebufferBinding, drawBuffer, readBuffer,
				viewport, activeTexture, activeTextureBinding, texture0Binding, clearColor,
				GL11.glGetInteger(GL11.GL_UNPACK_SWAP_BYTES), GL11.glGetInteger(GL11.GL_UNPACK_LSB_FIRST),
				GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH), GL11.glGetInteger(GL12.GL_UNPACK_IMAGE_HEIGHT),
				GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS), GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS),
				GL11.glGetInteger(GL12.GL_UNPACK_SKIP_IMAGES), GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT));
	}

	private static void restoreState(GlFramebufferState state) {
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, state.drawFramebufferBinding);
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, state.readFramebufferBinding);
		GL11.glDrawBuffer(state.drawBuffer);
		GL11.glReadBuffer(state.readBuffer);
		GlStateManager._activeTexture(GL13.GL_TEXTURE0);
		GlStateManager._bindTexture(state.texture0Binding);
		GlStateManager._activeTexture(state.activeTexture);
		GlStateManager._bindTexture(state.activeTextureBinding);
		GlStateManager._pixelStore(GL11.GL_UNPACK_SWAP_BYTES, state.unpackSwapBytes);
		GlStateManager._pixelStore(GL11.GL_UNPACK_LSB_FIRST, state.unpackLsbFirst);
		GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, state.unpackRowLength);
		GlStateManager._pixelStore(GL12.GL_UNPACK_IMAGE_HEIGHT, state.unpackImageHeight);
		GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, state.unpackSkipRows);
		GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, state.unpackSkipPixels);
		GlStateManager._pixelStore(GL12.GL_UNPACK_SKIP_IMAGES, state.unpackSkipImages);
		GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, state.unpackAlignment);
		ShaderHelper.viewport(state.viewport[0], state.viewport[1], state.viewport[2], state.viewport[3]);
		GL11.glClearColor(state.clearColor[0], state.clearColor[1], state.clearColor[2], state.clearColor[3]);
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
