package dev.chunkprogression;

import java.util.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.block.Block;
import static dev.chunkprogression.Data.*;

/** Incrementally locates natural quest resources, using the existing per-chunk counts. */
final class ResourceHints {
    static boolean rare(String id,long count){
        String path=id.substring(id.indexOf(':')+1);
        if(Set.of("stone","deepslate","dirt","grass_block","sand","red_sand","gravel","andesite","diorite","granite","tuff","netherrack","end_stone","cobbled_deepslate","cobblestone","coarse_dirt","sandstone","red_sandstone","basalt","blackstone").contains(path))return false;
        if(path.endsWith("_log")||path.endsWith("_leaves")||path.endsWith("_planks"))return false;
        return path.contains("_ore")||path.equals("ancient_debris")||path.contains("azalea")||path.contains("amethyst")||count<=96;
    }
    private static double lower(int x,int z,BlockPos at){
        int dx=Math.max(0,Math.max(x*16-at.getX(),at.getX()-(x*16+15)));
        int dz=Math.max(0,Math.max(z*16-at.getZ(),at.getZ()-(z*16+15)));
        return (double)dx*dx+(double)dz*dz;
    }
    private static class Search {
        final BlockPos origin;
        final List<String> cells;
        int cursor; double best=Double.POSITIVE_INFINITY;
        BlockPos found; boolean done;
        long created;
        Search(BlockPos origin,List<String> cells,long tick){this.origin=origin;this.cells=cells;created=tick;}
    }
    private final Map<UUID,Map<Quest,Search>> searches=new HashMap<>();
    private final Map<UUID,Integer> turns=new HashMap<>();
    void remove(UUID id){searches.remove(id);turns.remove(id);}
    private static BlockPos parse(String s){
        try{String[] a=s.split(" ");return new BlockPos(Integer.parseInt(a[0]),Integer.parseInt(a[1]),Integer.parseInt(a[2]));}catch(RuntimeException e){return null;}
    }
    private static boolean valid(ServerWorld w,Region r,Quest q,BlockPos pos){
        if(pos==null)return false;
        NaturalChunk n=r.open.get(key(pos.getX()>>4,pos.getZ()>>4));
        if(n==null||!n.natural(pos.getX(),pos.getY(),pos.getZ()))return false;
        // Natural bit is cleared by the existing exact on-change hook before a block is replaced.
        return true;
    }
    void update(ServerPlayerEntity p,Player d,Region r,long tick){
        List<Quest> tasks=new ArrayList<>(d.daily);if(d.challenge!=null)tasks.add(d.challenge);
        ServerWorld w=p.getServerWorld();String dim=Progression.id(w);
        Map<Quest,Search> queue=searches.computeIfAbsent(p.getUuid(),k->new IdentityHashMap<>());
        queue.keySet().retainAll(tasks);
        List<Quest> eligible=new ArrayList<>();
        for(Quest q:tasks){
            if(!d.profile.has(36)||q.complete||!"mine".equals(q.kind)||!dim.equals(q.dimension)||!rare(q.target,r.remaining(q.target))){
                q.hint="";queue.remove(q);continue;
            }
            BlockPos previous=parse(q.hint);
            if(previous!=null&&!valid(w,r,q,previous)){q.hint="";queue.remove(q);}
            Search active=queue.get(q);
            if(active!=null&&active.done&&(tick-active.created>=200||active.origin.getSquaredDistance(p.getBlockPos())>100))queue.remove(q);
            if(active==null||!active.done||!queue.containsKey(q))eligible.add(q);
        }
        if(eligible.isEmpty())return;
        int turn=turns.merge(p.getUuid(),1,Integer::sum);
        Quest q=eligible.get(Math.floorMod(turn,eligible.size()));
        Search search=queue.get(q);
        if(search==null){
            BlockPos origin=p.getBlockPos().toImmutable();
            List<String> cells=r.open.entrySet().stream().filter(e->e.getValue().counts.getOrDefault(q.target,0L)>0).map(Map.Entry::getKey).sorted(Comparator.comparingDouble(k->{int[] xy=coords(k);return lower(xy[0],xy[1],origin);})).toList();
            search=new Search(origin,cells,tick);queue.put(q,search);
        }
        if(search.done)return;
        if(search.cursor>=search.cells.size()){search.done=true;return;}
        String cell=search.cells.get(search.cursor++);int[] xy=coords(cell);
        if(lower(xy[0],xy[1],search.origin)>search.best){search.done=true;return;}
        NaturalChunk n=r.open.get(cell);
        Identifier target=Identifier.tryParse(q.target);
        if(n==null||target==null||!Registries.BLOCK.containsId(target))return;
        Block block=Registries.BLOCK.get(target);
        // At most one previously opened chunk per player per second, never a closed one.
        WorldChunk chunk=w.getChunk(xy[0],xy[1]);BlockPos.Mutable pos=new BlockPos.Mutable();
        for(int i=n.bits().nextSetBit(0);i>=0;i=n.bits().nextSetBit(i+1)){
            int x=xy[0]*16+(i&15),z=xy[1]*16+((i>>4)&15),y=n.minY+(i>>8);
            pos.set(x,y,z);double dist=pos.getSquaredDistance(search.origin);
            if(dist<search.best&&chunk.getBlockState(pos).isOf(block)){search.best=dist;search.found=pos.toImmutable();}
        }
        if(search.found!=null&&valid(w,r,q,search.found)){
            BlockPos found=search.found;q.hint=found.getX()+" "+found.getY()+" "+found.getZ();
        }
        if(search.cursor>=search.cells.size())search.done=true;
    }
}
