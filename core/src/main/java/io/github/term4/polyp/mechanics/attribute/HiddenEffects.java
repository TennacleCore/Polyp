package io.github.term4.polyp.mechanics.attribute;

import net.minestom.server.entity.LivingEntity;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.potion.TimedPotion;
import net.minestom.server.tag.Tag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Weaker, longer effects waiting under an active one: 26's {@code MobEffectInstance.hiddenEffect}. */
public final class HiddenEffects {

    /** {@code expires} is in the entity's alive ticks. */
    record Layer(int amplifier, long expires, byte flags) {

        private static final long NEVER = Long.MAX_VALUE;

        static Layer of(Potion potion, long start) {
            long expires = potion.duration() == Potion.INFINITE_DURATION ? NEVER : start + potion.duration();
            return new Layer(potion.amplifier(), expires, potion.flags());
        }

        Potion potion(PotionEffect effect, long now) {
            int left = expires == NEVER ? Potion.INFINITE_DURATION : (int) Math.max(0, expires - now);
            return new Potion(effect, amplifier, left, flags);
        }

        boolean sameEffect(Layer o) { return amplifier == o.amplifier && expires == o.expires; }

        private Layer shownAs(Layer in) {
            int shown = in.flags & (Potion.PARTICLES_FLAG | Potion.ICON_FLAG);
            int ambient = flags & in.flags & Potion.AMBIENT_FLAG;
            return new Layer(amplifier, expires, (byte) (shown | ambient | flags & Potion.BLEND_FLAG));
        }
    }

    private static final Tag<Map<PotionEffect, List<Layer>>> HIDDEN = Tag.Transient("polyp:hidden-effects");

    private HiddenEffects() {}

    /** What waits under {@code effect}, weakest first, with the durations left. */
    public static List<Potion> under(LivingEntity entity, PotionEffect effect) {
        long now = entity.getAliveTicks();
        List<Potion> out = new ArrayList<>();
        for (Layer layer : hidden(entity, effect)) {
            if (layer.expires > now) out.addFirst(layer.potion(effect, now));
        }
        return out;
    }

    static List<Layer> hidden(LivingEntity entity, PotionEffect effect) {
        Map<PotionEffect, List<Layer>> all = entity.getTag(HIDDEN);
        return all == null ? List.of() : all.getOrDefault(effect, List.of());
    }

    static void store(LivingEntity entity, PotionEffect effect, List<Layer> layers) {
        Map<PotionEffect, List<Layer>> all = entity.getTag(HIDDEN);
        if (layers.isEmpty()) {
            if (all != null) all.remove(effect);
            return;
        }
        if (all == null) entity.setTag(HIDDEN, all = new HashMap<>());
        all.put(effect, List.copyOf(layers));
    }

    /** The active layer, then everything under it. */
    static List<Layer> chain(LivingEntity entity, TimedPotion active) {
        List<Layer> chain = new ArrayList<>();
        chain.add(Layer.of(active.potion(), active.startingTicks()));
        chain.addAll(hidden(entity, active.potion().effect()));
        return chain;
    }

    /** {@code MobEffectInstance.update}. */
    static List<Layer> update(List<Layer> chain, Layer in) {
        Layer top = chain.getFirst();
        List<Layer> under = chain.subList(1, chain.size());
        List<Layer> out = new ArrayList<>();
        if (in.amplifier > top.amplifier) {
            out.add(in);
            if (in.expires < top.expires) out.add(top);
            out.addAll(under);
        } else if (top.expires < in.expires && in.amplifier == top.amplifier) {
            out.add(in);
            out.addAll(under);
        } else {
            out.add(top.shownAs(in));
            if (top.expires >= in.expires) out.addAll(under);
            else if (under.isEmpty()) out.add(in);
            else out.addAll(update(under, in));
        }
        return out;
    }
}
