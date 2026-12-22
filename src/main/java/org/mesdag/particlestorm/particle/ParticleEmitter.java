package org.mesdag.particlestorm.particle;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4x3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.api.IEmitterComponent;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.api.ParticleEmitterAttachable;
import org.mesdag.particlestorm.data.component.EmitterLifetime;
import org.mesdag.particlestorm.data.component.EmitterRate;
import org.mesdag.particlestorm.data.event.ParticleEffect;
import org.mesdag.particlestorm.data.molang.FloatMolangExp;
import org.mesdag.particlestorm.data.molang.MolangExp;
import org.mesdag.particlestorm.data.molang.VariableTable;
import org.mesdag.particlestorm.data.molang.compiler.MolangParser;
import org.mesdag.particlestorm.data.molang.compiler.value.Variable;

import java.util.ArrayList;
import java.util.List;

public class ParticleEmitter implements MolangInstance {
    public static final String TYPE_KEY = "type";
    public static final ResourceLocation TYPE = ParticleStorm.asResource("default");

    public final ResourceLocation type;
    public ResourceLocation particleId;
    public MolangExp expression;

    private transient Matrix4x3f localSpace;
    /// [#localSpace] 线性部分的统一缩放，见 [#getLocalSpaceScale()]。
    private transient float localSpaceScale = 1.0F;
    private transient @Nullable Boolean localPositionOverride;
    private transient @Nullable Boolean localRotationOverride;
    private transient @Nullable Boolean localVelocityOverride;
    private transient @Nullable Boolean localScaleOverride;

    protected transient EmitterPreset preset;
    protected transient VariableTable vars;
    protected transient List<IEmitterComponent> components;
    public transient ParticleEmitter parent;
    public transient @Nullable Runnable afterParentInit;
    protected transient @Nullable List<ParticleEmitter> children;
    public transient Vector3f inheritedParticleSpeed;
    public transient boolean isManual;

    protected float emitterRandom1;
    protected float emitterRandom2;
    protected float emitterRandom3;
    protected float emitterRandom4;
    public int id;

    public transient float invTickRate;
    public transient int age;
    public transient int lifetime;
    public transient boolean active = true;
    public transient int loopingTime;
    public transient int activeTime;
    public transient int fullLoopTime;
    protected transient MutableParticleGroup particleGroup;
    public transient float spawnChance;
    public transient int spawnRate;
    public transient boolean spawned;
    protected transient ParticleEmitterAttachable attached;
    public transient int lastTimeline;
    public transient float moveDist;
    public transient float moveDistO;
    public transient int lastTravelDist;
    public transient float[] cachedLooping;

    public transient final Level level;
    protected transient @Nullable MolangParticleManager manager;
    protected Vec3 pos;
    public Vec3 posO;
    private transient boolean removed;

    public ParticleEmitter(ResourceLocation type, Level level, Vec3 pos, ResourceLocation particleId, MolangExp expression) {
        this.type = type;
        this.level = level;
        setPos(pos);
        this.posO = pos;
        this.particleId = particleId;
        this.expression = expression;
        updateRandoms(level.random);
        this.invTickRate = 1.0F / level.tickRateManager().tickrate();
        init();
    }

    public ParticleEmitter(Level level, Vec3 pos, ResourceLocation particleId, MolangExp expression) {
        this(TYPE, level, pos, particleId, expression);
    }

    public ParticleEmitter(Level level, Vec3 pos, ResourceLocation particleId) {
        this(level, pos, particleId, MolangExp.EMPTY);
    }

    public ParticleEmitter(Level level, CompoundTag tag) {
        ResourceLocation type;
        try {
            type = ResourceLocation.parse(tag.getString(TYPE_KEY));
        } catch (Exception e) {
            type = TYPE;
        }
        this.type = type;
        this.level = level;
        deserialize(tag);
        this.invTickRate = 1.0F / level.tickRateManager().tickrate();
        init();
    }

