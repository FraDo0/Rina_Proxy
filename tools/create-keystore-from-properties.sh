#!/usr/bin/env bash
# Rebuild the Rina Proxy release keystore using the passwords ALREADY in keystore.properties.
#
#   ./tools/create-keystore-from-properties.sh [--force]
#
# The passwords are read straight from the file and handed to keytool through
# environment variables. They are never echoed, never printed, never stored in
# your shell history.
#
# --force  overwrite an existing keystore. The old one is backed up next to it
#          first (rinaproxy-release.jks.bak-<timestamp>).
#
# Optional certificate fields (defaults shown):
#   --cn "Francis Bayanado" --ou "Rina Proxy" --org "FraDo0" \
#   --city Manila --state "Metro Manila" --country PH

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="$REPO_ROOT/app"
PROPERTIES="$REPO_ROOT/keystore.properties"

CN="Francis Bayanado"; OU="Rina Proxy"; ORG="FraDo0"
CITY="Manila"; STATE="Metro Manila"; COUNTRY="PH"
FORCE=0

while [ $# -gt 0 ]; do
    case "$1" in
        --cn) CN="$2"; shift 2 ;;
        --ou) OU="$2"; shift 2 ;;
        --org) ORG="$2"; shift 2 ;;
        --city) CITY="$2"; shift 2 ;;
        --state) STATE="$2"; shift 2 ;;
        --country) COUNTRY="$2"; shift 2 ;;
        --force) FORCE=1; shift ;;
        *) echo "Unknown option: $1"; exit 1 ;;
    esac
done

[ -f "$PROPERTIES" ] || { echo "ERROR: $PROPERTIES not found."; exit 1; }

# Read a property without echoing it. \r is stripped so CRLF files still work
# (java.util.Properties also ignores it).
get_prop() {
    grep -m1 -E "^$1=" "$PROPERTIES" | cut -d= -f2- | tr -d '\r'
}

STORE_PASS="$(get_prop storePassword)"
KEY_PASS="$(get_prop keyPassword)"
ALIAS="$(get_prop keyAlias)"
STORE_FILE_REL="$(get_prop storeFile)"

if [ -z "$STORE_PASS" ] || [ "$STORE_PASS" = "CHANGE_ME" ]; then
    echo "ERROR: storePassword in keystore.properties is still the placeholder."
    echo "       Put your real keystore password there and run this again."
    exit 1
fi
if [ -z "$KEY_PASS" ] || [ "$KEY_PASS" = "CHANGE_ME" ]; then
    echo "NOTE: keyPassword is the placeholder — using the keystore password for the key too."
    KEY_PASS="$STORE_PASS"
fi
if [ -z "$ALIAS" ] || [ "$ALIAS" = "CHANGE_ME" ]; then ALIAS="rinaproxy"; fi
if [ -z "$STORE_FILE_REL" ] || [ "$STORE_FILE_REL" = "CHANGE_ME" ]; then
    STORE_FILE_REL="../rinaproxy-release.jks"
fi

# Gradle resolves storeFile with file(...) inside the app module, so a relative
# path is relative to app/ — not to the repository root.
case "$STORE_FILE_REL" in
    /*) KEYSTORE="$STORE_FILE_REL" ;;
    *)  KEYSTORE="$APP_DIR/$STORE_FILE_REL" ;;
esac

if [ -f "$KEYSTORE" ]; then
    if [ "$FORCE" -ne 1 ]; then
        echo "ERROR: $KEYSTORE already exists."
        echo "       Re-run with --force to replace it. The existing file is backed up"
        echo "       first, but replacing the key changes the app's signature."
        exit 1
    fi
    BACKUP="$KEYSTORE.bak-$(date +%Y%m%d-%H%M%S)"
    cp -f "$KEYSTORE" "$BACKUP"
    rm -f "$KEYSTORE"
    echo "Existing keystore backed up to: $BACKUP"
fi

# --- JDK (keytool) --------------------------------------------------------
if [ -z "${JAVA_HOME:-}" ] && ! command -v keytool >/dev/null 2>&1; then
    for candidate in "$HOME"/tools/jdk-21* "$HOME"/tools/jdk-17* /usr/lib/jvm/*21* /usr/lib/jvm/*17*; do
        [ -x "$candidate/bin/keytool" ] && JAVA_HOME="$candidate" && break
    done
fi
if [ -n "${JAVA_HOME:-}" ]; then
    export JAVA_HOME
    export PATH="$JAVA_HOME/bin:$PATH"
fi
command -v keytool >/dev/null 2>&1 || { echo "ERROR: keytool not found. Set JAVA_HOME to a JDK."; exit 1; }

echo "==> Creating keystore from keystore.properties"
echo "    keystore : $KEYSTORE"
echo "    alias    : $ALIAS"
echo "    cert     : CN=$CN, OU=$OU, O=$ORG, L=$CITY, ST=$STATE, C=$COUNTRY"
echo "    validity : 10000 days (~27 years)"
echo

export RR_STORE_PASS="$STORE_PASS"
export RR_KEY_PASS="$KEY_PASS"
keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storetype JKS \
    -alias "$ALIAS" \
    -keyalg RSA -keysize 4096 -validity 10000 \
    -dname "CN=$CN, OU=$OU, O=$ORG, L=$CITY, ST=$STATE, C=$COUNTRY" \
    -storepass:env RR_STORE_PASS \
    -keypass:env RR_KEY_PASS
unset RR_STORE_PASS RR_KEY_PASS

# Verify the keystore opens with the same password Gradle will use, and show the
# certificate fingerprint so it can be compared with the published releases.
echo
echo "==> Verifying keystore..."
export RR_STORE_PASS="$STORE_PASS"
keytool -list -v -keystore "$KEYSTORE" -alias "$ALIAS" -storepass:env RR_STORE_PASS >/dev/null 2>&1 \
    || { echo "ERROR: keystore could not be opened with the password from keystore.properties."; exit 1; }
FINGERPRINT="$(keytool -list -v -keystore "$KEYSTORE" -alias "$ALIAS" -storepass:env RR_STORE_PASS 2>/dev/null \
    | grep -m1 'SHA256:' | sed 's/.*SHA256: //')"
unset RR_STORE_PASS

chmod 600 "$KEYSTORE"
echo
echo "==> Keystore created: $KEYSTORE"
echo "    certificate SHA-256: $FINGERPRINT"
echo
echo "The published v1.0.4 release was signed with a different certificate:"
echo "    1cf603eb771048acce33dbfb97ad89ce84e82e9f10a5b13f1c0e890167e6beb2"
echo "If the two differ, an APK signed with this keystore cannot be installed"
echo "over the published build (Android rejects the signature change) and the"
echo "CI secret KEYSTORE_BASE64 has to be replaced with this keystore."
echo
echo "Next: ./gradlew assembleRelease"
