package dev.chunkprogression.mixin;
import dev.chunkprogression.client.ProgressionClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GameRenderer.class)
abstract class CrosshairMixin {
    @Inject(method="updateCrosshairTarget",at=@At("RETURN"))
    private void progression$limitTarget(float tickDelta,CallbackInfo ci){
        MinecraftClient c=MinecraftClient.getInstance();
        if(c.crosshairTarget instanceof BlockHitResult hit&&hit.getType()==HitResult.Type.BLOCK&&ProgressionClient.hidden(hit.getBlockPos()))
            c.crosshairTarget=BlockHitResult.createMissed(hit.getPos(),hit.getSide(),hit.getBlockPos());
    }
}
