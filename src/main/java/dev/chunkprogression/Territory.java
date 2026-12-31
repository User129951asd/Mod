package dev.chunkprogression;
import java.util.*;
import static dev.chunkprogression.Data.*;
public final class Territory {
    public static int discount(int n){return n>=50?40:n>=20?30:n>=10?20:n>=5?10:n>=2?5:0;}
    public static boolean touches(Set<String> cells,int x,int z){
        return cells.contains(key(x+1,z))||cells.contains(key(x-1,z))||cells.contains(key(x,z+1))||cells.contains(key(x,z-1));
    }
    // Reconstruct a contiguous purchase order independently of client selection order.
    public static List<String> order(Set<String> open,Collection<String> selection){
        if(selection==null||selection.isEmpty()||selection.size()>128)return List.of();
        Set<String> pending=new LinkedHashSet<>();
        for(String k:selection){
            if(k==null||!k.matches("-?[0-9]{1,7},-?[0-9]{1,7}")||!pending.add(k)||open.contains(k))return List.of();
            int[] a=coords(k);
            if(Math.abs(a[0])>1874999||Math.abs(a[1])>1874999||!key(a[0],a[1]).equals(k))return List.of();
        }
        Set<String> next=new LinkedHashSet<>();
        while(!pending.isEmpty()){
            int n=next.size();
            pending.removeIf(k->{int[] a=coords(k);return (touches(open,a[0],a[1])||touches(next,a[0],a[1]))&&next.add(k);});
            if(n==next.size())return List.of();
        }
        return List.copyOf(next);
    }
    public static long quote(long first,int increment,int cap,int n,int tokens,int bonus){
        long sum=0;
        for(int i=0;i<n-tokens;i++)sum+=Math.min(cap,first+(long)i*increment);
        return (sum*(100-discount(n-tokens))*(100-bonus)+9999)/10000;
    }
}
