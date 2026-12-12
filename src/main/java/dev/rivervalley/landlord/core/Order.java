package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Time.*;

/** Back chest -> sealed per-order escrow -> partner's selected front/side chest. */
public final class Order {
    public static final class Leg {
        public UUID owner;
        public String item;
        public int count, route;
        public boolean confirmed, sealed;

        public Leg() {}
        public Leg(UUID owner, String item, int count) {
            this.owner = owner;
            this.item = item;
            this.count = count;
        }
        public String label() { return Goods.label(item)+"×"+count; }
        private Stock input(Season s, WorldPort w) {
            Realm r = s.realm(owner);
            Machine market = r.find(Kind.MARKET);
            return market == null || r.disabled(market.pos,s.now) || !r.owns(market.back().chunk()) ? null : w.stock(market.back());
        }
        private Stock output(Season s, WorldPort w) {
            Realm r = s.realm(owner);
            Machine market = r.find(Kind.MARKET);
            if (market == null || r.disabled(market.pos,s.now)) return null;
            Pos p = market.output(r.has(Tech.E03) ? route : 0);
            return r.owns(p.chunk()) ? w.stock(p) : null;
        }
        private boolean seal(Season s, WorldPort w) {
            if (sealed || count == 0) return true;
            Stock src = input(s,w);
            if (src == null || !src.pay(cost(item,count),s.realm(owner).reserve(src,w))) return false;
            sealed = true;
            return true;
        }
        private void refund(Season s, WorldPort w) {
            if (!sealed) return;
            Stock src = input(s,w);
            if (src==null || !src.add(item,count)) s.realm(owner).deposit(item,count);
            sealed = false;
        }
        boolean needed(Season s, WorldPort w) {
            if (sealed || count == 0) return false;
            Stock src = input(s,w);
            if (src == null) return false;
            int floor = BREAD.equals(item) ? s.realm(owner).reserve(src,w) : 0;
            return src.count(item) < count + floor;
        }
    }

    public int id, total, delivered;
    public long expires, next;
    public Leg a,b;
    public boolean periodic;
    public String status = "等待双方确认";

    public static Order open(Season s, Realm from, Realm to, String give, int n, String want, int m,
                             int batches, int days, boolean auto) {
        s.open();
        require(from!=to && n>0 && n<=1728 && m>=0 && m<=1728 && batches>=1 && batches<=90
                && days>=1 && days<=93,"订单数量、批次或天数超出范围");
        require(allowed(give) && allowed(want),"仅支持普通、无自定义数据的实物");
        for (Realm r : List.of(from,to)) {
            require(r.find(Kind.MARKET)!=null,r.name + "还没有贸易站");
            require(!auto || r.has(Tech.E02),"双方均需定期交货能力");
            require(s.orders.values().stream().filter(o->o.involves(r.owner)).count()<r.orderCap(),
                    r.name+"的订单已满");
        }
        Order o = new Order();
        o.a = new Leg(from.owner,give,n);
        o.b = new Leg(to.owner,want,m);
        o.total = batches;
        o.id = s.nextOrder++;
        o.expires = Math.min(s.end,s.now + (long)days*DAY);
        o.periodic = auto;
        o.next = s.now;
        s.orders.put(o.id,o);
        return o;
    }

    private static boolean allowed(String item) {
        return item != null && (item.matches("[a-z0-9_]{1,64}") || SUPPLY.equals(item) || PARTS.equals(item));
    }

    public boolean involves(UUID who) { return a.owner.equals(who) || b.owner.equals(who); }
    public Leg side(UUID id) {
        require(involves(id),"无权查看该订单");
        return id.equals(a.owner) ? a : b;
    }
    public Leg other(UUID id) { return side(id)==a ? b : a; }
    public boolean needs(Season s, WorldPort w, UUID id) { return side(id).needed(s,w); }

    public void cancel(Season s, WorldPort w, String why) {
        if (s.orders.remove(id)==null) return;
        for (Leg leg : List.of(a,b)) {
            leg.refund(s,w);
            String msg = "订单 #" + id + " " + why + " · 已交 " + delivered + "/" + total;
            s.realm(leg.owner).log(s.now,msg);
            w.tell(leg.owner,msg);
        }
    }

    public void tick(Season s, WorldPort w) {
        if (s.orders.get(id)!=this) return;
        if (s.now >= expires) { cancel(s,w,"到期"); return; }
        Realm left = s.realm(a.owner), right = s.realm(b.owner);
        if (periodic && (!left.has(Tech.E02) || !right.has(Tech.E02))) {
            periodic = a.confirmed = b.confirmed = false;
            next = s.now;
            status = "借用已到期，请逐批重新确认";
        }
        if (s.now < next) { status = "下批还需 " + duration(next-s.now); return; }
        boolean readyA = a.confirmed && a.seal(s,w);
        boolean readyB = b.confirmed && b.seal(s,w);
        if (!a.confirmed || !b.confirmed) {
            status = "等待" + (!a.confirmed ? left.name : right.name) + "确认";
            return;
        }
        if (!readyA || !readyB) {
            status = (!readyA ? left.name : right.name) + "缺货或贸易站停用";
            return;
        }
        Stock.Transaction swap = new Stock.Transaction();
        for (Leg leg : List.of(a,b)) {
            Leg receiver = other(leg.owner);
            Stock out = receiver.output(s,w);
            if (leg.count > 0 && (out == null || !swap.edit(out).add(leg.item,leg.count))) {
                status = s.realm(receiver.owner).name + "的收货箱缺失或已满";
                return;
            }
        }
        swap.commit();
        a.sealed = b.sealed = false;
        ++delivered;
        w.cue(left.owner,Cue.TRADE);
        w.cue(right.owner,Cue.TRADE);
        if (a.count > 0 && b.count > 0 && ((SUPPLY.equals(a.item) && PARTS.equals(b.item))
                || (PARTS.equals(a.item) && SUPPLY.equals(b.item)))) {
            left.merit.trade(right.owner,s.day());
            right.merit.trade(left.owner,s.day());
        }
        if (delivered >= total) { cancel(s,w,"完成"); return; }
        next = periodic ? s.now + DAY : s.now;
        a.confirmed = b.confirmed = periodic;
        status = periodic ? "已交割，等待下个交货日" : "本批交割完成，请确认下一批";
    }
}
