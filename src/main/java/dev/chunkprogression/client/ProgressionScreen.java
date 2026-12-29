package dev.chunkprogression.client;

import dev.chunkprogression.Catalog;
import dev.chunkprogression.Data;
import dev.chunkprogression.Net;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import java.util.*;

public final class ProgressionScreen extends Screen {
    private static final int BG=0xff0d0b19,PANEL=0xff191528,CARD=0xff242039,ACCENT=0xff9e7dff,TEXT=0xffeee9ff,MUTED=0xffb2a9cd,LOCKED=0xff77718c;
    private static final String[] TABS={"Ежедневные","Главные","Уровень","Магазин","Рандом","Территория","Разработчик"};
    private final List<Hit> hits=new ArrayList<>();
    private final Map<String,Float> hover=new HashMap<>();
    private final Map<String,Long> press=new HashMap<>();
    private int tab,scroll,section,centerX,centerZ,selX,selZ,amount=10,adminXp=100,adminChunks=1,adminMission=0;
    private boolean mapInit,selected;
    private int left,top,cw,ch;
    private long opened=System.currentTimeMillis();
    private record Hit(String id,int x,int y,int w,int h,Runnable action){}
    public ProgressionScreen(boolean admin){super(Text.literal("Chunk Progression"));tab=admin?6:0;}
    @Override public boolean shouldPause(){return false;}
    private boolean inside(int mx,int my,int x,int y,int w,int h){return mx>=x&&my>=y&&mx<x+w&&my<y+h;}
    private int mix(int a,int b,float t){
        t=Math.max(0,Math.min(1,t));int r=(int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t),g=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t),bl=(int)((a&255)*(1-t)+(b&255)*t);
        return 0xff000000|(r<<16)|(g<<8)|bl;
    }
    private void text(DrawContext c,String s,int x,int y,int color,int max){if(max>0)c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(s,max),x,y,color);}
    private void button(DrawContext c,String id,String label,int x,int y,int w,int h,int mx,int my,boolean enabled,boolean active,Runnable action){
        if(w<=0||h<=0)return;
        float target=enabled&&inside(mx,my,x,y,w,h)?1:0;
        float a=hover.getOrDefault(id,0f)+(target-hover.getOrDefault(id,0f))*.22f;hover.put(id,a);
        long p=System.currentTimeMillis()-press.getOrDefault(id,0L);
        int base=active?0xff4d3678:0xff2a2342,highlight=0xff5f4695;
        int col=enabled?mix(base,highlight,a):0xff211d30;
        if(p<120)col=mix(col,ACCENT,(120-p)/200f);
        c.fill(x,y,x+w,y+h,col);
        if(active||a>.05)c.fill(x,y,x+2,y+h,mix(col,ACCENT,active?1:a));
        c.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(label,w-8),x+w/2,y+(h-8)/2,enabled?TEXT:LOCKED);
        if(enabled)hits.add(new Hit(id,x,y,w,h,action));
    }
    private void bar(DrawContext c,int x,int y,int w,int h,int n,int total,int color){
        if(w<=0)return;c.fill(x,y,x+w,y+h,0xff3c3453);int fill=(int)((double)Math.max(0,n)/Math.max(1,total)*w);
        if(fill>0)c.fill(x,y,x+Math.min(w,fill),y+h,color);
    }
    private void bg(DrawContext c){
        c.fillGradient(0,0,width,height,0xff0c0918,0xff1c1331);
        for(int i=0;i<110;i++){
            int x=Math.floorMod(i*311+37,width),y=Math.floorMod(i*193+11,height);
            int col=i%9==0?0xff65528b:0xff34284c;c.fill(x,y,x+(i%9==0?2:1),y+1,col);
        }
    }
    @Override public void render(DrawContext c,int mx,int my,float delta){
        hits.clear();bg(c);
        Net.View v=ProgressionClient.view;
        int side=Math.max(85,Math.min(119,width/4));left=side+12;top=47;cw=width-left-10;ch=height-top-10;
        c.fill(5,5,width-5,35,0xef1b152b);c.fill(5,5,7,35,ACCENT);
        text(c,"CHUNK PROGRESSION",12,11,TEXT,width/2-10);
        if(v!=null)text(c,"Ур. "+v.level+"  ◇ "+v.coins+" КС",width/2,11,0xffd2baff,width/2-12);
        c.fill(5,40,side+5,height-5,0xf0181328);
        int tabs=v!=null&&(v.admin||tab==6)?7:6;int step=Math.min(30,Math.max(19,(height-58)/tabs));
        for(int i=0;i<tabs;i++){
            int idx=i;
            button(c,"tab"+i,TABS[i],9,45+i*step,side-8,step-3,mx,my,true,tab==i,()->{tab=idx;scroll=0;});
        }
        if(v==null){text(c,"Ожидание данных сервера...",left,top+10,MUTED,cw);return;}
        if(tab==6&&!v.admin)tab=0;
        c.fill(left-3,top-3,width-5,height-5,0xe0191528);
        switch(tab){
            case 0 -> daily(c,v,mx,my);
            case 1 -> main(c,v,mx,my);
            case 2 -> level(c,v);
            case 3 -> shop(c,v,mx,my);
            case 4 -> roll(c,v,mx,my);
            case 5 -> territory(c,v,mx,my);
            case 6 -> admin(c,v,mx,my);
        }
        if(ProgressionClient.rolling()&&tab!=4){
            c.fill(width-100,height-32,width-8,height-8,0xf0251b40);
            text(c,"Контейнер...",width-94,height-23,ACCENT,82);
        }
        ProgressionClient.drawHud(c);
    }
    private void heading(DrawContext c,String title,String sub){
        text(c,title,left+4,top+4,TEXT,cw-8);text(c,sub,left+4,top+18,MUTED,cw-8);
    }
    private void quest(DrawContext c,Data.Quest q,int x,int y,int w,int h,String prefix){
        c.fill(x,y,x+w,y+h,CARD);c.fill(x,y,x+2,y+h,q.complete?0xff74d9b1:ACCENT);
        text(c,prefix+ProgressionClient.label(q),x+7,y+5,q.complete?0xff8ce0bd:TEXT,w-14);
        text(c,(q.complete?"Выполнено":q.progress+" / "+q.amount)+"   +"+q.xp+" XP  ◇ "+q.coins,x+7,y+19,MUTED,w-14);
        bar(c,x+7,y+h-8,w-14,3,q.progress,q.amount,q.complete?0xff75d7b0:ACCENT);
    }
    private void daily(DrawContext c,Net.View v,int mx,int my){
        long done=v.daily.stream().filter(q->q.complete).count();
        heading(c,"Ежедневные задания",done+" / 3 выполнено • Обновление на рассвете");
        int h=Math.min(48,Math.max(33,(ch-39)/3-4));
        for(int i=0;i<v.daily.size();i++)quest(c,v.daily.get(i),left+4,top+34+i*(h+4),cw-8,h,"");
    }
    private void main(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Главные задания",v.main+" / "+Catalog.MAIN.size()+" выполнено");
        int rows=Math.max(1,(ch-60)/39);int max=Math.max(0,Catalog.MAIN.size()-rows);
        scroll=Math.max(0,Math.min(max,scroll));
        for(int i=0;i<rows;i++){
            int idx=scroll+i;if(idx>=Catalog.MAIN.size())break;
            int y=top+33+i*39;
            if(idx==v.main&&v.active!=null)quest(c,v.active,left+4,y,cw-8,35,(idx+1)+". ");
            else{
                Catalog.Spec spec=Catalog.MAIN.get(idx);Data.Quest q=new Data.Quest(spec.kind(),spec.target(),spec.amount(),0,0);
                boolean done=idx<v.main;c.fill(left+4,y,left+cw-4,y+35,done?0xff20352f:0xff1e1b2c);
                text(c,(idx+1)+". "+ProgressionClient.label(q),left+10,y+5,done?0xff8bdbb4:LOCKED,cw-20);
                text(c,done?"Выполнено":"Закрыто",left+10,y+19,done?0xff8bdbb4:LOCKED,cw-20);
            }
        }
        int y=height-29;int bw=Math.max(26,(cw-16)/3);
        button(c,"prev","↑",left+5,y,bw,18,mx,my,scroll>0,false,()->scroll=Math.max(0,scroll-rows));
        button(c,"active","Текущее",left+7+bw,y,bw,18,mx,my,true,false,()->scroll=Math.max(0,Math.min(max,v.main)));
        button(c,"next","↓",left+9+bw*2,y,bw,18,mx,my,scroll<max,false,()->scroll=Math.min(max,scroll+rows));
    }
    private void level(DrawContext c,Net.View v){
        heading(c,"Твой уровень","Максимум: 100");
        int x=left+10,y=top+40,w=cw-20;
        c.fill(x,y,x+w,y+59,CARD);
        c.getMatrices().push();c.getMatrices().translate(x+10,y+10,0);c.getMatrices().scale(2,2,1);
        c.drawTextWithShadow(textRenderer,Integer.toString(v.level),0,0,ACCENT);c.getMatrices().pop();
        text(c,v.level>=100?"Максимальный уровень":v.xp+" / "+v.xpRequired+" XP",x+10,y+34,TEXT,w-20);
        bar(c,x+10,y+48,w-20,4,v.level>=100?1:v.xp,v.level>=100?1:v.xpRequired,ACCENT);
        text(c,"Космоны: "+v.coins,x,y+70,TEXT,w);
        text(c,"Крутки: "+v.rolls,x,y+84,TEXT,w);
        int next=v.shop.stream().filter(o->o.level()>v.level).mapToInt(Catalog.Offer::level).min().orElse(100);
        text(c,"Следующая разблокировка: уровень "+next,x,y+101,MUTED,w);
    }
    private void shop(DrawContext c,Net.View v,int mx,int my){
        List<String> deps=v.shop.stream().map(Catalog.Offer::department).distinct().toList();
        if(deps.isEmpty())return;section=Math.min(section,deps.size()-1);
        String dep=deps.get(section);int dl=v.shop.stream().filter(o->o.department().equals(dep)).findFirst().orElseThrow().departmentLevel();
        heading(c,"Магазин","◇ "+v.coins+" Космонов");
        int y=top+32;
        button(c,"deptPrev","‹",left+4,y,19,19,mx,my,section>0,false,()->{section--;scroll=0;});
        button(c,"dept",dep+" • Ур. "+dl,left+25,y,cw-50,19,mx,my,true,true,()->{section=(section+1)%deps.size();scroll=0;});
        button(c,"deptNext","›",left+cw-23,y,19,19,mx,my,section<deps.size()-1,false,()->{section++;scroll=0;});
        List<Integer> indices=new ArrayList<>();for(int i=0;i<v.shop.size();i++)if(v.shop.get(i).department().equals(dep))indices.add(i);
        int rows=Math.max(1,(ch-78)/36),max=Math.max(0,indices.size()-rows);scroll=Math.max(0,Math.min(max,scroll));
        for(int row=0;row<rows&&scroll+row<indices.size();row++){
            int index=indices.get(scroll+row);Catalog.Offer o=v.shop.get(index);boolean available=v.level>=o.level()&&v.level>=o.departmentLevel();
            int yy=top+55+row*36,x=left+4,w=cw-8,bw=Math.min(64,w/3);
            c.fill(x,yy,x+w,yy+32,available?CARD:0xff211c30);
            c.drawItem(ProgressionClient.stack(o.item()),x+5,yy+7);
            text(c,ProgressionClient.itemName(o.item())+" ×"+o.count(),x+25,yy+4,available?TEXT:LOCKED,w-bw-32);
            text(c,"Ур. "+o.level()+" • "+o.price()+" КС",x+25,yy+17,MUTED,w-bw-32);
            button(c,"buy"+index,available?"Купить":"Закрыто",x+w-bw-3,yy+5,bw,22,mx,my,available&&v.coins>=o.price(),false,()->{Net.Request r=new Net.Request("buy");r.index=index;ProgressionClient.request(r);});
        }
        button(c,"shopUp","↑",left+5,height-29,(cw-14)/2,18,mx,my,scroll>0,false,()->scroll=Math.max(0,scroll-rows));
        button(c,"shopDown","↓",left+7+(cw-14)/2,height-29,(cw-14)/2,18,mx,my,scroll<max,false,()->scroll=Math.min(max,scroll+rows));
    }
    private void roll(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Космический контейнер","Доступно круток: "+v.rolls);
        Net.Message result=ProgressionClient.rollMessage();
        int cx=left+cw/2,cy=top+Math.min(85,Math.max(52,ch/2-12));
        long elapsed=ProgressionClient.rollElapsed();boolean animation=ProgressionClient.rolling();
        int color=result==null?ACCENT:animation?mix(ACCENT,0xffe3c8ff,(float)(.5+.5*Math.sin(elapsed/80d))):ProgressionClient.rarityColor(result.rarity());
        int r=animation?24+(int)(Math.sin(elapsed/130d)*4):24;
        for(int i=0;i<32;i++){double a=i*Math.PI/16+(animation?elapsed/450d:0);int x=cx+(int)(Math.cos(a)*(r+12)),y=cy+(int)(Math.sin(a)*(r+7));c.fill(x,y,x+2,y+2,color);}
        Identifier texture=Identifier.of("chunkprogression",result!=null&&(!animation||elapsed>1100)?"textures/gui/container_open.png":"textures/gui/container_closed.png");
        int iconSize=animation?44+(int)(Math.sin(elapsed/105d)*4):48;
        c.drawTexture(texture,cx-iconSize/2,cy-iconSize/2,iconSize,iconSize,0f,0f,64,64,64,64);
        if(result!=null&&!animation){
            c.getMatrices().push();c.getMatrices().translate(cx-16,cy-25,0);c.getMatrices().scale(2,2,1);c.drawItem(ProgressionClient.stack(result.item()),0,0);c.getMatrices().pop();
            c.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(ProgressionClient.itemName(result.item()),cw-16),cx,cy+r+7,TEXT);
            c.drawCenteredTextWithShadow(textRenderer,ProgressionClient.rarityName(result.rarity()),cx,cy+r+19,color);
        }else{
            
            c.drawCenteredTextWithShadow(textRenderer,animation?"Открытие...":"",cx,cy+r+9,MUTED);
        }
        int y=height-36,bw=(cw-14)/2;
        button(c,"rollBlock","Случайный блок",left+5,y,bw,24,mx,my,!animation&&v.rolls>0,false,()->ProgressionClient.request(new Net.Request("roll_block")));
        button(c,"rollItem","Случайный предмет",left+7+bw,y,bw,24,mx,my,!animation&&v.rolls>0,false,()->ProgressionClient.request(new Net.Request("roll_item")));
    }
    private boolean adjacent(Set<String> open,int x,int z){return open.contains(Data.key(x+1,z))||open.contains(Data.key(x-1,z))||open.contains(Data.key(x,z+1))||open.contains(Data.key(x,z-1));}
    private void territory(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Территория",v.dimension.replace("minecraft:","")+" • ◇ "+v.coins);
        if(!mapInit){centerX=v.playerX;centerZ=v.playerZ;mapInit=true;}
        Set<String> open=new HashSet<>(v.open.getOrDefault(v.dimension,List.of()));
        Map<String,Net.FundView> funds=v.funds.getOrDefault(v.dimension,Map.of());
        int cell=Math.max(9,Math.min(20,Math.min((cw-20)/9,(ch-91)/7)));
        int size=7*cell,x=left+cw/2-size/2,y=top+50;
        button(c,"mapL","‹",left+4,top+30,20,17,mx,my,true,false,()->centerX-=3);
        button(c,"mapU","↑",left+26,top+30,20,17,mx,my,true,false,()->centerZ-=3);
        button(c,"mapC","К игроку",left+48,top+30,Math.max(24,cw-98),17,mx,my,true,false,()->{centerX=v.playerX;centerZ=v.playerZ;});
        button(c,"mapD","↓",left+cw-46,top+30,20,17,mx,my,true,false,()->centerZ+=3);
        button(c,"mapR","›",left+cw-24,top+30,20,17,mx,my,true,false,()->centerX+=3);
        for(int dz=-3;dz<=3;dz++)for(int dx=-3;dx<=3;dx++){
            int ax=centerX+dx,az=centerZ+dz,px=x+(dx+3)*cell,py=y+(dz+3)*cell;
            String k=Data.key(ax,az);boolean isOpen=open.contains(k),edge=!isOpen&&adjacent(open,ax,az);
            int base=isOpen?0xff397a73:edge?0xff553a82:0xff221d32;
            if(selected&&selX==ax&&selZ==az)c.fill(px-1,py-1,px+cell,py+cell,0xfff0cdff);
            if(edge&&inside(mx,my,px,py,cell,cell))base=0xff885cb9;
            c.fill(px,py,px+cell-1,py+cell-1,base);
            if(ax==v.playerX&&az==v.playerZ)c.fill(px+cell/2-2,py+cell/2-2,px+cell/2+2,py+cell/2+2,TEXT);
            if(funds.containsKey(k))c.fill(px+1,py+cell-4,px+cell-2,py+cell-2,0xffe0bd71);
            if(edge)hits.add(new Hit("chunk"+k,px,py,cell-1,cell-1,()->{selected=true;selX=ax;selZ=az;}));
        }
        int yy=y+size+4;
        if(selected&&!open.contains(Data.key(selX,selZ))&&adjacent(open,selX,selZ)){
            Net.FundView f=funds.get(Data.key(selX,selZ));long cost=f==null?v.nextCost:f.cost(),paid=f==null?0:f.paid();
            text(c,"("+selX+", "+selZ+")   "+paid+" / "+cost+" КС",left+4,yy,TEXT,cw-8);bar(c,left+4,yy+12,cw-8,3,(int)paid,(int)cost,ACCENT);
            int by=height-29,bw=(cw-18)/4;
            button(c,"minus","-10",left+4,by,bw,18,mx,my,true,false,()->amount=Math.max(1,amount-10));
            button(c,"amount",Integer.toString(amount),left+6+bw,by,bw,18,mx,my,true,false,()->amount=(int)Math.min(1000000,Math.max(1,Math.min(v.coins,cost-paid))));
            button(c,"plus","+10",left+8+bw*2,by,bw,18,mx,my,true,false,()->amount=Math.min(1000000,amount+10));
            button(c,"fund","Внести",left+10+bw*3,by,bw,18,mx,my,v.coins>0&&cost>paid,false,()->{Net.Request r=new Net.Request("contribute");r.dimension=v.dimension;r.x=selX;r.z=selZ;r.amount=amount;ProgressionClient.request(r);});
        }else text(c,"Выбери фиолетовый соседний чанк",left+4,yy,MUTED,cw-8);
    }
    private void admin(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Разработчик","Доступ только для оператора");
        int y=top+34,bw=(cw-16)/3;
        button(c,"xpMinus","-100 XP",left+4,y,bw,21,mx,my,true,false,()->adminXp=Math.max(100,adminXp-100));
        button(c,"xpAmount","+"+adminXp+" XP",left+6+bw,y,bw,21,mx,my,true,false,()->{Net.Request r=new Net.Request("admin_xp");r.amount=adminXp;ProgressionClient.request(r);});
        button(c,"xpPlus","+100 XP",left+8+bw*2,y,bw,21,mx,my,true,false,()->adminXp=Math.min(1000000,adminXp+100));
        y+=25;
        button(c,"dailyRefresh","Обновить ежедневные",left+4,y,cw-8,20,mx,my,true,false,()->ProgressionClient.request(new Net.Request("admin_daily")));
        y+=24;
        if(adminMission==0)adminMission=Math.min(100,v.main+1);
        button(c,"missionMinus","‹",left+4,y,bw,20,mx,my,true,false,()->adminMission=Math.max(1,adminMission-1));
        button(c,"mainDone","Главное #"+adminMission,left+6+bw,y,bw,20,mx,my,true,false,()->{Net.Request r=new Net.Request("admin_main_at");r.index=adminMission;ProgressionClient.request(r);adminMission=Math.min(100,adminMission+1);});
        button(c,"missionPlus","›",left+8+bw*2,y,bw,20,mx,my,true,false,()->adminMission=Math.min(100,adminMission+1));
        y+=24;for(int i=0;i<3;i++){int idx=i;button(c,"dailyDone"+i,"Daily "+(i+1),left+4+i*(bw+2),y,bw,20,mx,my,i<v.daily.size()&&!v.daily.get(i).complete,false,()->{Net.Request r=new Net.Request("admin_complete");r.index=idx;ProgressionClient.request(r);});}
        y+=24;button(c,"chunkMinus","-1",left+4,y,bw,20,mx,my,true,false,()->adminChunks=Math.max(1,adminChunks-1));
        button(c,"chunkOpen","Открыть "+adminChunks,left+6+bw,y,bw,20,mx,my,true,false,()->{Net.Request r=new Net.Request("admin_chunks");r.amount=adminChunks;ProgressionClient.request(r);});
        button(c,"chunkPlus","+1",left+8+bw*2,y,bw,20,mx,my,true,false,()->adminChunks=Math.min(32,adminChunks+1));
    }
    @Override public boolean mouseClicked(double mouseX,double mouseY,int button){
        if(button==0)for(int i=hits.size()-1;i>=0;i--){Hit h=hits.get(i);if(inside((int)mouseX,(int)mouseY,h.x,h.y,h.w,h.h)){press.put(h.id,System.currentTimeMillis());ProgressionClient.click();h.action.run();return true;}}
        return super.mouseClicked(mouseX,mouseY,button);
    }
    @Override public boolean mouseScrolled(double mouseX,double mouseY,double horizontal,double vertical){
        if(tab==1||tab==3){scroll=Math.max(0,scroll+(vertical>0?-1:1));return true;}return super.mouseScrolled(mouseX,mouseY,horizontal,vertical);
    }
}
