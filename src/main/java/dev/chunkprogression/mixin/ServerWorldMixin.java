package dev.chunkprogression.mixin;

import dev.chunkprogression.ChunkProgression;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.chunk.WorldChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Unopened terrain stays dormant, but its generated blocks and entities are retained. */
@Mixin(ServerWorld.class)
public abstract class ServerWorldMixin {
    @Inject(method="tickEntity",at=@At("HEAD"),cancellable=true)
    private void progression$entityTick(Entity entity,CallbackInfo ci){
        if(ChunkProgression.engine!=null&&!(entity instanceof ServerPlayerEntity)
           && !entity.hasPlayerRider()
           && !ChunkProgression.engine.open((ServerWorld)(Object)this,entity.getBlockPos()))ci.cancel();
    }
    @Inject(method="tickChunk",at=@At("HEAD"),cancellable=true)
    private void progression$randomTicks(WorldChunk chunk,int randomTickSpeed,CallbackInfo ci){
        if(ChunkProgression.engine!=null&&!ChunkProgression.engine.open((ServerWorld)(Object)this,chunk.getPos().getStartPos()))ci.cancel();
    }
}
