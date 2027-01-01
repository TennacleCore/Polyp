package io.github.term4.polyp.platform.compatibility;

import net.minestom.server.entity.EntityPose;

/**
 * Cross-version compatibility presets that make a modern (26.1) client behave like 1.8. General - not tied to any
 * mechanics preset, usable from anywhere. {@link #config()} is the full 1.8 compat set; {@link #off()} is the inverse
 * (every knob OFF) for toggling back to vanilla 26.1. Applied via {@code MechanicsProfile.compat} (pushed to
 * {@code PolypPlayer} by {@code PlayerConfigApplier}).
 */
public final class Compat18 {

    private Compat18() {}

    public static CompatConfig config() {
        return CompatConfig.builder()
                .disabledPoses(EntityPose.SWIMMING, EntityPose.FALL_FLYING)
                .suppressSwim(CompatConfig.SprintGate.FOOD) // no swimming: 26.4+ take the swimmable tag, older modern clients this sprint gate
                .restrictMovement(true)
                .legacyHitbox(true)
                .attackHitboxMargin(0.1f) // 1.8 attack-target box grow (EntityPlayer.attackTargetEntityWithCurrentItem 0.1)
                .disableOffhand(true)
                .disableRecipeBook(true)
                .serverPlaceSound(true)
                .restrictSprintSneak(true)
                .restrictSprintUse(true)
                .restrictSwimSpeed(true)
                .blockPlaceReach(4.5) // 1.8 survival block reach
                .legacyFluids(true)   // our mod: also suppresses the modern swim state
                .disableElytraFlight(true) // glider view strip; natively in our mod
                .oldFlight(true)           // our mod: 1.8 creative/spectator flight (sneak slows horizontal)
                .disableAutoSneak(true)    // our mod: no auto-crouch-to-fit under a low ceiling
                .oldPhysics(true)          // our mod: 1.8 movement, every aspect
                .disableEntityPush(true)   // all clients: the shared no-push collision team; disable if the app runs its own teams
                .oldPlacement(true)        // our mod: no same-tick break+place refill, body checked by 1.8's boxes
                .legacyAttack(true)        // our mod: swing before the attack, Knockback slowdown
                .legacyItemUse(true)       // our mod: a new stack in the hand ends a use, the server's flag does not
                .fullscreenHold(true)      // our mod
                .suppressDropSwing(true)   // our mod
                .suppressEntityUseSwing(true) // our mod
                .legacyInterpolation(true) // our mod
                .oldDrop(true)             // our mod: the item leaves the hand when the server says so
                .legacyCrits(true)         // our mod
                .legacyFireCharge(true)    // our mod
                .oldMining(true)           // our mod
                .disableModernUses(true)   // our mod: no stripping, paths, mud, carving
                .nativeImpactParticles(true) // our mod
                .zeroCounts(true)          // our mod
                .nativeExplosionPush(true) // our mod: gated on the advertised decoder
                .nativeShortVelocity(true) // our mod: gated on the advertised decoder
                .removeAttackCooldown(true) // server-side, any client
                .suppressThrowSwing(true)  // modern only: 1.8 doesn't swing on use
                .fistRayHits(true)         // modern only: attack_range can't ride an empty hand
                .swordBlockingPose(true)   // modern only: blocks_attacks view stamp
                .removeUseCooldowns(true)  // modern only: 1.8 has none - pearls spam-throw
                .build();
    }

    /**
     * The inverse of {@link #config()} - every cross-version knob OFF (vanilla 26.1), for a {@code /compat} toggle.
     * Every boolean is {@code false} and the pose set is empty; the nullable reaches stay null, which is what
     * unmanaged means.
     */
    public static CompatConfig off() {
        return CompatConfig.builder()
                .disabledPoses()
                .restrictMovement(false)
                .setbackMomentum(false)
                .setbackRefusedBreak(false)
                .legacyHitbox(false)
                .disableOffhand(false)
                .disableRecipeBook(false)
                .serverPlaceSound(false)
                .restrictSprintSneak(false)
                .restrictSprintUse(false)
                .resetSprintOnSpawn(false)
                .restrictSwimSpeed(false)
                .swimTag(true) // the lightest lever, for a zone that forbids swimming
                .legacyFluids(false)
                .disableElytraFlight(false)
                .oldFlight(false)
                .leftClickItemUsage(false)
                .miningItemUsage(false)
                .removeMissPenalty(false)
                .disableAutoSneak(false)
                .oldPhysics(false)
                .oldMomentum(false)
                .disableBedBounce(false)
                .disableHoneyPhysics(false)
                .disableBubbleColumn(false)
                .oldInput(false)
                .oldSprint(false)
                .oldJump(false)
                .oldFriction(false)
                .oldClimbing(false)
                .oldCollision(false)
                .oldSneakEdge(false)
                .oldSlime(false)
                .oldSoulSand(false)
                .oldMovePackets(false)
                .oldBlockShapes(false)
                .disableEntityPush(false)
                .oldPlacement(false)
                .legacySelfPlace(true) // legacy-native mechanic, not a modern-client knob: off keeps 1.8 placement
                .hookPredictionEscort(false)
                .legacyAttack(false)
                .legacyItemUse(false)
                .fullscreenHold(false)
                .suppressDropSwing(false)
                .suppressEntityUseSwing(false)
                .oldDrop(false)
                .legacyInterpolation(false)
                .legacyCrits(false)
                .legacyFireCharge(false)
                .oldMining(false)
                .disableModernUses(false)
                .nativeImpactParticles(false)
                .zeroCounts(false)
                .nativeExplosionPush(false)
                .nativeShortVelocity(false)
                .removeAttackCooldown(false)
                .suppressThrowSwing(false)
                .suppressUseSwing(false)
                .fistRayHits(false)
                .swordBlockingPose(false)
                .removeUseCooldowns(false)
                .requiresMod(false)
                .modDebug(false)
                .build();
    }
}
