package dev.chunkprogression.client;

import com.google.gson.Gson;
import dev.chunkprogression.Catalog;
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
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.text.OrderedText;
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
    private static volatile Map<String,LongSet> opened=Map.of();
    private static volatile String renderDimension="";
    private static KeyBinding key;
    private static final Deque<Net.Message> queue=new ArrayDeque<>();
    private record Popup(Net.Message message,long start){}
    private static final List<Popup> popups=new ArrayList<>();
    private static Net.Message level,roll;
    private static long levelAt,rollAt,rollRequestedAt,snapshotAt;
    private static boolean rollPlayed;
    private static int lastTickCard=-1;
    private static long lastTickSound;
    public static final long ROLL_DURATION=Net.ROLL_MS;
    public static final int ROLL_TARGET=27;
    public record RollCard(String item,int rarity){}
    private static List<RollCard> rollStrip=List.of();
    public static final int[] RARITY={0xffa1a8c6,0xff59aaff,0xffb271ff,0xffffce6b};
    public static final String[] RARITY_NAMES={"Обычная","Редкая","Эпическая","Легендарная"};
    @Override public void onInitializeClient(){
        ClientStyle.load();
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client,screen,width,height)->{
            if(screen instanceof net.minecraft.client.gui.screen.DownloadingTerrainScreen)net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen).register((s,c,x,y,delta)->{if(ClientStyle.vanillaMenus())LoadingView.draw(c,s.width,s.height,-1);});
            if(screen instanceof net.minecraft.client.gui.screen.TitleScreen&&ClientStyle.vanillaMenus()){
                for(var button:net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen)){
                    String label=button.getMessage().getString();
                    if(button.getWidth()<=20||label.contains("Realms")||label.contains("Mojang")||button.getY()>=height-14)button.visible=false;
                }
            }
            if(screen instanceof net.minecraft.client.gui.screen.option.OptionsScreen){
                int w=width>=410?132:90;
                net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen).add(
                    net.minecraft.client.gui.widget.ButtonWidget.builder(Text.literal(width>=410?"Настройки мода":"Мод"),button->client.setScreen(new ProgressionScreen(screen)))
                        .dimensions(6,6,w,20).build());
            }
        });
        net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.resource.ResourceType.CLIENT_RESOURCES)
            .registerReloadListener(new net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener(){
                @Override public Identifier getFabricId(){return Identifier.of("chunkprogression","clear_gui_skins");}
                @Override public void reload(net.minecraft.resource.ResourceManager manager){MinecraftClient.getInstance().execute(VanillaUi::clearTextures);}
            });
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_ENTITIES.register(Veil::draw);
        key=KeyBindingHelper.registerKeyBinding(new KeyBinding("key.chunkprogression.menu",InputUtil.Type.KEYSYM,GLFW.GLFW_KEY_G,"category.chunkprogression"));
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->{
            view=null;opened=Map.of();renderDimension="";queue.clear();popups.clear();level=roll=null;rollStrip=List.of();rollRequestedAt=0;
            ProgressionScreen.resetSession();Veil.reset();
        });
        ClientPlayNetworking.registerGlobalReceiver(Net.Snapshot.ID,(payload,context)->context.client().execute(()->{
            try{
                Net.View v=GSON.fromJson(payload.json(),Net.View.class);
                Map<String,LongSet> copy=new HashMap<>();v.open.forEach((k,list)->{
                    LongOpenHashSet set=new LongOpenHashSet(list.size());for(String coord:list){int[] c=Data.coords(coord);set.add(ChunkPos.toLong(c[0],c[1]));}copy.put(k,LongSets.unmodifiable(set));
                });
                Map<String,LongSet> immutable=Map.copyOf(copy);boolean changed=!opened.equals(immutable);
                if(view!=null){
                    int old=view.level;
                    for(int threshold:new int[]{3,5,9,10,15})if(old<threshold&&v.level>=threshold){
                        String unlocked=threshold==3?"Магазин":threshold==5?"Крутки":threshold==9?"Сюжет и архив":threshold==10?"Территория":"Навыки";
                        queue.addLast(new Net.Message("unlock","Открыто: "+unlocked,"",0));
                    }
                }
                view=v;snapshotAt=System.currentTimeMillis();opened=immutable;
                if(changed&&context.client().world!=null)context.client().worldRenderer.reload();
            }catch(RuntimeException e){dev.chunkprogression.ChunkProgression.LOG.warn("Invalid progression snapshot",e);}
        }));
        ClientPlayNetworking.registerGlobalReceiver(Net.Notice.ID,(payload,context)->context.client().execute(()->{
            try{receive(GSON.fromJson(payload.json(),Net.Message.class));}catch(RuntimeException e){dev.chunkprogression.ChunkProgression.LOG.warn("Invalid notice",e);}
        }));
        ClientTickEvents.END_CLIENT_TICK.register(client->{
            Veil.tick(client);
            String dim=client.world==null?"":client.world.getRegistryKey().getValue().toString();
            if(!dim.equals(renderDimension)){
                renderDimension=dim;Veil.reset();if(client.world!=null&&view!=null)client.worldRenderer.reload();
            }
            while(key.wasPressed()){
                if(client.player==null)continue;
                if(client.currentScreen instanceof ProgressionScreen)client.setScreen(null);
                else if(client.currentScreen==null){request(new Net.Request("sync"));client.setScreen(new ProgressionScreen(false));}
            }
            long now=System.currentTimeMillis();
            popups.removeIf(t->now-t.start()>3400);
            if(popups.size()<5&&!queue.isEmpty()){
                boolean audible=false;while(popups.size()<5&&!queue.isEmpty()){var msg=queue.removeFirst();audible|=!msg.type().equals("roll_purchase");popups.add(new Popup(msg,now));}
                if(audible)click();
            }
            if(roll!=null&&!rollPlayed&&now-rollAt>=ROLL_DURATION){rollPlayed=true;if(ClientPlayNetworking.canSend(Net.Action.ID))ClientPlayNetworking.send(new Net.Action("finish_roll"));chime(1.1f+.16f*roll.rarity(),.32f);}
        });
        HudRenderCallback.EVENT.register((context,tickCounter)->{
            if(!(MinecraftClient.getInstance().currentScreen instanceof ProgressionScreen))drawHud(context);
        });
    }
    public static boolean isMenuKey(int keyCode,int scanCode){return key!=null&&key.matchesKey(keyCode,scanCode);}
    public static boolean accessible(int x,int z){LongSet cells=opened.get(renderDimension);return cells==null||cells.contains(ChunkPos.toLong(x,z));}
    public static boolean hidden(BlockPos p){
        LongSet chunks=opened.get(renderDimension);
        return chunks!=null&&!chunks.contains(ChunkPos.toLong(p));
    }
    public static void request(Net.Request request){
        if(ClientPlayNetworking.canSend(Net.Action.ID))ClientPlayNetworking.send(new Net.Action(GSON.toJson(request)));
    }
    public static void click(){MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.BLOCK_AMETHYST_BLOCK_HIT,1.55F,0.13F));}
    private static void chime(float pitch,float volume){
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,pitch,volume));
    }
    private static void receive(Net.Message m){
        if(m==null)return;
        long now=System.currentTimeMillis();MinecraftClient c=MinecraftClient.getInstance();
        switch(m.type()){
            case "impact" -> {String[] args=m.text().split(",");if(args.length==4)Veil.contact(Double.parseDouble(args[0]),Double.parseDouble(args[1]),Double.parseDouble(args[2]),args[3].equals("x"));}
            case "anomaly" -> {if(now-Veil.glitch>120000){Veil.glitch=now;Veil.sound("static",.14f);queue.addLast(m);}}
            case "admin" -> c.setScreen(new ProgressionScreen(true));
            case "level" -> {level=m;levelAt=now;chime(.85f+.16f*m.rarity(),.42f);}
            case "roll" -> {
                roll=m;rollAt=now;rollPlayed=false;rollRequestedAt=0;lastTickCard=-1;lastTickSound=0;
                rollStrip=makeStrip(m);chime(.85f,.20f);
            }
            default -> {if(m.type().equals("error"))rollRequestedAt=0;if(queue.size()<128)queue.addLast(m);}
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
    public static boolean rolling(){return roll!=null&&System.currentTimeMillis()-rollAt<ROLL_DURATION;}
    public static boolean rollBusy(){return (view!=null&&view.prizePending)||rolling()||(rollRequestedAt!=0&&System.currentTimeMillis()-rollRequestedAt<1800);}
    public static Net.Message rollMessage(){return roll;}
    public static List<RollCard> rollCards(){return rollStrip;}
    public static long rollElapsed(){return System.currentTimeMillis()-rollAt;}
    public static void startRoll(String category){
        if(rollBusy())return;rollRequestedAt=System.currentTimeMillis();request(new Net.Request("roll_"+category));
    }
    public static void skipRoll(){
        if(!rolling())return;
        rollAt=System.currentTimeMillis()-ROLL_DURATION;rollPlayed=true;
        if(ClientPlayNetworking.canSend(Net.Action.ID))ClientPlayNetworking.send(new Net.Action("skip_roll"));
        chime(1.1f+.16f*roll.rarity(),.32f);
    }
    public static double rollPosition(){
        double t=Math.max(0,Math.min(1,rollElapsed()/(double)ROLL_DURATION));
        return 4+(ROLL_TARGET-4)*(1-Math.pow(1-t,2.05));
    }
    public static void rouletteSound(double position){
        int card=(int)Math.floor(position+.5);long now=System.currentTimeMillis();
        if(rolling()&&card!=lastTickCard&&now-lastTickSound>=45){
            lastTickCard=card;lastTickSound=now;
            MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK.value(),1.3f,.10f));
        }
    }
    private static List<RollCard> makeStrip(Net.Message result){
        String category=result.text();
        List<List<RollCard>> pools=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        List<List<RollCard>> mod=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        for(Item item:Registries.ITEM){
            Identifier id=Registries.ITEM.getId(item);
            int rarity=dev.chunkprogression.Rewards.tier(item);
            if(dev.chunkprogression.Rewards.eligible(item,category))pools.get(rarity).add(new RollCard(id.toString(),rarity));
            else if(dev.chunkprogression.Rewards.eligible(item,"mod")&&((item instanceof BlockItem)==category.equals("block")))mod.get(rarity).add(new RollCard(id.toString(),rarity));
        }
        int[] weight=view!=null?view.rarityWeights:new int[]{780,180,35,5};
        Random random=new Random();List<RollCard> strip=new ArrayList<>();
        RollCard winner=new RollCard(result.item(),result.rarity());
        boolean modAvailable=mod.stream().anyMatch(list->!list.isEmpty());
        for(int i=0;i<42;i++){
            if(i==ROLL_TARGET){strip.add(winner);continue;}
            var chosen=dev.chunkprogression.Rewards.chooseMod(random,modAvailable)?mod:pools;
            int total=0;for(int t=0;t<4;t++)if(!chosen.get(t).isEmpty())total+=Math.max(0,weight[t]);
            if(total<=0){strip.add(winner);continue;}
            int n=random.nextInt(total),tier=0;
            for(int t=0;t<4;t++)if(!chosen.get(t).isEmpty()){n-=Math.max(0,weight[t]);if(n<0){tier=t;break;}}
            var choices=chosen.get(tier);strip.add(choices.isEmpty()?winner:choices.get(random.nextInt(choices.size())));
        }
        return List.copyOf(strip);
    }
    public static String timer(Net.View v){
        if(!v.daylightCycle)return "Время остановлено";
        // The server refreshes the underlying timer on every snapshot. Between packets,
        // interpolate at most a second, so paused worlds don't appear to keep ticking.
        long elapsed=Math.min(1000,Math.max(0,System.currentTimeMillis()-snapshotAt));
        long seconds=(Math.max(0,v.ticksUntilDawn-elapsed/50)+19)/20;
        return String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60);
    }
    public static String label(Data.Quest q){
        String label=baseLabel(q);return q!=null&&q.hint!=null&&!q.hint.isEmpty()?label+" ("+q.hint+")":label;
    }
    public static String storyGoal(dev.chunkprogression.Campaign.Task task){
        return switch(task.kind()){
            case "site"->"Исследуйте: "+dev.chunkprogression.Campaign.SITE[Integer.parseInt(task.target())];
            case "mine"->"Добудьте "+task.count()+" блоков камня, земли или сланца";
            case "vote"->"Выберите ответ внизу вкладки «Сюжет»";
            default->"Внесите: "+itemName("minecraft:"+task.target())+" ×"+task.count();
        };
    }
    public static String baseLabel(Data.Quest q){
        if(q==null)return "";
        return switch(q.kind){
            case "chunks" -> "Посетить разные чанки: "+q.amount;
            case "biomes" -> "Посетить разные биомы: "+q.amount;
            case "height" -> "Подняться до Y = "+q.target+" или выше";
            case "below" -> "Спуститься ниже Y = "+q.target;
            case "swim" -> "Проплыть "+q.amount+" блоков";
            case "climb" -> "Подняться по лестнице на "+q.amount+" блоков";
            case "sneakwalk" -> "Пройти крадучись "+q.amount+" блоков";
            case "excavate" -> "Добыть "+q.amount+" природных блоков";
            case "eat" -> "Съесть: "+itemName(q.target)+" ×"+q.amount;
            case "hunt" -> "Победить мобов ×"+q.amount;
            case "walk" -> "Пройти "+q.amount+" блоков";
            case "sprint" -> "Пробежать "+q.amount+" блоков";
            case "jump" -> "Прыгнуть "+q.amount+" раз";
            case "sneak" -> "Присесть "+q.amount+" раз";
            case "fish" -> "Выловить рыбу ×"+q.amount;
            case "breed" -> "Развести животных ×"+q.amount;
            case "enchant" -> "Зачаровать предметы ×"+q.amount;
            case "trade" -> "Сделок с жителями ×"+q.amount;
            case "place" -> "Поставить: "+itemName(q.target)+" ×"+q.amount;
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
    private static int pinnedGroup(DrawContext ctx,MinecraftClient c,String heading,List<Data.Quest> quests,int x,int y,int width,int accent){
        if(quests.isEmpty())return y;
        List<List<OrderedText>> labels=new ArrayList<>();
        int mode=ClientStyle.hud();boolean compact=mode>=2;
        int h=compact?15:19;
        for(Data.Quest q:quests){List<OrderedText> lines=c.textRenderer.wrapLines(Text.literal(label(q)),width-16);labels.add(lines);h+=compact?20:lines.size()*10+13;}
        if(mode!=3)ctx.fill(x,y,x+width,y+h,mode==1?0x50101018:ClientStyle.menu().panel());if(mode==0||mode==2)ctx.fill(x,y,x+2,y+h,accent);
        ctx.drawTextWithShadow(c.textRenderer,heading,x+7,y+5,accent);int yy=y+(compact?14:18);
        for(int i=0;i<quests.size();i++){
            Data.Quest q=quests.get(i);
            if(compact){ctx.drawTextWithShadow(c.textRenderer,c.textRenderer.trimToWidth(label(q),width-14),x+7,yy,0xfff2eafe);yy+=9;}
            else for(OrderedText line:labels.get(i)){ctx.drawTextWithShadow(c.textRenderer,line,x+7,yy,0xfff2eafe);yy+=10;}
            ctx.drawTextWithShadow(c.textRenderer,q.progress+" / "+q.amount,x+7,yy,0xffbbb0d6);
            int bw=width-58,barX=x+50;if(mode!=3)ctx.fill(barX,yy+3,barX+bw,yy+6,0xff3b304f);
            int progress=(int)Math.round((double)Math.min(q.progress,q.amount)/Math.max(1,q.amount)*bw);if(mode!=3)ctx.fill(barX,yy+3,barX+progress,yy+6,accent);
            yy+=compact?11:13;
        }
        return y+h+5;
    }
    static void drawHud(DrawContext ctx){
        MinecraftClient c=MinecraftClient.getInstance();if(c.player==null)return;
        int width=ctx.getScaledWindowWidth(),height=ctx.getScaledWindowHeight();long now=System.currentTimeMillis();
        int pinnedBottom=8;
        if(now-Veil.glitch<250){for(int i=0;i<3;i++){int y=(int)((i*87+now/8)%height);ctx.fill(0,y,width,y+2,0x228175dc);}}
        Net.View v=view;
        if(c.currentScreen==null&&v!=null){
            int pw=Math.max(100,Math.min(205,width/2-10)),px=width-pw-8;
            List<Data.Quest> daily=new ArrayList<>();
            for(int i=0;i<v.daily.size();i++)if((v.pinnedDailies&(1<<i))!=0&&!v.daily.get(i).complete)daily.add(v.daily.get(i));
            pinnedBottom=pinnedGroup(ctx,c,"Ежедневное",daily,px,pinnedBottom,pw,ClientStyle.menu().accent());
            if(v.pinnedDailies!=0&&v.challenge!=null&&!v.challenge.complete)pinnedBottom=pinnedGroup(ctx,c,"Задание дня",List.of(v.challenge),px,pinnedBottom,pw,0xffe6c384);
            if(v.pinMain&&v.active!=null&&!v.active.complete)pinnedBottom=pinnedGroup(ctx,c,"Главное",List.of(v.active),px,pinnedBottom,pw,0xfff0bb6d);
            if(v.pinStory&&v.level>=dev.chunkprogression.Unlocks.STORY&&v.step<50){
                var t=dev.chunkprogression.Campaign.task(v.step);
                Data.Quest story=new Data.Quest("story",storyGoal(t),t.kind().equals("vote")?Math.max(1,v.online/2+1):t.count(),0,0);
                story.progress=t.kind().equals("vote")?Arrays.stream(v.votes).max().orElse(0):t.kind().equals("site")&&v.discovered.contains(Integer.parseInt(t.target()))?1:v.progress;
                pinnedBottom=pinnedGroup(ctx,c,"Сюжет",List.of(story),px,pinnedBottom,pw,0xffd1a4ff);
            }
        }
        for(int slot=0;slot<popups.size();slot++){
            Net.Message toast=popups.get(slot).message();long toastAt=popups.get(slot).start();
            long time=now-toastAt;int panel=Math.min(212,width-10),rowH=30;
            float enter=Math.min(1f,time/180f),exit=Math.min(1f,(3400-time)/240f);float show=ClientStyle.animations()?Math.min(enter,exit):1;
            boolean left=pinnedBottom+rowH*popups.size()>height-5;
            int x=left?8-(int)((1-show)*panel):width-panel-8+(int)((1-show)*panel),y=(left?8:pinnedBottom)+slot*rowH;
            int color=toast.type().equals("main")?0xfff0bb6d:toast.type().equals("error")?0xffff808f:ClientStyle.menu().accent();
            ctx.fill(x,y,x+panel,y+27,ClientStyle.menu().panel());ctx.fill(x,y,x+2,y+27,color);
            boolean item=toast.item()!=null&&!toast.item().isEmpty();
            if(item)ctx.drawItem(stack(toast.item()),x+5,y+5);
            String detail=toast.text()+(item?": "+itemName(toast.item()):"");
            var lines=c.textRenderer.wrapLines(Text.literal(detail),panel-(item?30:12));
            int yy=y+(lines.size()==1?9:4);
            for(int i=0;i<Math.min(2,lines.size());i++)ctx.drawTextWithShadow(c.textRenderer,lines.get(i),x+(item?25:6),yy+i*10,i==0?0xfff5efff:ClientStyle.menu().muted());
        }
        if(level!=null&&now-levelAt<3400){
            long time=now-levelAt;int color=rarityColor(level.rarity());int center=width/2;int y=42;
            int w=Math.min(width-16,168+(int)(Math.sin(Math.min(1,time/600f)*Math.PI/2)*34));
            ctx.fill(center-w/2,y,center+w/2,y+45,0xe0171229);ctx.fill(center-w/2,y,center+w/2,y+2,color);
            ctx.drawCenteredTextWithShadow(c.textRenderer,"ПОВЫШЕНИЕ УРОВНЯ",center,y+8,0xffe6dfff);
            ctx.getMatrices().push();ctx.getMatrices().translate(center,y+26,0);ctx.getMatrices().scale(1.35f,1.35f,1);
            ctx.drawCenteredTextWithShadow(c.textRenderer,level.text(),0,0,color);ctx.getMatrices().pop();
            for(int i=0;ClientStyle.animations()&&i<14+level.rarity()*8;i++){double a=i*2.39996;double radius=22+(time%900)/18.0;int px=center+(int)(Math.cos(a)*radius*1.8),py=y+24+(int)(Math.sin(a)*radius*.4);ctx.fill(px,py,px+2,py+2,color);}
        }
        if(roll!=null&&!(c.currentScreen instanceof ProgressionScreen)&&now-rollAt>=ROLL_DURATION&&now-rollAt<ROLL_DURATION+3000) {
            int x=width/2-90,y=height/2+25;ctx.fill(x,y,x+180,y+42,0xea171126);
            ctx.drawItem(stack(roll.item()),x+8,y+13);ctx.drawTextWithShadow(c.textRenderer,rarityName(roll.rarity()),x+32,y+6,rarityColor(roll.rarity()));
            ctx.drawTextWithShadow(c.textRenderer,c.textRenderer.trimToWidth(itemName(roll.item()),140),x+32,y+23,0xfff4edff);
        }
    }
}
