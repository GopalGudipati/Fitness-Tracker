package com.fittrack.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

/**
 * Password reset and email verification.
 *
 * <p>Reset requests are enumeration-safe: {@link #requestPasswordReset} behaves identically whether
 * or not the email belongs to an account (a token is only minted and mailed when it does), and the
 * endpoint always answers the same generic acceptance. Mail failures never fail the request — the
 * token is already stored and the user can simply ask again.
 */
@Service
public class AccountRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(AccountRecoveryService.class);
    private static final Duration RESET_TTL = Duration.ofMinutes(30);
    private static final Duration VERIFY_TTL = Duration.ofHours(24);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JdbcTemplate jdbc;
    private final AuthActionTokenService tokens;
    private final AuthMailer mailer;
    private final String frontendBaseUrl;

    public AccountRecoveryService(UserRepository users, PasswordEncoder encoder, JdbcTemplate jdbc,
                                  AuthActionTokenService tokens, AuthMailer mailer,
                                  @Value("${app.frontend-base-url:http://localhost:5173}") String frontendBaseUrl) {
        this.users = users;
        this.encoder = encoder;
        this.jdbc = jdbc;
        this.tokens = tokens;
        this.mailer = mailer;
        this.frontendBaseUrl = stripTrailingSlash(frontendBaseUrl);
    }

    /** Starts a password reset. Unknown emails are silently ignored (see class Javadoc). */
    @Transactional
    public void requestPasswordReset(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        users.findByEmail(email.trim().toLowerCase()).ifPresent(user -> {
            String token = tokens.create(user.getId(), AuthActionTokenService.PURPOSE_PASSWORD_RESET, RESET_TTL);
            sendSafely(user.getEmail(), "Reset your AI FitTrack password",
                    "We received a request to reset the password for your AI FitTrack account.\n\n"
                            + "Open this link within 30 minutes to choose a new password:\n"
                            + frontendBaseUrl + "/reset-password?token=" + token + "\n\n"
                            + "If you did not ask for this, ignore this email — your password has not changed.");
        });
    }

    /** Spends a reset token, sets the new password, and revokes every existing session. */
    @Transactional
    public UUID resetPassword(String rawToken, String newPassword) {
        if (newPassword == null || newPassword.length() < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters");
        }
        UUID userId = tokens.consume(rawToken, AuthActionTokenService.PURPOSE_PASSWORD_RESET);
        User user = users.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired token"));
        user.setPasswordHash(encoder.encode(newPassword));
        users.save(user);
        // A reset is also a "kick every session out" signal: anyone holding an old refresh
        // token (possibly the attacker who prompted the reset) loses access immediately.
        jdbc.update("update refresh_tokens set revoked=true where user_id=CAST(? AS uuid)", userId.toString());
        return userId;
    }

    /** Sends a fresh verification link unless the address is already verified. */
    @Transactional
    public void requestEmailVerification(UUID userId) {
        users.findById(userId).ifPresent(user -> {
            if (user.isEmailVerified()) {
                return;
            }
            String token = tokens.create(user.getId(), AuthActionTokenService.PURPOSE_EMAIL_VERIFY, VERIFY_TTL);
            sendSafely(user.getEmail(), "Verify your AI FitTrack email",
                    "Welcome to AI FitTrack. Confirm this email address within 24 hours:\n\n"
                            + frontendBaseUrl + "/verify-email?token=" + token + "\n\n"
                            + "If you did not create this account, ignore this email.");
        });
    }

    /** Spends a verification token and marks the user's email verified. */
    @Transactional
    public void verifyEmail(String rawToken) {
        UUID userId = tokens.consume(rawToken, AuthActionTokenService.PURPOSE_EMAIL_VERIFY);
        User user = users.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired token"));
        user.setEmailVerified(true);
        users.save(user);
    }

    /** Invoked only after a new session is issued, including any required second factor. */
    public void notifyLogin(UUID userId) {
        notifyAccount(userId, "New sign-in to your AI FitTrack account",
                "Your AI FitTrack account was signed in to successfully.\n\n"
                        + "If this was not you, reset your password and review your active sessions in Profile > Security.");
    }

    /** Invoked after the password transaction commits. */
    public void notifyPasswordChanged(UUID userId) {
        notifyAccount(userId, "Your AI FitTrack password was changed",
                "Your AI FitTrack account password has been changed.\n\n"
                        + "If you did not make this change, reset your password and review your active sessions.");
    }

    private void notifyAccount(UUID userId, String subject, String body) {
        try {
            users.findById(userId).ifPresent(user -> sendSafely(user.getEmail(), subject, body));
        } catch (RuntimeException e) {
            log.warn("Account security notification could not be prepared ({})", e.getClass().getSimpleName());
        }
    }

    private void sendSafely(String to, String subject, String body) {
        try {
            mailer.send(to, subject, body);
        } catch (Exception e) {
            // Never fail the account operation because mail is down; the token remains valid
            // and the user can request another. Never log provider bodies or token links.
            log.warn("Auth mail could not be sent: subject={} error={}", subject, e.getClass().getSimpleName());
        }
    }

    private static String stripTrailingSlash(String value) {
        return value != null && value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
