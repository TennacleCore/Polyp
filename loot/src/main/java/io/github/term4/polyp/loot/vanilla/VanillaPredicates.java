package io.github.term4.polyp.loot.vanilla;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.term4.polyp.loot.KeyList;
import io.github.term4.polyp.loot.LootContext;
import io.github.term4.polyp.loot.LootException;
import io.github.term4.polyp.loot.LootParam;
import io.github.term4.polyp.loot.LootReader;
import io.github.term4.polyp.loot.LootTypes;
import io.github.term4.polyp.world.MechanicsWorld;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.minestom.server.MinecraftServer;
import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.Point;
import net.minestom.server.entity.Entity;
import net.minestom.server.entity.EntityPose;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.Player;
import net.minestom.server.entity.damage.Damage;
import net.minestom.server.entity.metadata.AgeableMobMeta;
import net.minestom.server.entity.metadata.animal.SheepMeta;
import net.minestom.server.entity.metadata.cube.AbstractCubeMeta;
import net.minestom.server.entity.metadata.monster.PiglinMeta;
import net.minestom.server.entity.metadata.monster.ZoglinMeta;
import net.minestom.server.entity.metadata.monster.zombie.ZombieMeta;
import net.minestom.server.instance.block.Block;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.registry.RegistryTag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.DoublePredicate;
import java.util.function.Predicate;

import static io.github.term4.polyp.loot.LootReader.bool;
import static io.github.term4.polyp.loot.LootReader.key;
import static io.github.term4.polyp.loot.LootReader.object;
import static io.github.term4.polyp.loot.LootReader.string;

/** Vanilla's entity, item, location and damage predicate fields, as far as the shipped tables use them. */
final class VanillaPredicates {

    private VanillaPredicates() {}

    static void register(LootTypes t) {
        entity(t);
        items(t);
        location(t);
        damage(t);
    }

    private static void entity(LootTypes t) {
        var e = t.entityFields;
        e.register("type", (json, r) -> {
            KeyList types = r.keys(json, EntityType.staticRegistry()::getTag);
            return (ctx, entity) -> types.contains(entity.getEntityType().key());
        });
        e.register("flags", (json, r) -> {
            List<Predicate<Entity>> flags = new ArrayList<>();
            for (var f : object(json).entrySet()) {
                boolean want = f.getValue().getAsBoolean();
                Predicate<Entity> flag = flag(f.getKey());
                flags.add(entity -> flag.test(entity) == want);
            }
            return (ctx, entity) -> flags.stream().allMatch(f -> f.test(entity));
        });
        e.register("equipment", (json, r) -> {
            List<BiPredicate<LootContext, Entity>> slots = new ArrayList<>();
            for (var f : object(json).entrySet()) {
                EquipmentSlot slot = slot(f.getKey());
                Predicate<ItemStack> item = r.item(f.getValue());
                slots.add((ctx, entity) -> entity instanceof LivingEntity living && item.test(living.getEquipment(slot)));
            }
            return (ctx, entity) -> slots.stream().allMatch(s -> s.test(ctx, entity));
        });
        e.register("vehicle", (json, r) -> {
            BiPredicate<LootContext, Entity> vehicle = r.entity(json);
            return (ctx, entity) -> vehicle.test(ctx, entity.getVehicle());
        });
        e.register("passenger", (json, r) -> {
            BiPredicate<LootContext, Entity> passenger = r.entity(json);
            return (ctx, entity) -> entity.getPassengers().stream().anyMatch(p -> passenger.test(ctx, p));
        });
        e.register("location", (json, r) -> {
            BiPredicate<LootContext, Point> location = r.location(json);
            return (ctx, entity) -> location.test(ctx, entity.getPosition());
        });
        e.register("type_specific", (json, r) -> {
            JsonObject o = object(json);
            return r.types().entityKinds.parser(key(string(o, "type", "")).asString()).parse(o, r);
        });
        e.register("components", (json, r) -> {
            List<Map.Entry<DataComponent<?>, Object>> want = componentValues(object(json), r);
            return (ctx, entity) -> want.stream().allMatch(w -> Objects.equals(entity.get(w.getKey()), w.getValue()));
        });

        var k = t.entityKinds;
        k.register("minecraft:sheep", (json, r) -> {
            JsonObject o = object(json);
            Boolean sheared = o.has("sheared") ? bool(o, "sheared", false) : null;
            return (ctx, entity) -> entity.getEntityMeta() instanceof SheepMeta sheep && (sheared == null || sheep.isSheared() == sheared);
        });
        k.register("minecraft:slime", (json, r) -> {
            JsonObject o = object(json);
            DoublePredicate size = o.has("size") ? r.bounds(o.get("size")) : v -> true;
            return (ctx, entity) -> entity.getEntityMeta() instanceof AbstractCubeMeta cube && size.test(cube.getSize());
        });
        k.register("minecraft:raider", (json, r) -> {
            JsonObject o = object(json);
            Boolean captain = o.has("is_captain") ? bool(o, "is_captain", false) : null;
            Boolean raid = o.has("has_raid") ? bool(o, "has_raid", false) : null;
            // no raids here; a captain is a raider wearing the ominous banner
            return (ctx, entity) -> (raid == null || !raid) && (captain == null || captain == captain(entity));
        });
        k.register("minecraft:fishing_hook", (json, r) -> {
            JsonObject o = object(json);
            Boolean openWater = o.has("in_open_water") ? bool(o, "in_open_water", false) : null;
            return (ctx, entity) -> entity.getEntityType() == EntityType.FISHING_BOBBER
                    && (openWater == null || openWater == Boolean.TRUE.equals(ctx.get(LootParam.IN_OPEN_WATER)));
        });
    }

