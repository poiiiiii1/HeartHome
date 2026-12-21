package cn.hearthome;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

/** Bridges the Bukkit API changes between legacy Spigot and current Minecraft. */
final class Compat {
    private Compat() {}

    static Material menuMaterial(String name,String fallback) {
        Material result=item(name);
        if (result!=null) return result;
        if (fallback!=null) {
            result=item(fallback);
            if (result==null) throw new IllegalArgumentException("Invalid fallback-material: "+fallback);
            return result;
        }
        return switch (name==null?"":name) {
            case "CHERRY_LEAVES" -> Material.OAK_LEAVES;
            case "CHERRY_SAPLING" -> Material.OAK_SAPLING;
            default -> Material.PAPER;
        };
    }

    private static Material item(String name) {
        if (name==null) return null;
        Material material=Material.getMaterial(name);
        return material!=null && !material.isAir() && !material.isLegacy() &&
                (Bukkit.getServer()==null || material.isItem())?material:null;
    }

    private static boolean soundExists(String field) {
        try { Sound.class.getField(field); return true; }
        catch (NoSuchFieldException absent) { return false; }
    }

    static String chime() { return Audio.CHIME; }
    private static final class Audio {
        static final String CHIME=soundExists("BLOCK_AMETHYST_BLOCK_CHIME")?
                "minecraft:block.amethyst_block.chime":"minecraft:block.note_block.chime";
    }

    private static <T> T constant(Class<T> type,String current,String legacy) {
        try {
            try { return type.cast(type.getField(current).get(null)); }
            catch (NoSuchFieldException absent) { return type.cast(type.getField(legacy).get(null)); }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Bukkit entry unavailable: "+current,error);
        }
    }

    private static final class HealthApi {
        static final Attribute MAX_HEALTH=constant(Attribute.class,"MAX_HEALTH","GENERIC_MAX_HEALTH");
        static final PotionEffectType SLOWNESS=constant(PotionEffectType.class,"SLOWNESS","SLOW");
        static final PotionEffectType MINING_FATIGUE=constant(PotionEffectType.class,"MINING_FATIGUE","SLOW_DIGGING");
        static final AttributeModifier.Operation OP=AttributeModifier.Operation.MULTIPLY_SCALAR_1;
        static final Method IDENTITY;
        static final Constructor<AttributeModifier> CONSTRUCTOR;
        static final Object ANY_SLOT;

        static {
            Constructor<AttributeModifier> constructor;
            Method identity;
            Object slot;
            try {
                try {
                    Class<?> group=Class.forName("org.bukkit.inventory.EquipmentSlotGroup");
                    constructor=AttributeModifier.class.getConstructor(NamespacedKey.class,double.class,
                            AttributeModifier.Operation.class,group);
                    identity=AttributeModifier.class.getMethod("getKey");
                    slot=group.getField("ANY").get(null);
                } catch (ClassNotFoundException | NoSuchMethodException legacy) {
                    constructor=AttributeModifier.class.getConstructor(UUID.class,String.class,double.class,
                            AttributeModifier.Operation.class);
                    identity=AttributeModifier.class.getMethod("getUniqueId");
                    slot=null;
                }
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Bukkit health modifiers are unavailable",error);
            }
            CONSTRUCTOR=constructor;
            IDENTITY=identity;
            ANY_SLOT=slot;
        }
    }

    static PotionEffectType slowness() { return HealthApi.SLOWNESS; }
    static PotionEffectType miningFatigue() { return HealthApi.MINING_FATIGUE; }

    static final class HealthModifier {
        private final NamespacedKey key,convertedLegacyKey;
        private final UUID legacyId;

        HealthModifier(Plugin plugin,String id) {
            key=new NamespacedKey(plugin,id);
            legacyId=UUID.nameUUIDFromBytes(key.toString().getBytes(StandardCharsets.UTF_8));
            convertedLegacyKey=NamespacedKey.minecraft(legacyId.toString());
            // Resolve during plugin startup, before any player data is modified.
            if (HealthApi.MAX_HEALTH==null || HealthApi.SLOWNESS==null || HealthApi.MINING_FATIGUE==null)
                throw new IllegalStateException("Required Bukkit health entries are unavailable");
        }

        AttributeInstance maxHealth(Player player) { return player.getAttribute(HealthApi.MAX_HEALTH); }

        boolean owns(AttributeModifier modifier) {
            try {
                Object identity=HealthApi.IDENTITY.invoke(modifier);
                return key.equals(identity) || legacyId.equals(identity) || convertedLegacyKey.equals(identity);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Could not read Bukkit modifier identity",error);
            }
        }

        AttributeModifier create(double amount) {
            try {
                return HealthApi.ANY_SLOT==null?
                        HealthApi.CONSTRUCTOR.newInstance(legacyId,key.toString(),amount,HealthApi.OP):
                        HealthApi.CONSTRUCTOR.newInstance(key,amount,HealthApi.OP,HealthApi.ANY_SLOT);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("Could not create Bukkit health modifier",error);
            }
        }
    }
}
