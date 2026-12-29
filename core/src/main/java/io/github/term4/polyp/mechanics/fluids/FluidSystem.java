package io.github.term4.polyp.mechanics.fluids;

import io.github.term4.polyp.MechanicsKeys;
import io.github.term4.polyp.Polyp;
import io.github.term4.polyp.ScopedSystem;
import io.github.term4.polyp.api.event.item.ItemSpawnEvent;
import io.github.term4.polyp.config.FieldValue;
import io.github.term4.polyp.entity.DroppedItemEntity;
import io.github.term4.polyp.fx.Fx;
import io.github.term4.polyp.fx.FxContext;
import io.github.term4.polyp.mechanics.fluids.FluidsConfigResolver.FluidContext;
import io.github.term4.polyp.vri.BlockDrops.DropContext;
import io.github.term4.polyp.vri.BlockDrops.DropRule;
import io.github.term4.polyp.world.BlockTicks;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventNode;
import net.minestom.server.event.player.PlayerUseItemEvent;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockManager;
import net.minestom.server.instance.block.rule.BlockPlacementRule;
import net.minestom.server.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Water and lava that flow: scheduled liquid ticks on each world's own clock, the rules per fluid as knobs, a
 * neighbor change waking a still fluid through Minestom's placement-rule hook, and buckets. Nothing ticks
 * randomly here (lava lights no fires).
 */
public final class FluidSystem extends ScopedSystem<FluidsConfig> {

    public static final Key KEY = Key.key("polyp:fluids");

    private final EventNode<@NotNull Event> node = EventNode.all("polyp:fluids");
    private final Spread spread = new Spread(this);
    private final Buckets buckets = new Buckets(this);
    private BlockTicks ticks;

    public FluidSystem(Polyp polyp, FluidsConfig config) {
        super(polyp, MechanicsKeys.FLUIDS, config);
        node.addListener(PlayerUseItemEvent.class, buckets::use);
    }

    public static FluidSystem install(Polyp polyp, FluidsConfig config) {
        FluidSystem system = polyp.installModule(new FluidSystem(polyp, config));
        BlockManager manager = MinecraftServer.getBlockManager();
        for (Key key : config.fluids.keySet()) {
            Block fluid = Block.fromKey(key);
            if (fluid != null) hook(manager, fluid, system);
        }
        // a block holding water wakes like a fluid; whether that water counts is the world's knob
        for (Block block : Block.values()) {
            if (block.getProperty("waterlogged") != null) hook(manager, block, system);
        }
        system.ticks = new BlockTicks(system.spread::tick);
        return system;
    }

    private static void hook(BlockManager manager, Block block, FluidSystem system) {
        BlockPlacementRule previous = manager.getBlockPlacementRule(block);
        if (previous instanceof FluidPlacementRule ours) previous = ours.previous; // a re-install
        manager.registerBlockPlacementRule(new FluidPlacementRule(block, previous, system));
    }

    @Override
    public EventNode<@NotNull Event> node() { return node; }

    @Override
    public void uninstall() {
        if (ticks != null) ticks.cancel();
    }

    // ---- config

    public FluidsConfig configFor(MechanicsWorld world) {
        FluidsConfig scoped = polyp.profiles().resolveWorld(world, MechanicsKeys.FLUIDS);
        return scoped != null ? scoped : config();
    }

    FluidContext context(MechanicsWorld world, @Nullable BlockVec pos, @Nullable Block fluid, @Nullable Entity actor) {
        return new FluidContext(world, pos, fluid, actor, services());
    }

    /** The context's fluid's knobs for its world, or null when the config knows no such fluid. */
    @Nullable FluidConfig configFor(FluidContext ctx) {
        if (ctx.block() == null) return null;
        FluidsConfig cfg = configFor(ctx.world()).withOverlay(ctx);
        FluidConfig fluid = cfg.fluid(ctx.block());
        return fluid != null ? fluid.withOverlay(ctx) : null;
    }

    /** Whether {@code player}'s bucket use waits for the same tick's look ({@link FluidsConfig#bucketAimSync}). */
    public boolean bucketAimSync(Player player) {
        if (player.getInstance() == null) return false;
        MechanicsWorld world = MechanicsWorld.viewed(player);
        FluidContext ctx = context(world, null, null, player);
        FluidsConfig cfg = configFor(world).withOverlay(ctx);
        return FieldValue.resolve(cfg.buckets, ctx, true) && FieldValue.resolve(cfg.bucketAimSync, ctx, false);
    }

