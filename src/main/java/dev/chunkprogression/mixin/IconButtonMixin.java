package dev.chunkprogression.mixin;

import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.TexturedButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TexturedButtonWidget.class)
abstract class IconButtonMixin {
    @Inject(method="renderWidget",at=@At("RETURN"))
    private void progression$frame(DrawContext c,int mx,int my,float delta,CallbackInfo ci){
        var theme=VanillaUi.theme();if(theme==null)return;
        TexturedButtonWidget w=(TexturedButtonWidget)(Object)this;
        VanillaUi.border(c,w.getX(),w.getY(),w.getWidth(),w.getHeight(),theme,w.isHovered()||w.isFocused());
    }
}
