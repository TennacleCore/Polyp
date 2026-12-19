package io.github.term4.polyp.platform.compatibility;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.platform.compatibility.CompatConfig.SprintGate;
import io.github.term4.polyp.platform.player.PolypPlayer;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.entity.EntityPose;
import net.minestom.server.entity.GameMode;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.EventNode;
import net.minestom.server.entity.Player;
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent;
import net.minestom.server.event.player.PlayerTickEvent;
import net.minestom.server.event.trait.PlayerEvent;
import net.minestom.server.network.packet.server.play.EntityEffectPacket;
import net.minestom.server.network.packet.server.play.RemoveEntityEffectPacket;
import net.minestom.server.network.packet.server.play.UpdateHealthPacket;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Drives {@code CompatConfig.suppressSprint} and {@code suppressSwim}: one of the client's two wire-drivable sprint
 * gates is held shut, always for the first and while the water is deep enough for the swim pose for the second;
 * released the moment neither wants it. Where water may not be swim in ({@link SwimZones}, else the profile), a
 * 26.4+ client takes the swimmable tag instead and an Animatium client its native switch. {@code FOOD} rides the {@code PolypPlayer} outgoing clamp (any server
 * food update stays clamped while held); {@code BLINDNESS} refreshes a hidden effect every tick
 * ({@code blindnessGateTicks} long - the default stays above the 20-tick fog saturation knee so the fog factor
 * can't sawtooth). All state lives on {@link CompatState}, so disconnect/relog cleanup is free. Installed once;
 * inert unless configured.
 */
public final class CompatSprint {

    private CompatSprint() {}

    public static void install(Polyp polyp) {
        EventNode<@NotNull PlayerEvent> node = EventNode.type("polyp:compat-sprint", EventFilter.PLAYER);
        node.addListener(PlayerTickEvent.class, e -> {
            if (e.getPlayer() instanceof PolypPlayer op) tick(op);
        });
        // a configuration re-sends the server's own tags
        node.addListener(AsyncPlayerConfigurationEvent.class, e -> {
            if (e.getPlayer() instanceof PolypPlayer op) op.compat().setSwimmableSent(true);
        });
        polyp.install(node);
    }

    /** No swimming at {@code player}: the smallest {@link SwimZones} zone holding them, else {@code profileForbids}. */
    public static boolean swimForbidden(@NotNull Player player, boolean profileForbids) {
        if (player.getInstance() == null) return profileForbids;
        Boolean zone = SwimZones.at(MechanicsWorld.viewed(player), player.getPosition());
        return zone != null ? !zone : profileForbids;
    }

    static void tick(@NotNull PolypPlayer player) {
        CompatState compat = player.compat();
        boolean exempt = exempt(player);
        boolean forbidden = swimForbidden(player, compat.profileForbidsSwim());
        if (forbidden != compat.swimForbidden()) {
            compat.setSwimForbidden(forbidden);
            if (compat.isAnimatiumClient()) CompatAnimatium.applyFeatures(Polyp.getInstance(), player);
        }
        // creative too: mayfly slips the gates, not the tag. Dead or between worlds it holds, so a death sends nothing
        if (!player.isDead() && player.getInstance() != null) syncTag(player, compat, forbidden);
        forbidden &= !exempt;
        boolean deep = forbidden && ClientEye.swimDepth(player, MechanicsWorld.viewed(player));
        SprintGate swim = deep ? compat.swimLever() : null;
        SprintGate always = exempt ? null : compat.suppressSprint();
        SprintGate want = always != null ? always : swim;
        // every client: a pose slipped in before its lever landed
        compat.setSwimGated(deep);
        SprintGate active = compat.sprintGate();
        if (want != active) {
            compat.setSprintGate(want); // before the sends: the food clamp keys off it
            if (active == SprintGate.BLINDNESS && !player.hasEffect(PotionEffect.BLINDNESS)) {
                player.sendPacket(new RemoveEntityEffectPacket(player.getEntityId(), PotionEffect.BLINDNESS));
            }
            if (active == SprintGate.FOOD || want == SprintGate.FOOD) resendFood(player);
        }
        // a real blindness effect already gates sprint; riding it also keeps its client duration honest
        if (want == SprintGate.BLINDNESS && !player.hasEffect(PotionEffect.BLINDNESS)) {
            player.sendPacket(new EntityEffectPacket(player.getEntityId(),
                    new Potion(PotionEffect.BLINDNESS, 0, compat.blindnessGateTicks(), Potion.AMBIENT_FLAG)));
        }
        // a lever takes a round trip; a pose slipped in before it landed is forced back (isPoseDisabled covers later ones)
        if (deep && player.getPose() == EntityPose.SWIMMING) player.setPose(EntityPose.STANDING);
    }

    private static void syncTag(PolypPlayer player, CompatState compat, boolean forbidden) {
        boolean swimmable = !(forbidden && compat.usesSwimTag());
        if (swimmable == compat.swimmableSent()) return;
        compat.setSwimmableSent(swimmable);
        player.sendPacket(SwimTag.packet(swimmable));
    }

    // mayfly bypasses the client's food gate anyway, and fogging a builder helps no one
    private static boolean exempt(PolypPlayer player) {
        if (player.isDead() || player.getInstance() == null) return true;
        GameMode gm = player.getGameMode();
        return gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR;
    }

    /** Through {@code sendPacket}, so the clamp applies exactly when a gate is held. */
    private static void resendFood(PolypPlayer player) {
        player.sendPacket(new UpdateHealthPacket(player.getHealth(), player.getFood(), player.getFoodSaturation()));
    }
}
