package io.github.term4.polyp.platform.fixes.client;

import io.github.term4.polyp.mechanics.consumable.ConsumableSystem;
import io.github.term4.polyp.platform.inventory.InventorySync;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.presets.vanilla18.Consumables;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.event.player.PlayerUseItemOnBlockEvent;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.listener.UseItemListener;
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import java.util.concurrent.TimeUnit;

/**
 * 1.8's C08 at a block must fall back to USE the item (a bow draw aimed at the bridge floor); a modern
 * client sends its own follow-up USE_ITEM, so the fallback must never double-start for it.
 */
class LegacyUseOnBlockFixTest extends HeadlessServerTest {

    @BeforeAll
    static void installFix() {
        LegacyUseOnBlockFix.install(MinecraftServer.getGlobalEventHandler());
        ConsumableSystem.install(polyp, Consumables.config());
    }

    // the fallback lands at the tick's end, once no client use_item has shown up
    private static void useOnBlock(Player p) {
        EventDispatcher.call(new PlayerUseItemOnBlockEvent(p, PlayerHand.MAIN, p.getItemInMainHand(),
                new Vec(8, 40, 8), Vec.ZERO, BlockFace.TOP));
        MinecraftServer.getSchedulerManager().processTickEnd();
    }

    @Test
    void ownUseItemNotDoubled() {
        Player p = FakePlayer.connect(instance, new Pos(8.5, 42, 8.5), "LegacyRod").player;
        polyp.clientInfo().setConnectionDetails(p, "{\"version\": 47}");
        p.setItemInMainHand(ItemStack.of(Material.FISHING_ROD));
        int[] uses = {0};
        var node = EventNode.all("count-uses");
        node.addListener(PlayerUseItemEvent.class, e -> {
            if (e.getPlayer() == p) uses[0]++;
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            EventDispatcher.call(new PlayerUseItemOnBlockEvent(p, PlayerHand.MAIN, p.getItemInMainHand(),
                    new Vec(8, 40, 8), Vec.ZERO, BlockFace.TOP));
            // the 1.8 client's own fallback, as the packet path delivers it
            var packet = new ClientUseItemPacket(PlayerHand.MAIN, 0, 0f, 0f);
            EventDispatcher.call(new PlayerPacketEvent(p, packet));
            UseItemListener.useItemListener(packet, p);
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertEquals(1, uses[0], "one click, one use: the fallback is not synthesized on top of the client's");
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            p.remove();
        }
    }

    @Test
    void aLegacyBlockAimedDrawStartsTheUse() {
        Player p = FakePlayer.connect(instance, new Pos(8.5, 42, 8.5), "LegacyDraw").player;
        polyp.clientInfo().setConnectionDetails(p, "{\"version\": 47}");
        p.setItemInMainHand(ItemStack.of(Material.BOW));
        try {
            useOnBlock(p);
            assertNotNull(p.getItemUseHand(), "the 1.8 fallback must start the bow draw");
            assertEquals(PlayerHand.MAIN, p.getItemUseHand());
            for (int i = 0; i < 20; i++) p.tick(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
            // a repeat C08 can only mean the client's draw RESTARTED (a drawing 1.8 client never re-sends):
            // the old span must never bank into the new draw
            useOnBlock(p);
            assertEquals(PlayerHand.MAIN, p.getItemUseHand());
            assertEquals(0, p.getCurrentItemUseTime(), "a repeat press restarts the draw clock");
        } finally {
            p.remove();
        }
    }

    @Test
    void aRecountCutSpans() {
        Player p = FakePlayer.connect(instance, new Pos(8.5, 42, 8.5), "LegacyEatCut").player;
        polyp.clientInfo().setConnectionDetails(p, "{\"version\": 47}");
        InventorySync sync = ((PolypPlayer) p).inventorySync();
        sync.countChangeEndsUse(true);
        p.setFood(10);
        p.setItemInMainHand(ItemStack.of(Material.BREAD, 5));
        sync.broadcast(); // the join's full resend, which would end a running eat
        try {
            useOnBlock(p);
            assertEquals(PlayerHand.MAIN, p.getItemUseHand());
            for (int i = 0; i < 10; i++) p.tick(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
            sync.broadcast();
            p.setItemInMainHand(ItemStack.of(Material.BREAD, 4));
            sync.broadcast();
            // the 1.8 client's eat ended at the recount; its re-arm joins the server's, which never stopped
            useOnBlock(p);
            assertEquals(10, p.getCurrentItemUseTime());
            assertFalse(sync.useCut());
        } finally {
            p.remove();
        }
    }

    @Test
    void aModernClientIsUntouched() {
        Player p = FakePlayer.connect(instance, new Pos(8.5, 42, 8.5), "ModernDraw").player;
        polyp.clientInfo().setConnectionDetails(p, "{\"version\": 774}");
        p.setItemInMainHand(ItemStack.of(Material.BOW));
        try {
            useOnBlock(p);
            assertNull(p.getItemUseHand(), "modern clients send their own USE_ITEM - no fallback");
        } finally {
            p.remove();
        }
    }
}
