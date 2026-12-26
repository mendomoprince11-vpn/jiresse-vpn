# Jiresse VPN

An Android WireGuard client built with Kotlin, Jetpack Compose, and the official
`com.wireguard.android:tunnel` library. Paste a complete WireGuard config,
save it, then connect and allow Android's VPN permission prompt. The saved
configuration is encrypted with Android Keystore.

## Build

Build the debug APK with the Gradle wrapper:

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub
Actions builds a universal APK (without ABI splits) on every push and uploads
it as the `jiresse-vpn-debug-apk` artifact. This release supports Android 7.0
(API 24) and newer, and builds against and targets SDK 35.

Because CI debug signing keys can differ between builds, uninstall a previously
installed CI APK before installing a newer one.
