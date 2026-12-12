"""Hand-authored Landlord pixel art and models. Run with Python 3 + Pillow to refresh resources."""
from pathlib import Path
from PIL import Image, ImageDraw
import json, math, random

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'src/main/resources'
ASSETS = OUT / 'assets/landlord'
DATA = OUT / 'data/landlord'
T = ASSETS / 'textures'
for folder in ['gui', 'block', 'item']:
    (T/folder).mkdir(parents=True, exist_ok=True)
rng = random.Random(1877)

def save(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, ensure_ascii=False, indent=2)+'\n',encoding='utf-8')

def ink(value):
    if isinstance(value, str):
        return tuple(bytes.fromhex(value.lstrip('#'))) + (255,)
    return value

def blend(c1, c2, t):
    return tuple(round(a+(b-a)*max(0,min(1,t))) for a,b in zip(ink(c1),ink(c2)))

def rect(d,x0,y0,x1,y1,c):
    d.rectangle((x0,y0,x1,y1),ink(c))

def line(d,points,c,w=1):
    d.line(points, ink(c), width=w)

def poly(d,points,c):
    d.polygon(points,ink(c))

def dot(d,x,y,c):
    d.point((x,y),ink(c))

def box(d,x0,y0,x1,y1,colors):
    edge,light,main,shadow=colors
    rect(d,x0,y0,x1,y1,edge)
    rect(d,x0+1,y0+1,x1-1,y1-1,main)
    line(d,[(x0+1,y1-1),(x0+1,y0+1),(x1-1,y0+1)],light)
    line(d,[(x0+2,y1-1),(x1-1,y1-1),(x1-1,y0+2)],shadow)

wood=['291c22','ca8750','8e5136','5b322c']
brass=['493128','ffe490','d89648','995432']
jade=['102933','96ecbc','36a795','236265']
iron=['1e2635','d6dcca','81979c','415565']
red=['3e1d2f','ffb052','e06337','952d27']
stone=['232137','e3c9a0','af8f71','665066']
inkblue='0e222b'

def sprite(w=16,h=16):
    im=Image.new('RGBA',(w,h))
    return im,ImageDraw.Draw(im)

