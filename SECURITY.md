# Security Policy

## Supported versions

| Version | Supported |
|---------|-----------|
| 1.0.x   | Yes      |
| < 1.0   | No       |

## Reporting a vulnerability

Please report security issues privately. **Do not open a public issue for a vulnerability.**

**Preferred — GitHub private vulnerability reporting:**
<https://github.com/FraDo0/Rina_Proxy/security/advisories/new>

**Email:** REPLACE_ME_SECURITY_EMAIL

If private reporting is not enabled on the repository yet, use the email address above.

### What to include

- The version of Rina Proxy and the Android build
- The steps to reproduce, and what you expected to happen
- The relevant lines from the Logging tab (it never contains your proxy password)
- If possible, the profile type (SOCKS5 / HTTP CONNECT) and whether "Connect over TLS" was on

### What to expect

| Stage | Target time |
|-------|-------------|
| Acknowledgement | 3 days |
| First assessment | 10 days |
| Fix or mitigation plan | 30 days |

I will keep you updated while the report is being worked on, and credit you in the release
notes unless you would rather stay anonymous. Please give me a reasonable amount of time to
release a fix before disclosing the issue publicly.

## Security model

Understanding what the app does and does not protect is part of using it safely.

- **The proxy credentials** are encrypted at rest with an AES-256-GCM key generated inside the
  AndroidKeyStore. The key is bound to the device and never leaves it, so the stored ciphertext
  cannot be decrypted on another device. Backups (cloud and device transfer) exclude the
  profiles for the same reason.
- **The connection to the proxy** is plaintext unless you enable "Connect over TLS" in the
  profile editor. With TLS enabled, the app verifies the server certificate and the hostname;
  there is no trust-all path. Without it, your username and password are readable by anyone on
  the path between your device and the proxy.
- **Your traffic** is handed to the proxy server you configured. Rina Proxy does not operate,
  inspect or log that traffic, and it has no server-side component.
- **DNS** is resolved either through the proxy or directly on the local network, depending on
  the per-profile DNS mode. In the direct mode, the local network can see your DNS queries.
- **The app collects nothing.** There is no analytics, no crash reporting, no telemetry and no
  network call other than the one you asked for. See [PRIVACY.md](PRIVACY.md).
- **The log buffer** keeps the last 600 entries in memory. It is cleared when you tap the trash
  icon and is never written to disk.
