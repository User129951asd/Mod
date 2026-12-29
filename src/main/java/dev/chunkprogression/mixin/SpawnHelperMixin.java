package dev.chunkprogression.mixin;

import dev.chunkprogression.ChunkProgression;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.SpawnHelper;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpawnHelper.class)
public abstract class SpawnHelperMixin {
    @Inject(method="spawn",at=@At("HEAD"),cancellable=true)
    private static void progression$spawn(ServerWorld world,WorldChunk chunk,SpawnHelper.Info info,boolean animals,boolean monsters,boolean rare,CallbackInfo ci){
        if(ChunkProgression.engine!=null&&!ChunkProgression.engine.open(world,chunk.getPos().getStartPos()))ci.cancel();
    }
}
