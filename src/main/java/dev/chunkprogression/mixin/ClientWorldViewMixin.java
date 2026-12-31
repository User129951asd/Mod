package dev.chunkprogression.mixin;

import dev.chunkprogression.client.ProgressionClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.World;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.FluidState;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Also hides blocks from client-side vein selection, ray casts and mod overlays. */
@Mixin(World.class)
abstract class ClientWorldViewMixin {
    @Inject(method="getBlockState",at=@At("HEAD"),cancellable=true)
    private void progression$hiddenBlock(BlockPos pos,CallbackInfoReturnable<BlockState> ci){
        if((Object)this instanceof ClientWorld&&ProgressionClient.hidden(pos))ci.setReturnValue(Blocks.AIR.getDefaultState());
    }
    @Inject(method="getFluidState",at=@At("HEAD"),cancellable=true)
    private void progression$hiddenFluid(BlockPos pos,CallbackInfoReturnable<FluidState> ci){
        if((Object)this instanceof ClientWorld&&ProgressionClient.hidden(pos))ci.setReturnValue(Fluids.EMPTY.getDefaultState());
    }
}
