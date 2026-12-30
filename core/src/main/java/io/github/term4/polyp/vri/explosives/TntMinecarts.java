package io.github.term4.polyp.vri.explosives;

import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.entity.TntMinecart;
import io.github.term4.polyp.mechanics.mobs.path.Blocks;
import io.github.term4.polyp.util.HeldItems;
import io.github.term4.polyp.world.MechanicsWorld;
import io.github.term4.polyp.vri.Vri;
import io.github.term4.polyp.vri.VriConfig;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerBlockInteractEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.jetbrains.annotations.ApiStatus;

@ApiStatus.Internal
public final class TntMinecarts {

    private TntMinecarts() {}

    public static void install(EventNode<? super PlayerEvent> node, Vri system) {
        node.addListener(PlayerBlockInteractEvent.class, e -> onInteract(e, system));
    }

    private static void onInteract(PlayerBlockInteractEvent e, Vri system) {
        Player p = e.getPlayer();
        ItemStack held = p.getItemInHand(e.getHand());
        if (held.material() != Material.TNT_MINECART || !Blocks.rail(e.getBlock())) return;
        VriConfig cfg = system.configFor(p);
        if (!VriConfig.on(cfg.tntMinecarts, p)) return;
        TntMinecart.Rules rules = FieldValue.resolve(cfg.tntMinecartRules, new VriConfig.VriContext(p), TntMinecart.MODERN);
        TntMinecart.place(MechanicsWorld.of(p), e.getBlockPosition(), rules, held.get(DataComponents.CUSTOM_NAME));
        HeldItems.useSwing(p, e.getHand());
        HeldItems.consumeOne(p, e.getHand());
        e.setBlockingItemUse(true);
    }
}
