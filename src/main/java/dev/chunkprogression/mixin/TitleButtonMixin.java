package dev.chunkprogression.mixin;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PressableWidget.class)
abstract class TitleButtonMixin extends ClickableWidget {
    protected TitleButtonMixin(int x,int y,int w,int h,Text text){super(x,y,w,h,text);}
    @Inject(method="renderWidget",at=@At("HEAD"),cancellable=true)
    private void progression$skin(DrawContext c,int mx,int my,float delta,CallbackInfo ci){
        if(!(MinecraftClient.getInstance().currentScreen instanceof TitleScreen)||getWidth()<32)return;
        int x=getX(),y=getY(),w=getWidth(),h=getHeight();boolean selected=isHovered()||isFocused();
        c.fillGradient(x,y,x+w,y+h,active?(selected?0xff5a417d:0xff2b2443):0xff201b2e,selected?0xff33234e:0xff171428);
        c.fill(x,y,x+w,y+1,selected?0xffc7a9ff:0xff6b578c);
        c.fill(x,y,x+2,y+h,selected?0xffdab3ff:0xff7360a4);
        c.drawCenteredTextWithShadow(MinecraftClient.getInstance().textRenderer,getMessage(),x+w/2,y+(h-8)/2,active?0xfff4edff:0xff89819a);
        ci.cancel();
    }
}
