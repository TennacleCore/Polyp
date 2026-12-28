package io.github.term4.polyp.mechanics.attribute;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.SweepingEdge;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.SwiftSneak;
import io.github.term4.polyp.presets.vanilla.Attributes;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.entity.EntityTickEvent;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ModernEnchantAttributeTest extends HeadlessServerTest {

    @Test
    void swiftSneakAndSweepingEdge() {
        Player p = FakePlayer.connect(instance, new Pos(70.5, 65, 70.5), "ModernEnch").player;
        try {
            polyp.profiles().setPlayer(p, MechanicsKeys.ATTRIBUTES, Attributes.config());
            double sneak = p.getAttributeValue(Attribute.SNEAKING_SPEED);
            double sweep = p.getAttributeValue(Attribute.SWEEPING_DAMAGE_RATIO);
            p.setEquipment(EquipmentSlot.LEGGINGS, enchanted(Material.DIAMOND_LEGGINGS, SwiftSneak.KEY, 3));
            p.setItemInMainHand(enchanted(Material.DIAMOND_SWORD, SweepingEdge.KEY, 3));
            EventDispatcher.call(new EntityTickEvent(p));
            assertEquals(sneak + 0.45, p.getAttributeValue(Attribute.SNEAKING_SPEED), 1e-9);
            assertEquals(sweep + 0.75, p.getAttributeValue(Attribute.SWEEPING_DAMAGE_RATIO), 1e-9);
        } finally {
            p.remove();
        }
    }
}
