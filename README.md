<p align="center">
  <img src="Rina-Proxy-Logo.png" width="180" alt="Rina Proxy logo">
</p>

<h1 align="center">Rina Proxy</h1>

<p align="center">
  A modern Android VPN-based proxy client with per-app routing, traffic shaping and profile management.
  Built with Kotlin, Jetpack Compose and Material 3.
</p>

<p align="center">
  <a href="https://github.com/FraDo0/Rina_Proxy/actions/workflows/build.yml"><img alt="CI" src="https://github.com/FraDo0/Rina_Proxy/actions/workflows/build.yml/badge.svg"></a>
  <a href="https://github.com/FraDo0/Rina_Proxy/actions/workflows/release.yml"><img alt="Release" src="https://github.com/FraDo0/Rina_Proxy/actions/workflows/release.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/License-MIT-yellow.svg"></a>
  <a href="https://github.com/FraDo0/Rina_Proxy/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/FraDo0/Rina_Proxy?label=Latest%20release&sort=semver"></a>
</p>

---

## Features

- **SOCKS5 and HTTP CONNECT** — upstream proxy profiles with optional TLS, UDP ASSOCIATE for
  SOCKS5, and a per-profile DNS mode (resolved through the proxy, or directly on the local network)
- **Per-app routing** — capture everything, or allow-list / block-list individual apps. The
  allow list works as a kill-switch on Android 12+, where the owner of a connection can be
  resolved; the app tells you when the device is too old to enforce it
- **Encrypted credentials** — the username and password of a profile are encrypted at rest with
  an AES-256-GCM key held in the AndroidKeyStore, which never leaves the device
- **Traffic shaping** — upload/download caps in automatic, manual or unlimited mode, adaptive
  upload protection, deficit round-robin fair queuing and configurable MTU
- **Connection presets** — low latency, balanced and stable, plus auto-recovery and an
  auto-refresh sensitivity setting
- **Live logging** — DNS, TCP and VPN events with filters, a throughput meter and a view that
  follows the live tail
- **Connection testing** — latency and reachability check against the configured proxy
- **Material 3 UI** — Emerald (light) and Obsidian (dark) themes, plus dynamic color on
  Android 12+
- **Start on boot** — optionally bring the tunnel back up after a reboot

## Screenshots

### Themes & connection states

| Emerald Theme (Connected) | Emerald Theme (Disconnected) |
|:-------------------------:|:----------------------------:|
| ![Emerald Connected](Emerald%20Connected.png) | ![Emerald Not Connected](Emerald%20Not%20Connected.png) |

| Obsidian Theme (Connected) | Obsidian Theme (Disconnected) |
|:--------------------------:|:-----------------------------:|
| ![Obsidian Connected](Obsidian%20Connected.png) | ![Obsidian Not Connected](Obsidian%20Not%20Connected.png) |

## Downloads

- **GitHub Releases** — <https://github.com/FraDo0/Rina_Proxy/releases/latest>
  Each release contains the signed APK, a `.sha256` checksum and the Play bundle (`.aab`).
- **F-Droid** — the app is buildable by F-Droid from this repository; the unsigned build it
  produces uses the debug key and is only meant for comparison.

## Requirements

- Android 7.0 (API 24) or newer
- A device that supports VPN clients (`VpnService`)
- Android 12+ for the per-app allow list (kill-switch)
- For development: JDK 21, Android SDK with platform 36

## Building

```bash
# Clone the repository
git clone https://github.com/FraDo0/Rina_Proxy.git
cd Rina_Proxy

# Point the SDK at your installation
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# Build the debug APK
./gradlew assembleDebug

# Build the signed release APK (needs keystore.properties, see below)
./gradlew assembleRelease
```

### Keystore configuration (release builds)

The release variant reads its signing key from `keystore.properties` in the project root. Copy
[`keystore.properties.template`](keystore.properties.template) and fill in the blanks:

