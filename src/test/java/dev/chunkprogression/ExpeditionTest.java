package dev.chunkprogression;
import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class ExpeditionTest {
    @Test void separateContainers(){
        assertEquals("item",Rewards.category(Identifier.of("minecraft:diamond"),false));
        assertEquals("block",Rewards.category(Identifier.of("minecraft:stone"),true));
        assertEquals("mod",Rewards.category(Identifier.of("chunkprogression:artifact_1"),false));
        assertEquals("mod",Rewards.category(Identifier.of("thirdparty:stone"),true));
        assertEquals(6400,Net.ROLL_MS);
    }
    @Test void completedWorld(){
        assertEquals(0,Campaign.completion(0,0,0,0));
        assertEquals(25,Campaign.completion(100,0,0,0));
        assertTrue(Campaign.completion(100,50,50,55)<100);
        assertEquals(100,Campaign.completion(100,50,Campaign.ARCHIVE_TOTAL,56));
        assertEquals(100,Campaign.completion(101,100,200,100));
    }
    @Test void extraSitesAndSkillEffects(){
        Data.Region r=new Data.Region();r.anchorX=112;r.anchorZ=-96;
        assertEquals(56,Campaign.SITE.length);assertEquals(56,Sites.tiers.length);
        Set<String> used=new HashSet<>();
        for(int i=0;i<Sites.extraRoute.length;i++){
            int x=7+Sites.extraRoute[i][0],z=-6+Sites.extraRoute[i][1];
            assertEquals(20+i,Sites.optional(r,x,z));assertEquals(-1,Sites.planned(r,x,z));
            assertEquals(1,Sites.footprint(r,x,z).size());assertTrue(used.add(Data.key(x,z)));
        }
        Campaign c=new Campaign();for(int i=20;i<28;i++)c.discovered.add(i);
        assertFalse(c.allStorySites());for(int i=0;i<20;i++)c.discovered.add(i);assertTrue(c.allStorySites());
        assertFalse(Arrays.stream(Campaign.SKILLS).anyMatch(s->s.contains("дешевле")||s.contains("скидка")));
    }
}
