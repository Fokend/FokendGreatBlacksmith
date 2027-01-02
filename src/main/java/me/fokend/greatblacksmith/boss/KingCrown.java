package me.fokend.greatblacksmith.boss;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

// корона из маленьких золотых блоков. сидит на голове и крутится вместе с ней, ресурспак не нужен
final class KingCrown {
    private final LivingEntity king;
    private final List<BlockDisplay> parts = new ArrayList<>();
    private final List<Vector3f> places = new ArrayList<>();
    private final float neck;
    private float pitch;

    KingCrown(LivingEntity king, double scale) {
        this.king = king;
        this.neck = 0.6F * (float) scale;
        float head = (float) (0.66 * scale); // череп 0.6, остальное зазор, иначе золото мигает сквозь кость
        float half = head / 2;
        float thin = 0.07F * (float) scale;
        float band = 0.14F * (float) scale;
        float down = -0.10F * (float) scale;
        part(Material.GOLD_BLOCK, -half, down, -half, head, band, thin);
        part(Material.GOLD_BLOCK, -half, down, half - thin, head, band, thin);
        part(Material.GOLD_BLOCK, -half, down, -half, thin, band, head);
        part(Material.GOLD_BLOCK, half - thin, down, -half, thin, band, head);
        float w = 0.13F * (float) scale;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) {
                    continue;
                }
                float high = (x == 0 || z == 0 ? 0.26F : 0.16F) * (float) scale; // средние зубцы выше, как на рисунке
                part(Material.GOLD_BLOCK, x * (half - w / 2) - w / 2, down + band, z * (half - w / 2) - w / 2, w, high, w);
            }
        }
        part(Material.REDSTONE_BLOCK, -w / 2, down + band * 0.15F, half - thin / 2, w, band * 0.7F, thin);
        turn();
    }

    private void part(Material material, float x, float y, float z, float sx, float sy, float sz) {
        Location at = this.king.getLocation();
        at.setPitch(0);
        BlockDisplay display = this.king.getWorld().spawn(at, BlockDisplay.class, d -> {
            d.setBlock(material.createBlockData());
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(x, y, z), new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
            d.setTeleportDuration(2);
            d.setInterpolationDuration(2);
            d.setBrightness(new org.bukkit.entity.Display.Brightness(12, 0));
        });
        this.king.addPassenger(display);
        this.parts.add(display);
        this.places.add(new Vector3f(x, y, z));
    }

    void turn() {
        Location look = this.king.getLocation();
        boolean nod = Math.abs(look.getPitch() - this.pitch) > 1;
        if (nod) {
            this.pitch = look.getPitch();
        }
        // голова кивает вокруг шеи, а дисплей вокруг макушки. разницу досчитываем, а то корона съедет на нос
        double angle = Math.toRadians(this.pitch);
        float up = (float) (this.neck * (1 - Math.cos(angle)));
        float ahead = (float) (this.neck * Math.sin(angle));
        for (int i = 0; i < this.parts.size(); i++) {
            BlockDisplay part = this.parts.get(i);
            part.setRotation(look.getYaw(), this.pitch);
            if (nod) {
                Transformation now = part.getTransformation();
                Vector3f place = new Vector3f(this.places.get(i)).add(0, up, ahead);
                part.setInterpolationDelay(0);
                part.setTransformation(new Transformation(place, now.getLeftRotation(), now.getScale(), now.getRightRotation()));
            }
        }
    }

    void remove() {
        this.parts.forEach(BlockDisplay::remove);
        this.parts.clear();
    }
}
