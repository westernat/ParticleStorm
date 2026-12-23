package org.mesdag.particlestorm.data.molang.compiler.function.misc;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.mesdag.particlestorm.api.MolangInstance;
import org.mesdag.particlestorm.data.molang.compiler.MathValue;
import org.mesdag.particlestorm.data.molang.compiler.function.MathFunction;
import org.mesdag.particlestorm.data.molang.compiler.value.StringValue;

public final class IsBlockFunction extends MathFunction {
    private final MathValue[] args;
    private final Either<Block, TagKey<Block>> either;
    private final MathValue x;
    private final MathValue y;
    private final MathValue z;

    public IsBlockFunction(MathValue... values) {
        super(values);
        this.args = values;
        StringValue stringValue = null;
        int stringIndex = -1;
        for (int i = values.length - 1; i >= 0; i--) {
            if (values[i] instanceof StringValue candidate) {
                stringValue = candidate;
                stringIndex = i;
                break;
            }
        }
        if (stringValue == null) {
            throw new IllegalArgumentException("query.is_block requires a string block id or tag as an argument");
        }
        String value = stringValue.value();
        this.either = value.startsWith("#")
                ? Either.right(BlockTags.create(ResourceLocation.parse(value.substring(1))))
                : Either.left(ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse(value)));
        if (stringIndex == 3) {
            this.x = values[0];
            this.y = values[1];
            this.z = values[2];
        } else {
            this.x = this.y = this.z = null;
        }
    }

    @Override
    public String getName() {
        return "query.is_block";
    }

    @Override
    public boolean isMutable(MathValue... values) {
        // The block at a position can change while the expression is being evaluated.
        return true;
    }

    @Override
    public void markImmutable() {
        // The block at a position can change while the expression is being evaluated.
    }

    @Override
    public float compute(MolangInstance instance) {
        BlockPos pos = x == null
                ? BlockPos.containing(instance.getPosition())
                : BlockPos.containing(x.get(instance), y.get(instance), z.get(instance));
        BlockState state = instance.getLevel().getBlockState(pos);
        return either.map(state::is, state::is) ? 1 : 0;
    }

    @Override
    public int getMinArgs() {
        return 1;
    }

    @Override
    public MathValue[] getArgs() {
        return args;
    }
}
