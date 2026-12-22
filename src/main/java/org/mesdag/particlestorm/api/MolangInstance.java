package org.mesdag.particlestorm.api;


import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.mesdag.particlestorm.data.molang.VariableTable;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.MolangParticleManager;
import org.mesdag.particlestorm.particle.ParticleEmitter;

public interface MolangInstance {
    VariableTable getVars();

    Level getLevel();

    float tickAge();

    float tickLifetime();

    float getRandom1();

    float getRandom2();

    float getRandom3();

    float getRandom4();

    ResourceLocation getIdentity();

    Vec3 getPosition();

    @Nullable ParticleEmitterAttachable getAttached();

    default @Nullable Entity getAttachedEntity() {
        return getAttached() instanceof Entity entity ? entity : null;
    }

    float getInvTickRate();

    ParticleEmitter getEmitter();

    default MolangParticleManager getManager() {
        return MolangParticleEngine.INSTANCE;
    }
}
