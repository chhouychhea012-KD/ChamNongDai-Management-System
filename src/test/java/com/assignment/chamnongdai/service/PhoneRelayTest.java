package com.assignment.chamnongdai.service;

import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class PhoneRelayTest {
    private MockEnvironment configured(String endpoint,String profile){
        var env=new MockEnvironment().withProperty("APP_PHONE_RELAY_URL",endpoint)
            .withProperty("APP_PHONE_RELAY_TOKEN","synthetic-test-credential")
            .withProperty("APP_PHONE_VERIFY_KEY",Base64.getEncoder().encodeToString(new byte[32]));
        env.setActiveProfiles(profile);return env;
    }
    @Test void credentialsAndSecureTransportAreMandatory(){
        assertFalse(new PhoneRelay(new MockEnvironment()).available());
        assertThrows(IllegalArgumentException.class,()->new PhoneRelay(new MockEnvironment().withProperty("APP_PHONE_RELAY_TOKEN","test")));
        assertThrows(IllegalArgumentException.class,()->new PhoneRelay(configured("http://127.0.0.1:9000/sms","prod")));
        assertThrows(IllegalArgumentException.class,()->new PhoneRelay(configured("http://example.test/sms","demo")));
        assertThrows(IllegalArgumentException.class,()->new PhoneRelay(configured("https://user:private@example.test/sms","prod")));
        assertThrows(IllegalArgumentException.class,()->new PhoneRelay(configured("https://example.test/sms?key=synthetic","prod")));
        assertThrows(IllegalArgumentException.class,()->new PhoneRelay(configured("https://example.test/sms","prod").withProperty("APP_PHONE_VERIFY_KEY","dGVzdA==")));
        assertTrue(new PhoneRelay(configured("https://example.test/sms","prod")).available());
        assertTrue(new PhoneRelay(configured("http://127.0.0.1:12345/sms","test")).available());
    }
    @Test void normalizedInternationalNumbersHaveOnlyOneCanonicalForm(){
        assertEquals("+85512233445",PhoneChangeService.normalize(" +855 (12) 233-445 "));
        for(String invalid:new String[]{"","+123","012345678","+85512a34567","+855123456789012345","+00012345678","+85512\n34567"})
            assertThrows(IllegalArgumentException.class,()->PhoneChangeService.normalize(invalid));
    }
}
