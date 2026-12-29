package io.github.term4.polyp.mechanics.experience;

/** An item enchant that spends picked-up experience on the item's durability (Mending). */
public interface XpRepair {

    /** Durability that {@code xp} points buy at {@code level}. */
    int durability(int xp, int level);
}
