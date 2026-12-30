#!/usr/bin/env sh
set -eu
TEST_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
ANDROID_DIR=$(dirname "$TEST_DIR")
TEST_OUTPUT="$ANDROID_DIR/app/build/schedule-tests"
mkdir -p "$TEST_OUTPUT"
javac -d "$TEST_OUTPUT" "$ANDROID_DIR/app/src/main/java/com/arikekerala/app/ReminderSchedule.java" "$TEST_DIR/ScheduleCheck.java"
java -cp "$TEST_OUTPUT" com.arikekerala.app.ScheduleCheck
