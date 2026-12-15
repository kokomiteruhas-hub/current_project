# whisper.cpp — kunci versi (Spike 8.0)
- Sumber resmi: https://github.com/ggml-org/whisper.cpp — rilis **v1.9.5** (halaman rilis resmi: "Latest", 06 Oct 2026)
- Tag: `v1.9.5`
- Commit SHA penuh: `d1be6fde11ac6e0407606b4e42fe72d34add8037` ("whisper : bump version to 1.9.5 (#4102)", 2026-10-06)
- Tree SHA (git): `6fe2755682242a5c01aba65a22b3c0305d747841`
- SHA-256 `git archive --format=tar` seluruh commit (41.697.280 byte): `25c41e3350f76e92c636d76d940414c7cc7a33ff1ae4ac6cefb0b27a2680fbd0`
  (catatan: tarball unduhan GitHub tidak dapat diambil dari sandbox — HTTP 403; nilai ini dihitung lokal dari klon git, BUKAN hash tarball GitHub)
- SHA-256 subset yang di-vendor (`git archive HEAD -- CMakeLists.txt cmake include src ggml LICENSE`, 24.432.640 byte, 1456 berkas): `2c8673deffac7fb67c83119d91d9b376d32461d3393d32ad9996a3a30b3d6f10`
- Dihapus dari vendor (tidak dipakai): `bindings`, `examples`, `tests`, `models`, `samples`, `scripts`, `ci`, `media`, `grammars`, dokumen. **Tidak ada berkas yang dimodifikasi** di dalam subset.
- Lisensi: MIT (`LICENSE`).
- Cara memverifikasi ulang: `git clone --branch v1.9.5 https://github.com/ggml-org/whisper.cpp && git -C whisper.cpp rev-parse HEAD` lalu bandingkan dengan SHA di atas.
