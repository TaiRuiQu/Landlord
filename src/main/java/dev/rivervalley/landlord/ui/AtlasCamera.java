package dev.rivervalley.landlord.ui;

import dev.rivervalley.landlord.core.Pos;
import dev.rivervalley.landlord.ui.Skin.Rect;

/** Orthographic north-up projection. A zoom step leaves the block under the cursor fixed. */
public final class AtlasCamera {
    public double x,z,scale=0.5;
    public Rect view=new Rect(0,0,1,1);
    public int sx(double wx) { return (int)Math.round(view.x()+view.w()/2.0+(wx-x)*scale); }
    public int sy(double wz) { return (int)Math.round(view.y()+view.h()/2.0+(wz-z)*scale); }
    public double wx(double screenX) { return x+(screenX-view.x()-view.w()/2.0)/scale; }
    public double wz(double screenY) { return z+(screenY-view.y()-view.h()/2.0)/scale; }
    public Pos pick(double screenX,double screenY) {
        return new Pos(block(wx(screenX)),0,block(wz(screenY)));
    }
    private static int block(double coord) { return Math.clamp((int)Math.floor(coord),-29_999_984,29_999_984); }
    public void center(Pos pos) { x=pos.x()+0.5; z=pos.z()+0.5; }
    public void pan(double dx,double dy) {
        x=Math.clamp(x-dx/scale,-29_999_984,29_999_984);
        z=Math.clamp(z-dy/scale,-29_999_984,29_999_984);
    }
    public void zoom(double mx,double my,double steps) {
        double beforeX=wx(mx),beforeZ=wz(my);
        scale=Math.clamp(scale*Math.pow(1.5,steps),minimum(),24.0);
        x+=beforeX-wx(mx);
        z+=beforeZ-wz(my);
        pan(0,0);
    }
    public double minimum() { return Math.max(0.000001,Math.max(view.w(),view.h())/1_000_000_000.0); }
}
