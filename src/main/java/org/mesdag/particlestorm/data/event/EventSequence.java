package org.mesdag.particlestorm.data.event;

import com.mojang.serialization.Codec;
import org.mesdag.particlestorm.api.IEventNode;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.data.molang.compiler.MolangParser;

import java.util.List;
import java.util.Map;

public record EventSequence(List<Map<String, IEventNode>> nodes) implements IEventNode {
    public static final Codec<EventSequence> CODEC = IEventNode.CODEC.listOf().xmap(EventSequence::new, EventSequence::nodes);

    @Override
    public void execute(MolangInstance instance) {
        for (Map<String, IEventNode> nodeMap : nodes) {
            for (IEventNode node : nodeMap.values()) {
                node.execute(instance);
            }
        }
    }

    @Override
    public void doCompile(MolangParser parser) {
        for (Map<String, IEventNode> map : nodes) {
            for (IEventNode value : map.values()) {
                value.doCompile(parser);
            }
        }
    }
}
