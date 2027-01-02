# Account email on FitTrack Mobile and web

The shared backend sends verification, reset links, and successful sign-in and password-change notifications. Refreshing an existing session does not send a sign-in alert. Failed authentication or incomplete TOTP challenges do not send alerts.

Render free web services block SMTP ports 25, 465 and 587. Use Brevo's transactional HTTPS API instead. Set these variables on the backend only:

- MAIL_ENABLED=true
- MAIL_PROVIDER=brevo
- MAIL_BREVO_API_KEY: an API v3 key from your Brevo account, never a mobile build variable
- MAIL_FROM: a sender verified in Brevo
- FRONTEND_BASE_URL: the deployed web origin where the reset and verification routes are served

Redeploy the backend. Test a sign-in, forgot-password request, password reset and authenticated password change using your own test account. Verify Brevo's transactional logs and inbox/spam. A generic forgot-password success response intentionally does not identify whether an account exists or whether the provider accepted the request. Provider errors are logged without message content or credentials. Existing SMTP installations can keep MAIL_PROVIDER=smtp.

No new APK is necessary for the backend notifications. Reset links open the deployed web route.
