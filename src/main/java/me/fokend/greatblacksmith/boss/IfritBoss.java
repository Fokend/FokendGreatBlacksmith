package me.fokend.greatblacksmith.boss;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

// ифрит. придумал младший, нарисовал фломастерами, я только перепечатал
final class IfritBoss extends Boss {
    private boolean rage;

    IfritBoss(BossManager manager, ConfigurationSection cfg, Location room) {
        super(manager, "ifrit", cfg, room, Blaze.class, BossBar.Color.YELLOW);
    }

    @Override
    void attack() {
        if (!this.rage && healthPart() <= this.cfg.getDouble("rage-at", 0.25)) {
            turnBlue();
        }
        if (this.age % 4 == 0) {
            Location middle = this.entity.getLocation().add(0, this.entity.getHeight() / 2, 0);
            middle.getWorld().spawnParticle(this.rage ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, middle,
                    this.rage ? 24 : 8, 0.6, 1.0, 0.6, 0.02);
        }
        if (every("aura-every", 3)) {
            aura();
        }
        if (every("fireball-every", 3)) {
            Player player = target();
            if (player != null) {
                shoot(player);
            }
        }
    }

    // синий = беги
    private void turnBlue() {
        this.rage = true;
        this.bar.color(BossBar.Color.BLUE);
        this.entity.customName(Component.text(name(), NamedTextColor.AQUA));
        Location at = this.entity.getLocation();
        at.getWorld().playSound(at, Sound.ENTITY_WITHER_SPAWN, 1.0F, 1.4F);
        at.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, at.add(0, 1.5, 0), 200, 1.0, 1.5, 1.0, 0.2);
        for (Player player : players(radius() * 1.5)) {
            player.sendMessage(Component.text(name() + " синеет от злости!", NamedTextColor.AQUA));
        }
    }

    private void aura() {
        double radius = this.cfg.getDouble("aura-radius", 5);
        double hearts = this.rage ? this.cfg.getDouble("rage-aura-damage", 2) : this.cfg.getDouble("aura-damage", 0.5);
        Location center = this.entity.getLocation();
        for (int i = 0; i < 40; i++) {
            double angle = Math.PI * 2 * i / 40;
            center.getWorld().spawnParticle(this.rage ? Particle.SOUL_FIRE_FLAME : Particle.FLAME,
                    center.clone().add(Math.cos(angle) * radius, 0.3, Math.sin(angle) * radius), 1, 0, 0, 0, 0);
        }
        for (Player player : players(radius() * 1.5)) {
            if (player.getLocation().distanceSquared(center) <= radius * radius) {
                hurt(player, hearts);
            }
        }
    }

    private void shoot(Player player) {
        Vector way = aim(player);
        Location from = muzzle(way);
        from.setDirection(way);
        this.entity.getWorld().spawn(from, LargeFireball.class, ball -> {
            this.manager.markShot(ball, this.id);
            ball.setShooter(this.entity);
            ball.setYield(0);
            ball.setIsIncendiary(false);
            ball.setDisplayItem(new ItemStack(this.rage ? Material.HEART_OF_THE_SEA : Material.FIRE_CHARGE));
            ball.setDirection(way);
        });
        from.getWorld().playSound(from, Sound.ENTITY_BLAZE_SHOOT, 1.5F, this.rage ? 0.6F : 0.8F);
    }

    @Override
    void onShotHit(ProjectileHitEvent event, Projectile shot) {
        event.setCancelled(true); // без взрыва, комнату жалко
        if (this.entity.equals(event.getHitEntity())) {
            return;
        }
        Location at = shot.getLocation();
        shot.remove();
        at.getWorld().spawnParticle(this.rage ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, at, 40, 0.5, 0.5, 0.5, 0.08);
        at.getWorld().playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6F, 1.5F);
        if (event.getHitEntity() instanceof Player player) {
            hurt(player, this.rage ? this.cfg.getDouble("rage-fireball-damage", 3.5) : this.cfg.getDouble("fireball-damage", 2.5));
            at = player.getLocation();
        }
        int seconds = this.cfg.getInt("fire-seconds", 5);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 || z == 0) {
                    this.manager.fire(at.clone().add(x, 0, z), this.rage, seconds);
                }
            }
        }
    }

    @Override
    List<ItemStack> loot() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<ItemStack> loot = new ArrayList<>();
        if (random.nextDouble() < this.cfg.getDouble("drop.master-core", 1.0)) {
            loot.add(this.manager.core("cb_master"));
        }
        if (random.nextDouble() < this.cfg.getDouble("drop.other-core", 0.6)) {
            loot.add(this.manager.randomCore());
        }
        int min = Math.max(0, this.cfg.getInt("drop.rods-min", 10));
        int max = Math.clamp(this.cfg.getInt("drop.rods-max", 17), min, 64);
        int rods = random.nextInt(min, max + 1);
        if (rods > 0) {
            loot.add(new ItemStack(Material.BLAZE_ROD, rods));
        }
        return loot;
    }
}
