package dev.chunkprogression;

import java.util.*;
import static dev.chunkprogression.Data.*;

/** Persistent deterministic footprint, room graph and shared expedition state. */
public final class ComplexPlan {
    public int x,z,width,depth,type,y,secretRoom,restorationRoom,signal,secretProgress;
    public long seed;
    public boolean underground,secretOpened,restored;
    public int[] rooms,doors,puzzle;
    public ComplexPlan(){}
    public static final int NORTH=1,EAST=2,SOUTH=4,WEST=8;
    public static ComplexPlan create(int x,int z,long seed,int type){
        Random random=new Random(seed);
        ComplexPlan p=new ComplexPlan();p.x=x;p.z=z;p.seed=seed;p.type=type;p.underground=type>=48;
        int size=random.nextInt(100);
        if(size<18){p.width=1;p.depth=1;}
        else if(size<47){p.width=2;p.depth=random.nextBoolean()?1:2;}
        else if(size<78){p.width=2;p.depth=2;}
        else{p.width=3;p.depth=random.nextBoolean()?2:3;}
        if(p.underground&&p.width*p.depth==1)p.width=2;
        if(random.nextBoolean()){int tmp=p.width;p.width=p.depth;p.depth=tmp;}
        int n=p.width*p.depth;p.rooms=new int[n];p.doors=new int[n];
        for(int i=0;i<n;i++)p.rooms[i]=Math.floorMod(type+random.nextInt(12)+i,12);
        p.rooms[0]=type%12;
        p.secretRoom=random.nextInt(n);p.restorationRoom=0;p.signal=Math.floorMod(type-28,6);
        p.puzzle=new int[]{0,1,2};for(int i=2;i>0;i--){int j=random.nextInt(i+1),tmp=p.puzzle[i];p.puzzle[i]=p.puzzle[j];p.puzzle[j]=tmp;}
        // A randomized spanning tree guarantees access between every room. Add occasional loops.
        boolean[] visited=new boolean[n];visited[0]=true;int count=1;
        while(count<n){
            List<int[]> choices=new ArrayList<>();
            for(int i=0;i<n;i++)if(visited[i])for(int dir=0;dir<4;dir++){int j=p.neighbor(i,dir);if(j>=0&&!visited[j])choices.add(new int[]{i,j,dir});}
            int[] edge=choices.get(random.nextInt(choices.size()));p.connect(edge[0],edge[1],edge[2]);visited[edge[1]]=true;count++;
        }
        for(int i=0;i<n;i++)for(int dir:new int[]{1,2}){int j=p.neighbor(i,dir);if(j>=0&&random.nextInt(4)==0)p.connect(i,j,dir);}
        return p;
    }
    public int neighbor(int i,int dir){
        int a=i%width,b=i/width;
        return switch(dir){case 0->b>0?i-width:-1;case 1->a+1<width?i+1:-1;case 2->b+1<depth?i+width:-1;default->a>0?i-1:-1;};
    }
    private void connect(int i,int j,int dir){doors[i]|=1<<dir;doors[j]|=1<<((dir+2)%4);}
    public String origin(){return key(x,z);}
    public int index(int cx,int cz){return cx>=x&&cz>=z&&cx<x+width&&cz<z+depth?(cz-z)*width+cx-x:-1;}
    public List<String> cells(){
        List<String> cells=new ArrayList<>();for(int b=0;b<depth;b++)for(int a=0;a<width;a++)cells.add(key(x+a,z+b));return cells;
    }
    public boolean press(int button){
        if(secretOpened||button<0||button>2)return false;
        if(puzzle[secretProgress]!=button){secretProgress=puzzle[0]==button?1:0;return false;}
        if(++secretProgress==puzzle.length){secretOpened=true;return true;}
        return false;
    }
    public String signalName(){return new String[]{"Низкая гравитация","Погасший свет","Эхо времени","Магнитный резонанс","Холодный контур","Поле регенерации"}[signal];}
    public String clue(){
        String[] symbols={"Луна","Солнце","Звезда"};
        return symbols[puzzle[0]]+" → "+symbols[puzzle[1]]+" → "+symbols[puzzle[2]];
    }
}
