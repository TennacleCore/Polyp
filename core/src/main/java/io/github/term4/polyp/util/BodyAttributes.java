package io.github.term4.polyp.util;

import net.minestom.server.collision.BoundingBox;
import net.minestom.server.entity.LivingEntity;
import net.minestom.server.entity.attribute.Attribute;

/** The body attributes Minestom only sends to the client; the server reads them here. */
public final class BodyAttributes {

    private BodyAttributes() {}

    public static double scale(LivingEntity entity) { return entity.getAttributeValue(Attribute.SCALE); }

    public static BoundingBox scaled(BoundingBox box, double scale) {
        return scale == 1.0 ? box : new BoundingBox(box.width() * scale, box.height() * scale, box.depth() * scale);
    }

    public static double gravity(LivingEntity entity) { return entity.getAttributeValue(Attribute.GRAVITY); }

    /** {@code getJumpPower}: the attribute through a float. */
    public static double jumpStrength(LivingEntity entity) { return (float) entity.getAttributeValue(Attribute.JUMP_STRENGTH); }

    public static double stepHeight(LivingEntity entity) { return entity.getAttributeValue(Attribute.STEP_HEIGHT); }
}
