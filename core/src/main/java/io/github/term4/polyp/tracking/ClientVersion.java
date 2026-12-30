package io.github.term4.polyp.tracking;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Stateless protocol-version logic behind {@link ClientInfoTracker} (which owns the per-player store). */
public final class ClientVersion {

    public static final int UNKNOWN_PROTOCOL = -1;
    /** 1.8.x = 47. */
    public static final int LEGACY_PROTOCOL_MAX = 47;
    /** 1.21.11, the first client that reads {@code attack_range}. */
    public static final int ATTACK_RANGE_PROTOCOL = 774;
    /** 26.4: swimming reads the {@code minecraft:swimmable} fluid tag. */
    public static final int SWIMMABLE_TAG_PROTOCOL = 778;
    /** 26.3: Mining Fatigue goes on by 0.3 a level past the second. */
    public static final int FATIGUE_POWER_PROTOCOL = 777;
    /** 1.20.3, the first client with a tick rate. */
    public static final int TICK_RATE_PROTOCOL = 765;
    /** 1.19.4: the hurt animation packet. */
    public static final int HURT_TILT_PROTOCOL = 762;
    /** 1.21.5, the first client that reads {@code blocks_attacks}. */
    public static final int BLOCKS_ATTACKS_PROTOCOL = 770;
    /** 1.21.2, the first client that reads {@code item_model}. */
    public static final int ITEM_MODEL_PROTOCOL = 768;
    /** 1.13.2, the last client that files an entity into the chunk object it stands in; 1.14 refills a held chunk in place. */
    public static final int CHUNK_OBJECT_PROTOCOL_MAX = 404;
    /** 1.15.2, the last client that keeps its world through a respawn into the dimension it is in. */
    public static final int WORLD_KEEPING_RESPAWN_PROTOCOL_MAX = 578;
    /** 1.20.6, the last client that spends its own ammo on a release; 1.21's ProjectileWeaponItem.useAmmo leaves it to the server. */
    public static final int CLIENT_AMMO_PROTOCOL_MAX = 766;
    /** 26.3, the first client that leaves a dig's hit sounds and chips to the server (level events 2019/2020). */
    public static final int SERVER_DIG_EFFECTS_PROTOCOL = 777;
    /** 26.2, the last client that sends its own swing for a block use; 26.3 leaves it to the server. */
    public static final int OWN_USE_SWING_PROTOCOL_MAX = 776;

    private ClientVersion() {}

    /** Parses {@code {"version": <protocol>, ...}} from the ViaVersion proxy-details JSON. */
    public static int parse(String json) {
        if (json == null || json.isEmpty()) return UNKNOWN_PROTOCOL;
        try {
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            var version = obj.get("version");
            return (version != null && version.isJsonPrimitive()) ? version.getAsInt() : UNKNOWN_PROTOCOL;
        } catch (Exception ignored) {
            return UNKNOWN_PROTOCOL;
        }
    }

    /** {@link #UNKNOWN_PROTOCOL} counts as not legacy. */
    public static boolean isLegacy(int protocol) {
        return protocol != UNKNOWN_PROTOCOL && protocol <= LEGACY_PROTOCOL_MAX;
    }
}
