package dev.commercepath.dsa.bitsmath;

import java.util.EnumSet;
import java.util.Set;

/**
 * What a back-office user may do, stored as one int in a database column. Each permission owns a
 * fixed bit, written in the code. Reordering, adding or removing constants then never changes
 * what a number already stored means.
 */
public final class Permissions {

    private Permissions() {
    }

    // region model
    public enum Permission {
        VIEW_ORDERS(0),
        REFUND(1),
        EDIT_PRICES(2),
        PUBLISH_PROMOTIONS(3),
        MANAGE_USERS(4);

        private final int bit;                          // stored in the database: never change one

        Permission(int bit) {
            this.bit = bit;
        }

        public int bit() {
            return bit;
        }
    }
    // endregion model

    // region encode
    /** Inside Java code, keep permissions in an EnumSet. Turn them into an int only to store them. */
    public static int encode(Set<Permission> granted) {
        int mask = 0;
        for (Permission p : granted) {
            mask |= 1 << p.bit();
        }
        return mask;
    }

    public static EnumSet<Permission> decode(int mask) {
        EnumSet<Permission> granted = EnumSet.noneOf(Permission.class);
        int known = 0;
        for (Permission p : Permission.values()) {
            known |= 1 << p.bit();
            if ((mask & 1 << p.bit()) != 0) {
                granted.add(p);
            }
        }
        if ((mask & ~known) != 0) {                     // a bit this version does not know: refuse, do not guess
            throw new IllegalArgumentException("Unknown permission bits: " + Integer.toBinaryString(mask & ~known));
        }
        return granted;
    }

    /** True only if every required permission is granted: AND keeps the required bits that are set. */
    public static boolean allows(int mask, Set<Permission> required) {
        int needed = encode(required);
        return (mask & needed) == needed;
    }
    // endregion encode
}
