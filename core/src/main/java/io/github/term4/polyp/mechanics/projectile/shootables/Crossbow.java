package io.github.term4.polyp.mechanics.projectile.shootables;

import io.github.term4.polyp.api.event.projectile.CrossbowLoadEvent;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.projectile.ProjectileSnapshot;
import io.github.term4.polyp.mechanics.projectile.ProjectileSystem;
import io.github.term4.polyp.mechanics.projectile.entities.FireworkEntity;
import io.github.term4.polyp.mechanics.projectile.entities.ProjectileEntity;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.ArrowEntity;
import io.github.term4.polyp.mechanics.projectile.entities.arrow.TippedArrows;
import io.github.term4.polyp.mechanics.projectile.types.ProjectileType;
import io.github.term4.polyp.util.tick.TickContext;
import io.github.term4.polyp.util.tick.TickPhase;
import io.github.term4.polyp.util.tick.TickSystem;
import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.tag.Tag;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code CrossbowItem}: a held use charges, a full charge loads the ammo into {@code charged_projectiles}, and the
 * next use fires the whole load. The volley rides the projectile system, so each round is its ammo's own type.
 */
public final class Crossbow implements Shootable {

    // vanilla's intangible_projectile: Minestom can't write that component to a client
    private static final Tag<Boolean> INTANGIBLE = Tag.Boolean("polyp:intangible").defaultValue(false);

    private final CrossbowConfig config;

    public Crossbow(CrossbowConfig config) { this.config = config; }

    @Override
    public void install(@NotNull EventNode<@NotNull Event> node, @NotNull ProjectileSystem system) {
        node.addListener(PlayerUseItemEvent.class, e -> onUse(e, system));
        system.onUninstall(TickSystem.register(TickPhase.DEFAULT, ctx -> tick(ctx, system))::cancel);
    }

    private void onUse(PlayerUseItemEvent e, ProjectileSystem system) {
        ItemStack crossbow = e.getItemStack();
        if (crossbow.material() != Material.CROSSBOW) return;
        Player p = e.getPlayer();
        List<ItemStack> load = crossbow.get(DataComponents.CHARGED_PROJECTILES, List.of());
        if (!load.isEmpty()) {
            e.setItemUseTime(0);
            fire(p, e.getHand(), crossbow, load, system);
        } else if (p.getGameMode() != GameMode.CREATIVE && findAmmo(p, system) == null) {
            e.setItemUseTime(0);
        }
    }

    private @Nullable Ammo.Found findAmmo(Player p, ProjectileSystem system) {
        return Ammo.find(p, stack -> config.heldAmmo().test(stack) && armed(stack, p, system),
                stack -> config.storedAmmo().test(stack) && armed(stack, p, system));
    }

    private boolean armed(ItemStack stack, Player p, ProjectileSystem system) {
        ProjectileType type = config.ammo().get(stack.material());
        return type != null && system.armed(type.key(), p);
    }

    private void tick(TickContext ctx, ProjectileSystem system) {
        for (Player p : ctx.world().players()) {
            if (!ctx.owns(p) || !p.isUsingItem()) continue;
            PlayerHand hand = p.getItemUseHand();
            if (hand == null) continue;
            ItemStack crossbow = p.getItemInHand(hand);
            if (crossbow.material() != Material.CROSSBOW || crossbow.has(DataComponents.CHARGED_PROJECTILES)
                    && !crossbow.get(DataComponents.CHARGED_PROJECTILES, List.of()).isEmpty()) continue;
            if (!system.carries(p, this)) continue;
            charge(p, hand, crossbow, (int) p.getCurrentItemUseTime(), system);
        }
    }

    // CrossbowItem.onUseTick: the stage sounds play as the charge crosses 20% and 50%
    private void charge(Player p, PlayerHand hand, ItemStack crossbow, int held, ProjectileSystem system) {
        float full = Math.max(1, config.chargeTicks().applyAsInt(crossbow));
        float before = (held - 1) / full, now = held / full;
        CrossbowConfig.Sounds sounds = config.sounds().apply(crossbow);
        if (before < 0.2f && now >= 0.2f) playStage(system, p, Fx.CROSSBOW_LOADING, sounds.start());
        if (before < 0.5f && now >= 0.5f) playStage(system, p, Fx.CROSSBOW_LOADING, sounds.mid());
        if (now >= 1f && load(p, hand, crossbow, system)) playStage(system, p, Fx.CROSSBOW_LOADED, sounds.end());
    }

