package io.github.term4.polyp.world;

import io.github.term4.polyp.api.event.damage.DamageEvent;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.generic.GenericDamage;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.tag.TagHandler;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.trait.EntityEvent;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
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
    void treeNodesHearDescendants() {
        MechanicsWorld root = world("root", null);
        MechanicsWorld child = world("child", root);
        MechanicsWorld leaf = world("leaf", child);
        MechanicsWorld other = world("other", null);
        List<String> heard = new CopyOnWriteArrayList<>();
        root.treeEventNode().addListener(Probe.class, e -> heard.add("root-tree"));
        child.treeEventNode().addListener(Probe.class, e -> heard.add("child-tree"));
        child.eventNode().addListener(Probe.class, e -> heard.add("child"));
        leaf.eventNode().addListener(Probe.class, e -> heard.add("leaf"));

        EventDispatcher.call(new Probe(leaf));
        assertEquals(List.of("leaf", "child-tree", "root-tree"), heard, "nearest first");
        heard.clear();
        EventDispatcher.call(new Probe(child));
        assertEquals(List.of("child", "child-tree", "root-tree"), heard);
        heard.clear();
        EventDispatcher.call(new Probe(root));
        EventDispatcher.call(new Probe(other));
        assertEquals(List.of("root-tree"), heard, "never a descendant's or a stranger's");
    }

    @Test
    void polypEventsReachTheirEntity() {
        LivingEntity zombie = zombie(new Pos(40.5, 64, 40.5));
        List<String> heard = new CopyOnWriteArrayList<>();
        zombie.eventNode().addListener(DamageEvent.class, e -> heard.add("entity"));
        MechanicsWorld.of(instance).eventNode().addListener(DamageEvent.class, e -> heard.add("world"));
        try {
            services.damage().apply(DamageSnapshot.of(zombie, GenericDamage.INSTANCE).withAmount(1f));
            assertEquals(List.of("entity", "world"), heard);
        } finally {
            zombie.remove();
        }
    }

    // only what the event nodes touch: the parent chain and tags
    private static MechanicsWorld world(String name, MechanicsWorld parent) {
        TagHandler tags = TagHandler.newHandler();
        return (MechanicsWorld) Proxy.newProxyInstance(MechanicsWorld.class.getClassLoader(),
                new Class<?>[]{MechanicsWorld.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "parent" -> parent;
                    case "tagHandler" -> tags;
                    case "toString" -> name;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> {
                        if (method.isDefault()) yield InvocationHandler.invokeDefault(proxy, method, args);
                        throw new UnsupportedOperationException(method.getName());
                    }
                });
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
