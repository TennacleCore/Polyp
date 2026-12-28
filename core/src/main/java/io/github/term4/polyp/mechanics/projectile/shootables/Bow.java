package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.TippedArrows;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Infinity;
import io.github.term4.polyp.mechanics.projectile.types.Arrow;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import io.github.term4.polyp.mechanics.projectile.types.SpectralArrow;
import io.github.term4.polyp.item.Enchants;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Bow launcher ({@link Shootable}): a drawn-bow release fires an {@link Arrow}. Pass {@code new Bow()} to
 * {@link ProjectileSystem#install}.
 *
 * <p>Vanilla 1.8: draw power {@link DrawPower#VANILLA} (per-shot, from the arrow type's {@code drawPower}
 * knob), {@code < 0.1} fires nothing, full draw is critical
 * (chance = the arrow type's {@code critChance} knob); consumes one arrow (unless creative); the arrow launches at
 * speed {@code power * speed}.
 */
public final class Bow implements Shootable {

    /** Minimum draw power that fires (vanilla: {@code < 0.1} releases nothing). */
    private static final float MIN_POWER = 0.1f;

    private final Map<Material, ProjectileType> ammo;

    /** Plain and tipped arrows fire {@link Arrow}, spectral ones {@link SpectralArrow}. */
    public Bow() {
        this(Map.of(Material.ARROW, Arrow.INSTANCE, Material.TIPPED_ARROW, Arrow.INSTANCE,
                Material.SPECTRAL_ARROW, SpectralArrow.INSTANCE));
    }

    /** Every arrow item fires {@code arrowType} (its entity must be an {@link ArrowEntity} for crit/pickup wiring). */
    public Bow(ProjectileType arrowType) {
        this(Map.of(Material.ARROW, arrowType, Material.TIPPED_ARROW, arrowType, Material.SPECTRAL_ARROW, arrowType));
    }

    /** Which item fires which type; an item whose type the shooter's scope doesn't arm is skipped. */
    public Bow(Map<Material, ProjectileType> ammo) { this.ammo = Map.copyOf(ammo); }

    @Override
    public void install(@NotNull EventNode<@NotNull Event> node, @NotNull ProjectileSystem system) {
        node.addListener(PlayerUseItemEvent.class, e -> onDraw(e, system));
        node.addListener(PlayerCancelItemUseEvent.class, e -> onRelease(e, system));
    }

    // vanilla draws only with an arrow to fire; Minestom starts any bow, and the viewers see the draw
    private void onDraw(PlayerUseItemEvent e, ProjectileSystem system) {
        if (e.getItemStack().material() != Material.BOW) return;
        Player p = e.getPlayer();
        if (!armsAny(p, system) || p.getGameMode() == GameMode.CREATIVE) return;
        if (Ammo.find(p, stack -> armed(stack, p, system)) == null) e.setItemUseTime(0);
    }

    private void onRelease(PlayerCancelItemUseEvent e, ProjectileSystem system) {
        if (e.getItemStack().material() != Material.BOW) return;
        Player p = e.getPlayer();
        if (!armsAny(p, system)) return;
        Ammo.Found found = Ammo.find(p, stack -> armed(stack, p, system));
        ProjectileType arrowType = found != null ? ammo.get(found.stack().material()) : defaultType(p, system);
        if (arrowType == null) return;
        // the curve is resolved per shot, so a scoped profile (or a timed powerup) can change the charge-up
        ProjectileSnapshot probe = ProjectileSnapshot.of(p, arrowType).withItem(e.getItemStack());
        float seconds = e.getUseDuration() / (float) ServerProperties.SERVER_TICKS_PER_SECOND.get();
        float power = system.resolveFlight(probe).drawPower().at(seconds);
        if (power < MIN_POWER) return;
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        if (found == null && !creative) return; // survival/Infinity still need an arrow
        ItemStack arrowItem = found != null ? found.stack() : ItemStack.AIR;
        // Infinity keeps only PLAIN arrows (vanilla); tipped/spectral are always consumed.
        boolean keepArrow = creative || (Enchants.level(e.getItemStack(), Infinity.KEY) > 0 && arrowItem.material() == Material.ARROW);
        ProjectileSnapshot snap = ProjectileSnapshot.of(p, arrowType).withPower(power).withItem(e.getItemStack());
        ProjectileEntity proj = system.launch(snap);
        if (proj == null) return; // a refused launch costs no arrow and makes no sound
        if (!keepArrow && found != null) found.consume(p, 1);
        system.wearLauncher(p, e.getHand(), snap);
        Fx.play(system.services(), Fx.BOW_SHOOT, FxContext.of(p));
        if (proj instanceof ArrowEntity arrow) {
            arrow.setCritical(power >= 1f && rollCrit(system.resolveFlight(snap).critChance()));
            // a kept shot (creative / Infinity) must not hand the collector a free arrow
            arrow.setPickup(keepArrow && !arrow.infinityPickup() ? ArrowEntity.Pickup.CREATIVE_ONLY : ArrowEntity.Pickup.ALLOWED);
            TippedArrows.apply(arrow, arrowItem);
            if (!arrowItem.isAir()) arrow.setPickupItem(arrowItem);
        }
        system.firstStep(proj);
    }

    private static boolean rollCrit(double chance) {
        if (chance >= 1.0) return true;
        return chance > 0.0 && ThreadLocalRandom.current().nextDouble() < chance;
    }

    private boolean armed(ItemStack stack, Player p, ProjectileSystem system) {
        ProjectileType type = ammo.get(stack.material());
        return type != null && system.armed(type.key(), p);
    }

    private boolean armsAny(Player p, ProjectileSystem system) {
        for (ProjectileType type : ammo.values()) if (system.armed(type.key(), p)) return true;
        return false;
    }

    // creative with nothing to fire: a plain arrow
    private @Nullable ProjectileType defaultType(Player p, ProjectileSystem system) {
        ProjectileType plain = ammo.get(Material.ARROW);
        return plain != null && system.armed(plain.key(), p) ? plain : null;
    }
}
