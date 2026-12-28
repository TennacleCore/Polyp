package io.github.term4.polyp.vri;

import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.explosion.Blast;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.Material;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.world.attribute.EnvironmentAttributeMap;
import net.minestom.server.world.attribute.EnvironmentAttribute;

/** {@code RespawnAnchorBlock}: glowstone charges it to 4; using a charged one where anchors don't work blows it up. */
final class RespawnAnchors {

    private RespawnAnchors() {}

    static final float POWER = 5.0F;
    private static final int MAX_CHARGE = 4;

    static void install(EventNode<? super PlayerEvent> node, Vri system) {
        node.addListener(PlayerBlockInteractEvent.class, e -> onInteract(e, system));
    }

    private static void onInteract(PlayerBlockInteractEvent e, Vri system) {
        Block anchor = e.getBlock();
        if (!anchor.compare(Block.RESPAWN_ANCHOR)) return;
        Player p = e.getPlayer();
        if (!VriConfig.on(system.configFor(p).respawnAnchors, p)) return;
        MechanicsWorld world = MechanicsWorld.of(p);
        Point pos = e.getBlockPosition();
        Point center = new Vec(pos.blockX() + 0.5, pos.blockY() + 0.5, pos.blockZ() + 0.5);
        int charge = Integer.parseInt(anchor.getProperty("charges"));
        if (p.getItemInHand(e.getHand()).material() == Material.GLOWSTONE && charge < MAX_CHARGE) {
            world.setBlock(pos, anchor.withProperty("charges", String.valueOf(charge + 1)));
            FxContext.at(world, center, p).sound(SoundEvent.BLOCK_RESPAWN_ANCHOR_CHARGE, Sound.Source.BLOCK, 1f, 1f);
            HeldItems.consumeOne(p, e.getHand());
            e.setBlockingItemUse(true);
            return;
        }
        // the off hand's glowstone gets its turn
        if (e.getHand() == PlayerHand.MAIN && charge < MAX_CHARGE
                && p.getItemInHand(PlayerHand.OFF).material() == Material.GLOWSTONE) return;
        if (charge == 0 || anchorsWork(world)) return;
        ExplosionSystem explosion = system.polyp().module(ExplosionSystem.class);
        if (explosion == null) return;
        world.setBlock(pos, Block.AIR);
        // sourceless, as vanilla's badRespawnPointExplosion
        explosion.explode(world, center, POWER, null, null, Blast.BURNING);
        e.setBlockingItemUse(true);
    }

    private static boolean anchorsWork(MechanicsWorld world) {
        EnvironmentAttributeMap.Entry<?, ?> entry = world.instance().getCachedDimensionType().attributes()
                .entries().get(EnvironmentAttribute.RESPAWN_ANCHOR_WORKS);
        return entry != null && Boolean.TRUE.equals(entry.argument());
    }
}
