package cn.hearthome;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import static cn.hearthome.Family.*;
import static java.nio.file.StandardCopyOption.*;

interface Store {
    record Snapshot(long revision, Map<UUID,Person> people) {
        public Snapshot {
            if (revision<0 || (revision==0 && !people.isEmpty())) throw new IllegalStateException("Invalid revision");
            people=Map.copyOf(people);
            new Family(people).validate();
        }
        Snapshot next(Map<UUID,Person> updated) { return new Snapshot(Math.incrementExact(revision),updated); }
    }
    Snapshot load() throws Exception;
    void save(Snapshot before, Snapshot after) throws Exception;
    static String str(UUID u) { return u==null?null:u.toString(); }
    static UUID uuid(String v) { return v==null?null:UUID.fromString(v); }
    static void checkRevision(long disk,Snapshot before,Snapshot after) {
        if (disk!=before.revision() || disk+1!=after.revision() || !after.people().keySet().containsAll(before.people().keySet()))
            throw new IllegalStateException("Storage revision mismatch. Stop other writers and restart.");
    }

    final class Local implements Store {
        private final Path path,backup;
        Local(Path path) {
            this.path=path;
            backup=path.resolveSibling(path.getFileName()+".bak");
        }
        private static long number(ConfigurationSection s,String key) throws IOException {
            if (!s.isInt(key) && !s.isLong(key)) throw new IOException("Invalid number: "+key);
            return s.getLong(key);
        }
        private static Diary readDiary(ConfigurationSection s) throws IOException {
            if (!s.isBoolean("voice-public") || !s.isList("history")) throw new IOException("Incomplete diary");
            return new Diary(Math.toIntExact(number(s,"affair-count")),Math.toIntExact(number(s,"total")),
                    s.getBoolean("voice-public"),s.getStringList("history").stream().map(Entry::read).toList());
        }
        private static BirthState readBirth(ConfigurationSection s,long schema,UUID owner) throws IOException {
            if (schema<4) return BirthState.NONE;
            long due=number(s,"pregnancy-due");
            UUID father=uuid(s.getString("pregnancy-father"));
            Sex sex=s.getString("pregnancy-sex")==null?null:Sex.valueOf(s.getString("pregnancy-sex"));
            UUID child=schema>=5?uuid(s.getString("pregnancy-child")):
                    due>0?UUID.nameUUIDFromBytes((owner+":pregnancy:"+father+":"+due).getBytes(StandardCharsets.UTF_8)):null;
            return new BirthState(father,child,due,sex,s.getBoolean("contraceptive"));
        }
        public Snapshot load() throws Exception {
            if (Files.notExists(path) && Files.notExists(backup)) return new Snapshot(0,Map.of());
            var y=new YamlConfiguration();
            y.loadFromString(Files.readString(path,StandardCharsets.UTF_8));
            long schema=number(y,"schema");
            if ((schema<1 || schema>5) || !y.isConfigurationSection("players")) throw new IOException("Invalid data.yml");
            var result=new HashMap<UUID,Person>();
            var players=y.getConfigurationSection("players");
            for (String key:players.getKeys(false)) {
                var s=Objects.requireNonNull(players.getConfigurationSection(key));
                Person p=new Person(s.getString("name"),Sex.valueOf(s.getString("sex")),uuid(s.getString("spouse")),
                        number(s,"since"),uuid(s.getString("parent1")),uuid(s.getString("parent2")),
                        Math.toIntExact(number(s,"times")),number(s,"last"),new Keepsakes(Math.toIntExact(number(s,"water")),
                        Objects.requireNonNull(s.getString("watered")),s.getStringList("inbox")),
                        schema==1?Diary.NONE:readDiary(s),schema<3?Vitals.FRESH:
                        new Vitals(number(s,"spent-at"),number(s,"full-at"),number(s,"weak-until"),
                                Math.toIntExact(number(s,"kills")),Math.toIntExact(number(s,"deaths"))),
                        readBirth(s,schema,UUID.fromString(key)));
                if (result.put(UUID.fromString(key),p)!=null) throw new IOException("Duplicate UUID");
            }
            if (number(y,"count")!=result.size()) throw new IOException("Incomplete data.yml");
            return new Snapshot(number(y,"revision"),result);
        }
        public void save(Snapshot before, Snapshot after) throws Exception {
            if (!load().equals(before)) throw new IOException("Local file changed; refusing to overwrite");
            checkRevision(before.revision(),before,after);
            var y=new YamlConfiguration();
            y.set("schema",5);
            y.set("revision",after.revision());
            y.set("count",after.people().size());
            var players=y.createSection("players");
            after.people().forEach((id,p)->{
                var s=players.createSection(id.toString());
                s.set("name",p.name()); s.set("sex",p.sex().name());
                s.set("spouse",str(p.spouse())); s.set("since",p.since());
                s.set("parent1",str(p.first())); s.set("parent2",str(p.second()));
                s.set("times",p.times()); s.set("last",p.last());
                s.set("affair-count",p.diary().affairs()); s.set("total",p.diary().total());
                s.set("voice-public",p.diary().broadcast());
                var v=p.vitals();
                s.set("spent-at",v.spentAt()); s.set("full-at",v.fullAt()); s.set("weak-until",v.weakUntil());
                s.set("kills",v.kills()); s.set("deaths",v.deaths());
                var birth=p.birth();
                s.set("pregnancy-father",str(birth.father())); s.set("pregnancy-due",birth.dueAt());
                s.set("pregnancy-child",str(birth.childId()));
                s.set("pregnancy-sex",birth.childSex()==null?null:birth.childSex().name());
                s.set("contraceptive",birth.contraceptive());
                s.set("history",new ArrayList<>(p.diary().entries().stream().map(Entry::encode).toList()));
                s.set("water",p.extras().water()); s.set("watered",p.extras().watered());
                s.set("inbox",new ArrayList<>(p.extras().inbox()));
            });
            Path temp=Files.createTempFile(path.getParent(),"family-",".tmp");
            try {
                try (var out=new FileOutputStream(temp.toFile())) {
                    out.write(y.saveToString().getBytes(StandardCharsets.UTF_8));
                    out.getFD().sync();
                }
                if (Files.exists(path)) {
                    var bakTemp=path.resolveSibling("data.yml.bak.tmp");
                    Files.copy(path,bakTemp,REPLACE_EXISTING);
                    Files.move(bakTemp,backup,ATOMIC_MOVE,REPLACE_EXISTING);
                }
                Files.move(temp,path,ATOMIC_MOVE,REPLACE_EXISTING);
            } finally { Files.deleteIfExists(temp); }
        }
    }

