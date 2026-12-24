package dev.commercepath.dsa.bitsmath;

import static dev.commercepath.dsa.bitsmath.Permissions.Permission.EDIT_PRICES;
import static dev.commercepath.dsa.bitsmath.Permissions.Permission.MANAGE_USERS;
import static dev.commercepath.dsa.bitsmath.Permissions.Permission.PUBLISH_PROMOTIONS;
import static dev.commercepath.dsa.bitsmath.Permissions.Permission.REFUND;
import static dev.commercepath.dsa.bitsmath.Permissions.Permission.VIEW_ORDERS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.commercepath.dsa.bitsmath.Permissions.Permission;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PermissionsTest {

    // region usage
    @Test
    void storesPermissionsAsOneNumber() {
        int support = Permissions.encode(EnumSet.of(VIEW_ORDERS, REFUND));
        assertThat(support).isEqualTo(0b00011);                 // bits 0 and 1
        assertThat(Permissions.decode(support)).containsExactly(VIEW_ORDERS, REFUND);

        assertThat(Permissions.allows(support, Set.of(REFUND))).isTrue();
        assertThat(Permissions.allows(support, Set.of(REFUND, EDIT_PRICES))).isFalse();   // needs both
        assertThat(Permissions.allows(support, Set.of())).isTrue();

        assertThatIllegalArgumentException().isThrownBy(() -> Permissions.decode(0b100000));   // bit 5: unknown
    }
    // endregion usage

    // region pinned
    /** Stored numbers mean these bits forever. If this test fails, a change would corrupt saved data. */
    @Test
    void bitsNeverChange() {
        assertThat(VIEW_ORDERS.bit()).isEqualTo(0);
        assertThat(REFUND.bit()).isEqualTo(1);
        assertThat(EDIT_PRICES.bit()).isEqualTo(2);
        assertThat(PUBLISH_PROMOTIONS.bit()).isEqualTo(3);
        assertThat(MANAGE_USERS.bit()).isEqualTo(4);
        assertThat(Arrays.stream(Permission.values()).map(Permission::bit).distinct()).hasSize(Permission.values().length);
        assertThat(Arrays.stream(Permission.values()).mapToInt(Permission::bit)).allMatch(bit -> bit >= 0 && bit < 32);
    }
    // endregion pinned

    @Test
    void roundTripsEveryCombination() {
        for (int mask = 0; mask < 1 << Permission.values().length; mask++) {
            assertThat(Permissions.encode(Permissions.decode(mask))).isEqualTo(mask);
        }
        assertThat(Permissions.encode(Set.of())).isZero();
        assertThat(Permissions.decode(0)).isEmpty();
        assertThat(Permissions.encode(EnumSet.allOf(Permission.class))).isEqualTo(0b11111);
        assertThatIllegalArgumentException().isThrownBy(() -> Permissions.decode(-1));          // every bit set
    }
}
