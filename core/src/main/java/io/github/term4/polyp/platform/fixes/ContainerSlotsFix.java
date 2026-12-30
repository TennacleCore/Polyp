package io.github.term4.polyp.platform.fixes;

import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponents;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.ItemStackTemplate;
import net.minestom.server.network.NetworkBuffer;
import net.minestom.server.utils.collection.ObjectArray;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Vanilla writes each slot of the {@code container} component as an optional item; Minestom leaves the flag out, so a
 * modern client misreads a filled shulker box or disconnects. Item patches find a component by id, so the id is
 * registered again with vanilla's form.
 */
public final class ContainerSlotsFix {

    private static final int MAX_SLOTS = 256; // ItemContainerContents

    private static final NetworkBuffer.Type<List<ItemStack>> SLOTS = ItemStackTemplate.NETWORK_TYPE.optional()
            .transform(slot -> slot == null ? ItemStack.AIR : slot, (ItemStack slot) -> slot.isAir() ? null : slot)
            .list(MAX_SLOTS);

    private ContainerSlotsFix() {}

    public static void install() {
        DataComponent<List<ItemStack>> stock = DataComponents.CONTAINER;
        register(DataComponent.createHeadless(stock.id(), stock.key(), SLOTS, stock.codec(), List::copyOf));
    }

    public static void uninstall() { register(DataComponents.CONTAINER); }

    @SuppressWarnings("unchecked")
    private static void register(DataComponent<?> component) {
        try {
            Field ids = Class.forName("net.minestom.server.component.DataComponentImpl").getDeclaredField("IDS");
            ids.setAccessible(true);
            ((ObjectArray<DataComponent<?>>) ids.get(null)).set(component.id(), component);
        } catch (ReflectiveOperationException e) {
            LoggerFactory.getLogger(ContainerSlotsFix.class).warn("container slots fix unavailable: {}", e.toString());
        }
    }
}
