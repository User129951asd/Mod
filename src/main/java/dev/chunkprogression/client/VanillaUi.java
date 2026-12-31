package dev.chunkprogression.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.util.Identifier;
import com.mojang.blaze3d.systems.RenderSystem;

/** Original theme for vanilla screens. Existing hitboxes, slot layouts and icons are retained. */
public final class VanillaUi {
    private static final Identifier SKY=Identifier.of("chunkprogression","textures/gui/nebula.png");
    private VanillaUi(){}
    public static ClientStyle.Theme theme(){
        Screen s=MinecraftClient.getInstance().currentScreen;
        if(s==null||s instanceof ProgressionScreen)return null;
        if(s instanceof HandledScreen<?>)return ClientStyle.containerTheme();
        return ClientStyle.vanillaMenus()?ClientStyle.menu():null;
    }
    public static void background(DrawContext c,int w,int h,ClientStyle.Theme theme,boolean world){
        if(w<=0||h<=0)return;
        if(world)c.fillGradient(0,0,w,h,0x99100c20,0xc4111222);
        else{
            float ratio=Math.max(w/720f,h/420f);
            int tw=(int)Math.ceil(720*ratio),th=(int)Math.ceil(420*ratio);
            c.drawTexture(SKY,(w-tw)/2,(h-th)/2,tw,th,0,0,720,420,720,420);
        }
        c.fillGradient(0,0,w,h,theme.top(),theme.bottom());
        ProgressionScreen.sky(c,w,h,theme.accent(),System.nanoTime());
    }
    public static boolean tintable(Identifier id){
        if(!id.getNamespace().equals("minecraft"))return false;
        String p=id.getPath();
        return p.startsWith("textures/gui/container/")||p.startsWith("textures/gui/advancements/")
            ||p.startsWith("textures/gui/sprites/")||p.equals("textures/atlas/gui.png")
            ||p.startsWith("textures/gui/menu")||p.startsWith("textures/gui/inworld_menu");
    }
    public static float[] tint(DrawContext c,ClientStyle.Theme theme){
        float[] old=RenderSystem.getShaderColor().clone();
        int color=theme.accent();
        // Keep vanilla dark labels readable against the container surface.
        float r=.64f+.36f*((color>>16)&255)/255f,g=.64f+.36f*((color>>8)&255)/255f,b=.64f+.36f*(color&255)/255f;
        c.setShaderColor(old[0]*r,old[1]*g,old[2]*b,old[3]);
        return old;
    }
    public static void restore(DrawContext c,float[] old){if(old!=null)c.setShaderColor(old[0],old[1],old[2],old[3]);}
    public static void border(DrawContext c,int x,int y,int w,int h,ClientStyle.Theme theme,boolean selected){
        if(w<=1||h<=1)return;
        int col=selected?theme.accent():theme.edge();
        c.fill(x,y,x+w,y+1,col);c.fill(x,y+h-1,x+w,y+h,col);
        c.fill(x,y,x+1,y+h,col);c.fill(x+w-1,y,x+w,y+h,col);
    }
}
