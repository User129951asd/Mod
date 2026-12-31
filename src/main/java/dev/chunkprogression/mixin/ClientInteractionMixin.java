package dev.chunkprogression.mixin;
import dev.chunkprogression.client.ProgressionClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
abstract class ClientInteractionMixin {
    @Shadow public abstract void cancelBlockBreaking();
    @Inject(method={"attackBlock","updateBlockBreakingProgress"},at=@At("HEAD"),cancellable=true)
    private void progression$preventMining(BlockPos pos,Direction side,CallbackInfoReturnable<Boolean> ci){
        if(ProgressionClient.hidden(pos)){cancelBlockBreaking();ci.setReturnValue(false);}
    }
    @Inject(method="interactBlock",at=@At("HEAD"),cancellable=true)
    private void progression$preventUse(ClientPlayerEntity player,Hand hand,BlockHitResult hit,CallbackInfoReturnable<ActionResult> ci){
        if(ProgressionClient.hidden(hit.getBlockPos())||
            player.getStackInHand(hand).getItem() instanceof BlockItem&&ProgressionClient.hidden(hit.getBlockPos().offset(hit.getSide())))ci.setReturnValue(ActionResult.FAIL);
    }
}
