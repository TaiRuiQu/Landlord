package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.ContestData;
import static dev.rivervalley.landlord.ui.Skin.*;

/** Mirror the two sides around the match clock. Viewer is always on the left. */
public final class ContestLayout {
    private ContestLayout() {}
    private static final int BLUE=0xff75dcff,RED=0xffff9272;
    private static final String[] ARROWS={"↑","↗","→","↘","↓","↙","←","↖"};

    public static String bearing(double dx,double dz,float yaw) {
        double turn=Math.toDegrees(Math.atan2(-dx,dz))-yaw;
        return ARROWS[Math.floorMod((int)Math.round(turn/45),8)];
    }

    public static void paint(Canvas c,ContestData data,int width,double px,double py,double pz,float yaw,String key) {
        int w=Math.min(298,width-14),mid=width/2,top=6,x=mid-w/2,y=top;
        int own=data.blue()?BLUE:RED,enemy=data.blue()?RED:BLUE;
        int span=w/2-35;
        frame(c,x,y,w,44);
        c.rect(x+3,y+3,w-6,22,SEA);
        c.rect(mid-26,y+3,52,22,0xff102227);
        c.rect(x+6,y+6,2,10,own);
        c.rect(x+w-8,y+6,2,10,enemy);
        c.text(c.shorten(data.own(),span-40),x+11,y+6,own);
        c.right(c.shorten(data.enemy(),span-40),x+w-11,y+6,enemy);
        c.right(Integer.toString(data.ours()),mid-33,y+6,PAPER);
        c.text(Integer.toString(data.theirs()),mid+33,y+6,PAPER);
        String clock=String.format(java.util.Locale.ROOT,"%02d:%02d",data.left()/60,data.left()%60);
        c.center(clock,mid,y+6,data.left()<=60?CORAL:PAPER);
        c.center("/ 600",mid,y+16,FAINT);
        bar(c,x+7,y+18,span,own,data.ours(),false);
        bar(c,mid+28,y+18,span,enemy,data.theirs(),true);
        String state=switch (data.control()) {
            case 1 -> "我方占领"; case -1 -> "敌方占领"; case 2 -> "争夺中"; default -> "无人控制";
        };
        int color=data.control()==1?own:data.control()==-1?enemy:BRASS;
        double dx=data.center().x()+0.5-px,dz=data.center().z()+0.5-pz;
        double dy=data.center().y()-py;
        double dist=Math.sqrt(dx*dx+dz*dz+dy*dy);
        String direction=Math.hypot(dx,dz)<2 && Math.abs(dy)>6?(dy>0?"上方":"下方"):bearing(dx,dz,yaw);
        String point=data.site()+(dist<=8?" · 圈内":"  "+direction+" "+(int)Math.ceil(dist)+" 格");
        if (data.frozen()>0) { state="重连 "+data.frozen()+"秒"; color=BRASS; }
        else if (data.respawn()>0) { state="返回 "+data.respawn()+"秒"; color=CORAL; }
        int room=w/2-c.width(state)/2-16;
        c.text(c.shorten(point,room),x+7,y+29,TEXT);
        c.center(state,mid,y+29,color);
        String command="生命 "+data.health()+"  ·  "+data.command()+" "+data.fighters()+"  ["+key+"]";
        c.right(c.shorten(command,room),x+w-7,y+29,FAINT);
    }

    private static void bar(Canvas c,int x,int y,int w,int color,int value,boolean reverse) {
        c.rect(x,y,w,5,INK);
        int n=(w-2)*Math.clamp(value,0,600)/600;
        if (n>0) {
            int left=reverse?x+w-1-n:x+1;
            c.rect(left,y+1,n,3,color);
            c.rect(left,y+3,n,1,0x6b092128);
            c.rect(reverse?left:left+n-1,y+1,1,3,PAPER);
        }
        c.rect(x+w/2,y+1,1,3,0x95af9d71);
    }
}
