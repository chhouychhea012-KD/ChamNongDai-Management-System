package com.assignment.chamnongdai.config;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Localizes application-generated feedback and domain codes while preserving stored record data. */
@Component("uiText")
public class UiText {
    private static final Pattern LENGTH_ERROR=Pattern.compile("Required text \\(maximum ([0-9]+) characters\\)");
    private static final Map<Pattern,String> PARAMETERS=Map.of(
        LENGTH_ERROR,"feedback.maximum",
        Pattern.compile("Invalid column count at row ([0-9]+)"),"feedback.columns",
        Pattern.compile("Invalid family history entry at row ([0-9]+)"),"feedback.history",
        Pattern.compile("Choose a verified (USD|KHR) receiving account[.] Owners can configure accounts from Reports[.]"),"feedback.account");
    private final ResourceBundle khmer=ResourceBundle.getBundle("messages",Locale.forLanguageTag("km"));
    private final Map<String,String> messages;
    public UiText() {
        var english=ResourceBundle.getBundle("messages",Locale.ROOT);
        var index=new HashMap<String,String>();
        for(String key:english.keySet())
            if(key.startsWith("validation.") || key.startsWith("ui.") || key.startsWith("feedback."))
                index.put(english.getString(key),key);
        messages=Map.copyOf(index);
    }
    public Object code(Object input,Locale locale) {
        if(input==null || !"km".equals(locale.getLanguage())) return input;
        String value=input.toString();
        if(!value.matches("[A-Za-z0-9_]{1,60}")) return input;
        String key="code."+value.toLowerCase(Locale.ROOT).replace('_','.');
        return khmer.containsKey(key)?khmer.getString(key):input;
    }
    public String message(Object input,Locale locale) {
        if(input==null) return null;
        String value=input.toString();
        if(!"km".equals(locale.getLanguage())) return value;
        String key=messages.get(value);
        if(key!=null) return khmer.getString(key);
        for(var entry:PARAMETERS.entrySet()) {
            var match=entry.getKey().matcher(value);
            if(match.matches()) return new java.text.MessageFormat(khmer.getString(entry.getValue()),locale).format(new Object[]{match.group(1)});
        }
        return value;
    }
}

