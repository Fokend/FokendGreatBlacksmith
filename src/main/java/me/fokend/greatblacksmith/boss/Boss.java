package me.fokend.greatblacksmith.boss;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

// общее для всех боссов. новый босс = новый файл рядом, сюда лезть не надо
abstract class Boss {
    private static final int EMPTY_ROOM_TICKS = 30 * 20;

    final BossManager manager;
    final ConfigurationSection cfg;
    final String id;
    final Location room;
    final Mob entity;
    final BossBar bar;
    final Map<UUID, Double> damage = new HashMap<>();
    private final Set<UUID> fighters = new HashSet<>();
    private final Set<Player> barViewers = new HashSet<>();
    private int emptyTicks;
    int age;

    Boss(BossManager manager, String id, ConfigurationSection cfg, Location room, Class<? extends Mob> type, BossBar.Color color) {
        this.manager = manager;
        this.id = id;
        this.cfg = cfg;
        this.room = room;
        this.bar = BossBar.bossBar(Component.text(name()), 1.0F, color, BossBar.Overlay.NOTCHED_10);
        this.entity = room.getWorld().spawn(room, type, mob -> {
            mob.getPersistentDataContainer().set(manager.bossKey, org.bukkit.persistence.PersistentDataType.STRING, id);
            mob.setPersistent(false); // рестарт посреди боя: босс исчезнет, кулдаун не начнётся
            mob.setRemoveWhenFarAway(false);
            mob.customName(Component.text(name(), NamedTextColor.GOLD));
            mob.setCustomNameVisible(true);
            set(mob, Attribute.SCALE, cfg.getDouble("scale", 1.7));
            set(mob, Attribute.MAX_HEALTH, cfg.getDouble("health", 300));
            set(mob, Attribute.KNOCKBACK_RESISTANCE, 0.8);
            mob.setHealth(cfg.getDouble("health", 300));
        });
    }

    String name() {
        return this.cfg.getString("name", this.id);
    }

    abstract void attack();

    abstract void onShotHit(ProjectileHitEvent event, Projectile shot);

    abstract List<ItemStack> loot();

    /** Босс задел кого-то руками или мечом. По умолчанию ванильный урон. */
    void onMelee(org.bukkit.event.entity.EntityDamageByEntityEvent event, LivingEntity victim) {
    }

    void cleanup() {
    }

    /** @return false, если бой закончился без победы */
    final boolean tick() {
        if (!this.entity.isValid()) {
            return false;
        }
        this.age++;
        if (this.age % 10 == 0) {
            List<Player> players = players(fightRadius());
            this.emptyTicks = players.isEmpty() ? this.emptyTicks + 10 : 0;
            if (this.emptyTicks >= EMPTY_ROOM_TICKS) {
                return false;
            }
            players.forEach(this::join);
            updateBar(players);
            keepInRoom();
        }
        attack();
        return true;
    }

    // пришёл ещё один, боссу плюс хп. толпой легче не будет
    private void join(Player player) {
        if (this.fighters.add(player.getUniqueId()) && this.fighters.size() > 1) {
            double extra = this.cfg.getDouble("health-per-player", 100);
            AttributeInstance max = this.entity.getAttribute(Attribute.MAX_HEALTH);
            double before = max.getValue();
            max.setBaseValue(max.getBaseValue() + extra);
            // у сервера есть потолок хп, выше него не прыгнуть
            this.entity.setHealth(Math.min(max.getValue(), this.entity.getHealth() + Math.max(0, max.getValue() - before)));
        }
    }

    private void updateBar(List<Player> players) {
        this.bar.progress((float) Math.clamp(healthPart(), 0.0, 1.0));
        for (Player player : players) {
            if (this.barViewers.add(player)) {
                player.showBossBar(this.bar);
            }
        }
        this.barViewers.removeIf(player -> {
            if (players.contains(player)) {
                return false;
            }
            player.hideBossBar(this.bar);
            return true;
        });
    }

    private void keepInRoom() {
        Location at = this.entity.getLocation();
        if (!at.getWorld().equals(this.room.getWorld()) || at.distanceSquared(this.room) > radius() * radius()) {
            this.entity.teleport(this.room);
        }
    }

    final void remove() {
        this.barViewers.forEach(player -> player.hideBossBar(this.bar));
        this.barViewers.clear();
        cleanup();
        if (this.entity.isValid() && !this.entity.isDead()) {
            this.entity.remove();
        }
    }

    final double radius() {
        return this.cfg.getDouble("room-radius", 18);
    }

    /** Кто дальше, тот в бою не участвует. У короля зал соседний с ареной Ифрита, поэтому настраивается. */
    final double fightRadius() {
        return this.cfg.getDouble("fight-radius", radius() * 1.5);
    }

    final double healthPart() {
        return this.entity.getHealth() / this.entity.getAttribute(Attribute.MAX_HEALTH).getValue();
    }

    final boolean every(String key, double def) {
        int period = Math.max(5, (int) Math.round(this.cfg.getDouble(key, def) * 20));
        return this.age % period == 0;
    }

    final List<Player> players(double radius) {
        List<Player> found = new ArrayList<>();
        for (Player player : this.room.getWorld().getPlayers()) {
            if (canFight(player) && player.getLocation().distanceSquared(this.room) <= radius * radius) {
                found.add(player);
            }
        }
        return found;
    }

    static boolean canFight(Player player) {
        return !player.isDead() && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }

    /** Случайный игрок, которого босс видит. */
    final Player target() {
        List<Player> seen = players(radius() * 1.2);
        seen.removeIf(player -> !this.entity.hasLineOfSight(player));
        return seen.isEmpty() ? null : seen.get(ThreadLocalRandom.current().nextInt(seen.size()));
    }

    // магический урон, потому что в незерите обычный даже не чувствуется
    final void hurt(LivingEntity victim, double hearts) {
        victim.damage(hearts * 2, DamageSource.builder(DamageType.INDIRECT_MAGIC)
                .withCausingEntity(this.entity).withDirectEntity(this.entity).build());
    }

    final Location muzzle(Vector direction) {
        return this.entity.getLocation().add(0, this.entity.getHeight() * 0.6, 0)
                .add(direction.clone().multiply(this.entity.getWidth() * 0.5 + 0.8));
    }

    final Vector aim(Player player) {
        Vector way = player.getLocation().add(0, 1.0, 0).toVector()
                .subtract(this.entity.getLocation().add(0, this.entity.getHeight() * 0.6, 0).toVector());
        return way.lengthSquared() < 0.01 ? new Vector(0, -1, 0) : way.normalize();
    }

    /** Кто нанёс больше всех. Ему под ноги и падает дроп, чтобы ядро не улетело в лаву. */
    final Player bestFighter() {
        return this.damage.entrySet().stream()
                .sorted(Map.Entry.<UUID, Double>comparingByValue().reversed())
                .map(entry -> Bukkit.getPlayer(entry.getKey()))
                .filter(player -> player != null && canFight(player) && player.getWorld().equals(this.room.getWorld())
                        && player.getLocation().distanceSquared(this.room) < 64 * 64)
                .findFirst().orElse(null);
    }

    final double totalDamage() {
        return this.damage.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static void set(LivingEntity mob, Attribute attribute, double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }
}
