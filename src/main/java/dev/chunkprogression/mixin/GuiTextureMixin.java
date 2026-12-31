package dev.chunkprogression.mixin;

import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tint only GUI textures. Item icons, text and world rendering keep their original colors. */
@Mixin(DrawContext.class)
abstract class GuiTextureMixin {
    @Unique private float[] cp$old;
    @ModifyVariable(method={"drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFF)V","drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFFFFFF)V"},at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Identifier progression$skin(Identifier original){return VanillaUi.skin(original);}
    @ModifyVariable(method={"drawText(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;IIIZ)I","drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;IIIZ)I","drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/OrderedText;IIIZ)I"},at=@At("HEAD"),argsOnly=true,ordinal=2)
    private int progression$label(int color){return VanillaUi.labelColor(color);}

    @Inject(method="drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFF)V",at=@At("HEAD"))
    private void progression$tint(Identifier texture,int x1,int x2,int y1,int y2,int z,float u1,float u2,float v1,float v2,CallbackInfo ci){
        var theme=VanillaUi.theme();
        cp$old=theme!=null&&VanillaUi.tintable(texture)?VanillaUi.tint((DrawContext)(Object)this,theme):null;
    }
    @Inject(method="drawTexturedQuad(Lnet/minecraft/util/Identifier;IIIIIFFFF)V",at=@At("RETURN"))
    private void progression$untint(Identifier texture,int x1,int x2,int y1,int y2,int z,float u1,float u2,float v1,float v2,CallbackInfo ci){
        if(cp$old==null)return;
        DrawContext c=(DrawContext)(Object)this;VanillaUi.restore(c,cp$old);cp$old=null;
        var theme=VanillaUi.theme();
        if(theme!=null&&texture.getPath().startsWith("textures/gui/container/")&&x2-x1>=120&&y2-y1>=100)
            VanillaUi.border(c,x1,y1,x2-x1,y2-y1,theme,false);
    }
}
