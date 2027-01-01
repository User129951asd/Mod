package dev.chunkprogression;

import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.item.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryKey;

/** Invoked only in a disposable CI world. */
final class FactoryCheck {
    static void verify(MinecraftServer server,Data.Region region){
        if(!Boolean.getBoolean("cp.factoryCheck")||!"true".equals(System.getenv("CI"))||
           !server.getSavePath(WorldSavePath.ROOT).normalize().endsWith("smoke-10"))return;
        var w=server.getOverworld();var pos=new BlockPos((region.anchorX&~15)+8,305,(region.anchorZ&~15)+8);
        w.getChunk(pos.getX()>>4,pos.getZ()>>4);
        var test=new Data.Region();test.open.put(Data.key(pos.getX()>>4,pos.getZ()>>4),new Data.NaturalChunk());
        for(int i=0;i<7;i++)test.technology.add(i);
        Sites.set(w,pos.down(),Blocks.IRON_BLOCK);Sites.set(w,pos,Blocks.BARREL);
        var box=(BarrelBlockEntity)w.getBlockEntity(pos);
        for(var recipe:Workshop.recipes){
            if(recipe.input()==Items.AIR||recipe.output()==Items.AIR||recipe.head()==Blocks.AIR)throw new AssertionError("Unregistered recipe "+recipe);
            Sites.set(w,pos.up(),recipe.head());box.clear();
            box.setStack(0,new ItemStack(recipe.input(),recipe.needed()));
            var unit=new Workshop.Machine();unit.energy=120;
            String message=Workshop.run(w,pos,test,unit);
            if(!box.getStack(0).isEmpty()||!box.getStack(2).isOf(recipe.output())||box.getStack(2).getCount()!=recipe.yield()||unit.energy!=120-recipe.cost())
                throw new AssertionError("Production "+recipe+" : "+message);
        }
        var blocked=new Data.Region();var unit=new Workshop.Machine();unit.energy=80;
        if(!Workshop.run(w,pos,blocked,unit).equals("Вне сети")||unit.energy!=80)throw new AssertionError("Boundary bypass");
        box.clear();Sites.set(w,pos.up(),Blocks.AIR);Sites.set(w,pos,Blocks.AIR);Sites.set(w,pos.down(),Blocks.AIR);
        for(int n=0;n<4;n++){
            var world=server.getWorld(RegistryKey.of(RegistryKeys.WORLD,Relics.id(Frontiers.IDS.get(n))));
            if(world==null)throw new AssertionError("Missing world "+n);
            world.getChunk(0,0);Frontiers.decorate(world,0,0,n);
            if(Frontiers.index(Progression.id(world))!=n)throw new AssertionError("Dimension mismatch");
        }
        ChunkProgression.LOG.info("CP_FACTORY_PASS operations={} worlds=4",test.production);
    }
}
