// Localify Spike 8.0 — inti native minimum (C++ murni, tanpa JNI) agar dapat diuji di host.
// Hanya untuk Spike; bukan kode produksi Phase 8.
#pragma once
#include <cstdint>
#include <string>

namespace lw {

enum Code : int {
    OK = 0,
    UNSUPPORTED = -1,   // ABI tanpa engine (stub)
    FILE_MISSING = -2,
    BAD_MAGIC = -3,     // bukan berkas GGML
    INIT_FAILED = -4,   // whisper_init gagal padahal magic benar
    CANCELLED = -5,
    TRANSCRIBE_FAILED = -6,
    BUSY = -7,
    BAD_ARG = -8,
};

struct Ctx;  // buram

int engine_available();                 // 1 bila engine dikompilasi pada ABI ini, 0 bila stub
std::string engine_info();              // whisper_print_system_info() atau "STUB"
int check_header(const char* path, uint32_t* magic_out);  // OK | FILE_MISSING | BAD_MAGIC
Ctx* init(const char* path, int* err);  // nullptr + err bila gagal
int last_error();                       // kode lw::Code dari init() terakhir (thread mana pun)
std::string last_log();                 // log asli whisper.cpp/ggml (ekor, maks ~16 KB) sejak clear_log()
void clear_log();
void free_ctx(Ctx* c);
int transcribe(Ctx* c, const float* pcm, int n, const char* lang, int threads);
void cancel(Ctx* c);
int progress(Ctx* c);                   // 0..100
std::string run_stats(Ctx* c);          // satu baris: elapsed, cpu, progres, jendela, segmen, memori (aman dipanggil dari thread lain)
int seg_count(Ctx* c);
int64_t seg_t0(Ctx* c, int i);          // satuan 10 ms (konvensi whisper.cpp)
int64_t seg_t1(Ctx* c, int i);
std::string seg_text(Ctx* c, int i);

// Waktu per token (Phase 8.8). set_token_timestamps() berlaku untuk transcribe() berikutnya (bawaan mati).
// Hanya token teks yang dihitung (token khusus seperti penanda waktu/EOT dilewati). Satuan waktu 10 ms.
void set_token_timestamps(Ctx* c, bool enabled);
int tok_count(Ctx* c, int seg);
int64_t tok_t0(Ctx* c, int seg, int j);
int64_t tok_t1(Ctx* c, int seg, int j);
std::string tok_text(Ctx* c, int seg, int j);   // byte UTF-8 mentah; satu karakter bisa terpotong antar token

}  // namespace lw
