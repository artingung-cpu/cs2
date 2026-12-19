# Tactical Strike — Android FPS prototype

A standalone, original mobile first-person tactical shooter prototype built with native Android + OpenGL ES 2.0. It is inspired by round-based tactical FPS games; it does not contain Counter-Strike assets or code.

## Current prototype
- Landscape first-person 3D arena rendered with OpenGL ES.
- Touch movement and swipe aiming.
- Fire button, magazine and reserve ammo, reload.
- Enemy bots pursue the player and deal damage at close range.
- Hitscan shooting, enemy health, kill counter, respawn wave and health/death state.
- Debug APK is built by GitHub Actions.

## Build
Open in Android Studio or run `gradle assembleDebug` with Android SDK installed.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

Minimum Android: 6.0 (API 23). The CI workflow uploads an installable debug APK artifact.
This is an early playable prototype, not a feature-complete recreation of CS2. Online multiplayer, full weapon inventory, audio, detailed maps, bomb mode and polished character animations are not implemented yet.
