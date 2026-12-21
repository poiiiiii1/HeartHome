package cn.hearthome;

import java.lang.reflect.*;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

final class ItemsAdderBridge {
    record Baby(UUID child,UUID mother,UUID father,Family.Sex sex) {}
    private final HeartHome plugin;
    private final NamespacedKey kind,child,mother,father,sex;
    private boolean warned;
    ItemsAdderBridge(HeartHome plugin) {
        this.plugin=plugin;
        kind=new NamespacedKey(plugin,"item-kind");
        child=new NamespacedKey(plugin,"baby-child");
        mother=new NamespacedKey(plugin,"baby-mother");
        father=new NamespacedKey(plugin,"baby-father");
        sex=new NamespacedKey(plugin,"baby-sex");
    }
    ItemStack menu(String id,Material fallback) { return custom(id,fallback); }
    ItemStack pill() {
        ItemStack item=custom(plugin.cfg.pillItem,Material.PAPER);
        setKind(item,"contraceptive-pill");
        return item;
    }
    ItemStack baby(UUID childId,Family.Sex babySex,UUID motherId,UUID fatherId) {
        boolean boy=babySex==Family.Sex.MALE;
        ItemStack item=custom(boy?plugin.cfg.boyItem:plugin.cfg.girlItem,Material.PAPER);
        item.setAmount(1);
        ItemMeta meta=item.getItemMeta();
        meta.getPersistentDataContainer().set(kind,PersistentDataType.STRING,boy?"baby-boy":"baby-girl");
        meta.getPersistentDataContainer().set(mother,PersistentDataType.STRING,motherId.toString());
        meta.getPersistentDataContainer().set(father,PersistentDataType.STRING,fatherId.toString());
        meta.getPersistentDataContainer().set(child,PersistentDataType.STRING,childId.toString());
        meta.getPersistentDataContainer().set(sex,PersistentDataType.STRING,babySex.name());
        meta.setLore(List.of(plugin.cfg.text("baby-unnamed-lore")));
        item.setItemMeta(meta);
        return item;
    }
    Baby babyData(ItemStack item) {
        if (item==null || item.getType().isAir()) return null;
        ItemMeta meta=item.getItemMeta();
        if (meta==null) return null;
        var data=meta.getPersistentDataContainer();
        String type=data.get(kind,PersistentDataType.STRING);
        if (!"baby-boy".equals(type) && !"baby-girl".equals(type)) return null;
        try {
            return new Baby(UUID.fromString(data.get(child,PersistentDataType.STRING)),
                    UUID.fromString(data.get(mother,PersistentDataType.STRING)),
                    UUID.fromString(data.get(father,PersistentDataType.STRING)),
                    Family.Sex.valueOf(data.get(sex,PersistentDataType.STRING)));
        } catch (RuntimeException invalid) { return null; }
    }
    boolean pill(ItemStack item) {
        if (item==null || item.getType().isAir()) return false;
        ItemMeta meta=item.getItemMeta();
        if (meta!=null && "contraceptive-pill".equals(meta.getPersistentDataContainer().get(kind,PersistentDataType.STRING))) return true;
        return customId(item).filter(plugin.cfg.pillItem::equalsIgnoreCase).isPresent();
    }
    private void setKind(ItemStack item,String value) {
        ItemMeta meta=item.getItemMeta();
        meta.getPersistentDataContainer().set(kind,PersistentDataType.STRING,value);
        item.setItemMeta(meta);
    }
    private ItemStack custom(String id,Material fallback) {
        Plugin itemsAdder=Bukkit.getPluginManager().getPlugin("ItemsAdder");
        if (itemsAdder!=null && itemsAdder.isEnabled()) {
            try {
                Class<?> api=Class.forName("dev.lone.itemsadder.api.CustomStack",true,itemsAdder.getClass().getClassLoader());
                Object stack=api.getMethod("getInstance",String.class).invoke(null,id);
                if (stack!=null) {
                    ItemStack result=(ItemStack)stack.getClass().getMethod("getItemStack").invoke(stack);
                    if (result!=null) return result.clone();
                }
                if (!warned) {
                    warned=true;
                    plugin.getLogger().warning("ItemsAdder item is not loaded yet: "+id+". Run /iazip after installing HeartHome content.");
                }
            } catch (ReflectiveOperationException | LinkageError error) {
                if (!warned) {
                    warned=true;
                    plugin.getLogger().log(Level.WARNING,"ItemsAdder API unavailable. HeartHome uses vanilla fallback icons.",error);
                }
            }
        }
        return new ItemStack(fallback);
    }
    private Optional<String> customId(ItemStack item) {
        Plugin itemsAdder=Bukkit.getPluginManager().getPlugin("ItemsAdder");
        if (itemsAdder==null || !itemsAdder.isEnabled()) return Optional.empty();
        try {
            Class<?> api=Class.forName("dev.lone.itemsadder.api.CustomStack",true,itemsAdder.getClass().getClassLoader());
            Method byItem=null;
            for (Method method:api.getMethods())
                if (Modifier.isStatic(method.getModifiers()) && method.getName().equals("byItemStack") && method.getParameterCount()==1) {
                    byItem=method; break;
                }
            if (byItem==null) return Optional.empty();
            Object stack=byItem.invoke(null,item);
            if (stack==null) return Optional.empty();
            for (String name:List.of("getNamespacedID","getNamespacedId","getNamespacedIdString")) {
                try { return Optional.ofNullable(String.valueOf(stack.getClass().getMethod(name).invoke(stack))); }
                catch (NoSuchMethodException ignored) {}
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            if (!warned) {
                warned=true;
                plugin.getLogger().log(Level.WARNING,"Could not identify ItemsAdder item stacks.",error);
            }
        }
        return Optional.empty();
    }
}
