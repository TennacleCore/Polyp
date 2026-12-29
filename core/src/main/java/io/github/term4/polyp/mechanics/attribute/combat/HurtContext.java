package io.github.term4.polyp.mechanics.attribute.combat;

import io.github.term4.polyp.Services;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.item.ItemStack;

/** {@code item} is the piece in {@code slot} carrying the enchant at {@code level}. */
public record HurtContext(LivingEntity victim, Entity attacker, int level, ItemStack item, EquipmentSlot slot,
                          Services services) {}
