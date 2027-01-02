package me.fokend.greatblacksmith.boss;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Breeze;
import org.bukkit.entity.BreezeWindCharge;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

// ураганный бриз. сначала назывался nightmare, но ураган понятнее: сдует и всё
final class HurricaneBreezeBoss extends Boss {
    private enum Move { NONE, DASH, JUMP }

    private final List<Tornado> tornadoes = new ArrayList<>();
    private final Set<UUID> hitByMove = new HashSet<>();
    private Move move = Move.NONE;
    private int moveTicks;

    private static final class Tornado {
        final Location at;
        final Player prey;
        final Set<UUID> caught = new HashSet<>();
        int age;

        Tornado(Location at, Player prey) {
            this.at = at;
            this.prey = prey;
        }
    }

    HurricaneBreezeBoss(BossManager manager, ConfigurationSection cfg, Location room) {
        super(manager, "breeze", cfg, room, Breeze.class, BossBar.Color.WHITE);
    }

    @Override
    void attack() {
        if (this.age % 5 == 0) {
            Location at = this.entity.getLocation();
            at.getWorld().spawnParticle(Particle.CLOUD, at.add(0, 0.4, 0), 6, 0.9, 0.3, 0.9, 0.05);
        }
        this.tornadoes.removeIf(tornado -> !spin(tornado));
        if (this.move != Move.NONE) {
            continueMove();
            return;
        }
        if (every("move-every", 7)) {
            startMove();
        } else if (every("shot-every", 2.5)) {
            Player player = target();
            if (player == null) {
                return;
            }
            if (ThreadLocalRandom.current().nextDouble() < this.cfg.getDouble("tornado-chance", 0.10)) {
                launchTornado(player);
            } else {
                shoot(player);
            }
        }
    }

    private void shoot(Player player) {
        Vector way = aim(player);
        Location from = muzzle(way);
        this.entity.getWorld().spawn(from, BreezeWindCharge.class, charge -> {
            this.manager.markShot(charge, this.id);
            charge.setShooter(this.entity);
            charge.setDirection(way);
            charge.setVelocity(way.clone().multiply(1.1));
        });
        from.getWorld().playSound(from, Sound.ENTITY_BREEZE_SHOOT, 1.5F, 0.8F);
    }

    @Override
    void onShotHit(ProjectileHitEvent event, Projectile shot) {
        if (event.getHitEntity() instanceof Player player) {
            hurt(player, this.cfg.getDouble("shot-damage", 2));
        }
    }

    // тот самый смерч с рисунка. едет за тобой, стены не проходит
    private void launchTornado(Player player) {
        Location at = this.entity.getLocation();
        this.tornadoes.add(new Tornado(at, player));
        at.getWorld().playSound(at, Sound.ENTITY_BREEZE_WIND_BURST, 2.0F, 0.5F);
    }

    private boolean spin(Tornado tornado) {
        tornado.age++;
        if (tornado.age > 100 || !tornado.prey.isOnline() || !tornado.prey.getWorld().equals(tornado.at.getWorld())) {
            return false;
        }
        Vector way = tornado.prey.getLocation().toVector().subtract(tornado.at.toVector()).setY(0);
        if (way.lengthSquared() > 0.05) {
            tornado.at.add(way.normalize().multiply(0.28));
        }
        if (!tornado.at.getBlock().isPassable()) {
            tornado.at.add(0, 1, 0);
            if (!tornado.at.getBlock().isPassable()) {
                return false;
            }
        } else if (tornado.at.clone().add(0, -1, 0).getBlock().isPassable()) {
            tornado.at.add(0, -0.5, 0);
        }
        for (int i = 0; i < 14; i++) {
            double high = i * 0.3;
            double wide = 0.3 + high * 0.35;
            double angle = tornado.age * 0.6 + i * 0.9;
            tornado.at.getWorld().spawnParticle(i % 4 == 0 ? Particle.GUST : Particle.CLOUD,
                    tornado.at.clone().add(Math.cos(angle) * wide, high, Math.sin(angle) * wide), i % 4 == 0 && tornado.age % 6 != 0 ? 0 : 1, 0, 0, 0, 0);
        }
        for (Player player : players(radius() * 1.5)) {
            Location feet = player.getLocation();
            double flat = Math.hypot(feet.getX() - tornado.at.getX(), feet.getZ() - tornado.at.getZ());
            if (flat < 1.6 && Math.abs(feet.getY() - tornado.at.getY()) < 4 && tornado.caught.add(player.getUniqueId())) {
                hurt(player, this.cfg.getDouble("tornado-damage", 3));
                player.setVelocity(new Vector(0, 1.1, 0));
                feet.getWorld().playSound(feet, Sound.ENTITY_BREEZE_WIND_BURST, 1.5F, 0.8F);
            }
        }
        return true;
    }

