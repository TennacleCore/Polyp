package io.github.term4.polyp.mechanics.durability;

import java.util.concurrent.ThreadLocalRandom;
import io.github.term4.polyp.item.Enchants;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Unbreaking;
import io.github.term4.polyp.mechanics.attribute.defense.ProtectionCategory;
import io.github.term4.polyp.mechanics.durability.DurabilityConfig.DurabilityContext;
import net.kyori.adventure.key.Key;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.Equippable;
import net.minestom.server.item.component.Tool;
import net.minestom.server.item.component.Weapon;
import net.minestom.server.registry.RegistryTag;

/** The rules the durability knobs pick from; a preset may write its own. */
public final class Wear {

    private Wear() {}

    public static boolean notCreative(DurabilityContext ctx) {
        return !(ctx.subject() instanceof Player p && p.getGameMode() == GameMode.CREATIVE);
    }

    /** 1.8 {@code EnchantmentDurability} and modern's {@code remove_binomial}: the same odds, armor's cut to 40%. */
    public static double unbreaking(DurabilityContext ctx) {
        int level = Enchants.level(ctx.item(), Unbreaking.KEY);
        if (level <= 0) return 0;
        double chance = level / (level + 1.0);
        return armor(ctx.item().material()) ? 0.4 * chance : chance;
    }

    public static int weaponComponent(DurabilityContext ctx) {
        Weapon weapon = ctx.item().get(DataComponents.WEAPON);
        return weapon != null ? weapon.itemDamagePerAttack() : 0;
    }

    /** {@code ItemSword.hitEntity} 1, {@code ItemTool.hitEntity} 2; a hoe is a plain item. */
    public static int legacyWeapon(DurabilityContext ctx) {
        Material m = ctx.item().material();
        if (tagged("swords", m)) return 1;
        return tagged("pickaxes", m) || tagged("axes", m) || tagged("shovels", m) ? 2 : 0;
    }

    /** {@code Item.mineBlock}; {@code ShearsItem} skips the hardness check and spares fire. */
    public static int toolComponent(DurabilityContext ctx) {
        Tool tool = ctx.item().get(DataComponents.TOOL);
        Block block = ctx.block();
        if (tool == null || block == null || tool.damagePerBlock() <= 0) return 0;
        if (ctx.item().material() == Material.SHEARS) return tagged(Block.staticRegistry().getTag(Key.key("minecraft:fire")), block) ? 0 : tool.damagePerBlock();
        return block.registry().hardness() != 0 ? tool.damagePerBlock() : 0;
    }

    /** {@code ItemSword} 2 and {@code ItemTool} 1 on a block with hardness; {@code ItemShears} 1 on its own blocks. */
    public static int legacyTool(DurabilityContext ctx) {
        Material m = ctx.item().material();
        Block block = ctx.block();
        if (block == null) return 0;
        if (m == Material.SHEARS) return shearsBlock18(block) ? 1 : 0;
        if (block.registry().hardness() == 0) return 0;
        if (tagged("swords", m)) return 2;
        return tagged("pickaxes", m) || tagged("axes", m) || tagged("shovels", m) ? 1 : 0;
    }

    /** 1.8 {@code EntityLiving.damageEntity}: four to six points per half heart. */
    public static int legacyHelmet(DurabilityContext ctx) {
        return (int) (ctx.damage() * 4 + ThreadLocalRandom.current().nextFloat() * ctx.damage() * 2);
    }

    /** {@code doHurtEquipment}, a player's only in both eras; the piece's {@code damage_resistant} (fire) spares it. */
    public static int armorQuarter(DurabilityContext ctx) {
        if (!(ctx.subject() instanceof Player) || ctx.damage() <= 0) return 0;
        Equippable equippable = ctx.item().get(DataComponents.EQUIPPABLE);
        if (equippable == null || !equippable.damageOnHurt()) return 0;
        if (ctx.item().has(DataComponents.DAMAGE_RESISTANT) && ctx.damageType() != null
                && ctx.damageType().protectionCategories().contains(ProtectionCategory.FIRE)) return 0;
        return (int) Math.max(1.0f, ctx.damage() / 4.0f);
    }

    private static boolean shearsBlock18(Block block) {
        return tagged(Block.staticRegistry().getTag(Key.key("minecraft:leaves")), block)
                || tagged(Block.staticRegistry().getTag(Key.key("minecraft:wool")), block)
                || block.compare(Block.COBWEB) || block.compare(Block.SHORT_GRASS) || block.compare(Block.FERN)
                || block.compare(Block.VINE) || block.compare(Block.TRIPWIRE);
    }

    private static boolean armor(Material m) {
        return tagged("enchantable/armor", m);
    }

    private static boolean tagged(String tag, Material m) {
        RegistryTag<Material> t = Material.staticRegistry().getTag(Key.key("minecraft:" + tag));
        return t != null && t.contains(m);
    }

    private static boolean tagged(RegistryTag<Block> tag, Block block) {
        return tag != null && tag.contains(block);
    }
}