```properties
storeFile=../rinaproxy-release.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

`keystore.properties` and the key file are git-ignored — never commit either one. Without the
file the release variant falls back to the debug key, which is what F-Droid's build server
does; such a build must not be published.

### Cutting a release

1. Rename `[Unreleased]` in [`CHANGELOG.md`](CHANGELOG.md) to the version you are releasing and
   add an empty `[Unreleased]` heading above it.
2. Update `versionName` / `versionCode` in [`app/build.gradle.kts`](app/build.gradle.kts).
3. Merge to `master`, then tag: `git tag v1.0.4 && git push origin master --tags`.
4. The `Release` workflow builds the signed APK and the bundle, verifies the signature and
   publishes the GitHub release with the checksum file. It needs the repository secrets
   `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## Architecture

```
app/
├── data/                    # Profiles, settings, encrypted credential storage
│   ├── model/               # Serialisable data classes
│   ├── ProxyRepository.kt   # DataStore-backed profile and settings store
│   ├── ProfileCipher.kt     # AndroidKeyStore encryption for credentials
│   └── AppListRepository.kt # Installed-app enumeration
├── ui/
│   ├── screens/             # Compose screens (Home, Apps, Profiles, Settings, Logging)
│   ├── components/          # Reusable UI components
│   ├── theme/               # Material 3 theming (Color, Type, Theme)
│   ├── MainActivity.kt      # Entry point
│   ├── MainViewModel.kt     # Shared UI state
│   ├── AppsViewModel.kt     # Apps screen state
│   └── Navigation.kt        # Navigation graph
├── vpn/
│   ├── net/                 # Packet handling (DNS, IP headers, checksums, routing)
│   ├── proxy/               # Upstream proxy client (SOCKS5, HTTP CONNECT) and tester
│   ├── shaper/              # Traffic shaping (rate limiter, token bucket, flow scheduler)
│   ├── RinaProxyVpnService.kt    # VpnService implementation
│   ├── TunnelEngine.kt      # Core tunnel logic
│   ├── TcpSession.kt        # TCP session handling
│   ├── UdpSession.kt        # UDP session handling
│   ├── PerAppFirewall.kt    # Per-app allow/block enforcement
│   ├── AppResolver.kt       # Per-app UID resolution
│   ├── VpnState.kt          # VPN connection state
│   ├── AutoRecoveryEngine.kt# Reconnection logic
│   └── VpnNotifications.kt  # Foreground service notifications
└── util/Format.kt           # Formatting utilities
```

## Key components

### VPN service (`RinaProxyVpnService`)

Implements `VpnService` to intercept and route traffic. Handles the TUN device, per-app UID
filtering, the packet read/write loops, and the service lifecycle including reconnection.

### Tunnel engine (`TunnelEngine`)

Core proxy logic: TCP/UDP session multiplexing, proxy protocol handling, DNS interception and
resolution, and the integration with the traffic shaper.

### Traffic shaper (`shaper/`)

- `TokenBucketLimiter` — smooth rate limiting per flow
- `FlowScheduler` — priority-based packet scheduling with deficit round-robin fair queuing
- `AdaptiveUploadProtection` — dynamic upload throttling under congestion
- `SpeedLimitController` — user-configurable bandwidth caps

### Proxy client (`proxy/`)

- `ProxyClient` — SOCKS5 and HTTP CONNECT upstream clients, with optional TLS and full
  certificate and hostname verification
- `ProxyTester` — latency and connectivity verification

## Security

- Credentials are encrypted at rest with a device-bound AndroidKeyStore key and excluded from
  backups.
- The connection to the proxy can be wrapped in TLS; there is no trust-all path.
- The app collects nothing: no analytics, no telemetry, no crash reporting.

See [SECURITY.md](SECURITY.md) for the security model and how to report a vulnerability, and
[PRIVACY.md](PRIVACY.md) for what is stored and what leaves your device.

## Testing

```bash
# Run unit tests
./gradlew test

# Run instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest
```

## Contributing

Pull requests are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md) and the
[Code of Conduct](CODE_OF_CONDUCT.md).

## License

MIT License — see [LICENSE](LICENSE) for details.

## Developer

**Francis Bayanado**
GitHub: [@FraDo0](https://github.com/FraDo0)

## Acknowledgments

- Android `VpnService` API documentation
- Kotlin Coroutines for async flow control
- Jetpack Compose & Material 3 for the modern UI
- kotlinx.serialization for config persistence