    public ParticleEmitter(ParticleEmitter parent, ParticleEffect effect) {
        this.type = parent.type;
        this.manager = parent.manager;
        this.level = parent.level;
        setPos(parent.pos);
        this.posO = pos;
        this.particleId = effect.effect();
        this.expression = effect.preEffectExpression();
        updateRandoms(level.random);
        this.invTickRate = 1.0F / level.tickRateManager().tickrate();
        this.afterParentInit = () -> {
            switch (effect.type()) {
                case EMITTER -> {}
                case EMITTER_BOUND -> {
                    attach(parent.getAttached());
                    this.localSpace = parent.localSpace;
                    this.localSpaceScale = parent.localSpaceScale;
                }
                case PARTICLE -> this.isManual = true;
                case PARTICLE_WITH_VELOCITY -> {
                    this.isManual = true;
                    if (parent.getAttachedEntity() != null) {
                        this.inheritedParticleSpeed = parent.getAttachedEntity().getDeltaMovement().toVector3f();
                    }
                }
            }
        };
        createVars();
        setLocalSpaceMode(parent.localPositionOverride, parent.localRotationOverride,
                parent.localVelocityOverride, parent.localScaleOverride);
        addParent(parent);
        for (ParticleEffect.SharedVar shared : effect.sharedVars()) {
            Variable variable = parent.getVars().getVariable(shared.name());
            if (variable == null) {
                // 父发射器没有定义这个共享变量：用声明的默认值补一个，并放进父表，
                // 这样父子引用的是同一个 Variable；没有默认值就用 0，避免直接崩溃。
                variable = createSharedVariable(shared);
                parent.getVars().table.put(shared.name(), variable);
            }
            vars.table.put(shared.name(), variable);
        }
        initVars();
        createComponents();
    }

    private Variable createSharedVariable(ParticleEffect.SharedVar shared) {
        String name = shared.name();
        FloatMolangExp defaultValue = shared.defaultValue();
        if (defaultValue == null) {
            ParticleStorm.LOGGER.warn("Shared variable '{}' is not defined in parent; using 0", name);
            return new Variable(name, 0.0F);
        }
        try {
            defaultValue.compile(new MolangParser(vars));
            ParticleStorm.LOGGER.warn("Shared variable '{}' is not defined in parent; using default '{}'", name, defaultValue);
            return new Variable(name, defaultValue::calculate);
        } catch (RuntimeException e) {
            ParticleStorm.LOGGER.warn("Invalid default value for shared variable '{}': {}", name, defaultValue, e);
            return new Variable(name, 0.0F);
        }
    }

    public void attachEntity(@Nullable Entity entity) {
        attach((ParticleEmitterAttachable) entity);
    }

    public void attachBlock(@Nullable BlockEntity entity) {
        attach((ParticleEmitterAttachable) entity);
    }

    public void attach(@Nullable ParticleEmitterAttachable attachable) {
        if (attachable == null) {
            this.vars = new VariableTable(vars.table, preset.vars);
            this.attached = null;
        } else {
            VariableTable parent = attachable.getVariableTable();
            parent.setParent(preset.vars);
            this.vars = new VariableTable(vars.table, parent);
            this.attached = attachable;
        }
    }

    public @Nullable BlockEntity getAttachedBlock() {
        return attached instanceof BlockEntity entity ? entity : null;
    }

    protected void init() {
        createVars();
        initVars();
        createComponents();
    }

    /// 创建粒子用的预设。默认取引擎的加载数据。
    public ParticlePreset getParticlePreset() {
        return MolangParticleEngine.INSTANCE.id2Particle().get(particleId);
    }

    /// 发射器预设。默认取引擎的加载数据。
    public @Nullable EmitterPreset getEmitterPreset() {
        return MolangParticleEngine.INSTANCE.id2Emitter().get(particleId);
    }

    protected void createVars() {
        this.preset = getEmitterPreset();
        if (preset == null) {
            ParticleStorm.LOGGER.error("Unknown particle id: '{}', using default", particleId);
            this.preset = MolangParticleEngine.INSTANCE.id2Emitter().get(ResourceLocation.fromNamespaceAndPath("snowstorm", "loading"));
        }
        this.vars = new VariableTable(preset.vars);
    }

    protected void initVars() {
        if (expression != null && !expression.initialized()) {
            expression.compile(new MolangParser(vars));
            expression.calculate(this);
        }
    }

    protected void createComponents() {
        this.components = preset.components.stream().filter(e -> {
            e.apply(this);
            return e.requireUpdate();
        }).toList();
    }

    public synchronized void updateRandoms(RandomSource random) {
        this.emitterRandom1 = random.nextFloat();
        this.emitterRandom2 = random.nextFloat();
        this.emitterRandom3 = random.nextFloat();
        this.emitterRandom4 = random.nextFloat();
    }

    public void tick() {
        this.invTickRate = 1.0F / level.tickRateManager().tickrate();
        this.moveDistO = moveDist;
        this.posO = pos;

        if (attached != null) {
            if (attached.isDiscarded()) {
                remove();
                return;
            }
            Vec3 p = attached.getPos();
            updatePos(p.x, p.y, p.z);
        }

        for (IEmitterComponent component : components) {
            if (active || component instanceof EmitterLifetime.Looping) {
                component.update(this);
            }
        }
        this.age++;

        if (!posO.equals(pos)) {
            this.moveDist += (float) pos.subtract(posO).length();
        }

        if (afterParentInit != null && parent != null) {
            afterParentInit.run();
            this.afterParentInit = null;
        }

        if (parent != null && parent.isRemoved()) {
            remove();
        } else if (isManual || preset.emitterRateType == EmitterRate.Type.MANUAL) {
            remove();
        }
    }

