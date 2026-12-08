# Steady Wi-Fi

An Android app that monitors the phone's current Wi-Fi signal and lets the user submit one preferred network to Android's Wi-Fi suggestion system.

## What it does

- Shows live signal quality, received signal strength (dBm), Wi-Fi band, and the phone's Wi-Fi link rate.
- Keeps a short signal history while the app is open.
- Lets the user save one preferred WPA2, WPA3, or open Wi-Fi network as an Android network suggestion.
- Opens Android's Wi-Fi controls for manual network selection.
- Includes a matching Wi-Fi logo in the app header and Android launcher.

The app does not promise to repair a router or override Android's network selection. Android ultimately decides whether and when to connect to a suggested network. The app does not scan nearby networks or request location access. It sends the password to Android when the user saves a suggestion and clears it from the form; it does not store the password itself.

## Get an installable APK

The included GitHub Actions workflow builds a debug APK:

1. Put the contents of this folder in a GitHub repository.
2. Open the repository's **Actions** tab and run **Build Steady Wi-Fi** (or push to `main`).
3. Download the `steady-wifi-debug-apk` artifact from the completed run.
4. Extract the ZIP and install `app-debug.apk` on an Android phone with Android 8.0 or newer.

You can also open this folder in Android Studio and run the `app` configuration (Android Gradle Plugin 9.5.0, Java 17, Android SDK 36).

To try network suggestions, use a phone running Android 10 or newer. Android may show a Wi-Fi approval prompt or notification the first time the app adds a suggestion. Approve it in Android to allow the phone to consider that network.

## Wi-Fi behavior

Wi-Fi signal is sampled while the dashboard is in the foreground. Signal strength is a radio reading; it does not measure internet speed or guarantee a stable connection. The saved preference is a suggestion to the Android system, not a forced connection. A phone administrator, Android version, router security mode, or the system's own network scoring can affect whether it is used. Match the WPA2/WPA3 setting to the router; open networks need no password.
