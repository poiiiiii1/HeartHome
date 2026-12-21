package cn.hearthome;

import org.bukkit.attribute.*;
import org.bukkit.entity.Player;
import org.bukkit.potion.*;
import org.bukkit.plugin.Plugin;

final class PregnancyEffects {
    private final Compat.HealthModifier modifier;
    PregnancyEffects(Plugin plugin) { modifier=new Compat.HealthModifier(plugin,"pregnancy"); }
    void sync(Player player,boolean pregnant,boolean recovering) {
        AttributeInstance hp=modifier.maxHealth(player);
        if (hp==null) return;
        AttributeModifier ours=hp.getModifiers().stream().filter(modifier::owns).findFirst().orElse(null);
        if (!pregnant || player.isDead()) {
            if (ours!=null) hp.removeModifier(ours);
            if (!recovering) removeOurs(player,Compat.slowness(),2);
            removeOurs(player,Compat.miningFatigue(),1);
            return;
        }
        double reduction=-.50;
        if (ours==null || ours.getAmount()!=reduction) {
            if (ours!=null) hp.removeModifier(ours);
            hp.addModifier(modifier.create(reduction));
            if (player.getHealth()>hp.getValue()) player.setHealth(hp.getValue());
        }
        refresh(player,Compat.slowness(),2);
        refresh(player,Compat.miningFatigue(),1);
    }
    private void refresh(Player p,PotionEffectType type,int amplifier) {
        PotionEffect current=p.getPotionEffect(type);
        if (current==null || current.getAmplifier()<amplifier ||
                (current.getAmplifier()==amplifier && !ours(current) && current.getDuration()>=0 && current.getDuration()<40))
            p.addPotionEffect(new PotionEffect(type,60,amplifier,true,false,true));
        else if (ours(current) && current.getDuration()<40)
            p.addPotionEffect(new PotionEffect(type,60,amplifier,true,false,true));
    }
    private void removeOurs(Player p,PotionEffectType type,int amplifier) {
        PotionEffect current=p.getPotionEffect(type);
        if (current!=null && current.getAmplifier()==amplifier && ours(current)) p.removePotionEffect(type);
    }
    private boolean ours(PotionEffect effect) {
        return effect.isAmbient() && !effect.hasParticles() && effect.hasIcon() && effect.getDuration()>=0;
    }
}
