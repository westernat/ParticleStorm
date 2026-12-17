package org.mesdag.particlestorm.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import org.jetbrains.annotations.ApiStatus;
import org.mesdag.particlestorm.data.DefinedParticleEffect;
import org.mesdag.particlestorm.particle.ParticlePreset;

import java.util.function.Consumer;

public class ParticlePresetLoadedEvent {
    public static final Event<Consumer<ParticlePresetLoadedEvent>> EVENT = EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
        for (Consumer<ParticlePresetLoadedEvent> listener : listeners) {
            listener.accept(event);
        }
    });

    private final ParticlePreset preset;

    @ApiStatus.Internal
    public ParticlePresetLoadedEvent(ParticlePreset preset) {
        this.preset = preset;
    }

    public DefinedParticleEffect getEffect() {
        return preset.effect;
    }

    public ParticlePreset getPreset() {
        return preset;
    }
}
