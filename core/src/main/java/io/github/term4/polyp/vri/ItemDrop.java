package io.github.term4.polyp.vri;

import io.github.term4.polyp.api.event.item.ItemSpawnEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.vri.VriConfig;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.platform.player.PolypPlayer;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.inventory.InventoryCloseEvent;
import net.minestom.server.event.item.ItemDropEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.inventory.TransactionOption;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Spawns dropped items (Q / drag-out / cursor stack on inventory close) - Minestom fires {@link ItemDropEvent}
 * but spawns nothing. Vanilla 1.8 {@code EntityHuman.a}: eye - 0.3, thrown 0.3 b/t along the look, 40t pickup
 * delay. Container closes route here natively; the close listener adds the own-screen close Minestom misses.
 * No-take GUIs: cancel {@link ItemDropEvent} and reclaim the cursor in their own close listener.
 */
public final class ItemDrop {


    private ItemDrop() {}

    public static void install(EventNode<@NotNull Event> node, Vri vri) {
        node.addListener(InventoryCloseEvent.class, e -> {
            // containers drop the cursor natively (removeViewer); only the player's own screen leaks it
            var inventory = e.getPlayer().getInventory();
            if (e.getInventory() != inventory) return;
            // a profile's PlayerConfig.cursorOnClose owns the close instead
            if (e.getPlayer() instanceof PolypPlayer op && op.inventorySync().cursorOnClose() != null) return;
            ItemStack cursor = inventory.getCursorItem();
            if (cursor.isAir()) return;
            inventory.setCursorItem(ItemStack.AIR);
            if (!VriConfig.on(vri.configFor(e.getPlayer()).itemDrop, e.getPlayer())) {
                // tossing is off, but the close may not strand the stack: what the slots cannot take stays on
                // the cursor for the next open, never on the floor
                inventory.setCursorItem(inventory.addItemStack(cursor, TransactionOption.ALL));
                inventory.update();
                return;
            }
            ItemDropEvent drop = new ItemDropEvent(e.getPlayer(), cursor);
            EventDispatcher.call(drop); // spawned by the listener below
            MinecraftServer.getSchedulerManager().scheduleEndOfTick(() -> {
                if (!drop.isCancelled()) return;
                inventory.setCursorItem(cursor); // the reclaim window for no-take GUIs
                MinecraftServer.getSchedulerManager().scheduleNextTick(() -> {
                    // unclaimed on a closed screen is invisible limbo - back into the slots
                    if (e.getPlayer().getOpenInventory() == null && inventory.getCursorItem().equals(cursor)) {
                        inventory.setCursorItem(inventory.addItemStack(cursor, TransactionOption.ALL));
                        inventory.update();
                    }
                });
            });
        });
        // tossing off keeps the item: Minestom takes it out of the hand for any drop nobody cancels
        node.addListener(ItemDropEvent.class, e -> {
            if (!VriConfig.on(vri.configFor(e.getPlayer()).itemDrop, e.getPlayer())) e.setCancelled(true);
        });
        // end-of-tick: a reactor reads the FINAL cancelled state, whatever order the listeners ran in
        node.addListener(ItemDropEvent.class, e ->
                MinecraftServer.getSchedulerManager().scheduleEndOfTick(() -> {
            if (e.isCancelled()) return;
            Player player = e.getPlayer();
            Instance instance = player.getInstance();
            VriConfig cfg = vri.configFor(player);
            if (instance == null || !VriConfig.on(cfg.itemDrop, player)) return;

            VriConfig.VriContext ctx = new VriConfig.VriContext(player);
            TossRules toss = FieldValue.resolve(cfg.tossRules, ctx, TossRules.VANILLA);
            double yaw = Math.toRadians(player.getPosition().yaw()), pitch = Math.toRadians(player.getPosition().pitch());
            var rnd = ThreadLocalRandom.current();
            double vx = -Math.sin(yaw) * Math.cos(pitch) * toss.speed();
            double vz = Math.cos(yaw) * Math.cos(pitch) * toss.speed();
            double vy = -Math.sin(pitch) * toss.speed() + toss.lift();
            double angle = rnd.nextFloat() * Math.PI * 2;
            double scatter = toss.scatter() * rnd.nextFloat();
            vx += Math.cos(angle) * scatter;
            vy += (rnd.nextFloat() - rnd.nextFloat()) * toss.wobble();
            vz += Math.sin(angle) * scatter;

            DroppedItemEntity.spawn(instance,
                    player.getPosition().add(0, player.getEyeHeight() - 0.30000001192092896, 0),
                    new Vec(vx, vy, vz), e.getItemStack(), FieldValue.resolve(cfg.itemPhysics, ctx),
                    toss.pickupDelay(), ItemSpawnEvent.Cause.PLAYER_DROP, player);
        }));
    }
}
