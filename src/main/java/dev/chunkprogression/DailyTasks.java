package dev.chunkprogression;

import java.util.*;

/** Chooses a varied, feasible set of three tasks without repeating recent objectives. */
public final class DailyTasks {
    private DailyTasks(){}
    public static String key(Data.Quest q){return q.kind+"|"+q.target;}
    public static int amount(Random random,int min,int max){return min+random.nextInt(Math.max(1,max-min+1));}
    public static boolean combat(Data.Quest q){return q!=null&&(q.kind.equals("kill")||q.kind.equals("hunt"));}
    public static int difficulty(Data.Quest q){
        return switch(q.kind){
            case "walk","sprint","swim" -> q.amount<=100?1:2;
            case "mine","place","excavate","craft" -> q.amount<=12?1:2;
            case "chunks","fish","eat","climb","acquire","biomes","smelt" -> q.amount<=3?1:2;
            default -> 1;
        };
    }
    public static String group(Data.Quest q){
        return switch(q.kind){case "excavate","mine"->"mining";case "walk","sprint","sneakwalk","jump","climb","swim","chunks","biomes"->"exploration";case "craft","smelt"->"crafting";default->q.kind;};
    }
    public static List<Data.Quest> select(List<Data.Quest> choices,List<String> recent,Random random){
        return select(choices,recent,random,3);
    }
    public static List<Data.Quest> select(List<Data.Quest> choices,List<String> recent,Random random,int limit){
        List<Data.Quest> pool=new ArrayList<>(choices.stream().filter(q->!combat(q)).toList()),result=new ArrayList<>();
        Collections.shuffle(pool,random);
        Set<String> groups=new HashSet<>(),keys=new HashSet<>();
        // One easy, one medium and a freely selected third task. Prefer different activities.
        for(int slot=0;slot<limit;slot++){
            int wanted=slot==0?1:slot==1?2:0;Data.Quest picked=null;
            for(int pass=0;pass<8&&picked==null;pass++)for(Data.Quest q:pool){
                String key=key(q),group=group(q);
                if(keys.contains(key)||(pass<4&&wanted!=0&&difficulty(q)!=wanted)||(pass%4<2&&recent.contains(key))||(pass%2==0&&groups.contains(group)))continue;
                picked=q;break;
            }
            if(picked==null)break;
            picked.difficulty=difficulty(picked);result.add(picked);keys.add(key(picked));groups.add(group(picked));
        }
        return result;
    }
    public static void remember(List<String> recent,List<Data.Quest> selected){
        for(Data.Quest q:selected){recent.remove(key(q));recent.add(key(q));}
        while(recent.size()>15)recent.removeFirst();
    }
    /** One special contract on every third sunrise (days 3, 6, 9...). */
    public static boolean challengeDay(long day){return day>0&&Math.floorMod(day,3)==0;}
    public static Data.Quest challenge(List<Data.Quest> choices,String previous,Random random,int level){
        List<Data.Quest> candidates=new ArrayList<>();
        for(Data.Quest q:choices){
            // Choose achievable quantities, not a multiplication of scarce items.
            if(!Set.of("walk","sprint","jump","climb","swim","place","eat","craft","mine","fish","breed","excavate","smelt","chunks").contains(q.kind))continue;
            if(key(q).equals(previous))continue;
            int amount=q.amount;
            if(q.kind.equals("walk"))amount=amount(random,900,1800);
            else if(q.kind.equals("sprint"))amount=amount(random,600,1100);
            else if(q.kind.equals("mine")&&amount<96||q.kind.equals("craft")&&amount<48||q.kind.equals("place")&&amount<48||q.kind.equals("climb")&&amount<120||q.kind.equals("swim")&&amount<180||q.kind.equals("fish")&&amount<10||q.kind.equals("chunks")&&amount<8||q.kind.equals("excavate")&&amount<120||q.kind.equals("eat")||q.kind.equals("jump"))continue;
            Data.Quest c=new Data.Quest(q.kind,q.target,amount,180+Math.min(180,level*3),150+Math.min(350,level*5));
            c.dimension=q.dimension;c.base=q.base;candidates.add(c);
        }
        if(candidates.isEmpty())return new Data.Quest("walk","",1200,220,180);
        return candidates.get(random.nextInt(candidates.size()));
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
