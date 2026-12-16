# Contributing to Rina Proxy

Thanks for taking the time to help. Bug reports, ideas and pull requests are all welcome.

## Before you start

- Search the existing issues first — the problem may already be known or fixed.
- For a bigger idea, open a feature request before writing code, so the design can be
  discussed before the work.
- Security issues must **not** go through the issue tracker. See [SECURITY.md](SECURITY.md).

## Setting up

Requirements: **JDK 21** and the **Android SDK with platform 36** (Android Gradle Plugin 8.13,
Gradle 9.1, Kotlin 2.2).

```bash
git clone https://github.com/FraDo0/Rina_Proxy.git
cd Rina_Proxy

# Point the SDK at your installation
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew assembleDebug
```

`local.properties` is machine-specific and is never committed. The same is true for
`keystore.properties` and any `*.jks` file — see [Signing](#signing-a-release-build).

## Project layout

```
app/src/main/java/io/github/frado0/rinaproxy/
├── data/       profiles, settings and the encrypted credential storage
├── ui/         Compose screens, components, theme and navigation
├── vpn/        the VpnService, the tunnel engine and the packet handling
│   ├── net/    DNS parsing, IP headers, checksums, routing
│   ├── proxy/  the upstream proxy clients (SOCKS5, HTTP CONNECT) and the tester
│   └── shaper/ rate limiting, fair queuing and upload protection
└── util/       formatting helpers
```

## Code style

- Kotlin, no wildcards in imports, 4-space indentation.
- Compose first: screens in `ui/screens`, reusable pieces in `ui/components`.
- Follow the naming already in the file you are editing — private helpers live at the bottom
  of the file, extension properties near the type they extend.
- Keep the comments about *why* something is done, not about what the next line says.
- Serialised data classes (`data/model/ProxyModels.kt`) need `@Serializable` and a default for
  every field, so older stored settings keep working. Add a migration when you change the
  shape of stored data.

## Tests

```bash
./gradlew test                 # unit tests
./gradlew connectedAndroidTest # instrumented tests (needs a device)
```

New logic in the tunnel engine or the shaper should come with a unit test. UI-only changes can
be verified on a device; please say in the pull request what you tried.

## Pull requests

1. Branch off `master`.
2. Keep the change focused — one topic per pull request.
3. Fill in the pull request template.
4. Update `CHANGELOG.md` if the change is user-facing.
5. Make sure `./gradlew assembleDebug` succeeds.

The CI workflow builds the debug and the release variant on every pull request, so R8 and
resource-shrinking breakage shows up before a release.

## Signing a release build

The release variant reads its signing key from `keystore.properties` in the project root:

```properties
storeFile=../rinaproxy-release.jks
storePassword=
keyAlias=
keyPassword=
```

Create that file yourself and fill in the four values. **Never commit the key, the passwords or
`keystore.properties`** — they are already in `.gitignore`. If you need a key of your own:

```bash
keytool -genkeypair -v -keystore rinaproxy-release.jks -alias rina \
        -keyalg RSA -keysize 4096 -validity 10000
```

If `keystore.properties` is missing, the release variant falls back to the debug key, which is
what F-Droid's build server does. The APK is then unsigned for distribution purposes — never
publish such a build.

## Cutting a release

1. Update `CHANGELOG.md`: rename `[Unreleased]` to the version you are releasing and add an
   empty `[Unreleased]` heading above it.
2. Update `versionName` (and `versionCode`) in `app/build.gradle.kts`.
3. Merge to `master`, then tag: `git tag v1.0.4 && git push origin master --tags`.
4. The `Release` workflow builds the signed APK and the Play bundle, verifies the signature and
   publishes the GitHub release with the checksum file. It needs the repository secrets
   `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## Code of conduct

By participating you agree to abide by the [Code of Conduct](CODE_OF_CONDUCT.md).

## Questions

REPLACE_ME_CONTACT_EMAIL
