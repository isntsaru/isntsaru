package com.soarclient.shader.impl;

import java.nio.ByteBuffer;
import java.util.Arrays;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30C;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.soarclient.logger.SoarLogger;
import com.soarclient.management.mod.impl.settings.SystemSettings;
import com.soarclient.shader.Framebuffer;
import com.soarclient.shader.PostProcessRenderer;
import com.soarclient.shader.Shader;
import com.soarclient.shader.ShaderHelper;
import com.soarclient.utils.TimerUtils;
import com.soarclient.utils.render.GlStateSnapshot;

import it.unimi.dsi.fastutil.ints.IntDoubleImmutablePair;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlBackend;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.util.Window;

public class KawaseBlur {

	private static final boolean DIAGNOSTICS_ENABLED = false;
	private static final String MODE_FRESH_CAPTURE = "fresh-capture";
	private static final String MODE_FROZEN_LAST_GOOD = "frozen-last-good";
	private static final String MODE_PLAIN_FALLBACK = "plain-fallback";

	public static final KawaseBlur GUI_BLUR = new KawaseBlur("GUI");
	public static final KawaseBlur INGAME_BLUR = new KawaseBlur("HUD");

	private static final IntDoubleImmutablePair[] STRENGTHS = new IntDoubleImmutablePair[] {
			IntDoubleImmutablePair.of(1, 1.25), IntDoubleImmutablePair.of(1, 2.25), IntDoubleImmutablePair.of(2, 2.0),
			IntDoubleImmutablePair.of(2, 3.0), IntDoubleImmutablePair.of(2, 4.25), IntDoubleImmutablePair.of(3, 2.5),
			IntDoubleImmutablePair.of(3, 3.25), IntDoubleImmutablePair.of(3, 4.25), IntDoubleImmutablePair.of(3, 5.5),
			IntDoubleImmutablePair.of(4, 3.25), IntDoubleImmutablePair.of(4, 4.0), IntDoubleImmutablePair.of(4, 5.0),
			IntDoubleImmutablePair.of(4, 6.0), IntDoubleImmutablePair.of(4, 7.25), IntDoubleImmutablePair.of(4, 8.25),
			IntDoubleImmutablePair.of(5, 4.5), IntDoubleImmutablePair.of(5, 5.25), IntDoubleImmutablePair.of(5, 6.25),
			IntDoubleImmutablePair.of(5, 7.25), IntDoubleImmutablePair.of(5, 8.5) };

	private static final int WARMUP_FRAMES = 2;
	private static Shader shaderDown;
	private static Shader shaderUp;

	private static final class ViewportScissorState {
		private final int[] viewport;
		private final boolean scissorEnabled;
		private final int[] scissorBox;

		private ViewportScissorState(int[] viewport, boolean scissorEnabled, int[] scissorBox) {
			this.viewport = viewport;
			this.scissorEnabled = scissorEnabled;
			this.scissorBox = scissorBox;
		}
	}

	private final String diagnosticName;
	private final Framebuffer[] fbos = new Framebuffer[6];
	private final TimerUtils timer = new TimerUtils();

	private Framebuffer sourceFbo;
	private Framebuffer displayFbo;
	private boolean firstTick = true;
	private boolean displayValid;
	private boolean captureDirty = true;
	private int framebufferWidth = -1;
	private int framebufferHeight = -1;
	private int warmupFramesRemaining = WARMUP_FRAMES;
	private String lastDiagnosticKey;
	private String lastPresentationKey;
	private String currentDisplayMode = MODE_PLAIN_FALLBACK;
	private long diagnosticSequence;

	private KawaseBlur(String diagnosticName) {
		this.diagnosticName = diagnosticName;
	}

	public void resize() {
		Window window = MinecraftClient.getInstance().getWindow();
		rebuildFramebuffers(Math.max(1, window.getFramebufferWidth()), Math.max(1, window.getFramebufferHeight()),
				false, "resize");
	}

	public void invalidate() {
		clearDisplayAndCapture();
	}

	public void markCaptureDirtyRetainDisplay() {
		captureDirty = true;
		warmupFramesRemaining = WARMUP_FRAMES;

		if (!hasDisplayTexture()) {
			displayValid = false;
		}
		setCurrentDisplayMode(getDisplayMode());
	}

