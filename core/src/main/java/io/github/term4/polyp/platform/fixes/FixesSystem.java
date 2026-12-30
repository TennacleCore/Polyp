package io.github.term4.polyp.platform.fixes;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.platform.fixes.client.EquipmentSlotsFix;
import io.github.term4.polyp.platform.fixes.client.LegacyChunkReloadFix;
import io.github.term4.polyp.platform.fixes.client.LegacyWorldSwapFix;
import io.github.term4.polyp.platform.fixes.client.LegacyFireDouseFix;
import io.github.term4.polyp.platform.fixes.client.LegacyUseResyncFix;
import io.github.term4.polyp.platform.fixes.client.LegacyInventorySlotFix;
import io.github.term4.polyp.platform.fixes.client.LegacyPlacementGhostFix;
import io.github.term4.polyp.platform.fixes.client.LegacyUseOnBlockFix;
import io.github.term4.polyp.platform.fixes.client.UseItemInterruptFix;
import io.github.term4.polyp.platform.fixes.client.LegacySelfPlacementFix;
import io.github.term4.polyp.platform.fixes.client.LegacyTabCompleteFix;
import io.github.term4.polyp.platform.fixes.visuals.VisualsConfig;
import io.github.term4.polyp.platform.fixes.visuals.legacy_1_8.LegacyArrowVisibility;
import io.github.term4.polyp.platform.fixes.visuals.legacy_1_8.LegacyArrowVisibilityConfig;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Installs the client/protocol behavior fixes from a {@link FixesConfig}; per-scope config via {@code FIXES}.
 *
 * <p>The self-meta smoothing fix is delivered by the custom player override, so it is armed by
 * {@code MetaFix.installListeners()} from {@code Polyp.init}, not here.
 */
public final class FixesSystem extends ScopedSystem<FixesConfig> {

    private final EventNode<@NotNull Event> node;
    private volatile @Nullable FixesConfig installLevel;
    private final LegacyArrowVisibility legacyArrowVisibility;

    public FixesSystem(Polyp polyp, FixesConfig config) {
        super(polyp, MechanicsKeys.FIXES, config);
        this.node = EventNode.all("polyp:fixes");
        this.legacyArrowVisibility = new LegacyArrowVisibility(this);
    }

    public EventNode<@NotNull Event> node() { return node; }
    public LegacyArrowVisibility legacyArrowVisibility() { return legacyArrowVisibility; }

    /**
     * {@link #configFor} scoped to what {@code subject}'s client can actually take ({@link FixCatalog}). Every
     * per-player read goes through this, so a fix outside its range reads unset instead of each one asking.
     */
    public @NotNull FixesConfig forClient(@Nullable Entity subject) {
        FixesConfig cfg = configFor(subject);
        if (!(subject instanceof Player player)) return cfg;
        return cfg.scopedTo(polyp.clientInfo().protocolOrAssumed(player));
    }

    public @Nullable LegacyArrowVisibilityConfig legacyArrowVisibilityConfig(@Nullable Entity subject) {
        VisualsConfig v = configFor(subject).visuals();
        return v != null ? v.legacyArrowVisibility() : null;
    }

    /** Whether the legacy arrow-visibility team fix is enabled for {@code subject} (default {@code false}). */
    public boolean legacyArrowVisibilityEnabled(@Nullable Entity subject) {
        LegacyArrowVisibilityConfig c = legacyArrowVisibilityConfig(subject);
        return c != null && c.enabled(subject);
    }

    /** Whether the cosmetic deflect crit-trail is enabled for {@code subject} (default {@code false}). */
    public boolean legacyArrowDeflectParticles(@Nullable Entity subject) {
        LegacyArrowVisibilityConfig c = legacyArrowVisibilityConfig(subject);
        return c != null && c.deflectParticles(subject);
    }

    /** Installs reading every config off the profiles, set before or after. */
    public static FixesSystem install(Polyp polyp) {
        return install(polyp, FixesConfig.builder().build());
    }

    public static FixesSystem install(Polyp polyp, FixesConfig cfg) {
        FixesSystem system = new FixesSystem(polyp, cfg);
        system.legacyArrowVisibility.install(system.node);
        LegacyFireDouseFix.install(system.node, system);
        LegacyUseResyncFix.install(system.node, system); // per scope, like the douse: the toggle is read per player
        LegacyChunkReloadFix.install(system.node, system);
        LegacyWorldSwapFix.install(system.node, system);
        LegacyPlacementGhostFix.install(system.node);
        LegacyUseOnBlockFix.install(system.node);
        UseItemInterruptFix.install(system.node);
        polyp.installModule(system);
        system.profileChanged();
        return system;
    }

    /** Re-arms the server-wide fixes when the global config changed. */
    public synchronized void profileChanged() {
        FixesConfig next = config();
        if (next != installLevel) arm(next);
    }

    @Override public synchronized void uninstall() { arm(null); }

    // these ride server-wide listeners / send overrides, so they follow the global config and cannot vary per scope.
    // Self-placement wraps the STOCK placement listener; an app that replaces that listener re-installs LAST with
    // its own as the delegate.
    private void arm(@Nullable FixesConfig next) {
        FixesConfig was = installLevel;
        installLevel = next;
        arm(was, next, FixesConfig::legacySelfPlacement, LegacySelfPlacementFix::install, LegacySelfPlacementFix::uninstall);
        arm(was, next, FixesConfig::equipmentFix, EquipmentSlotsFix::install, EquipmentSlotsFix::disable);
        arm(was, next, FixesConfig::effectResync, EffectResyncFix::install, EffectResyncFix::disable);
        arm(was, next, FixesConfig::containerSlots, ContainerSlotsFix::install, ContainerSlotsFix::uninstall);
        arm(was, next, FixesConfig::legacyTabCompleteFix, LegacyTabCompleteFix::install, LegacyTabCompleteFix::uninstall);
        arm(was, next, FixesConfig::legacyInventorySlot, LegacyInventorySlotFix::install, LegacyInventorySlotFix::disable);
    }

    private static void arm(@Nullable FixesConfig was, @Nullable FixesConfig next,
                            Function<FixesConfig, @Nullable FixToggleConfig> fix, Runnable on, Runnable off) {
        boolean before = was != null && enabled(fix.apply(was)), after = next != null && enabled(fix.apply(next));
        if (after && !before) on.run();
        else if (before && !after) off.run();
    }

    private static boolean enabled(@Nullable FixToggleConfig cfg) {
        return cfg != null && cfg.enabled();
    }
}
