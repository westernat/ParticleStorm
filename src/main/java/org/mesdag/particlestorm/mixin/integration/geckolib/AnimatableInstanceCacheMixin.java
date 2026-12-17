package org.mesdag.particlestorm.mixin.integration.geckolib;

import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;
import org.mesdag.particlestorm.api.geckolib.GeckoLibHelper;
import org.mesdag.particlestorm.mixed.IPSAnimatableInstanceCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import software.bernie.geckolib.loading.json.raw.LocatorValue;

import java.util.Map;

@Pseudo
@Mixin(targets = "software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache", remap = false)
public abstract class AnimatableInstanceCacheMixin implements IPSAnimatableInstanceCache {
    @Unique
    private Object2ObjectMap<LocatorValue, IntList> particlestorm$cachedId;
    @Unique
    private Map<LocatorValue, GeckoLibHelper.LocatorState> particlestorm$transform;
    @Unique
    private int particlestorm$reloadGeneration;

    @Unique
    private void particlestorm$invalidateIfReloaded() {
        int generation = GeckoLibHelper.getReloadGeneration();
        if (particlestorm$reloadGeneration != generation) {
            this.particlestorm$reloadGeneration = generation;
            if (particlestorm$cachedId != null) particlestorm$cachedId.clear();
            if (particlestorm$transform != null) particlestorm$transform.clear();
        }
    }

    @Override
    public Object2ObjectMap<LocatorValue, IntList> particlestorm$getCachedId() {
        if (particlestorm$cachedId == null) {
            this.particlestorm$cachedId = new Object2ObjectOpenHashMap<>();
        }
        particlestorm$invalidateIfReloaded();
        return particlestorm$cachedId;
    }

    @Override
    public void particlestorm$createLocatorState(LocatorValue locator) {
        if (particlestorm$transform == null) {
            this.particlestorm$transform = new Object2ObjectOpenHashMap<>();
        }
        particlestorm$invalidateIfReloaded();
        particlestorm$transform.put(locator, new GeckoLibHelper.LocatorState(locator));
    }

    @Override
    public @Nullable GeckoLibHelper.LocatorState particlestorm$getLocatorState(LocatorValue locator) {
        if (particlestorm$transform == null) {
            this.particlestorm$transform = new Object2ObjectOpenHashMap<>();
        }
        particlestorm$invalidateIfReloaded();
        return particlestorm$transform.get(locator);
    }
}
