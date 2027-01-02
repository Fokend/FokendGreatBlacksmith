package me.fokend.greatblacksmith.boss;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

// иссушающий король. нарисован с трёх сторон, так что отмазка "я не знал как он выглядит сзади" не работает
final class WitheringKingBoss extends Boss {
    private static final int WINDUP_TICKS = 20;
    private static final double WAVE_SPEED = 0.55;

    private final KingCrown crown;
    private final List<WitherSkeleton> guards = new ArrayList<>();
    private final Set<UUID> hitByWave = new HashSet<>();
    private boolean rage;
    private int windup = -1;
    private int nextHit;
    private Location wave;
    private double waveRadius;

    WitheringKingBoss(BossManager manager, ConfigurationSection cfg, Location room) {
        super(manager, "king", cfg, room, WitherSkeleton.class, BossBar.Color.PURPLE);
        this.entity.getEquipment().setItemInMainHand(manager.kingSword());
        this.entity.getEquipment().setItemInMainHandDropChance(0);
        this.entity.getEquipment().setHelmet(null);
        this.entity.setCanPickupItems(false);
        this.entity.getAttribute(Attribute.FOLLOW_RANGE).setBaseValue(48);
        this.entity.getAttribute(Attribute.STEP_HEIGHT).setBaseValue(1.1);
        // с трона он встаёт и спускается, а не дерётся сидя
        Vector ahead = room.getDirection().setY(0);
        Location down = room.clone().add(ahead.lengthSquared() < 0.01 ? new Vector(0, 0, 0) : ahead.normalize().multiply(4));
        if (down.getBlock().isPassable() && down.clone().add(0, 5, 0).getBlock().isPassable()) {
            this.entity.teleport(down);
        }
        this.crown = new KingCrown(this.entity, cfg.getDouble("scale", 2.2));
    }

    @Override
    void attack() {
        this.crown.turn();
        if (!this.rage && healthPart() <= this.cfg.getDouble("rage-at", 0.3)) {
            burnCrown();
        }
        if (this.age % 3 == 0) {
            sparks();
        }
        if (this.wave != null) {
            moveWave();
        }
        if (this.windup >= 0) {
            swing();
            return;
        }
        if (this.age % 10 == 0) {
            Player nearest = nearest();
            if (nearest != null && !nearest.equals(this.entity.getTarget())) {
                this.entity.setTarget(nearest);
            }
        }
        if (every(this.rage ? "rage-wave-every" : "wave-every", this.rage ? 5 : 8) && this.wave == null && nearest() != null) {
            this.windup = 0;
            this.entity.getWorld().playSound(this.entity.getLocation(), Sound.ITEM_TRIDENT_THUNDER, 0.6F, 1.6F);
        } else if (!this.rage && every("guards-every", 20)) {
            callGuards();
        }
    }

    private Player nearest() {
        Player best = null;
        double closest = Double.MAX_VALUE;
        for (Player player : players(fightRadius())) {
            double distance = player.getLocation().distanceSquared(this.entity.getLocation());
            if (distance < closest) {
                closest = distance;
                best = player;
            }
        }
        return best;
    }

    // искры с меча, как фломастером натыкано
    private void sparks() {
        Location at = this.entity.getLocation();
        double yaw = Math.toRadians(at.getYaw());
        double height = this.entity.getHeight();
        Location blade = at.add(-Math.cos(yaw) * 0.8 - Math.sin(yaw) * 0.7, height * 0.72, -Math.sin(yaw) * 0.8 + Math.cos(yaw) * 0.7);
        blade.getWorld().spawnParticle(Particle.SMALL_FLAME, blade, this.rage ? 5 : 2, 0.25, 0.5, 0.25, 0.01);
        if (this.rage) {
            Location head = this.entity.getLocation().add(0, height + 0.3, 0);
            head.getWorld().spawnParticle(Particle.FLAME, head, 4, 0.3, 0.15, 0.3, 0.02);
        }
    }

    // секунду держит меч над головой. это честное предупреждение, дальше сам виноват
    private void swing() {
        this.entity.getPathfinder().stopPathfinding();
        this.entity.setVelocity(new Vector(0, Math.min(0, this.entity.getVelocity().getY()), 0));
        Location over = this.entity.getLocation().add(0, this.entity.getHeight() + 0.6, 0);
        over.getWorld().spawnParticle(Particle.FLAME, over, 6, 0.5, 0.2, 0.5, 0.03);
        if (++this.windup < WINDUP_TICKS) {
            return;
        }
        this.windup = -1;
        this.entity.swingMainHand();
        this.hitByWave.clear();
        this.waveRadius = 0.8;
        this.wave = floorUnder(this.entity.getLocation());
        this.wave.getWorld().playSound(this.wave, Sound.ENTITY_GENERIC_EXPLODE, 1.2F, 0.7F);
    }

    private static Location floorUnder(Location at) {
        Location floor = at.clone();
        for (int i = 0; i < 4 && floor.clone().add(0, -0.1, 0).getBlock().isPassable(); i++) {
            floor.setY(Math.floor(floor.getY() - 0.1));
        }
        return floor;
    }

