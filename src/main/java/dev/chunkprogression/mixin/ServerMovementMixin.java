package dev.chunkprogression.mixin;

import dev.chunkprogression.ChunkProgression;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerMovementMixin {
    @Shadow public ServerPlayerEntity player;
    // Schedule on the server thread before checking progression state. Vanilla's own
    // forceMainThread invocation throws on the networking thread before this injection.
    @Inject(method="onPlayerMove",at=@At(value="INVOKE",target="Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/server/world/ServerWorld;)V",shift=At.Shift.AFTER),cancellable=true,require=1)
    private void progression$boundary(PlayerMoveC2SPacket packet,CallbackInfo ci){
        if(ChunkProgression.engine==null)return;
        double x=packet.getX(player.getX()),z=packet.getZ(player.getZ());
        if(!Double.isFinite(x)||!Double.isFinite(z))return;
        if(!ChunkProgression.engine.allowed(player.getServerWorld(),x,z)&&
           ChunkProgression.engine.allowed(player.getServerWorld(),player.getX(),player.getZ())){
            ((ServerPlayNetworkHandler)(Object)this).requestTeleport(player.getX(),player.getY(),player.getZ(),player.getYaw(),player.getPitch());
            ci.cancel();
        }
    }
}
