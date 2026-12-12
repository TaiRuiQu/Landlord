package dev.rivervalley.landlord.map;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;

/** Page furniture for the out-of-game illustrated maps and reference sheets. */
abstract class PrintSheet implements AutoCloseable {
    static final int PAPER=0xfff4e3,INK=0x0c2025,SLATE=0x18363b,MINT=0x86e0ba,
            GOLD=0xf7bd66,COPPER=0xb7804a,DIM=0xa3c3bc,LINE=0x3c6264;
    static final int WIDTH=2240,HEIGHT=1584;
    final BufferedImage img=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
    final Graphics2D g=img.createGraphics();

    PrintSheet() {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        pixels();
        box(0,0,WIDTH,HEIGHT,INK);
    }

    void pixels() {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    }

    static BufferedImage asset(String relative) throws IOException {
        try (var s=PrintSheet.class.getResourceAsStream("/assets/landlord/"+relative+".png")) {
            if (s==null) throw new FileNotFoundException(relative);
            return ImageIO.read(s);
        }
    }

    void box(int x,int y,int w,int h,int color) {
        g.setColor(new Color(color));
        g.fillRect(x,y,w,h);
    }
    void frame(int x,int y,int w,int h,int color,int t) {
        box(x,y,w,t,color);
        box(x,y+h-t,w,t,color);
        box(x,y+t,t,h-2*t,color);
        box(x+w-t,y+t,t,h-2*t,color);
    }

    void type(int size,boolean strong) {
        g.setFont(new Font("Microsoft YaHei",strong?Font.BOLD:Font.PLAIN,size));
    }
    void mono(int size) { g.setFont(new Font("Consolas",Font.BOLD,size)); }
    int width(String s) { return g.getFontMetrics().stringWidth(s); }
    void text(String s,int x,int y,int color) {
        g.setColor(new Color(color));
        g.drawString(s,x,y);
    }
    void center(String s,int x,int y,int color) { text(s,x-width(s)/2,y,color); }
    void right(String s,int x,int y,int color) { text(s,x-width(s),y,color); }

    void header(String title,String subtitle,String number) throws IOException {
        box(18,18,WIDTH-36,123,0x10292d);
        g.drawImage(asset("textures/gui/valley"),WIDTH-1108,19,1088,120,null);
        g.setPaint(new GradientPaint(WIDTH-1110,0,new Color(0x10292d),WIDTH-795,0,new Color(0x10292d,true)));
        g.fillRect(WIDTH-1110,19,320,120);
        g.drawImage(asset("textures/gui/crest"),47,29,96,96,null);
        type(52,true);
        text(title,171,89,PAPER);
        mono(21);
        text("L A N D L O R D    /    S E A S O N   0 1",173,122,GOLD);
        int v=690;
        box(v,47,2,64,LINE);
        type(26,true);
        text(subtitle,v+36,76,MINT);
        mono(20);
        text(number,v+36,110,DIM);
        box(18,140,WIDTH-36,3,COPPER);
    }

    void write(String name) throws IOException {
        frame(14,14,WIDTH-28,HEIGHT-28,GOLD,3);
        frame(22,22,WIDTH-44,HEIGHT-44,0x634c37,1);
        for (int x : new int[]{11,WIDTH-32}) for (int y : new int[]{11,HEIGHT-32}) {
            box(x,y,21,21,INK);
            frame(x+2,y+2,17,17,COPPER,3);
            box(x+7,y+7,7,7,PAPER);
        }
        Path p=Files.createDirectories(Path.of("build/previews")).resolve(name+".png");
        if (!ImageIO.write(img,"png",p.toFile())) throw new IOException("Cannot write "+p);
    }
    @Override public void close() { g.dispose(); }
}
