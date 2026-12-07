package org.mesdag.particlestorm.api;

import com.mojang.serialization.Codec;
import org.mesdag.particlestorm.data.DFUCompat;
import org.mesdag.particlestorm.data.event.EventLog;
import org.mesdag.particlestorm.data.molang.compiler.MolangParser;

import java.util.Hashtable;
import java.util.Map;

public interface IEventNode {
    Codec<Map<String, IEventNode>> CODEC = DFUCompat.dispatchedMap(Codec.STRING, IEventNode::getCodec);
    Map<String, Codec<IEventNode>> MAP = new Hashtable<>();

    void execute(MolangInstance instance);

    default void doCompile(MolangParser parser) {}

    @SuppressWarnings("unchecked")
    static <T extends IEventNode> Codec<T> getCodec(String name) {
        Codec<T> codec = (Codec<T>) MAP.get(name);
        if (codec == null) return (Codec<T>) EventLog.CODEC;
        return codec;
    }

    @SuppressWarnings("unchecked")
    static void register(String name, Codec<? extends IEventNode> codec) {
        MAP.put(name, (Codec<IEventNode>) codec);
    }
}
