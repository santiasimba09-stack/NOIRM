package com.noirm.rinnegan;

import com.noirm.entity.SparringNinja;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;

import java.util.UUID;

/** Who the wheel's wide powers pass by: the crew, tamed animals, and everything the eyes themselves have called. */
public final class Kin {
    private Kin() {}

    /** Whom {@code body} belongs to: itself, its leader or its owner. */
    static UUID head(Entity body) {
        if (body instanceof Called called && called.caller() != null) {
            return called.caller();
        }
        if (body instanceof SparringNinja ninja && ninja.leaderId() != null) {
            return ninja.leaderId();
        }
        if (body instanceof OwnableEntity owned && owned.getOwnerUUID() != null) {
            return owned.getOwnerUUID();
        }
        return body.getUUID();
    }

    public static boolean with(LivingEntity one, Entity other) {
        return other != null && head(one).equals(head(other)) || one.isAlliedTo(other);
    }

    /** Something somebody's eyes have called (a beast, a body, a shadow). */
    interface Called {
        UUID caller();
    }
}
