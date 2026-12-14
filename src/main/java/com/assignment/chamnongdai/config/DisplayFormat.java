package com.assignment.chamnongdai.config;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component("displayFormat")
public class DisplayFormat {
    public String date(Object value, Map<String,Object> user) {
        if (value == null) return "—";
        String pattern = switch (String.valueOf(user.get("date_style"))) {
            case "DMY" -> "dd/MM/uuuu";
            case "MDY" -> "MM/dd/uuuu";
            default -> "uuuu-MM-dd";
        };
        if (value instanceof java.sql.Date day) return day.toLocalDate().format(DateTimeFormatter.ofPattern(pattern));
        if (value instanceof LocalDate day) return day.format(DateTimeFormatter.ofPattern(pattern));
        Instant instant = value instanceof java.util.Date datetime ? datetime.toInstant()
            : value instanceof OffsetDateTime datetime ? datetime.toInstant() : null;
        if (instant == null) return value.toString();
        return instant.atZone(ZoneId.of((String)user.get("timezone"))).format(DateTimeFormatter.ofPattern(pattern+" HH:mm z"));
    }

    public String number(Number value, Map<String,Object> user) {
        if (value == null) return "—";
        BigDecimal amount = new BigDecimal(value.toString());
        if ("PLAIN".equals(user.get("number_style"))) return amount.toPlainString();
        var symbols = DecimalFormatSymbols.getInstance(Locale.ROOT);
        if ("KHMER".equals(user.get("number_style"))) symbols.setZeroDigit('០');
        var format = new DecimalFormat("#,##0",symbols);
        format.setMaximumFractionDigits(Math.max(0,amount.scale()));
        format.setMinimumFractionDigits(Math.max(0,amount.scale()));
        return format.format(amount);
    }
}
