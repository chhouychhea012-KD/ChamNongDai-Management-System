package com.assignment.chamnongdai.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class NoticeRelay {
    private final URI base;
    private final String token;
    private final Set<String> channels;

    public NoticeRelay(@Value("${APP_NOTICE_RELAY_URL:}") String url,
                       @Value("${APP_NOTICE_RELAY_TOKEN:}") String token,
                       @Value("${APP_NOTICE_RELAY_CHANNELS:}") String enabled,
                       @Value("${spring.profiles.active:}") String profiles) {
        channels = enabled.isBlank() ? Set.of() : Set.copyOf(Arrays.stream(enabled.split(",", -1)).map(String::strip).toList());
        if (!Set.of("TELEGRAM","SMS").containsAll(channels)) throw new IllegalArgumentException("Unknown notice channel.");
        this.token = token;
        if (channels.isEmpty()) { base = null; return; }
        URI uri;
        try {
            uri=URI.create(url.endsWith("/") ? url : url + "/");
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Invalid notice relay endpoint.");
        }
        var active = Arrays.stream(profiles.split(",")).map(String::strip).toList();
        boolean local = !active.contains("prod") && (active.contains("demo") || active.contains("test"))
            && Set.of("127.0.0.1","[::1]").contains(java.util.Objects.toString(uri.getHost(),""));
        if (uri.getHost()==null || uri.getUserInfo()!=null || uri.getQuery()!=null || uri.getFragment()!=null ||
            !("https".equals(uri.getScheme()) || (local && "http".equals(uri.getScheme()))) || token.length()<16 || token.isBlank()) {
            throw new IllegalArgumentException("Configure the authorized notice relay endpoint and credential.");
        }
        base = uri;
    }

    public Set<String> channels() { return channels; }

    public String claim(String channel, String grant, long actor) throws IOException {
        if (!channels.contains(channel) || grant==null || !grant.matches("[A-Za-z0-9_-]{16,256}"))
            throw new IllegalArgumentException("Invalid channel or connection code.");
        String alias = request("claim", Map.of("channel",channel,"grant",grant,"account",Long.toString(actor)));
        if (!alias.matches("[A-Za-z0-9_-]{8,120}")) throw new IOException("The relay did not confirm the subscription.");
        return alias;
    }

    public String deliver(String channel, String alias, UUID id, String locale) throws IOException {
        String result = request("deliver", Map.of("channel",channel,"subscription",alias,"delivery_id",id.toString(),
            "template","INBOX_NOTICE","locale","km".equals(locale) ? "km" : "en"));
        if (!Set.of("DELIVERED","PENDING","FAILED").contains(result)) throw new IOException("Unknown delivery status.");
        return result;
    }

    private String request(String path, Map<String,String> fields) throws IOException {
        String body = fields.entrySet().stream().map(e -> e.getKey() + "=" +
            URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        var connection = (HttpURLConnection) base.resolve(path).toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(3000);
        connection.setReadTimeout(4000);
        connection.setRequestMethod("POST");
        connection.setRequestProperty("Authorization","Bearer " + token);
        connection.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
        connection.setFixedLengthStreamingMode(data.length);
        connection.setDoOutput(true);
        try {
            try (var stream = connection.getOutputStream()) { stream.write(data); }
            if (connection.getResponseCode()!=200)
                throw new IOException("The notice relay is unavailable or declined the request.");
            try (var stream = connection.getInputStream()) {
                byte[] value = stream.readNBytes(257);
                if (value.length>256) throw new IOException("Invalid notice relay response.");
                return new String(value,StandardCharsets.US_ASCII).strip();
            }
        } finally {
            connection.disconnect();
        }
    }
}
