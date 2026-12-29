package io.github.term4.polyp.loot.vanilla;

import io.github.term4.polyp.item.Enchants;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.registry.RegistryKey;
import org.jetbrains.annotations.Nullable;

/** Enchantment reads and writes the loot functions share. */
final class Levels {

    private Levels() {}

    // EnchantmentHelper.getEnchantmentLevel(holder, entity): the best level among the enchant's own slots
    static int of(@Nullable Entity entity, Key enchant) {
        if (!(entity instanceof LivingEntity living)) return 0;
        Enchantment def = MinecraftServer.getEnchantmentRegistry().get(RegistryKey.<Enchantment>of(enchant));
        int best = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (def != null && def.slots().stream().noneMatch(group -> group.contains(slot))) continue;
            best = Math.max(best, Enchants.level(living.getEquipment(slot), enchant));
        }
        return best;
    }

    /** Level 0 removes it; an enchanted book takes it as stored. */
    static ItemStack set(ItemStack stack, Key enchant, int level) {
        var component = stack.material() == Material.ENCHANTED_BOOK ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        EnchantmentList list = stack.get(component, EnchantmentList.EMPTY);
        RegistryKey<Enchantment> key = RegistryKey.of(enchant);
        return stack.with(component, level <= 0 ? list.remove(key) : list.with(key, level));
    }

    static int get(ItemStack stack, Key enchant) {
        var component = stack.material() == Material.ENCHANTED_BOOK ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        return stack.get(component, EnchantmentList.EMPTY).level(RegistryKey.of(enchant));
    }

    /** A book's components carried onto an enchanted book ({@code transmuteCopy}). */
    static ItemStack unbook(ItemStack stack) {
        return stack.material() == Material.BOOK ? stack.withMaterial(Material.ENCHANTED_BOOK) : stack;
    }
}
