package dev.chunkprogression.client;

import dev.chunkprogression.Industry;
import dev.chunkprogression.Frontiers;
import dev.chunkprogression.Catalog;
import dev.chunkprogression.Campaign;
import dev.chunkprogression.Territory;
import dev.chunkprogression.Data;
import dev.chunkprogression.Net;
import dev.chunkprogression.Unlocks;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.text.OrderedText;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import java.util.*;
import java.util.function.IntConsumer;

/** A centered, responsive cosmic menu. Coordinates are in an independent logical design space. */
public final class ProgressionScreen extends Screen {
    private static final int W=540,H=316,L=143,T=12,CW=W-L-10,CH=H-T-10,B=H-12;
    private static final int DAILY=0,MAIN=1,ROLL=2,MAP=3,STORY=4,SKILLS=5,ARCHIVE=6,COMPLETION=7,ADMIN=8,SHOP=9;
    private int PANEL,CARD,ACCENT,MUTED;
    private static final int TEXT=0xfff6f0ff,LOCKED=0xff88809c,GOLD=0xffe9c98a,GREEN=0xff70e2d1;
    private ClientStyle.Theme theme=ClientStyle.menu();
    private final long openedAt=System.nanoTime();private long lastFrame=openedAt,tabAt=openedAt;private float hoverStep=1;
    private static final int[] TAB_LEVEL={1,1,Unlocks.ROLL,Unlocks.TERRITORY,Unlocks.STORY,Unlocks.SKILLS,Unlocks.STORY,1,1,Unlocks.SHOP};
    private static final int[] TAB_ORDER={DAILY,MAIN,SHOP,ROLL,MAP,STORY,ARCHIVE,SKILLS,COMPLETION,ADMIN};
    private static final String[] TABS={"Ежедневные","Главные","Крутки","Территория","Сюжет","Навыки","Архив","Статистика","Разработчик","Магазин"};
    private static final Identifier NEBULA=Identifier.of("chunkprogression","textures/gui/nebula.png");
    private static final Identifier CONTAINER=Identifier.of("chunkprogression","textures/gui/container_closed.png");
    private static final class Memory {
        int surveyScroll;boolean surveyOpen,reading;
        int node,book,page,focus=-1,lastMain=-1,storyFocus=-1,lastStory=-1;final LinkedHashSet<String> selection=new LinkedHashSet<>();
        int tab=DAILY,mainScroll=0,section=0,statsScroll=0,changeScroll=0,adminScroll=0;
        boolean stats,changelog,settings,showLocked,mapInit,selected;
        String dimension="",inspect="";
        double mapCenterX,mapCenterZ;
        int selX,selZ,cell=23,amount=10;
    }
    private static Memory m=new Memory();
    public static void resetSession(){m=new Memory();}
    private final List<Hit> hits=new ArrayList<>();
    private final Map<String,Float> hover=new HashMap<>();
    private final Map<String,Long> press=new HashMap<>();
    private final Map<String,TextFieldWidget> adminFields=new LinkedHashMap<>();
    private TextFieldWidget focusedField;
    private int lineIndex,industryPage,techIndex,sampleIndex;private boolean developer,guide; private final Set<TextFieldWidget> visibleFields=new HashSet<>(); private long lastRadar; private String lastArea=""; private boolean adminVisible,adminPage,boxDrag; private int dailyPage;
    private double scale=1,ox,oy;
    private int mapX,mapY,mapW,mapH,sliderX,sliderY,sliderW,sliderMax;
    private boolean mapEnabled,mapDrag,sliderDrag,scrollDrag;
    private double downX,downY,travel;
    private ScrollArea scrollArea;
    private record Hit(String id,int x,int y,int w,int h,Runnable action){}
    private record ScrollArea(int x,int y,int w,int h,int max,IntConsumer set){}
    private Screen parent;
    public ProgressionScreen(Screen previous){this(false);parent=previous;m.settings=true;m.changelog=false;}
    @Override public void close(){if(parent!=null){m.settings=false;client.setScreen(parent);}else super.close();}
    public ProgressionScreen(boolean admin){
        super(Text.literal("Chunk Progression"));
        developer=admin;if(admin){m.tab=ADMIN;m.changelog=false;m.settings=false;}
    }
    @Override public boolean shouldPause(){return false;}
    @Override public boolean keyPressed(int keyCode,int scanCode,int modifiers){
        if(adminVisible&&visibleFields.contains(focusedField)&&focusedField!=null&&focusedField.keyPressed(keyCode,scanCode,modifiers))return true;
        if(ProgressionClient.isMenuKey(keyCode,scanCode)){close();return true;}
        return super.keyPressed(keyCode,scanCode,modifiers);
    }
    @Override public boolean charTyped(char chr,int modifiers){
        if(adminVisible&&visibleFields.contains(focusedField)&&focusedField!=null&&focusedField.charTyped(chr,modifiers))return true;
        return super.charTyped(chr,modifiers);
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
        float a=hover.getOrDefault(id,0f)+(target-hover.getOrDefault(id,0f))*hoverStep;hover.put(id,a);
        long p=System.currentTimeMillis()-press.getOrDefault(id,0L);
        int base=active?mix(theme.card(),theme.hover(),.60f):theme.card(),highlight=theme.hover();
        int col=enabled?mix(base,highlight,a):0xa6231d30;
        if(ClientStyle.animations()&&p<180)col=mix(col,ACCENT,(180-p)/260f);
        c.getMatrices().push();
        if(ClientStyle.animations()&&p>=0&&p<180){
            float k=1-.045f*(float)Math.sin(Math.PI*p/180);
            c.getMatrices().translate(x+w/2f,y+h/2f,0);c.getMatrices().scale(k,k,1);c.getMatrices().translate(-x-w/2f,-y-h/2f,0);
        }
        c.fillGradient(x,y,x+w,y+h,col,mix(col,theme.shade(),.17f));
        c.fill(x,y,x+w,y+1,active?ACCENT:mix(theme.edge(),ACCENT,a*.65f));
        if(active)c.fill(x,y,x+2,y+h,ACCENT);
        centered(c,label,x+w/2,y+(h-8)/2,enabled?TEXT:LOCKED,w-8);
        c.getMatrices().pop();
        if(enabled)hits.add(new Hit(id,x,y,w,h,action));
    }
    private void bar(DrawContext c,int x,int y,int w,int h,long n,long total,int color){
        if(w<=0)return;c.fill(x,y,x+w,y+h,0xff3a304e);int fill=(int)(Math.max(0,Math.min(1,(double)n/Math.max(1,total)))*w);
        if(fill>0){
            c.fillGradient(x,y,x+fill,y+h,color,mix(color,theme.shade(),.25f));
            if(ClientStyle.animations()&&h>=5){
                int pos=(int)((System.nanoTime()/9000000L)%Math.max(1,fill+18))-18;
                int l=Math.max(0,pos),r=Math.min(fill,pos+18);if(r>l)c.fill(x+l,y,x+r,y+1,0x36ffffff);
            }
        }
    }
    private void card(DrawContext c,int x,int y,int w,int h,int accent){
        c.fillGradient(x,y,x+w,y+h,CARD,theme.shade());c.fill(x,y,x+2,y+h,accent);c.fill(x+2,y,x+w,y+1,theme.edge());
    }
    private void scissor(DrawContext c,int x,int y,int w,int h){
        c.enableScissor((int)Math.floor(ox+x*scale),(int)Math.floor(oy+y*scale),(int)Math.ceil(ox+(x+w)*scale),(int)Math.ceil(oy+(y+h)*scale));
    }
    @Override public void render(DrawContext c,int mouseX,int mouseY,float delta){
        visibleFields.clear();hits.clear();scrollArea=null;mapEnabled=false;sliderMax=0;adminVisible=false;
        theme=ClientStyle.menu();PANEL=theme.panel();CARD=theme.card();ACCENT=theme.accent();MUTED=theme.muted();
        long now=System.nanoTime();
        hoverStep=ClientStyle.animations()?(float)(1-Math.exp(-Math.max(.001,Math.min(.10,(now-lastFrame)/1e9))*15)):1;lastFrame=now;
        double progress=Math.min(1,(now-openedAt)/230000000.0);
        double entrance=ClientStyle.animations()?1-.055*Math.pow(1-progress,3):1;
        scale=Math.min(width*.70/W,height*.70/H)*entrance;ox=(width-W*scale)/2-(parent==null?0:L*scale/2);oy=(height-H*scale)/2;
        int mx=(int)Math.floor((mouseX-ox)/scale),my=(int)Math.floor((mouseY-oy)/scale);
        if(parent!=null)VanillaUi.background(c,width,height,theme,false);else c.fill(0,0,width,height,0x24000000); // keep the world visible around the centered panel
        c.getMatrices().push();c.getMatrices().translate(ox,oy,0);c.getMatrices().scale((float)scale,(float)scale,1);
        Net.View v=ProgressionClient.view;
        if(parent==null){
        c.fill(-2,-2,W+2,H+2,theme.edge());
        c.drawTexture(NEBULA,0,0,W,H,0f,0f,720,420,720,420);
        c.fillGradient(0,0,W,H,theme.top(),theme.bottom());
        sky(c,W,H,ACCENT,now);
        c.fill(8,8,L-6,H-8,theme.shade());c.fill(L-3,8,W-8,H-8,PANEL);
        if(v!=null){
            if((m.tab==ADMIN&&!v.admin)||v.level<TAB_LEVEL[m.tab]&&!(developer&&v.admin&&(m.tab==MAP||m.tab==ARCHIVE||m.tab==SKILLS)))m.tab=DAILY;
            if(!v.admin)m.showLocked=false;
            profile(c,v);
        }else text(c,parent!=null?"Chunk Progression":"Подключение...",16,24,MUTED,L-28);
        int y=81;
        int tabs=v!=null&&v.admin?10:9;
        for(int i=0;i<tabs;i++){
            int tab=TAB_ORDER[i],yy=y+i*18;boolean allowed=v!=null&&(v.level>=TAB_LEVEL[tab]||developer&&v.admin&&(tab==MAP||tab==SKILLS||tab==ARCHIVE));
            boolean active=!m.settings&&!m.changelog&&m.tab==tab;
            boolean hot=inside(mx,my,14,yy,L-26,17);
            if(active||hot&&allowed){
                long age=System.currentTimeMillis()-press.getOrDefault("tab"+tab,0L);
                int col=active?theme.hover():theme.card();
                if(ClientStyle.animations()&&age<180)col=mix(col,ACCENT,(180-age)/250f);
                c.fillGradient(14,yy,L-12,yy+17,col,theme.shade());
            }
            if(active||allowed)c.fill(14,yy+4,16,yy+16,active?ACCENT:theme.edge());
            text(c,TABS[tab],22,yy+6,!allowed?LOCKED:active||hot?TEXT:MUTED,allowed?L-39:L-72);
            if(!allowed)text(c,"ур."+TAB_LEVEL[tab],L-44,yy+6,LOCKED,33);
            if(allowed&&parent==null)hits.add(new Hit("tab"+tab,14,yy,L-26,17,()->{if(tab==ADMIN)developer=true;guide=false;m.tab=tab;m.changelog=false;m.settings=false;tabAt=System.nanoTime();}));
        }
        button(c,"settings","Настройки",14,H-50,L-26,17,mx,my,true,m.settings,()->{guide=false;m.settings=!m.settings;m.changelog=false;tabAt=System.nanoTime();});
        button(c,"changes","Ченджлог",14,H-29,L-26,17,mx,my,true,m.changelog,()->{guide=false;m.changelog=!m.changelog;m.settings=false;tabAt=System.nanoTime();});
        }else{
            c.fill(L-3,8,W-8,H-8,theme.edge());
            c.fillGradient(L-2,9,W-9,H-9,theme.top()|0xff000000,theme.bottom()|0xff000000);
        }
        if(guide&&parent==null)workshopGuide(c,mx,my);else if(parent!=null||m.settings)settings(c,mx,my);
        else if(v==null)text(c,"Ожидание данных сервера...",L+9,T+14,MUTED,CW-18);
        else if(m.changelog)changelog(c,mx,my);
        else switch(m.tab){
            case DAILY->daily(c,v,mx,my);
            case SHOP->shop(c,v,mx,my);
            case MAIN->main(c,v,mx,my);

            case ROLL->roll(c,v,mx,my);
            case MAP->territory(c,v,mx,my);
            case STORY->story(c,v,mx,my);
            case SKILLS->skills(c,v,mx,my);
            case ARCHIVE->archive(c,v,mx,my);
            case COMPLETION->completion(c,v);
            case ADMIN->{adminVisible=true;admin(c,v,mx,my);}
            default->m.tab=DAILY;
        }
        if(ClientStyle.animations()){
            double t=Math.min(1,(now-tabAt)/200000000.0);
            if(t<1)c.fill(L-3,8,W-8,H-8,((int)(45*(1-t))<<24)|(theme.shade()&0xffffff));
        }
        c.getMatrices().pop();
        if(parent==null)ProgressionClient.drawHud(c);
    }
    public static void sky(DrawContext c,int w,int h,int color,long now){
        if(!ClientStyle.animations()||w<=0||h<=0)return;
        double t=(now%60000000000L)/1e9;
        for(int i=0;i<42;i++){
            int x=Math.floorMod(i*137+61+(int)(t*w/60),w),y=Math.floorMod(i*73+19,h);
            int alpha=(int)(25+20*(1+Math.sin(t*Math.PI/10+i*1.7)));
            c.fill(x,y,x+(i%7==0?2:1),y+1,(alpha<<24)|(color&0xffffff));
        }
    }
    private void workshopGuide(DrawContext c,int mx,int my){
        var v=ProgressionClient.view;
        if(v==null)return;
        int x=L+10,w=CW-20;
        String[] labels={"Сборка","Рецепты","Наука","Сеть","Заказ","Лаб.","База"};
        for(int i=0;i<7;i++){int page=i;button(c,"book"+i,labels[i],x+i*52,20,50,20,mx,my,true,i==industryPage,()->industryPage=page);}
        button(c,"exitBook","Назад",x,274,w,20,mx,my,true,false,()->guide=false);
        if(industryPage==6){
            text(c,"Автобур · Электрика",x,57,GREEN,w);
            paragraph(c,"Поставьте поршень на бочку. В первую ячейку положите алмазную кирку. Бур идёт вниз по площади 3×3 с глубины трёх блоков, тратит 18 Э и единицу прочности. Закрытые чанки и блоки с инвентарём пропускаются.",x,77,w,TEXT);
            text(c,"Ремонтная станция · Химия",x,164,GREEN,w);
            paragraph(c,"Сверху кузнечный стол. Положите инструмент в первую ячейку, железные слитки в третью. На каждые 100 прочности расходуется 1 слиток и 30 Э. Уберите выходную цепь на время ремонта.",x,185,w,TEXT);return;
        }
        if(industryPage==5){
            var a=v.profile;int n=sampleIndex;
            text(c,"Исследования "+a.samples.size()+"/4   ·   Посещено миров "+a.destinations.size()+"/4",x,51,GOLD,w);
            for(int i=0;i<4;i++){
                int id=i;button(c,"lab"+i,Frontiers.NAMES[i],x+(i%2)*184,70+i/2*26,181,23,mx,my,true,n==i,()->sampleIndex=id);
            }
            text(c,"Образцы: "+ProgressionClient.itemName("minecraft:"+Frontiers.SAMPLE[n])+" ×2 + сводка данных",x,130,TEXT,w);
            paragraph(c,"В обычном мире изучите лабораторию. Запустите станок №22 с кафедрой. Дважды обработайте 8 листов бумаги и заберите сводку. Исследуйте рядом со станком.",x,151,w,MUTED);
            boolean back=Frontiers.index(v.dimension)>=0;
            String label=back?"Вернуться в обычный мир":a.samples.contains(n)?"Перейти":!v.labReady?"Изучите лабораторию":a.currentSample<0?"Начать анализ":a.currentSample!=n?"Анализ: "+Frontiers.NAMES[a.currentSample]:v.labRemaining>0?"Осталось "+((v.labRemaining+19)/20)+" с":"Забрать результат";
            button(c,"sample",label,x,230,w,25,mx,my,back||v.dimension.equals("minecraft:overworld")&&(a.samples.contains(n)||v.labReady&&(a.currentSample<0||a.currentSample==n&&v.labRemaining==0)),false,()->action(back||a.samples.contains(n)?"frontier":"lab",n,0));return;
        }
        if(industryPage==1){
            var line=Industry.LINES.get(lineIndex);
            int idx=lineIndex;
            button(c,"prev","‹",x,52,28,22,mx,my,true,false,()->lineIndex=Math.floorMod(idx-1,30));
            button(c,"next","›",x+w-28,52,28,22,mx,my,true,false,()->lineIndex=(idx+1)%30);
            centered(c,(idx+1)+" / 30   "+line.title(),x+w/2,59,TEXT,w-60);
            String[] ids={"minecraft:"+line.head(),"minecraft:"+line.raw(),"chunkprogression:part_"+(2*idx),"chunkprogression:part_"+(2*idx+1),"minecraft:"+line.result()};
            for(int i=0;i<5;i++){
                int y=82+i*27;card(c,x,y,w,25,i==0?ACCENT:theme.edge());
                c.drawItem(new ItemStack(Registries.ITEM.get(Identifier.of(ids[i]))),x+5,y+4);
                text(c,new String[]{"Сверху","Сырьё ×"+line.units(),"Этап 1","Этап 2","Выход ×"+line.output()}[i],x+27,y+8,MUTED,85);
                text(c,ProgressionClient.itemName(ids[i]),x+113,y+8,TEXT,w-118);
            }
            text(c,Industry.BRANCH[line.branch()]+" · "+line.energy()+" Э за этап · "+(v.technology.contains(line.branch())?"изучено":"требуется исследование"),x,226,GOLD,w);
            text(c,"После каждого этапа переложите результат в ячейку 1.",x,245,TEXT,w);return;
        }
        if(industryPage==2){
            int[] xs={25,108,108,195,195,280,338},ys={126,89,172,89,172,89,126};
            for(int i=1;i<7;i++)link(c,x+xs[Industry.PARENT[i]],ys[Industry.PARENT[i]],x+xs[i],ys[i],v.technology.contains(i)?GREEN:LOCKED);
            for(int i=0;i<7;i++){int n=i;node(c,"tech"+i,x+xs[i],ys[i],13,techIndex==i,true,v.technology.contains(i)?GREEN:ACCENT,"minecraft:"+new String[]{"anvil","redstone","cauldron","spyglass","brewing_stand","note_block","beacon"}[i],mx,my,()->techIndex=n);}
            int n=techIndex,price=Industry.PRICE[n];
            text(c,Industry.BRANCH[n]+" · "+(n==0?"база":"после раздела «"+Industry.BRANCH[Industry.PARENT[n]]+"»"),x,198,TEXT,w);
            text(c,"Циклы: "+v.production+" / "+price+" · Цена: "+price+" красной пыли",x,217,GOLD,w);
            button(c,"learnTech",v.technology.contains(n)?"Изучено":"Исследовать для всего измерения",x,236,w,23,mx,my,n>0&&!v.technology.contains(n)&&v.technology.contains(Industry.PARENT[n])&&v.production>=price,false,()->action("industry",n,0));return;
        }
        if(industryPage==3){
            String[] details={"Станки: "+v.machines+"    Заряд: "+v.energy+" Э    Аварии: "+v.faults,"Обработано партий: "+v.production+"    Видов продукции: "+v.products.size(),"От бочки до бочки проведите прямую линию (1-16 блоков).","Цепи переносят предметы на восток или юг. Поставьте","бочку сырья на западе, готовой продукции на востоке.","Громоотводы выравнивают заряд соседних станков.","Железное основание принимает энергию по сети.","Блок красного камня даёт 30 Э за 2 секунды. При заряде","выше 90 Э срабатывает защита. Смените основание","и нажмите на бочку красным факелом для сброса.","Руды в дробитель: касситерит → железо, киноварь →","красная пыль, флюорит → осколки аметиста."};
            for(int i=0;i<details.length;i++)text(c,details[i],x,54+i*17,i<2?GREEN:TEXT,w);return;
        }
        if(industryPage==4){
            int n=v.contract;
            text(c,"Заказ до рассвета",x,61,GOLD,w);
            text(c,ProgressionClient.itemName("chunkprogression:part_"+n)+" ×3",x,86,TEXT,w);
            text(c,"Оплата: "+(180+5*n)+" монет и 95 опыта",x,106,GREEN,w);
            button(c,"recipe","Показать рецепт",x,129,w,22,mx,my,true,false,()->{lineIndex=n/2;industryPage=1;});
            button(c,"contract",v.fulfilled?"Выполнено":"Внести из инвентаря",x,158,w,22,mx,my,!v.fulfilled,false,()->action("contract",n,0));
            paragraph(c,v.event.isEmpty()?"Событий сейчас нет":v.event,x,208,w,MUTED);return;
        }
        String[] lines={"1. Снизу печь для угля или медный блок для солнца.","2. В середине бочка. Сверху рабочий блок из списка.","3. ПКМ красным факелом по бочке: запуск и показания.","4. В бочку: сырьё в ячейку 1, уголь в 2, выход с 3.","Точило · сырое железо или золото → 12 кусочков за 12 Э","Булыжник → гравий (2 Э), гравий → кремень (4 Э)","Наковальня · 9 кусочков → слиток (3 Э), 8 угля → блок (8 Э)","Аметист · 4 осколка аметиста → осколок эха (60 Э)","4 гнилой плоти → кожа (16 Э), 4 песка → кварц (12 Э)","Уголь даёт 60 Э. Солнце даёт 2 Э за 2 с под открытым небом.","Сигнал на бочку ставит станок на паузу. Shift + ПКМ","красным факелом отключает станок и сбрасывает заряд."};
        for(int i=0;i<lines.length;i++)text(c,lines[i],L+11,56+i*17,i>=4&&i<=8?GREEN:TEXT,CW-23);
        
    }
    private void settings(DrawContext c,int mx,int my){
        int x=L+10,w=CW-20,bw=173;
        heading(c,"Настройки","Оформление сохраняется на вашем компьютере");
        int yy=52;
        String[] labels={"Стиль меню","Стиль границы","Закреплённые задания","Инвентарь и контейнеры","Ванильные меню","Анимации меню","Анимации границы"};
        String[] values={ClientStyle.menu().name(),ClientStyle.wall().name(),ClientStyle.HUD_NAMES[ClientStyle.hud()],ClientStyle.containerName(),ClientStyle.vanillaMenus()?"Выкл.":"Вкл.",ClientStyle.animations()?"Вкл.":"Выкл.",ClientStyle.wallMotion()?"Вкл.":"Выкл."};
        Runnable[] actions={()->ClientStyle.menu((ClientStyle.menuIndex()+1)%ClientStyle.MENUS.length),()->ClientStyle.wall((ClientStyle.wallIndex()+1)%ClientStyle.WALLS.length),ClientStyle::cycleHud,ClientStyle::cycleContainers,ClientStyle::toggleVanillaMenus,ClientStyle::toggleAnimations,ClientStyle::toggleWallMotion};
        for(int i=0;i<labels.length;i++){
            int y=yy+i*30;
            card(c,x,y,w,25,theme.edge());text(c,labels[i],x+8,y+9,TEXT,w-bw-16);
            button(c,"setting"+i,values[i]+"  ›",x+w-bw-4,y+2,bw,21,mx,my,true,false,actions[i]);
        }
        if(parent==null)button(c,"guide","Справочник мастерской",x,259,w,17,mx,my,true,false,()->guide=true);
        button(c,"resetStyle","Вернуть оформление по умолчанию",x,278,w,20,mx,my,true,false,ClientStyle::reset);
    }
    private void profile(DrawContext c,Net.View v){
        card(c,14,14,L-26,63,ACCENT);
        text(c,"Уровень "+v.level,22,22,TEXT,L-42);
        bar(c,22,36,L-43,6,v.level>=100&&!v.profile.unbound?1:v.xp,v.level>=100&&!v.profile.unbound?1:v.xpRequired,ACCENT);
        text(c,v.level>=100&&!v.profile.unbound?"MAX":v.xp+" / "+v.xpRequired+" XP",22,46,MUTED,L-42);
        text(c,"◇ "+v.coins+" монет",22,61,GOLD,L-42);
    }
    private void heading(DrawContext c,String heading,String sub){
        if(parent!=null||guide||m.changelog||m.settings)title(c,heading,L+9,T+7);text(c,sub,L+9,T+25,MUTED,CW-18);
    }
    private void pin(DrawContext c,String key,boolean pinned,int x,int y,int mx,int my,Runnable action){
        button(c,key,pinned?"Открепить":"Закрепить",x,y,71,18,mx,my,true,pinned,action);
    }
    private void quest(DrawContext c,Data.Quest q,int x,int y,int w,int h,String prefix,int mx,int my,boolean pinned,Runnable pinAction){
        card(c,x,y,w,h,q.complete?GREEN:ACCENT);
        boolean hint=q.hint!=null&&!q.hint.isEmpty();
        text(c,prefix+ProgressionClient.baseLabel(q),x+8,y+5,q.complete?GREEN:TEXT,w-(pinAction==null?17:94));
        if(hint)text(c,"Ближайший блок: "+q.hint,x+8,y+16,GOLD,w-16);
        text(c,(q.complete?"Выполнено":q.progress+" / "+q.amount)+"   ·   +"+q.xp+" XP   ·   +"+q.coins+" монет",x+8,y+(hint?27:22),MUTED,w-16);
        bar(c,x+8,y+h-8,w-16,4,q.progress,q.amount,q.complete?GREEN:ACCENT);
        if(pinAction!=null)pin(c,"pin"+prefix+q.kind+q.target,pinned,x+w-77,y+3,mx,my,pinAction);
    }
    private void daily(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Ежедневные задания","До обновления: "+ProgressionClient.timer(v));
        button(c,"dailyPin",v.pinnedDailies!=0?"Открепить все":"Закрепить все",L+CW-113,T+8,103,21,mx,my,true,v.pinnedDailies!=0,()->action("pin_daily",0,v.pinnedDailies==0?1:0));
        int n=0;
        int pages=Math.max(1,(v.daily.size()+2)/3);dailyPage%=pages;
        if(pages>1)button(c,"nextDayPage",(dailyPage+1)+"/"+pages+" ›",L+CW-168,T+8,50,21,mx,my,true,false,()->dailyPage=(dailyPage+1)%pages);
        for(int i=dailyPage*3;i<v.daily.size()&&i<dailyPage*3+3;i++){
            Data.Quest q=v.daily.get(i);if(q.complete)continue;
            quest(c,q,L+9,T+45+n*51,CW-18,47,(q.difficulty==1?"Лёгкое · ":"Среднее · "),mx,my,false,null);n++;
        }
        if(v.challenge!=null){
            int y=T+45+n*51;
            text(c,"Задание дня · только сегодня",L+11,y+2,GOLD,CW-22);
            quest(c,v.challenge,L+9,y+14,CW-18,59,"",mx,my,false,null);
        }
        if(n==0&&v.challenge==null){
            c.fill(L+9,T+80,L+CW-9,T+151,0xa0221937);
            centered(c,"Дождитесь обновления заданий",L+CW/2,T+109,TEXT,CW-30);
        }
    }
    private void shop(DrawContext c,Net.View v,int mx,int my){
        
        int w=(CW-28)/2,x=L+9;
        for(int i=0;i<v.shop.size();i++){
            var offer=v.shop.get(i);int index=i,xx=x+(i%2)*(w+10),y=25+(i/2)*39;
            boolean unlocked=v.level>=offer.level();
            card(c,xx,y,w,33,unlocked?ACCENT:LOCKED);
            Identifier id=Identifier.tryParse(offer.item());
            if(id!=null)c.drawItem(new ItemStack(Registries.ITEM.get(id)),xx+5,y+7);
            text(c,ProgressionClient.itemName(offer.item()),xx+25,y+4,unlocked?TEXT:LOCKED,w-32);
            text(c,"×"+offer.count(),xx+25,y+18,MUTED,31);
            button(c,"food"+i,unlocked?offer.price()+" монет":"ур. "+offer.level(),xx+61,y+14,w-66,16,mx,my,unlocked&&v.coins>=offer.price(),false,()->action("buy_food",index,0));
        }
    }
    private void scrollbar(DrawContext c,int x,int y,int h,int position,int max,int visible,IntConsumer setter){
        if(max<=0)return;
        int thumb=Math.max(12,(int)((long)h*visible/(visible+max))),ty=y+(int)((long)(h-thumb)*position/max);
        c.fill(x,y,x+5,y+h,0xff302844);
        c.fill(x,ty,x+5,ty+thumb,ACCENT);scrollArea=new ScrollArea(x-3,y,11,h,max,setter);
    }
    private void disc(DrawContext c,int cx,int cy,int r,int col){
        for(int py=-r;py<=r;py++){
            int h=(int)Math.sqrt(r*r-py*py);
            c.fill(cx-h,cy+py,cx+h+1,cy+py+1,col);
        }
    }
    private void link(DrawContext c,int x,int y,int tx,int ty,int color){
        int len=Math.max(Math.abs(tx-x),Math.abs(ty-y));
        if(len==0)return;
        if(y==ty){c.fill(Math.min(x,tx),y-1,Math.max(x,tx)+1,y+1,color);return;}
        if(x==tx){c.fill(x-1,Math.min(y,ty),x+1,Math.max(y,ty)+1,color);return;}
        for(int i=0;i<=len;i++){
            int a=x+(tx-x)*i/len,b=y+(ty-y)*i/len;
            c.fill(a,b,a+2,b+2,color);
        }
    }
    private void node(DrawContext c,String key,int x,int y,int radius,boolean active,boolean known,int col,String icon,int mx,int my,Runnable fn){
        boolean hot=fn!=null&&inside(mx,my,x-radius-2,y-radius-2,2*radius+4,2*radius+4);
        if(active||hot)disc(c,x,y,radius+3,mix(0xff17142a,col,.45f));
        disc(c,x,y,radius+1,active||hot?TEXT:known?col:0xff4a435e);
        disc(c,x,y,radius,known?mix(0xff151122,col,.18f):0xff06060a);
        if(known){
            if(icon!=null){
                c.getMatrices().push();c.getMatrices().translate(x,y,0);
                float scale=Math.min(1f,radius/9f);c.getMatrices().scale(scale,scale,1);
                c.drawItem(ProgressionClient.stack(icon),-8,-8);c.getMatrices().pop();
            }else disc(c,x,y,Math.max(2,radius/2),col);
        }
        if(fn!=null)hits.add(new Hit(key,x-radius-2,y-radius-2,2*radius+4,2*radius+4,fn));
    }
    private void fit(DrawContext c,String label,int center,int y,int width,int color){
        float factor=.83f;
        List<OrderedText> lines=textRenderer.wrapLines(Text.literal(label),(int)(width/factor));
        while(lines.size()>2&&factor>.38f){factor-=.05f;lines=textRenderer.wrapLines(Text.literal(label),(int)(width/factor));}
        c.getMatrices().push();c.getMatrices().translate(center,y,0);c.getMatrices().scale(factor,factor,1);
        for(int j=0;j<Math.min(2,lines.size());j++){
            OrderedText line=lines.get(j);
            c.drawTextWithShadow(textRenderer,line,-textRenderer.getWidth(line)/2,j*10,color);
        }
        c.getMatrices().pop();
    }
    private String questIcon(Data.Quest q){
        return switch(q.kind){
            case "mine","place","acquire","craft"->q.target;
            case "hunt","kill"->"minecraft:iron_sword";
            case "fish"->"minecraft:fishing_rod";
            case "biomes"->"minecraft:map";
            case "dimension"->"minecraft:ender_eye";
            case "trade"->"minecraft:emerald";
            case "enchant"->"minecraft:enchanted_book";
            case "breed"->"minecraft:wheat";
            case "below"->"minecraft:iron_pickaxe";
            case "height"->"minecraft:scaffolding";
            case "jump"->"minecraft:rabbit_foot";
            case "sneak"->"minecraft:feather";
            default->"minecraft:leather_boots";
        };
    }
    private void main(DrawContext c,Net.View v,int mx,int my){
        boolean reveal=v.admin&&m.showLocked;
        int active=Math.min(99,v.main);
        if(m.focus<0||m.lastMain!=v.main){
            m.focus=active;m.lastMain=v.main;m.mainScroll=Math.max(0,active/5-2);
        }
        m.mainScroll=MathHelper.clamp(m.mainScroll,0,16);
        if(!reveal&&m.focus>active)m.focus=active;
        int x=L+14,base=83;
        heading(c,"Главные задания","Выполнено "+v.main+" / 100   ·   "+(reveal?"Режим просмотра":"Колесо мыши для прокрутки"));
        button(c,"book","Мастерская",L+CW-118,47,109,18,mx,my,true,false,()->{guide=true;industryPage=1;});
        button(c,"mainPin",v.pinMain?"Открепить":"Закрепить",L+9,47,84,18,mx,my,v.active!=null,v.pinMain,()->action("pin_main",0,v.pinMain?0:1));
        int prevX=0,prevY=0;
        for(int i=0;i<20;i++){
            int idx=m.mainScroll*5+i,row=idx/5;
            int nx=x+29+(row%2==0?i%5:4-i%5)*72,ny=base+(i/5)*38;
            if(i>0)link(c,prevX,prevY,nx,ny,idx<=active?0xff5c968f:0xff3c3850);
            prevX=nx;prevY=ny;
        }
        for(int i=0;i<20;i++){
            int idx=m.mainScroll*5+i,row=idx/5;
            int nx=x+29+(row%2==0?i%5:4-i%5)*72,ny=base+(i/5)*38;
            boolean known=idx<=active||reveal;
            node(c,"main"+idx,nx,ny,13,m.focus==idx,known,idx<v.main?GREEN:idx==active?GOLD:ACCENT,
                known?questIcon(Catalog.main(idx,PREVIEW)):null,mx,my,known?()->m.focus=idx:null);
        }
        scrollbar(c,L+CW-14,71,138,m.mainScroll,16,4,n->m.mainScroll=n);
        int n=m.focus;Data.Quest q=n==v.main&&v.active!=null?v.active:Catalog.main(n,PREVIEW);
        if(n==v.main&&v.active!=null){
            quest(c,q,x,218,CW-26,49,(n+1)+". ",mx,my,false,null);
        }else{
            card(c,x,218,CW-26,49,n<v.main?GREEN:LOCKED);
            text(c,(n+1)+". "+ProgressionClient.label(q),x+8,226,TEXT,CW-44);
            text(c,n<v.main?"Выполнено":"Ещё закрыто",x+8,243,MUTED,CW-44);
        }
        button(c,"first","↑",x,276,36,19,mx,my,m.mainScroll>0,false,()->m.mainScroll=0);
        button(c,"active","К текущему",x+117,276,118,19,mx,my,true,false,()->{m.mainScroll=Math.max(0,active/5-2);m.focus=active;});
        button(c,"last","↓",x+CW-62,276,36,19,mx,my,m.mainScroll<16,false,()->m.mainScroll=16);
    }
    private static final Data.Config PREVIEW=new Data.Config();
    private double tierChance(int[] pools,int[] weights,int tier){
        if(tier<0||tier>=4||pools[tier]<=0)return 0;
        int total=0;for(int i=0;i<4;i++)if(pools[i]>0)total+=weights[i];
        return total<=0?0:100.0*weights[tier]/total;
    }
    private double modChance(int[] pool){return Arrays.stream(pool).sum()>0?dev.chunkprogression.Rewards.MOD_PERCENT:0;}
    private double tierChance(Net.View v,int tier,String category){
        int[] vanilla=category.equals("block")?v.blockPools:v.itemPools,mod=category.equals("block")?v.modBlockPools:v.modItemPools;
        double chance=modChance(mod)/100.0;
        return (1-chance)*tierChance(vanilla,v.rarityWeights,tier)+chance*tierChance(mod,v.rarityWeights,tier);
    }
    private String percent(double n){return String.format(Locale.ROOT,n<.1?"%.3f%%":n<1?"%.2f%%":"%.1f%%",n);}
    private void roll(DrawContext c,Net.View v,int mx,int my){
        heading(c,m.stats?"Статистика круток":"Космические контейнеры","Доступно круток: "+v.rolls+"   ·   "+v.coins+" монет");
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
                fit(c,ProgressionClient.itemName(rc.item()),px+(tile-4)/2,yy+40,tile-8,TEXT);
            }
            c.disableScissor();
            // Original violet aiming line, centered on the server-selected winner.
            c.fill(cx-4,y-4,cx+4,y-1,GOLD);c.fill(cx-4,y+h+1,cx+4,y+h+4,GOLD);
        }
        if(result!=null&&!ProgressionClient.rolling()){
            int col=ProgressionClient.rarityColor(result.rarity());
            centered(c,ProgressionClient.itemName(result.item()),cx,y+h+15,TEXT,w-8);
            centered(c,ProgressionClient.rarityName(result.rarity()),cx,y+h+29,col,w-8);
        }else if(ProgressionClient.rollBusy())centered(c,"Открытие контейнера...",cx,y+h+17,MUTED,w-8);
        else centered(c,"Выберите контейнер",cx,y+h+17,MUTED,w-8);
        int yy=B-55,bw=(w-6)/2;
        if(ProgressionClient.rolling()){
            button(c,"skipRoll","Пропустить анимацию",x,yy,w,24,mx,my,true,true,ProgressionClient::skipRoll);
        }else{
            boolean ready=!ProgressionClient.rollBusy()&&v.rolls>0;
            button(c,"rollBlock","Блоки",x,yy,bw,24,mx,my,ready,false,()->ProgressionClient.startRoll("block"));
            button(c,"rollItem","Предметы",x+bw+6,yy,w-bw-6,24,mx,my,ready,false,()->ProgressionClient.startRoll("item"));
        }
        button(c,"buyRoll","Купить крутку · "+v.rollCost+" монет",x,yy+29,w,22,mx,my,v.coins>=v.rollCost&&!ProgressionClient.rollBusy(),false,()->ProgressionClient.request(new Net.Request("buy_roll")));
    }
    private void statistics(DrawContext c,Net.View v,int mx,int my){
        int x=L+9,w=CW-18,box=(w-9)/4;
        for(int i=0;i<4;i++){
            int xx=x+i*(box+3),col=ProgressionClient.rarityColor(i);double block=tierChance(v,i,"block"),item=tierChance(v,i,"item");
            card(c,xx,T+45,box,48,col);
            centered(c,ProgressionClient.rarityName(i),xx+box/2,T+52,col,box-8);
            if(Math.abs(block-item)<.005)centered(c,percent(block),xx+box/2,T+70,TEXT,box-8);
            else{centered(c,percent(block)+" / "+percent(item),xx+box/2,T+70,TEXT,box-4);centered(c,"блок / предмет",xx+box/2,T+82,MUTED,box-6);}
        }
        double mb=modChance(v.modBlockPools),mi=modChance(v.modItemPools);
        text(c,"Модовые награды: "+(mb==mi?percent(mb):percent(mb)+" / "+percent(mi))+"    ·    Получено: "+v.totalRolls,x,T+104,TEXT,w);
        List<Map.Entry<String,Data.RollRecord>> history=new ArrayList<>(v.rollHistory.entrySet());
        history.sort(Comparator.<Map.Entry<String,Data.RollRecord>>comparingInt(e->e.getValue().rarity).reversed().thenComparing(e->ProgressionClient.itemName(e.getKey())));
        int rows=5,max=Math.max(0,history.size()-rows);m.statsScroll=Math.max(0,Math.min(max,m.statsScroll));
        if(history.isEmpty()){centered(c,"История пока пуста",L+CW/2,T+165,MUTED,w);return;}
        for(int i=0;i<rows&&m.statsScroll+i<history.size();i++){
            var e=history.get(m.statsScroll+i);Data.RollRecord r=e.getValue();int yy=T+125+i*33;int col=ProgressionClient.rarityColor(r.rarity);
            card(c,x,yy,w-7,31,col);c.drawItem(ProgressionClient.stack(e.getKey()),x+7,yy+6);
            text(c,ProgressionClient.itemName(e.getKey())+" ×"+r.count,x+28,yy+5,TEXT,w-40);
            text(c,ProgressionClient.rarityName(r.rarity)+(e.getKey().startsWith("minecraft:")?"":" · Мод"),x+28,yy+17,col,w-40);
        }
        scrollbar(c,L+CW-12,T+125,166,m.statsScroll,max,rows,n->m.statsScroll=n);
    }
    private boolean adjacent(Set<String> open,int x,int z){return open.contains(Data.key(x+1,z))||open.contains(Data.key(x-1,z))||open.contains(Data.key(x,z+1))||open.contains(Data.key(x,z-1));}
    private void downMarker(DrawContext c,int x,int y,int color){
        c.fill(x-3,y,x+4,y+1,color);c.fill(x-2,y+1,x+3,y+2,color);c.fill(x-1,y+2,x+2,y+3,color);c.fill(x,y+3,x+1,y+4,color);
    }
    private void surveyDetails(DrawContext c,Net.View v,int mx,int my){
        Net.Survey report=v.survey;
        heading(c,"Состав чанка",report==null?"Нет данных":report.cell()+" · "+biomeName(report.biome()));
        int x=L+9,w=CW-18;
        button(c,"backMap","К карте",x+w-87,T+5,87,20,mx,my,true,false,()->m.surveyOpen=false);
        if(report==null||!report.exact())return;
        List<Map.Entry<String,Long>> entries=new ArrayList<>(report.resources().entrySet());
        entries.sort(Comparator.<Map.Entry<String,Long>>comparingLong(Map.Entry::getValue).reversed());
        int max=Math.max(0,(entries.size()+1)/2-8);m.surveyScroll=Math.max(0,Math.min(max,m.surveyScroll));
        int cell=(w-14)/2;
        for(int i=0;i<16;i++){
            int idx=m.surveyScroll*2+i;if(idx>=entries.size())break;
            var e=entries.get(idx);int xx=x+(i%2)*(cell+3),yy=54+(i/2)*29;
            card(c,xx,yy,cell,25,theme.edge());
            c.drawItem(ProgressionClient.stack(e.getKey()),xx+4,yy+4);
            text(c,ProgressionClient.itemName(e.getKey()),xx+24,yy+3,TEXT,cell-30);
            text(c,String.valueOf(e.getValue()),xx+24,yy+13,GOLD,cell-30);
        }
        scrollbar(c,x+w-5,54,232,m.surveyScroll,max,8,vv->m.surveyScroll=vv);
        text(c,"Прогноз закрытого чанка / остаток открытого",x,292,MUTED,w-8);
    }
    private void territory(DrawContext c,Net.View v,int mx,int my){
        if(m.surveyOpen&&v.profile.has(5)&&v.survey!=null){surveyDetails(c,v,mx,my);return;}
        Set<String> open=new HashSet<>(v.open.getOrDefault(v.dimension,List.of()));
        Map<String,Net.FundView> funds=v.funds.getOrDefault(v.dimension,Map.of());
        if(!m.mapInit||!m.dimension.equals(v.dimension)){
            m.mapCenterX=v.playerX+.5;m.mapCenterZ=v.playerZ+.5;m.mapInit=true;m.dimension=v.dimension;m.inspect="";m.surveyOpen=false;m.selected=false;m.selection.clear();
        }
        m.selection.removeAll(open);m.selected=!m.selection.isEmpty();
        if(m.selected){int[] first=Data.coords(m.selection.iterator().next());m.selX=first[0];m.selZ=first[1];}
        Set<String> linked=new HashSet<>(open);linked.addAll(m.selection);
        heading(c,"Территория","Открыто: "+open.size()+"    ·    Жетоны: "+v.profile.tokens+"    ·    Д деревня · Э крепость · ПКМ рамка");
        button(c,"ten","10 рядом · −25%",L+CW-119,T+3,110,18,mx,my,v.pending==0,false,()->{
            var cells=Territory.around(open,v.footprints,funds.keySet(),v.playerX,v.playerZ,10);
            if(cells.size()==10){m.selection.clear();m.selection.addAll(cells);}
        });
        mapX=L+9;mapY=T+41;mapW=CW-18;mapH=m.selected?CH-112:CH-52;if(v.profile.has(0))mapH-=43;mapEnabled=true;
        c.fill(mapX,mapY,mapX+mapW,mapY+mapH,0xf00c0917);
        int cell=m.cell,midX=mapX+mapW/2,midZ=mapY+mapH/2;
        int minX=(int)Math.floor(m.mapCenterX-mapW/(2.0*cell))-1,maxX=(int)Math.ceil(m.mapCenterX+mapW/(2.0*cell))+1;
        int minZ=(int)Math.floor(m.mapCenterZ-mapH/(2.0*cell))-1,maxZ=(int)Math.ceil(m.mapCenterZ+mapH/(2.0*cell))+1;
        if(v.admin&&developer){
            text(c,"ПКМ: открыть и телепортироваться",mapX,T+9,GOLD,235);
            String area=v.dimension+minX+","+minZ+","+cell;
            if(v.radar&&!area.equals(lastArea)&&System.currentTimeMillis()-lastRadar>650){
                var radar=new Net.Request("admin_view");radar.dimension=v.dimension;radar.x=(int)Math.floor(m.mapCenterX);radar.z=(int)Math.floor(m.mapCenterZ);
                radar.amount=(maxX-minX)/2+2;radar.index=(maxZ-minZ)/2+2;
                ProgressionClient.request(radar);lastArea=area;lastRadar=System.currentTimeMillis();
            }else if(!v.radar)lastArea="";
        }
        scissor(c,mapX,mapY,mapW,mapH);
        for(int az=minZ;az<=maxZ;az++)for(int ax=minX;ax<=maxX;ax++){
            int px=(int)Math.floor(midX+(ax-m.mapCenterX)*cell),py=(int)Math.floor(midZ+(az-m.mapCenterZ)*cell);
            String k=Data.key(ax,az);boolean isOpen=open.contains(k),edge=!isOpen&&adjacent(linked,ax,az),focused=m.selection.contains(k);
            String biome=v.biomes.get(k);
            int base=focused?0xff8b63bd:isOpen?0xff34685e:edge?0xff503675:0xff1b172a;
            if(edge&&inside(mx,my,px,py,cell,cell)&&inside(mx,my,mapX,mapY,mapW,mapH))base=0xff8a65c1;
            if(isOpen&&v.dimension.equals("chunkprogression:echo")&&dev.chunkprogression.Sites.unstable(ax,az))base=0xff913764;
            if(focused)c.fill(px-1,py-1,px+cell,py+cell,0xffead4ff);
            c.fillGradient(px,py,px+cell-1,py+cell-1,base,mix(base,0xff100b18,.2f));
            if(edge)c.fill(px,py,px+cell-1,py+1,0xff9e80d8);
            if(v.markers.containsKey(k)){
                int mark=v.markers.get(k);int hue=mark>=10?0xfff2f0e8:new int[]{0xffd0ccda,0xff6abaff,0xffcc84ff,0xffffc55c,0xffff6279}[Math.min(4,Math.max(0,mark))];
                var footprint=v.footprints.get(k);
                if(footprint==null&&cell<11){disc(c,px+cell/2,py+cell/2,2,mark==20?GREEN:mark==21?GOLD:hue);}else if(footprint==null){if(mark>=10)disc(c,px+cell/2,py+cell/2,6,0xff53606e);centered(c,mark==20?"Д":mark==21?"Э":"?",px+cell/2,py+cell/2-4,hue,cell);
                    if(v.underground.contains(k))downMarker(c,px+cell/2,py+cell/2+5,0xff9ee9f5);}
                else {
                    if(!footprint.contains(Data.key(ax-1,az)))c.fill(px,py,px+1,py+cell,hue);
                    if(!footprint.contains(Data.key(ax+1,az)))c.fill(px+cell-1,py,px+cell,py+cell,hue);
                    if(!footprint.contains(Data.key(ax,az-1)))c.fill(px,py,px+cell,py+1,hue);
                    if(!footprint.contains(Data.key(ax,az+1)))c.fill(px,py+cell-1,px+cell,py+cell,hue);
                }
            }
            if(v.sites.containsKey(k))centered(c,"◆",px+cell/2,py+cell/2-4,GOLD,cell);
            
            if(funds.containsKey(k)){Net.FundView f=funds.get(k);bar(c,px+2,py+cell-4,cell-5,2,f.paid(),f.cost(),GOLD);}
        }
        for(var e:v.footprints.entrySet())if(e.getKey().equals(e.getValue().getFirst())){
            int[] xy=Data.coords(e.getKey());int maxX2=xy[0],maxZ2=xy[1];
            for(String part:e.getValue()){int[] at=Data.coords(part);maxX2=Math.max(maxX2,at[0]);maxZ2=Math.max(maxZ2,at[1]);}
            int xx=(int)(midX+((xy[0]+maxX2+1)/2.0-m.mapCenterX)*cell),yy=(int)(midZ+((xy[1]+maxZ2+1)/2.0-m.mapCenterZ)*cell);
            int hue=new int[]{0xffd0ccda,0xff6abaff,0xffcc84ff,0xffffc55c,0xffff6279}[Math.max(0,Math.min(4,v.markers.getOrDefault(e.getKey(),0)))];
            disc(c,xx,yy,7,0xff1d1631);centered(c,"?",xx,yy-4,hue,14);
            if(v.underground.contains(e.getKey()))downMarker(c,xx,yy+5,0xff9ee9f5);
        }
        if(client.player!=null){
            int ux=(int)(midX+(client.player.getX()/16-m.mapCenterX)*cell),uz=(int)(midZ+(client.player.getZ()/16-m.mapCenterZ)*cell);
            double yaw=Math.toRadians(client.player.getYaw());
            disc(c,ux,uz,6,0xff151124);disc(c,ux,uz,4,0xff46edff);
            disc(c,ux-(int)(Math.sin(yaw)*6),uz+(int)(Math.cos(yaw)*6),2,0xffffffff);
            if(inside(mx,my,ux-7,uz-7,14,14))text(c,"Вы",ux+8,uz-5,TEXT,32);
        }
        if(boxDrag)c.fill((int)Math.min(mx,downX),(int)Math.min(my,downY),(int)Math.max(mx,downX)+1,(int)Math.max(my,downY)+1,0x7856adff);
        c.disableScissor();
        c.fill(mapX,mapY,mapX+mapW,mapY+1,0xff7c609f);
        int surveyOffset=v.profile.has(0)?43:0;
        if(surveyOffset>0){
            int sy=mapY+mapH+2;
            card(c,mapX,sy,mapW,39,theme.edge());
            String k=m.inspect;
            String biome=v.biomes.get(k);
            Net.Survey report=v.survey;
            if(report!=null&&report.cell().equals(k))biome=report.biome();
            String caption=biome==null?"Нажмите на чанк для разведки":biomeName(biome);
            if(report!=null&&report.cell().equals(k)&&report.height()!=Integer.MIN_VALUE)caption+=" · Y "+report.height();
            String structure=v.markerNames.get(k);
            if(v.traits.containsKey(k))caption+=" · "+v.traits.get(k);if(structure!=null)caption+=" · "+structure.replace("minecraft:","").replace('_',' ');
            if(v.underground.contains(k))caption+=" · под землёй";
            text(c,caption,mapX+6,sy+4,TEXT,mapW-12);
            if(v.profile.has(5)){
                boolean ready=report!=null&&report.cell().equals(k)&&report.exact();
                button(c,"survey",ready?"Состав":"Разведать",mapX+mapW-79,sy+19,73,16,mx,my,!k.isEmpty(),false,()->{if(ready){m.surveyOpen=true;m.surveyScroll=0;}else requestSurvey(v,k,true);});
                if(report!=null&&report.cell().equals(k)&&report.exact()){
                    String counts=report.resources().entrySet().stream().sorted(Comparator.<Map.Entry<String,Long>>comparingLong(Map.Entry::getValue).reversed()).limit(3).map(e->ProgressionClient.itemName(e.getKey())+" "+e.getValue()).collect(java.util.stream.Collectors.joining(" · "));
                    if(v.profile.has(8)){String ore=report.resources().entrySet().stream().filter(e->e.getKey().contains("_ore")||e.getKey().endsWith("ancient_debris")).sorted(Map.Entry.comparingByKey()).limit(3).map(e->ProgressionClient.itemName(e.getKey())+" "+e.getValue()).collect(java.util.stream.Collectors.joining(" · "));if(!ore.isEmpty())counts=ore;}
                    text(c,counts,mapX+6,sy+23,MUTED,mapW-93);
                }else text(c,"Запросить состав чанка",mapX+6,sy+23,MUTED,mapW-93);
            }
        }
        if(v.pending>0){m.selection.clear();text(c,"Осталось открыть: "+v.pending,mapX,mapY+mapH+3+surveyOffset,GOLD,mapW);return;}
        if(!m.selected)return;
        int count=m.selection.size(),tokens=Math.min(count,v.profile.tokens);
        long price=Territory.quote(v.nextCost,v.increment,v.cap,count,tokens,v.profile.landBonus());
        if(count>1||(!funds.containsKey(m.selection.iterator().next())&&tokens>0)){
            boolean valid=!Territory.order(open,m.selection).isEmpty()&&Collections.disjoint(funds.keySet(),m.selection);
            int yy=mapY+mapH+7+surveyOffset;
            text(c,valid?"Чанков: "+count+"   ·   Скидка "+Territory.discount(count==10?10:count-tokens)+"%   ·   Жетоны: "+tokens:"Выберите связанную область без начатых взносов",mapX,yy+6,GOLD,mapW);
            button(c,"payBatch","Открыть за "+price+" монет",mapX,yy+24,mapW-95,27,mx,my,valid&&v.coins>=price,true,()->{
                Net.Request req=new Net.Request("batch");req.cells=List.copyOf(m.selection);req.dimension=v.dimension;req.quote=price;req.amount=tokens;ProgressionClient.request(req);
            });
            button(c,"resetBatch","Сбросить",mapX+mapW-90,yy+24,90,27,mx,my,true,false,m.selection::clear);return;
        }
        Net.FundView f=funds.get(Data.key(m.selX,m.selZ));long cost=f==null?price:f.cost(),paid=f==null?0:f.paid(),remaining=Math.max(0,cost-paid);
        int y=mapY+mapH+7+surveyOffset;card(c,mapX,y,mapW,59,ACCENT);
        text(c,"Чанк "+m.selX+", "+m.selZ+"  ·  "+paid+" / "+cost+" монет",mapX+7,y+5,TEXT,mapW-14);
        bar(c,mapX+7,y+17,mapW-14,4,paid,cost,GOLD);
        int fullW=129;button(c,"fundAll","Внести полностью",mapX+7,y+28,fullW,24,mx,my,v.coins>=remaining&&(remaining>0||f!=null),false,()->fund(v,true,0));
        sliderX=mapX+fullW+17;sliderY=y+40;sliderW=mapW-fullW-82;sliderMax=(int)Math.min(Integer.MAX_VALUE,Math.min(v.coins,remaining));
        m.amount=Math.max(1,Math.min(Math.max(1,sliderMax),m.amount));
        text(c,sliderMax>0?m.amount+" монет":"0 монет",sliderX,y+27,MUTED,sliderW);
        c.fill(sliderX,sliderY,sliderX+sliderW,sliderY+5,0xff3c3150);
        int pos=sliderMax<=1?sliderX:sliderX+(int)Math.round((sliderW-1)*(m.amount-1.0)/(sliderMax-1.0));
        c.fill(sliderX,sliderY,pos+1,sliderY+5,ACCENT);c.fill(pos-2,sliderY-3,pos+3,sliderY+8,sliderMax>0?TEXT:LOCKED);
        button(c,"fundPartial","Внести",mapX+mapW-61,y+28,54,24,mx,my,sliderMax>0,false,()->fund(v,false,m.amount));
    }
    private String biomeName(String id){
        if(id==null||id.isEmpty())return "Неизвестный биом";
        int colon=id.indexOf(':');if(colon<0||colon==id.length()-1)return id;String key="biome."+id.substring(0,colon)+"."+id.substring(colon+1);
        return Text.translatable(key).getString();
    }
    private void requestSurvey(Net.View v,String k,boolean resources){
        if(k.isEmpty())return;int[] xy=Data.coords(k);Net.Request req=new Net.Request("survey");
        req.dimension=v.dimension;req.x=xy[0];req.z=xy[1];req.amount=resources?1:0;ProgressionClient.request(req);
    }
    private void fund(Net.View v,boolean full,int amount){
        Net.Request r=new Net.Request(full?"contribute_full":"contribute");r.dimension=v.dimension;r.x=m.selX;r.z=m.selZ;r.amount=amount;
        var f=v.funds.getOrDefault(v.dimension,Map.of()).get(Data.key(r.x,r.z));
        r.quote=f==null?Territory.quote(v.nextCost,v.increment,v.cap,1,0,v.profile.landBonus()):f.cost()-f.paid();
        ProgressionClient.request(r);
    }
    private void numeric(DrawContext c,String key,String label,String action,int initial,int max,int x,int y,int w,int mx,int my){
        text(c,label,x+3,y+7,TEXT,110);
        int fx=x+115,fw=w-218;
        TextFieldWidget field=adminFields.computeIfAbsent(key,k->{
            TextFieldWidget f=new TextFieldWidget(textRenderer,fx,y,fw,23,Text.literal(label));
            f.setMaxLength(7);f.setTextPredicate(value->value.matches("[0-9]{0,7}"));f.setText(Integer.toString(initial));return f;
        });
        visibleFields.add(field);field.setX(fx);field.setY(y);field.setWidth(fw);field.render(c,mx,my,0);VanillaUi.border(c,fx,y,fw,23,theme,field.isFocused());
        int value;try{value=Integer.parseInt(field.getText());}catch(NumberFormatException ex){value=0;}
        final int n=value;
        button(c,key+"submit",action.equals("admin_main_at")?"Выполнить":action.equals("admin_chunks")?"Открыть":"Выдать",x+w-98,y,98,23,mx,my,n>0&&n<=max,false,()->action(action,action.equals("admin_main_at")?n:0,n));
    }
    private void admin(DrawContext c,Net.View v,int mx,int my){
        heading(c,"Разработчик","Доступ только для оператора");
        int x=L+9,w=CW-18,y=T+44,bw=(w-8)/3;
        if(adminPage){
            numeric(c,"points","Очки навыков","admin_points",5,60,x,y,w,mx,my);
            numeric(c,"days","Ежедневных 1-8","admin_count",3,8,x,y+30,w,mx,my);
            button(c,"allSkills","Изучить все навыки",x,y+60,w,22,mx,my,true,false,()->action("admin_skills",0,1));
            button(c,"allArchive","Открыть архив и все места команды",x,y+88,w,22,mx,my,true,false,()->action("admin_archive",0,1));
            button(c,"fifty","Открыть 50 чанков вокруг",x,y+116,w,22,mx,my,true,false,()->action("admin_chunks",0,50));
            button(c,"team",v.teamMode?"Вернуть личные профили":"Полный мультиплеер · отдельный профиль (тест)",x,y+145,w,22,mx,my,true,v.teamMode,()->action("admin_team",0,v.teamMode?0:1));
            button(c,"mapDev",v.radar?"Все метки: вкл.":"Все метки: выкл.",x,y+175,w/2,22,mx,my,true,v.radar,()->{developer=true;action("admin_radar",0,v.radar?0:1);});
            button(c,"backAdmin","← Назад",x+w/2+4,y+175,w/2-4,22,mx,my,true,false,()->adminPage=false);return;
        }
        button(c,"reveal",m.showLocked?"Скрыть закрытые задания":"Показать все главные задания",x,y,w,24,mx,my,true,m.showLocked,()->{m.showLocked=!m.showLocked;if(m.showLocked){m.tab=MAIN;m.mainScroll=0;}});
        y+=30;numeric(c,"xp","Опыт (XP)","admin_xp",100,1000000,x,y,w,mx,my);
        y+=29;numeric(c,"coins","Монеты","admin_coins",500,1000000,x,y,w,mx,my);
        y+=29;numeric(c,"chunks","Число чанков","admin_chunks",1,32,x,y,w,mx,my);
        y+=29;numeric(c,"mission","Номер задания","admin_main_at",Math.min(100,v.main+1),100,x,y,w,mx,my);
        y+=29;button(c,"dailyRefresh","Обновить ежедневные",x,y,w,23,mx,my,true,false,()->ProgressionClient.request(new Net.Request("admin_daily")));
        y+=27;button(c,"moreAdmin","Инструменты мира →",x,y,w,21,mx,my,true,false,()->adminPage=true);
        y+=24;for(int i=0;i<3;i++){int choice=i;button(c,"storyDone"+i,i==0?"Сюжет: выполнить":"Выбор "+(i+1),x+i*(bw+4),y,bw,20,mx,my,v.step<50&&(i==0||Campaign.task(v.step).kind().equals("vote")),false,()->action("admin_story",v.step,choice));}
    }
    private static List<String> changelogLines(){
        try(var stream=ProgressionScreen.class.getResourceAsStream("/assets/chunkprogression/changelog.txt")){
            if(stream==null)return List.of("0.2.0 · Обновление прогрессии");
            return new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).lines()
                .filter(line->!line.startsWith("# "))
                .map(line->line.startsWith("### ")?line.substring(4):line.startsWith("## ")?line.substring(3):line).toList();
        }catch(java.io.IOException e){return List.of("0.2.0 · Обновление прогрессии");}
    }
    private static final List<String> CHANGELOG=changelogLines();
    private void changelog(DrawContext c,int mx,int my){
        heading(c,"Ченджлог","История обновлений");
        int start=T+44,y=start;List<OrderedText> lines=new ArrayList<>();List<Integer> colors=new ArrayList<>();
        for(String row:CHANGELOG){
            if(row.isEmpty()){lines.add(Text.literal("").asOrderedText());colors.add(MUTED);continue;}
            List<OrderedText> wrap=textRenderer.wrapLines(Text.literal(row),CW-29);
            for(OrderedText line:wrap){lines.add(line);colors.add(row.startsWith("0.")?GOLD:row.equals("Добавлено")?GREEN:row.equals("Исправлено")?ACCENT:row.equals("Удалено")?0xffef959e:TEXT);}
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
            if(adminVisible){
                for(TextFieldWidget field:visibleFields)if(inside(x,y,field.getX(),field.getY(),field.getWidth(),field.getHeight())){
                    if(focusedField!=null)focusedField.setFocused(false);
                    focusedField=field;field.setFocused(true);field.mouseClicked(x,y,button);return true;
                }
            }
            if(focusedField!=null){focusedField.setFocused(false);focusedField=null;}
            if(scrollArea!=null&&inside(x,y,scrollArea.x,scrollArea.y,scrollArea.w,scrollArea.h)){scrollDrag=true;setScroll(y);return true;}
            if(mapEnabled&&sliderMax>0&&inside(x,y,sliderX-4,sliderY-6,sliderW+8,18)){sliderDrag=true;setSlider(x);return true;}
            if(mapEnabled&&inside(x,y,mapX,mapY,mapW,mapH)){mapDrag=true;downX=x;downY=y;travel=0;return true;}
            for(int i=hits.size()-1;i>=0;i--){
                Hit h=hits.get(i);if(inside(x,y,h.x,h.y,h.w,h.h)){press.put(h.id,System.currentTimeMillis());ProgressionClient.click();h.action.run();return true;}
            }
        }
        if(button==1&&mapEnabled&&inside(lx(mouseX),ly(mouseY),mapX,mapY,mapW,mapH)){boxDrag=true;downX=lx(mouseX);downY=ly(mouseY);return true;}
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
        if(button==1&&boxDrag){
            boxDrag=false;var v=ProgressionClient.view;if(v==null||!mapEnabled)return true;
            int x1=(int)Math.floor(m.mapCenterX+(downX-mapX-mapW/2.0)/m.cell),z1=(int)Math.floor(m.mapCenterZ+(downY-mapY-mapH/2.0)/m.cell);
            int x2=(int)Math.floor(m.mapCenterX+(Math.max(mapX,Math.min(mapX+mapW-1,lx(mouseX)))-mapX-mapW/2.0)/m.cell);
            int z2=(int)Math.floor(m.mapCenterZ+(Math.max(mapY,Math.min(mapY+mapH-1,ly(mouseY)))-mapY-mapH/2.0)/m.cell);
            if(developer&&v.admin&&Math.hypot(lx(mouseX)-downX,ly(mouseY)-downY)<3){
                var request=new Net.Request("admin_tp");request.x=x1;request.z=z1;request.dimension=v.dimension;
                ProgressionClient.request(request);return true;
            }
            Set<String> opened=new HashSet<>(v.open.getOrDefault(v.dimension,List.of()));m.selection.clear();
            for(int z=Math.min(z1,z2);z<=Math.max(z1,z2);z++)for(int x=Math.min(x1,x2);x<=Math.max(x1,x2);x++){
                String k=Data.key(x,z);if(opened.contains(k)||m.selection.contains(k))continue;
                var group=v.footprints.getOrDefault(k,List.of(k));if(m.selection.size()+group.size()<=128)m.selection.addAll(group);
            }return true;
        }
        if(button==0){
            if(sliderDrag||scrollDrag){sliderDrag=scrollDrag=false;return true;}
            if(mapDrag){
                mapDrag=false;Net.View v=ProgressionClient.view;double x=lx(mouseX),y=ly(mouseY);
                if(v!=null&&travel<=2&&inside(x,y,mapX,mapY,mapW,mapH)){
                    int cx=(int)Math.floor(m.mapCenterX+(x-mapX-mapW/2.0)/m.cell),cz=(int)Math.floor(m.mapCenterZ+(y-mapY-mapH/2.0)/m.cell);
                    Set<String> open=new HashSet<>(v.open.getOrDefault(v.dimension,List.of()));
                    String k=Data.key(cx,cz);m.inspect=k;if(v.profile.has(0))requestSurvey(v,k,false);
                    List<String> group=v.footprints.getOrDefault(k,List.of(k));
                    if(m.selection.contains(k))m.selection.removeAll(group);
                    else if(open.contains(k))m.selection.clear();
                    else if(m.selection.size()+group.size()<=128&&group.stream().anyMatch(part->{
                        int[] xy=Data.coords(part);return adjacent(open,xy[0],xy[1])||adjacent(m.selection,xy[0],xy[1]);
                    }))m.selection.addAll(group);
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
        if(guide){if(industryPage==1)lineIndex=Math.floorMod(lineIndex+delta,30);return true;}
        if(m.settings)return false;
        if(m.changelog)m.changeScroll=Math.max(0,m.changeScroll+delta);
        else if(m.tab==ARCHIVE&&!m.reading)m.page+=delta;
        else if(m.tab==MAIN)m.mainScroll=Math.max(0,m.mainScroll+delta);

        else if(m.tab==ROLL&&m.stats)m.statsScroll=Math.max(0,m.statsScroll+delta);
        else if(m.tab==MAP&&m.surveyOpen)m.surveyScroll=Math.max(0,m.surveyScroll+delta);
        else if(m.tab==MAP&&mapEnabled&&inside(x,y,mapX,mapY,mapW,mapH)){
            double beforeX=m.mapCenterX+(x-mapX-mapW/2.0)/m.cell,beforeZ=m.mapCenterZ+(y-mapY-mapH/2.0)/m.cell;
            m.cell=Math.max(5,Math.min(42,m.cell-delta*2));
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
    private void completion(DrawContext c,Net.View v){
        int x=L+10,w=CW-20;
        title(c,"Прохождение на 100%",L+9,T+7);
        double score=Campaign.completion(v.main,v.step,v.profile.entries(v.archive.size(),v.siteCount),v.siteCount);
        card(c,x,57,w,61,ACCENT);
        centered(c,String.format(Locale.ROOT,"%.1f%%",score>=100?100:Math.floor(score*10)/10),x+w/2,70,score>=100?GOLD:TEXT,w-10);
        bar(c,x+12,92,w-24,10,(long)Math.round(score*100),10000,GREEN);
        String[] names={"Главные задания","Сюжетные задания","Архив целиком","Типы структур"};
        int[] values={v.main,v.step,v.profile.entries(v.archive.size(),v.siteCount),v.siteCount},max={100,50,Campaign.ARCHIVE_TOTAL,Campaign.SITE.length};
        int[] cols={GOLD,ACCENT,0xff71d6ff,GREEN};
        for(int i=0;i<4;i++){
            int y=129+i*38;
            text(c,names[i],x+1,y,cols[i],w-100);
            text(c,values[i]+" / "+max[i],x+w-74,y,TEXT,72);
            bar(c,x,y+15,w,6,values[i],max[i],cols[i]);
        }

    }
    private String storyGoal(Campaign.Task task){return ProgressionClient.storyGoal(task);}
    private void story(DrawContext c,Net.View v,int mx,int my){
        int x=L+10,w=CW-20;
        if(v.legacy){heading(c,"Сюжет","Для новой кампании создайте новый мир.");return;}
        int active=Math.min(49,v.step);
        if(m.lastStory!=v.step||m.storyFocus<0){m.lastStory=v.step;m.storyFocus=active;}
        heading(c,"Сюжет",v.step>=50?"Финал · "+Campaign.END[v.ending]:"Общая кампания · "+v.step+" / 50 · "+v.online+" допущено");
        if(v.step<50)button(c,"storyPin",v.pinStory?"Открепить":"Закрепить",x+w-102,T+4,102,21,mx,my,true,v.pinStory,()->action("pin_story",0,v.pinStory?0:1));
        if(v.step>=50)button(c,"echo",v.dimension.equals("chunkprogression:echo")?"Домой":"Войти в Эхо",x+w-100,T+4,100,21,mx,my,true,true,()->action("travel",0,0));
        int sx=x+20,sy=60,dx=(w-40)/9,dy=22;
        for(int i=0;i<50;i++){
            int col=i/5,row=i%5,dir=col%2==0?1:-1,nx=sx+col*dx,ny=sy+(dir==1?row:4-row)*dy;
            if(row<4)link(c,nx,ny,nx,ny+dy*dir,i<v.step?GREEN:0xff49405f);
            else if(col<9)link(c,nx,ny,nx+dx,ny,i<v.step?GREEN:0xff49405f);
        }
        for(int i=0;i<50;i++){
            int n=i,nx=sx+(i/5)*dx,ny=sy+((i/5)%2==0?i%5:4-i%5)*dy;
            boolean known=i<=active;
            var t=Campaign.task(i);
            String icon=switch(t.kind()){case "site"->Campaign.siteIcon(Integer.parseInt(t.target()));case "mine"->"minecraft:iron_pickaxe";case "vote"->"minecraft:written_book";default->"minecraft:"+t.target();};
            node(c,"story"+i,nx,ny,8,m.storyFocus==i,known,i<v.step?GREEN:i==active?GOLD:ACCENT,known?icon:null,mx,my,()->m.storyFocus=n);
        }
        int n=m.storyFocus;boolean known=n<=active;
        var task=Campaign.task(n);
        card(c,x,160,w,138,known?ACCENT:LOCKED);
        text(c,(n+1)+". "+Campaign.CHAPTER[n/5]+"   ·   "+(n<v.step?"Выполнено":n==v.step?"Текущее":"Закрыто"),x+8,168,known?GOLD:LOCKED,w-16);
        if(!known){text(c,"Завершите предыдущие задания, чтобы открыть запись.",x+8,189,MUTED,w-16);return;}
        int yy=n<v.step?Math.max(paragraph(c,task.text(),x+8,184,w-16,TEXT)+2,210):190;
        if(n!=v.step){
            if(v.step>=50&&n==49){
                paragraph(c,Campaign.EPILOGUE[v.ending],x+8,yy,w-16,MUTED);
                text(c,"Полевые замеры: "+v.profile.contractProgress+" / "+(3+v.profile.contracts%5),x+8,280,GOLD,w-16);
            }else paragraph(c,storyGoal(task),x+8,yy,w-16,MUTED);
            return;
        }
        if(task.kind().equals("vote")){
            String[] options=Campaign.CHOICE[n/10].split("\\|");
            int bw=(w-20)/3;
            text(c,v.voted?"Ваш голос принят":"Выберите ответ · нужно большинство",x+8,yy,MUTED,w-16);
            for(int i=0;i<3;i++){int j=i,xx=x+6+i*(bw+4);
                button(c,"vote"+i,"",xx,yy+17,bw,24,mx,my,true,false,()->action("story",v.step,j));
                fit(c,options[i],xx+bw/2,yy+20,bw-5,TEXT);
                centered(c,new String[]{"+2 жетона","+250 монет","+1 крутка"}[i]+" · "+v.votes[i],xx+bw/2,yy+44,GOLD,bw);
            }
        }else{
            text(c,storyGoal(task),x+8,yy,TEXT,w-16);
            text(c,v.progress+" / "+task.count()+"    ·    +"+((v.step+1)%5==0?2:1)+" очк. навыков",x+8,yy+13,MUTED,w-16);
            bar(c,x+8,yy+25,w-16,4,v.progress,task.count(),GREEN);
            if(task.kind().equals("give"))button(c,"submit","Внести из инвентаря",x+8,yy+35,w-16,23,mx,my,true,true,()->action("story",v.step,0));
            else paragraph(c,task.kind().equals("site")?v.bearing:"Подойдут также дёрн, гранит, диорит и андезит. Поставленные блоки не считаются.",x+8,yy+35,w-16,MUTED);
        }
    }
    private static final String[] ICONS=("map compass spyglass golden_pickaxe daylight_detector cartography_table brewing_stand lightning_rod ender_eye compass "+
        "copper_ingot golden_apple emerald experience_bottle gold_block emerald_block enchanting_table nether_star diamond clock "+
        "turtle_helmet lantern leather_boots magma_cream rabbit_foot feather glistering_melon_slice bread shield netherite_sword "+
        "iron_pickaxe coal wheat oak_sapling flint raw_iron quartz diamond_pickaxe fishing_rod diamond "+
        "bundle lapis_lazuli chest amethyst_cluster experience_bottle blue_ice ender_chest purple_candle nether_star dragon_egg "+
        "glass potion lightning_rod glowstone_dust end_crystal cobweb anchor echo_shard sculk_sensor conduit").replace(" anchor "," respawn_anchor ").split(" ");
    private static final int[] COLORS={0xff64caff,0xffffc46a,0xffff858d,0xff77dd9b,0xffc794ff,0xff63eee0};
    private void skills(DrawContext c,Net.View v,int mx,int my){
        var a=v.profile;int x=L+10,w=CW-20;
        heading(c,"Древо навыков","Свободно очков: "+a.points(v.step)+"   ·   Изучено "+a.skills.size()+" / 60");
        if(!a.visible(m.node))m.node=0;
        int branch=m.node/10;
        for(int b=0;b<6;b++){
            int base=b*10,done=0;
            while(done<10&&a.has(base+done))done++;
            int next=base+Math.min(9,done);
            int bx=x+b%3*123,by=49+b/3*25;
            button(c,"branch"+b,Campaign.BRANCH[b]+" · "+done+"/10",bx,by,119,21,mx,my,true,b==branch,()->m.node=next);
            c.fill(bx+1,by+19,bx+1+done*11,by+21,COLORS[b]);
        }
        int hoverNode=-1;
        int[] xs={30,106,182,258,334,334,258,182,106,30};
        int[] ys={125,135,125,135,125,191,181,191,181,191};
        for(int i=0;i<9;i++)link(c,x+xs[i],ys[i],x+xs[i+1],ys[i+1],a.has(branch*10+i)?COLORS[branch]:0xff423954);
        for(int i=0;i<10;i++){
            int n=branch*10+i,xx=x+xs[i],yy=ys[i];boolean visible=a.visible(n);
            node(c,"skill"+n,xx,yy,visible?16:9,m.node==n,visible,a.has(n)?COLORS[branch]:GOLD,visible?"minecraft:"+ICONS[n]:null,mx,my,visible?()->m.node=n:null);
            if(a.has(n))disc(c,xx+11,yy+11,4,GREEN);
            if(visible&&inside(mx,my,xx-17,yy-17,34,34))hoverNode=n;
        }
        int n=hoverNode>=0?hoverNode:m.node;
        boolean have=a.has(n),ready=n%10==0||a.has(n-1);
        card(c,x,235,w,61,COLORS[n/10]);
        paragraph(c,Campaign.SKILLS[n],x+9,244,w-16,TEXT);
        text(c,have?"Изучено":ready?"1 очко · навсегда":"Нужен предыдущий навык",x+9,273,MUTED,211);
        if(n==m.node&&ready&&!have)button(c,"learn","Изучить",x+w-114,261,105,24,mx,my,a.points(v.step)>0,false,()->action("skill",n,0));
    }
    private boolean known(Net.View v,int i){
        return switch(m.book){case 0->v.archive.contains(i);case 1->v.discovered.contains(i);case 2->v.profile.artifacts.contains(i);case 3->v.profile.phenomena.contains(i);case 5->v.profile.expeditionRelics.contains(i);default->v.profile.tech.contains(i)||v.step>=(i+1)*5;};
    }
    private void archive(DrawContext c,Net.View v,int mx,int my){
        int x=L+10,w=CW-20;var a=v.profile;
        String[] tabs={"Записи","Места","Реликвии","Явления","Техника","Артефакты"};
        int size=new int[]{50,Campaign.SITE.length,20,15,10,dev.chunkprogression.Relics.COLLECTION_NAMES.length}[m.book];
        m.page=Math.max(0,Math.min(size-1,m.page));
        int found=switch(m.book){case 0->v.archive.size();case 1->v.discovered.size();case 2->a.artifacts.size();case 3->a.phenomena.size();case 5->a.expeditionRelics.size();default->a.tech.size();};
        if(m.reading&&m.book==0&&known(v,m.page)){
            heading(c,"Запись №"+(m.page+1),Campaign.CHAPTER[m.page/5]);
            button(c,"backArchive","К архиву",x+w-91,T+4,91,21,mx,my,true,false,()->m.reading=false);
            card(c,x,53,w,241,ACCENT);
            c.drawItem(ProgressionClient.stack("chunkprogression:file_"+m.page),x+12,67);
            text(c,"Личный архив",x+37,71,GOLD,w-52);
            paragraph(c,Campaign.NOTES[m.page],x+12,96,w-24,TEXT);
            return;
        }
        heading(c,"Архив",tabs[m.book]+"    ·    "+found+" / "+size);
        int tw=w/6;
        for(int i=0;i<6;i++){int j=i,xx=x+i*tw;
            centered(c,tabs[i],xx+tw/2,55,m.book==i?TEXT:MUTED,tw-2);
            if(m.book==i)c.fill(xx+3,67,xx+tw-3,69,ACCENT);
            hits.add(new Hit("book"+i,xx,49,tw,21,()->{m.book=j;m.page=0;m.reading=false;}));
        }
        int columns=(size+4)/5,spacing=w/columns,rad=columns==10?7:9;
        int root=x+w/2;
        link(c,root,79,root,87,ACCENT);disc(c,root,78,4,ACCENT);
        link(c,x+spacing/2,87,x+spacing/2+(columns-1)*spacing,87,0xff6d6287);
        for(int i=0;i<size;i++){
            int nx=x+spacing/2+(i/5)*spacing,ny=101+(i%5)*24;
            link(c,nx,ny-(i%5==0?14:24),nx,ny,known(v,i)?ACCENT:0xff464159);
        }
        for(int i=0;i<size;i++){
            int n=i,nx=x+spacing/2+(i/5)*spacing,ny=101+(i%5)*24;
            String icon=switch(m.book){case 0->"chunkprogression:file_"+i;case 1->Campaign.siteIcon(i);case 2->"chunkprogression:artifact_"+i;case 3->"chunkprogression:dose_"+i;case 5->"chunkprogression:expedition_relic_"+i;default->"chunkprogression:device_"+i;};
            node(c,"entry"+i,nx,ny,rad,i==m.page,known(v,i),m.book==4&&a.tech.contains(i)?GREEN:ACCENT,icon,mx,my,()->m.page=n);
        }
        int n=m.page;card(c,x,216,w,83,known(v,n)?ACCENT:LOCKED);
        text(c,tabs[m.book]+" · "+(n+1)+(m.book==0?"   /   "+Campaign.CHAPTER[n/5]:""),x+9,224,GOLD,w-18);
        String detail=!known(v,n)?(m.book==4?"Завершите главу "+(n+1):"Запись ещё не открыта"):switch(m.book){
            case 0->Campaign.NOTES[n];
            case 1->Campaign.SITE[n]+" · исследовано группой";
            case 2->ProgressionClient.itemName("chunkprogression:artifact_"+n)+" · "+dev.chunkprogression.Relics.describe(15+n);
            case 3->Campaign.ANOM[n]+" · явление зарегистрировано";
            case 5->dev.chunkprogression.Relics.COLLECTION_NAMES[n]+" · "+dev.chunkprogression.Relics.COLLECTION_EFFECTS[n]+" (пока в инвентаре)";
            default->ProgressionClient.itemName("chunkprogression:device_"+n)+" · "+dev.chunkprogression.Relics.describe(35+n);
        };
        if(m.book==0&&known(v,n)){
            var lines=textRenderer.wrapLines(Text.literal(detail),w-18);
            for(int i=0;i<Math.min(2,lines.size());i++)c.drawTextWithShadow(textRenderer,lines.get(i),x+9,239+i*13,TEXT);
            button(c,"readNote","Читать запись",x+w-111,270,102,22,mx,my,true,false,()->m.reading=true);
        }else paragraph(c,detail,x+9,239,w-18,TEXT);
        if(m.book==5)text(c,"Эксклюзивные тайники · "+a.restored+" комплексов восстановлено",x+9,282,MUTED,w-18);
        if(m.book==1&&v.expedition!=null&&known(v,n)&&Campaign.SITE[n].equals(v.expedition.name())){
            var expedition=v.expedition;
            text(c,expedition.anomaly()+" · "+(expedition.secret()?"Тайник открыт":"Тайник скрыт"),x+9,259,GOLD,w-18);
            text(c,expedition.restored()?"Восстановлено":"Внести: "+expedition.repairs(),x+9,272,MUTED,w-18);
        }
        if(m.book==4&&known(v,n)){
            boolean learned=a.tech.contains(n);
            button(c,"tech",learned?"Собрать за 4 железных слитка":"Изучить за 1 осколок контура",x+9,270,w-18,22,mx,my,true,false,()->action(learned?"assemble":"research",n,0));
        }else if(m.book>0&&m.book<4&&!(m.book==1&&v.expedition!=null&&Campaign.SITE[n].equals(v.expedition.name())))text(c,new String[]{"","За 20 сюжетных мест · 5 жетонов","За комплект · 5 жетонов и 1000 монет","За комплект · 3 жетона и 500 монет"}[m.book],x+9,282,MUTED,w-22);
    }
}
