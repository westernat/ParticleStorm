package org.mesdag.particlestorm.network;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;

public record EmitterRemovalPacketS2C(int id) implements FabricPacket {
    public static final PacketType<EmitterRemovalPacketS2C> TYPE = PacketType.create(ParticleStorm.asResource("emitter_removal"), EmitterRemovalPacketS2C::new);

    public EmitterRemovalPacketS2C(FriendlyByteBuf buf) {
        this(buf.readVarInt());
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(id);
    }

    @Override
    public PacketType<EmitterRemovalPacketS2C> getType() {
        return TYPE;
    }

    public void handle(Player player, PacketSender responseSender) {
        ParticleEmitter emitter = MolangParticleEngine.INSTANCE.removeEmitter(id);
        if (emitter == null) {
            player.displayClientMessage(Component.translatable("particle.notFound", id), false);
        } else {
            player.displayClientMessage(Component.translatable("commands.particlestorm.remove", emitter.particleId == null ? id : emitter.particleId.toString()), false);
        }
    }

    public static void sendToClient(ServerPlayer player, int id) {
        ServerPlayNetworking.send(player, new EmitterRemovalPacketS2C(id));
    }
}
