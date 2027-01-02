package me.fokend.greatblacksmith.boss;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.WitherSkeleton;

// сидит на троне и ждёт. это кукла, настоящий появится когда подойдёшь
final class SleepingKing {
    private final BlockDisplay seat;
    private final WitherSkeleton doll;
    private final KingCrown crown;

    SleepingKing(BossManager manager, ConfigurationSection cfg, Location throne) {
        double scale = cfg.getDouble("scale", 2.2);
        this.seat = throne.getWorld().spawn(throne.clone().add(0, 0.1, 0), BlockDisplay.class, display -> display.setPersistent(false));
        this.doll = throne.getWorld().spawn(throne, WitherSkeleton.class, king -> {
            king.setPersistent(false);
            king.setRemoveWhenFarAway(false);
            king.setAI(false);
            king.setSilent(true);
            king.setInvulnerable(true);
            king.setCollidable(false);
            king.customName(Component.text(cfg.getString("name", "king"), NamedTextColor.GOLD));
            king.getAttribute(Attribute.SCALE).setBaseValue(scale);
            king.getEquipment().setItemInMainHand(manager.kingSword());
            king.getEquipment().setHelmet(null);
        });
        this.seat.addPassenger(this.doll);
        this.doll.setRotation(throne.getYaw(), 12);
        this.doll.setBodyYaw(throne.getYaw());
        this.crown = new KingCrown(this.doll, scale);
    }

    boolean isValid() {
        return this.doll.isValid() && this.seat.isValid();
    }

    boolean owns(Entity entity) {
        return this.doll.equals(entity);
    }

    void remove() {
        this.crown.remove();
        this.doll.remove();
        this.seat.remove();
    }
}
