package org.mesdag.particlestorm.particle;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.particles.ParticleGroup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.mesdag.particlestorm.PSClientConfigs;
import org.mesdag.particlestorm.PSGameClient;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.api.IDepthPrepassParticleType;
import org.mesdag.particlestorm.api.IMolangParticleInstance;
import org.mesdag.particlestorm.api.IntAllocator;
import org.mesdag.particlestorm.api.RegisterCustomEmitterTypeEvent;

import java.util.ArrayDeque;
import java.util.Optional;
import java.util.Queue;
import java.util.function.Predicate;

public class MolangParticleManager {
    protected static final Reference2ObjectOpenHashMap<ParticleRenderType, VertexBuffer> PARTICLE_BUFFERS = new Reference2ObjectOpenHashMap<>();
    protected static final IntAllocator ALLOCATOR = new IntAllocator(1);

    protected final Queue<ParticleEmitter> emittersToAdd = new ArrayDeque<>();
    protected final Int2ObjectOpenHashMap<ParticleEmitter> pendingEmitters = new Int2ObjectOpenHashMap<>();
    protected final Int2ObjectOpenHashMap<ParticleEmitter> emitters = new Int2ObjectOpenHashMap<>();
    protected final Int2ObjectOpenHashMap<Queue<IMolangParticleInstance>> particlesForEmitter = new Int2ObjectOpenHashMap<>();
    protected final Queue<IMolangParticleInstance> particlesToAdd = new ArrayDeque<>();
    protected final Reference2ObjectOpenHashMap<ParticleRenderType, Queue<IMolangParticleInstance>> groupedParticles = new Reference2ObjectOpenHashMap<>();

    @SuppressWarnings("CallToPrintStackTrace")
    public void tick(Minecraft minecraft, LocalPlayer player) {
        if (!emittersToAdd.isEmpty()) {
            ParticleEmitter emitter;
            while ((emitter = emittersToAdd.poll()) != null) {
                pendingEmitters.remove(emitter.id);
                emitters.put(emitter.id, emitter);
            }
        }
        if (!emitters.isEmpty()) {
            int renderDistSqr = Mth.square(minecraft.options.renderDistance().get() * 16);
            var iterator = emitters.int2ObjectEntrySet().fastIterator();
            while (iterator.hasNext()) {
                ParticleEmitter emitter = iterator.next().getValue();
                try {
                    if (emitter.isRemoved() || emitter.level.dimension() != player.clientLevel.dimension()) {
                        emitter.onRemove();
                        removeEmitterNoUpdate(emitter);
                        iterator.remove();
                    } else if (Mth.lengthSquared(
                            emitter.getPosition().x - player.getX(),
                            emitter.getPosition().z - player.getZ()
                    ) < renderDistSqr) {
                        emitter.tick();
                    }
                } catch (Throwable e) {
                    ParticleStorm.LOGGER.warn("Error ticking emitter: {}", e.getMessage());
                    e.printStackTrace();
                    if (emitter != null) {
                        removeEmitterNoUpdate(emitter);
                    }
                    iterator.remove();
                }
            }
        }
        if (!particlesToAdd.isEmpty()) {
            for (IMolangParticleInstance instance : particlesToAdd) {
                particlesForEmitter.computeIfAbsent(instance.getEmitter().id, i -> new ArrayDeque<>()).add(instance);
                groupedParticles.computeIfAbsent(instance.self().getRenderType(), o -> new ArrayDeque<>()).add(instance);
            }
            particlesToAdd.clear();
        }
        if (!groupedParticles.isEmpty()) {
            var iterator = groupedParticles.reference2ObjectEntrySet().fastIterator();
            while (iterator.hasNext()) {
                iterator.next().getValue().removeIf(instance -> {
                    try {
                        instance.self().tick();
                        return instance.isDiscarded();
                    } catch (Throwable e) {
                        ParticleStorm.LOGGER.warn("Error ticking particle: {}", e.getMessage());
                        e.printStackTrace();
                        instance.discard();
                        return true;
                    }
                });
            }
        }
        if (!particlesForEmitter.isEmpty()) {
            var iterator = particlesForEmitter.int2ObjectEntrySet().fastIterator();
            while (iterator.hasNext()) {
                iterator.next().getValue().removeIf(IMolangParticleInstance::isDiscarded);
            }
        }
    }

