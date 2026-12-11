# Rina Proxy

A modern Android VPN-based proxy application with per-app routing, traffic shaping, and profile management. Built with Kotlin, Jetpack Compose, and Material 3.

## Features

- **Per-App Proxy Routing** — Select which apps use the proxy via Android's `VpnService` API
- **Multiple Proxy Profiles** — Create, edit, and switch between proxy configurations (HTTP, SOCKS5, Shadowsocks)
- **Traffic Shaping** — Token bucket rate limiting, adaptive upload protection, and flow scheduling
- **Real-time Logging** — Live tunnel logs with filtering and export
- **Connection Testing** — Built-in proxy latency and connectivity testing
- **Material 3 UI** — Clean, responsive interface with dark mode support
- **Boot Persistence** — Auto-reconnect on device boot
- **Low Latency** — Optimized TCP/UDP session handling with custom packet processing

## Screenshots

### Themes & Connection States

| Emerald Theme (Connected) | Emerald Theme (Disconnected) |
|:-------------------------:|:----------------------------:|
| ![Emerald Connected](Emerald%20Connected.png) | ![Emerald Not Connected](Emerald%20Not%20Connected.png) |

| Obsidian Theme (Connected) | Obsidian Theme (Disconnected) |
|:--------------------------:|:-----------------------------:|
| ![Obsidian Connected](Obsidian%20Connected.png) | ![Obsidian Not Connected](Obsidian%20Not%20Connected.png) |

*The app supports multiple Material 3 dynamic color themes (Emerald, Obsidian) with distinct connected/disconnected states.*

## Requirements

- Android 7.0+ (API 24)
- Device with VPN permission support
- For development: JDK 21, Android SDK 36

## Building

```bash
# Clone the repository
git clone https://github.com/FraDo0/Rina_Proxy.git
cd Rina_Proxy

# Build debug APK
./gradlew assembleDebug

# Build release APK (requires keystore.properties)
./gradlew assembleRelease
```

### Keystore Configuration (Release Builds)

Create `keystore.properties` in the project root (not committed):

```properties
storeFile=path/to/keystore.jks
storePassword=your_store_password
keyAlias=your_key_alias
keyPassword=your_key_password
```

## Architecture

```
app/
├── data/                    # Repositories (Proxy, AppList)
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
│   ├── proxy/               # Proxy client implementations
│   ├── shaper/              # Traffic shaping (rate limiter, token bucket, flow scheduler)
│   ├── RinaProxyVpnService.kt    # VpnService implementation
│   ├── TunnelEngine.kt      # Core tunnel logic
│   ├── TcpSession.kt        # TCP session handling
│   ├── UdpSession.kt        # UDP session handling
│   ├── AppResolver.kt       # Per-app UID resolution
│   ├── VpnState.kt          # VPN connection state
│   ├── AutoRecoveryEngine.kt# Reconnection logic
│   └── VpnNotifications.kt  # Foreground service notifications
└── util/Format.kt           # Formatting utilities
```

## Key Components

### VPN Service (`RinaProxyVpnService`)
Implements `VpnService` to intercept and route traffic. Handles:
- TUN device creation and management
- Per-app UID filtering
- Packet read/write loops
- Lifecycle and reconnection

### Tunnel Engine (`TunnelEngine`)
Core proxy logic:
- TCP/UDP session multiplexing
- Proxy protocol handling (CONNECT, SOCKS5, Shadowsocks)
- DNS interception and resolution
- Integration with traffic shaper

### Traffic Shaper (`shaper/`)
- `TokenBucketLimiter` — Smooth rate limiting per flow
- `FlowScheduler` — Priority-based packet scheduling
- `AdaptiveUploadProtection` — Dynamic upload throttling under congestion
- `SpeedLimitController` — User-configurable bandwidth caps

### Proxy Protocols (`proxy/`)
- `ProxyClient` — Abstract base with HTTP CONNECT, SOCKS5, Shadowsocks implementations
- `ProxyTester` — Latency and connectivity verification

## Testing

```bash
# Run unit tests
./gradlew test

# Run instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest
```

## License

MIT License — see [LICENSE](LICENSE) for details.

## Developer

**Francis Bayanado**  
GitHub: [@FraDo0](https://github.com/FraDo0)

## Acknowledgments

- Android `VpnService` API documentation
- Kotlin Coroutines for async flow control
- Jetpack Compose & Material 3 for modern UI
- kotlinx.serialization for config persistence