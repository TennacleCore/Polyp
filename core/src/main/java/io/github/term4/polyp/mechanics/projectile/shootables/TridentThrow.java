package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attack.Riptide;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import io.github.term4.polyp.mechanics.projectile.types.ThrownTrident;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.property.ServerProperties;
import org.jetbrains.annotations.NotNull;

/** {@code TridentItem.releaseUsing} without Riptide: the held trident leaves the hand once drawn enough. */
public final class TridentThrow implements Shootable {

    @Override
    public void install(@NotNull EventNode<@NotNull Event> node, @NotNull ProjectileSystem system) {
        node.addListener(PlayerCancelItemUseEvent.class, e -> onRelease(e, system));
        node.addListener(PlayerUseItemEvent.class, e -> {
            ItemStack item = e.getItemStack();
            if (item.material() == Material.TRIDENT && system.armed(ThrownTrident.KEY, e.getPlayer())
                    && system.launcherSpent(e.getPlayer(), item, ProjectileSnapshot.of(e.getPlayer(), ThrownTrident.INSTANCE).withItem(item))) {
                e.setCancelled(true);
            }
        });
    }

    private void onRelease(PlayerCancelItemUseEvent e, ProjectileSystem system) {
        ItemStack item = e.getItemStack();
        if (item.material() != Material.TRIDENT || Enchants.level(item, Riptide.KEY) > 0) return;
        Player p = e.getPlayer();
        if (!system.armed(ThrownTrident.KEY, p)) return;
        ProjectileSnapshot probe = ProjectileSnapshot.of(p, ThrownTrident.INSTANCE).withItem(item);
        float seconds = e.getUseDuration() / (float) ServerProperties.SERVER_TICKS_PER_SECOND.get();
        float power = system.resolveFlight(probe).drawPower().at(seconds);
        if (power <= 0f || system.launcherSpent(p, item, probe)) return;
        // the thrown trident carries the wear
        system.wearLauncher(p, e.getHand(), probe);
        item = p.getItemInHand(e.getHand());
        ProjectileEntity proj = system.launch(probe.withItem(item).withPower(power));
        if (proj == null) return;
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        if (!creative) p.setItemInHand(e.getHand(), item.withAmount(item.amount() - 1));
        if (proj instanceof ArrowEntity trident) {
            trident.setPickup(creative ? ArrowEntity.Pickup.CREATIVE_ONLY : ArrowEntity.Pickup.ALLOWED);
        }
        Fx.play(system.services(), Fx.TRIDENT_THROW, FxContext.of(proj));
        system.firstStep(proj);
    }
}
