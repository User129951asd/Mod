package dev.chunkprogression;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class IndustryTest {
    @Test void catalogue(){
        assertEquals(30,Industry.LINES.size());
        var heads=new HashSet<String>();var parts=new HashSet<String>();
        for(var l:Industry.LINES){
            assertTrue(heads.add(l.head()));assertTrue(parts.add(l.first()));assertTrue(parts.add(l.second()));
            assertTrue(l.energy()>0&&l.energy()<=120&&l.units()>0&&l.output()>0);
            assertTrue(l.branch()>=0&&l.branch()<Industry.BRANCH.length);
        }
        for(int i=1;i<Industry.PARENT.length;i++)assertTrue(Industry.PARENT[i]>=0&&Industry.PARENT[i]<i);
        assertEquals(new Catalog.Spec("craft","minecraft:stick",4),Catalog.MAIN.getFirst());
    }
    @Test void schedules(){
        for(long day=0;day<300;day++){
            int index=WorldEvents.contract(day);assertTrue(index>=0&&index<60);
            assertEquals(0,WorldEvents.event(day*24000+8000,485));
            assertEquals(day>=4&&day%4==0,WorldEvents.event(day*24000,485)>0);
        }
    }
}
