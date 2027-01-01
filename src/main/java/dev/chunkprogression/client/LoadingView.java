package dev.chunkprogression.client;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
public final class LoadingView {
    public static void draw(DrawContext c,int width,int height,int progress){
        var theme=ClientStyle.menu();var font=MinecraftClient.getInstance().textRenderer;
        VanillaUi.background(c,width,height,theme,false);
        int x=width/2,y=height/2,w=Math.min(240,width-30);
        int left=x-w/2;
        c.fillGradient(left-10,y-32,left+w+10,y+33,theme.card(),theme.shade());
        c.drawCenteredTextWithShadow(font,progress<0?"Загрузка территории":"Создание мира · "+progress+"%",x,y-16,0xffefeaff);
        c.fill(left,y+6,left+w,y+10,theme.edge());
        if(progress>=0)c.fill(left,y+6,left+w*progress/100,y+10,theme.accent());
        else{
            double phase=ClientStyle.animations()?System.nanoTime()/5e8:0;
            int center=left+w/2+(int)((w/2-18)*Math.sin(phase));
            c.fill(center-17,y+6,center+17,y+10,theme.accent());
        }
    }
}
