package dev.rivervalley.landlord.map;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import dev.rivervalley.landlord.AtlasData;
import dev.rivervalley.landlord.core.Pos;
import dev.rivervalley.landlord.ui.Frontiers;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.HashMap;

/** Offline cutaway of saved voxels. A hand-selected material palette, with no game textures. */
final class Scene {
    final int R,BOTTOM,TOP,N;
    final double SCALE;
    final String[] blocks;
    private static final int W=1670,H=1420;
    private static final double AZ=Math.toRadians(29),ALT=Math.toRadians(33);
    private static final double CX=Math.cos(AZ),CZ=Math.sin(AZ),SY=Math.cos(ALT),SZ=Math.sin(ALT);
    private Graphics2D g;
    private boolean estate,cut;
    private record Light(double x,double y,double z,int tint,double size) {}
    private final Map<Integer,List<Light>> lights=new HashMap<>();

    Scene() { this(23,-6,26,24); }
    Scene(int radius,int bottom,int top,double scale) {
        R=radius;
        N=2*radius+1;
        BOTTOM=bottom;
        TOP=top;
        SCALE=scale;
        blocks=new String[N*N*(TOP-BOTTOM+1)];
    }
    private int idx(int x,int y,int z) { return ((y-BOTTOM)*N+z+R)*N+x+R; }
    private boolean inside(int x,int y,int z) { return Math.abs(x)<=R && Math.abs(z)<=R && y>=BOTTOM && y<=TOP; }
    void put(int x,int y,int z,String name) {
        if (inside(x,y,z) && !name.equals("air") && !name.endsWith("_air")) blocks[idx(x,y,z)]=name;
    }
    String id(int x,int y,int z) {
        if (!inside(x,y,z)) return "";
        String id=blocks[idx(x,y,z)];
        return id==null?"":id;
    }
    int count(String id) {
        int sum=0;
        for (String cell : blocks) if (id.equals(cell)) sum++;
        return sum;
    }
    boolean air(int x,int y,int z) { return id(x,y,z).isEmpty(); }
    private static boolean plant(String name) {
        return name.endsWith("_grass") || name.endsWith("fern") || name.equals("poppy") || name.equals("cornflower")
                || name.equals("azure_bluet") || name.equals("oxeye_daisy") || name.equals("dandelion")
                || name.equals("flower_pot") || name.equals("sweet_berry_bush");
    }
    private static boolean small(String id) {
        return id.endsWith("_fence") || id.endsWith("_slab") || id.endsWith("lantern") || id.endsWith("_sign")
                || id.equals("snow") || id.equals("landlord:marker") || id.equals("rail") || id.equals("iron_chain") || plant(id);
    }
    private boolean empty(int x,int y,int z) {
        String id=id(x,y,z);
        return id.isEmpty() || small(id);
    }

