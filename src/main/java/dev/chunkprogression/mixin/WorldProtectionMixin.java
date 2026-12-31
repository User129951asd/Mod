package dev.chunkprogression.mixin;

import dev.chunkprogression.ChunkProgression;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(World.class)
abstract class WorldProtectionMixin {
    @Inject(method="setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z",at=@At("HEAD"),cancellable=true)
    private void progression$protect(BlockPos pos,BlockState state,int flags,int depth,CallbackInfoReturnable<Boolean> ci){
        if((Object)this instanceof ServerWorld world&&ChunkProgression.engine!=null&&!ChunkProgression.engine.canModify(world,pos))ci.setReturnValue(false);
    }
    // During a real mining operation, selection algorithms must see inaccessible blocks as empty.
    @Inject(method="getBlockState",at=@At("HEAD"),cancellable=true)
    private void progression$mineView(BlockPos pos,CallbackInfoReturnable<BlockState> ci){
        if((Object)this instanceof ServerWorld world&&ChunkProgression.engine!=null&&ChunkProgression.engine.miningScope.current()!=null&&!ChunkProgression.engine.open(world,pos))
            ci.setReturnValue(Blocks.AIR.getDefaultState());
    }
}
