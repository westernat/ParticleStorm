package org.mesdag.particlestorm.mixin;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import org.mesdag.particlestorm.api.AddDefaultVariableEvent;
import org.mesdag.particlestorm.data.molang.VariableTable;
import org.mesdag.particlestorm.data.molang.compiler.value.Variable;
import org.mesdag.particlestorm.mixed.IPSBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.Hashtable;

@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin implements IPSBlockEntity {
    @Unique
    private VariableTable particlestorm$variableTable;

    @Override
    public VariableTable particlestorm$getVariableTable() {
        if (particlestorm$variableTable == null) {
            BlockEntity self = (BlockEntity) (Object) this;
            Hashtable<String, Variable> table = new Hashtable<>();
            table.put("query.block_state", new Variable("query.block_state", p -> particlestorm$blockStateIndex(self)));
            // query.block_property is the pre-1.20.40 name of query.block_state.
            table.put("query.block_property", new Variable("query.block_property", p -> particlestorm$blockStateIndex(self)));
            this.particlestorm$variableTable = new VariableTable(table, null);
            MinecraftForge.EVENT_BUS.post(new AddDefaultVariableEvent.BlockEntity(particlestorm$variableTable, self));
        }
        return particlestorm$variableTable;
    }

    @Unique
    private static int particlestorm$blockStateIndex(BlockEntity blockEntity) {
        BlockState state = blockEntity.getBlockState();
        return state.getBlock().getStateDefinition().getPossibleStates().indexOf(state);
    }
}
