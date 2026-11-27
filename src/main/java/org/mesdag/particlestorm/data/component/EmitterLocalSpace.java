package org.mesdag.particlestorm.data.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import org.mesdag.particlestorm.api.IEmitterComponent;
import org.mesdag.particlestorm.data.molang.MolangExp;

import java.util.List;

/// This component specifies the frame of reference of the emitter.
///
/// Applies only when the emitter is attached to an entity.
///
/// When `position` is true, the particles will simulate in entity space, otherwise they will simulate in world space.
///
/// `rotation` works the same way for `rotation`.
///
/// Default is false for both, which makes the particles emit relative to the emitter, then simulate independently of the emitter.
///
/// Note that `rotation` = true and `position` = false is an invalid option.
///
/// `velocity` will add the emitter's velocity to the initial particle velocity.
///
/// `scale` will follow the local space's scale
public record EmitterLocalSpace(boolean position, boolean rotation, boolean velocity, boolean scale) implements IEmitterComponent {
    public static final ResourceLocation ID = ResourceLocation.withDefaultNamespace("emitter_local_space");
    public static final Codec<EmitterLocalSpace> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.lenientOptionalFieldOf("position", false).forGetter(EmitterLocalSpace::position),
            Codec.BOOL.lenientOptionalFieldOf("rotation", false).forGetter(EmitterLocalSpace::rotation),
            Codec.BOOL.lenientOptionalFieldOf("velocity", false).forGetter(EmitterLocalSpace::velocity),
            Codec.BOOL.lenientOptionalFieldOf("scale", true).forGetter(EmitterLocalSpace::scale)
    ).apply(instance, EmitterLocalSpace::new));

    @Deprecated
    public EmitterLocalSpace(boolean position, boolean rotation, boolean velocity) {
        this(position, rotation, velocity, true);
    }

    public EmitterLocalSpace {
        if (rotation && !position) throw new IllegalArgumentException("rotation = true and position = false is an invalid option");
    }

    @Override
    public Codec<EmitterLocalSpace> codec() {
        return CODEC;
    }

    @Override
    public List<MolangExp> getAllMolangExp() {
        return List.of();
    }

    @Override
    public String toString() {
        return "EmitterLocalSpace[" +
                "position=" + position + ", " +
                "rotation=" + rotation + ", " +
                "velocity=" + velocity + ", " +
                "scale=" + scale + ']';
    }
}
