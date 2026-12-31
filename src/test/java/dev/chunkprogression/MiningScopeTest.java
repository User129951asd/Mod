package dev.chunkprogression;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MiningScopeTest {
    @Test void nestedOperationsRestoreAttribution(){
        MiningScope<String> scope=new MiningScope<>();
        String empty=scope.enter("player-a");assertNull(empty);assertEquals("player-a",scope.current());
        String prior=scope.enter("player-b");assertEquals("player-a",prior);
        try{assertEquals("player-b",scope.current());}
        finally{scope.restore(prior);}
        assertEquals("player-a",scope.current());scope.restore(empty);assertNull(scope.current());
    }
    @Test void everyNaturalPositionCanBeRemovedOnlyOnce(){
        Data.NaturalChunk chunk=new Data.NaturalChunk();chunk.minY=-64;
        for(int x=0;x<8;x++)chunk.bits().set(chunk.index(x,0,0));
        int count=0;
        for(int repeat=0;repeat<2;repeat++)for(int x=0;x<8;x++)if(chunk.remove(x,0,0))count++;
        assertEquals(8,count);assertTrue(chunk.bits().isEmpty());
    }
    @Test void modProbabilityIsTwoPercentAndUnavailablePoolsNeverChosen(){
        Random r=new Random(101);int mod=0;
        for(int i=0;i<10000;i++)if(Rewards.chooseMod(r,true))mod++;
        assertTrue(mod>150&&mod<250);
        for(int i=0;i<100;i++)assertFalse(Rewards.chooseMod(r,false));
    }
}
