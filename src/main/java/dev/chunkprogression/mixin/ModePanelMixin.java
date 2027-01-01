package dev.chunkprogression.mixin;
import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(net.minecraft.client.gui.screen.GameModeSelectionScreen.class)
abstract class ModePanelMixin {
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/DrawContext;drawTexture(Lnet/minecraft/util/Identifier;IIFFIIII)V"))
    private void cp$frame(DrawContext c,Identifier id,int x,int y,float u,float v,int w,int h,int tw,int th){
        var t=VanillaUi.theme();
        if(t==null){c.drawTexture(id,x,y,u,v,w,h,tw,th);return;}
        boolean selected=true;
        c.fillGradient(x+1,y+1,x+w-1,y+h-1,selected?t.hover():t.card(),t.shade());
        VanillaUi.border(c,x,y,w,h,t,selected);
        c.fill(x+3,y+2,x+w-3,y+3,selected?t.accent():t.edge());
    }
}
