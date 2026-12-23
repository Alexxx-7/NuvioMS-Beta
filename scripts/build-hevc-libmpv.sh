#!/usr/bin/env bash
set -euo pipefail

ROOT="${RUNNER_TEMP:-/tmp}/mpv-android-hevc"
rm -rf "$ROOT"
git clone --depth 1 --branch library https://github.com/abdallahmehiz/mpv-android.git "$ROOT"

# mbedTLS is linked into libmpv.so. Its upstream Android build currently emits
# non-PIC static objects, which fail at the final AArch64 shared-library link.
# Export -fPIC for the mbedTLS build so every object in its static archives is
# valid for inclusion in libmpv.so.
python3 - "$ROOT/buildscripts/scripts/mbedtls.sh" <<'PY'
from pathlib import Path
import sys

path = Path(sys.argv[1])
source = path.read_text()
needle = '. ../../include/path.sh\\n'
replacement = needle + '\\n# Required because mbedTLS static archives are linked into libmpv.so.\\nexport CFLAGS="${CFLAGS:-} -fPIC"\\n'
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

sudo apt-get update
sudo apt-get install -y \
  build-essential curl git libtool libtool-bin pkg-config python3 python3-pip \
  unzip wget lld clang cmake ninja-build meson autoconf automake yasm nasm \
  texinfo help2man gperf autopoint bison flex gettext
python3 -m pip install --break-system-packages --upgrade "meson>=1.11.0" jsonschema jinja2
hash -r
meson --version
python3 -c 'from importlib.metadata import version; from packaging.version import Version; v=version("meson"); assert Version(v) >= Version("1.11.0"), v; print("Verified Meson", v)'

cd "$ROOT"
export IN_CI=1
export cores="${NUMBER_OF_PROCESSORS:-4}"
(cd buildscripts && ./download.sh)
./buildscripts/buildall.sh --arch arm64 mpv-android

chmod +x ./gradlew
./gradlew :lib:publishToMavenLocal --no-daemon

AAR="$(find "$HOME/.m2/repository/io/github/abdallahmehiz/mpv-android-lib" -type f -name '*.aar' -print -quit)"
if [[ -z "$AAR" ]]; then
  echo "::error::The HEVC-enabled mpv Android AAR was not published to Maven Local."
  exit 1
fi
if ! unzip -l "$AAR" | grep -q 'jni/arm64-v8a/libmpv.so'; then
  echo "::error::Published mpv AAR does not contain the ARM64 libmpv binary."
  exit 1
fi
echo "HEVC-enabled ARM64 libmpv AAR published: $AAR"
sha256sum "$AAR"