    private static int material(String id) {
        return switch (id) {
            case "grass_block" -> 0x95ae5e;
            case "short_grass","tall_grass","fern","large_fern" -> 0x7fa948;
            case "poppy","red_wool" -> 0xc44937;
            case "cornflower" -> 0x75ace7;
            case "dandelion" -> 0xffcf46;
            case "water" -> 0x489ab0;
            case "ice","packed_ice","light_blue_stained_glass" -> 0xa7dbdc;
            case "glass" -> 0x72c5cd;
            case "wheat" -> 0xebbc4c;
            case "lily_pad" -> 0x4c994f;
            case "farmland" -> 0x79442e;
            case "barrel","crafting_table" -> 0x965a2d;
            case "chest" -> 0xe79941;
            case "landlord:shaft" -> 0xb27643;
            case "landlord:camp","landlord:oven" -> 0xc04626;
            case "landlord:market","landlord:seeder","landlord:lab" -> 0x339188;
            case "landlord:waterwheel","landlord:packer","landlord:farm" -> 0xa7552f;
            case "landlord:windmill","landlord:harvester" -> 0xd8964a;
            case "spruce_leaves" -> 0x407657;
            case "oak_leaves","birch_leaves" -> 0x6e9346;
            case "sand","smooth_sandstone","chiseled_sandstone" -> 0xf2c979;
            case "dark_oak_log","dark_oak_fence" -> 0x5a382a;
            case "dark_oak_planks" -> 0x78432c;
            case "spruce_planks","spruce_stairs","spruce_fence" -> 0xb07842;
            case "oak_planks","stripped_spruce_log" -> 0xc99455;
            case "spruce_log","oak_log" -> 0x76422d;
            case "orange_wool","orange_terracotta" -> 0xe57735;
            case "yellow_wool" -> 0xffbe31;
            case "lime_wool" -> 0x88cb37;
            case "waxed_cut_copper","cut_copper" -> 0xb85d39;
            case "mossy_stone_bricks" -> 0x648141;
            case "red_sandstone" -> 0xbe642c;
            case "dark_oak_slab" -> 0x734327;
            case "spruce_slab" -> 0xb57c47;
            case "coal_ore" -> 0x353945;
            case "copper_ore" -> 0xc98058;
            case "iron_ore" -> 0xc19371;
            case "red_terracotta" -> 0xb34737;
            case "white_wool","oxeye_daisy","azure_bluet" -> 0xffe7b4;
            case "cyan_wool","cyan_terracotta" -> 0x2a99a0;
            case "light_blue_wool" -> 0x4bb7d3;
            case "dark_prismarine" -> 0x23736a;
            case "prismarine_bricks" -> 0x44a995;
            case "polished_deepslate","polished_deepslate_slab" -> 0x384454;
            case "deepslate_tiles","deepslate_bricks" -> 0x293847;
            case "bricks" -> 0x9a5345;
            case "tuff_bricks","polished_tuff" -> 0x657275;
            case "polished_andesite","chiseled_stone_bricks","stone_brick_stairs" -> 0x969998;
            case "stone_bricks" -> 0x868782;
            case "cracked_stone_bricks","andesite","gravel" -> 0x797e7c;
            case "snow_block","snow" -> 0xf4f7f3;
            case "dirt","coarse_dirt","podzol" -> 0x82583d;
            case "bookshelf","chiseled_bookshelf","composter","dark_oak_wall_sign","flower_pot" -> 0xaa6543;
            case "lantern","ochre_froglight" -> 0xffcf5e;
            case "landlord:marker" -> 0xed4830;
            default -> id.contains("leaves")?0x5f8b4a:id.contains("log")?0x76503c:0x77777a;
        };
    }
    private int px(double x,double z) { return (int)Math.round(W*.5+SCALE*(x*CX-z*CZ)); }
    private int py(double x,double y,double z) {
        if (estate) return (int)Math.round(H*.516+SCALE*(.71934*(x*CZ+z*CX)-.69466*y));
        return (int)Math.round(H*.574+SCALE*(SZ*(x*CZ+z*CX)-SY*y));
    }
    private Color shade(int rgb,double light) {
        int r=(int)((rgb>>16&255)*light+8),green=(int)((rgb>>8&255)*light+6),b=(int)((rgb&255)*light+10);
        if (light<0.8) b+=8;
        return new Color(Math.clamp(r,0,255),Math.clamp(green,0,255),Math.clamp(b,0,255));
    }
    private void quad(double x,double y,double z,double ux,double uy,double uz,double vx,double vy,double vz,Color color) {
        int[] a={px(x,z),px(x+ux,z+uz),px(x+ux+vx,z+uz+vz),px(x+vx,z+vz)};
        int[] b={py(x,y,z),py(x+ux,y+uy,z+uz),py(x+ux+vx,y+uy+vy,z+uz+vz),py(x+vx,y+vy,z+vz)};
        g.setColor(color);
        g.fillPolygon(a,b,4);
        g.drawPolygon(a,b,4);
    }
    private void block(double x,double y,double z,double width,double height,int tone,double light,boolean left,boolean right,
                       boolean top,boolean grass) {
        double a=x-width/2,b=z-width/2;
        int dirt=grass?0x906044:tone;
        if (left) {
            quad(a,y,b+width,width,0,0,0,height,0,shade(dirt,.86*light));
            if (grass) quad(a,y+height*.75,b+width,width,0,0,0,height*.25,0,shade(tone,.88*light));
        }
        if (right) {
            quad(a+width,y,b,0,0,width,0,height,0,shade(dirt,.60*light));
            if (grass) quad(a+width,y+height*.75,b,0,0,width,0,height*.25,0,shade(tone,.64*light));
        }
        if (top) quad(a,y+height,b,width,0,0,0,0,width,shade(tone,1.07*light));
    }
    private double light(int x,int y,int z,String id) {
        if (id.equals("lantern") || id.contains("froglight")) return 1.3;
        double amount=1;
        for (int i=1;i<19;i++) {
            int a=x-(i*3+2)/5,b=z+(i+1)/3;
            if (!empty(a,y+i,b)) { amount*=.74;break; }
        }
        if (!empty(x-1,y+1,z)) amount*=.94;
        if (!empty(x,y+1,z-1)) amount*=.94;
        int seed=(x*734287^z*91243^y*352171)*31821;
        return amount*(.956+((seed>>>16)&15)*.0058);
    }

