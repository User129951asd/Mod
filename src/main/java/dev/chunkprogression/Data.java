package dev.chunkprogression;

import java.util.*;

/** Persistent server state; serialized without Minecraft runtime objects. */
public final class Data {
    public int version = 1;
    public long day = Long.MIN_VALUE;
    public Map<String, Player> players = new HashMap<>();
    public Map<String, Region> worlds = new HashMap<>();

    public static final class Config {
        public int firstChunkCost = 90, chunkCostIncrement = 8, maxChunkCost = 2500;
        public int baseXp = 100, xpIncrement = 35;
        public int dailyXp = 35, dailyCoins = 30;
        public int mainXp = 100, mainCoins = 90;
        public int[] rarityWeights = {60,25,12,3};
        public int starterSearchRadius = 5;
        public int maxOfflineDays = 1;
        public long cost(int chunks) {
            return Math.min(Math.max(firstChunkCost, maxChunkCost), Math.max(1L, firstChunkCost + (long)Math.max(0,chunks-1)*Math.max(0,chunkCostIncrement)));
        }
        public int xpRequired(int level) { return (int)Math.min(Integer.MAX_VALUE,Math.max(1L,baseXp+(long)Math.max(0,level-1)*xpIncrement)); }
    }

    public static final class Player {
        public int level=1, xp=0, rolls=1, main=0;
        public long coins=0, sneakCount=0;
        public Quest active;
        public List<Quest> daily = new ArrayList<>();
        public long day = Long.MIN_VALUE;
        public boolean starterGiven=false;
        public int awardXp(int amount, Config cfg) {
            if (amount <= 0 || level >= 100) return 0;
            long pool=(long)xp+amount;
            int gained=0;
            while(level<100 && pool>=cfg.xpRequired(level)) {
                pool-=cfg.xpRequired(level); level++; rolls++; gained++;
            }
            xp=level>=100?0:(int)pool;
            return gained;
        }
        public void credit(long amount) { if(amount>0) coins=Math.min(1_000_000_000L,coins+amount); }
    }

    public static final class Quest {
        public String kind="", target="", dimension="";
        public int amount, progress, xp, coins;
        public long base=-1;
        public boolean complete;
        public Quest() {}
        public Quest(String kind,String target,int amount,int xp,int coins) {
            this.kind=kind; this.target=target; this.amount=Math.max(1,amount); this.xp=xp; this.coins=coins;
        }
        public void add(long count) { if (!complete && count>0) progress=(int)Math.min(amount,progress+count); }
    }

    public static final class Region {
        public Map<String, NaturalChunk> open = new LinkedHashMap<>();
        public Map<String, Long> totals = new HashMap<>();
        public Map<String, Funding> funds = new HashMap<>();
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
