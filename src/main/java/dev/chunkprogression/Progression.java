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
import static net.minecraft.entity.effect.StatusEffects.*;

public final class Progression {
    private final MinecraftServer server;
    private final Path savePath,configPath;
    private final Data state;
    private final Config config;
    private final Map<UUID,Last> last=new HashMap<>();
    public final MiningScope<ServerPlayerEntity> miningScope=new MiningScope<>();
    private int opening;
    private final Map<UUID,Long> impactTimes=new HashMap<>(),expeditionEffects=new HashMap<>();
    private final Map<UUID,Net.Survey> surveyResults=new HashMap<>();
    private final Map<UUID,Long> surveyTicks=new HashMap<>(),surveyReadTicks=new HashMap<>();
    private final Map<UUID,Long> requestTicks=new HashMap<>();
    private List<List<Item>> blockRewardPools,itemRewardPools,modBlockPools,modItemPools;
    private final Random random=new Random();
    private long tick;
    private boolean dirty;

    private record Last(String dim,double x,double y,double z,boolean sneaking){}
    public Progression(MinecraftServer server){
        this.server=server;
        savePath=server.getSavePath(WorldSavePath.ROOT).resolve("chunkprogression/state.json");
        configPath=FabricLoader.getInstance().getConfigDir().resolve("chunkprogression.json");
        try {
            boolean existed=java.nio.file.Files.exists(configPath);
            config=Store.read(configPath,Config.class,new Config());
            int previousBaseXp=existed?config.baseXp:100,previousXpIncrement=existed?config.xpIncrement:35;
            state=Store.read(savePath,Data.class,new Data());
            if(state.version<3&&java.nio.file.Files.exists(savePath))state.legacy=true;
            if(state.version<1||state.version>9)throw new IOException("Unsupported save format "+state.version);
            if(state.version==1&&java.nio.file.Files.exists(savePath)){
                Path backup=savePath.resolveSibling("state-pre-0.2.0.json");
                if(!java.nio.file.Files.exists(backup))java.nio.file.Files.copy(savePath,backup);
            }
            if(state.version<7&&java.nio.file.Files.exists(savePath)){
                Path backup=savePath.resolveSibling("state-pre-0.7.0.json");
                if(!java.nio.file.Files.exists(backup))java.nio.file.Files.copy(savePath,backup);
            }
            boolean configChanged=config.migrateBalance();
            if(!existed||configChanged)Store.write(configPath,config);
            if(state.migrate(config,previousBaseXp,previousXpIncrement))dirty=true;
            if(state.version==3){
                for(Region r:state.worlds.values())r.compactLayout=true;
                for(Player d:state.players.values()){
                    d.daily.clear();d.pinnedDailies=d.pinnedDailies==0?0:7;
                    Quest next=Catalog.main(d.main,config);
                    if(next!=null&&(d.active==null||!d.active.kind.equals(next.kind)||!d.active.target.equals(next.target)))d.active=next;
                }
            }
            if(state.legacy)for(Region r:state.worlds.values())r.compactLayout=true;
            for(Player owner:state.players.values())if(owner.recentDailies==null)owner.recentDailies=new ArrayList<>();
            if(state.version<8){
                if(java.nio.file.Files.exists(savePath)){
                    Path backup=savePath.resolveSibling("state-pre-0.8.0.json");
                    if(!java.nio.file.Files.exists(backup))java.nio.file.Files.copy(savePath,backup);
                }
                // Re-survey old vanilla markers, preserving all existing structures and land.
                for(Region r:state.worlds.values()) {r.surveyed.clear();r.markers.clear();}
                dirty=true;
            }
            if(state.version<9){
                if(java.nio.file.Files.exists(savePath)){
                    Path backup=savePath.resolveSibling("state-pre-0.9.0.json");
                    if(!java.nio.file.Files.exists(backup))java.nio.file.Files.copy(savePath,backup);
                }
                for(Player d:state.players.values()){
                    // Previously unlocked story notes remain available; all future chest finds are personal.
                    d.archive.addAll(state.story.archive);
                    Quest q=Catalog.main(d.main,config);
                    if(q!=null&&(d.active==null||!q.kind.equals(d.active.kind)||!q.target.equals(d.active.target)||q.amount!=d.active.amount))d.active=q;
                    for(Quest t:d.daily)t.difficulty=DailyTasks.difficulty(t);
                }
                for(Region r:state.worlds.values()){r.surveyed.clear();r.markers.clear();}
                dirty=true;
            }
            state.version=9;
        } catch(IOException e){throw new IllegalStateException("Chunk Progression: refusing to overwrite unreadable data",e);}
    }
    public void start(){
        ServerWorld w=server.getOverworld();
        if(!region(w).initialized)initialize(w,w.getSpawnPos(),true);
        if(!state.legacy)for(ServerWorld world:server.getWorlds()){Region area=region(world);for(String k:area.open.keySet()){int[] q=coords(k);sites.expand(world,area,q[0],q[1]);}}
        state.day=Math.max(state.day,Math.floorDiv(w.getTimeOfDay(),24000L)); dirty=true;
        FactoryCheck.verify(server,region(w));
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
    private Player data(ServerPlayerEntity p){return state.player(p.getUuidAsString());}
    public boolean open(ServerWorld w,BlockPos pos){
        Region r=state.worlds.get(id(w));
        return r==null||!r.initialized||r.isOpen(pos.getX()>>4,pos.getZ()>>4);
    }
    public boolean canModify(ServerWorld w,BlockPos pos){return opening>0||!w.getServer().isOnThread()||open(w,pos);}
    public boolean allowed(ServerWorld w,double x,double z){
        Region r=state.worlds.get(id(w));if(r==null||!r.initialized)return true;
        return Boundary.allowed(r,x,z,.29);
    }
    public Boundary.Motion clipPlayer(ServerWorld w,double x,double z,double dx,double dz){Region r=state.worlds.get(id(w));return r==null||!r.initialized?new Boundary.Motion(dx,dz,false,false):Boundary.bounce(r,x,z,dx,dz,.301);}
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
        int frontier=Frontiers.index(id(w));
        if(frontier>=0){opening++;try{Frontiers.decorate(w,cx,cz,frontier);}finally{opening--;}}
        if(!state.legacy){opening++;try{Industry.deposit(w,cx,cz);}finally{opening--;}}
        if(r.initialized&&!state.legacy){opening++;try{Sites.build(w,r,cx,cz);}finally{opening--;}}
        r.markers.remove(key(cx,cz));if(!state.legacy)sites.expand(w,r,cx,cz);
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
    private void scanGroup(ServerWorld world,Region region,List<String> cells){
        if(cells.stream().anyMatch(region.open::containsKey))throw new IllegalStateException("Already opened");
        try{
            for(String cell:cells){
                int[] pos=coords(cell);
                scan(world,region,pos[0],pos[1]);
            }
        }catch(RuntimeException failure){
            // The structures stay in the hidden terrain. Restore access and accounting as one unit.
            for(String cell:cells){
                NaturalChunk chunk=region.open.remove(cell);
                if(chunk!=null)chunk.counts.forEach((block,count)->region.adjust(block,-count));
                Integer type=region.sites.get(cell);
                if(type!=null)region.markers.put(cell,Sites.tiers[type]);
            }
            throw failure;
        }
    }
    boolean surgeProtection(ServerPlayerEntity p){return data(p).profile.has(7);}
    boolean engineer(ServerPlayerEntity p){return data(p).profile.has(4);}
    public boolean workshop(ServerPlayerEntity p,ServerWorld w,BlockPos pos){
        Region r=region(w);if(p.isSpectator()||!r.isOpen(pos.getX()>>4,pos.getZ()>>4)||!w.getBlockState(pos).isOf(Blocks.BARREL)||!p.getMainHandStack().isOf(Items.REDSTONE_TORCH))return false;
        long k=pos.asLong();if(p.isSneaking()){r.workshops.remove(k);dirty=true;p.sendMessage(Text.literal("Станок отключён"),true);return true;}
        if(!Workshop.head(w.getBlockState(pos.up()).getBlock()))return false;
        int branch=Industry.branch(w.getBlockState(pos.up()).getBlock());
        if(!r.technology.contains(branch)){p.sendMessage(Text.literal("Сначала изучите раздел «"+Industry.BRANCH[branch]+"» в мастерской"),false);return true;}
        var machine=r.workshops.computeIfAbsent(k,unused->new Workshop.Machine());dirty=true;
        if(machine.fault&&!w.getBlockState(pos.down()).isOf(Blocks.REDSTONE_BLOCK)){machine.fault=false;machine.status="Защита сброшена";}
        p.sendMessage(Text.literal(machine.status+" · "+machine.energy+"/120 Э · циклов "+machine.cycles),true);return true;
    }
    public void blockChanged(ServerWorld w,BlockPos pos,BlockState old,BlockState updated){
        if(old==null||old.getBlock()==updated.getBlock())return;
        Region r=state.worlds.get(id(w));if(r==null)return;
        if(old.isOf(Blocks.BARREL)&&r.workshops.remove(pos.asLong())!=null)dirty=true;
        NaturalChunk n=r.open.get(key(pos.getX()>>4,pos.getZ()>>4));
        boolean natural=n!=null&&n.remove(pos.getX(),pos.getY(),pos.getZ());
        String blockId=Registries.BLOCK.getId(old.getBlock()).toString();
        if(natural){r.adjust(blockId,-1);n.counts.computeIfPresent(blockId,(k,value)->value<=1?null:value-1);dirty=true;}
        ServerPlayerEntity p=miningScope.current();
        if(p==null||p.getServerWorld()!=w||!open(w,pos)||opening>0||!(updated.isAir()||!updated.getFluidState().isEmpty()))return;
        Player d=data(p);
        if(old.isOf(Blocks.WHEAT)&&old.get(CropBlock.AGE)==7&&d.profile.has(32))give(p,Items.WHEAT,1);
        if(!natural)return;
        if(!p.isCreative())mining(p,old);
        for(Quest task:d.daily)if(task.kind.equals("excavate"))task.add(1);
        if(d.challenge!=null&&(d.challenge.kind.equals("excavate")||d.challenge.kind.equals("mine")&&d.challenge.target.equals(blockId)&&d.challenge.dimension.equals(id(w))))d.challenge.add(1);
        if(d.active!=null&&"mine".equals(d.active.kind)&&d.active.target.equals(blockId))d.active.add(1);
        for(Quest q:d.daily)if("mine".equals(q.kind)&&q.target.equals(blockId)&&(q.dimension.isEmpty()||q.dimension.equals(id(w))))q.add(1);
        dirty=true;check(p,d);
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
        if(overworld&&!state.legacy)Sites.prepareRoute(w,r);
        scan(w,r,x>>4,z>>4);r.initialized=true;dirty=true;
        if(overworld)w.setSpawnPos(new BlockPos(x,r.anchorY,z),0f);
    }
    public void join(ServerPlayerEntity p){
        Player d=data(p);ServerWorld w=p.getServerWorld();
        if(!region(w).initialized)initialize(w,p.getBlockPos(),w==server.getOverworld());
        syncStory(d);boundary(p);ensureQuests(p,d);send(p);
        if(!d.menuHintSeen){
            p.sendMessage(Text.literal("§d[Chunk Progression] §fНажмите G, чтобы открыть меню заданий."),false);
            d.menuHintSeen=true;dirty=true;save();
        }
        advancements(p,d);
    }
    public void leave(ServerPlayerEntity p){radar.remove(p.getUuid());radarQueue.remove(p.getUuid());catches.remove(p.getUuid());last.remove(p.getUuid());impactTimes.remove(p.getUuid());requestTicks.remove(p.getUuid());surveyResults.remove(p.getUuid());surveyTicks.remove(p.getUuid());surveyReadTicks.remove(p.getUuid());resourceHints.remove(p.getUuid());expeditionEffects.remove(p.getUuid());save();}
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
        return open(w,pos);
    }
    public void itemImpact(net.minecraft.entity.Entity entity,boolean x,boolean z){
        long now=System.currentTimeMillis();Long previous=impactTimes.get(entity.getUuid());
        if(previous!=null&&now-previous<350)return;
        if(impactTimes.size()>512)impactTimes.entrySet().removeIf(e->now-e.getValue()>2000);
        impactTimes.put(entity.getUuid(),now);
        double bx=x?Math.rint(entity.getX()/16)*16:entity.getX(),bz=z?Math.rint(entity.getZ()/16)*16:entity.getZ();
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList())if(p.getWorld()==entity.getWorld()&&p.squaredDistanceTo(entity)<64*64)
            notice(p,"impact",bx+","+entity.getY()+","+bz+","+(x?"x":"z"),"",0);
    }
    private int stat(ServerPlayerEntity p,Identifier id){return p.getStatHandler().getStat(Stats.CUSTOM.getOrCreateStat(id));}
    private Item item(String id){Identifier i=Identifier.tryParse(id);return i!=null&&Registries.ITEM.containsId(i)?Registries.ITEM.get(i):Items.AIR;}
    private Block block(String id){Identifier i=Identifier.tryParse(id);return i!=null&&Registries.BLOCK.containsId(i)?Registries.BLOCK.get(i):Blocks.AIR;}
    private int inventory(ServerPlayerEntity p,Item item){int total=0;for(int i=0;i<p.getInventory().size();i++){ItemStack s=p.getInventory().getStack(i);if(s.isOf(item))total+=s.getCount();}return total;}
    private long metric(ServerPlayerEntity p,Player d,Quest q){
        return switch(q.kind){
            case "biomes","chunks" -> q.seen.size();
            case "below" -> p.getY()<Integer.parseInt(q.target)?1:0;
            case "height" -> p.getY()>=Integer.parseInt(q.target)?1:0;
            case "sneakwalk" -> stat(p,Stats.CROUCH_ONE_CM)/100;
            case "swim" -> stat(p,Stats.SWIM_ONE_CM)/100;
            case "climb" -> stat(p,Stats.CLIMB_ONE_CM)/100;
            case "hunt" -> stat(p,Stats.MOB_KILLS);
            case "excavate" -> 0;
            case "walk" -> ((long)stat(p,Stats.WALK_ONE_CM)+stat(p,Stats.SPRINT_ONE_CM)+stat(p,Stats.CROUCH_ONE_CM))/100;
            case "sprint" -> stat(p,Stats.SPRINT_ONE_CM)/100;
            case "fish" -> stat(p,Stats.FISH_CAUGHT);
            case "breed" -> stat(p,Stats.ANIMALS_BRED);
            case "enchant" -> stat(p,Stats.ENCHANT_ITEM);
            case "trade" -> stat(p,Stats.TRADED_WITH_VILLAGER);
            case "place","eat" -> p.getStatHandler().getStat(Stats.USED.getOrCreateStat(item(q.target)));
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
        if(q!=null&&q.base<0){
            q.base=metric(p,d,q);
            if(state.teamMode)for(var member:server.getPlayerManager().getPlayerList())
                q.starts.put(member.getUuidAsString(),metric(member,d,q));
        }
    }
    private void update(ServerPlayerEntity p,Player d,Quest q){
        if(q==null||q.complete)return;
        int before=q.progress;
        baseline(p,d,q);
        if(state.teamMode&&!Set.of("chunks","biomes","excavate","mine","dimension","below","height").contains(q.kind)){
            Map<String,Long> current=new HashMap<>();long held=0;
            for(var member:server.getPlayerManager().getPlayerList()){
                current.put(member.getUuidAsString(),metric(member,d,q));
                if(d.main>0&&q==d.active&&("acquire".equals(q.kind)||"craft".equals(q.kind)))held+=inventory(member,item(q.target));
            }
            q.progress=(int)Math.min(q.amount,Math.max(q.progress,Math.max(held,q.teamDelta(current))));
        }else if("chunks".equals(q.kind)){
            q.seen.add(id(p.getServerWorld())+":"+key(p.getBlockX()>>4,p.getBlockZ()>>4));q.progress=Math.min(q.amount,q.seen.size());
        }else if("biomes".equals(q.kind)){
            p.getWorld().getBiome(p.getBlockPos()).getKey().ifPresent(k->q.seen.add(k.getValue().toString()));
            q.progress=Math.min(q.amount,q.seen.size());
        }else if("excavate".equals(q.kind)){return;}
        else if("dimension".equals(q.kind)||"below".equals(q.kind)||"height".equals(q.kind)){q.progress=(int)metric(p,d,q);}
        else if(q==d.active&&("acquire".equals(q.kind)||"craft".equals(q.kind))){
            int held=d.main==0 ? 0 : inventory(p,item(q.target));
            long made="craft".equals(q.kind)?metric(p,d,q)-q.base:0;
            q.progress=(int)Math.min(q.amount,Math.max(q.progress,Math.max(held,made)));
        }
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
        Quest q=new Quest(kind,target,amount,config.dailyXp+Math.min(15,d.level/6)+Math.min(12,amount/8),config.dailyCoins+Math.min(10,d.level/10));if("mine".equals(kind))q.dimension=id(p.getServerWorld());baseline(p,d,q);return q;
    }
    private int held(ServerPlayerEntity p,String name){return inventory(p,item("minecraft:"+name));}
    private void recipe(List<Quest> choices,ServerPlayerEntity p,Player d,String name,DailyTasks.Recipe recipe,int budget){
        int cap=Math.max(recipe.output(),Math.min(recipe.max(),d.level<15?12+recipe.output():24+recipe.output()));
        int count=DailyTasks.craftAmount(new DailyTasks.Recipe(recipe.result(),recipe.input(),recipe.output(),cap),budget,random);
        if(count>0&&item("minecraft:"+name)!=Items.AIR)choices.add(dailyQuest(p,d,"craft","minecraft:"+name,count));
    }
    private void recipe(List<Quest> choices,ServerPlayerEntity p,Player d,String name,int input,int output,int max,int budget){
        recipe(choices,p,d,name,new DailyTasks.Recipe(name,input,output,max),budget);
    }
    private List<Quest> dailyChoices(ServerPlayerEntity p,Player d){
        List<Quest> choices=new ArrayList<>();
        Region r=region(p.getServerWorld());
        int tier=Math.min(5,(d.level-1)/20);
        int boards=0,logs=0;
        String[] wood={"oak","spruce","birch","jungle","acacia","dark_oak","mangrove","cherry"};
        for(String type:wood){
            int log=held(p,type+"_log")+(int)Math.min(64,r.remaining("minecraft:"+type+"_log"));
            int plank=held(p,type+"_planks")+log*4;
            logs+=log;boards+=plank;
            // Select at most one recipe per available wood species to avoid flooding the pool.
            List<Quest> local=new ArrayList<>();
            for(var t:DailyTasks.SPECIES){
                int budget=t.result().equals("planks")?log:plank;
                recipe(local,p,d,type+"_"+t.result(),t,budget);
            }
            if(!local.isEmpty())choices.add(local.get(random.nextInt(local.size())));
        }
        for(var t:DailyTasks.WOOD)recipe(choices,p,d,t.result(),t,boards);
        int cobble=held(p,"cobblestone")+(canMine(p,Blocks.STONE)?(int)Math.min(96,r.remaining("minecraft:stone")):0);
        for(var t:DailyTasks.STONE)recipe(choices,p,d,t.result(),t,cobble);
        if(boards>=4){
            for(String t:List.of("pickaxe","axe","shovel","hoe","sword"))
                recipe(choices,p,d,"stone_"+t,t.equals("shovel")?1:t.equals("sword")||t.equals("hoe")?2:3,1,3,cobble);
            recipe(choices,p,d,"lever",1,1,12,Math.min(cobble,boards*2));
        }
        recipe(choices,p,d,"torch",1,4,40,Math.min(held(p,"coal")+held(p,"charcoal"),boards*2+held(p,"stick")));
        if(boards>=4&&logs>=3)recipe(choices,p,d,"campfire",1,1,3,Math.min(logs/3,held(p,"coal")+held(p,"charcoal")));
        recipe(choices,p,d,"bread",3,1,8,held(p,"wheat"));
        recipe(choices,p,d,"hay_block",9,1,4,held(p,"wheat"));
        recipe(choices,p,d,"paper",3,3,24,held(p,"sugar_cane"));
        recipe(choices,p,d,"bone_meal",1,3,24,held(p,"bone"));
        recipe(choices,p,d,"glass_pane",6,16,48,held(p,"glass"));
        recipe(choices,p,d,"sandstone",4,1,16,held(p,"sand")+(int)Math.min(64,r.remaining("minecraft:sand")));
        for(String mineral:List.of("granite","diorite","andesite"))
            recipe(choices,p,d,"polished_"+mineral,4,4,32,held(p,mineral)+(canMine(p,block("minecraft:"+mineral))?(int)Math.min(64,r.remaining("minecraft:"+mineral)):0));
        for(String metal:List.of("copper","iron","gold"))
            recipe(choices,p,d,metal+"_block",9,1,4,held(p,metal+"_ingot"));
        List<String> natural=new ArrayList<>();long available=0;
        for(var entry:r.totals.entrySet()){
            Block b=block(entry.getKey());long count=entry.getValue();
            if(b==Blocks.AIR||!canMine(p,b))continue;
            if(count>=2)natural.add(entry.getKey());available+=count;
        }
        Collections.shuffle(natural,random);
        for(String id:natural.stream().limit(8).toList()){
            long stock=r.remaining(id);boolean rare=ResourceHints.rare(id,stock);
            int max=(int)Math.min(stock,rare?Math.min(10,Math.max(2,stock/2)):24+tier*4);
            choices.add(dailyQuest(p,d,"mine",id,DailyTasks.amount(random,Math.min(rare?2:4,max),max)));
        }
        if(available>=16&&random.nextInt(15)==0)
            choices.add(dailyQuest(p,d,"excavate","",DailyTasks.amount(random,8,(int)Math.min(24,available))));
        List<Quest> building=new ArrayList<>();
        for(String t:List.of("cobblestone","dirt","torch","oak_planks","spruce_planks","stone_bricks","glass","sandstone","oak_fence","bricks","ladder","cobbled_deepslate")){
            int n=held(p,t);
            if(n>=2)building.add(dailyQuest(p,d,"place","minecraft:"+t,DailyTasks.amount(random,2,Math.min(12,n))));
        }
        Collections.shuffle(building,random);choices.addAll(building.stream().limit(3).toList());
        for(String food:List.of("bread","apple","carrot","baked_potato","cooked_beef","cooked_porkchop","cooked_chicken","cooked_cod","cooked_salmon","melon_slice","sweet_berries")){
            int n=held(p,food);
            if(n>=2&&p.getWorld().getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL)choices.add(dailyQuest(p,d,"eat","minecraft:"+food,DailyTasks.amount(random,1,Math.min(3,n))));
        }
        if(held(p,"fishing_rod")>0&&p.isTouchingWater())choices.add(dailyQuest(p,d,"fish","",DailyTasks.amount(random,1,3)));
        if(p.isTouchingWater())choices.add(dailyQuest(p,d,"swim","",DailyTasks.amount(random,15,45)));
        if(held(p,"ladder")>0||p.isClimbing())choices.add(dailyQuest(p,d,"climb","",DailyTasks.amount(random,6,16)));
        // Practical decoration, food preparation and lightweight exploration.
        recipe(choices,p,d,"stone_button",1,1,16,held(p,"stone"));
        recipe(choices,p,d,"stone_pressure_plate",2,1,8,held(p,"stone"));
        recipe(choices,p,d,"stone_bricks",4,4,32,held(p,"stone"));
        recipe(choices,p,d,"brick_slab",3,6,24,held(p,"bricks"));
        recipe(choices,p,d,"brick_stairs",6,4,24,held(p,"bricks"));
        recipe(choices,p,d,"flower_pot",3,1,6,held(p,"brick"));
        recipe(choices,p,d,"lantern",8,1,5,Math.min(held(p,"iron_nugget"),held(p,"torch")*8));
        recipe(choices,p,d,"iron_nugget",1,9,36,held(p,"iron_ingot"));
        recipe(choices,p,d,"gold_nugget",1,9,36,held(p,"gold_ingot"));
        recipe(choices,p,d,"chiseled_stone_bricks",2,1,8,held(p,"stone_brick_slab"));
        recipe(choices,p,d,"cobbled_deepslate_wall",6,6,24,held(p,"cobbled_deepslate"));
        recipe(choices,p,d,"polished_deepslate",4,4,32,held(p,"cobbled_deepslate"));
        recipe(choices,p,d,"deepslate_bricks",4,4,32,held(p,"polished_deepslate"));
        recipe(choices,p,d,"deepslate_tiles",4,4,32,held(p,"deepslate_bricks"));
        recipe(choices,p,d,"white_wool",4,1,8,held(p,"string"));
        recipe(choices,p,d,"snow_block",4,1,8,held(p,"snowball"));
        recipe(choices,p,d,"clay",4,1,8,held(p,"clay_ball"));
        recipe(choices,p,d,"jack_o_lantern",1,1,4,Math.min(held(p,"carved_pumpkin"),held(p,"torch")));
        recipe(choices,p,d,"melon",9,1,4,held(p,"melon_slice"));
        recipe(choices,p,d,"sugar",1,1,12,held(p,"sugar_cane"));
        recipe(choices,p,d,"cookie",2,8,24,Math.min(held(p,"wheat"),held(p,"cocoa_beans")*2));
        recipe(choices,p,d,"mushroom_stew",1,1,4,Math.min(held(p,"bowl"),Math.min(held(p,"red_mushroom"),held(p,"brown_mushroom"))));
        recipe(choices,p,d,"flint_and_steel",1,1,2,Math.min(held(p,"flint"),held(p,"iron_ingot")));
        recipe(choices,p,d,"bucket",3,1,3,held(p,"iron_ingot"));
        recipe(choices,p,d,"shears",2,1,2,held(p,"iron_ingot"));
        recipe(choices,p,d,"iron_bars",6,16,32,held(p,"iron_ingot"));
        recipe(choices,p,d,"chain",1,1,4,Math.min(held(p,"iron_ingot"),held(p,"iron_nugget")/2));
        for(String t:List.of("oak_log","birch_log","spruce_log","dirt","sand","gravel","cobblestone")){
            String source=t.equals("cobblestone")?"stone":t;
            long availableCount=r.remaining("minecraft:"+source);
            if(availableCount>=4&&canMine(p,block("minecraft:"+source)))choices.add(dailyQuest(p,d,"acquire","minecraft:"+t,DailyTasks.amount(random,2,(int)Math.min(8,availableCount))));
        }
        if(r.open.size()>=3)choices.add(dailyQuest(p,d,"chunks","",Math.min(r.open.size(),DailyTasks.amount(random,2,4))));
        choices.add(dailyQuest(p,d,"walk","",DailyTasks.amount(random,45,145)));
        choices.add(dailyQuest(p,d,"sprint","",DailyTasks.amount(random,35,120)));
        if(choices.size()<3)choices.add(dailyQuest(p,d,"jump","",DailyTasks.amount(random,8,16)));
        return choices;
    }
    private List<Quest> generate(ServerPlayerEntity p,Player d){
        if(d.recentDailies==null)d.recentDailies=new ArrayList<>();
        DailyTasks.remember(d.recentDailies,d.daily);
        List<Quest> result=DailyTasks.select(dailyChoices(p,d),d.recentDailies,random,state.dailyCount);
        DailyTasks.remember(d.recentDailies,result);return result;
    }
    private void ensureQuests(ServerPlayerEntity p,Player d){
        if((d.active==null||DailyTasks.combat(d.active))&&d.main<Catalog.MAIN.size()){d.active=Catalog.main(d.main,config);baseline(p,d,d.active);dirty=true;}
        if(d.day<state.day||d.daily.isEmpty()){
            d.daily=generate(p,d);d.day=state.day;dirty=true;
            notice(p,"daily","Новые ежедневные задания","",0);
        }
    }
    private void ensureChallenge(ServerPlayerEntity p,Player d){
        if(d.challengeDay==state.day)return;
        d.challengeDay=state.day;d.challenge=null;dirty=true;
        if(DailyTasks.challengeDay(state.day)){
            List<Quest> candidates=dailyChoices(p,d);
            Region r=region(p.getServerWorld());
            for(var e:r.totals.entrySet())if(e.getValue()>=120&&canMine(p,block(e.getKey()))){
                candidates.add(dailyQuest(p,d,"mine",e.getKey(),DailyTasks.amount(random,96,(int)Math.min(360,e.getValue()))));
            }
            if(r.open.size()>=8)candidates.add(dailyQuest(p,d,"chunks","",Math.min(20,r.open.size())));
            if(p.isTouchingWater())candidates.add(dailyQuest(p,d,"swim","",DailyTasks.amount(random,350,650)));
            int timber=0;
            for(String species:List.of("oak","birch","spruce","jungle","acacia","dark_oak","mangrove","cherry")){
                int logs=held(p,species+"_log")+(int)Math.min(48,r.remaining("minecraft:"+species+"_log"));
                timber+=logs;
                if(logs>=16)candidates.add(dailyQuest(p,d,"craft","minecraft:"+species+"_planks",4*DailyTasks.amount(random,12,Math.min(48,logs))));
            }
            if(timber>=16)candidates.add(dailyQuest(p,d,"craft","minecraft:stick",DailyTasks.amount(random,20,Math.min(48,timber*2))*4));
            if(held(p,"stone")>=96)candidates.add(dailyQuest(p,d,"craft","minecraft:stone_bricks",DailyTasks.amount(random,16,24)*4));
            if(held(p,"iron_ingot")>=27)candidates.add(dailyQuest(p,d,"craft","minecraft:iron_nugget",DailyTasks.amount(random,12,27)*9));
            if(held(p,"fishing_rod")>0&&p.isTouchingWater())candidates.add(dailyQuest(p,d,"fish","",DailyTasks.amount(random,12,18)));
            // Building projects only where the player already has enough materials.
            for(String id:List.of("cobblestone","dirt","oak_planks","spruce_planks","cobbled_deepslate","stone_bricks"))
                if(held(p,id)>=64)candidates.add(dailyQuest(p,d,"place","minecraft:"+id,DailyTasks.amount(random,48,Math.min(128,held(p,id)))));
            d.challenge=DailyTasks.challenge(candidates,d.previousChallenge,random,d.level);
            if(state.teamMode)d.challenge.base=-1;baseline(p,d,d.challenge);d.previousChallenge=DailyTasks.key(d.challenge);
            notice(p,"main","Доступно особое задание дня","",1);
        }
    }
    private void dailyAvailability(ServerPlayerEntity p,Player d){
        for(int i=0;i<d.daily.size();i++){
            Quest old=d.daily.get(i);
            if(old.complete||(!old.kind.equals("sneakwalk")&&!DailyTasks.combat(old)))continue;
            Set<String> used=new HashSet<>();for(Quest q:d.daily)used.add(DailyTasks.key(q));
            var available=dailyChoices(p,d).stream().filter(q->!used.contains(DailyTasks.key(q))).toList();
            var fresh=DailyTasks.select(available,d.recentDailies,random);
            Quest replacement=fresh.isEmpty()?dailyQuest(p,d,"jump","",DailyTasks.amount(random,8,16)):fresh.getFirst();
            d.daily.set(i,replacement);DailyTasks.remember(d.recentDailies,List.of(replacement));dirty=true;
        }

        Quest special=d.challenge;
        if(special!=null&&!special.complete&&(DailyTasks.combat(special)||(special.kind.equals("mine")&&state.worlds.getOrDefault(special.dimension,new Region()).remaining(special.target)<special.amount-special.progress))){
            Quest replacement=new Quest("walk","",1000,special.xp,special.coins);baseline(p,d,replacement);d.challenge=replacement;dirty=true;
            notice(p,"daily","Задание дня заменено: ресурс исчерпан","",0);
        }
        // Shared resources may have been mined by another player. Replace an impossible daily mining task.
        for(int i=0;i<d.daily.size();i++){
            Quest q=d.daily.get(i);
            if(!q.complete&&q.progress<q.amount&&"mine".equals(q.kind)&&
                state.worlds.getOrDefault(q.dimension.isEmpty()?id(p.getServerWorld()):q.dimension,new Region()).remaining(q.target)<q.amount-q.progress){
                Set<String> used=new HashSet<>();for(Quest existing:d.daily)used.add(DailyTasks.key(existing));
                List<Quest> alternatives=dailyChoices(p,d).stream().filter(t->!used.contains(DailyTasks.key(t))&&!t.kind.equals("excavate")).toList();
                List<Quest> selected=DailyTasks.select(alternatives,d.recentDailies,random);
                if(selected.isEmpty())continue;
                d.daily.set(i,selected.getFirst());DailyTasks.remember(d.recentDailies,List.of(selected.getFirst()));
                notice(p,"daily","Задание заменено: природный ресурс исчерпан","",0);dirty=true;
            }
        }
    }
    private void reward(ServerPlayerEntity p,Player d,Quest q,boolean main){
        var a=d.profile;
        if(main&&d.main>=39&&(d.main+1)%10==0){int tokens=1+d.main/30;a.tokens+=tokens;notice(p,"chunk","Жетоны открытия: +"+tokens,"",0);}
        q.coins+=main?(a.has(12)?35:0):(a.has(10)?25:0);
        q.xp+=main?(a.has(16)?70:0):(a.has(13)?40:0);
        if(!main&&q!=d.challenge&&d.daily.stream().filter(t->!t.complete).count()==1){if(a.has(11)){d.credit(100);notice(p,"quest","Серия дня · +100 монет","",0);}if(a.has(17)){a.tokens++;notice(p,"chunk","Серия дня · +1 жетон","",0);}}
        if(main&&a.has(15)&&(d.main+1)%5==0)a.tokens++;
        if(main&&a.has(19)&&(d.main+1)%10==0)d.rolls++;
        q.complete=true;d.credit(q.coins);int old=d.level;
        int levels=d.awardXp(q.xp,config);
        notice(p,main?"main":"quest",(main?"Главное задание":q==d.challenge?"Задание дня":"Ежедневное задание")+" выполнено: +"+q.xp+" XP, +"+q.coins+" монет","",0);
        if(levels>0){
            notice(p,"level","Уровень "+d.level,"",d.level>=75?3:d.level>=50?2:d.level>=25?1:0);
        }
        dirty=true;
    }
    private void check(ServerPlayerEntity p,Player d){
        if(d.active!=null&&!d.active.complete&&d.active.progress>=d.active.amount){
            reward(p,d,d.active,true);d.main++;d.active=Catalog.main(d.main,config);baseline(p,d,d.active);
        }
        for(Quest q:d.daily)if(!q.complete&&q.progress>=q.amount)reward(p,d,q,false);
        if(d.challenge!=null&&!d.challenge.complete&&d.challenge.progress>=d.challenge.amount)reward(p,d,d.challenge,false);
    }
    public void tick(){
        tick++;if(tick%3==0)for(ServerWorld world:server.getWorlds())processBatch(world);
        if(tick%40==0)for(ServerWorld world:server.getWorlds()){Region region=region(world);for(var e:region.workshops.entrySet()){var machine=e.getValue();machine.status=Workshop.run(world,BlockPos.fromLong(e.getKey()),region,machine);dirty=true;}}
        radarTick();if(!sites.queue.isEmpty()){sites.survey();dirty=true;}
        long day=Math.floorDiv(server.getOverworld().getTimeOfDay(),24000L);
        if(day>state.day){state.day=day;dirty=true;String event=WorldEvents.label(day*24000L,server.getOverworld().getSeed());if(!event.isEmpty())announce(event);}
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList()){
            boundary(p);deliver(p,data(p),false);
            if(tick%10==0){
                Player d=data(p);ensureQuests(p,d);ensureChallenge(p,d);
                update(p,d,d.challenge);update(p,d,d.active);for(Quest q:d.daily)update(p,d,q);
                check(p,d);if(tick%20==0)dailyAvailability(p,d);
                if(tick%20==0){resourceHints.update(p,d,region(p.getServerWorld()),tick);second(p,d);advancements(p,d);send(p);}
            }
        }
        if(tick%100==0)save();
    }
    public void send(ServerPlayerEntity p){
        if(!ServerPlayNetworking.canSend(p,Net.Snapshot.ID))return;
        Player d=data(p);Region r=region(p.getServerWorld());
        Net.View v=new Net.View();v.dimension=id(p.getServerWorld());v.playerX=p.getBlockX()>>4;v.playerZ=p.getBlockZ()>>4;
        var a=d.profile;var story=state.story;v.profile=a;v.legacy=state.legacy;v.pending=r.pending.size();v.step=story.step;v.ending=story.ending;v.progress=story.progress;v.route=story.route;v.online=online().size();v.votes=story.tally(online());v.voted=story.votes.containsKey(p.getUuidAsString());
        v.production=r.production;v.machines=r.workshops.size();v.technology=r.technology;v.products=r.products;
        for(var factory:r.workshops.values()){v.energy+=factory.energy;if(factory.fault)v.faults++;}
        v.labReady=region(server.getOverworld()).technology.contains(4);
        v.labRemaining=Math.max(0,a.sampleReady-server.getOverworld().getTime());
        v.contract=WorldEvents.contract(state.day);v.fulfilled=d.lastContract==state.day;
        v.event=WorldEvents.label(server.getOverworld().getTimeOfDay(),server.getOverworld().getSeed());
        v.archive=d.archive;v.discovered=story.discovered;v.increment=config.chunkCostIncrement;v.cap=config.maxChunkCost;
        v.markers=Sites.visible(r,8+(a.has(1)?1:0)+(a.has(5)?1:0)+(a.has(8)?2:0));
        v.radar=p.hasPermissionLevel(2)&&radar.contains(p.getUuid());
        if(v.radar){v.markers.putAll(r.markers);r.vanillaSites.forEach((k,name)->v.markers.putIfAbsent(k,name.contains("village")?20:name.contains("stronghold")?21:10));}
        for(String k:List.copyOf(v.markers.keySet())){
            int[] xy=coords(k);List<String> g=Sites.group(p.getServerWorld(),r,xy[0],xy[1]);
            if(g.size()>1)for(String part:g){v.footprints.put(part,g);v.markers.put(part,v.markers.get(k));}
        }
        Set<String> below=new HashSet<>();
        for(String k:v.markers.keySet()){
            int[] xy=coords(k);ComplexPlan plan=ModularSites.known(r,xy[0],xy[1]);
            if(plan!=null&&plan.underground)below.add(k);
            else if(r.vanillaSites.containsKey(k)&&r.vanillaSites.get(k).matches(".*(ancient_city|stronghold|trial_chambers).*"))below.add(k);
        }
        v.underground=below;
        ComplexPlan local=ModularSites.known(r,v.playerX,v.playerZ);
        if(local!=null&&r.isOpen(v.playerX,v.playerZ))v.expedition=new Net.ExpeditionView(Campaign.SITE[local.type],local.signalName(),local.secretOpened,local.restored,ModularSites.repairs(local));
        if(story.step<50&&Campaign.task(story.step).kind().equals("site")){
            int t=Integer.parseInt(Campaign.task(story.step).target());
            Region origin=region(server.getOverworld());int[] offset=Sites.layout(origin)[t];
            v.bearing="Верхний мир · от старта "+Math.abs(offset[0])+(offset[0]<0?" на запад":" на восток")+", "+Math.abs(offset[1])+(offset[1]<0?" на север":" на юг");
        }
        if(a.has(0)){
            Map<String,String> biomes=new HashMap<>();
            int range=8+(a.has(1)?1:0)+(a.has(5)?1:0)+(a.has(8)?2:0);
            for(var e:r.biomes.entrySet()){
                int[] xy=coords(e.getKey());
                if(Math.abs(xy[0]-v.playerX)<=range+20&&Math.abs(xy[1]-v.playerZ)<=range+20&&Sites.near(r,xy[0],xy[1],range))biomes.put(e.getKey(),e.getValue());
            }
            v.biomes=biomes;
            for(String cell:biomes.keySet()){int[] pos=coords(cell);int trait=Territory.trait(p.getServerWorld().getSeed(),pos[0],pos[1]);if(trait>0)v.traits.put(cell,Territory.TRAITS[trait]);}
        }
        if(a.has(2)){
            Map<String,String> names=new HashMap<>();
            for(String k:v.markers.keySet()){
                int[] xy=coords(k);int type=Sites.plan(p.getServerWorld(),r,xy[0],xy[1]);
                if(type>=0){var located=ModularSites.known(r,xy[0],xy[1]);names.put(k,Campaign.SITE[type]+(located!=null&&located.underground?" Y="+located.y:""));}
                else if(r.vanillaSites.containsKey(k))names.put(k,r.vanillaSites.get(k));
            }
            v.markerNames=names;
        }
        Net.Survey report=surveyResults.get(p.getUuid());
        if(report!=null&&report.dimension().equals(v.dimension))v.survey=report;
        v.sites=new HashMap<>();for(String k:r.sites.keySet())if(r.visited.contains(k))v.sites.put(k,r.sites.get(k));
        v.level=d.level;v.xp=d.xp;v.xpRequired=config.xpRequired(d.level);v.rolls=d.rolls;v.coins=d.coins;v.main=d.main;v.active=d.active;
        v.daily=d.daily;v.challenge=d.challenge;v.shop=Catalog.SHOP;v.teamMode=state.teamMode;v.admin=p.hasPermissionLevel(2);v.nextCost=config.cost(r.open.size());v.day=state.day;
        ServerWorld overworld=server.getOverworld();
        v.daylightCycle=overworld.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE);
        v.ticksUntilDawn=Math.max(0,(state.day+1)*24000L-overworld.getTimeOfDay());
        v.pinnedDailies=d.pinnedDailies;v.pinMain=d.pinMain;v.pinStory=d.pinStory;v.rollCost=a.spin(config.spinPrice());
        v.prizePending=!d.prize.isEmpty();v.recallLeft=Math.max(0,300000-(System.currentTimeMillis()-a.lastRecall));v.siteCount=story.discovered.size();v.totalRolls=d.totalRolls;v.rollHistory=d.rollHistory;v.rarityWeights=a.weights(config.weights());
        ensureRewardPools();
        v.blockPools=blockRewardPools.stream().mapToInt(List::size).toArray();
        v.itemPools=itemRewardPools.stream().mapToInt(List::size).toArray();v.modPools=modBlockPools.stream().mapToInt(List::size).toArray();
        v.modBlockPools=v.modPools;v.modItemPools=modItemPools.stream().mapToInt(List::size).toArray();
        Map<String,List<String>> opened=new HashMap<>();Map<String,Map<String,Net.FundView>> funds=new HashMap<>();
        for(var e:state.worlds.entrySet()){
            opened.put(e.getKey(),new ArrayList<>(e.getValue().open.keySet()));
            Map<String,Net.FundView> f=new HashMap<>();
            for(var fund:e.getValue().funds.entrySet())f.put(fund.getKey(),new Net.FundView(fund.getValue().paid,fund.getValue().cost));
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
        if(!r.pending.isEmpty()||Sites.group(w,r,req.x,req.z).size()>1){notice(p,"error","Выберите комплекс целиком","",0);return;}
        if(!id(w).equals(req.dimension)||Math.abs((long)req.x)>1874999L||Math.abs((long)req.z)>1874999L||!r.adjacent(req.x,req.z)||(!full&&req.amount<=0))return;
        String key=key(req.x,req.z);
        Funding existing=r.funds.get(key);
        long remaining=existing==null?Territory.quote(config.cost(r.open.size()),config.chunkCostIncrement,config.maxChunkCost,1,0,d.profile.landBonus()):Math.max(0,existing.cost-existing.paid);
        if(full&&req.quote!=remaining){notice(p,"error","Цена изменилась, проверьте взнос","",0);return;}
        if((full&&d.coins<remaining)||(!full&&d.coins<=0&&remaining>0)){notice(p,"error","Недостаточно монет","",0);return;}
        Funding f=r.funds.computeIfAbsent(key,k->new Funding(remaining));
        long paid=f.contribute(d,state.account(p.getUuidAsString()),full?remaining:req.amount);if(paid<=0&&f.paid<f.cost){notice(p,"error","Недостаточно монет","",0);return;}
        dirty=true;
        if(f.paid>=f.cost){
            try{scan(w,r,req.x,req.z);r.funds.remove(key);save();announce("Открыт чанк ("+req.x+", "+req.z+")");}
            catch(RuntimeException e){ChunkProgression.LOG.error("Chunk opening failed",e);notice(p,"error","Не удалось открыть чанк; вклад сохранён","",0);}
        }else notice(p,"chunk","Вклад: "+paid+" монет","",0);
        save();
    }
    private void give(ServerPlayerEntity p,Item item,int count){
        ItemStack stack=new ItemStack(item,count);
        if(!p.getInventory().insertStack(stack)&&!stack.isEmpty())p.dropItem(stack,false);
    }
    private int rarity(List<List<Item>> pools,Player d){
        int[] weights=d.profile.weights(config.weights());
        int total=0;for(int i=0;i<4;i++)if(!pools.get(i).isEmpty())total+=weights[i];
        if(total<=0)return -1;
        int n=random.nextInt(total);
        for(int i=0;i<4;i++){if(pools.get(i).isEmpty())continue;n-=weights[i];if(n<0)return i;}
        return -1;
    }
    private void ensureRewardPools(){
        if(blockRewardPools!=null)return;
        blockRewardPools=newPools(); itemRewardPools=newPools(); modBlockPools=newPools();modItemPools=newPools();
        for(Item i:Registries.ITEM){
            String category=Rewards.category(Registries.ITEM.getId(i),i instanceof BlockItem);
            if(Rewards.eligible(i,category))(category.equals("block")?blockRewardPools:category.equals("item")?itemRewardPools:i instanceof BlockItem?modBlockPools:modItemPools).get(Rewards.tier(i)).add(i);
        }
    }
    private List<List<Item>> newPools(){return List.of(new ArrayList<>(),new ArrayList<>(),new ArrayList<>(),new ArrayList<>());}
    private void buyRoll(ServerPlayerEntity p){
        Player d=data(p);
        int price=d.profile.spin(config.spinPrice());if(d.coins<price||d.rolls>=1000000){notice(p,"error","Недостаточно монет для крутки","",0);return;}
        d.coins-=price;d.rolls++;dirty=true;notice(p,"roll_purchase","Крутка куплена за "+price+" монет","",0);save();
    }
    private void roll(ServerPlayerEntity p,String category){
        Player d=data(p);if(d.rolls<=0){notice(p,"error","Нет доступных круток","",0);return;}
        if(!d.prize.isEmpty()){notice(p,"error","Дождитесь завершения рулетки","",0);return;}
        ensureRewardPools();
        List<List<Item>> pools=category.equals("block")?blockRewardPools:itemRewardPools;
        List<List<Item>> mod=category.equals("block")?modBlockPools:modItemPools;
        if(Rewards.chooseMod(random,mod.stream().anyMatch(list->!list.isEmpty())))pools=mod;
        if(pools.stream().allMatch(List::isEmpty))pools=category.equals("block")?blockRewardPools:itemRewardPools;
        int rarity=rarity(pools,d);
        if(rarity<0){notice(p,"error","Нет подходящих наград","",0);return;}
        List<Item> pool=pools.get(rarity);Item chosen=pool.get(random.nextInt(pool.size()));
        String chosenId=Registries.ITEM.getId(chosen).toString();
        if(!d.profile.has(42)||random.nextInt(20)!=0)d.rolls--;
        d.winner=p.getUuidAsString();d.prize=chosenId;d.prizeCount=(d.profile.has(46)&&random.nextInt(10)==0?2:1)+(d.profile.has(40)&&rarity==0&&chosen.getDefaultStack().getMaxCount()>1?1:0);d.prizeTier=rarity;d.prizeBlock=chosen instanceof BlockItem;
        d.releaseAt=System.currentTimeMillis()+Net.ROLL_MS;dirty=true;save();
        notice(p,"roll",category,chosenId,rarity);
    }
    private void deliver(ServerPlayerEntity p,Player d,boolean confirmed){
        if(d.prize.isEmpty()||!d.winner.isEmpty()&&!d.winner.equals(p.getUuidAsString())||!p.isAlive()||System.currentTimeMillis()<d.releaseAt+(confirmed?0:2000))return;
        Item won=item(d.prize);
        if(won!=Items.AIR){
            give(p,won,d.prizeCount);d.recordRoll(d.prize,d.prizeTier,d.prizeBlock);
            if(d.profile.has(44)&&d.prizeTier>=1)d.awardXp(25,config);
            if(d.profile.has(49)&&d.prizeTier==3)d.profile.tokens+=2;
        }else d.rolls++;
        d.prize="";d.releaseAt=0;dirty=true;update(p,d,d.active);check(p,d);send(p);save();
    }
    private void survey(ServerPlayerEntity p,Net.Request req){
        Player d=data(p);var a=d.profile;ServerWorld w=p.getServerWorld();Region r=region(w);
        if(!a.has(0)||!req.dimension.equals(id(w))||Math.abs((long)req.x)>1874999||Math.abs((long)req.z)>1874999)return;
        int range=8+(a.has(1)?1:0)+(a.has(5)?1:0)+(a.has(8)?2:0);
        if(!Sites.near(r,req.x,req.z,range))return;
        long cooldown=req.amount>0?100:10;
        Map<UUID,Long> timings=req.amount>0?surveyReadTicks:surveyTicks;
        if(tick-timings.getOrDefault(p.getUuid(),-1000L)<cooldown)return;
        Net.Survey old=surveyResults.get(p.getUuid());
        if(req.amount==0&&old!=null&&old.exact()&&old.dimension().equals(id(w))&&old.cell().equals(key(req.x,req.z)))return;
        timings.put(p.getUuid(),tick);
        var cm=w.getChunkManager();var gen=cm.getChunkGenerator();var noise=cm.getNoiseConfig();
        int bx=req.x*16+8,bz=req.z*16+8;
        int height=a.has(1)?gen.getHeight(bx,bz,Heightmap.Type.WORLD_SURFACE_WG,w,noise):w.getSeaLevel();
        String biome=Sites.biome(w,req.x,req.z,height);
        String k=key(req.x,req.z);Map<String,Long> resources=new HashMap<>();
        boolean read=a.has(5)&&req.amount>0;
        if(read){
            NaturalChunk known=r.open.get(k);
            if(known!=null)resources.putAll(known.counts);
            else{
                // An explicit survey samples only this chunk; never adds it to the opened territory.
                WorldChunk chunk=w.getChunk(req.x,req.z);
                BlockPos.Mutable pos=new BlockPos.Mutable();
                for(int y=w.getBottomY();y<w.getTopY();y++)for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                    pos.set(req.x*16+x,y,req.z*16+z);
                    BlockState st=chunk.getBlockState(pos);
                    if(countable(w,pos,st))resources.merge(Registries.BLOCK.getId(st.getBlock()).toString(),1L,Long::sum);
                }
            }
            if(!a.has(8))resources.keySet().removeIf(k2->k2.contains("_ore")||k2.endsWith("ancient_debris"));
            resources=resources.entrySet().stream().sorted(Comparator.<Map.Entry<String,Long>>comparingLong(Map.Entry::getValue).reversed()).limit(80).collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,Map.Entry::getValue));
        }
        surveyResults.put(p.getUuid(),new Net.Survey(id(w),k,biome,a.has(1)?height:Integer.MIN_VALUE,read,resources));
    }
    private void buyFood(ServerPlayerEntity p,int index){
        if(index<0||index>=Catalog.SHOP.size())return;
        Catalog.Offer offer=Catalog.SHOP.get(index);Player d=data(p);
        if(d.level<Catalog.SHOP_LEVEL||d.level<offer.level()||d.coins<offer.price()||!p.isAlive())return;
        Item food=item(offer.item());if(food==Items.AIR)return;
        d.coins-=offer.price();give(p,food,offer.count());dirty=true;save();
        notice(p,"shop","Куплено: "+offer.count()+" шт.",offer.item(),0);
    }
    private void adminStory(ServerPlayerEntity p,int expected,int choice){
        if(!p.hasPermissionLevel(2)||state.story.step>=50||expected!=state.story.step)return;
        Campaign c=state.story;
        if(Campaign.task(c.step).kind().equals("vote")){
            int option=MathHelper.clamp(choice,0,2);c.route[option]+=c.step==49?3:1;
            if(c.step==49){c.ending=option;for(int i=0;i<3;i++)if(c.route[i]>c.route[c.ending])c.ending=i;}
        }
        advance();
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
    private final Set<UUID> radar=new HashSet<>();
    private final Map<UUID,Deque<Sites.Probe>> radarQueue=new LinkedHashMap<>();
    private void surveyView(ServerPlayerEntity p,Net.Request req){
        ServerWorld w=p.getServerWorld();Region r=region(w);
        if(!radar.contains(p.getUuid())||!id(w).equals(req.dimension)||Math.abs((long)req.x)>1874999||Math.abs((long)req.z)>1874999)return;
        int width=MathHelper.clamp(req.amount,1,42),height=MathHelper.clamp(req.index,1,30);
        Deque<Sites.Probe> next=new ArrayDeque<>();
        for(int radius=0;radius<=Math.max(width,height);radius++)
            for(int dx=-Math.min(radius,width);dx<=Math.min(radius,width);dx++)
            for(int dz=-Math.min(radius,height);dz<=Math.min(radius,height);dz++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
                int x=req.x+dx,z=req.z+dz;
                if(Math.abs(x)>1874999||Math.abs(z)>1874999||r.surveyed.contains(key(x,z))||r.isOpen(x,z))continue;
                next.add(new Sites.Probe(w,r,x,z));
            }
        radarQueue.put(p.getUuid(),next);
    }
    private void radarTick(){
        for(var it=radarQueue.entrySet().iterator();it.hasNext();){
            var entry=it.next();var q=entry.getValue();
            var player=server.getPlayerManager().getPlayer(entry.getKey());
            if(q.isEmpty()||player==null||!player.hasPermissionLevel(2)||player.getServerWorld()!=q.peek().w()){it.remove();continue;}
            if(sites.queue.size()>64)return;
            for(int n=0;n<2&&!q.isEmpty();n++){
                var probe=q.removeFirst();String k=key(probe.x(),probe.z());
                if(probe.r().surveyed.contains(k)||!sites.waiting.add(probe))continue;
                int type=Sites.plan(probe.w(),probe.r(),probe.x(),probe.z());
                if(type>=0)probe.r().markers.put(k,Sites.tiers[type]);
                sites.queue.addLast(probe);
            }
            return;
        }
    }
    private void adminTeleport(ServerPlayerEntity p,Net.Request req){
        ServerWorld w=p.getServerWorld();Region r=region(w);
        if(!id(w).equals(req.dimension)||Math.abs((long)req.x)>1874999||Math.abs((long)req.z)>1874999)return;
        if(!r.pending.isEmpty()){notice(p,"error","Идёт открытие территории","",0);return;}
        int x=req.x*16+8,z=req.z*16+8;
        if(!w.getWorldBorder().contains(new BlockPos(x,64,z)))return;
        if(!r.isOpen(req.x,req.z)){
            var group=Sites.group(w,r,req.x,req.z);
            if(!Collections.disjoint(r.funds.keySet(),group)){notice(p,"error","Чанк уже оплачивается","",0);return;}
            scanGroup(w,r,group);save();
        }
        BlockPos at=null;
        for(int radius=0;radius<=6&&at==null;radius++)for(int dx=-radius;dx<=radius&&at==null;dx++)for(int dz=-radius;dz<=radius&&at==null;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            at=safeAt(w,x+dx,z+dz);
            if(w.getDimension().hasCeiling()){
                at=null;
                for(int y=118;y>5;y--){
                    BlockPos pos=new BlockPos(x+dx,y,z+dz);
                    if(w.getBlockState(pos).isAir()&&w.getBlockState(pos.up()).isAir()&&w.getBlockState(pos.down()).isSolidBlock(w,pos.down())&&!w.getBlockState(pos.down()).isOf(Blocks.MAGMA_BLOCK)){at=pos;break;}
                }
            }
        }
        if(at==null){notice(p,"error","Чанк открыт, но безопасного места нет","",0);return;}
        send(p);p.stopRiding();p.fallDistance=0;p.setVelocity(0,0,0);p.teleport(w,at.getX()+.5,at.getY(),at.getZ()+.5,p.getYaw(),0);
        notice(p,"chunk","Телепорт: "+req.x+", "+req.z,"",0);
    }
    public void adminChunks(ServerPlayerEntity p,int count){
        if(!p.hasPermissionLevel(2))return;
        var w=p.getServerWorld();var r=region(w);
        if(!r.pending.isEmpty()){notice(p,"error","Идёт открытие территории","",0);return;}
        Set<String> land=new HashSet<>(r.open.keySet());
        int x=p.getBlockX()>>4,z=p.getBlockZ()>>4;
        int goal=MathHelper.clamp(count,1,50);
        List<String> order=new ArrayList<>();
        while(order.size()<goal){
            var candidates=Territory.around(land,Map.of(),r.funds.keySet(),x,z,1);
            if(candidates.isEmpty())break;
            int[] a=coords(candidates.getFirst());var group=Sites.group(w,r,a[0],a[1]);
            if(!Collections.disjoint(land,group)||!Collections.disjoint(r.funds.keySet(),group))break;
            order.add(candidates.getFirst());for(String part:group)if(!part.equals(candidates.getFirst()))order.add(part);
            land.addAll(group);
        }
        if(order.isEmpty()){notice(p,"error","Нет свободных соседних чанков","",0);return;}
        r.pending.addAll(order);r.reservedTokens=0;r.reservedPrice=0;r.buyer="";dirty=true;save();
        announce("Открываем территорию: "+order.size());
    }
    public void handle(ServerPlayerEntity p,String json){
        if(json.length()>4096)return;
        if(json.equals("finish_roll")){deliver(p,data(p),true);return;}
        if(json.equals("skip_roll")){Player d=data(p);if(!d.prize.isEmpty()&&d.winner.equals(p.getUuidAsString())){d.releaseAt=0;deliver(p,d,true);}return;}
        long previous=requestTicks.getOrDefault(p.getUuid(),-100L);
        
        try{
            Net.Request req=Store.JSON.fromJson(json,Net.Request.class);if(req==null||req.type==null)return;
            if(!Unlocks.allowed(data(p).level,req.type)){notice(p,"error","Откроется на уровне "+Unlocks.required(req.type),"",0);return;}
            if(req.type.startsWith("admin_")&&!p.hasPermissionLevel(2))return;
            if(!req.type.equals("admin_view")){
                if(tick-previous<(req.type.startsWith("admin_")?1:3))return;
                requestTicks.put(p.getUuid(),tick);
            }
            switch(req.type){
                case "admin_tp" -> adminTeleport(p,req);
                case "admin_view" -> {surveyView(p,req);return;}
                case "admin_radar" -> {if(req.amount==1)radar.add(p.getUuid());else{radar.remove(p.getUuid());radarQueue.remove(p.getUuid());}}
                case "sync" -> {}
                case "lab" -> lab(p,req.index);
                case "frontier" -> frontier(p,req.index);
                case "industry" -> {
                    int n=req.index;Region r=region(p.getServerWorld());
                    if(p.isSpectator()||n<1||n>=Industry.PRICE.length||r.technology.contains(n)||!r.technology.contains(Industry.PARENT[n]))return;
                    int cost=Industry.PRICE[n];
                    if(r.production<cost||inventory(p,Items.REDSTONE)<cost){notice(p,"error","Нужны циклы производства и красная пыль","",0);return;}
                    consume(p,Items.REDSTONE,cost);r.technology.add(n);dirty=true;save();announce("Изучено: "+Industry.BRANCH[n]);
                }
                case "contract" -> {
                    long day=state.day;int n=WorldEvents.contract(day);Player owner=data(p);Item part=Industry.parts.get(n);
                    if(p.isSpectator()||owner.lastContract==day||req.index!=n||inventory(p,part)<3)return;
                    consume(p,part,3);owner.credit(180+5*n);owner.awardXp(95,config);owner.lastContract=day;dirty=true;save();notice(p,"quest","Заказ выполнен","",0);
                }
                case "batch" -> purchase(p,req);
                case "survey" -> survey(p,req);
                case "skill" -> {if(data(p).profile.learn(req.index,state.story.step)){dirty=true;save();notice(p,"quest","Навык изучен","",0);}}
                case "story" -> storyAction(p,req);
                case "travel" -> travel(p);
                case "research","assemble" -> research(p,req.index,req.type.equals("assemble"));
                case "contribute" -> contribute(p,req,false);
                case "contribute_full" -> contribute(p,req,true);
                case "buy_roll" -> buyRoll(p);
                case "buy_food" -> buyFood(p,req.index);
                case "admin_team" -> {
                    if(!p.hasPermissionLevel(2))return;
                    if(state.players.values().stream().anyMatch(owner->!owner.prize.isEmpty())){
                        notice(p,"error","Дождитесь выдачи награды рулетки","",0);return;
                    }
                    state.teamMode=req.amount==1;
                    for(var member:server.getPlayerManager().getPlayerList()){
                        Player owner=data(member);ensureQuests(member,owner);syncStory(owner);send(member);
                    }
                    dirty=true;save();announce(state.teamMode?"Общий профиль команды включён":"Личные профили восстановлены");
                }
                case "admin_story" -> adminStory(p,req.index,req.amount);
                case "pin_daily" -> {Player d=data(p);d.pinnedDailies=req.amount!=0?255:0;dirty=true;save();}
                case "pin_story" -> {Player d=data(p);d.pinStory=req.amount!=0;dirty=true;save();}
                case "pin_main" -> {Player d=data(p);d.pinMain=req.amount!=0;dirty=true;save();}
                case "admin_coins" -> {if(p.hasPermissionLevel(2)&&req.amount>0){Player d=data(p);d.credit(Math.min(1000000,req.amount));dirty=true;save();notice(p,"quest","Баланс: "+d.coins+" монет","",0);}}
                case "roll_block" -> roll(p,"block");
                case "roll_item" -> roll(p,"item");
                case "roll_mod" -> {notice(p,"error","Используйте обычные контейнеры","",0);return;}
                case "admin_xp" -> adminXp(p,req.amount);
                case "admin_daily" -> refresh(p);
                case "admin_points","admin_skills","admin_archive","admin_count" -> {
                    if(!p.hasPermissionLevel(2))return;
                    Player d=data(p);var a=d.profile;
                    if(req.type.equals("admin_count")){
                        state.dailyCount=MathHelper.clamp(req.amount,1,8);
                        for(Player owner:state.players.values())owner.daily.clear();
                        for(var online:server.getPlayerManager().getPlayerList())ensureQuests(online,data(online));
                    }else if(req.type.equals("admin_points"))a.bonusPoints=Math.min(10000,a.bonusPoints+MathHelper.clamp(req.amount,1,60));
                    else if(req.type.equals("admin_skills")){
                        a.bonusPoints=Math.max(a.bonusPoints,60-state.story.step-state.story.step/5);
                        for(int n=0;n<60;n++)a.skills.add(n);
                    }else{
                        for(int n=0;n<Campaign.SITE.length;n++)state.story.discovered.add(n);
                        for(int n=0;n<50;n++){d.archive.add(n);if(n<20)a.artifacts.add(n);if(n<15)a.phenomena.add(n);if(n<10)a.tech.add(n);if(n<8)a.expeditionRelics.add(n);}
                    }
                    dirty=true;save();notice(p,"quest",switch(req.type){case "admin_archive"->"Архив полностью открыт";case "admin_skills"->"Изучено 60 навыков";case "admin_points"->"Очки навыков начислены";default->"Задания обновлены";},"",0);
                }
                case "admin_main_at" -> adminMainAt(p,req.index);
                case "admin_chunks" -> adminChunks(p,req.amount);
                default -> {return;}
            }
            send(p);
        }catch(RuntimeException e){ChunkProgression.LOG.warn("Rejected progression request",e);}
    }
    private void grant(ServerPlayerEntity p,String name,boolean condition){
        if(!condition)return;
        var entry=server.getAdvancementLoader().get(Relics.id(name));
        if(entry!=null&&!p.getAdvancementTracker().getProgress(entry).isDone())p.getAdvancementTracker().grantCriterion(entry,"complete");
    }
    private void advancements(ServerPlayerEntity p,Player d){
        Campaign c=state.story;
        int chunks=state.worlds.values().stream().mapToInt(r->r.open.size()).sum(),skills=d.profile.skills.size();
        grant(p,"root",true);
        grant(p,"frontier",chunks>=25);grant(p,"horizon",chunks>=100);
        grant(p,"questmaster",d.main>=30);grant(p,"century",d.main>=100);
        grant(p,"collector",c.discovered.size()>=15);grant(p,"all_sites",c.discovered.size()>=Campaign.SITE.length);
        grant(p,"signal",c.step>=25);grant(p,"finale",c.step>=50);
        grant(p,"scholar",skills>=20);grant(p,"mastery",skills>=60);
        grant(p,"legend",d.rollHistory.values().stream().anyMatch(r->r.rarity==3));
        grant(p,"completion",Campaign.completion(d.main,c.step,d.profile.entries(d.archive.size(),c.discovered.size()),c.discovered.size())>=100);
    }
    private final ResourceHints resourceHints=new ResourceHints();
    private final Sites sites=new Sites();
    private final Map<UUID,Integer> catches=new HashMap<>();
    private List<String> online(){return server.getPlayerManager().getPlayerList().stream().filter(p->Unlocks.allowed(data(p).level,"story")).map(ServerPlayerEntity::getUuidAsString).toList();}
    private List<Player> activeAccounts(){
        return state.players.entrySet().stream().filter(e->e.getKey().equals("team")==state.teamMode).map(Map.Entry::getValue).toList();
    }
    private void syncStory(Player d){
        var a=d.profile;int s=state.story.step;
        if(d.level<Unlocks.STORY)return;
        while(a.claimed<s){
            int n=++a.claimed;
            d.credit(30+n*2);d.awardXp(40+n*3,config);
            if(n%5==0){
                a.tokens+=1+(n>=40?2:0);
                d.credit((a.has(14)?100:0)+(a.has(18)?220:0));
            }
        }
        a.unbound=s>=50;
        if(state.story.allStorySites()&&!a.sitesPaid){a.tokens+=5;a.sitesPaid=true;dirty=true;}
    }
    private void advance(){
        Campaign c=state.story;if(c.step>=50)return;
        c.archive.add(c.step);c.step++;c.progress=0;c.votes.clear();dirty=true;
        for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList()){
            syncStory(data(p));
            if(data(p).level>=Unlocks.STORY)give(p,Relics.items.get(99+c.step),1);
            notice(p,"main",c.step==50?"Финал: "+Campaign.END[c.ending]:"Запись "+c.step+" · +"+(c.step%5==0?2:1)+" очк. навыков","",2);
            send(p);
        }
        save();
    }
    private void storyAction(ServerPlayerEntity p,Net.Request req){
        Campaign c=state.story;
        if(c.step!=req.index||c.step>=50)return;
        var t=Campaign.task(c.step);
        if(t.kind().equals("vote")){
            if(c.vote(p.getUuidAsString(),req.amount,online())){
                for(Player participant:activeAccounts()){
                    if(req.amount==0)participant.profile.tokens+=2;
                    if(req.amount==1)participant.credit(250);
                    if(req.amount==2)participant.rolls++;
                }
                advance();
            }
            dirty=true;save();
        }else if(t.kind().equals("give")){
            Item it=item("minecraft:"+t.target());
            if(it==Items.AIR)return;
            int left=t.count()-c.progress;
            for(int i=0;i<p.getInventory().size()&&left>0;i++){
                ItemStack s=p.getInventory().getStack(i);if(!s.isOf(it))continue;
                int n=Math.min(s.getCount(),left);s.decrement(n);left-=n;c.progress+=n;dirty=true;
                if(it==Items.WATER_BUCKET)give(p,Items.BUCKET,n);
            }
            if(left==0)advance();else{notice(p,"quest","Внесено "+c.progress+" из "+t.count(),"",0);save();}
        }
    }
    private void purchase(ServerPlayerEntity p,Net.Request req){
        var w=p.getServerWorld();var r=region(w);var d=data(p);var a=d.profile;
        if(!r.pending.isEmpty()){notice(p,"error","Дождитесь открытия территории","",0);return;}
        if(!id(w).equals(req.dimension))return;
        List<String> cells=Territory.order(r.open.keySet(),req.cells);
        if(cells.isEmpty()||cells.stream().anyMatch(r.funds::containsKey)){
            notice(p,"error","Проверьте соседство и отдельные взносы","",0);return;
        }
        for(String cell:cells){
            int[] xy=coords(cell);
            if(!cells.containsAll(Sites.group(w,r,xy[0],xy[1]))){notice(p,"error","Нужны все части комплекса","",0);return;}
        }
        int n=cells.size(),tokens=Math.min(n,a.tokens);
        if(req.amount!=tokens)return;
        long price=Territory.quote(config.cost(r.open.size()),config.chunkCostIncrement,config.maxChunkCost,n,tokens,a.landBonus());
        if(req.quote!=price||price>d.coins){notice(p,"error","Проверьте баланс и новую цену","",0);return;}
        d.coins-=price;a.tokens-=tokens;dirty=true;
        r.pending.addAll(cells);r.buyer=state.account(p.getUuidAsString());r.reservedTokens=tokens;r.reservedPrice=price;
        save();announce("Открываем территорию · "+n+" чанков");
    }
    private void processBatch(ServerWorld w){
        Region r=region(w);
        if(r.pending.isEmpty())return;
        String k=r.pending.getFirst();int[] pos=coords(k);
        try{
            if(!r.adjacent(pos[0],pos[1]))throw new IllegalStateException("Disconnected reservation");
            List<String> group=Sites.group(w,r,pos[0],pos[1]);
            if(!r.pending.containsAll(group))throw new IllegalStateException("Incomplete structure");
            scanGroup(w,r,group);
            for(String part:group){
                int paidCells=r.pending.size()-r.reservedTokens;
                if(paidCells>0)r.reservedPrice-=r.reservedPrice/paidCells;
                else r.reservedTokens--;
                r.pending.remove(part);dirty=true;
            }
            if(r.pending.isEmpty()){r.buyer="";save();announce("Территория открыта");}
        }catch(RuntimeException ex){
            ChunkProgression.LOG.error("Batch interrupted",ex);
            Player d=state.players.get(r.buyer);
            if(d!=null){d.profile.tokens+=r.reservedTokens;d.credit(r.reservedPrice);}
            r.pending.clear();r.buyer="";r.reservedTokens=0;r.reservedPrice=0;
            dirty=true;save();announce("Открытие остановлено, остаток возвращён");
        }
    }
    private void effect(ServerPlayerEntity p,net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.effect.StatusEffect> e,int duration,int power){
        p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(e,duration,power,true,false,true));
    }
    private void anomaly(ServerPlayerEntity p,int i){
        var d=data(p);var a=d.profile;
        if(a.phenomena.add(i)&&a.phenomena.size()==15){a.tokens+=3;d.credit(500);}
        notice(p,"anomaly",Campaign.ANOM[i],"",i);
        boolean echo=id(p.getServerWorld()).equals(Sites.RIFT);
        if(a.has(53)&&i==3)effect(p,NIGHT_VISION,600,0);
        if(a.has(54)||echo)give(p,Relics.items.get(0),(a.has(54)?1:0)+(echo?(state.story.ending==2?4:1):0));
        if(a.has(57))d.credit(60);
        if(a.has(58))d.awardXp(100,config);
        if(echo&&++a.contractProgress>=3+a.contracts%5){
            a.contractProgress=0;a.contracts++;a.tokens+=state.story.ending==1?3:1;
            d.credit(180);d.awardXp(300,config);give(p,Relics.items.get(14),2);
            notice(p,"main","Замеры завершены · +180 монет, +300 XP","",0);
        }
        dirty=true;
        if(a.has(59)||state.story.ending==0||p.isCreative())return;
        switch(i){
            case 0->effect(p,BLINDNESS,a.has(50)?16:50,0);
            case 1->effect(p,WEAKNESS,a.has(51)?40:140,0);
            case 2->{if(!a.has(52)&&p.getHealth()>4)p.damage(p.getDamageSources().magic(),2);}
            case 3->{if(!a.has(53))effect(p,DARKNESS,90,0);}
            case 4->{if(!a.has(55))effect(p,SLOWNESS,100,1);}
            case 5->{if(!a.has(56))effect(p,LEVITATION,22,0);}
            case 6->effect(p,HUNGER,70,0);
            case 7->p.sendMessage(Text.literal("§5[Станция] "+p.getName().getString()+", ты уже здесь."),false);
            case 8->effect(p,NAUSEA,85,0);
            case 9->effect(p,GLOWING,150,0);
            case 10->effect(p,NIGHT_VISION,280,0);
            case 11->effect(p,HASTE,180,2);
            case 12->effect(p,SPEED,120,1);
            case 13->effect(p,INVISIBILITY,140,0);
            case 14->effect(p,JUMP_BOOST,100,2);
        }
    }
    private void recordNote(ServerPlayerEntity p,Player d,int index){
        if(index>=0&&index<50&&d.archive.add(index)){
            dirty=true;notice(p,"quest","В архив добавлена запись №"+(index+1),"chunkprogression:file_"+index,0);
        }
    }
    private void scanPersonalItems(ServerPlayerEntity p,Player d){
        for(int i=0;i<p.getInventory().size();i++){
            ItemStack stack=p.getInventory().getStack(i);if(stack.isEmpty())continue;
            int index=Relics.items.indexOf(stack.getItem());
            if(index>=100)recordNote(p,d,index-100);
            int relic=Relics.collection.indexOf(stack.getItem());
            if(relic>=0){
                if(d.profile.expeditionRelics.add(relic)){
                    dirty=true;notice(p,"main","Артефакт экспедиции добавлен в коллекцию",Relics.id("expedition_relic_"+relic).toString(),2);
                }
            }
        }
    }
    private void second(ServerPlayerEntity p,Player d){
        if(region(p.getServerWorld()).isOpen(p.getBlockX()>>4,p.getBlockZ()>>4))switch(Territory.trait(p.getServerWorld().getSeed(),p.getBlockX()>>4,p.getBlockZ()>>4)){case 1->{effect(p,JUMP_BOOST,42,1);effect(p,SLOW_FALLING,42,0);}case 2->effect(p,HASTE,42,d.profile.has(3)?1:0);case 3->effect(p,SPEED,42,0);case 4->effect(p,WATER_BREATHING,42,0);}
        switch(Frontiers.index(id(p.getServerWorld()))){
            case 0 -> effect(p,NIGHT_VISION,260,0);
            case 1 -> {effect(p,JUMP_BOOST,55,1);effect(p,SLOW_FALLING,55,0);}
            case 2 -> {if(p.getServerWorld().isNight())effect(p,HASTE,50,1);}
            case 3 -> {if(p.isSneaking())effect(p,REGENERATION,65,0);}
        }
        scanPersonalItems(p,d);
        if(p.getServerWorld()==server.getOverworld())switch(WorldEvents.event(server.getOverworld().getTimeOfDay(),server.getOverworld().getSeed())){
            case 1 -> effect(p,HASTE,45,1);
            case 2 -> {effect(p,SLOW_FALLING,45,0);effect(p,JUMP_BOOST,45,1);}
            case 3 -> {if(p.getY()<32)effect(p,NIGHT_VISION,260,0);}
            case 4 -> {if(p.isTouchingWater()){effect(p,WATER_BREATHING,45,0);effect(p,DOLPHINS_GRACE,45,0);}}
        }
        expeditionTick(p,d);
        Campaign c=state.story;var a=d.profile;syncStory(d);
        var w=p.getServerWorld();Region r=region(w);String k=key(p.getBlockX()>>4,p.getBlockZ()>>4);
        Integer site=r.sites.get(k);
        boolean echo=id(w).equals(Sites.RIFT);
        if(site!=null&&Math.abs(p.getBlockY()-r.heights.get(k))<12&&r.visited.add(k)){
            r.visited.addAll(Sites.group(w,r,p.getBlockX()>>4,p.getBlockZ()>>4));
            boolean newType=c.discovered.add(site);dirty=true;
            
            
            d.credit(25);
            
            
            
            notice(p,"main","Обнаружено: "+Campaign.SITE[site],"",1);
            if(c.allStorySites())for(Player owner:activeAccounts())if(!owner.profile.sitesPaid){owner.profile.sitesPaid=true;owner.profile.tokens+=5;}
            if(site==4||site==18||site==19)anomaly(p,site%15);
        }
        if(d.level>=Unlocks.STORY&&c.step<50){
            var t=Campaign.task(c.step);
            if(t.kind().equals("site")&&c.discovered.contains(Integer.parseInt(t.target())))advance();
        }
        boolean unstable=echo&&Sites.unstable(p.getBlockX()>>4,p.getBlockZ()>>4);
        if(c.step>0&&(echo||site!=null||tick%18000==0)&&tick%(echo?(c.ending==2?1200:2400)/(unstable?2:1):6000)==0){
            anomaly(p,random.nextInt(15));
            if(unstable)give(p,Relics.items.get(14),1);
        }
        if(a.has(20)&&p.isSubmergedInWater())effect(p,WATER_BREATHING,65,0);
        if(a.has(21)&&p.getY()<45)effect(p,NIGHT_VISION,270,0);
        if(a.has(22)&&p.isSprinting())effect(p,SPEED,45,0);
        if(a.has(23)&&id(w).equals("minecraft:the_nether"))effect(p,FIRE_RESISTANCE,65,0);
        if(a.has(24)&&p.isSprinting())effect(p,JUMP_BOOST,50,0);
        if(a.has(25)&&p.fallDistance>3)effect(p,SLOW_FALLING,55,0);
        if(a.has(26)&&p.getHealth()<=6&&!p.hasStatusEffect(REGENERATION))effect(p,REGENERATION,100,0);
        if(a.has(27)&&p.getHungerManager().getFoodLevel()<8)effect(p,SATURATION,2,0);
        if(a.has(28)&&p.getHealth()<=10)effect(p,RESISTANCE,60,0);
        if(a.has(29)&&echo)effect(p,STRENGTH,60,0);
        if(a.has(24)&&p.isSprinting()&&p.isTouchingWater())effect(p,DOLPHINS_GRACE,80,0);
        if(a.has(30)&&p.getY()<45)effect(p,HASTE,60,a.has(37)?1:0);
        int fish=stat(p,Stats.FISH_CAUGHT);Integer old=catches.put(p.getUuid(),fish);
        if(old!=null&&a.has(38)&&fish>old)give(p,Items.COD,Math.min(64,fish-old));
        for(int i=0;i<20;i++)if(!a.artifacts.contains(i)&&inventory(p,Relics.items.get(15+i))>0){
            a.artifacts.add(i);dirty=true;if(a.artifacts.size()==20){a.tokens+=5;d.credit(1000);}
        }
    }
    private void mining(ServerPlayerEntity p,BlockState st){
        var a=data(p).profile;Campaign c=state.story;
        if(data(p).level>=Unlocks.STORY&&c.step<50&&Campaign.task(c.step).kind().equals("mine")&&(st.isOf(Blocks.STONE)||st.isOf(Blocks.DEEPSLATE)||st.isOf(Blocks.DIRT)||st.isOf(Blocks.GRASS_BLOCK)||st.isOf(Blocks.GRANITE)||st.isOf(Blocks.ANDESITE)||st.isOf(Blocks.DIORITE))&&++c.progress>=Campaign.task(c.step).count())advance();
        if(a.has(32)&&st.isOf(Blocks.GRASS_BLOCK)&&random.nextInt(8)==0)give(p,Items.WHEAT_SEEDS,1);
        if(a.has(31)&&st.isOf(Blocks.STONE)&&random.nextInt(5)==0)give(p,Items.COAL,1);
        if(a.has(33)&&st.isIn(BlockTags.LOGS)&&random.nextInt(100)<35)give(p,st.getBlock().asItem(),1);
        if(a.has(34)&&st.isOf(Blocks.GRAVEL)&&random.nextInt(2)==0)give(p,Items.FLINT,1);
        if(a.has(35)&&st.isIn(BlockTags.IRON_ORES)&&random.nextInt(100)<25)give(p,Items.RAW_IRON,1);
        if(a.has(36)&&st.isOf(Blocks.DEEPSLATE)&&random.nextInt(100)<15)give(p,Items.QUARTZ,1);
        if(a.has(39)&&st.isIn(BlockTags.DIAMOND_ORES)&&random.nextInt(100)<25)give(p,Items.DIAMOND,1);
        if(id(p.getServerWorld()).equals(Sites.RIFT)&&random.nextInt(25)==0)give(p,Relics.items.get(14),1);
    }
    private void lab(ServerPlayerEntity p,int n){
        if(n<0||n>=4||p.isSpectator()||p.getServerWorld()!=server.getOverworld())return;
        var r=region(p.getServerWorld());Player d=data(p);var a=d.profile;
        if(!r.technology.contains(4)||a.samples.contains(n))return;
        boolean nearby=r.workshops.keySet().stream().map(BlockPos::fromLong).anyMatch(at->
            at.getSquaredDistance(p.getBlockPos())<=64&&p.getServerWorld().getBlockState(at.up()).isOf(Blocks.LECTERN));
        if(!nearby){notice(p,"error","Нужен анализатор в радиусе 8 блоков","",0);return;}
        long time=server.getOverworld().getTime();
        if(a.currentSample>=0){
            if(a.currentSample!=n||time<a.sampleReady)return;
            a.currentSample=-1;a.samples.add(n);d.credit(120);d.awardXp(100,config);
            if(a.samples.size()==4){a.tokens+=3;notice(p,"main","Коллекция образцов · +3 жетона","",2);}
            notice(p,"main","Открыто измерение: "+Frontiers.NAMES[n],"",1);
        }else{
            Item sample=Industry.item(Frontiers.SAMPLE[n]);
            if(inventory(p,sample)<2||inventory(p,Industry.parts.get(43))<1){notice(p,"error","Нужна сводка данных и два образца","",0);return;}
            consume(p,sample,2);consume(p,Industry.parts.get(43),1);a.currentSample=n;a.sampleReady=time+(a.has(6)?600:1200);
            notice(p,"quest","Образец принят","",0);
        }
        dirty=true;save();
    }
    private void frontier(ServerPlayerEntity p,int n){
        if(n<0||n>3||p.isSpectator())return;
        var a=data(p).profile;ServerWorld dest=server.getOverworld();
        boolean returning=Frontiers.index(id(p.getServerWorld()))>=0;
        if(!returning){
            if(p.getServerWorld()!=dest||!a.samples.contains(n))return;
            dest=server.getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD,Relics.id(Frontiers.IDS.get(n))));
            if(dest==null){notice(p,"error","Измерение недоступно. Нужен новый мир","",0);return;}
            if(!region(dest).initialized){
                dest.getChunk(0,0);initialize(dest,new BlockPos(8,Frontiers.floor(dest,8,8,n),8),false);
            }
        }
        Region r=region(dest);BlockPos point=new BlockPos(r.anchorX,r.anchorY,r.anchorZ);
        dest.getChunk(point.getX()>>4,point.getZ()>>4);
        for(int i=0;i<20;i++){
            BlockPos at=point.up(i);
            if(!dest.getBlockState(at).isAir()||!dest.getBlockState(at.up()).isAir()||!dest.getBlockState(at.down()).isSolidBlock(dest,at.down()))continue;
            p.stopRiding();p.fallDistance=0;p.setVelocity(0,0,0);p.teleport(dest,at.getX()+.5,at.getY(),at.getZ()+.5,p.getYaw(),0);
            if(!returning&&a.destinations.add(n)){a.tokens++;notice(p,"main","Новый мир · +1 жетон","",1);}
            dirty=true;save();return;
        }
        notice(p,"error","Место перехода занято","",0);
    }
    private void recall(ServerPlayerEntity p){
        var a=data(p).profile;long now=System.currentTimeMillis();
        if(!a.has(4)||now-a.lastRecall<300000)return;
        var w=p.getServerWorld();Region r=region(w);
        BlockPos at=safeAt(w,r.anchorX,r.anchorZ);
        if(at==null){notice(p,"error","Стартовая точка небезопасна","",0);return;}
        a.lastRecall=now;p.teleport(w,at.getX()+.5,at.getY(),at.getZ()+.5,p.getYaw(),p.getPitch());dirty=true;save();
    }
    private void travel(ServerPlayerEntity p){
        if(state.story.ending<0||data(p).level<Unlocks.STORY)return;
        ServerWorld dest=server.getOverworld();
        if(!id(p.getServerWorld()).equals(Sites.RIFT)){
            dest=server.getWorld(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.WORLD,Relics.id("echo")));
            if(dest==null){notice(p,"error","Измерение недоступно","",0);return;}
            if(!region(dest).initialized){
                BlockPos start=new BlockPos(8,Math.max(72,dest.getTopY(Heightmap.Type.WORLD_SURFACE,8,8)+1),8);
                for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)Sites.set(dest,start.add(x,-1,z),Relics.blocks.get(25));
                initialize(dest,start,false);
            }
        }
        Region r=region(dest);BlockPos anchor=new BlockPos(r.anchorX,r.anchorY,r.anchorZ);
        for(int h=0;h<dest.getHeight()&&anchor.getY()<dest.getTopY()-2;h++,anchor=anchor.up()){
            if(dest.getBlockState(anchor).isAir()&&dest.getBlockState(anchor.up()).isAir()&&dest.getBlockState(anchor.down()).isSolidBlock(dest,anchor.down())){
                p.teleport(dest,anchor.getX()+.5,anchor.getY(),anchor.getZ()+.5,p.getYaw(),0);dirty=true;save();return;
            }
        }
        notice(p,"error","Площадка перехода занята","",0);
    }
    private void consume(ServerPlayerEntity p,Item item,int count){
        for(int i=0;i<p.getInventory().size()&&count>0;i++){
            ItemStack stack=p.getInventory().getStack(i);
            if(stack.isOf(item)){int n=Math.min(count,stack.getCount());stack.decrement(n);count-=n;}
        }
    }
    public boolean interactExpedition(ServerPlayerEntity p,ServerWorld w,BlockPos pos){
        Region r=region(w);ComplexPlan plan=ModularSites.known(r,pos.getX()>>4,pos.getZ()>>4);
        if(plan==null||!r.open.keySet().containsAll(plan.cells())||p.isSpectator())return false;
        if(pos.equals(ModularSites.clue(plan))&&w.getBlockState(pos).isOf(Relics.blocks.get(23))){
            p.sendMessage(Text.literal("§dСигнальная панель: §f"+plan.clue()+" §7(лазурит, золото, аметист). Нажмите блоки в нужной последовательности."),false);
            return true;
        }
        for(int i=0;i<3;i++)if(pos.equals(ModularSites.button(plan,i))&&w.getBlockState(pos).isOf(new Block[]{Blocks.LAPIS_BLOCK,Blocks.GOLD_BLOCK,Blocks.AMETHYST_BLOCK}[i])){
            if(plan.secretOpened){p.sendMessage(Text.literal("Тайник уже открыт."),true);return true;}
            boolean opened=plan.press(i);dirty=true;
            if(opened){
                BlockPos door=ModularSites.door(plan);
                for(int y=0;y<=1;y++)if(w.getBlockState(door.up(y)).isOf(Relics.blocks.get(21)))Sites.set(w,door.up(y),Blocks.AIR);
                BlockPos chest=ModularSites.treasure(plan);
                if(w.getBlockState(chest).isAir())Sites.set(w,chest,Blocks.CHEST);
                int relic=Math.floorMod((int)(plan.seed^(plan.seed>>>32))+plan.type,Relics.collection.size());
                Item artifact=Relics.collection.get(relic);
                if(w.getBlockEntity(chest) instanceof net.minecraft.block.entity.ChestBlockEntity box){
                    box.setStack(13,new ItemStack(artifact));box.setStack(7,new ItemStack(Relics.items.get(100+Math.floorMod(plan.type*3+relic,50))));box.markDirty();
                }else give(p,artifact,1);
                Player d=data(p);d.credit(75);d.awardXp(120,config);
                notice(p,"main","Секретный тайник открыт","",2);save();
            }else p.sendMessage(Text.literal("Сигнал: "+plan.secretProgress+" / 3"),true);
            return true;
        }
        if(pos.equals(ModularSites.terminal(plan))&&(w.getBlockState(pos).isOf(Relics.blocks.get(25))||w.getBlockState(pos).isOf(Relics.blocks.get(5)))){
            if(plan.restored){p.sendMessage(Text.literal("Этот комплекс уже восстановлен."),true);return true;}
            int iron=4+plan.width*2,copper=8+plan.depth*4;
            if(inventory(p,Items.IRON_INGOT)<iron||inventory(p,Items.COPPER_INGOT)<copper){
                p.sendMessage(Text.literal("§dВосстановление: §fвнесите "+ModularSites.repairs(plan)),false);return true;
            }
            consume(p,Items.IRON_INGOT,iron);consume(p,Items.COPPER_INGOT,copper);
            plan.restored=true;ModularSites.restore(w,plan);
            Player d=data(p);d.profile.restored++;d.credit(100+plan.cells().size()*40);d.awardXp(100+plan.cells().size()*30,config);d.profile.tokens++;
            dirty=true;save();notice(p,"main","Комплекс восстановлен · +1 жетон","",2);send(p);return true;
        }
        return false;
    }
    public void scanAnomalies(ServerPlayerEntity p){
        if(p.getItemCooldownManager().isCoolingDown(Relics.scanner))return;
        Region r=region(p.getServerWorld());int x=p.getBlockX()>>4,z=p.getBlockZ()>>4;
        int radius=data(p).profile.has(9)?24:12;ComplexPlan found=null;long nearest=Long.MAX_VALUE;
        for(ComplexPlan plan:r.complexes.values()){
            if(plan.restored&&plan.secretOpened)continue;
            long dx=plan.x-x,dz=plan.z-z,distance=dx*dx+dz*dz;
            if(distance<=radius*radius&&distance<nearest){nearest=distance;found=plan;}
        }
        if(found!=null){
            String depth=found.underground?" · глубина около Y="+(Math.round(found.y/8f)*8):" · поверхность";
            p.sendMessage(Text.literal("§dСканер: §fсигнал в чанке "+found.x+", "+found.z+depth+" · "+found.signalName()),false);
        }else{
            Set<String> names=Sites.visible(r,radius).keySet();
            String best=null;for(String k:names){if(r.visited.contains(k))continue;int[] a=coords(k);long dx=a[0]-x,dz=a[1]-z,dist=dx*dx+dz*dz;if(dist<=radius*radius&&dist<nearest){nearest=dist;best=k;}}
            p.sendMessage(Text.literal(best==null?"§7Сигналов поблизости нет.":"§dСканер: §fсигнал в чанке "+best),false);
        }
        p.getItemCooldownManager().set(Relics.scanner,radius==24?100:200);
    }
    private void expeditionTick(ServerPlayerEntity p,Player d){
        Region r=region(p.getServerWorld());ComplexPlan plan=ModularSites.known(r,p.getBlockX()>>4,p.getBlockZ()>>4);
        if(plan!=null&&Math.abs(p.getBlockY()-plan.y)<=7&&tick-expeditionEffects.getOrDefault(p.getUuid(),-1000L)>=400){
            expeditionEffects.put(p.getUuid(),tick);
            if(!plan.restored)switch(plan.signal){
                case 0 -> {effect(p,SLOW_FALLING,180,0);effect(p,JUMP_BOOST,160,0);}
                case 1 -> effect(p,DARKNESS,50,0);
                case 2 -> effect(p,SLOWNESS,90,0);
                case 3 -> {effect(p,GLOWING,120,0);effect(p,HASTE,120,0);}
                case 4 -> effect(p,WEAKNESS,100,0);
                default -> effect(p,REGENERATION,100,0);
            }
        }
        // Artifacts work only while carried, collected duplicates do not stack.
        for(int i=0;i<Relics.collection.size();i++)if(inventory(p,Relics.collection.get(i))>0)switch(i){
            case 0 -> {if(p.isSprinting())effect(p,SPEED,45,0);}
            case 1 -> {if(p.getY()<40)effect(p,HASTE,45,0);}
            case 2 -> {if(p.getY()<40)effect(p,NIGHT_VISION,260,0);}
            case 3 -> {if(p.isSubmergedInWater())effect(p,WATER_BREATHING,65,0);}
            case 4 -> {if(p.fallDistance>2)effect(p,SLOW_FALLING,55,0);}
            case 5 -> {if(p.isOnFire())effect(p,FIRE_RESISTANCE,65,0);}
            case 6 -> effect(p,LUCK,65,0);
            case 7 -> {if(p.getHealth()<=6&&tick%200==0)effect(p,REGENERATION,100,0);}
        }
    }
    public void activate(ServerPlayerEntity p,int i,ItemStack stack){
        if(p.getItemCooldownManager().isCoolingDown(stack.getItem()))return;
        if(i>=100){recordNote(p,data(p),i-100);p.sendMessage(Text.literal("§d№"+(i-99)+" §f"+Campaign.NOTES[i-100]),false);return;}
        if(i>=35&&i<45){
            int n=i-35;
            if(!data(p).profile.tech.contains(n)){notice(p,"error","Сначала изучите устройство в архиве","",0);return;}
            if(n==0){var r=region(p.getServerWorld());notice(p,"quest","Сигналов поблизости: "+Sites.visible(r,8).size(),"",0);}
            else if(n==9){travel(p);return;}
            else effect(p,Relics.effects.get(n),500,0);
        }else{
            int e=i<35?i-15:i-45;
            if(e==11||e==17||e==18){
                for(var mob:p.getServerWorld().getEntitiesByClass(net.minecraft.entity.mob.HostileEntity.class,p.getBoundingBox().expand(12),m->true))
                    mob.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(Relics.effects.get(e),100,0));
            }else effect(p,Relics.effects.get(e),i<35?400:600,i<35?0:1);
            if(i>=45&&!p.isCreative())stack.decrement(1);
        }
        p.getItemCooldownManager().set(Relics.items.get(i),i<45?1200:40);
    }
    private void research(ServerPlayerEntity p,int n,boolean craft){
        var a=data(p).profile;
        if(n<0||n>=10||state.story.step<(n+1)*5||craft!=a.tech.contains(n))return;
        Item material=craft?Items.IRON_INGOT:Relics.items.get(0);
        int needed=craft?4:1;
        if(inventory(p,material)<needed){notice(p,"error","Недостаточно материалов","",0);return;}
        for(int i=0;i<p.getInventory().size()&&needed>0;i++){
            ItemStack s=p.getInventory().getStack(i);if(!s.isOf(material))continue;
            int take=Math.min(needed,s.getCount());s.decrement(take);needed-=take;
        }
        if(craft)give(p,Relics.items.get(35+n),1);
        else{a.tech.add(n);notice(p,"shop","Изучен рецепт", "chunkprogression:device_"+n,0);}
        dirty=true;save();
    }
}
