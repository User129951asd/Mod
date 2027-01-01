package dev.chunkprogression;

import net.minecraft.block.*;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.item.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import java.util.*;

/** The barrel inventory is the only source and destination. No background chunk loading. */
final class Workshop {
    record Process(Block head, Item input,int needed,Item output,int yield,int cost){}
    static final List<Process> recipes=new ArrayList<>(List.of(
        new Process(Blocks.GRINDSTONE,Items.RAW_IRON,1,Items.IRON_NUGGET,12,12),
        new Process(Blocks.GRINDSTONE,Items.RAW_GOLD,1,Items.GOLD_NUGGET,12,12),
        new Process(Blocks.GRINDSTONE,Items.GRAVEL,1,Items.FLINT,1,4),
        new Process(Blocks.GRINDSTONE,Items.COBBLESTONE,1,Items.GRAVEL,1,2),
        new Process(Blocks.ANVIL,Items.IRON_NUGGET,9,Items.IRON_INGOT,1,3),
        new Process(Blocks.ANVIL,Items.GOLD_NUGGET,9,Items.GOLD_INGOT,1,3),
        new Process(Blocks.ANVIL,Items.COAL,8,Items.COAL_BLOCK,1,8),
        new Process(Blocks.AMETHYST_BLOCK,Items.AMETHYST_SHARD,4,Items.ECHO_SHARD,1,60),
        new Process(Blocks.AMETHYST_BLOCK,Items.ROTTEN_FLESH,4,Items.LEATHER,1,16),
        new Process(Blocks.AMETHYST_BLOCK,Items.SAND,4,Items.QUARTZ,1,12)));
    static {Industry.recipes(recipes);}
    static boolean head(Block block){return block==Blocks.PISTON||block==Blocks.SMITHING_TABLE||recipes.stream().anyMatch(r->r.head==block);}
    static String run(ServerWorld world,BlockPos p,Data.Region region,Machine machine){
        if(!region.isOpen(p.getX()>>4,p.getZ()>>4)||!world.isChunkLoaded(p))return "Вне сети";
        if(!(world.getBlockEntity(p) instanceof BarrelBlockEntity barrel))return "Нет бочки";
        Block generator=world.getBlockState(p.down()).getBlock(),head=world.getBlockState(p.up()).getBlock();
        if(!head(head))return "Нет рабочего блока";
        int branch=Industry.branch(head);
        if(branch!=0&&!region.technology.contains(branch))return "Нужно исследование: "+Industry.BRANCH[branch];
        if(generator!=Blocks.REDSTONE_BLOCK&&head!=Blocks.REDSTONE_BLOCK&&world.isReceivingRedstonePower(p))return "Пауза по сигналу";
        Industry.route(world,region,p,machine,barrel);
        if(machine.fault)return "Перегрузка: снимите блок красного камня и нажмите факелом";
        if(generator==Blocks.REDSTONE_BLOCK){
            if(machine.energy>90&&world.getPlayers().stream().anyMatch(player->player.getBlockPos().getSquaredDistance(p)<=256&&ChunkProgression.engine.surgeProtection(player)))machine.energy=90;
            if(machine.energy>90){machine.fault=true;machine.energy=0;return "Перегрузка";}
            machine.energy+=30;
        }else
        if(generator==Blocks.COPPER_BLOCK){
            if(world.isDay()&&!world.isRaining()&&world.isSkyVisible(p.up(2)))machine.energy=Math.min(120,machine.energy+(world.getPlayers().stream().anyMatch(player->player.getBlockPos().getSquaredDistance(p)<=256&&ChunkProgression.engine.engineer(player))?4:2));
        }else if(generator==Blocks.FURNACE){
            ItemStack fuel=barrel.getStack(1);
            if(machine.energy<=60&&(fuel.isOf(Items.COAL)||fuel.isOf(Items.CHARCOAL))){
                fuel.decrement(1);machine.energy+=60;barrel.markDirty();
            }
        }else if(generator!=Blocks.IRON_BLOCK)return "Нужна печь, медь, железо или блок красного камня";
        ItemStack input=barrel.getStack(0);
        if(head==Blocks.PISTON)return drill(world,p,region,machine,barrel);
        if(head==Blocks.SMITHING_TABLE){
            if(!input.isDamaged())return "Нужен повреждённый инструмент";
            if(machine.energy<30)return "Нужно 30 Э";
            for(int i=2;i<barrel.size();i++)if(barrel.getStack(i).isOf(Items.IRON_INGOT)){
                barrel.getStack(i).decrement(1);input.setDamage(Math.max(0,input.getDamage()-100));
                machine.energy-=30;machine.cycles++;region.production++;barrel.markDirty();return "Ремонт +100";
            }
            return "Положите слиток железа в выходной отсек";
        }
        for(Process r:recipes)if(r.head==head&&input.isOf(r.input)&&input.getCount()>=r.needed){
            if(machine.energy<r.cost)return "Мало энергии";
            for(int i=2;i<barrel.size();i++){
                ItemStack stack=barrel.getStack(i),result=new ItemStack(r.output,r.yield);
                if(!stack.isEmpty()&&(!ItemStack.areItemsAndComponentsEqual(stack,result)||stack.getCount()+r.yield>stack.getMaxCount()))continue;
                input.decrement(r.needed);machine.energy-=r.cost;machine.cycles++;region.production++;region.products.add(net.minecraft.registry.Registries.ITEM.getId(r.output).toString());
                if(stack.isEmpty())barrel.setStack(i,result);else stack.increment(r.yield);
                barrel.markDirty();return "Производство";
            }
            return "Освободите выход";
        }
        return "Проверьте сырьё в первой ячейке";
    }
    private static String drill(ServerWorld w,BlockPos p,Data.Region r,Machine m,BarrelBlockEntity box){
        if(m.energy<18)return "Нужно 18 Э";
        if(!box.getStack(0).isOf(Items.DIAMOND_PICKAXE))return "Нужна алмазная кирка в первой ячейке";
        var tool=box.getStack(0);
        if(tool.getDamage()>=tool.getMaxDamage()-1)return "Отремонтируйте кирку";
        for(int i=0;i<64;i++){
            int step=m.cursor,depth=step/9+3;
            if(p.getY()-depth<=w.getBottomY())return "Достигнуто дно";
            BlockPos target=p.add(step%3-1,-depth,step/3%3-1);
            if(!Industry.inside(w,r,target)){m.cursor++;continue;}
            var natural=r.open.get(Data.key(target.getX()>>4,target.getZ()>>4));
            if(!natural.natural(target.getX(),target.getY(),target.getZ())){m.cursor++;continue;}
            var state=w.getBlockState(target);
            if(state.hasBlockEntity()||!state.getFluidState().isEmpty()||!tool.isSuitableFor(state)||state.getHardness(w,target)<0){m.cursor++;continue;}
            var drops=Block.getDroppedStacks(state,w,target,null,null,tool);
            if(drops.isEmpty()){m.cursor++;continue;}
            int empty=0;for(int slot=2;slot<box.size();slot++)if(box.getStack(slot).isEmpty())empty++;
            if(empty<drops.size())return "Освободите выход";
            if(!w.setBlockState(target,Blocks.AIR.getDefaultState(),3))return "Добыча запрещена";
            for(ItemStack drop:drops)for(int slot=2;slot<box.size();slot++){
                var stack=box.getStack(slot);
                if(stack.isEmpty()){box.setStack(slot,drop);break;}
                if(ItemStack.areItemsAndComponentsEqual(stack,drop)&&stack.getCount()+drop.getCount()<=stack.getMaxCount()){stack.increment(drop.getCount());break;}
            }
            tool.setDamage(tool.getDamage()+1);m.energy-=18;m.cycles++;m.cursor++;r.production++;box.markDirty();return "Бурение Y="+target.getY();
        }
        return "Поиск пласта";
    }
    static class Machine {int cursor;boolean fault;int energy;long cycles;String status="Запуск";}
}
