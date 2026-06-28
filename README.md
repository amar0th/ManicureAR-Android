# ManicureAR — Android App

An Android application for a manicure salon that lets clients browse services, book appointments, and preview nail designs using augmented reality (AR).

## Features

- User registration and login
- Dashboard with upcoming appointments
- Browse available services and manicurists
- Multi-step appointment booking (service → manicurist → date/time → confirmation)
- View and cancel your appointments
- AR camera — try on nail designs in real time using hand tracking
- Profile management (edit details, change password)
- Manicurist view — submit availability and view scheduled appointments

## Requirements

- Android Studio (Hedgehog or newer recommended)
- Android SDK 34
- A device or emulator running Android 7.0 (API 24) or higher
- ARCore support is required for the camera/AR feature — most modern Android devices support it; the standard Android emulator does not
- The backend server must be running and reachable from the device

## Setup

### 1. Clone the repository

```bash
git clone <repository-url>
cd ManicureAR-Android
```

### 2. Open in Android Studio

Open the project folder in Android Studio. Gradle will sync automatically and download all dependencies.

### 3. Point the app at your backend

Open `app/src/main/java/com/viktoriastoycheva/manicurear/network/ApiClient.kt` and update `BASE_URL` on line 16:

```kotlin
private const val BASE_URL = "http://<YOUR_BACKEND_IP>:8080/"
```

Use the correct address for your setup:

| Scenario | Address to use |
|---|---|
| Android emulator → backend on the same PC | `http://10.0.2.2:8080/` |
| Physical device → backend on the same Wi-Fi network | `http://<your-PC-local-IP>:8080/` (e.g. `192.168.1.x`) |
| Backend deployed to a server | `http://<server-ip-or-domain>:8080/` |

To find your PC's local IP on Windows, run `ipconfig` in a terminal and look for the IPv4 address under your Wi-Fi or Ethernet adapter.

### 4. Run the app

Select a connected device or emulator in Android Studio and click **Run** (Shift+F10).

## Tech stack

| Library | Purpose |
|---|---|
| Retrofit 2 + Gson | REST API calls to the backend |
| OkHttp logging interceptor | HTTP request/response logging |
| MediaPipe Tasks Vision | Hand landmark detection for AR |
| SceneView (ARSceneView) | AR rendering |
| CameraX | Camera preview |
| Glide | Image loading |
| Lottie | Animations |
| AndroidX ViewModel / Fragment KTX | Architecture components |
| Core Library Desugaring | `java.time` support on API < 26 |

## Notes

- The app communicates with the backend over plain HTTP (not HTTPS). `android:usesCleartextTraffic="true"` is set in the manifest to allow this. For a production deployment, switch to HTTPS and remove that flag.
- The AR feature requires a physical device with a working camera and ARCore. It will not work on a standard emulator.
