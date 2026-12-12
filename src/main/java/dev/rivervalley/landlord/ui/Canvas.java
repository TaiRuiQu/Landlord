package dev.rivervalley.landlord.ui;

import java.util.ArrayList;
import java.util.List;

/** Pixel coordinates in GUI units. The same layout can be exercised without a window or GPU. */
public interface Canvas {
    void rect(int x,int y,int width,int height,int color);
    void text(String s,int x,int y,int color);
    int width(String s);
    void item(String id,int x,int y);
    void image(String name,int x,int y,int w,int h,int u,int v,int sw,int sh,int tw,int th);
    void clip(int x,int y,int w,int h);
    void unclip();

    default void icon(int index,int x,int y) { image("icons",x,y,16,16,index*16,0,16,16,256,16); }
    default void image(String name,int x,int y,int w,int h,int tw,int th) { image(name,x,y,w,h,0,0,tw,th,tw,th); }
    default void border(int x,int y,int w,int h,int color) {
        rect(x,y,w,1,color);
        rect(x,y+h-1,w,1,color);
        rect(x,y,1,h,color);
        rect(x+w-1,y,1,h,color);
    }
    default void center(String s,int x,int y,int color) { text(s,x-width(s)/2,y,color); }
    default void right(String s,int x,int y,int color) { text(s,x-width(s),y,color); }

    default String shorten(String value,int max) {
        if (width(value)<=max) return value;
        int n=0;
        while (n<value.length()) {
            int next=value.offsetByCodePoints(n,1);
            if (width(value.substring(0,next)+"…")>max) break;
            n=next;
        }
        return value.substring(0,n)+"…";
    }

    default List<String> lines(String value,int max) {
        List<String> lines=new ArrayList<>();
        if (value.isEmpty()) return lines;
        for (String paragraph : value.split("\n",-1)) {
            StringBuilder buf=new StringBuilder();
            int used=0;
            for (int cp : paragraph.codePoints().toArray()) {
                String glyph=Character.toString(cp);
                int w=width(glyph);
                if (used>0 && used+w>max) {
                    lines.add(buf.toString().stripTrailing());
                    buf.setLength(0);
                    used=0;
                }
                if (used==0 && Character.isWhitespace(cp)) continue;
                buf.append(glyph);
                used+=w;
            }
            lines.add(buf.toString().stripTrailing());
        }
        return lines;
    }
}
