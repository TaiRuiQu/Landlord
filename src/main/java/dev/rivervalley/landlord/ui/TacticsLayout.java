package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.ContestData;
import dev.rivervalley.landlord.core.War.Command;
import java.util.*;
import static dev.rivervalley.landlord.ui.Skin.*;

/** Four sectors around the existing crosshair. A second, distinct button confirms withdrawal. */
public final class TacticsLayout {
    private static final String[] NOTES={"随领主行动","守住目标","到位待命","保留存活者"};
    private static final int[] SYMBOLS={2,0,8,7};
    public final Map<Command,Rect> boxes=new EnumMap<>(Command.class);
    public Rect cancel,accept;
    private int cx,cy,radius;
    public boolean confirming;

    public static boolean available(ContestData data) {
        return data.frozen()==0 && data.respawn()==0 && data.fighters()>0;
    }

    public Command pick(double mx,double my) {
        if (confirming) return null;
        for (var entry : boxes.entrySet()) if (entry.getValue().contains(mx,my)) return entry.getKey();
        double x=mx-cx,y=my-cy,d=Math.hypot(x,y);
        if (d<radius*.54 || d>radius+10) return null;
        if (Math.abs(x)>Math.abs(y)) return x<0?Command.GUARD:Command.RALLY;
        return y<0?Command.FOLLOW:Command.RETREAT;
    }

    public void paint(Canvas c,ContestData data,int w,int h,int mx,int my,String key,String target) {
        cx=w/2; cy=h/2;
        radius=Math.clamp(h/2-69,48,71);
        int side=Math.min(w/2-48,radius+34);
        int size=90;
        boxes.clear();
        boxes.put(Command.FOLLOW,new Rect(cx-size/2,cy-radius-13,size,31));
        boxes.put(Command.GUARD,new Rect(cx-side-size/2,cy-15,size,31));
        boxes.put(Command.RALLY,new Rect(cx+side-size/2,cy-15,size,31));
        boxes.put(Command.RETREAT,new Rect(cx-size/2,cy+radius-17,size,31));
        Command hot=pick(mx,my);
        boolean enabled=available(data);
        c.rect(0,0,w,h,0x52041118);
        // Deliberately open centre to keep the chosen block visible.
        for (int i=0;i<120;i++) {
            double a=i*Math.PI/60;
            int x=cx+(int)Math.round(radius*Math.sin(a));
            int y=cy-(int)Math.round(radius*Math.cos(a));
            int n=i%5==0?3:2;
            c.rect(x-1,y-1,n+1,n+1,0xbc0c181a);
            c.rect(x-1,y-1,n,n,hot!=null && hot==pick(x,y)?BRASS:i%5==0?MINT:LINE);
        }
        for (int i : new int[]{-1,1}) {
            c.rect(cx+(i<0?-7:3),cy,5,1,PAPER);
            c.rect(cx,cy+(i<0?-7:3),1,5,PAPER);
        }
        for (var entry : boxes.entrySet()) {
            var order=entry.getKey();
            var box=entry.getValue();
            int x=box.x(), y=box.y(), i=order.ordinal();
            boolean focus=order==hot && enabled;
            boolean active=data.command().equals(order.title);
            int accent=enabled ? order==Command.RETREAT?CORAL:active?MINT:BRASS : FAINT;
            c.rect(x+1,y+2,size+1,31,0x93041016);
            c.rect(x,y,size,31,focus?BRASS:active?MINT:0xff526765);
            c.rect(x+1,y+1,size-2,29,focus?(i==3?0xff713b33:0xff28564f):0xf00e2228);
            c.rect(x+4,y+5,20,21,0xff122f34);
            c.icon(SYMBOLS[i],x+6,y+7);
            c.text(order.title,x+28,y+5,accent);
            c.text(c.shorten(NOTES[i],size-31),x+28,y+17,focus?PAPER:TEXT);
            c.right("["+(i+1)+"]",x+size-5,y+5,focus?PAPER:FAINT);
            if (active) c.rect(x+3,y+1,size-6,1,MINT);
        }
        int bar=Math.min(w-20,280);
        int fy=Math.min(h-34,cy+radius+27);
        c.rect(cx-bar/2,fy,bar,27,0xe712272b);
        c.border(cx-bar/2,fy,bar,27,LINE);
        String message=data.frozen()>0?"等待重连，暂时无法发令":data.respawn()>0?"返回起点后可发令":
                data.fighters()==0?"暂无可指挥的部队":hot==Command.RETREAT?"撤回后本场无法再次出动":
                hot==Command.FOLLOW?"以领主为中心，主动接敌":"准星目标  "+target+"   ·   驻守范围 6 格";
        c.center(c.shorten(message,bar-8),cx,fy+4,enabled?PAPER:CORAL);
        c.center(c.shorten("点击或按 1–4 发令    ·    "+key+" / 右键收起",bar-8),cx,fy+16,FAINT);
        if (!confirming) { cancel=accept=null; return; }
        c.rect(0,0,w,h,0x98041014);
        int dx=cx-122,dy=cy-38;
        frame(c,dx,dy,244,78);
        c.icon(7,dx+11,dy+9);
        c.text("撤回全部存活部队",dx+32,dy+13,CORAL);
        c.center("士兵将保留，本场不能再次出战。",cx,dy+32,TEXT);
        cancel=new Rect(dx+12,dy+49,104,18);
        accept=new Rect(cx+6,dy+49,104,18);
        button(c,cancel,"留下",cancel.contains(mx,my),false,false);
        button(c,accept,"确认撤回",accept.contains(mx,my),false,true);
    }
}
