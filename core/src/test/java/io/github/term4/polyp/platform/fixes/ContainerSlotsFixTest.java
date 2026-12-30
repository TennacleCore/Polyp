package io.github.term4.polyp.platform.fixes;

import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.NetworkBuffer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContainerSlotsFixTest extends HeadlessServerTest {

    @Test
    void slotsCarryTheirFlag() {
        List<ItemStack> slots = List.of(ItemStack.of(Material.STONE, 3), ItemStack.AIR, ItemStack.of(Material.DIRT));
        ItemStack box = ItemStack.of(Material.SHULKER_BOX).with(DataComponents.CONTAINER, slots);
        int stock = NetworkBuffer.makeArray(ItemStack.NETWORK_TYPE, box).length;
        ContainerSlotsFix.install();
        try {
            byte[] wire = NetworkBuffer.makeArray(ItemStack.NETWORK_TYPE, box);
            int air = 1 + 1 + 1 + 1; // the id, the count and the two patch sizes an empty slot no longer writes
            assertEquals(stock + slots.size() - air, wire.length);
            assertEquals(slots, NetworkBuffer.wrap(wire, 0, wire.length).read(ItemStack.NETWORK_TYPE).get(DataComponents.CONTAINER));
        } finally {
            ContainerSlotsFix.uninstall();
        }
    }
}