    private void tile(int x,int y,int z) {
        String id=id(x,y,z);
        if (id.isEmpty()) return;
        boolean small=small(id);
        boolean left=small || empty(x,y,z+1),right=small || empty(x+1,y,z),top=small || empty(x,y+1,z);
        if (!left && !right && !top) return;
        double light=light(x,y,z,id);
        int color=material(id);
        if (plant(id)) {
            block(x,y,z,0.18,0.45,0x5f8d4a,light,true,true,true,false);
            block(x,y+0.4,z,0.42,0.27,color,light,true,true,true,false);
        } else if (id.equals("lantern")) {
            block(x,y+0.15,z,.48,.62,color,light,true,true,true,false);
            block(x,y+.78,z,.55,.12,0x423135,light,true,true,true,false);
            block(x,y+.89,z,.16,.11,0x423135,light,true,true,true,false);
        } else if (cut && id.equals("stone_brick_stairs")) {
            block(x,y,z,1,.5,color,light,true,true,true,false);
            for (double d:new double[]{-.25,.25}) block(x-.25,y+.5,z+d,.5,.5,color,light,d>0,true,true,false);
        } else if (id.equals("iron_chain")) {
            block(x,y,z,.16,1,0x343748,light,true,true,true,false);
            block(x,y+.25,z,.25,.3,0x595763,light,true,true,true,false);
        } else if (id.equals("rail")) {
            for (double d:new double[]{-.27,.27}) {
                if (cut) {
                    quad(x+d-.07,y+.02,z-.5,.14,0,0,0,0,1,shade(0x774126,light));
                    quad(x-.5,y+.07,z+d-.06,1,0,0,0,0,.12,shade(0xe2c590,light));
                } else {
                    quad(x-.5,y+.02,z+d-.07,1,0,0,0,0,.14,shade(0x774126,light));
                    quad(x+d-.06,y+.07,z-.5,.12,0,0,0,0,1,shade(0xc0c4bf,light));
                }
            }
        } else if (id.equals("landlord:monument")) {
            block(x,y,z,1,.34,0x595d5f,light,true,true,true,false);
            block(x,y+.34,z,.71,.63,0x236f63,light,true,true,true,false);
            block(x,y+.97,z,.95,.16,0xf2b64e,light,true,true,true,false);
        } else if (id.equals("wheat")) {
            for (double dx : new double[]{-.22,.22}) for (double dz : new double[]{-.22,.22})
                block(x+dx,y,z+dz,.35,.72+dx*dz*2,color,light,true,true,true,false);
        } else if (id.equals("landlord:marker")) {
            block(x,y,z,.7,.42,0x58585a,light,true,true,true,false);
            block(x,y+.42,z,.25,.76,0x76432a,light,true,true,true,false);
            block(x,y+.75,z,.54,.32,0xe46432,light,true,true,true,false);
        } else {
            double height=id.endsWith("_slab")?.5:id.equals("snow")?.14:id.endsWith("_sign")?.6:1;
            double width=id.endsWith("_fence")?.32:id.endsWith("_sign")?.68:1;
            block(x,y,z,width,height,color,light,left,right,top,id.equals("grass_block"));
        }
    }

