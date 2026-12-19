package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.platform.clientmods.Capability;
import io.github.term4.polyp.testsupport.TestMods;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectTest {

    private static CompatState state(CompatConfig config) {
        CompatState s = new CompatState();
        s.apply(config, null);
        return s;
    }

    @Test
    void firstLeverThatFits() {
        CompatState s = state(Compat18.config());
        assertSame(CompatConfig.SPRINT_STRIP, s.lever(CompatConfig.SPRINT_SNEAK), "no mod: the server strips");

        TestMods.defer(s, Capability.SPRINT_SNEAK);
        assertEquals(Capability.SPRINT_SNEAK, s.lever(CompatConfig.SPRINT_SNEAK).capability());

        s.mods().clear();
        s.setLegacyClient(true);
        assertSame(Lever.NATIVE, s.lever(CompatConfig.SPRINT_SNEAK));
    }

    @Test
    void unwantedHasNoLever() {
        CompatState s = state(CompatConfig.builder().build());
        assertNull(s.lever(CompatConfig.SPRINT_SNEAK));
    }

    @Test
    void modsAskedOnlyForOffers() {
        CompatState s = state(Compat18.config());
        s.mods().attach(TestMods.session("mod", 0, true, Capability.SPRINT_SNEAK));
        Set<Capability> wanted = s.wantedCapabilities();
        assertTrue(wanted.contains(Capability.SPRINT_SNEAK));
        assertFalse(wanted.contains(Capability.SWIM_POSE_OFF), "nobody offers it: the server keeps its levers");
    }

    @Test
    void overrideReplacesDemand() {
        CompatState s = state(Compat18.config().toBuilder().modCapabilities(Capability.MISS_PENALTY).build());
        s.mods().attach(TestMods.session("mod", 0, true, Capability.SPRINT_SNEAK, Capability.MISS_PENALTY));
        assertEquals(Set.of(Capability.MISS_PENALTY), s.wantedCapabilities());

        s.mods().assign(s.wantedCapabilities());
        assertSame(CompatConfig.SPRINT_STRIP, s.lever(CompatConfig.SPRINT_SNEAK), "the mod was not given it");
    }
}