    protected void updatePos(double x, double y, double z) {
        if (isLocalSpace()) {
            x += localSpace.m30();
            y += localSpace.m31();
            z += localSpace.m32();
        }
        this.pos = new Vec3(x, y, z);
    }

    /// Override this emitter's local-space flags. A null value uses the corresponding particle definition setting.
    /// Child emitters inherit the overrides and resolve unset flags against their own definitions.
    public final void setLocalSpaceMode(@Nullable Boolean position, @Nullable Boolean rotation,
                                         @Nullable Boolean velocity, @Nullable Boolean scale) {
        boolean localPosition = position != null ? position : preset.localPosition;
        boolean localRotation = rotation != null ? rotation : preset.localRotation;
        if (localRotation && !localPosition) {
            throw new IllegalArgumentException("Local rotation requires local position");
        }
        localPositionOverride = position;
        localRotationOverride = rotation;
        localVelocityOverride = velocity;
        localScaleOverride = scale;
    }

    public boolean isLocalPosition() {
        return localPositionOverride != null ? localPositionOverride : preset.localPosition;
    }

    public boolean isLocalRotation() {
        return localRotationOverride != null ? localRotationOverride : preset.localRotation;
    }

    public boolean isLocalVelocity() {
        return localVelocityOverride != null ? localVelocityOverride : preset.localVelocity;
    }

    public boolean isLocalScale() {
        return localScaleOverride != null ? localScaleOverride : preset.localScale;
    }

    public void local2World(Vector3f vec, float partialTick) {
        if (!isLocalSpace() || !isLocalPosition()) return;
        if (isLocalRotation()) {
            vec.mulDirection(localSpace);
        } else if (isLocalScale() && localSpaceScale != 1.0F) {
            vec.mul(localSpaceScale);
        }
        vec.add(
                (float) Mth.lerp(partialTick, posO.x, pos.x),
                (float) Mth.lerp(partialTick, posO.y, pos.y),
                (float) Mth.lerp(partialTick, posO.z, pos.z)
        );
    }

    public final boolean isLocalSpace() {
        return localSpace != null;
    }

    public final Matrix4x3f getLocalSpace() {
        return localSpace;
    }

    /// 本地空间的统一缩放。
    ///
    /// 本地空间粒子挂在被缩放的实体/骨骼上时，[#local2World] 会把本地空间矩阵的缩放作用到粒子上，
    /// 渲染大小也必须乘上同一个系数，否则会出现「粒子位置被放大、贴图大小不变」。
    ///
    /// 非等比缩放取三个轴缩放系数的几何平均值（体积等效的等比缩放）。
    /// 没有本地空间（或矩阵退化）时返回 1。
    public final float getLocalSpaceScale() {
        return isLocalScale() ? localSpaceScale : 1;
    }

    private static final Quaternionf spaceRotation = new Quaternionf();
    private static final Vector3f localSpaceAxes = new Vector3f();

    private static float computeLocalSpaceScale(@Nullable Matrix4x3f space) {
        if (space == null) return 1.0F;
        space.getScale(localSpaceAxes);
        float product = localSpaceAxes.x * localSpaceAxes.y * localSpaceAxes.z;
        if (!Float.isFinite(product) || product < 0.0F) return 1.0F;
        return (float) Math.cbrt(product);
    }

    /// 本地空间 -> 世界空间的旋转。
    ///
    /// 返回 null 表示粒子的朝向本来就定义在世界空间中（不是本地空间，或未启用 [EmitterPreset#localRotation]）。
    public final @Nullable Quaternionf getLocalSpaceRotation() {
        if (localSpace != null && isLocalRotation()) {
            // localSpace 的线性部分含实体/骨骼缩放。getNormalizedRotation 只适用于纯旋转矩阵，
            // 直接把带缩放的矩阵传进去会把缩放混进四元数：缩放不为 1 时提取出的旋转角是错的
            // （缩放越大、骨骼转角越大误差越大），表现为粒子贴图朝向乱转、边缘穿出方块。
            // getUnnormalizedRotation 会先按轴归一化，只保留旋转。
            localSpace.getUnnormalizedRotation(spaceRotation);
            float lengthSq = spaceRotation.lengthSquared();
            if (!Float.isFinite(lengthSq) || lengthSq < 1.0E-12F) {
                // 矩阵退化（例如缩放为 0）：不做旋转，避免 NaN 传到顶点
                return null;
            }
            return spaceRotation.normalize();
        }
        return null;
    }