    private static Predicate<Entity> flag(String name) {
        return switch (name) {
            case "is_on_fire" -> Entity::isOnFire;
            case "is_sneaking" -> Entity::isSneaking;
            case "is_sprinting" -> Entity::isSprinting;
            case "is_swimming" -> e -> e.getPose() == EntityPose.SWIMMING;
            case "is_on_ground" -> Entity::isOnGround;
            case "is_flying" -> e -> e instanceof Player p ? p.isFlying() : e instanceof LivingEntity l && l.isFlyingWithElytra();
            case "is_fall_flying" -> e -> e instanceof LivingEntity l && l.isFlyingWithElytra();
            case "is_baby" -> VanillaPredicates::baby;
            default -> throw new LootException("unknown entity flag '" + name + "'");
        };
    }

    private static boolean baby(Entity e) {
        return switch (e.getEntityMeta()) {
            case AgeableMobMeta m -> m.isBaby();
            case ZombieMeta m -> m.isBaby();
            case PiglinMeta m -> m.isBaby();
            case ZoglinMeta m -> m.isBaby();
            default -> false;
        };
    }

    private static boolean captain(Entity e) {
        if (!(e instanceof LivingEntity living)) return false;
        Component name = living.getEquipment(EquipmentSlot.HELMET).get(DataComponents.ITEM_NAME);
        return name instanceof TranslatableComponent t && t.key().equals("block.minecraft.ominous_banner");
    }

    private static EquipmentSlot slot(String name) {
        return switch (name) {
            case "mainhand" -> EquipmentSlot.MAIN_HAND;
            case "offhand" -> EquipmentSlot.OFF_HAND;
            case "head" -> EquipmentSlot.HELMET;
            case "chest" -> EquipmentSlot.CHESTPLATE;
            case "legs" -> EquipmentSlot.LEGGINGS;
            case "feet" -> EquipmentSlot.BOOTS;
            case "body" -> EquipmentSlot.BODY;
            case "saddle" -> EquipmentSlot.SADDLE;
            default -> throw new LootException("unknown equipment slot '" + name + "'");
        };
    }

    private static void items(LootTypes t) {
        var i = t.itemFields;
        i.register("items", (json, r) -> {
            KeyList items = r.items(json);
            return stack -> items.contains(stack.material().key());
        });
        i.register("count", (json, r) -> {
            DoublePredicate count = r.bounds(json);
            return stack -> count.test(stack.amount());
        });
        i.register("components", (json, r) -> {
            List<Map.Entry<DataComponent<?>, Object>> want = componentValues(object(json), r);
            return stack -> want.stream().allMatch(w -> Objects.equals(stack.get(w.getKey()), w.getValue()));
        });
        i.register("predicates", (json, r) -> {
            List<Predicate<ItemStack>> checks = new ArrayList<>();
            for (var f : object(json).entrySet()) checks.add(r.types().itemChecks.parser(key(f.getKey()).asString()).parse(f.getValue(), r));
            return stack -> checks.stream().allMatch(c -> c.test(stack));
        });
        t.itemChecks.register("minecraft:enchantments", (json, r) -> enchantments(json, r, DataComponents.ENCHANTMENTS));
        t.itemChecks.register("minecraft:stored_enchantments", (json, r) -> enchantments(json, r, DataComponents.STORED_ENCHANTMENTS));
    }

    // EnchantmentPredicate.containedIn, every listed entry must hold
    private static Predicate<ItemStack> enchantments(JsonElement json, LootReader r, DataComponent<EnchantmentList> component) {
        List<Predicate<EnchantmentList>> entries = new ArrayList<>();
        for (JsonElement e : json.getAsJsonArray()) {
            JsonObject o = object(e);
            KeyList which = o.has("enchantments") ? r.keys(o.get("enchantments"), MinecraftServer.getEnchantmentRegistry()::getTag) : null;
            DoublePredicate levels = o.has("levels") ? r.bounds(o.get("levels")) : null;
            entries.add(list -> {
                for (Map.Entry<RegistryKey<Enchantment>, Integer> en : list.enchantments().entrySet()) {
                    if (which != null && !which.contains(en.getKey().key())) continue;
                    if (levels == null || levels.test(en.getValue())) return true;
                }
                return false;
            });
        }
        return stack -> {
            EnchantmentList list = stack.get(component, EnchantmentList.EMPTY);
            return entries.stream().allMatch(p -> p.test(list));
        };
    }

