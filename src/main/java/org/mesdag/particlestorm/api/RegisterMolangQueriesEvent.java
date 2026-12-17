package org.mesdag.particlestorm.api;

import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.BiConsumer;

public class RegisterMolangQueriesEvent extends Event implements IModBusEvent {
    private final BiConsumer<String, ToFloatFunction<MolangInstance>> variable;

    @ApiStatus.Internal
    public RegisterMolangQueriesEvent(BiConsumer<String, ToFloatFunction<MolangInstance>> variable) {
        this.variable = variable;
    }

    public void registerVariable(String name, ToFloatFunction<MolangInstance> value) {
        variable.accept(name, value);
    }
}
