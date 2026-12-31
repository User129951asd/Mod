package dev.chunkprogression.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.util.Identifier;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import java.util.*;
import com.mojang.blaze3d.systems.RenderSystem;

/** Original theme for vanilla screens. Existing hitboxes, slot layouts and icons are retained. */
public final class VanillaUi {
    private static final Identifier SKY=Identifier.of("chunkprogression","textures/gui/nebula.png");
    private static final Map<String,Identifier> TEXTURES=new HashMap<>();
    private VanillaUi(){}
    public static void clearTextures(){
        MinecraftClient client=MinecraftClient.getInstance();
        for(Identifier texture:TEXTURES.values())if(texture.getPath().startsWith("dynamic/cp_skin"))client.getTextureManager().destroyTexture(texture);
        TEXTURES.clear();
    }
    /** Recolour the currently installed resource at runtime; no vanilla textures are distributed. */
    public static Identifier skin(Identifier original){
        var theme=theme();
        String path=original.getPath();
        if(theme==null||!original.getNamespace().equals("minecraft")||!path.startsWith("textures/gui/container/"))return original;
        String key=theme.name()+"|"+original;
        Identifier cached=TEXTURES.get(key);if(cached!=null)return cached;
        MinecraftClient client=MinecraftClient.getInstance();
        NativeImage image=null;
        try{
            var resource=client.getResourceManager().getResource(original);
            if(resource.isEmpty()){TEXTURES.put(key,original);return original;}
            try(var input=resource.get().getInputStream()){image=NativeImage.read(input);}
            // All coordinates, alpha, borders and slots remain as in the user's resource pack.
            for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
                int pixel=image.getColor(x,y),alpha=pixel>>>24;
                if(alpha==0)continue;
                int red=pixel&255,green=(pixel>>8)&255,blue=(pixel>>16)&255;
                int high=Math.max(red,Math.max(green,blue)),low=Math.min(red,Math.min(green,blue));
                if(high-low>38)continue; // Keep coloured recipe, status and progress artwork.
                int grey=(red+green+blue)/3;
                int tint=grey<85?ClientStyle.mix(0xff080912,theme.edge(),grey/85.0*.50)
                    :grey<150?ClientStyle.mix(theme.edge(),theme.shade(),(grey-85)/65.0)
                    :grey<205?ClientStyle.mix(theme.shade(),theme.card(),(grey-150)/55.0)
                    :ClientStyle.mix(theme.card(),theme.accent(),(grey-205)/50.0*.68);
                // Subtle light falloff, brushed texture and inset slot contrast.
                // Preserve alpha and all original outlines, including custom resource packs.
                double v=y/(double)Math.max(1,image.getHeight()-1),u=x/(double)Math.max(1,image.getWidth()-1);
                if(grey>=150&&grey<205){
                    double glow=Math.max(0,1-Math.hypot(u-.18,v-.08)*1.75);
                    double grain=(Math.floorMod(x*37+y*73+x*y,11)-5)*.003;
                    tint=ClientStyle.mix(tint,theme.accent(),.04+.16*glow+grain);
                    tint=ClientStyle.mix(tint,0xff080916,.12*v);
                }else if(grey>=85&&grey<150){
                    tint=ClientStyle.mix(tint,0xff070b16,.22+v*.08);
                }
                int abgr=(alpha<<24)|((tint&255)<<16)|(tint&0xff00)|((tint>>16)&255);
                image.setColor(x,y,abgr);
            }
            Identifier result=client.getTextureManager().registerDynamicTexture("cp_skin",new NativeImageBackedTexture(image));
            image=null;TEXTURES.put(key,result);return result;
        }catch(Exception ex){
            if(image!=null)image.close();
            dev.chunkprogression.ChunkProgression.LOG.warn("Could not theme container "+original,ex);
            TEXTURES.put(key,original);return original;
        }
    }
    public static int labelColor(int color){
        if(!(MinecraftClient.getInstance().currentScreen instanceof HandledScreen<?>)||ClientStyle.containerTheme()==null)return color;
        int rgb=color&0xffffff;
        // Vanilla container labels are dark grey. With a dark themed surface they need light contrast.
        if(rgb==0x404040||rgb==0x000000||rgb==0x3f3f3f)return (color&0xff000000)|0xe9e5f7;
        return color;
    }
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
