package org.mesdag.particlestorm.api;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.mesdag.particlestorm.data.molang.MolangExp;
import org.mesdag.particlestorm.data.molang.VariableTable;

public interface ParticleEmitterAttachable {
    Vec3 getPos();

    @Nullable Level getLevel();

    boolean isDiscarded();

    VariableTable getVariableTable();

    default boolean attachTo(ResourceLocation id, MolangExp exp) {
        return false;
    }
}
