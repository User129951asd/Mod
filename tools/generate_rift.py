from PIL import Image,ImageDraw,ImageEnhance
import os,random,math,json,zipfile,io,colorsys
out=zipfile.ZipFile('rift-resources.zip','w',8)
A='assets/chunkprogression/'
D='data/chunkprogression/'
def put(k,obj):
 if isinstance(obj,Image.Image):
  b=io.BytesIO();obj.save(b,format='PNG',optimize=True);obj=b.getvalue()
 elif not isinstance(obj,bytes):obj=json.dumps(obj,ensure_ascii=False,separators=(',',':')).encode()
 out.writestr(k,obj)
def id(k):return 'chunkprogression:'+k
def item(k):return {'item':k if ':' in k else id(k)}
def craft(k,src,n=1):
 put(D+'recipe/'+k+'.json',dict(type='minecraft:crafting_shapeless',ingredients=[item(x) for x in src],result={'id':id(k),'count':n}))
def rgb(h,l=.8,s=.56):return tuple(int(v*255) for v in colorsys.hsv_to_rgb(h%1,s,l))
names=['Осколок контура|Мглистая пыль|Лунная медь|Сжатая пустота|Зеркальная соль|Лёд памяти|Лента сигнала|Живая руда|Пепельное стекло|Сплав Веры|Ткань эфира|Тёмная нить|Катушка эха|Ячейка архива|Нулевой кристалл','Песочные часы|Костяной бур|Перо ветра|Глаз тьмы|Медальон глубин|Сердце леса|Печать стража|Огненная роза|Кулак титана|Облачный шёлк|Золотая кровь|Светоч охоты|Плавник бездны|Кость судьбы|Плащ без лица|Второй пульс|Рог изобилия|Ключ зимы|Клетка ветра|Жемчуг течений','Детектор сигналов|Ускоритель бура|Пружинный модуль|Очки наблюдателя|Водолазный модуль|Регенератор|Генератор щита|Термоконтур|Усилитель силы|Ключ разлома','Спринт|Шахтёр|Прыжок|Кошачий глаз|Кислород|Восстановление|Барьер|Термозащита|Ярость|Пушинка|Броня|Метка|Течение|Шанс|Тень','Кирка наблюдателя|Топор наблюдателя|Лопата наблюдателя|Мотыга наблюдателя|Клинок наблюдателя|Кирка разлома|Топор разлома|Лопата разлома|Мотыга разлома|Клинок разлома','Матовое стекловолокно|Синий сплав|Графитовая плита|Звёздный купол|Оникс|Сердцевина разлома|Пыльная обшивка|Медная сетка|Лунный кирпич|Кожух реактора|Лампа архива|Кабельный канал|Грань кристалла|Изолятор|Маячная плита|Отражатель|Керамика капсулы|Тёмная решётка|Панель ядра|Плита сектора|Светящаяся линза|Панель связи|Сланцевый блок|Плитка шлюза|Панель памяти|Световая дорожка|Базальтовая решётка|Герметичная панель|Эхо-плита|Камень горизонта']
ru={}; en={}
for g,kind in enumerate(['material','artifact','device','dose','tool','panel','file']):
 for i in range([15,20,10,15,10,30,50][g]):
  k=kind+'_'+str(i);block=g==5;typ='block' if block else 'item';key=typ+'.chunkprogression.'+k
  ru[key]=('Запись №'+str(i+1)) if g==6 else ('Сыворотка: ' if g==3 else '')+names[g].split('|')[i]
  en[key]=ru[key]
  if g==6 and i:put(A+'models/item/'+k+'.json',{'parent':id('item/file_0')});continue
  im=Image.new('RGBA',(16,16));d=ImageDraw.Draw(im)
  h=(.72+i*.097+g*.037)%1;dark=(23,19,43);mid=rgb(h,.65);light=rgb(h,1,.35);white=(244,244,255)
  if g==0:
   d.polygon([(2,11),(4+i%4,4),(11,1),(14,4),(12,11),(6,15)],dark);d.polygon([(3,11),(6,5),(11,2),(13,4),(10,11),(6,13)],mid);d.polygon([(3,11),(6,5),(11,2),(8,8)],light);d.line((5,8,8,5),white)
  if g==1:
   d.regular_polygon((8,8,7),3+i%6,i*15,fill=dark,outline=light);d.ellipse((4,4,11,11),mid,light);d.line((7,5,7,10),white);d.line((5,7,10,7),white);d.point((i%6+5,12),light)
  if g==2:
   d.rectangle((3,4,12,14),dark,mid);d.rectangle((5,6,10,10),mid,light);d.line((11,4,11,1),light);d.line((5,12,6+i%5,12),white);d.point((6,7),white)
  if g==3:
   d.ellipse((3,5,12,14),dark,light);d.rectangle((6,2,9,6),dark,light);d.rectangle((6,1,9,2),'#ab7354');d.ellipse((5,8,10,12),mid);d.line((5,8,6,7),white)
  if g==4:
   d.line((2,14,12,4),dark,3);d.line((2,14,12,4),'#cc9463')
   shape=[[(5,1),(11,2),(14,5),(15,10),(11,6)],[(7,2),(11,1),(15,5),(13,9),(7,5)],[(8,4),(12,1),(15,3),(11,8)],[(6,2),(12,2),(14,5),(11,5)],[(4,10),(12,1),(15,1),(14,4),(6,12)]][i%5]
   d.polygon(shape,mid,light)
   if i%5==4:d.line((3,8,8,13),light,2)
  if g==5:
   rng=random.Random(i)
   for y in range(16):
    for x in range(16):d.point((x,y),rgb(h,.23+rng.random()*.09,.29))
   d.rectangle((0,0,15,15),outline=dark);d.line((1,14,1,1,14,1),rgb(h,.47,.28))
   if i%3==0:d.rectangle((4,4,11,11),outline=mid)
   if i%3==1:d.line((1,6,14,6,14,9,1,9),mid)
   if i%3==2:d.polygon([(8,2),(13,8),(8,13),(2,8)],outline=mid)
   for x in (2,13):
    for y in (2,13):d.point((x,y),mid)
   if i%5==0:d.rectangle((6,6,9,9),white,light)
  if g==6:
   d.rectangle((3,1,12,14),'#dbd1b4',dark);d.rectangle((5,3,10,4),mid)
   for y in (6,8,10):d.line((5,y,10,y),dark)
   d.rectangle((9,10,13,13),'#862d45')
  put(A+'textures/'+typ+'/'+k+'.png',im)
  if block:
   put(A+'blockstates/'+k+'.json',{'variants':{'':{'model':id('block/'+k)}}})
   put(A+'models/block/'+k+'.json',{'parent':'minecraft:block/cube_all','textures':{'all':id('block/'+k)}})
   put(A+'models/item/'+k+'.json',{'parent':id('block/'+k)})
   put(D+'loot_table/blocks/'+k+'.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':id(k)}]}]})
   craft(k,['material_'+str(i%15),'minecraft:stone' if i<15 else 'minecraft:deepslate'],4)
  else:put(A+'models/item/'+k+'.json',{'parent':'minecraft:item/'+('handheld' if g==4 else 'generated'),'textures':{'layer0':id('item/'+k)}})
  if g==3:craft(k,['material_'+str(i),'minecraft:glass_bottle','minecraft:sugar'])
  if g==4:craft(k,['material_'+str(i+2),'minecraft:'+('diamond_' if i<5 else 'netherite_')+['pickaxe','axe','shovel','hoe','sword'][i%5]])
  if g==0 and 0<i<14:craft(k,['material_0','minecraft:'+['coal','copper_ingot','iron_ingot','redstone','sand','ice','paper','raw_iron','glass','gold_ingot','white_wool','string','quartz','book'][i]])
