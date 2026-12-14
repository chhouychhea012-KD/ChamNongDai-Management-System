package com.assignment.chamnongdai.service;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

record GiftInput(long guest, BigDecimal cashUsd, BigDecimal cashKhr, BigDecimal digitalUsd,
                 BigDecimal digitalKhr, String method, String refUsd, String refKhr, String item, String note) {
    static GiftInput parse(long guest,String cashUsd,String cashKhr,String digitalUsd,String digitalKhr,
                           String method,String refUsd,String refKhr,String item,String note){
        return parse(guest,cashUsd,cashKhr,digitalUsd,digitalKhr,method,refUsd,refKhr,item,note,false);
    }
    static GiftInput parse(long guest,String cashUsd,String cashKhr,String digitalUsd,String digitalKhr,
                           String method,String refUsd,String refKhr,String item,String note,boolean additionalPayment){
        var cashU=Rules.money(cashUsd,"USD",false);
        var cashK=Rules.money(cashKhr,"KHR",false);
        var bankU=Rules.money(digitalUsd,"USD",false);
        var bankK=Rules.money(digitalKhr,"KHR",false);
        var description=Rules.optional(item,240);
        if(cashU.signum()+cashK.signum()+bankU.signum()+bankK.signum()==0 && description==null && !additionalPayment)
            throw new IllegalArgumentException("Enter a payment or a non-monetary gift.");
        return new GiftInput(guest,cashU,cashK,bankU,bankK,
                bankU.signum()+bankK.signum()==0 ? null : Rules.choice(method,"BANK","QR"),
                bankU.signum()==0 ? null : Rules.text(refUsd,160),
                bankK.signum()==0 ? null : Rules.text(refKhr,160),description,Rules.optional(note,500));
    }

    String fingerprint(){
        return digest(java.util.Arrays.asList(Long.toString(guest),cashUsd.toPlainString(),cashKhr.toPlainString(),
                digitalUsd.toPlainString(),digitalKhr.toPlainString(),method,refUsd,refKhr,item,note));
    }

    String fingerprint(java.util.List<DigitalPaymentLine> digital){
        var fields=new java.util.ArrayList<>(java.util.Arrays.asList("gift-lines-v2",Long.toString(guest),
                cashUsd.toPlainString(),cashKhr.toPlainString(),item,note));
        for(var line:digital.stream().sorted(DigitalPaymentLine.ORDER).toList()){
            fields.add(line.method());fields.add(line.currency());fields.add(line.amount().toPlainString());fields.add(line.reference());
        }
        // Account choices are compared to the original resolved destinations during replay. An omitted legacy
        // account selected its single eligible destination and can still be retried after that account closes.
        return digest(fields);
    }

    private static String digest(java.util.List<String> fields){
        try{
            var hash=MessageDigest.getInstance("SHA-256");
            for(var field:fields){
                byte[] value=field==null ? new byte[0] : field.getBytes(StandardCharsets.UTF_8);
                hash.update(ByteBuffer.allocate(Integer.BYTES).putInt(value.length).array());
                hash.update(value);
            }
            return HexFormat.of().formatHex(hash.digest());
        }catch(NoSuchAlgorithmException unavailable){throw new IllegalStateException(unavailable);}
    }
}
