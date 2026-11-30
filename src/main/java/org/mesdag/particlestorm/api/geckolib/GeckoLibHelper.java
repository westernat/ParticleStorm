package org.mesdag.particlestorm.api.geckolib;

import com.mojang.datafixers.DSL;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoader;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4x3f;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.api.ParticleEmitterAttachable;
import org.mesdag.particlestorm.data.molang.MolangExp;
import org.mesdag.particlestorm.mixed.IPSAnimatableInstanceCache;
import org.mesdag.particlestorm.mixed.IPSAnimationController;
import org.mesdag.particlestorm.mixed.IPSGeoBone;
import org.mesdag.particlestorm.mixed.IPSParticleKeyframeData;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.keyframe.event.data.ParticleKeyframeData;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.loading.json.raw.LocatorValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class GeckoLibHelper {
    static DeferredHolder<BlockEntityType<?>, BlockEntityType<TestBlock.Entity>> TEST_ENTITY;

    public static void registerStuffs(IEventBus bus) {
        DeferredRegister<Block> BLOCK = DeferredRegister.create(Registries.BLOCK, ParticleStorm.MODID);
        DeferredRegister<BlockEntityType<?>> ENTITY = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ParticleStorm.MODID);
        DeferredHolder<Block, Block> TEST = BLOCK.register("test_block", TestBlock::new);
        TEST_ENTITY = ENTITY.register("test_entity", () -> BlockEntityType.Builder.of(TestBlock.Entity::new, TEST.get()).build(DSL.remainderType()));
        BLOCK.register(bus);
        ENTITY.register(bus);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TEST_ENTITY.get(), ExampleBlockEntityRenderer::new);
        event.registerEntityRenderer(EntityType.CREEPER, ReplacedCreeperRenderer::new);
    }

    public static void postEvent() {
        ModLoader.postEvent(new RegisterLocatorPreTransformerEvent());
    }

    /// @return true means failed to add emitter
    public static boolean processParticleEffect(@Nullable GeoAnimatable animatable, AnimationController<?> controller, ParticleKeyframeData keyframeData) {
        List<GeoBone> bones = IPSAnimationController.of(controller).particlestorm$getBonesWhichHasLocators();
        if (bones.isEmpty()) return true;

        IPSParticleKeyframeData iData = IPSParticleKeyframeData.of(keyframeData);
        ParticleEmitterAttachable attachable;
        Object obj = animatable;
        if (animatable instanceof WithCurrentEntity wit) {
            Entity entity = wit.getCurrentEntity();
            if (entity != null) {
                obj = entity;
            }
        }
        if (obj instanceof ParticleEmitterAttachable att) {
            attachable = att;
            if (att.getLevel() == null || att.isDiscarded()) return true;
        } else {
            return true;
        }
        ResourceLocation particle = iData.particlestorm$getParticle();
        MolangExp expression = iData.particlestorm$getExpression(attachable.getVariableTable());
        IPSAnimatableInstanceCache cache = IPSAnimatableInstanceCache.of(animatable.getAnimatableInstanceCache());
        for (GeoBone bone : bones) {
            String sl = keyframeData.getLocator();
            if (sl.isEmpty()) {
                MolangParticleEngine.attachTo(att, particle, expression);
                continue;
            }
            LocatorValue locator = IPSGeoBone.of(bone).particlestorm$getLocators().get(sl);
            if (locator == null) continue;
            Object2ObjectMap<LocatorValue, IntList> ids = cache.particlestorm$getCachedId();
            IntList integers = ids.computeIfAbsent(locator, l -> new IntArrayList());
            // 缓存列表是按 locator 存的，但一个 locator 可以同时承载多个不同的 particle
            // （一个关键帧可以有多个 particle_effects，GeckoLib 会逐个调用本方法）。
            // 这里只做两件事：清掉已经失效的 id（否则列表会无限增长，最终把渲染线程卡死），
            // 以及确认「当前 particle」是否已有存活的 emitter；没有才新建。
            // 上一轮 cycle 的 emitter 由 removeEmittersWhenAnimationChange 在 resetEventKeyFrames
            // 时统一清掉，所以每次关键帧触发都会从头播放，不会复用上一轮。
            boolean hasValid = false;
            for (int i = integers.size() - 1; i >= 0; i--) {
                int id = integers.getInt(i);
                ParticleEmitter current = MolangParticleEngine._getEmitter(id);
                if (current == null || current.isRemoved()) {
                    integers.removeInt(i);
                } else if (particle.equals(current.particleId)) {
                    hasValid = true;
                }
            }
            if (!hasValid) {
                createNeoOne(attachable, particle, expression, integers, locator, cache);
            }
        }
        return false;
    }

    private static void createNeoOne(ParticleEmitterAttachable attachable, ResourceLocation particle, MolangExp expression, IntList integers, LocatorValue locator, IPSAnimatableInstanceCache cache) {
        ParticleEmitter emitter = new ParticleEmitter(attachable.getLevel(), attachable.getPos(), particle, expression);
        MolangParticleEngine._addEmitter(emitter);
        integers.add(emitter.id);
        emitter.attach(attachable);
        if (cache.particlestorm$getLocatorState(locator) == null) {
            cache.particlestorm$createLocatorState(locator);
        }
    }

    public static void setCurrentEntity(GeoAnimatable animatable, @Nullable Entity entity) {
        if (animatable instanceof WithCurrentEntity withCurrentEntity) {
            withCurrentEntity.setCurrentEntity(entity);
        }
    }

    /// 动画切换、循环重播、停止时都会经过 [AnimationController#resetEventKeyFrames]，
    /// 此时上一轮关键帧缓存的 emitter 必须全部清掉，否则下一轮关键帧会复用旧 emitter，
    /// 表现为 locator 上还在播上一轮的粒子。
    ///
    /// 注意：循环重播时 `animationState` 仍然是 `RUNNING`（不是 `TRANSITIONING`），
    /// 所以不能只在 `TRANSITIONING` 时清。
    public static void removeEmittersWhenAnimationChange(AnimationController.State state, AnimatableInstanceCache cache) {
        Object2ObjectMap<LocatorValue, IntList> ids = IPSAnimatableInstanceCache.of(cache).particlestorm$getCachedId();
        if (ids.isEmpty()) return;
        for (IntList integers : ids.values()) {
            IntIterator ii = integers.intIterator();
            while (ii.hasNext()) {
                MolangParticleEngine._removeEmitter(ii.nextInt());
            }
        }
        ids.clear();
    }

    private static final Matrix4x3f mat = new Matrix4x3f();

    public static void transformLocator(GeoBone bone, GeoAnimatable animatable, float partialTick) {
        Map<String, LocatorValue> locators = IPSGeoBone.of(bone).particlestorm$getLocators();
        if (locators == null || locators.isEmpty()) return;
        mat.identity();
        RegisterLocatorPreTransformerEvent.getTransformer(animatable).transform(bone, animatable, mat, partialTick);
        IPSAnimatableInstanceCache cache = IPSAnimatableInstanceCache.of(animatable.getAnimatableInstanceCache());
        for (LocatorValue locator : locators.values()) {
            IntList integers = cache.particlestorm$getCachedId().get(locator);
            if (integers == null || integers.isEmpty()) continue;
            IntIterator iter = integers.intIterator();
            while (iter.hasNext()) {
                ParticleEmitter emitter = MolangParticleEngine._getEmitter(iter.nextInt());
                if (emitter == null || emitter.isRemoved()) continue;
                LocatorState state = cache.particlestorm$getLocatorState(locator);
                if (state == null) continue;
                emitter.setLocalSpace(new Matrix4x3f(mat)
                        .rotateXYZ(state.rx, state.ry, state.rz)
                        .translate(state.px, state.py, state.pz), true);
            }
        }
    }

    private static final List<Runnable> runners = new ArrayList<>();

    public static void addReloadCallback(Runnable runner) {
        runners.add(runner);
    }

    public static void clearReloadCallbacks() {
        runners.clear();
    }

    public static void afterReload() {
        for (Runnable runner : runners) {
            runner.run();
        }
    }

    public static class LocatorState {
        private final float px, py, pz;
        private final float rx, ry, rz;

        public LocatorState(LocatorValue locator) {
            double[] offset = getLocatorOffset(locator);
            double[] rotation = getLocatorRotation(locator);
            this.px = -(float) (offset[0] * 0.0625);
            this.py = (float) (offset[1] * 0.0625);
            this.pz = (float) (offset[2] * 0.0625);
            this.rx = (float) Math.toRadians(rotation[0]);
            this.ry = (float) Math.toRadians(rotation[1]);
            this.rz = (float) Math.toRadians(rotation[2]);
        }

        private static double[] getLocatorOffset(LocatorValue locatorValue) {
            if (locatorValue.locatorClass() == null) {
                return locatorValue.values();
            }
            return locatorValue.locatorClass().offset();
        }

        private static double[] getLocatorRotation(LocatorValue locatorValue) {
            if (locatorValue.locatorClass() == null) {
                return new double[3];
            }
            return locatorValue.locatorClass().rotation();
        }
    }
}
