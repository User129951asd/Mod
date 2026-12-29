package dev.chunkprogression;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.*;
import net.minecraft.world.Heightmap;
import net.minecraft.world.GameRules;
import net.minecraft.world.chunk.WorldChunk;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import static dev.chunkprogression.Data.*;

public final class Progression {
    private final MinecraftServer server;
    private final Path savePath,configPath;
    private final Data state;
    private final Config config;
    private final Map<UUID,Last> last=new HashMap<>();
    private final Map<UUID,Break> breaking=new HashMap<>();
    private final Map<UUID,Long> requestTicks=new HashMap<>();
    private final Map<UUID,Long> rollReady=new HashMap<>();
    private List<List<Item>> blockRewardPools,itemRewardPools;
    private final Random random=new Random();
    private long tick;
    private boolean dirty;

    private record Last(String dim,double x,double y,double z,boolean sneaking){}
    private record Break(BlockPos pos,String block,boolean natural){}
    public Progression(MinecraftServer server){
        this.server=server;
        savePath=server.getSavePath(WorldSavePath.ROOT).resolve("chunkprogression/state.json");
        configPath=FabricLoader.getInstance().getConfigDir().resolve("chunkprogression.json");
        try {
            boolean existed=java.nio.file.Files.exists(configPath);
            config=Store.read(configPath,Config.class,new Config());
            int previousBaseXp=existed?config.baseXp:100,previousXpIncrement=existed?config.xpIncrement:35;
            state=Store.read(savePath,Data.class,new Data());
            if(state.version<1||state.version>2)throw new IOException("Unsupported save format "+state.version);
            if(state.version==1&&java.nio.file.Files.exists(savePath)){
                Path backup=savePath.resolveSibling("state-pre-0.2.0.json");
                if(!java.nio.file.Files.exists(backup))java.nio.file.Files.copy(savePath,backup);
            }
            boolean configChanged=config.migrateBalance();
            if(!existed||configChanged)Store.write(configPath,config);
            if(state.migrate(config,previousBaseXp,previousXpIncrement))dirty=true;
        } catch(IOException e){throw new IllegalStateException("Chunk Progression: refusing to overwrite unreadable data",e);}
    }
    public void start(){
        ServerWorld w=server.getOverworld();
        if(!region(w).initialized)initialize(w,w.getSpawnPos(),true);
        state.day=Math.max(state.day,Math.floorDiv(w.getTimeOfDay(),24000L)); dirty=true;
        save();
    }
    public void save(){
        if(!dirty)return;
        try{
            for(Region r:state.worlds.values())for(NaturalChunk n:r.open.values())n.snapshot();
            Store.write(savePath,state);dirty=false;
        }catch(IOException e){ChunkProgression.LOG.error("Unable to save progression data",e);}
    }
    static String id(ServerWorld w){return w.getRegistryKey().getValue().toString();}
    private Region region(ServerWorld w){return state.worlds.computeIfAbsent(id(w),k->new Region());}
    private Player data(ServerPlayerEntity p){return state.players.computeIfAbsent(p.getUuidAsString(),k->new Player());}
    public boolean open(ServerWorld w,BlockPos pos){
        Region r=state.worlds.get(id(w));
        return r==null||!r.initialized||r.isOpen(pos.getX()>>4,pos.getZ()>>4);
    }
    public boolean allowed(ServerWorld w,double x,double z){
        Region r=state.worlds.get(id(w));if(r==null||!r.initialized)return true;
        return Boundary.allowed(r,x,z,.29);
    }
    public Boundary.Motion bounceItem(ServerWorld world,double x,double z,double dx,double dz){
        Region r=state.worlds.get(id(world));
        return r==null||!r.initialized?new Boundary.Motion(dx,dz,false,false):Boundary.bounce(r,x,z,dx,dz,.12);
    }
    private boolean countable(ServerWorld w,BlockPos pos,BlockState st){
        return !st.isAir() && st.getBlock().asItem()!=Items.AIR && st.getHardness(w,pos)>=0;
    }
    private void scan(ServerWorld w,Region r,int cx,int cz){
        if(r.isOpen(cx,cz))return;
        WorldChunk c=w.getChunk(cx,cz);
        NaturalChunk n=new NaturalChunk();n.minY=w.getBottomY();
        BlockPos.Mutable pos=new BlockPos.Mutable();
        Map<String,Long> collected=new HashMap<>();
        for(int y=w.getBottomY();y<w.getTopY();y++)
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                pos.set((cx<<4)+x,y,(cz<<4)+z);
                BlockState block=c.getBlockState(pos);
                if(countable(w,pos,block)){
                    n.bits().set(n.index(x,y,z));collected.merge(Registries.BLOCK.getId(block.getBlock()).toString(),1L,Long::sum);
                }
            }
        n.snapshot();n.counts.putAll(collected);collected.forEach(r::adjust);r.open.put(key(cx,cz),n);dirty=true;
    }
    public void blockChanged(ServerWorld w,BlockPos pos,BlockState old,BlockState updated){
        if(old==null||old.getBlock()==updated.getBlock())return;
        Region r=state.worlds.get(id(w));if(r==null)return;
        NaturalChunk n=r.open.get(key(pos.getX()>>4,pos.getZ()>>4));
        if(n!=null&&n.remove(pos.getX(),pos.getY(),pos.getZ())){
            String blockId=Registries.BLOCK.getId(old.getBlock()).toString();
            r.adjust(blockId,-1);n.counts.computeIfPresent(blockId,(k,value)->value<=1?null:value-1);dirty=true;
        }
    }
    private BlockPos safeAt(ServerWorld w,int x,int z){
        int y=w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x,z);
        if(y<=w.getBottomY()+1||y>=w.getTopY()-2)return null;
        BlockPos p=new BlockPos(x,y,z);
        BlockState below=w.getBlockState(p.down());
        return below.isSolidBlock(w,p.down())&&below.getFluidState().isEmpty()&&
            !below.isOf(Blocks.MAGMA_BLOCK)&&!below.isOf(Blocks.LAVA)&&
            w.getBlockState(p).isAir()&&w.getBlockState(p.up()).isAir()?p:null;
    }
    private BlockPos chooseStart(ServerWorld w,BlockPos start){
        int ox=start.getX()>>4,oz=start.getZ()>>4;
        BlockPos fallback=null;
        int radius=MathHelper.clamp(config.starterSearchRadius,0,10);
        for(int ring=0;ring<=radius;ring++)
            for(int dz=-ring;dz<=ring;dz++)for(int dx=-ring;dx<=ring;dx++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;
                int cx=ox+dx,cz=oz+dz;w.getChunk(cx,cz);
                BlockPos safe=null;
                for(int x=3;x<=12&&safe==null;x+=3)for(int z=3;z<=12&&safe==null;z+=3)safe=safeAt(w,(cx<<4)+x,(cz<<4)+z);
                if(safe==null)continue;
                if(fallback==null)fallback=safe;
                BlockPos.Mutable pos=new BlockPos.Mutable();boolean wood=false;
                for(int x=0;x<16&&!wood;x++)for(int z=0;z<16&&!wood;z++){
                    int bx=(cx<<4)+x,bz=(cz<<4)+z;
                    int top=w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,bx,bz);
                    for(int y=Math.max(w.getBottomY(),top-8);y<Math.min(w.getTopY(),top+3);y++){
                        if(w.getBlockState(pos.set(bx,y,bz)).isIn(BlockTags.LOGS)){wood=true;break;}
                    }
                }
                if(wood)return safe;
            }
        // New worlds only: create a safe survival starter if the surrounding area is unsuitable.
        BlockPos safe=fallback;
        if(safe==null){
            int x=(ox<<4)+8,z=(oz<<4)+8;
            int y=MathHelper.clamp(w.getSeaLevel()+8,w.getBottomY()+5,w.getTopY()-6);
            safe=new BlockPos(x,y,z);
            for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){
                w.setBlockState(safe.add(dx,-1,dz),Blocks.GRASS_BLOCK.getDefaultState());
                w.setBlockState(safe.add(dx,0,dz),Blocks.AIR.getDefaultState());
                w.setBlockState(safe.add(dx,1,dz),Blocks.AIR.getDefaultState());
            }
        }
        BlockPos trunk=safe.add(2,0,0);
        w.setBlockState(trunk.down(),Blocks.DIRT.getDefaultState());
        for(int y=0;y<5;y++)w.setBlockState(trunk.up(y),Blocks.OAK_LOG.getDefaultState());
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)if(x!=0||z!=0)w.setBlockState(trunk.add(x,3,z),Blocks.OAK_LEAVES.getDefaultState());
        w.setBlockState(trunk.up(5),Blocks.OAK_LEAVES.getDefaultState());
        return safe;
    }
    private void initialize(ServerWorld w,BlockPos pos,boolean overworld){
        Region r=region(w);if(r.initialized)return;
        BlockPos spawn=overworld?chooseStart(w,pos):pos;
        // Keep the anchor inside its starting chunk so player width does not touch the void.
        int x=(spawn.getX()&~15)+MathHelper.clamp(spawn.getX()&15,1,14);
        int z=(spawn.getZ()&~15)+MathHelper.clamp(spawn.getZ()&15,1,14);
        r.anchorX=x;r.anchorY=spawn.getY();r.anchorZ=z;
        scan(w,r,x>>4,z>>4);r.initialized=true;dirty=true;
        if(overworld)w.setSpawnPos(new BlockPos(x,r.anchorY,z),0f);
    }
    public void join(ServerPlayerEntity p){
        Player d=data(p);ServerWorld w=p.getServerWorld();
        if(!region(w).initialized)initialize(w,p.getBlockPos(),w==server.getOverworld());
        boundary(p);ensureQuests(p,d);send(p);
    }
    public void leave(ServerPlayerEntity p){last.remove(p.getUuid());breaking.remove(p.getUuid());requestTicks.remove(p.getUuid());rollReady.remove(p.getUuid());save();}
    private void boundary(ServerPlayerEntity p){
        ServerWorld w=p.getServerWorld();Region r=region(w);
        if(!r.initialized)initialize(w,p.getBlockPos(),w==server.getOverworld());
        String dim=id(w);Last before=last.get(p.getUuid());
        if(!allowed(w,p.getX(),p.getZ())){
            if(before!=null&&dim.equals(before.dim)&&allowed(w,before.x,before.z))
                p.networkHandler.requestTeleport(before.x,before.y,before.z,p.getYaw(),p.getPitch());
            else p.networkHandler.requestTeleport(r.anchorX+.5,r.anchorY,r.anchorZ+.5,p.getYaw(),p.getPitch());
            p.setVelocity(0,0,0);
        }
        Player d=data(p);
        if(p.isSneaking()&&(before==null||!before.sneaking)){d.sneakCount++;dirty=true;}
        last.put(p.getUuid(),new Last(dim,p.getX(),p.getY(),p.getZ(),p.isSneaking()));
    }
    public boolean beforeBreak(ServerPlayerEntity p,ServerWorld w,BlockPos pos,BlockState st){
        if(!open(w,pos))return false;
        Region r=region(w);
        NaturalChunk n=r.open.get(key(pos.getX()>>4,pos.getZ()>>4));
        breaking.put(p.getUuid(),new Break(pos.toImmutable(),Registries.BLOCK.getId(st.getBlock()).toString(),n!=null&&n.natural(pos.getX(),pos.getY(),pos.getZ())));
        return true;
    }
    public void afterBreak(ServerPlayerEntity p,BlockPos pos,BlockState st){
        Break b=breaking.remove(p.getUuid());if(b==null||!b.pos.equals(pos)||!b.natural)return;
        Player d=data(p);
        if(d.active!=null&&"mine".equals(d.active.kind)&&d.active.target.equals(b.block))d.active.add(1);
        for(Quest q:d.daily)if("mine".equals(q.kind)&&q.target.equals(b.block)&&(q.dimension.isEmpty()||q.dimension.equals(id(p.getServerWorld()))))q.add(1);
        dirty=true;check(p,d);
    }
    private int stat(ServerPlayerEntity p,Identifier id){return p.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(id));}
    private Item item(String id){Identifier i=Identifier.tryParse(id);return i!=null&&Registries.ITEM.containsId(i)?Registries.ITEM.get(i):Items.AIR;}
    private Block block(String id){Identifier i=Identifier.tryParse(id);return i!=null&&Registries.BLOCK.containsId(i)?Registries.BLOCK.get(i):Blocks.AIR;}
    private int inventory(ServerPlayerEntity p,Item item){int total=0;for(int i=0;i<p.getInventory().size();i++){ItemStack s=p.getInventory().getStack(i);if(s.isOf(item))total+=s.getCount();}return total;}
    private long metric(ServerPlayerEntity p,Player d,Quest q){
        return switch(q.kind){
            case "walk" -> ((long)stat(p,Stats.WALK_ONE_CM)+stat(p,Stats.SPRINT_ONE_CM)+stat(p,Stats.CROUCH_ONE_CM))/100;
            case "sprint" -> stat(p,Stats.SPRINT_ONE_CM)/100;
            case "fish" -> stat(p,Stats.FISH_CAUGHT);
            case "breed" -> stat(p,Stats.ANIMALS_BRED);
            case "enchant" -> stat(p,Stats.ENCHANT_ITEM);
            case "trade" -> stat(p,Stats.TRADED_WITH_VILLAGER);
            case "place" -> p.getStatHandler().getStat(Stats.USED.getOrCreateStat(item(q.target)));
            case "jump" -> stat(p,Stats.JUMP);
            case "sneak" -> d.sneakCount;
            case "acquire" -> inventory(p,item(q.target));
            case "craft" -> p.getStatHandler().getStat(Stats.CRAFTED.getOrCreateStat(item(q.target)));
            case "kill" -> {
                Identifier i=Identifier.tryParse(q.target);
                EntityType<?> type=i==null?EntityType.PIG:Registries.ENTITY_TYPE.get(i);
                yield p.getStatHandler().getStat(Stats.KILLED.getOrCreateStat(type));
            }
            case "dimension" -> q.target.equals(id(p.getServerWorld()))?1:0;
            default -> 0;
        };
    }
    private void baseline(ServerPlayerEntity p,Player d,Quest q){
        if(q!=null&&q.base<0)q.base=metric(p,d,q);
    }
    private void update(ServerPlayerEntity p,Player d,Quest q){
        if(q==null||q.complete)return;
        int before=q.progress;
        baseline(p,d,q);
        if("dimension".equals(q.kind)){q.progress=(int)metric(p,d,q);}
        else if(!"mine".equals(q.kind))q.progress=(int)Math.min(q.amount,Math.max(q.progress,Math.max(0,metric(p,d,q)-q.base)));
        if(before!=q.progress)dirty=true;
    }
    private boolean canMine(ServerPlayerEntity p,Block b){
        BlockState st=b.getDefaultState();
        if(!st.isToolRequired())return true;
        for(int i=0;i<p.getInventory().size();i++)if(p.getInventory().getStack(i).isSuitableFor(st))return true;
        return false;
    }
    private Quest dailyQuest(ServerPlayerEntity p,Player d,String kind,String target,int amount){
        Quest q=new Quest(kind,target,amount,config.dailyXp+Math.min(15,d.level/6),config.dailyCoins+Math.min(10,d.level/10));if("mine".equals(kind))q.dimension=id(p.getServerWorld());baseline(p,d,q);return q;
    }
    private List<Quest> generate(ServerPlayerEntity p,Player d){
        int tier=Math.min(5,(d.level-1)/20);
        List<Quest> choices=new ArrayList<>();
        choices.add(dailyQuest(p,d,"walk","",40+random.nextInt(40)+tier*20));
        choices.add(dailyQuest(p,d,"jump","",8+random.nextInt(12)+tier*3));
        choices.add(dailyQuest(p,d,"sneak","",6+random.nextInt(8)+tier*2));
        Region r=region(p.getServerWorld());
        List<String> candidates=r.totals.entrySet().stream().filter(e->e.getValue()>=16&&canMine(p,block(e.getKey())))
            .map(Map.Entry::getKey).sorted().toList();
        List<String> useful=new ArrayList<>();
        for(String k:candidates){Block b=block(k);if(!b.getDefaultState().isToolRequired()||canMine(p,b))useful.add(k);}
        if(!useful.isEmpty()){
            String chosen=useful.get(random.nextInt(useful.size()));
            int max=(int)Math.min(24+tier*8,r.remaining(chosen)/3);
            if(max>=4)choices.add(dailyQuest(p,d,"mine",chosen,Math.max(4,random.nextInt(max-3)+4)));
        }
        int planks=0;
        for(int i=0;i<p.getInventory().size();i++){
            ItemStack s=p.getInventory().getStack(i);
            if(s.isIn(net.minecraft.registry.tag.ItemTags.PLANKS))planks+=s.getCount();
        }
        if(planks>=4)choices.add(dailyQuest(p,d,"craft","minecraft:stick",4));
        Collections.shuffle(choices,random);return new ArrayList<>(choices.subList(0,3));
    }
    private void ensureQuests(ServerPlayerEntity p,Player d){
        if(d.active==null&&d.main<Catalog.MAIN.size()){d.active=Catalog.main(d.main,config);baseline(p,d,d.active);dirty=true;}
        if(d.day<state.day||d.daily.size()!=3){
            d.daily=generate(p,d);d.day=state.day;dirty=true;
            notice(p,"daily","Новые ежедневные задания","",0);
        }
    }
    private void dailyAvailability(ServerPlayerEntity p,Player d){
        // Shared resources may have been mined by another player. Replace an impossible daily mining task.
        for(int i=0;i<d.daily.size();i++){
            Quest q=d.daily.get(i);
            if(!q.complete&&q.progress<q.amount&&"mine".equals(q.kind)&&
                state.worlds.getOrDefault(q.dimension.isEmpty()?id(p.getServerWorld()):q.dimension,new Region()).remaining(q.target)<q.amount-q.progress){
                Set<String> kinds=new HashSet<>();for(Quest existing:d.daily)kinds.add(existing.kind);
                String fallback=!kinds.contains("walk")?"walk":!kinds.contains("jump")?"jump":"sneak";
                d.daily.set(i,dailyQuest(p,d,fallback,"",fallback.equals("walk")?80:14));
                notice(p,"daily","Задание заменено: природный ресурс исчерпан","",0);dirty=true;
            }
        }
    }
    private void reward(ServerPlayerEntity p,Player d,Quest q,boolean main){
        q.complete=true;d.credit(q.coins);int old=d.level;
        int levels=d.awardXp(q.xp,config);
        notice(p,main?"main":"quest",(main?"Главное задание":"Ежедневное задание")+" выполнено: +"+q.xp+" XP, +"+q.coins+" Космонов","",0);
        if(levels>0){
            notice(p,"level","Уровень "+d.level,"",d.level>=75?3:d.level>=50?2:d.level>=25?1:0);
            var unlocked=Catalog.SHOP.stream().filter(o->o.level()>old&&o.level()<=d.level).toList();
            Set<String> departments=new HashSet<>();
            for(Catalog.Offer o:unlocked){
                if(o.departmentLevel()>old&&departments.add(o.department()))notice(p,"shop","Открыт отдел: "+o.department(),"",0);
                notice(p,"shop","Открыт товар",o.item(),0);
            }
        }
        dirty=true;
    }
    private void check(ServerPlayerEntity p,Player d){
        if(d.active!=null&&!d.active.complete&&d.active.progress>=d.active.amount){
            reward(p,d,d.active,true);d.main++;d.active=Catalog.main(d.main,config);baseline(p,d,d.active);
        }
        for(Quest q:d.daily)if(!q.complete&&q.progress>=q.amount)reward(p,d,q,false);
    }
    public void tick(){
        tick++;
        long day=Math.floorDiv(server.getOverworld().getTimeOfDay(),24000L);
        if(day>state.day){state.day=day;dirty=true;}
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList()){
            boundary(p);
            if(tick%10==0){
                Player d=data(p);ensureQuests(p,d);
                update(p,d,d.active);for(Quest q:d.daily)update(p,d,q);
                check(p,d);dailyAvailability(p,d);
                if(tick%20==0)send(p);
            }
        }
        if(tick%100==0)save();
    }
    public void send(ServerPlayerEntity p){
        if(!ServerPlayNetworking.canSend(p,Net.Snapshot.ID))return;
        Player d=data(p);Region r=region(p.getServerWorld());
        Net.View v=new Net.View();v.dimension=id(p.getServerWorld());v.playerX=p.getBlockX()>>4;v.playerZ=p.getBlockZ()>>4;
        v.level=d.level;v.xp=d.xp;v.xpRequired=config.xpRequired(d.level);v.rolls=d.rolls;v.coins=d.coins;v.main=d.main;v.active=d.active;
        v.daily=d.daily;v.shop=Catalog.SHOP;v.admin=p.hasPermissionLevel(2);v.nextCost=config.cost(r.open.size());v.day=state.day;
        ServerWorld overworld=server.getOverworld();
        v.daylightCycle=overworld.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE);
        v.ticksUntilDawn=Math.max(0,(state.day+1)*24000L-overworld.getTimeOfDay());
        v.pinnedDailies=d.pinnedDailies;v.pinMain=d.pinMain;v.rollCost=config.spinPrice();
        v.totalRolls=d.totalRolls;v.rollHistory=d.rollHistory;v.rarityWeights=config.weights();
        ensureRewardPools();
        v.blockPools=blockRewardPools.stream().mapToInt(List::size).toArray();
        v.itemPools=itemRewardPools.stream().mapToInt(List::size).toArray();
        Map<String,List<String>> opened=new HashMap<>();Map<String,Map<String,Net.FundView>> funds=new HashMap<>();
        for(var e:state.worlds.entrySet()){
            opened.put(e.getKey(),new ArrayList<>(e.getValue().open.keySet()));
            Map<String,Net.FundView> f=new HashMap<>();
            for(var a:e.getValue().funds.entrySet())f.put(a.getKey(),new Net.FundView(a.getValue().paid,a.getValue().cost));
            funds.put(e.getKey(),f);
        }
        v.open=opened;v.funds=funds;
        ServerPlayNetworking.send(p,new Net.Snapshot(Store.JSON.toJson(v)));
    }
    public void notice(ServerPlayerEntity p,String type,String message,String item,int rarity){
        if(ServerPlayNetworking.canSend(p,Net.Notice.ID))ServerPlayNetworking.send(p,new Net.Notice(Store.JSON.toJson(new Net.Message(type,message,item,rarity))));
        else p.sendMessage(Text.literal(message),false);
    }
    private void announce(String message){for(ServerPlayerEntity player:server.getPlayerManager().getPlayerList()){notice(player,"chunk",message,"",0);send(player);}}
    private void contribute(ServerPlayerEntity p,Net.Request req,boolean full){
        ServerWorld w=p.getServerWorld();Region r=region(w);Player d=data(p);
        if(!id(w).equals(req.dimension)||Math.abs((long)req.x)>1874999L||Math.abs((long)req.z)>1874999L||!r.adjacent(req.x,req.z)||(!full&&req.amount<=0))return;
        String key=key(req.x,req.z);
        Funding existing=r.funds.get(key);
        long remaining=existing==null?config.cost(r.open.size()):Math.max(0,existing.cost-existing.paid);
        if((full&&d.coins<remaining)||(!full&&d.coins<=0&&remaining>0)){notice(p,"error","Недостаточно Космонов","",0);return;}
        Funding f=r.funds.computeIfAbsent(key,k->new Funding(config.cost(r.open.size())));
        long paid=f.contribute(d,p.getUuidAsString(),full?remaining:req.amount);if(paid<=0&&f.paid<f.cost){notice(p,"error","Недостаточно Космонов","",0);return;}
        dirty=true;
        if(f.paid>=f.cost){
            try{scan(w,r,req.x,req.z);r.funds.remove(key);save();announce("Открыт чанк ("+req.x+", "+req.z+")");}
            catch(RuntimeException e){ChunkProgression.LOG.error("Chunk opening failed",e);notice(p,"error","Не удалось открыть чанк; вклад сохранён","",0);}
        }else notice(p,"chunk","Вклад: "+paid+" Космонов","",0);
        save();
    }
    private void give(ServerPlayerEntity p,Item item,int count){
        ItemStack stack=new ItemStack(item,count);
        if(!p.getInventory().insertStack(stack)&&!stack.isEmpty())p.dropItem(stack,false);
    }
    private void buy(ServerPlayerEntity p,int index){
        if(index<0||index>=Catalog.SHOP.size())return;
        Catalog.Offer o=Catalog.SHOP.get(index);Player d=data(p);
        if(d.level<Catalog.SHOP_LEVEL||d.level<o.level()||d.level<o.departmentLevel()){notice(p,"error","Товар ещё закрыт","",0);return;}
        if(d.coins<o.price()){notice(p,"error","Недостаточно Космонов","",0);return;}
        Item item=item(o.item());if(item==Items.AIR)return;
        d.coins-=o.price();give(p,item,o.count());dirty=true;notice(p,"shop","Покупка: "+o.count()+" шт.",o.item(),0);
        update(p,d,d.active);check(p,d);save();
    }
    private int rarity(List<List<Item>> pools){
        int[] weights=config.weights();
        int total=0;for(int i=0;i<4;i++)if(!pools.get(i).isEmpty())total+=weights[i];
        if(total<=0)return -1;
        int n=random.nextInt(total);
        for(int i=0;i<4;i++){if(pools.get(i).isEmpty())continue;n-=weights[i];if(n<0)return i;}
        return -1;
    }
    private int itemRarity(ItemStack s){
        int vanilla=switch(s.getRarity()){case COMMON->0;case UNCOMMON->1;case RARE->2;case EPIC->3;};
        return Catalog.rewardTier(Registries.ITEM.getId(s.getItem()).getPath(),vanilla);
    }
    private boolean eligible(Item i,boolean blocks){
        return i!=Items.AIR&&blocks==(i instanceof BlockItem)&&Catalog.rewardIdAllowed(Registries.ITEM.getId(i).getPath());
    }
    private void ensureRewardPools(){
        if(blockRewardPools!=null)return;
        blockRewardPools=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        itemRewardPools=List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        for(Item i:Registries.ITEM){
            boolean blocks=i instanceof BlockItem;
            if(eligible(i,blocks))(blocks?blockRewardPools:itemRewardPools).get(itemRarity(i.getDefaultStack())).add(i);
        }
    }
    private void buyRoll(ServerPlayerEntity p){
        Player d=data(p);
        if(!d.purchaseRoll(config)){notice(p,"error","Недостаточно Космонов для крутки","",0);return;}
        dirty=true;notice(p,"shop","Крутка куплена за "+config.spinPrice()+" КС","",0);save();
    }
    private void roll(ServerPlayerEntity p,boolean blocks){
        Player d=data(p);if(d.rolls<=0){notice(p,"error","Нет доступных круток","",0);return;}
        if(tick<rollReady.getOrDefault(p.getUuid(),0L)){notice(p,"error","Дождитесь завершения рулетки","",0);return;}
        ensureRewardPools();
        List<List<Item>> pools=blocks?blockRewardPools:itemRewardPools;
        int rarity=rarity(pools);
        if(rarity<0){notice(p,"error","Нет подходящих наград","",0);return;}
        List<Item> pool=pools.get(rarity);Item chosen=pool.get(random.nextInt(pool.size()));
        String chosenId=Registries.ITEM.getId(chosen).toString();
        d.rolls--;d.recordRoll(chosenId,rarity,blocks);rollReady.put(p.getUuid(),tick+100);give(p,chosen,1);dirty=true;
        notice(p,"roll",blocks?"block":"item",chosenId,rarity);
        update(p,d,d.active);check(p,d);save();
    }
    public void adminXp(ServerPlayerEntity p,int amount){
        if(!p.hasPermissionLevel(2))return;Player d=data(p);int old=d.level;d.awardXp(MathHelper.clamp(amount,1,1000000),config);dirty=true;
        if(d.level>old)notice(p,"level","Уровень "+d.level,"",2);send(p);save();
    }
    public void refresh(ServerPlayerEntity p){if(!p.hasPermissionLevel(2))return;Player d=data(p);d.daily=generate(p,d);d.day=state.day;dirty=true;notice(p,"daily","Ежедневные задания обновлены","",0);send(p);save();}
    public void adminComplete(ServerPlayerEntity p,int index){
        if(!p.hasPermissionLevel(2))return;Player d=data(p);ensureQuests(p,d);
        Quest q=index<0?d.active:index<d.daily.size()?d.daily.get(index):null;
        if(q!=null&&!q.complete){q.progress=q.amount;check(p,d);}send(p);save();
    }
    public void adminMainAt(ServerPlayerEntity p,int number){
        if(!p.hasPermissionLevel(2)||number<1||number>Catalog.MAIN.size())return;
        Player d=data(p);d.main=number-1;d.active=Catalog.main(d.main,config);baseline(p,d,d.active);
        // Operator test: skip earlier tasks without awarding their rewards.
        d.active.progress=d.active.amount;check(p,d);dirty=true;send(p);save();
    }
    public void adminChunks(ServerPlayerEntity p,int count){
        if(!p.hasPermissionLevel(2))return;ServerWorld w=p.getServerWorld();Region r=region(w);count=MathHelper.clamp(count,1,32);
        for(int i=0;i<count;i++){
            Set<String> candidates=new LinkedHashSet<>();
            for(String k:r.open.keySet()){int[] v=coords(k);for(int[] a:new int[][]{{1,0},{-1,0},{0,1},{0,-1}})if(r.adjacent(v[0]+a[0],v[1]+a[1]))candidates.add(key(v[0]+a[0],v[1]+a[1]));}
            String chosen=candidates.stream().min(Comparator.comparingLong(k->{int[] v=coords(k);return Math.abs((long)v[0]-(p.getBlockX()>>4))+Math.abs((long)v[1]-(p.getBlockZ()>>4));})).orElse(null);
            if(chosen==null)break;int[] c=coords(chosen);scan(w,r,c[0],c[1]);
            Funding f=r.funds.remove(chosen);if(f!=null)for(var e:f.contributions.entrySet()){Player owner=state.players.get(e.getKey());if(owner!=null)owner.credit(e.getValue());}
        }
        save();announce("Администратор открыл территорию");
    }
    public void handle(ServerPlayerEntity p,String json){
        if(json.length()>4096)return;
        long previous=requestTicks.getOrDefault(p.getUuid(),-100L);
        if(tick-previous<3)return;requestTicks.put(p.getUuid(),tick);
        try{
            Net.Request req=Store.JSON.fromJson(json,Net.Request.class);if(req==null||req.type==null)return;
            switch(req.type){
                case "sync" -> {}
                case "contribute" -> contribute(p,req,false);
                case "contribute_full" -> contribute(p,req,true);
                case "buy_roll" -> buyRoll(p);
                case "pin_daily" -> {Player d=data(p);d.pinDaily(req.index,req.amount!=0);dirty=true;save();}
                case "pin_main" -> {Player d=data(p);d.pinMain=req.amount!=0;dirty=true;save();}
                case "buy" -> buy(p,req.index);
                case "roll_block" -> roll(p,true);
                case "roll_item" -> roll(p,false);
                case "admin_xp" -> adminXp(p,req.amount);
                case "admin_daily" -> refresh(p);
                case "admin_complete" -> adminComplete(p,req.index);
                case "admin_main_at" -> adminMainAt(p,req.index);
                case "admin_chunks" -> adminChunks(p,req.amount);
                default -> {return;}
            }
            send(p);
        }catch(RuntimeException e){ChunkProgression.LOG.warn("Rejected progression request",e);}
    }
}
