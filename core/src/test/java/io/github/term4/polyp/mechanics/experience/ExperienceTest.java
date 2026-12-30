package io.github.term4.polyp.mechanics.experience;

import io.github.term4.polyp.MechanicsKeys;
import org.junit.jupiter.api.BeforeAll;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import org.jetbrains.annotations.NotNull;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.Event;
import net.minestom.server.MinecraftServer;
import io.github.term4.polyp.api.event.item.ItemWearEvent;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Mending;
import io.github.term4.polyp.presets.vanilla.Attributes;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.ExperienceOrb;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.item.PickupExperienceEvent;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExperienceTest extends HeadlessServerTest {

    @BeforeAll
    static void installDurability() {
        DurabilitySystem.install(polyp);
    }

    private static Player player(String name, int interval) {
        Player p = FakePlayer.connect(instance, new Pos(90.5, 64, 90.5), name).player;
        polyp.profiles().setPlayer(p, MechanicsProfile.builder()
                .set(MechanicsKeys.ATTRIBUTES, Attributes.config())
                .set(MechanicsKeys.EXPERIENCE, ExperienceConfig.builder().pickupInterval(interval).build())
                .build());
        return p;
    }

    private static boolean pickup(Player p, int xp) {
        PickupExperienceEvent event = new PickupExperienceEvent(p, new ExperienceOrb((short) xp));
        EventDispatcher.call(event);
        return !event.isCancelled();
    }

    @Test
    void levelCurve() {
        Player p = player("XpCurve", 0);
        try {
            Experience.give(p, 7);
            assertEquals(1, p.getLevel());
            assertEquals(0f, p.getExp(), 1e-6);
            Experience.give(p, 10);
            assertEquals(2, p.getLevel());
            assertEquals(1f / 11, p.getExp(), 1e-6);
        } finally {
            p.remove();
        }
    }

    @Test
    void mendingFirst() {
        Player p = player("XpMend", 0);
        try {
            p.setItemInMainHand(enchanted(Material.DIAMOND_SWORD, Mending.KEY, 1).with(DataComponents.DAMAGE, 10));
            pickup(p, 3);
            assertEquals(4, p.getItemInMainHand().get(DataComponents.DAMAGE));
            assertEquals(0, p.getLevel());
            assertEquals(0f, p.getExp(), 1e-6);
            pickup(p, 10);
            assertEquals(0, p.getItemInMainHand().get(DataComponents.DAMAGE));
            assertEquals(1, p.getLevel(), "8 left: 7 to level 1");
            assertEquals(1f / 9, p.getExp(), 1e-6);
        } finally {
            p.remove();
        }
    }

    @Test
    void refusedMendLevels() {
        Player p = player("XpRefuse", 0);
        EventNode<@NotNull Event> node = EventNode.all("test:mend-refuse");
        node.addListener(ItemWearEvent.class, e -> {
            if (e.getEntity() == p && e.amount() < 0) e.setCancelled(true);
        });
        MinecraftServer.getGlobalEventHandler().addChild(node);
        try {
            p.setItemInMainHand(enchanted(Material.DIAMOND_SWORD, Mending.KEY, 1).with(DataComponents.DAMAGE, 10));
            pickup(p, 7);
            assertEquals(10, p.getItemInMainHand().get(DataComponents.DAMAGE));
            assertEquals(1, p.getLevel(), "the refused repair's xp goes to the bar");
        } finally {
            MinecraftServer.getGlobalEventHandler().removeChild(node);
            p.remove();
        }
    }

    @Test
    void pickupInterval() {
        Player p = player("XpGate", 2);
        try {
            assertTrue(pickup(p, 1));
            assertTrue(!pickup(p, 1), "the next orb waits 2 ticks");
        } finally {
            p.remove();
        }
    }
}
