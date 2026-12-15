package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.instance.InstanceTickEvent;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import net.minestom.server.event.player.PlayerFinishDiggingEvent;
import net.minestom.server.event.player.PlayerPacketEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import net.minestom.server.utils.block.BlockBreakCalculation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PlayerInteractManager: a finished dig breaks only past 70% of the dig; short of it, the server finishes it at 100%. */
class DigFinishTest extends HeadlessServerTest {

    private static final BlockVec AT = new BlockVec(0, 64, 0);

    @BeforeAll
    static void install() {
        BlocksSystem.install(polyp);
    }

    private static Instance world(boolean gated) {
        BlocksConfig.Builder cfg = BlocksConfig.builder();
        if (gated) cfg.digFinishShare(0.7).digFinishLate(true);
        Instance inst = flatInstance(MechanicsProfile.builder().set(MechanicsKeys.BLOCKS, cfg.build()).build());
        inst.setBlock(AT, Block.DIRT);
        return inst;
    }

    private static void ticks(Instance inst, Player p, int n) {
        for (int i = 0; i < n; i++) {
            EventDispatcher.call(new InstanceTickEvent(inst, 0, 0));
            EventDispatcher.call(new PlayerTickEvent(p));
        }
    }

    private static void action(Player p, ClientPlayerActionPacket.Status status) {
        EventDispatcher.call(new PlayerPacketEvent(p, new ClientPlayerActionPacket(status, AT, BlockFace.TOP, 0)));
    }

    private static boolean finish(Instance inst, Player p) {
        EventDispatcher.call(new PlayerFinishDiggingEvent(p, inst, Block.DIRT, AT));
        var event = new PlayerBlockBreakEvent(p, inst, Block.DIRT, Block.AIR, AT, BlockFace.TOP);
        EventDispatcher.call(event);
        if (!event.isCancelled()) inst.setBlock(AT, Block.AIR);
        return !event.isCancelled();
    }

    /** Digs for {@code held} ticks (none: no start at all), finishes, and says whether the break went through. */
    private static boolean dig(Instance inst, Player p, int held) {
        if (held >= 0) action(p, ClientPlayerActionPacket.Status.STARTED_DIGGING);
        ticks(inst, p, Math.max(0, held));
        return finish(inst, p);
    }

    /** Ticks until the block is gone, at most {@code max}; how many it took, or -1. */
    private static int lateBreak(Instance inst, Player p, int max) {
        for (int i = 1; i <= max; i++) {
            ticks(inst, p, 1);
            if (inst.getBlock(AT).air()) return i;
        }
        return -1;
    }

    @Test
    void anEarlyFinishWaitsForTheServer() {
        Instance inst = world(true);
        FakePlayer fp = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "DigEarly");
        try {
            int whole = BlockBreakCalculation.breakTicks(Block.DIRT, fp.player);
            assertFalse(dig(inst, fp.player, 2), "3 ticks of " + whole + ": refused");
            assertTrue(inst.getBlock(AT).compare(Block.DIRT), "still there");
            assertTrue(lateBreak(inst, fp.player, whole) > 0, "the server breaks it at the whole dig");
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void seventyPercentIsEnough() {
        Instance inst = world(true);
        FakePlayer fp = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "DigFull");
        try {
            int whole = BlockBreakCalculation.breakTicks(Block.DIRT, fp.player);
            assertTrue(dig(inst, fp.player, (int) Math.ceil(whole * 0.7)), "past 70%");
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void unsetTakesAnyFinish() {
        Instance inst = world(false);
        FakePlayer fp = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "DigFree");
        try {
            assertTrue(dig(inst, fp.player, 0), "Minestom's own: any finish");
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void aFinishWithNoStartBreaksNothing() {
        Instance inst = world(true);
        FakePlayer fp = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "DigNone");
        try {
            assertFalse(dig(inst, fp.player, -1));
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void aStartOnAirCounts() {
        Instance inst = world(true);
        inst.setBlock(AT, Block.AIR);
        FakePlayer fp = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "DigAir");
        try {
            int whole = BlockBreakCalculation.breakTicks(Block.DIRT, fp.player);
            action(fp.player, ClientPlayerActionPacket.Status.STARTED_DIGGING);
            inst.setBlock(AT, Block.DIRT);
            ticks(inst, fp.player, whole);
            assertTrue(finish(inst, fp.player), "the placement landed after its dig started");
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void anAbortKeepsTheStart() {
        Instance inst = world(true);
        FakePlayer fp = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "DigAbort");
        try {
            int whole = BlockBreakCalculation.breakTicks(Block.DIRT, fp.player);
            action(fp.player, ClientPlayerActionPacket.Status.STARTED_DIGGING);
            action(fp.player, ClientPlayerActionPacket.Status.CANCELLED_DIGGING);
            ticks(inst, fp.player, whole);
            assertTrue(finish(inst, fp.player));
        } finally {
            fp.player.remove();
        }
    }

    @Test
    void aLateFinishFollowsTheTool() {
        Instance inst = world(true);
        FakePlayer fp = FakePlayer.connect(inst, new Pos(0.5, 64, 2.5), "DigTool");
        try {
            int hand = BlockBreakCalculation.breakTicks(Block.DIRT, fp.player);
            fp.player.setItemInMainHand(ItemStack.of(Material.DIAMOND_SHOVEL));
            int shovel = BlockBreakCalculation.breakTicks(Block.DIRT, fp.player);
            fp.player.setItemInMainHand(ItemStack.AIR);
            assertTrue(shovel < hand - 1);
            assertFalse(dig(inst, fp.player, 0));
            fp.player.setItemInMainHand(ItemStack.of(Material.DIAMOND_SHOVEL));
            int took = lateBreak(inst, fp.player, hand);
            assertTrue(took > 0 && took < hand - 1, "broke at " + took + " of a hand's " + hand);
        } finally {
            fp.player.remove();
        }
    }
}
