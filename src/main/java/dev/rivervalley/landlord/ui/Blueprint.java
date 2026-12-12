package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.core.Kind;
import java.util.*;
import static dev.rivervalley.landlord.ui.Skin.*;

/** Each symbol is one block. The diagrams are expressed in the same local axes as Machine.local. */
public enum Blueprint {
    MONUMENT("国碑配方",Kind.MONUMENT,List.of("gdg","ala","ifi"),
            "工作台 · 3×3","玻璃　钻石　玻璃","金锭　磁石　金锭","铁块　烈焰粉　铁块"),
    WATER("水车与研究桌",Kind.WATERWHEEL,List.of("o...","~W=L","~...","~..."),
            "沿沟引水","蓝滴是水源","波纹是流水","水车 → 轴 → 桌"),
    FARM("第一块麦田",Kind.FARM,List.of(".www.",".www.",".www.","..H..","==FS.","..c.."),
            "耕作台朝上","前方三排麦田","收割头贴正面","左接传动轴","右接播种箱","后接出料箱"),
    BAKERY("面包与封箱",Kind.OVEN,List.of("..c..","==O..","..b..","..P==","..c.."),
            "两台均朝下","上箱放小麦","面包炉出面包","中桶补木板","装箱台出补给"),
    FOREST("伐木与补种",Kind.FORESTER,List.of("ttttt","ttttt","ttttt","ttttt","ttttt","..c..","==T..","..b.."),
            "伐木台朝上","前方 5×5 林地","前箱收原木","后桶放树苗","侧面接轴","树苗上方留空"),
    ELECTRIC("第一段电网",Kind.GENERATOR,List.of("o.....c","E=G--MO","b.....b"),
            "蒸汽机朝上","水源与燃料","发电机送电","电动机带炉"),
    SORTING("面包分流",Kind.SORTER,List.of("..c.","==Db","..c."),
            "分拣机朝上","下箱放混料","上箱收面包","右桶收其他"),
    MARKET("贸易站交货",Kind.MARKET,List.of("..c..",".bAb.","..c.."),
            "贸易站朝上","下箱存货","上箱收货","侧桶需 E03");

    public final String title;
    public final Kind icon;
    public final List<String> rows;
    private final String[] labels;
    private static final String SYMBOLS="gdalifwt~o=-cb";
    private static final List<String> HINTS=List.of("玻璃","钻石","金锭","磁石","铁块","烈焰粉","小麦","树苗",
            "流动的水","水源","传动轴","电缆","箱子","木桶");

    Blueprint(String title,Kind icon,List<String> rows,String... notes) {
        this.title=title;
        this.icon=icon;
        this.rows=rows;
        this.labels=notes;
    }

    public static Blueprint forKind(Kind k) {
        return switch (k) {
            case MONUMENT -> MONUMENT;
            case LAB,WATERWHEEL,SHAFT -> WATER;
            case FARM,HARVESTER,SEEDER -> FARM;
            case OVEN,PACKER -> BAKERY;
            case FORESTER -> FOREST;
            case GENERATOR,CABLE,MOTOR,STEAM -> ELECTRIC;
            case SORTER -> SORTING;
            case MARKET -> MARKET;
            default -> null;
        };
    }

    public String hint() {
        return switch (this) {
            case MONUMENT -> "亲自踏入下界，回到主世界立碑。每位领主只能拥有一座国碑。";
            case WATER -> "沿沟引出至少三格相连的流水。让水车贴住流水，安排研究员，排入 T01。初始可提供 4 点动力，研究占 1 点。";
            case FARM -> "作物与耕作台同高，耕地低一格。将种子放进耕作台，左右配件可互换。收割占 2 点，播种占 1 点。";
            case BAKERY -> "共用木桶。3 小麦烤 1 面包，8 面包与 4 木板封 1 补给箱。两侧传动轴各接 2 点动力，两台均须有人。";
            case FOREST -> "在平地种树，树苗与工位同高。每 10 分钟最多取 4 根原木。后方缺树苗时会留下树桩。";
            case ELECTRIC -> "蒸汽机背后放煤。由左至右依次接传动轴、发电机、电缆、电动机、面包炉。炉背进麦，正面出面包。";
            case SORTING -> "把过滤条件设为面包。前箱满时面包会留在原箱。每批最多分拣 16 件，T09 后可设置保底数量。";
            case MARKET -> "双方将约定货物放在各自贸易站背后并确认。出货封存后，收货箱有足够空位才能同时交割。";
        };
    }

