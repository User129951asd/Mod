package dev.chunkprogression.mixin;

import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.SliderWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only presentation changes; vanilla handles input, keyboard and accessibility. */
@Mixin(SliderWidget.class)
abstract class SliderThemeMixin {
    @Shadow protected double value;
    @Inject(method="renderWidget",at=@At("HEAD"),cancellable=true)
    private void cp$slider(DrawContext c,int mx,int my,float delta,CallbackInfo ci){
        var theme=VanillaUi.theme();if(theme==null)return;
        SliderWidget w=(SliderWidget)(Object)this;
        int x=w.getX(),y=w.getY(),width=w.getWidth(),height=w.getHeight();
        boolean hover=w.active&&mx>=x&&mx<x+width&&my>=y&&my<y+height;
        c.fillGradient(x,y,x+width,y+height,hover?theme.hover():theme.card(),theme.shade());
        VanillaUi.border(c,x,y,width,height,theme,w.isFocused());
        int trackY=y+height-5,left=x+5,right=x+width-5;
        c.fill(left,trackY,right,trackY+2,theme.edge());
        int knob=left+(int)Math.round((right-left)*Math.max(0,Math.min(1,value)));
        c.fill(left,trackY,knob,trackY+2,theme.accent());
        c.fill(knob-2,trackY-2,knob+3,trackY+3,theme.accent());
        c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer,w.getMessage(),x+width/2,y+(height-12)/2,w.active?0xfff3effc:0xff9b91ab);
        ci.cancel();
    }
}
