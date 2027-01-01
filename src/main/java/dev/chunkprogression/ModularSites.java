package dev.chunkprogression;

import java.util.*;
import net.minecraft.block.*;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.Heightmap;
import static dev.chunkprogression.Data.*;

/** Builds original modular expeditions in already reserved cells, never outside a footprint. */
final class ModularSites {
    static ComplexPlan known(Region r,int x,int z){
        String origin=r.complexCells.get(key(x,z));return origin==null?null:r.complexes.get(origin);
    }
    static boolean legacyCandidate(ServerWorld w,Region r,int x,int z){
        int[] a=Ruins.candidate(w.getSeed(),Math.floorDiv(x,18),Math.floorDiv(z,18));
        return a!=null&&r.ruinPlans.containsKey(key(a[0],a[1]));
    }
    static ComplexPlan at(ServerWorld w,Region r,int x,int z){
        if(!Progression.id(w).equals("minecraft:overworld"))return null;
        ComplexPlan cached=known(r,x,z);if(cached!=null)return cached;
        int[] a=Ruins.candidate(w.getSeed(),Math.floorDiv(x,18),Math.floorDiv(z,18));
        if(a==null)return null;String origin=key(a[0],a[1]);
        if(r.ruinPlans.containsKey(origin)||r.rejectedComplexes.contains(origin)||r.complexes.containsKey(origin))return null;
        long seed=w.getSeed()^((long)a[0]*918247781L+(long)a[1]*193757283L)^0x5bf41dcL;
        Random rng=new Random(seed);int type=rng.nextInt(3)==0?48+rng.nextInt(8):a[2];
        ComplexPlan plan=ComplexPlan.create(a[0],a[1],seed,type);
        if(plan.index(x,z)<0)return null;
        if(Math.max(Math.abs(a[0]-(r.anchorX>>4)),Math.abs(a[1]-(r.anchorZ>>4)))<9)return null;
        List<String> cells=plan.cells();
        boolean free=cells.stream().noneMatch(k->{
            int[] pos=coords(k);int[] first=coords(Sites.footprint(r,pos[0],pos[1]).getFirst());
            return r.open.containsKey(k)||r.sites.containsKey(k)||r.funds.containsKey(k)||r.pending.contains(k)&&!r.complexCells.containsKey(k)
                ||r.complexCells.containsKey(k)||Sites.planned(r,first[0],first[1])>=0||Sites.optional(r,pos[0],pos[1])>=0;
        });
        if(!free||!Ruins.land(w,cells)||(plan.underground&&!Ruins.land(w,List.of(origin)))){r.rejectedComplexes.add(origin);return null;}
        var cm=w.getChunkManager();var gen=cm.getChunkGenerator();int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
        for(String k:cells){
            int[] pos=coords(k);
            for(int ox:new int[]{3,12})for(int oz:new int[]{3,12}){
                int h=gen.getHeight(pos[0]*16+ox,pos[1]*16+oz,Heightmap.Type.OCEAN_FLOOR_WG,w,cm.getNoiseConfig());
                min=Math.min(min,h);max=Math.max(max,h);
            }
        }
        // Avoid enormous floating platforms and preserve a safe underground overburden.
        if(!plan.underground&&max-min>24){r.rejectedComplexes.add(origin);return null;}
        plan.y=plan.underground?Math.max(w.getBottomY()+9,min-18-rng.nextInt(17)):Math.min(w.getTopY()-20,max+1);
        if(plan.underground&&plan.y+8>=min){r.rejectedComplexes.add(origin);return null;}
        r.complexes.put(origin,plan);for(String cell:cells)r.complexCells.put(cell,origin);
        return plan;
    }
    private static final class Palette {
        static final Block[][] COLORS={
            {Blocks.STONE_BRICKS,Blocks.CRACKED_STONE_BRICKS,Blocks.ANDESITE,Blocks.MOSSY_STONE_BRICKS,Blocks.SMOOTH_STONE},
            {Blocks.DEEPSLATE_BRICKS,Blocks.CRACKED_DEEPSLATE_BRICKS,Blocks.COBBLED_DEEPSLATE,Blocks.TUFF,Blocks.POLISHED_DEEPSLATE},
            {Blocks.BRICKS,Blocks.GRANITE,Blocks.TERRACOTTA,Blocks.MUD_BRICKS,Blocks.DARK_OAK_PLANKS},
            {Blocks.CUT_COPPER,Blocks.EXPOSED_CUT_COPPER,Blocks.STONE_BRICKS,Blocks.WEATHERED_CUT_COPPER,Blocks.IRON_BLOCK},
            {Blocks.SMOOTH_SANDSTONE,Blocks.CUT_SANDSTONE,Blocks.SANDSTONE,Blocks.RED_SANDSTONE,Blocks.ACACIA_PLANKS},
            {Blocks.SPRUCE_PLANKS,Blocks.DARK_OAK_LOG,Blocks.MOSSY_COBBLESTONE,Blocks.BRICKS,Blocks.STRIPPED_OAK_LOG},
            {Blocks.TUFF_BRICKS,Blocks.POLISHED_TUFF,Blocks.CALCITE,Blocks.CHISELED_TUFF_BRICKS,Blocks.AMETHYST_BLOCK},
            {Blocks.POLISHED_BLACKSTONE_BRICKS,Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS,Blocks.BASALT,Blocks.BLACKSTONE,Blocks.DEEPSLATE_TILES}
        };
    }
    private static void set(ServerWorld w,BlockPos o,int x,int y,int z,Block b){
        if(x<0||x>15||z<0||z>15||o.getY()+y<w.getBottomY()||o.getY()+y>=w.getTopY())return;
        Sites.set(w,o.add(x,y,z),b);
    }
    private static void column(ServerWorld w,BlockPos o,int x,int z,int h,Block b){for(int y=0;y<h;y++)set(w,o,x,y,z,b);}
    static BlockPos base(ComplexPlan plan,int room){return new BlockPos((plan.x+room%plan.width)*16,plan.y,(plan.z+room/plan.width)*16);}
    static BlockPos terminal(ComplexPlan p){return base(p,p.restorationRoom).add(11,0,11);}
    static BlockPos clue(ComplexPlan p){return base(p,p.secretRoom).add(6,0,2);}
    static BlockPos button(ComplexPlan p,int i){return base(p,p.secretRoom).add(6,0,3+i);}
    static BlockPos door(ComplexPlan p){return base(p,p.secretRoom).add(5,0,4);}
    static BlockPos treasure(ComplexPlan p){return base(p,p.secretRoom).add(3,0,3);}
    static void build(ServerWorld w,Region r,ComplexPlan p,int cx,int cz){
        int room=p.index(cx,cz);if(room<0)return;String k=key(cx,cz);if(r.sites.containsKey(k))return;
        BlockPos o=base(p,room);Random rng=new Random(p.seed^(room*317497L));
        Block[] palette=Palette.COLORS[Math.floorMod(p.type+room/3,Palette.COLORS.length)];
        int walls=p.doors[room],kind=p.rooms[room];Block frame=palette[4];
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){
            boolean core=x>=1&&x<=14&&z>=1&&z<=14;
            boolean connection=((walls&ComplexPlan.NORTH)!=0&&z<=1&&x>=6&&x<=9)||((walls&ComplexPlan.SOUTH)!=0&&z>=14&&x>=6&&x<=9)
                ||((walls&ComplexPlan.WEST)!=0&&x<=1&&z>=6&&z<=9)||((walls&ComplexPlan.EAST)!=0&&x>=14&&z>=6&&z<=9);
            if(!core&&!connection)continue;
            Block floor=palette[rng.nextInt(3)==0?2:0];
            set(w,o,x,-1,z,floor);
            if(!p.underground&&(x==1||x==14||z==1||z==14||x%6==0&&z%6==0))
                for(int y=-2;y>=-26&&w.getBlockState(o.add(x,y,z)).isReplaceable();y--)set(w,o,x,y,z,palette[2]);
            for(int y=0;y<6;y++){
                boolean wall=core&&(x==1||x==14||z==1||z==14);
                boolean shell=wall&&!(connection&&y<=3);
                if(shell&&(p.underground||rng.nextInt(9)!=0||y<2)){
                    Block b=rng.nextInt(8)==0?frame:palette[rng.nextInt(4)];
                    if(!p.underground&&y==2&&(x+z)%5==0)b=Blocks.TINTED_GLASS;
                    set(w,o,x,y,z,b);
                } else set(w,o,x,y,z,Blocks.AIR);
            }
            if(p.underground||rng.nextInt(7)>1&&((kind%3==0)||x<9||z>9))set(w,o,x,6,z,palette[0]);
            else set(w,o,x,6,z,Blocks.AIR);
        }
        // Template-specific furniture; each connected wing is a different room.
        switch(kind){
            case 0 -> {for(int z:new int[]{4,8,12}){set(w,o,3,0,z,Blocks.BREWING_STAND);set(w,o,12,0,z,Blocks.CAULDRON);}set(w,o,10,0,3,Relics.blocks.get(5));}
            case 1 -> {for(int z=3;z<=12;z++)if(z!=7&&z!=8){column(w,o,3,z,2+rng.nextInt(3),Blocks.BOOKSHELF);column(w,o,12,z,2,Blocks.BOOKSHELF);}set(w,o,10,0,5,Blocks.LECTERN);}
            case 2 -> {for(int z:new int[]{3,5,10,12}){set(w,o,3,0,z,Blocks.WHITE_WOOL);set(w,o,4,0,z,Blocks.SPRUCE_PLANKS);set(w,o,12,0,z,Blocks.BARREL);}}
            case 3 -> {for(int x:new int[]{4,11})for(int z:new int[]{4,11}){column(w,o,x,z,4,Blocks.CUT_COPPER);set(w,o,x,3,z,Relics.blocks.get(10));}set(w,o,10,0,5,Blocks.REDSTONE_BLOCK);}
            case 4 -> {for(int z=new Random(p.seed+room).nextInt(2)+3;z<13;z+=2){set(w,o,3,0,z,Blocks.BARREL);set(w,o,12,0,z,Blocks.OAK_PLANKS);set(w,o,12,1,z,Blocks.BARREL);}}
            case 5 -> {for(int z:new int[]{3,6,10,12}){column(w,o,4,z,3,Blocks.CHISELED_STONE_BRICKS);set(w,o,4,3,z,Blocks.SOUL_LANTERN);}set(w,o,11,0,3,Blocks.DECORATED_POT);}
            case 6 -> {for(int z:new int[]{3,5,11}){set(w,o,4,0,z,Blocks.BLAST_FURNACE);set(w,o,11,0,z,Blocks.SMOKER);}set(w,o,11,0,5,Blocks.ANVIL);}
            case 7 -> {for(int x:new int[]{3,4,11,12})for(int z=3;z<=12;z++)if(z!=7&&z!=8){set(w,o,x,-1,z,Blocks.MOSS_BLOCK);if(rng.nextInt(3)==0)set(w,o,x,0,z,Blocks.FLOWERING_AZALEA);}set(w,o,11,0,5,Blocks.COMPOSTER);}
            case 8 -> {for(int x:new int[]{3,12})for(int z:new int[]{3,12}){column(w,o,x,z,4,Blocks.QUARTZ_PILLAR);set(w,o,x,3,z,Blocks.AMETHYST_BLOCK);}set(w,o,10,0,4,Blocks.TINTED_GLASS);}
            case 9 -> {for(int z=3;z<=12;z++){set(w,o,3,-1,z,Blocks.PRISMARINE_BRICKS);set(w,o,4,-1,z,Blocks.PRISMARINE);set(w,o,11,-1,z,Blocks.PRISMARINE);if(z%3==0)set(w,o,12,0,z,Blocks.SEA_LANTERN);}}
            case 10 -> {for(int z=3;z<=12;z++){set(w,o,4,0,z,Blocks.RAIL);set(w,o,11,0,z,Blocks.RAIL);if(z%3==0)column(w,o,3,z,4,Blocks.DARK_OAK_LOG);}set(w,o,12,0,3,Blocks.CRAFTING_TABLE);}
            default -> {for(int z:new int[]{3,6,10,12}){column(w,o,3,z,3,Blocks.IRON_BARS);column(w,o,12,z,3,Blocks.IRON_BARS);}set(w,o,11,0,4,Relics.blocks.get(20));}
        }
        for(int x:new int[]{3,12})for(int z:new int[]{3,12})set(w,o,x,5,z,rng.nextBoolean()?Blocks.LANTERN:Blocks.SEA_LANTERN);
        // Keep a clear walkable central crossing, and open an exterior entrance only at the root.
        for(int i=1;i<15;i++)for(int h=0;h<3;h++)for(int j=7;j<=8;j++){
            if(i>1&&i<14){set(w,o,i,h,j,Blocks.AIR);set(w,o,j,h,i,Blocks.AIR);}
        }
        if(room==0){
            if(p.underground){
                int bx=o.getX()+8,bz=o.getZ()+3;
                int surface=Math.min(w.getTopY()-3,w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,bx,bz));
                // Enclosed two-block shaft with a ladder; clearance lands in the root room.
                for(int h=0;h<=Math.max(7,surface-o.getY());h++){
                    set(w,o,8,h,3,Blocks.AIR);set(w,o,9,h,3,Blocks.AIR);
                    set(w,o,7,h,3,frame);set(w,o,8,h,2,frame);set(w,o,9,h,2,frame);set(w,o,10,h,3,frame);if(h>=4){set(w,o,8,h,4,frame);set(w,o,9,h,4,frame);}
                    if(h>=0)w.setBlockState(o.add(8,h,3),Blocks.LADDER.getDefaultState().with(LadderBlock.FACING,Direction.SOUTH),2);
                }
                int top=Math.max(7,surface-o.getY());set(w,o,8,top+1,3,Blocks.AIR);set(w,o,9,top+1,3,Blocks.AIR);
                for(int x=7;x<=10;x++)set(w,o,x,top+2,2,frame);
                set(w,o,7,top+1,3,Blocks.SEA_LANTERN);
            }else{
                for(int x=6;x<=9;x++)for(int h=0;h<4;h++)set(w,o,x,h,1,Blocks.AIR);
                for(int x=6;x<=9;x++)set(w,o,x,-1,0,frame);
                // Stairs down from the raised foundation at the entrance.
                for(int h=-2;h>=-24;h--)if(w.getBlockState(o.add(8,h,0)).isReplaceable()){
                    set(w,o,7,h,0,frame);w.setBlockState(o.add(8,h,0),Blocks.LADDER.getDefaultState().with(LadderBlock.FACING,Direction.EAST),2);
                }else break;
            }
            // Clearly marked damaged restoration workbench.
            Sites.set(w,terminal(p),Relics.blocks.get(25));
            set(w,o,10,0,11,Blocks.CRACKED_STONE_BRICKS);set(w,o,12,0,11,Blocks.CRACKED_STONE_BRICKS);
            set(w,o,10,3,11,Blocks.AIR);set(w,o,12,3,11,Blocks.AIR);
        }
        // Every complex contains notes, while the exclusive treasure requires a puzzle.
        BlockPos chest=o.add(12,0,3);
        Sites.set(w,chest,Blocks.CHEST);
        if(w.getBlockEntity(chest) instanceof ChestBlockEntity box){
            box.setStack(1,new ItemStack(Relics.items.get(100+Math.floorMod(p.type*5+room*7+rng.nextInt(50),50))));
            box.setStack(5,new ItemStack(Items.BREAD,2+rng.nextInt(4)));
            box.setStack(11,new ItemStack(Items.IRON_NUGGET,4+rng.nextInt(8)));box.markDirty();
        }
        if(room==p.secretRoom){
            for(int x=2;x<=5;x++)for(int z=2;z<=5;z++)for(int h=0;h<=4;h++){
                boolean wall=x==2||x==5||z==2||z==5||h==4;
                set(w,o,x,h,z,wall?palette[(x+z+h)%3]:Blocks.AIR);
            }
            Sites.set(w,door(p),Relics.blocks.get(21));Sites.set(w,door(p).up(),Relics.blocks.get(21));
            Sites.set(w,clue(p),Relics.blocks.get(23));
            for(int i=0;i<3;i++)Sites.set(w,button(p,i),new Block[]{Blocks.LAPIS_BLOCK,Blocks.GOLD_BLOCK,Blocks.AMETHYST_BLOCK}[i]);
            Sites.set(w,treasure(p),Blocks.CHEST);
        }
        r.sites.put(k,p.type);r.heights.put(k,p.y);
    }
    static String repairs(ComplexPlan p){return (4+p.width*2)+" железных слитков, "+(8+p.depth*4)+" медных слитков";}
    static void restore(ServerWorld w,ComplexPlan p){
        BlockPos o=base(p,0);
        for(int x:new int[]{10,12}){
            BlockPos floor=o.add(x,0,11);if(w.getBlockState(floor).isOf(Blocks.CRACKED_STONE_BRICKS))Sites.set(w,floor,Blocks.POLISHED_ANDESITE);
            BlockPos light=o.add(x,3,11);if(w.getBlockState(light).isAir())Sites.set(w,light,Blocks.SEA_LANTERN);
        }
        Sites.set(w,terminal(p),Relics.blocks.get(5));
    }
}
