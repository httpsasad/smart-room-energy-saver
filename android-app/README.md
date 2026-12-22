# Smart Room Energy Saver — Android App

Native Android controller for the ESP32 Smart Room Energy Saver project.

- **App name:** Smart Room Energy Saver
- **Package:** `com.muhammadasad.smartroom`
- **Version:** 1.0 (versionCode 1)
- **Minimum Android:** API 24 (Android 7.0)
- **Target/compile SDK:** API 34 (Android 14)
- **Language:** Java, with no external app dependencies
- **Final debug APK:** `../releases/SmartRoomEnergySaver-debug.apk`
- **Easy-delivery copy:** `../../SmartRoomEnergySaver-debug.apk`

## What the app does

### Demo mode (default)

Demo mode is selected by default and is clearly labelled as simulated data. It works without ESP32 hardware and is intended for classroom presentation.

It includes:

- Light and fan cards with large **ON / OFF / AUTO** controls
- Occupancy/motion, brightness, temperature/humidity, and estimated-energy status
- Scenario buttons:
  - Enter dim room
  - Daylight sufficient
  - Person leaves
  - Empty bright
- Brightness and temperature sliders
- Brightness threshold, hysteresis, no-motion timeout, fan-temperature, and manual-override settings
- Simulated recent-event log
- Manual override expiry back to AUTO
- Hysteresis behaviour for the automatic light decision

Demo values do **not** claim to be hardware measurements.

### Device mode

Device mode connects directly to the ESP32 over the local network. There is no login, cloud account, or remote relay.

1. Connect the phone and ESP32 to the same Wi-Fi network, or connect the phone to the ESP32 setup access point.
2. Open the app and select **DEVICE**.
3. Enter the ESP32 address, for example `192.168.4.1` or `smartroom.local`.
4. Tap **Save & connect**. The address and selected mode are saved in `SharedPreferences`.

The app polls the ESP32 once per second and shows a clear connection error if the device cannot be reached.

ESP32 API used by the app:

| Purpose | Request |
|---|---|
| Live status | `GET http://<device>/api/status` |
| Light/fan control | `POST http://<device>/api/control` with form fields `device=light\|fan`, `mode=auto\|on\|off` |
| Save settings | `POST http://<device>/api/settings` with form fields `threshold`, `hysteresis`, `timeout`, `fanTemp`, `overrideMinutes` |
| Recent events | `GET http://<device>/api/events` |

Cleartext HTTP is enabled because the ESP32 serves this API over local HTTP. Use it only on a trusted classroom/home network.

## Source layout

```text
android-app/
├── README.md
├── build-apk.sh
├── .gitignore
└── app/src/main/
    ├── AndroidManifest.xml
    ├── java/com/muhammadasad/smartroom/MainActivity.java
    └── res/
        ├── drawable/                 # Vector launcher icon and adaptive-icon parts
        ├── mipmap-anydpi-v26/        # Adaptive launcher icons
        ├── values/                   # App name and theme
        └── xml/network_security_config.xml
```

## Build method

This project intentionally uses a small **Gradle-free** build so it can be compiled with only JDK 17 and the Android SDK build tools:

1. `aapt2 compile` compiles resources.
2. `aapt2 link` links resources/manifest and generates `R.java`.
3. `javac` compiles the Java source against Android API 34.
4. `d8` creates `classes.dex` for API 24+.
5. `zipalign` aligns the APK.
6. `apksigner` signs it with a locally generated debug key.
7. The signed APK is copied to the release and easy-delivery locations.
8. `apksigner verify` checks the finished APK.

### Toolchain used for the verified build

Installed user-locally under `~/workspace/tools/` without sudo:

- Eclipse Temurin/OpenJDK **17.0.21.1+2**
  - Archive: `OpenJDK17U-jdk_x64_linux_hotspot_17.0.21.1_2.tar.gz`
  - SHA-256 verified against Adoptium metadata:
    `0b0ac5eab6db6abaec68c9913bcddb31321e5da411c45073d520d9c125e6f7b4`
- Android command-line tools build **11076708**
  - Archive: `commandlinetools-linux-11076708_latest.zip`
  - Downloaded SHA-256:
    `2d2d50857e4eb553af5a6dc3ad507a17adf43d115264b1afc116f95c92e5e258`
