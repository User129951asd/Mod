package dev.chunkprogression;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static dev.chunkprogression.Data.*;

class ProgressionModelTest {
    @Test void adjacentOnlyCardinal(){
        Region r=new Region();r.open.put(key(0,0),new NaturalChunk());
        assertTrue(r.adjacent(1,0));assertTrue(r.adjacent(0,-1));
        assertFalse(r.adjacent(1,1));assertFalse(r.adjacent(0,0));assertFalse(r.adjacent(0,2));
    }
    @Test void jointFundingNeverOverdraws(){
        Player a=new Player(),b=new Player();a.coins=40;b.coins=100;
        Funding f=new Funding(90);assertEquals(40,f.contribute(a,"a",90));assertEquals(50,f.contribute(b,"b",90));
        assertEquals(90,f.paid);assertEquals(0,a.coins);assertEquals(50,b.coins);assertEquals(0,f.contribute(b,"b",100));
    }
    @Test void naturalPositionRemovedOnlyOnce(){
        Region r=new Region();NaturalChunk n=new NaturalChunk();n.minY=-64;
        n.bits().set(n.index(-1,-20,-1));r.adjust("minecraft:dirt",1);
        assertTrue(n.remove(-1,-20,-1));r.adjust("minecraft:dirt",-1);
        assertFalse(n.remove(-1,-20,-1));assertEquals(0,r.remaining("minecraft:dirt"));
    }
    @Test void levelsAwardSharedRollPerLevelAndCap(){
        Config c=new Config();Player p=new Player();
        assertEquals(0,p.awardXp(99,c));assertEquals(1,p.awardXp(1,c));assertEquals(2,p.level);assertEquals(2,p.rolls);
        p.awardXp(1_000_000,c);assertEquals(100,p.level);assertEquals(100,p.rolls);assertEquals(0,p.xp);
    }
    @Test void finiteSequentialMainCatalog(){
        Config c=new Config();assertEquals(100,Catalog.MAIN.size());
        for(int i=0;i<100;i++){Quest q=Catalog.main(i,c);assertTrue(q.amount>0);if(i>0)assertTrue(q.xp>Catalog.main(i-1,c).xp);}
        assertNull(Catalog.main(100,c));assertTrue(c.cost(4)>c.cost(1));
    }
    @Test void persistenceRoundTrip(){
        Data state=new Data();Region r=new Region();state.worlds.put("minecraft:overworld",r);NaturalChunk chunk=new NaturalChunk();
        chunk.minY=-64;chunk.bits().set(100);chunk.snapshot();r.open.put("0,0",chunk);state.players.put("p",new Player());state.players.get("p").coins=42;
        Data loaded=Store.JSON.fromJson(Store.JSON.toJson(state),Data.class);assertTrue(loaded.worlds.get("minecraft:overworld").open.get("0,0").bits().get(100));assertEquals(42,loaded.players.get("p").coins);
    }
}
