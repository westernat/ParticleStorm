package org.mesdag.particlestorm.data.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.floats.FloatObjectImmutablePair;
import it.unimi.dsi.fastutil.floats.FloatObjectPair;
import net.minecraft.resources.ResourceLocation;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.api.IEventNode;
import org.mesdag.particlestorm.api.IMolangParticleInstance;
import org.mesdag.particlestorm.api.IParticleComponent;
import org.mesdag.particlestorm.data.DFUCompat;
import org.mesdag.particlestorm.data.molang.MolangExp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/// All events use the event names in the event section
///
/// All events can be either an array or a string
public final class ParticleLifeTimeEvents implements IParticleComponent {
    public static final ResourceLocation ID = ResourceLocation.withDefaultNamespace("particle_lifetime_events");
    public static final Codec<ParticleLifeTimeEvents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            DFUCompat.lenientOptionalFieldOf(ParticleStorm.STRING_LIST_CODEC, "creation_event", List::of).forGetter(events -> events.creationEvent),
            DFUCompat.lenientOptionalFieldOf(ParticleStorm.STRING_LIST_CODEC, "expiration_event", List::of).forGetter(events -> events.expirationEvent),
            DFUCompat.lenientOptionalFieldOf(Codec.unboundedMap(Codec.STRING, ParticleStorm.STRING_LIST_CODEC), "timeline", Map::of).forGetter(events -> events.timeline)
    ).apply(instance, ParticleLifeTimeEvents::new));
    public final List<String> creationEvent;
    public final List<String> expirationEvent;
    public final Map<String, List<String>> timeline;

    public final List<FloatObjectPair<List<String>>> sortedTimeline;

    /// @param creationEvent   Fires when the particle is created
    /// @param expirationEvent Fires when the particle expires (does not wait for particles to expire too)
    /// @param timeline        A series of times, e.g. 0.0 or 1.0, that trigger the event
    public ParticleLifeTimeEvents(List<String> creationEvent, List<String> expirationEvent, Map<String, List<String>> timeline) {
        this.creationEvent = creationEvent;
        this.expirationEvent = expirationEvent;
        this.timeline = timeline;

        this.sortedTimeline = new ArrayList<>();
        timeline.entrySet().stream()
                .map(entry -> new FloatObjectImmutablePair<>(Float.parseFloat(entry.getKey()) * 20, entry.getValue()))
                .sorted(Comparator.comparing(FloatObjectPair::leftFloat))
                .forEachOrdered(sortedTimeline::add);
    }

    @Override
    public Codec<ParticleLifeTimeEvents> codec() {
        return CODEC;
    }

    @Override
    public List<MolangExp> getAllMolangExp() {
        return List.of();
    }

    @Override
    public void update(IMolangParticleInstance instance) {
        for (int i = instance.getLastTimeline(); i < sortedTimeline.size(); i++) {
            FloatObjectPair<List<String>> pair = sortedTimeline.get(i);
            if (instance.getAge() >= pair.leftFloat()) {
                instance.setLastTimeline(i + 1);
                executes(instance, pair.right());
                break;
            }
        }
    }

    @Override
    public void apply(IMolangParticleInstance instance) {
        executes(instance, creationEvent);
    }

    @Override
    public boolean requireUpdate() {
        return true;
    }

    public void onExpiration(IMolangParticleInstance instance) {
        executes(instance, expirationEvent);
    }

    @Override
    public String toString() {
        return "ParticleLifeTimeEvents[" +
                "creationEvent=" + creationEvent + ", " +
                "expirationEvent=" + expirationEvent + ", " +
                "timeline=" + timeline + ']';
    }

    private static void executes(IMolangParticleInstance instance, List<String> triggers) {
        for (String event : triggers) {
            for (IEventNode node : instance.getPreset().effect.events.get(event).values()) {
                node.execute(instance);
            }
        }
    }
}
