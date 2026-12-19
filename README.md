# Tactical Strike — Android tactical FPS

An original Android first-person tactical shooter prototype using native Android and OpenGL ES 2.0. The environment is inspired by classic desert-themed tactical FPS maps, with original geometry and no Counter-Strike game assets.

## Current build
- Landscape first-person 3D arena with sandstone architecture.
- Dust2-inspired route layout: Long A, central Mid, Catwalk-style connector and B Tunnels.
- Two marked bomb sites (A and B) with planting and a 35-second round timer.
- More detailed first-person rifle assembly: stock, receiver, barrel, magazine/grip, rail and optic.
- Center reticle, health bar, ammo and kill HUD.
- Touch movement, swipe aiming, firing, reloading and pursuing enemy bots.
- GitHub Actions builds a debug APK artifact.

## Build
Open in Android Studio or run `gradle assembleDebug` with Android SDK installed.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

Minimum Android: 6.0 (API 23). This remains an evolving mobile prototype. The current renderer uses stylized low-poly geometry and flat colors; it is not yet a photorealistic game and does not include online multiplayer, full bomb defusal, advanced character animation, textured materials or spatial audio.
