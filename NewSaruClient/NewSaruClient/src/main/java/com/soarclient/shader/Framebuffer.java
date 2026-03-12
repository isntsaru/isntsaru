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
import org.lwjgl.opengl.GL30C;

import com.mojang.blaze3d.opengl.GlStateManager;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

public class Framebuffer {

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

		if (GL30C.glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL30C.GL_FRAMEBUFFER_COMPLETE) {
			throw new IllegalStateException("Failed to create blur framebuffer: " + GL30C.glCheckFramebufferStatus(GL_FRAMEBUFFER));
		}

		GL11.glClearColor(0F, 0F, 0F, 0F);
		GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

		unbind();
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
		GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);

		Window window = MinecraftClient.getInstance().getWindow();
		ShaderHelper.viewport(0, 0, window.getFramebufferWidth(), window.getFramebufferHeight());
	}

	public void resize() {
		GlStateManager._glDeleteFramebuffers(id);
		GlStateManager._deleteTexture(texture);

		init();
	}
}
