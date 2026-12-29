#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname "$(realpath "$0")")"
exec 9< ./build.sh
flock -n 9 || { echo "Ein Build läuft bereits."; exit 1; }
if [[ -f build.log ]]; then mv -f build.log build.previous.log; fi
exec > >(tee build.log) 2>&1
trap 'rc=$?; echo "Build fehlgeschlagen in Zeile $LINENO (Code $rc). Details in $PWD/build.log"; exit "$rc"' ERR
echo "Stadion DS · $(date -Is) · $(git rev-parse --short HEAD)"
sdk=$(sed -n 's/^sdk.dir=//p' android/local.properties)
export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
tools="$sdk/build-tools/36.0.0"
key="$PWD/signierung"
for f in release.p12 password cert.sha256; do
    [[ -s "$key/$f" ]] || { echo "Signierung fehlt. Siehe SIGNIERUNG.txt"; exit 1; }
done
for tool in apksigner zipalign aapt; do test -x "$tools/$tool"; done
actual=$(keytool -exportcert -alias stadion-ds -keystore "$key/release.p12" \
    -storepass:file "$key/password" | sha256sum | cut -d' ' -f1)
expected=$(<"$key/cert.sha256")
[[ "$actual" == "$expected" ]] || { echo "Falsches Signaturzertifikat."; exit 1; }
echo "Zertifikat geprüft · SHA-256 $actual"
if [[ ${1:-} == --check ]]; then exit 0; fi
export CMAKE_BUILD_PARALLEL_LEVEL="${JOBS:-4}"
android/gradlew -p android --console=plain --max-workers="$CMAKE_BUILD_PARALLEL_LEVEL" \
    --stacktrace :app:assembleRelease
unsigned=android/app/build/outputs/apk/release/app-release-unsigned.apk
mkdir -p apk
tmp=$(mktemp -d apk/.sign.XXXXXXXX)
trap 'rm -f "$tmp/aligned.apk" "$tmp/signed.apk" "$tmp/signed.apk.idsig"; rmdir "$tmp"' EXIT
"$tools/zipalign" -P 16 -f 4 "$unsigned" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$key/release.p12" --ks-key-alias stadion-ds \
    --ks-pass "file:$key/password" --v4-signing-enabled false \
    --out "$tmp/signed.apk" "$tmp/aligned.apk"
"$tools/zipalign" -c -P 16 4 "$tmp/signed.apk"
certs=$("$tools/apksigner" verify --verbose --print-certs "$tmp/signed.apk")
echo "$certs"
grep -Fxq "Signer #1 certificate SHA-256 digest: $expected" <<<"$certs"
package=$("$tools/aapt" dump badging "$tmp/signed.apk" | sed -n '1p')
echo "$package"
grep -Fq "package: name='io.github.exusxt.stadionds'" <<<"$package"
version=$(sed -n "s/.*versionName='\\([^']*\\)'.*/\\1/p" <<<"$package")
[[ "$version" =~ ^[0-9][0-9A-Za-z._+-]*$ ]] || { echo "Ungültige APK-Version."; exit 1; }
[[ "$version" =~ ^(.+)\+stadion\.([0-9]+\.[0-9]+\.[0-9]+)\.g([a-f0-9]+)$ ]] || {
    echo "Stadion-Basis fehlt in der APK-Version."
    exit 1
}
target="apk/Stadion-DS-v${BASH_REMATCH[1]}_Stadion-v${BASH_REMATCH[2]}-${BASH_REMATCH[3]}.apk"
mv -f "$tmp/signed.apk" "$target"
sha256sum "$target"
echo "Fertig · $(date -Is) · $PWD/$target"
