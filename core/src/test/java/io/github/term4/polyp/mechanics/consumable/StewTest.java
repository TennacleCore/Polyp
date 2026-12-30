package io.github.term4.polyp.mechanics.consumable;

import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.mechanics.hunger.HungerSystem;
import io.github.term4.polyp.presets.vanilla.Vanilla;
import io.github.term4.polyp.presets.vanilla18.Vanilla18;
import io.github.term4.polyp.testsupport.FakePlayer;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventDispatcher;
import net.minestom.server.event.item.PlayerFinishItemUseEvent;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.SuspiciousStewEffects;
import net.minestom.server.potion.PotionEffect;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StewTest extends HeadlessServerTest {

    private static int names;

    @BeforeAll
    static void install() {
        ConsumableSystem.install(polyp);
        HungerSystem.install(polyp);
    }

    private static Player eater(MechanicsProfile preset, ItemStack stew, int food) {
        Player p = FakePlayer.connect(flatInstance(preset), new Pos(8.5, 64, 8.5), "Stew" + names++).player;
        p.setFood(food);
        p.setFoodSaturation(0);
        p.setItemInMainHand(stew);
        return p;
    }

    private static Player eat(MechanicsProfile preset, ItemStack stew, int food) {
        Player p = eater(preset, stew, food);
        EventDispatcher.call(new PlayerUseItemEvent(p, PlayerHand.MAIN, stew, 32));
        EventDispatcher.call(new PlayerFinishItemUseEvent(p, PlayerHand.MAIN, stew, 32L));
        return p;
    }

    @Test
    void suspiciousStewEffects() {
        ItemStack stew = ItemStack.of(Material.SUSPICIOUS_STEW).with(DataComponents.SUSPICIOUS_STEW_EFFECTS,
                new SuspiciousStewEffects(new SuspiciousStewEffects.Effect(PotionEffect.BLINDNESS, 140)));
        Player p = eat(Vanilla.profile(), stew, 20);
        assertTrue(p.hasEffect(PotionEffect.BLINDNESS), "edible on a full bar");
        assertEquals(0, p.getEffectLevel(PotionEffect.BLINDNESS));
        assertEquals(Material.BOWL, p.getItemInMainHand().material());
        assertEquals(16, eat(Vanilla.profile(), stew, 10).getFood());
    }

    @Test
    void legacySoups() {
        Player mushroom = eat(Vanilla18.profile(), ItemStack.of(Material.MUSHROOM_STEW), 10);
        assertEquals(16, mushroom.getFood());
        assertEquals(7.2f, mushroom.getFoodSaturation(), 1e-4);
        assertEquals(Material.BOWL, mushroom.getItemInMainHand().material());
        assertEquals(20, eat(Vanilla18.profile(), ItemStack.of(Material.RABBIT_STEW), 10).getFood());
    }

    @Test
    void legacySoupRefusals() {
        ItemStack soup = ItemStack.of(Material.MUSHROOM_STEW);
        Player full = eater(Vanilla18.profile(), soup, 20);
        Player creative = eater(Vanilla18.profile(), soup, 10);
        creative.setGameMode(GameMode.CREATIVE);
        for (Player p : new Player[]{full, creative}) {
            var use = new PlayerUseItemEvent(p, PlayerHand.MAIN, soup, 32);
            EventDispatcher.call(use);
            assertEquals(0, use.getItemUseTime());
        }
    }
}
