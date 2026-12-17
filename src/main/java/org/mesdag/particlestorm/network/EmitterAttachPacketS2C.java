package org.mesdag.particlestorm.network;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;

public record EmitterAttachPacketS2C(int particleId, int entityId) implements FabricPacket {
    public static final PacketType<EmitterAttachPacketS2C> TYPE = PacketType.create(ParticleStorm.asResource("emitter_attach"), EmitterAttachPacketS2C::new);

    public EmitterAttachPacketS2C(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readVarInt());
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(particleId);
        buf.writeVarInt(entityId);
    }

    @Override
    public PacketType<EmitterAttachPacketS2C> getType() {
        return TYPE;
    }

    public void handle(Player player, PacketSender responseSender) {
        ParticleEmitter emitter = MolangParticleEngine._getEmitter(particleId);
        Entity entity;
        if (emitter != null && (entity = player.level().getEntity(entityId)) != null) {
            emitter.attachEntity(entity);
        }
    }

    public static void sendToClient(ServerPlayer player, int particleId, Entity entity) {
        ServerPlayNetworking.send(player, new EmitterAttachPacketS2C(particleId, entity.getId()));
    }
}