    private List<String> facts() {
        return switch (this) {
            case MONUMENT -> List.of("立国条件","维度","主世界","国都","5×5 区块","连预留圈","7×7 区块");
            case WATER -> List.of("研究起步","水车供能","4 点","研究桌","1 人 / 1 点","定居工艺","4 工时");
            case FARM -> List.of("收种合批","工位","1 人","动力","3 点","基础速度","5 分钟 / 排");
            case BAKERY -> List.of("开工用量","合计","2 人 / 4 点","面包","5 分钟 / 个","封箱","30 分钟 / 箱");
            case FOREST -> List.of("营林用量","工位","1 人 / 2 点","采伐","10 分钟 / 批","新树成熟","30 分钟");
            case ELECTRIC -> List.of("初始上限","发电机","8 点","电动机","4 点","电缆路径","64 格");
            case SORTING -> List.of("基础分流","工位","无需居民","动力","1 点","每 5 分钟","最多 16 件");
            case MARKET -> List.of("商约交割","工位","无需居民","并行订单","1 份","自动交货","需 E02");
        };
    }

    private boolean showFacts(int width) { return width-split(width)>=226; }

    private static Kind kind(char key) {
        return switch (key) {
            case 'W' -> Kind.WATERWHEEL;
            case 'L' -> Kind.LAB;
            case 'H' -> Kind.HARVESTER;
            case 'F' -> Kind.FARM;
            case 'S' -> Kind.SEEDER;
            case 'O' -> Kind.OVEN;
            case 'P' -> Kind.PACKER;
            case 'T' -> Kind.FORESTER;
            case 'E' -> Kind.STEAM;
            case 'G' -> Kind.GENERATOR;
            case 'M' -> Kind.MOTOR;
            case 'D' -> Kind.SORTER;
            case 'A' -> Kind.MARKET;
            default -> throw new IllegalArgumentException("Unexpected diagram symbol "+key);
        };
    }

    private int cell(int width) { return width<255 && rows.getFirst().length()>5 ? 17 : width<270?18:20; }
    private int split(int width) { return rows.getFirst().length()*cell(width)+(width<270?9:18); }
    private List<String> notes(Canvas c,int width) {
        List<String> notes=new ArrayList<>();
        for (String label : labels) notes.addAll(c.lines(label,width-split(width)-12));
        return notes;
    }

    public int height(Canvas c,int width) {
        return Math.max(showFacts(width)?80:0,Math.max(rows.size()*cell(width)+10,notes(c,width).size()*13+8));
    }

    /** Returns the material under the cursor for a tooltip. */
    public String paint(Canvas c,int x,int y,int width,int mx,int my) {
        int step=cell(width),h=height(c,width),split=split(width);
        c.rect(x,y,width,h,0xff10292e);
        c.border(x,y,width,h,0xff355456);
        int left=x+(split-rows.getFirst().length()*step)/2,top=y+(h-rows.size()*step)/2;
        String tip=null;
        for (int j=0;j<rows.size();j++) for (int i=0;i<rows.get(j).length();i++) {
            char key=rows.get(j).charAt(i);
            int ax=left+i*step,ay=top+j*step;
            int color=switch (key) {
                case '.' -> 0xff17353a;
                case 'w','t' -> 0xff354d35;
                case 'o','~' -> 0xff214257;
                case 'b','c' -> 0xff533d2d;
                case '=','-' -> 0xff443832;
                default -> 0xff2e4848;
            };
            c.rect(ax,ay,step-1,step-1,color);
            if (key=='.') { c.rect(ax+step/2,ay+step/2,1,1,0xff467171); continue; }
            int px=ax+(step-16)/2,py=ay+(step-16)/2;
            int symbol=SYMBOLS.indexOf(key);
            if (symbol>=0) c.image("plans",px,py,16,16,symbol*16,0,16,16,256,16);
            else c.item(kind(key).id(),px,py);
            if (mx>=ax && mx<ax+step && my>=ay && my<ay+step) {
                c.border(ax,ay,step,step,BRASS);
                tip=symbol>=0?HINTS.get(symbol):kind(key).title;
            }
        }
        c.rect(x+split,y+5,1,h-10,LINE);
        List<String> notes=notes(c,width);
        int ty=y+(h-notes.size()*13)/2+2;
        for (int i=0;i<notes.size();i++) {
            c.text(notes.get(i),x+split+(width>260?12:5),ty,i==0?BRASS:TEXT);
            ty+=13;
        }
        if (showFacts(width)) {
            int w=Math.min(171,(width-split)/2+4),bx=x+width-w-8,by=y+(h-68)/2;
            var values=facts();
            c.rect(bx,by,w,68,0xff183b3d);
            c.rect(bx,by,2,68,0xff49796b);
            c.rect(bx+9,by+20,w-18,1,LINE);
            c.text(values.getFirst(),bx+10,by+6,BRASS);
            for (int row=0;row<3;row++) {
                int at=by+25+row*14;
                String label=values.get(row*2+1);
                String val=values.get(row*2+2);
                c.text(label,bx+10,at,FAINT);
                c.right(c.shorten(val,w-20-c.width(label)),bx+w-8,at,MINT);
            }
        }
        return tip;
    }
}
