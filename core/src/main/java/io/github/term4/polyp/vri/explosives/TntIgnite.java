package io.github.term4.polyp.vri.explosives;

import org.jetbrains.annotations.ApiStatus;
import net.minestom.server.entity.Entity;
import net.minestom.server.coordinate.Point;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.api.event.explosion.TntPrimeEvent;
import io.github.term4.polyp.entity.PrimedTnt;
import io.github.term4.polyp.mechanics.durability.DurabilitySystem;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.vri.VriConfig;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;

/**
 * Vanilla TNT ignition by hand, flint and steel (1 durability) or a fire charge (consumed outside creative), and by a
 * burning projectile. Redstone, fire spread and dispensers are not implemented.
 */
public final class TntIgnite {

    private TntIgnite() {}

    @ApiStatus.Internal
    public static void install(EventNode<? super PlayerEvent> node, Vri system) {
        node.addListener(PlayerBlockInteractEvent.class, e -> onInteract(e, system));
    }

    /** The TNT block {@code projectile} just hit, if it is burning and {@code lights}. */
    @ApiStatus.Internal
    public static void byProjectile(ProjectileEntity projectile, boolean lights) {
        Point cell = projectile.impactCell();
        if (!lights || cell == null || !projectile.isOnFire()) return;
        MechanicsWorld world = MechanicsWorld.of(projectile);
        if (!world.getBlock(cell).compare(Block.TNT)) return;
        Polyp polyp = Polyp.getInstance();
        Vri vri = polyp.module(Vri.class);
        ExplosionSystem explosions = polyp.module(ExplosionSystem.class);
        if (vri == null || explosions == null) return;
        Entity shooter = projectile.getShooter();
        if (!VriConfig.on(vri.configFor(projectile).tntIgnite, shooter)) return;
        TntPrimeEvent.Cause cause = TntPrimeEvent.Cause.PROJECTILE;
        PrimedTnt.ignite(explosions, world, cell, explosions.resolveTnt(shooter, world, cause), shooter, cause);
    }

    private static void onInteract(PlayerBlockInteractEvent e, Vri system) {
        if (!e.getBlock().compare(Block.TNT)) return;
        Player p = e.getPlayer();
        if (!VriConfig.on(system.configFor(p).tntIgnite, p)) return;
        ItemStack held = p.getItemInHand(e.getHand());
        boolean flintAndSteel = held.material() == Material.FLINT_AND_STEEL;
        if (!flintAndSteel && held.material() != Material.FIRE_CHARGE) return;

        Polyp polyp = system.polyp();
        ExplosionSystem explosions = polyp.module(ExplosionSystem.class);
        if (explosions == null) return;
        MechanicsWorld world = MechanicsWorld.of(p);
        TntPrimeEvent.Cause cause = flintAndSteel ? TntPrimeEvent.Cause.FLINT_AND_STEEL : TntPrimeEvent.Cause.FIRE_CHARGE;
        PrimedTnt ignited = PrimedTnt.ignite(explosions, world, e.getBlockPosition(),
                explosions.resolveTnt(p, world, cause), p, cause);
        if (ignited == null) return;

        e.setBlockingItemUse(true);
        if (flintAndSteel) {
            DurabilitySystem durability = polyp.services().durability();
            if (durability != null) durability.damage(p,
                    e.getHand() == PlayerHand.OFF ? EquipmentSlot.OFF_HAND : EquipmentSlot.MAIN_HAND, 1);
        } else {
            HeldItems.consumeOne(p, e.getHand());
        }
    }
}
