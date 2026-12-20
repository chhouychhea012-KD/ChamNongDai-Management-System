package com.assignment.chamnongdai.service;

import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * ACLEDA TOANCHET Pay (KHQR / deep link / Get Transaction Status).
 * Deliberately not implemented: the request-signing, callback-authentication and status-query rules must come
 * from the bank's merchant documentation, and nothing here guesses them.
 */
@Component
public class AcledaProvider implements PaymentProvider {
    private static final String WAITING = "This payment method is not available yet.";

    @Override public String code() { return "ACLEDA"; }
    @Override public boolean implemented() { return false; }
    @Override public Checkout create(Order order, Credentials credentials) { throw new IllegalArgumentException(WAITING); }
    @Override public String referenceOf(String body) { throw new IllegalArgumentException(WAITING); }
    @Override public Outcome authenticateCallback(Map<String, String> headers, String body, Credentials credentials) {
        throw new IllegalArgumentException(WAITING);
    }
    @Override public Outcome queryStatus(Order order, String providerTxnId, Credentials credentials) {
        throw new IllegalArgumentException(WAITING);
    }
}
