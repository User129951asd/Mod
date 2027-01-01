package dev.chunkprogression;

import java.util.*;
import net.minecraft.block.*;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

public final class Frontiers {
    public static final List<String> IDS=List.of("depths","shards","ruins","silence");
    public static final String[] NAMES={"Кристаллические глубины","Расколотый мир","Забытая цивилизация","Безмолвный лес"};
    public static final String[] SAMPLE={"amethyst_shard","chorus_fruit","copper_ingot","glow_berries"};
    public static int index(String id){return id.startsWith("chunkprogression:")?IDS.indexOf(id.substring(17)):-1;}
    public static int floor(ServerWorld w,int x,int z,int n){
        if(n==0)return 38;
        int h=w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x,z);
        return Math.max(n==1?62:64,Math.min(w.getTopY()-20,h));
    }
    static void decorate(ServerWorld w,int cx,int cz,int n){
        Random random=new Random(w.getSeed()+cx*7821943L+cz*2349981L+n);
        int x=cx*16+8,z=cz*16+8;
        boolean arrival=cx==0&&cz==0;
        int y=floor(w,x,z,n);
        if(!arrival&&n>1&&random.nextInt(n==2?3:5)!=0)return;
        var center=new BlockPos(x,y,z);
        Block block=new Block[]{Blocks.CALCITE,Blocks.END_STONE_BRICKS,Blocks.MOSSY_STONE_BRICKS,Blocks.DARK_OAK_PLANKS}[n];
        Block accent=new Block[]{Blocks.AMETHYST_BLOCK,Blocks.PURPUR_BLOCK,Blocks.WEATHERED_CUT_COPPER,Blocks.MOSS_BLOCK}[n];
        int radius=arrival?4:n==0?6:3+random.nextInt(4);
        for(int i=-radius;i<=radius;i++)for(int j=-radius;j<=radius;j++){
            int d=i*i+j*j;if(d>radius*radius+1&&n!=2)continue;
            var base=center.add(i,-1,j);
            Sites.set(w,base,random.nextInt(6)==0?accent:block);
            if(n==0||arrival||n==2)for(int a=1;a<=(n==0?7:5);a++)Sites.set(w,base.up(a),Blocks.AIR);
            if(n==1)for(int h=1;h<=Math.max(1,4-d/5);h++)Sites.set(w,base.down(h),Blocks.END_STONE);
            if(Math.max(Math.abs(i),Math.abs(j))<3)continue;
            if(n==0&&random.nextInt(5)==0){
                int h=random.nextInt(5)+1;for(int a=1;a<=h;a++)Sites.set(w,base.up(a),accent);
                Sites.set(w,base.up(h+1),Blocks.SEA_LANTERN);
            }
            if(n==2&&(Math.abs(i)==radius||Math.abs(j)==radius)&&i*j!=0){
                int h=random.nextInt(6);for(int a=1;a<=h;a++)Sites.set(w,base.up(a),a%3==0?accent:block);
            }
            if(n==3&&Math.abs(i)==3&&Math.abs(j)==2){
                for(int a=1;a<5;a++)Sites.set(w,base.up(a),Blocks.DARK_OAK_LOG);
                Sites.set(w,base.up(5),Blocks.SHROOMLIGHT);
            }
        }
        Sites.set(w,center.down(),Blocks.SEA_LANTERN);
        if(!arrival&&random.nextInt(3)==0){
            Sites.set(w,center,Blocks.CHEST);Sites.set(w,center.up(),Blocks.AIR);
            if(w.getBlockEntity(center) instanceof ChestBlockEntity box){
                box.setStack(4,new ItemStack(Industry.item(SAMPLE[n]),3+random.nextInt(6)));
                box.setStack(13,new ItemStack(Industry.parts.get(28+n*8+random.nextInt(4))));
                box.markDirty();
            }
        }
    }
}
