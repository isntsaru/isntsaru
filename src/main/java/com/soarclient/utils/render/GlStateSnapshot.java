package com.soarclient.utils.render;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33;

import java.nio.ByteBuffer;

/**
 * Captures/restores the subset of GL state touched by Soar UI + blur rendering.
 * This prevents those passes from leaking state into vanilla world rendering.
 */
public final class GlStateSnapshot {

	private static final int MIN_TRACKED_TEXTURE_UNITS = 3; // base, overlay, lightmap
	// Vanilla GlStateManager tracks 12 texture units internally.
	private static final int MAX_TRACKED_TEXTURE_UNITS = 12;

	private final int drawFramebufferBinding;
	private final int readFramebufferBinding;
	private final int drawBuffer;
	private final int readBuffer;
	private final int currentProgram;
	private final int[] viewport;
	private final int activeTexture;
	private final int textureUnitCount;
	private final int[] textureBindings;
	private final int[] samplerBindings;
	private final float[] clearColor;

	private final boolean blendEnabled;
	private final int blendSrcRgb;
	private final int blendDstRgb;
	private final int blendSrcAlpha;
	private final int blendDstAlpha;

	private final boolean depthTestEnabled;
	private final boolean depthMask;
	private final boolean cullEnabled;
	private final boolean scissorEnabled;
	private final int[] scissorBox;
	private final boolean stencilEnabled;
	private final boolean[] colorMask;

	private GlStateSnapshot(int drawFramebufferBinding, int readFramebufferBinding, int drawBuffer, int readBuffer,
			int currentProgram, int[] viewport, int activeTexture, int textureUnitCount, int[] textureBindings,
			int[] samplerBindings, float[] clearColor, boolean blendEnabled, int blendSrcRgb, int blendDstRgb,
			int blendSrcAlpha, int blendDstAlpha, boolean depthTestEnabled, boolean depthMask, boolean cullEnabled,
			boolean scissorEnabled, int[] scissorBox, boolean stencilEnabled, boolean[] colorMask) {
		this.drawFramebufferBinding = drawFramebufferBinding;
		this.readFramebufferBinding = readFramebufferBinding;
		this.drawBuffer = drawBuffer;
		this.readBuffer = readBuffer;
		this.currentProgram = currentProgram;
		this.viewport = viewport;
		this.activeTexture = activeTexture;
		this.textureUnitCount = textureUnitCount;
		this.textureBindings = textureBindings;
		this.samplerBindings = samplerBindings;
		this.clearColor = clearColor;
		this.blendEnabled = blendEnabled;
		this.blendSrcRgb = blendSrcRgb;
		this.blendDstRgb = blendDstRgb;
		this.blendSrcAlpha = blendSrcAlpha;
		this.blendDstAlpha = blendDstAlpha;
		this.depthTestEnabled = depthTestEnabled;
		this.depthMask = depthMask;
		this.cullEnabled = cullEnabled;
		this.scissorEnabled = scissorEnabled;
		this.scissorBox = scissorBox;
		this.stencilEnabled = stencilEnabled;
		this.colorMask = colorMask;
	}

	public static GlStateSnapshot capture() {
		int drawFramebufferBinding = GL11.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int readFramebufferBinding = GL11.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int drawBuffer = GL11.glGetInteger(GL11.GL_DRAW_BUFFER);
		int readBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
		int currentProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);

		int textureUnitCount = Math.max(MIN_TRACKED_TEXTURE_UNITS,
				Math.min(MAX_TRACKED_TEXTURE_UNITS, GL11.glGetInteger(GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS)));
		int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int[] textureBindings = new int[textureUnitCount];
		int[] samplerBindings = new int[textureUnitCount];
		for (int i = 0; i < textureUnitCount; i++) {
			GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
			textureBindings[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
			samplerBindings[i] = GL33.glGetIntegeri(GL33.GL_SAMPLER_BINDING, i);
		}
		GlStateManager._activeTexture(activeTexture);

		float[] clearColor = new float[4];
		GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);

