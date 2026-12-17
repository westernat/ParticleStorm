package org.mesdag.particlestorm;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class PSClientConfigs {
    public static int maxTrackersPerEntity = 64;
    /// 是否给不写深度的半透明粒子（`particles_blend` / `particles_add`）补一遍仅深度 pass。
    /// 关掉可以省一次 draw，但之后绘制的原版云层会盖在近处粒子上。
    public static boolean depthPrepass = true;

    public static int emitterLimit = 50;
    public static int fpsThreshold = 30;
    public static boolean allowsVanillaParticleWhenReachLimit = false;
    public static int emitterAutoRemoveIntervalTick = 1;
    public static int emitterAutoRemoveMinimumDistance = 32;
    public static int emitterAutoRemoveAttenuationDistance = 16;
    public static double emitterAutoRemoveAttenuationCoefficient = 0.25;

    public static void onLoad() {
        Properties properties = new Properties();

        properties.setProperty("maxTrackersPerEntity", "64");

        properties.setProperty("depthPrepass", "true");

        properties.setProperty("emitterLimit", "50");
        properties.setProperty("fpsThreshold", "30");
        properties.setProperty("allowsVanillaParticleWhenReachLimit", "false");
        properties.setProperty("emitterAutoRemoveIntervalTick", "1");
        properties.setProperty("minimumEmitterAutoRemoveDistance", "32");
        properties.setProperty("minimumEmitterAutoRemoveAttenuationDistance", "16");
        properties.setProperty("minimumEmitterAutoRemoveAttenuationCoefficient", "0.25");

        Path path = FabricLoader.getInstance().getConfigDir().resolve(ParticleStorm.MODID + ".properties");
        if (Files.notExists(path)) {
            writeDefaults(path, properties);
        }

        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException exception) {
            ParticleStorm.LOGGER.warn("Failed to load ParticleStorm config '{}', using defaults", path, exception);
        }

        maxTrackersPerEntity = parseInt(properties, "maxTrackersPerEntity", 64, 0, 16384);
        depthPrepass = Boolean.parseBoolean(properties.getProperty("depthPrepass", "true"));
        allowsVanillaParticleWhenReachLimit = Boolean.parseBoolean(properties.getProperty("allowsVanillaParticleWhenReachLimit", "false"));
        emitterLimit = parseInt(properties, "emitterLimit", 50, 20, 1000);
        fpsThreshold = parseInt(properties, "fpsThreshold", 30, 10, 260);
        allowsVanillaParticleWhenReachLimit = Boolean.parseBoolean(properties.getProperty("allowsVanillaParticleWhenReachLimit", "false"));
        emitterAutoRemoveIntervalTick = parseInt(properties, "emitterAutoRemoveIntervalTick", 1, 1, 1200);
        emitterAutoRemoveMinimumDistance = parseInt(properties, "minimumEmitterAutoRemoveDistance", 32, 16, 256);
        emitterAutoRemoveAttenuationDistance = parseInt(properties, "minimumEmitterAutoRemoveAttenuationDistance", 16, 0, 64);
        emitterAutoRemoveAttenuationCoefficient = parseDouble(properties, "minimumEmitterAutoRemoveAttenuationCoefficient", 0.25, 0.0, 1.0);
    }

    private static int parseInt(Properties properties, String key, int defaultValue, int min, int max) {
        try {
            int value = Integer.parseInt(properties.getProperty(key, Integer.toString(defaultValue)));
            if (value < min || value > max) {
                ParticleStorm.LOGGER.warn("Value {} for config '{}' is out of range [{}, {}], using default {}", value, key, min, max, defaultValue);
                return defaultValue;
            }
            return value;
        } catch (NumberFormatException exception) {
            ParticleStorm.LOGGER.warn("Invalid integer for config '{}', using default {}", key, defaultValue);
            return defaultValue;
        }
    }

    private static double parseDouble(Properties properties, String key, double defaultValue, double min, double max) {
        try {
            double value = Double.parseDouble(properties.getProperty(key, Double.toString(defaultValue)));
            if (Double.isNaN(value) || value < min || value > max) {
                ParticleStorm.LOGGER.warn("Value {} for config '{}' is out of range [{}, {}], using default {}", value, key, min, max, defaultValue);
                return defaultValue;
            }
            return value;
        } catch (NumberFormatException exception) {
            ParticleStorm.LOGGER.warn("Invalid number for config '{}', using default {}", key, defaultValue);
            return defaultValue;
        }
    }

    private static void writeDefaults(Path path, Properties properties) {
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                properties.store(writer, "ParticleStorm configuration");
            }
        } catch (IOException exception) {
            ParticleStorm.LOGGER.warn("Failed to create ParticleStorm config '{}'", path, exception);
        }
    }