	public void clearDisplayAndCapture() {
		displayValid = false;
		captureDirty = true;
		warmupFramesRemaining = WARMUP_FRAMES;
		setCurrentDisplayMode(MODE_PLAIN_FALLBACK);
	}

	public boolean isTextureReady() {
		return displayValid && hasDisplayTexture();
	}

	public int getTexture() {
		return displayFbo != null ? displayFbo.texture : 0;
	}

	public void logPresentation(boolean blurDrawn, int drawnTexture, int drawWidth, int drawHeight) {
		if (!DIAGNOSTICS_ENABLED) {
			return;
		}

		String mode = blurDrawn ? currentDisplayMode : MODE_PLAIN_FALLBACK;
		String key = diagnosticName + "|present|" + mode + "|" + drawnTexture + "|" + drawWidth + 'x' + drawHeight
				+ "|" + describeFramebuffer(displayFbo) + "|" + describeFramebufferSample(displayFbo);
		if (key.equals(lastPresentationKey)) {
			return;
		}

		lastPresentationKey = key;
		SoarLogger.info("BlurPresent",
				diagnosticName + " mode=" + mode + " drawnTex=" + drawnTexture + " displayTex=" + getTexture()
						+ " match=" + (drawnTexture == getTexture()) + " draw=" + drawWidth + 'x' + drawHeight
						+ " display=" + describeFramebuffer(displayFbo) + " sample="
						+ describeFramebufferSample(displayFbo));
	}

