package io.github.term4.polyp.mechanics.blocks;

import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import io.github.term4.polyp.tracking.ClientVersion;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Ticks a client needs, worked out from its own formula. */
class DigTimeTest extends HeadlessServerTest {

    private FakePlayer fp;

    @BeforeEach
    void connect() {
        Instance inst = flatInstance(null);
        fp = FakePlayer.connect(inst, new Pos(0.5, 64, 0.5), "DigTime");
        fp.player.refreshOnGround(true);
    }

    @AfterEach
    void leave() { fp.player.remove(); }

    private int ticks(Block block, Material tool) { return ticks(block, ItemStack.of(tool)); }

    private int ticks(Block block, ItemStack tool) {
        fp.player.setItemInMainHand(tool);
        return DigTime.ticks(block, fp.player);
    }

    private void legacy() { polyp.clientInfo().setProtocol(fp.player, ClientVersion.LEGACY_PROTOCOL_MAX); }

    @Test
    void aToolTooWeakStillDigsFaster() {
        assertEquals(417, ticks(Block.OBSIDIAN, Material.GOLDEN_PICKAXE));
        assertEquals(834, ticks(Block.OBSIDIAN, Material.IRON_PICKAXE));
        assertEquals(5000, ticks(Block.OBSIDIAN, Material.AIR));
        assertEquals(188, ticks(Block.OBSIDIAN, Material.DIAMOND_PICKAXE));
    }

    @Test
    void legacyNumbers() {
        int door = ticks(Block.IRON_DOOR, Material.AIR), piston = ticks(Block.PISTON, Material.AIR);
        legacy();
        assertEquals(500, ticks(Block.IRON_DOOR, Material.AIR));
        assertEquals(15, ticks(Block.PISTON, Material.AIR));
        assertEquals(150, door);
        assertEquals(45, piston);
        assertEquals(417, ticks(Block.OBSIDIAN, Material.GOLDEN_PICKAXE));
    }

    @Test
    void ownToolNumbersStand() {
        legacy();
        var tool = Material.WOODEN_PICKAXE.prototype().get(DataComponents.TOOL);
        assertEquals(ticks(Block.STONE, Material.WOODEN_PICKAXE), ticks(Block.STONE, ItemStack.of(Material.STICK).with(DataComponents.TOOL, tool)));
    }

    @Test
    void fatigueByVersion() {
        fp.player.addEffect(new Potion(PotionEffect.MINING_FATIGUE, 2, 200));
        polyp.clientInfo().setProtocol(fp.player, ClientVersion.FATIGUE_POWER_PROTOCOL);
        assertEquals((int) Math.ceil(1 / ((float) Math.pow(0.3, 3) / 0.5f / 30.0)), ticks(Block.DIRT, Material.AIR));
        polyp.clientInfo().setProtocol(fp.player, ClientVersion.FATIGUE_POWER_PROTOCOL - 1);
        assertEquals((int) Math.ceil(1 / (0.0027f / 0.5f / 30.0)), ticks(Block.DIRT, Material.AIR));
    }
}
