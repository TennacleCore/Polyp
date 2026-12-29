package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.cooldown.CooldownConfig;
import io.github.term4.polyp.mechanics.cooldown.CooldownSystem;
import io.github.term4.polyp.api.event.projectile.ProjectileLaunchEvent;
import io.github.term4.polyp.mechanics.projectile.types.Fireball;
import io.github.term4.polyp.mechanics.projectile.types.Snowball;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.platform.inventory.InventorySync;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.testsupport.FakePlayer;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;
import io.github.term4.polyp.tracking.ClientVersion;
import io.github.term4.polyp.platform.compatibility.CompatConfig;
import io.github.term4.polyp.platform.compatibility.Compat18;
import net.minestom.server.network.packet.server.play.SetSlotPacket;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.event.player.PlayerUseItemOnBlockEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * One click = one throw: a block-aimed click arrives as use_item_on_block FOLLOWED by use_item (a plain throwable has
 * no block action, so the client sends both) and vanilla launches from use_item alone. The fire charge is the inverse -
 * its client-side block use consumes the click, so use_item_on_block is the only signal when aimed at a block.
 */
class ThrowableItemTypeTest extends HeadlessServerTest {

    private interface Throwing {
        void run(FakePlayer thrower, AtomicInteger launches);
    }

    private static void withThrowables(String playerName, Throwing test) {
        var system = new ProjectileSystem(Polyp.getInstance(), Vanilla18.projectiles());
        system.registerVanillaDefaults();
        system.enable(Snowball.KEY);
        system.enable(Fireball.KEY);
        var handler = MinecraftServer.getGlobalEventHandler();
        handler.addChild(system.node());
        AtomicInteger launches = new AtomicInteger();
        EventNode<Event> counter = EventNode.all("test:launch-counter");
        counter.addListener(ProjectileLaunchEvent.class, e -> launches.incrementAndGet());
        handler.addChild(counter);
        try {
            FakePlayer thrower = FakePlayer.connect(instance, new Pos(8.5, 65, 8.5), playerName);
            test.run(thrower, launches);
            thrower.player.remove();
        } finally {
            system.disable(Snowball.KEY);
            system.disable(Fireball.KEY);
            handler.removeChild(counter);
            handler.removeChild(system.node());
        }
    }

    @Test
    void refusedThrowCostsNothing() {
        CooldownSystem cooldowns = CooldownSystem.install(polyp);
        InstanceContainer inst = flatInstance(MechanicsProfile.builder()
                .set(MechanicsKeys.COOLDOWNS, CooldownConfig.builder().cooldown(Material.SNOWBALL, 20).build())
                .build());
        var system = new ProjectileSystem(Polyp.getInstance(), Vanilla18.projectiles());
        system.registerVanillaDefaults();
        system.enable(Snowball.KEY);
        var handler = MinecraftServer.getGlobalEventHandler();
        handler.addChild(system.node());
        FakePlayer thrower = FakePlayer.connect(inst, new Pos(8.5, 65, 8.5), "RefusedThrower");
        var p = thrower.player;
        // only this thrower: a node on the global handler outlives nothing, but a blanket refusal would be
        // every other test's launch too
        EventNode<Event> refuse = EventNode.all("test:refuse-launch");
        refuse.addListener(ProjectileLaunchEvent.class, e -> {
            if (e.snapshot().shooter() == p) e.setCancelled(true);
        });
        handler.addChild(refuse);
        try {
            ItemStack snowballs = ItemStack.of(Material.SNOWBALL, 16);
            p.setItemInMainHand(snowballs);
            InventorySync sync = ((PolypPlayer) p).inventorySync();
            sync.broadcast();
            thrower.sent.clear();
            EventDispatcher.call(new PlayerUseItemEvent(p, PlayerHand.MAIN, snowballs, 0));
            assertEquals(16, p.getItemInMainHand().amount(), "the snowball stays in hand");
            assertFalse(cooldowns.isOnCooldown(p, Material.SNOWBALL), "and the cooldown is never armed");
            sync.broadcast();
            assertTrue(thrower.sent(SetSlotPacket.class).stream().anyMatch(s -> s.slot() == 36 && s.itemStack().amount() == 16),
                    "and goes back to the client, which threw one itself");
        } finally {
            p.remove();
            handler.removeChild(refuse);
            system.disable(Snowball.KEY);
            handler.removeChild(system.node());
        }
    }

