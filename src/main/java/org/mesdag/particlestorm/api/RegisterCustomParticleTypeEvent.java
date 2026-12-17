package org.mesdag.particlestorm.api;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Contract;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.particle.ExtendMutableSpriteSet;
import org.mesdag.particlestorm.particle.MolangParticleInstance;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import org.mesdag.particlestorm.particle.ParticlePreset;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

public class RegisterCustomParticleTypeEvent {
    public static final Event<Consumer<RegisterCustomParticleTypeEvent>> EVENT = EventFactory.createArrayBacked(Consumer.class, listeners -> event -> {
        for (Consumer<RegisterCustomParticleTypeEvent> listener : listeners) {
            listener.accept(event);
        }
    });
    private static Map<ParticleType<?>, Provider<?>> map;
    private static ExtendMutableSpriteSet sprites;
    private final Map<ResourceLocation, ParticleEngine.MutableSpriteSet> spriteSets;

    public RegisterCustomParticleTypeEvent(Map<ResourceLocation, ParticleEngine.MutableSpriteSet> spriteSets) {
        this.spriteSets = spriteSets;
    }

    public void register(ParticleType<?> type, Provider<?> provider) {
        map.put(type, provider);
    }

    public void registerWithSprites(ParticleType<?> type, ProviderWithSprites<?> provider) {
        spriteSets.put(Objects.requireNonNull(BuiltInRegistries.PARTICLE_TYPE.getKey(type)), sprites);
        register(type, provider);
    }

    public static void postEvent(Map<ResourceLocation, ParticleEngine.MutableSpriteSet> spriteSets) {
        map = new HashMap<>();
        sprites = new ExtendMutableSpriteSet();
        RegisterCustomParticleTypeEvent event = new RegisterCustomParticleTypeEvent(spriteSets);
        event.registerWithSprites(ParticleStorm.MOLANG, (emitter, preset, level, x, y, z, sprites) ->
                new MolangParticleInstance(preset, level, x, y, z, sprites)
        );
        EVENT.invoker().accept(event);
    }

    public static Map<ParticleType<?>, Provider<?>> map() {
        return map == null ? Map.of() : map;
    }

    public static ExtendMutableSpriteSet sprites() {
        return sprites;
    }

    public static <V extends Particle & IMolangParticleInstance> V createParticle(ParticleEmitter emitter) {
        Provider<?> provider = map.get(emitter.getPreset().type);
        if (provider == null) {
            throw new NullPointerException("Provider from '" + BuiltInRegistries.PARTICLE_TYPE.getKey(emitter.getPreset().type) + "' is not registered");
        }

        return (V) provider.create(emitter, emitter.getParticlePreset(), (ClientLevel) emitter.level, emitter.getX(), emitter.getY(), emitter.getZ(), sprites);
    }

    @FunctionalInterface
    public interface Provider<V extends Particle & IMolangParticleInstance> {
        V create(ParticleEmitter emitter, ParticlePreset particlePreset, ClientLevel level, double x, double y, double z);

        /// @see Provider#create(ParticleEmitter, ParticlePreset, ClientLevel, double, double, double)
        default V create(ParticleEmitter emitter, ParticlePreset particlePreset, ClientLevel level, double x, double y, double z, ExtendMutableSpriteSet sprites) {
            return create(emitter, particlePreset, level, x, y, z);
        }
    }

    @FunctionalInterface
    public interface ProviderWithSprites<V extends Particle & IMolangParticleInstance> extends Provider<V> {
        /// @see ProviderWithSprites#create(ParticleEmitter, ParticlePreset, ClientLevel, double, double, double, ExtendMutableSpriteSet)
        @Contract("_, _, _, _, _, _ -> fail")
        @Override
        default V create(ParticleEmitter emitter, ParticlePreset particlePreset, ClientLevel level, double x, double y, double z) {
            throw new UnsupportedOperationException();
        }

        @Override
        V create(ParticleEmitter emitter, ParticlePreset particlePreset, ClientLevel level, double x, double y, double z, ExtendMutableSpriteSet sprites);
    }
}
