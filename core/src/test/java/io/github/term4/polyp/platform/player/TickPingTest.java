package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.client.common.ClientPongPacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TickPingTest extends HeadlessServerTest {

    // the ping rides the instance tick, after the scheduler's tick start drains inputs
    private static void tick(FakePlayer p) {
        MinecraftServer.getSchedulerManager().processTick();
        p.player.getInstance().tick(System.currentTimeMillis());
        MinecraftServer.getSchedulerManager().processTickEnd();
    }

    private static FakePlayer join(boolean tickPing, String name) {
        MechanicsProfile.Builder profile = MechanicsProfile.builder();
        if (tickPing) profile.set(MechanicsKeys.PLAYER, PlayerConfig.builder().tickPing(true).build());
        Instance inst = flatInstance(profile.build());
        FakePlayer p = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), name);
        p.sent.clear();
        return p;
    }

    @Test
    void onePingPerTick() {
        FakePlayer on = join(true, "TpOn");
        FakePlayer off = join(false, "TpOff");
        try {
            tick(on);
            tick(on);
            List<PingPacket> pings = on.sent(PingPacket.class);
            assertEquals(2, pings.size());
            assertTrue(pings.get(0).id() != pings.get(1).id(), "fresh id each tick");
            assertTrue(off.sent(PingPacket.class).isEmpty(), "off by default");
        } finally {
            on.player.remove();
            off.player.remove();
        }
    }

    @Test
    void theAnswerTimesTheTrip() {
        FakePlayer on = join(true, "TpRtt");
        List<TickPing.Pong> heard = new ArrayList<>();
        Runnable stop = TickPing.onPong((player, pong) -> { if (player == on.player) heard.add(pong); });
        try {
            tick(on);
            int id = on.sent(PingPacket.class).getFirst().id();
            on.player.addPacketToQueue(new ClientPongPacket(id));
            on.player.addPacketToQueue(new ClientPongPacket(id));
            assertEquals(1, heard.size(), "one answer per ping");
            assertEquals(id, heard.getFirst().id());
            assertTrue(((PolypPlayer) on.player).tickPing().rttNanos() >= 0);
        } finally {
            stop.run();
            on.player.remove();
        }
    }
}
