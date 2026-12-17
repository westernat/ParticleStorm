package org.mesdag.particlestorm;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.mesdag.particlestorm.api.geckolib.GeckoLibHelper;
import org.mesdag.particlestorm.particle.MolangParticleCommand;
import org.mesdag.particlestorm.particle.MolangParticleOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.List;
import java.util.function.Function;

public final class ParticleStorm implements ModInitializer {
    public static final String MODID = "particlestorm";
    public static final Logger LOGGER = LoggerFactory.getLogger("ParticleStorm");
    public static final boolean GECKOLIB_LOADED = FabricLoader.getInstance().isModLoaded("geckolib");
    public static final boolean SODIUM_LOADED = FabricLoader.getInstance().isModLoaded("sodium");
    public static final boolean DEBUG = Boolean.getBoolean("particlestorm.debug");

    public static final ParticleType<MolangParticleOption> MOLANG = new MolangParticleType();

    public static ParticleType<MolangParticleOption> registerParticleType(ResourceLocation name) {
        return Registry.register(BuiltInRegistries.PARTICLE_TYPE, name, new MolangParticleType());
    }

    public static class MolangParticleType extends ParticleType<MolangParticleOption> {
        public static final ResourceLocation DEFAULT = asResource("molang");

        MolangParticleType() {
            super(false, MolangParticleOption.DESERIALIZER);
        }

        @Override
        public Codec<MolangParticleOption> codec() {
            return MolangParticleOption.CODEC;
        }
    }

    public static final Codec<List<String>> STRING_LIST_CODEC = Codec.either(Codec.STRING, Codec.STRING.listOf()).xmap(
            either -> either.map(Collections::singletonList, Function.identity()),
            l -> l.size() == 1 ? Either.left(l.get(0)) : Either.right(l)
    );

    @Override
    public void onInitialize() {
        registerParticleType(MolangParticleType.DEFAULT);
        registerGeoTest();
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> MolangParticleCommand.registerServer(dispatcher));
    }

    private static void registerGeoTest() {
        if (DEBUG && GECKOLIB_LOADED) {
            GeckoLibHelper.registerStuffs();
        }
    }

    public static ResourceLocation asResource(String path) {
        return new ResourceLocation(MODID, path);
    }
}