    private static void location(LootTypes t) {
        var l = t.locationFields;
        l.register("block", (json, r) -> {
            JsonObject o = object(json);
            KeyList blocks = o.has("blocks") ? r.keys(o.get("blocks"), Block.staticRegistry()::getTag) : null;
            Predicate<Block> state = o.has("state") ? state(object(o.get("state")), r) : b -> true;
            return (ctx, pos) -> {
                MechanicsWorld world = ctx.world();
                if (world == null || !world.isChunkLoaded(pos)) return false;
                Block block = world.getBlock(pos);
                return (blocks == null || blocks.contains(block.key())) && state.test(block);
            };
        });
        l.register("biomes", (json, r) -> {
            KeyList biomes = r.keys(json, MinecraftServer.getBiomeRegistry()::getTag);
            return (ctx, pos) -> {
                MechanicsWorld world = ctx.world();
                if (world == null || !world.isChunkLoaded(pos)) return false;
                return biomes.contains(world.instance().getBiome(pos.blockX(), pos.blockY(), pos.blockZ()).key());
            };
        });
        l.register("position", (json, r) -> {
            JsonObject o = object(json);
            DoublePredicate x = o.has("x") ? r.bounds(o.get("x")) : v -> true;
            DoublePredicate y = o.has("y") ? r.bounds(o.get("y")) : v -> true;
            DoublePredicate z = o.has("z") ? r.bounds(o.get("z")) : v -> true;
            return (ctx, pos) -> x.test(pos.x()) && y.test(pos.y()) && z.test(pos.z());
        });
    }

    private static void damage(LootTypes t) {
        var d = t.damageFields;
        d.register("tags", (json, r) -> {
            List<Predicate<Damage>> tags = new ArrayList<>();
            for (JsonElement e : json.getAsJsonArray()) {
                JsonObject o = object(e);
                Key tag = key(string(o, "id", ""));
                boolean expected = bool(o, "expected", true);
                tags.add(damage -> {
                    RegistryTag<?> members = MinecraftServer.getDamageTypeRegistry().getTag(tag);
                    boolean in = false;
                    if (members != null) for (RegistryKey<?> k : members) if (k.key().equals(damage.getType().key())) in = true;
                    return in == expected;
                });
            }
            return (ctx, damage) -> tags.stream().allMatch(p -> p.test(damage));
        });
        d.register("direct_entity", (json, r) -> {
            BiPredicate<LootContext, Entity> entity = r.entity(json);
            return (ctx, damage) -> entity.test(ctx, damage.getSource());
        });
        d.register("source_entity", (json, r) -> {
            BiPredicate<LootContext, Entity> entity = r.entity(json);
            return (ctx, damage) -> entity.test(ctx, damage.getAttacker());
        });
        d.register("is_direct", (json, r) -> {
            boolean want = json.getAsBoolean();
            return (ctx, damage) -> (damage.getSource() == damage.getAttacker()) == want;
        });
    }

    /** {@code StatePropertiesPredicate}: an exact value or numeric bounds; a property the block lacks fails. */
    static Predicate<Block> state(JsonObject o, LootReader r) {
        List<Predicate<Block>> checks = new ArrayList<>();
        for (var p : o.entrySet()) {
            String name = p.getKey();
            if (p.getValue().isJsonPrimitive()) {
                String want = p.getValue().getAsString();
                checks.add(b -> want.equals(b.getProperty(name)));
            } else {
                DoublePredicate range = r.bounds(p.getValue());
                checks.add(b -> {
                    String value = b.getProperty(name);
                    if (value == null) return false;
                    try {
                        return range.test(Integer.parseInt(value));
                    } catch (NumberFormatException e) {
                        return false;
                    }
                });
            }
        }
        return b -> checks.stream().allMatch(c -> c.test(b));
    }

    private static List<Map.Entry<DataComponent<?>, Object>> componentValues(JsonObject o, LootReader r) {
        List<Map.Entry<DataComponent<?>, Object>> out = new ArrayList<>();
        for (var f : o.entrySet()) {
            DataComponent<?> component = DataComponent.fromKey(key(f.getKey()));
            if (component == null) throw new LootException("unknown component '" + f.getKey() + "'");
            out.add(Map.entry(component, r.component(component, f.getValue())));
        }
        return out;
    }
}
