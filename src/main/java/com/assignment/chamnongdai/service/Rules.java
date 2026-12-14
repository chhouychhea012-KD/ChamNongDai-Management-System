package com.assignment.chamnongdai.service;
import java.math.*;
import java.util.Set;
public final class Rules {
    private Rules(){}
    public static String text(String value,int max){if(value==null||value.isBlank()||value.trim().length()>max)throw new IllegalArgumentException("Required text (maximum "+max+" characters)");return value.trim();}
    public static String optional(String value,int max){return value==null||value.isBlank()?null:text(value,max);}
    public static String choice(String value,String... allowed){if(value==null||!Set.of(allowed).contains(value))throw new IllegalArgumentException("Invalid selection");return value;}
    private static BigDecimal decimal(String value){
        if(value==null || value.length()>32 || !value.matches("[0-9]+(?:\\.[0-9]+)?"))
            throw new IllegalArgumentException("Enter a decimal number using digits and a decimal point.");
        return new BigDecimal(value);
    }
    public static BigDecimal money(String value,String currency,boolean positive){
        choice(currency,"USD","KHR");
        try{var n=decimal(value).setScale(currency.equals("USD")?2:0,RoundingMode.UNNECESSARY);
            if(n.signum()<0||(positive&&n.signum()==0)||n.compareTo(new BigDecimal("1000000000000"))>=0)throw new IllegalArgumentException("Invalid amount");return n;
        }catch(ArithmeticException|NumberFormatException|NullPointerException ex){throw new IllegalArgumentException("Invalid currency amount or precision");}
    }
    public static BigDecimal rate(String value){try{var n=decimal(value).setScale(4,RoundingMode.UNNECESSARY);if(n.signum()<=0||n.compareTo(new BigDecimal("1000000"))>0)throw new IllegalArgumentException("Invalid exchange rate");return n;}catch(ArithmeticException|NumberFormatException|NullPointerException ex){throw new IllegalArgumentException("Invalid exchange rate");}}
    public static int count(int n){if(n<0||n>10000)throw new IllegalArgumentException("Invalid guest count");return n;}
}