		boolean blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
		int blendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
		int blendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
		int blendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
		int blendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);

		boolean depthTestEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		boolean cullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		int[] scissorBox = new int[4];
		GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
		boolean stencilEnabled = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);

		ByteBuffer colorMaskBuffer = BufferUtils.createByteBuffer(4);
		GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMaskBuffer);
		boolean[] colorMask = new boolean[] { colorMaskBuffer.get(0) != 0, colorMaskBuffer.get(1) != 0,
				colorMaskBuffer.get(2) != 0, colorMaskBuffer.get(3) != 0 };

		return new GlStateSnapshot(drawFramebufferBinding, readFramebufferBinding, drawBuffer, readBuffer,
				currentProgram, viewport, activeTexture, textureUnitCount, textureBindings, samplerBindings, clearColor,
				blendEnabled, blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha, depthTestEnabled, depthMask,
				cullEnabled, scissorEnabled, scissorBox, stencilEnabled, colorMask);
	}

	public void restore() {
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, drawFramebufferBinding);
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, readFramebufferBinding);
		GL11.glDrawBuffer(drawBuffer);
		GL11.glReadBuffer(readBuffer);
		GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
		GlStateManager._glUseProgram(currentProgram);

		for (int i = 0; i < textureUnitCount; i++) {
			GL33.glBindSampler(i, samplerBindings[i]);
		}
		for (int i = 0; i < textureUnitCount; i++) {
			GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
			GlStateManager._bindTexture(textureBindings[i]);
		}
		GlStateManager._activeTexture(activeTexture);

		if (blendEnabled) {
			GlStateManager._enableBlend();
		} else {
			GlStateManager._disableBlend();
		}
		GlStateManager._blendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);

		if (depthTestEnabled) {
			GlStateManager._enableDepthTest();
		} else {
			GlStateManager._disableDepthTest();
		}
		GL11.glDepthMask(depthMask);

		if (cullEnabled) {
			GlStateManager._enableCull();
		} else {
			GlStateManager._disableCull();
		}

		if (scissorEnabled) {
			GlStateManager._enableScissorTest();
			GL11.glScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
		} else {
			GlStateManager._disableScissorTest();
		}

		if (stencilEnabled) {
			GL11.glEnable(GL11.GL_STENCIL_TEST);
		} else {
			GL11.glDisable(GL11.GL_STENCIL_TEST);
		}

		GL11.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);
		GL11.glColorMask(colorMask[0], colorMask[1], colorMask[2], colorMask[3]);
	}

	public static String describeCurrentState() {
		int drawFramebufferBinding = GL11.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int readFramebufferBinding = GL11.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int drawBuffer = GL11.glGetInteger(GL11.GL_DRAW_BUFFER);
		int readBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		int[] scissorBox = new int[4];
		GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
		boolean blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
		boolean depthTestEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
		boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		boolean cullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
		int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		ByteBuffer colorMaskBuffer = BufferUtils.createByteBuffer(4);
		GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, colorMaskBuffer);
		boolean[] colorMask = new boolean[] { colorMaskBuffer.get(0) != 0, colorMaskBuffer.get(1) != 0,
				colorMaskBuffer.get(2) != 0, colorMaskBuffer.get(3) != 0 };

		return "drawFb=" + drawFramebufferBinding + " readFb=" + readFramebufferBinding + " drawBuffer="
				+ drawBuffer + " readBuffer=" + readBuffer + " viewport=" + viewport[0] + ',' + viewport[1] + ','
				+ viewport[2] + ',' + viewport[3] + " scissor=" + scissorEnabled + '@' + scissorBox[0] + ','
				+ scissorBox[1] + ',' + scissorBox[2] + ',' + scissorBox[3] + " blend=" + blendEnabled
				+ " depthTest=" + depthTestEnabled + " depthMask=" + depthMask + " colorMask="
				+ boolToDigit(colorMask[0]) + boolToDigit(colorMask[1]) + boolToDigit(colorMask[2])
				+ boolToDigit(colorMask[3]) + " cull=" + cullEnabled + " activeTexture=" + activeTexture
				+ "(unit=" + Math.max(0, activeTexture - GL13.GL_TEXTURE0) + ") boundTexture=" + boundTexture;
	}

	private static int boolToDigit(boolean value) {
		return value ? 1 : 0;
	}
}
