package dev.chunkprogression.mixin;

import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class VanillaScreenMixin {
    @Inject(method="renderBackground",at=@At("HEAD"),cancellable=true)
    private void progression$background(DrawContext c,int mouseX,int mouseY,float delta,CallbackInfo ci){
        var theme=VanillaUi.theme();if(theme==null)return;
        Screen screen=(Screen)(Object)this;
        VanillaUi.background(c,screen.width,screen.height,theme,MinecraftClient.getInstance().world!=null);
        ci.cancel();
    }
}
