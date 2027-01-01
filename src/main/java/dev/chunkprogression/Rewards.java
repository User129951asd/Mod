package dev.chunkprogression;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
public final class Rewards {
    private Rewards(){}
    public static final int MOD_PERCENT=2;
    public static boolean chooseMod(java.util.Random random,boolean available){return available&&random.nextInt(100)<MOD_PERCENT;}

    public static String category(Identifier id,boolean block){
        return id.getNamespace().equals("minecraft")?(block?"block":"item"):"mod";
    }
    public static boolean eligible(Item i,String category){
        Identifier id=Registries.ITEM.getId(i);
        return i!=Items.AIR&&category(id,i instanceof BlockItem).equals(category)&&
            !(id.getNamespace().equals("chunkprogression")&&(id.getPath().startsWith("part_")||id.getPath().startsWith("seam_")||id.getPath().startsWith("file_")||id.getPath().startsWith("expedition_relic_")||id.getPath().equals("anomaly_scanner")))&&Catalog.rewardIdAllowed(id.getPath());
    }
    public static int tier(Item i){
        int index=Relics.items.indexOf(i);
        if(index>=0){
            if(index<15||index>=70)return 0;
            if(index>=45&&index<60)return 1;
            if(index>=60&&index<65)return 2;
            if(index>=65&&index<70)return 3;
            return index<35?2:1;
        }
        int vanilla=switch(i.getDefaultStack().getRarity()){case COMMON->0;case UNCOMMON->1;case RARE->2;case EPIC->3;};
        return Catalog.rewardTier(Registries.ITEM.getId(i).getPath(),vanilla);
    }
}
