package com.soarclient.mixin.mixins.minecraft.client.render;

import com.soarclient.Soar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.soarclient.event.EventBus;
import com.soarclient.event.client.RenderSkiaEvent;
import com.soarclient.event.client.RenderSkiaPostEvent;
import com.soarclient.management.mod.impl.player.ZoomMod;
import com.soarclient.management.mod.impl.settings.HUDModSettings;
import com.soarclient.management.mod.impl.settings.ModMenuSettings;
import com.soarclient.shader.impl.KawaseBlur;
import com.soarclient.skia.Skia;
import com.soarclient.skia.context.SkiaContext;
import com.soarclient.utils.render.RenderStateDiagnostics;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;

@Mixin(GameRenderer.class)
public class MixinGameRenderer {

    @Inject(method = "render", at = @At("HEAD"))
    private void logWorldResumeFrameStart(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen == null && client.world != null && client.player != null) {
            RenderStateDiagnostics.logPendingWorldResume("frame-start");
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V", shift = At.Shift.BEFORE))
    public void render(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean overlayActive = client.getOverlay() != null;
        boolean worldRenderingAvailable = !overlayActive && client.world != null && client.player != null;
        boolean gameplayHudActive = worldRenderingAvailable && client.currentScreen == null;
        HUDModSettings hudSettings = HUDModSettings.getInstance();

        if (hudSettings != null && hudSettings.getBlurSetting().isEnabled() && gameplayHudActive) {
            KawaseBlur.INGAME_BLUR.draw((int) hudSettings.getBlurIntensitySetting().getValue());
        } else if (worldRenderingAvailable) {
            KawaseBlur.INGAME_BLUR.markCaptureDirtyRetainDisplay();
        } else {
            KawaseBlur.INGAME_BLUR.clearDisplayAndCapture();
        }

        if (gameplayHudActive) {
            SkiaContext.draw((context) -> {
                Skia.save();
                Skia.scale((float) client.getWindow().getScaleFactor());
                EventBus.getInstance().post(new RenderSkiaEvent());
                Skia.restore();
            });
        }
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/InGameHud;render(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/client/render/RenderTickCounter;)V", shift = At.Shift.AFTER))
    public void renderGuiBlur(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        boolean overlayActive = client.getOverlay() != null;
        boolean worldRenderingAvailable = !overlayActive && client.world != null && client.player != null;
        boolean gameplayHudActive = worldRenderingAvailable && client.currentScreen == null;
        boolean guiScreenActive = worldRenderingAvailable && client.currentScreen != null;
        ModMenuSettings modMenuSettings = ModMenuSettings.getInstance();

        if (modMenuSettings != null && modMenuSettings.getBlurSetting().isEnabled() && guiScreenActive) {
            KawaseBlur.GUI_BLUR.draw((int) modMenuSettings.getBlurIntensitySetting().getValue());
        } else if (worldRenderingAvailable) {
            KawaseBlur.GUI_BLUR.markCaptureDirtyRetainDisplay();
        } else {
            KawaseBlur.GUI_BLUR.clearDisplayAndCapture();
        }

        if (gameplayHudActive) {
            SkiaContext.draw((context) -> {
                Skia.save();
                Skia.scale((float) client.getWindow().getScaleFactor());
                EventBus.getInstance().post(new RenderSkiaPostEvent());
                Skia.restore();
            });
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void logWorldResumeFrameEnd(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!Soar.getInstance().isStarted()) {
            Soar.getInstance().start();
        }

        if (client.currentScreen == null && client.world != null && client.player != null) {
            RenderStateDiagnostics.logPendingWorldResume("frame-end");
        }
    }

    @Inject(method = "getFov", at = @At(value = "RETURN", ordinal = 1), cancellable = true)
    private void getFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
        if (ZoomMod.getInstance().isEnabled()) {
            float value = cir.getReturnValue();
            value = ZoomMod.getInstance().getFov(value);
            cir.setReturnValue(value);
        }
    }
}
