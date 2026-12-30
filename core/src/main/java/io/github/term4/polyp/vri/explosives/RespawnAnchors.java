package io.github.term4.polyp.vri.explosives;

import io.github.term4.polyp.api.event.block.RespawnAnchorSpawnEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.explosion.ExplosionSystem;
import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.vri.VriConfig;
import net.kyori.adventure.sound.Sound;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.sound.SoundEvent;
import org.jetbrains.annotations.ApiStatus;

/**
 * {@code RespawnAnchorBlock}: glowstone charges it to 4; using a charged one where anchors don't work blows it up, and
 * where they work asks the app to set the spawn ({@link RespawnAnchorSpawnEvent}).
 */
@ApiStatus.Internal
public final class RespawnAnchors {

    private RespawnAnchors() {}

    private static final int BLOCK_MAX_CHARGE = 4;

    public static void install(EventNode<? super PlayerEvent> node, Vri system) {
        node.addListener(PlayerBlockInteractEvent.class, e -> onInteract(e, system));
    }

    private static void onInteract(PlayerBlockInteractEvent e, Vri system) {
        Block anchor = e.getBlock();
        if (!anchor.compare(Block.RESPAWN_ANCHOR)) return;
        Player p = e.getPlayer();
        VriConfig cfg = system.configFor(p);
        if (!VriConfig.on(cfg.respawnAnchors, p)) return;
        RespawnAnchorRules rules = FieldValue.resolve(cfg.respawnAnchorRules, new VriConfig.VriContext(p), RespawnAnchorRules.VANILLA);
        int max = Math.min(rules.maxCharge(), BLOCK_MAX_CHARGE);
        MechanicsWorld world = MechanicsWorld.of(p);
        Point pos = e.getBlockPosition();
        Point center = new Vec(pos.blockX() + 0.5, pos.blockY() + 0.5, pos.blockZ() + 0.5);
        int charge = Integer.parseInt(anchor.getProperty("charges"));
        if (rules.charger().test(p.getItemInHand(e.getHand())) && charge < max) {
            world.setBlock(pos, anchor.withProperty("charges", String.valueOf(charge + 1)));
            FxContext.at(world, center, p).sound(SoundEvent.BLOCK_RESPAWN_ANCHOR_CHARGE, Sound.Source.BLOCK, 1f, 1f);
            HeldItems.consumeOne(p, e.getHand());
            e.setBlockingItemUse(true);
            return;
        }
        // the off hand's glowstone gets its turn
        if (e.getHand() == PlayerHand.MAIN && charge < max && rules.charger().test(p.getItemInHand(PlayerHand.OFF))) return;
        if (charge == 0) return;
        if (rules.works().test(world)) {
            RespawnAnchorSpawnEvent spawn = new RespawnAnchorSpawnEvent(p, world, pos, charge);
            EventDispatcher.call(spawn);
            if (!spawn.isCancelled()) FxContext.at(world, center, p).sound(SoundEvent.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, Sound.Source.BLOCK, 1f, 1f);
            e.setBlockingItemUse(true);
            return;
        }
        ExplosionSystem explosion = system.polyp().module(ExplosionSystem.class);
        if (explosion == null) return;
        world.setBlock(pos, Block.AIR);
        // sourceless, as vanilla's badRespawnPointExplosion
        explosion.explode(world, center, rules.power(), null, null, rules.blast());
        e.setBlockingItemUse(true);
    }
}
