package dev.chunkprogression.mixin;
import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen.class)
abstract class CreativeTabsMixin {
    @Redirect(method="renderTabIcon",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lnet/minecraft/util/Identifier;IIII)V"))
    private void cp$frame(DrawContext c,Identifier id,int x,int y,int w,int h){
        var t=VanillaUi.theme();
        if(t==null){c.drawGuiTexture(id,x,y,w,h);return;}
        boolean selected=id.getPath().contains("selected")&&!id.getPath().contains("unselected");
        c.fillGradient(x+1,y+1,x+w-1,y+h-1,selected?t.hover():t.card(),t.shade());
        VanillaUi.border(c,x,y,w,h,t,selected);
        c.fill(x+3,y+2,x+w-3,y+3,selected?t.accent():t.edge());
    }
}
