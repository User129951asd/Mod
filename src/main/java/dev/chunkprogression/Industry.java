package dev.chunkprogression;

import java.util.*;
import net.minecraft.block.*;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.inventory.Inventory;

/** One catalogue drives the handbook, the machines and the creative group. */
public final class Industry {
    public record Line(String title,String head,String raw,int units,String first,String second,String result,int output,int energy,int branch){}
    public static final String[] BRANCH={"Механика","Электрика","Химия","Оптика","Лаборатория","Резонанс","Стабилизация"};
    public static final int[] PARENT={-1,0,0,1,2,3,5};
    public static final int[] PRICE={0,3,5,9,11,17,27};
    public static final List<Line> LINES=List.of(
        new Line("Прокатный стан","anvil","iron_ingot",1,"Железная полоса","Стальная пластина","chain",3,3,0),
        new Line("Дробитель","grindstone","stone",3,"Каменная крошка","Минеральный порошок","sand",4,2,0),
        new Line("Синтезатор","amethyst_block","calcite",2,"Белый осадок","Кристаллическая паста","amethyst_shard",2,8,0),
        new Line("Лесопилка","stonecutter","oak_log",1,"Брус","Шпон","oak_planks",7,3,0),
        new Line("Прядильня","loom","white_wool",1,"Шерстяное волокно","Пряжа","string",4,3,0),
        new Line("Сушилка","smoker","kelp",5,"Вяленая ламинария","Морское топливо","dried_kelp_block",1,4,0),
        new Line("Кабельный стан","lightning_rod","copper_ingot",1,"Медная проволока","Обмотка","lightning_rod",1,5,1),
        new Line("Сборщик реле","observer","redstone",3,"Контакт","Реле","repeater",1,7,1),
        new Line("Магнитный сепаратор","iron_block","gravel",8,"Магнитный песок","Железный концентрат","iron_ingot",1,10,1),
        new Line("Зарядная станция","redstone_block","copper_block",1,"Анод","Заряженная ячейка","redstone_block",1,12,1),
        new Line("Экстрактор","cauldron","sugar_cane",4,"Сироп","Сахарный концентрат","sugar",8,4,2),
        new Line("Компостный барабан","composter","wheat_seeds",6,"Зелёная масса","Биогумус","bone_meal",5,4,2),
        new Line("Пиролизная камера","blast_furnace","bamboo",12,"Угольная пыль","Брикет","charcoal",3,5,2),
        new Line("Вулканизатор","magma_block","slime_ball",3,"Каучук","Уплотнитель","sticky_piston",1,9,2),
        new Line("Полировщик","quartz_block","glass",2,"Оптическая заготовка","Линза","spyglass",1,7,3),
        new Line("Фотометр","daylight_detector","glowstone_dust",2,"Люминофор","Световая панель","sea_lantern",1,8,3),
        new Line("Спектрометр","tinted_glass","lapis_lazuli",4,"Синий пигмент","Спектральное стекло","tinted_glass",4,9,3),
        new Line("Фокусировщик","prismarine","prismarine_shard",3,"Призма","Волновод","prismarine_crystals",5,11,3),
        new Line("Инкубатор","moss_block","brown_mushroom",1,"Мицелий в капсуле","Грибная культура","red_mushroom",2,6,4),
        new Line("Дистиллятор","brewing_stand","spider_eye",2,"Фильтрат","Фермент","fermented_spider_eye",2,9,4),
        new Line("Центрифуга","hopper","clay_ball",8,"Суспензия","Глинозём","quartz",4,9,4),
        new Line("Анализатор","lectern","paper",8,"Протокол","Сводка данных","book",4,12,4),
        new Line("Резонатор","note_block","sculk",4,"Эхо-пыль","Звуковая матрица","echo_shard",1,15,5),
        new Line("Инвертор","crying_obsidian","obsidian",1,"Тёмная пластина","Фазовая решётка","crying_obsidian",1,16,5),
        new Line("Фазовый коллектор","ender_chest","chorus_fruit",6,"Хорусный гель","Полевой узел","ender_pearl",2,18,5),
        new Line("Поглотитель","sculk_sensor","phantom_membrane",1,"Мембрана поля","Приёмник эха","sculk_sensor",1,20,5),
        new Line("Гравитационная камера","lodestone","end_stone",16,"Тяжёлый песок","Гравиядро","obsidian",4,20,6),
        new Line("Термостабилизатор","blue_ice","snow_block",8,"Хладагент","Криокапсула","packed_ice",2,18,6),
        new Line("Ячейка разлома","respawn_anchor","blaze_powder",8,"Плазма","Плазменное ядро","blaze_rod",4,21,6),
        new Line("Стабилизатор реальности","beacon","echo_shard",8,"Контур реальности","Стабильная сингулярность","nether_star",1,30,6));
    public static final List<Item> parts=new ArrayList<>();
    public static final List<Block> ores=new ArrayList<>();
    public static final String[] MINERALS={"Касситерит","Киноварь","Флюорит"};
    static void init(){
        for(int i=0;i<60;i++)parts.add(Registry.register(Registries.ITEM,Relics.id("part_"+i),new Item(new Item.Settings())));
        for(int i=0;i<3;i++){
            var id=Relics.id("seam_"+i);
            Block ore=Registry.register(Registries.BLOCK,id,new Block(AbstractBlock.Settings.create().strength(3f,6f).requiresTool()));
            ores.add(ore);Registry.register(Registries.ITEM,id,new BlockItem(ore,new Item.Settings()));
        }
    }
    static void deposit(ServerWorld w,int x,int z){
        if(!w.getRegistryKey().equals(net.minecraft.world.World.OVERWORLD))return;
        Random random=new Random(w.getSeed()^(x*98357481L+z*908132727L)^0x7962AF1L);
        if(random.nextInt(5)!=0)return;
        int mineral=random.nextInt(3);
        BlockPos center=new BlockPos(x*16+2+random.nextInt(12),28-24*mineral-random.nextInt(25),z*16+2+random.nextInt(12));
        for(int i=0;i<6;i++){
            var pos=i==0?center:center.add(random.nextInt(3)-1,random.nextInt(3)-1,random.nextInt(3)-1);
            var state=w.getBlockState(pos);
            if(state.isOf(Blocks.STONE)||state.isOf(Blocks.DEEPSLATE))w.setBlockState(pos,ores.get(mineral).getDefaultState(),2);
        }
    }
    static Item item(String name){return Registries.ITEM.get(Identifier.of("minecraft",name));}
    static Block head(Line line){return Registries.BLOCK.get(Identifier.of("minecraft",line.head));}
    static void recipes(List<Workshop.Process> list){
        for(int i=0;i<LINES.size();i++){
            Line l=LINES.get(i);Block h=head(l);Item a=parts.get(i*2),b=parts.get(i*2+1);
            list.add(new Workshop.Process(h,item(l.raw),l.units,a,1,l.energy));
            list.add(new Workshop.Process(h,a,1,b,1,l.energy));
            list.add(new Workshop.Process(h,b,1,item(l.result),l.output,l.energy));
        }
        for(int i=0;i<3;i++)list.add(new Workshop.Process(Blocks.GRINDSTONE,ores.get(i).asItem(),1,new Item[]{Items.IRON_INGOT,Items.REDSTONE,Items.AMETHYST_SHARD}[i],new int[]{3,12,8}[i],6));
    }
    static int branch(Block h){if(h==Blocks.PISTON)return 1;if(h==Blocks.SMITHING_TABLE)return 2;for(Line l:LINES)if(head(l)==h)return l.branch;return 0;}
    static boolean inside(ServerWorld w,Data.Region r,BlockPos p){return r.isOpen(p.getX()>>4,p.getZ()>>4)&&w.isChunkLoaded(p);}
    static void route(ServerWorld w,Data.Region r,BlockPos p,Workshop.Machine m,BarrelBlockEntity barrel){
        for(var dir:net.minecraft.util.math.Direction.Type.HORIZONTAL){
            BlockPos at=p.offset(dir);
            if(!inside(w,r,at))continue;
            Block wire=w.getBlockState(at).getBlock();
            if(wire!=Blocks.CHAIN&&wire!=Blocks.LIGHTNING_ROD)continue;
            for(int n=2;n<=17;n++){
                at=p.offset(dir,n);if(!inside(w,r,at))break;
                if(w.getBlockState(at).isOf(wire))continue;
                var other=r.workshops.get(at.asLong());
                if(wire==Blocks.LIGHTNING_ROD){
                    if(other!=null&&m.energy>other.energy+2){
                        int send=Math.min(12,(m.energy-other.energy)/2);m.energy-=send;other.energy+=send;
                    }
                }else if(w.getBlockEntity(at) instanceof BarrelBlockEntity target){
                    if(dir==net.minecraft.util.math.Direction.EAST||dir==net.minecraft.util.math.Direction.SOUTH)move(barrel,target,2,other!=null);
                    else if(other==null)move(target,barrel,0,true);
                }
                break;
            }
        }
    }
    private static void move(Inventory src,Inventory dst,int from,boolean firstOnly){
        for(int i=from;i<src.size();i++){
            ItemStack in=src.getStack(i);if(in.isEmpty())continue;
            for(int j=0;j<(firstOnly?1:dst.size());j++){
                ItemStack out=dst.getStack(j);
                if(!out.isEmpty()&&(!ItemStack.areItemsAndComponentsEqual(in,out)||out.getCount()>=out.getMaxCount()))continue;
                int amount=Math.min(8,Math.min(in.getCount(),in.getMaxCount()-out.getCount()));
                if(out.isEmpty())dst.setStack(j,in.split(amount));else{out.increment(amount);in.decrement(amount);}
                src.markDirty();dst.markDirty();return;
            }
        }
    }
}
