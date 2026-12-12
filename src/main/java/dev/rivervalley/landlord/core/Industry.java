package dev.rivervalley.landlord.core;

import java.util.*;

import static dev.rivervalley.landlord.core.Time.*;
import static dev.rivervalley.landlord.core.Rule.*;

/** Plans at the start of an interval. Nothing produced during it is an input to that same interval. */
final class Industry {
    private record Running(Machine machine, Resident person, Job job) {}
    private final List<Running> running = new ArrayList<>();
    private final List<Machine> fields = new ArrayList<>();
    private final Realm r;
    private final Season s;
    private final WorldPort world;
    private final Power grid;
    private final int rate;
    private final boolean growing;
    private long deadline;

    Industry(Season s, WorldPort w, Realm r) {
        this.r = r;
        this.world = w;
        this.s = s;
        rate = r.online ? 3 : 1;
        r.ledger.recovery(r,w,s.now);
        r.beds.removeIf(p -> !w.bed(p));
        if (r.manual > 0 && (!r.online || !r.machines.containsKey(r.manual)
                || !w.nearby(r.owner,r.machine(r.manual).pos))) r.manual = 0;
        growing = Population.canGrow(r,w);
        deadline = Population.next(r,s.now,rate,growing);
        r.suspended.values().removeIf(until -> until <= s.now);
        for (long until : r.suspended.values()) deadline = Math.min(deadline,until);
        grid = new Power(r,w,s.now);
        List<Machine> sorted = new ArrayList<>(r.machines.values());
        sorted.sort(Comparator.comparingInt((Machine m)-> m.priority).thenComparingInt(m->m.id));
        for (Machine m : sorted) {
            m.activity=Ledger.State.PAUSED;
            if (r.disabled(m.pos,s.now)) continue;
            if (m.kind==Kind.FARM || m.kind==Kind.FORESTER) {
                if (m.area().stream().anyMatch(p->r.disabled(p,s.now))) { m.idle("田地位于停产区"); continue; }
                fields.add(m);
                boundary(Fields.growth(m,w));
            }
            if (m.paused || !m.kind.consumer()) continue;
            m.activity=Ledger.State.STANDBY;
            Resident person = r.worker(m.id);
            try {
                if (m.order>0) {
                    Order o = s.orders.get(m.order);
                    require(o != null && o.involves(r.owner),"关联订单已结束，请解除联动");
                    require(o.needs(s,w,r.owner),"订单库存已满足或贸易站缺箱");
                }
                Job queued=m.kind==Kind.CAMP || m.kind==Kind.LAB ? Operations.plan(s,w,r,m) : null;
                if (m.kind.staffed && person==null && m.id!=r.manual) {
                    m.activity=Ledger.State.VACANT;
                    m.idle("空岗 · 请指派居民或亲自代班");
                    continue;
                }
                Job job = queued==null ? Operations.plan(s,w,r,m) : queued;
                if (!job.key().equals(m.task)) {
                    m.resetBatch();
                    m.task = job.key();
                }
                m.duration = job.duration(person);
                if (!grid.supply(m,job.power())) {
                    m.activity=Ledger.State.UNPOWERED;
                    continue;
                }
                m.activity=Ledger.State.RUNNING;
                running.add(new Running(m,person,job));
                boundary(m.duration-m.progress);
            } catch (Rule blocked) {
                m.idle(blocked.getMessage());
            }
        }
        boundary(grid.remaining());
    }

    private void boundary(long work) {
        deadline = Math.min(deadline,s.now + secondsFor(work,rate));
    }

    long next() { return deadline; }

    void finish(long seconds) {
        long work = seconds * rate;
        r.work += work;
        for (Machine m : r.machines.values()) if (m.kind.consumer()) r.ledger.measure(m,m.activity,seconds);
        grid.advance(work);
        for (Machine m : fields) m.elapsed += work;
        for (Running run : running) {
            Machine m = run.machine;
            if (m.kind == Kind.LAB) {
                Tech subject=Tech.valueOf(run.job.key());
                r.research(subject,work,s.now);
                if (r.knows(subject)) {
                    world.tell(r.owner,"研究完成 · "+subject.name()+" "+subject.title);
                    world.cue(r.owner,Cue.STUDY);
                }
                m.progress = 0;
                continue;
            }
            m.progress += work;
            if (m.progress < m.duration) continue;
            try {
                Job check = Operations.plan(s,world,r,m);
                require(check.key().equals(run.job.key()),"作业目标已改变，正在重新检查");
                check.finish().run();
                m.progress -= m.duration;
                m.batches++;
                if (run.person != null) run.person.train(run.job.role());
            } catch (Rule blocked) {
                m.idle(blocked.getMessage());
                m.progress = Math.min(m.progress,m.duration);
            }
        }
        r.ledger.production(r,s.now);
        for (Machine m : fields) Fields.grow(m,world);
        Population.advance(r,world,s.now,work,growing);
    }
}