	public void draw(int radius) {
		diagnosticSequence++;
		ensureShaders();

		Window window = MinecraftClient.getInstance().getWindow();
		int currentFramebufferWidth = Math.max(1, window.getFramebufferWidth());
		int currentFramebufferHeight = Math.max(1, window.getFramebufferHeight());
		int sourceTextureId = resolveMainColorTextureId();

		ensureFramebuffers(currentFramebufferWidth, currentFramebufferHeight);
		if (!hasValidWorkingFramebufferChain(currentFramebufferWidth, currentFramebufferHeight)
				|| !hasValidDisplayFramebuffer(currentFramebufferWidth, currentFramebufferHeight)) {
			markCaptureDirtyRetainDisplay();
			logFrameDecision(getDisplayMode(), "framebuffers-unavailable", 0, sourceTextureId, currentFramebufferWidth,
					currentFramebufferHeight);
			return;
		}

		SystemSettings setting = SystemSettings.getInstance();
		if (this == INGAME_BLUR && setting.isFastBlur()) {
			if (timer.delay(16)) {
				timer.reset();
			} else {
				setCurrentDisplayMode(getDisplayMode());
				logFrameDecision(currentDisplayMode, "fast-blur-throttle", 0, sourceTextureId, currentFramebufferWidth,
						currentFramebufferHeight);
				return;
			}
		}

		int sourceFramebuffer = resolveMainFramebufferId();
		if (sourceFramebuffer <= 0) {
			markCaptureDirtyRetainDisplay();
			logFrameDecision(getDisplayMode(), "source-framebuffer-missing", sourceFramebuffer, sourceTextureId,
					currentFramebufferWidth, currentFramebufferHeight);
			return;
		}

		if (sourceTextureId <= 0 || !GL11.glIsTexture(sourceTextureId)) {
			markCaptureDirtyRetainDisplay();
			logFrameDecision(getDisplayMode(), "source-texture-invalid", sourceFramebuffer, sourceTextureId,
					currentFramebufferWidth, currentFramebufferHeight);
			return;
		}

		if (captureDirty && warmupFramesRemaining > 0) {
			warmupFramesRemaining--;
			setCurrentDisplayMode(getDisplayMode());
			logFrameDecision(currentDisplayMode, "capture-warmup", sourceFramebuffer, sourceTextureId,
					currentFramebufferWidth, currentFramebufferHeight);
			return;
		}

		String rejectionReason = null;
		boolean rendered = false;
		ViewportScissorState expectedState = captureViewportScissorState();
		GlStateSnapshot state = GlStateSnapshot.capture();
		try {
			if (!isFramebufferComplete(GL30C.GL_READ_FRAMEBUFFER, sourceFramebuffer)) {
				rejectionReason = "source-incomplete";
			} else if (!isFramebufferComplete(GL30C.GL_DRAW_FRAMEBUFFER, sourceFbo.getId())) {
				rejectionReason = "source-fbo-incomplete";
			} else if (!areWorkingFramebuffersComplete()) {
				rejectionReason = "working-fbo-incomplete";
			} else if (!hasValidWorkingFramebufferChain(currentFramebufferWidth, currentFramebufferHeight)) {
				rejectionReason = "working-fbo-invalid";
			} else {
				IntDoubleImmutablePair strength = resolveStrength(radius);
				int iterations = strength.leftInt();
				double offset = strength.rightDouble();

				ShaderHelper.disableDepth();
				GlStateManager._disableScissorTest();
				ShaderHelper.disableBlend();
				GL11.glDepthMask(false);
				GL11.glColorMask(true, true, true, true);
				clearWorkingFramebuffers();

				PostProcessRenderer.beginRender();
				try {
					copyFramebufferToFbo(sourceFramebuffer, currentFramebufferWidth, currentFramebufferHeight, sourceFbo);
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

				rendered = true;
			}
		} catch (RuntimeException exception) {
			rejectionReason = "capture-exception-" + exception.getClass().getSimpleName();
		} finally {
			state.restore();
		}

		if (!rendered) {
			markCaptureDirtyRetainDisplay();
			logFrameDecision(getDisplayMode(), rejectionReason, sourceFramebuffer, sourceTextureId,
					currentFramebufferWidth, currentFramebufferHeight);
			return;
		}

		if (!isViewportScissorStateRestored(expectedState)) {
			markCaptureDirtyRetainDisplay();
			logFrameDecision(getDisplayMode(), "state-restore-mismatch", sourceFramebuffer, sourceTextureId,
					currentFramebufferWidth, currentFramebufferHeight);
			return;
		}

		if (!commitWorkingBlur(currentFramebufferWidth, currentFramebufferHeight)) {
			markCaptureDirtyRetainDisplay();
			logFrameDecision(getDisplayMode(), "display-commit-failed", sourceFramebuffer, sourceTextureId,
					currentFramebufferWidth, currentFramebufferHeight);
			return;
		}

		captureDirty = false;
		displayValid = hasCurrentDisplayTexture(currentFramebufferWidth, currentFramebufferHeight);
		setCurrentDisplayMode(MODE_FRESH_CAPTURE);
		logFrameDecision(currentDisplayMode, "capture-committed", sourceFramebuffer, sourceTextureId,
				currentFramebufferWidth, currentFramebufferHeight);
	}

	private void ensureShaders() {
		if (shaderDown == null) {
			shaderDown = new Shader("blur.vert", "blur_down.frag");
			shaderUp = new Shader("blur.vert", "blur_up.frag");
		}
	}

	private void ensureFramebuffers(int currentFramebufferWidth, int currentFramebufferHeight) {
		boolean sizeChanged = firstTick || currentFramebufferWidth != framebufferWidth
				|| currentFramebufferHeight != framebufferHeight;
		if (sizeChanged) {
			rebuildFramebuffers(currentFramebufferWidth, currentFramebufferHeight, false, "size-change");
			return;
		}

		boolean displayReady = matchesFramebuffer(displayFbo, currentFramebufferWidth, currentFramebufferHeight);
		boolean workingReady = hasValidWorkingFramebufferChain(currentFramebufferWidth, currentFramebufferHeight);
		if (displayReady && workingReady) {
			return;
		}

		rebuildFramebuffers(currentFramebufferWidth, currentFramebufferHeight, displayReady && displayValid,
				workingReady ? "display-rebuild" : "working-rebuild");
	}

	private void rebuildFramebuffers(int currentFramebufferWidth, int currentFramebufferHeight, boolean preserveDisplay,
			String reason) {
		framebufferWidth = currentFramebufferWidth;
		framebufferHeight = currentFramebufferHeight;

		sourceFbo = recreateFramebuffer(sourceFbo);
		for (int i = 0; i < fbos.length; i++) {
			fbos[i] = recreateFramebuffer(fbos[i], 1 / Math.pow(2, i));
		}

		boolean displayUsable = preserveDisplay && matchesFramebuffer(displayFbo, currentFramebufferWidth,
				currentFramebufferHeight);
		if (!displayUsable) {
			displayFbo = recreateFramebuffer(displayFbo);
			displayValid = false;
		}

		firstTick = false;
		captureDirty = true;
		warmupFramesRemaining = WARMUP_FRAMES;
		setCurrentDisplayMode(getDisplayMode());
		logFrameDecision(currentDisplayMode, reason, 0, resolveMainColorTextureId(), currentFramebufferWidth,
				currentFramebufferHeight);
	}

	private Framebuffer recreateFramebuffer(Framebuffer framebuffer) {
		return recreateFramebuffer(framebuffer, 1);
	}

	private Framebuffer recreateFramebuffer(Framebuffer framebuffer, double sizeMulti) {
		if (framebuffer != null && Math.abs(framebuffer.sizeMulti - sizeMulti) < 0.0001D) {
			framebuffer.resize();
			return framebuffer;
		}
		return new Framebuffer(sizeMulti);
	}

	private IntDoubleImmutablePair resolveStrength(int radius) {
		int strengthIndex = Math.max(0, Math.min(STRENGTHS.length - 1, radius - 1));
		return STRENGTHS[strengthIndex];
	}

	private void renderToFbo(Framebuffer targetFbo, int sourceTexture, int sourceWidth, int sourceHeight,
			Shader shader, double offset) {
		targetFbo.bind();
		targetFbo.setViewport();
		shader.bind();
		ShaderHelper.bindTexture(sourceTexture);
		shader.set("uTexture", 0);
		shader.set("uHalfTexelSize", .5 / sourceWidth, .5 / sourceHeight);
		shader.set("uOffset", offset);
		PostProcessRenderer.render();
	}

	private boolean commitWorkingBlur(int currentFramebufferWidth, int currentFramebufferHeight) {
		if (!hasValidDisplayFramebuffer(currentFramebufferWidth, currentFramebufferHeight)) {
			return false;
		}

		ViewportScissorState expectedState = captureViewportScissorState();
		GlStateSnapshot state = GlStateSnapshot.capture();
		try {
			if (!isFramebufferComplete(GL30C.GL_READ_FRAMEBUFFER, fbos[0].getId())
					|| !isFramebufferComplete(GL30C.GL_DRAW_FRAMEBUFFER, displayFbo.getId())) {
				return false;
			}

			copyFramebufferToFbo(fbos[0].getId(), fbos[0].width, fbos[0].height, displayFbo);
		} finally {
			state.restore();
		}

		return isViewportScissorStateRestored(expectedState)
				&& matchesFramebuffer(displayFbo, currentFramebufferWidth, currentFramebufferHeight);
	}

	private void copyFramebufferToFbo(int sourceFramebuffer, int sourceWidth, int sourceHeight, Framebuffer targetFbo) {
		int previousReadFramebuffer = GL11.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int previousDrawFramebuffer = GL11.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int previousReadBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
		int previousDrawBuffer = GL11.glGetInteger(GL11.GL_DRAW_BUFFER);
		try {
			GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, sourceFramebuffer);
			GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, targetFbo.getId());
			GL11.glReadBuffer(GL30C.GL_COLOR_ATTACHMENT0);
			GL11.glDrawBuffer(GL30C.GL_COLOR_ATTACHMENT0);
			GL30C.glBlitFramebuffer(0, 0, sourceWidth, sourceHeight, 0, 0, targetFbo.width, targetFbo.height,
					GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
		} finally {
			GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, previousReadFramebuffer);
			GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, previousDrawFramebuffer);
			GL11.glReadBuffer(previousReadBuffer);
			GL11.glDrawBuffer(previousDrawBuffer);
		}
	}

	private boolean hasValidDisplayFramebuffer(int currentFramebufferWidth, int currentFramebufferHeight) {
		return matchesFramebuffer(displayFbo, currentFramebufferWidth, currentFramebufferHeight);
	}

	private boolean hasDisplayTexture() {
		return displayFbo != null && displayFbo.getId() > 0 && GL30C.glIsFramebuffer(displayFbo.getId())
				&& displayFbo.texture > 0 && GL11.glIsTexture(displayFbo.texture);
	}

	private boolean hasCurrentDisplayTexture(int currentFramebufferWidth, int currentFramebufferHeight) {
		return hasDisplayTexture() && framebufferWidth == currentFramebufferWidth
				&& framebufferHeight == currentFramebufferHeight;
	}

	private boolean hasValidWorkingFramebufferChain(int sourceWidth, int sourceHeight) {
		if (!matchesFramebuffer(sourceFbo, sourceWidth, sourceHeight)) {
			return false;
		}

		for (Framebuffer fbo : fbos) {
			if (fbo == null) {
				return false;
			}

			int expectedWidth = Math.max(1, (int) (sourceWidth * fbo.sizeMulti));
			int expectedHeight = Math.max(1, (int) (sourceHeight * fbo.sizeMulti));
			if (!matchesFramebuffer(fbo, expectedWidth, expectedHeight)) {
				return false;
			}
		}

		return true;
	}

	private boolean matchesFramebuffer(Framebuffer framebuffer, int expectedWidth, int expectedHeight) {
		return framebuffer != null && framebuffer.getId() > 0 && GL30C.glIsFramebuffer(framebuffer.getId())
				&& framebuffer.width == expectedWidth && framebuffer.height == expectedHeight && framebuffer.texture > 0
				&& GL11.glIsTexture(framebuffer.texture);
	}

	private boolean areWorkingFramebuffersComplete() {
		if (sourceFbo == null || !isFramebufferComplete(GL30C.GL_DRAW_FRAMEBUFFER, sourceFbo.getId())) {
			return false;
		}

		for (Framebuffer fbo : fbos) {
			if (fbo == null || !isFramebufferComplete(GL30C.GL_DRAW_FRAMEBUFFER, fbo.getId())) {
				return false;
			}
		}

		return displayFbo != null && isFramebufferComplete(GL30C.GL_DRAW_FRAMEBUFFER, displayFbo.getId());
	}

	private boolean isFramebufferComplete(int target, int framebufferId) {
		if (framebufferId <= 0) {
			return false;
		}

		GlStateManager._glBindFramebuffer(target, framebufferId);
		return GL30C.glCheckFramebufferStatus(target) == GL30C.GL_FRAMEBUFFER_COMPLETE;
	}

	private void clearWorkingFramebuffers() {
		clearFramebuffer(sourceFbo);
		for (Framebuffer fbo : fbos) {
			clearFramebuffer(fbo);
		}
	}

	private void clearFramebuffer(Framebuffer framebuffer) {
		if (framebuffer == null) {
			return;
		}

		framebuffer.bind();
		framebuffer.setViewport();
		GL11.glClearColor(0F, 0F, 0F, 0F);
		GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
	}


	private ViewportScissorState captureViewportScissorState() {
		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		int[] scissorBox = new int[4];
		GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
		return new ViewportScissorState(viewport, scissorEnabled, scissorBox);
	}

	private boolean isViewportScissorStateRestored(ViewportScissorState expectedState) {
		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		if (!Arrays.equals(expectedState.viewport, viewport)) {
			return false;
		}

		boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
		if (expectedState.scissorEnabled != scissorEnabled) {
			return false;
		}

		if (expectedState.scissorEnabled) {
			int[] scissorBox = new int[4];
			GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
			return Arrays.equals(expectedState.scissorBox, scissorBox);
		}

		return true;
	}

	private String getDisplayMode() {
		return displayValid ? MODE_FROZEN_LAST_GOOD : MODE_PLAIN_FALLBACK;
	}

	private void setCurrentDisplayMode(String renderMode) {
		currentDisplayMode = renderMode;
	}

	private void logFrameDecision(String renderMode, String reason, int sourceFramebuffer, int sourceTextureId,
			int sourceWidth, int sourceHeight) {
		setCurrentDisplayMode(renderMode);
		if (!DIAGNOSTICS_ENABLED) {
			return;
		}

		String sourceSample = describeFramebufferSample(sourceFramebuffer, sourceWidth, sourceHeight);
		String workingSample = describeFramebufferSample(fbos[0]);
		String displaySample = describeFramebufferSample(displayFbo);
		String captureState = describeCaptureState();
		String diagnosticKey = diagnosticName + '|' + diagnosticSequence + '|' + renderMode + '|' + reason + '|'
				+ sourceFramebuffer + '|' + sourceTextureId + '|' + sourceWidth + 'x' + sourceHeight + '|'
				+ describeFramebuffer(fbos[0]) + '|' + describeFramebuffer(displayFbo) + '|' + sourceSample + '|'
				+ workingSample + '|' + displaySample + '|' + captureState;
		if (diagnosticKey.equals(lastDiagnosticKey)) {
			return;
		}

		lastDiagnosticKey = diagnosticKey;
		SoarLogger.info("Blur", diagnosticName + " seq=" + diagnosticSequence + " mode=" + renderMode + " reason="
				+ reason + " sourceFb=" + sourceFramebuffer + " sourceTex=" + sourceTextureId + " source="
				+ sourceWidth + 'x' + sourceHeight + " working=" + describeFramebuffer(fbos[0]) + " display="
				+ describeFramebuffer(displayFbo) + " sourceSample=" + sourceSample + " workingSample=" + workingSample
				+ " displaySample=" + displaySample + " captureState=" + captureState + " captureDirty="
				+ captureDirty + " displayValid=" + displayValid);
	}

	private String describeCaptureState() {
		int boundDrawFramebuffer = GL11.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
		int boundReadFramebuffer = GL11.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int drawBuffer = GL11.glGetInteger(GL11.GL_DRAW_BUFFER);
		int readBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
		int[] viewport = new int[4];
		GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
		return boundDrawFramebuffer + "/" + boundReadFramebuffer + " drawBuffer=" + drawBuffer + " readBuffer="
				+ readBuffer + " viewport=" + viewport[0] + ',' + viewport[1] + ',' + viewport[2] + ','
				+ viewport[3];
	}

	private String describeFramebuffer(Framebuffer framebuffer) {
		if (framebuffer == null) {
			return "missing";
		}

		return framebuffer.getId() + ":" + framebuffer.width + "x" + framebuffer.height + "#" + framebuffer.texture;
	}

	private String describeFramebufferSample(Framebuffer framebuffer) {
		if (framebuffer == null) {
			return "na";
		}
		return describeFramebufferSample(framebuffer.getId(), framebuffer.width, framebuffer.height);
	}

	private String describeFramebufferSample(int framebufferId, int width, int height) {
		if (!DIAGNOSTICS_ENABLED || framebufferId <= 0 || width <= 0 || height <= 0) {
			return "na";
		}

		int previousReadFramebuffer = GL11.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
		int previousReadBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
		try {
			GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, framebufferId);
			GL11.glReadBuffer(GL30C.GL_COLOR_ATTACHMENT0);
			String center = readPixel(width / 2, height / 2);
			String quarter = readPixel(Math.max(0, Math.min(width - 1, width / 4)),
					Math.max(0, Math.min(height - 1, height / 4)));
			String far = readPixel(Math.max(0, Math.min(width - 1, (width * 3) / 4)),
					Math.max(0, Math.min(height - 1, (height * 3) / 4)));
			return center + ',' + quarter + ',' + far;
		} catch (RuntimeException exception) {
			return "sample-failed-" + exception.getClass().getSimpleName();
		} finally {
			GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, previousReadFramebuffer);
			GL11.glReadBuffer(previousReadBuffer);
		}
	}

	private String readPixel(int x, int y) {
		ByteBuffer pixel = BufferUtils.createByteBuffer(4);
		GL11.glReadPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel);
		int red = Byte.toUnsignedInt(pixel.get(0));
		int green = Byte.toUnsignedInt(pixel.get(1));
		int blue = Byte.toUnsignedInt(pixel.get(2));
		int alpha = Byte.toUnsignedInt(pixel.get(3));
		return red + "/" + green + "/" + blue + "/" + alpha;
	}

	private int resolveMainFramebufferId() {
		var framebuffer = MinecraftClient.getInstance().getFramebuffer();
		if (framebuffer.getColorAttachment() instanceof GlTexture colorTexture
				&& RenderSystem.getDevice() instanceof GlBackend backend) {
			return colorTexture.getOrCreateFramebuffer(backend.getBufferManager(), framebuffer.getDepthAttachment());
		}

		return 0;
	}

	private int resolveMainColorTextureId() {
		var framebuffer = MinecraftClient.getInstance().getFramebuffer();
		if (framebuffer.getColorAttachment() instanceof GlTexture colorTexture) {
			return colorTexture.getGlId();
		}
		return 0;
	}
}
