package dev.chunkprogression.mixin;

import dev.chunkprogression.client.ClientStyle;
import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ClickableWidget.class)
abstract class WidgetMotionMixin {
    @Unique private long cp$pressed,cp$last;
    @Unique private float cp$hover;
    @Unique private boolean cp$pushed;
    @Inject(method="playDownSound",at=@At("HEAD"),cancellable=true)
    private void cp$soft(net.minecraft.client.sound.SoundManager sounds,CallbackInfo ci){
        if(ClientStyle.vanillaMenus()&&net.minecraft.client.MinecraftClient.getInstance().currentScreen instanceof net.minecraft.client.gui.screen.TitleScreen){dev.chunkprogression.client.ProgressionClient.click();ci.cancel();}
    }
    @Inject(method="mouseClicked",at=@At("RETURN"))
    private void progression$click(double x,double y,int button,CallbackInfoReturnable<Boolean> ci){
        if(ci.getReturnValueZ())cp$pressed=System.nanoTime();
    }
    @Inject(method="render",at=@At("HEAD"))
    private void progression$motion(DrawContext c,int mx,int my,float delta,CallbackInfo ci){
        ClickableWidget w=(ClickableWidget)(Object)this;cp$pushed=false;
        if(!w.visible||!ClientStyle.animations()||VanillaUi.theme()==null)return;
        long now=System.nanoTime();double dt=Math.min(.1,Math.max(.001,(now-cp$last)/1e9));cp$last=now;
        float target=w.active&&mx>=w.getX()&&mx<w.getX()+w.getWidth()&&my>=w.getY()&&my<w.getY()+w.getHeight()?1:0;
        cp$hover+=(target-cp$hover)*(float)(1-Math.exp(-dt*16));
        double age=(now-cp$pressed)/1e9;
        float scale=1+cp$hover*.018f-(age>=0&&age<.18?(float)(.045*Math.sin(Math.PI*age/.18)):0);
        float cx=w.getX()+w.getWidth()/2f,cy=w.getY()+w.getHeight()/2f;
        c.getMatrices().push();c.getMatrices().translate(cx,cy,0);c.getMatrices().scale(scale,scale,1);c.getMatrices().translate(-cx,-cy,0);cp$pushed=true;
    }
    @Inject(method="render",at=@At("RETURN"))
    private void progression$end(DrawContext c,int mx,int my,float delta,CallbackInfo ci){
        if(cp$pushed){c.getMatrices().pop();cp$pushed=false;}
    }
}
