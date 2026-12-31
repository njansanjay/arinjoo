## Arinjoo

Arinjoo is an Android news app that brings stories from multiple Indian and international publishers into one place. It combines a familiar social-media-style feed with a swipeable news view, helping readers discover headlines and explore stories from their preferred sources.
Readers can follow publishers and topics, save and share stories, and open full articles on publishers’ websites. The app also offers a choice of six interface languages—including English and Malayalam—along with light and dark themes and adjustable text size.
The project uses news feeds from sources including Google News, BBC and The Hindu. Its interface is built with HTML, CSS and JavaScript, with Android integration for features such as sharing and news reminders.

# Directory structure:
└── njansanjay-arinjoo/
    ├── README.md
    ├── app.js
    ├── enhancements.css
    ├── features.js
    ├── index.html
    ├── sources.js
    ├── sources.json
    ├── style.css
    └── android/
        ├── app/
        │   └── src/
        │       └── main/
        │           ├── AndroidManifest.xml
        │           ├── java/
        │           │   └── com/
        │           │       └── arikekerala/
        │           │           └── app/
        │           │               ├── ArticleImages.java
        │           │               ├── MainActivity.java
        │           │               ├── MorningNews.java
        │           │               ├── NewsReminderJob.java
        │           │               ├── ReaderActivity.java
        │           │               └── ReminderSchedule.java
        │           └── res/
        │               ├── drawable/
        │               │   ├── ic_news_notification.xml
        │               │   └── launcher_foreground.xml
        │               ├── mipmap-anydpi-v26/
        │               │   └── ic_launcher.xml
        │               ├── values/
        │               │   ├── colors.xml
        │               │   └── styles.xml
        │               └── values-night/
        │                   ├── colors.xml
        │                   └── styles.xml
        └── tests/
            ├── run-schedule-tests.sh
            └── ScheduleCheck.java

