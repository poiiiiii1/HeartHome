package cn.hearthome;

import java.util.*;
import java.time.*;
import java.util.stream.Collectors;
import org.bukkit.OfflinePlayer;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import static cn.hearthome.Family.*;

final class Panel extends PlaceholderExpansion {
    private final HeartHome plugin;
    private Panel(HeartHome plugin) { this.plugin=plugin; }
    static Runnable attach(HeartHome owner) {
        var instance=new Panel(owner);
        if (!instance.register()) throw new IllegalStateException("Placeholder identifier already registered");
        return instance::unregister;
    }
    @Override public String getIdentifier() { return "hearthome"; }
    @Override public String getAuthor() { return "HeartHome"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }
    @Override public String onRequest(OfflinePlayer user,String params) {
        Family f=plugin.family;
        if (user==null || f==null) return "";
        UUID id=user.getUniqueId();
        var session=plugin.sessions.get(id);
        if (params.equalsIgnoreCase("desire")) return session==null?"0":""+session.progress.desire();
        return value(f,plugin.cfg,id,params,session==null?0:session.percent(),plugin.gameTick);
    }
    static String value(Family f,Settings c,UUID id,String key,int percent,long tick) {
        Person p=f.get(id);
        String none=c.text("none");
        boolean married=p!=null && p.spouse()!=null, child=p!=null && p.child();
        BirthState birth=p==null?BirthState.NONE:p.birth();
        int water=p==null?0:f.growth(id);
        int stage=(int)c.stages.stream().filter(t->water>=t).count();
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "gender" -> p==null?none:c.text(p.sex().name());
            case "status" -> c.text(p==null?"unset":child?(p.sex()==Sex.MALE?"son":"daughter"):
                    married?"married-label":!f.kids(id).isEmpty()?"single-parent-label":"single");
            case "married" -> ""+married;
            case "spouse" -> married?f.need(p.spouse()).name():none;
            case "since" -> married?c.format.format(Instant.ofEpochMilli(p.since())):none;
            case "days" -> married?""+Math.max(0,(System.currentTimeMillis()-p.since())/86400000L):"0";
            case "parents" -> child?f.need(p.first()).name()+" / "+f.need(p.second()).name():none;
            case "father","mother" -> {
                Sex sex=key.equalsIgnoreCase("father")?Sex.MALE:Sex.FEMALE;
                yield child?List.of(f.need(p.first()),f.need(p.second())).stream().filter(a->a.sex()==sex)
                        .map(Person::name).reduce((a,b)->a+" / "+b).orElse(none):none;
            }
            case "children" -> {
                String names=p!=null?f.kids(id).stream().map(x->f.need(x).name()).collect(Collectors.joining(", ")):"";
                yield names.isEmpty()?none:names;
            }
            case "child_count" -> p==null?"0":""+f.kids(id).size();
            case "members" -> p==null || (p.free() && f.kids(id).isEmpty())?none:f.members(id).stream().map(x->f.need(x).name()).collect(Collectors.joining(", "));
            case "tree_growth" -> ""+water;
            case "tree_stage" -> p==null || (p.free() && f.kids(id).isEmpty())?none:c.text("stage"+stage);
            case "tree_next" -> stage==3?"0":""+(c.stages.get(stage)-water);
            case "watered" -> ""+(p!=null && LocalDate.now(c.format.getZone()).toString().equals(p.extras().watered()));
            case "mail_count" -> p==null?"0":""+p.extras().inbox().size();
            case "intimacy_count" -> married?""+p.times():"0";
            case "intimacy_progress" -> ""+percent;
            case "intimacy_cooldown" -> p==null?"0":""+p.cooldown(c.rules,System.currentTimeMillis());
            case "semen" -> p!=null && !child && p.sex()==Sex.MALE?""+p.vitals().semen(tick):"0";
            case "intimacy_kills" -> p==null?"0":""+p.vitals().kills();
            case "intimacy_deaths" -> p==null?"0":""+p.vitals().deaths();
            case "recovery_seconds" -> p==null?"0":""+((p.vitals().weakness(tick)+19)/20);
            case "pregnant" -> ""+(birth.pregnant() && tick<birth.dueAt());
            case "pregnancy_days" -> birth.pregnant()?""+Math.max(0,(birth.dueAt()-tick+Vitals.DAY-1)/Vitals.DAY):"0";
            case "pregnancy_parent" -> birth.pregnant()?f.need(birth.father()).name():none;
            case "pregnancy_baby_sex" -> birth.pregnant()?c.text(birth.childSex()==Sex.MALE?"son":"daughter"):none;
            case "contraceptive_ready" -> ""+birth.contraceptive();
            case "intimacy_total" -> p==null?"0":""+p.diary().total();
            case "affair_count" -> married?""+p.diary().affairs():"0";
            case "voice_public" -> ""+(p!=null && p.diary().broadcast());
            default -> null;
        };
    }
}
