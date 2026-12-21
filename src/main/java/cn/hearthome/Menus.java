package cn.hearthome;

import java.util.*;
import java.time.*;
import java.util.function.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import static cn.hearthome.Family.*;
import static cn.hearthome.Invites.Invite;

final class Menus implements Listener {
    final HeartHome h;
    private final Map<UUID,Page> openPages=new HashMap<>();
    Menus(HeartHome plugin) { h=plugin; }
    private final class Page implements InventoryHolder {
        final Inventory inv;
        final UUID owner;
        final Map<Integer,Runnable> buttons=new HashMap<>();
        final String layout;
        boolean clicked;
        HeartHome.Session finishFor;
        Page(Player p,String title,String layout,Map<String,String> args) {
            owner=p.getUniqueId(); this.layout=layout;
            inv=Bukkit.createInventory(this,54,h.cfg.render(h.cfg.gui.getString("titles."+title),args));
            for (int i=0;i<54;i++) {
                if (i<9 || i>=45 || i%9==0 || i%9==8)
                    item(i,(i%9==0 || i%9==8)?"corner":"border",Map.of(),null);
            }
        }
        @Override public Inventory getInventory() { return inv; }
        void button(String slot,String type,Map<String,String> args,Runnable click) {
            item(h.cfg.gui.getInt("layout."+layout+"."+slot),type,args,click);
        }
        void item(int slot,String type,Map<String,String> args,Runnable click) {
            var s=Objects.requireNonNull(h.cfg.gui.getConfigurationSection("items."+type),type);
            Material fallback=h.cfg.menuMaterials.get(type);
            String custom=s.getString("ia-item");
            ItemStack item=custom==null?new ItemStack(fallback):h.items.menu(custom,fallback);
            var meta=Objects.requireNonNull(item.getItemMeta());
            meta.setDisplayName(h.cfg.render(s.getString("name"),args));
            var lore=new ArrayList<String>();
            for (String line:s.getStringList("lore")) {
                if (line.equals("{letter}")) {
                    String body=args.get("letter");
                    while (!body.isEmpty()) {
                        int end=body.offsetByCodePoints(0,Math.min(25,body.codePointCount(0,body.length())));
                        lore.add("§f"+body.substring(0,end));
                        body=body.substring(end);
                    }
                } else lore.add(h.cfg.render(line,args));
            }
            meta.setLore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
            inv.setItem(slot,item);
            if (click!=null) buttons.put(slot,click);
        }
        void back(Player p) { button("back","back",Map.of(),()->home(p)); }
        void show(Player p) { p.openInventory(inv); }
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof Page page)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p) || !p.getUniqueId().equals(page.owner) || page.clicked ||
                !(event.getClick()==ClickType.LEFT || event.getClick()==ClickType.RIGHT)) return;
        Runnable action=page.buttons.get(event.getRawSlot());
        if (action==null) return;
        page.clicked=true;
        Bukkit.getScheduler().runTask(h,()->{
            if (!p.isOnline() || openPages.get(page.owner)!=page) return;
            p.closeInventory();
            h.run(p,action);
        });
    }
    @EventHandler public void drag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof Page) event.setCancelled(true);
    }
    // InventoryView changed from a class to an interface. Track our pages from the stable events.
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void open(InventoryOpenEvent event) {
        if (event.getInventory().getHolder() instanceof Page page)
            openPages.put(event.getPlayer().getUniqueId(),page);
    }
    @EventHandler public void close(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof Page page)
            openPages.remove(event.getPlayer().getUniqueId(),page);
    }
    void closeAll() {
        for (Player p:Bukkit.getOnlinePlayers()) if (openPages.containsKey(p.getUniqueId())) p.closeInventory();
        openPages.clear();
    }
    void confirm(Player p,String type,Map<String,String> args,Runnable yes) {
        Page page=new Page(p,"confirm","confirm",args);
        page.button("info",type,args,null);
        page.button("yes",type.equals("ask-rhythm")?"agree-rhythm":"confirm",args,yes);
        page.button("no","back",args,()->home(p));
        page.show(p);
    }
    void gender(Player p) {
        var page=new Page(p,"gender","gender",Map.of());
        page.button("male","male",Map.of(),()->h.register(p,Sex.MALE));
        page.button("female","female",Map.of(),()->h.register(p,Sex.FEMALE));
        page.button("help","gender-help",Map.of(),()->guide(p));
        page.show(p);
    }
    void home(Player p) {
        UUID id=p.getUniqueId();
        var me=h.family.get(id);
        if (me==null) { gender(p); return; }
        var page=new Page(p,"home","home",Map.of());
        var args=new HashMap<String,String>();
        args.put("name",p.getName());
        args.put("gender",h.cfg.text(me.sex().name()));
        args.put("status",h.cfg.text(me.child()?(me.sex()==Sex.MALE?"son":"daughter"):me.free()?"single":"married-label"));
        args.put("count",""+me.extras().inbox().size());
        args.put("capacity",""+h.cfg.capacity);
        args.put("limit",""+h.cfg.rules.limit());
        args.put("max",""+h.cfg.maxChars);
        page.button("profile","profile",args,()->{
            check(me.free() && h.cfg.rules.change(),"locked"); gender(p);
        });
        page.button("close","close",args,()->{});
        page.button("guide","manual",args,()->guide(p));
        if (!me.child() && h.cfg.enabled && p.hasPermission(HeartHome.ADULT)) {
            args.put("preference",h.cfg.text(me.diary().broadcast()?"public-label":"private-label"));
            args.put("total",""+me.diary().total());
            args.put("affairs",""+me.diary().affairs());
            args.put("times",""+me.times());
            args.put("cooldown",""+me.cooldown(h.cfg.rules,HeartHome.now()));
            args.put("seconds",""+h.cfg.duration/20);
            args.put("distance",""+h.cfg.distance);
            args.put("semen",""+me.vitals().semen(h.gameTick));
            args.put("regen",""+h.cfg.rules.regenPerDay());
            args.put("kills",""+me.vitals().kills());
            args.put("deaths",""+me.vitals().deaths());
            args.put("recover",""+((me.vitals().weakness(h.gameTick)+19)/20));
            page.button("vitals",me.sex()==Sex.MALE?"status-male":"status-female",args,()->home(p));
            page.button("sound","sound",args,()->sound(p));
            page.button("history","history",args,()->history(p,0));
            var active=h.sessions.get(id);
            if (active!=null) {
                page.button("intimate","stop",args,()->{ if (h.sessions.get(id)==active) h.cancel(id,"cancelled"); });
                if (active.male.equals(id) && active.progress.complete())
                    page.button("finish","finish-open",args,()->finish(p,active));
            } else page.button("intimate","partners",args,()->candidates(p,Kind.INTIMATE,0));
        }
        if (!me.child() && me.sex()==Sex.FEMALE && p.hasPermission(HeartHome.ADULT))
            page.button("pregnancy","pregnancy-button",args,()->h.pregnancyStatus(p));
        if (h.cfg.mail || !me.extras().inbox().isEmpty()) page.button("mail","mail",args,()->inbox(p,0));
        Invite i=h.invites.pending.get(id);
        if (i!=null) page.button("invite","pending",h.describe(i),()->invite(p,i));
        else page.button("invite","empty",args,null);
        if (me.free() && h.family.kids(id).isEmpty()) {
            page.button("relationship","marry",args,()->candidates(p,Kind.MARRY,0));
            page.button("family","guide",args,null);
        } else {
            int growth=h.family.growth(id),stage=h.stage(growth);
            int next=stage==3?0:h.cfg.stages.get(stage)-growth;
            args.put("growth",""+growth);
            args.put("stage",h.cfg.text("stage"+stage));
            args.put("next",next==0?h.cfg.text("max-stage"):h.cfg.text("next-stage",Map.of("amount",""+next,"nextstage",h.cfg.text("stage"+(stage+1)))));
            args.put("today",h.cfg.text(me.extras().watered().equals(h.today())?"done":"todo"));
            args.put("size",""+h.family.members(id).size());
            page.button("tree","tree"+stage,args,()->h.water(p));
            page.button("family","family",args,()->members(p,0));
            if (me.child()) {
                args.put("parents",h.name(me.first())+" & "+h.name(me.second()));
                page.button("relationship","child",args,null);
            } else if (me.spouse()!=null) {
                args.put("spouse",h.name(me.spouse()));
                args.put("date",h.cfg.format.format(Instant.ofEpochMilli(me.since())));
                args.put("days",""+Math.max(0,(HeartHome.now()-me.since())/86400000L));
                args.put("children",""+h.family.kids(id).size());
                page.button("relationship","couple",args,null);
                page.button("adopt","adopt",args,()->candidates(p,Kind.ADOPT,0));
            } else {
                page.button("relationship","marry",args,()->candidates(p,Kind.MARRY,0));
            }
            if (!me.free()) {
                String exit=me.child()?"leave":"divorce";
                page.button("leave",exit,args,()->confirm(p,exit,args,()->{
                    check(me.equals(h.family.need(id)),"changed");
                    h.leave(p,id);
                }));
            }
        }
        page.show(p);
    }
    void pregnancy(Player p,boolean pregnant,boolean protectedNext,Map<String,String> args) {
        Page page=new Page(p,"pregnancy","pregnancy",args);
        page.button("status",pregnant?"pregnant":"not-pregnant",args,null);
        page.button("pill","pill-info",args,null);
        page.back(p);
        page.show(p);
    }
    void propose(Player p,Kind kind,UUID target) {
        UUID id=p.getUniqueId();
        var me=h.family.need(id);
        h.family.eligible(kind,id,target,me.spouse(),h.cfg.rules,HeartHome.now());
        var t=h.family.need(target);
        if (kind==Kind.INTIMATE) adult(p);
        var args=new HashMap<>(Map.of("target",h.name(target),"role",h.cfg.text(t.sex()==Sex.MALE?"son":"daughter"),
                "seconds",""+h.cfg.duration/20,"distance",""+h.cfg.distance));
        if (kind==Kind.INTIMATE) args.putAll(h.details(id,target));
        confirm(p,kind==Kind.INTIMATE?"ask-rhythm":"ask-"+kind.name(),args,()->{
            check(me.equals(h.family.need(id)) && t.equals(h.family.need(target)),"changed");
            h.request(p,kind,target);
        });
    }
    void invite(Player p,Invite i) {
        UUID id=p.getUniqueId();
        check(h.invites.pending.get(id)==i,"expired");
        var args=h.describe(i);
        var page=new Page(p,"invite","confirm",args);
        page.button("info",i.kind()==Kind.INTIMATE?"view-rhythm":"view-"+i.kind().name(),args,null);
        if (i.waiting(id)) page.button("yes",i.kind()==Kind.INTIMATE?"agree-rhythm":"accept",args,()->h.decide(p,i,true));
        else page.button("yes","waiting",args,()->home(p));
        page.button("no","deny",args,()->h.decide(p,i,false));
        page.show(p);
    }

    private <T> Page list(Player p,String title,List<T> entries,int index,IntConsumer jump,BiConsumer<PageSlot,T> draw) {
        int pages=Math.max(1,(entries.size()+27)/28);
        int num=Math.min(Math.max(0,index),pages-1);
        var args=Map.of("page",""+(num+1),"pages",""+pages);
        var page=new Page(p,title,"list",args);
        page.back(p);
        if (num>0) page.button("prev","prev",args,()->jump.accept(num-1));
        if (num+1<pages) page.button("next","next",args,()->jump.accept(num+1));
        if (entries.isEmpty()) page.item(22,"nothing",args,null);
        for (int i=0;i<28 && num*28+i<entries.size();i++)
            draw.accept(new PageSlot(page,10+i/7*9+i%7),entries.get(num*28+i));
        return page;
    }
    record PageSlot(Page page,int slot) {
        void draw(String type,Map<String,String> args,Runnable action) { page.item(slot,type,args,action); }
    }
    void candidates(Player p,Kind kind,int page) {
        UUID id=p.getUniqueId();
        var me=h.family.need(id);
        if (kind==Kind.ADOPT) check(me.spouse()!=null && h.family.kids(id).size()<h.cfg.rules.limit(),"full");
        if (kind==Kind.INTIMATE) adult(p);
        var players=Bukkit.getOnlinePlayers().stream().filter(q->p.canSee(q) && q.hasPermission(HeartHome.USE))
                .filter(q->kind!=Kind.INTIMATE || (q.hasPermission(HeartHome.ADULT) && q.canSee(p)))
                .map(Player::getUniqueId).filter(x->!id.equals(x) && h.family.get(x)!=null)
                .filter(x->kind==Kind.INTIMATE?Family.matches(id,me,x,h.family.need(x),h.cfg.rules):h.family.need(x).free())
                .filter(x->kind!=Kind.MARRY || !h.cfg.rules.opposite() || h.family.need(x).sex()!=me.sex())
                .sorted(Comparator.comparing(h::name,String.CASE_INSENSITIVE_ORDER)).toList();
        list(p,"list-"+kind.name(),players,page,n->candidates(p,kind,n),(slot,x)->{
            var q=h.family.need(x);
            if (kind==Kind.INTIMATE) {
                var values=new HashMap<>(h.details(id,x));
                values.put("name",h.name(x));
                values.put("gender",h.cfg.text(q.sex().name()));
                slot.draw("partner",values,()->propose(p,kind,x));
                return;
            }
            slot.draw("candidate",Map.of("name",h.name(x),"gender",h.cfg.text(q.sex().name())),()->propose(p,kind,x));
        }).show(p);
    }
    private void adult(Player p) {
        check(h.cfg.enabled,"disabled");
        check(p.hasPermission(HeartHome.ADULT),"denied");
        check(!h.family.need(p.getUniqueId()).child(),"adult-pair");
    }
    void finish(Player p,HeartHome.Session session) {
        if (p==null || h.sessions.get(p.getUniqueId())!=session || !session.male.equals(p.getUniqueId())) return;
        int semen=session.semen();
        var args=Map.of("semen",""+semen,"audience",h.cfg.text(session.broadcast?"public-label":"private-label"));
        var page=new Page(p,"finish","confirm",args);
        page.finishFor=session;
        page.button("info","finish-info",args,null);
        if (semen==100 && session.progress.desire()==100)
            page.button("yes","release-yes",args,()->session.finish(p,true));
        else page.button("yes","release-locked",args,()->finish(p,session));
        page.button("no","release-no",args,()->session.finish(p,false));
        page.show(p);
    }
    void closeFinish(HeartHome.Session s) {
        Player p=Bukkit.getPlayer(s.male);
        Page page=openPages.get(s.male);
        if (p!=null && page!=null && page.finishFor==s)
            p.closeInventory();
    }
    void sound(Player p) {
        adult(p);
        boolean active=h.family.need(p.getUniqueId()).diary().broadcast();
        var args=Map.of("preference",h.cfg.text(active?"public-label":"private-label"));
        var page=new Page(p,"sound","confirm",args);
        page.button("info","sound-info",args,null);
        page.button("yes","sound-private",args,()->h.sound(p,false));
        page.button("no","sound-public",args,()->h.sound(p,true));
        page.show(p);
    }
    void history(Player p,int index) {
        adult(p);
        var diary=h.family.need(p.getUniqueId()).diary();
        var format=java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(h.cfg.format.getZone());
        list(p,"history",diary.entries(),index,n->history(p,n),(slot,e)->{
            slot.draw("entry",Map.of("name",h.name(e.other()),"time",format.format(Instant.ofEpochMilli(e.time())),
                    "type",h.cfg.text("type-"+e.relation().name()),"choice",h.cfg.text(e.release()?"released":"skipped")),null);
        }).show(p);
    }
    void guide(Player p) {
        var m=h.family.get(p.getUniqueId());
        boolean adult=m!=null && !m.child() && p.hasPermission(HeartHome.ADULT) && h.cfg.enabled;
        Map<String,String> args=new HashMap<>();
        args.put("seconds",""+h.cfg.duration/20);
        args.put("ready",""+h.cfg.ready/20);
        args.put("choice",""+h.cfg.choice/20);
        args.put("distance",""+h.cfg.distance);
        args.put("regen",""+h.cfg.rules.regenPerDay());
        args.put("desire",""+h.cfg.desire/20);
        args.put("limit",""+h.cfg.rules.limit());
        args.put("timeout",""+h.cfg.timeout/1000);
        args.put("cooldown",""+h.cfg.rules.cooldownMs()/1000);
        args.put("history",""+h.cfg.rules.historyLimit());
        args.put("max",""+h.cfg.maxChars);
        args.put("capacity",""+h.cfg.capacity);
        args.put("stages",h.cfg.stages.toString());
        args.put("zone",h.cfg.format.getZone().getId());
        args.put("pregnancy_days",""+h.cfg.pregnancyDays);
        args.put("notice",h.cfg.text(h.cfg.notifySpouse?"notice-yes":"notice-no"));
        args.put("affair",h.cfg.text(h.cfg.rules.affairs()?"enabled-label":"disabled-label"));
        args.put("marriage",h.cfg.text(h.cfg.rules.opposite()?"marriage-opposite":"marriage-any"));
        var page=new Page(p,"guide","book",args);
        String[] topics={"start","marriage","adoption","tree","mail","leave","pregnancy","privacy","position","rhythm","meters","voices","records","health","statistics"};
        for (int i=0;i<(adult?topics.length:8);i++) {
            String topic="help-"+topics[i];
            page.button(topic,topic,args,()->{
                switch(topic) {
                    case "help-start","help-leave","help-health","help-statistics" -> home(p);
                    case "help-marriage" -> {
                        check(h.family.need(p.getUniqueId()).free(),"not-free");
                        candidates(p,Kind.MARRY,0);
                    }
                    case "help-adoption" -> {
                        check(h.family.need(p.getUniqueId()).spouse()!=null,"couple");
                        candidates(p,Kind.ADOPT,0);
                    }
                    case "help-tree" -> home(p);
                    case "help-pregnancy" -> h.pregnancyStatus(p);
                    case "help-mail" -> inbox(p,0);
                    case "help-voices" -> sound(p);
                    case "help-records" -> history(p,0);
                    default -> candidates(p,Kind.INTIMATE,0);
                }
            });
        }
        page.back(p);
        page.show(p);
    }
    void members(Player p,int page) {
        UUID id=p.getUniqueId();
        list(p,"members",h.family.members(id),page,n->members(p,n),(slot,x)->{
            Person q=h.family.need(x);
            boolean release=q.parent(id);
            var args=Map.of("name",h.name(x),"gender",h.cfg.text(q.sex().name()),
                    "online",h.cfg.text(Bukkit.getPlayer(x)==null?"offline-label":"online"),
                    "role",h.cfg.text(q.child()?(q.sex()==Sex.MALE?"son":"daughter"):(q.sex()==Sex.MALE?"father":"mother")));
            slot.draw(release?"release":"member",args,release?()->confirm(p,"release-check",args,()->{
                check(q.equals(h.family.need(x)),"changed");
                h.leave(p,x);
            }):null);
        }).show(p);
    }
    void inbox(Player p,int index) {
        var letters=h.family.need(p.getUniqueId()).extras().inbox();
        var page=list(p,"inbox",letters,index,n->inbox(p,n),(slot,mail)->slot.draw("letter",Map.of("letter",mail),null));
        if (h.cfg.mail) page.button("write","write",Map.of("max",""+h.cfg.maxChars),()->{
            h.tell(p,"compose");
            var suggestion=new net.md_5.bungee.api.chat.TextComponent("/family mail ");
            suggestion.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(
                    net.md_5.bungee.api.chat.ClickEvent.Action.SUGGEST_COMMAND,"/family mail "));
            p.spigot().sendMessage(suggestion);
        });
        if (!letters.isEmpty()) page.button("clear","clear",Map.of(),()->confirm(p,"clear",Map.of(),()->{
            check(letters.equals(h.family.need(p.getUniqueId()).extras().inbox()),"changed");
            h.clear(p);
        }));
        page.show(p);
    }
}
