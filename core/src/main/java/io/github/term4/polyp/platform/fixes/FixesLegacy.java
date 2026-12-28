package io.github.term4.polyp.platform.fixes;

import io.github.term4.polyp.platform.fixes.client.LegacyTabGridFix;
import io.github.term4.polyp.platform.fixes.visuals.VisualsConfig;
import io.github.term4.polyp.platform.fixes.visuals.legacy_1_8.LegacyArrowVisibilityConfig;
import io.github.term4.polyp.tracking.ClientVersion;

/**
 * The full legacy-client {@link FixesConfig} - {@link Fixes#qol()} plus every legacy fix; install with
 * {@code FixesSystem.install(polyp, FixesLegacy.config())}. Legacy is every client through 1.8
 * ({@link ClientVersion#isLegacy}), so 1.7-only fixes live here too.
 */
public final class FixesLegacy {

    private FixesLegacy() {}

    public static FixesConfig config() {
        return FixesConfig.builder(Fixes.qol())
                .visuals(VisualsConfig.builder()
                        .legacyArrowVisibility(LegacyArrowVisibilityConfig.builder().enabled(true).deflectParticles(true).build())
                        .build())
                .legacySelfPlacement(FixToggleConfig.on())
                .legacyTabCompleteFix(FixToggleConfig.on())
                .legacyConsume(FixToggleConfig.on())
                .legacyFireDouse(FixToggleConfig.on())
                .legacyInventorySlot(FixToggleConfig.on())
                .legacyUseResync(FixToggleConfig.on())
                .legacyPlacementHalf(FixToggleConfig.on())
                .legacyHealthRounding(FixToggleConfig.of(false)) // captured networks send fractions; a preset opts in
                .legacyChunkReload(FixToggleConfig.on())
                .legacyWorldSwap(FixToggleConfig.on())
                .legacyTabSlots(LegacyTabGridFix.VANILLA_SLOTS)
                .build();
    }
}
