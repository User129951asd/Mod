package dev.chunkprogression;
import java.util.*;
import net.minecraft.item.*;
import net.minecraft.block.*;
import net.minecraft.registry.*;
import net.minecraft.util.*;
import net.minecraft.entity.effect.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;
import net.minecraft.text.Text;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.registry.entry.RegistryEntry;

public final class Relics {
    public static final List<Item> items=new ArrayList<>(),collection=new ArrayList<>();
    public static Item scanner;
    public static final String[] COLLECTION_NAMES={"Пыльный компас","Сердце шахты","Осколок лунного стекла","Капля глубин","Перо пустоты","Тепловой предохранитель","Амулет находок","Капсула Веры"};
    public static final String[] COLLECTION_EFFECTS={"Скорость при беге","Спешка ниже Y=40","Ночное зрение ниже Y=40","Дыхание под водой","Плавное падение","Огнестойкость при возгорании","Удача","Регенерация при низком здоровье"};
    public static final List<Block> blocks=new ArrayList<>();
    public static final List<RegistryEntry<StatusEffect>> effects=List.of(StatusEffects.SPEED,StatusEffects.HASTE,StatusEffects.JUMP_BOOST,StatusEffects.NIGHT_VISION,StatusEffects.WATER_BREATHING,StatusEffects.REGENERATION,StatusEffects.RESISTANCE,StatusEffects.FIRE_RESISTANCE,StatusEffects.STRENGTH,StatusEffects.SLOW_FALLING,StatusEffects.ABSORPTION,StatusEffects.GLOWING,StatusEffects.DOLPHINS_GRACE,StatusEffects.LUCK,StatusEffects.INVISIBILITY,StatusEffects.HEALTH_BOOST,StatusEffects.SATURATION,StatusEffects.SLOWNESS,StatusEffects.LEVITATION,StatusEffects.CONDUIT_POWER);
    public static Identifier id(String path){return Identifier.of("chunkprogression",path);}
    public static String name(int i){return i<15?"material_"+i:i<35?"artifact_"+(i-15):i<45?"device_"+(i-35):i<60?"dose_"+(i-45):i<70?"tool_"+(i-60):i<100?"panel_"+(i-70):"file_"+(i-100);}
    public static final String[] DESCRIPTIONS={"Ускорение","Спешка","Прыгучесть","Ночное зрение","Подводное дыхание","Регенерация","Сопротивление","Огнестойкость","Сила","Замедленное падение","Поглощение","Подсветка врагов в радиусе 12 блоков","Грация дельфина","Удача","Невидимость","Дополнительное здоровье","Насыщение","Замедление врагов в радиусе 12 блоков","Подъём врагов в радиусе 12 блоков","Сила источника"};
    public static String describe(int i){
        if(i>=100)return "Прочитайте запись правой кнопкой мыши";
        if(i>=45)return DESCRIPTIONS[i-45]+" · расходуется";
        if(i>=35)return (i==35?"Подсчёт сигналов":i==44?"Переход в Эхо":DESCRIPTIONS[i-35])+" · изучите в архиве";
        return DESCRIPTIONS[i-15]+" · перезарядка 60 с";
    }
    static class Usable extends Item{
        final int index;
        Usable(int i,Settings settings){super(settings);index=i;}
        @Override public void appendTooltip(ItemStack stack,Item.TooltipContext context,List<Text> tooltip,net.minecraft.item.tooltip.TooltipType type){
            tooltip.add(Text.literal(describe(index)).formatted(Formatting.LIGHT_PURPLE));
        }
        @Override public TypedActionResult<ItemStack> use(World w,PlayerEntity player,Hand hand){
            ItemStack stack=player.getStackInHand(hand);
            if(player instanceof ServerPlayerEntity p&&ChunkProgression.engine!=null)
                ChunkProgression.engine.activate(p,index,stack);
            return TypedActionResult.success(stack,w.isClient);
        }
    }
    static class ExpeditionRelic extends Item {
        final int index;
        ExpeditionRelic(int i,Settings settings){super(settings);index=i;}
        @Override public void appendTooltip(ItemStack stack,Item.TooltipContext context,List<Text> tooltip,net.minecraft.item.tooltip.TooltipType type){
            tooltip.add(Text.literal(COLLECTION_EFFECTS[index]+" · пока в инвентаре").formatted(Formatting.AQUA));
            tooltip.add(Text.literal("Только тайники экспедиций").formatted(Formatting.GRAY));
        }
    }
    static class Scanner extends Item {
        Scanner(Settings settings){super(settings);}
        @Override public TypedActionResult<ItemStack> use(World w,PlayerEntity player,Hand hand){
            ItemStack stack=player.getStackInHand(hand);
            if(player instanceof ServerPlayerEntity p&&ChunkProgression.engine!=null)ChunkProgression.engine.scanAnomalies(p);
            return TypedActionResult.success(stack,w.isClient);
        }
        @Override public void appendTooltip(ItemStack stack,Item.TooltipContext context,List<Text> tooltip,net.minecraft.item.tooltip.TooltipType type){
            tooltip.add(Text.literal("ПКМ: ближайший сигнал и глубина").formatted(Formatting.AQUA));
        }
    }
    public static void init(){
        Industry.init();
        for(int i=0;i<150;i++){
            Item.Settings s=new Item.Settings();
            Identifier k=id(name(i));Item result;
            if(i>=70&&i<100){
                int glow=i%5==0?12:0;
                Block b=Registry.register(Registries.BLOCK,k,new Block(AbstractBlock.Settings.create().strength(2.5f,6f).luminance(state->glow)));
                blocks.add(b);result=new BlockItem(b,s);
            }else if(i>=60&&i<70){
                ToolMaterial m=i<65?ToolMaterials.DIAMOND:ToolMaterials.NETHERITE;
                result=switch(i%5){
                    case 0->new PickaxeItem(m,s.attributeModifiers(MiningToolItem.createAttributeModifiers(m,2,-2.6f)));
                    case 1->new AxeItem(m,s.attributeModifiers(MiningToolItem.createAttributeModifiers(m,6,-3f)));
                    case 2->new ShovelItem(m,s.attributeModifiers(MiningToolItem.createAttributeModifiers(m,2,-2.8f)));
                    case 3->new HoeItem(m,s.attributeModifiers(MiningToolItem.createAttributeModifiers(m,1,0)));
                    default->new SwordItem(m,s.attributeModifiers(SwordItem.createAttributeModifiers(m,4,-2.3f)));
                };
            }else if(i<15)result=new Item(s);
            else result=new Usable(i,s.maxCount(i<45?1:16).rarity(i<35?Rarity.EPIC:Rarity.UNCOMMON));
            items.add(Registry.register(Registries.ITEM,k,result));
        }
        for(int i=0;i<COLLECTION_NAMES.length;i++)collection.add(Registry.register(Registries.ITEM,id("expedition_relic_"+i),new ExpeditionRelic(i,new Item.Settings().maxCount(1).rarity(Rarity.EPIC))));
        scanner=Registry.register(Registries.ITEM,id("anomaly_scanner"),new Scanner(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));
        Registry.register(Registries.ITEM_GROUP,id("relics"),net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()
            .displayName(Text.literal("Chunk Progression")).icon(()->new ItemStack(items.get(15)))
            .entries((context,entries)->{items.forEach(entries::add);collection.forEach(entries::add);entries.add(scanner);Industry.parts.forEach(entries::add);Industry.ores.forEach(entries::add);}).build());
    }
}