    /** Whether a block {@code player} clicks can hold water. */
    public boolean waterlogging(Player player) {
        return player.getInstance() != null && waterlogging(MechanicsWorld.viewed(player), null, player);
    }

    boolean waterlogging(MechanicsWorld world, @Nullable BlockVec pos, @Nullable Entity actor) {
        FluidContext ctx = context(world, pos, null, actor);
        return FieldValue.resolve(configFor(world).withOverlay(ctx).waterlogging, ctx, false);
    }

    /** The fluid {@code block} carries at {@code pos} with its knobs, or null when it carries none the config knows. */
    @Nullable Spread.Rules rules(MechanicsWorld world, BlockVec pos, Block block, @Nullable Entity actor) {
        boolean waterlogging = waterlogging(world, pos, actor);
        Block fluid = Fluids.fluidOf(block, waterlogging);
        return fluid == null ? null : rulesOf(world, pos, fluid, waterlogging, actor);
    }

    @Nullable Spread.Rules rulesOf(MechanicsWorld world, BlockVec pos, Block fluid, boolean waterlogging, @Nullable Entity actor) {
        FluidContext ctx = context(world, pos, fluid, actor);
        FluidConfig cfg = configFor(ctx);
        return cfg == null ? null : new Spread.Rules(ctx, cfg, fluid, waterlogging);
    }

    // ---- the clock

    /** Ticks the fluid at {@code pos} in {@code delay} ticks, unless it already waits. */
    public void schedule(@NotNull MechanicsWorld world, @NotNull Point pos, int delay) {
        if (ticks != null) ticks.schedule(world, pos, delay);
    }

    /** Whether anything is kept for {@code world}: a waiting tick, or its own clock. */
    public boolean tracks(@NotNull MechanicsWorld world) {
        return ticks != null && ticks.tracks(world);
    }

    /** A fluid a caller set itself (1.8 onBlockAdded): it reacts, or gets its first tick. */
    public void placed(@NotNull MechanicsWorld world, @NotNull Point pos) {
        spread.placed(world, pos.asBlockVec());
    }

    /** Sets a source of {@code fluid} at {@code pos} and starts it. */
    public void place(@NotNull MechanicsWorld world, @NotNull Point pos, @NotNull Block fluid) {
        set(world, pos.asBlockVec(), fluid.defaultState());
        placed(world, pos);
    }

    /** A neighbor of {@code pos} changed (1.8 onNeighborBlockChange): what its fluid turns into now, or null and a tick. */
    @Nullable Block changed(MechanicsWorld world, BlockVec pos, Block block) {
        Spread.Rules r = rules(world, pos, block, null);
        if (r == null || !r.updates()) return null;
        Block mixed = spread.mixedInto(world, pos, block, r);
        if (mixed != null) {
            mixed(world, pos);
            return mixed;
        }
        schedule(world, pos, r.tickRate());
        return null;
    }

    // ---- the world

    // 1.8 setBlockState refuses a cell outside the world's height, so a fall off the map ends at the floor
    void set(MechanicsWorld world, BlockVec pos, Block block) {
        if (world.outsideHeight(pos)) return;
        world.setBlock(pos, block);
        world.applyPhysics(pos);
    }

    /** 1.8 triggerMixEffects at {@code pos}. */
    void mixed(MechanicsWorld world, BlockVec pos) {
        Fx.play(services(), Fx.FLUID_MIX, FxContext.at(world, pos.add(0.5, 0.5, 0.5)));
    }

    /** What the fluid runs over drops by {@code rule}, as a bare hand with no one holding it. */
    void wash(MechanicsWorld world, BlockVec pos, Block block, @Nullable DropRule rule) {
        if (rule == null) return;
        List<ItemStack> drops = rule.drops(new DropContext(null, block, ItemStack.AIR, 0, false, true, world, pos));
        if (drops == null) return;
        var rnd = ThreadLocalRandom.current();
        for (ItemStack stack : drops) {
            if (stack.isAir()) continue;
            DroppedItemEntity.spawn(world,
                    new Pos(pos.x() + rnd.nextDouble() * 0.5 + 0.25, pos.y() + rnd.nextDouble() * 0.5 + 0.25, pos.z() + rnd.nextDouble() * 0.5 + 0.25),
                    new Vec(rnd.nextDouble() * 0.2 - 0.1, 0.2, rnd.nextDouble() * 0.2 - 0.1),
                    stack, null, 10, ItemSpawnEvent.Cause.BLOCK_DROP, null);
        }
    }
}
