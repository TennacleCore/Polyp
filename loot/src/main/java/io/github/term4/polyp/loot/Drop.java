package io.github.term4.polyp.loot;

import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

/**
 * An item on its way out of a table. The count lives apart from the stack because vanilla keeps an emptied stack's
 * item: {@code set_count} to 0 followed by Looting's {@code enchanted_count_increase} still drops.
 */
public final class Drop {

    private ItemStack item;
    private int count;

    public Drop(ItemStack item, int count) {
        this.item = item.withAmount(1);
        this.count = count;
    }

    public static Drop of(Material material) {
        return new Drop(ItemStack.of(material), 1);
    }

    /** One of the item, components included; its amount means nothing. */
    public ItemStack item() {
        return item;
    }

    public void item(ItemStack item) {
        this.item = item.withAmount(1);
    }

    public Material material() {
        return item.material();
    }

    public int count() {
        return count;
    }

    public void count(int count) {
        this.count = count;
    }

    public boolean isEmpty() {
        return count <= 0 || item.isAir();
    }

    public ItemStack stack() {
        return isEmpty() ? ItemStack.AIR : item.withAmount(count);
    }
}
