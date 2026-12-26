# Jiresse VPN

A minimal Android VPN demo built with Kotlin, Jetpack Compose, and Android's
`VpnService`. The app requests Android's VPN permission and provides a
connect/disconnect screen.

> **Demo limitation:** No VPN server or packet-forwarding tunnel is configured.
> The service establishes a local VPN interface but does not route internet
> traffic. Add a real VPN backend before using this app as a privacy or security
> product.

## Build

Build the debug APK with the Gradle wrapper:

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub
Actions builds a universal APK (without ABI splits) on every push and uploads
it as the `jiresse-vpn-debug-apk` artifact. This release supports Android 7.0
(API 24) and newer, and builds against and targets SDK 35.
