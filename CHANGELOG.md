# Changelog

All notable changes to Rina Proxy are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

<!--
To cut the next release: rename the heading below to "## [x.y.z] - YYYY-MM-DD" and add a
"## [Unreleased]" heading above it with nothing under it.
-->

## [Unreleased]

## [1.0.5] - 2026-12-16

### Fixed

- The notification icon is no longer an empty box. It was a silhouette of the whole
  badge, which is a filled rounded square; it now shows the mark inside the badge,
  drawn per density from `notif.png`.

### Changed

- The app is signed with a new release key. Android rejects an update whose signature
  changed, so the 1.0.4 build has to be uninstalled before 1.0.5 can be installed.
  Stored profiles and proxy credentials are lost with the uninstall: the credential
  encryption key is device-bound and does not survive it.

## [1.0.4] - 2026-12-16

### Added

- Optional TLS to the upstream proxy: the connection to the proxy server can be wrapped in TLS
  with full certificate and hostname verification (`Profiles -> Edit -> Security`). Without it,
  the username and password travel to the proxy in plaintext.
- Proxy credentials are now encrypted at rest with an AES-256-GCM key held in the AndroidKeyStore.
  Existing profiles are migrated automatically on first launch. The key is device-bound, so
  profiles are excluded from cloud backup and from device-to-device transfer.
- The per-app allow list now tells you when the device cannot enforce it (Android 11 and older
  cannot report which app owns a connection, so the kill-switch stays inactive there).

### Changed

- The log view follows the live tail continuously. New lines now flow upward from the bottom
  instead of dropping below the fold, and a "jump to latest" button appears when you scroll
  back into history.

### Fixed

- The auto-scroll to the newest log line no longer stops after a burst of entries.

## [1.0.3] - 2026-12-11

- First public release.
