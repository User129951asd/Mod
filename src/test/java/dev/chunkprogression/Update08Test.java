package dev.chunkprogression;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class Update08Test {
    @Test void challengeIsOneDayInThree(){
        for(int d=0;d<30;d++)assertEquals(d>0&&d%3==0,DailyTasks.challengeDay(d));
        var q=DailyTasks.challenge(List.of(new Data.Quest("mine","minecraft:stone",160,20,15)),"",new Random(1),15);
        assertEquals(160,q.amount);assertTrue(q.xp>=180);assertTrue(q.coins>=150);
        var p=new Data.Player();p.challengeDay=3;p.challenge=q;q.complete=true;
        var copy=Store.JSON.fromJson(Store.JSON.toJson(p),Data.Player.class);
        assertEquals(3,copy.challengeDay);assertTrue(copy.challenge.complete);
    }
    @Test void rewardsAndProtectedItems(){
        for(String id:List.of("bedrock","barrier")){assertTrue(Catalog.rewardIdAllowed(id));assertEquals(3,Catalog.rewardTier(id,0));}
        assertTrue(Catalog.rewardIdAllowed("zombie_spawn_egg"));assertEquals(2,Catalog.rewardTier("zombie_spawn_egg",0));
        assertFalse(Catalog.rewardIdAllowed("command_block"));assertFalse(Catalog.rewardIdAllowed("structure_block"));
    }
    @Test void stableSparseRuins(){
        for(int x=-20;x<20;x++)for(int z=-20;z<20;z++){
            int[] a=Ruins.candidate(789,x,z);assertArrayEquals(a,Ruins.candidate(789,x,z));
            if(a==null)continue;
            assertTrue(a[2]>=28&&a[2]<48);
            List<String> cells=Ruins.cells(a[0],a[1],a[2]);
            assertEquals(Ruins.large(a[2])?4:1,cells.size());
            for(String cell:cells){int[] xy=Data.coords(cell);assertEquals(x,Math.floorDiv(xy[0],18));assertEquals(z,Math.floorDiv(xy[1],18));}
        }
    }
}
