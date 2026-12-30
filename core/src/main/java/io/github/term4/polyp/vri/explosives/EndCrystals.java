package io.github.term4.polyp.vri.explosives;

import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.entity.EndCrystalEntity;
import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.vri.VriConfig;
import net.minestom.server.collision.BoundingBox;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.ApiStatus;

/** {@code EndCrystalItem.useOn}: on obsidian or bedrock, with air above and nothing in the two blocks over it. */
@ApiStatus.Internal
public final class EndCrystals {

    private EndCrystals() {}

    public static void install(EventNode<? super PlayerEvent> node, Vri system) {
        node.addListener(PlayerBlockInteractEvent.class, e -> onInteract(e, system));
    }

    private static void onInteract(PlayerBlockInteractEvent e, Vri system) {
        Player p = e.getPlayer();
        if (p.getItemInHand(e.getHand()).material() != Material.END_CRYSTAL) return;
        VriConfig cfg = system.configFor(p);
        if (!VriConfig.on(cfg.endCrystals, p)) return;
        EndCrystalEntity.Rules rules = FieldValue.resolve(cfg.endCrystalRules, new VriConfig.VriContext(p), EndCrystalEntity.VANILLA);
        if (!rules.base().test(e.getBlock())) return;
        MechanicsWorld world = MechanicsWorld.of(p);
        Point above = e.getBlockPosition().add(0, 1, 0);
        if (!world.getBlock(above).registry().isAir() || occupied(world, above)) return;
        world.spawn(new EndCrystalEntity(rules), new Pos(above.blockX() + 0.5, above.blockY(), above.blockZ() + 0.5));
        HeldItems.consumeOne(p, e.getHand());
        e.setBlockingItemUse(true);
    }

    private static boolean occupied(MechanicsWorld world, Point above) {
        BoundingBox cell = new BoundingBox(1.0, 2.0, 1.0);
        Pos corner = new Pos(above.blockX() + 0.5, above.blockY(), above.blockZ() + 0.5);
        for (Entity entity : world.nearbyEntities(corner, 3.0)) {
            if (cell.intersectBox(entity.getPosition().sub(corner), entity.getBoundingBox())) return true;
        }
        return false;
    }
}
