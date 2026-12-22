package org.mesdag.particlestorm.api;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.particles.ParticleGroup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.mesdag.particlestorm.particle.MolangParticleManager;
import org.mesdag.particlestorm.particle.ParticleEmitter;
import org.mesdag.particlestorm.particle.ParticlePreset;

import java.util.List;

public interface IMolangParticleInstance extends MolangInstance {
    default Particle self() {
        return (Particle) this;
    }

    int getAge();

    void setEmitter(ParticleEmitter emitter);

    ParticlePreset getPreset();

    @Nullable TextureAtlasSprite getSprite();

    Vector3f getAcceleration();

    Vector3f getFacingDirection();

    Vector3f getInitialSpeed();

    void setXRot(float x, boolean o);

    default void setXRot(float x) {
        setXRot(x, false);
    }

    void setYRot(float y, boolean o);

    default void setYRot(float y) {
        setYRot(y, false);
    }

    void setZRot(float z, boolean o);

    default void setZRot(float z) {
        setZRot(z, false);
    }

    void setZRotD(float delta);

    float getZRotD();

    void setCollisionDrag(float drag);

    void setCoefficientOfRestitution(float coefficient);

    void setExpireOnContact(boolean b);

    void setCollisionRadius(float radius);

    float getCollisionRadius();

    void setComponents(List<IParticleComponent> components);

    float getScaleU();

    float getScaleV();

    void setBillboardSize(float[] size);

    void setUvSize(float[] size);

    float[] getUvSize();

    void setUvStep(float[] step);

    float[] getUvStep();

    void setMaxFrame(int frame);

    int getMaxFrame();

    void setCurrentFrame(int frame);

    int getCurrentFrame();

    void setInsideKillPlane(boolean b);

    boolean isInsideKillPlane();

    void setParticleGroup(ParticleGroup group);

    void setLastTimeline(int last);

    int getLastTimeline();

    double getXd();

    double getYd();

    double getZd();

    double getX();

    double getY();

    double getZ();

    default Vector3f getWorldPosition(Vector3f dest, float partialTick) {
        return dest.set((float) getX(), (float) getY(), (float) getZ());
    }

    default @Nullable Quaternionf getLocalSpaceRotation() {
        return getEmitter().getLocalSpaceRotation();
    }

    default float getRenderScale() {
        return getEmitter().getLocalSpaceScale();
    }

    void setPos(double x, double y, double z, boolean o);

    void setColor(float red, float green, float blue, float alpha);

    void setUV(float u, float v, float w, float h);

    void setCollision(boolean bool);

    void discard();

    boolean isDiscarded();

    // region default
    default void moveDirectly(double dx, double dy, double dz) {
        float radius = getCollisionRadius();
        double px = getX() + dx;
        double py = getY() + dy;
        double pz = getZ() + dz;
        self().setBoundingBox(new AABB(
                px - radius,
                py,
                pz - radius,
                px + radius,
                py + radius + radius,
                pz + radius
        ));
        self().setLocationFromBoundingbox();
    }

    @Override
    default float tickAge() {
        return getAge() * getInvTickRate();
    }

    @Override
    default float tickLifetime() {
        return self().getLifetime() * getInvTickRate();
    }

    @Override
    default ResourceLocation getIdentity() {
        return getEmitter().particleId;
    }

    @Override
    default Vec3 getPosition() {
        return self().getPos();
    }

    @Override
    default @Nullable ParticleEmitterAttachable getAttached() {
        return getEmitter().getAttached();
    }

    @Override
    default float getInvTickRate() {
        return getEmitter().invTickRate;
    }

    default boolean isVisible(Camera camera, Frustum frustum, float partialTick) {
        return frustum.isVisible(self().getRenderBoundingBox(partialTick));
    }

    @Override
    default MolangParticleManager getManager() {
        return getEmitter().getManager();
    }

    // endregion
}
