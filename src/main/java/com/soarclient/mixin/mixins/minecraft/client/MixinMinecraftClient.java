package com.soarclient.mixin.mixins.minecraft.client;

import java.io.File;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.soarclient.Soar;
import com.soarclient.event.EventBus;
import com.soarclient.event.client.ClientTickEvent;
import com.soarclient.event.client.GameLoopEvent;
import com.soarclient.gui.api.SimpleSoarGui;
import com.soarclient.gui.overlay.SoarSplashOverlay;
import com.soarclient.management.config.ConfigType;
import com.soarclient.management.mod.impl.player.HitDelayFixMod;
import com.soarclient.management.mod.impl.player.OldAnimationsMod;
import com.soarclient.mixin.mixins.minecraft.client.gui.SplashOverlayAccessor;
import com.soarclient.mixin.interfaces.IMixinLivingEntity;
import com.soarclient.mixin.interfaces.IMixinMinecraftClient;
import com.soarclient.shader.impl.KawaseBlur;
import com.soarclient.skia.Skia;
import com.soarclient.skia.context.SkiaContext;
import com.soarclient.utils.render.RenderStateDiagnostics;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.RunArgs;
import net.minecraft.client.gui.screen.Overlay;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.util.Window;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.hit.HitResult.Type;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

@Mixin(value = MinecraftClient.class, priority = 300)
public abstract class MixinMinecraftClient implements IMixinMinecraftClient {

    @Shadow
    @Final
    private Window window;

    @Shadow
    public int attackCooldown;

    @Shadow
    public ClientPlayerInteractionManager interactionManager;

    @Final
    @Shadow
    public ParticleManager particleManager;

    @Shadow
    public GameOptions options;

    @Shadow
    public HitResult crosshairTarget;

    @Shadow
    public ClientWorld world;

    @Shadow
    public ClientPlayerEntity player;

    @Shadow
    private Overlay overlay;

    @Shadow
    public abstract String getWindowTitle();

    @Unique
    private File assetDir;

    @Inject(method = "<init>(Lnet/minecraft/client/RunArgs;)V", at = @At("TAIL"))
    public void onInit(RunArgs args, CallbackInfo ci) {
        assetDir = args.directories.assetDir;
    }

    @Inject(method = "stop", at = @At("HEAD"))
    public void onStop(CallbackInfo ci) {
        if (Soar.getInstance().isStarted()) {
            Soar.getInstance().getConfigManager().save(ConfigType.MOD);
        }
    }

    @Inject(method = "handleBlockBreaking", at = @At("HEAD"), cancellable = true)
    private void handleBlockBreaking(boolean breaking, CallbackInfo ci) {

        if (OldAnimationsMod.getInstance().isEnabled() && OldAnimationsMod.getInstance().isOldBreaking()) {
            if (this.options.attackKey.isPressed() && this.options.useKey.isPressed()) {

                if (breaking && this.crosshairTarget != null && this.crosshairTarget.getType() == Type.BLOCK) {

                    BlockHitResult blockHitResult = (BlockHitResult) this.crosshairTarget;
                    BlockPos blockPos = blockHitResult.getBlockPos();

                    if (!this.world.getBlockState(blockPos).isAir()) {
                        Direction direction = blockHitResult.getSide();
                        this.particleManager.addBlockBreakingParticles(blockPos, direction);
                        ((IMixinLivingEntity) player).fakeSwingHand(Hand.MAIN_HAND);
                    }
                }
            }
        }
    }

    @Inject(method = "doAttack", at = @At("HEAD"))
    private void onHitDelayFix(CallbackInfoReturnable<Boolean> cir) {
        if (HitDelayFixMod.getInstance().isEnabled()) {
            attackCooldown = 0;
        }
    }

    @Overwrite
    public void updateWindowTitle() {
        this.window.setTitle(Soar.getInstance().getName() + " Client v" + Soar.getInstance().getVersion() + " for "
                + getWindowTitle());
    }

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void onSetScreen(Screen screen, CallbackInfo ci) {
        Skia.invalidateTextureCache();
        SkiaContext.invalidateSurface();

        MinecraftClient client = MinecraftClient.getInstance();
        Screen previousScreen = client.currentScreen;
        boolean previousWasSoarManaged = isSoarManagedScreen(previousScreen);
        boolean nextIsSoarManaged = isSoarManagedScreen(screen);
        boolean resumingWorldFromSoarGui = previousWasSoarManaged && screen == null;
        if (previousWasSoarManaged || nextIsSoarManaged || resumingWorldFromSoarGui) {
            RenderStateDiagnostics.onSetScreen(describeScreen(previousScreen), describeScreen(screen),
                    resumingWorldFromSoarGui);
        }

        boolean worldRenderingAvailable = client.getOverlay() == null && client.world != null && client.player != null;
        KawaseBlur.GUI_BLUR.clearDisplayAndCapture();
        if (worldRenderingAvailable) {
            KawaseBlur.INGAME_BLUR.markCaptureDirtyRetainDisplay();
        } else {
            KawaseBlur.INGAME_BLUR.clearDisplayAndCapture();
        }
    }

    @Inject(method = "setOverlay", at = @At("HEAD"), cancellable = true)
    private void onSetOverlay(Overlay overlay, CallbackInfo ci) {
        if (overlay instanceof SplashOverlay splashOverlay && !(overlay instanceof SoarSplashOverlay)) {
            SplashOverlayAccessor accessor = (SplashOverlayAccessor) splashOverlay;
            this.overlay = new SoarSplashOverlay((MinecraftClient) (Object) this, accessor.soar$getReload(),
                accessor.soar$getExceptionHandler(), accessor.soar$isReloading());
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    public void onClientTick(CallbackInfo ci) {
        EventBus.getInstance().post(new ClientTickEvent());
    }

    @Inject(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MinecraftClient;printCrashReport()V"))
    public void onGameLoop(CallbackInfo ci) {
        EventBus.getInstance().post(new GameLoopEvent());
    }

    @Inject(method = "onResolutionChanged", at = @At("TAIL"))
    public void onResolutionChanged(CallbackInfo info) {
        Skia.invalidateTextureCache();
        SkiaContext.invalidateSurface();
        SkiaContext.createSurface(window.getFramebufferWidth(), window.getFramebufferHeight());
        KawaseBlur.GUI_BLUR.resize();
        KawaseBlur.INGAME_BLUR.resize();
    }

    @Override
    public File getAssetDir() {
        return this.assetDir;
    }

    @Unique
    private static boolean isSoarManagedScreen(Screen screen) {
        return screen != null && screen.getClass().getEnclosingClass() == SimpleSoarGui.class;
    }

    @Unique
    private static String describeScreen(Screen screen) {
        return screen == null ? "null" : screen.getClass().getSimpleName();
    }
}

