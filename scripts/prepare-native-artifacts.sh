#!/usr/bin/env bash
# Prepare the two native dependencies without committing generated binaries.
# Required tools: bash, curl, git, unzip, sha256sum, and an Android NDK.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="${TMPDIR:-/tmp}/eternalvpn-native"
XRAY_VERSION="v26.12.22"
XRAY_SHA256="6dd2e2a0d7a07713790b96109020667594db920153c5a0e924a7dbfa166330e0"
HEV_COMMIT="74a76b9eca60f34b72f333f8664d353a0c9adf20"
API_LEVEL="${API_LEVEL:-26}"
ABI="arm64-v8a"

mkdir -p "$ROOT/libs" "$ROOT/app/src/main/jniLibs/$ABI" "$WORK"

# AndroidLibXrayLite's release artifact is immutable and checksum-pinned.
XRAY_AAR="$WORK/libv2ray.aar"
if [[ ! -f "$XRAY_AAR" ]]; then
  curl --fail --location --retry 3 \
    "https://github.com/2dust/AndroidLibXrayLite/releases/download/$XRAY_VERSION/libv2ray.aar" \
    --output "$XRAY_AAR"
fi
echo "$XRAY_SHA256  $XRAY_AAR" | sha256sum --check
cp "$XRAY_AAR" "$ROOT/libs/libv2ray.aar"

find_ndk() {
  if [[ -n "${ANDROID_NDK:-}" && -x "$ANDROID_NDK/ndk-build" ]]; then
    printf '%s\n' "$ANDROID_NDK"
    return
  fi
  local candidate
  for candidate in "${ANDROID_HOME:-}/ndk"/*; do
    if [[ -x "$candidate/ndk-build" ]]; then
      printf '%s\n' "$candidate"
      return
    fi
  done
  return 1
}

NDK="$(find_ndk || true)"
if [[ -z "$NDK" ]]; then
  # r27d is the upstream hev Android CI toolchain. Keep it outside the repo.
  NDK_ARCHIVE="$WORK/android-ndk-r27d-linux.zip"
  if [[ ! -f "$NDK_ARCHIVE" ]]; then
    curl --fail --location --retry 3 \
      "https://dl.google.com/android/repository/android-ndk-r27d-linux.zip" \
      --output "$NDK_ARCHIVE"
  fi
  if [[ ! -x "$WORK/android-ndk-r27d/ndk-build" ]]; then
    unzip -q "$NDK_ARCHIVE" -d "$WORK"
  fi
  NDK="$WORK/android-ndk-r27d"
fi

HEV_SRC="$WORK/hev-socks5-tunnel"
if [[ ! -d "$HEV_SRC/.git" ]]; then
  rm -rf "$HEV_SRC"
  git init --quiet "$HEV_SRC"
  git -C "$HEV_SRC" remote add origin https://github.com/heiher/hev-socks5-tunnel.git
  git -C "$HEV_SRC" fetch --quiet --depth 1 origin "$HEV_COMMIT"
  git -C "$HEV_SRC" checkout --quiet --detach FETCH_HEAD
fi
ACTUAL_COMMIT="$(git -C "$HEV_SRC" rev-parse HEAD)"
if [[ "$ACTUAL_COMMIT" != "$HEV_COMMIT" ]]; then
  echo "Unexpected hev source commit: $ACTUAL_COMMIT" >&2
  exit 1
fi
git -C "$HEV_SRC" submodule update --init --recursive --quiet

# Upstream's Android.mk builds the shared library and its JNI registration. The
# command-line platform/ABI values override Application.mk's desktop defaults.
# In particular, do not use the released AAR: it declares minSdk 29.
cd "$HEV_SRC"
ln -sfn . jni
NATIVE_OUT="$WORK/hev-output"
rm -rf "$NATIVE_OUT"
mkdir -p "$NATIVE_OUT/libs" "$NATIVE_OUT/obj"
"$NDK/ndk-build" clean >/dev/null 2>&1 || true
"$NDK/ndk-build" \
  APP_MODULES=hev-socks5-tunnel \
  APP_ABI="$ABI" \
  APP_PLATFORM="android-$API_LEVEL" \
  NDK_LIBS_OUT="$NATIVE_OUT/libs" \
  NDK_OUT="$NATIVE_OUT/obj" \
  -j"$(getconf _NPROCESSORS_ONLN)"

HEV_SO="$NATIVE_OUT/libs/$ABI/libhev-socks5-tunnel.so"
test -f "$HEV_SO"
cp "$HEV_SO" "$ROOT/app/src/main/jniLibs/$ABI/libhev-socks5-tunnel.so"

echo "Prepared Xray AAR and hev $ABI JNI library (API $API_LEVEL)."
