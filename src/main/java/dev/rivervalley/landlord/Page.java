package dev.rivervalley.landlord;

import dev.rivervalley.landlord.ui.Blueprint;
import dev.rivervalley.landlord.core.Tech;
import dev.rivervalley.landlord.core.Pos;
import java.util.*;

/** Only presentation data is sent to the client. Action references expire after one use. */
public final class Page {
    public long revision,replyTo;
    public boolean live,passive,committed;
    public String route, title, strap, nation, time;
    public String message="";
    public int selected, back=-1, page, count=1, prev=-1, next=-1;
    public List<Tab> tabs=new ArrayList<>();
    public List<Card> cards=new ArrayList<>();
    public Tree tree;
    public record Tree(List<Node> topics,List<Button> controls,String current) {}
    public record Node(Tech tech,int action,int percent,int position,boolean known,boolean gift,boolean borrowed,boolean active) {}
    public record Tab(String icon, String text, int action) {}
    public record Button(int action, String text, String prompt, String initial, String warning, Pos focus) {
        public Button(int action,String text,String prompt,String initial,String warning) {
            this(action,text,prompt,initial,warning,null);
        }
    }
    public record Card(String icon, String title, String detail, int fill, String badge, List<Button> buttons, Blueprint diagram) {
        public Card(String icon,String title,String detail,int fill,String badge,List<Button> buttons) {
            this(icon,title,detail,fill,badge,buttons,null);
        }
    }
}
