package dev.chunkprogression.mixin;

import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Saving / disconnect messages have their own renderBackground override. */
@Mixin(MessageScreen.class)
abstract class MessageThemeMixin {
    @Inject(method="renderBackground",at=@At("HEAD"),cancellable=true)
    private void cp$background(DrawContext c,int mx,int my,float delta,CallbackInfo ci){
        var theme=VanillaUi.theme();if(theme==null)return;
        Screen s=(Screen)(Object)this;
        VanillaUi.background(c,s.width,s.height,theme,false);
        c.fillGradient(s.width/4,s.height/2-23,3*s.width/4,s.height/2+23,theme.card(),theme.shade());
        VanillaUi.border(c,s.width/4,s.height/2-23,s.width/2,46,theme,false);
        ci.cancel();
    }
}
