package io.github.term4.polyp.config;

import io.github.term4.polyp.tracking.combat.DeathMessage;
import io.github.term4.polyp.tracking.combat.KillCredit;
import io.github.term4.polyp.api.event.attack.AttackEvent;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.fx.FxAudiences;
import io.github.term4.polyp.fx.FxEffect;
import io.github.term4.polyp.mechanics.blocking.BlockPush;
import io.github.term4.polyp.mechanics.containers.ContainerFill;
import io.github.term4.polyp.mechanics.containers.ContainerKey;
import io.github.term4.polyp.mechanics.damage.DifficultyScaling;
import io.github.term4.polyp.mechanics.explosion.DamageModel;
import io.github.term4.polyp.mechanics.explosion.ExplosionConfig;
import io.github.term4.polyp.mechanics.explosion.ExplosionExposure;
import io.github.term4.polyp.mechanics.explosion.PushReduction;
import io.github.term4.polyp.mechanics.knockback.KnockbackConfig;
import io.github.term4.polyp.mechanics.knockback.sync.Horizon;
import io.github.term4.polyp.mechanics.knockback.sync.Landing;
import io.github.term4.polyp.mechanics.knockback.sync.Latency;
import io.github.term4.polyp.mechanics.projectile.shootables.DrawPower;
import io.github.term4.polyp.platform.player.InputOrder;
import io.github.term4.polyp.platform.player.PacketDelay;
import io.github.term4.polyp.tracking.motion.FallCheck;
import io.github.term4.polyp.tracking.motion.GroundCheck;
import io.github.term4.polyp.tracking.motion.VelocityRule;



/**
 * The shipped behavior vocabularies, registered exactly once and BEFORE any {@link FieldFns} read - so a
 * help command or a server's own registration that touches the registry first does not see it empty, and
 * the order the classes happened to load in stops being load-bearing.
 */
public final class Vocabulary {

    private Vocabulary() {}

    private static volatile boolean installed;
    private static boolean installing; // under the lock: the registrations re-enter through FieldFns

    public static void ensure() {
        if (installed) return;
        synchronized (Vocabulary.class) {
            if (installed || installing) return;
            installing = true;
            try {
            DamageModel.registerFactories();
            DifficultyScaling.registerFactories();
            KeySet.registerFactories();
            DrawPower.registerFactories();
            FxAudiences.registerFactories();
            FxEffect.registerFactories();
            KnockbackConfig.DirectionMode.registerFactories();
            KnockbackConfig.FrictionMode.registerFactories();
            KnockbackConfig.Resistance.registerFactories();
            KnockbackConfig.SendDelay.registerFactories();
            Latency.registerFactories();
            Horizon.registerFactories();
            Landing.registerFactories();
            KillCredit.registerFactories();
            DeathMessage.registerFactories();
            BlockPush.registerFactories();
            ExplosionConfig.FireScope.registerFactories();
            ExplosionExposure.Rays.registerFactories();
            ExplosionExposure.Grid.registerFactories();
            PushReduction.registerFactories();
            InputOrder.registerFactories();
            PacketDelay.registerFactories();
            GroundCheck.registerFactories();
            FallCheck.registerFactories();
            AttackEvent.CriticalRule.registerFactories();
            DroppedItemEntity.Model.registerFactories();
            ContainerKey.registerFactories();
            ContainerFill.registerFactories();
            FieldFns.register(VelocityRule.class, "simulated",
                    "the server-tracked arc with its default knobs; velocity/<knob> edits them",
                    args -> VelocityRule.simulated());
                installed = true;
            } finally {
                installing = false; // a throw must not wedge every later ensure()
            }
        }
    }
}
