#!/usr/bin/env bash
set -euo pipefail
umask 077
tools="$ANDROID_HOME/build-tools/35.0.0"
apk="out/HHX_Android_v1.0.0.apk"
key="$(mktemp "$RUNNER_TEMP/hhx.XXXXXXXX")"
trap 'rm -f "$key"' EXIT
test -n "$HHX_SIGNING_KEY"
printf '%s' "$HHX_SIGNING_KEY" | base64 --decode > "$key"
unset HHX_SIGNING_KEY
"$tools/apksigner" sign --key "$key" --cert signing-cert.der --v1-signing-enabled true \
  --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false \
  --min-sdk-version 26 --out "$apk" build/aligned.apk
"$tools/apksigner" verify --verbose --print-certs "$apk" | tee out/signature.txt
cert="$(sha256sum signing-cert.der | cut -d' ' -f1)"
grep -Fq "certificate SHA-256 digest: $cert" out/signature.txt
grep -Eq 'Verified using v2 scheme .*true' out/signature.txt
"$tools/zipalign" -c -p 4 "$apk"
"$tools/aapt" dump badging "$apk" | tee out/package.txt
"$tools/aapt" dump xmltree "$apk" AndroidManifest.xml > out/manifest.txt
grep -E 'minSdkVersion|targetSdkVersion' out/manifest.txt
grep -E "^package: name='io.github.nianxiaohh.hhx' versionCode='1' versionName='1.0.0'" out/package.txt
grep -F "launchable-activity: name='io.github.nianxiaohh.hhx.MainActivity'" out/package.txt
grep -Eq "minSdkVersion.*(0x0*1a|[= ]26)$" out/manifest.txt
grep -Eq "targetSdkVersion.*(0x0*23|[= ]35)$" out/manifest.txt
unzip -tq "$apk"
unzip -p "$apk" classes.dex | strings > build/strings.txt
grep -Fq 'https://nianxiao-hh.github.io/hhx/' build/strings.txt
if unzip -Z1 "$apk" | grep -Ei '\.(html?|pk8|pem|p12|jks|keystore)$'; then exit 1; fi
(cd out && sha256sum HHX_Android_v1.0.0.apk | tee SHA256SUMS)
"$tools/apksigner" sign --key "$key" --cert signing-cert.der --out build/verification.apk build/check.apk