    /** Slice away the near wall along the actual rail centerline and look into the gallery. */
    void adit(Path path) throws IOException {
        Scene gallery=new Scene(11,-6,15,47);
        gallery.cut=true;
        int sign=id(0,-3,17).equals("rail")?1:-1;
        for (int z=0;z<=21;z++) for (int x=0;x<=11;x++) for (int y=-6;y<=15;y++) {
            String name=id(x,y,sign*z);
            if (!name.isEmpty()) gallery.put(z-11,y,4-x,name);
        }
        if (gallery.count("rail")!=8 || gallery.count("iron_chain")==0) throw new IOException("No gallery in the cut");
        gallery.draw(path);
    }

    private int floor(int x,int z) {
        for (int y=TOP;y>=BOTTOM;y--) {
            var block=id(x,y,z);
            if (!block.isEmpty() && !block.endsWith("_leaves") && !small(block)) return y+1;
        }
        return BOTTOM;
    }

    /** Sample exactly the same border as the in-game client, shown here in a single still. */
    void territory(Path path,int originX,int originZ) throws IOException {
        var country=new AtlasData.Country("青穗庄","",new Pos(originX,0,originZ),false,2,List.of(),List.of());
        for (var edge:Frontiers.outline(List.of(country))) for (int i=0;i<32;i++) {
            double x=edge.lightX(i)-originX-.5,z=edge.lightZ(i)-originZ-.5;
            double y=Math.max(floor(edge.columnX(i)-originX,edge.columnZ(i)-originZ),
                    floor(edge.neighborX(i)-originX,edge.neighborZ(i)-originZ));
            glow(new Light(x,y+.27,z,edge.tint(),.31));
            if ((i&7)==0) {
                glow(new Light(x,y+.86,z,edge.tint(),.22));
                glow(new Light(x,y+1.53,z,0xffffedac,.15));
            }
        }
        if (lights.values().stream().mapToInt(List::size).sum()!=640+80*2) throw new IOException("Incorrect 5x5 outline");
        draw(path);
    }
    private void glow(Light light) {
        int depth=(int)Math.round(light.x+light.y+light.z);
        lights.computeIfAbsent(depth,k->new ArrayList<>()).add(light);
    }
    private void drawLight(Light light) {
        int x=px(light.x,light.z),y=py(light.x,light.y,light.z),size=(int)Math.ceil(light.size*SCALE);
        for (int n=3;n>1;n--) {
            int r=n*size;
            g.setColor(new Color((light.tint&0xffffff)|(n==2?0x45000000:0x1b000000),true));
            g.fillOval(x-r,y-r,2*r,2*r);
        }
        g.setColor(new Color(light.tint));
        g.fillPolygon(new int[]{x,x+size,x,x-size},new int[]{y-size,y,y+size,y},4);
    }

    void draw(Path path) throws IOException {
        estate=count("landlord:monument")>0;
        // Show the entrance side of terrain-generated mines, where +Z may face uphill.
        if (id(0,-3,17).equals("rail")) {
            for (int y=BOTTOM;y<=TOP;y++) for (int x=-R;x<=R;x++) for (int z=-R;z<=R;z++) {
                int a=idx(x,y,z),b=idx(-x,y,-z);
                if (a>=b) continue;
                String tmp=blocks[a];blocks[a]=blocks[b];blocks[b]=tmp;
            }
        }
        BufferedImage frame=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);
        g=frame.createGraphics();
        g.setPaint(new GradientPaint(0,0,new Color(0x315354),W/2,H,new Color(0x0b1e28)));
        g.fillRect(0,0,W,H);
        g.setStroke(new BasicStroke(.65f));
        for (int sum=-2*R+BOTTOM;sum<=2*R+TOP;sum++) {
            for (int x=-R;x<=R;x++)
            for (int z=-R;z<=R;z++) {
                int y=sum-x-z;
                if (y>=BOTTOM && y<=TOP) tile(x,y,z);
            }
            for (Light light:lights.getOrDefault(sum,List.of())) drawLight(light);
        }
        g.dispose();
        ImageIO.write(frame,"png",path.toFile());
    }
}
