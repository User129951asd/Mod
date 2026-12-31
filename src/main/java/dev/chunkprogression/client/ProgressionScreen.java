package dev.chunkprogression.client;

import dev.chunkprogression.Catalog;
import dev.chunkprogression.Campaign;
import dev.chunkprogression.Territory;
import dev.chunkprogression.Data;
import dev.chunkprogression.Net;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.text.OrderedText;
import net.minecraft.util.Identifier;
import java.util.*;
import java.util.function.IntConsumer;

/** A centered, responsive cosmic menu. Coordinates are in an independent logical design space. */
public final class ProgressionScreen extends Screen {
    private static final int W=540,H=316,L=143,T=12,CW=W-L-10,CH=H-T-10,B=H-12;
    private static final int DAILY=0,MAIN=1,SHOP=2,ROLL=3,MAP=4,STORY=5,SKILLS=6,ARCHIVE=7,ADMIN=8;
    private static final int PANEL=0xa8141123,CARD=0xe41c1f39,ACCENT=0xffa394ff,TEXT=0xfff6f0ff,MUTED=0xffc2b6d9,LOCKED=0xff88809c,GOLD=0xffe9c98a,GREEN=0xff70e2d1;
    private static final String[] TABS={"Ежедневные","Главные","Магазин","Крутки","Территория","Сюжет","Навыки","Архив","Разработчик"};
    private static final Identifier NEBULA=Identifier.of("chunkprogression","textures/gui/nebula.png");
    private static final Identifier CONTAINER=Identifier.of("chunkprogression","textures/gui/container_closed.png");
    private static final class Memory {
        int branch,node,book,page;final LinkedHashSet<String> selection=new LinkedHashSet<>();
        int tab=DAILY,mainScroll=0,section=0,statsScroll=0,changeScroll=0,adminScroll=0;
        final int[] shopScroll=new int[5];
        boolean stats,changelog,showLocked,mapInit,selected;
        String dimension="";
        double mapCenterX,mapCenterZ;
        int selX,selZ,cell=23,amount=10;
    }
    private static Memory m=new Memory();
    public static void resetSession(){m=new Memory();}
    private final List<Hit> hits=new ArrayList<>();
    private final Map<String,Float> hover=new HashMap<>();
    private final Map<String,Long> press=new HashMap<>();
    private int adminXp=100,adminChunks=1,adminMission=0;
    private double scale=1,ox,oy;
    private int mapX,mapY,mapW,mapH,sliderX,sliderY,sliderW,sliderMax;
    private boolean mapEnabled,mapDrag,sliderDrag,scrollDrag;
    private double downX,downY,travel;
    private ScrollArea scrollArea;
    private record Hit(String id,int x,int y,int w,int h,Runnable action){}
    private record ScrollArea(int x,int y,int w,int h,int max,IntConsumer set){}
    public ProgressionScreen(boolean admin){
        super(Text.literal("Chunk Progression"));
        if(admin){m.tab=ADMIN;m.changelog=false;}
    }
    @Override public boolean shouldPause(){return false;}
    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers){
        if(ProgressionClient.isMenuKey(keyCode,scanCode)){close();return true;}
        return super.keyPressed(keyCode,scanCode,modifiers);
    }
    private static boolean inside(double mx,double my,int x,int y,int w,int h){return mx>=x&&my>=y&&mx<x+w&&my<y+h;}
    private int mix(int a,int b,float t){
        t=Math.max(0,Math.min(1,t));int aa=(int)(((a>>>24)&255)*(1-t)+((b>>>24)&255)*t),r=(int)(((a>>16)&255)*(1-t)+((b>>16)&255)*t),g=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t),bl=(int)((a&255)*(1-t)+(b&255)*t);
        return (aa<<24)|(r<<16)|(g<<8)|bl;
    }
    private void text(DrawContext c,String s,int x,int y,int color,int max){
        if(max>0)c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(s,max),x,y,color);
    }
    private void centered(DrawContext c,String s,int x,int y,int color,int max){
        c.drawCenteredTextWithShadow(textRenderer,textRenderer.trimToWidth(s,max),x,y,color);
    }
    private void title(DrawContext c,String title,int x,int y){
        c.getMatrices().push();c.getMatrices().translate(x,y,0);c.getMatrices().scale(1.3f,1.3f,1);c.drawTextWithShadow(textRenderer,title,0,0,TEXT);c.getMatrices().pop();
    }
    private void button(DrawContext c,String id,String label,int x,int y,int w,int h,int mx,int my,boolean enabled,boolean active,Runnable action){
        if(w<=0||h<=0)return;
        float target=enabled&&inside(mx,my,x,y,w,h)?1:0;
        float a=hover.getOrDefault(id,0f)+(target-hover.getOrDefault(id,0f))*.24f;hover.put(id,a);
        long p=System.currentTimeMillis()-press.getOrDefault(id,0L);
        int base=active?0xf047397b:0xc521213b,highlight=0xff6c51a0;
        int col=enabled?mix(base,highlight,a):0xa6231d30;
        if(p<125)col=mix(col,ACCENT,(125-p)/210f);
        c.fillGradient(x,y,x+w,y+h,col,mix(col,0xff100c22,.17f));
        c.fill(x,y,x+w,y+1,active?ACCENT:mix(0x774d3c70,ACCENT,a*.65f));
        if(active)c.fill(x,y,x+2,y+h,ACCENT);
        centered(c,label,x+w/2,y+(h-8)/2,enabled?TEXT:LOCKED,w-8);
        if(enabled)hits.add(new Hit(id,x,y,w,h,action));
    }
    private void bar(DrawContext c,int x,int y,int w,int h,long n,long total,int color){
        if(w<=0)return;c.fill(x,y,x+w,y+h,0xff3a304e);int fill=(int)(Math.max(0,Math.min(1,(double)n/Math.max(1,total)))*w);
        if(fill>0)c.fillGradient(x,y,x+fill,y+h,color,mix(color,0xff1d1635,.25f));
    }
    private void card(DrawContext c,int x,int y,int w,int h,int accent){
        c.fillGradient(x,y,x+w,y+h,CARD,0xe51b172b);c.fill(x,y,x+2,y+h,accent);c.fill(x+2,y,x+w,y+1,0x80564673);
    }
    private void scissor(DrawContext c,int x,int y,int w,int h){
        c.enableScissor((int)Math.floor(ox+x*scale),(int)Math.floor(oy+y*scale),(int)Math.ceil(ox+(x+w)*scale),(int)Math.ceil(oy+(y+h)*scale));
    }
    @Override public void render(DrawContext c,int mouseX,int mouseY,float delta){
        hits.clear();scrollArea=null;mapEnabled=false;sliderMax=0;
        scale=Math.min(width*.70/W,height*.70/H);ox=(width-W*scale)/2;oy=(height-H*scale)/2;
        int mx=(int)Math.floor((mouseX-ox)/scale),my=(int)Math.floor((mouseY-oy)/scale);
        c.fill(0,0,width,height,0x24000000); // keep the world visible around the centered panel
        c.getMatrices().push();c.getMatrices().translate(ox,oy,0);c.getMatrices().scale((float)scale,(float)scale,1);
        c.fill(-2,-2,W+2,H+2,0xff50406d);
        c.drawTexture(NEBULA,0,0,W,H,0f,0f,720,420,720,420);
        c.fillGradient(0,0,W,H,0x2a100c20,0x7a120e25);
        c.fill(8,8,L-6,H-8,0xb4121020);c.fill(L-3,8,W-8,H-8,PANEL);
        Net.View v=ProgressionClient.view;
        if(v!=null){
            if((m.tab==ADMIN&&!v.admin)||(m.tab==SHOP&&v.level<Catalog.SHOP_LEVEL))m.tab=DAILY;
            if(!v.admin)m.showLocked=false;
            profile(c,v);
        }else text(c,"Подключение...",16,24,MUTED,L-28);
        int y=84;
        int tabs=v!=null&&v.admin?9:8;
        for(int i=0;i<tabs;i++){
            int tab=i;boolean shopLocked=i==SHOP&&(v==null||v.level<Catalog.SHOP_LEVEL);
            String label=shopLocked?"Магазин · ур. 15":TABS[i];
            button(c,"tab"+i,label,14,y+i*22,L-26,20,mx,my,!shopLocked,!m.changelog&&m.tab==i,()->{m.tab=tab;m.changelog=false;});
        }
        button(c,"changes","Ченджлог",14,H-31,L-26,17,mx,my,true,m.changelog,()->m.changelog=!m.changelog);
        if(v==null)text(c,"Ожидание данных сервера...",L+9,T+14,MUTED,CW-18);
        else if(m.changelog)changelog(c,mx,my);
        else switch(m.tab){
            case DAILY->daily(c,v,mx,my);
            case MAIN->main(c,v,mx,my);
            case SHOP->shop(c,v,mx,my);
            case ROLL->roll(c,v,mx,my);
            case MAP->territory(c,v,mx,my);
            case STORY->story(c,v,mx,my);
            case SKILLS->skills(c,v,mx,my);
            case ARCHIVE->archive(c,v,mx,my);
            case ADMIN->admin(c,v,mx,my);
            default->m.tab=DAILY;
        }
        c.getMatrices().pop();
        ProgressionClient.drawHud(c);
    }
    private void profile(DrawContext c,Net.View v){
        card(c,14,14,L-26,63,ACCENT);
        text(c,"Уровень "+v.level,22,22,TEXT,L-42);
        bar(c,22,36,L-43,6,v.level>=100&&!v.profile.unbound?1:v.xp,v.level>=100&&!v.profile.unbound?1:v.xpRequired,ACCENT);
        text(c,v.level>=100&&!v.profile.unbound?"MAX":v.xp+" / "+v.xpRequired+" XP",22,46,MUTED,L-42);
        text(c,"◇ "+v.coins+" КС",22,61,GOLD,L-42);
    }
    private void heading(DrawContext c,String heading,String sub){
        title(c,heading,L+9,T+7);text(c,sub,L+9,T+25,MUTED,CW-18);
    }
    private void pin(DrawContext c,String key,boolean pinned,int x,int y,int mx,int my,Runnable action){
        button(c,key,pinned?"Открепить":"Закрепить",x,y,71,18,mx,my,true,pinned,action);
    }
    private void quest(DrawContext c,Data.Quest q,int x,int y,int w,int h,String prefix,int mx,int my,boolean pinned,Runnable pinAction){
        card(c,x,y,w,h,q.complete?GREEN:ACCENT);
        text(c,prefix+ProgressionClient.label(q),x+8,y+6,q.complete?GREEN:TEXT,w-(pinAction==null?17:94));
        text(c,(q.complete?"Выполнено":q.progress+" / "+q.amount)+"   ·   +"+q.xp+" XP   ·   +"+q.coins+" КС",x+8,y+22,MUTED,w-16);
        bar(c,x+8,y+h-8,w-16,4,q.progress,q.amount,q.complete?GREEN:ACCENT);
        if(pinAction!=null)pin(c,"pin"+prefix+q.kind+q.target,pinned,x+w-77,y+3,mx,my,pinAction);
    }
    private void daily(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Ежедневные задания","До обновления: "+ProgressionClient.timer(v));
        int n=0;
        for(int i=0;i<v.daily.size()&&i<3;i++){
            Data.Quest q=v.daily.get(i);if(q.complete)continue;
            final int index=i;boolean pinned=(v.pinnedDailies&(1<<i))!=0;
            quest(c,q,L+9,T+47+n*67,CW-18,59,"",mx,my,pinned,()->{
                Net.Request r=new Net.Request("pin_daily");r.index=index;r.amount=pinned?0:1;ProgressionClient.request(r);
            });n++;
        }
        if(n==0){
            c.fill(L+9,T+80,L+CW-9,T+151,0xa0221937);
            centered(c,"Дождитесь обновления заданий",L+CW/2,T+109,TEXT,CW-30);
        }
    }
    private void scrollbar(DrawContext c,int x,int y,int h,int position,int max,int visible,IntConsumer setter){
        if(max<=0)return;
        int thumb=Math.max(12,(int)((long)h*visible/(visible+max))),ty=y+(int)((long)(h-thumb)*position/max);
        c.fill(x,y,x+5,y+h,0xff302844);
        c.fill(x,ty,x+5,ty+thumb,ACCENT);scrollArea=new ScrollArea(x-3,y,11,h,max,setter);
    }
    private void main(DrawContext c,Net.View v,int mx,int my){
        boolean reveal=v.admin&&m.showLocked;
        heading(c,"Главные задания",v.main+" / 100 выполнено"+(reveal?"  ·  Просмотр разработчика":""));
        int count=reveal?Catalog.MAIN.size():Math.min(Catalog.MAIN.size(),v.main+(v.active!=null?1:0));
        int rows=5,max=Math.max(0,count-rows);m.mainScroll=Math.max(0,Math.min(max,m.mainScroll));
        for(int row=0;row<rows&&m.mainScroll+row<count;row++){
            int idx=m.mainScroll+row,y=T+43+row*43;int x=L+9,w=CW-25;
            if(idx==v.main&&v.active!=null){
                boolean pinned=v.pinMain;
                quest(c,v.active,x,y,w,40,(idx+1)+". ",mx,my,pinned,()->{
                    Net.Request r=new Net.Request("pin_main");r.amount=pinned?0:1;ProgressionClient.request(r);
                });
            }else{
                Catalog.Spec spec=Catalog.MAIN.get(idx);Data.Quest q=new Data.Quest(spec.kind(),spec.target(),spec.amount(),0,0);
                boolean done=idx<v.main;card(c,x,y,w,40,done?GREEN:LOCKED);
                text(c,(idx+1)+". "+ProgressionClient.label(q),x+8,y+7,done?TEXT:LOCKED,w-16);
                text(c,done?"Выполнено":"Не разблокировано",x+8,y+23,done?GREEN:LOCKED,w-16);
            }
        }
        scrollbar(c,L+CW-12,T+43,212,m.mainScroll,max,rows,n->m.mainScroll=n);
        if(count==0)centered(c,"Все задания завершены",L+CW/2,T+100,GREEN,CW-30);
        // The arrows jump to the beginning/end, not just one page.
        int yy=B-24,bw=(CW-28)/3;
        button(c,"mainTop","↑ В начало",L+9,yy,bw,20,mx,my,m.mainScroll>0,false,()->m.mainScroll=0);
        button(c,"mainCurrent","Текущее",L+12+bw,yy,bw,20,mx,my,true,false,()->m.mainScroll=Math.min(max,Math.max(0,v.main-rows+1)));
        button(c,"mainBottom","↓ В конец",L+15+bw*2,yy,bw,20,mx,my,m.mainScroll<max,false,()->m.mainScroll=max);
    }
    private void shop(DrawContext c,Net.View v,int mx,int my){
        if(v.level<Catalog.SHOP_LEVEL){heading(c,"Магазин","Откроется на 15 уровне");return;}
        heading(c,"Магазин",v.coins+" Космонов");
        List<String> deps=v.shop.stream().map(Catalog.Offer::department).distinct().toList();if(deps.isEmpty())return;
        m.section=Math.min(m.section,deps.size()-1);
        int bw=(CW-26)/deps.size(),start=L+9;
        for(int i=0;i<deps.size();i++){
            int idx=i;String dep=deps.get(i);int dl=v.shop.stream().filter(o->o.department().equals(dep)).findFirst().orElseThrow().departmentLevel();
            button(c,"dept"+i,dep+" "+dl,start+i*(bw+1),T+40,bw,22,mx,my,true,m.section==i,()->m.section=idx);
        }
        String dep=deps.get(m.section);
        List<Integer> ids=new ArrayList<>();for(int i=0;i<v.shop.size();i++)if(v.shop.get(i).department().equals(dep))ids.add(i);
        int rows=6,max=Math.max(0,ids.size()-rows),section=m.section;
        int scroll=m.shopScroll[section]=Math.min(max,Math.max(0,m.shopScroll[section]));
        for(int row=0;row<rows&&scroll+row<ids.size();row++){
            int index=ids.get(scroll+row);Catalog.Offer o=v.shop.get(index);
            int x=L+9,y=T+70+row*34,w=CW-25;boolean available=v.level>=o.level()&&v.level>=o.departmentLevel();
            card(c,x,y,w,31,available?ACCENT:LOCKED);
            c.drawItem(ProgressionClient.stack(o.item()),x+7,y+7);
            text(c,ProgressionClient.itemName(o.item())+" ×"+o.count(),x+28,y+4,available?TEXT:LOCKED,w-116);
            text(c,"Уровень "+o.level()+"   ·   "+o.price()+" КС",x+28,y+17,MUTED,w-116);
            button(c,"buy"+index,available?"Купить":"Закрыто",x+w-73,y+5,66,21,mx,my,available&&v.coins>=o.price(),false,()->{
                Net.Request r=new Net.Request("buy");r.index=index;ProgressionClient.request(r);
            });
        }
        scrollbar(c,L+CW-12,T+70,201,scroll,max,rows,n->m.shopScroll[section]=n);
    }
    private double tierChance(Net.View v,int tier,boolean blocks){
        int[] pools=blocks?v.blockPools:v.itemPools,weights=v.rarityWeights;
        if(tier<0||tier>=4||pools[tier]<=0)return 0;
        int total=0;for(int i=0;i<4;i++)if(pools[i]>0)total+=weights[i];
        return total<=0?0:100.0*weights[tier]/total;
    }
    private String percent(double n){return String.format(Locale.ROOT,n<.1?"%.3f%%":n<1?"%.2f%%":"%.1f%%",n);}
    private void roll(DrawContext c,Net.View v,int mx,int my){
        heading(c,m.stats?"Статистика круток":"Космические контейнеры","Доступно круток: "+v.rolls+"   ·   "+v.coins+" КС");
        button(c,"stats",m.stats?"Назад":"Статистика",L+CW-91,T+4,82,19,mx,my,true,m.stats,()->m.stats=!m.stats);
        if(m.stats){statistics(c,v,mx,my);return;}
        int x=L+9,y=T+58,w=CW-18,h=83,cx=x+w/2;
        c.fillGradient(x,y,x+w,y+h,0xef0e0c1e,0xf0251a45);
        c.fill(x,y,x+w,y+1,0xff6b5298);
        Net.Message result=ProgressionClient.rollMessage();
        List<ProgressionClient.RollCard> cards=ProgressionClient.rollCards();
        if(cards.isEmpty()){
            c.drawTexture(CONTAINER,cx-34,y+7,68,68,0f,0f,64,64,64,64);
        }else{
            int tile=59;double position=ProgressionClient.rollPosition();ProgressionClient.rouletteSound(position);
            double start=cx-(position+.5)*tile;
            scissor(c,x+2,y+2,w-4,h-4);
            int lo=Math.max(0,(int)Math.floor((x-start)/tile)-1),hi=Math.min(cards.size(),(int)Math.ceil((x+w-start)/tile)+1);
            for(int i=lo;i<hi;i++){
                ProgressionClient.RollCard rc=cards.get(i);int px=(int)Math.round(start+i*tile)+2,yy=y+8;
                int color=ProgressionClient.rarityColor(rc.rarity());
                boolean winner=i==ProgressionClient.ROLL_TARGET&&!ProgressionClient.rolling();
                c.fillGradient(px,yy,px+tile-4,yy+65,winner?mix(0xff242039,color,.3f):0xff2b2340,0xff141023);
                c.fill(px,yy+62,px+tile-4,yy+65,color);
                if(winner){c.fill(px,yy,px+tile-4,yy+2,color);c.fill(px,yy,px+2,yy+65,color);}
                c.getMatrices().push();c.getMatrices().translate(px+(tile-4)/2f-12,yy+12,0);c.getMatrices().scale(1.5f,1.5f,1);
                c.drawItem(ProgressionClient.stack(rc.item()),0,0);c.getMatrices().pop();
                centered(c,ProgressionClient.itemName(rc.item()),px+(tile-4)/2,yy+46,TEXT,tile-8);
            }
            c.disableScissor();
            // Original violet aiming line, centered on the server-selected winner.
            c.fill(cx-1,y-4,cx+1,y+h+4,GOLD);c.fill(cx-4,y-4,cx+4,y-1,GOLD);c.fill(cx-4,y+h+1,cx+4,y+h+4,GOLD);
        }
        if(result!=null&&!ProgressionClient.rolling()){
            int col=ProgressionClient.rarityColor(result.rarity());
            centered(c,ProgressionClient.itemName(result.item()),cx,y+h+15,TEXT,w-8);
            centered(c,ProgressionClient.rarityName(result.rarity()),cx,y+h+29,col,w-8);
        }else if(ProgressionClient.rollBusy())centered(c,"Открытие контейнера...",cx,y+h+17,MUTED,w-8);
        else centered(c,"Выберите блок или предмет",cx,y+h+17,MUTED,w-8);
        int yy=B-55,bw=(w-7)/2;
        button(c,"rollBlock","Случайный блок",x,yy,bw,24,mx,my,!ProgressionClient.rollBusy()&&v.rolls>0,false,()->ProgressionClient.startRoll(true));
        button(c,"rollItem","Случайный предмет",x+bw+7,yy,bw,24,mx,my,!ProgressionClient.rollBusy()&&v.rolls>0,false,()->ProgressionClient.startRoll(false));
        button(c,"buyRoll","Купить крутку · "+v.rollCost+" КС",x,yy+29,w,22,mx,my,v.coins>=v.rollCost&&!ProgressionClient.rollBusy(),false,()->ProgressionClient.request(new Net.Request("buy_roll")));
    }
    private void statistics(DrawContext c,Net.View v,int mx,int my){
        int x=L+9,w=CW-18,box=(w-9)/4;
        for(int i=0;i<4;i++){
            int xx=x+i*(box+3),col=ProgressionClient.rarityColor(i);double block=tierChance(v,i,true),item=tierChance(v,i,false);
            card(c,xx,T+45,box,44,col);
            text(c,ProgressionClient.rarityName(i),xx+6,T+51,col,box-10);
            text(c,"Блок: "+percent(block),xx+6,T+64,TEXT,box-10);
            text(c,"Предм: "+percent(item),xx+6,T+76,MUTED,box-10);
        }
        text(c,"Получено: "+v.totalRolls+"   ·   История с версии 0.2.0",x,T+99,TEXT,w);
        List<Map.Entry<String,Data.RollRecord>> history=new ArrayList<>(v.rollHistory.entrySet());
        history.sort(Comparator.<Map.Entry<String,Data.RollRecord>>comparingInt(e->e.getValue().rarity).reversed().thenComparing(e->ProgressionClient.itemName(e.getKey())));
        int rows=5,max=Math.max(0,history.size()-rows);m.statsScroll=Math.max(0,Math.min(max,m.statsScroll));
        if(history.isEmpty()){centered(c,"История пока пуста",L+CW/2,T+165,MUTED,w);return;}
        for(int i=0;i<rows&&m.statsScroll+i<history.size();i++){
            var e=history.get(m.statsScroll+i);Data.RollRecord r=e.getValue();int yy=T+115+i*34;int col=ProgressionClient.rarityColor(r.rarity);
            card(c,x,yy,w-7,31,col);c.drawItem(ProgressionClient.stack(e.getKey()),x+7,yy+6);
            int[] pools=r.blocks?v.blockPools:v.itemPools;
            int tier=Math.max(0,Math.min(3,r.rarity));double chance=pools[tier]>0?tierChance(v,tier,r.blocks)/pools[tier]:0;
            text(c,ProgressionClient.itemName(e.getKey())+" ×"+r.count,x+28,yy+5,TEXT,w-40);
            text(c,ProgressionClient.rarityName(r.rarity)+" · "+percent(chance)+" на предмет",x+28,yy+17,col,w-40);
        }
        scrollbar(c,L+CW-12,T+115,167,m.statsScroll,max,rows,n->m.statsScroll=n);
    }
    private boolean adjacent(Set<String> open,int x,int z){return open.contains(Data.key(x+1,z))||open.contains(Data.key(x-1,z))||open.contains(Data.key(x,z+1))||open.contains(Data.key(x,z-1));}
    private void territory(DrawContext c,Net.View v,int mx,int my){
        Set<String> open=new HashSet<>(v.open.getOrDefault(v.dimension,List.of()));
        Map<String,Net.FundView> funds=v.funds.getOrDefault(v.dimension,Map.of());
        if(!m.mapInit||!m.dimension.equals(v.dimension)){
            m.mapCenterX=v.playerX+.5;m.mapCenterZ=v.playerZ+.5;m.mapInit=true;m.dimension=v.dimension;m.selected=false;m.selection.clear();
        }
        m.selection.removeAll(open);m.selected=!m.selection.isEmpty();
        if(m.selected){int[] first=Data.coords(m.selection.iterator().next());m.selX=first[0];m.selZ=first[1];}
        Set<String> linked=new HashSet<>(open);linked.addAll(m.selection);
        heading(c,"Территория","Открыто: "+open.size()+"    ·    Жетоны: "+v.profile.tokens+"    ·    Выберите соседние клетки");
        mapX=L+9;mapY=T+41;mapW=CW-18;mapH=m.selected?CH-112:CH-52;mapEnabled=true;
        c.fill(mapX,mapY,mapX+mapW,mapY+mapH,0xf00c0917);
        int cell=m.cell,midX=mapX+mapW/2,midZ=mapY+mapH/2;
        int minX=(int)Math.floor(m.mapCenterX-mapW/(2.0*cell))-1,maxX=(int)Math.ceil(m.mapCenterX+mapW/(2.0*cell))+1;
        int minZ=(int)Math.floor(m.mapCenterZ-mapH/(2.0*cell))-1,maxZ=(int)Math.ceil(m.mapCenterZ+mapH/(2.0*cell))+1;
        scissor(c,mapX,mapY,mapW,mapH);
        for(int az=minZ;az<=maxZ;az++)for(int ax=minX;ax<=maxX;ax++){
            int px=(int)Math.floor(midX+(ax-m.mapCenterX)*cell),py=(int)Math.floor(midZ+(az-m.mapCenterZ)*cell);
            String k=Data.key(ax,az);boolean isOpen=open.contains(k),edge=!isOpen&&adjacent(linked,ax,az),focused=m.selection.contains(k);
            int base=focused?0xff8b63bd:isOpen?0xff34685e:edge?0xff503675:0xff1b172a;
            if(edge&&inside(mx,my,px,py,cell,cell)&&inside(mx,my,mapX,mapY,mapW,mapH))base=0xff8a65c1;
            if(isOpen&&v.dimension.equals("chunkprogression:echo")&&dev.chunkprogression.Sites.unstable(ax,az))base=0xff913764;
            if(focused)c.fill(px-1,py-1,px+cell,py+cell,0xffead4ff);
            c.fillGradient(px,py,px+cell-1,py+cell-1,base,mix(base,0xff100b18,.2f));
            if(edge)c.fill(px,py,px+cell-1,py+1,0xff9e80d8);
            if(v.markers.containsKey(k))centered(c,"?",px+cell/2,py+cell/2-4,new int[]{0xffd0ccda,0xff6abaff,0xffcc84ff,0xffffc55c,0xffff6279}[v.markers.get(k)],cell);
            if(v.sites.containsKey(k))centered(c,"◆",px+cell/2,py+cell/2-4,GOLD,cell);
            if(ax==v.playerX&&az==v.playerZ)c.fill(px+cell/2-3,py+cell/2-3,px+cell/2+3,py+cell/2+3,TEXT);
            if(funds.containsKey(k)){Net.FundView f=funds.get(k);bar(c,px+2,py+cell-4,cell-5,2,f.paid(),f.cost(),GOLD);}
        }
        c.disableScissor();
        c.fill(mapX,mapY,mapX+mapW,mapY+1,0xff7c609f);
        if(v.pending>0){m.selection.clear();text(c,"Осталось открыть: "+v.pending,mapX,mapY+mapH+3,GOLD,mapW);return;}
        if(!m.selected)return;
        int count=m.selection.size(),tokens=Math.min(count,v.profile.tokens);
        long price=Territory.quote(v.nextCost,v.increment,v.cap,count,tokens,v.profile.landBonus());
        if(count>1||(!funds.containsKey(m.selection.iterator().next())&&tokens>0)){
            boolean valid=!Territory.order(open,m.selection).isEmpty()&&Collections.disjoint(funds.keySet(),m.selection);
            int yy=mapY+mapH+7;
            text(c,valid?"Чанков: "+count+"   ·   Скидка "+Territory.discount(count-tokens)+"%   ·   Жетоны: "+tokens:"Выберите связанную область без начатых взносов",mapX,yy+6,GOLD,mapW);
            button(c,"payBatch","Открыть за "+price+" КС",mapX,yy+24,mapW-95,27,mx,my,valid&&v.coins>=price,true,()->{
                Net.Request req=new Net.Request("batch");req.cells=List.copyOf(m.selection);req.dimension=v.dimension;req.quote=price;req.amount=tokens;ProgressionClient.request(req);
            });
            button(c,"resetBatch","Сбросить",mapX+mapW-90,yy+24,90,27,mx,my,true,false,m.selection::clear);return;
        }
        Net.FundView f=funds.get(Data.key(m.selX,m.selZ));long cost=f==null?price:f.cost(),paid=f==null?0:f.paid(),remaining=Math.max(0,cost-paid);
        int y=mapY+mapH+7;card(c,mapX,y,mapW,59,ACCENT);
        text(c,"Чанк "+m.selX+", "+m.selZ+"  ·  "+paid+" / "+cost+" КС",mapX+7,y+5,TEXT,mapW-14);
        bar(c,mapX+7,y+17,mapW-14,4,paid,cost,GOLD);
        int fullW=129;button(c,"fundAll","Внести полностью",mapX+7,y+28,fullW,24,mx,my,v.coins>=remaining&&(remaining>0||f!=null),false,()->fund(v,true,0));
        sliderX=mapX+fullW+17;sliderY=y+40;sliderW=mapW-fullW-82;sliderMax=(int)Math.min(Integer.MAX_VALUE,Math.min(v.coins,remaining));
        m.amount=Math.max(1,Math.min(Math.max(1,sliderMax),m.amount));
        text(c,sliderMax>0?m.amount+" КС":"0 КС",sliderX,y+27,MUTED,sliderW);
        c.fill(sliderX,sliderY,sliderX+sliderW,sliderY+5,0xff3c3150);
        int pos=sliderMax<=1?sliderX:sliderX+(int)Math.round((sliderW-1)*(m.amount-1.0)/(sliderMax-1.0));
        c.fill(sliderX,sliderY,pos+1,sliderY+5,ACCENT);c.fill(pos-2,sliderY-3,pos+3,sliderY+8,sliderMax>0?TEXT:LOCKED);
        button(c,"fundPartial","Внести",mapX+mapW-61,y+28,54,24,mx,my,sliderMax>0,false,()->fund(v,false,m.amount));
    }
    private void fund(Net.View v,boolean full,int amount){
        Net.Request r=new Net.Request(full?"contribute_full":"contribute");r.dimension=v.dimension;r.x=m.selX;r.z=m.selZ;r.amount=amount;
        var f=v.funds.getOrDefault(v.dimension,Map.of()).get(Data.key(r.x,r.z));
        r.quote=f==null?Territory.quote(v.nextCost,v.increment,v.cap,1,0,v.profile.landBonus()):f.cost()-f.paid();
        ProgressionClient.request(r);
    }
    private void admin(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Разработчик","Доступ только для оператора");
        int x=L+9,w=CW-18,y=T+44,bw=(w-8)/3;
        button(c,"reveal",m.showLocked?"Скрыть закрытые задания":"Показать все главные задания",x,y,w,24,mx,my,true,m.showLocked,()->{m.showLocked=!m.showLocked;if(m.showLocked){m.tab=MAIN;m.mainScroll=0;}});
        y+=30;
        button(c,"xpMinus","−100 XP",x,y,bw,23,mx,my,true,false,()->adminXp=Math.max(100,adminXp-100));
        button(c,"xpAmount","Выдать "+adminXp+" XP",x+bw+4,y,bw,23,mx,my,true,false,()->{Net.Request r=new Net.Request("admin_xp");r.amount=adminXp;ProgressionClient.request(r);});
        button(c,"xpPlus","+100 XP",x+2*(bw+4),y,bw,23,mx,my,true,false,()->adminXp=Math.min(1000000,adminXp+100));
        y+=29;button(c,"dailyRefresh","Обновить ежедневные",x,y,w,23,mx,my,true,false,()->ProgressionClient.request(new Net.Request("admin_daily")));
        y+=29;if(adminMission==0)adminMission=Math.min(100,v.main+1);
        button(c,"missionMinus","‹",x,y,bw,23,mx,my,true,false,()->adminMission=Math.max(1,adminMission-1));
        button(c,"mainDone","Выполнить #"+adminMission,x+bw+4,y,bw,23,mx,my,true,false,()->{Net.Request r=new Net.Request("admin_main_at");r.index=adminMission;ProgressionClient.request(r);adminMission=Math.min(100,adminMission+1);});
        button(c,"missionPlus","›",x+2*(bw+4),y,bw,23,mx,my,true,false,()->adminMission=Math.min(100,adminMission+1));
        y+=29;for(int i=0;i<3;i++){int idx=i;button(c,"dailyDone"+i,"Ежедневное "+(i+1),x+i*(bw+4),y,bw,23,mx,my,i<v.daily.size()&&!v.daily.get(i).complete,false,()->{Net.Request r=new Net.Request("admin_complete");r.index=idx;ProgressionClient.request(r);});}
        y+=29;
        button(c,"chunkMinus","−1",x,y,bw,23,mx,my,true,false,()->adminChunks=Math.max(1,adminChunks-1));
        button(c,"chunkOpen","Открыть "+adminChunks,x+bw+4,y,bw,23,mx,my,true,false,()->{Net.Request r=new Net.Request("admin_chunks");r.amount=adminChunks;ProgressionClient.request(r);});
        button(c,"chunkPlus","+1",x+2*(bw+4),y,bw,23,mx,my,true,false,()->adminChunks=Math.min(32,adminChunks+1));
    }
    private static List<String> changelogLines(){
        try(var stream=ProgressionScreen.class.getResourceAsStream("/assets/chunkprogression/changelog.txt")){
            if(stream==null)return List.of("0.2.0 · Обновление прогрессии");
            return new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).lines()
                .filter(line->!line.startsWith("# "))
                .map(line->line.startsWith("## ")?line.substring(3):line.startsWith("- ")?"+ "+line.substring(2):line).toList();
        }catch(java.io.IOException e){return List.of("0.2.0 · Обновление прогрессии");}
    }
    private static final List<String> CHANGELOG=changelogLines();
    private void changelog(DrawContext c,int mx,int my){
        heading(c,"Ченджлог","История обновлений");
        int start=T+44,y=start;List<OrderedText> lines=new ArrayList<>();List<Integer> colors=new ArrayList<>();
        for(String row:CHANGELOG){
            if(row.isEmpty()){lines.add(Text.literal("").asOrderedText());colors.add(MUTED);continue;}
            List<OrderedText> wrap=textRenderer.wrapLines(Text.literal(row),CW-29);
            for(OrderedText line:wrap){lines.add(line);colors.add(row.startsWith("0.")?GOLD:TEXT);}
        }
        int rows=20,max=Math.max(0,lines.size()-rows);m.changeScroll=Math.max(0,Math.min(max,m.changeScroll));
        for(int i=0;i<rows&&m.changeScroll+i<lines.size();i++){
            int n=m.changeScroll+i;c.drawTextWithShadow(textRenderer,lines.get(n),L+9,y+i*12,colors.get(n));
        }
        scrollbar(c,L+CW-12,start,240,m.changeScroll,max,rows,n->m.changeScroll=n);
    }
    private double lx(double x){return (x-ox)/scale;}
    private double ly(double y){return (y-oy)/scale;}
    private void setSlider(double x){if(sliderMax>0)m.amount=1+(int)Math.round(Math.max(0,Math.min(1,(x-sliderX)/Math.max(1,sliderW)))*(sliderMax-1));}
    private void setScroll(double y){if(scrollArea!=null)scrollArea.set.accept((int)Math.round(Math.max(0,Math.min(1,(y-scrollArea.y)/scrollArea.h))*scrollArea.max));}
    @Override public boolean mouseClicked(double mouseX,double mouseY,int button){
        double x=lx(mouseX),y=ly(mouseY);
        if(button==0){
            if(scrollArea!=null&&inside(x,y,scrollArea.x,scrollArea.y,scrollArea.w,scrollArea.h)){scrollDrag=true;setScroll(y);return true;}
            if(mapEnabled&&sliderMax>0&&inside(x,y,sliderX-4,sliderY-6,sliderW+8,18)){sliderDrag=true;setSlider(x);return true;}
            if(mapEnabled&&inside(x,y,mapX,mapY,mapW,mapH)){mapDrag=true;downX=x;downY=y;travel=0;return true;}
            for(int i=hits.size()-1;i>=0;i--){
                Hit h=hits.get(i);if(inside(x,y,h.x,h.y,h.w,h.h)){press.put(h.id,System.currentTimeMillis());ProgressionClient.click();h.action.run();return true;}
            }
        }
        return super.mouseClicked(mouseX,mouseY,button);
    }
    @Override public boolean mouseDragged(double mouseX,double mouseY,int button,double deltaX,double deltaY){
        if(button==0){
            if(sliderDrag){setSlider(lx(mouseX));return true;}
            if(scrollDrag){setScroll(ly(mouseY));return true;}
            if(mapDrag){
                double dx=deltaX/scale,dy=deltaY/scale;travel+=Math.abs(dx)+Math.abs(dy);
                if(travel>2){m.mapCenterX=Math.max(-1874999,Math.min(1874999,m.mapCenterX-dx/m.cell));m.mapCenterZ=Math.max(-1874999,Math.min(1874999,m.mapCenterZ-dy/m.cell));}
                return true;
            }
        }
        return super.mouseDragged(mouseX,mouseY,button,deltaX,deltaY);
    }
    @Override public boolean mouseReleased(double mouseX,double mouseY,int button){
        if(button==0){
            if(sliderDrag||scrollDrag){sliderDrag=scrollDrag=false;return true;}
            if(mapDrag){
                mapDrag=false;Net.View v=ProgressionClient.view;double x=lx(mouseX),y=ly(mouseY);
                if(v!=null&&travel<=2&&inside(x,y,mapX,mapY,mapW,mapH)){
                    int cx=(int)Math.floor(m.mapCenterX+(x-mapX-mapW/2.0)/m.cell),cz=(int)Math.floor(m.mapCenterZ+(y-mapY-mapH/2.0)/m.cell);
                    Set<String> open=new HashSet<>(v.open.getOrDefault(v.dimension,List.of()));
                    String k=Data.key(cx,cz);
                    if(!m.selection.remove(k)){
                        if(open.contains(k))m.selection.clear();
                        else if(m.selection.size()<128&&(adjacent(open,cx,cz)||adjacent(m.selection,cx,cz)))m.selection.add(k);
                    }
                    m.selected=!m.selection.isEmpty();m.amount=10;ProgressionClient.click();
                }
                return true;
            }
        }
        return super.mouseReleased(mouseX,mouseY,button);
    }
    @Override public boolean mouseScrolled(double mouseX,double mouseY,double horizontal,double vertical){
        double x=lx(mouseX),y=ly(mouseY);if(!inside(x,y,L,0,CW,H))return super.mouseScrolled(mouseX,mouseY,horizontal,vertical);
        int delta=vertical>0?-1:vertical<0?1:0;
        if(m.changelog)m.changeScroll=Math.max(0,m.changeScroll+delta);
        else if(m.tab==ARCHIVE)m.page+=delta;
        else if(m.tab==MAIN)m.mainScroll=Math.max(0,m.mainScroll+delta);
        else if(m.tab==SHOP)m.shopScroll[m.section]=Math.max(0,m.shopScroll[m.section]+delta);
        else if(m.tab==ROLL&&m.stats)m.statsScroll=Math.max(0,m.statsScroll+delta);
        else if(m.tab==MAP&&mapEnabled&&inside(x,y,mapX,mapY,mapW,mapH)){
            double beforeX=m.mapCenterX+(x-mapX-mapW/2.0)/m.cell,beforeZ=m.mapCenterZ+(y-mapY-mapH/2.0)/m.cell;
            m.cell=Math.max(13,Math.min(42,m.cell-delta*2));
            m.mapCenterX=beforeX-(x-mapX-mapW/2.0)/m.cell;m.mapCenterZ=beforeZ-(y-mapY-mapH/2.0)/m.cell;
        }else return super.mouseScrolled(mouseX,mouseY,horizontal,vertical);
        return true;
    }
    private void action(String name,int index,int value){
        Net.Request r=new Net.Request(name);r.index=index;r.amount=value;ProgressionClient.request(r);
    }
    private int paragraph(DrawContext c,String s,int x,int y,int w,int color){
        for(OrderedText line:textRenderer.wrapLines(Text.literal(s),w)){c.drawTextWithShadow(textRenderer,line,x,y,color);y+=13;}return y;
    }
    private void story(DrawContext c,Net.View v,int mx,int my){
        int x=L+10,w=CW-20;
        if(v.legacy){heading(c,"Сюжет","Для новой кампании создайте новый мир.");return;}
        if(v.step>=50){
            heading(c,"Эхо · "+Campaign.END[v.ending],"Кампания завершена   /   рост уровня без ограничения");
            card(c,x,59,w,89,ACCENT);paragraph(c,Campaign.EPILOGUE[v.ending],x+11,73,w-22,TEXT);
            text(c,"Полевые замеры   ·   "+v.profile.contractProgress+" / "+(3+v.profile.contracts%5),x,167,GOLD,w);
            paragraph(c,"В розовых чанках Эха выбросы вдвое чаще. За серию замеров вы получите жетоны, кристаллы, 300 XP и 180 КС.",x,187,w,MUTED);
            button(c,"echo",v.dimension.equals("chunkprogression:echo")?"Вернуться домой":"Перейти в Эхо",x,254,w,31,mx,my,true,true,()->action("travel",0,0));return;
        }
        int chapter=v.step/5;Campaign.Task task=Campaign.task(v.step);
        heading(c,(chapter+1)+" / 10   "+Campaign.CHAPTER[chapter],"Общая кампания    ·    "+v.step+" / 50    ·    "+v.online+" в сети");
        bar(c,x,52,w,3,v.step,50,ACCENT);
        card(c,x,66,w,74,ACCENT);
        paragraph(c,v.step==0?"На востоке от места появления слышен гул. Откройте соседний чанк и подойдите к монолиту.":task.text(),x+10,79,w-20,TEXT);
        if(task.kind().equals("vote")){
            text(c,"Нужно большинство · голос можно изменить",x,151,GOLD,w);
            String[] options=Campaign.CHOICE[chapter/2].split("\\|");
            for(int i=0;i<3;i++){int n=i;
                button(c,"vote"+i,options[i]+"   ·   "+new String[]{"+2 жетона","+250 КС","+1 крутка"}[i]+"   ·   "+v.votes[i],x,170+i*32,w,27,mx,my,true,false,()->action("story",v.step,n));
            }
            text(c,v.voted?"Ваш голос принят":"Выберите ответ",x,276,MUTED,w);return;
        }
        String goal=switch(task.kind()){
            case "site"->"Исследуйте место: "+Campaign.SITE[Integer.parseInt(task.target())];
            case "mine"->"Добудьте природные блоки";
            default->"Передайте: "+ProgressionClient.itemName("minecraft:"+task.target());
        };
        text(c,goal,x,158,TEXT,w);
        text(c,v.progress+" / "+task.count()+"   ·   +"+((v.step+1)%5==0?2:1)+" очк. навыков",x,178,MUTED,w);
        bar(c,x,196,w,5,v.progress,task.count(),GREEN);
        if(task.kind().equals("give")){
            c.drawItem(ProgressionClient.stack("minecraft:"+task.target()),x,224);
            button(c,"submit","Передать из инвентаря",x+24,219,w-24,27,mx,my,true,true,()->action("story",v.step,0));
        }else paragraph(c,task.kind().equals("site")?"Ищите знаки вопроса вблизи стартовой территории. Уже посещённые места учитываются автоматически.":"Учитывается добыча всей команды после начала задания.",x,218,w,MUTED);
        text(c,"За главу · жетон открытия и дополнительное очко",x,280,GOLD,w);
    }
    private void skills(DrawContext c,Net.View v,int mx,int my){
        var a=v.profile;int x=L+11,w=CW-22;
        heading(c,"Древо навыков","Свободно очков: "+a.points(v.step)+"   ·   Изучено "+a.skills.size()+" / 60");
        for(int b=0;b<6;b++){
            int y=60+27*b;
            text(c,Campaign.BRANCH[b],x,y+6,m.branch==b?GOLD:MUTED,64);
            c.fill(x+69,y+10,x+w-15,y+12,0xff4c405d);
            for(int i=0;i<10;i++){
                int n=b*10+i,xx=x+68+i*30;
                boolean have=a.has(n),ready=i==0||a.has(n-1);
                button(c,"node"+n,have?"✓":""+(i+1),xx,y,24,21,mx,my,true,m.node==n,()->{m.node=n;m.branch=n/10;});
                c.fill(xx,y+19,xx+24,y+21,have?GREEN:ready?GOLD:LOCKED);
            }
        }
        int n=m.node;boolean have=a.has(n),ready=n%10==0||a.has(n-1);
        card(c,x,228,w,68,have?GREEN:ACCENT);
        text(c,Campaign.SKILLS[n],x+9,238,TEXT,w-17);
        text(c,have?"Изучено":ready?"Цена 1 очко · без сброса":"Нужен предыдущий навык",x+9,269,MUTED,218);
        button(c,"learn","Изучить",x+w-119,260,109,25,mx,my,!have&&ready&&a.points(v.step)>0,false,()->action("skill",n,0));
    }
    private void archive(DrawContext c,Net.View v,int mx,int my){
        int x=L+10,w=CW-20;var a=v.profile;
        heading(c,"Архив","Записи, полевые находки и мастерская");
        String[] tabs={"Записи","Места","Реликвии","Явления","Техника"};
        for(int i=0;i<5;i++){int n=i;button(c,"archive"+n,tabs[i],x+i*73,52,70,21,mx,my,true,m.book==i,()->{m.book=n;m.page=0;});}
        int size=new int[]{50,20,20,15,10}[m.book];int n=m.page=Math.max(0,Math.min(size-1,m.page));
        boolean known=switch(m.book){case 0->v.archive.contains(n);case 1->v.discovered.contains(n);case 2->a.artifacts.contains(n);case 3->a.phenomena.contains(n);default->true;};
        int found=switch(m.book){case 0->v.archive.size();case 1->v.discovered.size();case 2->a.artifacts.size();case 3->a.phenomena.size();default->a.tech.size();};
        card(c,x,86,w,158,known?ACCENT:LOCKED);
        text(c,tabs[m.book]+"   "+(n+1)+" / "+size+"    ·    Собрано "+found,x+10,98,GOLD,w-18);
        String content=!known?"Запись не обнаружена":switch(m.book){
            case 0->Campaign.NOTES[n];
            case 1->Campaign.SITE[n]+" · исследовано группой";
            case 2->ProgressionClient.itemName("chunkprogression:artifact_"+n)+" · "+dev.chunkprogression.Relics.describe(15+n)+" · ПКМ";
            case 3->Campaign.ANOM[n]+" · зарегистрировано";
            default->ProgressionClient.itemName("chunkprogression:device_"+n)+" · доступно после главы "+(n+1)+" · "+dev.chunkprogression.Relics.describe(35+n);
        };
        paragraph(c,content,x+11,121,w-22,TEXT);
        if(m.book==4){
            boolean learned=a.tech.contains(n);
            button(c,"tech",learned?"Собрать за 4 железных слитка":"Изучить за 1 осколок контура",x+10,193,w-20,30,mx,my,v.step>=(n+1)*5,false,()->action(learned?"assemble":"research",n,0));
        }else text(c,new String[]{"За главу выдаётся жетон","Полная коллекция · 5 жетонов","За комплект · 5 жетонов и 1000 КС","За комплект · 3 жетона и 500 КС"}[m.book],x+11,217,MUTED,w-22);
        button(c,"prev","‹ Назад",x,257,110,25,mx,my,n>0,false,()->m.page--);
        button(c,"forward","Далее ›",x+w-110,257,110,25,mx,my,n<size-1,false,()->m.page++);
        centered(c,"Колесо мыши",x+w/2,266,MUTED,110);
    }
}
