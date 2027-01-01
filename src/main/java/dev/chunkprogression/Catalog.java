package dev.chunkprogression;

import java.util.*;
import static dev.chunkprogression.Data.*;

/** Main progression and shop. Only the first three primary quests use movement. */
public final class Catalog {
    public static final int SHOP_LEVEL=3;
    public record Spec(String kind,String target,int amount){}
    public record Offer(String department,int departmentLevel,String item,int level,int count,int price){}
    private static Spec s(String kind,String target,int n){return new Spec(kind,target,n);}
    private static Spec w(int n){return s("walk","",n);}
    private static Spec j(int n){return s("jump","",n);}
    private static Spec c(String id,int n){return s("craft","minecraft:"+id,n);}
    private static Spec a(String id,int n){return s("acquire","minecraft:"+id,n);}
    private static Spec b(String id,int n){return s("mine","minecraft:"+id,n);}
    private static Spec k(String id,int n){return s("kill","minecraft:"+id,n);}
    private static Spec p(String id,int n){return s("place","minecraft:"+id,n);}
    private static Spec d(String id){return s("dimension","minecraft:"+id,1);}
    public static final List<Spec> MAIN=List.of(
        // 1-10: starting survival, no rare biome or purchased items required.
        s("sprint","",50),j(20),s("sneak","",20),c("crafting_table",1),c("wooden_pickaxe",1),b("stone",8),c("furnace",1),c("stone_pickaxe",1),a("charcoal",2),c("torch",8),
        // 11-20: basic construction and stockpiles.
        c("stone_axe",1),c("chest",1),p("cobblestone",12),c("ladder",9),s("below","40",1),a("apple",1),c("campfire",1),a("iron_ingot",2),c("stone_bricks",12),c("shield",1),
        // 21-30: tools, farming and the first serious expeditions.
        a("iron_ingot",6),c("shears",1),c("bucket",1),c("iron_pickaxe",1),c("compass",1),a("copper_ingot",16),s("biomes","",2),c("bread",8),s("fish","",3),c("iron_chestplate",1),
        // 31-40: agriculture, combat and mining.
        s("height","110",1),s("breed","",4),a("redstone",32),c("lightning_rod",3),s("below","-30",1),a("gold_ingot",16),c("anvil",1),s("fish","",12),s("biomes","",3),a("diamond",5),
        // 41-50: enchantment, rare resources and journey to the Nether.
        c("diamond_pickaxe",1),a("obsidian",14),c("enchanting_table",1),s("enchant","",4),a("bookshelf",12),c("copper_block",4),a("emerald",8),s("trade","",5),c("diamond_sword",1),d("the_nether"),
        // 51-60: exploration of the Nether and brewing.
        b("netherrack",256),a("quartz",48),a("glowstone_dust",32),a("soul_sand",24),a("nether_wart",16),a("basalt",32),c("brewing_stand",1),a("magma_cream",16),a("ender_pearl",8),c("ender_eye",8),
        // 61-70: advanced combat, enchanting and ancient materials.
        a("blackstone",48),a("crying_obsidian",16),a("prismarine_shard",24),a("ancient_debris",4),s("biomes","",4),s("enchant","",10),a("diamond",12),a("gilded_blackstone",4),s("trade","",15),c("ender_chest",2),
        // 71-80: prepare a portal and explore the End.
        a("blaze_rod",20),c("ender_eye",12),s("height","180",1),c("diamond_chestplate",1),d("the_end"),b("end_stone",256),a("purpur_block",24),a("chorus_fruit",32),a("dragon_breath",8),a("end_rod",12),
        // 81-90: technology, end cities, ancient cities and underwater ruins.
        a("shulker_shell",8),c("shulker_box",2),a("ancient_debris",12),a("netherite_scrap",12),c("netherite_ingot",3),a("echo_shard",8),a("heart_of_the_sea",1),a("nautilus_shell",12),c("conduit",1),a("totem_of_undying",3),
        // 91-100: final mastery.
        b("obsidian",64),s("biomes","",5),s("height","260",1),a("netherite_block",1),c("beacon",1),a("elytra",1),c("respawn_anchor",2),a("netherite_ingot",8),s("enchant","",25),a("dragon_egg",1)
    );
    public static Quest main(int index,Config config){
        if(index<0||index>=MAIN.size())return null;
        Spec spec=MAIN.get(index);
        int xp=config.mainXp+(index<10?index*3:index<30?30+(index-10)*4:115+(index-30)*5);
        int coins=config.mainCoins+(index<10?index*2:index<30?20+(index-10)*2:60+(index-30)*2);
        return new Quest(spec.kind,spec.target,spec.amount,Math.max(1,xp),Math.max(1,coins));
    }
    private static final Set<String> LEGENDARY=Set.of("netherite_block","dragon_egg","elytra","beacon","nether_star","enchanted_golden_apple","netherite_ingot");
    private static final Set<String> EPIC=Set.of("diamond_block","emerald_block","ancient_debris","diamond","shulker_shell","totem_of_undying","netherite_scrap","heart_of_the_sea","crying_obsidian","echo_shard","conduit");
    private static final Set<String> RARE=Set.of("gold_block","iron_block","lapis_block","redstone_block","obsidian","gold_ingot","iron_ingot","ender_pearl","blaze_rod","golden_apple","amethyst_block");
    public static int rewardTier(String path,int vanillaTier){
        return path.equals("bedrock")||path.equals("barrier")||LEGENDARY.contains(path)?3:path.endsWith("_spawn_egg")||EPIC.contains(path)?2:RARE.contains(path)?1:Math.max(0,Math.min(3,vanillaTier));
    }
    public static boolean rewardIdAllowed(String path){
        return !path.contains("command_block")&&!path.contains("structure_block")&&!path.contains("structure_void")&&!path.contains("jigsaw")&&!path.equals("light")&&!path.equals("debug_stick")&&!path.equals("knowledge_book")&&!path.equals("end_portal_frame")&&!path.equals("reinforced_deepslate")&&!path.equals("spawner")&&!path.equals("trial_spawner")&&!path.equals("vault")&&!path.equals("budding_amethyst");
    }
    private static Offer o(String department,int dl,String item,int level,int count,int price){return new Offer(department,dl,"minecraft:"+item,level,count,price);}
    // Emergency rations accessible from day one, never a substitute for farming.
    public static final List<Offer> SHOP=List.of(
        o("Еда",3,"bread",3,4,12),o("Еда",3,"apple",3,4,14),
        o("Еда",3,"baked_potato",3,4,15),o("Еда",3,"cooked_cod",3,4,19),
        o("Еда",3,"cooked_chicken",3,4,23),o("Еда",3,"cooked_salmon",5,4,25),
        o("Еда",3,"cooked_beef",5,4,30),o("Еда",3,"cooked_porkchop",5,4,30),
        o("Еда",3,"cooked_mutton",5,4,28),o("Еда",3,"pumpkin_pie",8,4,35),
        o("Еда",3,"cookie",3,8,16),o("Еда",3,"golden_carrot",12,4,60),
        o("Ферма",3,"bone_meal",3,8,18),o("Ферма",3,"sugar_cane",3,3,20)
    );
}
