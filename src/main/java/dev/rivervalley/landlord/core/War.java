package dev.rivervalley.landlord.core;

import java.util.*;
import static dev.rivervalley.landlord.core.CombatPort.Point;
import static dev.rivervalley.landlord.core.Rule.*;
import static dev.rivervalley.landlord.core.Goods.*;
import static dev.rivervalley.landlord.core.Time.*;

/** One exclusive reservation, followed by a 20 minute contest, followed by a separate Prize. */
public final class War {
    public enum Command {
        FOLLOW("跟随"), GUARD("驻守"), RALLY("集结"), RETREAT("撤回");
        public final String title;
        Command(String title) { this.title=title; }
    }
    public static final class Side {
        public UUID id;
        public List<String> stake = new ArrayList<>();
        public List<Unit> chosen = new ArrayList<>();
        public List<Fighter> units = new ArrayList<>();
        public int fee, held, hp = 30, respawn;
        public long disconnected, hitAt = -1;
        public boolean reconnectUsed, cease;
        public transient int orderTick=-10;
        public Command command = Command.FOLLOW;
        public Point base, anchor, last;
        public Side() {}
        Side(UUID id) { this.id = id; }
    }

    public static final class Fighter {
        public UUID id = UUID.randomUUID();
        public Unit type;
        public Point pos;
        public int hp, cooldown, fuse;
        public boolean withdrawn;
        public Fighter() {}
        Fighter(Unit type, Point pos) {
            this.type = type;
            hp = type.hp;
            this.pos = pos;
        }
        public boolean live() { return hp>0 && !withdrawn; }
    }

    public int id, mine, elapsed; // mine==0 for border
    public Pos target, center;
    public Side a,b;
    public long starts;
    public boolean active, deferred, resolved;

    public boolean involves(UUID id) { return a.id.equals(id) || (b!=null && b.id.equals(id)); }
    public Side side(UUID id) {
        require(involves(id),"不在本场名单中");
        return a.id.equals(id) ? a : b;
    }
    public Side enemy(Side own) { return own == a ? b : a; }
    public boolean frozen() { return active && (a.disconnected>0 || b.disconnected>0); }
    public String label(Season s) { return mine == 0 ? "边境 " + target.chunk().label() : s.mine(mine).name; }
    public int limit() { return b==null ? 0 : Math.min(a.stake.size(),b.stake.size()); }

    private static void available(Season s, Realm actor, Realm other) {
        require(s.war(actor.owner)==null,"已有一场待战或正在进行的争夺");
        if (other == null) return;
        require(actor!=other && !actor.allies.contains(other.owner),"不能挑战自己或盟友");
        require(actor.peace.getOrDefault(other.owner,0L)<=s.now,"双方仍处于停战期");
    }

    private static War reserve(Season s, CombatPort w, Realm actor, Realm defender, int mine, Pos target) {
        War war = new War();
        war.target = target;
        war.mine = mine;
        war.starts = s.now + 15*MINUTE;
        require(war.starts < s.end,"本季剩余时间不足");
        war.a = new Side(actor.owner);
        if (defender!=null) war.b = new Side(defender.owner);
        war.center = war.chooseCenter(s,w);
        actor.spend(w,cost(SUPPLY,mine == 0 ? 2 : 1));
        war.id = s.nextWar++;
        s.wars.put(war.id,war);
        return war;
    }

    /** The fallback area keeps ownership of the original target unchanged. */
    private Pos chooseCenter(Season s, CombatPort w) {
        if (clear(s,w,target)) {
            Pos surface=w.surface(target);
            return Math.abs(surface.y()-target.y())<=4?target:surface;
        }
        for (int ring=1; ring<=12; ++ring) {
            for (int dx=-ring; dx<=ring; ++dx) for (int dz=-ring; dz<=ring; ++dz) {
                if (Math.max(Math.abs(dx),Math.abs(dz))!=ring) continue;
                Pos p = target.chunk().offset(dx,dz).center(target.y());
                if (clear(s,w,p)) return w.surface(p);
            }
        }
        throw new Rule("附近没有可用的公共争夺场");
    }

    private boolean clear(Season s, CombatPort world, Pos p) {
        for (War war : s.wars.values()) if (war.center.flat2(p) <= 64L*64) return false;
        for (int x=-3;x<=3;x++) for (int z=-3;z<=3;z++) {
            Pos.Chunk c = p.chunk().offset(x,z);
            if (!Season.touches(c,p,32)) continue;
            if (!world.withinBorder(c) || s.spawn.chunk().distance(c)<=1) return false;
            Realm owner = s.claims.get(c);
            if (owner!=null && (owner.capital(c) || !involves(owner.owner))) return false;
        }
        return true;
    }

