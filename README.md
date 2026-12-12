# arinjoo Android

A mobile news reader with a scrolling Home timeline, followed-source circles, full-screen Reels, saved stories and reading preferences. Default English Kerala stories come from The Hindu RSS; English world stories from BBC RSS. Other language/topic queries use Google News RSS. Availability and story language vary by publisher.

RSS article photographs and summaries appear where supplied. Every card has an image area; missing or failed photographs use a bundled, clearly branded news graphic. No unrelated stock images are presented as article photographs.

Read More opens the publisher in an isolated in-app reader with source attribution. Publisher paywalls and embedded-browser restrictions still apply. Likes, comments, followed sources and saved metadata remain local. There is no account service, cross-device sync or shared-comment moderation. The GitHub APK is debug-signed for review; this is not a production-signed store release.

## Build

Use Android Studio or Gradle `assembleDebug` with Android SDK 36 and JDK 17 or later. Keep the existing application ID to install updates over previous previews.
