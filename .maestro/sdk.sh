# Finds the Android SDK's tools for the scripts beside it, which source this file from the repo's root.

fail() {
    echo "$(basename "$0"): $*" >&2
    exit 1
}

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$sdk" && -f local.properties ]]; then
    sdk="$(sed -n 's/^sdk\.dir=//p' local.properties)"
fi
adb="$sdk/platform-tools/adb"
[[ -x "$adb" ]] || adb="$(command -v adb)" || fail "adb wasn't found. Set ANDROID_HOME."
