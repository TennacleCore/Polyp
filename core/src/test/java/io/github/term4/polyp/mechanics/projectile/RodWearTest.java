package io.github.term4.polyp.mechanics.projectile;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.mechanics.projectile.entities.FishingBobberEntity;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// both eras: a reel costs the rod by what the bobber holds; a line dropped by leaving the rod costs nothing
class RodWearTest extends HeadlessServerTest {

    @BeforeAll
    static void installDurability() {
        DurabilitySystem.install(polyp);
    }

    /** The rod's damage after a cast that lands, then either a reel or a slot switch. */
    private static int wearAfter(ProjectileConfig config, boolean reel, String name) {
        var system = new ProjectileSystem(Polyp.getInstance(), config);
        MinecraftServer.getGlobalEventHandler().addChild(system.node());
        FakePlayer caster = FakePlayer.connect(instance, new Pos(8.5, 64, 8.5, 0f, 90f), name);
        try {
            ItemStack rod = ItemStack.of(Material.FISHING_ROD);
            caster.player.getInventory().setItemStack(0, rod);
            caster.player.getInventory().setItemStack(1, ItemStack.of(Material.STONE));
            caster.player.setHeldItemSlot((byte) 0);
            EventDispatcher.call(new PlayerUseItemEvent(caster.player, PlayerHand.MAIN, rod, 0));
            FishingBobberEntity bobber = caster.player.getTag(FishingBobberEntity.ACTIVE_BOBBER);
            assertNotNull(bobber);
            awaitSpawn(bobber);
            for (int t = 1; t <= 40 && !bobber.isOnGround(); t++) bobber.tick(t * 50L);
            assertTrue(bobber.isOnGround(), "the cast lands at the caster's feet");
            if (reel) {
                EventDispatcher.call(new PlayerUseItemEvent(caster.player, PlayerHand.MAIN, rod, 0));
            } else {
                caster.player.setHeldItemSlot((byte) 1);
                bobber.tick(41 * 50L);
            }
            assertTrue(bobber.isRemoved());
            return caster.player.getInventory().getItemStack(0).get(DataComponents.DAMAGE, 0);
        } finally {
            caster.player.remove();
            MinecraftServer.getGlobalEventHandler().removeChild(system.node());
        }
    }

    @Test
    void groundReelWears() {
        assertEquals(2, wearAfter(Vanilla18.projectiles(), true, "RodWear18"));
        assertEquals(2, wearAfter(io.github.term4.polyp.presets.vanilla.Projectiles.config(), true, "RodWear26"));
    }

    @Test
    void switchAwayKeepsRod() {
        assertEquals(0, wearAfter(Vanilla18.projectiles(), false, "RodSwap18"));
        assertEquals(0, wearAfter(io.github.term4.polyp.presets.vanilla.Projectiles.config(), false, "RodSwap26"));
    }
}
