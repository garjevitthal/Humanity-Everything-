
#!/usr/bin/env bash
set -euo pipefail

echo "Checking LifeGuard AI signing key..."

if [ -z "${KEYSTORE_DATA:-}" ]; then
  echo "ERROR: Keystore secret is missing"
  exit 1
fi

if [ -z "${STORE_PASSWORD:-}" ]; then
  echo "ERROR: Store password is missing"
  exit 1
fi

KEY_FILE="$RUNNER_TEMP/lifeguard-release.jks"
B64_FILE="$RUNNER_TEMP/keystore-data.txt"

# Remove whitespace only
printf '%s' "$KEYSTORE_DATA" | tr -d '[:space:]' > "$B64_FILE"

# Validate Base64 characters
if ! grep -Eq '^[A-Za-z0-9+/]*={0,2}$' "$B64_FILE"; then
  echo "ERROR: Invalid Base64 characters"
  exit 1
fi

# Decode the signing key
if ! base64 --decode "$B64_FILE" > "$KEY_FILE"; then
  echo "ERROR: Base64 decoding failed"
  exit 1
fi

if [ ! -s "$KEY_FILE" ]; then
  echo "ERROR: Keystore file is empty"
  exit 1
fi

# Verify keystore and password
keytool -list -keystore "$KEY_FILE" \
  -storepass "$STORE_PASSWORD" >/dev/null

echo "Keystore validation successful."

echo "LIFEGUARD_KEYSTORE_FILE=$KEY_FILE" >> "$GITHUB_ENV"
