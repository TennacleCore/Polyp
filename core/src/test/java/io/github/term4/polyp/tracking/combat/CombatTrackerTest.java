package io.github.term4.polyp.tracking.combat;

import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.api.event.combat.CombatEnterEvent;
import io.github.term4.polyp.api.event.combat.CombatLeaveEvent;
import io.github.term4.polyp.api.event.damage.FatalDamageEvent;
import io.github.term4.polyp.config.PathEdits;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.types.DamageType;
import io.github.term4.polyp.mechanics.damage.types.burning.LavaDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDamage;
import io.github.term4.polyp.mechanics.damage.types.fall.FallDetail;
import io.github.term4.polyp.mechanics.damage.types.melee.MeleeDamage;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.event.player.PlayerDeathEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.instance.InstanceContainer;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatTrackerTest extends HeadlessServerTest {

    private static int names;

    private final EventNode<Event> node = EventNode.all("combat-test");
    private InstanceContainer inst;
    private Player victim, first, second;

    @BeforeEach
    void listen() { MinecraftServer.getGlobalEventHandler().addChild(node); }

    @AfterEach
    void stop() { MinecraftServer.getGlobalEventHandler().removeChild(node); }

    private void scene(MechanicsProfile profile) {
        inst = flatInstance(profile);
        victim = player(8.5);
        first = player(4.5);
        second = player(12.5);
    }

    private Player player(double x) { return FakePlayer.connect(inst, new Pos(x, 64, 8.5), "Fight" + names++).player; }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            EventDispatcher.call(new InstanceTickEvent(inst, 0, 0));
            EventDispatcher.call(new PlayerTickEvent(victim));
        }
    }

    /** One hit past the last one's window. */
    private void hit(DamageType type, Entity by, float amount) { hit(DamageSnapshot.of(victim, type).withSource(by).withAmount(amount)); }

    private void hit(DamageSnapshot snap) {
        services.damage().apply(snap);
        tick(12);
    }

    private void fall(float distance, float amount) {
        hit(DamageSnapshot.of(victim, FallDamage.INSTANCE).withDetail(FallDetail.of(distance)).withAmount(amount));
    }

    private <E extends Event> List<E> heard(Class<E> type) {
        List<E> out = new ArrayList<>();
        node.addListener(type, out::add);
        return out;
    }

    private CombatLog log() { return polyp.combat().of(victim); }

    private static void assertReads(Component message, String key, Object... args) {
        TranslatableComponent line = (TranslatableComponent) message;
        assertEquals(key, line.key());
        assertEquals(args.length, line.arguments().size(), key);
        for (int i = 0; i < args.length; i++) {
            Component expected = args[i] instanceof Player p ? p.getName() : (Component) args[i];
            assertEquals(expected, line.arguments().get(i).asComponent(), key + " " + i);
        }
    }

    @Test
    void killerAndAssists() {
        scene(Vanilla.profile());
        hit(MeleeDamage.INSTANCE, first, 5);
        hit(MeleeDamage.INSTANCE, second, 2);
        assertEquals(second, log().killer(), "the last to hit");
        assertEquals(List.of(first), log().assists());
        assertEquals(List.of(first, second), List.copyOf(log().damageBy().keySet()));
        assertEquals(2, log().hits().size());
        scene(Vanilla18.profile());
        hit(MeleeDamage.INSTANCE, first, 5);
        hit(MeleeDamage.INSTANCE, second, 2);
        assertEquals(first, log().killer(), "the hardest hit");
        assertEquals(List.of(second), log().assists());
    }

    @Test
    void creditRunsOut() {
        scene(Vanilla.profile());
        hit(MeleeDamage.INSTANCE, first, 1);
        tick(80);
        assertEquals(first, log().killer());
        tick(20);
        assertNull(log().killer());
        assertTrue(log().inCombat());
    }

    @Test
    void playersOutrankMobs() {
        scene(Vanilla.profile());
        LivingEntity zombie = new LivingEntity(EntityType.ZOMBIE);
        zombie.setInstance(inst, new Pos(8.5, 64, 4.5)).join();
        hit(MeleeDamage.INSTANCE, first, 1);
        hit(MeleeDamage.INSTANCE, zombie, 2);
        assertEquals(first, log().killer());
        scene(Vanilla18.profile());
        hit(MeleeDamage.INSTANCE, first, 1);
        hit(MeleeDamage.INSTANCE, zombie, 4);
        assertEquals(zombie, log().killer(), "under a third of the mob's");
    }

    @Test
    void entersAndLeaves() {
        scene(Vanilla.profile());
        var entered = heard(CombatEnterEvent.class);
        var left = heard(CombatLeaveEvent.class);
        hit(LavaDamage.INSTANCE, null, 1);
        assertFalse(log().inCombat(), "the world is no attacker");
        hit(MeleeDamage.INSTANCE, first, 1);
        hit(MeleeDamage.INSTANCE, first, 1);
        assertEquals(1, entered.size());
        assertEquals(first, entered.getFirst().attacker());
        assertFalse(log().inCombat() && polyp.combat().inCombat(first), "only the victim");
        tick(288);
        assertTrue(left.isEmpty());
        tick(1);
        assertEquals(1, left.size());
        assertFalse(left.getFirst().died());
        assertEquals(313, left.getFirst().ticks());
        assertTrue(log().hits().isEmpty());
    }

    @Test
    void forgetsOutsideCombat() {
        scene(Vanilla.profile());
        hit(LavaDamage.INSTANCE, null, 1);
        tick(88);
        assertEquals(1, log().hits().size());
        tick(1);
        assertTrue(log().hits().isEmpty());
    }

    @Test
    void deathNamesTheKiller() {
        for (MechanicsProfile preset : new MechanicsProfile[]{Vanilla.profile(), Vanilla18.profile()}) {
            scene(preset);
            var deaths = heard(PlayerDeathEvent.class);
            var left = heard(CombatLeaveEvent.class);
            hit(MeleeDamage.INSTANCE, first, 1);
            services.damage().apply(DamageSnapshot.of(victim, MeleeDamage.INSTANCE).withSource(first).withAmount(100f));
            assertTrue(victim.isDead());
            assertReads(deaths.getLast().getChatMessage(), "death.attack.player", victim, first);
            assertReads(deaths.getLast().getDeathText(), "death.attack.player", victim, first);
            assertTrue(left.getLast().died());
            assertEquals(first, log().killer(), "readable after the death");
            victim.respawn();
            assertNull(log().lastHit());
        }
    }

    @Test
    void rawDeathsKeepMinestoms() {
        scene(Vanilla.profile());
        var deaths = heard(PlayerDeathEvent.class);
        hit(MeleeDamage.INSTANCE, first, 1);
        victim.damage(new Damage(net.minestom.server.entity.damage.DamageType.GENERIC, null, null, null, 100));
        assertReads(deaths.getLast().getChatMessage(), "death.attack.generic", Component.text(victim.getUsername()));
    }

    @Test
    void cancelledKillIsReadable() {
        scene(Vanilla.profile());
        List<Component> lines = new ArrayList<>();
        node.addListener(FatalDamageEvent.class, e -> {
            e.setCancelled(true);
            lines.add(log().deathMessage());
        });
        hit(MeleeDamage.INSTANCE, first, 1);
        hit(MeleeDamage.INSTANCE, second, 100);
        assertReads(lines.getFirst(), "death.attack.player", victim, second);
        assertFalse(log().inCombat());
        assertEquals(second, log().killer());
        hit(LavaDamage.INSTANCE, null, 1);
        assertEquals(1, log().hits().size(), "the next life starts clean");
    }

    @Test
    void worldDeathsNameTheEscape() {
        for (MechanicsProfile preset : new MechanicsProfile[]{Vanilla.profile(), Vanilla18.profile()}) {
            scene(preset);
            hit(LavaDamage.INSTANCE, null, 1);
            assertReads(log().deathMessage(), "death.attack.lava", victim);
            hit(MeleeDamage.INSTANCE, first, 1);
            hit(LavaDamage.INSTANCE, null, 1);
            assertReads(log().deathMessage(), "death.attack.lava.player", victim, first);
        }
    }

    @Test
    void knockedOffEdge() {
        scene(Vanilla.profile());
        hit(MeleeDamage.INSTANCE, first, 1);
        fall(5, 2);
        assertReads(log().deathMessage(), "death.attack.fall.player", victim, first);
        polyp.combat().clear(victim);
        hit(MeleeDamage.INSTANCE, first, 1);
        fall(6, 3);
        assertReads(log().deathMessage(), "death.fell.assist", victim, first);

        scene(Vanilla18.profile());
        hit(MeleeDamage.INSTANCE, first, 1);
        fall(8, 5);
        assertReads(log().deathMessage(), "death.attack.fall", victim);
        polyp.combat().clear(victim);
        hit(MeleeDamage.INSTANCE, first, 1);
        fall(9, 6);
        assertReads(log().deathMessage(), "death.fell.assist", victim, first);
    }

    @Test
    void highFallAlone() {
        for (MechanicsProfile preset : new MechanicsProfile[]{Vanilla.profile(), Vanilla18.profile()}) {
            scene(preset);
            fall(12, 9);
            assertReads(log().deathMessage(), "death.fell.accident.generic", victim);
        }
    }

    @Test
    void hitOnLadder() {
        scene(Vanilla.profile());
        inst.setBlock(8, 64, 8, Block.LADDER);
        fall(12, 9);
        assertReads(log().deathMessage(), "death.fell.accident.ladder", victim);
    }

    @Test
    void namedWeapon() {
        scene(Vanilla.profile());
        first.setItemInMainHand(ItemStack.of(Material.DIAMOND_SWORD).with(DataComponents.CUSTOM_NAME, Component.text("Edge")));
        hit(MeleeDamage.INSTANCE, first, 1);
        TranslatableComponent line = (TranslatableComponent) log().deathMessage();
        assertEquals("death.attack.player.item", line.key());
        assertEquals(3, line.arguments().size());
        assertNotNull(line.arguments().get(2).asComponent().hoverEvent());
    }

    @Test
    void editedByPath() {
        MechanicsProfile.Builder edited = Vanilla.profile().toBuilder();
        PathEdits.apply(edited, null, "combat/killCredit", "hardestHit");
        scene(edited.build());
        hit(MeleeDamage.INSTANCE, first, 5);
        hit(MeleeDamage.INSTANCE, second, 2);
        assertEquals(first, log().killer());
    }
}
