package dev.rivervalley.landlord.map;

import dev.rivervalley.landlord.core.*;
import java.awt.Color;
import java.io.IOException;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class DevicePrintTest extends PrintSheet {
    @Test void allTwentyModelsIllustratedFromTheirActualCuboids() throws IOException {
        try (this) {
            header("河谷争矿 · 设备图鉴","建造用料    /    第一赛季","WORKSHOP MANUAL    /    26.3");
            var overlaps=new LinkedHashMap<String,Integer>();
            for (Kind k : Kind.values()) {
                int i=k.ordinal(),x=47+i%4*540,y=171+i/4*264;
                box(x,y,526,250,SLATE);
                frame(x,y,526,250,LINE,2);
                box(x+3,y+3,221,244,0x112d33);
                box(x+9,y+9,5,5,COPPER);
                box(x+212,y+235,5,5,COPPER);
                var model=new DeviceModel(k,218);
                if (model.conflicts()>0) overlaps.put(k.path(),model.conflicts());
                for (int corner=1;corner<8;corner++) {
                    int n=new DeviceModel(k,99,corner).conflicts();
                    if (n>0) overlaps.merge(k.path(),n,Integer::sum);
                }
                g.setColor(new Color(0x0a2024));
                g.fillOval(x+29,y+174,167,46);
                g.drawImage(model.image(),x+5,y+13,null);
                int l=x+240;
                mono(25);
                text(k.code(),l,y+44,GOLD);
                type(29,true);
                text(k.title+(k.quantity>1?" ×"+k.quantity:""),l+62,y+46,PAPER);
                type(20,false);
                String unlock=k.unlock==null ? (k==Kind.MONUMENT?"进入下界 · 工作台合成":"立国后开放") :
                        k.unlock.name()+"    "+k.unlock.title;
                text(unlock,l,y+81,MINT);
                type(20,false);
                String power=switch (k) {
                    case GENERATOR -> "转电上限 8 点";
                    case MOTOR -> "驱动上限 4 点";
                    case FARM -> "按工具耗能";
                    case SHAFT -> "轴线 16 格";
                    case CABLE -> "电路 64 格";
                    default -> k.power>0 ? "供能 "+k.power+" 点" : k.power<0?"耗能 "+(-k.power)+" 点":"无需动力";
                };
                text((k.staffed?"工位 1 人":"无需居民")+"   ·   "+power,l,y+116,DIM);
                box(l,y+135,266,1,LINE);
                int row=0;
                String cost="";
                for (var e : k.cost.entrySet()) {
                    String add=Goods.label(e.getKey())+"×"+e.getValue();
                    String next=cost.isEmpty()?add:cost+"   "+add;
                    if (width(next)>265) {
                        text(cost,l,y+168+row++*30,PAPER);
                        cost=add;
                    } else cost=next;
                }
                assertTrue(row<=2);
                text(cost,l,y+168+row*30,PAPER);
            }
            type(21,false);
            text("以上为基础档。设备正面朝向放置者，建造时从国仓一次扣料。",51,1527,DIM);
            right("按 K 打开国情    /    指南中可查看八幅拼装图",WIDTH-51,1527,MINT);
            write("devices");
            assertTrue(overlaps.isEmpty(),"Coplanar surfaces "+overlaps);
        }
    }
}
