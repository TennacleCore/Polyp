package io.github.term4.polyp.platform.clientmods;

import io.github.term4.polyp.testsupport.TestMods;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static io.github.term4.polyp.platform.clientmods.Capability.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientModStateTest {

    @Test
    void higherPriorityTakesShared() {
        ClientModState state = new ClientModState();
        var low = TestMods.session("low", 0, true, SWIM_POSE_OFF, LEGACY_FLUIDS);
        var high = TestMods.session("high", 5, true, SWIM_POSE_OFF, PICK_MARGIN);
        state.attach(low);
        state.attach(high);

        Map<ModSession, Set<Capability>> sends = state.assign(Set.of(SWIM_POSE_OFF, LEGACY_FLUIDS, PICK_MARGIN));

        assertSame(high, state.provider(SWIM_POSE_OFF));
        assertEquals(Set.of(SWIM_POSE_OFF, PICK_MARGIN), sends.get(high));
        assertEquals(Set.of(LEGACY_FLUIDS), sends.get(low), "the loser is told to leave it alone");
    }

    @Test
    void priorityIsPerCapability() {
        ClientModState state = new ClientModState();
        var fluids = TestMods.session("fluids", c -> c == LEGACY_FLUIDS ? 5 : 0, true, LEGACY_FLUIDS, SWIM_POSE_OFF);
        var swim = TestMods.session("swim", c -> c == SWIM_POSE_OFF ? 5 : 0, true, LEGACY_FLUIDS, SWIM_POSE_OFF);
        state.attach(fluids);
        state.attach(swim);
        state.assign(Set.of(LEGACY_FLUIDS, SWIM_POSE_OFF));
        assertSame(fluids, state.provider(LEGACY_FLUIDS));
        assertSame(swim, state.provider(SWIM_POSE_OFF));
    }

    @Test
    void orderOutranksPriority() {
        ClientModState state = new ClientModState();
        var high = TestMods.session("high", 9, true, SWIM_POSE_OFF, LEGACY_FLUIDS);
        var low = TestMods.session("low", 0, true, SWIM_POSE_OFF, LEGACY_FLUIDS);
        state.attach(high);
        state.attach(low);
        state.assign(Set.of(SWIM_POSE_OFF, LEGACY_FLUIDS), Map.of(SWIM_POSE_OFF, List.of("low")));
        assertSame(low, state.provider(SWIM_POSE_OFF));
        assertSame(high, state.provider(LEGACY_FLUIDS), "unordered capabilities keep the mods' own priority");
    }

    @Test
    void wireNeedsAdvertisedDecoder() {
        ClientModState state = new ClientModState();
        var assumed = TestMods.session("assumed", 5, false, VELOCITY_SHORTS, PICK_MARGIN);
        state.attach(assumed);
        state.assign(Set.of(VELOCITY_SHORTS, PICK_MARGIN));
        assertFalse(state.defers(VELOCITY_SHORTS));
        assertTrue(state.defers(PICK_MARGIN), "only the wire needs the client's word");

        var advertised = TestMods.session("advertised", 0, true, VELOCITY_SHORTS);
        state.attach(advertised);
        state.assign(Set.of(VELOCITY_SHORTS));
        assertSame(advertised, state.provider(VELOCITY_SHORTS));
    }

    @Test
    void traitsNeedNoAsking() {
        ClientModState state = new ClientModState();
        var mod = TestMods.session("mod", 0, true, LEGACY_ANIMATIONS);
        state.attach(mod);
        Map<ModSession, Set<Capability>> sends = state.assign(Set.of());
        assertTrue(state.defers(LEGACY_ANIMATIONS));
        assertEquals(Set.of(), sends.get(mod));
    }

    @Test
    void handshakeReplacesSession() {
        ClientModState state = new ClientModState();
        state.attach(TestMods.session("mod", 0, true, SWIM_POSE_OFF));
        state.attach(TestMods.session("mod", 0, true, LEGACY_FLUIDS));
        state.assign(Set.of(SWIM_POSE_OFF, LEGACY_FLUIDS));
        assertEquals(1, state.sessions().size());
        assertFalse(state.defers(SWIM_POSE_OFF));
        assertTrue(state.defers(LEGACY_FLUIDS));
    }
}
