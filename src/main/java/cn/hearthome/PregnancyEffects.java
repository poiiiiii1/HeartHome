package cn.hearthome;

import java.util.*;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.potion.*;
import org.bukkit.plugin.Plugin;

final class PregnancyEffects {
    private final NamespacedKey key;
    PregnancyEffects(Plugin plugin) { key=new NamespacedKey(plugin,"pregnancy"); }
    void sync(Player player,boolean pregnant,boolean recovering) {
        AttributeInstance hp=player.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        if (hp==null) return;
        AttributeModifier ours=hp.getModifiers().stream().filter(m->key.equals(m.getKey())).findFirst().orElse(null);
        if (!pregnant || player.isDead()) {
            if (ours!=null) hp.removeModifier(ours);
            if (!recovering) removeOurs(player,PotionEffectType.SLOWNESS,2);
            removeOurs(player,PotionEffectType.MINING_FATIGUE,1);
            return;
        }
        double reduction=-.50;
        if (ours==null || ours.getAmount()!=reduction) {
            if (ours!=null) hp.removeModifier(ours);
            hp.addModifier(new AttributeModifier(key,reduction,AttributeModifier.Operation.MULTIPLY_SCALAR_1,EquipmentSlotGroup.ANY));
            if (player.getHealth()>hp.getValue()) player.setHealth(hp.getValue());
        }
        refresh(player,PotionEffectType.SLOWNESS,2);
        refresh(player,PotionEffectType.MINING_FATIGUE,1);
    }
    private void refresh(Player p,PotionEffectType type,int amplifier) {
        PotionEffect current=p.getPotionEffect(type);
        if (current==null || current.getAmplifier()<amplifier ||
                (current.getAmplifier()==amplifier && !ours(current) && current.getDuration()<40))
            p.addPotionEffect(new PotionEffect(type,60,amplifier,true,false,true));
        else if (ours(current) && current.getDuration()<40)
            p.addPotionEffect(new PotionEffect(type,60,amplifier,true,false,true));
    }
    private void removeOurs(Player p,PotionEffectType type,int amplifier) {
        PotionEffect current=p.getPotionEffect(type);
        if (current!=null && current.getAmplifier()==amplifier && ours(current)) p.removePotionEffect(type);
    }
    private boolean ours(PotionEffect effect) {
        return effect.isAmbient() && !effect.hasParticles() && effect.hasIcon() && !effect.isInfinite();
    }
}
