package dev.chunkprogression;

import java.util.*;
import net.minecraft.block.*;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import static dev.chunkprogression.Data.*;

/** Sparse deterministic ruins; an entire footprint is selected before any wing is opened. */
final class Ruins {
    record Plan(int type,List<String> cells){}
    static int[] candidate(long seed,int gx,int gz){
        Random rng=new Random(seed^(gx*783491313L+gz*1423177851L)^0x723aa817L);
        // No more than one site per 18x18 region. The footprint stays within its region.
        if(rng.nextInt(3)==0)return null;
        return new int[]{gx*18+2+rng.nextInt(13),gz*18+2+rng.nextInt(13),28+rng.nextInt(20)};
    }
    static boolean large(int type){return type>=28&&(type-28)%3==2;}
    static List<String> cells(int x,int z,int type){
        return large(type)?List.of(key(x,z),key(x+1,z),key(x,z+1),key(x+1,z+1)):List.of(key(x,z));
    }
    static boolean land(ServerWorld w,List<String> cells){
        var cm=w.getChunkManager();var gen=cm.getChunkGenerator();var noise=cm.getNoiseConfig();
        int dry=0,total=0;
        for(String k:cells){
            int[] c=coords(k);
            for(int dx:new int[]{3,12})for(int dz:new int[]{3,12}){
                int x=c[0]*16+dx,z=c[1]*16+dz;
                String biome=gen.getBiomeSource().getBiome(x>>2,gen.getSeaLevel()>>2,z>>2,noise.getMultiNoiseSampler()).getKey().map(b->b.getValue().getPath()).orElse("");
                if(!biome.contains("ocean")&&gen.getHeight(x,z,Heightmap.Type.OCEAN_FLOOR_WG,w,noise)>=gen.getSeaLevel())dry++;
                total++;
            }
        }
        return dry*2>=total;
    }
    static Plan plan(ServerWorld w,Region r,int x,int z){
        if(!Progression.id(w).equals("minecraft:overworld"))return null;
        int[] c=candidate(w.getSeed(),Math.floorDiv(x,18),Math.floorDiv(z,18));
        if(c==null)return null;
        List<String> cells=cells(c[0],c[1],c[2]);if(!cells.contains(key(x,z)))return null;
        if(Math.max(Math.abs(c[0]-(r.anchorX>>4)),Math.abs(c[1]-(r.anchorZ>>4)))<24)return null;
        String origin=cells.getFirst();
        Integer cached=r.ruinPlans.get(origin);
        if(cached==null){
            boolean free=cells.stream().noneMatch(k->{
                int[] c2=coords(k);int[] first=coords(Sites.footprint(r,c2[0],c2[1]).getFirst());
                return r.open.containsKey(k)||r.sites.containsKey(k)||Sites.planned(r,first[0],first[1])>=0||Sites.optional(r,c2[0],c2[1])>=0;
            });
            cached=free&&land(w,cells)?c[2]:-1;
            r.ruinPlans.put(origin,cached);
        }
        return cached<0?null:new Plan(cached,cells);
    }
    private static final class Palette {
    private static final Block[] WALL={
        Blocks.MOSSY_STONE_BRICKS,Blocks.DARK_OAK_PLANKS,Blocks.BRICKS,Blocks.CALCITE,
        Blocks.TUFF_BRICKS,Blocks.MUD_BRICKS,Blocks.SPRUCE_PLANKS,Blocks.POLISHED_BLACKSTONE_BRICKS,
        Blocks.CRACKED_STONE_BRICKS,Blocks.COBBLED_DEEPSLATE,Blocks.WHITE_TERRACOTTA,Blocks.MOSSY_COBBLESTONE,
        Blocks.RED_SANDSTONE,Blocks.SMOOTH_QUARTZ,Blocks.STRIPPED_SPRUCE_LOG,Blocks.PACKED_MUD,
        Blocks.DEEPSLATE_BRICKS,Blocks.YELLOW_TERRACOTTA,Blocks.CUT_COPPER,Blocks.WAXED_WEATHERED_COPPER};
    private static final Block[] TRIM={
        Blocks.CHISELED_STONE_BRICKS,Blocks.OAK_LOG,Blocks.POLISHED_ANDESITE,Blocks.MOSS_BLOCK,
        Blocks.AMETHYST_BLOCK,Blocks.CUT_SANDSTONE,Blocks.DARK_OAK_LOG,Blocks.GILDED_BLACKSTONE,
        Blocks.STONE_BRICKS,Blocks.IRON_BARS,Blocks.SPRUCE_LOG,Blocks.STONE_BRICKS,
        Blocks.CHISELED_RED_SANDSTONE,Blocks.QUARTZ_PILLAR,Blocks.SPRUCE_PLANKS,Blocks.HAY_BLOCK,
        Blocks.POLISHED_DEEPSLATE,Blocks.BRICKS,Blocks.IRON_BLOCK,Blocks.GLASS};
    }
    private static void set(ServerWorld w,BlockPos o,int x,int y,int z,Block block){
        if(x>=-8&&x<=7&&z>=-8&&z<=7&&o.getY()+y<w.getTopY())Sites.set(w,o.add(x,y,z),block);
    }
    private static void pillar(ServerWorld w,BlockPos o,int x,int z,int h,Block b){
        for(int y=0;y<h;y++)set(w,o,x,y,z,b);
    }
    static void build(ServerWorld w,BlockPos o,int type,int wing,int size){
        Random rng=new Random(11713L*type+wing*97L);
        Block wall=Palette.WALL[type],trim=Palette.TRIM[type];
        int shape=type%10;
        // Keep seams traversable across a square complex. Small ruins fit in one cell.
        for(int x=-8;x<8;x++)for(int z=-8;z<8;z++){
            boolean lane=size==4&&(Math.abs(x)<=1||Math.abs(z)<=1);
            if(!lane&&(Math.abs(x)>6||Math.abs(z)>6))continue;
            set(w,o,x,-1,z,lane?Blocks.GRAVEL:rng.nextInt(13)==0?Blocks.MOSSY_COBBLESTONE:wall);
            for(int h=0;h<7;h++)set(w,o,x,h,z,Blocks.AIR);
            if((x%5==0&&z%5==0)||lane&&Math.floorMod(x+z,4)==0)
                for(int h=-2;h>=-16&&w.getBlockState(o.add(x,h,z)).isReplaceable();h--)set(w,o,x,h,z,wall);
        }
        switch(shape){
            case 0 -> { // roofless chapel, statues or textile stalls
                for(int z=-5;z<=5;z++){
                    for(int x:new int[]{-5,5})if(Math.abs(z)%3!=1)pillar(w,o,x,z,2+rng.nextInt(4),wall);
                    if(z%3==0)for(int x=-5;x<=5;x++)if(rng.nextInt(5)>0)set(w,o,x,8-Math.abs(x),z,trim);
                }
                set(w,o,0,0,4,type==0?Blocks.LECTERN:Blocks.LOOM);
                for(int z=-3;z<=3;z+=3){set(w,o,-2,0,z,Blocks.OAK_STAIRS);set(w,o,2,0,z,Blocks.OAK_STAIRS);}
            }
            case 1 -> { // broken house / monastery, partial upper floor
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
                    if(Math.abs(x)==5||Math.abs(z)==5){
                        if(z==-5&&Math.abs(x)<2)continue;
                        pillar(w,o,x,z,1+rng.nextInt(4),Math.abs(x)==5&&Math.abs(z)==5?trim:wall);
                    }
                    if(x<0&&rng.nextInt(5)>0)set(w,o,x,5-Math.abs(x)/2,z,trim);
                }
                set(w,o,3,0,3,Blocks.BOOKSHELF);set(w,o,-3,0,3,Blocks.CRAFTING_TABLE);
            }
            case 2 -> { // smithy or palace: open hall and long columns
                for(int x:new int[]{-5,5})for(int z:new int[]{-5,0,5})pillar(w,o,x,z,6+rng.nextInt(3),trim);
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)if(z<0||Math.abs(x)==5)set(w,o,x,7-Math.abs(x)/3,z,wall);
                for(int z=-3;z<=3;z+=3)set(w,o,-3,0,z,type==2?Blocks.BLAST_FURNACE:Blocks.CHISELED_RED_SANDSTONE);
                set(w,o,3,0,3,type==2?Blocks.ANVIL:Blocks.DECORATED_POT);
            }
            case 3 -> { // statue garden or aqueduct
                for(int z=-5;z<=5;z+=5)for(int x:new int[]{-4,4}){
                    pillar(w,o,x,z,5,trim);set(w,o,x,5,z,wall);
                }
                for(int x=-4;x<=4;x++)for(int z:new int[]{-5,0,5})set(w,o,x,7-Math.abs(x)/2,z,wall);
                for(int z=-4;z<=4;z++)set(w,o,0,-1,z,type==3?Blocks.MOSS_CARPET:Blocks.WATER);
            }
            case 4 -> { // astronomy spire or harbour signal tower
                for(int h=0;h<13;h++){int radius=h<4?4:h<9?2:1;
                    for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++)if((Math.abs(x)==radius||Math.abs(z)==radius)&&rng.nextInt(8)>0)set(w,o,x,h,z,h%4==0?trim:wall);}
                for(int y=0;y<3;y++)set(w,o,0,y,-4,Blocks.AIR);
                set(w,o,0,13,0,Blocks.LANTERN);
            }
            case 5 -> { // dry cistern or ruined farm
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
                    if(Math.abs(x)==5||Math.abs(z)==5)pillar(w,o,x,z,1+rng.nextInt(2),wall);
                    else if(x%3==0)set(w,o,x,-1,z,type==5?Blocks.WATER:Blocks.FARMLAND);
                    else if(type==15&&rng.nextBoolean())set(w,o,x,0,z,Blocks.WHEAT);
                }
                for(int x=-4;x<=4;x++)set(w,o,x,4,-3,trim);
            }
            case 6 -> { // broken mill / mountain citadel
                for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++)if(Math.abs(x)==4||Math.abs(z)==4)pillar(w,o,x,z,4+rng.nextInt(4),wall);
                for(int j=-5;j<=5;j++){set(w,o,j,8,0,trim);if(j<3)set(w,o,0,8+j,0,type==6?Blocks.WHITE_WOOL:trim);}
                for(int h=0;h<3;h++)set(w,o,0,h,-4,Blocks.AIR);
            }
            case 7 -> { // crypt / theatre: terraced semicircular seating
                for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++){
                    int d=Math.max(Math.abs(x),Math.abs(z));
                    if(d>=3&&z>=-2)pillar(w,o,x,z,Math.min(4,d-2),d%2==0?trim:wall);
                }
                set(w,o,0,0,-3,type==7?Blocks.DECORATED_POT:Blocks.NOTE_BLOCK);
                for(int x:new int[]{-5,5})pillar(w,o,x,-5,5,wall);
            }
            case 8 -> { // ruined gate or factory with chimney
                for(int x:new int[]{-5,5})for(int z=-3;z<=3;z++)pillar(w,o,x,z,5+rng.nextInt(4),wall);
                for(int x=-5;x<=5;x++)for(int z=-1;z<=1;z++)set(w,o,x,9-Math.abs(x)/2,z,trim);
                if(type==18){pillar(w,o,4,4,13,Blocks.BRICKS);set(w,o,-3,0,3,Blocks.BLAST_FURNACE);}
            }
            case 9 -> { // rail depot / greenhouse
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
                    if((Math.abs(x)==5&&z%2==0)||Math.abs(z)==5&&x%3==0)pillar(w,o,x,z,4,wall);
                    if(rng.nextInt(4)>0)set(w,o,x,7-Math.abs(x),z,z%3==0?wall:trim);
                    if(type==9&&Math.abs(x)==2)set(w,o,x,0,z,Blocks.RAIL);
                    if(type==19&&Math.abs(x)==3&&z%2==0)set(w,o,x,0,z,Blocks.FLOWERING_AZALEA);
                }
            }
        }
        if(size==4)for(int i=-8;i<8;i++)for(int h=0;h<3;h++){
            set(w,o,i,h,0,Blocks.AIR);set(w,o,0,h,i,Blocks.AIR);
        }
        BlockPos pos=o.add(-5,0,-5);Sites.set(w,pos,Blocks.CHEST);
        if(w.getBlockEntity(pos) instanceof ChestBlockEntity box){
            box.setStack(3,new ItemStack(Items.BREAD,3+rng.nextInt(4)));
            box.setStack(10,new ItemStack(Items.IRON_NUGGET,5+rng.nextInt(10)));
            box.setStack(16,new ItemStack(Items.COAL,4+rng.nextInt(7)));
            if(wing==0)box.setStack(22,new ItemStack(Relics.items.get(type%15),1));
            box.markDirty();
        }
    }
}
