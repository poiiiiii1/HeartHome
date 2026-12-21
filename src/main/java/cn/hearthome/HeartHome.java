package cn.hearthome;

import java.util.*;
import java.time.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.boss.BossBar;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.block.Action;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import static cn.hearthome.Family.*;
import static cn.hearthome.Invites.Invite;
import static cn.hearthome.Store.Snapshot;

public final class HeartHome extends JavaPlugin implements Listener {
    static final String USE="hearthome.use", ADULT="hearthome.intimacy", ADMIN="hearthome.admin";
    private final ExecutorService io=Executors.newSingleThreadExecutor(r->new Thread(r,"HeartHome-storage"));
    private final Map<UUID,Long> mailing=new HashMap<>();
    final Invites invites=new Invites();
    final Map<UUID,Session> sessions=new ConcurrentHashMap<>();
    volatile Settings cfg;
    private Store store;
    private Snapshot state;
    private Snapshot durable; // accessed only on the single storage thread
    private int writes;
    private Recovery recovery;
    private PregnancyEffects pregnancyEffects;
    ItemsAdderBridge items;
    volatile long gameTick;
    volatile Family family;
    private Runnable unregister;
    Menus menu;
    boolean busy;
    private boolean migrated;
    private volatile boolean stopping;
    private long tick;

