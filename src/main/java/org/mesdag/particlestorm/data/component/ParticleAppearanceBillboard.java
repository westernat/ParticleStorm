package org.mesdag.particlestorm.data.component;


import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.util.StringRepresentable;
import org.mesdag.particlestorm.ParticleStorm;
import org.mesdag.particlestorm.api.IMolangParticleInstance;
import org.mesdag.particlestorm.api.IParticleComponent;
import org.mesdag.particlestorm.data.DuplicateFieldDecoder;
import org.mesdag.particlestorm.data.molang.FloatMolangExp;
import org.mesdag.particlestorm.data.molang.FloatMolangExp2;
import org.mesdag.particlestorm.data.molang.FloatMolangExp3;
import org.mesdag.particlestorm.data.molang.MolangExp;

import java.util.List;
import java.util.Locale;

public record ParticleAppearanceBillboard(FloatMolangExp2 size, FaceCameraMode faceCameraMode, Direction direction, UV uv) implements IParticleComponent {
    public static final ResourceLocation ID = ResourceLocation.withDefaultNamespace("particle_appearance_billboard");
    public static final Codec<ParticleAppearanceBillboard> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FloatMolangExp2.CODEC.fieldOf("size").forGetter(ParticleAppearanceBillboard::size),
            DuplicateFieldDecoder.fieldOf(FaceCameraMode.CODEC, "face_camera_mode", "facing_camera_mode").forGetter(ParticleAppearanceBillboard::faceCameraMode),
            Direction.CODEC.optionalFieldOf("direction", Direction.DEFAULT).forGetter(ParticleAppearanceBillboard::direction),
            ParticleStorm.lenientOptionalFieldOf(UV.CODEC, "uv", () -> UV.EMPTY).forGetter(ParticleAppearanceBillboard::uv)
    ).apply(instance, ParticleAppearanceBillboard::new));

    @Override
    public Codec<ParticleAppearanceBillboard> codec() {
        return CODEC;
    }

    @Override
    public List<MolangExp> getAllMolangExp() {
        return List.of(
                size.exp1(), size.exp2(),
                direction.customDirection.exp1(), direction.customDirection.exp2(), direction.customDirection.exp3(),
                uv.uv.exp1(), uv.uv.exp2(),
                uv.uvSize.exp1(), uv.uvSize.exp2(),
                uv.flipbook.baseUV.exp1(), uv.flipbook.baseUV.exp2(),
                uv.flipbook.sizeUV.exp1(), uv.flipbook.sizeUV.exp2(),
                uv.flipbook.stepUV.exp1(), uv.flipbook.stepUV.exp2(),
                uv.flipbook.maxFrame
        );
    }

    @Override
    public void update(IMolangParticleInstance instance) {
        doFacingCameraMode(instance);
        doSize(instance);
        if (uv == UV.EMPTY) return;
        UV.Flipbook flipbook = uv.flipbook;
        if (flipbook == UV.Flipbook.EMPTY) {
            updateSimpleUV(instance);
        } else if (flipbook.stretchToLifetime) {
            updateFlipbookUV(instance);
            instance.setMaxFrame((int) flipbook.maxFrame.calculate(instance));
            instance.setCurrentFrame(instance.getMaxFrame() * instance.getAge() / instance.self().getLifetime());
        } else {
            float gameTime = (float) ((int) instance.getLevel().getGameTime() & 0b11111111);
            if (gameTime % (1 / (flipbook.framesPerSecond * instance.getInvTickRate())) < 1.0F) {
                updateFlipbookUV(instance);
                instance.setMaxFrame((int) flipbook.maxFrame.calculate(instance));
                int currentFrame = instance.getCurrentFrame() + 1;
                if (currentFrame < instance.getMaxFrame()) {
                    instance.setCurrentFrame(currentFrame);
                } else {
                    instance.setCurrentFrame(flipbook.loop ? 0 : instance.getMaxFrame() - 1);
                }
            }
        }
    }

    @Override
    public void apply(IMolangParticleInstance instance) {
        doFacingCameraMode(instance);
        doSize(instance);
        if (uv == UV.EMPTY) return;
        if (uv.flipbook == UV.Flipbook.EMPTY) {
            updateSimpleUV(instance);
        } else {
            instance.setUvSize(uv.flipbook.getSizeUV(instance));
            instance.getUvSize()[0] *= instance.getScaleU();
            instance.getUvSize()[1] *= instance.getScaleV();
            instance.setUvStep(uv.flipbook.getStepUV(instance));
            instance.getUvStep()[0] *= instance.getScaleU();
            instance.getUvStep()[1] *= instance.getScaleV();
            updateFlipbookUV(instance);
        }
    }

    @Override
    public int order() {
        return 700; // 比ParticleInitialization早
    }

    private void doFacingCameraMode(IMolangParticleInstance instance) {
        if (faceCameraMode.isDirection()) {
            if (direction.mode == Direction.Mode.CUSTOM_DIRECTION) {
                float[] values = direction.customDirection.calculate(instance);
                instance.getFacingDirection().set(values[0], values[1], values[2]).normalize();
            } else if (Mth.length(instance.getXd(), instance.getYd(), instance.getZd()) >= direction.minSpeedThreshold * instance.getInvTickRate()) {
                instance.getFacingDirection().set(instance.getXd(), instance.getYd(), instance.getZd()).normalize();
            }
        }
    }

    private void doSize(IMolangParticleInstance instance) {
        instance.setBillboardSize(size.calculate(instance));
    }

    @Override
    public boolean requireUpdate() {
        return true;
    }

    private void updateSimpleUV(IMolangParticleInstance instance) {
        TextureAtlasSprite sprite = instance.getSprite();
        if (sprite == null) return;
        float[] uvStart = uv.uv.calculate(instance);
        float[] uvSize = uv.uvSize.calculate(instance);
        instance.setUV(
                sprite.getX() + uvStart[0] * instance.getScaleU(),
                sprite.getY() + uvStart[1] * instance.getScaleV(),
                uvSize[0] * instance.getScaleU(),
                uvSize[1] * instance.getScaleV()
        );
    }

    private void updateFlipbookUV(IMolangParticleInstance instance) {
        TextureAtlasSprite sprite = instance.getSprite();
        if (sprite == null) return;
        float[] base = uv.flipbook.baseUV.calculate(instance);
        float u = instance.getUvStep()[0] * instance.getCurrentFrame();
        float v = instance.getUvStep()[1] * instance.getCurrentFrame();
        int x = sprite.getX();
        int y = sprite.getY();
        instance.setUV(x + base[0] + u, y + base[1] + v, instance.getUvSize()[0], instance.getUvSize()[1]);
    }

    @Override
    public String toString() {
        return "ParticleAppearanceBillboard{" +
                "size=" + size +
                ", faceCameraMode=" + faceCameraMode +
                ", direction=" + direction +
                ", uv=" + uv +
                '}';
    }

    public enum FaceCameraMode implements StringRepresentable {
        DO_NOTHING,
        ROTATE_XYZ,
        ROTATE_Y,
        LOOKAT_XYZ,
        LOOKAT_Y,
        DIRECTION_X,
        DIRECTION_Y,
        DIRECTION_Z,
        LOOKAT_DIRECTION,
        EMITTER_TRANSFORM_XY,
        EMITTER_TRANSFORM_XZ,
        EMITTER_TRANSFORM_YZ;

        public static final Codec<FaceCameraMode> CODEC = StringRepresentable.fromEnum(FaceCameraMode::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public boolean isDirection() {
            return this == LOOKAT_DIRECTION || this == DIRECTION_X || this == DIRECTION_Y || this == DIRECTION_Z;
        }

        @Override
        public String toString() {
            return getSerializedName();
        }
    }

    public record Direction(Mode mode, float minSpeedThreshold, FloatMolangExp3 customDirection) {
        public static final Direction DEFAULT = new Direction(Direction.Mode.DERIVE_FROM_VELOCITY, 0.01F, FloatMolangExp3.ZERO);
        public static final MapCodec<Direction> CUSTOM_MODE_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                ParticleStorm.lenientOptionalFieldOf(FloatMolangExp3.CODEC, "custom_direction", () -> FloatMolangExp3.ZERO).forGetter(Direction::customDirection)
        ).apply(instance, l -> new Direction(Mode.CUSTOM_DIRECTION, 0, l)));
        public static final MapCodec<Direction> SPEED_MODE_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                ParticleStorm.lenientOptionalFieldOf(Codec.FLOAT, "min_speed_threshold", () -> 0.01F).forGetter(Direction::minSpeedThreshold)
        ).apply(instance, f -> new Direction(Mode.DERIVE_FROM_VELOCITY, f, FloatMolangExp3.ZERO)));
        public static final Codec<Direction> CODEC = new Codec<>() {
            @Override
            public <T> DataResult<Pair<Direction, T>> decode(DynamicOps<T> ops, T input) {
                return ops.getMap(input).flatMap(map -> {
                    DataResult<Mode> modeResult = Mode.CODEC.parse(ops, map.get("mode"));
                    Mode mode = modeResult.result().orElse(Mode.DERIVE_FROM_VELOCITY);
                    return (mode == Mode.CUSTOM_DIRECTION ? CUSTOM_MODE_CODEC : SPEED_MODE_CODEC).decode(ops, map).map(p -> Pair.of(p, input));
                });
            }

            @Override
            public <T> DataResult<T> encode(Direction input, DynamicOps<T> ops, T prefix) {
                MapCodec<Direction> codec = input.mode == Mode.CUSTOM_DIRECTION ? CUSTOM_MODE_CODEC : SPEED_MODE_CODEC;
                return codec.encode(input, ops, ops.mapBuilder()).build(prefix);
            }
        };

        @Override
        public String toString() {
            return "Direction{" +
                    "mode=" + mode +
                    ", minSpeedThreshold=" + minSpeedThreshold +
                    ", customDirection=" + customDirection +
                    '}';
        }

        public enum Mode implements StringRepresentable {
            CUSTOM_DIRECTION,
            DERIVE_FROM_VELOCITY;

            public static final Codec<Mode> CODEC = new StringRepresentable.EnumCodec<>(values(), name -> {
                if ("custom_direction".equals(name) || "custom".equals(name)) return CUSTOM_DIRECTION;
                return DERIVE_FROM_VELOCITY;
            });

            @Override
            public String getSerializedName() {
                return name().toLowerCase(Locale.ROOT);
            }

            @Override
            public String toString() {
                return getSerializedName();
            }
        }
    }

    /// Specifies the UVs for the particle.
    ///
    /// @param texturewidth
    /// @param textureheight Specifies the assumed texture width/height, defaults to 1<p>
    ///                                           When set to 1, UV's work just like normalized UV's<p>
    ///                                           When set to the texture width/height, this works like texels
    /// @param uv
    /// @param uvSize        Assuming the specified texture width and height, use these uv coordinates.<p>
    ///                                           Evaluated every frame                                                                                                                                            Evaluated every frame
    public record UV(int texturewidth, int textureheight, FloatMolangExp2 uv, FloatMolangExp2 uvSize, Flipbook flipbook) {
        public static final UV EMPTY = new UV(1, 1, FloatMolangExp2.ZERO, FloatMolangExp2.ZERO, Flipbook.EMPTY);
        public static final Codec<UV> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                DuplicateFieldDecoder.fieldOf(ExtraCodecs.POSITIVE_INT, "texturewidth", "texture_width").orElse(1).forGetter(UV::texturewidth),
                DuplicateFieldDecoder.fieldOf(ExtraCodecs.POSITIVE_INT, "textureheight", "texture_height").orElse(1).forGetter(UV::textureheight),
                ParticleStorm.lenientOptionalFieldOf(FloatMolangExp2.CODEC, "uv", () -> FloatMolangExp2.ZERO).forGetter(UV::uv),
                ParticleStorm.lenientOptionalFieldOf(FloatMolangExp2.CODEC, "uv_size", () -> FloatMolangExp2.ZERO).forGetter(UV::uvSize),
                ParticleStorm.lenientOptionalFieldOf(Flipbook.CODEC, "flipbook", () -> Flipbook.EMPTY).forGetter(UV::flipbook)
        ).apply(instance, UV::new));

        @Override
        public String toString() {
            return "UV{" +
                    "texturewidth=" + texturewidth +
                    ", textureheight=" + textureheight +
                    ", uv=" + uv +
                    ", uvSize=" + uvSize +
                    ", flipbook=" + flipbook +
                    '}';
        }

        /// Alternate way via specifying a flipbook animation
        ///
        /// A flipbook animation uses pieces of the texture to animate, by stepping over time from one `frame` to another
        ///
        /// @param baseUV            Upper-left corner of starting UV patch
        /// @param sizeUV            Size of UV patch
        /// @param stepUV            How far to move the UV patch each frame
        /// @param framesPerSecond   Default frames per second
        /// @param maxFrame          Maximum frame number, with first frame being frame 1
        /// @param stretchToLifetime Optional, adjust fps to match lifetime of particle. Default=false
        /// @param loop              Optional, makes the animation loop when it reaches the end? Default=false
        public record Flipbook(FloatMolangExp2 baseUV, FloatMolangExp2 sizeUV, FloatMolangExp2 stepUV, float framesPerSecond, FloatMolangExp maxFrame, boolean stretchToLifetime, boolean loop) {
            public static final Flipbook EMPTY = new Flipbook(FloatMolangExp2.ZERO, FloatMolangExp2.ZERO, FloatMolangExp2.ZERO, 1, FloatMolangExp.ZERO, false, false);
            public static final Codec<Flipbook> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    FloatMolangExp2.CODEC.optionalFieldOf("base_UV", FloatMolangExp2.ZERO).forGetter(Flipbook::baseUV),
                    FloatMolangExp2.CODEC.optionalFieldOf("size_UV", FloatMolangExp2.ZERO).forGetter(Flipbook::sizeUV),
                    FloatMolangExp2.CODEC.optionalFieldOf("step_UV", FloatMolangExp2.ZERO).forGetter(Flipbook::stepUV),
                    ExtraCodecs.POSITIVE_FLOAT.optionalFieldOf("frames_per_second", 1.0F).forGetter(Flipbook::framesPerSecond),
                    FloatMolangExp.CODEC.optionalFieldOf("max_frame", FloatMolangExp.ZERO).forGetter(Flipbook::maxFrame),
                    Codec.BOOL.optionalFieldOf("stretch_to_lifetime", false).forGetter(Flipbook::stretchToLifetime),
                    Codec.BOOL.optionalFieldOf("loop", false).forGetter(Flipbook::loop)
            ).apply(instance, Flipbook::new));

            public float[] getSizeUV(IMolangParticleInstance instance) {
                return sizeUV.calculate(instance);
            }

            public float[] getStepUV(IMolangParticleInstance instance) {
                return stepUV.calculate(instance);
            }

            @Override
            public String toString() {
                return "Flipbook{" +
                        "baseUV=" + baseUV +
                        ", sizeUV=" + sizeUV +
                        ", stepUV=" + stepUV +
                        ", framesPerSecond=" + framesPerSecond +
                        ", maxFrame=" + maxFrame +
                        ", stretchToLifetime=" + stretchToLifetime +
                        ", loop=" + loop +
                        '}';
            }
        }
    }
}
