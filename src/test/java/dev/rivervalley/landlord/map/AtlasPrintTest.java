package dev.rivervalley.landlord.map;

import dev.rivervalley.landlord.core.*;
import dev.rivervalley.landlord.ui.Relief;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Print/export from the same height survey as the in-game chart. The sampled
 * rectangle here is 3,072 by 2,560 blocks. No roads, borders or claims are assumed. */
final class AtlasPrintTest extends PrintSheet {
    static final int X=93,Y=193,W=1536,H=1280,R=1662;
    private final String[] names={"松风渡","青溪矿","驿道矿","山城矿","松岭矿","赤铜矿"};
    private final String[] previews={"songfeng","qingxi","yidao","shancheng","songling","chitong"};
    private final String[] region={"河湾集市","雪原山麓","云杉水湾","高山草甸","",""};
    private final String[] feature={"公共出生点","C02   改良水轮","E02   定期交货","D02   招募告示","B02   锯材加工","A02   宽幅耕作"};

    int sx(int x) { return X+(x-Relief.WEST)/2; }
    int sy(int z) { return Y+(z-Relief.NORTH)/2; }

    @Test void illustratedMapAndPrintedCoordinatesMatchTheWorld() throws IOException {
        try (this) {
            var valley=Relief.load();
            header("松风渡 · 河谷舆图","主世界    /    第一赛季","SONGFENG CROSSING    /    26.3");
            var area=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
            for (int y=0;y<H;y++) for (int x=0;x<W;x++) {
                int color=valley.at(Relief.WEST+x*2,Relief.NORTH+y*2,.4);
                if (color==0) fail("Incomplete terrain");
                area.setRGB(x,y,color);
            }
            frame(X-5,Y-5,W+10,H+10,COPPER,2);
            g.drawImage(area,X,Y,null);
            grid();
            g.drawImage(asset("textures/gui/compass"),X+W-144,Y+19,120,120,null);
            drawScale();
            assertEquals(X+W/2,sx(StarterWorld.SPAWN.x()));
            assertEquals(Y+H/2,sy(StarterWorld.SPAWN.z()));
            type(24,true);
            text("地标索引",R,193,GOLD);
            mono(20);
            right("X  /  Y  /  Z",WIDTH-52,192,DIM);
            var s=new Season(1800000000,StarterWorld.SPAWN);
            StarterWorld.landmarks(s);
            for (var extra:Archive.read(Path.of("docs/preview",StarterWorld.SURVEY),MineSites.Location[].class)) {
                extra.apply(s.mine(extra.id()));
                region[extra.id()]=extra.landscape()+"采场";
            }
            for (int i=0;i<names.length;i++) {
                Pos p=i==0?StarterWorld.SPAWN:s.mine(i).post;
                if (i>0) {
                    Mine m=s.mine(i);
                    assertEquals(names[i],m.name);
                    assertTrue(feature[i].endsWith(m.loan.title));
                    assertTrue(m.surveyed);
                }
                place(i,p);
                index(i,p,R,210+i*180);
            }
            notes(R,1292);
            legend();
            write("Songfeng-Atlas");
        }
    }

    private void grid() {
        mono(19);
        for (int x=-1472;x<=1536;x+=64) {
            int sx=sx(x);
            boolean major=x%256==0;
            if (major) {
                g.setColor(new Color(15,57,60,58));
                g.fillRect(sx,Y,2,H);
                center(Integer.toString(x),sx,Y-15,DIM);
            }
            int len=major ? 10:4;
            box(sx,Y,2,len,INK);
            box(sx,Y+H-len,2,len,INK);
        }
        for (int z=-1664;z<=832;z+=64) {
            int sy=sy(z);
            boolean major=z%256==0;
            if (major) {
                g.setColor(new Color(15,57,60,58));
                g.fillRect(X,sy,W,2);
                right(Integer.toString(z),X-12,sy+7,DIM);
            }
            int len=major ? 10:4;
            box(X,sy,len,2,INK);
            box(X+W-len,sy,len,2,INK);
        }
        mono(23);
        text("X",X,Y-15,GOLD);
        text("Z",X-43,Y+18,GOLD);
    }