    @FunctionalInterface interface Connections { Connection open() throws SQLException; }

    final class Sql implements Store {
        private final Connections factory;
        private final String players,meta,affairs,vitals,reproductive,engine;
        Sql(Connections factory,String prefix,boolean mysql) {
            if (!prefix.matches("[A-Za-z][A-Za-z0-9_]{0,39}")) throw new IllegalArgumentException("mysql.prefix");
            this.factory=factory;
            players=prefix+"players";
            meta=prefix+"meta";
            affairs=prefix+"affairs";
            vitals=prefix+"vitals";
            reproductive=prefix+"reproductive";
            engine=mysql?" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4":"";
        }
        private long lock(Statement s) throws SQLException {
            try (ResultSet r=s.executeQuery("SELECT revision FROM "+meta+" WHERE id=1 FOR UPDATE")) {
                if (!r.next()) throw new SQLException("Missing revision");
                return r.getLong(1);
            }
        }
        public Snapshot load() throws SQLException {
            try (Connection c=factory.open(); Statement s=c.createStatement()) {
                s.executeUpdate("CREATE TABLE IF NOT EXISTS "+meta+" (id INT PRIMARY KEY, revision BIGINT NOT NULL)"+engine);
                s.executeUpdate("CREATE TABLE IF NOT EXISTS "+players+" (uuid CHAR(36) PRIMARY KEY, nickname VARCHAR(64) NOT NULL, "
                        +"sex VARCHAR(8) NOT NULL, spouse CHAR(36), married_at BIGINT NOT NULL, parent_a CHAR(36), parent_b CHAR(36), "
                        +"intimacy_count INT NOT NULL, last_intimacy BIGINT NOT NULL, water INT NOT NULL, watered VARCHAR(20) NOT NULL, inbox MEDIUMTEXT NOT NULL)"+engine);
                s.executeUpdate("CREATE TABLE IF NOT EXISTS "+affairs+" (uuid CHAR(36) PRIMARY KEY, "
                        +"affair_count INT NOT NULL, total_count INT NOT NULL, voice_public BOOLEAN NOT NULL, history_data MEDIUMTEXT NOT NULL)"+engine);
                s.executeUpdate("CREATE TABLE IF NOT EXISTS "+vitals+" (uuid CHAR(36) PRIMARY KEY, "
                        +"spent_tick BIGINT NOT NULL, full_tick BIGINT NOT NULL, weak_until BIGINT NOT NULL, "
                        +"kill_count INT NOT NULL, death_count INT NOT NULL)"+engine);
                s.executeUpdate("CREATE TABLE IF NOT EXISTS "+reproductive+" (uuid CHAR(36) PRIMARY KEY, "
                        +"pregnancy_child CHAR(36), pregnancy_father CHAR(36), due_tick BIGINT NOT NULL, baby_sex VARCHAR(8), contraceptive BOOLEAN NOT NULL)"+engine);
                boolean hasChild=false;
                for (String tableName:List.of(reproductive,reproductive.toUpperCase(Locale.ROOT),reproductive.toLowerCase(Locale.ROOT)))
                    try (ResultSet columns=c.getMetaData().getColumns(null,null,tableName,null)) {
                        while (columns.next()) if (reproductive.equalsIgnoreCase(columns.getString("TABLE_NAME")) &&
                                "pregnancy_child".equalsIgnoreCase(columns.getString("COLUMN_NAME"))) hasChild=true;
                    }
                if (!hasChild) s.executeUpdate("ALTER TABLE "+reproductive+" ADD COLUMN pregnancy_child CHAR(36)");
                s.executeUpdate("INSERT INTO "+meta+" (id, revision) VALUES (1,0) ON DUPLICATE KEY UPDATE id=1");
                c.setAutoCommit(false);
                try {
                    long rev=lock(s);
                    var result=new HashMap<UUID,Person>();
                    try (ResultSet r=s.executeQuery("SELECT uuid,nickname,sex,spouse,married_at,parent_a,parent_b,intimacy_count,last_intimacy,water,watered,inbox FROM "+players)) {
                        while (r.next()) result.put(uuid(r.getString(1)),new Person(r.getString(2),Sex.valueOf(r.getString(3)),
                                uuid(r.getString(4)),r.getLong(5),uuid(r.getString(6)),uuid(r.getString(7)),r.getInt(8),r.getLong(9),
                                new Keepsakes(r.getInt(10),r.getString(11),r.getString(12).lines().toList()),Diary.NONE,Vitals.FRESH,BirthState.NONE));
                    }
                    try (ResultSet r=s.executeQuery("SELECT uuid,affair_count,total_count,voice_public,history_data FROM "+affairs)) {
                        while (r.next()) {
                            UUID id=uuid(r.getString(1));
                            Person person=result.get(id);
                            if (person==null) throw new SQLException("Unknown player in "+affairs);
                            result.put(id,person.withDiary(new Diary(r.getInt(2),r.getInt(3),r.getBoolean(4),
                                    r.getString(5).lines().map(Entry::read).toList())));
                        }
                    }
                    try (ResultSet r=s.executeQuery("SELECT uuid,spent_tick,full_tick,weak_until,kill_count,death_count FROM "+vitals)) {
                        while (r.next()) {
                            UUID id=uuid(r.getString(1));
                            Person person=result.get(id);
                            if (person==null) throw new SQLException("Unknown player in "+vitals);
                            result.put(id,person.withVitals(new Vitals(r.getLong(2),r.getLong(3),r.getLong(4),r.getInt(5),r.getInt(6))));
                        }
                    }
                    try (ResultSet r=s.executeQuery("SELECT uuid,pregnancy_child,pregnancy_father,due_tick,baby_sex,contraceptive FROM "+reproductive)) {
                        while (r.next()) {
                            UUID id=uuid(r.getString(1));
                            Person person=result.get(id);
                            if (person==null) throw new SQLException("Unknown player in "+reproductive);
                            result.put(id,person.withBirth(new BirthState(uuid(r.getString(3)),uuid(r.getString(2)),r.getLong(4),
                                    r.getString(5)==null?null:Sex.valueOf(r.getString(5)),r.getBoolean(6))));
                        }
                    }
                    Snapshot snap=new Snapshot(rev,result);
                    c.commit();
                    return snap;
                } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
            }
        }
        public void save(Snapshot before,Snapshot after) throws SQLException {
            try (Connection c=factory.open(); Statement s=c.createStatement()) {
                c.setAutoCommit(false);
                try {
                    checkRevision(lock(s),before,after);
                    try (PreparedStatement ps=c.prepareStatement("INSERT INTO "+players+
                            " (uuid,nickname,sex,spouse,married_at,parent_a,parent_b,intimacy_count,last_intimacy,water,watered,inbox) VALUES (?,?,?,?,?,?,?,?,?,?,?,?) "+
                            "ON DUPLICATE KEY UPDATE nickname=?,sex=?,spouse=?,married_at=?,parent_a=?,parent_b=?,intimacy_count=?,last_intimacy=?,water=?,watered=?,inbox=?")) {
                        for (var e:after.people().entrySet()) {
                            Person p=e.getValue();
                            if (p.equals(before.people().get(e.getKey()))) continue;
                            ps.setString(1,e.getKey().toString());
                            for (int i:new int[]{2,13}) {
                                ps.setString(i,p.name()); ps.setString(i+1,p.sex().name());
                                ps.setString(i+2,str(p.spouse())); ps.setLong(i+3,p.since());
                                ps.setString(i+4,str(p.first())); ps.setString(i+5,str(p.second()));
                                ps.setInt(i+6,p.times()); ps.setLong(i+7,p.last());
                                ps.setInt(i+8,p.extras().water()); ps.setString(i+9,p.extras().watered());
                                ps.setString(i+10,String.join("\n",p.extras().inbox()));
                            }
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                    try (PreparedStatement ps=c.prepareStatement("INSERT INTO "+affairs+
                            " (uuid,affair_count,total_count,voice_public,history_data) VALUES (?,?,?,?,?) "+
                            "ON DUPLICATE KEY UPDATE affair_count=?,total_count=?,voice_public=?,history_data=?")) {
                        boolean dirty=false;
                        for (var e:after.people().entrySet()) {
                            Person old=before.people().get(e.getKey());
                            Diary a=e.getValue().diary();
                            if (a.equals(old==null?Diary.NONE:old.diary())) continue;
                            ps.setString(1,e.getKey().toString());
                            String history=a.encoded();
                            for (int index:new int[]{2,6}) {
                                ps.setInt(index,a.affairs()); ps.setInt(index+1,a.total());
                                ps.setBoolean(index+2,a.broadcast()); ps.setString(index+3,history);
                            }
                            ps.addBatch();
                            dirty=true;
                        }
                        if (dirty) ps.executeBatch();
                    }
                    try (PreparedStatement ps=c.prepareStatement("INSERT INTO "+vitals+
                            " (uuid,spent_tick,full_tick,weak_until,kill_count,death_count) VALUES (?,?,?,?,?,?) "+
                            "ON DUPLICATE KEY UPDATE spent_tick=?,full_tick=?,weak_until=?,kill_count=?,death_count=?")) {
                        boolean dirty=false;
                        for (var e:after.people().entrySet()) {
                            Person old=before.people().get(e.getKey());
                            Vitals v=e.getValue().vitals();
                            if (v.equals(old==null?Vitals.FRESH:old.vitals())) continue;
                            ps.setString(1,e.getKey().toString());
                            for (int index:new int[]{2,7}) {
                                ps.setLong(index,v.spentAt()); ps.setLong(index+1,v.fullAt()); ps.setLong(index+2,v.weakUntil());
                                ps.setInt(index+3,v.kills()); ps.setInt(index+4,v.deaths());
                            }
                            ps.addBatch();
                            dirty=true;
                        }
                        if (dirty) ps.executeBatch();
                    }
                    try (PreparedStatement put=c.prepareStatement("INSERT INTO "+reproductive+
                            " (uuid,pregnancy_child,pregnancy_father,due_tick,baby_sex,contraceptive) VALUES (?,?,?,?,?,?) "+
                            "ON DUPLICATE KEY UPDATE pregnancy_child=?,pregnancy_father=?,due_tick=?,baby_sex=?,contraceptive=?")) {
                        try (PreparedStatement delete=c.prepareStatement("DELETE FROM "+reproductive+" WHERE uuid=?")) {
                            for (var e:after.people().entrySet()) {
                                Person old=before.people().get(e.getKey());
                                BirthState birth=e.getValue().birth();
                                if (birth.equals(old==null?BirthState.NONE:old.birth())) continue;
                                if (birth.equals(BirthState.NONE)) {
                                    delete.setString(1,e.getKey().toString());
                                    delete.executeUpdate();
                                    continue;
                                }
                                put.setString(1,e.getKey().toString()); put.setString(2,str(birth.childId()));
                                put.setString(3,str(birth.father())); put.setLong(4,birth.dueAt());
                                put.setString(5,birth.childSex()==null?null:birth.childSex().name()); put.setBoolean(6,birth.contraceptive());
                                put.setString(7,str(birth.childId())); put.setString(8,str(birth.father())); put.setLong(9,birth.dueAt());
                                put.setString(10,birth.childSex()==null?null:birth.childSex().name()); put.setBoolean(11,birth.contraceptive());
                                put.executeUpdate();
                            }
                        }
                    }
                    if (s.executeUpdate("UPDATE "+meta+" SET revision=revision+1 WHERE id=1")!=1)
                        throw new SQLException("Missing revision");
                    c.commit();
                } catch (SQLException | RuntimeException e) { c.rollback(); throw e; }
            }
        }
    }
}
