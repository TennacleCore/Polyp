package io.github.term4.polyp;

import io.github.term4.polyp.world.MechanicsWorld;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minestom.server.MinecraftServer;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.Player;
import net.minestom.server.instance.Instance;
import net.minestom.server.tag.Tag;
import net.minestom.server.tag.Taggable;
import net.minestom.server.world.Difficulty;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Scoped {@link MechanicsProfile} registry: assign profiles per player, per world (a virtual game world), per instance,
 * or globally. Configs are immutable, so a runtime swap takes effect on the next hit. Every assignment takes
 * {@code null} to clear. Resolution is per <em>member</em>, highest scope first:
 * <pre>player profile -> world profile -> instance profile -> global profile -> the system's install config</pre>
 * so a partial profile (e.g. knockback only) overrides just that system. Resolve a single member with {@link #resolve};
 * a hit reading several members should use {@link #resolved} to walk the scopes once.
 *
 * <p><b>Scope subject.</b> Attack resolves against the <em>attacker</em>; damage and knockback resolve against the
 * <em>victim</em>. Both usually share the instance, so the distinction only matters for player overrides.
 *
 * <p>Player, world and instance assignments live in transient tags, so they clean up with their holder (a player's profile
 * drops on disconnect).
 */
public final class MechanicsProfiles {

    private static final Tag<MechanicsProfile> PROFILE = Tag.Transient("polyp:profile");

    private volatile @Nullable MechanicsProfile global;
    // fires with the affected player, or null for a wider scope (global/world/instance)
    private volatile @Nullable Consumer<@Nullable Player> changeHook;

    MechanicsProfiles() {}

    void onChange(Consumer<@Nullable Player> hook) { this.changeHook = hook; }

    private void changed(@Nullable Player player) {
        var hook = changeHook;
        if (hook != null) hook.accept(player);
    }

    /** The server-wide fallback profile. */
    public void setGlobal(@Nullable MechanicsProfile profile) {
        validate(profile);
        this.global = profile;
        changed(null);
    }
    public @Nullable MechanicsProfile global() { return global; }

    /** Re-fires the change hook - call after moving a player between worlds. */
    public void refresh() { changed(null); }

    private static void assign(Taggable holder, @Nullable MechanicsProfile profile) {
        if (profile == null) holder.removeTag(PROFILE);
        else holder.setTag(PROFILE, profile);
    }

    public void setWorld(MechanicsWorld world, @Nullable MechanicsProfile profile) {
        validate(profile);
        assign(world, profile);
        changed(null);
    }
    public @Nullable MechanicsProfile world(MechanicsWorld world) { return world.getTag(PROFILE); }

    public void setInstance(Instance instance, @Nullable MechanicsProfile profile) {
        validate(profile);
        assign(instance, profile);
        changed(null);
    }
    public @Nullable MechanicsProfile instance(Instance instance) { return instance.getTag(PROFILE); }

    public void setPlayer(Player player, @Nullable MechanicsProfile profile) {
        validate(profile);
        assign(player, profile);
        changed(player);
    }
    public @Nullable MechanicsProfile player(Player player) { return player.getTag(PROFILE); }

    private final Map<ConfigKey<?>, Consumer<Object>> validators = new ConcurrentHashMap<>();

    /**
     * A system's own check on a value written into any scope, targeted values included. It runs on the WRITE,
     * never on a resolve: the place a system starts what a scoped config asks for and its install never did. What the
     * global profile, the instances and the online players already hold is checked here, so install order is free.
     */
    @SuppressWarnings("unchecked")
    public <C> void validator(@NotNull ConfigKey<C> key, @NotNull Consumer<C> check) {
        validators.put(key, (Consumer<Object>) check);
        validate(global, key, (Consumer<Object>) check);
        for (Instance instance : MinecraftServer.getInstanceManager().getInstances()) {
            validate(instance(instance), key, (Consumer<Object>) check);
            MechanicsWorld.of(instance).forEachInFamily(world -> validate(world(world), key, (Consumer<Object>) check));
        }
        for (Player player : MinecraftServer.getConnectionManager().getOnlinePlayers()) {
            validate(player(player), key, (Consumer<Object>) check);
        }
    }

    void dropValidator(ConfigKey<?> key) { validators.remove(key); }

    private void validate(@Nullable MechanicsProfile profile) {
        validators.forEach((key, check) -> validate(profile, key, check));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void validate(@Nullable MechanicsProfile profile, ConfigKey<?> key, Consumer<Object> check) {
        if (profile == null) return;
        Object value = profile.get((ConfigKey) key);
        if (value != null) check.accept(value);
        for (Object t : profile.targeted((ConfigKey) key)) check.accept(((MechanicsProfile.Targeted<?>) t).value());
    }

    // single-member assignment: merges into the scope's existing profile instead of replacing it

    private MechanicsProfile with(@Nullable MechanicsProfile base, ConfigKey<?> key, @Nullable Object value) {
        MechanicsProfile.Builder b = base != null ? base.toBuilder() : MechanicsProfile.builder();
        @SuppressWarnings("unchecked")
        ConfigKey<Object> typed = (ConfigKey<Object>) key;
        return b.set(typed, value).build();
    }

    public <C> void setGlobal(ConfigKey<C> key, @Nullable C value) {
        setGlobal(with(global, key, value));
    }

    public <C> void setWorld(MechanicsWorld world, ConfigKey<C> key, @Nullable C value) {
        setWorld(world, with(world(world), key, value));
    }

    public <C> void setInstance(Instance instance, ConfigKey<C> key, @Nullable C value) {
        setInstance(instance, with(instance(instance), key, value));
    }

    public <C> void setPlayer(Player player, ConfigKey<C> key, @Nullable C value) {
        setPlayer(player, with(player(player), key, value));
    }

    /** The effective value of {@code key} for {@code subject}. For a hit reading several members, prefer {@link #resolved}. */
    public <C> @Nullable C resolve(@Nullable Entity subject, ConfigKey<C> key) {
        MechanicsProfile player = subject instanceof Player p ? p.getTag(PROFILE) : null;
        Instance in = subject != null ? subject.getInstance() : null;
        return walk(player, in != null ? worldOf(subject).getTag(PROFILE) : null,
                in != null ? in.getTag(PROFILE) : null, global, key, subject);
    }

    // a player bound to no world plays by the one they watch
    private static MechanicsWorld worldOf(Entity subject) {
        MechanicsWorld bound = MechanicsWorld.binding(subject);
        return bound != null ? bound : MechanicsWorld.viewed(subject);
    }

    /** The effective value of {@code key} for a WORLD with no entity in hand - a sourceless explosion, a
     *  block-driven effect. Walks the same chain minus the player: world -&gt; instance -&gt; global. */
    public <C> @Nullable C resolveWorld(@Nullable MechanicsWorld world, ConfigKey<C> key) {
        Instance in = world != null ? world.instance() : null;
        return walk(null, world != null ? world.getTag(PROFILE) : null, in != null ? in.getTag(PROFILE) : null, global, key, null);
    }

    public Difficulty difficulty(@Nullable MechanicsWorld world) {
        Difficulty scoped = resolveWorld(world, MechanicsKeys.DIFFICULTY);
        return scoped != null ? scoped : MinecraftServer.getDifficulty();
    }

    /** THE scope chain, player -> world -> instance -> global, each scope answering for {@code subject} first
     *  ({@link MechanicsProfile#get(ConfigKey, Entity)}); every resolver above and {@link Resolved} walk this one. */
    private static <C> @Nullable C walk(@Nullable MechanicsProfile player, @Nullable MechanicsProfile world,
                                        @Nullable MechanicsProfile instance, @Nullable MechanicsProfile global,
                                        ConfigKey<C> key, @Nullable Entity subject) {
        C v;
        if (player != null && (v = player.get(key, subject)) != null) return v;
        if (world != null && (v = world.get(key, subject)) != null) return v;
        if (instance != null && (v = instance.get(key, subject)) != null) return v;
        return global != null ? global.get(key, subject) : null;
    }

    /** {@link #resolve} with a fallback: the effective value of {@code key} for {@code subject}, else {@code fallback}. */
    public <C> C resolveOr(@Nullable Entity subject, ConfigKey<C> key, C fallback) {
        C scoped = resolve(subject, key);
        return scoped != null ? scoped : fallback;
    }


    /** Snapshots {@code subject}'s scopes once, then answers any key off it - one scope walk for a whole hit. */
    public Resolved resolved(@Nullable Entity subject) {
        MechanicsProfile player = subject instanceof Player p ? p.getTag(PROFILE) : null;
        MechanicsProfile world = null;
        MechanicsProfile instance = null;
        if (subject != null) {
            Instance in = subject.getInstance();
            if (in != null) {
                world = worldOf(subject).getTag(PROFILE);
                instance = in.getTag(PROFILE);
            }
        }
        return new Resolved(player, world, instance, global, subject);
    }

    /** A one-shot resolution view over fixed player / world / instance / global scopes. */
    public static final class Resolved {
        private final @Nullable MechanicsProfile player;
        private final @Nullable MechanicsProfile world;
        private final @Nullable MechanicsProfile instance;
        private final @Nullable MechanicsProfile global;
        private final @Nullable Entity subject;

        private Resolved(@Nullable MechanicsProfile player, @Nullable MechanicsProfile world,
                         @Nullable MechanicsProfile instance, @Nullable MechanicsProfile global, @Nullable Entity subject) {
            this.player = player;
            this.world = world;
            this.instance = instance;
            this.global = global;
            this.subject = subject;
        }

        public <C> @Nullable C get(ConfigKey<C> key) {
            return walk(player, world, instance, global, key, subject);
        }
    }
}
