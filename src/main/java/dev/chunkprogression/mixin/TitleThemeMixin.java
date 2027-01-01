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
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow(Lnet/minecraft/client/font/TextRenderer;Ljava/lang/String;III)I"))
    private int progression$version(DrawContext ctx,TextRenderer font,String label,int x,int y,int color){return ClientStyle.vanillaMenus()?0:ctx.drawTextWithShadow(font,label,x,y,color);}
    @Inject(method="renderPanoramaBackground",at=@At("HEAD"),cancellable=true)
    private void progression$sky(DrawContext c,float delta,CallbackInfo ci){
        if(!ClientStyle.vanillaMenus())return;
        dev.chunkprogression.client.VanillaUi.background(c,width,height,ClientStyle.menu(),false);
        ci.cancel();
    }
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/LogoDrawer;draw(Lnet/minecraft/client/gui/DrawContext;IF)V"))
    private void progression$logo(LogoDrawer logo,DrawContext c,int w,float alpha){
        if(!ClientStyle.vanillaMenus()){logo.draw(c,w,alpha);return;}
        int cy=Math.max(19,height/4-16),a=Math.max(4,(int)(alpha*255));
        c.getMatrices().push();c.getMatrices().translate(w/2f,cy,0);
        float scale=Math.min(2.6f,(w-24f)/Math.max(1,textRenderer.getWidth("CHUNK PROGRESSION")));
        c.getMatrices().scale(scale,scale,1);
        c.drawCenteredTextWithShadow(textRenderer,"CHUNK PROGRESSION",0,0,(a<<24)|0xe9dcff);c.getMatrices().pop();
    }
    @Redirect(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/screen/SplashTextRenderer;render(Lnet/minecraft/client/gui/DrawContext;ILnet/minecraft/client/font/TextRenderer;I)V"))
    private void progression$quietSplash(SplashTextRenderer splash,DrawContext c,int w,TextRenderer font,int alpha){if(!ClientStyle.vanillaMenus())splash.render(c,w,font,alpha);}
}
