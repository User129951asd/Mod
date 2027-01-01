package dev.chunkprogression;
import java.util.*;
import static dev.chunkprogression.Data.*;
public final class Territory {
    public static final String[] TRAITS={"","Низкая гравитация","Быстрая добыча","Ускорение","Подводное дыхание"};
    public static int trait(long seed,int x,int z){int n=new Random(seed^((long)x*341873128712L+(long)z*132897987541L)).nextInt(100);return n<8?1+n/2:0;}
    public static int discount(int n){return n>=50?40:n>=20?30:n>=10?25:n>=5?10:n>=2?5:0;}
    public static List<String> around(Set<String> open,Map<String,List<String>> groups,Set<String> funded,int x,int z,int count){
        Set<String> land=new HashSet<>(open);List<String> result=new ArrayList<>();
        Set<String> edge=new HashSet<>();
        for(String k:open)edges(edge,k);
        while(result.size()<count){
            String best=null;long distance=Long.MAX_VALUE;
            for(String k:edge){
                if(land.contains(k))continue;
                var group=groups.getOrDefault(k,List.of(k));
                if(group.size()+result.size()>count||!Collections.disjoint(group,funded)||!Collections.disjoint(group,land))continue;
                int[] a=coords(k);long dx=a[0]-x,dz=a[1]-z,d=dx*dx+dz*dz;
                if(d<distance||d==distance&&k.compareTo(best)<0){distance=d;best=k;}
            }
            if(best==null)return List.of();
            for(String k:groups.getOrDefault(best,List.of(best))){land.add(k);result.add(k);edges(edge,k);}
        }
        return result;
    }
    private static void edges(Set<String> edge,String k){int[] a=coords(k);int x=a[0],z=a[1];edge.add(key(x+1,z));edge.add(key(x-1,z));edge.add(key(x,z+1));edge.add(key(x,z-1));}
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
        return (sum*(100-discount(n==10?10:n-tokens))*(100-bonus)+9999)/10000;
    }
}
