package org.mesdag.particlestorm.data.molang.compiler;

import com.google.common.collect.ImmutableMap;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModLoader;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.api.RegisterMolangQueriesEvent;
import org.mesdag.particlestorm.api.ToFloatFunction;
import org.mesdag.particlestorm.data.molang.compiler.value.Variable;
import org.mesdag.particlestorm.particle.MolangParticleEngine;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class MolangQueries {
    private static Map<String, Variable> UNFROZEN_QUERIES = new ConcurrentHashMap<>();
    private static Map<String, Variable> FROZEN_QUERIES = ImmutableMap.of();

    static {
        setDefaultQueryValues();
    }

    public static boolean isExistingVariable(String name) {
        return FROZEN_QUERIES.containsKey(applyQueryAliases(name));
    }

    static Variable getQueryFor(String name) {
        String normalized = applyQueryAliases(name);
        Variable global = FROZEN_QUERIES.get(normalized);
        // p.getVars() already points at the attached entity / block entity through its parent chain.
        // Resolve the query at evaluation time so the same name can yield a different value for each
        // attached object.
        return new Variable(normalized, p -> {
            Variable local = p.getVars().getVariable(normalized);
            return local != null ? local.get(p) : global == null ? 0 : global.get(p);
        });
    }

    private static void registerQueryVariable(String name, ToFloatFunction<MolangInstance> value) {
        checkFrozen();
        checkUnregistered(name);
        UNFROZEN_QUERIES.put(name, new Variable(name, value));
    }

    private static void checkUnregistered(String name) {
        if (UNFROZEN_QUERIES.containsKey(name)) {
            throw new IllegalArgumentException(name + " had already registered!");
        }
    }

    private static void checkFrozen() {
        if (!FROZEN_QUERIES.isEmpty()) throw new UnsupportedOperationException("Had already frozen!");
    }

    /// Parse a given string formatted with a prefix, swapping out any potential aliases for the defined proper name
    ///
    /// @param text       The base text to parse
    /// @param properName The "correct" prefix to apply
    /// @param aliases    The available prefixes to check and replace
    /// @return The unaliased string, or the original string if no aliases match
    public static String applyPrefixAliases(String text, String properName, String... aliases) {
        for (String alias : aliases) {
            if (text.startsWith(alias))
                return properName + text.substring(alias.length());
        }

        return text;
    }

    public static String applyQueryAliases(String text) {
        if (text.startsWith("q.")) {
            return "query" + text.substring(1);
        }
        return text;
    }

    private static void setDefaultQueryValues() {
        registerQueryVariable("query.cardinal_player_facing", p -> Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.getDirection().ordinal());
        registerQueryVariable("query.day", p -> p.getLevel().getGameTime() / 24000F);
        registerQueryVariable("query.has_cape", p -> 0);
        registerQueryVariable("query.is_first_person", p -> Minecraft.getInstance().options.getCameraType() == CameraType.FIRST_PERSON ? 1 : 0);
        registerQueryVariable("query.moon_brightness", p -> p.getLevel().getMoonBrightness());
        registerQueryVariable("query.moon_phase", p -> p.getLevel().getMoonPhase());
        registerQueryVariable("query.player_level", p -> Minecraft.getInstance().player == null ? 0 : Minecraft.getInstance().player.experienceLevel);
        registerQueryVariable("query.time_of_day", p -> p.getLevel().getDayTime() / 24000f);
        registerQueryVariable("query.time_stamp", p -> p.getLevel().getGameTime());
        registerQueryVariable("query.total_emitter_count", p -> MolangParticleEngine.INSTANCE.totalEmitterCount());
        registerQueryVariable("query.total_particle_count", p -> MolangParticleEngine.INSTANCE.totalParticleCount());

        registerQueryVariable("query.actor_count", p -> {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) return level.getEntityCount();
            return 0;
        });
        registerQueryVariable("query.client_max_render_distance", p -> Minecraft.getInstance().options.getEffectiveRenderDistance());
        registerQueryVariable("query.client_memory_tier", p -> clientMemoryTier());
        registerQueryVariable("query.delta_time", p -> Minecraft.getInstance().getDeltaFrameTime());
        registerQueryVariable("query.average_frame_time", p -> Minecraft.fps <= 0 ? 0 : 1.0F / Minecraft.fps);
        registerQueryVariable("query.distance_from_camera", p -> (float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(p.getPosition()));
        registerQueryVariable("query.frame_alpha", p -> Minecraft.getInstance().getPartialTick());
        registerQueryVariable("query.effect_emitter_count", MolangQueries::effectEmitterCount);
        registerQueryVariable("query.effect_particle_count", MolangQueries::effectParticleCount);
        registerQueryVariable("query.is_local_player", p -> {
            var player = Minecraft.getInstance().player;
            return player != null && player == p.getAttachedEntity() ? 1 : 0;
        });
        registerQueryVariable("query.attached_x", p -> p.getAttachedEntity() == null ? 0 : (float) p.getAttachedEntity().getX());
        registerQueryVariable("query.attached_y", p -> p.getAttachedEntity() == null ? 0 : (float) p.getAttachedEntity().getY());
        registerQueryVariable("query.attached_z", p -> p.getAttachedEntity() == null ? 0 : (float) p.getAttachedEntity().getZ());
        registerQueryVariable("query.attached_xo", p -> p.getAttachedEntity() == null ? 0 : (float) p.getAttachedEntity().xo);
        registerQueryVariable("query.attached_yo", p -> p.getAttachedEntity() == null ? 0 : (float) p.getAttachedEntity().yo);
        registerQueryVariable("query.attached_zo", p -> p.getAttachedEntity() == null ? 0 : (float) p.getAttachedEntity().zo);
        registerQueryVariable("query.particle_status", p -> Minecraft.getInstance().options.particles().get().getId());

        ModLoader.get().postEvent(new RegisterMolangQueriesEvent(MolangQueries::registerQueryVariable));
        FROZEN_QUERIES = ImmutableMap.copyOf(UNFROZEN_QUERIES);
        UNFROZEN_QUERIES = null;
    }

    private static float clientMemoryTier() {
        long maxMemory = Runtime.getRuntime().maxMemory();
        if (maxMemory < 1_000_000_000L) return 0;
        if (maxMemory < 2_000_000_000L) return 1;
        if (maxMemory < 4_000_000_000L) return 2;
        if (maxMemory < 8_000_000_000L) return 3;
        return 4;
    }

    private static int effectEmitterCount(MolangInstance instance) {
        ResourceLocation id = instance.getIdentity();
        int count = 0;
        var iterator = instance.getManager().getEmitters();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().particleId.equals(id)) {
                count++;
            }
        }
        return count;
    }

    private static int effectParticleCount(MolangInstance instance) {
        ResourceLocation id = instance.getIdentity();
        int count = 0;
        var iterator = instance.getManager().getEmitters();
        while (iterator.hasNext()) {
            var emitter = iterator.next().getValue();
            if (emitter.particleId.equals(id)) {
                var particles = instance.getManager().getParticlesForEmitter(emitter);
                if (particles != null) {
                    count += particles.size();
                }
            }
        }
        return count;
    }
}
