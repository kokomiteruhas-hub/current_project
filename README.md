# Localify

Pemutar musik offline untuk Android (Kotlin, Jetpack Compose, Room, Hilt; Media3 pada Phase 3).

## Status
Versi 0.8.0 — Phase 1-6 selesai; Phase 7 (konfigurasi rilis R8/signing, optimasi baterai/memori, tes database & UI, rencana uji) ditulis namun **belum dijalankan/diverifikasi**. Lihat TEST_PLAN.md.

## Buka & build
1. JDK 17 + Android SDK 35 + Android Studio.
2. Buka folder proyek, Gradle Sync (atau `gradle wrapper --gradle-version 8.9`).
3. `./gradlew :app:assembleDebug :app:testDebugUnitTest`

Mulai dari `HANDOVER.md`, lalu `MASTER_SPEC.md`.
