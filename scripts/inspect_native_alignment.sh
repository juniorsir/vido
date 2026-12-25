#!/usr/bin/env bash
set -euo pipefail

# Inspect ELF architecture, DT_NEEDED dependencies, PIE status, and 16 KB page alignment
# Usage: ./scripts/inspect_native_alignment.sh path/to/app-debug.apk

APK_PATH="${1:-app/build/outputs/apk/debug/app-debug.apk}"
NDK_ROOT="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"

if [[ ! -f "$APK_PATH" ]]; then
  echo "ERROR: APK not found at $APK_PATH"
  exit 1
fi

READELF="$(command -v llvm-readelf || true)"
if [[ -z "$READELF" && -n "$NDK_ROOT" ]]; then
  READELF="$(find "$NDK_ROOT/toolchains/llvm/prebuilt" -name llvm-readelf -type f | head -n 1 || true)"
fi
if [[ -z "$READELF" ]]; then
  READELF="$(command -v readelf || true)"
fi

if [[ -z "$READELF" ]]; then
  echo "ERROR: llvm-readelf/readelf not found. Install Android NDK or binutils."
  exit 1
fi

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

echo "Extracting native libraries from $APK_PATH ..."
unzip -q "$APK_PATH" 'lib/*/*.so' -d "$TMP_DIR" || {
  echo "No lib/*/*.so entries found."
  exit 1
}

FAIL_COUNT=0
while IFS= read -r so_file; do
  rel="${so_file#"$TMP_DIR/"}"
  echo "=== $rel ==="
  "$READELF" -h "$so_file" | grep -E "Class:|Machine:|Type:" || true
  "$READELF" -d "$so_file" | grep -E "NEEDED|SONAME" || true
  align_lines="$("$READELF" -l "$so_file" | awk '/LOAD/{print $0}')"
  echo "$align_lines"
  # Check 64-bit libraries for 16 KB (0x4000) alignment
  if [[ "$rel" == lib/arm64-v8a/* || "$rel" == lib/x86_64/* ]]; then
    if echo "$align_lines" | grep -qE "0x1000$|0x2000$"; then
      echo "  [WARN] Sub-16KB PT_LOAD alignment detected in $rel"
      FAIL_COUNT=$((FAIL_COUNT + 1))
    else
      echo "  [OK] 16KB+ alignment check passed for $rel"
    fi
  fi
done < <(find "$TMP_DIR/lib" -name '*.so' | sort)

if [[ "$FAIL_COUNT" -gt 0 ]]; then
  echo "Completed with $FAIL_COUNT 16KB alignment warning(s). Check nested archives (e.g., libffmpeg.zip.so) separately."
else
  echo "All inspected top-level 64-bit ELF libraries meet >=16KB PT_LOAD alignment."
fi
