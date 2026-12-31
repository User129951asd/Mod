package dev.chunkprogression;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class FrontierTest {
    @Test void groupStableFromEveryTile(){
        Data.Region r=new Data.Region();r.anchorX=-47;r.anchorZ=193;
        Set<String> used=new HashSet<>();
        for(int t=0;t<20;t++){
            int[] v=Sites.route[t];int x=(r.anchorX>>4)+v[0],z=(r.anchorZ>>4)+v[1];
            assertEquals(t,Sites.planned(r,x,z));
            var group=Sites.footprint(r,x,z);
            for(String k:group){
                assertTrue(used.add(k));int[] q=Data.coords(k);
                assertEquals(group,Sites.footprint(r,q[0],q[1]));
            }
        }
        assertEquals(32,used.size());
        r.compactLayout=true;assertEquals(1,Sites.footprint(r,16,17).size());
    }
    @Test void wallSlideAndBackOut(){
        Data.Region r=new Data.Region();r.open.put("0,0",new Data.NaturalChunk());
        var m=Boundary.bounce(r,15.6,7,1,2,.301);
        assertTrue(m.hitX());assertFalse(m.hitZ());assertEquals(2,m.dz());
        var back=Boundary.bounce(r,15.78,7,-.01,.05,.301);
        assertTrue(back.dx()<0);assertEquals(.05,back.dz());
        var n=Boundary.bounce(r,.35,7,-.4,1,.301);assertTrue(n.hitX());assertEquals(1,n.dz());
    }
    @Test void queueRecoveryAndPrize(){
        Data.Player p=new Data.Player();p.prize="minecraft:diamond";p.prizeCount=2;p.releaseAt=8500;
        Data.Player copy=Store.JSON.fromJson(Store.JSON.toJson(p),Data.Player.class);
        assertEquals(8500,copy.releaseAt);assertEquals(2,copy.prizeCount);assertEquals(p.prize,copy.prize);
        assertEquals(0,copy.totalRolls);
    }
    @Test void expeditionTasks(){
        assertEquals(100,Catalog.MAIN.size());
        assertEquals(4,Catalog.MAIN.stream().filter(s->s.kind().equals("biomes")).count());
        assertFalse(Arrays.stream(Campaign.SKILLS).anyMatch(s->s.contains("скидка")));
    }
}