    private void startMove() {
        Player player = target();
        if (player == null) {
            return;
        }
        this.hitByMove.clear();
        this.moveTicks = 0;
        Vector way = player.getLocation().toVector().subtract(this.entity.getLocation().toVector()).setY(0);
        way = way.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : way.normalize();
        if (ThreadLocalRandom.current().nextBoolean()) {
            this.move = Move.DASH;
            this.entity.setVelocity(way.multiply(1.7).setY(0.15));
            this.entity.getWorld().playSound(this.entity.getLocation(), Sound.ENTITY_BREEZE_SLIDE, 2.0F, 0.7F);
        } else {
            this.move = Move.JUMP;
            this.entity.setVelocity(way.multiply(0.6).setY(0.8));
            this.entity.getWorld().playSound(this.entity.getLocation(), Sound.ENTITY_BREEZE_JUMP, 2.0F, 0.7F);
        }
    }

    private void continueMove() {
        this.moveTicks++;
        Location at = this.entity.getLocation();
        if (this.move == Move.DASH) {
            at.getWorld().spawnParticle(Particle.CLOUD, at.add(0, 1, 0), 10, 0.5, 0.8, 0.5, 0.05);
            hitAround(2.4, this.cfg.getDouble("dash-damage", 2.5));
            if (this.moveTicks > 14) {
                this.move = Move.NONE;
            }
        } else if (this.moveTicks > 6 && this.entity.isOnGround() || this.moveTicks > 60) {
            at.getWorld().spawnParticle(Particle.GUST_EMITTER_LARGE, at, 1);
            at.getWorld().playSound(at, Sound.ENTITY_BREEZE_LAND, 2.0F, 0.6F);
            hitAround(5, this.cfg.getDouble("jump-damage", 2));
            this.move = Move.NONE;
        }
    }

    private void hitAround(double radius, double hearts) {
        Location center = this.entity.getLocation();
        for (Player player : players(radius() * 1.5)) {
            if (player.getLocation().distanceSquared(center) <= radius * radius && this.hitByMove.add(player.getUniqueId())) {
                hurt(player, hearts);
                Vector away = player.getLocation().toVector().subtract(center.toVector()).setY(0);
                away = away.lengthSquared() < 0.01 ? new Vector(0, 0, 0) : away.normalize();
                player.setVelocity(away.multiply(0.9).setY(0.5));
            }
        }
    }

    @Override
    List<ItemStack> loot() {
        List<ItemStack> loot = new ArrayList<>();
        if (ThreadLocalRandom.current().nextDouble() < this.cfg.getDouble("drop.core", 1.0)) {
            loot.add(this.manager.randomCore());
        }
        int keys = Math.clamp(this.cfg.getInt("drop.ominous-keys", 1), 0, 64);
        if (keys > 0) {
            loot.add(new ItemStack(Material.OMINOUS_TRIAL_KEY, keys));
        }
        return loot;
    }

    @Override
    void cleanup() {
        this.tornadoes.clear();
    }
}