    public final void setLocalSpace(@Nullable Matrix4x3f space) {
        setLocalSpace(space, true);
    }

    public final void setLocalSpace(@Nullable Matrix4x3f space, boolean updatePos) {
        this.localSpace = space;
        this.localSpaceScale = computeLocalSpaceScale(space);
        if (updatePos) {
            if (attached == null) {
                updatePos(getX(), getY(), getZ());
            } else {
                Vec3 p = attached.getPos();
                updatePos(p.x, p.y, p.z);
            }
        }
    }

    /** The manager that owns this emitter, or null before it has been added. */
    public @Nullable MolangParticleManager getManager() {
        return manager;
    }

    @ApiStatus.Internal
    public void setManager(@Nullable MolangParticleManager manager) {
        this.manager = manager;
    }

    public void remove() {
        this.removed = true;
    }

    @Contract(value = "true -> !null", pure = true)
    public @Nullable List<ParticleEmitter> getChildren(boolean create) {
        if (create && children == null) {
            this.children = new ArrayList<>();
        }
        return children;
    }

    public void onRemove() {
        if (children != null) {
            children.removeIf(child -> {
                child.parent = null;
                child.remove();
                return true;
            });
        }
        if (preset != null && preset.lifetimeEvents != null) {
            preset.lifetimeEvents.onExpiration(this);
        }
    }

    public void addParent(ParticleEmitter parent) {
        parent.getChildren(true).add(this);
        this.parent = parent;
    }

    public boolean isRemoved() {
        return removed || (attached != null && attached.isDiscarded());
    }

    public void setPos(Vec3 pos) {
        this.pos = pos;
    }

    public EmitterPreset getPreset() {
        return preset;
    }

    public void deserialize(CompoundTag tag) {
        this.particleId = ResourceLocation.parse(tag.getString("particleId"));
        this.expression = new MolangExp(tag.getString("expression"));
        this.emitterRandom1 = tag.getFloat("emitterRandom1");
        this.emitterRandom2 = tag.getFloat("emitterRandom2");
        this.emitterRandom3 = tag.getFloat("emitterRandom3");
        this.emitterRandom4 = tag.getFloat("emitterRandom4");
        this.posO = this.pos = new Vec3(tag.getDouble("posX"), tag.getDouble("posY"), tag.getDouble("posZ"));
    }

    public final CompoundTag serialize() {
        CompoundTag tag = new CompoundTag();
        tag.putString(TYPE_KEY, type.toString());
        serialize(tag);
        return tag;
    }

    public void serialize(CompoundTag tag) {
        tag.putString("particleId", particleId.toString());
        tag.putString("expression", expression.getExpStr());
        tag.putDouble("emitterRandom1", emitterRandom1);
        tag.putDouble("emitterRandom2", emitterRandom2);
        tag.putDouble("emitterRandom3", emitterRandom3);
        tag.putDouble("emitterRandom4", emitterRandom4);
        tag.putDouble("posX", pos.x);
        tag.putDouble("posY", pos.y);
        tag.putDouble("posZ", pos.z);
    }

    public double getX() {
        return pos.x;
    }

    public double getY() {
        return pos.y;
    }

    public double getZ() {
        return pos.z;
    }

    public MutableParticleGroup getParticleGroup() {
        if (particleGroup == null) this.particleGroup = new MutableParticleGroup(16384);
        return particleGroup;
    }

    @Override
    public VariableTable getVars() {
        return vars;
    }

    @Override
    public Level getLevel() {
        return level;
    }

    @Override
    public float tickAge() {
        return age * invTickRate;
    }

    @Override
    public float tickLifetime() {
        return lifetime * invTickRate;
    }

    @Override
    public float getRandom1() {
        return emitterRandom1;
    }

    @Override
    public float getRandom2() {
        return emitterRandom2;
    }

    @Override
    public float getRandom3() {
        return emitterRandom3;
    }

    @Override
    public float getRandom4() {
        return emitterRandom4;
    }

    @Override
    public ResourceLocation getIdentity() {
        return particleId;
    }

    @Override
    public Vec3 getPosition() {
        return pos;
    }

    @Override
    public @Nullable ParticleEmitterAttachable getAttached() {
        return attached;
    }

    @Override
    public float getInvTickRate() {
        return invTickRate;
    }

    @Override
    public ParticleEmitter getEmitter() {
        return this;
    }
}
