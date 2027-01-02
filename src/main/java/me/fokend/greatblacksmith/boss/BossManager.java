package me.fokend.greatblacksmith.boss;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import me.fokend.greatblacksmith.FokendGreatBlacksmith;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

// боссы в ванильных данжах. комнату строишь сам, плагин только заселяет
public final class BossManager implements Listener {
    private static final List<String> IDS = List.of("ifrit", "breeze");
    private static final List<String> ACTIONS = List.of("room", "clearroom", "spawn", "stop", "reset", "status");
    private static final List<String> CORES = List.of("cb_orange", "cb_purple", "cb_green");
    private static final int WAKE_SECONDS = 5;

    private final FokendGreatBlacksmith plugin;
    final NamespacedKey bossKey;
    private final NamespacedKey shotKey;
    private final File dataFile;
    private YamlConfiguration config;
    private YamlConfiguration data;
    private final Map<String, Boss> active = new HashMap<>();
    private final Map<String, Integer> waking = new HashMap<>();
    private final Map<Block, Long> fires = new HashMap<>();
    private int ticks;

    public BossManager(FokendGreatBlacksmith plugin) {
        this.plugin = plugin;
        this.bossKey = new NamespacedKey(plugin, "boss");
        this.shotKey = new NamespacedKey(plugin, "boss_shot");
        this.dataFile = new File(plugin.getDataFolder(), "bosses-data.yml");
        reload();
        this.data = YamlConfiguration.loadConfiguration(this.dataFile);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 1L);
    }

    private void reload() {
        File file = new File(this.plugin.getDataFolder(), "bosses.yml");
        if (!file.exists()) {
            this.plugin.saveResource("bosses.yml", false);
        }
        this.config = YamlConfiguration.loadConfiguration(file);
    }

    public void shutdown() {
        List.copyOf(this.active.values()).forEach(Boss::remove);
        this.active.clear();
        List.copyOf(this.fires.keySet()).forEach(this::putOut);
    }

    // ---- тик ----

    private void tick() {
        this.ticks++;
        for (Boss boss : List.copyOf(this.active.values())) {
            boolean alive;
            try {
                alive = boss.tick();
            } catch (RuntimeException ex) {
                this.plugin.getLogger().log(java.util.logging.Level.SEVERE, "Босс " + boss.id + " сломался, убираю его", ex);
                alive = false;
            }
            if (!alive && this.active.remove(boss.id, boss)) {
                boss.remove();
            }
        }
        if (this.ticks % 20 == 0) {
            IDS.forEach(this::checkRoom);
            long now = System.currentTimeMillis();
            List.copyOf(this.fires.entrySet()).forEach(entry -> {
                if (entry.getValue() <= now) {
                    putOut(entry.getKey());
                }
            });
        }
    }

    private void checkRoom(String id) {
        ConfigurationSection cfg = this.config.getConfigurationSection(id);
        Location room = room(id);
        if (cfg == null || room == null || this.active.containsKey(id) || nextAt(id) > System.currentTimeMillis()
                || !room.getWorld().isChunkLoaded(room.getBlockX() >> 4, room.getBlockZ() >> 4)) {
            this.waking.remove(id);
            return;
        }
        double wake = cfg.getDouble("wake-radius", 10);
        List<Player> near = new ArrayList<>();
        for (Player player : room.getWorld().getPlayers()) {
            if (Boss.canFight(player) && player.getLocation().distanceSquared(room) <= wake * wake) {
                near.add(player);
            }
        }
        if (near.isEmpty()) {
            this.waking.remove(id);
            return;
        }
        int left = this.waking.merge(id, 1, Integer::sum);
        if (left > WAKE_SECONDS) {
            this.waking.remove(id);
            spawn(id, room);
            return;
        }
        for (Player player : near) {
            player.showTitle(Title.title(Component.text(cfg.getString("name", id), NamedTextColor.GOLD),
                    Component.text("просыпается... " + (WAKE_SECONDS - left + 1), NamedTextColor.GRAY),
                    Title.Times.times(java.time.Duration.ZERO, java.time.Duration.ofMillis(1100), java.time.Duration.ofMillis(200))));
            player.playSound(room, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 2.0F, 0.6F);
        }
    }

    private boolean spawn(String id, Location room) {
        ConfigurationSection cfg = this.config.getConfigurationSection(id);
        if (cfg == null || this.active.containsKey(id)) {
            return false;
        }
        Boss boss = switch (id) {
            case "ifrit" -> new IfritBoss(this, cfg, room.clone());
            case "breeze" -> new HurricaneBreezeBoss(this, cfg, room.clone());
            default -> throw new IllegalArgumentException(id);
        };
        if (!boss.entity.isValid()) {
            // мирная сложность или кто то запретил спавн
            boss.remove();
            return false;
        }
        this.active.put(id, boss);
        room.getWorld().playSound(room, Sound.ENTITY_ENDER_DRAGON_GROWL, 2.0F, 1.3F);
        return true;
    }

    // ---- то, чем пользуются боссы ----

    void markShot(Projectile shot, String id) {
        shot.getPersistentDataContainer().set(this.shotKey, PersistentDataType.STRING, id);
        shot.setPersistent(false);
    }

    ItemStack core(String id) {
        return this.plugin.createUpgradeCore(id);
    }

    ItemStack randomCore() {
        return core(CORES.get(ThreadLocalRandom.current().nextInt(CORES.size())));
    }

    // огонь временный и не расползается, а то комнату строили три часа
    void fire(Location at, boolean blue, int seconds) {
        Block block = at.getBlock();
        if (!block.getType().isAir() || !block.getRelative(0, -1, 0).getType().isSolid()) {
            return;
        }
        block.setBlockData((blue ? Material.SOUL_FIRE : Material.FIRE).createBlockData(), false);
        this.fires.put(block, System.currentTimeMillis() + seconds * 1000L);
    }

    private void putOut(Block block) {
        this.fires.remove(block);
        if (block.getType() == Material.FIRE || block.getType() == Material.SOUL_FIRE) {
            block.setType(Material.AIR, false);
        }
    }

    private Boss bossOf(Entity entity) {
        for (Boss boss : this.active.values()) {
            if (boss.entity.equals(entity)) {
                return boss;
            }
        }
        return null;
    }

    // ---- события ----

    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        if (this.fires.containsKey(event.getSource())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (event.getIgnitingBlock() != null && this.fires.containsKey(event.getIgnitingBlock())) {
            event.setCancelled(true);
        }
    }

    // свои обычные снаряды мобу нельзя, стреляет только плагин
    @EventHandler(ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Entity shooter && bossOf(shooter) != null
                && !event.getEntity().getPersistentDataContainer().has(this.shotKey)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHit(ProjectileHitEvent event) {
        String id = event.getEntity().getPersistentDataContainer().get(this.shotKey, PersistentDataType.STRING);
        if (id == null) {
            return;
        }
        Boss boss = this.active.get(id);
        if (boss == null) {
            event.setCancelled(true);
            event.getEntity().remove();
            return;
        }
        boss.onShotHit(event, event.getEntity());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBossDamage(EntityDamageEvent event) {
        Boss boss = bossOf(event.getEntity());
        if (boss == null) {
            return;
        }
        // /kill пусть работает, а лава, падение и удушье нет: иначе его просто замуруют
        if (!(event instanceof EntityDamageByEntityEvent)) {
            if (event.getCause() != EntityDamageEvent.DamageCause.KILL && event.getCause() != EntityDamageEvent.DamageCause.VOID) {
                event.setCancelled(true);
            }
            return;
        }
        // без потолка булава с большой высоты убивает с одного удара.
        double cap = boss.cfg.getDouble("max-hit", 20) * 2;
        if (event.getFinalDamage() > cap) {
            event.setDamage(event.getDamage() * cap / event.getFinalDamage());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBossHurt(EntityDamageByEntityEvent event) {
        Boss boss = bossOf(event.getEntity());
        if (boss != null && event.getDamageSource().getCausingEntity() instanceof Player player) {
            boss.damage.merge(player.getUniqueId(), Math.min(event.getFinalDamage(), boss.entity.getHealth()), Double::sum);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBossDeath(EntityDeathEvent event) {
        Boss boss = bossOf(event.getEntity());
        if (boss == null) {
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        this.active.remove(boss.id);
        boss.remove();
        // записали в тетрадь смерти или /kill: босс мёртв, но ядро надо заслужить
        boolean fair = boss.totalDamage() >= event.getEntity().getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue() * 0.5;
        if (!fair) {
            Bukkit.broadcast(Component.text(boss.name() + " умер не своей смертью, поэтому без добычи.", NamedTextColor.GRAY));
            return;
        }
        event.setDroppedExp(500);
        this.data.set(boss.id + ".next", System.currentTimeMillis() + (long) (boss.cfg.getDouble("respawn-hours", 24) * 3_600_000L));
        save();
        Player best = boss.bestFighter();
        Location at = best != null ? best.getLocation() : boss.room;
        for (ItemStack stack : boss.loot()) {
            Item item = at.getWorld().dropItem(at, stack);
            item.setInvulnerable(true); // лава рядом, ядро жалко
            item.setGlowing(true);
            item.setVelocity(new org.bukkit.util.Vector(0, 0.2, 0));
        }
        Bukkit.broadcast(Component.text(boss.name() + " повержен! ", NamedTextColor.GOLD)
                .append(Component.text(best != null ? "Больше всех бил " + best.getName() : "", NamedTextColor.YELLOW)));
    }

    // ---- комнаты и команды ----

    private Location room(String id) {
        ConfigurationSection s = this.data.getConfigurationSection(id + ".room");
        World world = s == null ? null : Bukkit.getWorld(s.getString("world", ""));
        return world == null ? null : new Location(world, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"));
    }

    private long nextAt(String id) {
        return this.data.getLong(id + ".next", 0L);
    }

    private void save() {
        try {
            this.data.save(this.dataFile);
        } catch (IOException ex) {
            this.plugin.getLogger().log(java.util.logging.Level.SEVERE, "Не сохранились комнаты боссов", ex);
        }
    }

    /** /blacksmith boss ... Права уже проверены. */
    public void command(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("reload")) {
            reload();
            say(sender, "bosses.yml перечитан. На уже живого босса подействует со следующего боя.", NamedTextColor.GREEN);
            return;
        }
        if (args.length < 3 || !IDS.contains(args[1].toLowerCase(Locale.ROOT)) || !ACTIONS.contains(args[2].toLowerCase(Locale.ROOT))) {
            say(sender, "/blacksmith boss <ifrit|breeze> <room|clearroom|spawn|stop|reset|status> или /blacksmith boss reload", NamedTextColor.YELLOW);
            return;
        }
        String id = args[1].toLowerCase(Locale.ROOT);
        switch (args[2].toLowerCase(Locale.ROOT)) {
            case "room" -> {
                if (!(sender instanceof Player player)) {
                    say(sender, "Встань в центр комнаты и напиши это в игре.", NamedTextColor.RED);
                    return;
                }
                Location at = player.getLocation();
                this.data.set(id + ".room.world", at.getWorld().getName());
                this.data.set(id + ".room.x", at.getBlockX() + 0.5);
                this.data.set(id + ".room.y", at.getBlockY() + 0.1);
                this.data.set(id + ".room.z", at.getBlockZ() + 0.5);
                save();
                say(sender, "Готово, " + id + " живёт здесь. Проснётся, когда рядом будет игрок в выживании.", NamedTextColor.GREEN);
            }
            case "clearroom" -> {
                this.data.set(id + ".room", null);
                save();
                say(sender, "Комната убрана, сам " + id + " больше не появится.", NamedTextColor.GREEN);
            }
            case "spawn" -> {
                Location at = sender instanceof Player player ? player.getLocation() : room(id);
                boolean ok = at != null && spawn(id, at);
                say(sender, ok ? "Призван." : "Не вышло: он уже жив, нет комнаты или стоит мирная сложность.", ok ? NamedTextColor.GREEN : NamedTextColor.RED);
            }
            case "stop" -> {
                Boss boss = this.active.remove(id);
                if (boss != null) {
                    boss.remove();
                }
                say(sender, boss != null ? "Убран, кулдаун не начался." : "Его сейчас нет.", NamedTextColor.YELLOW);
            }
            case "reset" -> {
                this.data.set(id + ".next", null);
                save();
                say(sender, "Кулдаун сброшен.", NamedTextColor.GREEN);
            }
            default -> {
                Boss boss = this.active.get(id);
                long wait = nextAt(id) - System.currentTimeMillis();
                Location room = room(id);
                say(sender, id + ": " + (boss != null ? "бой, хп " + Math.round(boss.entity.getHealth())
                        : wait > 0 ? "вернётся через " + (wait / 3_600_000L) + " ч " + (wait / 60_000L % 60) + " мин" : "ждёт гостей")
                        + ", комната: " + (room == null ? "не задана" : room.getWorld().getName() + " " + room.getBlockX() + " " + room.getBlockY() + " " + room.getBlockZ()),
                        NamedTextColor.YELLOW);
            }
        }
    }

    public List<String> complete(String[] args) {
        List<String> options = args.length == 2 ? List.of("ifrit", "breeze", "reload") : args.length == 3 ? ACTIONS : List.of();
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(option -> option.startsWith(typed)).toList();
    }

    private static void say(CommandSender sender, String text, NamedTextColor color) {
        sender.sendMessage(Component.text(text, color));
    }
}
