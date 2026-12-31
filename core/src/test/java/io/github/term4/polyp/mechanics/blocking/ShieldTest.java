package io.github.term4.polyp.mechanics.blocking;

import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.event.EventDispatcher;
import io.github.term4.polyp.mechanics.attack.AttackSnapshot;
import io.github.term4.polyp.mechanics.attack.AttackSystem;
import io.github.term4.polyp.mechanics.cooldown.CooldownSystem;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.item.component.BlocksAttacks;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.listener.UseItemListener;
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 26.4 shields under the vanilla preset: the item's own {@code blocks_attacks}, axes, and a whole block ending the hit. */
class ShieldTest extends HeadlessServerTest {

    private static final AtomicInteger IDS = new AtomicInteger();

    @BeforeAll
    static void install() {
        AttackSystem.install(polyp);
        if (services.blocking() == null) BlockingSystem.install(polyp);
        if (services.cooldowns() == null) CooldownSystem.install(polyp);
    }

    /** The attacker at z 8.5 swings at a shield raised for {@code raisedTicks}, its holder facing {@code yaw}. */
    private static void swing(float yaw, int raisedTicks, Material weapon, BiConsumer<FakePlayer, FakePlayer> check) {
        swing(yaw, raisedTicks, weapon, ItemStack.of(Material.SHIELD), check);
    }

    private static void swing(float yaw, int raisedTicks, Material weapon, ItemStack shield, BiConsumer<FakePlayer, FakePlayer> check) {
        Instance inst = flatInstance(Vanilla.profile());
        int id = IDS.incrementAndGet();
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "Sa" + id);
        FakePlayer defender = FakePlayer.connect(inst, new Pos(8.5, 64, 10.5, yaw, 0f), "Sd" + id);
        try {
            attacker.player.setItemInMainHand(ItemStack.of(weapon));
            defender.player.setItemInHand(PlayerHand.OFF, shield);
            defender.player.refreshItemUse(PlayerHand.OFF, 72000);
            defender.player.refreshActiveHand(true, true, false);
            for (int i = 0; i < raisedTicks; i++) defender.player.tick(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
            defender.sent.clear();
            attacker.sent.clear();
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, defender.player, null));
            check.accept(attacker, defender);
        } finally {
            attacker.player.remove();
            defender.player.remove();
        }
    }

    private static boolean pushed(FakePlayer p) {
        return p.sent(EntityVelocityPacket.class).stream().anyMatch(v -> v.entityId() == p.player.getEntityId());
    }

    @Test
    void wholeBlockEndsTheHit() {
        swing(180f, 6, Material.IRON_SWORD, (a, d) -> {
            assertEquals(20f, d.player.getHealth());
            assertFalse(pushed(d));
            assertTrue(d.player.isUsingItem());
        });
    }

    @Test
    void repeatedUseKeepsTheRaise() {
        swing(180f, 6, Material.IRON_SWORD, (a, d) -> {
            var use = new PlayerUseItemEvent(d.player, PlayerHand.OFF, d.player.getItemInOffHand(), 72000);
            EventDispatcher.call(use);
            assertEquals(0, use.getItemUseTime(), "Minestom restarts a use only when given a time");
            assertTrue(d.player.isUsingItem());
        });
    }

    @Test
    void notYetRaised() {
        // block_delay_seconds 0.25
        swing(180f, 3, Material.IRON_SWORD, (a, d) -> assertTrue(d.player.getHealth() < 20f));
    }

    @Test
    void fromBehindLands() {
        swing(0f, 6, Material.IRON_SWORD, (a, d) -> {
            assertTrue(d.player.getHealth() < 20f);
            assertTrue(pushed(d));
        });
    }

    // attacker at z 8.5, defender at 10.5: the pull is -z, the hit's own push +z after it
    @Test
    void partialBlockSoftensThePush() {
        BlocksAttacks whole = ItemStack.of(Material.SHIELD).get(DataComponents.BLOCKS_ATTACKS);
        ItemStack half = ItemStack.of(Material.SHIELD).with(DataComponents.BLOCKS_ATTACKS, new BlocksAttacks(
                whole.blockDelaySeconds(), whole.disableCooldownScale(),
                List.of(new BlocksAttacks.DamageReduction(90f, null, 0f, 0.5f)),
                whole.itemDamage(), whole.bypassedBy(), whole.blockSound(), whole.disableSound()));
        swing(180f, 6, Material.IRON_SWORD, half, (a, d) -> {
            assertTrue(d.player.getHealth() < 20f);
            List<EntityVelocityPacket> sent = d.sent(EntityVelocityPacket.class).stream()
                    .filter(v -> v.entityId() == d.player.getEntityId()).toList();
            assertEquals(1, sent.size());
            assertEquals(0.15, sent.getFirst().velocity().z(), 1e-6);
        });
    }

    @Test
    void axeDisables() {
        swing(180f, 6, Material.IRON_AXE, (a, d) -> {
            assertEquals(20f, d.player.getHealth());
            assertFalse(d.player.isUsingItem());
            assertTrue(services.cooldowns().isOnCooldown(d.player, Material.SHIELD));
        });
    }

    @Test
    void stunLowersTheShield() {
        swing(180f, 6, Material.IRON_AXE, (a, d) -> {
            assertFalse(d.player.getPlayerMeta().isHandActive());
            assertTrue(handLowered(d, d), "the holder's client keeps blocking until told");
            assertTrue(handLowered(a, d));
        });
    }

    @Test
    void heldKeyWaitsOutTheStun() {
        swing(180f, 6, Material.IRON_AXE, (a, d) -> {
            var use = new ClientUseItemPacket(PlayerHand.OFF, 0, 180f, 0f);
            UseItemListener.useItemListener(use, d.player);
            assertFalse(d.player.isUsingItem());
            assertFalse(d.player.getPlayerMeta().isHandActive());
        });
    }

    private static boolean handLowered(FakePlayer screen, FakePlayer holder) {
        return screen.sent(EntityMetaDataPacket.class).stream().filter(m -> m.entityId() == holder.player.getEntityId())
                .map(m -> m.entries().get(8))
                .anyMatch(e -> e != null && ((Byte) e.value() & 1) == 0);
    }
}