    @Override public void onEnable() {
        try {
            cfg=new Settings(this);
            store=cfg.store(this,cfg.storage);
            recovery=new Recovery(this);
            pregnancyEffects=new PregnancyEffects(this);
            items=new ItemsAdderBridge(this);
            gameTick=Bukkit.getWorlds().getFirst().getGameTime();
            menu=new Menus(this);
            if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
                try { unregister=Panel.attach(this); }
                catch (LinkageError | RuntimeException e) { getLogger().log(Level.WARNING,"PlaceholderAPI integration failed",e); }
            }
            Bukkit.getPluginManager().registerEvents(this,this);
            Bukkit.getPluginManager().registerEvents(menu,this);
            Bukkit.getScheduler().runTaskTimer(this,this::pulse,1,2);
            io.execute(()->{
                try {
                    Snapshot loaded=store.load();
                    durable=loaded;
                    sync(()->{
                        install(loaded);
                        getLogger().info("HeartHome: "+cfg.storage+" / "+state.people().size()+" players / rev "+state.revision());
                        Bukkit.getOnlinePlayers().forEach(this::welcome);
                    });
                } catch (Exception e) {
                    getLogger().log(Level.SEVERE,"Failed to read storage. No fallback.",e);
                    sync(()->Bukkit.getPluginManager().disablePlugin(this));
                }
            });
        } catch (Exception e) {
            getLogger().log(Level.SEVERE,"Check HeartHome configuration and storage",e);
            Bukkit.getPluginManager().disablePlugin(this);
        }
    }
    private void sync(Runnable r) {
        if (!stopping) Bukkit.getScheduler().runTask(this,()->{ if (!stopping) r.run(); });
    }
    private void install(Snapshot snapshot) {
        state=snapshot;
        family=new Family(state.people(),true);
    }
    @Override public void onDisable() {
        stopping=true;
        if (unregister!=null) unregister.run();
        if (menu!=null) menu.closeAll();
        new HashSet<>(sessions.values()).forEach(Session::remove);
        sessions.clear();
        if (recovery!=null) Bukkit.getOnlinePlayers().forEach(p->recovery.sync(p,0));
        if (pregnancyEffects!=null) Bukkit.getOnlinePlayers().forEach(p->pregnancyEffects.sync(p,false,false));
        io.shutdown();
        try {
            if (!io.awaitTermination(35,TimeUnit.SECONDS)) getLogger().warning("Waiting for storage timed out");
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
    String name(UUID id) {
        Player p=Bukkit.getPlayer(id);
        return p!=null?p.getName():family.need(id).name();
    }
    static long now() { return System.currentTimeMillis(); }
    String today() { return LocalDate.now(cfg.format.getZone()).toString(); }
    void tell(CommandSender p,String key,Map<String,String> values) {
        p.sendMessage(cfg.text("prefix")+cfg.text(key,values));
    }
    void tell(CommandSender p,String key) { tell(p,key,Map.of()); }
    void group(Collection<UUID> ids,String key,Map<String,String> args) {
        for (UUID id:ids) {
            Player p=Bukkit.getPlayer(id);
            if (p!=null) tell(p,key,args);
        }
    }
    void run(Player p,Runnable action) {
        try {
            check(p.hasPermission(USE),"denied");
            check(state!=null,"loading");
            action.run();
        } catch (Rejected e) { tell(p,e.getMessage()); }
    }
    private void save(Player actor,Consumer<Family> edit,Runnable success) {
        save(List.of(actor.getUniqueId()),edit,success);
    }
    private void save(List<UUID> recipients,Consumer<Family> edit,Runnable success) {
        check(!migrated,"restart");
        check(!busy,"busy");
        var previous=state;
        var data=new HashMap<>(state.people());
        edit.accept(new Family(data));
        for (Player online:Bukkit.getOnlinePlayers()) {
            UUID id=online.getUniqueId();
            Person p=data.get(id);
            if (p!=null && !p.name().equals(online.getName())) data.put(id,p.named(online.getName()));
        }
        Snapshot next=previous.next(data);
        write(recipients,ignored->next,success);
    }
    // Death events cannot be retried by players. Queue them behind any in-flight edit.
    private void write(List<UUID> recipients,Function<Snapshot,Snapshot> edit,Runnable success) {
        busy=true;
        writes++;
        io.execute(()->{
            try {
                Snapshot next=edit.apply(durable);
                store.save(durable,next);
                durable=next;
                sync(()->{
                    install(next); busy=--writes>0; success.run();
                });
            } catch (Exception e) {
                getLogger().log(Level.SEVERE,"Write failed. Check storage before retrying.",e);
                sync(()->{
                    busy=--writes>0;
                    group(recipients,"save-failed",Map.of());
                });
            }
        });
    }
    void register(Player p,Sex sex) {
        UUID id=p.getUniqueId();
        check(!invites.pending.containsKey(id) && !sessions.containsKey(id),"occupied");
        save(p,f->f.register(id,p.getName(),sex,cfg.rules),()->{
            if (p.isOnline()) { tell(p,"registered"); menu.home(p); }
        });
    }
    void leave(Player p,UUID who) {
        UUID id=p.getUniqueId();
        var members=family.members(id);
        var args=Map.of("name",name(who));
        boolean dissolve=who.equals(id) && family.need(id).spouse()!=null;
        save(p,f->{
            if (who.equals(id)) f.leave(id); else f.release(id,who);
        },()->{
            for (UUID x:members) cancel(x,"cancelled");
            group(members,dissolve?"divorced":"left",args);
        });
    }
    void water(Player p) {
        UUID id=p.getUniqueId();
        int stage=stage(family.growth(id));
        save(p,f->f.water(id,today()),()->{
            int level=family.growth(id);
            reward(p,"daily",level);
            if (stage(level)>stage) reward(p,"stage"+stage(level),level);
            group(family.members(id),stage(level)>stage?"bloom":"water",Map.of("name",p.getName(),
                    "growth",""+level,"stage",cfg.text("stage"+stage(level))));
            if (p.isOnline()) menu.home(p);
        });
    }
    private void reward(Player p,String key,int growth) {
        if (!p.getName().matches("[a-zA-Z0-9_.-]{1,32}")) {
            getLogger().warning("Reward skipped: unsupported player name for "+p.getUniqueId()); return;
        }
        for (String line:cfg.cfg.getStringList("tree.rewards."+key)) {
            String cmd=line.strip().replaceFirst("^/","").replace("{player}",p.getName()).replace("{uuid}",p.getUniqueId().toString())
                    .replace("{growth}",""+growth).replace("{stage}",""+stage(growth));
            try {
                if (!cmd.isBlank() && !Bukkit.dispatchCommand(Bukkit.getConsoleSender(),cmd)) getLogger().warning("Unrecognized reward: "+key);
            } catch (RuntimeException ex) { getLogger().log(Level.WARNING,"Reward failed: "+key,ex); }
        }
    }
    int stage(int amount) { return (int)cfg.stages.stream().filter(x->amount>=x).count(); }
    private void letter(Player p,String raw) {
        UUID id=p.getUniqueId();
        check(cfg.mail,"disabled");
        String content=raw.strip();
        check(!content.isBlank() && content.codePointCount(0,content.length())<=cfg.maxChars &&
                content.codePoints().noneMatch(v->Character.isISOControl(v) || v==167 || v==8232 || v==8233),"invalid-mail");
        check(mailing.getOrDefault(id,0L)<=now(),"gap");
        String mail=cfg.format.format(Instant.now())+" · "+p.getName()+" » "+content;
        save(p,f->f.send(id,mail,cfg.capacity),()->{
            mailing.put(id,now()+1000L*cfg.interval);
            var recipients=family.members(id);
            recipients.remove(id);
            group(recipients,"mail-arrived",Map.of("name",p.getName()));
            tell(p,"sent");
        });
    }
    void clear(Player p) { save(p,f->f.clear(p.getUniqueId()),()->tell(p,"cleared")); }

    private void consumePill(Player p) {
        for (int slot=0;slot<p.getInventory().getSize();slot++) {
            ItemStack item=p.getInventory().getItem(slot);
            if (!items.pill(item)) continue;
            if (item.getAmount()<=1) p.getInventory().setItem(slot,null);
            else item.setAmount(item.getAmount()-1);
            return;
        }
    }
    private void takePill(Player p) {
        UUID id=p.getUniqueId();
        check(p.hasPermission(ADULT),"denied");
        check(items.pill(p.getInventory().getItemInMainHand()),"pill-item");
        Person person=family.need(id);
        check(!person.child() && person.sex()==Sex.FEMALE,"adult-pair");
        check(!person.birth().pregnant(),"pregnant");
        check(!invites.pending.containsKey(id) && !sessions.containsKey(id),"occupied");
        save(p,f->f.protect(id),()->{
            consumePill(p);
            tell(p,"pill-used",Map.of("days","10"));
            menu.home(p);
        });
    }
    private void deliverBirth(Player p,Person expected) {
        UUID mother=p.getUniqueId();
        BirthState birth=expected.birth();
        if (!birth.pregnant() || gameTick<birth.dueAt() || busy || migrated || !p.isOnline()) return;
        save(p,f->f.deliver(mother,birth,gameTick),()->{
            if (!p.isOnline()) return;
            ItemStack baby=items.baby(birth.childId(),birth.childSex(),mother,birth.father());
            var leftovers=p.getInventory().addItem(baby);
            leftovers.values().forEach(item->p.getWorld().dropItemNaturally(p.getLocation(),item));
            tell(p,"baby-born",Map.of("sex",cfg.text(birth.childSex()==Sex.MALE?"son":"daughter")));
            menu.home(p);
        });
    }
    void pregnancyStatus(Player p) {
        Person person=family.need(p.getUniqueId());
        BirthState birth=person.birth();
        boolean pregnant=birth.pregnant() && gameTick<birth.dueAt();
        Map<String,String> args=new HashMap<>();
        args.put("days",""+(pregnant?(birth.dueAt()-gameTick+Vitals.DAY-1)/Vitals.DAY:0));
        args.put("parent",birth.pregnant()?name(birth.father()):cfg.text("none"));
        args.put("baby",birth.pregnant()?cfg.text(birth.childSex()==Sex.MALE?"son":"daughter"):cfg.text("none"));
        args.put("protection",person.birth().contraceptive()?cfg.text("pill-ready-label"):cfg.text("pill-none-label"));
        menu.pregnancy(p,pregnant,person.birth().contraceptive(),args);
    }
    private void givePill(CommandSender sender,String[] args) {
        check(sender.hasPermission(ADMIN),"denied");
        check(args.length==2 || args.length==3,"help");
        Player target=Bukkit.getPlayerExact(args[1]);
        check(target!=null,"offline");
        int amount=1;
        if (args.length==3) {
            try { amount=Integer.parseInt(args[2]); }
            catch (NumberFormatException invalid) { throw new Rejected("help"); }
            check(amount>=1 && amount<=64,"help");
        }
        ItemStack pill=items.pill();
        pill.setAmount(amount);
        var leftovers=target.getInventory().addItem(pill);
        leftovers.values().forEach(item->target.getWorld().dropItemNaturally(target.getLocation(),item));
        tell(sender,"pill-given",Map.of("player",target.getName(),"amount",""+amount));
    }
    void nameBaby(Player p,String value) {
        check(p.hasPermission(ADULT),"denied");
        String name=value.strip();
        check(!name.isBlank() && name.codePointCount(0,name.length())<=24 &&
                name.codePoints().noneMatch(c->Character.isISOControl(c) || c==167 || c==38),"invalid-baby-name");
        ItemStack held=p.getInventory().getItemInMainHand();
        ItemsAdderBridge.Baby baby=items.babyData(held);
        check(baby!=null,"baby-item");
        UUID id=p.getUniqueId();
        check(id.equals(baby.mother()) || id.equals(baby.father()),"baby-parent");
        save(p,f->f.bear(baby.mother(),baby.father(),baby.child(),name,baby.sex()),()->{
            ItemStack current=p.getInventory().getItemInMainHand();
            ItemsAdderBridge.Baby currentBaby=items.babyData(current);
            if (currentBaby!=null && currentBaby.child().equals(baby.child())) {
                ItemMeta meta=current.getItemMeta();
                meta.setDisplayName(cfg.text("baby-item-name",Map.of("name",name,"sex",cfg.text(baby.sex()==Sex.MALE?"son":"daughter"))));
                meta.setLore(List.of(cfg.text("baby-named-lore")));
                meta.getPersistentDataContainer().set(new org.bukkit.NamespacedKey(this,"baby-name"),PersistentDataType.STRING,name);
                current.setItemMeta(meta);
            }
            tell(p,"baby-named",Map.of("name",name));
            menu.home(p);
        });
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void familyItemUse(PlayerInteractEvent event) {
        if (event.getHand()!=EquipmentSlot.HAND ||
                (event.getAction()!=Action.RIGHT_CLICK_AIR && event.getAction()!=Action.RIGHT_CLICK_BLOCK)) return;
        if (!items.pill(event.getItem())) return;
        event.setCancelled(true);
        run(event.getPlayer(),()->takePill(event.getPlayer()));
    }

    void sound(Player p,boolean value) {
        UUID id=p.getUniqueId();
        check(p.hasPermission(ADULT),"denied");
        check(!invites.pending.containsKey(id) && !sessions.containsKey(id),"occupied");
        save(p,f->f.sound(id,value),()->{
            if (p.isOnline()) {
                tell(p,value?"sound-public":"sound-private");
                menu.home(p);
            }
        });
    }
    private void available(Kind kind,UUID a,UUID b,UUID partner) {
        family.eligible(kind,a,b,partner,cfg.rules,now());
        for (UUID id:partner==null?List.of(a,b):List.of(a,b,partner)) {
            Player p=Bukkit.getPlayer(id);
            check(p!=null && p.isOnline() && p.hasPermission(USE),"offline");
            check(!sessions.containsKey(id),"occupied");
        }
        if (kind==Kind.INTIMATE) checkPair(a,b,false);
    }
    private void checkPair(UUID a,UUID b,boolean position) {
        check(cfg.enabled,"disabled");
        Player x=Bukkit.getPlayer(a), y=Bukkit.getPlayer(b);
        check(x!=null && y!=null && !x.isDead() && !y.isDead() && x.hasPermission(ADULT) && y.hasPermission(ADULT)
                && x.hasPermission(USE) && y.hasPermission(USE),"unavailable");
        check(x.getWorld().equals(y.getWorld()) && x.getLocation().distanceSquared(y.getLocation())<=cfg.distance*cfg.distance,"distance");
        check(x.canSee(y) && y.canSee(x),"offline");
        if (!position) return;
        family.eligible(Kind.INTIMATE,a,b,null,cfg.rules,now());
        var male=family.need(a).sex()==Sex.MALE?x:y;
        var female=male==x?y:x;
        var m=male.getLocation();
        var f=female.getLocation();
        check(onBed(male,m) && onBed(female,f),"bed");
        check(Progress.behind(m.getX()-f.getX(),m.getZ()-f.getZ(),f.getYaw(),cfg.behindCos),"behind");
    }
    private boolean onBed(Player p,Location loc) {
        return Progress.onBed(Tag.BEDS.isTagged(loc.getBlock().getType()),
                !p.isSleeping() && !p.isFlying() && !p.isGliding() && !p.isInsideVehicle()
                        && !p.isSwimming() && p.getGameMode()!=GameMode.SPECTATOR,
                loc.getY()-loc.getBlockY());
    }
    void request(Player p,Kind kind,UUID target) {
        check(!migrated,"restart");
        check(!busy,"busy");
        UUID a=p.getUniqueId(), partner=kind==Kind.ADOPT?family.need(a).spouse():null;
        available(kind,a,target,partner);
        Invite i=invites.create(kind,a,target,partner,now(),cfg.timeout,cfg.gap);
        group(i.members(),"invited",describe(i));
    }
    Map<String,String> describe(Invite i) {
        var args=new HashMap<>(Map.of("actor",name(i.actor()),"target",name(i.target()),"partner",i.partner()==null?"":name(i.partner()),
                "kind",cfg.text(i.kind().name()),"remaining",""+Math.max(0,(i.end()-now()+999)/1000),
                "agreed",""+i.agreed().size(),"required",""+i.members().size(),"seconds",""+cfg.duration/20,
                "distance",""+cfg.distance,"role",cfg.text(family.need(i.target()).sex()==Sex.MALE?"son":"daughter")));
        if (i.kind()==Kind.INTIMATE) args.putAll(details(i.actor(),i.target()));
        return args;
    }
    Map<String,String> details(UUID a,UUID b) {
        var x=family.need(a);
        var y=family.need(b);
        boolean affair=x.relation(b,y)==Relation.AFFAIR || y.relation(a,x)==Relation.AFFAIR;
        return Map.of("audience",cfg.text(family.broadcast(a,b)?"public-label":"private-label"),
                "relation",cfg.text(affair?"pair-affair":x.spouse()==null?"pair-single":"pair-spouses"),
                "notice",cfg.text(affair && cfg.notifySpouse?"notice-yes":"notice-no"),
                "male",name(x.sex()==Sex.MALE?a:b),"female",name(x.sex()==Sex.FEMALE?a:b));
    }
    void decide(Player p,Invite i,boolean accept) {
        UUID id=p.getUniqueId();
        check(i!=null && invites.pending.get(id)==i,"expired");
        if (!accept) { cancel(id,"rejected"); return; }
        check(!busy,"busy");
        available(i.kind(),i.actor(),i.target(),i.partner());
        if (i.kind()==Kind.INTIMATE) checkPair(i.actor(),i.target(),true);
        if (!invites.approve(i,id,now())) { group(i.members(),"waiting",describe(i)); return; }
        if (i.kind()==Kind.INTIMATE) {
            var session=new Session(i);
            sessions.put(i.actor(),session);
            sessions.put(i.target(),session);
            group(i.members(),"rhythm-start",describe(i));
        } else save(i.members(),f->f.apply(i.kind(),i.actor(),i.target(),i.partner(),cfg.rules,now()),
                ()->group(i.members(),i.kind()==Kind.MARRY?"married":"adopted",describe(i)));
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void sneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        UUID id=event.getPlayer().getUniqueId();
        Session session=sessions.get(id);
        if (session==null || !session.male.equals(id)) return;
        try { checkPair(session.male,session.female,true); }
        catch (Rejected ex) { cancel(id,ex.getMessage()); return; }
        if (session.progress.press()) session.hit();
    }
    final class Session {
        final Invite invite;
        final UUID male,female;
        final boolean broadcast;
        final BossBar maleBar=Bukkit.createBossBar("",cfg.color,cfg.style);
        final BossBar femaleBar=Bukkit.createBossBar("",cfg.color,cfg.style);
        final Progress progress=new Progress(cfg.duration,cfg.desire,cfg.ready,cfg.choice);
        Session(Invite i) {
            invite=i;
            male=family.need(i.actor()).sex()==Sex.MALE?i.actor():i.target();
            female=male.equals(i.actor())?i.target():i.actor();
            broadcast=family.broadcast(male,female);
            maleBar.addPlayer(Bukkit.getPlayer(male));
            femaleBar.addPlayer(Bukkit.getPlayer(female));
            update();
            hearts();
        }
        int percent() { return progress.percent(); }
        int semen() { return family.need(male).vitals().semen(gameTick); }
        boolean applyingDamage;
        void hit() {
            Player victim=Bukkit.getPlayer(female);
            if (victim==null || victim.isDead() || applyingDamage) return;
            int immune=victim.getNoDamageTicks();
            double previous=victim.getLastDamage();
            applyingDamage=true;
            try {
                victim.setNoDamageTicks(0);
                victim.damage(1.0);
            } finally {
                applyingDamage=false;
                if (!victim.isDead()) {
                    victim.setNoDamageTicks(immune);
                    if (immune>0) victim.setLastDamage(previous);
                }
            }
        }
        void fatal() {
            remove();
            write(invite.members(),previous->{
                var data=new HashMap<>(previous.people());
                new Family(data).fatal(male,female);
                return previous.next(data);
            },()->{
                group(List.of(male),"kill-count",Map.of("count",""+family.need(male).vitals().kills()));
                group(List.of(female),"death-count",Map.of("count",""+family.need(female).vitals().deaths()));
            });
            group(List.of(male),"fatal",Map.of("name",name(female)));
            voice(false,true);
        }
        void update() {
            var args=Map.of("percent",""+percent(),"remaining",""+progress.remaining(),
                    "desire",""+progress.desire(),"semen",""+semen(),"ready",""+progress.preparation(),
                    "choice",""+progress.choiceLeft(),"beat",cfg.text(progress.pressed()?"beat-hit":"beat-wait"));
            String common=progress.preparation()>0?"prepare":progress.complete()?"choosing":null;
            maleBar.setProgress(progress.fraction());
            femaleBar.setProgress(progress.fraction());
            maleBar.setTitle(cfg.text(common==null?"male-progress-v2":common,args));
            femaleBar.setTitle(cfg.text(common==null?"female-progress":common,args));
        }
        void hearts() {
            for (UUID id:invite.members()) {
                Player player=Bukkit.getPlayer(id);
                if (player!=null) player.getWorld().spawnParticle(Particle.HEART,
                        player.getEyeLocation().add(0,0.65,0),3,0.20,0.08,0.20,0.0);
            }
        }
        void voice(boolean release,boolean fatal) {
            Player speaker=Bukkit.getPlayer(female);
            if (speaker==null) return;
            String line=fatal?cfg.text("death-line"):release?cfg.text("release-line"):cfg.reactions.isEmpty()?"":cfg.render(
                    cfg.reactions.get(ThreadLocalRandom.current().nextInt(cfg.reactions.size())),Map.of());
            String sound=fatal?cfg.deathSound:release?cfg.finishSound:cfg.sound;
            for (Player listener:Bukkit.getOnlinePlayers()) {
                boolean participant=invite.members().contains(listener.getUniqueId());
                if (!participant && !broadcast) continue;
                if (!line.isBlank()) tell(listener,"voice-line",Map.of("name",speaker.getName(),"line",line));
                Location at=participant? speaker.getLocation():listener.getLocation();
                if (!sound.isBlank()) listener.playSound(at,sound,SoundCategory.PLAYERS,1.0f,1f);
                if (cfg.chime) {
                    if (fatal) listener.playSound(at,Sound.ENTITY_GHAST_SCREAM,0.45f,1.5f);
                    else listener.playSound(at,Sound.BLOCK_AMETHYST_BLOCK_CHIME,0.22f,release?1.45f:1.15f);
                }
            }
        }
        void remove() {
            maleBar.removeAll();
            femaleBar.removeAll();
            for (UUID id:invite.members()) sessions.remove(id,this);
            menu.closeFinish(this);
        }
        void advance() {
            try { checkPair(male,female,true); }
            catch (Rejected ex) { cancel(male,ex.getMessage()); return; }
            var step=progress.advance();
            switch (step) {
                case MISSED -> { cancel(male,"missed"); return; }
                case TIMEOUT -> { cancel(male,"choice-timeout"); return; }
                case BEAT -> {
                    hearts();
                    if (cfg.reaction>0 && progress.seconds()%cfg.reaction==0) voice(false,false);
                }
                case CHOOSE -> {
                    hearts();
                    group(invite.members(),"choose-v2",Map.of("male",name(male),"semen",""+semen(),"seconds",""+cfg.choice/20));
                    menu.finish(Bukkit.getPlayer(male),this);
                }
                default -> {}
            }
            update();
        }
        void finish(Player player,boolean release) {
            check(sessions.get(player.getUniqueId())==this && player.getUniqueId().equals(male)
                    && progress.complete() && progress.choiceLeft()>0,"not-ready");
            check(!busy,"busy");
            checkPair(male,female,true);
            if (release) check(progress.desire()==100 && semen()==100,"not-full");
            BirthState priorBirth=family.need(female).birth();
            Sex babySex=ThreadLocalRandom.current().nextBoolean()?Sex.MALE:Sex.FEMALE;
            save(invite.members(),f->f.finish(male,female,cfg.rules,now(),gameTick,release,cfg.pregnancyTicks,babySex),()->{
                Player target=Bukkit.getPlayer(female);
                if (target!=null) {
                    syncRecovery(target);
                    tell(target,"recovery-started");
                    if (release && priorBirth.contraceptive()) tell(target,"pill-prevented");
                    else if (release && !priorBirth.pregnant())
                        tell(target,"pregnancy-started",Map.of("days",""+cfg.pregnancyDays,"parent",name(male)));
                }
                if (release) voice(true,false);
                for (UUID id:invite.members()) {
                    Person p=family.need(id);
                    group(List.of(id),"recorded",Map.of("total",""+p.diary().total(),"affairs",""+p.diary().affairs()));
                    if (cfg.notifySpouse && p.diary().entries().getFirst().relation()==Relation.AFFAIR)
                        group(List.of(p.spouse()),"spouse-alert",Map.of("name",name(id)));
                }
            });
            remove();
        }
    }
    void cancel(UUID id,String reason) {
        Invite i=invites.pending.get(id);
        if (i!=null) {
            invites.remove(i);
            group(i.members(),reason,Map.of());
        }
        Session s=sessions.get(id);
        if (s!=null) {
            s.remove();
            group(s.invite.members(),reason,Map.of());
        }
    }
    private void syncRecovery(Player p) {
        Person person=family.get(p.getUniqueId());
        int remaining=person==null?0:person.vitals().weakness(gameTick);
        boolean pregnant=person!=null && person.birth().pregnant() && gameTick<person.birth().dueAt();
        recovery.sync(p,pregnant?0:remaining);
        pregnancyEffects.sync(p,pregnant,!pregnant && remaining>0);
    }
    private void pulse() {
        gameTick=Bukkit.getWorlds().getFirst().getGameTime();
        if (family==null) return;
        if (tick++%10==0) {
            for (Invite i:invites.expired(now())) cancel(i.actor(),"expired");
            mailing.values().removeIf(v->v<=now());
            for (Player p:Bukkit.getOnlinePlayers()) {
                Person person=family.get(p.getUniqueId());
                syncRecovery(p);
                if (person!=null && person.birth().pregnant() && gameTick>=person.birth().dueAt()) deliverBirth(p,person);
            }
        }
        for (Session s:new HashSet<>(sessions.values())) s.advance();
    }
    private void welcome(Player p) {
        if (family==null) return;
        syncRecovery(p);
        if (!p.hasPermission(USE)) return;
        var person=family.get(p.getUniqueId());
        if (person==null) tell(p,"welcome");
        else if (!person.extras().inbox().isEmpty()) tell(p,"mail-reminder",Map.of("count",""+person.extras().inbox().size()));
    }
    @EventHandler public void join(PlayerJoinEvent e) { welcome(e.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent e) {
        cancel(e.getPlayer().getUniqueId(),"cancelled");
        recovery.sync(e.getPlayer(),0);
        pregnancyEffects.sync(e.getPlayer(),false,false);
    }
    @EventHandler public void respawn(PlayerRespawnEvent e) {
        Player p=e.getPlayer();
        sync(()->{ if (family!=null && p.isOnline()) syncRecovery(p); });
    }
    @EventHandler public void death(PlayerDeathEvent e) {
        UUID id=e.getEntity().getUniqueId();
        Session session=sessions.get(id);
        if (session!=null && session.female.equals(id)) session.fatal();
        else cancel(id,"cancelled");
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void hurt(EntityDamageEvent e) {
        if (!cfg.damage || !(e.getEntity() instanceof Player p) || e.getFinalDamage()<=0) return;
        UUID id=p.getUniqueId();
        Session s=sessions.get(id);
        if (s==null || (s.applyingDamage && s.female.equals(id))) return;
        // Give the actual death event precedence; totems can still prevent a fatal hit.
        if (s.female.equals(id) && e.getFinalDamage()>=p.getHealth())
            sync(()->{ if (sessions.get(id)==s) cancel(id,"cancelled"); });
        else cancel(id,"cancelled");
    }
    private void admin(CommandSender sender,String op) {
        if (!sender.hasPermission(ADMIN)) { tell(sender,"denied"); return; }
        if (state==null || busy) { tell(sender,"busy"); return; }
        if (op.equals("status")) {
            tell(sender,"status",Map.of("mode",cfg.storage,"count",""+state.people().size(),"rev",""+state.revision()));
            return;
        }
        if (migrated) { tell(sender,"restart"); return; }
        if (!sessions.isEmpty() || !invites.pending.isEmpty()) { tell(sender,"occupied"); return; }
        try {
            Settings next=new Settings(this);
            if (op.equals("reload")) {
                if (!next.storage.equals(cfg.storage)) { tell(sender,"restart"); return; }
                menu.closeAll();
                cfg=next;
                tell(sender,"reloaded");
                return;
            }
            if (!(sender instanceof ConsoleCommandSender)) { tell(sender,"console"); return; }
            String dest=cfg.storage.equals("local")?"mysql":"local";
            Store target=next.store(this,dest);
            Snapshot source=state;
            if (source.people().isEmpty()) { tell(sender,"empty"); return; }
            busy=true;
            tell(sender,"copying");
            io.execute(()->{
                try {
                    Snapshot original=target.load();
                    if (original.revision()!=0 || !original.people().isEmpty()) throw new IllegalStateException("Target is not empty");
                    Snapshot result=original.next(source.people());
                    target.save(original,result);
                    if (!target.load().equals(result)) throw new IllegalStateException("Verification failed");
                    sync(()->{
                        migrated=true;
                        busy=false;
                        tell(sender,"copied",Map.of("mode",dest,"count",""+source.people().size()));
                    });
                } catch (Exception e) {
                    getLogger().log(Level.SEVERE,"Storage copy failed",e);
                    sync(()->{ busy=false; tell(sender,"copy-failed"); });
                }
            });
        } catch (Exception e) {
            getLogger().log(Level.SEVERE,"Check settings",e);
            tell(sender,"bad-config");
        }
    }
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args) {
        String op=args.length==0?"":args[0].toLowerCase(Locale.ROOT);
        if (List.of("reload","status","copy-storage").contains(op)) { admin(sender,op); return true; }
        if (op.equals("givepill")) {
            try { givePill(sender,args); }
            catch (Rejected rejected) { tell(sender,rejected.getMessage()); }
            return true;
        }
        if (!(sender instanceof Player p)) { tell(sender,"player-only"); return true; }
        UUID id=p.getUniqueId();
        if (op.equals("stop") || op.equals("deny")) {
            if (sessions.containsKey(id) || invites.pending.containsKey(id)) cancel(id,"cancelled"); else tell(p,"expired");
            return true;
        }
        run(p,()->{
            switch (op) {
                case "" -> {
                    if (invites.pending.containsKey(id)) menu.invite(p,invites.pending.get(id));
                    else menu.home(p);
                }
                case "home" -> menu.home(p);
                case "pregnancy" -> pregnancyStatus(p);
                case "name" -> {
                    check(args.length>=2,"help");
                    nameBaby(p,String.join(" ",Arrays.copyOfRange(args,1,args.length)));
                }
                case "mail" -> {
                    if (args.length==1) menu.inbox(p,0);
                    else letter(p,String.join(" ",Arrays.copyOfRange(args,1,args.length)));
                }
                case "water" -> water(p);
                case "accept" -> {
                    Invite i=invites.pending.get(id);
                    check(i!=null,"expired");
                    menu.invite(p,i);
                }
                case "guide" -> menu.guide(p);
                case "sound" -> menu.sound(p);
                case "history" -> menu.history(p,0);
                case "finish" -> {
                    Session s=sessions.get(id);
                    check(s!=null && s.male.equals(id) && s.progress.complete(),"not-ready");
                    menu.finish(p,s);
                }
                case "marry","adopt" -> {
                    check(args.length==2,"help");
                    Player target=Bukkit.getPlayerExact(args[1]);
                    check(target!=null && p.canSee(target),"offline");
                    menu.propose(p,op.equals("marry")?Kind.MARRY:Kind.ADOPT,target.getUniqueId());
                }
                case "intimate" -> {
                    if (args.length==1) menu.candidates(p,Kind.INTIMATE,0);
                    else {
                        check(args.length==2,"help");
                        Player target=Bukkit.getPlayerExact(args[1]);
                        check(target!=null && p.canSee(target),"offline");
                        menu.propose(p,Kind.INTIMATE,target.getUniqueId());
                    }
                }
                default -> tell(p,"help");
            }
        });
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s,Command cmd,String label,String[] args) {
        if (args.length==1) {
            var cmds=new ArrayList<>(List.of("home","marry","adopt","accept","deny","stop","intimate","mail","water","guide","sound","history","finish","pregnancy","name"));
            if (s.hasPermission(ADMIN)) cmds.addAll(List.of("status","reload","copy-storage","givepill"));
            return cmds.stream().filter(x->x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length==2 && (args[0].equals("marry") || args[0].equals("adopt") || args[0].equals("intimate"))) return null;
        return List.of();
    }
}
