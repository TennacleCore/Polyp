package io.github.term4.polyp.mechanics.experience;

/**
 * How a dropped orb moves.
 *
 * @param aim the share of a player's eye height it flies at
 * @param bounce the share of its fall speed a landing gives back
 * @param merges equal orbs next to each other become one
 * @param floats rises in water instead of sinking
 * @param directed a broken bottle's orbs fly off the face it hit
 */
public record Orbs(double aim, double bounce, boolean merges, boolean floats, boolean directed) {

    public static final Orbs VANILLA_1_8 = new Orbs(1.0, 0.0, false, false, false);
    public static final Orbs MODERN = new Orbs(0.5, 0.4, true, true, true);
}
