package org.mesdag.particlestorm.mixed;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.mesdag.particlestorm.api.ParticleEmitterAttachable;
import org.mesdag.particlestorm.data.molang.MolangExp;
import org.mesdag.particlestorm.data.molang.VariableTable;
import org.mesdag.particlestorm.particle.MolangParticleEngine;

public interface IPSEntity extends ParticleEmitterAttachable {
    private net.minecraft.world.entity.Entity self() {
        return (net.minecraft.world.entity.Entity) this;
    }

    @Override
    default Vec3 getPos() {
        return self().position();
    }

    @Override
    default Level getLevel() {
        return self().level();
    }

    @Override
    default boolean isDiscarded() {
        return self().isRemoved();
    }

    @Override
    default VariableTable getVariableTable() {
        return particlestorm$getVariableTable();
    }

    @Override
    default boolean attachTo(ResourceLocation id, MolangExp exp) {
        return MolangParticleEngine.INSTANCE.addTrackedEmitter(self(), id, exp);
    }

    VariableTable particlestorm$getVariableTable();

    static IPSEntity of(net.minecraft.world.entity.Entity entity) {
        return (IPSEntity) entity;
    }
}
