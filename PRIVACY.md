# Privacy Policy

**Rina Proxy collects nothing. There is no analytics, no telemetry, no crash reporting and no
advertising.**

Last updated: 2026-12-16

## What the app does with your data

| Data | Where it goes |
|------|---------------|
| Proxy profiles (name, host, port, type, TLS flag) | Stored only on your device, in the app's private storage |
| Proxy credentials (username, password) | Stored only on your device, encrypted with an AndroidKeyStore key that never leaves the device |
| Settings (DNS server, MTU, routing mode, rate limits) | Stored only on your device |
| Traffic you tunnel through the app | Goes to the proxy server **you** configured — the developer of Rina Proxy operates no server and never sees it |
| DNS queries | Resolved through your proxy, or directly on your local network, depending on the DNS mode you chose for the profile |
| Log entries (DNS lookups, connection events) | Held in memory only (last 600 entries), never written to disk, cleared by the trash icon in the Logging tab |

## What the app never does

- It never sends your data to the developer or to any third party.
- It never uploads your proxy profiles, settings or logs anywhere.
- It never includes a crash reporter, an analytics SDK or an advertising SDK.
- It never asks for the "installed apps" permission for anything other than resolving the owner
  of a connection for the per-app routing feature.

## Permissions and why they are needed

| Permission | Why |
|------------|-----|
| `INTERNET` | To reach the proxy server you configured |
| `ACCESS_NETWORK_STATE` | To detect that the underlying network changed or dropped |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | To keep the VPN tunnel alive while it is in use (Android's requirement for VPN apps) |
| `POST_NOTIFICATIONS` | To show the tunnel status notification |
| `RECEIVE_BOOT_COMPLETED` | Only if you enable "Start on boot" |
| `QUERY_ALL_PACKAGES` | To list installed apps for the per-app routing screen. A VPN client is a legitimate use of this permission |

## Backups

Your profiles and settings are excluded from Android cloud backup and from device-to-device
transfer, because the encryption key that protects your credentials is bound to the device that
created it.

## Children

Rina Proxy is not directed at children and collects no personal information from anyone.

## Changes to this policy

Material changes will be published in the repository and in the release notes of the version
that introduces them.

## Contact

Questions about this policy: REPLACE_ME_PRIVACY_EMAIL

The published version of this policy lives at: REPLACE_ME_PRIVACY_URL

<!--
For Google Play and F-Droid this file has to be reachable at a public URL.
Either publish this file as a GitHub Pages site, or point the links above at an existing
page that hosts the same text.
-->
