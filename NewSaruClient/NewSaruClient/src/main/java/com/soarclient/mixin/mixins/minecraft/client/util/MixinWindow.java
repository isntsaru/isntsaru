package com.soarclient.mixin.mixins.minecraft.client.util;

import com.soarclient.shader.impl.KawaseBlur;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.soarclient.skia.context.SkiaContext;

import net.minecraft.client.util.Window;

@Mixin(Window.class)
public class MixinWindow {

	@Inject(method = "onFramebufferSizeChanged", at = @At("RETURN"))
	private void onFramebufferSizeChanged(long window, int width, int height, CallbackInfo ci) {
		if (width <= 0 || height <= 0) {
			return;
		}

		SkiaContext.createSurface(width, height);
		KawaseBlur.GUI_BLUR.resize();
		KawaseBlur.INGAME_BLUR.resize();
	}
}
