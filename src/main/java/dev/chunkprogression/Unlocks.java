package dev.chunkprogression;

/** Shared client and server progression gates. */
public final class Unlocks {
    private Unlocks(){}
    public static final int ROLL=5,TERRITORY=10,SKILLS=15;
    public static int required(String action){
        return switch(action){
            case "roll_block","roll_item","roll_mod","buy_roll" -> ROLL;
            case "survey","batch","contribute","contribute_full","story","travel","research","assemble" -> TERRITORY;
            case "skill","recall" -> SKILLS;
            default -> 1;
        };
    }
    public static boolean allowed(int level,String action){return level>=required(action);}
}
