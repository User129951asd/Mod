package dev.chunkprogression;
import java.util.Random;
public final class WorldEvents {
    private static final String[] NAMES={"","Магнитная буря · спешка II","Лёгкий воздух · прыжки и плавное падение","Сияние глубин · ночное зрение ниже Y 32","Прилив · дыхание и скорость под водой"};
    public static int event(long time,long seed){
        long day=Math.floorDiv(time,24000L);
        if(day<4||day%4!=0||Math.floorMod(time,24000L)>=8000)return 0;
        return 1+new Random(seed+day*7539871L).nextInt(4);
    }
    public static String label(long time,long seed){return NAMES[event(time,seed)];}
    public static int contract(long day){return Math.floorMod(day*17,Math.min(60,12+(int)Math.min(6,Math.max(0,day/5))*8));}
}
