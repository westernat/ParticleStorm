package org.mesdag.particlestorm.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class RegisterMolangQueriesEvent{
    public static final Event<Consumer<RegisterMolangQueriesEvent>> EVENT = EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
        for (Consumer<RegisterMolangQueriesEvent> listener : listeners) {
            listener.accept(event);
        }
    });

    private final BiConsumer<String, ToFloatFunction<MolangInstance>> variable;

    @ApiStatus.Internal
    public RegisterMolangQueriesEvent(BiConsumer<String, ToFloatFunction<MolangInstance>> variable) {
        this.variable = variable;
    }

    public void registerVariable(String name, ToFloatFunction<MolangInstance> value) {
        variable.accept(name, value);
    }
}
