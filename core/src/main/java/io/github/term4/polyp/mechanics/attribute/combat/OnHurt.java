package io.github.term4.polyp.mechanics.attribute.combat;

/** An armor enchant that answers when its wearer takes a landed attack (Thorns): vanilla {@code doPostAttackEffects}. */
public interface OnHurt {

    void onHurt(HurtContext ctx);
}
