package io.github.term4.polyp.presets.hypixel;

import io.github.term4.polyp.platform.compatibility.Compat18;
import io.github.term4.polyp.platform.compatibility.CompatConfig;

/** <b>Hypixel</b>'s cross-version layer: {@link Compat18#config()} plus the measured deltas. */
public final class Compat {

    private Compat() {}

    public static CompatConfig config() {
        return Compat18.config().toBuilder()
                // a placement overlapping the placer is refused for 1.8 clients too (vanilla 1.8 allowed it);
                // no-collision-box blocks are unaffected, so the ladder clutch still lands
                .legacySelfPlace(false)
                // capture 2026-12-16: 43 of 43 pull-backs; any clearance in (0.0155, 0.0619] fits
                .setbackMomentum(true)
                .setbackClearance(0.03)
                .build();
    }
}
