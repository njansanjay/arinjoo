10 minute arinjoo il scroll pinne 2 hour insta il scroll

## Android 1.9.3 notifications

On `beta/profile-comments-feed`, enable **Profile → Settings → Daily news reminders** and allow Android notifications. Reminders target 6 AM and 5 PM in the phone's local timezone, fetch the leading Google News India headline published within the last 24 hours, and open that story when tapped. The app need not be open. Scheduling is restored after reboot, app updates, and timezone or clock changes.

Android battery saving and network availability may delay delivery. If no fresh headline can be fetched, the app skips the notification rather than showing stale news. Force-stopped apps must be opened again to resume scheduling.

Build with JDK 17 or newer, Android SDK 36 and Gradle 8.11.1: run `gradle assembleDebug assembleRelease` inside `android/`. The release APK is unsigned until signed with the existing app keystore. Keep the signing key outside the repository; existing installations require the same signing certificate to upgrade.

Run `android/tests/run-schedule-tests.sh` with a JDK on PATH to verify the daily reminder scheduler. It exercises the actual scheduler before and at both reminder times, overnight rollover, and three phone timezones including a daylight saving transition. Daily headline notifications are tracked in issue #3.