def valley():
    # A 544-pixel tapestry. The river is deliberately offset to the right of the titles.
    W,H=544,60
    im,d=sprite(W,H)
    for y in range(H):
        c=blend('274661','eb9667',min(1,y/32))
        line(d,[(0,y),(W,y)],c)
    for i in range(104):
        x=rng.randrange(0,W); y=rng.randrange(1,28)
        line(d,[(x,y),(x+rng.randrange(1,19),y)],blend(im.getpixel((x,y)),'ffda98',0.15))
    for x,y,width in [(191,16,57),(274,9,50),(477,17,45),(400,7,42),(178,23,28),(360,14,49)]:
        for j in range(16):
            xx=x+rng.randrange(width); yy=y+rng.randrange(4)
            line(d,[(xx,yy),(xx+rng.randrange(3,16),yy)],blend('ffdf9c','d7816d',min(1,(y+4-yy)/4)))
    d.ellipse((368,7,393,32),ink('f5ba71'))
    d.ellipse((371,10,390,29),ink('fff19e'))
    for x,y,a in [(358,18,18),(387,23,14),(350,25,43)]:
        line(d,[(x,y),(x+a,y)],'ffd38a')
    def ridge(pts,c,shade,cap):
        poly(d,pts+[(W,60),(0,60)],c)
        for i in range(1,len(pts)-1):
            x,y=pts[i]; l,ly=pts[i-1]; rr,ry=pts[i+1]
            if y>min(ly,ry)-3: continue
            poly(d,[(x,y),(rr,ry),(x+6,ry+6),(x+1,y+5),(x-2,y+4)],shade)
            if cap and y<22:
                poly(d,[(x,y),(x+7,y+5),(x+2,y+4),(x+1,y+6),(x-2,y+3),(x-8,y+6)],'eab598')
                line(d,[(x,y),(x-3,y+3),(x-1,y+2),(x-6,y+5)],'ffe5b2')
    ridge([(0,16),(118,8),(197,27),(220,16),(239,28),(257,14),(274,24),(302,5),(320,18),(328,14),
           (354,28),(366,24),(375,29),(396,22),(414,26),(447,6),(469,18),(481,10),(518,30),(544,15)],'997082','725e78',True)
    ridge([(0,10),(154,24),(188,14),(226,35),(259,21),(297,34),(318,18),(341,33),(355,29),(375,35),
           (402,32),(416,25),(439,32),(480,14),(513,28),(544,18)],'55536b','434760',False)
    for x in range(0,W):
        y=round(32+4*math.sin(x/17)+4*math.sin(x/43))
        if 352<x<430: y=round(35+2*math.sin(x/8))
        line(d,[(x,y-rng.randrange(2)),(x,H)],'2f4453')
    # Horizon, silver bend, fields.
    poly(d,[(370,36),(396,36),(375,40),(389,43),(419,46),(360,51),(345,59),(289,59),(336,51),
            (395,46),(366,43),(364,40)],'63949a')
    for y,x,n in [(36,375,20),(37,377,9),(39,373,6),(40,367,7),(42,370,11),(44,385,9),(45,395,8),
                  (47,386,13),(48,375,10),(49,363,12),(52,338,14),(54,330,13),(55,317,12),(57,310,15)]:
        line(d,[(x,y),(x+n,y)],'efb579' if y<50 else '8cc3bc')
    for points,c in [([(200,51),(300,34),(363,40),(327,47),(306,59),(190,59)],'b98a49'),
                     ([(398,48),(452,35),(543,39),(543,59),(355,59)],'a6774a'),
                     ([(392,50),(492,38),(542,47),(542,59),(434,59)],'536747')]:
        poly(d,points,c)
    for i in range(82):
        x=rng.randrange(213,353); y=rng.randrange(39,59)
        if im.getpixel((x,y))==ink('b98a49'):
            line(d,[(x,y),(x+3,y-1)],rng.choice(['e2b15e','69483e','86553b']))
    def pine(x,y,h,c,dark):
        rect(d,x-1,y-h,x,y,dark)
        for frac,size in [(0,0.55),(0.22,0.68),(0.41,0.85)]:
            top=y-h+int(h*frac); w=int(h*0.32*size)
            poly(d,[(x,top),(x-w,top+h//2),(x,top+h//2-1),(x+w,top+h//2)],c)
            poly(d,[(x,top+1),(x,top+h//2),(x+w,top+h//2)],dark)
    for x in range(180,545,4):
        if 349<x<442:continue
        pine(x,41+rng.randrange(5),rng.randrange(4,13),'2a4c4b','203746')
    def house(x,y,w,h,roof):
        rect(d,x,y-h,x+w,y,'2b2a3c')
        rect(d,x+1,y-h,x+w-2,y-1,'c98f5f')
        rect(d,x+w-3,y-h,x+w-1,y,'71443e')
        poly(d,[(x-2,y-h),(x+2,y-h-4),(x+w-2,y-h-4),(x+w+2,y-h)],'36293c')
        line(d,[(x,y-h-1),(x+2,y-h-4),(x+w-2,y-h-4)],roof)
        for j in range(2,w-2,4):
            rect(d,x+j,y-h+1,x+j+1,y-h+3,'553444')
            dot(d,x+j,y-h+1,'ffde81')
    for x,y in [(321,42),(342,39),(348,43),(292,42),(444,39),(453,40),(433,42)]:
        house(x,y,9,6,'ed9455')
    # The keep, copper roofs, lit windows and river pennants.
    for x,y,w,h in [(461,39,26,13),(480,37,12,18),(464,34,10,21),(452,39,9,14),(472,40,10,12)]:
        rect(d,x,y-h,x+w,y,'242937')
        rect(d,x+1,y-h,x+w-3,y-1,'b28461')
        rect(d,x+1,y-h,x+3,y-2,'e6ad6c')
        rect(d,x+w-3,y-h,x+w-1,y-1,'625065')
        for j in range(y-h+2,y,6):
            rect(d,x+3,j,x+4,j+2,'462d40');dot(d,x+3,j+1,'ffe898')
        line(d,[(x,y-h+1),(x+w,y-h+1)],'583746')
        if w<20:
            poly(d,[(x-2,y-h),(x+w//2,y-h-8),(x+w+2,y-h)],'252b3d')
            poly(d,[(x,y-h-1),(x+w//2,y-h-8),(x+w//2,y-h-2)],'3a7773')
            line(d,[(x-2,y-h),(x+w//2,y-h-8)],'df9255')
            xx=x+w//2; yy=y-h-8
            line(d,[(xx,yy),(xx,yy-5)],'e8a854')
            poly(d,[(xx+1,yy-4),(xx+8,yy-3),(xx+1,yy-1)],'ce4730')
    # Windmill and timber bridge.
    rect(d,308,26,314,39,'eac177');rect(d,312,26,314,39,'ae673d')
    poly(d,[(306,27),(311,20),(316,27)],'73373a')
    for i in range(4):
        a=0.42+i*math.pi/2
        vec=lambda l,w:(round(311+math.cos(a)*l-math.sin(a)*w),round(26+math.sin(a)*l+math.cos(a)*w))
        poly(d,[vec(4,0),vec(13,0),vec(13,3),vec(5,2)],'ead3a0')
        line(d,[vec(0,0),vec(14,0)],'41303a')
    rect(d,310,25,312,27,'8c4433')
    for x in range(347,402,7):
        y=46+abs(372-x)//8
        rect(d,x,y,x+2,y+5,'392835')
    line(d,[(345,48),(365,44),(382,44),(403,48)],'372b35',3)
    line(d,[(345,46),(365,42),(382,42),(403,46)],'e19c57')
    for x in [*range(0,300,6),*range(471,550,7)]:
        pine(x,60+rng.randrange(4),rng.randrange(12,31),'173739','142633')
    for x in [260,280,498,512,540]:
        pine(x,61, rng.randrange(30,53),'112d32','0c2029')
    for x,y in [(336,10),(344,6),(355,12),(403,14),(412,12)]:
        line(d,[(x-2,y-1),(x,y),(x+2,y-1)],'343348')
    for y in range(H):
        for x in range(W):
            tint=0.08+0.88*max(0,min(1,(285-x)/160))
            if y>=54: tint=max(tint,(y-53)/8)
            im.putpixel((x,y),blend(im.getpixel((x,y)),'10272c',tint))
    im.save(T/'gui/valley.png')

def crest():
    im,d=sprite(32,32)
    for gap,color in [(0,'0a1825'),(1,'ffda78'),(2,'995835'),(3,'223a45'),(4,'23756b')]:
        poly(d,[(3+gap,3+gap),(14,2+gap),(16,1+gap),(18,2+gap),(28-gap,3+gap),
                (28-gap,17),(25-gap,24-gap),(16,30-gap),(7+gap,24-gap),(3+gap,17)],color)
    poly(d,[(16,5),(24,7),(24,18),(22,21),(16,26)],'195152')
    rect(d,10,12,21,20,'572f29')
    rect(d,11,12,20,19,'ffcd69')
    rect(d,12,12,19,19,'d68140')
    for x,h in [(9,7),(14,10),(19,7)]:
        rect(d,x,18-h,x+3,18,'ffe39a');rect(d,x+2,18-h,x+3,18,'cc7a3b')
        rect(d,x-1,17-h,x+4,18-h,'ebac54')
        for j in [0,2,4]:dot(d,x-1+j,16-h,'ffde80')
        line(d,[(x+1,20-h),(x+1,21-h)],'5b3c33')
    rect(d,14,16,17,20,'7b412f');rect(d,15,17,16,20,'282935')
    for y in [21,24]:line(d,[(10+(y-21),y),(14,y-1),(18,y),(22-(y-21),y-1)],'aff0c9')
    for x in [3,28]:rect(d,x-1,7,x+1,9,'c68346');dot(d,x,7,'ffeb97')
    im.save(T/'gui/crest.png')
    im.resize((128,128),Image.Resampling.NEAREST).save(ASSETS/'icon.png')

def compass():
    im,d=sprite(40,40)
    for r,c in [(16,'152932'),(15,'dfb570'),(14,'6e553a'),(13,'23363b')]:
        d.ellipse((20-r,20-r,20+r,20+r),ink(c))
    for i in range(32):
        a=i*math.pi/16
        xy=lambda l:(round(20+math.cos(a)*l),round(20+math.sin(a)*l))
        line(d,[xy(11 if i%4==0 else 12),xy(13)],'dfb570')
    for n in [1,3,5,7,0,2,4,6]:
        a=math.pi*n/4
        pt=lambda r,k:(round(20+r*math.sin(a)+k*math.cos(a)),round(20-r*math.cos(a)+k*math.sin(a)))
        h=10 if n%2 else 18
        poly(d,[pt(0,0),pt(3,-3),pt(h,0)],'ff8954' if not n else 'e9cd88')
        poly(d,[pt(0,0),pt(3,3),pt(h,0)],'d25132' if not n else 'a17f54')
    d.ellipse((17,17,23,23),ink('683d2a'));d.ellipse((18,18,22,22),ink('ffde82'))
    im.save(T/'gui/compass.png')

valley()
crest()
compass()

def rivet(d,x,y):
    dot(d,x+1,y+1,'241f25');dot(d,x,y,'e3bf74')

def tile(name,base,style):
    im,d=sprite()
    for y in range(16):
        for x in range(16):
            main=base[2]
            shift=rng.choice([-2,-1,-1,0,0,0,1,1,2])
            c=blend(main,base[3 if shift<0 else 1],0.1*abs(shift))
            if style=='wood':
                if y%4==0:c=base[3]
                if y%4==1:c=blend(c,base[1],0.46)
            elif style=='brick':
                if y%4==0 or (x+y//4*4)%8==0:c=base[3]
                elif y%4==1:c=blend(c,base[1],0.42)
            elif style=='metal':
                if (x+y)%16 in (0,1,4):c=blend(c,base[1],0.28)
            dot(d,x,y,c)
    if style=='wood':
        for i in range(11):
            x=rng.randrange(15);y=rng.randrange(4)*4+rng.choice([2,3])
            line(d,[(x,y),(x+2,y)],rng.choice([base[3],base[2]]))
    im.save(T/f'block/{name}.png')
    return im

mats={
    'wood':tile('wood',wood,'wood'), 'bronze':tile('bronze',brass,'metal'),
    'stone':tile('stone',stone,'brick'), 'iron':tile('iron',iron,'metal'),
    'jade':tile('jade',jade,'metal'),'cloth':tile('cloth',red,'plain'),
    'ebony':tile('ebony',['151923','384958','273343','19212d'],'wood'),
    'cream':tile('cream',['4a382a','fffad0','f4da9e','d5ad71'],'plain'),
    'tile':tile('tile',['181923','627185','40495a','252c3e'],'brick'),
    'walnut':tile('walnut',['180f19','975039','61312b','371f25'],'wood'),
}
def wheel(d,x,y,r):
    d.ellipse((x-r,y-r,x+r,y+r),ink(wood[0]))
    d.ellipse((x-r+1,y-r+1,x+r-1,y+r-1),ink(wood[1]))
    d.ellipse((x-r+2,y-r+2,x+r-2,y+r-2),ink('2c3039'))
    for i in range(8):
        a=i*math.pi/4
        pt=lambda v:(round(x+v*math.cos(a)),round(y+v*math.sin(a)))
        line(d,[pt(1),pt(r-1)],'df8d43')
        dot(d,*pt(r-1),'ffd885')
    rect(d,x-1,y-1,x+1,y+1,brass[0]);dot(d,x,y,'fff0a2')

def cog(d,x,y,c):
    for i in range(8):
        a=i*math.pi/4
        xx=x+round(4*math.cos(a));yy=y+round(4*math.sin(a))
        rect(d,xx-1,yy-1,xx,yy,c[2])
    d.ellipse((x-4,y-4,x+3,y+3),ink(c[2]))
    d.arc((x-4,y-4,x+3,y+3),165,305,ink(c[1]))
    rect(d,x-2,y-2,x+1,y+1,c[0])
    rect(d,x-1,y-1,x,y,c[1])

def wheat(d,x,y):
    line(d,[(x,y+4),(x,y-3)],'ce7b36')
    for dy in [-3,-1,1]:
        for k in [-1,1]:
            dot(d,x+k,dy+y,'f39d3d')
            dot(d,x+2*k,dy+y-1,'ffdf70')
    dot(d,x,y-5,'fff19a');dot(d,x,y-4,'ffda54')

def panel(d,c):
    box(d,0,0,15,15,c)
    rect(d,2,2,13,13,'28202c')
    for x in [1,14]:
        for y in [1,14]:rivet(d,x,y)

def block_art(name):
    im=mats['wood'].copy();d=ImageDraw.Draw(im)
    if name=='monument':
        panel(d,stone)
        rect(d,3,2,12,13,'164047')
        poly(d,[(8,2),(12,7),(8,13),(3,8)],'c88d44')
        poly(d,[(8,3),(11,7),(8,12),(4,8)],'58bbac')
        poly(d,[(8,3),(11,7),(8,7),(4,8)],'93f0c8')
        rect(d,7,6,8,9,'fbe575')
    elif name=='waterwheel':
        im,d=sprite()
        wheel(d,7,7,7)
    elif name=='windmill':
        panel(d,wood)
        rect(d,4,4,11,11,'3b7772');rect(d,5,5,10,10,'f0ca78')
        rect(d,6,6,9,9,wood[0]);dot(d,7,7,brass[1])
    elif name=='farm':
        panel(d,wood)
        rect(d,3,3,12,12,'365048')
        for x in (4,11):wheat(d,x,8)
        wheat(d,8,7)
    elif name=='harvester':
        panel(d,iron);rect(d,2,2,13,5,wood[2])
        for x in range(2,15,3):
            rect(d,x,6,x+1,11,iron[2]);line(d,[(x,7),(x,13)],iron[1])
    elif name=='seeder':
        panel(d,jade)
        for x,y in [(5,4),(8,9),(11,6),(5,10),(7,6)]:
            rect(d,x-1,y,x,y+1,'739846');dot(d,x-1,y,'dfee77')
    elif name=='oven':
        im=mats['tile'].copy();d=ImageDraw.Draw(im)
        rect(d,2,6,13,13,brass[0]);rect(d,4,4,11,6,brass[2])
        rect(d,3,7,12,12,'331721');rect(d,5,5,10,7,'3b2021')
        for x in range(4,12):
            h=rng.randrange(1,6)
            line(d,[(x,12),(x,12-h)],'dd4725')
            line(d,[(x,12),(x,13-h)],'ff9c34')
            if h>2:dot(d,x,11,'fff094')
        rect(d,1,13,14,14,'725545')
        line(d,[(2,13),(13,13)],'eab95e')
    elif name=='packer':
        panel(d,wood);rect(d,3,3,12,12,'794932')
        line(d,[(3,3),(11,11)],wood[1],2)
        line(d,[(3,11),(11,3)],wood[1],2)
        rect(d,6,2,9,13,iron[3]);rect(d,7,2,8,13,iron[2])
        box(d,5,6,10,10,brass)
    elif name=='lab':
        panel(d,wood)
        for x,c,h in [(2,red,5),(4,brass,4),(6,jade,3),(8,red,6),(11,iron,4)]:
            rect(d,x,h,x+1,12,c[2]);rect(d,x,10,x+1,10,c[1]);dot(d,x,h,c[1])
    elif name=='marker':
        im=mats['cloth'].copy(); d=ImageDraw.Draw(im)
        for x in [2,13]:line(d,[(x,0),(x,15)],'faba55')
        poly(d,[(7,3),(12,8),(7,13),(3,8)],'ffd975')
        poly(d,[(7,5),(10,8),(7,11),(5,8)],'a73929')
    elif name=='camp':
        panel(d,wood)
        poly(d,[(2,2),(13,2),(13,9),(8,14),(2,9)],'c8422d')
        poly(d,[(4,5),(6,7),(8,4),(10,7),(11,5),(11,10),(4,10)],'ffd56c')
    elif name=='market':
        panel(d,jade)
        for i in range(4):
            rect(d,3+i,11-i*2,10+i,12-i*2,'b46931')
            rect(d,3+i,11-i*2,9+i,11-i*2,'ffcc5b')
            dot(d,4+i,11-i*2,'fff5b5')
    elif name=='miner':
        panel(d,iron)
        poly(d,[(7,2),(13,6),(10,11),(6,14),(2,8)],'92513a')
        poly(d,[(7,3),(12,6),(10,10),(6,12),(3,8)],'ca8d62')
        poly(d,[(7,3),(11,6),(8,8),(3,8)],'f1ce98')
        line(d,[(2,13),(13,2)],iron[3])
    elif name=='forester':
        panel(d,wood)
        for r,c in [(5,'65482c'),(4,'e9b76e'),(3,'97603c'),(2,'cf8b55'),(1,'865336')]:
            d.ellipse((7-r,7-r,8+r,8+r),ink(c))
        line(d,[(8,7),(12,4)],'71432e')
    elif name=='steam':
        panel(d,iron)
        d.ellipse((3,2,12,11),ink('d89146'));d.ellipse((4,3,11,10),ink('fce5ac'))
        line(d,[(7,8),(10,5)],red[3],2);dot(d,7,8,'271d2a')
        rect(d,4,12,11,13,'db5d36')
    elif name in ['motor','generator']:
        panel(d,iron if name=='motor' else jade)
        if name=='motor':cog(d,8,8,brass)
        else:
            for x in [3,5,10,12]:rect(d,x,4,x,11,'b76536')
            poly(d,[(8,2),(5,8),(8,8),(6,13),(11,6),(8,6),(10,2)],'ffe77b')
    elif name=='sorter':
        panel(d,jade)
        rect(d,6,3,9,7,'e6b35f')
        for x,dx,c in [(5,-1,'df7643'),(10,1,'6ad9b3')]:
            line(d,[(7,6),(x+dx,10)],c,2)
            rect(d,x-1+dx,10,x+dx,12,c)
    im.save(T/f'block/{name}.png')

def crate(name, parts):
    im,d=sprite()
    box(d,0,2,15,15,wood)
    for y in [5,9,12]:
        line(d,[(1,y),(14,y)],wood[3])
    for x in [1,12]:
        rect(d,x,2,x+2,14,inkblue)
        rect(d,x+1,2,x+1,14,'a0bab6' if parts else 'd1a763')
        for y in [4,12]:dot(d,x+1,y,'fff4a9')
    rect(d,1,1,14,2,'46252a');rect(d,2,1,13,1,'d78e51')
    if parts:
        rect(d,4,4,11,13,'28424a')
        cog(d,8,9,iron)
    else:
        rect(d,4,4,11,13,'2a5447')
        wheat(d,8,9)
    im.save(T/f'item/{name}.png')
    save(ASSETS/f'models/item/{name}.json',{'parent':'minecraft:item/generated','textures':{'layer0':f'landlord:item/{name}'}})
    save(ASSETS/f'items/{name}.json',{'model':{'type':'minecraft:model','model':f'landlord:item/{name}'}})

crate('supply_crate', False)
crate('parts_crate', True)

# Cuboids in sixteenths of a block. The north face is always the output end.
def cube(a,b,mat,front=None,top=None):
    fs={}
    for face in ['north','south','east','west','up','down']:
        tex=front if front and face=='north' else top if top and face=='up' else mat
        fs[face]={'texture':'#'+tex}
        if tex!=mat:fs[face]['uv']=[0,0,16,16]
    return {'from':list(a),'to':list(b),'faces':fs}

def model(name,els):
    uses={f['texture'][1:] for e in els for f in e['faces'].values()}
    tex={t:'landlord:block/'+t for t in sorted(uses)}
    tex['particle']='landlord:block/'+els[0]['faces']['south']['texture'][1:]
    save(ASSETS/f'models/block/{name}.json',{'parent':'minecraft:block/block','textures':tex,'elements':els})

names=['monument','shaft','waterwheel','windmill','farm','harvester','seeder','oven','packer','lab','marker','camp','market',
       'miner','forester','steam','generator','cable','motor','sorter']
cn='国碑 传动轴 水车 风车 耕作台 收割头 播种箱 面包炉 装箱台 研究桌 界桩 集结营 贸易站 采矿机 伐木台 蒸汽机 发电机 电缆 电动机 分拣机'.split()
en=['National Monument','Drive Shaft','Waterwheel','Windmill','Tilling Station','Harvest Head','Seed Box','Bread Oven',
    'Packing Bench','Research Desk','Boundary Post','Muster Camp','Trading Post','Miner','Forestry Station','Steam Engine',
    'Generator','Cable','Motor','Sorter']

def wire(name):
    w=2 if name=='cable' else 3
    shaft='ebony' if name=='cable' else 'wood'
    node='jade' if name=='cable' else 'iron'
    center=[cube((7-w,7-w,7-w),(9+w,9+w,9+w),node)]
    arm=[cube((8-w,8-w,0),(8+w,8+w,8-w),shaft),cube((8-w,8-w,2),(8+w,8+w,3),'bronze')]
    # One solid collar per arm, without coplanar faces.
    arm[0]['to'][2]=2
    arm.append(cube((8-w,8-w,3),(8+w,8+w,8-w),shaft))
    model(name+'_center',center)
    model(name+'_arm',arm)
    # The loose item shows a complete horizontal specimen with two collars.
    display=center.copy()
    a=7-w
    for x1,x2 in [(0,1),(2,a),(16-a,14),(15,16)]:
        display.append(cube((x1,8-w,8-w),(x2,8+w,8+w),shaft))
    for x in (1,14):
        display.append(cube((x,7-w,7-w),(x+1,9+w,9+w),'bronze'))
    model(name,display)
    pieces=[{'apply':{'model':'landlord:block/'+name+'_center'}}]
    for face,rot in [('north',{}),('east',{'y':90}),('south',{'y':180}),('west',{'y':270}),('up',{'x':270}),('down',{'x':90})]:
        pieces.append({'when':{face:'true'},'apply':{'model':'landlord:block/'+name+'_arm',**rot}})
    save(ASSETS/f'blockstates/{name}.json',{'multipart':pieces})

def machine(name):
    el=[]
    def add(a,b,mat,front=None,top=None):el.append(cube(a,b,mat,front,top))
    def band(y,h,size,mat):add((size,y,size),(16-size,y+h,16-size),mat)
    def legs(h,mat='walnut'):
        for x in [1,12]:
            for z in [1,12]:add((x,0,z),(x+3,h,z+3),mat)
    if name=='monument':
        band(0,2,0,'tile'); band(2,1,1,'bronze'); band(3,1,1,'stone')
        add((3,4,4),(13,14,12),'stone',name)
        for x in [2,12]:add((x,4,3),(x+2,14,13),'jade')
        add((1,14,2),(15,15,14),'bronze');add((2,15,3),(14,16,13),'tile')
        add((6,13,1.5),(10,15.75,3),'bronze')
    elif name=='marker':
        band(0,3,3,'tile');band(3,1,4,'bronze')
        add((6,4,6),(10,15,10),'wood')
        add((3,5,4),(13,13,6),'cloth',name)
        add((2,13,4),(14,14,6),'bronze')
        band(14,2,5,'bronze')
    elif name=='waterwheel':
        # Square axle support, timber perimeter with offset paddles.
        add((1,0,9),(15,3,15),'walnut')
        add((6,3,9),(10,13,13),'wood')
        add((6,6,1),(10,10,9),'iron')
        add((6,6,13),(10,10,16),'iron')
        add((2,2,3),(14,14,8),'wood',name)
        for x,z in [(0,5),(13,5),(2,2),(11,2),(2,11),(11,11)]:add((x,z,2),(x+3,z+3,9),'wood')
        for h in [0,13]:add((5,h,2),(11,h+3,9),'wood')
        add((7,7,0),(9,9,1),'bronze')
    elif name=='windmill':
        add((2,0,3.25),(14,2,14),'tile');band(2,12,4,'wood');band(14,2,3,'jade')
        add((5,5,3),(11,11,13),'walnut',name)
        for x,y,xx,yy in [(6,9,9,16),(9,6,16,9),(7,0,10,7),(0,7,7,10)]:
            add((x,y,1),(xx,yy,3),'cream')
        for x,y,xx,yy in [(9,10,10,16),(10,5,16,6),(6,0,7,6),(0,10,6,11)]:
            add((x,y,1),(xx,yy,3),'bronze')
        add((6,6,0),(10,10,2),'bronze',name)
    elif name in ['farm','lab','forester']:
        legs(11)
        add((2,2,2),(14,4,14),'wood')
        add((4,4,2),(12,11,12),'walnut',name)
        band(11,2,0,'wood');band(13,1,0,'bronze' if name=='farm' else 'walnut')
        if name=='lab':
            add((2,14,3),(8,15,11),'cream');add((8,14,3),(14,15,11),'cream')
            add((7.5,14,2.875),(8.5,15.4,11.125),'bronze');add((12,14,12),(15,16,15),'jade')
        if name=='forester':
            add((1,14,2),(15,16,14),'wood',None,name)
        if name=='farm':
            add((2,14,2),(14,14.5,14),'jade',None,name)
    elif name=='harvester':
        add((0,2,7),(16,9,15),'wood',name);add((1,9,7),(15,10,15),'bronze')
        for x in range(1,16,3):add((x,1,0),(x+1,4,8),'iron')
    elif name=='oven':
        band(0,2,0,'tile');add((0,2,0),(16,14,16),'tile',name)
        band(14,1,0,'bronze');band(15,1,1,'tile')
    elif name=='steam':
        band(0,2,0,'tile')
        add((2,2,2),(14,14,14),'iron',name)
        for y in [3,11]:band(y,1,1,'bronze')
        band(14,1,2,'iron')
        for x in [3,9]:add((x,15,5),(x+4,16,11),'ebony')
        add((6,3,.75),(10,4,1),'cloth')
    elif name in ['market','camp']:
        band(0,2,0,'walnut');add((1,2,1),(15,9,15),'wood',name)
        for x in (1,13):
            for z in (1,13):add((x,9,z),(x+2,14,z+2),'walnut')
        mat='jade' if name=='market' else 'cloth'
        for x in range(0,16,4):
            add((x,13,0),(x+4,15,16),mat if x%8==0 else 'cream')
            add((x,12,0),(x+4,13,2),mat if x%8==0 else 'cream')
        add((1,15,4),(15,16,12),mat)
    else:
        industrial=name in ['generator','motor','miner','sorter']
        a='tile' if industrial else 'walnut'
        b='iron' if industrial else 'wood'
        trim='jade' if name in ['generator','sorter','seeder'] else 'bronze'
        band(0,2,0,a)
        add((1,2,1),(15,14,15),b,name)
        for x in [0,14]:
            for z in [0,14]:add((x,2,z),(x+2,14,z+2),a)
        band(14,1,0,trim)
        band(15,1,1,a)
        if industrial:
            for z in [4,7,10]:add((4,16,z),(12,16.2,z+1),b)
        if name=='seeder' or name=='packer':add((3,16,3),(13,16.1,13),b,None,name)
    model(name,el)
    save(ASSETS/f'blockstates/{name}.json',{'variants':{
        'facing='+face:{'model':f'landlord:block/{name}',**({'y':i*90} if i else {})}
        for i,face in enumerate(['north','east','south','west'])}})

for name in names:
    if name in ['shaft','cable']:wire(name)
    else:
        block_art(name)
        machine(name)
    save(ASSETS/f'items/{name}.json',{'model':{'type':'minecraft:model','model':f'landlord:block/{name}'}})
    loot=[] if name=='monument' else [{'rolls':1,'entries':[{'type':'minecraft:item','name':f'landlord:{name}'}]}]
    save(DATA/f'loot_table/blocks/{name}.json',{'type':'minecraft:block','pools':loot})

# In 26.3 heightmaps use the motion tags. Thin posts must still count for spawn and surface queries.
tags=OUT/'data/minecraft/tags/block'
save(DATA/'tags/block/facilities.json',{'values':['landlord:'+n for n in names]})
for tag in ['blocks_motion_no_leaves','wither_immune','dragon_immune','features_cannot_replace']:
    save(tags/f'{tag}.json',{'replace':False,'values':['#landlord:facilities']})
metal={'oven','steam','generator','cable','motor','sorter','miner','harvester','marker'}
for tool in ['axe','pickaxe']:
    save(tags/f'mineable/{tool}.json',{'replace':False,'values':[
        'landlord:'+n for n in names if n!='monument' and ((tool=='pickaxe')==(n in metal))]})

subtitles={
    'tap': ('木筹轻扣','Wooden token taps'),
    'leaf': ('翻开簿册','Ledger opens'),
    'atlas': ('展开舆图','Map unfolds'),
    'pin': ('路标落定','Pin clicks'),
    'seal': ('落印确认','Seal stamped'),
    'blocked': ('操作未完成','Action unavailable'),
    'trade': ('商单交割','Goods exchanged'),
    'study': ('研究完成','Research complete'),
    'muster': ('集结鼓响','Muster drums sound'),
    'banner': ('领地鸣钟','Dominion bell rings')
}
for locale,titles in [('zh_cn',cn),('en_us',en)]:
    zh=locale=='zh_cn'
    save(ASSETS/f'lang/{locale}.json',{**{'block.landlord.'+n:v for n,v in zip(names,titles)},
         **{'subtitles.landlord.'+k:v[0 if zh else 1] for k,v in subtitles.items()},
         'item.landlord.supply_crate':'补给箱' if zh else 'Supply Crate',
         'item.landlord.parts_crate':'构件箱' if zh else 'Parts Crate',
         'key.landlord.panel':'国碑管理' if zh else 'Dominion',
         'key.landlord.atlas':'河谷世界地图' if zh else 'Valley Atlas',
         'key.landlord.tactics':'战术轮盘' if zh else 'Tactical orders',
         'key.category.landlord.valley':'河谷争矿' if zh else 'Landlord'})
save(DATA/'recipe/monument.json',{'type':'minecraft:crafting_shaped','pattern':['GDG','ALA','IBI'],
     'key':{k:'minecraft:'+v for k,v in zip('GDALIB',['glass','diamond','gold_ingot','lodestone','iron_block','blaze_powder'])},
     'result':{'id':'landlord:monument'}})


# Sixteen semantic pictograms, also used as cartographic signs.
icons=Image.new('RGBA',(16*16,16))
def stamp(n,fn):
    im,d=sprite();fn(d)
    icons.paste(im,(n*16,0))
def tower(d):
    for x,y in [(2,5),(6,2),(10,5)]:
        rect(d,x,y,x+3,13,'9c5b35')
        rect(d,x,y+2,x+2,12,'efb75a')
        rect(d,x-1,y,x+3,y+1,'ffd983')
        dot(d,x+1,y+3,'613b32')
    rect(d,6,10,8,13,'49322c')
    line(d,[(1,14),(14,14)],'bd7d45')
def folded(d):
    for x,y,col in [(1,3,'f3d68b'),(5,2,'c79458'),(10,3,'ffd982')]:
        poly(d,[(x,y+1),(x+4,y-1),(x+4,y+9),(x,y+11)],col)
    line(d,[(2,11),(5,8),(8,9),(12,4)],'448875',2)
    rect(d,9,4,12,7,'c13e27');dot(d,10,4,'ffcf64')
def face(d):
    rect(d,2,10,13,14,'325f62');rect(d,4,9,11,11,'69b8a1')
    rect(d,4,3,11,9,'ac5b41');rect(d,4,4,10,8,'efb47f')
    for x in [5,9]:line(d,[(x,6),(x,7)],'352332')
    rect(d,4,2,11,4,'d78a44');rect(d,6,1,9,1,'efbb6b');rect(d,2,4,13,4,'ffdf85')
    rect(d,5,3,10,3,'8e4b32')
def hammer(d):
    line(d,[(2,14),(11,5)],'582e2d',4);line(d,[(2,13),(10,5)],'cf793f',2)
    poly(d,[(4,3),(7,1),(14,8),(12,11)],'7896a0')
    line(d,[(4,3),(7,1),(13,7)],'d4e5d5')
    rect(d,7,5,9,7,'e3a546')
def book(d):
    poly(d,[(1,3),(6,3),(8,5),(10,3),(14,3),(14,13),(9,13),(8,14),(7,13),(1,13)],'9f5c3f')
    for x in [2,9]:
        rect(d,x,3,x+4,11,'ead4a0')
        for y in [5,7,9]:line(d,[(x+1,y),(x+3,y)],'b48a61')
    rect(d,10,2,11,7,'c84833')
def shop(d):
    rect(d,2,6,13,13,'784638');rect(d,4,7,11,11,'24373a')
    rect(d,2,11,13,12,'cd8753')
    for x in range(1,14,3):rect(d,x,3,x+2,7,'f6dc99' if x%2 else 'cd5b3b')
    rect(d,2,2,13,2,'d89854');rect(d,6,9,10,10,'72b299')
def tent(d):
    poly(d,[(1,13),(6,4),(10,4),(15,13)],'934432')
    poly(d,[(1,13),(6,4),(11,13)],'e8a552')
    poly(d,[(4,13),(6,8),(8,13)],'49313a')
    rect(d,6,1,6,5,'fdde70');rect(d,7,1,11,2,'e34632')
def flag(d):
    rect(d,3,2,4,13,'995638');rect(d,3,1,3,13,'f7de87')
    poly(d,[(5,2),(10,2),(13,3),(12,6),(13,8),(9,7),(5,7)],'ed6642')
    rect(d,6,3,9,3,'ffba7b');rect(d,1,13,6,14,'a98257')
def cup(d):
    for x in [1,10]:d.ellipse((x,3,x+4,8),None,ink('de8d42'))
    poly(d,[(4,2),(11,2),(11,7),(8,10),(7,10),(4,7)],'dc893a')
    rect(d,4,2,11,3,'ffe997');rect(d,5,4,6,7,'ffc85e')
    rect(d,7,9,8,13,'eab05b');rect(d,4,13,11,14,'f4c465')
def aid(d):
    d.ellipse((1,1,14,14),ink('416e70'),ink('97c4ad'))
    line(d,[(5,6),(5,4),(9,4),(10,5),(10,7),(7,8),(7,9)],'ffdda3',2)
    rect(d,7,11,8,12,'ffdda3')
def mine(d):
    poly(d,[(0,13),(6,3),(8,3),(15,13)],'738592')
    poly(d,[(0,13),(6,3),(7,5),(3,13)],'b3c5ba')
    rect(d,5,8,10,13,'172731');rect(d,4,7,11,8,'e2a24e')
    for x in [4,10]:rect(d,x,8,x+1,13,'bc723f')
    rect(d,7,10,8,11,'ffdb5e')
def target(d):
    d.ellipse((2,1,13,12),ink('eb6644'),ink('652d30'))
    poly(d,[(3,9),(12,9),(8,15)],'e85d3d')
    d.ellipse((5,4,10,9),ink('fff0a1'))
def spawn(d):
    for r,c in [(7,'153537'),(6,'8de6be'),(4,'266d68')]:d.ellipse((8-r,8-r,8+r,8+r),ink(c))
    line(d,[(8,4),(8,12)],'faf4bb');line(d,[(4,8),(12,8)],'faf4bb')
def bag(d):
    box(d,1,3,14,14,wood)
    rect(d,1,7,14,9,'352327')
    rect(d,7,7,9,10,'f7d773')
for i,fn in enumerate([tower,folded,face,hammer,lambda d:cog(d,8,8,brass),book,shop,tent,flag,cup,aid,mine,target,spawn,bag,lambda d:wheel(d,8,8,7)]):
    stamp(i,fn)
icons.save(T/'gui/icons.png')

# Tiny cartographic symbols for the construction handbook. These drawings are deliberately
# flatter than item models, so the shapes still read when a whole field is shown together.
diagrams=Image.new('RGBA',(16*16,16))
def diagram(index,paint):
    cell,brush=sprite()
    paint(brush)
    diagrams.paste(cell,(16*index,0))
def glazing(d):
    box(d,1,1,14,14,['173342','bff4fc','345760','75888f'])
    rect(d,3,3,12,12,'243d43')
    for a,b in [(4,8),(5,10),(9,11)]:
        line(d,[(a,b),(a+2,b-2)],'b5eff2')
    dot(d,12,3,'d8feff')
def jewel(d):
    poly(d,[(1,6),(5,1),(10,1),(14,6),(8,14),(6,14)],'162633')
    poly(d,[(2,6),(5,2),(10,2),(13,6),(8,13),(7,13)],'16a3b4')
    poly(d,[(2,6),(6,2),(9,2),(6,6)],'a3fff4')
    poly(d,[(6,6),(9,2),(11,6),(7,13)],'5ce9e2')
    poly(d,[(11,6),(13,6),(8,12)],'196d9e')
    line(d,[(3,6),(12,6)],'d0f6e5')
def bullion(d):
    poly(d,[(0,9),(4,4),(12,3),(15,8),(13,11),(3,13)],'45232c')
    poly(d,[(1,9),(4,5),(12,4),(14,8),(12,10),(3,12)],'be6d2c')
    poly(d,[(1,9),(5,5),(12,4),(14,8),(4,10)],'f7b93e')
    line(d,[(3,8),(6,6),(11,5)],'fff8b4')
    rect(d,5,9,8,9,'ffe382')
def corestone(d):
    box(d,1,1,14,14,iron)
    box(d,3,3,12,12,['293040','7c7683','4a4254','2b2536'])
    box(d,5,5,10,10,stone)
    rect(d,7,4,8,6,'e55938')
    rect(d,7,9,8,11,'c1e6eb')
def silver(d):
    box(d,1,1,14,14,['213143','ffffe5','adbdc1','798890'])
    line(d,[(3,8),(8,3),(10,3),(3,10)],'d7e3da')
    rect(d,8,12,12,12,'8a989f')
def ember(d):
    poly(d,[(1,12),(5,8),(4,3),(8,6),(11,1),(14,9),(11,14),(5,14)],'a63227')
    poly(d,[(2,12),(6,9),(5,5),(8,8),(11,3),(13,10),(10,13),(6,13)],'f5781f')
    poly(d,[(5,12),(8,10),(10,7),(11,11),(9,13)],'ffdd5d')
    dot(d,3,1,'ffdd5d');dot(d,1,6,'f5781f');dot(d,14,4,'ffed9e')
def wheat(d):
    for x,y in [(4,4),(11,4),(8,1)]:
        line(d,[(x,y),(x,13)],'cc8036',2)
        for j in range(3):
            line(d,[(x-2,y+1+j*2),(x,y+3+j*2),(x+2,y+1+j*2)],'ffc759')
            dot(d,x-2,y+1+j*2,'fff4ad')
        line(d,[(x-3,10),(x,13),(x+3,10)],'7baf4d')
def tree(d):
    rect(d,7,9,9,14,'9b6037')
    for w,y,color in [(6,5,'33816a'),(5,3,'42a667'),(3,1,'85bb63')]:
        poly(d,[(8,y),(8-w,y+6),(8+w,y+6)],color)
        line(d,[(8-w,y+6),(8,y)],'b4d379')
def water(d):
    for i in range(3):
        y=3+4*i
        line(d,[(1,y),(4,y+1),(9,y-1),(14,y)],'468fab',2)
        line(d,[(1,y-1),(4,y),(9,y-2),(14,y-1)],'88e4e1')
def spring(d):
    poly(d,[(8,0),(12,7),(13,10),(11,13),(8,14),(5,13),(3,10),(4,7)],'367dab')
    poly(d,[(8,1),(11,8),(10,11),(7,12),(4,10),(5,7)],'4cb9d6')
    line(d,[(5,9),(7,5)],'d0fff7')
def shaft(d):
    box(d,0,5,15,10,wood)
    for x in (2,10):box(d,x,3,x+3,12,brass)
def cable(d):
    rect(d,0,5,15,10,'0b1d2b')
    rect(d,0,7,15,8,'fcaa57')
    for x in (1,10):box(d,x,4,x+4,11,jade)
def cask(d):
    box(d,2,1,13,14,wood)
    for y in (4,10):rect(d,2,y,13,y+1,'57727a')
    rect(d,5,7,6,8,'48242a')
for i,fn in enumerate([glazing,jewel,bullion,corestone,silver,ember,wheat,tree,water,spring,shaft,cable,bag,cask]):
    diagram(i,fn)
diagrams.save(T/'gui/plans.png')

# A white, stepped four-point light. The frontier particle tints it at full brightness.
(T/'particle').mkdir(parents=True,exist_ok=True)
glint=Image.new('RGBA',(16,16))
for y,row in enumerate(['0000001200000000','0000012210000000','0000013310000000','0000124421000000',
                        '0001234432100000','0112344443211000','1234444444443210','2344444444444321']):
    for x,value in enumerate(row[:8]):
        for u in (x,15-x):
            for v in (y,15-y):
                glint.putpixel((u,v),(255,255,255,[0,32,90,155,255][int(value)]))
glint.save(T/'particle/frontier.png')
