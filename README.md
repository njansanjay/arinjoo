10 minute arinjoo il scroll pinne 2 hour insta il scroll

## Android news notifications

Allow Android notifications on first launch to receive Kerala headlines near 6 AM and 6 PM India time. The digest uses the selected app language and up to three headlines from the last 12 hours. It can be turned off in **Profile → Settings → Daily news reminders**. Scheduling is restored after reboot, app updates, and timezone or clock changes.

Android battery saving and network availability may delay delivery. If no fresh headline can be fetched, the app skips the notification rather than showing stale news. Force-stopped apps must be opened again to resume scheduling.

Build with JDK 17 or newer, Android SDK 36 and Gradle 8.11.1: run `gradle assembleDebug assembleRelease` inside `android/`. The release APK is unsigned until signed with the existing app keystore. Keep the signing key outside the repository; existing installations require the same signing certificate to upgrade.

Run `android/tests/run-schedule-tests.sh` with a JDK on PATH to verify the daily reminder scheduler. It exercises the actual scheduler before and at both reminder times, overnight rollover, and three phone timezones including a daylight saving transition. Kerala digests are tracked in issue #6.

## License

The project's original source code is licensed under [PolyForm Noncommercial 1.0.0](LICENSE.md). Third-party content and dependencies retain their respective licenses.
