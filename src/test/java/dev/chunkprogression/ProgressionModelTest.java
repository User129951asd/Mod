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
    @Test void levelsNoLongerAwardRollsAndCap(){
        Config c=new Config();Player p=new Player();
        assertEquals(0,p.awardXp(79,c));assertEquals(1,p.awardXp(1,c));assertEquals(2,p.level);assertEquals(1,p.rolls);
        p.awardXp(1_000_000,c);assertEquals(100,p.level);assertEquals(1,p.rolls);assertEquals(0,p.xp);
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
    @Test void rollPurchaseAndHistoryArePersistent(){
        Config c=new Config();Player p=new Player();p.coins=499;
        assertFalse(p.purchaseRoll(c));assertEquals(1,p.rolls);p.coins=500;
        assertTrue(p.purchaseRoll(c));assertEquals(0,p.coins);assertEquals(2,p.rolls);
        p.recordRoll("minecraft:diamond",2,false);p.recordRoll("minecraft:diamond",2,false);
        Player copy=Store.JSON.fromJson(Store.JSON.toJson(p),Player.class);
        assertEquals(2,copy.totalRolls);assertEquals(2,copy.rollHistory.get("minecraft:diamond").count);
        assertEquals(2,copy.rollHistory.get("minecraft:diamond").rarity);
    }
    @Test void independentPinsSurviveDailyRenewal(){
        Player p=new Player();p.pinDaily(0,true);p.pinDaily(2,true);p.pinMain=true;
        p.daily.clear();p.daily.add(new Quest("jump","",20,15,15));
        assertTrue(p.dailyPinned(0));assertFalse(p.dailyPinned(1));assertTrue(p.dailyPinned(2));
        Player copy=Store.JSON.fromJson(Store.JSON.toJson(p),Player.class);
        assertTrue(copy.pinMain);assertEquals(5,copy.pinnedDailies);copy.pinDaily(0,false);assertEquals(4,copy.pinnedDailies);
    }
    @Test void oldWorldMigratesWithoutLosingTerritoryOrMoney(){
        Data state=new Data();state.version=1;Player p=new Player();p.level=15;p.xp=295;p.coins=1234;p.rolls=6;p.main=9;
        p.active=new Quest("walk","",250,181,150);
        state.players.put("p",p);Region r=new Region();r.open.put("0,0",new NaturalChunk());r.funds.put("1,0",new Funding(98));state.worlds.put("minecraft:overworld",r);
        Config c=new Config();c.firstChunkCost=90;c.chunkCostIncrement=8;c.baseXp=100;c.xpIncrement=35;c.rarityWeights=new int[]{60,25,12,3};
        int oldBase=c.baseXp,oldInc=c.xpIncrement;assertTrue(c.migrateBalance());assertEquals(100,c.cost(1));assertTrue(state.migrate(c,oldBase,oldInc));
        assertEquals(2,state.version);assertEquals(15,p.level);assertEquals(1234,p.coins);assertEquals(6,p.rolls);assertEquals(9,p.main);
        assertEquals("craft",p.active.kind);assertEquals(0,p.active.progress);assertEquals(1,r.open.size());assertEquals(98,r.funds.get("1,0").cost);
        assertTrue(p.xp<c.xpRequired(p.level));assertFalse(state.migrate(c,oldBase,oldInc));assertFalse(c.migrateBalance());
    }
    @Test void itemHitClosedWallButPassThroughOpenNeighbor(){
        Region r=new Region();r.open.put("0,0",new NaturalChunk());
        Boundary.Motion hit=Boundary.bounce(r,15.7,8,.5,0,.12);
        assertTrue(hit.hitX());assertFalse(hit.hitZ());assertTrue(hit.dx()<.5);assertTrue(Boundary.allowed(r,15.7+hit.dx(),8,.12));
        r.open.put("1,0",new NaturalChunk());
        Boundary.Motion through=Boundary.bounce(r,15.7,8,.5,0,.12);
        assertFalse(through.hitX());assertEquals(.5,through.dx(),1e-8);
        Boundary.Motion corner=Boundary.bounce(r,15.65,15.65,.6,.6,.12);
        assertTrue(corner.hitZ());assertTrue(Boundary.allowed(r,15.65+corner.dx(),15.65+corner.dz(),.12));
    }
    @Test void newBalanceAndEarlyQuests(){
        Config c=new Config();assertEquals(100,c.cost(1));assertEquals(500,c.spinPrice());
        assertArrayEquals(new int[]{780,180,35,5},c.weights());
        assertEquals(new Catalog.Spec("sprint","",50),Catalog.MAIN.get(0));
        assertEquals(new Catalog.Spec("jump","",20),Catalog.MAIN.get(1));
        assertEquals(new Catalog.Spec("sneak","",20),Catalog.MAIN.get(2));
        assertTrue(Catalog.MAIN.subList(3,100).stream().noneMatch(q->java.util.Set.of("walk","jump","sprint","sneak").contains(q.kind())));
        assertTrue(Catalog.SHOP.stream().allMatch(o->o.level()>=3&&java.util.Set.of("Еда","Ферма").contains(o.department())&&o.price()>0));
    }
}
