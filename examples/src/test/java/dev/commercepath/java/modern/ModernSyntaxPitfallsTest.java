package dev.commercepath.java.modern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.java.modern.PaymentRules.Decision;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Each test pins down one behaviour the java-modern-syntax lesson describes. The compile
 * checks run javac on a source string, so the page never shows an error that javac does
 * not actually give.
 */
class ModernSyntaxPitfallsTest {

    // region new-subtype
    private static final String THREE_KINDS = """
            sealed interface Pay {
                record Card() implements Pay {}
                record Upi() implements Pay {}
                record Wallet() implements Pay {}   // the kind someone just added
            }
            class Receipt {
                static String label(Pay pay) {
                    return switch (pay) {
                        case Pay.Card card -> "card";
                        case Pay.Upi upi -> "UPI";
                        // ARMS
                    };
                }
            }
            """;

    @Test
    void aNewSubtypeBreaksTheBuildUnlessADefaultHidesIt() {
        assertThat(Javac.errors(THREE_KINDS)).containsExactly("compiler.err.not.exhaustive");

        String withDefault = THREE_KINDS.replace("// ARMS", "default -> \"other\";");
        assertThat(Javac.errors(withDefault)).isEmpty();   // compiles: a Wallet prints "other"
    }
    // endregion new-subtype

    // region dominated
    @Test
    void aGeneralCaseBeforeASpecificOneDoesNotCompile() {
        String source = """
                record Card(String network) {}
                class Fees {
                    static int fee(Object o) {
                        return switch (o) {
                            case Card card -> 180;
                            case Card card when card.network().equals("AMEX") -> 250;   // never reached
                            default -> 0;
                        };
                    }
                }
                """;
        assertThat(Javac.errors(source)).containsExactly("compiler.err.pattern.dominated");
    }
    // endregion dominated

    // region compact-assign
    @Test
    void aCompactConstructorCannotAssignTheFields() {
        String source = """
                record Range(int from, int to) {
                    Range {
                        this.from = Math.min(from, to);   // not allowed: reassign the parameter instead
                    }
                }
                """;
        assertThat(Javac.errors(source)).containsExactly("compiler.err.cant.assign.val.to.var");
    }
    // endregion compact-assign

    // region null-selector
    @Test
    void aSwitchWithoutCaseNullThrowsOnNull() {
        assertThatNullPointerException().isThrownBy(() -> PaymentRules.receiptLabel(null));
        assertThat(PaymentRules.check(null, 500_00))   // this switch has case null
                .isEqualTo(new Decision.Declined("Choose a payment method."));
    }
    // endregion null-selector

    // region accessor-throws
    record Parcel(int grams) {
        @Override
        public int grams() {
            throw new IllegalStateException("scale offline");   // legal, but a bad idea
        }
    }

    static String size(Object item) {
        return switch (item) {
            case Parcel(int grams) when grams > 5_000 -> "heavy";
            case Parcel(int grams) -> "light";
            default -> "not a parcel";
        };
    }

    @Test
    void anAccessorThatThrowsInsideARecordPatternBecomesAMatchException() {
        assertThatThrownBy(() -> size(new Parcel(800)))
                .isInstanceOf(MatchException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }
    // endregion accessor-throws

    // region shallow
    record LooseCart(String id, List<String> skus) {}   // no copy in the constructor

    @Test
    void aRecordIsOnlyAsImmutableAsItsComponents() {
        List<String> skus = new ArrayList<>(List.of("RUN-9"));
        LooseCart loose = new LooseCart("c-1", skus);
        Set<LooseCart> seen = new HashSet<>(Set.of(loose));

        skus.add("SOCK-7");   // the caller still holds the list
        assertThat(loose.skus()).containsExactly("RUN-9", "SOCK-7");
        assertThat(seen.contains(loose)).isFalse();   // its hash code changed after it went in

        List<Cart.Line> lines = new ArrayList<>(List.of(new Cart.Line("RUN-9", 1, 3_499_00)));
        Cart cart = new Cart("c-2", lines);   // Cart copies with List.copyOf
        lines.add(new Cart.Line("SOCK-7", 2, 199_00));
        assertThat(cart.lines()).hasSize(1);
    }
    // endregion shallow

    // region array-component
    record Barcode(int[] digits) {}

    @Test
    void arrayComponentsCompareByReference() {
        Barcode a = new Barcode(new int[] {8, 9, 0, 1});
        Barcode b = new Barcode(new int[] {8, 9, 0, 1});
        assertThat(a).isNotEqualTo(b);   // equals compares the two array references
        assertThat(new Barcode(a.digits())).isEqualTo(a);
    }
    // endregion array-component

    // region fall-through
    @SuppressWarnings("fallthrough")   // javac -Xlint:fallthrough would warn here
    static int loyaltyPointsOldStyle(String tier) {
        int points = 0;
        switch (tier) {
            case "GOLD":
                points += 50;   // no break, so it falls through to SILVER
            case "SILVER":
                points += 20;
                break;
            default:
                points += 5;
        }
        return points;
    }

    static int loyaltyPoints(String tier) {
        return switch (tier) {
            case "GOLD" -> 50;
            case "SILVER" -> 20;
            default -> 5;
        };
    }

    /** A switch expression may use the old colon labels too, and then it can still fall through. */
    @SuppressWarnings("fallthrough")
    static int loyaltyPointsWithColons(String tier) {
        int bonus = 0;
        return switch (tier) {
            case "GOLD":
                bonus = 30;   // no yield, so it falls through to SILVER
            case "SILVER":
                yield 20 + bonus;
            default:
                yield 5;
        };
    }

    @Test
    void colonLabelsFallThroughAndArrowLabelsDoNot() {
        assertThat(loyaltyPointsOldStyle("GOLD")).isEqualTo(70);   // a bug: gold earns silver's points too
        assertThat(loyaltyPointsWithColons("GOLD")).isEqualTo(50);   // an expression, but colon labels
        assertThat(loyaltyPoints("GOLD")).isEqualTo(50);
        assertThat(loyaltyPoints("SILVER")).isEqualTo(20);
        assertThat(loyaltyPoints("BRONZE")).isEqualTo(5);
    }
    // endregion fall-through

    // region statement-not-exhaustive
    @Test
    void anOldEnumSwitchStatementNeedNotCoverEveryConstant() {
        String statement = """
                enum Status { PLACED, PAID, SHIPPED }
                class Emails {
                    static String subject(Status status) {
                        String subject = "";
                        switch (status) {
                            case PLACED: subject = "Order received"; break;
                            case PAID: subject = "Payment received"; break;
                        }
                        return subject;   // SHIPPED gets an empty subject, and javac says nothing
                    }
                }
                """;
        assertThat(Javac.errors(statement)).isEmpty();

        String expression = """
                enum Status { PLACED, PAID, SHIPPED }
                class Emails {
                    static String subject(Status status) {
                        return switch (status) {
                            case PLACED -> "Order received";
                            case PAID -> "Payment received";
                        };
                    }
                }
                """;
        assertThat(Javac.errors(expression)).containsExactly("compiler.err.not.exhaustive");
    }
    // endregion statement-not-exhaustive
}