    private void drawScale() {
        int bx=X+25,by=Y+H-98;
        box(bx,by,298,72,INK);
        frame(bx,by,298,72,LINE,2);
        type(18,false);
        text("0",bx+16,by+30,PAPER);
        center("256",bx+148,by+30,PAPER);
        right("512 格",bx+278,by+30,PAPER);
        frame(bx+19,by+42,260,13,GOLD,2);
        for (int i=0;i<4;i++) box(bx+21+i*64,by+44,64,9,i%2==0?PAPER:SLATE);
    }

    private void place(int i,Pos p) {
        int x=sx(p.x()),y=sy(p.z()),color=i==0?MINT:GOLD;
        boolean west=i==2 || i==3 || i==5;
        int dir=west?-1:1;
        int h=i==0 || i==4 || i==5?1:-1;
        int u=x+dir*52,v=y+h*52,lx=west?u-164:u,ly=v-27;
        assertTrue(lx>X && lx+164<X+W && ly>Y && ly+54<Y+H);
        g.setStroke(new BasicStroke(7f));
        g.setColor(new Color(INK));
        g.drawLine(x,y,u,v);
        g.setStroke(new BasicStroke(3f));
        g.setColor(new Color(color));
        g.drawLine(x,y,u,v);
        box(lx+3,ly+4,164,54,0x233336);
        box(lx,ly,164,54,INK);
        frame(lx,ly,164,54,color,3);
        mono(27);
        text("0"+(i+1),lx+14,ly+36,color);
        box(lx+56,ly+11,2,31,LINE);
        type(26,true);
        text(names[i],lx+70,ly+36,PAPER);
        // Pin is centred on the actual landmark. The icon is offset from its dot.
        for (int r : new int[]{21,16,11,5}) {
            g.setColor(new Color((r==21||r==11)?INK:r==16?color:PAPER));
            g.fillPolygon(new int[]{x,x+r,x,x-r},new int[]{y-r,y,y+r,y},4);
        }
    }

    private void index(int i,Pos p,int x,int y) throws IOException {
        int w=WIDTH-x-51,color=i==0?MINT:GOLD;
        box(x,y,w,168,SLATE);
        frame(x,y,w,168,LINE,2);
        box(x,y,5,168,i==0?MINT:COPPER);
        var island=ImageIO.read(Path.of("docs/preview/"+previews[i]+".png").toFile());
        assertTrue(island.getWidth()>640);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(island,x+w-202,y+5,186,158,null);
        pixels();
        mono(26);
        text("0"+(i+1),x+23,y+39,color);
        type(30,true);
        text(names[i],x+75,y+40,PAPER);
        type(21,false);
        text(region[i],x+23,y+72,DIM);
        mono(23);
        text(p.x()+" / "+p.y()+" / "+p.z(),x+23,y+106,PAPER);
        box(x+23,y+118,w-253,1,LINE);
        type(23,true);
        text(feature[i],x+23,y+149,color);
    }

    private void notes(int x,int y) {
        int w=WIDTH-x-51;
        frame(x,y,w,181,LINE,2);
        String[][] list={
            {"立国","国都 5×5 区块，外围预留至 7×7。"},
            {"争矿","集结营交 1 补给箱，公示 15 分钟。"},
            {"矿权","开采 72 小时，每 12 小时产 1 构件箱。"}};
        for (int i=0;i<list.length;i++) {
            int base=y+40+i*57;
            if (i>0) box(x+21,base-38,w-42,1,LINE);
            type(21,true);
            text(list[i][0],x+24,base,MINT);
            type(20,false);
            text(list[i][1],x+96,base,PAPER);
        }
    }

    private void legend() {
        String[] keys={"深水","浅滩","草地","林地","高地","冰雪"};
        int[] colors={0x2e638a,0x61aaae,0xa4b46c,0x44795e,0x9b9b80,0xe1e3d4};
        type(21,false);
        for (int i=0;i<keys.length;i++) {
            int x=X+i*103;
            box(x,1512,24,21,colors[i]);
            text(keys[i],x+32,1531,PAPER);
        }
        text("北向上   ·   网格 256 格   ·   地形每 4 格采样",759,1531,DIM);
        right("M 开地图   ·   左键拖动   ·   右键标记",X+W,1531,MINT);
        mono(21);
        text("SEED   "+StarterWorld.SEED,R,1531,DIM);
        right("3,072  x  2,560",WIDTH-51,1531,GOLD);
    }
}
