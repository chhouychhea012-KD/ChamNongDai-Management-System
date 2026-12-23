package com.assignment.chamnongdai.service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * One online bank payment service. An adapter reports {@link #implemented()} true only after its
 * bank-documented create, callback-authentication and status-query calls are really coded and tested
 * against that bank's sandbox. Until then guests are never offered the provider.
 */
public interface PaymentProvider {
    /** Stored provider code: ABA or ACLEDA. */
    String code();

    /** False until the bank's official API has been implemented here. */
    boolean implemented();

    /** Each celebration owner's own merchant credentials. The secret is never logged or sent to a browser. */
    record Credentials(String merchantId, String secret) {
        @Override public String toString() { return "Credentials[merchantId=" + merchantId + ", secret=***]"; }
    }

    record Order(String reference, String currency, BigDecimal amount, String returnUrl, String callbackUrl,
                 String description) {}

    /** Where to send the guest: the bank's own hosted checkout, QR or deep link. */
    record Checkout(String providerTxnId, String redirectUrl) {}

    /** A bank-authenticated result. {@code state} is one of PAID, FAILED, CANCELLED, EXPIRED, PENDING. */
    record Outcome(String reference, String providerTxnId, String state, BigDecimal amount, String currency) {}

    /** Creates the transaction at the bank. Server side only. */
    Checkout create(Order order, Credentials credentials);

    /** Reads our reference from an UNAUTHENTICATED callback body, only to choose which credentials to verify with. */
    String referenceOf(String body);

    /** Verifies the callback with the bank's documented authentication. Throws if it does not verify. */
    Outcome authenticateCallback(Map<String, String> headers, String body, Credentials credentials);

    /** Asks the bank for the transaction's real status. */
    Outcome queryStatus(Order order, String providerTxnId, Credentials credentials);
}
