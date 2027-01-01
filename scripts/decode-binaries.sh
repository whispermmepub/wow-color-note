#!/bin/sh
# Decode binary files that are stored base64-encoded in this repo.
#
# Why: the GitHub connector used to save this source accepts UTF-8 text
# only (and rejects large requests), so libwowasr.so (3 ABIs, reused
# from the shipped v1.1.2 APK) and gradle-wrapper.jar are stored as
# .b64.partNN text chunks. This script restores the exact original
# bytes and verifies SHA-256. Gradle builds also decode the .so files
# automatically (see app/build.gradle.kts), so this script is mainly
# needed once for gradle-wrapper.jar before the first ./gradlew run.
set -eu
cd "$(dirname "$0")/.."

decode() {
  pattern="$1"; dst="$2"; want="$3"
  mkdir -p "$(dirname "$dst")"
  cat $pattern | base64 -d > "$dst.tmp"
  got=$(sha256sum "$dst.tmp" | cut -d' ' -f1)
  if [ "$got" != "$want" ]; then
    echo "SHA-256 mismatch for $dst: got $got want $want" >&2
    rm -f "$dst.tmp"
    exit 1
  fi
  mv "$dst.tmp" "$dst"
  echo "decoded $dst (sha256 ok)"
}

decode 'native-libs/arm64-v8a/libwowasr.so.b64.part*' \
  app/src/main/jniLibs/arm64-v8a/libwowasr.so \
  422dc0b5796822c107c3a2b12c006465f1af97faadb44855a3c8a5811364b093
decode 'native-libs/armeabi-v7a/libwowasr.so.b64.part*' \
  app/src/main/jniLibs/armeabi-v7a/libwowasr.so \
  f9edce5c81f3532a925c914a0ba49d24d8f59afbba0a5dddf3bd1cda44d282a3
decode 'native-libs/x86_64/libwowasr.so.b64.part*' \
  app/src/main/jniLibs/x86_64/libwowasr.so \
  ca586a70c81f29dea7cec9932a73703e0aba382d84627ef5b9e4a503591e5d93
decode 'gradle/wrapper/gradle-wrapper.jar.b64.part*' \
  gradle/wrapper/gradle-wrapper.jar \
  2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046
