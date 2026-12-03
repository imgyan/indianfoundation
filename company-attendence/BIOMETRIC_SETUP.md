# Biometric attendance integration notes

The current project supports manual check-in/check-out and stores the source as `MANUAL`. It does **not** yet verify fingerprint or face biometrics.

For a secure biometric rollout, choose one of these supported approaches:

1. **Built-in device biometrics (recommended for browser use):** integrate WebAuthn/passkeys (Windows Hello, Touch ID, Android screen lock). The server must issue one-time challenges, store registered public keys, verify assertion signatures, counters and origins, and only then create an attendance session with source `BIOMETRIC`. Serve the application over HTTPS and configure the production relying-party ID/domain.
2. **External fingerprint terminal:** integrate the exact terminal vendor's SDK/API and verify signed device events server-side. A generic USB fingerprint reader is not automatically accessible to a web browser.

Do not treat a JavaScript-only biometric prompt, a browser capability check, or a client-supplied `biometric=true` flag as authentication. Those can be bypassed. The app deliberately keeps attendance marked `MANUAL` until a real server-verified biometric provider is configured.

The project currently uses Spring Boot 4.2 / Spring Security and Java 17. Before enabling biometric check-in in production, configure HTTPS, relying-party origin/domain, credential lifecycle and recovery, consent/retention policy, and test the actual employee devices.
