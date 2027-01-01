package dev.chunkprogression;
import java.util.*;
import net.minecraft.block.*;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;
import net.minecraft.world.chunk.ChunkStatus;
import static dev.chunkprogression.Data.*;
public final class Sites {
    public static boolean unstable(int x,int z){return (x!=0||z!=0)&&Math.floorMod(x*31+z*17,4)==0;}
    static final String RIFT="chunkprogression:echo";
    static final int[] tiers={1,0,1,1,2,2,0,1,2,3,1,0,1,2,0,1,2,3,3,4,1,1,0,2,1,2,1,0,1,1,1,0,2,1,1,2,2,1,0,2,2,1,1,0,3,2,2,1,2,3,2,2,2,1,3,3};
    // Fixed expedition trail relative to spawn. The story terminals never repeat.
    static final int[][] oldRoute={{2,1},{1,1},{4,1},{3,1},{1,0},{4,2},{2,0},{-2,1},{-1,-2},{-2,2},{4,3},{3,3},{-2,-1},{0,3},{2,3},{-3,-3},{2,-2},{-3,2},{-3,1},{-3,0}};
    static final int[][] route={{7,4},{5,1},{13,6},{10,2},{1,0},{14,10},{3,3},{-11,-8},{-16,-1},{-5,17},{10,12},{6,15},{-7,-11},{-1,14},{2,11},{0,-16},{10,-12},{-10,14},{-13,9},{-17,5}};
    static final int[][] extraRoute={{9,-9},{18,-4},{-9,11},{-16,-15},{20,15},{-20,10},{-4,-21},{0,20}};
    static int optional(Region area,int x,int z){
        int dx=x-(area.anchorX>>4),dz=z-(area.anchorZ>>4);
        for(int i=0;i<extraRoute.length;i++)if(dx==extraRoute[i][0]&&dz==extraRoute[i][1])return 20+i;
        return -1;
    }
    static int[][] layout(Region r){return r.storyLayout!=null?r.storyLayout:r.compactLayout?oldRoute:route;}
    private static boolean wide(int type){return type==0||type==2||type==3||type==9||type==10||type==13||type==17||type==19;}
    private static List<String> storyCells(int x,int z,int type){
        if(!wide(type))return List.of(key(x,z));
        return type==9||type==19?List.of(key(x,z),key(x+1,z),key(x,z+1),key(x+1,z+1)):List.of(key(x,z),key(x+1,z));
    }
    /** New worlds only: find dry alternatives near the original expedition route.
        Existing saves retain their exact locations. If land cannot be found locally,
        retain the mandatory location rather than make the campaign impossible. */
    static void prepareRoute(ServerWorld w,Region r){
        if(r.storyLayout!=null||r.compactLayout)return;
        int ax=r.anchorX>>4,az=r.anchorZ>>4;
        int[][] chosen=new int[route.length][2];
        Set<String> reserved=new HashSet<>();reserved.add(key(ax,az));
        for(int i=0;i<route.length;i++)reserved.addAll(storyCells(ax+route[i][0],az+route[i][1],i));
        for(int[] xy:extraRoute)reserved.add(key(ax+xy[0],az+xy[1]));
        for(int i=0;i<route.length;i++){
            int x=ax+route[i][0],z=az+route[i][1];
            reserved.removeAll(storyCells(x,z,i));
            int sx=x,sz=z;
            if(!Ruins.land(w,storyCells(x,z,i))){
                // Sample expanding rings with increasing stride; checks are bounded.
                boolean found=false;
                for(int ring=1;ring<=20&&!found;ring+=ring<5?1:3){
                    int stride=ring<=4?1:Math.max(2,ring/3);
                    for(int dx=-ring;dx<=ring&&!found;dx+=stride)for(int dz=-ring;dz<=ring&&!found;dz+=stride){
                        if(Math.abs(dx)!=ring&&Math.abs(dz)!=ring)continue;
                        int px=x+dx,pz=z+dz;
                        List<String> cells=storyCells(px,pz,i);
                        if(!Collections.disjoint(reserved,cells)||!Ruins.land(w,cells))continue;
                        sx=px;sz=pz;found=true;
                    }
                }
            }
            chosen[i]=new int[]{sx-ax,sz-az};reserved.addAll(storyCells(sx,sz,i));
        }
        r.storyLayout=chosen;
    }
    static List<String> footprint(Region r,int x,int z){
        if(!r.compactLayout)for(int t:new int[]{0,2,3,9,10,13,17,19}){
            int[][] layout=layout(r);int a=(r.anchorX>>4)+layout[t][0],b=(r.anchorZ>>4)+layout[t][1];
            boolean square=t==9||t==19;
            if(x>=a&&x<=a+1&&z>=b&&z<=b+(square?1:0))
                return square?List.of(key(a,b),key(a+1,b),key(a,b+1),key(a+1,b+1)):List.of(key(a,b),key(a+1,b));
        }
        return List.of(key(x,z));
    }
    static List<String> group(ServerWorld w,Region r,int x,int z){
        if(!Progression.id(w).equals("minecraft:overworld"))return List.of(key(x,z));
        List<String> original=footprint(r,x,z);
        if(original.size()>1)return original;
        ComplexPlan complex=ModularSites.at(w,r,x,z);if(complex!=null)return complex.cells();
        Ruins.Plan plan=ModularSites.legacyCandidate(w,r,x,z)?Ruins.plan(w,r,x,z):null;
        return plan==null?original:plan.cells();
    }
    static int planned(Region r,int x,int z){
        int[][] layout=layout(r);
        for(int i=0;i<layout.length;i++)if(x==(r.anchorX>>4)+layout[i][0]&&z==(r.anchorZ>>4)+layout[i][1])return i;
        return -1;
    }
    static int plan(ServerWorld w,Region r,int x,int z){
        String d=Progression.id(w);
        if(!d.equals("minecraft:overworld")&&!d.equals(RIFT))return -1;
        int dx=x-(r.anchorX>>4),dz=z-(r.anchorZ>>4);
        if(dx==0&&dz==0)return -1;
        if(!d.equals(RIFT)){
            int[] first=coords(footprint(r,x,z).getFirst());
            int t=planned(r,first[0],first[1]);if(t>=0)return t;
            int extra=optional(r,x,z);if(extra>=0)return r.ruinPlans.computeIfAbsent("old:"+key(x,z),k->Ruins.land(w,List.of(key(x,z)))?extra:-1);
            ComplexPlan complex=ModularSites.at(w,r,x,z);if(complex!=null)return complex.type;
            Ruins.Plan ruin=ModularSites.legacyCandidate(w,r,x,z)?Ruins.plan(w,r,x,z):null;if(ruin!=null)return ruin.type();
            if(!r.compactLayout&&Math.max(Math.abs(dx),Math.abs(dz))<=18)return -1;
            if(Math.abs(dx)<=4&&Math.abs(dz)<=4)return -1;
        }
        Random rand=new Random(w.getSeed()^(x*341873128712L+z*132897987541L));
        if(rand.nextInt(d.equals(RIFT)?40:360)!=0)return -1;
        if(!d.equals(RIFT)&&!Ruins.land(w,List.of(key(x,z))))return -1;
        int old=rand.nextInt(10);
        return rand.nextBoolean()?20+rand.nextInt(extraRoute.length):new int[]{6,1,14,7,12,2,0,15,8,16}[old];
    }
    record Probe(ServerWorld w,Region r,int x,int z){}
    final Deque<Probe> queue=new ArrayDeque<>();
    final Set<Probe> waiting=new HashSet<>();
    void expand(ServerWorld w,Region r,int x,int z){
        for(int dx=-12;dx<=12;dx++)for(int dz=-12;dz<=12;dz++){
            if(dx*dx+dz*dz>144)continue;
            int a=x+dx,b=z+dz;String k=key(a,b);
            int type=plan(w,r,a,b);
            if(type>=20&&!r.open.containsKey(k))r.markers.put(k,tiers[type]);
            Probe probe=new Probe(w,r,a,b);if(r.surveyed.contains(k)||!waiting.add(probe))continue;
            if(type>=0)r.markers.put(k,tiers[type]);
            queue.addLast(probe);
        }
    }
    void survey(){
        for(int j=0;j<2&&!queue.isEmpty();j++){
            Probe q=queue.removeFirst(); String k=key(q.x,q.z);
            waiting.remove(q);q.r.surveyed.add(k);
            q.r.biomes.putIfAbsent(k,biome(q.w,q.x,q.z,q.w.getSeaLevel()));
            if(q.r.open.containsKey(k)||q.r.markers.containsKey(k))continue;
            var chunk=q.w.getChunk(q.x,q.z,ChunkStatus.STRUCTURE_STARTS,true);
            if(chunk!=null)for(var ent:chunk.getStructureStarts().entrySet()){
                if(!ent.getValue().hasChildren())continue;
                var id=q.w.getRegistryManager().get(net.minecraft.registry.RegistryKeys.STRUCTURE).getId(ent.getKey());
                if(id==null||id.getPath().contains("mineshaft"))continue;
                String path=id.getPath();
                int tier=path.matches(".*(ancient_city|stronghold|mansion|end_city).*")?3:path.matches(".*(monument|trial_chambers|fortress|bastion).*")?2:path.matches(".*(village|temple|outpost).*")?1:0;
                q.r.markers.merge(k,path.contains("stronghold")?21:path.contains("village")?20:tier+10,Math::max);q.r.vanillaSites.put(k,id.toString());
            }
        }
    }
    static String biome(ServerWorld w,int x,int z,int y){
        var cm=w.getChunkManager();
        return cm.getChunkGenerator().getBiomeSource().getBiome(x*4+2,y>>2,z*4+2,cm.getNoiseConfig().getMultiNoiseSampler()).getKey().map(k->k.getValue().toString()).orElse("");
    }
    static boolean near(Region r,int x,int z,int range){
        for(int dx=-range;dx<=range;dx++)for(int dz=-range;dz<=range;dz++)
            if(dx*dx+dz*dz<=range*range&&r.isOpen(x+dx,z+dz))return true;
        return false;
    }
    static Map<String,Integer> visible(Region r,int range){
        Map<String,Integer> result=new HashMap<>();
        for(var e:r.markers.entrySet()){
            int[] c=coords(e.getKey());
            outer:for(int x=-range;x<=range;x++)for(int z=-range;z<=range;z++)
                if(x*x+z*z<=range*range&&r.isOpen(c[0]+x,c[1]+z)){result.put(e.getKey(),e.getValue());break outer;}
        }
        return result;
    }
    static void set(ServerWorld w,BlockPos p,Block b){w.setBlockState(p,b.getDefaultState(),2);}
    // Build each wing only in its reserved cell, with a shared floor across seams.
    static void wing(ServerWorld w,BlockPos o,int type,int col,int row,boolean square){
        Block wall=Relics.blocks.get(type), lamp=Relics.blocks.get(type==9?5:20);
        for(int x=-8;x<8;x++)for(int z=-8;z<8;z++){
            BlockPos p=o.add(x,0,z);
            boolean path=Math.abs(z)<=1||square&&Math.abs(x)<=1;
            boolean inside=Math.abs(x)<=5&&Math.abs(z)<=5;
            if(!path&&!inside)continue;
            for(int y=0;y<6;y++)set(w,p.up(y),Blocks.AIR);
            set(w,p.down(),path?Blocks.POLISHED_DEEPSLATE:wall);
            if(Math.abs(x)==5&&Math.abs(z)==5){
                for(int y=-2;y>=-16&&w.getBlockState(p.up(y)).isReplaceable();y--)set(w,p.up(y),Blocks.DEEPSLATE_BRICKS);
                for(int y=0;y<6;y++)set(w,p.up(y),y==4?lamp:wall);
            }
            if(!inside||col+row==0)continue;
            if(!path&&(Math.abs(x)==5||Math.abs(z)==5))
                for(int y=0;y<4;y++)set(w,p.up(y),y==2?Blocks.CYAN_STAINED_GLASS:wall);
            if(type!=3&&type!=17)set(w,p.up(5),path?Blocks.GLASS:wall);
        }
        if(col+row==0)return;
        for(int a:new int[]{-3,3})for(int b:new int[]{-3,3}){
            BlockPos p=o.add(a,0,b);
            switch(type){
                case 0->{set(w,p,Blocks.QUARTZ_BLOCK);set(w,p.up(),Blocks.BREWING_STAND);set(w,p.up(3),Blocks.SEA_LANTERN);}
                case 2->{set(w,p,Blocks.SMOKER);set(w,p.up(),Blocks.BLAST_FURNACE);set(w,p.up(2),Blocks.IRON_BARS);}
                case 3->{for(int h=0;h<9;h++)set(w,p.up(h),h%3==0?lamp:Blocks.CUT_COPPER);for(int j=-2;j<=2;j++)set(w,p.add(j,8+Math.abs(j),0),Blocks.LIGHT_BLUE_STAINED_GLASS);}
                case 10->{for(int h=0;h<4;h++)for(int j=-1;j<=1;j++)set(w,p.add(j,h,0),Blocks.BOOKSHELF);set(w,p.add(0,0,b>0?-1:1),Blocks.LECTERN);}
                case 13->{set(w,p,Blocks.SOUL_SAND);for(int h=1;h<=3;h++)set(w,p.up(h),Blocks.LIME_STAINED_GLASS);set(w,p.up(4),Blocks.SEA_LANTERN);}
                case 17->{set(w,p,Blocks.POLISHED_BLACKSTONE);set(w,p.up(),Blocks.GOLD_BLOCK);set(w,p.up(2),Blocks.AMETHYST_CLUSTER);}
                default->{for(int h=0;h<5;h++)set(w,p.up(h),h==2?lamp:row==0?Blocks.IRON_BLOCK:col==0?Blocks.CRYING_OBSIDIAN:Blocks.CUT_COPPER);}
            }
        }
        set(w,o.up(3),lamp);
    }
    private static void column(ServerWorld w,BlockPos p,Block b,int height){
        for(int h=0;h<height;h++)set(w,p.up(h),b);
    }
    private static void platform(ServerWorld w,BlockPos o,int radius,Block floor){
        for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){
            BlockPos p=o.add(x,0,z);set(w,p.down(),floor);
            for(int h=0;h<6;h++)set(w,p.up(h),Blocks.AIR);
            if((Math.abs(x)==radius&&Math.abs(z)==radius)||x==0&&z==0)
                for(int h=2;h<20&&w.getBlockState(p.down(h)).isReplaceable();h++)set(w,p.down(h),floor);
        }
    }
    // Eight independent silhouettes and material palettes, all inside one chunk.
    static void extra(ServerWorld w,BlockPos o,int type){
        Block floor=new Block[]{Blocks.CRACKED_STONE_BRICKS,Blocks.CUT_COPPER,Blocks.MOSS_BLOCK,Blocks.PRISMARINE_BRICKS,Blocks.STONE_BRICKS,Blocks.SMOOTH_SANDSTONE,Blocks.PACKED_ICE,Blocks.SPRUCE_PLANKS}[type];
        platform(w,o,6,floor);
        switch(type){
            case 0->{ // Charred library: collapsed bookcases, black rafters and brick fragments.
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
                    if(Math.abs(x)==5||Math.abs(z)==5)
                        column(w,o.add(x,0,z),Blocks.CRACKED_STONE_BRICKS,1+Math.floorMod(x*7+z*11,5));
                    if((x==-3||x==3)&&z>-4&&z<4)column(w,o.add(x,0,z),z%3==0?Blocks.COAL_BLOCK:Blocks.BOOKSHELF,3);
                    if(z==-2||z==2)set(w,o.add(x,4,z),Blocks.DARK_OAK_LOG);
                }
                set(w,o,Blocks.LECTERN);set(w,o.add(1,0,0),Blocks.SOUL_LANTERN);
            }
            case 1->{ // Copper wind tower with a vertical shaft and asymmetrical blades.
                for(int h=0;h<13;h++){int r=h<4?3:h<9?2:1;
                    for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)if(Math.abs(x)==r||Math.abs(z)==r)
                        set(w,o.add(x,h,z),(x+z+h)%4==0?Blocks.OXIDIZED_COPPER:Blocks.CUT_COPPER);
                }
                for(int j=-5;j<=5;j++)for(int k=-1;k<=1;k++){
                    set(w,o.add(j,10+k,0),Blocks.STRIPPED_DARK_OAK_LOG);
                    set(w,o.add(k,10+j,0),Blocks.WHITE_WOOL);
                }
                for(int h=0;h<3;h++)set(w,o.add(0,h,-3),Blocks.AIR);
                set(w,o.up(13),Blocks.LIGHTNING_ROD);
            }
            case 2->{ // Overgrown greenhouse with glass vault and plants.
                for(int z=-5;z<=5;z++)for(int x=-5;x<=5;x++){
                    if(Math.abs(x)==5)column(w,o.add(x,0,z),z%3==0?Blocks.WAXED_COPPER_BLOCK:Blocks.GREEN_STAINED_GLASS,3);
                    set(w,o.add(x,7-Math.abs(x),z),z%3==0?Blocks.CUT_COPPER:Blocks.GLASS);
                    if(Math.abs(x)==3&&z%2==0){set(w,o.add(x,0,z),Blocks.FLOWERING_AZALEA);set(w,o.add(x,1,z),Blocks.AZALEA_LEAVES);}
                }
                for(int z=-5;z<=5;z++)set(w,o.add(0,0,z),Blocks.MOSS_CARPET);
                set(w,o.add(2,0,-1),Blocks.COMPOSTER);
            }
            case 3->{ // Prismarine sluice with water channel and sea lantern gate.
                for(int z=-6;z<=6;z++)for(int x=-3;x<=3;x++){
                    if(Math.abs(x)==3)column(w,o.add(x,0,z),Blocks.DARK_PRISMARINE,2);
                    else if(Math.abs(x)==2)column(w,o.add(x,0,z),Blocks.PRISMARINE_BRICKS,1);else if(Math.abs(x)<=1){set(w,o.add(x,-1,z),Blocks.PRISMARINE);set(w,o.add(x,0,z),z==6||z==-6?Blocks.SEA_LANTERN:Blocks.WATER);}
                }
                for(int z:new int[]{-3,3})for(int x=-4;x<=4;x++){
                    column(w,o.add(x,1,z),Math.abs(x)==4?Blocks.PRISMARINE_BRICKS:Blocks.IRON_BARS,4);
                    set(w,o.add(x,5,z),Blocks.SEA_LANTERN);
                }
            }
            case 4->{ // A watch fort with battlements, four towers and a low courtyard.
                for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
                    if(Math.abs(x)==5||Math.abs(z)==5){
                        if(z==-5&&Math.abs(x)<=1)continue;
                        column(w,o.add(x,0,z),Blocks.STONE_BRICKS,3+(x+z&1));
                    }
                    if(Math.abs(x)==4&&Math.abs(z)==4){
                        column(w,o.add(x,0,z),Blocks.MOSSY_COBBLESTONE,7);
                        for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++)set(w,o.add(x+a,7,z+b),Blocks.DARK_OAK_PLANKS);
                    }
                }
                set(w,o,Blocks.CAMPFIRE);set(w,o.add(2,0,2),Blocks.BARREL);
            }
            case 5->{ // Sandstone funerary arch and ceremonial pillars.
                for(int z:new int[]{-3,3})for(int x:new int[]{-5,5}){
                    column(w,o.add(x,0,z),Blocks.CHISELED_SANDSTONE,6);set(w,o.add(x,6,z),Blocks.GOLD_BLOCK);
                }
                for(int x=-5;x<=5;x++)for(int z=-1;z<=1;z++)
                    set(w,o.add(x,9-Math.abs(x),z),x%2==0?Blocks.SMOOTH_SANDSTONE:Blocks.CHISELED_SANDSTONE);
                for(int z=-5;z<=5;z++)set(w,o.add(0,-1,z),Blocks.YELLOW_TERRACOTTA);
                set(w,o,Blocks.DECORATED_POT);
            }
            case 6->{ // Glacial lighthouse: fractured tapered spire.
                for(int h=0;h<13;h++){
                    int r=h<4?4:h<8?2:1;
                    for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)if(x*x+z*z<=r*r&&Math.floorMod(x*17+z*31+h,7)!=0)
                        set(w,o.add(x,h,z),(x+z+h)%4==0?Blocks.BLUE_ICE:Blocks.PACKED_ICE);
                }
                for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)set(w,o.add(x,13,z),Math.abs(x)==2||Math.abs(z)==2?Blocks.GLASS:Blocks.SEA_LANTERN);
                set(w,o.up(14),Blocks.END_ROD);
            }
            case 7->{ // Split village fragment: two timber homes and a blasted lane.
                for(int side:new int[]{-1,1}){
                    int cx=side*3;
                    for(int x=-2;x<=2;x++)for(int z=-4;z<=4;z++){
                        if(Math.abs(x)==2||Math.abs(z)==4){
                            if(z==-4&&x==0)continue;
                            column(w,o.add(cx+x,0,z),Math.abs(x)==2&&Math.abs(z)==4?Blocks.OAK_LOG:Blocks.SPRUCE_PLANKS,3);
                        }
                        if(side<0||z<1)set(w,o.add(cx+x,5-Math.abs(x),z),Blocks.DARK_OAK_PLANKS);
                    }
                    set(w,o.add(cx,0,1),Blocks.BARREL);
                }
                for(int z=-6;z<=6;z++)set(w,o.add(0,-1,z),Blocks.COARSE_DIRT);
            }
        }
        BlockPos treasure=o.add(-5,0,-5);set(w,treasure,Blocks.CHEST);
        if(w.getBlockEntity(treasure) instanceof ChestBlockEntity box){
            Item[] loot={Items.BOOK,Items.COPPER_INGOT,Items.WHEAT_SEEDS,Items.PRISMARINE_SHARD,Items.IRON_INGOT,Items.GOLD_NUGGET,Items.PACKED_ICE,Items.OAK_LOG};
            box.setStack(2,new ItemStack(loot[type],type==4?4:8));
            box.setStack(6,new ItemStack(Items.BREAD,3));
            box.setStack(13,new ItemStack(Relics.items.get(type),2));box.markDirty();
        }
    }
    static void build(ServerWorld w,Region r,int x,int z){
        int t=plan(w,r,x,z);String k=key(x,z);
        if(RIFT.equals(Progression.id(w))&&unstable(x,z)){
            Random rng=new Random(w.getSeed()^((long)x<<32)^z);
            for(int j=0;j<7;j++){
                int a=x*16+1+rng.nextInt(14),b=z*16+1+rng.nextInt(14);
                int top=w.getTopY(Heightmap.Type.WORLD_SURFACE,a,b);
                if(top>=w.getTopY()-25)continue;
                for(int h=0;h<=j;h++)set(w,new BlockPos(a,top+h,b),Relics.blocks.get(20+j));
                set(w,new BlockPos(a,top+j+4,b),Blocks.AMETHYST_BLOCK);
            }
        }
        if(t<0||r.sites.containsKey(k))return;
        ComplexPlan complex=ModularSites.known(r,x,z);if(complex!=null){ModularSites.build(w,r,complex,x,z);return;}
        int bx=x*16+8,bz=z*16+8;
        int y=Math.max(w.getBottomY()+6,Math.min(w.getTopY()-17,w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,bx,bz)));
        if(t>=28){
            List<String> cells=group(w,r,x,z);
            for(String cell:cells)if(r.heights.containsKey(cell)){y=r.heights.get(cell);break;}
            Ruins.build(w,new BlockPos(bx,y,bz),t-28,cells.indexOf(k),cells.size());
            r.sites.put(k,t);r.heights.put(k,y);return;
        }
        if(t>=20){
            BlockPos origin=new BlockPos(bx,y,bz);
            extra(w,origin,t-20);
            r.sites.put(k,t);r.heights.put(k,y);return;
        }
        List<String> group=group(w,r,x,z);
        if(group.size()>1){
            int[] first=coords(group.getFirst());
            for(String cell:group)if(r.heights.containsKey(cell)){y=r.heights.get(cell);break;}
            BlockPos center=new BlockPos(bx,y,bz);
            wing(w,center,t,x-first[0],z-first[1],group.size()==4);
            if(!group.getFirst().equals(k)){r.sites.put(k,t);r.heights.put(k,y);return;}
        }
        BlockPos o=new BlockPos(bx,y,bz);
        Block shell=Relics.blocks.get(t),light=Relics.blocks.get(5*(t%6));
        int a=3+t%3,b=3+t%2;
        for(int i=-a;i<=a;i++)for(int j=-b;j<=b;j++){
            if((t==3||t==8||t==16)&&i*i+j*j>a*a+1)continue;
            BlockPos p=o.add(i,0,j);
            for(int h=0;h<=5;h++)set(w,p.up(h),Blocks.AIR);
            set(w,p.down(),(i+j)%4==0?light:shell);
            if(Math.abs(i)==a&&Math.abs(j)==b)for(int h=2;h<14&&w.getBlockState(p.down(h)).isReplaceable();h++)set(w,p.down(h),Blocks.DEEPSLATE_BRICKS);
            if(t==0||t==2||t==7||t==10||t==13||t==15||t==19){
                if((Math.abs(i)==a||Math.abs(j)==b)&&!(Math.abs(i)<2&&j==-b))
                    for(int h=0;h<4;h++)set(w,p.up(h),h==2&&i%2==0?Blocks.TINTED_GLASS:shell);
                if((i*3+j+t)%7!=0)set(w,p.up(4),shell);
            }
        }
        for(int s:new int[]{-1,1})for(int h=0;h<4;h++)set(w,o.add(2*s,h,2),h==3?light:Blocks.POLISHED_DEEPSLATE);
        switch(t){
            case 0->{set(w,o.west(2),Blocks.BREWING_STAND);set(w,o.east(2),Blocks.CAULDRON);}
            case 1,11,14->{for(int h=0;h<6+t/2;h++)set(w,o.up(h),h%3==0?light:Blocks.IRON_BARS);
                for(int i=-2;i<=2;i++)set(w,o.add(i,5,0),t==11?Blocks.LIGHTNING_ROD:Blocks.COPPER_BLOCK);}
            case 2->{set(w,o.west(2),Blocks.BLAST_FURNACE);set(w,o.east(2),Blocks.ANVIL);}
            case 3->{for(int i=-3;i<=3;i++)set(w,o.add(i,5-Math.abs(i),0),Blocks.CUT_COPPER);set(w,o.up(4),Blocks.BLUE_STAINED_GLASS);}
            case 4,18->{for(int h=0;h<8;h++)set(w,o.up(h),h==5?light:Blocks.CRYING_OBSIDIAN);set(w,o.up(8),Blocks.END_ROD);}
            case 5,19->{for(int i=-2;i<=2;i++)for(int h=0;h<=5;h++)set(w,o.add(i,h,1),Math.abs(i)==2||h==5?Blocks.CRYING_OBSIDIAN:Blocks.PURPLE_STAINED_GLASS);}
            case 6->{set(w,o,Blocks.CAMPFIRE);for(int i=-2;i<=2;i++)for(int j=0;j<=2;j++)set(w,o.add(i,3-Math.abs(i),j),Blocks.GREEN_WOOL);}
            case 7,17->{for(int i=-2;i<=2;i++)set(w,o.add(i,0,1),i==0?Blocks.GOLD_BLOCK:Blocks.IRON_BARS);}
            case 8->{set(w,o,Blocks.ENCHANTING_TABLE);for(int i=-2;i<=2;i++)set(w,o.add(i,0,1),Blocks.CHISELED_STONE_BRICKS);}
            case 9->{for(int h=0;h<6;h++)for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++)set(w,o.add(i,h,j),i==0&&j==0?light:h%2==0?Blocks.CUT_COPPER:Blocks.GLASS);}
            case 10->{for(int i=-2;i<=2;i++)for(int h=0;h<3;h++)set(w,o.add(i,h,2),Blocks.BOOKSHELF);set(w,o,Blocks.LECTERN);}
            case 12->{for(int i=-2;i<=2;i++)for(int h=0;h<=i*i;h++)set(w,o.add(i,h,0),Blocks.AMETHYST_BLOCK);}
            case 13->{for(int i=-2;i<=2;i++)for(int h=0;h<4;h++)set(w,o.add(i,h,1),Blocks.IRON_BARS);}
            case 15->{for(int i=-2;i<=2;i++)set(w,o.add(i,3,0),Blocks.OAK_STAIRS);set(w,o,Blocks.SMOKER);}
            case 16->{for(int h=0;h<5;h++)for(var dir:net.minecraft.util.math.Direction.Type.HORIZONTAL)set(w,o.offset(dir).up(h),Blocks.CYAN_STAINED_GLASS);}
        }
        if(group.size()>1)for(int h=0;h<3;h++)for(int j=-1;j<=1;j++){
            set(w,o.add(a,h,j),Blocks.AIR);
            if(group.size()==4)set(w,o.add(j,h,b),Blocks.AIR);
        }
        BlockPos chest=o.add(-2,0,-2);set(w,chest,Blocks.CHEST);
        if(w.getBlockEntity(chest) instanceof ChestBlockEntity box){
            box.setStack(0,new ItemStack(Relics.items.get(15+t)));
            box.setStack(4,new ItemStack(Relics.items.get(t%15),3));
            box.setStack(8,new ItemStack(Relics.items.get(100+t)));
            box.setStack(12,new ItemStack(Items.BREAD,3));
            if(t==6)box.setStack(13,new ItemStack(Items.PAPER,3));
            if(t==5)box.setStack(14,new ItemStack(Items.AMETHYST_SHARD,2));
            if(t==17)box.setStack(15,new ItemStack(Items.SCULK_SENSOR));
            box.markDirty();
        }
        r.sites.put(k,t);r.heights.put(k,y);
    }
}
