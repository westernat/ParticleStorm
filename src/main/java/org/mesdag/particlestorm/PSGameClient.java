package org.mesdag.particlestorm;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.mesdag.particlestorm.api.*;
import org.mesdag.particlestorm.api.geckolib.GeckoLibHelper;
import org.mesdag.particlestorm.data.component.*;
import org.mesdag.particlestorm.data.event.*;
import org.mesdag.particlestorm.particle.MolangParticleCommand;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.MolangParticleInstance;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import org.mesdag.particlestorm.particle.attach.EmitterAttachHandler;

import java.io.IOException;
import java.util.Queue;

@Mod.EventBusSubscriber(modid = ParticleStorm.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PSGameClient {
    public static final ParticleRenderType PARTICLE_ADD = new IDepthPrepassParticleType() {
        @Override
        public void begin(BufferBuilder builder, TextureManager textureManager) {
            RenderSystem.depthMask(false);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        public String toString() {
            return "PARTICLE_ADD";
        }
    };
    public static final ParticleRenderType PARTICLE_BLEND = new IDepthPrepassParticleType() {
        @Override
        public void begin(BufferBuilder builder, TextureManager textureManager) {
            RenderSystem.depthMask(false);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        public String toString() {
            return "PARTICLE_BLEND";
        }
    };
    public static final ReferenceSet<ParticleRenderType> OPAQUE = Util.make(new ReferenceOpenHashSet<>(), set -> {
        set.add(ParticleRenderType.PARTICLE_SHEET_OPAQUE);
        set.add(ParticleRenderType.PARTICLE_SHEET_LIT);
    });

    private static ShaderInstance particleNoDiscard;

    public static ShaderInstance getParticleNoDiscardShader() {
        return particleNoDiscard;
    }

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), ParticleStorm.asResource("particle_no_discard"), DefaultVertexFormat.PARTICLE), instance -> particleNoDiscard = instance);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (ParticleStorm.DEBUG && ParticleStorm.GECKOLIB_LOADED) {
            GeckoLibHelper.registerRenderers(event);
        }
    }

    @SubscribeEvent
    public static void modConfig$Loading(ModConfigEvent.Loading event) {
        if (ParticleStorm.MODID.equals(event.getConfig().getModId())) {
            PSClientConfigs.onLoad();
        }
    }

    @SubscribeEvent
    public static void modConfig$Reloading(ModConfigEvent.Reloading event) {
        if (ParticleStorm.MODID.equals(event.getConfig().getModId())) {
            PSClientConfigs.onLoad();
        }
    }

    public static void clientNetwork$LoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        EmitterAttachHandler.clearEmitters();
        if (ParticleStorm.GECKOLIB_LOADED) {
            GeckoLibHelper.clearReloadCallbacks();
        }
    }

    public static void clientTick$Pre(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null && !minecraft.isPaused()) {
            MolangParticleEngine.INSTANCE.tick(minecraft, player);
            if (PSClientConfigs.emitterAutoRemoveIntervalTick <= 1 || player.clientLevel.getGameTime() % PSClientConfigs.emitterAutoRemoveIntervalTick == 0) {
                Camera camera = minecraft.gameRenderer.getMainCamera();
                if (camera.isInitialized()) {
                    EmitterAttachHandler.tick(camera);
                }
            }
        }
    }

    public static void renderLevelStage(RenderLevelStageEvent event) {
        if (!ParticleStorm.DEBUG || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || !minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes()) return;
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
        Camera camera = event.getCamera();
        double camX = camera.getPosition().x;
        double camY = camera.getPosition().y;
        double camZ = camera.getPosition().z;
        float partialTick = event.getPartialTick();
        var iterator = MolangParticleEngine.INSTANCE.getEmitters();
        while (iterator.hasNext()) {
            ParticleEmitter emitter = iterator.next().getValue();
            double x = Mth.lerp(partialTick, emitter.posO.x, emitter.getX());
            double y = Mth.lerp(partialTick, emitter.posO.y, emitter.getY());
            double z = Mth.lerp(partialTick, emitter.posO.z, emitter.getZ());
            double size = 0.5 * emitter.getLocalSpaceScale();
            DebugRenderer.renderFloatingText(poseStack, bufferSource, emitter.particleId.toString(), x, y + size, z, 0xFFFFFF);
            DebugRenderer.renderFloatingText(poseStack, bufferSource, "id: " + emitter.id, x, y + 0.3, z, 0xFFFFFF);
            Queue<IMolangParticleInstance> queue = MolangParticleEngine.INSTANCE.getParticlesForEmitter(emitter);
            int count = queue == null ? 0 : queue.size();
            DebugRenderer.renderFloatingText(poseStack, bufferSource, "particles: " + count, x, y + 0.1, z, count >= emitter.getParticleGroup().getLimit() ? 0xFF0000 : 0xFFFFFF);
            poseStack.pushPose();
            poseStack.translate(x - camX, y - camY, z - camZ);
            LevelRenderer.renderLineBox(poseStack, bufferSource.getBuffer(RenderType.lines()), -size, -size, -size, size, size, size, 0, 1, 0, 1);
            poseStack.popPose();
        }
    }

    @SubscribeEvent
    public static void reload(RegisterClientReloadListenersEvent event) {
        registerComponents();
        registerEventNodes();
        RegisterCustomEmitterTypeEvent.postEvent();
        event.registerReloadListener(MolangParticleEngine.INSTANCE);
    }

    @SubscribeEvent
    public static void registerCustomParticleType(RegisterCustomParticleTypeEvent event) {
        event.registerWithSprites(ParticleStorm.MOLANG.get(), (emitter, particlePreset, level, x, y, z, sprites) ->
                new MolangParticleInstance(particlePreset, level, x, y, z, sprites)
        );
    }

    private static void registerComponents() {
        IComponent.register(EmitterLocalSpace.ID, EmitterLocalSpace.CODEC);
        IComponent.register(EmitterInitialization.ID, EmitterInitialization.CODEC);

        IComponent.register(EmitterRate.Instant.ID, EmitterRate.Instant.CODEC);
        IComponent.register(EmitterRate.Steady.ID, EmitterRate.Steady.CODEC);
        IComponent.register(EmitterRate.Manual.ID, EmitterRate.Manual.CODEC);

        IComponent.register(EmitterLifetime.Looping.ID, EmitterLifetime.Looping.CODEC);
        IComponent.register(EmitterLifetime.Once.ID, EmitterLifetime.Once.CODEC);
        IComponent.register(EmitterLifetime.Expression.ID, EmitterLifetime.Expression.CODEC);
        IComponent.register(EmitterLifetimeEvents.ID, EmitterLifetimeEvents.CODEC);

        IComponent.register(EmitterShape.Point.ID, EmitterShape.Point.CODEC);
        IComponent.register(EmitterShape.Sphere.ID, EmitterShape.Sphere.CODEC);
        IComponent.register(EmitterShape.Box.ID, EmitterShape.Box.CODEC);
        IComponent.register(EmitterShape.EntityAABB.ID, EmitterShape.EntityAABB.CODEC);
        IComponent.register(EmitterShape.Disc.ID, EmitterShape.Disc.CODEC);
        IComponent.register(EmitterMultiShape.ID, EmitterMultiShape.CODEC);

        IComponent.register(ParticleInitialSpeed.ID, ParticleInitialSpeed.CODEC);
        IComponent.register(ParticleInitialSpin.ID, ParticleInitialSpin.CODEC);
        IComponent.register(ParticleInitialization.ID, ParticleInitialization.CODEC);

        IComponent.register(ParticleMotionDynamic.ID, ParticleMotionDynamic.CODEC);
        IComponent.register(ParticleMotionParametric.ID, ParticleMotionParametric.CODEC);
        IComponent.register(ParticleMotionCollision.ID, ParticleMotionCollision.CODEC);

        IComponent.register(ParticleAppearanceBillboard.ID, ParticleAppearanceBillboard.CODEC);
        IComponent.register(ParticleAppearanceTinting.ID, ParticleAppearanceTinting.CODEC);
        IComponent.register(ParticleAppearanceLighting.ID, ParticleAppearanceLighting.CODEC);

        IComponent.register(ParticleLifetimeExpression.ID, ParticleLifetimeExpression.CODEC);
        IComponent.register(ParticleLifeTimeEvents.ID, ParticleLifeTimeEvents.CODEC);
        IComponent.register(ParticleLifetimeKillPlane.ID, ParticleLifetimeKillPlane.CODEC);
        IComponent.register(ParticleExpireIfInBlocks.ID, ParticleExpireIfInBlocks.CODEC);
        IComponent.register(ParticleExpireIfNotInBlocks.ID, ParticleExpireIfNotInBlocks.CODEC);

        ModLoader.get().postEvent(new RegisterCustomComponentEvent());
        org.mesdag.particlestorm.api.RegisterComponentGridEvent.postEvent();
    }

    private static void registerEventNodes() {
        IEventNode.register("sequence", EventSequence.CODEC);
        IEventNode.register("weight", EventRandomize.Weight.CODEC);
        IEventNode.register("randomize", EventRandomize.CODEC);
        IEventNode.register("particle_effect", ParticleEffect.CODEC);
        IEventNode.register("sound_effect", SoundEffect.CODEC);
        IEventNode.register("expression", NodeMolangExp.CODEC);
        IEventNode.register("log", EventLog.CODEC);

        ModLoader.get().postEvent(new RegisterCustomEventNodeEvent());
    }

    @SubscribeEvent
    public static void fmlClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            if (ParticleStorm.GECKOLIB_LOADED) {
                GeckoLibHelper.postEvent();
            }
            EmitterAttachHandler.postEvent();
        });
    }

    public static void registerClientCommands(RegisterClientCommandsEvent event) {
        MolangParticleCommand.registerClient(event.getDispatcher());
    }
}
