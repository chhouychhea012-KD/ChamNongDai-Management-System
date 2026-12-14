package com.assignment.chamnongdai.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Quantities are validated separately from the amount of loose or unlisted cash. */
public class BanknoteCount {
    public static final List<Integer> USD=List.of(1,2,5,10,20,50,100);
    public static final List<Integer> KHR=List.of(50,100,200,500,1000,2000,5000,10000,15000,20000,30000,50000,100000,200000);
    private Map<Integer,String> usdNotes=new TreeMap<>(), khrNotes=new TreeMap<>();
    private String usdOther="0", khrOther="0";

    public Map<Integer,String> getUsdNotes(){return usdNotes;}
    public Map<Integer,String> getKhrNotes(){return khrNotes;}
    public String getUsdOther(){return usdOther;}
    public String getKhrOther(){return khrOther;}
    public void setUsdOther(String value){usdOther=value;}
    public void setKhrOther(String value){khrOther=value;}

    record Tally(BigDecimal total,BigDecimal other,String json) {}
    Tally tally(String currency){
        boolean usd=Rules.choice(currency,"USD","KHR").equals("USD");
        var notes=usd?usdNotes:khrNotes;
        var allowed=usd?USD:KHR;
        var counted=new TreeMap<Integer,Integer>();
        var other=Rules.money(usd?usdOther:khrOther,currency,false);
        var total=other;
        for(var entry:notes.entrySet()){
            if(!allowed.contains(entry.getKey()))throw new IllegalArgumentException("Unsupported banknote denomination");
            String raw=entry.getValue();
            if(raw==null || raw.isBlank())continue;
            if(!raw.matches("[0-9]{1,6}"))throw new IllegalArgumentException("Enter a whole banknote quantity from 0 to 999999");
            int quantity=Integer.parseInt(raw);
            if(quantity>0){
                counted.put(entry.getKey(),quantity);
                total=total.add(BigDecimal.valueOf((long)entry.getKey()*quantity));
            }
        }
        String json=counted.entrySet().stream().map(e->"\""+e.getKey()+"\":"+e.getValue())
                .collect(Collectors.joining(",","{","}"));
        return new Tally(Rules.money(total.toPlainString(),currency,false),other,json);
    }
}
