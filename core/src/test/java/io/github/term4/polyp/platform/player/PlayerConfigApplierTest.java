package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.platform.compatibility.Compat18;
import io.github.term4.polyp.platform.compatibility.CompatConfig;
import io.github.term4.polyp.platform.compatibility.PlayerBox;
import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EntityPose;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.entity.attribute.AttributeInstance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** What a profile's compat config does to the player itself. */
class PlayerConfigApplierTest extends HeadlessServerTest {

    private static void scope(FakePlayer p, MechanicsProfile profile) {
        Polyp.getInstance().profiles().setPlayer(p.player, profile);
        PlayerConfigApplier.apply(Polyp.getInstance(), p.player);
    }

    @Test
    void a18ProfileRemovesTheAttackCooldown() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(500.5, 65, 500.5), "CooldownGone");
        try {
            AttributeInstance speed = p.player.getAttribute(Attribute.ATTACK_SPEED);
            assertNotNull(speed);
            speed.setBaseValue(4.0); // the vanilla base an app would leave alone
            scope(p, MechanicsProfile.builder().set(MechanicsKeys.COMPAT, Compat18.config()).build());
            assertEquals(1024.0, speed.getBaseValue(), 1.0e-6,
                    "the cooldown is always full: no sweep, no crosshair indicator");

            scope(p, MechanicsProfile.builder().set(MechanicsKeys.COMPAT, Compat18.off()).build());
            assertEquals(4.0, speed.getBaseValue(), 1.0e-6, "and switching back restores the base the app had set");
        } finally {
            Polyp.getInstance().profiles().setPlayer(p.player, null);
            p.player.remove();
        }
    }

    @Test
    void playerBoxSetsBoxAndEye() {
        FakePlayer p = FakePlayer.connect(instance, new Pos(510.5, 65, 500.5), "BoxSet");
        try {
            scope(p, MechanicsProfile.builder().set(MechanicsKeys.COMPAT,
                    CompatConfig.builder().playerBox(new PlayerBox(0.5, 2.0, 1.75)).build()).build());
            assertEquals(0.5, p.player.getBoundingBox().width(), 1.0e-9);
            assertEquals(2.0, p.player.getBoundingBox().height(), 1.0e-9);
            assertEquals(1.75, p.player.getEyeHeight(), 1.0e-9);
            assertEquals(1.75, ((PolypPlayer) p.player).compat().modValues().get(Capability.PLAYER_BOX).get("eye"), 1.0e-9);
            p.player.setPose(EntityPose.SNEAKING);
            assertEquals(1.27, p.player.getEyeHeight(), 1.0e-9, "only the standing eye");
            p.player.setPose(EntityPose.STANDING);

            scope(p, MechanicsProfile.builder().set(MechanicsKeys.COMPAT, Compat18.off()).build());
            assertEquals(0.6, p.player.getBoundingBox().width(), 1.0e-9);
            assertEquals(1.8, p.player.getBoundingBox().height(), 1.0e-9);
            assertEquals(1.62, p.player.getEyeHeight(), 1.0e-9);
            assertNull(((PolypPlayer) p.player).compat().modValues().get(Capability.PLAYER_BOX));
        } finally {
            Polyp.getInstance().profiles().setPlayer(p.player, null);
            p.player.remove();
        }
    }
}
