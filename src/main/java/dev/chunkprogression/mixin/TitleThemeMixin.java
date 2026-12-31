package dev.chunkprogression.mixin;
import net.minecraft.client.gui.DrawContext;
import dev.chunkprogression.client.ClientStyle;
import dev.chunkprogression.client.ProgressionScreen;
import net.minecraft.client.gui.LogoDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.SplashTextRenderer;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class TitleThemeMixin extends Screen {
    private static final Identifier CP_SKY=Identifier.of("chunkprogression","textures/gui/nebula.png");
    protected TitleThemeMixin(Text title){super(title);}
    @Inject(method="renderPanoramaBackground",at=@At("HEAD"),cancellable=true)
    private void progression$sky(DrawContext c,float delta,CallbackInfo ci){
        float ratio=Math.max(width/720f,height/420f);
        int w=(int)Math.ceil(720*ratio),h=(int)Math.ceil(420*ratio);
        c.drawTexture(CP_SKY,(width-w)/2,(height-h)/2,w,h,0f,0f,720,420,720,420);
        var theme=ClientStyle.menu();
        c.fillGradient(0,0,width,height,theme.top(),theme.bottom());
        ProgressionScreen.sky(c,width,height,theme.accent(),System.nanoTime());
        int cx=width/2,top=height/4+39,bottom=Math.min(height-17,top+144);
        c.fillGradient(cx-112,top,cx+112,bottom,theme.panel(),theme.shade());
        c.fill(cx-112,top,cx+112,top+1,theme.accent());
        ci.cancel();
    }
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/LogoDrawer;draw(Lnet/minecraft/client/gui/DrawContext;IF)V"))
    private void progression$logo(LogoDrawer logo,DrawContext c,int w,float alpha){
        int cy=Math.max(19,height/4-16),a=Math.max(4,(int)(alpha*255));
        c.getMatrices().push();c.getMatrices().translate(w/2f,cy,0);
        float scale=Math.min(2.6f,(w-24f)/Math.max(1,textRenderer.getWidth("CHUNK PROGRESSION")));
        c.getMatrices().scale(scale,scale,1);
        c.drawCenteredTextWithShadow(textRenderer,"CHUNK PROGRESSION",0,0,(a<<24)|0xe9dcff);c.getMatrices().pop();
        c.drawCenteredTextWithShadow(textRenderer,"M I N E C R A F T",w/2,cy+25,(a<<24)|0xa99ac7);
    }
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screen/SplashTextRenderer;render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/client/font/TextRenderer;I)V"))
    private void progression$quietSplash(SplashTextRenderer splash,DrawContext c,int w,TextRenderer font,int alpha){}
}
