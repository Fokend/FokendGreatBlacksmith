package me.fokend.greatblacksmith;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;

// чертёж арены. координаты от центра, y = 0 это пол
record ArenaBlueprint(List<Cell> cells) {

    record Cell(int x, int y, int z, BlockData data) {
    }

    static ArenaBlueprint load(JavaPlugin plugin) {
        try (InputStream raw = plugin.getResource("arena.dat")) {
            if (raw == null) {
                throw new IllegalStateException("В jar нет arena.dat");
            }
            DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)));
            BlockData[] palette = new BlockData[in.readUnsignedShort()];
            for (int i = 0; i < palette.length; i++) {
                palette[i] = Bukkit.createBlockData("minecraft:" + new String(in.readNBytes(in.readUnsignedShort()), StandardCharsets.UTF_8));
            }
            int count = in.readInt();
            List<Cell> cells = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                cells.add(new Cell(in.readByte(), in.readByte(), in.readByte(), palette[in.readUnsignedByte()]));
            }
            return new ArenaBlueprint(List.copyOf(cells));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static boolean isFoundation(Material material) {
        return switch (material) {
            case BLACKSTONE, BASALT, COBBLED_DEEPSLATE, TUFF -> true;
            default -> false;
        };
    }
}
