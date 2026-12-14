package com.assignment.chamnongdai.controller;

import com.assignment.chamnongdai.service.DigitalPaymentLine;
import java.util.ArrayList;
import java.util.List;
import org.springframework.util.MultiValueMap;

/** Read repeated form fields without splitting bank references that contain commas. */
public record DigitalLineForm(String method,String currency,String amount,String account,String reference) {
    static List<DigitalLineForm> read(MultiValueMap<String,String> form){
        var names=List.of("lineMethod","lineCurrency","lineAmount","lineAccount","lineReference");
        int count=form.getOrDefault(names.getFirst(),List.of()).size();
        if(count>DigitalPaymentLine.MAX_LINES || names.stream().anyMatch(key->form.getOrDefault(key,List.of()).size()!=count))
            throw new IllegalArgumentException("Complete every digital payment line, up to 10 lines per gift");
        var result=new ArrayList<DigitalLineForm>(count);
        for(int i=0;i<count;i++)result.add(new DigitalLineForm(form.get("lineMethod").get(i),form.get("lineCurrency").get(i),
                form.get("lineAmount").get(i),form.get("lineAccount").get(i),form.get("lineReference").get(i)));
        return result;
    }
    DigitalPaymentLine payment(){return DigitalPaymentLine.additional(method,currency,amount,account,reference);}
}