    private void moveWave() {
        double max = this.cfg.getDouble("wave-radius", 12);
        this.waveRadius += WAVE_SPEED;
        if (this.waveRadius > max) {
            this.wave = null;
            return;
        }
        int points = (int) (this.waveRadius * 7);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            Location at = this.wave.clone().add(Math.cos(angle) * this.waveRadius, 0.15, Math.sin(angle) * this.waveRadius);
            Block block = at.getBlock();
            if (block.isPassable()) {
                at.getWorld().spawnParticle(Particle.FLAME, at, 1, 0.05, 0.1, 0.05, 0.01);
            }
        }
        for (Player player : players(fightRadius())) {
            Location feet = player.getLocation();
            double flat = Math.hypot(feet.getX() - this.wave.getX(), feet.getZ() - this.wave.getZ());
            // огонь стелется по полу: подпрыгнул, и он прошёл под тобой
            double above = feet.getY() - floorUnder(feet).getY();
            if (Math.abs(flat - this.waveRadius) < 0.6 && above < 0.35 && Math.abs(feet.getY() - this.wave.getY()) < 3
                    && this.hitByWave.add(player.getUniqueId())) {
                hurt(player, this.cfg.getDouble("wave-damage", 4));
                player.setFireTicks(40);
            }
        }
    }

    private void callGuards() {
        this.guards.removeIf(guard -> !guard.isValid());
        int want = Math.min(this.cfg.getInt("guards", 3), this.cfg.getInt("guards-max", 6) - this.guards.size());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < want; i++) {
            Location at = null;
            for (int tries = 0; tries < 12 && at == null; tries++) {
                Location spot = floorUnder(this.entity.getLocation().add(random.nextDouble(-5, 5), 1, random.nextDouble(-5, 5)));
                if (spot.getBlock().isPassable() && spot.clone().add(0, 1, 0).getBlock().isPassable()
                        && spot.clone().add(0, 2, 0).getBlock().isPassable() && !spot.clone().add(0, -0.1, 0).getBlock().isPassable()) {
                    at = spot;
                }
            }
            if (at == null) {
                continue;
            }
            WitherSkeleton guard = at.getWorld().spawn(at, WitherSkeleton.class, this.manager::markGuard);
            guard.getEquipment().setItemInMainHand(new ItemStack(Material.STONE_SWORD));
            guard.setTarget(nearest());
            at.getWorld().spawnParticle(Particle.SOUL, at.add(0, 0.5, 0), 20, 0.3, 0.5, 0.3, 0.05);
            this.guards.add(guard);
        }
        this.entity.swingMainHand();
        this.entity.getWorld().playSound(this.entity.getLocation(), Sound.ENTITY_WITHER_SKELETON_AMBIENT, 2.0F, 0.5F);
    }

    // стража разбежалась, корона горит, теперь он сам
    private void burnCrown() {
        this.rage = true;
        this.bar.color(BossBar.Color.RED);
        this.entity.customName(Component.text(name(), NamedTextColor.RED));
        this.entity.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(0.25 * this.cfg.getDouble("rage-speed", 1.35));
        this.guards.forEach(guard -> {
            if (guard.isValid()) {
                guard.getWorld().spawnParticle(Particle.SOUL, guard.getLocation().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.03);
                guard.remove();
            }
        });
        this.guards.clear();
        Location at = this.entity.getLocation();
        at.getWorld().playSound(at, Sound.ENTITY_WITHER_SPAWN, 1.0F, 0.8F);
        for (Player player : players(fightRadius())) {
            player.sendMessage(Component.text("Корона короля загорелась!", NamedTextColor.RED));
        }
    }

    @Override
    void onMelee(EntityDamageByEntityEvent event, LivingEntity victim) {
        event.setCancelled(true);
        // ванильный скелет машет каждую секунду, а тут три сердца сквозь броню. дай человеку яблоко съесть
        double pause = this.rage ? this.cfg.getDouble("rage-melee-every", 1.2) : this.cfg.getDouble("melee-every", 2);
        if (this.windup >= 0 || this.age < this.nextHit || !(victim instanceof Player player) || !canFight(player)) {
            return;
        }
        this.nextHit = this.age + (int) Math.round(pause * 20);
        hurt(player, this.cfg.getDouble("melee-damage", 3));
        player.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, this.cfg.getInt("wither-seconds", 4) * 20, 1));
    }

    @Override
    void onShotHit(ProjectileHitEvent event, Projectile shot) {
    }

    @Override
    List<ItemStack> loot() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<ItemStack> loot = new ArrayList<>();
        if (random.nextDouble() < this.cfg.getDouble("drop.core", 1.0)) {
            loot.add(this.manager.randomCore());
        }
        int skulls = Math.clamp(this.cfg.getInt("drop.skulls", 1), 0, 64);
        if (skulls > 0) {
            loot.add(new ItemStack(Material.WITHER_SKELETON_SKULL, skulls));
        }
        if (random.nextDouble() < this.cfg.getDouble("drop.sword", 0.05)) {
            loot.add(this.manager.kingSword());
        }
        return loot;
    }

    @Override
    void cleanup() {
        this.crown.remove();
        this.guards.forEach(WitherSkeleton::remove);
        this.guards.clear();
    }
}