    @Test
    void snowballBlockAimedClickThrowsExactlyOnce() {
        withThrowables("SnowThrower", (thrower, launches) -> {
            var p = thrower.player;
            ItemStack snowballs = ItemStack.of(Material.SNOWBALL, 16);
            p.setItemInMainHand(snowballs);
            EventDispatcher.call(new PlayerUseItemOnBlockEvent(p, PlayerHand.MAIN, snowballs,
                    new Vec(8, 64, 9), new Vec(0.5, 1, 0.5), BlockFace.TOP));
            EventDispatcher.call(new PlayerUseItemEvent(p, PlayerHand.MAIN, snowballs, 0));
            assertEquals(1, launches.get(), "the pair is one click: one snowball");
            assertEquals(15, p.getItemInMainHand().amount(), "consumed once");
        });
    }

    @Test
    void fireChargeThrowsOnceFromEitherPacket() {
        withThrowables("ChargeThrower", (thrower, launches) -> {
            var p = thrower.player;
            ItemStack charge = ItemStack.of(Material.FIRE_CHARGE, 16);
            p.setItemInMainHand(charge);
            // block-aimed: the client consumed the click (lights fire), use_item_on_block is the sole signal
            EventDispatcher.call(new PlayerUseItemOnBlockEvent(p, PlayerHand.MAIN, charge,
                    new Vec(8, 64, 9), new Vec(0.5, 1, 0.5), BlockFace.TOP));
            assertEquals(1, launches.get(), "the fire charge throws from use_item_on_block");
            // its client-side use FAILED (1.8 adventure edge): use_item follows in the same tick - the same click
            EventDispatcher.call(new PlayerUseItemEvent(p, PlayerHand.MAIN, p.getItemInMainHand(), 0));
            assertEquals(1, launches.get(), "the same-tick use_item is not a second throw");
            assertEquals(15, p.getItemInMainHand().amount(), "consumed once");
        });
    }

    @Test
    void throwSwingFollowsTheProfile() {
        int predicting = ClientVersion.OWN_USE_SWING_PROTOCOL_MAX + 1;
        assertEquals(1, throwSwings(predicting, null, Material.SNOWBALL, "SwingModern"), "modern: vanilla swings for viewers");
        assertEquals(0, throwSwings(predicting, Compat18.config(), Material.SNOWBALL, "SwingLegacy"), "1.8: no throw swing");
        assertEquals(0, throwSwings(ClientVersion.OWN_USE_SWING_PROTOCOL_MAX, null, Material.SNOWBALL, "SwingOwn"), "26.2 sends its own");
        assertEquals(0, throwSwings(predicting, null, Material.FIRE_CHARGE, "SwingCharge"), "no fire charge use in the air");
        assertEquals(1, throwSwings(predicting, null, Material.FIRE_CHARGE, "SwingBlock", true), "on a block it has one");
        assertEquals(1, throwSwings(predicting, Compat18.config(), Material.FIRE_CHARGE, "SwingBlockL", true), "in 1.8 too");
        assertEquals(0, throwSwings(47, Compat18.config(), Material.FIRE_CHARGE, "SwingBlockO", true), "a 1.8 client sends its own");
    }

    private static long throwSwings(int protocol, CompatConfig compat, Material material, String name) {
        return throwSwings(protocol, compat, material, name, false);
    }

    private static long throwSwings(int protocol, CompatConfig compat, Material material, String name, boolean onBlock) {
        long[] swings = new long[1];
        withThrowables(name, (thrower, launches) -> {
            FakePlayer viewer = FakePlayer.connect(instance, new Pos(10.5, 65, 8.5), name + "V");
            try {
                PolypPlayer p = (PolypPlayer) thrower.player;
                long deadline = System.currentTimeMillis() + 2000;
                while (!p.getViewers().contains(viewer.player) && System.currentTimeMillis() < deadline) Thread.onSpinWait();
                polyp.clientInfo().setProtocol(p, protocol);
                p.compat().apply(compat, p);
                ItemStack stack = ItemStack.of(material, 16);
                p.setItemInMainHand(stack);
                viewer.sent.clear();
                if (onBlock) EventDispatcher.call(new PlayerUseItemOnBlockEvent(p, PlayerHand.MAIN, stack,
                        new Vec(8, 64, 9), new Vec(0.5, 1, 0.5), BlockFace.TOP));
                else EventDispatcher.call(new PlayerUseItemEvent(p, PlayerHand.MAIN, stack, 0));
                assertEquals(1, launches.get(), "thrown");
                swings[0] = viewer.sent(SwingAnimationPacket.class).stream().filter(s -> s.entityId() == p.getEntityId()).count();
            } finally {
                viewer.player.remove();
            }
        });
        return swings[0];
    }
}
