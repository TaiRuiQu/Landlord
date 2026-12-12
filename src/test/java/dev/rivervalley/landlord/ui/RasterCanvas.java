package dev.rivervalley.landlord.ui;

import java.awt.*;
import dev.rivervalley.landlord.core.Kind;
import dev.rivervalley.landlord.map.DeviceModel;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

/** Off-screen test painter. Vanilla game assets are never copied into previews. */
final class RasterCanvas implements Canvas, AutoCloseable {
    private static final String ROOT="src/main/resources/assets/landlord/textures/";
    private final Map<String,BufferedImage> files=new HashMap<>();
    private static final Map<String,BufferedImage> MODELS=new HashMap<>();
    private final BufferedImage output;
    private final Graphics2D g;
    private final int zoom;
    private boolean clipped;
    final int w,h;
    RasterCanvas(int width,int height,int zoom) {
        this.zoom=zoom;
        w=width; h=height;
        output=new BufferedImage(w*zoom,h*zoom,BufferedImage.TYPE_INT_RGB);
        g=output.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setFont(new Font("Microsoft YaHei",Font.PLAIN,9*zoom));
        clear();
    }
    void clear() {
        assertFalse(clipped);
        rect(0,0,w,h,0xff182c30);
    }
    int colorAt(int x,int y) { return output.getRGB(x*zoom+zoom/2,y*zoom+zoom/2); }
    @Override public void rect(int x,int y,int w,int h,int color) {
        if (w<=0 || h<=0) return;
        g.setColor(new Color(color,true));
        g.fillRect(x*zoom,y*zoom,w*zoom,h*zoom);
    }
    @Override public void text(String text,int x,int y,int color) {
        g.setColor(new Color(color,true));
        g.drawString(text,x*zoom,(y+8)*zoom);
    }
    @Override public int width(String text) {
        return (int)Math.round(g.getFontMetrics().getStringBounds(text,g).getWidth()/zoom);
    }
    @Override public void item(String id,int x,int y) {
        String key=id.replace("landlord:","");
        if (id.startsWith("landlord:") && Files.isRegularFile(Path.of(ROOT+"../models/block/"+key+".json"))) {
            var icon=MODELS.computeIfAbsent(key+zoom,k->{
                try { return new DeviceModel(Kind.valueOf(key.toUpperCase(Locale.ROOT)),16*zoom).image(); }
                catch (IOException e) { throw new UncheckedIOException(e); }
            });
            g.drawImage(icon,x*zoom,y*zoom,null);
        } else if (id.startsWith("landlord:") && Files.isRegularFile(Path.of(ROOT+"item/"+key+".png"))) {
            g.drawImage(file("item/"+key),x*zoom,y*zoom,16*zoom,16*zoom,null);
        } else {
            icon(switch (id) {
                case "chest","emerald" -> 6; case "gold_ingot" -> 9; case "filled_map","map" -> 1;
                case "writable_book","book","paper" -> 5; case "clock","compass" -> 12; case "goat_horn" -> 7;
                case "wheat","carrot","bread","wheat_seeds" -> 14; case "crafting_table" -> 3;
                case "raw_iron" -> 11; case "red_bed" -> 2;
                default -> id.endsWith("banner")?8:id.endsWith("spawn_egg")?7:10;
            },x,y);
        }
    }
    private BufferedImage file(String name) {
        return files.computeIfAbsent(name,k->{
            try { return ImageIO.read(new File(ROOT+k+".png")); }
            catch (IOException e) { throw new UncheckedIOException(e); }
        });
    }
    @Override public void image(String name,int x,int y,int w,int h,int u,int v,int sw,int sh,int tw,int th) {
        var img=file("gui/"+name);
        assertEquals(tw,img.getWidth());
        assertEquals(th,img.getHeight());
        assertTrue(u>=0 && v>=0 && u+sw<=tw && v+sh<=th);
        g.drawImage(img,x*zoom,y*zoom,(x+w)*zoom,(y+h)*zoom,u,v,u+sw,v+sh,null);
    }
    void drawTerrain(AtlasCamera camera,int[] pixels) {
        var b=camera.view;
        BufferedImage terrain=new BufferedImage(b.w(),b.h(),BufferedImage.TYPE_INT_ARGB);
        terrain.setRGB(0,0,b.w(),b.h(),pixels,0,b.w());
        g.drawImage(terrain,b.x()*zoom,b.y()*zoom,b.w()*zoom,b.h()*zoom,null);
    }
    @Override public void clip(int x,int y,int w,int h) {
        assertFalse(clipped);
        assertTrue(x>=0 && y>=0 && w>0 && h>0 && x+w<=this.w && y+h<=this.h);
        g.setClip(x*zoom,y*zoom,w*zoom,h*zoom);
        clipped=true;
    }
    @Override public void unclip() {
        assertTrue(clipped);
        g.setClip(null);
        clipped=false;
    }
    void export(String filename) throws IOException {
        assertFalse(clipped);
        Path folder=Files.createDirectories(Path.of("build/previews"));
        assertTrue(ImageIO.write(output,"png",folder.resolve(filename+".png").toFile()));
    }
    @Override public void close() {
        g.dispose();
        assertFalse(clipped);
    }
}
