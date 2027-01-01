package dev.chunkprogression;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CampaignTest {
    @Test void nearby(){var open=java.util.Set.of("0,0");var cells=Territory.around(open,java.util.Map.of(),java.util.Set.of(),0,0,10);assertEquals(10,Territory.order(open,cells).size());assertEquals(750,Territory.quote(100,0,100,10,0,0));}
    @Test void linkedBatch(){
        Set<String> open=Set.of("0,0");
        assertEquals(List.of("1,0","2,0","2,-1"),Territory.order(open,List.of("2,-1","2,0","1,0")));
        for(var bad:List.of(List.of("1,1"),List.of("1,0","1,0"),List.of("0,0"),List.of("01,0"),List.of("2,0","0,1"),List.of("1875000,0")))assertTrue(Territory.order(open,bad).isEmpty());
    }
    @Test void prices(){
        assertEquals(100,Territory.quote(100,5,2500,1,0,0));
        assertEquals(195,Territory.quote(100,5,2500,2,0,0));
        assertEquals(0,Territory.quote(100,5,2500,3,3,0));
        assertEquals(100,Territory.quote(100,5,2500,3,2,0));
        assertEquals(40,Territory.discount(50));assertEquals(30,Territory.discount(49));
        assertEquals(85,Territory.quote(100,5,2500,1,0,15));
    }
    @Test void completeCampaign(){
        assertEquals(50,Campaign.NOTES.length);
        for(int end=0;end<3;end++){
            Campaign c=new Campaign();
            for(;c.step<50;c.step++){
                var t=Campaign.task(c.step);assertTrue(t.count()>0);
                if(t.kind().equals("vote"))assertTrue(c.vote("a",end,List.of("a")));
                if(t.kind().equals("site"))assertTrue(Integer.parseInt(t.target())<20);
            }
            assertEquals(end,c.ending);
        }
    }
    @Test void noDoubleVotes(){
        Campaign c=new Campaign();c.step=9;var ids=List.of("a","b");
        assertFalse(c.vote("a",1,ids));assertFalse(c.vote("a",1,ids));assertFalse(c.vote("b",2,ids));
        assertFalse(c.vote("c",2,ids));assertTrue(c.vote("a",2,ids));assertTrue(c.votes.isEmpty());
        assertArrayEquals(new int[]{0,0,1},c.route);
    }
    @Test void personalSkills(){
        assertEquals(60,Campaign.SKILLS.length);var p=new Campaign.Profile();
        assertFalse(p.learn(1,10));assertFalse(p.learn(0,0));assertTrue(p.learn(0,1));assertFalse(p.learn(0,2));
        for(int i=1;i<60;i++)assertTrue(p.learn(i,50));
        assertEquals(0,p.points(50));assertEquals(0,p.landBonus());assertEquals(500,p.spin(500));
        assertEquals(1000,Arrays.stream(p.weights(new Data.Config().weights())).sum());
        assertEquals(60,Store.JSON.fromJson(Store.JSON.toJson(p),Campaign.Profile.class).skills.size());
    }
    @Test void postStoryXp(){
        Data.Player p=new Data.Player();p.level=100;p.profile.unbound=true;
        p.awardXp(5000,new Data.Config());assertTrue(p.level>100);
    }
    @Test void surveyRadius(){
        Data.Region r=new Data.Region();r.open.put("-2,0",new Data.NaturalChunk());
        r.markers.put("6,0",2);r.markers.put("6,1",3);r.markers.put("-11,0",1);
        assertEquals(Map.of("6,0",2),Sites.visible(r,8));assertEquals(3,Sites.visible(r,9).size());
        assertEquals(20,Arrays.stream(Sites.route).map(Arrays::toString).distinct().count());
    }
}
