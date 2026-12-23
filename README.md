# Sound it out

A phonics app for young children: teacher lessons for each letter sound, a reading game and a spelling game.

The app itself is one file, `app/src/main/assets/index.html`. The Android project wraps it in a WebView and gives it the phone's text-to-speech voice.

Every push to `main` builds the APK with GitHub Actions and publishes it under Releases as `SoundItOut.apk`.
