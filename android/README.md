# SmoothCam v5.0 — Android Camera

This folder contains the native Android camera app implementation. The original repository is a Next.js promotional website; it did not contain a native camera pipeline. The Android app is therefore a separate native module in this repository.

## Implemented camera features

- Live camera preview using CameraX
- Back/front camera switching
- Still photo capture saved to `Pictures/SmoothCam`
- Video recording saved to `Movies/SmoothCam` (audio is included when microphone permission is granted)
- Flash/torch toggle when supported by the selected camera
- Pinpoint tap-to-focus and auto-exposure metering
- Continuous zoom control
- Requests Camera2 electronic video stabilization when supported by the device; actual stabilization depends on the phone camera driver
- Graceful fallback to photo mode on devices that cannot bind photo and video use cases simultaneously

## Build the APK

Open this `android` folder in Android Studio (Giraffe or newer), allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**. The debug APK is produced at:

`app/build/outputs/apk/debug/app-debug.apk`

Or build from a machine with Android SDK and Gradle installed:

```bash
gradle assembleDebug
```

Requirements: JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3. The project uses CameraX 1.4.2.

## Device notes

Camera quality, supported zoom range, flash, audio, and electronic stabilization vary by phone. SmoothCam requests hardware stabilization but cannot add optical/electronic stabilization to hardware that does not expose it. For video, grant camera and microphone permissions. Photo capture does not require microphone access.
