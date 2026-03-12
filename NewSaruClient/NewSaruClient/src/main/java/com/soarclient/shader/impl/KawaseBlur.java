package com.soarclient.shader.impl;

import com.soarclient.management.mod.impl.settings.SystemSettings;
import com.soarclient.shader.Framebuffer;
import com.soarclient.shader.PostProcessRenderer;
import com.soarclient.shader.Shader;
import com.soarclient.shader.ShaderHelper;
import com.soarclient.utils.render.GlStateSnapshot;
import com.soarclient.utils.TimerUtils;
import com.mojang.blaze3d.opengl.GlStateManager;

import it.unimi.dsi.fastutil.ints.IntDoubleImmutablePair;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30C;

public class KawaseBlur {

	public static final KawaseBlur GUI_BLUR = new KawaseBlur();
	public static final KawaseBlur INGAME_BLUR = new KawaseBlur();

	private static final IntDoubleImmutablePair[] STRENGTHS = new IntDoubleImmutablePair[] {
			IntDoubleImmutablePair.of(1, 1.25), IntDoubleImmutablePair.of(1, 2.25), IntDoubleImmutablePair.of(2, 2.0),
			IntDoubleImmutablePair.of(2, 3.0), IntDoubleImmutablePair.of(2, 4.25), IntDoubleImmutablePair.of(3, 2.5),
			IntDoubleImmutablePair.of(3, 3.25), IntDoubleImmutablePair.of(3, 4.25), IntDoubleImmutablePair.of(3, 5.5),
			IntDoubleImmutablePair.of(4, 3.25), IntDoubleImmutablePair.of(4, 4.0), IntDoubleImmutablePair.of(4, 5.0),
			IntDoubleImmutablePair.of(4, 6.0), IntDoubleImmutablePair.of(4, 7.25), IntDoubleImmutablePair.of(4, 8.25),
			IntDoubleImmutablePair.of(5, 4.5), IntDoubleImmutablePair.of(5, 5.25), IntDoubleImmutablePair.of(5, 6.25),
			IntDoubleImmutablePair.of(5, 7.25), IntDoubleImmutablePair.of(5, 8.5) };

	private static Shader shaderDown, shaderUp;
	private final Framebuffer[] fbos = new Framebuffer[6];
	private Framebuffer sourceFbo;
	private final TimerUtils timer = new TimerUtils();
	private static final int WARMUP_FRAMES = 2;
	private boolean firstTick = true;
	private boolean textureValid;
	private int framebufferWidth = -1;
	private int framebufferHeight = -1;
	private int warmupFramesRemaining = WARMUP_FRAMES;

	public void resize() {
		Window window = MinecraftClient.getInstance().getWindow();
		framebufferWidth = Math.max(1, window.getFramebufferWidth());
		framebufferHeight = Math.max(1, window.getFramebufferHeight());

		if (sourceFbo != null) {
			sourceFbo.resize();
		} else {
			sourceFbo = new Framebuffer(1);
		}

		for (int i = 0; i < fbos.length; i++) {
			if (fbos[i] != null) {
				fbos[i].resize();
			} else {
				fbos[i] = new Framebuffer(1 / Math.pow(2, i));
			}
		}

		firstTick = false;
		textureValid = false;
		warmupFramesRemaining = WARMUP_FRAMES;
	}

	public void invalidate() {
		textureValid = false;
		warmupFramesRemaining = Math.max(warmupFramesRemaining, 1);
	}

	public boolean isTextureReady() {
		return textureValid && fbos[0] != null;
	}

	public void draw(int radius) {

		if (shaderDown == null) {
			shaderDown = new Shader("blur.vert", "blur_down.frag");
			shaderUp = new Shader("blur.vert", "blur_up.frag");
		}

		Window window = MinecraftClient.getInstance().getWindow();
		int currentFramebufferWidth = Math.max(1, window.getFramebufferWidth());
		int currentFramebufferHeight = Math.max(1, window.getFramebufferHeight());
		if (firstTick || currentFramebufferWidth != framebufferWidth || currentFramebufferHeight != framebufferHeight) {
			resize();
		}

		SystemSettings setting = SystemSettings.getInstance();
		
		if (this == INGAME_BLUR && setting.isFastBlur()) {
			if (timer.delay(16)) {
				timer.reset();
			} else {
				return;
			}
		}

		int sourceFramebuffer = GL11.glGetInteger(GL30C.GL_FRAMEBUFFER_BINDING);
		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		int sourceWidth = viewport[2];
		int sourceHeight = viewport[3];

		if (sourceWidth <= 0 || sourceHeight <= 0
				|| sourceWidth != currentFramebufferWidth
				|| sourceHeight != currentFramebufferHeight) {
			textureValid = false;
			return;
		}

		// Delay blur for the first couple of frames so we only sample initialized scene content.
		if (warmupFramesRemaining > 0) {
			warmupFramesRemaining--;
			textureValid = false;
			return;
		}
		
		GlStateSnapshot state = GlStateSnapshot.capture();
		try {
			IntDoubleImmutablePair strength = STRENGTHS[(int) (radius - 1)];
			int iterations = strength.leftInt();
			double offset = strength.rightDouble();

			// Blur passes should be deterministic regardless of caller state.
			ShaderHelper.disableDepth();
			GlStateManager._disableScissorTest();
			ShaderHelper.disableBlend();
			GL11.glDepthMask(false);
			GL11.glColorMask(true, true, true, true);

			if (!textureValid) {
				clearFramebuffers();
			}

			PostProcessRenderer.beginRender();
			try {
				copySourceToFbo(sourceFramebuffer, sourceWidth, sourceHeight);
				renderToFbo(fbos[0], sourceFbo.texture, sourceFbo.width, sourceFbo.height, shaderDown, offset);

				for (int i = 0; i < iterations; i++) {
					renderToFbo(fbos[i + 1], fbos[i].texture, fbos[i].width, fbos[i].height, shaderDown, offset);
				}

				for (int i = iterations; i >= 1; i--) {
					renderToFbo(fbos[i - 1], fbos[i].texture, fbos[i].width, fbos[i].height, shaderUp, offset);
				}
			} finally {
				PostProcessRenderer.endRender();
			}

			textureValid = true;
		} finally {
			state.restore();
		}
	}

	public int getTexture() {
		return fbos[0] != null ? fbos[0].texture : 0;
	}

	private void renderToFbo(Framebuffer targetFbo, int sourceText, int sourceWidth, int sourceHeight, Shader shader, double offset) {
		targetFbo.bind();
		targetFbo.setViewport();
		shader.bind();
		ShaderHelper.bindTexture(sourceText);
		shader.set("uTexture", 0);
		shader.set("uHalfTexelSize", .5 / sourceWidth, .5 / sourceHeight);
		shader.set("uOffset", offset);
		PostProcessRenderer.render();
	}

	private void copySourceToFbo(int sourceFramebuffer, int sourceWidth, int sourceHeight) {
		GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, sourceFramebuffer);
		GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, sourceFbo.getId());
		GL30C.glBlitFramebuffer(0, 0, sourceWidth, sourceHeight, 0, 0, sourceFbo.width, sourceFbo.height,
				GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
	}

	private void clearFramebuffers() {
		if (sourceFbo != null) {
			sourceFbo.bind();
			sourceFbo.setViewport();
			GL11.glClearColor(0F, 0F, 0F, 0F);
			GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
		}

		for (Framebuffer fbo : fbos) {
			if (fbo != null) {
				fbo.bind();
				fbo.setViewport();
				GL11.glClearColor(0F, 0F, 0F, 0F);
				GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
			}
		}
	}

}
