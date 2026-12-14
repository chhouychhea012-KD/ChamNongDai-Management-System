package com.assignment.chamnongdai.service;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

/** A 202 response means accepted for dispatch. A timeout has an unknown delivery outcome. */
@Service
public class PhoneRelay {
    private final URI endpoint;
    private final String token;
    private final byte[] key;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NEVER).build();

    public PhoneRelay(Environment env){
        String url=env.getProperty("APP_PHONE_RELAY_URL","").strip();
        token=env.getProperty("APP_PHONE_RELAY_TOKEN","");
        String configuredKey=env.getProperty("APP_PHONE_VERIFY_KEY","");
        if(url.isEmpty() && token.isEmpty() && configuredKey.isEmpty()){endpoint=null;key=null;return;}
        try{
            URI parsed=URI.create(url);
            boolean loopback="http".equals(parsed.getScheme()) && "127.0.0.1".equals(parsed.getHost()) && env.acceptsProfiles(Profiles.of("demo","test")) && !env.acceptsProfiles(Profiles.of("prod"));
            if((!"https".equals(parsed.getScheme()) && !loopback)||parsed.getHost()==null||parsed.getUserInfo()!=null||
                parsed.getQuery()!=null||parsed.getFragment()!=null||!token.matches("[A-Za-z0-9._~+/=-]{16,1024}"))
                throw new IllegalArgumentException();
            key=Base64.getDecoder().decode(configuredKey);
            if(key.length!=32)throw new IllegalArgumentException();
            endpoint=parsed;
        }catch(IllegalArgumentException ex){throw new IllegalArgumentException("Invalid phone verification relay configuration.");}
    }
    public boolean available(){return endpoint!=null;}
    String digest(String value){
        try{
            var mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        }catch(GeneralSecurityException ex){throw new IllegalStateException("Phone verifier unavailable.");}
    }
    boolean send(UUID id,String phone,String digits,String language){
        // All variable JSON values have closed formats: UUID, normalized E.164, ASCII digits and an allowlisted locale.
        String body="""
            {"request_id":"%s","purpose":"PROFILE_PHONE_CHANGE","to":"%s","code":"%s","locale":"%s","expires_in_seconds":600}
            """.formatted(id,phone,digits,"km".equals(language)?"km":"en");
        var request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(5))
            .header("Authorization","Bearer "+token).header("Content-Type","application/json")
            .header("Idempotency-Key",id.toString()).POST(HttpRequest.BodyPublishers.ofString(body)).build();
        try{return client.send(request,HttpResponse.BodyHandlers.discarding()).statusCode()==202;}
        catch(java.io.IOException ex){return false;}
        catch(InterruptedException ex){Thread.currentThread().interrupt();return false;}
    }
}