    private static void playStage(ProjectileSystem system, Player p, Key fx, @Nullable SoundEvent sound) {
        if (sound != null) Fx.play(system.services(), fx, FxContext.of(p).withDetail(sound));
    }

    // ProjectileWeaponItem.draw: the first round is the real ammo, the extras free copies a pickup can't take
    boolean load(Player p, PlayerHand hand, ItemStack crossbow, ProjectileSystem system) {
        boolean creative = p.getGameMode() == GameMode.CREATIVE;
        Ammo.Found found = findAmmo(p, system);
        ItemStack ammo = found != null ? found.stack() : creative ? ItemStack.of(Material.ARROW) : null;
        if (ammo == null) return false;
        int count = Math.max(1, config.projectiles().applyAsInt(crossbow));
        List<ItemStack> load = new ArrayList<>(count);
        load.add(creative ? intangible(ammo) : ammo.withAmount(1));
        for (int i = 1; i < count; i++) load.add(intangible(ammo));
        CrossbowLoadEvent event = new CrossbowLoadEvent(p, hand, crossbow, load, !creative && found != null);
        EventDispatcher.call(event);
        if (event.isCancelled() || load.isEmpty()) return false;
        if (event.consume() && found != null) found.consume(p, 1);
        p.setItemInHand(hand, crossbow.with(DataComponents.CHARGED_PROJECTILES, List.copyOf(load)));
        return true;
    }

    private static ItemStack intangible(ItemStack ammo) {
        return ammo.withAmount(1).withTag(INTANGIBLE, true);
    }

    // ProjectileWeaponItem.shoot: the center shot, then alternating sides
    void fire(Player p, PlayerHand hand, ItemStack crossbow, List<ItemStack> load, ProjectileSystem system) {
        p.setItemInHand(hand, crossbow.without(DataComponents.CHARGED_PROJECTILES));
        float maxAngle = (float) config.spread().applyAsDouble(crossbow);
        float step = load.size() == 1 ? 0f : 2f * maxAngle / (load.size() - 1);
        float offset = (load.size() - 1) % 2 * step / 2f;
        double speed = config.speed().applyAsDouble(load);
        float direction = 1f;
        for (int i = 0; i < load.size(); i++) {
            ItemStack round = load.get(i);
            float angle = offset + direction * ((i + 1) / 2) * step;
            direction = -direction;
            ProjectileType type = config.ammo().get(round.material());
            if (type == null || !system.armed(type.key(), p)) continue;
            shoot(p, hand, crossbow, round, type, angle, speed, i, system);
            if (p.getItemInHand(hand).isAir()) break;
        }
    }

    private void shoot(Player p, PlayerHand hand, ItemStack crossbow, ItemStack round, ProjectileType type, float angle,
                       double speed, int index, ProjectileSystem system) {
        ProjectileSnapshot probe = ProjectileSnapshot.of(p, type).withItem(crossbow).withAimTurn(angle);
        double base = system.resolveFlight(probe).speed();
        ProjectileEntity proj = system.launch(probe.withPower(base > 0 ? speed / base : 1.0));
        if (proj == null) return;
        if (proj instanceof ArrowEntity arrow) {
            arrow.setCritical(config.crits().test(p));
            arrow.setPierceLevel(config.pierce().applyAsInt(crossbow));
            boolean intangible = round.getTag(INTANGIBLE);
            arrow.setPickup(intangible ? ArrowEntity.Pickup.CREATIVE_ONLY : ArrowEntity.Pickup.ALLOWED);
            arrow.setPickupItem(round.withTag(INTANGIBLE, null));
            arrow.setGroundSound(Fx.CROSSBOW_HIT);
            TippedArrows.apply(arrow, round);
        }
        if (proj instanceof FireworkEntity rocket) rocket.setRocket(round);
        system.wearLauncher(p, hand, probe);
        Fx.play(system.services(), Fx.CROSSBOW_SHOOT, FxContext.of(p).withDetail(index));
        system.firstStep(proj);
    }
}
