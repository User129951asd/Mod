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
        if(test.production!=103)throw new AssertionError("Missing recipes");
        var feed=new Workshop.Machine();feed.energy=100;
        var receiver=new Workshop.Machine();var end=pos.east(2);
        test.workshops.put(end.asLong(),receiver);
        box.clear();Sites.set(w,end,Blocks.BARREL);Sites.set(w,pos.east(),Blocks.LIGHTNING_ROD);
        Industry.route(w,test,pos,feed,box);
        if(feed.energy!=88||receiver.energy!=12)throw new AssertionError("Energy transfer");
        Sites.set(w,pos.east(),Blocks.CHAIN);
        box.setStack(2,new ItemStack(Items.GRAVEL,10));
        Industry.route(w,test,pos,feed,box);
        var dest=(BarrelBlockEntity)w.getBlockEntity(end);
        if(box.getStack(2).getCount()!=2||!dest.getStack(0).isOf(Items.GRAVEL)||dest.getStack(0).getCount()!=8)throw new AssertionError("Conveyor");
        dest.clear();Sites.set(w,end,Blocks.AIR);Sites.set(w,pos.east(),Blocks.AIR);
        var edge=pos.west(8);
        var outside=edge.add(-1,-3,-1);var placed=outside.east();var rock=placed.east();
        w.getChunk(outside.getX()>>4,outside.getZ()>>4);
        var neighbor=Data.key(outside.getX()>>4,outside.getZ()>>4);
        if(w.setBlockState(outside,Blocks.STONE.getDefaultState(),2))throw new AssertionError("Closed area accepted placement");
        region.open.put(neighbor,new Data.NaturalChunk());
        try { Sites.set(w,outside,Blocks.STONE); } finally { region.open.remove(neighbor); }
        for(var b:java.util.List.of(rock,placed))Sites.set(w,b,Blocks.STONE);
        if(!w.getBlockState(outside).isOf(Blocks.STONE))throw new AssertionError("No control stone");
        Sites.set(w,edge.down(),Blocks.IRON_BLOCK);Sites.set(w,edge,Blocks.BARREL);Sites.set(w,edge.up(),Blocks.PISTON);
        var drillBox=(BarrelBlockEntity)w.getBlockEntity(edge);
        var tool=new ItemStack(Items.DIAMOND_PICKAXE);drillBox.setStack(0,tool);
        var layer=test.open.values().iterator().next();
        layer.bits().set(layer.index(rock.getX(),rock.getY(),rock.getZ()));
        var rig=new Workshop.Machine();rig.energy=100;
        String report=Workshop.run(w,edge,test,rig);
        if(!w.getBlockState(rock).isAir()||!w.getBlockState(placed).isOf(Blocks.STONE)||!w.getBlockState(outside).isOf(Blocks.STONE)
            ||tool.getDamage()!=1||!drillBox.getStack(2).isOf(Items.COBBLESTONE)||rig.energy!=82)throw new AssertionError("Edge drill "+report+" states "+w.getBlockState(rock)+w.getBlockState(placed)+w.getBlockState(outside)+" tool="+tool.getDamage()+" output="+drillBox.getStack(2)+" E="+rig.energy);
        tool.setDamage(tool.getMaxDamage()-1);
        Workshop.run(w,edge,test,rig);
        if(rig.energy!=82||rig.cursor!=3)throw new AssertionError("Tool conservation");
        Sites.set(w,edge.up(),Blocks.SMITHING_TABLE);
        drillBox.setStack(3,new ItemStack(Items.IRON_INGOT));Workshop.run(w,edge,test,rig);
        if(tool.getDamage()!=tool.getMaxDamage()-101||rig.energy!=52||!drillBox.getStack(3).isEmpty())throw new AssertionError("Repair");
        drillBox.clear();
        for(var b:java.util.List.of(edge.up(),edge,edge.down(),placed))Sites.set(w,b,Blocks.AIR);
        var blocked=new Data.Region();var unit=new Workshop.Machine();unit.energy=80;
        if(!Workshop.run(w,pos,blocked,unit).equals("Вне сети")||unit.energy!=80)throw new AssertionError("Boundary bypass");
        box.clear();Sites.set(w,pos.up(),Blocks.AIR);Sites.set(w,pos,Blocks.AIR);Sites.set(w,pos.down(),Blocks.AIR);
        for(int n=0;n<4;n++){
            var world=server.getWorld(RegistryKey.of(RegistryKeys.WORLD,Relics.id(Frontiers.IDS.get(n))));
            if(world==null)throw new AssertionError("Missing world "+n);
            world.getChunk(0,0);Frontiers.decorate(world,0,0,n);
            if(Frontiers.index(Progression.id(world))!=n)throw new AssertionError("Dimension mismatch");
        }
        ChunkProgression.LOG.info("CP_FACTORY_PASS operations={} worlds=4 drill=ok repair=ok network=ok",Workshop.recipes.size());
    }
}
