package io.github.term4.polyp.presets.mmc18;

import io.github.term4.polyp.platform.compatibility.Compat18;
import io.github.term4.polyp.platform.compatibility.CompatConfig;

/** <b>MineMen</b>'s cross-version layer: {@link Compat18#config()} plus the measured deltas. */
public final class Compat {

    private Compat() {}

    public static CompatConfig config() {
        return Compat18.config().toBuilder()
                // capture 2026-12-16: 6 of 6 walked or fell in and stayed
                .setbackRefusedBreak(false)
                .build();
    }
}
