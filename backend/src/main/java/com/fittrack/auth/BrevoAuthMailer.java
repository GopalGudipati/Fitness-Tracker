package com.fittrack.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Transactional email via HTTPS, including on hosts that block SMTP. */
@Service
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "true")
@ConditionalOnExpression("'${app.mail.provider:smtp}' == 'brevo'")
public class BrevoAuthMailer implements AuthMailer {
    private final RestClient client;
    private final String apiKey;
    private final String from;

    @Autowired
    public BrevoAuthMailer(@Value("${app.mail.brevo-api-key:}") String apiKey,
                           @Value("${app.mail.from}") String from) {
        this(apiKey, from, createClient());
    }

    BrevoAuthMailer(String apiKey, String from, RestClient client) {
        if (apiKey.isBlank() || from.isBlank() || from.endsWith(".local")) {
            throw new IllegalStateException("Brevo requires MAIL_BREVO_API_KEY and a verified MAIL_FROM");
        }
        this.apiKey = apiKey;
        this.from = from;
        this.client = client;
    }

    private static RestClient createClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().baseUrl("https://api.brevo.com").requestFactory(factory).build();
    }

    @Override
    public void send(String to, String subject, String body) {
        try {
            client.post().uri("/v3/smtp/email")
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("sender", Map.of("email", from, "name", "AI FitTrack"),
                            "to", List.of(Map.of("email", to)),
                            "subject", subject, "textContent", body))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("Brevo mail rejected: HTTP " + e.getStatusCode().value());
        }
    }
}
