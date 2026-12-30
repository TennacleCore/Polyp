package io.github.term4.polyp.mechanics.consumable;

import net.minestom.server.event.EventListener;
import net.minestom.server.MinecraftServer;
import io.github.term4.polyp.api.event.consume.RandomTeleportEvent;
import io.github.term4.polyp.mechanics.cooldown.CooldownSystem;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.item.PlayerFinishItemUseEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsumeEffectsTest extends HeadlessServerTest {

    private static CooldownSystem cooldowns;

    @BeforeAll
    static void install() {
        ConsumableSystem.install(polyp, io.github.term4.polyp.presets.vanilla.Consumables.config());
        cooldowns = CooldownSystem.install(polyp);
    }

    private static InstanceContainer world() {
        InstanceContainer inst = flatInstance(Vanilla.profile());
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) inst.loadChunk(x, z).join();
        return inst;
    }

    private static void eat(FakePlayer fp, Material material) {
        ItemStack item = ItemStack.of(material);
        fp.player.setItemInMainHand(item);
        EventDispatcher.call(new PlayerUseItemEvent(fp.player, PlayerHand.MAIN, item, 32));
        EventDispatcher.call(new PlayerFinishItemUseEvent(fp.player, PlayerHand.MAIN, item, 32L));
    }

    @Test
    void chorusTeleportsThenCools() {
        FakePlayer fp = FakePlayer.connect(world(), new Pos(8.5, 64, 8.5), "Chorus");
        fp.player.setFood(10);
        eat(fp, Material.CHORUS_FRUIT);
        Pos landed = fp.player.getPosition();
        assertNotEquals(new Pos(8.5, 64, 8.5), landed);
        assertTrue(landed.y() >= 64 && landed.y() < 65, "dropped to the floor, fraction kept: " + landed.y());
        assertTrue(cooldowns.isOnCooldown(fp.player, Material.CHORUS_FRUIT));
        var again = new PlayerUseItemEvent(fp.player, PlayerHand.MAIN, ItemStack.of(Material.CHORUS_FRUIT), 32);
        EventDispatcher.call(again);
        assertEquals(0, again.getItemUseTime(), "refused while cooling");
    }

    @Test
    void chorusRefusedOrMoved() {
        Pos start = new Pos(8.5, 64, 8.5), spot = new Pos(3.5, 64, 3.5);
        FakePlayer held = FakePlayer.connect(world(), start, "ChorusHeld");
        FakePlayer moved = FakePlayer.connect(world(), start, "ChorusMoved");
        var listener = EventListener.of(RandomTeleportEvent.class, e -> {
            if (e.getEntity() == held.player) e.setCancelled(true);
            if (e.getEntity() == moved.player) e.target(spot);
        });
        MinecraftServer.getGlobalEventHandler().addListener(listener);
        try {
            eat(held, Material.CHORUS_FRUIT);
            eat(moved, Material.CHORUS_FRUIT);
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(listener);
        }
        assertTrue(held.player.getPosition().samePoint(start));
        assertTrue(moved.player.getPosition().samePoint(spot));
    }

    @Test
    void honeyClearsPoison() {
        FakePlayer fp = FakePlayer.connect(world(), new Pos(8.5, 64, 8.5), "Honey");
        fp.player.setFood(10);
        fp.player.addEffect(new Potion(PotionEffect.POISON, 0, 200));
        fp.player.addEffect(new Potion(PotionEffect.SPEED, 0, 200));
        eat(fp, Material.HONEY_BOTTLE);
        assertTrue(fp.player.getEffect(PotionEffect.POISON) == null);
        assertTrue(fp.player.getEffect(PotionEffect.SPEED) != null, "only what the data names");
    }

    @Test
    void pearlCooldownFromItem() {
        var config = io.github.term4.polyp.presets.vanilla.Cooldowns.config();
        assertEquals(20, config.ticks(Material.ENDER_PEARL));
        assertEquals(10, config.ticks(Material.WIND_CHARGE));
        assertEquals(20, config.ticks(Material.CHORUS_FRUIT));
    }
}
