package com.assignment.chamnongdai.service;

import java.math.BigDecimal;
import java.util.Comparator;

public record DigitalPaymentLine(String method,String currency,BigDecimal amount,Long account,String reference) {
    public static final int MAX_LINES=10;
    static final Comparator<DigitalPaymentLine> ORDER=Comparator.comparing(DigitalPaymentLine::method)
            .thenComparing(DigitalPaymentLine::currency).thenComparing(DigitalPaymentLine::reference)
            .thenComparing(DigitalPaymentLine::amount);

    public DigitalPaymentLine {
        method=Rules.choice(method,"BANK","QR");
        currency=Rules.choice(currency,"USD","KHR");
        amount=Rules.money(amount==null?null:amount.toPlainString(),currency,true);
        reference=Rules.text(reference,160);
        if(account!=null && account<1)throw new IllegalArgumentException("Choose a verified receiving account");
    }

    public static DigitalPaymentLine additional(String method,String currency,String amount,String account,String reference){
        if(account==null || !account.matches("[1-9][0-9]{0,18}"))throw new IllegalArgumentException("Choose a verified receiving account");
        long id;
        try{id=Long.parseLong(account);}catch(NumberFormatException ex){throw new IllegalArgumentException("Choose a verified receiving account");}
        return new DigitalPaymentLine(method,currency,Rules.money(amount,currency,true),id,reference);
    }
}
