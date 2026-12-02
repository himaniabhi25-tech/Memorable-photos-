# Memorable Photos — Cloud Build package

This package includes a GitHub Actions workflow so the APK can be built in GitHub's cloud, avoiding AndroidIDE's old Gradle installation.

## Build using only a phone
1. Extract this ZIP on your phone.
2. In Chrome, open https://github.com and sign in or create an account.
3. Create a new repository named `MemorablePhotos` (Public or Private).
4. Upload the CONTENTS of this extracted folder to the repository root. Make sure the `.github/workflows/android.yml` file is included. If GitHub mobile hides `.github`, use Chrome menu > Desktop site.
5. Open the repository's Actions tab.
6. Select `Build Memorable Photos APK`, tap `Run workflow`, then confirm.
7. Wait until the run completes successfully. Open the completed run, scroll to Artifacts, and download `memorable-photos-debug-apk`.
8. Extract the downloaded artifact ZIP; install `app-debug.apk` on your Android phone. If Android asks, allow installation from that browser/file manager.

## Notes
- The workflow uses cloud Ubuntu, Java 17, Android SDK, and Gradle 8.9.
- This is a debug APK for personal testing, not a Play Store release.
- Build success is not guaranteed until GitHub runs it; review any failed log.
- PDF feature in this starter app renders and exports only page 1, not a full multi-page PDF editor.
