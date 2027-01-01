package io.github.term4.polyp.presets;

import io.github.term4.polyp.ConfigKey;
import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.MechanicsProfile;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.testsupport.HeadlessServerTest;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** An engine has no era of its own, so a knob a vanilla preset leaves out must be left out on purpose. */
class PresetCompletenessTest extends HeadlessServerTest {

    private static final String BOTH = """
            COMPAT FIXES LIGHTNING TICK_SCALING
            ATTRIBUTES.enabled CONTAINERS.enabled DURABILITY.enabled HUNGER.enabled ITEM_DAMAGE.enabled
            DAMAGE.hitHold DAMAGE.overdamageSilent DAMAGE.silent
            DEATH.deathProtectionClears DEATH.deathProtectionHealth DEATH.spilled
            EXPERIENCE.toNextLevel FLUIDS.bucketKept HUNGER.exhaustionScale
            EXPLOSION.affectsSource EXPLOSION.baseHeight EXPLOSION.baseKnockback EXPLOSION.blockBreakDelayTicks
            EXPLOSION.breakRule EXPLOSION.damageModel EXPLOSION.exposureAfterBreak EXPLOSION.exposureGrid
            EXPLOSION.fireScope EXPLOSION.itemDamage EXPLOSION.knockbackImpactFloor EXPLOSION.packetPush
            ITEM_DAMAGE.despawnTicks ITEM_DAMAGE.itemResistance
            KNOCKBACK.extraHorizontalBounds KNOCKBACK.horizontalBounds KNOCKBACK.horizontalScale KNOCKBACK.syncAdvanceAirborne
            KNOCKBACK.syncHorizon KNOCKBACK.syncLanding KNOCKBACK.syncLatency KNOCKBACK.velocity
            KNOCKBACK.velocityCap KNOCKBACK.verticalScale KNOCKBACK.wireRule
            PLAYER.maskHealth PLAYER.packetDelay PLAYER.relayVelocity PLAYER.relayWear PLAYER.tickPing
            VRI.endCrystalRules VRI.itemPhysics VRI.respawnAnchorRules VRI.tossRules
            """;

    // 26 alone has most of these; an unset TNT is PrimedTnt's own
    private static final String LEGACY = """
            COOLDOWNS GLIDE
            ATTACK.charge ATTACK.lunge ATTACK.mace ATTACK.riptide ATTACK.weaponUses
            DAMAGE.hurtTilt DEATH.deathProtection
            KNOCKBACK.airborneVertical KNOCKBACK.extraVerticalBounds KNOCKBACK.resistance KNOCKBACK.sendDelay
            KNOCKBACK.sprintLevel
            TNT.bounce TNT.detonateAtFeet TNT.fuseTicks TNT.igniteOnPlace TNT.power TNT.tntVictimScale TNT.wire
            """;

    private static final String MODERN = """
            TNT
            ATTACK.legacySightGate BLOCKS.falls DURABILITY.helmetWear GLIDE.canGlide GLIDE.glider
            PLAYER.positionBroadcastInterval PLAYER.positionRelay PLAYER.relayWear
            """;

    @Test
    void legacyLeavesOut() throws IllegalAccessException {
        assertEquals(names(BOTH, LEGACY), unset(Preset.VANILLA18));
    }

    @Test
    void modernLeavesOut() throws IllegalAccessException {
        assertEquals(names(BOTH, MODERN), unset(Preset.VANILLA));
    }

    private static Set<String> names(String... lists) {
        return new TreeSet<>(List.of(String.join(" ", lists).trim().split("\\s+")));
    }

    private static Set<String> unset(Preset preset) throws IllegalAccessException {
        MechanicsProfile profile = preset.profile();
        Set<String> missing = new TreeSet<>();
        for (Field key : MechanicsKeys.class.getFields()) {
            if (key.getType() != ConfigKey.class) continue;
            Object config = profile.get((ConfigKey<?>) key.get(null));
            if (config == null) {
                missing.add(key.getName());
                continue;
            }
            for (Field knob : config.getClass().getFields()) {
                if (Modifier.isStatic(knob.getModifiers()) || knob.getType() != FieldValue.class) continue;
                if (knob.get(config) == null) missing.add(key.getName() + "." + knob.getName());
            }
        }
        return missing;
    }
}
