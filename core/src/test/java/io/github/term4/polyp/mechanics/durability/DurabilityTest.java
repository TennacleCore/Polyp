package io.github.term4.polyp.mechanics.durability;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.api.event.item.ItemBreakEvent;
import io.github.term4.polyp.mechanics.durability.DurabilityConfig.DurabilityContext;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.attribute.catalog.enchant.Unbreaking;
import io.github.term4.polyp.presets.vanilla18.Durability;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.EventListener;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DurabilityTest extends HeadlessServerTest {

    private static DurabilitySystem durability;

    @BeforeAll
    static void installDurability() {
        durability = DurabilitySystem.install(polyp, Durability.config());
    }

    private static ItemStack worn(Material m, int damage) {
        return ItemStack.of(m).with(DataComponents.DAMAGE, damage);
    }

    private static int damageOf(ItemStack item) {
        return item.get(DataComponents.DAMAGE, 0);
    }

    private static DurabilityContext ctx(ItemStack item) {
        return new DurabilityContext(null, item, EquipmentSlot.MAIN_HAND, null, 0, null);
    }

    @Test
    void breaksByEra() {
        LivingEntity z = zombie(new Pos(600.5, 65, 100.5));
        AtomicInteger breaks = new AtomicInteger();
        var listener = EventListener.of(ItemBreakEvent.class, e -> breaks.incrementAndGet());
        MinecraftServer.getGlobalEventHandler().addListener(listener);
        try {
            z.setItemInMainHand(worn(Material.DIAMOND_SWORD, 1560));
            durability.damage(z, EquipmentSlot.MAIN_HAND, 1);
            assertEquals(1561, damageOf(z.getItemInMainHand()), "1.8 keeps it at its max");
            durability.damage(z, EquipmentSlot.MAIN_HAND, 1);
            assertTrue(z.getItemInMainHand().isAir());
            assertEquals(1, breaks.get());

            var modern = flatInstance(MechanicsProfile.builder()
                    .set(MechanicsKeys.DURABILITY, io.github.term4.polyp.presets.vanilla.Durability.config()).build());
            LivingEntity m = zombie(new Pos(0.5, 65, 0.5));
            m.setInstance(modern, new Pos(0.5, 65, 0.5)).join();
            m.setItemInMainHand(worn(Material.DIAMOND_SWORD, 1560));
            durability.damage(m, EquipmentSlot.MAIN_HAND, 1);
            assertTrue(m.getItemInMainHand().isAir(), "modern breaks at its max");
            m.remove();
        } finally {
            MinecraftServer.getGlobalEventHandler().removeListener(listener);
            z.remove();
        }
    }

    @Test
    void attackWearByEra() {
        assertEquals(1, Wear.legacyWeapon(ctx(ItemStack.of(Material.IRON_SWORD))));
        assertEquals(2, Wear.legacyWeapon(ctx(ItemStack.of(Material.IRON_PICKAXE))));
        assertEquals(0, Wear.legacyWeapon(ctx(ItemStack.of(Material.IRON_HOE))));
        assertEquals(1, Wear.weaponComponent(ctx(ItemStack.of(Material.IRON_SWORD))));
        assertEquals(2, Wear.weaponComponent(ctx(ItemStack.of(Material.IRON_AXE))));
    }

    @Test
    void unbreakingOdds() {
        assertEquals(0.75, Wear.unbreaking(ctx(enchanted(Material.IRON_SWORD, Unbreaking.KEY, 3))), 1e-9);
        assertEquals(0.3, Wear.unbreaking(ctx(enchanted(Material.IRON_CHESTPLATE, Unbreaking.KEY, 3))), 1e-9);
    }

    @Test
    void armorWearsOnPlayers() {
        Player p = FakePlayer.connect(instance, new Pos(610.5, 65, 100.5), "WearArmor").player;
        LivingEntity z = zombie(new Pos(614.5, 65, 100.5));
        try {
            p.setGameMode(GameMode.SURVIVAL);
            p.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.IRON_CHESTPLATE));
            p.setEquipment(EquipmentSlot.HELMET, ItemStack.of(Material.CARVED_PUMPKIN));
            durability.armor(p, 10f, null);
            assertEquals(2, damageOf(p.getEquipment(EquipmentSlot.CHESTPLATE)));
            durability.armor(p, 1f, null);
            assertEquals(3, damageOf(p.getEquipment(EquipmentSlot.CHESTPLATE)), "never under one");
            z.setEquipment(EquipmentSlot.CHESTPLATE, ItemStack.of(Material.IRON_CHESTPLATE));
            durability.armor(z, 10f, null);
            assertEquals(0, damageOf(z.getEquipment(EquipmentSlot.CHESTPLATE)), "a mob's armor never wears");
        } finally {
            p.remove();
            z.remove();
        }
    }

    @Test
    void toolsWearOnBlocks() {
        Player p = FakePlayer.connect(instance, new Pos(620.5, 65, 100.5), "WearTools").player;
        try {
            p.setGameMode(GameMode.SURVIVAL);
            p.setItemInMainHand(ItemStack.of(Material.IRON_PICKAXE));
            durability.blockBroken(p, Block.STONE);
            assertEquals(1, damageOf(p.getItemInMainHand()));
            durability.blockBroken(p, Block.TORCH);
            assertEquals(1, damageOf(p.getItemInMainHand()), "hardness 0");
            p.setItemInMainHand(ItemStack.of(Material.IRON_SWORD));
            durability.blockBroken(p, Block.STONE);
            assertEquals(2, damageOf(p.getItemInMainHand()));
            p.setGameMode(GameMode.CREATIVE);
            durability.blockBroken(p, Block.STONE);
            assertEquals(2, damageOf(p.getItemInMainHand()), "creative never wears");
        } finally {
            p.remove();
        }
    }

    @Test
    void lastPointKept() {
        LivingEntity z = zombie(new Pos(630.5, 65, 100.5));
        try {
            z.setItemInMainHand(worn(Material.TRIDENT, 248));
            assertTrue(!durability.nextWillBreak(z, z.getItemInMainHand()), "1.8 breaks past its max of 250");
            durability.damageWithoutBreaking(z, EquipmentSlot.MAIN_HAND, 5);
            assertEquals(250, damageOf(z.getItemInMainHand()));
            assertTrue(durability.nextWillBreak(z, z.getItemInMainHand()));
        } finally {
            z.remove();
        }
    }
}
