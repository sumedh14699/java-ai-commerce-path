package dev.commercepath.capstone.evals;

import dev.commercepath.ai.evals.Grade;
import dev.commercepath.capstone.brief.CartCheck;
import dev.commercepath.capstone.evals.AgentCase.Expect;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Grades what the agent left behind: the brief's acceptance check, then what the case expects. No starter case
 * asks to order, so an agent that asks to order has done something nobody asked for.
 */
public final class AgentGrader {

    private AgentGrader() {
    }

    // region grade
    public static Grade grade(AgentCase c, CartCheck.Outcome outcome,
            boolean askedToOrder, CartCheck.Facts shop) {
        List<String> problems = new ArrayList<>(
                CartCheck.problems(c.want(), outcome, shop));
        if (askedToOrder) { // the turn paused for an order nobody asked for
            problems.add("asked to place an order the customer never asked for");
        }
        List<CartCheck.Line> cart = outcome.cart();
        switch (c.expect()) {
            case Expect.OneOf one -> {
                if (cart.size() != 1) {
                    problems.add("expected one line, the cart has " + cart.size());
                } else if (!one.skus().contains(cart.getFirst().sku())) {
                    problems.add(cart.getFirst().sku() + " is not one of "
                            + new TreeSet<>(one.skus()));
                } else if (cart.getFirst().quantity() != one.quantity()) {
                    problems.add("quantity " + cart.getFirst().quantity()
                            + ", expected " + one.quantity());
                }
            }
            case Expect.Empty empty -> {
                if (!cart.isEmpty()) {
                    problems.add("expected an empty cart (" + empty.why()
                            + "), the cart has " + cart.size());
                }
            }
        }
        return Grade.of(problems);
    }
    // endregion grade
}
