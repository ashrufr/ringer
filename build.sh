#!/bin/bash
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
TOOLS_DIR="${SCRIPT_DIR}/.tools"
ANDROID_HOME="${TOOLS_DIR}/android-sdk"
JAVA_HOME="${TOOLS_DIR}/jdk-17.0.2"
CMDLINE_TOOLS_URL="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"
JAVA_URL="https://download.java.net/java/GA/jdk17.0.2/dfd4a8d0985749f896bed50d7138ee7f/8/GPL/openjdk-17.0.2_linux-x64_bin.tar.gz"

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

log() { echo -e "${GREEN}[RINGER]${NC} $1"; }
warn() { echo -e "${YELLOW}[WARN]${NC} $1"; }
err() { echo -e "${RED}[ERROR]${NC} $1"; exit 1; }

# --- Install Java (local, no sudo) ---
install_java() {
    if [ -x "${JAVA_HOME}/bin/java" ]; then
        log "Java already installed"
        return
    fi

    log "Installing OpenJDK 17 locally..."
    mkdir -p "${TOOLS_DIR}"
    curl -sL "${JAVA_URL}" -o /tmp/openjdk17.tar.gz
    tar -xzf /tmp/openjdk17.tar.gz -C "${TOOLS_DIR}"
    rm /tmp/openjdk17.tar.gz
    log "Java installed to ${JAVA_HOME}"
}

# --- Install Android SDK ---
install_android_sdk() {
    if [ -d "${ANDROID_HOME}/cmdline-tools/latest/bin" ]; then
        log "Android SDK cmdline-tools already present"
        return
    fi

    log "Downloading Android SDK command-line tools..."
    mkdir -p "${ANDROID_HOME}/cmdline-tools"
    curl -sL "${CMDLINE_TOOLS_URL}" -o /tmp/cmdline-tools.zip
    unzip -q -o /tmp/cmdline-tools.zip -d /tmp/cmdline-tools-extract
    mv /tmp/cmdline-tools-extract/cmdline-tools "${ANDROID_HOME}/cmdline-tools/latest"
    rm -rf /tmp/cmdline-tools.zip /tmp/cmdline-tools-extract
    log "Android SDK cmdline-tools installed"
}

install_sdk_components() {
    log "Installing SDK components (platform 34, build-tools)..."
    yes | "${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager" --sdk_root="${ANDROID_HOME}" \
        "platforms;android-34" "build-tools;34.0.0" "platform-tools" > /dev/null 2>&1 || true
    log "SDK components installed"
}

# --- Build ---
build_app() {
    export JAVA_HOME
    export ANDROID_HOME
    export PATH="${JAVA_HOME}/bin:${PATH}"

    log "Building APK..."
    cd "${SCRIPT_DIR}"
    chmod +x gradlew
    ./gradlew assembleDebug

    APK="${SCRIPT_DIR}/app/build/outputs/apk/debug/app-debug.apk"
    if [ -f "${APK}" ]; then
        log "BUILD SUCCESSFUL!"
        log "APK: ${APK}"
        log ""
        log "Install on device:  adb install ${APK}"
        log "Or transfer the APK to your phone and install it."
    else
        err "Build failed - APK not found"
    fi
}

# --- Main ---
main() {
    log "=== Ringer App Builder ==="
    log ""
    install_java
    install_android_sdk
    install_sdk_components
    build_app
}

main "$@"
