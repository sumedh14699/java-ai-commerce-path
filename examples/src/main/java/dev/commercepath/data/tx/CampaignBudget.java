package dev.commercepath.data.tx;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** A promotion with a fixed budget: the discounts given must never add up to more than it. */
public final class CampaignBudget {

    private CampaignBudget() {}

    public static final String SCHEMA = """
            CREATE TABLE redemptions (
                campaign       text   NOT NULL,
                discount_paise bigint NOT NULL
            );
            """;

    // region redeem
    /**
     * Checks what has been spent, then records one more discount if it fits. The check reads rows that this
     * method never updates, so it takes no lock on them, and two of these at once can both pass. Serializable
     * isolation prevents that; so does locking one row per campaign, or keeping a running total that one
     * atomic UPDATE checks and changes.
     */
    public static boolean redeem(Connection connection, String campaign, long discountPaise, long budgetPaise)
            throws SQLException {
        long spent;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COALESCE(SUM(discount_paise), 0) FROM redemptions WHERE campaign = ?")) {
            statement.setString(1, campaign);
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                spent = row.getLong(1);
            }
        }
        if (spent + discountPaise > budgetPaise) {
            return false;
        }
        try (PreparedStatement statement = connection.prepareStatement("INSERT INTO redemptions VALUES (?, ?)")) {
            statement.setString(1, campaign);
            statement.setLong(2, discountPaise);
            statement.executeUpdate();
        }
        return true;
    }
    // endregion redeem
}
