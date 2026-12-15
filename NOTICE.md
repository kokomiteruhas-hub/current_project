# NOTICE - Pemberitahuan perangkat lunak pihak ketiga

Localify memakai komponen pihak ketiga berikut. Teks lisensi lengkap disertakan
di dalam aplikasi pada `assets/licenses/` dan di repo ini.

## whisper.cpp (termasuk ggml)

- Fungsi: mesin pengenalan suara untuk fitur lirik AI (hanya arm64-v8a).
- Versi: v1.9.5 (kunci versi dan cara verifikasi: `app/src/main/cpp/third_party/whisper.cpp/VENDOR_LOCK.md`).
- Sumber: https://github.com/ggml-org/whisper.cpp
- Lisensi: MIT. Teks lengkap dan pemegang hak cipta ada di
  `app/src/main/assets/licenses/whisper.cpp-LICENSE.txt` (salinan identik dari
  `app/src/main/cpp/third_party/whisper.cpp/LICENSE`).

## Model Whisper (tidak ikut di dalam APK)

- Model base terkuantisasi q5_1, dipasang pengguna lewat Pengaturan > Lirik AI.
- Ukuran 59.707.625 byte, SHA-256 `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898`
  (acuan di `app/src/main/java/com/localify/app/domain/ai/ModelCatalog.kt`).
- Lisensi model dicatat MIT di katalog tersebut.
## Kuromoji (kuromoji-core)

- Fungsi: pemecah kata Jepang untuk Romaji dengan kamus kanji lengkap opsional (FU-37).
- Versi: 0.9.0, dependensi Gradle `com.atilika.kuromoji:kuromoji-core:0.9.0` (sekitar 97 KB).
- Sumber: https://github.com/atilika/kuromoji
- Lisensi: Apache License 2.0, hak cipta 2010-2015 Atilika Inc. dan kontributor.
  Teks lengkap dan NOTICE: `app/src/main/assets/licenses/kuromoji-LICENSE.txt` dan
  `app/src/main/assets/licenses/kuromoji-NOTICE.txt` (salinan dari berkas dalam `kuromoji-ipadic-0.9.0.jar`).

## Kamus kuromoji-ipadic (tidak ikut di dalam APK)

- Dipasang pengguna dengan mengimpor `kuromoji-ipadic-0.9.0.jar` di Pengaturan > Romaji.
- Ukuran 13.343.016 byte, SHA-256 `24909fd751c0b439f7af5131b080eb65bc85062f0c4977ca4a71c76abe74e0b6`
  (acuan di `app/src/main/java/com/localify/app/domain/lyrics/KanjiDictionaryCatalog.kt`).
- Data kamus berasal dari mecab-ipadic-2.7.0-20070801 (NAIST/ICOT); syarat tanpa-garansinya ada di
  `kuromoji-NOTICE.txt`. Ini ringkasan dokumentasi, bukan nasihat hukum.
