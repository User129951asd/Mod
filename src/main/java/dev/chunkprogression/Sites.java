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
    static final int[] tiers={1,0,1,1,2,2,0,1,2,3,1,0,1,2,0,1,2,3,3,4};
    // Fixed expedition trail relative to spawn. The story terminals never repeat.
    static final int[][] oldRoute={{2,1},{1,1},{4,1},{3,1},{1,0},{4,2},{2,0},{-2,1},{-1,-2},{-2,2},{4,3},{3,3},{-2,-1},{0,3},{2,3},{-3,-3},{2,-2},{-3,2},{-3,1},{-3,0}};
    static final int[][] route={{7,4},{5,1},{13,6},{10,2},{1,0},{14,10},{3,3},{-11,-8},{-16,-1},{-5,17},{10,12},{6,15},{-7,-11},{-1,14},{2,11},{0,-16},{10,-12},{-10,14},{-13,9},{-17,5}};
    static List<String> footprint(Region r,int x,int z){
        if(!r.compactLayout)for(int t:new int[]{0,2,3,9,10,13,17,19}){
            int a=(r.anchorX>>4)+route[t][0],b=(r.anchorZ>>4)+route[t][1];
            boolean square=t==9||t==19;
            if(x>=a&&x<=a+1&&z>=b&&z<=b+(square?1:0))
                return square?List.of(key(a,b),key(a+1,b),key(a,b+1),key(a+1,b+1)):List.of(key(a,b),key(a+1,b));
        }
        return List.of(key(x,z));
    }
    static List<String> group(ServerWorld w,Region r,int x,int z){
        return Progression.id(w).equals("minecraft:overworld")?footprint(r,x,z):List.of(key(x,z));
    }
    static int planned(Region r,int x,int z){
        int[][] layout=r.compactLayout?oldRoute:route;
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
            if(!r.compactLayout&&Math.max(Math.abs(dx),Math.abs(dz))<=18)return -1;
            if(Math.abs(dx)<=4&&Math.abs(dz)<=4)return -1;
        }
        Random rand=new Random(w.getSeed()^(x*341873128712L+z*132897987541L));
        return rand.nextInt(d.equals(RIFT)?40:180)==0?new int[]{6,1,14,7,12,2,0,15,8,16}[rand.nextInt(10)]:-1;
    }
    record Probe(ServerWorld w,Region r,int x,int z){}
    final Deque<Probe> queue=new ArrayDeque<>();
    final Set<Probe> waiting=new HashSet<>();
    void expand(ServerWorld w,Region r,int x,int z){
        for(int dx=-12;dx<=12;dx++)for(int dz=-12;dz<=12;dz++){
            if(dx*dx+dz*dz>144)continue;
            int a=x+dx,b=z+dz;String k=key(a,b);
            Probe probe=new Probe(w,r,a,b);if(r.surveyed.contains(k)||!waiting.add(probe))continue;
            int type=plan(w,r,a,b);
            if(type>=0)r.markers.put(k,tiers[type]);
            queue.addLast(probe);
        }
    }
    void survey(){
        for(int j=0;j<2&&!queue.isEmpty();j++){
            Probe q=queue.removeFirst(); String k=key(q.x,q.z);
            waiting.remove(q);q.r.surveyed.add(k);
            if(q.r.open.containsKey(k)||q.r.markers.containsKey(k))continue;
            var chunk=q.w.getChunk(q.x,q.z,ChunkStatus.STRUCTURE_STARTS,true);
            if(chunk!=null)for(var ent:chunk.getStructureStarts().entrySet()){
                if(!ent.getValue().hasChildren())continue;
                String path=q.w.getRegistryManager().get(net.minecraft.registry.RegistryKeys.STRUCTURE).getId(ent.getKey()).getPath();
                int tier=path.matches(".*(ancient_city|stronghold|mansion|end_city).*")?3:path.matches(".*(monument|trial_chambers|fortress|bastion).*")?2:path.matches(".*(village|temple|outpost).*")?1:0;
                q.r.markers.merge(k,tier,Math::max);
            }
        }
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
        int bx=x*16+8,bz=z*16+8;
        int y=Math.max(w.getBottomY()+6,Math.min(w.getTopY()-17,w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,bx,bz)));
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
