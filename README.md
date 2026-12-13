# Wellspring

Wellspring is an Android Bible reading and reflection app. Explore thousands of topical Bible references, read Scripture, save meaningful verses, and keep a verse close with customizable home screen widgets.

[Get Wellspring on Google Play](https://play.google.com/store/apps/details?id=com.lloyd.wellspring&hl=en_US) · [Project site](https://sirlloyd-cp.github.io/Wellspring-Android/)

## Highlights

- Browse more than 6,000 Bible topics.
- Read the World English Bible (WEB) and American Standard Version (ASV) offline, and discover additional translations online.
- Save and revisit bookmarked verses.
- Add customizable verse widgets to your home screen.
- Use a focused reading interface designed for reflection.

## Version

This repository contains the Wellspring Android app source for **2.4.0** (version code 108).

## Build

Open this project in Android Studio and sync Gradle. The project requires JDK 11-compatible source tooling and Android SDK 36.

The Bible API key is read from the Gradle property `apiBibleKey`. Supply it locally in `~/.gradle/gradle.properties` or via a non-committed local Gradle property:

```properties
apiBibleKey=YOUR_API_KEY
```

Google and Huawei service configuration files are not included. Add your own `app/google-services.json` and `app/agconnect-services.json` only when configuring those services. Never commit credentials or signing keys.

## Source and third-party content

The source code is provided for review and personal use. Bible translation text and third-party libraries remain subject to their respective licenses and terms. See [app/src/main/assets/OFL.txt](app/src/main/assets/OFL.txt) for the included font license.

## Screenshots

Product screenshots are shown on the [Wellspring project page](https://sirlloyd-cp.github.io/Wellspring-Android/).

## Play Store

[Wellspring on Google Play](https://play.google.com/store/apps/details?id=com.lloyd.wellspring&hl=en_US)
