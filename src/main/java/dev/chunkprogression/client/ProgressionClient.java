package dev.chunkprogression.client;

import com.google.gson.Gson;
import dev.chunkprogression.Data;
import dev.chunkprogression.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import org.lwjgl.glfw.GLFW;

import java.util.*;

public final class ProgressionClient implements ClientModInitializer {
    private static final Gson GSON=new Gson();
    public static volatile Net.View view;
    // Immutable snapshot, safe to read on world-render worker threads.
    private static volatile Map<String,LongSet> opened=Map.of();
    private static volatile String renderDimension="";
    private static KeyBinding key;
    private static final Deque<Net.Message> queue=new ArrayDeque<>();
    private static Net.Message toast,level,roll;
    private static long toastAt,levelAt,rollAt;
    private static boolean rollPlayed;
    public static final int[] RARITY={0xffa1a8c6,0xff59aaff,0xffb271ff,0xffffce6b};
    public static final String[] RARITY_NAMES={"Обычная","Редкая","Эпическая","Легендарная"};
    @Override public void onInitializeClient(){
        key=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.chunkprogression.menu",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_G,"category.chunkprogression"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{view=null;opened=Map.of();renderDimension="";queue.clear();toast=level=roll=null;});
        ClientPlayNetworking.registerGlobalReceiver(Net.Snapshot.ID,(payload,context)->context.client().execute(()->{
            try{
                Net.View v=GSON.fromJson(payload.json(),Net.View.class);
                Map<String,LongSet> copy=new HashMap<>();v.open.forEach((k,list)->{LongOpenHashSet set=new LongOpenHashSet(list.size());for(String coord:list){int[] c=Data.coords(coord);set.add(ChunkPos.toLong(c[0],c[1]));}copy.put(k,LongSets.unmodifiable(set));});
                Map<String,LongSet> immutable=Map.copyOf(copy);boolean changed=!opened.equals(immutable);
                view=v;opened=immutable;
                if(changed&&context.client().world!=null)context.client().worldRenderer.reload();
            }catch(RuntimeException e){dev.chunkprogression.ChunkProgression.LOG.warn("Invalid progression snapshot",e);}
        }));
        ClientPlayNetworking.registerGlobalReceiver(Net.Notice.ID,(payload,context)->context.client().execute(()->{
            try{receive(GSON.fromJson(payload.json(),Net.Message.class));}catch(RuntimeException e){dev.chunkprogression.ChunkProgression.LOG.warn("Invalid notice",e);}
        }));
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            String dim=client.world==null?"":client.world.getRegistryKey().getValue().toString();
            if(!dim.equals(renderDimension)){
                renderDimension=dim;if(client.world!=null&&view!=null)client.worldRenderer.reload();
            }
            while(key.wasPressed()){
                if(client.player==null)continue;
                if(client.currentScreen instanceof ProgressionScreen)client.setScreen(null);
                else if(client.currentScreen==null){request(new Net.Request("sync"));client.setScreen(new ProgressionScreen(false));}
            }
            long now=System.currentTimeMillis();
            if((toast==null||now-toastAt>3000)&&!queue.isEmpty()){
                toast=queue.removeFirst();toastAt=now;click();
            }
        });
        HudRenderCallback.EVENT.register((context,tickCounter)->drawHud(context));
    }
    public static boolean hidden(BlockPos p){
        LongSet chunks=opened.get(renderDimension);
        return chunks!=null&&!chunks.contains(ChunkPos.toLong(p));
    }
    public static void request(Net.Request request){
        if(!ClientPlayNetworking.canSend(Net.Action.ID))return;
        ClientPlayNetworking.send(new Net.Action(GSON.toJson(request)));
    }
    public static void click(){MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK.value(),1.12F,0.22F));}
    private static void chime(float pitch,float volume){
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,pitch,volume));
    }
    private static void receive(Net.Message m){
        if(m==null)return;
        long now=System.currentTimeMillis();MinecraftClient c=MinecraftClient.getInstance();
        switch(m.type()){
            case "admin" -> c.setScreen(new ProgressionScreen(true));
            case "level" -> {level=m;levelAt=now;chime(.85f+.16f*m.rarity(),.42f);}
            case "roll" -> {roll=m;rollAt=now;rollPlayed=false;chime(.95f,.22f);}
            default -> {if(queue.size()<128)queue.addLast(m);}
        }
    }
    public static ItemStack stack(String id){
        Identifier i=Identifier.tryParse(id==null?"":id);return i!=null&&Registries.ITEM.containsId(i)?Registries.ITEM.get(i).getDefaultStack():ItemStack.EMPTY;
    }
    public static String itemName(String id){
        ItemStack stack=stack(id);return stack.isEmpty()?id:stack.getName().getString();
    }
    public static int rarityColor(int r){return RARITY[Math.min(3,Math.max(0,r))];}
    public static String rarityName(int r){return RARITY_NAMES[Math.min(3,Math.max(0,r))];}
    public static boolean rolling(){return roll!=null&&System.currentTimeMillis()-rollAt<1550;}
    public static Net.Message rollMessage(){return roll;}
    public static long rollElapsed(){return System.currentTimeMillis()-rollAt;}
    public static void clearRoll(){roll=null;}
    public static String label(Data.Quest q){
        if(q==null)return "";
        return switch(q.kind){
            case "walk" -> "Пройти "+q.amount+" блоков";
            case "jump" -> "Прыгнуть "+q.amount+" раз";
            case "sneak" -> "Присесть "+q.amount+" раз";
            case "acquire" -> "Получить: "+itemName(q.target)+" ×"+q.amount;
            case "craft" -> "Скрафтить: "+itemName(q.target)+" ×"+q.amount;
            case "mine" -> "Добыть: "+itemName(q.target)+" ×"+q.amount;
            case "kill" -> {
                Identifier i=Identifier.tryParse(q.target);
                String name=i!=null&&Registries.ENTITY_TYPE.containsId(i)?Registries.ENTITY_TYPE.get(i).getName().getString():q.target;
                yield "Победить: "+name+" ×"+q.amount;
            }
            case "dimension" -> q.target.endsWith("the_nether")?"Попасть в Незер":"Попасть в Энд";
            default -> q.target;
        };
    }
    static void drawHud(DrawContext ctx){
        MinecraftClient c=MinecraftClient.getInstance();if(c.player==null)return;
        int width=ctx.getScaledWindowWidth(),height=ctx.getScaledWindowHeight();long now=System.currentTimeMillis();
        if(toast!=null&&now-toastAt<3000){
            long time=now-toastAt;int panel=Math.min(226,width-10);
            float enter=Math.min(1f,time/220f),exit=Math.min(1f,(3000-time)/250f);float show=Math.min(enter,exit);
            int x=width-panel-8+(int)((1-show)*panel),y=8;
            int color=toast.type().equals("main")?0xfff0bb6d:toast.type().equals("error")?0xffff808f:0xffb39bff;
            ctx.fill(x,y,x+panel,y+42,0xf0161126);ctx.fill(x,y,x+3,y+42,color);
            if(toast.item()!=null&&!toast.item().isEmpty())ctx.drawItem(stack(toast.item()),x+7,y+20);
            ctx.drawTextWithShadow(c.textRenderer,Text.literal(toast.type().equals("main")?"ГЛАВНЫЕ ЗАДАНИЯ":"CHUNK PROGRESSION"),x+8,y+6,color);
            String detail=toast.text()+(toast.item()!=null&&!toast.item().isEmpty()?": "+itemName(toast.item()):"");
            ctx.drawTextWithShadow(c.textRenderer,c.textRenderer.trimToWidth(detail,panel-27),x+8+(toast.item()!=null&&!toast.item().isEmpty()?20:0),y+23,0xfff5efff);
        }
        if(level!=null&&now-levelAt<3400){
            long time=now-levelAt;int color=rarityColor(level.rarity());int center=width/2;int y=42;
            int w=Math.min(width-16,168+(int)(Math.sin(Math.min(1,time/600f)*Math.PI/2)*34));
            ctx.fill(center-w/2,y,center+w/2,y+45,0xe0171229);ctx.fill(center-w/2,y,center+w/2,y+2,color);
            ctx.drawCenteredTextWithShadow(c.textRenderer,"ПОВЫШЕНИЕ УРОВНЯ",center,y+8,0xffe6dfff);
            ctx.getMatrices().push();ctx.getMatrices().translate(center,y+26,0);ctx.getMatrices().scale(1.35f,1.35f,1);
            ctx.drawCenteredTextWithShadow(c.textRenderer,level.text(),0,0,color);ctx.getMatrices().pop();
            for(int i=0;i<14+level.rarity()*8;i++){double a=i*2.39996;double radius=22+(time%900)/18.0;int px=center+(int)(Math.cos(a)*radius*1.8),py=y+24+(int)(Math.sin(a)*radius*.4);ctx.fill(px,py,px+2,py+2,color);}
        }
        if(roll!=null&&!rollPlayed&&now-rollAt>=1550){rollPlayed=true;chime(1.2f+.15f*roll.rarity(),.27f);}
        if(roll!=null&&!(c.currentScreen instanceof ProgressionScreen)&&now-rollAt>1550){
            if(now-rollAt<4800) {
                int x=width/2-90,y=height/2+25;ctx.fill(x,y,x+180,y+42,0xea171126);
                ctx.drawItem(stack(roll.item()),x+8,y+13);ctx.drawTextWithShadow(c.textRenderer,rarityName(roll.rarity()),x+32,y+6,rarityColor(roll.rarity()));
                ctx.drawTextWithShadow(c.textRenderer,c.textRenderer.trimToWidth(itemName(roll.item()),140),x+32,y+23,0xfff4edff);
            }else roll=null;
        }
    }
}
