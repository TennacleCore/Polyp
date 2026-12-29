package io.github.term4.polyp.mechanics.fishing;

import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.world.MechanicsWorld;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.instance.block.Block;

import java.util.concurrent.ThreadLocalRandom;

/** One bobber's wait, approach and bite. */
public final class CatchLoop {

    /** The bobber's side of the loop. */
    public interface Hook {
        Entity entity();
        void addVelocityY(double dy);
        void setVelocityY(double y);
        void catchable(boolean biting);
    }

    private final FishingRules rules;
    private final int luck, lure;
    private int nibble, untilHooked, untilLured, outOfWater;
    private float angle;
    private boolean openWater = true;

    public CatchLoop(FishingRules rules, int luck, int lure) {
        this.rules = rules;
        this.luck = Math.max(0, luck);
        this.lure = Math.max(0, lure);
    }

    public FishingRules rules() { return rules; }
    public boolean biting() { return nibble > 0; }

    public FishLoot.Catch caught(Entity angler, Entity bobber) {
        return new FishLoot.Catch(angler, bobber, luck, lure, openWater);
    }

    /** Called each tick the bobber rests on water ({@code inWater} false: 26's bobbing state above it). */
    public void tick(Hook hook, boolean inWater) {
        Entity bobber = hook.entity();
        if (bobber.getInstance() == null) return;
        MechanicsWorld world = MechanicsWorld.of(bobber);
        Pos pos = bobber.getPosition();
        if (rules.openWater()) {
            openWater = nibble <= 0 && untilHooked <= 0 || openWater && outOfWater < 10 && openWater(world, pos);
        }
        outOfWater = inWater ? Math.max(0, outOfWater - 1) : Math.min(10, outOfWater + 1);
        if (!inWater) return;
        var r = ThreadLocalRandom.current();
        int ax = pos.blockX(), ay = pos.blockY() + 1, az = pos.blockZ();
        int speed = 1;
        if (r.nextFloat() < rules.rainChance() && rules.rain() != null && rules.rain().at(world, ax, ay, az)) speed++;
        if (r.nextFloat() < rules.roofChance() && !rules.roof().open(world, ax, ay, az)) speed--;

        if (nibble > 0) {
            if (--nibble <= 0) {
                untilLured = 0;
                untilHooked = 0;
                if (rules.bite() == FishingRules.Bite.FLAG) hook.catchable(false);
            }
        } else if (untilHooked > 0) {
            untilHooked -= speed;
            if (untilHooked > 0) {
                angle += (float) rules.drift().applyAsDouble(r);
                double rad = Math.toRadians(angle), sin = Math.sin(rad), cos = Math.cos(rad);
                Vec fish = new Vec(pos.x() + sin * untilHooked * 0.1, Math.floor(pos.y()) + 1, pos.z() + cos * untilHooked * 0.1);
                if (water(world, fish)) play(FxContext.at(world, fish, bobber).withDetail(new Vec(sin, 0, cos)), Fx.FISH_APPROACH);
            } else {
                play(FxContext.of(bobber), Fx.FISH_BITE);
                nibble = between(r, rules.biteMin(), rules.biteMax());
                if (rules.bite() == FishingRules.Bite.DIP) {
                    hook.addVelocityY(-0.2);
                } else {
                    hook.catchable(true);
                    hook.setVelocityY(-0.4 * (0.6 + r.nextFloat() * 0.4));
                }
            }
        } else if (untilLured > 0) {
            untilLured -= speed;
            float tease = 0.15f;
            if (untilLured < 20) tease += (20 - untilLured) * 0.05f;
            else if (untilLured < 40) tease += (40 - untilLured) * 0.02f;
            else if (untilLured < 60) tease += (60 - untilLured) * 0.01f;
            if (r.nextFloat() < tease) {
                double rad = Math.toRadians(r.nextFloat() * 360f), dist = 25 + r.nextFloat() * 35;
                Vec splash = new Vec(pos.x() + Math.sin(rad) * dist * 0.1, Math.floor(pos.y()) + 1, pos.z() + Math.cos(rad) * dist * 0.1);
                if (water(world, splash)) play(FxContext.at(world, splash, bobber), Fx.FISH_TEASE);
            }
            if (untilLured <= 0) {
                angle = r.nextFloat() * 360f;
                untilHooked = between(r, rules.approachMin(), rules.approachMax());
            }
        } else {
            untilLured = between(r, rules.waitMin(), rules.waitMax()) - lure * rules.lurePerLevel();
        }
        if (nibble > 0 && inWater) {
            if (rules.bite() == FishingRules.Bite.DIP) hook.addVelocityY(-(r.nextFloat() * r.nextFloat() * r.nextFloat()) * 0.2);
            else hook.addVelocityY(-0.1 * r.nextFloat() * r.nextFloat());
        }
    }

    private static int between(ThreadLocalRandom r, int min, int max) {
        return min >= max ? min : min + r.nextInt(max - min + 1);
    }

    private static boolean water(MechanicsWorld world, Vec at) {
        if (!world.isChunkLoaded(at)) return false;
        return world.getBlock((int) Math.floor(at.x()), (int) Math.floor(at.y()) - 1, (int) Math.floor(at.z())).compare(Block.WATER);
    }

    private static void play(FxContext ctx, net.kyori.adventure.key.Key key) {
        Fx.play(Polyp.getInstance().services(), key, ctx);
    }

    // FishingHook.calculateOpenWater: a 5x5 column, water layers below air layers, nothing else
    private static boolean openWater(MechanicsWorld world, Pos pos) {
        Layer previous = Layer.INVALID;
        for (int dy = -1; dy <= 2; dy++) {
            Layer layer = layer(world, pos.blockX(), pos.blockY() + dy, pos.blockZ());
            switch (layer) {
                case ABOVE -> { if (previous == Layer.INVALID) return false; }
                case INSIDE -> { if (previous == Layer.ABOVE) return false; }
                case INVALID -> { return false; }
            }
            previous = layer;
        }
        return true;
    }

    private enum Layer { ABOVE, INSIDE, INVALID }

    private static Layer layer(MechanicsWorld world, int cx, int y, int cz) {
        Layer seen = null;
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) return Layer.INVALID;
                Block b = world.getBlock(x, y, z);
                Layer l = b.registry().isAir() || b.compare(Block.LILY_PAD) ? Layer.ABOVE
                        : b.compare(Block.WATER) && "0".equals(b.getProperty("level")) ? Layer.INSIDE : Layer.INVALID;
                if (seen != null && seen != l) return Layer.INVALID;
                seen = l;
            }
        }
        return seen;
    }
}
