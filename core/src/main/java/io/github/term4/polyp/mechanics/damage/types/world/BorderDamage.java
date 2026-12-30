package io.github.term4.polyp.mechanics.damage.types.world;

import io.github.term4.polyp.mechanics.damage.DamageConfigResolver.DamageContext;
import io.github.term4.polyp.mechanics.damage.DamageProducers;
import io.github.term4.polyp.mechanics.damage.DamageSnapshot;
import io.github.term4.polyp.mechanics.damage.DamageSystem;
import io.github.term4.polyp.mechanics.damage.EnvironmentalDamageType;
import io.github.term4.polyp.mechanics.damage.types.VanillaTypes;
import io.github.term4.polyp.mechanics.damage.types.breathing.SuffocationDamage;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.WorldBorder;

import java.util.function.Function;

/** A player past the world border ({@code minecraft:outside_border}): the blocks past it ride {@code detail} as a {@code Double}. */
public final class BorderDamage extends EnvironmentalDamageType {

    public static final Key KEY = Key.key("minecraft:outside_border");
    public static final BorderDamage INSTANCE = new BorderDamage();

    private BorderDamage() {
        super(KEY, "World border", VanillaTypes.OUTSIDE_BORDER);
    }

    /** Nothing within {@code safeZone} blocks of the border, then {@code perBlock} for each block past that, at least 1. */
    public static Function<DamageContext, Double> perBlock(double safeZone, double perBlock) {
        return ctx -> {
            Double past = ctx.detail(Double.class);
            return past == null || past <= safeZone ? 0.0 : Math.max(1, Math.floor((past - safeZone) * perBlock));
        };
    }

    @Override
    public void tick(Entity entity, DamageSystem sys) {
        if (!(entity instanceof Player player) || player.getInstance() == null) return;
        WorldBorder border = MechanicsWorld.of(player).worldBorder();
        Pos at = player.getPosition();
        if (border.inBounds(at, player.getBoundingBox()) || SuffocationDamage.inWall(player)) return;
        double past = Math.max(Math.abs(at.x() - border.centerX()), Math.abs(at.z() - border.centerZ())) - border.diameter() / 2;
        DamageProducers.emit(sys, DamageSnapshot.of(player, this).withDetail(past));
    }
}
