# Battery Runtime Tracker — Complete Android Studio project

This app measures practical battery runtime from **100% after unplugging** until **1%**.

## Open
1. Extract this ZIP.
2. Android Studio → **Open** → select the folder containing `settings.gradle.kts`.
3. Wait for Gradle Sync.
4. If Android Studio asks for SDK 35, install it from Tools → SDK Manager.
5. Use the bundled JDK (JDK 17 is recommended for this project).
6. Connect an Android phone with USB debugging enabled and press Run.
7. Allow notification permission.
8. Set this app's battery usage to **Unrestricted** on phones that aggressively stop background apps.

## Gradle wrapper
The project is configured for **Gradle 8.9** and Android Gradle Plugin **8.7.3**.
It includes `gradlew`, `gradlew.bat`, and `gradle/wrapper/gradle-wrapper.properties`.

If Gradle cannot download because the network blocks `services.gradle.org`, Android Studio must be given network access or a locally installed Gradle distribution. The project itself is not broken by that network error.

## Database
Room creates `battery_runtime.db` automatically. No manual database initialization is required.

## Testing
Do not drain your main phone to 1% just to test. Temporarily change `END_BATTERY_PERCENT = 1` to `90` in `BatteryMonitorService.kt`, test 100% → unplug → 90%, then change it back to 1.