    public static War mine(Season s, CombatPort w, Realm r, int mineId) {
        s.open();
        Mine site = s.mine(mineId);
        require(!site.unavailable,"世界边界内暂未找到适合的矿场地形");
        require(r.find(Kind.CAMP)!=null && r.has(Tech.T03),"请先建造集结营");
        require(site.holder == null && s.holding(r.owner)==null,"该矿场或本国已有开采权");
        for (War war : s.wars.values()) {
            if (war.mine != mineId) continue;
            require(!war.active && war.b==null && s.now<war.starts,"应战席已满或公示结束");
            Realm other = s.realm(war.a.id);
            available(s,r,other);
            r.spend(w,cost(SUPPLY,1));
            war.b = new Side(r.owner);
            w.tell(other.owner,r.name+"已应战 · "+site.name);
            return war;
        }
        available(s,r,null);
        War war = reserve(s,w,r,null,mineId,site.post);
        for (Realm peer : s.realms.values()) if (peer!=r)
            w.tell(peer.owner,r.name+"申请"+site.name+" · 15 分钟内可在集结营应战");
        return war;
    }

    public static War border(Season s, CombatPort w, Realm r, Realm defender, Pos.Chunk c) {
        s.open();
        require(s.late(),"末月才开放边境战");
        require(r.find(Kind.CAMP)!=null,"需要集结营");
        available(s,r,defender);
        available(s,defender,r);
        require(defender.online,"守方不在线");
        require(s.now>=Math.max(r.founded,defender.founded)+3L*DAY,"双方建国须满 72 小时");
        require(s.now>=Math.max(r.truceUntil,defender.truceUntil),"有一方仍在边境保护期");
        Pos post = check(defender.land.get(c),"请选择守方界桩");
        require(!s.locked(c) && Land.exposed(s,c) && !defender.disabled(post,s.now),"目标不是可争夺的外圈界桩");
        War war = reserve(s,w,r,defender,0,post);
        w.tell(defender.owner,r.name+"已宣战 · "+c.label()+" · 15 分钟后开战，可在国碑改期一次");
        return war;
    }

    public void delay(Season s, CombatPort w, UUID who, long when) {
        require(mine==0 && b.id.equals(who) && !deferred && !active && s.now<starts,"无法改期");
        require(when>starts && when % HOUR==0 && when<=s.now+DAY && when<s.end,"请选择未来 24 小时内更晚的整点");
        starts = when;
        deferred = true;
        w.tell(a.id,"边境战已改期 · 距开战 " + duration(when-s.now));
    }

    public void deposit(Season s, CombatPort w, Realm r, String item) {
        Side side = side(r.owner);
        require(!active && !resolved && s.now<starts,"准备期已结束");
        require(SUPPLY.equals(item) || PARTS.equals(item),"押金只接受整箱物资");
        require(side.stake.size()<2,"每方最多两箱");
        r.spend(w,cost(item,1));
        side.stake.add(item);
    }

    public void clearStake(Season s, Realm r) {
        require(!active && !resolved && s.now<starts,"准备期已结束");
        refundStake(r,side(r.owner),0);
    }

    private static void refundStake(Realm r, Side side, int keep) {
        while (side.stake.size()>keep) r.deposit(side.stake.removeLast(),1);
    }

    public void deploy(Season s, CombatPort w, Realm r) {
        require(!active && !resolved && s.now<starts,"准备期已结束");
        Side side = side(r.owner);
        int points = Unit.sizeOf(r.squad);
        require(points<=6,"超出单场编制");
        List<Unit> stock = new ArrayList<>(r.troops);
        for (Unit unit : r.squad) require(stock.remove(unit),"可用部队不足");
        int price = (points+2)/3;
        if (price>side.fee) r.spend(w,cost(SUPPLY,price-side.fee));
        else r.deposit(SUPPLY,side.fee-price);
        side.fee = price;
        side.chosen = new ArrayList<>(r.squad);
    }

    private void begin(Season s, CombatPort w) {
        if (b == null) {
            s.mine(mine).lease(s.realm(a.id),s.now);
            w.tell(a.id,"无人应战，获得 72 小时开采权，不计战分");
            cleanup(s,w,true);
            return;
        }
        boolean presentA=s.realm(a.id).online && w.ready(a.id);
        boolean presentB=s.realm(b.id).online && w.ready(b.id);
        if (!presentA && !presentB) { cleanup(s,w,true); return; }
        if (!presentA || !presentB) {
            resolve(s,w,presentA ? a : b,"对方缺席");
            return;
        }
        int limit = limit();
        for (Side t : List.of(a,b)) {
            refundStake(s.realm(t.id),t,limit);
            t.base = Point.at(w.surface(center.add(t==a ? -18 : 18,0,0)));
            t.last = t.anchor = t.base;
            for (Unit u : t.chosen) {
                int i=t.units.size();
                double offset=(i/2+1)*(i%2==0?1.35:-1.35);
                Point spot=w.step(t.base,new Point(t.base.x(),t.base.y(),t.base.z()+offset),1);
                t.units.add(new Fighter(u,spot));
            }
        }
        active = true;
        w.enter(this);
    }

