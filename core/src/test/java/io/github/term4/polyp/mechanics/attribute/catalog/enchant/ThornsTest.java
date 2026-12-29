package io.github.term4.polyp.mechanics.attribute.catalog.enchant;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.attack.AttackSnapshot;
import io.github.term4.polyp.mechanics.attack.AttackSystem;
import io.github.term4.polyp.mechanics.attribute.AttributeConfig;
import io.github.term4.polyp.mechanics.attribute.AttributeSystem;
import io.github.term4.polyp.mechanics.attribute.source.Source;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.presets.vanilla18.Durability;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThornsTest extends HeadlessServerTest {

    private static final Thorns.Roll THREE = (level, random) -> 3f;

    @BeforeAll
    static void install() {
        DurabilitySystem.install(polyp, Durability.config());
        AttackSystem.install(polyp);
    }

    private static Player wearer(Instance inst, Pos pos, String name, Source thorns) {
        Player p = FakePlayer.connect(inst, pos, name).player;
        polyp.profiles().setPlayer(p, MechanicsKeys.ATTRIBUTES, AttributeConfig.builder().sources(thorns).build());
        return p;
    }

    private static int wear(Player p, EquipmentSlot slot) {
        Integer d = p.getEquipment(slot).get(DataComponents.DAMAGE);
        return d != null ? d : 0;
    }

    @Test
    void procHurtsAttacker() {
        Player victim = wearer(instance, new Pos(60.5, 64, 60.5), "ThornsProc",
                Thorns.of(level -> 1.0, THREE, new Thorns.Wear(2, 0, false)));
        try {
            victim.setEquipment(EquipmentSlot.CHESTPLATE, enchanted(Material.IRON_CHESTPLATE, Thorns.KEY, 3));
            LivingEntity attacker = zombie(new Pos(60.5, 64, 62.5));
            attacker.setHealth(20f);
            AttributeSystem.postAttack(services, victim, attacker);
            assertEquals(20f - 3f * (1 - 2 * 0.04f), attacker.getHealth(), 1e-4, "the zombie's 2 armor applies");
            assertEquals(2, wear(victim, EquipmentSlot.CHESTPLATE));
        } finally {
            victim.remove();
        }
    }

    @Test
    void legacyWearsFirstPiece() {
        Player victim = wearer(instance, new Pos(64.5, 64, 60.5), "ThornsMiss",
                Thorns.of(level -> 0.0, THREE, new Thorns.Wear(3, 1, true)));
        try {
            victim.setEquipment(EquipmentSlot.HELMET, enchanted(Material.IRON_HELMET, Thorns.KEY, 1));
            victim.setEquipment(EquipmentSlot.BOOTS, enchanted(Material.IRON_BOOTS, Thorns.KEY, 1));
            LivingEntity attacker = zombie(new Pos(64.5, 64, 62.5));
            attacker.setHealth(20f);
            AttributeSystem.postAttack(services, victim, attacker);
            assertEquals(20f, attacker.getHealth(), 1e-4);
            assertEquals(2, wear(victim, EquipmentSlot.BOOTS), "each piece's miss wears the boots");
            assertEquals(0, wear(victim, EquipmentSlot.HELMET));
        } finally {
            victim.remove();
        }
    }

    @Test
    void meleeTriggers() {
        Instance inst = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.ATTACK, Vanilla18.attack()).build());
        FakePlayer attacker = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5, 0f, 0f), "ThornsHitter");
        Player victim = wearer(inst, new Pos(8.5, 64, 10.5), "ThornsWearer",
                Thorns.of(level -> 1.0, THREE, new Thorns.Wear(0, 0, false)));
        try {
            victim.setEquipment(EquipmentSlot.CHESTPLATE, enchanted(Material.IRON_CHESTPLATE, Thorns.KEY, 1));
            polyp.module(AttackSystem.class).apply(new AttackSnapshot(attacker.player, victim, null));
            assertEquals(17f, attacker.player.getHealth(), 1e-4);
        } finally {
            attacker.player.remove();
            victim.remove();
        }
    }
}
