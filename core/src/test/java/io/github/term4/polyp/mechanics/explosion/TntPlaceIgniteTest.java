package io.github.term4.polyp.mechanics.explosion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import io.github.term4.polyp.tracking.ClientVersion;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.entity.PrimedTnt;
import io.github.term4.polyp.item.ItemKind;
import io.github.term4.polyp.presets.hypixel.Tnt;
import io.github.term4.polyp.presets.vanilla18.Explosion;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerBlockPlaceEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Place-ignition is the scope's choice: a profile with {@code igniteOnPlace} converts the placement, the default leaves a block. */
class TntPlaceIgniteTest extends HeadlessServerTest {

    @BeforeAll
    static void mechanics() {
        ExplosionSystem.install(polyp, Explosion.config());
    }

    private static PlayerBlockPlaceEvent place(FakePlayer p, BlockVec pos) {
        var event = new PlayerBlockPlaceEvent(p.player, instance, Block.TNT, BlockFace.TOP, pos,
                new Vec(0.5, 1, 0.5), PlayerHand.MAIN);
        EventDispatcher.call(event);
        return event;
    }

    @Test
    void anOptedInScopePrimesInsteadOfPlacing() {
        FakePlayer placer = FakePlayer.connect(instance, new Pos(60.5, 65, 20.5), "TntPlacer");
        polyp.profiles().setPlayer(placer.player, MechanicsProfile.builder()
                .set(MechanicsKeys.TNT, Tnt.config()).build());
        try {
            var event = place(placer, new BlockVec(62, 65, 20));
            assertTrue(event.isCancelled(), "the block never exists");
            assertTrue(instance.getEntities().stream().anyMatch(e -> e instanceof PrimedTnt), "primed instead");
        } finally {
            polyp.profiles().setPlayer(placer.player, null);
        }
    }

    @Test
    void aStampedKindPrimesInAPlainScope() {
        FakePlayer placer = FakePlayer.connect(instance, new Pos(80.5, 65, 20.5), "TntKind");
        polyp.profiles().setPlayer(placer.player, MechanicsProfile.builder()
                .set(MechanicsKeys.TNT, io.github.term4.polyp.presets.vanilla18.Tnt.config().toBuilder()
                        .kind(Tnt.KIND, Tnt.kind())
                        .build())
                .build());
        try {
            placer.player.setItemInMainHand(ItemStack.of(Material.TNT, 2));
            assertFalse(place(placer, new BlockVec(82, 65, 20)).isCancelled(), "a plain TNT is a block in a vanilla scope");
            placer.player.setItemInMainHand(ItemKind.stamp(ItemStack.of(Material.TNT, 2),
                    Tnt.KIND));
            assertTrue(place(placer, new BlockVec(84, 65, 20)).isCancelled(), "the stamped one lights as Hypixel's");
        } finally {
            polyp.profiles().setPlayer(placer.player, null);
        }
    }

    @Test
    void theDefaultScopePlacesABlock() {
        FakePlayer placer = FakePlayer.connect(instance, new Pos(70.5, 65, 20.5), "TntBuilder");
        var event = place(placer, new BlockVec(72, 65, 20));
        assertFalse(event.isCancelled(), "no opt-in: TNT is just a block");
    }

    @Test
    void aPrimeSwings() {
        FakePlayer placer = FakePlayer.connect(instance, new Pos(90.5, 65, 20.5), "TntSwing");
        FakePlayer viewer = FakePlayer.connect(instance, new Pos(88.5, 65, 20.5), "TntSwingV");
        polyp.profiles().setPlayer(placer.player, MechanicsProfile.builder().set(MechanicsKeys.TNT, Tnt.config()).build());
        try {
            long deadline = System.currentTimeMillis() + 2000;
            while (!placer.player.getViewers().contains(viewer.player) && System.currentTimeMillis() < deadline) Thread.onSpinWait();
            polyp.clientInfo().setProtocol(placer.player, ClientVersion.OWN_USE_SWING_PROTOCOL_MAX + 1);
            placer.player.setItemInMainHand(ItemStack.of(Material.TNT, 2));
            viewer.sent.clear();
            assertTrue(place(placer, new BlockVec(92, 65, 20)).isCancelled());
            assertEquals(1, viewer.sent(SwingAnimationPacket.class).size());
        } finally {
            polyp.profiles().setPlayer(placer.player, null);
            placer.player.remove();
            viewer.player.remove();
        }
    }
}
