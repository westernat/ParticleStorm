package org.mesdag.particlestorm.data.event;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.RecordBuilder;
import net.minecraft.util.random.WeightedEntry;
import net.minecraft.util.random.WeightedRandomList;
import org.mesdag.particlestorm.api.IEventNode;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.data.molang.compiler.MolangParser;

import java.util.LinkedHashMap;
import java.util.Map;

public record EventRandomize(WeightedRandomList<WeightedEntry.Wrapper<Map<String, IEventNode>>> nodes) implements IEventNode {
    private static final Codec<WeightedEntry.Wrapper<Map<String, IEventNode>>> ENTRY_CODEC = new Codec<>() {
        @Override
        public <T> DataResult<Pair<WeightedEntry.Wrapper<Map<String, IEventNode>>, T>> decode(DynamicOps<T> ops, T input) {
            return ops.getMap(input).flatMap(map -> {
                Map<String, IEventNode> nodes = new LinkedHashMap<>();
                int weight = 1;
                try {
                    for (Pair<T, T> entry : map.entries().toList()) {
                        String key = Codec.STRING.parse(ops, entry.getFirst()).getOrThrow(false, error -> {
                            throw new IllegalArgumentException(error);
                        });
                        if (key.equals("weight")) {
                            weight = Codec.INT.parse(ops, entry.getSecond()).getOrThrow(false, error -> {
                                throw new IllegalArgumentException(error);
                            });
                        } else {
                            nodes.put(key, IEventNode.getCodec(key).parse(ops, entry.getSecond()).getOrThrow(false, error -> {
                                throw new IllegalArgumentException(error);
                            }));
                        }
                    }
                } catch (RuntimeException e) {
                    return DataResult.error(e::getMessage);
                }
                return DataResult.success(Pair.of(WeightedEntry.wrap(nodes, weight), input));
            });
        }

        @Override
        public <T> DataResult<T> encode(WeightedEntry.Wrapper<Map<String, IEventNode>> input, DynamicOps<T> ops, T prefix) {
            try {
                RecordBuilder<T> builder = ops.mapBuilder();
                for (Map.Entry<String, IEventNode> entry : input.getData().entrySet()) {
                    T key = Codec.STRING.encodeStart(ops, entry.getKey()).getOrThrow(false, error -> {
                        throw new IllegalArgumentException(error);
                    });
                    T value = IEventNode.getCodec(entry.getKey()).encodeStart(ops, entry.getValue()).getOrThrow(false, error -> {
                        throw new IllegalArgumentException(error);
                    });
                    builder.add(key, value);
                }
                builder.add(Codec.STRING.encodeStart(ops, "weight").getOrThrow(false, error -> {
                    throw new IllegalArgumentException(error);
                }), Codec.INT.encodeStart(ops, input.getWeight().asInt()).getOrThrow(false, error -> {
                    throw new IllegalArgumentException(error);
                }));
                return builder.build(prefix);
            } catch (RuntimeException e) {
                return DataResult.error(e::getMessage);
            }
        }
    };
    public static final Codec<EventRandomize> CODEC = Codec.list(ENTRY_CODEC).xmap(
            list -> new EventRandomize(WeightedRandomList.create(list)),
            randomize -> randomize.nodes.unwrap()
    );

    @Override
    public void execute(MolangInstance instance) {
        nodes.getRandom(instance.getLevel().random).ifPresent(wrapper -> {
            for (IEventNode node : wrapper.getData().values()) {
                node.execute(instance);
            }
        });
    }

    @Override
    public void doCompile(MolangParser parser) {
        for (WeightedEntry.Wrapper<Map<String, IEventNode>> entry : nodes.unwrap()) {
            for (IEventNode value : entry.getData().values()) {
                value.doCompile(parser);
            }
        }
    }

    @Override
    public String toString() {
        return "EventRandomize[nodes=" + nodes + ']';
    }
}
