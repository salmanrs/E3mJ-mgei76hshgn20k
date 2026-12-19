#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEPS="$ROOT/.build"
LIB_DIR="$DEPS/libXray"
LIBXRAY_COMMIT="69def19be2028c4f7f2b638dc46c359808bae525"

mkdir -p "$DEPS" "$ROOT/app/libs"
if [ ! -d "$LIB_DIR/.git" ]; then
  git clone --filter=blob:none https://github.com/XTLS/libXray.git "$LIB_DIR"
fi

git -C "$LIB_DIR" fetch --depth 1 origin "$LIBXRAY_COMMIT"
git -C "$LIB_DIR" checkout --detach "$LIBXRAY_COMMIT"
if ! git -C "$LIB_DIR" apply --reverse --check "$ROOT/scripts/real-ping.patch" 2>/dev/null; then
  git -C "$LIB_DIR" apply "$ROOT/scripts/real-ping.patch"
fi

(
  cd "$LIB_DIR"
  export LIBXRAY_ANDROID_API=28
  python3 build/main.py android
)

cp "$LIB_DIR/libXray.aar" "$ROOT/app/libs/libXray.aar"
echo "Built app/libs/libXray.aar"
