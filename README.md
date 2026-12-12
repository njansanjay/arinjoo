# arinjoo Android

A mobile news reader with a scrolling Home timeline, followed-source circles, full-screen Reels, saved stories and reading preferences.

## Live news and scrolling

Google News RSS supplies headlines from multiple publishers for every language. Home queries Kerala plus selected topics; Reels queries world news. The latest English feed also includes publisher RSS from The Hindu (Kerala) or BBC (world), where images and summaries are available.

Feeds are sorted newest first. Approaching the end automatically requests older date windows and appends unique articles without resetting the current story. Duplicate URLs and same-publisher headlines are filtered. Sparse windows are skipped automatically; after three empty windows, use Load older stories to continue. Network errors retain already loaded stories and offer Retry. Pull down at the top of Home to reload recent stories.

This is not an exhaustive archive of every publisher: RSS/search sources limit their coverage and the number of results per date window. There is no hard 20/60-story cap in the app, but unlimited historical availability cannot be guaranteed.

Photos and summaries appear where supplied. Missing photos use a bundled, clearly branded news graphic, not unrelated stock photos. Read More opens the publisher in an isolated in-app reader; paywalls and embedded-browser restrictions still apply.

Likes, comments, follows and saved stories remain local. No account service, cross-device sync or shared-comment moderation is included. The GitHub APK is debug-signed for review, not a production-signed store release.

## Build

Use Android Studio or Gradle `assembleDebug` with Android SDK 36 and JDK 17 or later. Keep the application ID to install updates over previous previews.

## v1.6 interaction and image improvements

The reader has an icon-only back control. Reels touch gestures, wheel bursts and keyboard navigation step one story at a time. Comments are a dismissible bottom sheet with local names, replies, likes and emoji shortcuts. The share sheet lists installed text-sharing apps (up to 12 shortcuts), Copy Link, and the Android system chooser under More Apps.

Image selection prefers the largest RSS media variant, with 1280px BBC URLs where supported and original-URL retry. Current English feeds also include The Guardian (world) and NDTV (India). Matching headlines prefer the publisher record carrying an image. Missing/low-resolution images for supported direct publisher URLs can be enriched using Open Graph metadata, without executing publisher scripts. Google News links that do not expose an image still use the labelled fallback. Source restrictions can prevent metadata or images from loading.
