package dev.chunkprogression;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class Update09Test {
    @Test void roomsAreConnectedAndDeterministic(){
        Set<Integer> sizes=new HashSet<>();
        Set<String> signatures=new HashSet<>();
        for(int seed=0;seed<500;seed++){
            ComplexPlan p=ComplexPlan.create(-5,7,seed,48+seed%8);
            ComplexPlan copy=ComplexPlan.create(-5,7,seed,p.type);
            assertArrayEquals(p.rooms,copy.rooms);assertArrayEquals(p.doors,copy.doors);
            int n=p.width*p.depth;assertTrue(n>=2&&n<=9);
            sizes.add(n);signatures.add(Arrays.toString(p.rooms)+Arrays.toString(p.doors));
            Set<Integer> seen=new HashSet<>();Deque<Integer> q=new ArrayDeque<>();q.add(0);
            while(!q.isEmpty()){
                int i=q.remove();if(!seen.add(i))continue;
                for(int d=0;d<4;d++)if((p.doors[i]&(1<<d))!=0){
                    int j=p.neighbor(i,d);assertTrue(j>=0);
                    assertTrue((p.doors[j]&(1<<((d+2)%4)))!=0);q.add(j);
                }
            }
            assertEquals(n,seen.size());assertEquals(n,p.cells().size());
        }
        assertTrue(sizes.contains(9));assertTrue(signatures.size()>100);
    }
    @Test void puzzleStateAndPersonalArchivePersist(){
        ComplexPlan p=ComplexPlan.create(2,3,423,50);
        assertFalse(p.press(p.puzzle[0]));
        ComplexPlan copy=Store.JSON.fromJson(Store.JSON.toJson(p),ComplexPlan.class);
        assertEquals(1,copy.secretProgress);assertFalse(copy.press(copy.puzzle[1]));assertTrue(copy.press(copy.puzzle[2]));
        assertTrue(copy.secretOpened);assertFalse(copy.press(copy.puzzle[0]));
        Data.Player a=new Data.Player(),b=new Data.Player();
        a.archive.add(17);a.pinStory=true;a.profile.expeditionRelics.add(3);
        assertFalse(b.archive.contains(17));
        var round=Store.JSON.fromJson(Store.JSON.toJson(a),Data.Player.class);
        assertTrue(round.archive.contains(17));assertTrue(round.pinStory);assertTrue(round.profile.expeditionRelics.contains(3));
    }
    @Test void noCombatTasksAndDifferentDifficulty(){
        assertTrue(Catalog.MAIN.stream().noneMatch(q->q.kind().equals("kill")||q.kind().equals("hunt")));
        var tasks=DailyTasks.select(List.of(new Data.Quest("mine","stone",8,20,15),new Data.Quest("craft","planks",20,20,15),new Data.Quest("walk","",120,20,15),new Data.Quest("kill","zombie",4,20,15)),List.of(),new Random(5));
        assertEquals(3,tasks.size());assertEquals(1,tasks.get(0).difficulty);assertEquals(2,tasks.get(1).difficulty);
        assertTrue(tasks.stream().noneMatch(DailyTasks::combat));
        assertEquals(50,Campaign.NOTES.length);assertTrue(Arrays.stream(Campaign.NOTES).allMatch(t->t.length()>100));
        assertTrue(Catalog.SHOP.stream().anyMatch(o->o.item().equals("minecraft:bone_meal")));
        assertTrue(Catalog.SHOP.stream().anyMatch(o->o.item().equals("minecraft:sugar_cane")));
    }
}
