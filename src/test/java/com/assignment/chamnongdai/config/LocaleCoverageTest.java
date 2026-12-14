package com.assignment.chamnongdai.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocaleCoverageTest {
    private static final Pattern MESSAGE=Pattern.compile("#\\{([a-zA-Z][a-zA-Z0-9_.-]*)(?:\\}|\\()");
    private static final Path RESOURCES=Path.of("src","main","resources");

    private Properties load(String filename) throws IOException {
        var values=new Properties();
        try(Reader input=Files.newBufferedReader(RESOURCES.resolve(filename),StandardCharsets.UTF_8)) {values.load(input);}
        return values;
    }
    @Test void englishAndKhmerContainEveryExplicitTemplateKey() throws IOException {
        var english=load("messages.properties");
        var khmer=load("messages_km.properties");
        assertEquals(english.stringPropertyNames(),khmer.stringPropertyNames());
        try(var pages=Files.walk(RESOURCES.resolve("templates"))) {
            for(var page:pages.filter(p->p.toString().endsWith(".html")).toList()) {
                String html;
                try {
                    html=Files.readString(page);
                } catch (java.nio.charset.CharacterCodingException invalidEncoding) {
                    throw new AssertionError("Invalid UTF-8 template: "+page,invalidEncoding);
                }
                var keys=MESSAGE.matcher(html);
                while(keys.find()) {
                    String key=keys.group(1);
                    assertNotNull(english.getProperty(key),()->page+" references missing "+key);
                    assertFalse(khmer.getProperty(key).isBlank(),()->"Empty Khmer translation for "+key);
                }
            }
        }
    }
    @Test void localizesFeedbackAndCodesWithoutOverwritingUnknownText() {
        var text=new UiText();
        var km=Locale.forLanguageTag("km");
        assertEquals("កំពុងដំណើរការ",text.code("ACTIVE",km));
        assertEquals("ACTIVE",text.code("ACTIVE",Locale.ENGLISH));
        assertTrue(text.message("Required text (maximum 35 characters)",km).contains("35"));
        assertFalse(text.message("Invalid amount",km).contains("Invalid"));
        assertEquals("Unrecognized user text",text.message("Unrecognized user text",km));
    }
}
