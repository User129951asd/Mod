package dev.chunkprogression.mixin;

import dev.chunkprogression.client.ProgressionClient;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.chunk.ChunkRendererRegion;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkRendererRegion.class)
public abstract class ClientChunkMixin {
    @Inject(method="getBlockState",at=@At("RETURN"),cancellable=true)
    private void progression$void(BlockPos pos,CallbackInfoReturnable<BlockState> ci){
        if(ProgressionClient.hidden(pos)&&!ci.getReturnValue().isAir())ci.setReturnValue(ci.getReturnValue().isOpaque()?Blocks.BLACK_STAINED_GLASS.getDefaultState():Blocks.AIR.getDefaultState());
    }
    @Inject(method="getFluidState",at=@At("HEAD"),cancellable=true)
    private void progression$fluid(BlockPos pos,CallbackInfoReturnable<FluidState> ci){
        if(ProgressionClient.hidden(pos))ci.setReturnValue(Fluids.EMPTY.getDefaultState());
    }
    @Inject(method="getBlockEntity",at=@At("HEAD"),cancellable=true)
    private void progression$entity(BlockPos pos,CallbackInfoReturnable<BlockEntity> ci){
        if(ProgressionClient.hidden(pos))ci.setReturnValue(null);
    }
}
