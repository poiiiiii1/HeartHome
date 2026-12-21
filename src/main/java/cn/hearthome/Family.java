package cn.hearthome;

import java.util.*;

final class Family {
    enum Sex { MALE, FEMALE }
    enum Kind { MARRY, ADOPT, INTIMATE }
    record Rules(boolean opposite, boolean change, int limit, long cooldownMs, boolean affairs, int historyLimit, int regenPerDay) {}
    record Keepsakes(int water,String watered,List<String> inbox) {
        Keepsakes { inbox=List.copyOf(inbox); }
        Keepsakes withTree(int amount,String date) { return new Keepsakes(amount,date,inbox); }
    }
    enum Relation { COUPLE, SINGLE, AFFAIR, GUEST }
    record Entry(UUID other,long time,Relation relation,boolean release) {
        Entry {
            Objects.requireNonNull(other);
            Objects.requireNonNull(relation);
            if (time<=0) throw new IllegalArgumentException("Invalid history date");
        }
        String encode() { return other+"|"+time+"|"+relation+"|"+(release?1:0); }
        static Entry read(String raw) {
            String[] p=raw.split("[|]",-1);
            if (p.length!=4 || !(p[3].equals("0") || p[3].equals("1"))) throw new IllegalArgumentException("Invalid history entry");
            return new Entry(UUID.fromString(p[0]),Long.parseLong(p[1]),Relation.valueOf(p[2]),p[3].equals("1"));
        }
    }
    record Diary(int affairs, int total, boolean broadcast, List<Entry> entries) {
        static final Diary NONE=new Diary(0,0,false,List.of());
        Diary { entries=List.copyOf(entries); }
        Diary reset() { return new Diary(0,total,broadcast,entries); }
        Diary sound(boolean value) { return new Diary(affairs,total,value,entries); }
        Diary add(Entry entry,int limit) {
            var recent=new ArrayList<Entry>();
            recent.add(entry);
            recent.addAll(entries.subList(0,Math.min(limit-1,entries.size())));
            return new Diary(entry.relation()==Relation.AFFAIR?Math.incrementExact(affairs):affairs,
                    Math.incrementExact(total),broadcast,recent);
        }
        String encoded() { return String.join("\n",entries.stream().map(Entry::encode).toList()); }
    }
    record Vitals(long spentAt,long fullAt,long weakUntil,int kills,int deaths) {
        static final long DAY=24000;
        static final Vitals FRESH=new Vitals(0,0,0,0,0);
        Vitals {
            if (spentAt<0 || fullAt<spentAt || fullAt-spentAt>DAY*100 || weakUntil<0 || kills<0 || deaths<0)
                throw new IllegalArgumentException("Invalid participant data");
        }
        int semen(long tick) {
            if (tick>=fullAt || fullAt==spentAt) return 100;
            if (tick<=spentAt) return 0;
            return (int)((tick-spentAt)*100/(fullAt-spentAt));
        }
        Vitals consume(long tick,int rate) {
            check(semen(tick)==100,"not-full");
            long refill=(DAY*100+rate-1)/rate;
            return new Vitals(tick,Math.addExact(tick,refill),weakUntil,kills,deaths);
        }
        Vitals recoverAfter(long tick) {
            return new Vitals(spentAt,fullAt,Math.addExact(tick,DAY),kills,deaths);
        }
        int weakness(long tick) { return (int)Math.min(DAY,Math.max(0,weakUntil-tick)); }
        Vitals fatal(boolean male) {
            return new Vitals(spentAt,fullAt,weakUntil,male?Math.incrementExact(kills):kills,
                    male?deaths:Math.incrementExact(deaths));
        }
    }
    record BirthState(UUID father,UUID childId,long dueAt,Sex childSex,boolean contraceptive) {
        static final BirthState NONE=new BirthState(null,null,0,null,false);
        BirthState {
            if (dueAt<0 || (dueAt==0)!=(father==null) || (dueAt==0)!=(childId==null) || (dueAt==0)!=(childSex==null))
                throw new IllegalArgumentException("Invalid pregnancy state");
        }
        boolean pregnant() { return dueAt>0; }
        BirthState protect() { return new BirthState(null,null,0,null,true); }
        BirthState unprotect() { return new BirthState(father,childId,dueAt,childSex,false); }
        BirthState conceive(UUID parent,UUID child,long due,Sex sex) { return new BirthState(parent,child,due,sex,false); }
        BirthState delivered() { return new BirthState(null,null,0,null,false); }
    }
    record Person(String name, Sex sex, UUID spouse, long since, UUID first, UUID second, int times, long last, Keepsakes extras, Diary diary, Vitals vitals, BirthState birth) {
        boolean child() { return first != null; }
        boolean free() { return spouse == null && !child(); }
        boolean parent(UUID x) { return x != null && (x.equals(first) || x.equals(second)); }
        Person single() { return single(name,sex).with(extras.withTree(0,extras.watered())).withDiary(diary.reset()).withVitals(vitals).withBirth(birth); }
        static Person single(String name, Sex sex) { return new Person(name,sex,null,0,null,null,0,0,new Keepsakes(0,"",List.of()),Diary.NONE,Vitals.FRESH,BirthState.NONE); }
        Person married(UUID other, long date) { return new Person(name,sex,other,date,null,null,0,0,extras,diary.reset(),vitals,birth); }
        Person joined(UUID a, UUID b) { return new Person(name,sex,null,0,a,b,0,0,extras,diary.reset(),vitals,birth); }
        Person finished(long now) { return new Person(name,sex,spouse,since,null,null,Math.addExact(times,1),now,extras,diary,vitals,birth); }
        Person named(String value) { return new Person(value,sex,spouse,since,first,second,times,last,extras,diary,vitals,birth); }
        Person with(Keepsakes value) { return new Person(name,sex,spouse,since,first,second,times,last,value,diary,vitals,birth); }
        Person withDiary(Diary value) { return new Person(name,sex,spouse,since,first,second,times,last,extras,value,vitals,birth); }
        Person withVitals(Vitals value) { return new Person(name,sex,spouse,since,first,second,times,last,extras,diary,value,birth); }
        Person withBirth(BirthState value) { return new Person(name,sex,spouse,since,first,second,times,last,extras,diary,vitals,value); }
        long cooldown(Rules rules,long now) {
            long recent=diary.entries().isEmpty()?last:Math.max(last,diary.entries().getFirst().time());
            return recent==0?0:Math.max(0,(rules.cooldownMs()-(now-recent)+999)/1000);
        }
        Relation relation(UUID other,Person partner) {
            if (other.equals(spouse)) return Relation.COUPLE;
            if (spouse!=null) return Relation.AFFAIR;
            return partner.spouse()==null?Relation.SINGLE:Relation.GUEST;
        }
    }
    static final class Rejected extends RuntimeException {
        Rejected(String key) { super(key); }
    }
    static void check(boolean ok, String key) { if (!ok) throw new Rejected(key); }
    private final Map<UUID,Person> data;
    private final Map<UUID,List<UUID>> children;
    Family(Map<UUID,Person> data) { this(data,false); }
    Family(Map<UUID,Person> data,boolean index) {
        this.data=data;
        if (!index) { children=null; return; }
        Map<UUID,List<UUID>> links=new HashMap<>();
        data.forEach((id,p)->{
            if (!p.child()) return;
            for (UUID parent:List.of(p.first(),p.second()))
                links.computeIfAbsent(parent,x->new ArrayList<>()).add(id);
        });
        links.replaceAll((k,l)->l.stream().sorted(Comparator.comparing(x->get(x).name(),String.CASE_INSENSITIVE_ORDER)).toList());
        children=Map.copyOf(links);
    }
    Person get(UUID id) { return id == null ? null : data.get(id); }
    Person need(UUID id) {
        var p = get(id);
        check(p != null,"unregistered");
        return p;
    }
    List<UUID> kids(UUID parent) {
        if (children!=null) return children.getOrDefault(parent,List.of());
        return data.entrySet().stream().filter(e->e.getValue().parent(parent))
                .map(Map.Entry::getKey).sorted(Comparator.comparing(x->get(x).name(),String.CASE_INSENSITIVE_ORDER)).toList();
    }
    void register(UUID id,String name,Sex sex,Rules rules) {
        Person old = get(id);
        check(old == null || (rules.change() && old.free() &&
                (!old.birth().pregnant() && !old.birth().contraceptive() || old.sex()==sex)),"locked");
        Person value=Person.single(name,sex);
        data.put(id,old==null?value:value.with(old.extras()).withDiary(old.diary()).withVitals(old.vitals()));
    }
    List<UUID> members(UUID id) {
        var p=need(id);
        UUID first=p.child()?p.first():id;
        var parents=new LinkedHashSet<UUID>();
        parents.add(first);
        if (p.child()) parents.add(p.second());
        else if (p.spouse()!=null) parents.add(p.spouse());
        var members=new LinkedHashSet<UUID>(parents);
        for (UUID parent:parents) members.addAll(kids(parent));
        return List.copyOf(members);
    }
    int growth(UUID id) {
        Person p=need(id);
        return (p.child()?need(p.first()):p).extras().water();
    }
    void water(UUID id,String today) {
        Person p=need(id);
        check(!p.free() || !kids(id).isEmpty(),"no-family");
        check(!today.equals(p.extras().watered()),"watered");
        UUID a=p.child()?p.first():id;
        int value=Math.incrementExact(growth(id));
        var parents=new LinkedHashSet<UUID>();
        parents.add(a);
        if (p.child()) parents.add(p.second());
        else if (p.spouse()!=null) parents.add(p.spouse());
        for (UUID kid:kids(a)) {
            Person child=need(kid);
            parents.add(child.first());
            parents.add(child.second());
        }
        for (UUID parent:parents) {
            var q=need(parent);
            data.put(parent,q.with(q.extras().withTree(value,q.extras().watered())));
        }
        p=need(id);
        data.put(id,p.with(p.extras().withTree(p.extras().water(),today)));
    }
    void send(UUID sender, String letter, int limit) {
        var members=members(sender);
        check(members.size()>1,"no-family");
        for (UUID to:members) if (!to.equals(sender)) {
            var p=need(to);
            var box=new ArrayList<>(p.extras().inbox());
            box.add(0,letter);
            data.put(to,p.with(new Keepsakes(p.extras().water(),p.extras().watered(),box.subList(0,Math.min(limit,box.size())))));
        }
    }
    void clear(UUID id) {
        var p=need(id);
        data.put(id,p.with(new Keepsakes(p.extras().water(),p.extras().watered(),List.of())));
    }
    void sound(UUID id,boolean broadcast) {
        Person p=need(id);
        check(!p.child(),"adult-pair");
        data.put(id,p.withDiary(p.diary().sound(broadcast)));
    }
    boolean broadcast(UUID a,UUID b) { return need(a).diary().broadcast() && need(b).diary().broadcast(); }
    static boolean matches(UUID actor,Person a,UUID target,Person b,Rules rules) {
        if (actor.equals(target) || a.child() || b.child() || a.sex()==b.sex()) return false;
        return rules.affairs() || (a.free() && b.free()) || target.equals(a.spouse());
    }
    void eligible(Kind kind, UUID actor, UUID target, UUID partner, Rules rules, long now) {
        check(!actor.equals(target),"self");
        Person a=need(actor), b=need(target);
        switch (kind) {
            case MARRY -> {
                check(a.free() && b.free(),"not-free");
                check(!rules.opposite() || a.sex()!=b.sex(),"opposite");
            }
            case ADOPT -> {
                check(partner != null && partner.equals(a.spouse()) && actor.equals(need(partner).spouse()),"couple");
                check(b.free() && !target.equals(partner),"not-free");
                check(kids(actor).size()<rules.limit(),"full");
            }
            case INTIMATE -> {
                check(!a.child() && !b.child() && a.sex()!=b.sex(),"adult-pair");
                check(matches(actor,a,target,b,rules),"affair-disabled");
                check(a.cooldown(rules,now)==0 && b.cooldown(rules,now)==0,"cooldown");
            }
        }
    }
    void apply(Kind kind,UUID actor,UUID target,UUID partner,Rules rules,long now) {
        eligible(kind,actor,target,partner,rules,now);
        var a=need(actor);
        var b=need(target);
        switch (kind) {
            case MARRY -> {
                data.put(actor,a.married(target,now));
                data.put(target,b.married(actor,now));
            }
            case ADOPT -> data.put(target,b.joined(actor,partner));
            case INTIMATE -> throw new IllegalArgumentException("Use finish after both players agree");
        }
    }
    void protect(UUID id) {
        Person p=need(id);
        check(!p.child() && p.sex()==Sex.FEMALE,"adult-pair");
        check(!p.birth().pregnant(),"pregnant");
        check(!p.birth().contraceptive(),"pill-ready");
        data.put(id,p.withBirth(p.birth().protect()));
    }
    void deliver(UUID mother,BirthState expected,long tick) {
        Person p=need(mother);
        check(p.birth().equals(expected) && p.birth().pregnant() && tick>=p.birth().dueAt(),"changed");
        data.put(mother,p.withBirth(p.birth().delivered()));
    }
    void bear(UUID mother,UUID father,UUID child,String name,Sex sex) {
        Person m=need(mother),f=need(father),existing=get(child);
        check(m.sex()==Sex.FEMALE && f.sex()==Sex.MALE && !m.child() && !f.child(),"changed");
        if (existing!=null) {
            check(existing.parent(mother) && existing.parent(father) && existing.sex()==sex,"changed");
            data.put(child,existing.named(name));
            return;
        }
        check(!mother.equals(child) && !father.equals(child),"changed");
        data.put(child,Person.single(name,sex).joined(mother,father));
    }
    void finish(UUID a,UUID b,Rules rules,long now,long tick,boolean release,long gestationTicks,Sex childSex) {
        eligible(Kind.INTIMATE,a,b,null,rules,now);
        check(gestationTicks>0 && childSex!=null,"corrupt");
        var x=need(a);
        var y=need(b);
        UUID mother=x.sex()==Sex.FEMALE?a:b;
        UUID father=mother.equals(a)?b:a;
        boolean spouses=b.equals(x.spouse());
        if (x.sex()==Sex.MALE) {
            if (release) x=x.withVitals(x.vitals().consume(tick,rules.regenPerDay()));
            y=y.withVitals(y.vitals().recoverAfter(tick));
        } else {
            if (release) y=y.withVitals(y.vitals().consume(tick,rules.regenPerDay()));
            x=x.withVitals(x.vitals().recoverAfter(tick));
        }
        if (release) {
            Person mom=mother.equals(a)?x:y;
            if (mom.birth().contraceptive()) mom=mom.withBirth(mom.birth().unprotect());
            else if (!mom.birth().pregnant())
                mom=mom.withBirth(mom.birth().conceive(father,UUID.randomUUID(),Math.addExact(tick,gestationTicks),childSex));
            if (mother.equals(a)) x=mom; else y=mom;
        }
        var dx=x.diary().add(new Entry(b,now,x.relation(b,y),release),rules.historyLimit());
        var dy=y.diary().add(new Entry(a,now,y.relation(a,x),release),rules.historyLimit());
        data.put(a,(spouses?x.finished(now):x).withDiary(dx));
        data.put(b,(spouses?y.finished(now):y).withDiary(dy));
    }
    void finish(UUID a,UUID b,Rules rules,long now,long tick,boolean release) {
        finish(a,b,rules,now,tick,release,Vitals.DAY*10,Sex.MALE);
    }
    void fatal(UUID male,UUID female) {
        check(!male.equals(female),"self");
        Person m=need(male),f=need(female);
        data.put(male,m.withVitals(m.vitals().fatal(true)));
        data.put(female,f.withVitals(f.vitals().fatal(false)));
    }
    void leave(UUID id) {
        var a=need(id);
        check(!a.free(),"changed");
        if (a.spouse()!=null) {
            for (UUID kid:kids(id)) data.put(kid,get(kid).single());
            data.put(a.spouse(),need(a.spouse()).single());
        }
        data.put(id,a.single());
    }
    void release(UUID parent,UUID child) {
        check(need(child).parent(parent),"changed");
        leave(child);
    }
    void validate() {
        data.forEach((id,p)->{
            check(id!=null && p.name()!=null && !p.name().isBlank() && p.name().length()<=64 && p.sex()!=null,"corrupt");
            check(p.child()==(p.second()!=null) && p.times()>=0 && p.last()>=0 && (p.times()==0)==(p.last()==0),"corrupt");
            Diary d=p.diary();
            check(d.affairs()>=0 && d.total()>=d.entries().size() && d.total()>=d.affairs()
                    && (d.affairs()==0 || p.spouse()!=null),"corrupt");
            for (Entry entry:d.entries()) check(!id.equals(entry.other()) && data.containsKey(entry.other()),"corrupt");
            if (p.spouse()!=null) {
                Person q=get(p.spouse());
                check(q!=null && !id.equals(p.spouse()) && !p.child() && id.equals(q.spouse()) && p.since()>0
                        && p.since()==q.since() && p.times()==q.times() && p.last()==q.last() && p.extras().water()==q.extras().water(),"corrupt");
            } else check(p.since()==0 && p.times()==0,"corrupt");
            if (p.child()) check(!p.parent(id) && get(p.first())!=null && get(p.second())!=null && !p.first().equals(p.second()),"corrupt");
            BirthState birth=p.birth();
            check((!birth.pregnant() && !birth.contraceptive()) || (!p.child() && p.sex()==Sex.FEMALE),"corrupt");
            if (birth.pregnant()) {
                Person father=get(birth.father());
                Person baby=get(birth.childId());
                check(father!=null && !birth.father().equals(id) && father.sex()==Sex.MALE && !father.child() &&
                        !birth.childId().equals(id) && (baby==null || baby.parent(id) && baby.parent(birth.father())),"corrupt");
            }
            check(p.extras().water()>=0 && (p.spouse()!=null || p.extras().water()==0 || !kids(id).isEmpty()) &&
                    p.extras().inbox().stream().noneMatch(x->x.isBlank() || x.contains("\n") || x.contains("\r")),"corrupt");
        });
    }
}
