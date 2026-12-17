package org.mesdag.particlestorm.network;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.data.molang.MolangExp;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;

public record EmitterCreationPacketS2C(ResourceLocation id, Vector3f pos, MolangExp expression, int entityId) implements FabricPacket {
    public static final PacketType<EmitterCreationPacketS2C> TYPE = PacketType.create(ParticleStorm.asResource("emitter_creation"), EmitterCreationPacketS2C::new);

    public EmitterCreationPacketS2C(FriendlyByteBuf buf) {
        this(
                buf.readResourceLocation(),
                buf.readVector3f(),
                MolangExp.fromNetwork(buf),
                buf.readVarInt()
        );
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeResourceLocation(id);
        buf.writeVector3f(pos);
        expression.writeToNetwork(buf);
        buf.writeVarInt(entityId);
    }

    @Override
    public PacketType<EmitterCreationPacketS2C> getType() {
        return TYPE;
    }

    public void handle(Player player, PacketSender responseSender) {
        ParticleEmitter emitter = new ParticleEmitter(player.level(), new Vec3(pos), id, expression);
        if (entityId > 0) {
            emitter.attachEntity(player.level().getEntity(entityId));
        }
        MolangParticleEngine._addEmitter(emitter);
    }

    public static void sendToClient(ServerPlayer player, ResourceLocation id, Vector3f pos, MolangExp expression, @Nullable Entity entity) {
        ServerPlayNetworking.send(player, new EmitterCreationPacketS2C(id, pos, expression, entity == null ? -1 : entity.getId()));
    }
}
