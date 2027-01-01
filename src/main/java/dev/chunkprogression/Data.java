package dev.chunkprogression;

import java.util.*;

/** Persistent server state; serialized without Minecraft runtime objects. */
public final class Data {
    public int dailyCount=3;
    public boolean teamMode;
    public String account(String id){return teamMode?"team":id;}
    public Player player(String id){return players.computeIfAbsent(account(id),k->new Player());}
    public int version = 9;
    public boolean legacy;
    public Campaign story=new Campaign();
    public long day = Long.MIN_VALUE;
    public Map<String, Player> players = new HashMap<>();
    public Map<String, Region> worlds = new HashMap<>();

    public static final class Config {
        public int balanceVersion = 0;
        public int firstChunkCost = 100, chunkCostIncrement = 5, maxChunkCost = 2500;
        public int baseXp = 80, xpIncrement = 12;
        public int dailyXp = 20, dailyCoins = 15;
        public int mainXp = 15, mainCoins = 15;
        public int rollCost = 500;
        public int[] rarityWeights = {780,180,35,5};
        public int starterSearchRadius = 5;
        public int maxOfflineDays = 1;
        /** Existing custom values stay intact; only the stock alpha.2 defaults are migrated. */
        public boolean migrateBalance() {
            if(balanceVersion>=3)return false;
            if(firstChunkCost==90||firstChunkCost==250)firstChunkCost=100;
            if(chunkCostIncrement==8||chunkCostIncrement==22||chunkCostIncrement==14)chunkCostIncrement=5;
            if(baseXp==100)baseXp=80;
            if(xpIncrement==35)xpIncrement=12;
            if(dailyXp==35)dailyXp=20;
            if(dailyCoins==30)dailyCoins=15;
            if(mainXp==100)mainXp=15;
            if(mainCoins==90)mainCoins=15;
            if(Arrays.equals(rarityWeights,new int[]{60,25,12,3}))rarityWeights=new int[]{780,180,35,5};
            balanceVersion=3;return true;
        }
        public int[] weights(){
            int[] a=rarityWeights;
            if(a==null||a.length!=4)return new int[]{780,180,35,5};
            int[] b=Arrays.stream(a).map(v->Math.max(0,Math.min(10000,v))).toArray();
            return Arrays.stream(b).sum()>0?b:new int[]{780,180,35,5};
        }
        public int spinPrice(){return Math.max(1,rollCost);}
        public long cost(int chunks) {
            return Math.min(Math.max(firstChunkCost, maxChunkCost), Math.max(1L, firstChunkCost + (long)Math.max(0,chunks-1)*Math.max(0,chunkCostIncrement)));
        }
        public int xpRequired(int level) { return (int)Math.min(Integer.MAX_VALUE,Math.max(1L,baseXp+(long)Math.max(0,level-1)*xpIncrement)); }
    }

    public static final class Player {
        public Campaign.Profile profile=new Campaign.Profile();
        public String winner="",prize="";public int prizeTier,prizeCount;public long releaseAt;public boolean prizeBlock;
        public int level=1, xp=0, rolls=1, main=0;
        public long coins=0, sneakCount=0;
        public int pinnedDailies=0;
        public boolean pinMain=false,pinStory=false;
        public Set<Integer> archive=new TreeSet<>();
        public long lastContract=Long.MIN_VALUE;public long totalRolls=0;
        public Map<String,RollRecord> rollHistory=new LinkedHashMap<>();
        public Quest active, challenge;
        public long challengeDay=Long.MIN_VALUE;
        public String previousChallenge="";
        public List<Quest> daily = new ArrayList<>();
        public List<String> recentDailies = new ArrayList<>();
        public long day = Long.MIN_VALUE;
        public boolean starterGiven=false;
        public boolean menuHintSeen=false;
        public int awardXp(int amount, Config cfg) {
            if (amount <= 0 || level >= (profile.unbound?Integer.MAX_VALUE:100)) return 0;
            long pool=(long)xp+amount;
            int gained=0;
            while(level<(profile.unbound?Integer.MAX_VALUE:100) && pool>=cfg.xpRequired(level)) {
                pool-=cfg.xpRequired(level); level++; gained++;
            }
            xp=level>=100&&!profile.unbound?0:(int)pool;
            return gained;
        }
        public boolean purchaseRoll(Config cfg){
            if(coins<cfg.spinPrice()||rolls>=1_000_000)return false;
            coins-=cfg.spinPrice();rolls++;return true;
        }
        public void recordRoll(String item,int rarity,boolean blocks){
            totalRolls++;
            RollRecord entry=rollHistory.computeIfAbsent(item,k->new RollRecord(rarity,blocks));
            entry.count++;entry.rarity=rarity;entry.blocks=blocks;
        }
        public void pinDaily(int index,boolean pin){
            if(index<0||index>=8)return;
            if(pin)pinnedDailies|=1<<index;else pinnedDailies&=~(1<<index);
        }
        public boolean dailyPinned(int index){return index>=0&&index<8&&(pinnedDailies&(1<<index))!=0;}
        public void credit(long amount) { if(amount>0) coins=Math.min(1_000_000_000L,coins+amount); }
    }