    public void addParticle(IMolangParticleInstance instance) {
        Optional<ParticleGroup> optional = instance.self().getParticleGroup();
        if (optional.isPresent()) {
            Queue<IMolangParticleInstance> queue = particlesForEmitter.get(instance.getEmitter().id);
            if (queue == null || queue.size() < optional.get().getLimit()) {
                particlesToAdd.add(instance);
            }
        } else {
            particlesToAdd.add(instance);
        }
    }

    public void addEmitter(ParticleEmitter emitter) {
        emitter.id = ALLOCATOR.allocate();
        emittersToAdd.add(emitter);
        pendingEmitters.put(emitter.id, emitter);
    }

    /// 丢弃还没并入的发射器（清场/重置时用，避免 id 泄漏）。
    private void discardPendingEmitters() {
        ParticleEmitter emitter;
        while ((emitter = emittersToAdd.poll()) != null) {
            emitter.onRemove();
            releaseId(emitter.id);
        }
        pendingEmitters.clear();
    }

    public ParticleEmitter loadEmitter(Level level, int id, CompoundTag tag) {
        ParticleEmitter emitter = RegisterCustomEmitterTypeEvent.create(level, tag);
        emitter.id = id;
        emitters.put(id, emitter);
        if (ALLOCATOR.forceAllocate(id)) {
            ParticleStorm.LOGGER.warn("There was an emitter exist before, now replaced");
        }
        return emitter;
    }

    public @Nullable ParticleEmitter removeEmitter(int id) {
        ParticleEmitter removed = emitters.remove(id);
        if (removed != null) {
            removed.onRemove();
            releaseId(id);
            particlesForEmitter.remove(id);
            return removed;
        }
        ParticleEmitter pending = pendingEmitters.remove(id);
        if (pending == null) {
            return null;
        }
        emittersToAdd.remove(pending);
        pending.onRemove();
        releaseId(id);
        particlesForEmitter.remove(id);
        return pending;
    }

    @ApiStatus.Internal
    public void clearScene() {
        discardPendingEmitters();
        if (!emitters.isEmpty()) {
            ObjectIterator<Int2ObjectMap.Entry<ParticleEmitter>> iterator = emitters.int2ObjectEntrySet().fastIterator();
            while (iterator.hasNext()) {
                ParticleEmitter emitter = iterator.next().getValue();
                emitter.onRemove();
                releaseId(emitter.id);
                iterator.remove();
            }
        }
        particlesForEmitter.clear();
        particlesToAdd.clear();
        groupedParticles.clear();
    }

    protected void removeEmitterNoUpdate(ParticleEmitter emitter) {
        emitter.remove();
        releaseId(emitter.id);
        particlesForEmitter.remove(emitter.id);
    }

    protected void releaseId(int id) {
        ALLOCATOR.release(id);
    }

    public void removeAll() {
        discardPendingEmitters();
        if (!emitters.isEmpty()) {
            ObjectIterator<Int2ObjectMap.Entry<ParticleEmitter>> iterator = emitters.int2ObjectEntrySet().fastIterator();
            while (iterator.hasNext()) {
                iterator.next().getValue().remove();
                iterator.remove();
            }
        }
        particlesForEmitter.clear();
        particlesToAdd.clear();
        groupedParticles.clear();
        ALLOCATOR.clear();
    }

    public boolean contains(int id) {
        return ALLOCATOR.isAllocated(id);
    }

    public @Nullable ParticleEmitter getEmitter(int id) {
        ParticleEmitter emitter = emitters.get(id);
        return emitter != null ? emitter : pendingEmitters.get(id);
    }

    public @Nullable Queue<IMolangParticleInstance> getParticlesForEmitter(ParticleEmitter emitter) {
        return particlesForEmitter.get(emitter.id);
    }

