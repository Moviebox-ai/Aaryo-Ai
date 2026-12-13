#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_DIR="$ROOT_DIR/app"
WORK_DIR="${RUNNER_TEMP:-$ROOT_DIR/.build}/sherpa-onnx"
SHERPA_VERSION="v2.0.4"
MODEL_NAME="sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01"
MODEL_ARCHIVE="$WORK_DIR/$MODEL_NAME.tar.bz2"

mkdir -p "$WORK_DIR" "$APP_DIR/libs" "$APP_DIR/src/main/assets"

if [[ ! -f "$APP_DIR/libs/sherpa-onnx.aar" ]]; then
  if [[ ! -d "$WORK_DIR/source/.git" ]]; then
    git clone --depth 1 --branch "$SHERPA_VERSION" https://github.com/k2-fsa/sherpa-onnx.git "$WORK_DIR/source"
  fi

  curl --fail --location --retry 3 \
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/$SHERPA_VERSION/sherpa-onnx-$SHERPA_VERSION-android.tar.bz2" \
    --output "$WORK_DIR/sherpa-android.tar.bz2"
  tar -xjf "$WORK_DIR/sherpa-android.tar.bz2" -C "$WORK_DIR"

  JNI_SOURCE="$WORK_DIR/jniLibs"
  if [[ ! -d "$JNI_SOURCE" ]]; then
    JNI_SOURCE="$WORK_DIR/source/jniLibs"
  fi
  test -d "$JNI_SOURCE"

  JNI_TARGET="$WORK_DIR/source/android/SherpaOnnxAar/sherpa_onnx/src/main/jniLibs"
  mkdir -p "$JNI_TARGET"
  cp -a "$JNI_SOURCE/." "$JNI_TARGET/"

  (
    cd "$WORK_DIR/source/android/SherpaOnnxAar"
    ./gradlew --no-daemon :sherpa_onnx:assembleRelease
  )
  cp "$WORK_DIR/source/android/SherpaOnnxAar/sherpa_onnx/build/outputs/aar/sherpa_onnx-release.aar" \
    "$APP_DIR/libs/sherpa-onnx.aar"
fi

if [[ ! -f "$APP_DIR/src/main/assets/$MODEL_NAME/tokens.txt" ]]; then
  curl --fail --location --retry 3 \
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/kws-models/$MODEL_NAME.tar.bz2" \
    --output "$MODEL_ARCHIVE"
  tar -xjf "$MODEL_ARCHIVE" -C "$APP_DIR/src/main/assets"
fi

MODEL_DIR="$APP_DIR/src/main/assets/$MODEL_NAME"
for required in tokens.txt encoder-epoch-12-avg-2-chunk-16-left-64.onnx decoder-epoch-12-avg-2-chunk-16-left-64.onnx joiner-epoch-12-avg-2-chunk-16-left-64.onnx; do
  test -s "$MODEL_DIR/$required"
done

cat > "$MODEL_DIR/aaru-keywords.txt" <<'EOF'
hey aaru
EOF
