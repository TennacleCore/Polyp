package io.github.term4.polyp.vri;

/**
 * {@code LivingEntity.createItemStackToDrop}, a hand drop: {@code look * speed}, then {@code lift} up, a random
 * sideways nudge up to {@code scatter} and a vertical one within {@code wobble}.
 */
public record TossRules(double speed, double lift, double scatter, double wobble, int pickupDelay) {

    public static final TossRules VANILLA = new TossRules(0.3, 0.1, 0.02, 0.1, 40);
}
