# Puts fixture songs on the connected device and waits until Android has read them, or takes them all away, for
# setup.sh and qa/tools/device.sh, which source this file after sdk.sh, from the repo's root.

fixtures=/storage/emulated/0/Music/RolaboxFixtures
songs_timeout_seconds=180

# How many of the fixture songs MediaStore has read. Its scan runs on its own after the push, and until it reaches a
# file it may list it as pending, which Rolabox leaves out.
indexed() {
    "$adb" shell content query --uri content://media/external/audio/media --projection _data:is_music:is_pending |
        grep RolaboxFixtures | grep -c 'is_music=1, is_pending=0' || true
}

# The music on the device that isn't a fixture, which an empty library can't have.
other_music() {
    "$adb" shell content query --uri content://media/external/audio/media --projection _data:is_music |
        grep 'is_music=1' | grep -vc RolaboxFixtures || true
}

wait_or_fail() {
    ((SECONDS < deadline)) || fail "$1 after $songs_timeout_seconds s."
    sleep 1
}

# Every set, not only the one pushed next, so the library holds one set. API 29 goes on listing deleted files until it
# scans their folder again.
remove_songs() {
    deadline=$((SECONDS + songs_timeout_seconds))
    "$adb" shell "rm -rf $fixtures && mkdir -p $fixtures"
    "$adb" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$fixtures" >/dev/null
    until (($(indexed) == 0)); do wait_or_fail "Android still lists the old songs"; done
}

# push_songs <set>
push_songs() {
    ./gradlew --quiet :device:library:testing:pushAudioFixtures -Pset="$1"
    echo "Waiting for Android to find the songs"
    local previous=-1 steady=0 count
    deadline=$((SECONDS + songs_timeout_seconds))
    while ((steady < 3)); do
        count="$(indexed)"
        if ((count > 0 && count == previous)); then steady=$((steady + 1)); else steady=0; fi
        previous="$count"
        wait_or_fail "Android hadn't finished finding the songs"
    done
    echo "Android lists $previous songs"
}
