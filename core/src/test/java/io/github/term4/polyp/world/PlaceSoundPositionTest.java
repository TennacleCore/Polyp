package io.github.term4.polyp.world;

import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.MinecraftServer;
import net.minestom.server.event.player.PlayerBlockBreakEvent;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxRegistry;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.player.PlayerBlockPlaceEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PlaceSoundPositionTest extends HeadlessServerTest {

    private MechanicsProfile previous;

    @BeforeEach
    void keepScope() { previous = Polyp.getInstance().profiles().global(); }

    // restore, never null: other classes resolve their configs off whatever global is already installed
    @AfterEach
    void restoreScope() { Polyp.getInstance().profiles().setGlobal(previous); }

    /** Vanilla's ItemBlock/BlockItem sounds the block CENTER; client-side-sound mods dedup against it. */
    @Test
    void breakSoundsAtCenter() {
        AtomicReference<Point> at = new AtomicReference<>();
        Polyp.getInstance().profiles().setGlobal(MechanicsProfile.builder()
                .set(MechanicsKeys.FX, FxRegistry.empty().register(Fx.BLOCK_BREAK, ctx -> at.set(ctx.position())))
                .build());
        FakePlayer breaker = FakePlayer.connect(instance, new Pos(0.5, 41, 0.5), "Breaker");
        try {
            var refused = new PlayerBlockBreakEvent(breaker.player, instance, Block.STONE, Block.AIR, new BlockVec(-4, 40, 10), BlockFace.TOP);
            EventDispatcher.call(refused);
            refused.setCancelled(true); // a guard that runs after the emitter's node
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertNull(at.get(), "a refused dig makes no sound");

            EventDispatcher.call(new PlayerBlockBreakEvent(breaker.player, instance, Block.STONE, Block.AIR, new BlockVec(-4, 40, 10), BlockFace.TOP));
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertNotNull(at.get(), "the break emitter ran");
            assertEquals(-3.5, at.get().x(), 1e-9);
            assertEquals(40.5, at.get().y(), 1e-9);
            assertEquals(10.5, at.get().z(), 1e-9);
        } finally {
            breaker.player.remove();
        }
    }

    @Test
    void placeSoundsAtTheBlockCenter() {
        AtomicReference<Point> at = new AtomicReference<>();
        Polyp.getInstance().profiles().setGlobal(MechanicsProfile.builder()
                .set(MechanicsKeys.FX, FxRegistry.empty().register(Fx.BLOCK_PLACE, ctx -> at.set(ctx.position())))
                .build());
        FakePlayer placer = FakePlayer.connect(instance, new Pos(0.5, 41, 0.5), "Placer");
        try {
            EventDispatcher.call(new PlayerBlockPlaceEvent(placer.player, instance, Block.STONE,
                    BlockFace.TOP, new Pos(-4, 64, 10).asBlockVec(), new Pos(0.5, 1, 0.5), PlayerHand.MAIN));
            instance.setBlock(-4, 64, 10, Block.STONE); // the listener sounds what landed, read at end of tick
            MinecraftServer.getSchedulerManager().processTickEnd();

            assertNotNull(at.get(), "the place emitter ran");
            assertEquals(-3.5, at.get().x(), 1e-9);
            assertEquals(64.5, at.get().y(), 1e-9);
            assertEquals(10.5, at.get().z(), 1e-9);
        } finally {
            instance.setBlock(-4, 64, 10, Block.AIR);
            placer.player.remove();
        }
    }

    /** A rule that refuses after the event (a bed with its head blocked lands as air) and a later guard both sound
     *  the refusal - the block the client proposed, at the block center - never the placement. */
    @Test
    void refusedPlacementsSoundTheirOwnKey() {
        MinecraftServer.getSchedulerManager().processTickEnd(); // earlier classes' unread placements
        AtomicReference<Point> placed = new AtomicReference<>();
        List<Block> refused = new ArrayList<>();
        AtomicReference<Point> refusedAt = new AtomicReference<>();
        Polyp.getInstance().profiles().setGlobal(MechanicsProfile.builder()
                .set(MechanicsKeys.FX, FxRegistry.empty()
                        .register(Fx.BLOCK_PLACE, ctx -> placed.set(ctx.position()))
                        .register(Fx.BLOCK_PLACE_REFUSED, ctx -> {
                            refused.add(ctx.detail(Block.class));
                            refusedAt.set(ctx.position());
                        }))
                .build());
        FakePlayer placer = FakePlayer.connect(instance, new Pos(0.5, 41, 0.5), "Refused");
        try {
            EventDispatcher.call(new PlayerBlockPlaceEvent(placer.player, instance, Block.RED_BED,
                    BlockFace.TOP, new Pos(-6, 64, 10).asBlockVec(), new Pos(0.5, 1, 0.5), PlayerHand.MAIN));
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertNull(placed.get(), "nothing landed, so no placement");
            assertEquals(List.of(Block.RED_BED), refused, "the refusal names what was proposed");
            assertEquals(-5.5, refusedAt.get().x(), 1e-9);

            var guarded = new PlayerBlockPlaceEvent(placer.player, instance, Block.STONE,
                    BlockFace.TOP, new Pos(-6, 40, 10).asBlockVec(), new Pos(0.5, 1, 0.5), PlayerHand.MAIN);
            EventDispatcher.call(guarded);
            guarded.setCancelled(true); // a guard that runs after the emitter's node
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertNull(placed.get(), "a refused placement is no placement");
            assertEquals(List.of(Block.RED_BED, Block.STONE), refused);
        } finally {
            placer.player.remove();
        }
    }

    /** A refused dig sounds the block the client dug under its own key, so the rest of the block's viewers hear it. */
    @Test
    void refusedDigsSoundTheirOwnKey() {
        AtomicReference<Point> broken = new AtomicReference<>();
        List<Block> refused = new ArrayList<>();
        AtomicReference<Point> refusedAt = new AtomicReference<>();
        Polyp.getInstance().profiles().setGlobal(MechanicsProfile.builder()
                .set(MechanicsKeys.FX, FxRegistry.empty()
                        .register(Fx.BLOCK_BREAK, ctx -> broken.set(ctx.position()))
                        .register(Fx.BLOCK_BREAK_REFUSED, ctx -> {
                            refused.add(ctx.detail(Block.class));
                            refusedAt.set(ctx.position());
                        }))
                .build());
        FakePlayer digger = FakePlayer.connect(instance, new Pos(0.5, 41, 0.5), "RefusedDig");
        try {
            var guarded = new PlayerBlockBreakEvent(digger.player, instance, Block.STONE, Block.AIR, new BlockVec(-4, 40, 10), BlockFace.TOP);
            EventDispatcher.call(guarded);
            guarded.setCancelled(true); // a guard that runs after the emitter's node
            MinecraftServer.getSchedulerManager().processTickEnd();
            assertNull(broken.get(), "a refused dig is no break");
            assertEquals(List.of(Block.STONE), refused, "the refusal names what was dug");
            assertEquals(-3.5, refusedAt.get().x(), 1e-9);
            assertEquals(40.5, refusedAt.get().y(), 1e-9);
        } finally {
            digger.player.remove();
        }
    }
}