    public ObjectIterator<Int2ObjectMap.Entry<ParticleEmitter>> getEmitters() {
        return emitters.int2ObjectEntrySet().fastIterator();
    }

    @ApiStatus.Internal
    public @Nullable ParticleEmitter peekPendingEmitter() {
        return emittersToAdd.peek();
    }

    public int totalEmitterCount() {
        return emitters.size();
    }

    public int totalParticleCount() {
        return groupedParticles.values().stream().mapToInt(Queue::size).sum();
    }

    public void renderParticles(LightTexture lightTexture, TextureManager textureManager, Camera camera, float partialTick, Frustum frustum, Predicate<ParticleRenderType> renderTypePredicate) {
        renderParticles(lightTexture, textureManager, null, camera, partialTick, frustum, renderTypePredicate);
    }

    public void renderParticles(LightTexture lightTexture, TextureManager textureManager, @Nullable PoseStack poseStack, Camera camera, float partialTick, Frustum frustum, Predicate<ParticleRenderType> renderTypePredicate) {
        if (groupedParticles.isEmpty()) return;
        lightTexture.turnOnLightLayer();
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        if (cull) {
            RenderSystem.disableCull();
        }
        RenderSystem.enableDepthTest();
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE2);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
        if (poseStack != null) {
            PoseStack posestack = RenderSystem.getModelViewStack();
            posestack.pushPose();
            posestack.mulPoseMatrix(poseStack.last().pose());
            RenderSystem.applyModelViewMatrix();
        }
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder builder = tesselator.getBuilder();
        var iterator = groupedParticles.reference2ObjectEntrySet().fastIterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            ParticleRenderType type = entry.getKey();
            if (type == ParticleRenderType.NO_RENDER || !renderTypePredicate.test(type)) continue;
            Queue<IMolangParticleInstance> queue = entry.getValue();
            if (queue.isEmpty()) continue;

            RenderSystem.setShader(!ParticleStorm.OCULUS_LOADED && !PSGameClient.OPAQUE.contains(type)
                    ? PSGameClient::getParticleNoDiscardShader
                    : GameRenderer::getParticleShader);
            type.begin(builder, textureManager);

            for (IMolangParticleInstance instance : queue) {
                renderInstance(instance, builder, camera, frustum, partialTick);
            }

            if (PSClientConfigs.depthPrepass && type instanceof IDepthPrepassParticleType) {
                drawWithDepthPrepass(type, builder.end());
            } else {
                type.end(tesselator);
            }
        }
        if (poseStack != null) {
            RenderSystem.getModelViewStack().popPose();
            RenderSystem.applyModelViewMatrix();
        }
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        lightTexture.turnOffLightLayer();
        if (cull) {
            RenderSystem.enableCull();
        }
    }

    private static void drawWithDepthPrepass(ParticleRenderType type, BufferBuilder.RenderedBuffer mesh) {
        if (mesh.isEmpty()) {
            mesh.release();
            return;
        }
        VertexBuffer buffer = PARTICLE_BUFFERS.computeIfAbsent(type, t -> new VertexBuffer(VertexBuffer.Usage.DYNAMIC));
        buffer.bind();
        buffer.upload(mesh);
        Matrix4f modelView = RenderSystem.getModelViewMatrix();
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        buffer.drawWithShader(modelView, projection, RenderSystem.getShader());
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(false, false, false, false);
        buffer.drawWithShader(modelView, projection, GameRenderer.getParticleShader());
        RenderSystem.colorMask(true, true, true, true);
        VertexBuffer.unbind();
    }

    private void renderInstance(IMolangParticleInstance instance, BufferBuilder builder, Camera camera, Frustum frustum, float partialTick) {
        if (!instance.isVisible(camera, frustum, partialTick)) {
            return;
        }
        try {
            instance.self().render(builder, camera, partialTick);
        } catch (Throwable e) {
            CrashReport report = CrashReport.forThrowable(e, "Rendering Molang Particle");
            CrashReportCategory category = report.addCategory("Molang Particle being rendered");
            category.setDetail("Molang Particle Id", () -> instance.getEmitter().particleId.toString());
            throw new ReportedException(report);
        }
    }
}
