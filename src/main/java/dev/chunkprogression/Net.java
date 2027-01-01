package dev.chunkprogression;

import java.util.*;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public final class Net {
    public record Action(String json) implements CustomPayload {
        public static final Id<Action> ID=new Id<>(Identifier.of("chunkprogression","action"));
        public static final PacketCodec<RegistryByteBuf,Action> CODEC=PacketCodec.tuple(PacketCodecs.string(4096),Action::json,Action::new);
        @Override public Id<? extends CustomPayload> getId(){return ID;}
    }
    public record Snapshot(String json) implements CustomPayload {
        public static final Id<Snapshot> ID=new Id<>(Identifier.of("chunkprogression","snapshot"));
        public static final PacketCodec<RegistryByteBuf,Snapshot> CODEC=PacketCodec.tuple(PacketCodecs.string(1048576),Snapshot::json,Snapshot::new);
        @Override public Id<? extends CustomPayload> getId(){return ID;}
    }
    public record Notice(String json) implements CustomPayload {
        public static final Id<Notice> ID=new Id<>(Identifier.of("chunkprogression","notice"));
        public static final PacketCodec<RegistryByteBuf,Notice> CODEC=PacketCodec.tuple(PacketCodecs.string(4096),Notice::json,Notice::new);
        @Override public Id<? extends CustomPayload> getId(){return ID;}
    }
    public static final int ROLL_MS=6400;
    public static final class Request {
        public String type="", dimension="", item="";
        public int x,z,index,amount;
        public List<String> cells=List.of();public long quote;
        public Request(){}
        public Request(String type){this.type=type;}
    }
    public static final class View {
        public Map<String,String> traits=new HashMap<>();
        public String dimension="";
        public int level,xp,xpRequired,rolls,main,playerX,playerZ;
        public long coins,nextCost,day,ticksUntilDawn,totalRolls;
        public int pinnedDailies,rollCost; public long recallLeft; public int siteCount; public boolean prizePending;
        public boolean pinMain,pinStory,daylightCycle=true;
        public int[] rarityWeights={780,180,35,5},blockPools={0,0,0,0},itemPools={0,0,0,0},modPools={0,0,0,0},modBlockPools={0,0,0,0},modItemPools={0,0,0,0};
        public Map<String,Data.RollRecord> rollHistory=Map.of();
        public boolean admin,teamMode,radar;
        public int contract;public boolean fulfilled;public long production;public int machines,energy,faults;
        public Set<Integer> technology=Set.of(); public Set<String> products=Set.of();
        public String event="";public long labRemaining;public boolean labReady;
        public Map<String,List<String>> footprints=new HashMap<>();public String bearing="";public int pending;public boolean legacy;public Campaign.Profile profile; public int step,ending,progress,online,votes[],route[];public boolean voted;
        public Map<String,Integer> markers,sites;
        public Set<String> underground=Set.of();
        public Map<String,String> complexLabels=Map.of();
        public ExpeditionView expedition;
        public Map<String,String> biomes=Map.of(),markerNames=Map.of();
        public Survey survey; public int increment,cap;public Set<Integer> archive,discovered;
        public Data.Quest active,challenge;
        public List<Data.Quest> daily=List.of();
        public List<Catalog.Offer> shop=List.of();
        public Map<String,List<String>> open=Map.of();
        public Map<String,Map<String,FundView>> funds=Map.of();
    }
    public record ExpeditionView(String name,String anomaly,boolean secret,boolean restored,String repairs){}
    public record Survey(String dimension,String cell,String biome,int height,boolean exact,Map<String,Long> resources){}
    public record FundView(long paid,long cost){}
    public record Message(String type,String text,String item,int rarity){}
}