//    public static class ParticleConfig {
//        private boolean enabled = true;
//        public @Nullable ResourceLocation particle;
//        private @Nullable List<EmitterAttachHandler.AttachData> associated;
//        public boolean failed = false;
//
//        private final String configPath;
//        private final @Nullable Runnable onLoadCallback;
//        private final ForgeConfigSpec.BooleanValue ENABLE;
//        private final ForgeConfigSpec.ConfigValue<String> PARTICLE;
//
//        public ParticleConfig(ForgeConfigSpec.Builder builder, String configPath, String particlePath) {
//            this(builder, configPath, particlePath, true, null);
//        }
//
//        public ParticleConfig(ForgeConfigSpec.Builder builder, String configPath, String particlePath, @Nullable Runnable onLoadCallback) {
//            this(builder, configPath, particlePath, true, onLoadCallback);
//        }
//
//        public ParticleConfig(ForgeConfigSpec.Builder builder, String configPath, String particlePath, boolean enabled, @Nullable Runnable onLoadCallback) {
//            this.configPath = configPath;
//            this.onLoadCallback = onLoadCallback;
//            this.ENABLE = builder.define(configPath, enabled);
//            this.PARTICLE = builder.define(configPath + "Particle", "tdp:" + particlePath);
//        }
//
//        public boolean isEnabled() {
//            return enabled && !failed;
//        }
//
//        public boolean enable(boolean enable) {
//            if (enable) {
//                if (!isEnabled()) {
//                    ENABLE.set(true);
//                    return true;
//                }
//            } else if (isEnabled()) {
//                ENABLE.set(false);
//                return true;
//            }
//            return false;
//        }
//
//        public void onLoad() {
//            this.enabled = ENABLE.get();
//            this.particle = ResourceLocation.tryParse(PARTICLE.get());
//            updateAssociated();
//            if (onLoadCallback != null) {
//                Minecraft.getInstance().execute(onLoadCallback);
//            }
//        }
//
//        public void initAssociated(List<EmitterAttachHandler.AttachData> associated) {
//            this.associated = associated;
//            updateAssociated();
//        }
//
//        private void updateAssociated() {
//            if (associated == null) return;
//            boolean disabled = !enabled;
//            for (EmitterAttachHandler.AttachData data : associated) {
//                data.disabled = disabled;
//            }
//            if (particle == null) return;
//            Minecraft.getInstance().execute(() -> {
//                for (ObjectBooleanPair<WithBlockParticleEmitter> pair : EmitterAttachHandler.attachedToBlockEmitters.values()) {
//                    WithBlockParticleEmitter emitter = pair.left();
//                    if (particle.equals(emitter.particleId)) {
//                        emitter.remove();
//                    }
//                }
//            });
//        }
//
//        public void markFailed() {
//            this.failed = true;
//            ParticleStorm.LOGGER.warn("Error get {} particle", configPath);
//        }
//
//        @Override
//        public String toString() {
//            return "ParticleConfig{" +
//                    "configPath='" + configPath + '\'' +
//                    '}';
//        }
//    }
}
