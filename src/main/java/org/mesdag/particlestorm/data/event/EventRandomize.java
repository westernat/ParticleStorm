package org.mesdag.particlestorm.data.event;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.random.Weight;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.util.random.WeightedRandomList;
import org.mesdag.particlestorm.api.IEventNode;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.data.molang.compiler.MolangParser;

import java.util.Map;

public record EventRandomize(WeightedRandomList<WeightedEntry.Wrapper<Map<String, IEventNode>>> nodes) implements IEventNode {
    public static final Codec<EventRandomize> CODEC = WeightedRandomList.codec(RecordCodecBuilder.<WeightedEntry.Wrapper<Map<String, IEventNode>>>create(instance -> instance.group(
            MapCodec.assumeMapUnsafe(IEventNode.CODEC).forGetter(WeightedEntry.Wrapper::data),
            Weight.CODEC.fieldOf("weight").forGetter(WeightedEntry.Wrapper::getWeight)
    ).apply(instance, WeightedEntry.Wrapper::new))).xmap(EventRandomize::new, EventRandomize::nodes);

    @Override
    public void execute(MolangInstance instance) {
        nodes.getRandom(instance.getLevel().random).ifPresent(wrapper -> {
            for (IEventNode node : wrapper.data().values()) {
                node.execute(instance);
            }
        });
    }

    @Override
    public void doCompile(MolangParser parser) {
        for (WeightedEntry.Wrapper<Map<String, IEventNode>> entry : nodes.unwrap()) {
            for (IEventNode value : entry.data().values()) {
                value.doCompile(parser);
            }
        }
    }

    @Override
    public String toString() {
        return "EventRandomize[nodes=" + nodes + ']';
    }
}
