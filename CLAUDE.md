# LOCALIFY — PERMANENT DEVELOPMENT RULES

Aturan permanen untuk seluruh pengerjaan Localify oleh Claude Code. Aturan ini berlaku di setiap sesi dan setiap fitur, kecuali pengguna secara eksplisit menyatakan lain untuk satu pekerjaan tertentu.

## 1. Mandatory Checkpoint Before Every Feature

Sebelum mengubah source code untuk fitur baru atau perubahan fitur:

- Periksa branch aktif, HEAD, status working tree, dan perubahan yang belum di-commit.
- Lindungi seluruh perubahan pengguna.
- Buat recovery checkpoint sebelum implementasi.
- Gunakan Git commit yang valid dan Git tag khusus.
- Buat Full Source ZIP sebagai backup.
- Verifikasi keberadaan dan integritas backup.
- Jika working tree bersih dan HEAD sudah merupakan commit valid, tidak perlu membuat empty commit. Tag commit tersebut.
- Jangan mulai implementasi jika checkpoint gagal atau perubahan pengguna belum terlindungi. Berhenti dan minta arahan pengguna.

## 2. Safe Implementation

- Kerjakan hanya ruang lingkup yang diminta.
- Jangan melakukan refactoring besar atau perubahan tidak terkait.
- Pertahankan arsitektur, fitur, identitas visual, dan kompatibilitas Localify.
- Jangan menghapus atau menimpa perubahan pengguna.
- Lakukan commit pada milestone penting yang sudah diverifikasi.

## 3. Post-Implementation

Setelah implementasi:

- Jalankan build dan pengujian yang relevan.
- Perbaiki regresi yang disebabkan oleh perubahan.
- Buat Git commit untuk hasil yang sudah diverifikasi.
- Buat Patch ZIP berisi perubahan fitur.
- Buat Full Source ZIP pada akhir fase, milestone besar, atau saat diminta.
- Sertakan CHANGELOG dan HANDOVER singkat jika relevan.

## 4. Recovery Policy

Jika implementasi gagal atau menyebabkan regresi:

- Jangan langsung melakukan reset atau menghapus perubahan.
- Identifikasi checkpoint terakhir yang valid.
- Bandingkan perubahan setelah checkpoint.
- Pulihkan menggunakan commit, tag, atau backup yang sudah diverifikasi.
- Lindungi perubahan pengguna yang tidak berkaitan.
- Laporkan penyebab, tindakan pemulihan, dan hasil verifikasi.

## 5. Mandatory Pre-Implementation Report

Sebelum setiap implementasi, laporkan:

- Branch dan commit aktif.
- Status working tree.
- Nama checkpoint dan Git tag.
- Lokasi Full Source ZIP.
- Hasil verifikasi checkpoint.
- Konfirmasi perubahan pengguna sudah terlindungi.

Tunggu sampai checkpoint berhasil diverifikasi sebelum mulai mengubah source code.

## 6. Project Integrity

- Jangan menganggap dokumentasi sebagai bukti bahwa fitur sudah diimplementasikan.
- Jangan mengklaim build atau pengujian berhasil jika belum dijalankan.
- Laporkan pengujian yang belum dilakukan secara eksplisit.
- Jangan mengubah baseline atau versi project tanpa alasan dan persetujuan yang sesuai.
