package io.github.term4.polyp.entity;

import net.minestom.server.entity.Entity;
import org.jetbrains.annotations.Nullable;

/** TNT in any body; its blast's kills are its igniter's. */
public interface Lit {

    @Nullable Entity igniter();
}
