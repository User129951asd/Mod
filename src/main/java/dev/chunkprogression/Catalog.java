package dev.chunkprogression;

import java.util.*;
import static dev.chunkprogression.Data.*;

/** Main progression and shop are data-driven; no Minecraft lookups at class initialization. */
public final class Catalog {
    public record Spec(String kind,String target,int amount){}
    public record Offer(String department,int departmentLevel,String item,int level,int count,int price){}
    private static Spec s(String kind,String target,int n){return new Spec(kind,target,n);}
    private static Spec w(int n){return s("walk","",n);}
    private static Spec j(int n){return s("jump","",n);}
    private static Spec c(String id,int n){return s("craft","minecraft:"+id,n);}
    private static Spec a(String id,int n){return s("acquire","minecraft:"+id,n);}
    private static Spec b(String id,int n){return s("mine","minecraft:"+id,n);}
    private static Spec k(String id,int n){return s("kill","minecraft:"+id,n);}
    private static Spec d(String id){return s("dimension","minecraft:"+id,1);}
    public static final List<Spec> MAIN=List.of(
        // 1-10: actions that don't require a particular biome.
        w(25),j(12),s("sneak","",10),w(80),j(30),s("sneak","",24),w(150),j(60),s("sneak","",45),w(250),
        // 11-20: universally available basic survival tasks.
        a("crafting_table",1),c("stick",8),c("wooden_pickaxe",1),a("cobblestone",16),c("stone_pickaxe",1),a("cobblestone",32),c("furnace",1),c("stone_axe",1),w(500),a("torch",16),
        // 21-30: early equipment, stockpiles, basic travel.
        a("dirt",32),a("coal",8),c("chest",1),c("stone_shovel",1),a("cobblestone",64),c("stone_sword",1),c("ladder",12),a("bread",3),w(800),a("iron_ingot",3),
        // 31-40: mining, agriculture, early metals.
        b("stone",96),a("copper_ingot",12),a("wheat",12),c("iron_pickaxe",1),a("redstone",24),a("iron_ingot",12),a("glass",32),k("zombie",5),a("lapis_lazuli",20),c("bucket",2),
        // 41-50: specialization and rare materials.
        a("gold_ingot",12),b("deepslate",128),a("diamond",3),c("shield",1),k("skeleton",8),a("emerald",5),a("amethyst_shard",12),c("iron_chestplate",1),a("obsidian",10),d("the_nether"),
        // 51-60: nether progression.
        b("netherrack",192),a("quartz",32),a("glowstone_dust",24),a("soul_sand",16),a("nether_wart",8),a("blaze_rod",3),c("brewing_stand",1),a("magma_cream",12),a("ender_pearl",6),c("ender_eye",6),
        // 61-70: advanced overworld and nether.
        a("diamond",8),c("diamond_pickaxe",1),a("crying_obsidian",12),k("creeper",12),a("prismarine_shard",16),a("ancient_debris",2),a("gold_ingot",32),c("enchanting_table",1),a("experience_bottle",12),a("ender_pearl",12),
        // 71-80: preparation and exploration of the End.
        c("ender_eye",12),a("diamond",12),a("obsidian",32),a("blaze_rod",12),d("the_end"),b("end_stone",192),k("enderman",15),a("chorus_fruit",24),a("ender_pearl",24),a("dragon_breath",4),
        // 81-90: mastery and deep exploration.
        a("shulker_shell",4),c("shulker_box",1),a("ancient_debris",8),a("netherite_scrap",8),c("netherite_ingot",2),a("echo_shard",4),a("heart_of_the_sea",1),a("nautilus_shell",8),c("conduit",1),a("totem_of_undying",2),
        // 91-100: late game milestones.
        b("obsidian",64),a("diamond",32),a("emerald",64),a("nether_star",1),c("beacon",1),a("elytra",1),a("shulker_shell",16),a("netherite_ingot",4),w(10000),a("dragon_egg",1)
    );

    public static Quest main(int index,Config config){
        if(index<0||index>=MAIN.size())return null;
        Spec spec=MAIN.get(index);
        return new Quest(spec.kind,spec.target,spec.amount,config.mainXp+index*9,config.mainCoins+index*7);
    }
    private static Offer o(String department,int dl,String item,int level,int count,int price){return new Offer(department,dl,"minecraft:"+item,level,count,price);}
    public static final List<Offer> SHOP=List.of(
        o("Выживание",1,"oak_log",1,8,25),o("Выживание",1,"dirt",1,16,12),o("Выживание",1,"cobblestone",2,32,20),o("Выживание",1,"oak_sapling",2,2,18),o("Выживание",1,"bread",3,6,22),o("Выживание",1,"coal",4,8,28),o("Выживание",1,"torch",4,16,20),o("Выживание",1,"wheat",5,12,35),o("Выживание",1,"sand",6,16,35),o("Выживание",1,"glass",7,16,48),
        o("Ресурсы",8,"copper_ingot",8,6,45),o("Ресурсы",8,"iron_ingot",9,3,65),o("Ресурсы",8,"redstone",10,12,65),o("Ресурсы",8,"lapis_lazuli",11,10,65),o("Ресурсы",8,"gold_ingot",13,4,100),o("Ресурсы",8,"amethyst_shard",14,6,80),o("Ресурсы",8,"emerald",15,2,110),o("Ресурсы",8,"diamond",18,1,145),o("Ресурсы",8,"obsidian",20,4,115),
        o("Незер",21,"quartz",21,16,100),o("Незер",21,"glowstone_dust",22,8,105),o("Незер",21,"soul_sand",23,8,80),o("Незер",21,"nether_wart",24,4,100),o("Незер",21,"magma_cream",25,4,120),o("Незер",21,"blaze_rod",26,2,150),o("Незер",21,"ender_pearl",28,2,150),o("Незер",21,"crying_obsidian",30,4,160),o("Незер",21,"ancient_debris",35,1,300),
        o("Редкости",31,"prismarine_shard",31,8,130),o("Редкости",31,"experience_bottle",32,4,130),o("Редкости",31,"chorus_fruit",35,8,120),o("Редкости",31,"dragon_breath",40,2,250),o("Редкости",31,"shulker_shell",42,2,280),o("Редкости",31,"netherite_scrap",45,2,480),o("Редкости",31,"echo_shard",48,2,360),o("Редкости",31,"heart_of_the_sea",50,1,480),o("Редкости",31,"nautilus_shell",50,2,180),
        o("Легенды",51,"totem_of_undying",51,1,550),o("Легенды",51,"nether_star",55,1,800),o("Легенды",51,"elytra",60,1,1500),o("Легенды",51,"netherite_ingot",65,1,900),o("Легенды",51,"dragon_egg",75,1,1800)
    );
}
