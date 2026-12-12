package dev.rivervalley.landlord.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.rivervalley.landlord.ui.AtlasLayout;
import net.minecraft.client.input.MouseButtonEvent;
import static dev.rivervalley.landlord.ui.AtlasLayout.*;

/** Shared 26.3 input mapping. Dragging the map, including an icon or label, can never place a pin. */
public final class Pointer {
    private Pointer() {}
    public static boolean primary(MouseButtonEvent e) { return e.button()==InputConstants.MOUSE_BUTTON_LEFT; }
    public static boolean secondary(MouseButtonEvent e) { return e.button()==InputConstants.MOUSE_BUTTON_RIGHT; }

    public static final class MapDrag {
        private boolean held;
        private double x,y;
        public boolean held() { return held; }

        public Action press(AtlasLayout map,MouseButtonEvent event) {
            x=event.x();
            y=event.y();
            held=false;
            var hit=map.hit(x,y);
            boolean inside=map.camera.view.contains(x,y);
            if (secondary(event)) {
                if (hit!=null && hit.pos()!=null) return new Action(Tool.PIN,hit.pos());
                if (inside && hit==null) return new Action(Tool.PIN,map.camera.pick(x,y));
                return null;
            }
            if (!primary(event)) return null;
            if (hit!=null && (hit.tool()!=Tool.PIN || hit.pos()==null)) return hit;
            held=inside;
            return null;
        }

        public boolean move(AtlasLayout map,MouseButtonEvent event) {
            if (!held || !primary(event)) return false;
            map.camera.pan(event.x()-x,event.y()-y);
            x=event.x(); y=event.y();
            return true;
        }

        public boolean release(AtlasLayout map,MouseButtonEvent event) {
            if (!move(map,event)) return false;
            held=false;
            return true;
        }
    }
}
