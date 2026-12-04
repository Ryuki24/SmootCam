# SmoothCam v5.0

Repository contains two parts:

- `src/`: the original Next.js promotional website and interactive feature showcase.
- `android/`: a native Android camera app built with Kotlin and CameraX. The original web project did not include an actual camera pipeline; the native implementation is added here.

## Build the Android app

Open the `android` folder in Android Studio, sync Gradle, then use **Build > Build Bundle(s) / APK(s) > Build APK(s)**. See [`android/README.md`](android/README.md) for supported features and device notes.

A GitHub Actions workflow is included at `.github/workflows/android-apk.yml`. Push the project to GitHub and run **Build SmoothCam Android APK** from the Actions tab (or push a change under `android/`). Download the `SmoothCam-v5.0-debug-apk` artifact from the completed workflow.

## Website development

```bash
npm ci
npm run dev
```

The website and Android app are separate deliverables: the website's feature illustrations/simulators do not operate the phone camera.
