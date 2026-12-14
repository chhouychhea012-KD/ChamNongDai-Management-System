package com.assignment.chamnongdai.service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.web.util.UriUtils;

public record GiftFilter(String q,String side,String status,String currency,String method,String groupName,
                         Long station,Long cashier,LocalDate from,LocalDate through,String sort, LocalDateTime since, LocalDateTime until,
                         Boolean ungrouped,Boolean unstationed) {
    public GiftFilter(String q, String side, String status, String currency, String method, String groupName,
                      Long station, Long cashier, LocalDate from, LocalDate through, String sort) {
        this(q, side, status, currency, method, groupName, station, cashier, from, through, sort, null, null,false,false);
    }
    public static final List<String> STATES=List.of("ALL","PENDING_VERIFICATION","PARTIALLY_CONFIRMED","CONFIRMED",
            "REJECTED","VOIDED","PARTIALLY_REFUNDED","REFUNDED","ITEM_RECEIVED");
    public GiftFilter {
        q=Objects.toString(Rules.optional(q,160),"");
        side=Rules.choice(Objects.toString(side,"ALL"),"ALL","BRIDE","GROOM","SHARED");
        status=Rules.choice(Objects.toString(status,"ALL"),STATES.toArray(String[]::new));
        currency=Rules.choice(Objects.toString(currency,"ALL"),"ALL","USD","KHR");
        method=Rules.choice(Objects.toString(method,"ALL"),"ALL","CASH","BANK","QR");
        sort=Rules.choice(Objects.toString(sort,"NEWEST"),"NEWEST","OLDEST","NAME");
        groupName=Rules.optional(groupName,120);
        ungrouped=Boolean.TRUE.equals(ungrouped);
        unstationed=Boolean.TRUE.equals(unstationed);
        if ((ungrouped && groupName!=null) || (unstationed && station!=null))
            throw new IllegalArgumentException("Choose an assigned or unassigned filter.");
        if(from!=null && through!=null && from.isAfter(through))throw new IllegalArgumentException("Check the date range, search and page.");
        if (since != null && until != null && !until.isAfter(since))
            throw new IllegalArgumentException("The end time must follow the start time");
        if ((since != null && since.getNano() != 0) || (until != null && until.getNano() != 0))
            throw new IllegalArgumentException("Use whole seconds for report times");
        if((station!=null && station<=0)||(cashier!=null && cashier<=0))throw new IllegalArgumentException("Invalid selection");
    }
    public static GiftFilter all(){return new GiftFilter(null,null,null,null,null,null,null,null,null,null,null);}
    public boolean lineFilter(){return !"ALL".equals(method) || !"ALL".equals(currency);}
    public Map<String,String> parameters(){
        Map<String,String> params=new LinkedHashMap<>();
        if(!q.isEmpty())params.put("q",q);
        if(!"ALL".equals(side))params.put("side",side);
        if(!"ALL".equals(status))params.put("status",status);
        if(!"ALL".equals(currency))params.put("currency",currency);
        if(!"ALL".equals(method))params.put("method",method);
        if(groupName!=null)params.put("groupName",groupName);
        if(ungrouped)params.put("ungrouped","true");
        if(unstationed)params.put("unstationed","true");
        if(station!=null)params.put("station",station.toString());
        if(cashier!=null)params.put("cashier",cashier.toString());
        if(from!=null)params.put("from",from.toString());
        if(through!=null)params.put("through",through.toString());
        if(since!=null)params.put("since",since.toString());
        if(until!=null)params.put("until",until.toString());
        if(!"NEWEST".equals(sort))params.put("sort",sort);
        return params;
    }
    public String url(String path,int page){
        return url(path,page,Map.of());
    }
    public String url(String path,int page,Map<String,String> selections){
        var params=parameters();
        params.putAll(selections);
        if(page>1)params.put("page",Integer.toString(page));
        if(params.isEmpty())return path;
        var query=new StringJoiner("&");
        params.forEach((k,v)->query.add(k+"="+UriUtils.encode(v,StandardCharsets.UTF_8)));
        return path+"?"+query;
    }
    public String description(){
        var fields=new StringJoiner(" · ");
        parameters().forEach((name,value)->fields.add(name+"="+value));
        return fields.length()==0?"All gifts":fields.toString();
    }
}
