package org.mesdag.particlestorm.api;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Consumer;

public class RegisterCustomComponentEvent {
    public static final Event<Consumer<RegisterCustomComponentEvent>> EVENT = EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
        for (Consumer<RegisterCustomComponentEvent> listener : listeners) {
            listener.accept(event);
        }
    });

    @ApiStatus.Internal
    public RegisterCustomComponentEvent() {}

    public void register(ResourceLocation id, Codec<? extends IComponent> codec) {
        IComponent.register(id, codec);
    }

    public void register(String vanillaPath, Codec<? extends IComponent> codec) {
        IComponent.register(vanillaPath, codec);
    }
}
