package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.tracking.ClientFact;
import io.github.term4.polyp.tracking.ClientVersion;
import io.github.term4.polyp.util.LegacyMining;
import io.github.term4.polyp.util.LegacyMining.Numbers;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.attribute.Attribute;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.potion.PotionEffect;
import org.jetbrains.annotations.NotNull;

/**
 * How long a dig takes on the miner's own client. Not Minestom's {@code BlockBreakCalculation}: that forgets the tool's
 * speed on a block it cannot harvest, so a gold pickaxe on obsidian takes 5000 ticks and not 417.
 */
public final class DigTime {

    public static final int UNBREAKABLE = -1;

    private DigTime() {}

    /** Ticks from the start to the break; 0 at once, {@link #UNBREAKABLE} never. */
    public static int ticks(@NotNull Block block, @NotNull Player player) {
        if (player.getGameMode() == GameMode.CREATIVE) return 0;
        Numbers dig = numbers(block, player);
        if (dig.hardness() < 0) return UNBREAKABLE;
        float speed = speed(dig.speed(), player);
        if (dig.hardness() == 0) return 0;
        if (speed <= 0) return UNBREAKABLE;
        double step = speed / dig.hardness() / (dig.harvests() ? 30.0 : 100.0);
        return step >= 1 ? 0 : (int) Math.ceil(1 / step - 1e-3); // a whole number of ticks, whatever the floats make of it
    }

    private static Numbers numbers(Block block, Player player) {
        ItemStack held = player.getItemInMainHand();
        if (Polyp.getInstance().clientInfo().has(player, ClientFact.LEGACY_MINING)) {
            Numbers legacy = LegacyMining.of(block, held);
            if (legacy != null) return legacy;
        }
        var tool = held.get(DataComponents.TOOL);
        if (tool == null) return new Numbers(block.hardness(), 1, !block.requiresTool());
        var blocks = player.getInstance().registries().blocks();
        return new Numbers(block.hardness(), tool.getSpeed(block.registryKey(), blocks),
                !block.requiresTool() || tool.isCorrectForDrops(block.registryKey(), blocks));
    }

    private static float speed(float speed, Player player) {
        if (speed > 1) speed += (float) player.getAttributeValue(Attribute.MINING_EFFICIENCY);
        int haste = Math.max(player.getEffectLevel(PotionEffect.HASTE), player.getEffectLevel(PotionEffect.CONDUIT_POWER));
        if (haste >= 0) speed *= 1 + (haste + 1) * 0.2f;
        int fatigue = player.getEffectLevel(PotionEffect.MINING_FATIGUE);
        if (fatigue >= 0) speed *= fatigue(fatigue, player);
        speed *= (float) player.getAttributeValue(Attribute.BLOCK_BREAK_SPEED);
        if (eyeInWater(player)) speed *= (float) player.getAttributeValue(Attribute.SUBMERGED_MINING_SPEED);
        return player.isOnGround() ? speed : speed / 5;
    }

    private static float fatigue(int level, Player player) {
        var client = Polyp.getInstance().clientInfo();
        if (level >= 2 && client.protocolOrAssumed(player) >= ClientVersion.FATIGUE_POWER_PROTOCOL && !client.has(player, ClientFact.LEGACY_MINING))
            return (float) Math.pow(0.3, level + 1);
        return switch (level) {
            case 0 -> 0.3f;
            case 1 -> 0.09f;
            case 2 -> 0.0027f;
            default -> 8.1E-4f;
        };
    }

    private static boolean eyeInWater(Player player) {
        Block eye = MechanicsWorld.viewed(player).getBlock(player.getPosition().add(0, player.getEyeHeight(), 0), Block.Getter.Condition.TYPE);
        return eye != null && eye.compare(Block.WATER);
    }
}
