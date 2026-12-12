package dev.rivervalley.landlord.ui;

public final class Skin {
    private Skin() {}

    public static final int INK=0xff09171d, FRAME=0xffb07d48, BRASS=0xffefbf70,
            PAPER=0xffffe9bb, MINT=0xff8be0bd, FAINT=0xff8caeaa,
            TEXT=0xffd4e0ce, SEA=0xff11282d, DEEP=0xff0e2026,
            PANEL=0xff193339, LINE=0xff345052, DIM=0xff26444a, CORAL=0xffff9674;

    public record Rect(int x,int y,int w,int h) {
        public boolean contains(double mx,double my) { return mx>=x && mx<x+w && my>=y && my<y+h; }
        public Rect intersect(Rect b) {
            int x0=Math.max(x,b.x),y0=Math.max(y,b.y);
            return new Rect(x0,y0,Math.max(0,Math.min(x+w,b.x+b.w)-x0),Math.max(0,Math.min(y+h,b.y+b.h)-y0));
        }
    }

    public static void frame(Canvas c,int x,int y,int w,int h) {
        c.rect(x+2,y+4,w,h,0x73000000);
        c.rect(x,y,w,h,INK);
        c.border(x+1,y+1,w-2,h-2,FRAME);
        c.rect(x+3,y+3,w-6,h-6,DEEP);
        c.rect(x+2,y+1,w-4,1,BRASS);
        for (int xx : new int[]{x,x+w-5}) for (int yy : new int[]{y,y+h-5}) {
            c.rect(xx,yy,5,5,INK);
            c.rect(xx+1,yy+1,3,3,FRAME);
            c.rect(xx+1,yy+1,2,1,PAPER);
            c.rect(xx+2,yy+2,1,1,INK);
        }
    }

    public static void button(Canvas c,Rect box,String label,boolean hover,boolean primary,boolean danger) {
        int x=box.x,y=box.y,w=box.w,h=box.h;
        int edge=danger?0xffb75d43:primary?0xff4d9a84:0xff486869;
        int base=danger?0xff643831:primary?0xff20574f:0xff263f46;
        int hot=danger?0xff91462e:primary?0xff307262:0xff39575a;
        c.rect(x,y+1,w,h,INK);
        c.rect(x,y,w,h,hover?BRASS:edge);
        c.rect(x+1,y+1,w-2,h-2,hover?hot:base);
        c.rect(x+1,y+h-2,w-2,1,0x45000000);
        c.center(c.shorten(label,w-5),x+w/2,y+(h-8)/2,hover?PAPER:danger?0xffffc195:primary?0xffc6f3cb:TEXT);
    }

    public static void cross(Canvas c,int x,int y,boolean hover) {
        c.rect(x,y,14,14,hover?0xff8a402e:0xcc172832);
        c.border(x,y,14,14,hover?CORAL:0xedb5885c);
        for (int i=0;i<6;i++) {
            c.rect(x+4+i,y+4+i,1,1,PAPER);
            c.rect(x+9-i,y+4+i,1,1,PAPER);
        }
    }

    public static void progress(Canvas c,int x,int y,int width,int fill) {
        int n=(width-2)*Math.clamp(fill,0,100)/100;
        c.rect(x,y,width,5,INK);
        if (n>0) {
            c.rect(x+1,y+1,n,3,0xff43977e);
            c.rect(x+1,y+1,n,1,MINT);
            c.rect(x+n,y+1,1,3,0xffc4efbb);
        }
        for (int i=1;i<4;i++) c.rect(x+width*i/4,y+1,1,3,0x5312262b);
    }
}