craft('material_0',['minecraft:amethyst_shard','minecraft:redstone'],2)
for lang,m in [('ru_ru',ru),('en_us',en)]:
 m.update(json.load(open('src/main/resources/'+A+'lang/'+lang+'.json')))
 put(A+'lang/'+lang+'.json',m)
put(D+'dimension/echo.json',{'type':'minecraft:overworld','generator':{'type':'minecraft:noise','settings':'minecraft:overworld','biome_source':{'type':'minecraft:multi_noise','biomes':[{'biome':b,'parameters':dict(temperature=t,humidity=0,continentalness=0,erosion=0,weirdness=0,depth=0,offset=0)} for b,t in [('minecraft:dark_forest',-.65),('chunkprogression:ashen_vale',0),('minecraft:dripstone_caves',.55)]]}}})
put(D+'worldgen/biome/ashen_vale.json',dict(has_precipitation=False,temperature=.5,downfall=0,effects=dict(sky_color=3219772,fog_color=6630560,water_color=4594609,water_fog_color=2233135,grass_color=8157366,foliage_color=11296976,particle={'probability':.012,'options':{'type':'minecraft:white_ash'}}),spawners={},spawn_costs={},carvers={},features=[[],[],[],[],[],[],['minecraft:ore_coal_upper','minecraft:ore_iron_middle','minecraft:ore_diamond'],[],[],['minecraft:patch_grass_plain'],[]]))
for k in ['veil','static']:
 put(A+'sounds/'+k+'.ogg',open('tools/'+k+'.ogg','rb').read())
put(A+'sounds.json',{k:{'sounds':[id(k)]} for k in ['veil','static']})
out.close()
