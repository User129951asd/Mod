package dev.chunkprogression.mixin;

import dev.chunkprogression.ChunkProgression;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldChunk.class)
public abstract class WorldChunkMixin {
    @Inject(method="setBlockState",at=@At("HEAD"),cancellable=true)
    private void progression$protect(BlockPos pos,BlockState state,boolean moved,CallbackInfoReturnable<BlockState> ci){
        WorldChunk c=(WorldChunk)(Object)this;
        if(c.getWorld() instanceof ServerWorld w&&ChunkProgression.engine!=null&&!ChunkProgression.engine.canModify(w,pos))ci.setReturnValue(null);
    }

    @Inject(method="setBlockState",at=@At("RETURN"))
    private void progression$changed(BlockPos pos,BlockState state,boolean moved,CallbackInfoReturnable<BlockState> ci){
        WorldChunk c=(WorldChunk)(Object)this;
        if(c.getWorld() instanceof ServerWorld w && ChunkProgression.engine!=null)
            ChunkProgression.engine.blockChanged(w,pos,ci.getReturnValue(),state);
    }
}
