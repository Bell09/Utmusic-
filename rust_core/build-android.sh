#!/usr/bin/env bash
set -euo pipefail

# Build rust_core (.so) for Android ABIs and generate UniFFI Kotlin bindings.
# Prerequisites (local machine / CI):
#   rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
#   cargo install cargo-ndk
#   export ANDROID_NDK_HOME=/path/to/ndk/<version>

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
JNI_OUT="$ROOT_DIR/app/src/main/jniLibs"
KT_OUT="$ROOT_DIR/app/build/generated/source/uniffi"

mkdir -p "$JNI_OUT" "$KT_OUT"

export RUSTFLAGS="${RUSTFLAGS:-} -C link-arg=-Wl,-z,max-page-size=16384"

echo "Building libusic_core.so via cargo-ndk..."
cargo ndk \
  -t arm64-v8a \
  -t armeabi-v7a \
  -t x86_64 \
  -o "$JNI_OUT" \
  build --manifest-path "$SCRIPT_DIR/Cargo.toml" --release

echo "Generating UniFFI Kotlin bindings..."
cargo run \
  --manifest-path "$SCRIPT_DIR/Cargo.toml" \
  --features cli \
  --bin uniffi-bindgen \
  -- generate \
  --library "$JNI_OUT/arm64-v8a/libusic_core.so" \
  --language kotlin \
  --out-dir "$KT_OUT" \
  --config "$SCRIPT_DIR/uniffi.toml"

echo "Done!"
echo "  Native libs:     $JNI_OUT"
echo "  Kotlin bindings: $KT_OUT"