- Android SDK Platform **34**
  - Package archive: `platform-34-ext7_r03.zip`
  - SHA-1 from Google's repository metadata verified:
    `1f2e9478d6a7601425ceaa553311dc43191f103d`
- Android SDK Build-Tools **34.0.0**
  - Package archive: `build-tools_r34-linux.zip`
  - SHA-1 from Google's repository metadata verified:
    `d6d58e0c6925a9e4d9a541e84cd1f405c2f9d2a9`
- Android Platform-Tools **37.0.4** (installed for `adb`; not required to compile)
  - Package archive: `platform-tools_r37.0.4-linux.zip`
  - SHA-1 from Google's repository metadata verified:
    `ea47cb02c83c6194957d618fe62c3d68bccd7f38`

In the build environment, Java's `sdkmanager` could not complete its HTTPS proxy tunnel, so the official Google SDK package ZIPs above were downloaded with `curl`, checksum-verified against Google's repository metadata, and extracted into the standard SDK layout. On a normal workstation, the equivalent SDK packages can be installed with:

```bash
export JAVA_HOME="$HOME/workspace/tools/jdk17"
export ANDROID_HOME="$HOME/workspace/tools/android-sdk"
export PATH="$JAVA_HOME/bin:$PATH"

yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
  --sdk_root="$ANDROID_HOME" --licenses

"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" \
  --sdk_root="$ANDROID_HOME" \
  "platform-tools" "platforms;android-34" "build-tools;34.0.0"
```

### Build command

From this directory:

```bash
./build-apk.sh
```

The script defaults to:

```bash
JAVA_HOME="$HOME/workspace/tools/jdk17"
ANDROID_HOME="$HOME/workspace/tools/android-sdk"
```

Override either variable if the toolchain is installed elsewhere:

```bash
JAVA_HOME=/path/to/jdk17 ANDROID_HOME=/path/to/android-sdk ./build-apk.sh
```

Outputs:

```text
../releases/SmartRoomEnergySaver-debug.apk
../../SmartRoomEnergySaver-debug.apk
```

## Verification performed

The first verified APK was checked with:

```bash
apksigner verify --verbose --print-certs SmartRoomEnergySaver-debug.apk
aapt2 dump badging SmartRoomEnergySaver-debug.apk
aapt2 dump permissions SmartRoomEnergySaver-debug.apk
sha256sum SmartRoomEnergySaver-debug.apk
unzip -l SmartRoomEnergySaver-debug.apk
```

Verified results:

- APK exists at both required locations and the copies are identical.
- Size: **33,692 bytes**
- SHA-256: `53d9c262f35205b57fa0fc7a78045f0e0c562981e8ba6837748d0a2160a4dfe7`
- Package: `com.muhammadasad.smartroom`
- Version: `1.0` / versionCode `1`
- `minSdkVersion`: 24
- `targetSdkVersion`: 34
- Launchable activity: `com.muhammadasad.smartroom.MainActivity`
- Permissions:
  - `android.permission.INTERNET`
  - `android.permission.ACCESS_NETWORK_STATE`
- APK signature verifies with APK Signature Scheme v2 and v3.
- APK contains `AndroidManifest.xml`, compiled resources, launcher icon resources, network security config, and `classes.dex`.

## Limitations

- This is a **debug-signed APK** for direct installation/presentation, not a Play Store release build.
- The build script stores its debug keystore at `android-app/.debug.keystore` (ignored by Git) so rebuilds keep the same debug signature. If that file is deleted and regenerated, Android may require uninstalling the old copy before installing a rebuild signed with the new key.
- Device mode requires the phone and ESP32 to be reachable on the same local network. It does not provide internet/cloud control.
- The ESP32 API is local HTTP without app login, so it should only be used on a trusted network.
- No emulator or physical Android device was available in the build environment (`/dev/kvm` was not available and no emulator/system image was installed), so on-device installation and touch testing were **not** claimed. The APK was compile-, package-, permission-, and signature-verified.
- Physical ESP32 behaviour still needs hardware testing after the firmware is uploaded to a real board.