    public void cease(Season s, CombatPort w, UUID who) {
        Side side = side(who);
        require(b!=null,"尚无对手");
        side.cease = !side.cease;
        if (a.cease && b.cease) resolve(s,w,null,"协议停战");
        else w.tell(enemy(side).id,side.cease ? "对方提议停战，可在战况页同意" : "对方撤回停战提议");
    }

    public void surrender(Season s, CombatPort w, UUID who) {
        Side losing = side(who);
        require(b!=null,"尚无对手");
        resolve(s,w,enemy(losing),"对方认输",true);
    }

    public void disconnect(Season s, CombatPort w, UUID who) {
        if (!active || resolved) return;
        Side t = side(who);
        if (t.disconnected != 0) return;
        if (t.reconnectUsed) { resolve(s,w,enemy(t),"再次断线"); return; }
        t.disconnected = s.now+120;
        t.reconnectUsed = true;
        w.tell(enemy(t).id,"对方断线 · 已冻结，最多等待 120 秒");
    }

    public void resume(Season s, CombatPort w, UUID who) {
        if (!active || resolved) return;
        Side t = side(who);
        if (t.disconnected!=0 && s.now < t.disconnected) {
            t.disconnected = 0;
            w.moveLord(who,t.last);
        }
    }

    public void tick(Season s, CombatPort w) {
        if (resolved) return;
        if (!active) {
            if (s.now>=starts) begin(s,w);
            return;
        }
        for (Side t : List.of(a,b)) {
            if (t.disconnected!=0 && s.now>=t.disconnected) { resolve(s,w,enemy(t),"重连超时"); return; }
            if (!s.realm(t.id).online) disconnect(s,w,t.id);
            if (resolved) return;
        }
        if (frozen()) { w.refreshBattle(this); return; }
        elapsed++;
        Combat.tick(this,w);
        if (a.held>=600 || b.held>=600 || elapsed>=1200) {
            resolve(s,w,a.held==b.held ? null : a.held>b.held ? a : b,"据点结算");
        } else w.refreshBattle(this);
    }

    public void interrupt(Season s, CombatPort w) {
        if (resolved) return;
        for (Side t : sides()) {
            Realm r = s.realm(t.id);
            r.log(s.now,"争夺中断 · 不计胜负，撤销本场出战");
        }
        cleanup(s,w,true);
    }

    private List<Side> sides() { return b==null ? List.of(a) : List.of(a,b); }

    private void resolve(Season s, CombatPort w, Side winner, String reason) {
        resolve(s,w,winner,reason,false);
    }

    private void resolve(Season s, CombatPort w, Side winner, String reason, boolean surrender) {
        if (resolved) return;
        Realm ra=s.realm(a.id), rb=s.realm(b.id);
        s.protect(ra,rb,s.now+3L*DAY);
        for (Side t : sides()) {
            Realm r=s.realm(t.id);
            r.truceUntil=s.now+DAY;
            r.warPenalty=Math.min(6,r.warPenalty+2);
            for (Fighter f : t.units) if (f.hp<=0) r.troops.remove(f.type);
            r.squad.clear();
            String result=winner==null ? "平局或停战" : winner==t ? "胜利" : "失利";
            String why=winner!=null && t!=winner ? reason.replace("对方","本方") : reason;
            String msg = label(s)+" · "+result+" · "+why+" · 控制 "+t.held+" 秒";
            r.log(s.now,msg);
            if (active) r.ledger.battle(s,r,this,t,result,surrender && winner!=t);
            w.tell(t.id,msg);
        }
        if (winner!=null) {
            Realm victorious=s.realm(winner.id);
            if (mine!=0) s.mine(mine).lease(victorious,s.now);
            else {
                if (winner==a) rb.suspended.put(target.chunk(),s.now+DAY);
                if (winner.held>=300) victorious.deposit(PARTS,2);
            }
            victorious.merit.win(s.day(),s.late(),winner.held);
            w.cue(winner.id,Cue.BANNER);
            Side loser = enemy(winner);
            refundStake(s.realm(loser.id),loser,limit());
            Prize prize = new Prize(id,winner.id,loser.id,winner.held,loser.stake,s.now);
            loser.stake.clear();
            if (!prize.offered.isEmpty()) {
                var first=s.realm(loser.id).ledger.firstBattle;
                if (first!=null && first.war==id) first.pending=prize.count>0;
                s.prizes.add(prize);
                prize.settle(s);
                if (prize.count>0) w.tell(winner.id,"请在 60 秒内选择赔款，逾期按公示顺序领取");
            }
        }
        cleanup(s,w,!active);
    }

    private void cleanup(Season s, CombatPort w, boolean returnFees) {
        resolved=true;
        s.wars.remove(id);
        for (Side t : sides()) {
            Realm r = s.realm(t.id);
            refundStake(r,t,0);
            if (returnFees) r.deposit(SUPPLY,t.fee);
            r.ledger.recovery(r,w,s.now);
        }
        if (active) w.leave(this);
        active=false;
    }
}
