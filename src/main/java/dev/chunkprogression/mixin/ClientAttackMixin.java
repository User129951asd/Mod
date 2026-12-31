package dev.chunkprogression.mixin;

import dev.chunkprogression.client.Veil;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
abstract class ClientAttackMixin {
    @Inject(method="doAttack",at=@At("HEAD"))
    private void progression$impact(CallbackInfoReturnable<Boolean> ci){Veil.punch();}
}
