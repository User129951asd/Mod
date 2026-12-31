package dev.chunkprogression;

import java.util.*;

/** Chooses a varied, feasible set of three tasks without repeating recent objectives. */
public final class DailyTasks {
    private DailyTasks(){}
    public static String key(Data.Quest q){return q.kind+"|"+q.target;}
    public static int amount(Random random,int min,int max){return min+random.nextInt(Math.max(1,max-min+1));}
    public static List<Data.Quest> select(List<Data.Quest> choices,List<String> recent,Random random){
        List<Data.Quest> pool=new ArrayList<>(choices),result=new ArrayList<>();
        Collections.shuffle(pool,random);
        Set<String> groups=new HashSet<>(),keys=new HashSet<>();
        // Prefer fresh objectives, then distinct activities, then safe fallback tasks.
        for(int pass=0;pass<4&&result.size()<3;pass++){
            for(Data.Quest q:pool){
                String key=key(q);
                String group=q.kind.equals("excavate")?"mine":q.kind.equals("walk")||q.kind.equals("sprint")||q.kind.equals("sneakwalk")?"movement":q.kind;
                if(keys.contains(key)||(pass<2&&recent.contains(key))||(pass%2==0&&groups.contains(group)))continue;
                result.add(q);keys.add(key);groups.add(group);
                if(result.size()==3)break;
            }
        }
        return result;
    }
    public static void remember(List<String> recent,List<Data.Quest> selected){
        for(Data.Quest q:selected){recent.remove(key(q));recent.add(key(q));}
        while(recent.size()>9)recent.removeFirst();
    }
    /** Each recipe describes the input budget and output batch size. */
    public record Recipe(String result,int input,int output,int max){}
    public static final List<Recipe> WOOD=List.of(
        new Recipe("stick",2,4,40),new Recipe("chest",8,1,4),new Recipe("ladder",4,3,18),
        new Recipe("crafting_table",4,1,3),new Recipe("bowl",3,4,16),
        new Recipe("wooden_pickaxe",5,1,2),new Recipe("wooden_axe",5,1,2),
        new Recipe("wooden_shovel",3,1,2),new Recipe("wooden_hoe",4,1,2),
        new Recipe("wooden_sword",3,1,2),new Recipe("barrel",9,1,3));
    public static final List<Recipe> SPECIES=List.of(
        new Recipe("planks",1,4,64),new Recipe("fence",6,3,24),new Recipe("door",6,3,12),
        new Recipe("trapdoor",6,2,10),new Recipe("slab",3,6,36),new Recipe("stairs",6,4,24),
        new Recipe("boat",5,1,2),new Recipe("sign",8,3,12),new Recipe("button",1,1,12),
        new Recipe("pressure_plate",2,1,8));
    public static final List<Recipe> STONE=List.of(
        new Recipe("furnace",8,1,3),new Recipe("cobblestone_wall",6,6,30),
        new Recipe("cobblestone_stairs",6,4,24),new Recipe("cobblestone_slab",3,6,36));
    public static int craftAmount(Recipe recipe,int available,Random random){
        int batches=Math.min(available/recipe.input(),recipe.max()/recipe.output());
        return batches<=0?0:amount(random,1,batches)*recipe.output();
    }
}
