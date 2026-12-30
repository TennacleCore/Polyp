package io.github.term4.polyp.mechanics.hunger;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.hunger.ExhaustionEvent;
import io.github.term4.polyp.api.event.hunger.NaturalRegenEvent;
import io.github.term4.polyp.presets.vanilla18.Hunger;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.instance.Instance;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HungerEventsTest extends HeadlessServerTest {

    @BeforeAll
    static void installHunger() {
        HungerSystem.install(polyp);
    }

    /** A hurt player through one 80-tick heal. */
    private static <E extends Event> Player healed(String name, Class<E> type, Consumer<E> edit) {
        Instance inst = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.HUNGER, Hunger.config()).build());
        Player p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), name).player;
        p.setHealth(10f);
        EventListener<E> listener = EventListener.of(type, edit);
        MinecraftServer.getGlobalEventHandler().addListener(listener);
        try {
            for (int i = 0; i < 80; i++) EventDispatcher.call(new InstanceTickEvent(inst, 0, 0));
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(listener);
        }
        return p;
    }

    @Test
    void regenCancelled() {
        Player p = healed("RegenOff", NaturalRegenEvent.class, e -> e.setCancelled(true));
        assertEquals(10f, p.getHealth(), 1e-6);
        assertEquals(0f, HungerSystem.exhaustion(p), 1e-6);
    }

    @Test
    void regenAmount() {
        Player p = healed("RegenMore", NaturalRegenEvent.class, e -> {
            assertEquals(HungerSystem.REGEN_COST, e.source());
            e.amount(e.amount() * 3);
        });
        assertEquals(13f, p.getHealth(), 1e-6);
        assertEquals(3f, HungerSystem.exhaustion(p), 1e-6);
    }

    @Test
    void exhaustionEdited() {
        assertEquals(1.5f, HungerSystem.exhaustion(healed("TireLess", ExhaustionEvent.class, e -> e.amount(e.amount() / 2))), 1e-6);
        Player free = healed("TireNever", ExhaustionEvent.class, e -> e.setCancelled(true));
        assertEquals(0f, HungerSystem.exhaustion(free), 1e-6);
        assertEquals(11f, free.getHealth(), 1e-6);
    }
}
