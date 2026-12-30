package io.github.term4.polyp.platform.player;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket;
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket.Action;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LatencyBatchTest extends HeadlessServerTest {

    private static List<PlayerInfoUpdatePacket> pings(FakePlayer p) {
        return p.sent(PlayerInfoUpdatePacket.class).stream().filter(i -> i.actions().contains(Action.UPDATE_LATENCY)
                && !i.actions().contains(Action.ADD_PLAYER)).toList();
    }

    @Test
    void onePacketPerBeat() {
        Instance inst = flatInstance(null);
        FakePlayer a = FakePlayer.connect(inst, new Pos(8.5, 64, 8.5), "PingA");
        FakePlayer b = FakePlayer.connect(inst, new Pos(9.5, 64, 8.5), "PingB");
        a.sent.clear();
        a.player.refreshLatency(10);
        assertEquals(1, pings(a).size(), "unset sends at once");

        PlayerConfig batched = PlayerConfig.builder().latencyInterval(5).build();
        for (FakePlayer p : List.of(a, b)) polyp.profiles().setPlayer(p.player, MechanicsKeys.PLAYER, batched);
        a.sent.clear();
        a.player.refreshLatency(20);
        b.player.refreshLatency(30);
        assertEquals(20, a.player.getLatency());
        assertEquals(0, pings(a).size());
        for (int i = 0; i < 6; i++) MinecraftServer.getSchedulerManager().processTick();
        assertEquals(1, pings(a).size());
        assertEquals(List.of(20, 30), pings(a).getFirst().entries().stream()
                .map(PlayerInfoUpdatePacket.Entry::latency).sorted().toList());
        for (FakePlayer p : List.of(a, b)) polyp.profiles().setPlayer(p.player, null);
    }
}
