package cn.hearthome;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Material;
import java.nio.file.*;
import java.util.*;
import java.sql.*;
import static cn.hearthome.Family.*;
import static cn.hearthome.Store.Snapshot;

public final class FamilyTest {
    static int checks;
    static void expect(boolean value) {
        checks++;
        if (!value) throw new AssertionError("Failed: "+checks);
    }
    static void rejects(String key,Runnable action) {
        try { action.run(); throw new AssertionError("Expected refusal "+key); }
        catch (Rejected r) { expect(key.equals(r.getMessage())); }
    }
    static YamlConfiguration read(String name) throws Exception {
        var y=new YamlConfiguration();
        try (var in=FamilyTest.class.getResourceAsStream("/"+name+".yml")) {
            y.loadFromString(new String(Objects.requireNonNull(in).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
        }
        return y;
    }
    static void storage(Store target,Snapshot source) throws Exception {
        var zero=target.load();
        expect(zero.revision()==0);
        target.save(zero,source);
        expect(target.load().equals(source));
        try { target.save(zero,source); throw new AssertionError("Stale overwrite"); }
        catch (IllegalStateException | java.io.IOException expected) { checks++; }
        var changed=new HashMap<>(source.people());
        Family f=new Family(changed);
        var spouse=changed.keySet().stream().filter(x->f.need(x).spouse()!=null).findFirst().orElseThrow();
        f.water(spouse,"2026-12-21");
        f.send(spouse,"中文 / Happy birthday 🎂",3);
        var update=source.next(changed);
        target.save(source,update);
        expect(target.load().equals(update));
        f.leave(spouse);
        var dissolved=update.next(changed);
        target.save(update,dissolved);
        expect(target.load().equals(dissolved));
        expect(dissolved.people().values().stream().allMatch(Person::free));
        expect(dissolved.people().values().stream().allMatch(q->q.extras().water()==0));
    }
    public static void main(String[] args) throws Exception {
        var c=new Settings(read("config"),read("messages"),read("gui"));
        expect(c.menuMaterials.get("tree2")!=null && c.menuMaterials.get("tree3")!=null);
        expect(Compat.menuMaterial("CHERRY_LEAVES",null)==Optional.ofNullable(Material.getMaterial("CHERRY_LEAVES")).orElse(Material.OAK_LEAVES));
        expect(Compat.menuMaterial("CHERRY_SAPLING",null)==Optional.ofNullable(Material.getMaterial("CHERRY_SAPLING")).orElse(Material.OAK_SAPLING));
        expect(Compat.menuMaterial("FUTURE_TEST_ITEM","BOOK")==Material.BOOK);
        expect(Compat.menuMaterial("FUTURE_TEST_ITEM",null)==Material.PAPER);
        expect(Compat.menuMaterial("BOOK","PAPER")==Material.BOOK);
        expect(c.gui.getInt("layout.confirm.yes")==30 && c.gui.getInt("layout.confirm.no")==32);
        for (String slot:"profile relationship family tree mail invite adopt intimate leave close guide sound history finish vitals pregnancy".split(" "))
            expect(c.gui.isInt("layout.home."+slot));
        for (String item:("border corner close back male female gender-help profile mail pending empty marry guide family "+
                "couple child adopt intimate stop leave divorce candidate release member release-check letter clear write prev next "+
                "nothing confirm accept waiting deny ask-MARRY ask-ADOPT ask-INTIMATE view-MARRY view-ADOPT view-INTIMATE manual partner partners sound sound-info sound-public sound-private history entry status-male status-female finish-open finish-info release-locked release-yes release-no ask-rhythm view-rhythm tree0 tree1 tree2 tree3 pregnancy-button pregnant not-pregnant pill-info").split(" ")) {
            expect(c.gui.isString("items."+item+".name") && c.gui.isList("items."+item+".lore"));
        }
        for (String key:"home gender confirm invite list-MARRY list-ADOPT members inbox list-INTIMATE sound history finish guide pregnancy".split(" "))
            expect(c.gui.isString("titles."+key));
        for (String topic:c.gui.getConfigurationSection("layout.book").getKeys(false))
            expect(c.gui.isList("items."+topic+".lore"));
        var oldConfig=read("config");
        oldConfig.set("intimacy.history-limit",null);
        oldConfig.set("intimacy.duration-seconds",10);
        var oldGui=read("gui");
        oldGui.set("items.agree-rhythm",null);
        oldGui.set("layout.book",null);
        oldGui.set("layout.home.guide",null);
        var merged=new Settings(Settings.merge(oldConfig,read("config"),"config.yml"),c.msg,
                Settings.merge(oldGui,read("gui"),"gui.yml"));
        expect(merged.duration==200 && merged.desire==200 && merged.rules.historyLimit()==30);
        expect(merged.gui.getInt("layout.home.guide")==4 && merged.gui.getInt("layout.book.back")==49);
        expect(merged.gui.getStringList("items.agree-rhythm.lore").size()>=3);
        var invalid=read("gui");
        invalid.set("layout.confirm.no",30);
        try { new Settings(read("config"),read("messages"),invalid); throw new AssertionError("Collision not detected"); }
        catch (IllegalArgumentException expected) { checks++; }
        expect(read("plugin").getString("main").equals("cn.hearthome.HeartHome"));
        expect(c.duration==300 && c.distance==5 && c.rules.regenPerDay()==100 && c.pregnancyDays==10 && c.pregnancyTicks==240000);
        Progress progress=new Progress(600,400,60,400);
        expect(progress.percent()==0 && progress.remaining()==30 && !progress.complete());
        expect(!progress.press());
        for (int i=0;i<30;i++) progress.advance();
        expect(!progress.pressed() && progress.preparation()==0);
        for (int i=0;i<30;i++) {
            progress.press();
            for (int n=0;n<9;n++) expect(progress.advance()==Progress.Step.RUNNING);
            expect(progress.advance()==(i==29?Progress.Step.CHOOSE:Progress.Step.BEAT));
            if (i==14) expect(progress.percent()==50 && progress.desire()==75 && progress.remaining()==15);
            if (i==19) expect(progress.desire()==100 && !progress.complete());
        }
        expect(!progress.press());
        expect(progress.complete() && progress.percent()==100 && progress.desire()==100 && progress.choiceLeft()==20);
        for (int i=0;i<199;i++) progress.advance();
        expect(progress.advance()==Progress.Step.TIMEOUT);
        Progress missed=new Progress(60,40,0,100);
        expect(missed.press() && missed.press());
        for (int i=0;i<19;i++) missed.advance();
        expect(missed.advance()==Progress.Step.MISSED && missed.seconds()==1);
        expect(Progress.onBed(true,true,0.5625));
        expect(!Progress.onBed(false,true,0.5625) && !Progress.onBed(true,false,0.5625));
        expect(!Progress.onBed(true,true,0.8));
        for (int yaw:new int[]{0,90,180,-90,360,765}) {
            double x=Math.sin(Math.toRadians(yaw)), z=-Math.cos(Math.toRadians(yaw));
            expect(Progress.behind(x,z,yaw,c.behindCos));
            expect(!Progress.behind(-x,-z,yaw,c.behindCos));
            expect(!Progress.behind(z,-x,yaw,c.behindCos));
        }
        expect(!Progress.behind(0,0,0,c.behindCos));
        expect(c.text("male-progress-v2",Map.of("semen","50","remaining","15")).contains("50%"));
        expect(!c.text("female-progress").contains("精液值"));
        expect(Vitals.FRESH.semen(0)==100);
        var v=Vitals.FRESH.consume(1000,100);
        expect(v.semen(1000)==0 && v.semen(13000)==50 && v.semen(24999)==99 && v.semen(25000)==100);
        rejects("not-full",()->v.consume(24999,100));
        expect(v.consume(25000,50).semen(49000)==50 && v.consume(25000,200).semen(37000)==100);
        expect(v.recoverAfter(900).weakness(900)==24000 && v.recoverAfter(900).weakness(24900)==0);
        var data=new HashMap<UUID,Person>();
        var f=new Family(data);
        var rules=new Rules(true,true,2,300000,true,3,100);
        UUID mother=UUID.randomUUID(),father=UUID.randomUUID();
        var birthData=new HashMap<UUID,Person>();
        var births=new Family(birthData);
        births.register(mother,"Mira",Sex.FEMALE,rules);
        births.register(father,"Finn",Sex.MALE,rules);
        births.apply(Kind.MARRY,mother,father,null,rules,1000);
        births.finish(mother,father,rules,1000,0,true,Vitals.DAY*10,Sex.FEMALE);
        BirthState pending=births.need(mother).birth();
        expect(pending.pregnant() && pending.dueAt()==Vitals.DAY*10 && pending.father().equals(father)
                && pending.childId()!=null && pending.childSex()==Sex.FEMALE && !pending.contraceptive());
        births.validate();
        Snapshot pregnantSnapshot=new Snapshot(1,new HashMap<>(birthData));
        rejects("changed",()->births.deliver(mother,pending,pending.dueAt()-1));
        births.deliver(mother,pending,pending.dueAt());
        expect(!births.need(mother).birth().pregnant());
        births.bear(mother,father,pending.childId(),"Mira Jr",pending.childSex());
        births.validate();
        expect(births.need(pending.childId()).parent(mother) && births.need(pending.childId()).parent(father));
        births.bear(mother,father,pending.childId(),"Mira",pending.childSex());
        expect(births.need(pending.childId()).name().equals("Mira"));
        var protectedData=new HashMap<UUID,Person>();
        var protectedFamily=new Family(protectedData);
        protectedFamily.register(mother,"Mira",Sex.FEMALE,rules);
        protectedFamily.register(father,"Finn",Sex.MALE,rules);
        protectedFamily.protect(mother);
        protectedFamily.finish(mother,father,rules,1000,0,true,Vitals.DAY*10,Sex.MALE);
        expect(!protectedFamily.need(mother).birth().pregnant() && !protectedFamily.need(mother).birth().contraceptive());
        protectedFamily.validate();
        UUID a=UUID.randomUUID(),b=UUID.randomUUID(),kid=UUID.randomUUID(),girl=UUID.randomUUID(),other=UUID.randomUUID();
        f.register(a,"Alex",Sex.MALE,rules);
        f.register(b,"Bea",Sex.FEMALE,rules);
        f.register(kid,"Kid",Sex.MALE,rules);
        f.register(girl,"Dora",Sex.FEMALE,rules);
        f.register(other,"Sky",Sex.MALE,rules);
        var invites=new Invites();
        var i=invites.create(Kind.MARRY,a,b,null,100,200,0);
        rejects("occupied",()->invites.create(Kind.MARRY,b,kid,null,110,200,0));
        rejects("expired",()->invites.approve(i,a,101));
        rejects("expired",()->invites.approve(i,b,300));
        expect(invites.expired(310).size()==1);
        invites.remove(i);
        var j=invites.create(Kind.ADOPT,a,kid,b,100,200,0);
        expect(!invites.approve(j,kid,120));
        rejects("expired",()->invites.approve(j,kid,122));
        expect(invites.approve(j,b,130) && invites.pending.isEmpty());
        rejects("expired",()->invites.approve(j,b,135));
        rejects("self",()->f.apply(Kind.MARRY,a,a,null,rules,100));
        rejects("opposite",()->f.apply(Kind.MARRY,a,kid,null,rules,100));
        f.apply(Kind.MARRY,a,b,null,rules,100);
        rejects("not-free",()->f.apply(Kind.MARRY,a,girl,null,rules,120));
        rejects("couple",()->f.apply(Kind.ADOPT,a,kid,other,rules,120));
        f.apply(Kind.ADOPT,a,kid,b,rules,200);
        f.apply(Kind.ADOPT,b,girl,a,rules,200);
        rejects("full",()->f.apply(Kind.ADOPT,a,other,b,rules,220));
        rejects("locked",()->f.register(kid,"Kid",Sex.FEMALE,rules));
        rejects("not-free",()->f.apply(Kind.MARRY,kid,girl,null,rules,200));
        rejects("adult-pair",()->f.finish(kid,b,rules,200,1000,false));
        f.finish(b,a,rules,500,1000,false);
        rejects("cooldown",()->f.finish(a,b,rules,600,1000,true));
        expect(f.need(a).times()==1 && f.need(b).times()==1);
        f.water(kid,"2026-12-20");
        rejects("watered",()->f.water(kid,"2026-12-20"));
        f.water(b,"2026-12-20");
        f.water(a,"2026-12-20");
        expect(f.growth(girl)==3 && f.growth(kid)==3);
        f.send(a,"one",2); f.send(kid,"two",2); f.send(girl,"123",2);
        expect(f.need(b).extras().inbox().equals(List.of("123","two")));
        f.validate();
        expect(Panel.value(f,c,a,"spouse",0,1000).equals("Bea"));
        expect(Panel.value(f,c,kid,"father",0,1000).equals("Alex"));
        expect(Panel.value(f,c,girl,"mother",0,1000).equals("Bea"));
        expect(Panel.value(f,c,girl,"status",0,1000).equals("女儿"));
        expect(Panel.value(f,c,kid,"tree_stage",0,1000).equals("抽枝"));
        expect(Panel.value(f,c,a,"intimacy_progress",64,1000).equals("64"));
        for (String key:"gender status married spouse since days parents father mother children child_count members tree_growth tree_stage tree_next watered mail_count intimacy_count intimacy_progress intimacy_cooldown pregnant pregnancy_days pregnancy_parent pregnancy_baby_sex contraceptive_ready".split(" "))
            for (UUID id:List.of(a,kid,other,UUID.randomUUID())) expect(Panel.value(f,c,id,key,0,1000)!=null);
        rejects("adult-pair",()->f.finish(a,other,rules,400000,1000,true));
        rejects("adult-pair",()->f.finish(other,girl,rules,400000,1000,true));
        rejects("self",()->f.finish(a,a,rules,400000,1000,false));
        rejects("adult-pair",()->f.sound(girl,true));
        f.sound(b,true);
        expect(!f.broadcast(b,other));
        f.sound(other,true);
        expect(f.broadcast(b,other));
        f.sound(b,false);
        expect(!f.broadcast(b,other));
        var monogamy=new Rules(true,true,2,300000,false,3,100);
        rejects("affair-disabled",()->f.finish(other,b,monogamy,400000,1000,true));
        rejects("cooldown",()->f.finish(other,b,rules,10000,1000,true));
        f.finish(other,b,rules,400000,1000,true);
        expect(f.need(b).diary().affairs()==1 && f.need(other).diary().affairs()==0);
        expect(f.need(b).diary().entries().get(0).relation()==Relation.AFFAIR);
        expect(f.need(other).diary().entries().get(0).relation()==Relation.GUEST);
        expect(f.need(other).diary().entries().get(0).release());
        expect(f.need(b).times()==1 && f.need(a).times()==1 && f.need(a).diary().entries().size()==1);
        expect(Panel.value(f,c,b,"affair_count",0,1000).equals("1"));
        expect(Panel.value(f,c,b,"intimacy_total",0,1000).equals("2"));
        expect(Panel.value(f,c,other,"voice_public",0,1000).equals("true"));
        rejects("cooldown",()->f.finish(a,b,rules,400001,1000,true));
        expect(Panel.value(f,c,other,"semen",80,13000).equals("50"));
        expect(Panel.value(f,c,kid,"semen",0,13000).equals("0"));
        expect(Panel.value(f,c,b,"semen",0,13000).equals("0"));
        expect(Panel.value(f,c,b,"recovery_seconds",0,13000).equals("600"));
        expect(f.need(a).vitals().semen(1000)==100);
        var before=Map.copyOf(data);
        rejects("not-full",()->f.finish(b,other,rules,800000,24999,true));
        expect(before.equals(data));
        Family swapped=new Family(new HashMap<>(data));
        swapped.finish(b,other,rules,800000,25000,true);
        expect(swapped.need(other).vitals().semen(25000)==0 && swapped.need(b).vitals().weakness(25000)==24000);
        f.fatal(other,b);
        expect(Panel.value(f,c,other,"intimacy_kills",0,13000).equals("1"));
        expect(Panel.value(f,c,b,"intimacy_deaths",0,13000).equals("1"));
        expect(f.need(b).diary().total()==2 && f.need(other).diary().total()==1);
        expect(f.need(other).vitals().semen(13000)==50 && f.need(b).vitals().weakness(13000)==12000);
        var snap=new Snapshot(1,data);
        var copy=new HashMap<>(data);
        var trial=new Family(copy);
        trial.leave(a);
        expect(trial.need(b).vitals().deaths()==1);
        expect(trial.need(b).diary().affairs()==0 && trial.need(b).diary().total()==2);
        rejects("cooldown",()->trial.finish(other,b,rules,400001,1000,true));
        trial.finish(other,b,monogamy,800000,1000,false);
        expect(trial.need(b).diary().entries().get(0).relation()==Relation.SINGLE);
        trial.apply(Kind.MARRY,a,b,null,rules,810000);
        trial.apply(Kind.MARRY,other,girl,null,rules,810000);
        trial.finish(other,b,rules,1200000,1000,false);
        expect(trial.need(b).diary().affairs()==1 && trial.need(other).diary().affairs()==1);
        expect(trial.need(b).diary().entries().size()==3 && trial.need(b).diary().total()==4);
        expect(trial.need(a).diary().affairs()==0 && trial.need(girl).diary().affairs()==0);
        trial.validate();
        var index=new Family(snap.people(),true);
        expect(index.kids(b).equals(f.kids(b)) && index.kids(a).equals(f.kids(a)));
        expect(index.members(girl).containsAll(List.of(a,b,kid,girl)));
        f.release(a,kid);
        rejects("watered",()->{f.apply(Kind.ADOPT,a,kid,b,rules,1000);f.water(kid,"2026-12-20");});
        f.clear(b);
        expect(f.need(b).extras().inbox().isEmpty());
        var path=Files.createTempDirectory(Path.of(args[0]),"family-test-").resolve("data.yml");
        storage(new Store.Local(path),snap);
        storage(new Store.Local(path.resolveSibling("pregnancy.yml")),pregnantSnapshot);
        expect(Files.exists(path.resolveSibling("data.yml.bak")));
        var old=new YamlConfiguration();
        old.loadFromString(Files.readString(path));
        old.set("schema",2);
        Files.writeString(path,old.saveToString());
        var v2=new Store.Local(path).load();
        expect(v2.people().get(b).vitals().equals(Vitals.FRESH));
        expect(v2.people().get(b).diary().total()==2);
        old.set("schema",1);
        for (UUID id:data.keySet()) for (String field:List.of("affair-count","total","voice-public","history"))
            old.set("players."+id+"."+field,null);
        Files.writeString(path,old.saveToString());
        var upgrade=new Store.Local(path);
        var prior=upgrade.load();
        expect(prior.people().get(b).diary().equals(Diary.NONE));
        upgrade.save(prior,prior.next(snap.people()));
        expect(upgrade.load().people().equals(snap.people()));
        Files.writeString(path,"schema: 1");
        try { new Store.Local(path).load(); throw new AssertionError("Corruption not detected"); }
        catch(java.io.IOException expected) { checks++; }
        String url="jdbc:h2:mem:home;MODE=MySQL;DB_CLOSE_DELAY=-1";
        var sql=new Store.Sql(()->DriverManager.getConnection(url),"hh_",true);
        storage(sql,snap);
        String pregnantUrl="jdbc:h2:mem:pregnant;MODE=MySQL;DB_CLOSE_DELAY=-1";
        storage(new Store.Sql(()->DriverManager.getConnection(pregnantUrl),"hh_",true),pregnantSnapshot);
        String legacyUrl="jdbc:h2:mem:legacy;MODE=MySQL;DB_CLOSE_DELAY=-1";
        try (Connection con=DriverManager.getConnection(legacyUrl); Statement s=con.createStatement()) {
            s.executeUpdate("CREATE TABLE hh_reproductive (uuid CHAR(36) PRIMARY KEY, pregnancy_father CHAR(36), due_tick BIGINT NOT NULL, baby_sex VARCHAR(8), contraceptive BOOLEAN NOT NULL)");
        }
        expect(new Store.Sql(()->DriverManager.getConnection(legacyUrl),"hh_",true).load().people().isEmpty());
        var current=sql.load();
        try (Connection con=DriverManager.getConnection(url); Statement s=con.createStatement()) {
            s.executeUpdate("ALTER TABLE hh_meta ADD CONSTRAINT reject_write CHECK (revision<4)");
        }
        try { sql.save(current,current.next(snap.people())); throw new AssertionError("Expected SQL error"); }
        catch (SQLException expected) { checks++; }
        expect(sql.load().equals(current));
        System.out.println("PASS: "+checks+" checks, local YAML and H2 MySQL-mode rollback included");
    }
}
