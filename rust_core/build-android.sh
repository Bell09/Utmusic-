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

echo "Building libusic_core.so via cargo-ndk..."
RUSTFLAGS="${RUSTFLAGS:-} -C link-arg=-Wl,-z,max-page-size=16384" cargo ndk \
  -t arm64-v8a \
  -t armeabi-v7a \
  -t x86_64 \
  -o "$JNI_OUT" \
  build --manifest-path "$SCRIPT_DIR/Cargo.toml" --release

echo "Building unstripped host library for UniFFI binding generation..."
cargo build \
  --manifest-path "$SCRIPT_DIR/Cargo.toml" \
  --lib

HOST_LIB="$SCRIPT_DIR/target/debug/libusic_core.so"
if [ ! -f "$HOST_LIB" ] && [ -f "$SCRIPT_DIR/target/debug/libusic_core.dylib" ]; then
  HOST_LIB="$SCRIPT_DIR/target/debug/libusic_core.dylib"
fi

echo "Generating UniFFI Kotlin bindings from $HOST_LIB..."
cargo run \
  --manifest-path "$SCRIPT_DIR/Cargo.toml" \
  --features cli \
  --bin uniffi-bindgen \
  -- generate \
  --library "$HOST_LIB" \
  --language kotlin \
  --out-dir "$KT_OUT" \
  --config "$SCRIPT_DIR/uniffi.toml"

echo "Done!"
echo "  Native libs:     $JNI_OUT"
echo "  Kotlin bindings: $KT_OUT"
