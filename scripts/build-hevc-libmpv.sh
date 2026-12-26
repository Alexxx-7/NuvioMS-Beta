#!/usr/bin/env bash
set -euo pipefail

ROOT="${GITHUB_WORKSPACE}/mpv-android-source"
test -d "$ROOT/buildscripts"

# mbedTLS is linked into libmpv.so. Its upstream Android build currently emits
# non-PIC static objects, which fail at the final AArch64 shared-library link.
# Export -fPIC for the mbedTLS build so every object in its static archives is
# valid for inclusion in libmpv.so.
python3 - "$ROOT/buildscripts/scripts/mbedtls.sh" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
source = path.read_text()
needle = '. ../../include/path.sh\n'
replacement = needle + '\n# Required because mbedTLS static archives are linked into libmpv.so.\nexport CFLAGS="${CFLAGS:-} -fPIC"\n'
if 'export CFLAGS="${CFLAGS:-} -fPIC"' not in source:
    if needle not in source:
        raise SystemExit('Could not locate mbedTLS build environment setup')
    source = source.replace(needle, replacement, 1)
path.write_text(source)
PY

# The upstream build keeps FFmpeg lean. Explicitly enable the HEVC decoder and
# parser, then fail the build unless FFmpeg's generated component configuration
# confirms both are compiled in.
python3 - "$ROOT/buildscripts/scripts/ffmpeg.sh" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
source = path.read_text()
needle = '\t--enable-{mbedtls,libdav1d,libxml2} --disable-vulkan\n'
replacement = needle + '\t--enable-decoder=hevc --enable-parser=hevc\n'
if '--enable-decoder=hevc' not in source:
    if needle not in source:
        raise SystemExit('Could not locate FFmpeg configure arguments in upstream mpv-android')
    source = source.replace(needle, replacement, 1)

configure = '../configure "${args[@]}"\n'
check = configure + '''test -s config_components.h
grep -Eq '^#define CONFIG_HEVC_DECODER 1$' config_components.h
grep -Eq '^#define CONFIG_HEVC_PARSER 1$' config_components.h
'''
if 'CONFIG_HEVC_DECODER 1' not in source:
    if configure not in source:
        raise SystemExit('Could not locate FFmpeg configure invocation')
    source = source.replace(configure, check, 1)
path.write_text(source)
PY

# mpv upstream has since incorporated the Android-safe Vulkan function lookup
# in hwdec_vulkan.c. Keep only the still-needed context.c patch section.
python3 - "$ROOT/buildscripts/patches/0001-vulkan-load-vulkan-1.1-functions-via-get_proc_addr.patch" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
patch = path.read_text()
marker = "diff --git a/video/out/vulkan/context.c"
if marker not in patch:
    raise SystemExit("Could not find the Vulkan context patch section")
context_patch = marker + patch.split(marker, 1)[1]
if "GetPhysicalDeviceProperties2" not in context_patch:
    raise SystemExit("The retained Vulkan context patch is incomplete")
path.write_text(context_patch)
PY

cd "$ROOT/buildscripts"
./download.sh > /dev/null
./buildall.sh --arch arm64 mpv
./buildall.sh -n

AAR="$ROOT/lib/build/outputs/aar/lib.aar"
test -s "$AAR" || {
  echo "::error::Upstream build did not produce lib/build/outputs/aar/lib.aar"
  exit 1
}
unzip -l "$AAR" | grep -q 'jni/arm64-v8a/libmpv.so' || {
  echo "::error::Generated AAR has no ARM64 libmpv.so"
  exit 1
}

CONFIG="$(find "$ROOT/buildscripts/deps/ffmpeg" -type f -name config_components.h -print -quit)"
test -n "$CONFIG" || {
  echo "::error::FFmpeg config_components.h was not found"
  exit 1
}
grep -Eq '^#define CONFIG_HEVC_DECODER 1$' "$CONFIG"
grep -Eq '^#define CONFIG_HEVC_PARSER 1$' "$CONFIG"

mkdir -p "$GITHUB_WORKSPACE/composeApp/libs"
cp "$AAR" "$GITHUB_WORKSPACE/composeApp/libs/mpv-android-hevc.aar"
test -s "$GITHUB_WORKSPACE/composeApp/libs/mpv-android-hevc.aar"
echo "Verified HEVC-enabled ARM64 AAR:"
sha256sum "$GITHUB_WORKSPACE/composeApp/libs/mpv-android-hevc.aar"
