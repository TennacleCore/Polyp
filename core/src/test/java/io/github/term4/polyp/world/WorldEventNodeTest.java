package io.github.term4.polyp.world;

import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.trait.EntityEvent;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class WorldEventNodeTest extends HeadlessServerTest {

    record Probe(MechanicsWorld world) implements WorldEvent {}

    record Touch(Entity entity) implements EntityEvent {
        @Override public @NotNull Entity getEntity() { return entity; }
    }

    @Test
    void eventsReachTheirWorld() {
        MechanicsWorld a = MechanicsWorld.of(flatInstance(null));
        MechanicsWorld b = MechanicsWorld.of(flatInstance(null));
        List<String> heard = new CopyOnWriteArrayList<>();
        a.eventNode().addListener(Probe.class, e -> heard.add("a"));
        b.eventNode().addListener(Probe.class, e -> heard.add("b"));

        EventDispatcher.call(new Probe(a));
        EventDispatcher.call(new Probe(b));
        EventDispatcher.call(new Probe(null));
        assertEquals(List.of("a", "b"), heard);
    }

    @Test
    void entityEventsReachTheirWorld() {
        var inst = flatInstance(null);
        MechanicsWorld a = MechanicsWorld.of(inst);
        MechanicsWorld b = MechanicsWorld.of(flatInstance(null));
        LivingEntity zombie = new LivingEntity(EntityType.ZOMBIE);
        zombie.setInstance(inst, new Pos(0.5, 64, 0.5)).join();
        List<String> heard = new CopyOnWriteArrayList<>();
        a.eventNode().addListener(Touch.class, e -> heard.add("a"));
        b.eventNode().addListener(Touch.class, e -> heard.add("b"));

        EventDispatcher.call(new Touch(zombie));
        EventDispatcher.call(new Touch(new LivingEntity(EntityType.ZOMBIE))); // in no world
        assertEquals(List.of("a"), heard);
        zombie.remove();
    }

    @Test
    void nodeOutlivesCollection() throws InterruptedException {
        MechanicsWorld a = MechanicsWorld.of(flatInstance(null));
        List<String> heard = new CopyOnWriteArrayList<>();
        a.eventNode().addListener(Probe.class, e -> heard.add("a"));
        for (int i = 0; i < 3; i++) {
            System.gc();
            Thread.sleep(20);
        }
        assertSame(a.eventNode(), a.eventNode());
        EventDispatcher.call(new Probe(a));
        assertEquals(List.of("a"), heard);
    }
}
