# NEXORA BEDROCK

**Minecraft Bedrock content manager for Android** — landscape-first, Minecraft-inspired interface.

## Version 0.7.0
- NEXORA BEDROCK branding and custom voxel-inspired interface.
- Java Edition section with live Modrinth search and latest-file download.
- JAR files can be saved for Java modpacks; they are not installed or executed by the Android app.
- Launcher-local nickname and skin selection preferences.
- CurseForge catalog link; official API key required for integrated downloads.
- Landscape Android interface with overview and content sections.
- Local private library for imported .mcpack, .mcaddon, .mcworld, PNG skin files and ZIP archives.
- Open supported imported files in the official Minecraft app using Android content URI permissions.
- Launch installed Minecraft Bedrock.
- File list, size information and deletion confirmation.
- Secure HTTPS downloads of supported content files directly into the local library.
- Persistent favorites for quick access to selected content.\n- Minecraft version detection and official Google Play update handoff.\n- No bundled Minecraft game files and no license circumvention.

## Build APK
GitHub Actions runs on every push and can also be started manually:
1. Open **Actions**.
2. Select **Build NEXORA BEDROCK APK**.
3. Open the latest successful run.
4. Download the **NEXORA-BEDROCK-debug-apk** artifact and extract the APK.

The debug APK is intended for testing, not Play Store distribution.

## Build locally
Use JDK 17, Android SDK 35 and Gradle 8.9:
`gradle --no-daemon :app:assembleDebug`

Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Current limitations
This is an early content-manager build, not a standalone Minecraft distribution. Imported content is stored in the app's private library and handed to the official game; Android/Minecraft version behavior may vary. The app does not download Minecraft or install/downgrade arbitrary APK versions. Game updates are handled by the official store. Content downloads currently accept direct HTTPS file URLs and Modrinth API downloads; CurseForge API integration and ZIP extraction are planned next.

The APK size should grow from real features, assets and offline content—not meaningless padding.


## NEXORA 0.6.0

- Custom voxel-inspired landscape background and translucent glass panels.
- Material Design buttons and a dark green visual theme.
- Live search in content library tabs.
- Persistent favorites, HTTPS downloads and Minecraft version detection.


## NEXORA 0.7.0

- Added a Java Edition tab with public Modrinth search and downloads.
- Added launcher profile nickname and local skin selection.
- Added JAR storage support and corrected literal newline rendering in navigation buttons.
- CurseForge currently opens its catalog; direct API downloads require an authorized API key.
