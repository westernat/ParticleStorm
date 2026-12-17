package org.mesdag.particlestorm;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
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
import net.minecraft.server.packs.PackType;
import net.minecraft.util.Mth;
import org.mesdag.particlestorm.api.*;
import org.mesdag.particlestorm.api.geckolib.GeckoLibHelper;
import org.mesdag.particlestorm.data.component.*;
import org.mesdag.particlestorm.data.event.*;
import org.mesdag.particlestorm.network.EmitterAttachPacketS2C;
import org.mesdag.particlestorm.network.EmitterCreationPacketS2C;
import org.mesdag.particlestorm.network.EmitterRemovalPacketS2C;
import org.mesdag.particlestorm.particle.MolangParticleCommand;
import org.mesdag.particlestorm.particle.MolangParticleEngine;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import org.mesdag.particlestorm.particle.attach.EmitterAttachHandler;

import java.util.Queue;

public final class PSGameClient implements ClientModInitializer {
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

    @Override
    public void onInitializeClient() {
        CoreShaderRegistrationCallback.EVENT.register(context -> context.register(ParticleStorm.asResource("particle_no_discard"), DefaultVertexFormat.PARTICLE, shader -> particleNoDiscard = shader));
        PSClientConfigs.onLoad();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> MolangParticleCommand.registerClient(dispatcher));

        if (ParticleStorm.GECKOLIB_LOADED) {
            GeckoLibHelper.postEvent();
            if (ParticleStorm.DEBUG) {
                GeckoLibHelper.registerRenderers();
            }
        }
        EmitterAttachHandler.postEvent();

        registerComponents();
        registerEventNodes();
        RegisterCustomEmitterTypeEvent.postEvent();
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(MolangParticleEngine.INSTANCE);

        ClientTickEvents.START_CLIENT_TICK.register(PSGameClient::clientTick$Pre);
        WorldRenderEvents.AFTER_ENTITIES.register(PSGameClient::renderLevelStage);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> EmitterAttachHandler.clearEmitters());

        ClientPlayNetworking.registerGlobalReceiver(EmitterAttachPacketS2C.TYPE, EmitterAttachPacketS2C::handle);
        ClientPlayNetworking.registerGlobalReceiver(EmitterCreationPacketS2C.TYPE, EmitterCreationPacketS2C::handle);
        ClientPlayNetworking.registerGlobalReceiver(EmitterRemovalPacketS2C.TYPE, EmitterRemovalPacketS2C::handle);
    }

    public static void clientTick$Pre(Minecraft minecraft) {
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

    public static void renderLevelStage(WorldRenderContext context) {
        if (!ParticleStorm.DEBUG) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || !minecraft.getEntityRenderDispatcher().shouldRenderHitBoxes()) return;
        PoseStack poseStack = context.matrixStack();
        MultiBufferSource.BufferSource bufferSource = minecraft.renderBuffers().bufferSource();
        Camera camera = context.camera();
        double camX = camera.getPosition().x;
        double camY = camera.getPosition().y;
        double camZ = camera.getPosition().z;
        float partialTick = context.tickDelta();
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

        RegisterCustomComponentEvent.EVENT.invoker().accept(new RegisterCustomComponentEvent());
        RegisterComponentGridEvent.postEvent();
    }

    private static void registerEventNodes() {
        IEventNode.register("sequence", EventSequence.CODEC);
        IEventNode.register("randomize", EventRandomize.CODEC);
        IEventNode.register("particle_effect", ParticleEffect.CODEC);
        IEventNode.register("sound_effect", SoundEffect.CODEC);
        IEventNode.register("expression", NodeMolangExp.CODEC);
        IEventNode.register("log", EventLog.CODEC);

        RegisterCustomEventNodeEvent.EVENT.invoker().accept(new RegisterCustomEventNodeEvent());
    }
}
