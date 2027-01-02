package com.fittrack.auth;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AuthMailDeliveryTest {
    @Test
    void brevoSendsRecoveryAndSecurityMessagesOverHttps() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.brevo.com");
        MockRestServiceServer inbox = MockRestServiceServer.bindTo(builder).build();
        BrevoAuthMailer mailer = new BrevoAuthMailer("fixture-key", "sender@example.test", builder.build());
        for (String subject : new String[]{"Reset password", "New sign-in", "Password changed"}) {
            inbox.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("api-key", "fixture-key"))
                    .andExpect(jsonPath("$.sender.email").value("sender@example.test"))
                    .andExpect(jsonPath("$.to[0].email").value("user@example.test"))
                    .andExpect(jsonPath("$.subject").value(subject))
                    .andExpect(jsonPath("$.textContent").value("fixture body"))
                    .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                            .body("{\"messageId\":\"fixture\"}"));
        }
        for (String subject : new String[]{"Reset password", "New sign-in", "Password changed"}) {
            mailer.send("user@example.test", subject, "fixture body");
        }
        inbox.verify();
    }

    @Test
    void providerFailureDoesNotExposeResponseOrPreventSecurityOperation() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.brevo.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("private-provider-content"));
        BrevoAuthMailer mailer = new BrevoAuthMailer("test-key", "sender@example.test", builder.build());
        assertThatThrownBy(() -> mailer.send("user@example.test", "subject", "body"))
                .hasMessage("Brevo mail rejected: HTTP 401");
        server.verify();
        assertThatThrownBy(() -> new BrevoAuthMailer("", "sender@example.test", builder.build()))
                .hasMessageContaining("MAIL_BREVO_API_KEY");
        UserRepository users = mock(UserRepository.class);
        User user = new User();
        user.setEmail("user@example.test");
        user.setId(UUID.randomUUID());
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        AuthMailer failing = mock(AuthMailer.class);
        doThrow(new IllegalStateException("provider unavailable")).when(failing).send(anyString(), anyString(), anyString());
        AccountRecoveryService recovery = new AccountRecoveryService(users, null, null, null, failing, "https://app.example");
        recovery.notifyLogin(user.getId());
        recovery.notifyPasswordChanged(user.getId());
        verify(failing, times(2)).send(eq(user.getEmail()), anyString(), anyString());
    }

    @Test
    void controllerNotifiesOnlyAfterSuccessfulAuthenticationAndPasswordUpdates() {
        AuthService auth = mock(AuthService.class);
        AccountRecoveryService recovery = mock(AccountRecoveryService.class);
        TotpService totp = mock(TotpService.class);
        GoogleOAuthService google = mock(GoogleOAuthService.class);
        AuthActionTokenService actionTokens = mock(AuthActionTokenService.class);
        AuthController controller = new AuthController(auth, recovery, google, totp, actionTokens);
        UUID id = UUID.randomUUID();
        User user = new User();
        user.setId(id);
        Credentials credentials = new Credentials("user@example.test", "fixture-password");
        Tokens session = new Tokens("access", "refresh", Instant.now(), Map.of("id", id));
        when(auth.authenticate(credentials)).thenReturn(user);
        when(auth.issueTokens(user, "mobile")).thenReturn(session);
        assertThat(controller.login(credentials, "mobile")).isSameAs(session);
        verify(recovery).notifyLogin(id);

        clearInvocations(recovery);
        user.setTotpEnabled(true);
        when(actionTokens.create(eq(id), eq(TotpService.LOGIN_PURPOSE), any())).thenReturn("challenge");
        assertThat(controller.login(credentials, "mobile")).isInstanceOf(Map.class);
        verifyNoInteractions(recovery);
        when(totp.completeLogin("challenge", "123456", "mobile")).thenReturn(session);
        controller.loginTotp(Map.of("tempToken", "challenge", "code", "123456"), "mobile");
        verify(recovery).notifyLogin(id);

        clearInvocations(recovery);
        when(google.login("code", "redirect")).thenReturn(session);
        controller.googleLogin(Map.of("code", "code", "redirectUri", "redirect"));
        verify(recovery).notifyLogin(id);

        clearInvocations(recovery);
        controller.changePassword(id.toString(), Map.of("currentPassword", "old", "newPassword", "new-password"), "Bearer token");
        verify(recovery).notifyPasswordChanged(id);
        clearInvocations(recovery);
        doThrow(new IllegalArgumentException("incorrect")).when(auth).changePassword(eq(id), anyString(), anyString(), anyString());
        assertThatThrownBy(() -> controller.changePassword(id.toString(),
                Map.of("currentPassword", "wrong", "newPassword", "new-password"), "Bearer token"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(recovery);
        when(recovery.resetPassword("token", "new-password")).thenReturn(id);
        controller.resetPassword(Map.of("token", "token", "password", "new-password"));
        verify(recovery).notifyPasswordChanged(id);
    }
}
