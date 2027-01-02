package me.fokend.greatblacksmith.boss;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

// решётка за троном. жив король, значит закрыто, помер, проходите
final class KingGate {
    private static final int BEHIND = 20;
    private static final int TALL = 16;

    private final World world;
    private final int x1;
    private final int z1;
    private final int x2;
    private final int z2;
    private final int bottom;
    private final int top;

    private KingGate(World world, int x1, int z1, int x2, int z2, int bottom, int top) {
        this.world = world;
        this.x1 = x1;
        this.z1 = z1;
        this.x2 = x2;
        this.z2 = z2;
        this.bottom = bottom;
        this.top = top;
    }

    /** Ищет за спиной короля проход, над которым висят прутья. Нет такого, значит комната без решётки. */
    static KingGate find(Location throne) {
        Vector back = throne.getDirection().setY(0).normalize().multiply(-1);
        int dx = (int) Math.round(back.getX());
        int dz = (int) Math.round(back.getZ());
        if (Math.abs(dx) + Math.abs(dz) != 1) {
            return null;
        }
        Block from = throne.getBlock();
        for (int away = 2; away <= BEHIND; away++) {
            for (int up = -6; up <= TALL; up++) {
                Block bars = from.getRelative(dx * away, up, dz * away);
                if (bars.getType() != Material.IRON_BARS || !bars.getRelative(0, -1, 0).getType().isAir()) {
                    continue;
                }
                int top = bars.getY() - 1;
                int bottom = top;
                while (top - bottom < TALL && bars.getWorld().getBlockAt(bars.getX(), bottom - 1, bars.getZ()).isPassable()) {
                    bottom--;
                }
                int left = side(bars, -Math.abs(dz), -Math.abs(dx));
                int right = side(bars, Math.abs(dz), Math.abs(dx));
                return new KingGate(bars.getWorld(), bars.getX() - Math.abs(dz) * left, bars.getZ() - Math.abs(dx) * left,
                        bars.getX() + Math.abs(dz) * right, bars.getZ() + Math.abs(dx) * right, bottom, top);
            }
        }
        return null;
    }

    private static int side(Block bars, int dx, int dz) {
        int steps = 0;
        while (steps < 8 && bars.getRelative(dx * (steps + 1), 0, dz * (steps + 1)).getType() == Material.IRON_BARS) {
            steps++;
        }
        return steps;
    }

    static KingGate load(World world, ConfigurationSection s) {
        return s == null || world == null ? null : new KingGate(world, s.getInt("x1"), s.getInt("z1"), s.getInt("x2"), s.getInt("z2"),
                s.getInt("bottom"), s.getInt("top"));
    }

    void save(ConfigurationSection s) {
        s.set("x1", this.x1);
        s.set("z1", this.z1);
        s.set("x2", this.x2);
        s.set("z2", this.z2);
        s.set("bottom", this.bottom);
        s.set("top", this.top);
    }

    boolean owns(Block block) {
        return block.getType() == Material.IRON_BARS && block.getWorld().equals(this.world)
                && block.getX() >= this.x1 && block.getX() <= this.x2 && block.getZ() >= this.z1 && block.getZ() <= this.z2
                && block.getY() >= this.bottom && block.getY() <= this.top;
    }

    /** Двигает решётку на один ряд за раз. */
    void move(boolean shut) {
        if (!this.world.isChunkLoaded(this.x1 >> 4, this.z1 >> 4) || !this.world.isChunkLoaded(this.x2 >> 4, this.z2 >> 4)) {
            return;
        }
        if (shut) {
            for (int y = this.top; y >= this.bottom; y--) {
                if (!rowShut(y)) {
                    if (!someoneUnder()) {
                        row(y, true);
                    }
                    return;
                }
            }
        } else {
            for (int y = this.bottom; y <= this.top; y++) {
                if (rowHasBars(y)) {
                    row(y, false);
                    return;
                }
            }
        }
    }

    void open() {
        for (int y = this.bottom; y <= this.top; y++) {
            row(y, false);
        }
    }

    private boolean rowShut(int y) {
        for (int x = this.x1; x <= this.x2; x++) {
            for (int z = this.z1; z <= this.z2; z++) {
                if (this.world.getBlockAt(x, y, z).getType().isAir()) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean rowHasBars(int y) {
        for (int x = this.x1; x <= this.x2; x++) {
            for (int z = this.z1; z <= this.z2; z++) {
                if (this.world.getBlockAt(x, y, z).getType() == Material.IRON_BARS) {
                    return true;
                }
            }
        }
        return false;
    }

    // на голову решётку не роняем
    private boolean someoneUnder() {
        for (Player player : this.world.getPlayers()) {
            Location at = player.getLocation();
            if (at.getX() > this.x1 - 1 && at.getX() < this.x2 + 2 && at.getZ() > this.z1 - 1 && at.getZ() < this.z2 + 2
                    && at.getY() > this.bottom - 2 && at.getY() < this.top + 2) {
                return true;
            }
        }
        return false;
    }

    private void row(int y, boolean shut) {
        for (int x = this.x1; x <= this.x2; x++) {
            for (int z = this.z1; z <= this.z2; z++) {
                Block block = this.world.getBlockAt(x, y, z);
                if (shut && block.getType().isAir()) {
                    block.setBlockData(bars(), false);
                } else if (!shut && block.getType() == Material.IRON_BARS) {
                    block.setType(Material.AIR, false);
                }
            }
        }
        this.world.playSound(new Location(this.world, (this.x1 + this.x2) / 2.0, y, (this.z1 + this.z2) / 2.0), Sound.BLOCK_CHAIN_PLACE, 2.0F, 0.6F);
    }

    private BlockData bars() {
        return Material.IRON_BARS.createBlockData(this.x1 == this.x2 ? "[north=true,south=true]" : "[east=true,west=true]");
    }
}
