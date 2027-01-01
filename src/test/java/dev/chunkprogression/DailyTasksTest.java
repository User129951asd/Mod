package dev.chunkprogression;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DailyTasksTest {
    private Data.Quest q(String kind,String target){return new Data.Quest(kind,target,12,20,15);}
    @Test void quantityVariesAndStaysWithinAvailableResources(){
        Random r=new Random(123);Set<Integer> amounts=new HashSet<>();
        for(int i=0;i<300;i++){
            int n=DailyTasks.amount(r,24,100);assertTrue(n>=24&&n<=100);amounts.add(n);
            assertTrue(DailyTasks.amount(r,8,8)==8);
        }
        assertTrue(amounts.size()>50);
    }
    @Test void prefersDifferentActivitiesAndAvoidsRecentObjectives(){
        List<Data.Quest> pool=List.of(q("mine","stone"),q("craft","stick"),q("walk",""),q("craft","chest"),q("place","torch"),q("eat","bread"));
        List<String> recent=new ArrayList<>(List.of("mine|stone","craft|stick","walk|"));
        var result=DailyTasks.select(pool,recent,new Random(1));
        assertEquals(3,result.size());assertEquals(3,result.stream().map(t->t.kind).distinct().count());
        assertTrue(result.stream().noneMatch(t->recent.contains(DailyTasks.key(t))));
        DailyTasks.remember(recent,result);assertEquals(6,recent.size());
    }
    @Test void fallbackSuppliesThreeEvenWhenAllAreRecent(){
        List<Data.Quest> pool=List.of(q("walk",""),q("sprint",""),q("sneakwalk",""));
        var r=DailyTasks.select(pool,List.of("walk|","sprint|","sneakwalk|"),new Random(0));
        assertEquals(3,r.size());
    }
    @Test void recipeOutputFitsActualBatchBudget(){
        var r=new DailyTasks.Recipe("torch",1,4,40);
        assertEquals(0,DailyTasks.craftAmount(r,0,new Random(0)));
        assertEquals(4,DailyTasks.craftAmount(r,1,new Random(0)));
        for(int i=0;i<100;i++){
            int n=DailyTasks.craftAmount(r,3,new Random(i));
            assertTrue(n>=4&&n<=12&&n%4==0);
        }
        assertTrue(DailyTasks.WOOD.size()+DailyTasks.SPECIES.size()+DailyTasks.STONE.size()>=25);
    }
    @Test void gatesRequireExactPersonalLevel(){
        for(String action:List.of("roll_item","roll_block","roll_mod","buy_roll")){
            assertFalse(Unlocks.allowed(4,action));assertTrue(Unlocks.allowed(5,action));
        }
        for(String action:List.of("batch","contribute","contribute_full","assemble","research")){
            assertFalse(Unlocks.allowed(9,action));assertTrue(Unlocks.allowed(10,action));
        }
        assertFalse(Unlocks.allowed(2,"buy_food"));assertTrue(Unlocks.allowed(3,"buy_food"));
        assertFalse(Unlocks.allowed(14,"story"));assertTrue(Unlocks.allowed(15,"story"));
        assertFalse(Unlocks.allowed(14,"travel"));assertTrue(Unlocks.allowed(15,"travel"));
        assertFalse(Unlocks.allowed(14,"pin_story"));assertTrue(Unlocks.allowed(15,"pin_story"));
        assertFalse(Unlocks.allowed(14,"skill"));assertTrue(Unlocks.allowed(15,"skill"));
        assertTrue(Unlocks.allowed(1,"sync"));assertTrue(Unlocks.allowed(1,"pin_main"));
    }
    @Test void skillRevealsOnlyNextNode(){
        var p=new Campaign.Profile();assertTrue(p.visible(0));assertFalse(p.visible(1));assertTrue(p.visible(10));
        assertFalse(p.learn(1,10));assertTrue(p.learn(0,10));assertTrue(p.visible(1));assertFalse(p.visible(2));
        assertTrue(p.learn(1,10));assertTrue(p.visible(2));
    }
}
