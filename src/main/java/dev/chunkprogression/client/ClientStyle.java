package dev.chunkprogression.client;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;

/** Per-installation presentation preferences, never used for server permissions. */
public final class ClientStyle {
    public record Theme(String name,int accent,int panel,int card,int shade,int hover,int edge,int muted,int top,int bottom){}
    public static final Theme[] MENUS={
        new Theme("Космос",0xffb6a4ff,0xd0141123,0xe421233e,0xe51b172b,0xff604995,0xff50406d,0xffc2b6d9,0x2a100c20,0x7a120e25),
        new Theme("Океан",0xff75e8e0,0xe00b202a,0xe4133540,0xe50c252e,0xff286878,0xff317b89,0xffb4d8df,0x80101f2e,0xc0082933),
        new Theme("Закат",0xffffb878,0xe02b1922,0xe43a292c,0xe5281923,0xff87513d,0xff9c5c47,0xffe0c4bd,0x80a03a29,0xba2d111b),
        new Theme("Графит",0xffd5e0ec,0xef161b22,0xe42a313a,0xe51b2028,0xff4a5667,0xff657488,0xffced4df,0xb01c2530,0xe011151b)
    };
    public record Wall(String name,int dark,int edge,int glow,int core,int style){}
    public static final Wall[] WALLS={
        new Wall("Эфир",0x9420173b,0x9d6248ac,0xb49e75f3,0x8e6242a1,0),
        new Wall("Кристалл",0x80203448,0xab4cadce,0xd09feeff,0x805ba9c9,1),
        new Wall("Полярное сияние",0x74102d31,0x7064b8a5,0xcb8fffe0,0xa148baa0,2),
        new Wall("Контур",0x38232733,0x905d6a83,0xb8cedbf8,0x40353f51,3)
    };
    private static final Gson JSON=new Gson();
    private static final class Preferences {
        int menu,wall,hud,containers;
        boolean animations=true,wallMotion=true,vanillaMenus=true;
    }
    private static Preferences current=new Preferences();
    private static Path path(){return FabricLoader.getInstance().getConfigDir().resolve("chunkprogression-client.json");}
    public static void load(){
        try{
            if(Files.exists(path()))try(var reader=Files.newBufferedReader(path())){
                Preferences loaded=JSON.fromJson(reader,Preferences.class);if(loaded!=null)current=loaded;
            }
        }catch(Exception e){dev.chunkprogression.ChunkProgression.LOG.warn("Invalid client style preferences",e);}
        current.menu=Math.max(0,Math.min(MENUS.length-1,current.menu));current.wall=Math.max(0,Math.min(WALLS.length-1,current.wall));
        current.hud=Math.max(0,Math.min(3,current.hud));current.containers=Math.max(0,Math.min(5,current.containers));
    }
    private static void save(){
        try{
            Path file=path(),tmp=file.resolveSibling(file.getFileName()+".tmp");
            Files.createDirectories(file.getParent());Files.writeString(tmp,JSON.toJson(current));
            try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
        }catch(Exception e){dev.chunkprogression.ChunkProgression.LOG.warn("Unable to save client style",e);}
    }
    public static int menuIndex(){return current.menu;}
    public static int wallIndex(){return current.wall;}
    public static Theme menu(){return MENUS[current.menu];}
    public static Wall wall(){return WALLS[current.wall];}
    public static boolean animations(){return current.animations;}
    public static boolean wallMotion(){return current.wallMotion;}
    public static void menu(int n){current.menu=Math.max(0,Math.min(MENUS.length-1,n));save();}
    public static void wall(int n){current.wall=Math.max(0,Math.min(WALLS.length-1,n));save();}
    public static void toggleAnimations(){current.animations=!current.animations;save();}
    public static void toggleWallMotion(){current.wallMotion=!current.wallMotion;save();}
    public static final String[] HUD_NAMES={"Космический","Прозрачный","Компактный","Минималистичный"};
    public static int hud(){return current.hud;}
    public static void cycleHud(){current.hud=(current.hud+1)%HUD_NAMES.length;save();}
    public static boolean vanillaMenus(){return current.vanillaMenus;}
    public static void toggleVanillaMenus(){current.vanillaMenus=!current.vanillaMenus;save();}
    public static String containerName(){return current.containers==0?"Как меню":current.containers==5?"Ванильный":MENUS[current.containers-1].name();}
    public static Theme containerTheme(){return current.containers==5?null:current.containers==0?menu():MENUS[current.containers-1];}
    public static void cycleContainers(){current.containers=(current.containers+1)%6;save();}
    public static void reset(){current=new Preferences();save();}
    public static int mix(int a,int b,double t){
        t=Math.max(0,Math.min(1,t));int out=0;
        for(int i=0;i<32;i+=8)out|=((int)Math.round(((a>>>i)&255)*(1-t)+((b>>>i)&255)*t))<<i;
        return out;
    }
}
