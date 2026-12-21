package cn.hearthome;

import java.util.*;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.potion.*;
import org.bukkit.plugin.Plugin;

/** Only this modifier is ours. Never replace the server's base health or other equipment modifiers. */
final class Recovery {
    private final Compat.HealthModifier modifier;
    private final Set<UUID> active=new HashSet<>();
    Recovery(Plugin plugin) { modifier=new Compat.HealthModifier(plugin,"recovery"); }
    static boolean ourSlow(PotionEffect effect) {
        return effect!=null && effect.getAmplifier()==2 && effect.isAmbient()
                && !effect.hasParticles() && effect.hasIcon() && effect.getDuration()>=0;
    }
    void sync(Player p,int remaining) {
        AttributeInstance hp=modifier.maxHealth(p);
        if (hp==null) return;
        AttributeModifier ours=hp.getModifiers().stream().filter(modifier::owns).findFirst().orElse(null);
        PotionEffectType slow=Compat.slowness();
        PotionEffect current=p.getPotionEffect(slow);
        UUID id=p.getUniqueId();
        if (remaining<=0 || p.isDead()) {
            boolean owned=active.remove(id) || ours!=null;
            if (ours!=null) hp.removeModifier(ours);
            if (owned && ourSlow(current)) p.removePotionEffect(slow);
            return;
        }
        active.add(id);
        if (ours==null) {
            hp.addModifier(modifier.create(-0.10));
            if (p.getHealth()>hp.getValue()) p.setHealth(hp.getValue());
        }
        if (current==null || current.getAmplifier()<2 ||
                (current.getAmplifier()==2 && current.getDuration()>=0 && current.getDuration()+2<remaining)) {
            p.addPotionEffect(new PotionEffect(slow,remaining,2,true,false,true));
        }
    }
    boolean active(UUID id) { return active.contains(id); }
}
