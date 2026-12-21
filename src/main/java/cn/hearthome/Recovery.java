package cn.hearthome;

import java.util.*;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.potion.*;
import org.bukkit.plugin.Plugin;

/** Only this modifier is ours. Never replace the server's base health or other equipment modifiers. */
final class Recovery {
    private final NamespacedKey key;
    private final Set<UUID> active=new HashSet<>();
    Recovery(Plugin plugin) { key=new NamespacedKey(plugin,"recovery"); }
    static boolean ourSlow(PotionEffect effect) {
        return effect!=null && effect.getAmplifier()==2 && effect.isAmbient()
                && !effect.hasParticles() && effect.hasIcon() && !effect.isInfinite();
    }
    void sync(Player p,int remaining) {
        AttributeInstance hp=p.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        if (hp==null) return;
        AttributeModifier ours=hp.getModifiers().stream().filter(m->key.equals(m.getKey())).findFirst().orElse(null);
        PotionEffect current=p.getPotionEffect(PotionEffectType.SLOWNESS);
        UUID id=p.getUniqueId();
        if (remaining<=0 || p.isDead()) {
            boolean owned=active.remove(id) || ours!=null;
            if (ours!=null) hp.removeModifier(ours);
            if (owned && ourSlow(current)) p.removePotionEffect(PotionEffectType.SLOWNESS);
            return;
        }
        active.add(id);
        if (ours==null) {
            hp.addModifier(new AttributeModifier(key,-0.10,AttributeModifier.Operation.MULTIPLY_SCALAR_1,EquipmentSlotGroup.ANY));
            if (p.getHealth()>hp.getValue()) p.setHealth(hp.getValue());
        }
        if (current==null || current.getAmplifier()<2 ||
                (current.getAmplifier()==2 && !current.isInfinite() && current.getDuration()+2<remaining)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,remaining,2,true,false,true));
        }
    }
    boolean active(UUID id) { return active.contains(id); }
}
