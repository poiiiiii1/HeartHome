package cn.hearthome;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.boss.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.regex.*;

final class Settings {
    final YamlConfiguration cfg,msg,gui;
    final Map<String,Material> menuMaterials;
    final Family.Rules rules;
    final long timeout,gap;
    final int duration,desire,ready,choice,reaction;
    final double behindCos;
    final boolean notifySpouse,chime;
    final String sound,finishSound,deathSound;
    final List<String> reactions;
    final double distance;
    final boolean enabled,damage;
    final BarColor color;
    final BarStyle style;
    final DateTimeFormatter format;
    final String storage;
    final List<Integer> stages;
    final int capacity,maxChars,interval;
    final int pregnancyDays;
    final long pregnancyTicks;
    final String pillItem,boyItem,girlItem;
    final boolean mail;
    private static final Pattern TAG=Pattern.compile("\\{([a-z0-9_-]+)}");
    private static YamlConfiguration read(JavaPlugin owner,String name) throws Exception {
        if (!new File(owner.getDataFolder(),name).exists()) owner.saveResource(name,false);
        var defaults=new YamlConfiguration();
        try (var in=Objects.requireNonNull(owner.getResource(name))) {
            defaults.loadFromString(new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
        var y=new YamlConfiguration();
        y.loadFromString(Files.readString(owner.getDataFolder().toPath().resolve(name)));
        return merge(y,defaults,name);
    }
    static YamlConfiguration merge(YamlConfiguration y,YamlConfiguration defaults,String name) {
        if ("messages.yml".equals(name) && "夫妻亲密".equals(y.getString("INTIMATE")))
            y.set("INTIMATE",defaults.getString("INTIMATE"));
        if ("messages.yml".equals(name)) {
            if (y.isString("voice-line")) y.set("voice-line",y.getString("voice-line")
                    .replace("[系统代演]","♪").replace("系统代演",""));
            if (!y.contains("male-progress-v2") && y.isString("not-ready")) y.set("not-ready",defaults.getString("not-ready"));
        }
        if ("gui.yml".equals(name) && !y.contains("items.status-male")) {
            // The old confirmation, meter and reward text describes different rules.
            for (String item:List.of("agree-rhythm","ask-rhythm","view-rhythm","sound-info","finish-info",
                    "release-yes","help-rhythm","help-meters","help-voices")) {
                String path="items."+item+".lore";
                if (y.isList(path)) y.set(path,defaults.getStringList(path));
            }
            if (y.isString("items.finish-info.name")) y.set("items.finish-info.name",defaults.getString("items.finish-info.name"));
        }
        for (String key:defaults.getKeys(true)) {
            Object d=defaults.get(key);
            if (!y.contains(key)) continue;
            boolean valid=d instanceof Number ? y.get(key) instanceof Number :
                    d instanceof List ? y.isList(key) : d instanceof String ? y.isString(key) :
                    d instanceof Boolean ? y.isBoolean(key) : y.isConfigurationSection(key);
            if (!valid) throw new IllegalArgumentException(name+" : "+key);
        }
        y.setDefaults(defaults);
        y.options().copyDefaults(true);
        return y;
    }
    Settings(JavaPlugin plugin) throws Exception {
        this(read(plugin,"config.yml"),read(plugin,"messages.yml"),read(plugin,"gui.yml"));
    }
    Settings(YamlConfiguration cfg,YamlConfiguration msg,YamlConfiguration gui) {
        this.cfg=cfg; this.msg=msg; this.gui=gui;
        storage=cfg.getString("storage");
        stages=List.copyOf(cfg.getIntegerList("tree.stages"));
        if (stages.size()!=3 || stages.get(0)<1 || stages.get(0)>=stages.get(1) || stages.get(1)>=stages.get(2))
            throw new IllegalArgumentException("tree.stages");
        capacity=integer("mail.capacity",1,100);
        maxChars=integer("mail.max-characters",1,200);
        interval=integer("mail.interval-seconds",1,600);
        mail=cfg.getBoolean("mail.enabled");
        pregnancyDays=integer("pregnancy.game-days",1,1000);
        pregnancyTicks=Math.multiplyExact((long)pregnancyDays,Family.Vitals.DAY);
        pillItem=cfg.getString("pregnancy.items.contraceptive-pill");
        boyItem=cfg.getString("pregnancy.items.baby-boy");
        girlItem=cfg.getString("pregnancy.items.baby-girl");
        for (String id:List.of(pillItem,boyItem,girlItem))
            if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalArgumentException("pregnancy.items");
        if (!List.of("local","mysql").contains(storage)) throw new IllegalArgumentException("storage");
        rules=new Family.Rules(cfg.getBoolean("rules.opposite-only"),cfg.getBoolean("rules.allow-gender-change-when-single"),
                integer("rules.max-children",1,500),integer("intimacy.cooldown-seconds",0,2592000)*1000L,
                cfg.getBoolean("intimacy.allow-affairs"),integer("intimacy.history-limit",1,200),integer("intimacy.semen-regen-percent-per-day",1,10000));
        timeout=integer("rules.invite-seconds",10,600)*1000L;
        gap=integer("rules.request-gap-seconds",0,600)*1000L;
        duration=integer("intimacy.duration-seconds",1,3600)*20;
        desire=Math.min(duration,integer("intimacy.desire-seconds",1,3600)*20);
        ready=integer("intimacy.ready-seconds",0,30)*20;
        choice=integer("intimacy.choice-seconds",5,120)*20;
        reaction=integer("intimacy.reaction-seconds",0,3600);
        behindCos=Math.cos(Math.toRadians(integer("intimacy.behind-angle",10,85)));
        notifySpouse=cfg.getBoolean("intimacy.notify-spouse");
        chime=cfg.getBoolean("intimacy.chime");
        sound=cfg.getString("intimacy.sound");
        finishSound=cfg.getString("intimacy.finish-sound");
        deathSound=cfg.getString("intimacy.death-sound");
        reactions=List.copyOf(msg.getStringList("reactions"));
        distance=cfg.getDouble("intimacy.distance");
        if (!(distance>=1 && distance<=128)) throw new IllegalArgumentException("intimacy.distance");
        enabled=cfg.getBoolean("intimacy.enabled"); damage=cfg.getBoolean("intimacy.cancel-on-damage");
        color=BarColor.valueOf(cfg.getString("intimacy.bar-color"));
        style=BarStyle.valueOf(cfg.getString("intimacy.bar-style"));
        format=DateTimeFormatter.ofPattern(cfg.getString("display.date-format"),Locale.CHINA)
                .withZone(ZoneId.of(cfg.getString("display.time-zone")));
        format.format(Instant.now());
        var materials=new HashMap<String,Material>();
        for (String key:gui.getConfigurationSection("items").getKeys(false)) {
            var item=Objects.requireNonNull(gui.getConfigurationSection("items."+key),key);
            if (!item.isString("material") || (item.contains("fallback-material") && !item.isString("fallback-material")))
                throw new IllegalArgumentException("gui.yml: items."+key+".material / fallback-material");
            materials.put(key,Compat.menuMaterial(item.getString("material"),item.getString("fallback-material")));
        }
        menuMaterials=Map.copyOf(materials);
        for (String layout:gui.getConfigurationSection("layout").getKeys(false)) {
            var seen=new HashSet<Integer>();
            for (var e:gui.getConfigurationSection("layout."+layout).getValues(false).entrySet()) {
                if (!(e.getValue() instanceof Integer i) || i<0 || i>=54 || !seen.add(i) ||
                        (layout.equals("list") && i>=9 && i<45 && i%9!=0 && i%9!=8))
                    throw new IllegalArgumentException("gui.yml: layout."+layout+"."+e.getKey());
            }
        }
    }
    int integer(String key,int min,int max) {
        if (!cfg.isInt(key) || cfg.getInt(key)<min || cfg.getInt(key)>max) throw new IllegalArgumentException(key);
        return cfg.getInt(key);
    }
    String render(String raw,Map<String,String> args) {
        String colored=ChatColor.translateAlternateColorCodes('&',raw);
        return TAG.matcher(colored).replaceAll(m->Matcher.quoteReplacement(args.getOrDefault(m.group(1),m.group())));
    }
    String text(String key) { return render(Objects.requireNonNull(msg.getString(key),key),Map.of()); }
    String text(String key,Map<String,String> args) { return render(Objects.requireNonNull(msg.getString(key),key),args); }
    Store store(JavaPlugin plugin,String mode) throws Exception {
        if (mode.equals("local")) return new Store.Local(plugin.getDataFolder().toPath().resolve("data.yml"));
        String host=cfg.getString("mysql.host"),db=cfg.getString("mysql.database");
        if (!host.matches("[A-Za-z0-9._-]+|\\[[a-fA-F0-9:]+]") || !db.matches("[A-Za-z0-9_-]+"))
            throw new IllegalArgumentException("mysql.host / mysql.database");
        String url="jdbc:mysql://"+host+":"+integer("mysql.port",1,65535)+"/"+db;
        Properties properties=new Properties();
        String env=cfg.getString("mysql.password-env");
        String pass=env.isBlank()?cfg.getString("mysql.password"):System.getenv(env);
        if (pass==null) throw new IllegalArgumentException("mysql.password-env missing");
        properties.setProperty("user",cfg.getString("mysql.user"));
        properties.setProperty("password",pass);
        properties.setProperty("sslMode",cfg.getString("mysql.ssl-mode"));
        properties.setProperty("connectTimeout",String.valueOf(integer("mysql.connect-timeout-ms",500,30000)));
        properties.setProperty("socketTimeout",String.valueOf(integer("mysql.socket-timeout-ms",500,30000)));
        properties.setProperty("characterEncoding","UTF-8");
        Class<?> type;
        try { type=Class.forName("com.mysql.cj.jdbc.Driver"); }
        catch (ClassNotFoundException missing) {
            var file=plugin.getDataFolder().toPath().resolve("mysql-connector-j.jar");
            if (!Files.isRegularFile(file)) throw new IOException("Install MySQL Connector/J as plugins/HeartHome/mysql-connector-j.jar",missing);
            var loader=new java.net.URLClassLoader(new java.net.URL[]{file.toUri().toURL()},getClass().getClassLoader());
            type=Class.forName("com.mysql.cj.jdbc.Driver",true,loader);
        }
        Driver driver=(Driver)type.getDeclaredConstructor().newInstance();
        return new Store.Sql(()->driver.connect(url,properties),cfg.getString("mysql.prefix"),true);
    }
}
