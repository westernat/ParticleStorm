package org.mesdag.particlestorm.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import org.jetbrains.annotations.ApiStatus;
import org.mesdag.particlestorm.particle.EmitterPreset;

import java.util.function.Consumer;

public class EmitterPresetLoadedEvent {
    public static final Event<Consumer<EmitterPresetLoadedEvent>> EVENT = EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
        for (Consumer<EmitterPresetLoadedEvent> listener : listeners) {
            listener.accept(event);
        }
    });

    @ApiStatus.Internal
    private final EmitterPreset preset;

    public EmitterPresetLoadedEvent(EmitterPreset preset) {
        this.preset = preset;
    }

    public EmitterPreset getPreset() {
        return preset;
    }
}
