package org.mesdag.particlestorm.mixin.integration.geckolib;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.Logger;
import org.mesdag.particlestorm.api.geckolib.GeckoLibHelper;
import org.mesdag.particlestorm.mixed.IPSAnimationController;
import org.mesdag.particlestorm.mixed.IPSGeoBone;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.keyframe.event.data.ParticleKeyframeData;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.json.raw.LocatorValue;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@Pseudo
@Mixin(targets = "software.bernie.geckolib.animation.AnimationController", remap = false)
public abstract class AnimationControllerMixin<T extends GeoAnimatable> implements IPSAnimationController {
    @Shadow
    @Final
    protected T animatable;
    @Shadow
    protected AnimationController.State animationState;

    @Unique
    private List<GeoBone> particlestorm$bonesWhichHasLocators;
    @Unique
    private int particlestorm$reloadGeneration;

    /// 重载后 [GeoBone] 来自已被替换的 [software.bernie.geckolib.cache.object.BakedGeoModel]，必须丢弃。
    /// 惰性失效而不是在 `<init>` 里注册回调：注册的 lambda 会强引用本控制器及其 `animatable`，
    /// 静态列表无法移除，等于泄漏所有创建过的实体 / 方块实体。
    @Unique
    private void particlestorm$invalidateIfReloaded() {
        int generation = GeckoLibHelper.getReloadGeneration();
        if (particlestorm$reloadGeneration != generation) {
            this.particlestorm$reloadGeneration = generation;
            this.particlestorm$bonesWhichHasLocators = null;
        }
    }

    @Override
    public List<GeoBone> particlestorm$getBonesWhichHasLocators() {
        particlestorm$invalidateIfReloaded();
        return Objects.requireNonNullElse(particlestorm$bonesWhichHasLocators, List.of());
    }

    @WrapWithCondition(method = "processCurrentAnimation", at = @At(value = "INVOKE", target = "Lorg/apache/logging/log4j/Logger;log(Lorg/apache/logging/log4j/Level;Ljava/lang/String;)V", ordinal = 1))
    private boolean processParticleEffect(Logger instance, Level level, String s, @Local(name = "keyframeData") ParticleKeyframeData keyframeData) {
        return GeckoLibHelper.processParticleEffect(animatable, (AnimationController<?>) (Object) this, keyframeData);
    }

    @Inject(method = "resetEventKeyFrames", at = @At("HEAD"))
    private void removeEmitters(CallbackInfo ci) {
        if (!particlestorm$getBonesWhichHasLocators().isEmpty()) {
            GeckoLibHelper.removeEmittersWhenAnimationChange(animationState, animatable.getAnimatableInstanceCache());
        }
    }

    @Inject(method = "process", at = @At("HEAD"))
    private void fillLocators(CallbackInfo ci, @Local(argsOnly = true, ordinal = 0) Map<String, GeoBone> bones) {
        particlestorm$invalidateIfReloaded();
        if (particlestorm$bonesWhichHasLocators == null) {
            this.particlestorm$bonesWhichHasLocators = bones.values().stream().filter(bone -> {
                Map<String, LocatorValue> locators = IPSGeoBone.of(bone).particlestorm$getLocators();
                return locators != null && !locators.isEmpty();
            }).toList();
        }
    }
}