    public static final class RollRecord {
        public long count;
        public int rarity;
        public boolean blocks;
        public RollRecord(){}
        public RollRecord(int rarity,boolean blocks){this.rarity=rarity;this.blocks=blocks;}
    }
    /** Upgrade old worlds without rescanning chunks or taking currency/credits away. */
    public boolean migrate(Config config,int previousBaseXp,int previousXpIncrement){
        if(version>=2)return false;
        for(Player p:players.values()){
            long oldRequired=Math.max(1L,previousBaseXp+(long)Math.max(0,p.level-1)*previousXpIncrement);
            int nextRequired=config.xpRequired(p.level);
            p.xp=p.level>=100?0:(int)Math.min(nextRequired-1,Math.max(0,(long)p.xp*nextRequired/oldRequired));
            Quest replacement=Catalog.main(p.main,config);
            if(p.active!=null&&replacement!=null&&p.active.kind.equals(replacement.kind)&&p.active.target.equals(replacement.target)){
                replacement.progress=Math.min(p.active.progress,replacement.amount);replacement.base=p.active.base;
            }
            p.active=replacement;
            for(Quest q:p.daily)if(!q.complete){
                q.xp=config.dailyXp+Math.min(15,p.level/6);q.coins=config.dailyCoins+Math.min(10,p.level/10);
            }
        }
        version=2;return true;
    }
    public static final class Quest {
        public Set<String> seen=new HashSet<>();
        public String kind="", target="", dimension="",hint="";
        public int difficulty=0;
        public int amount, progress, xp, coins;
        public long base=-1;
        public Map<String,Long> starts=new HashMap<>();
        public long teamDelta(Map<String,Long> values){
            long result=0;
            for(var e:values.entrySet()){
                starts.putIfAbsent(e.getKey(),e.getValue());
                result+=Math.max(0,e.getValue()-starts.get(e.getKey()));
            }
            return result;
        }
        public boolean complete;
        public Quest() {}
        public Quest(String kind,String target,int amount,int xp,int coins) {
            this.kind=kind; this.target=target; this.amount=Math.max(1,amount); this.xp=xp; this.coins=coins;
        }
        public void add(long count) { if (!complete && count>0) progress=(int)Math.min(amount,progress+count); }
    }

    public static final class Region implements Boundary.Grid {
        public Set<Integer> technology=new TreeSet<>(Set.of(0));
        public Set<String> products=new TreeSet<>();
        public long production;
        public Map<Long,Workshop.Machine> workshops=new HashMap<>();
        public Map<String, NaturalChunk> open = new LinkedHashMap<>();
        public Map<String, Long> totals = new HashMap<>();
        public Map<String, Funding> funds = new HashMap<>();
        public boolean compactLayout;
        public int[][] storyLayout;
        public List<String> pending=new ArrayList<>();
        public String buyer="";
        public int reservedTokens;
        public long reservedPrice;
        public Map<String,Integer> markers=new HashMap<>(), sites=new HashMap<>();
        public Map<String,Integer> ruinPlans=new HashMap<>();
        public Map<String,ComplexPlan> complexes=new HashMap<>();
        public Map<String,String> complexCells=new HashMap<>();
        public Set<String> rejectedComplexes=new HashSet<>();
        public Map<String,String> biomes=new HashMap<>();
        public Map<String,String> vanillaSites=new HashMap<>();
        public Set<String> surveyed=new HashSet<>(), visited=new HashSet<>();
        public Map<String,Integer> heights=new HashMap<>();
        public int anchorX,anchorY,anchorZ;
        public boolean initialized;
        public boolean isOpen(int x,int z) {return open.containsKey(key(x,z));}
        public boolean adjacent(int x,int z) {
            return !isOpen(x,z)&&(isOpen(x+1,z)||isOpen(x-1,z)||isOpen(x,z+1)||isOpen(x,z-1));
        }
        public void adjust(String block,long delta) {
            long next=totals.getOrDefault(block,0L)+delta;
            if(next<=0)totals.remove(block);else totals.put(block,next);
        }
        public long remaining(String block) { return totals.getOrDefault(block,0L); }
    }
    public static final class NaturalChunk {
        /** Bit index = (y - world minimum Y) * 256 + local z * 16 + local x. */
        public long[] words = new long[0];
        public Map<String,Long> counts = new HashMap<>();
        public int minY;
        private transient BitSet bits;
        public BitSet bits() { if(bits==null)bits=BitSet.valueOf(words);return bits; }
        public void snapshot() { words=bits().toLongArray(); }
        public int index(int x,int y,int z) { return (y-minY)*256+(z&15)*16+(x&15); }
        public boolean natural(int x,int y,int z) { int i=index(x,y,z);return i>=0&&bits().get(i); }
        public boolean remove(int x,int y,int z) {
            int i=index(x,y,z); if(i<0||!bits().get(i))return false;bits().clear(i);return true;
        }
    }
    public static final class Funding {
        public long cost, paid;
        public Map<String,Long> contributions=new HashMap<>();
        public Funding(){}
        public Funding(long cost) {this.cost=cost;}
        public long contribute(Player p,String uuid,long requested) {
            long value=Math.min(Math.min(Math.max(0,requested),p.coins),Math.max(0,cost-paid));
            if(value>0){p.coins-=value; paid+=value; contributions.merge(uuid,value,Long::sum);}
            return value;
        }
    }
    public static String key(int x,int z){return x+","+z;}
    public static int[] coords(String key){String[] a=key.split(",",2);return new int[]{Integer.parseInt(a[0]),Integer.parseInt(a[1])};}
}
