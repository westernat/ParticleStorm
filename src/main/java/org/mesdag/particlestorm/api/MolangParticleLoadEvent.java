package org.mesdag.particlestorm.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import org.jetbrains.annotations.ApiStatus;

import java.util.concurrent.Executor;
import java.util.function.Consumer;

public abstract class MolangParticleLoadEvent {
    public static final Event<Consumer<MolangParticleLoadEvent>> EVENT = EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
        for (Consumer<MolangParticleLoadEvent> listener : listeners) {
            listener.accept(event);
        }
    });

    private final Executor executor;

    @ApiStatus.Internal
    public MolangParticleLoadEvent(Executor executor) {
        this.executor = executor;
    }

    public Executor getExecutor() {
        return executor;
    }

    /// In Background Executor {@link net.minecraft.Util#backgroundExecutor()}
    public static class Pre extends MolangParticleLoadEvent {
        public Pre(Executor executor) {
            super(executor);
        }
    }

    /// In Game Executor {@link net.minecraft.client.Minecraft}
    public static class Post extends MolangParticleLoadEvent {
        public Post(Executor executor) {
            super(executor);
        }
    }
}
