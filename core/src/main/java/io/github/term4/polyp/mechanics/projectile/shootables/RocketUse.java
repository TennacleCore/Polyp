package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.SpreadShape;
import io.github.term4.polyp.mechanics.projectile.entities.FireworkEntity;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.types.FireworkRocket;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileTypeConfig;
import io.github.term4.polyp.util.HeldItems;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.event.player.PlayerUseItemOnBlockEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.ThreadLocalRandom;

/** {@code FireworkRocketItem}: set off from a clicked block, or ridden while gliding. */
public final class RocketUse implements Shootable {

    @Override
    public void install(@NotNull EventNode<@NotNull Event> node, @NotNull ProjectileSystem system) {
        node.addListener(PlayerUseItemOnBlockEvent.class, e -> fromBlock(e, system));
        node.addListener(PlayerUseItemEvent.class, e -> ride(e, system));
    }

    // a gliding click on a block passes, and the use that follows it boosts
    private void fromBlock(PlayerUseItemOnBlockEvent e, ProjectileSystem system) {
        Player p = e.getPlayer();
        if (!usable(e.getItemStack(), p, system) || p.isFlyingWithElytra()) return;
        ProjectileSnapshot snap = ProjectileSnapshot.of(p, FireworkRocket.INSTANCE).withItem(e.getItemStack().withAmount(1));
        ProjectileTypeConfig.Rocket rocket = system.knob(snap, tc -> tc.rocket);
        ProjectileTypeConfig.Climb climb = rocket != null ? rocket.climb() : null;
        if (climb == null) return;
        Direction face = e.getBlockFace().toDirection();
        Point at = e.getPosition().add(e.getCursorPosition())
                .add(face.normalX() * climb.faceOffset(), face.normalY() * climb.faceOffset(), face.normalZ() * climb.faceOffset());
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Vec motion = new Vec(SpreadShape.TRIANGLE.sample(r) * climb.spread(), climb.startRise(),
                SpreadShape.TRIANGLE.sample(r) * climb.spread());
        ProjectileEntity proj = system.launch(snap.withSpawnPos(Pos.fromPoint(at)).withVelocity(motion));
        if (proj instanceof FireworkEntity firework) {
            firework.setRocket(e.getItemStack());
            firework.climb();
        }
        finish(p, e.getHand(), proj, system);
    }

    private void ride(PlayerUseItemEvent e, ProjectileSystem system) {
        Player p = e.getPlayer();
        if (!usable(e.getItemStack(), p, system) || !p.isFlyingWithElytra()) return;
        ProjectileSnapshot snap = ProjectileSnapshot.of(p, FireworkRocket.INSTANCE).withItem(e.getItemStack().withAmount(1))
                .withSpawnPos(p.getPosition()).withVelocity(Vec.ZERO);
        ProjectileEntity proj = system.launch(snap);
        if (proj instanceof FireworkEntity firework) {
            firework.setRocket(e.getItemStack());
            firework.attachTo(p);
        }
        finish(p, e.getHand(), proj, system);
    }

    private static boolean usable(ItemStack item, Player p, ProjectileSystem system) {
        return item.material() == Material.FIREWORK_ROCKET && system.armed(FireworkRocket.KEY, p);
    }

    private static void finish(Player p, PlayerHand hand, ProjectileEntity proj, ProjectileSystem system) {
        if (proj == null) {
            HeldItems.resend(p, hand);
            return;
        }
        HeldItems.consumeOne(p, hand);
        HeldItems.useSwing(p, hand);
        system.firstStep(proj);
    }
}
