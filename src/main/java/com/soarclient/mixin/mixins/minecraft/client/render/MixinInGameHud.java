package com.soarclient.mixin.mixins.minecraft.client.render;

import com.soarclient.Soar;
import com.soarclient.event.EventBus;
import com.soarclient.event.client.RenderGameOverlayEvent;
import com.soarclient.event.client.RenderHotbarEvent;
import com.soarclient.event.impl.Render3DEvent;
import com.soarclient.management.mod.impl.hud.ModernHotBarMod;
import com.soarclient.management.mod.impl.hud.PotionStatusMod;
import com.soarclient.management.mod.impl.player.OldAnimationsMod;
import com.soarclient.utils.render.GlStateSnapshot;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class MixinInGameHud {

    /**
     * Overrides the vanilla heart rendering method to support old animation mod features.
     * When the old animations mod is enabled and heart flashing is disabled, it will override the vanilla flashing logic.
     * @reason To provide customizable heart rendering behavior for old animation preferences
     * @param context The drawing context
     * @param type The type of heart to render
     * @param x The x coordinate to render at
     * @param y The y coordinate to render at
     * @param hardcore Whether in hardcore mode
     * @param blinking Whether the heart should blink (vanilla logic)
     * @param half Whether to render half a heart
     * @author EldoDebug
     */
    @Overwrite
    private void drawHeart(DrawContext context, InGameHud.HeartType type, int x, int y, boolean hardcore, boolean blinking, boolean half) {
        OldAnimationsMod mod = OldAnimationsMod.getInstance();
        context.drawGuiTexture(RenderPipelines.GUI_TEXTURED,
            type.getTexture(hardcore, half, (!mod.isEnabled() || !mod.isDisableHeartFlash()) && blinking),
            x, y, 9, 9);
    }

    @Inject(method = "renderMainHud", at = @At("TAIL"))
    private void renderMainHud(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        float tickProgress = tickCounter.getTickProgress(false);
        runWithRestoredGlState(() -> EventBus.getInstance().post(new Render3DEvent(tickProgress, context)));
        runWithRestoredGlState(() -> EventBus.getInstance().post(new RenderGameOverlayEvent(context)));
    }

    @Inject(method = "renderStatusEffectOverlay", at = @At("HEAD"), cancellable = true)
    private void onRenderStatusEffectOverlay(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        PotionStatusMod mod = PotionStatusMod.getInstance();
        if (mod != null && mod.shouldDisableVanillaDisplay()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true)
    private void onRenderHotbar(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        RenderHotbarEvent event = new RenderHotbarEvent(context, tickCounter.getTickProgress(false));
        runWithRestoredGlState(() -> EventBus.getInstance().post(event));
        if (event.isCancelled()) {
            ci.cancel();
        }
    }

    private static void runWithRestoredGlState(Runnable action) {
        GlStateSnapshot state = GlStateSnapshot.capture();
        try {
            action.run();
        } finally {
            state.restore();
        }
    }

    @Inject(method = "renderStatusBars", at = @At("HEAD"), cancellable = true)
    private void onRenderStatusBars(DrawContext context, CallbackInfo ci) {
        ModernHotBarMod mod = Soar.getInstance().getModManager().getMod(ModernHotBarMod.class);
        if (mod != null && mod.isEnabled()) {
            ci.cancel();
        }
    }
}