package org.mesdag.particlestorm.api;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Consumer;

public class RegisterCustomEventNodeEvent {
    public static final Event<Consumer<RegisterCustomEventNodeEvent>> EVENT = EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
        for (Consumer<RegisterCustomEventNodeEvent> listener : listeners) {
            listener.accept(event);
        }
    });

    @ApiStatus.Internal
    public RegisterCustomEventNodeEvent() {}

    public void register(String name, Codec<? extends IEventNode> codec) {
        IEventNode.register(name, codec);
    }
}
