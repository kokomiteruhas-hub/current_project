#include "localify_whisper_core.h"

#include <atomic>
#include <cstdio>
#include <cstring>
#include <exception>
#include <mutex>
#include <cstdarg>
#include <ctime>

#ifdef LOCALIFY_WITH_WHISPER
#include "whisper.h"
#endif
#ifdef __ANDROID__
#include <android/log.h>
#endif

namespace lw {

static const uint32_t kGgmlMagic = 0x67676d6c;  // "ggml" (GGML_FILE_MAGIC pada v1.9.5)

// ---- Diagnostik: log asli whisper.cpp/ggml ditangkap ke buffer (dan logcat tag "LocalifyWhisper") ----
static std::mutex g_log_mu;
static std::string g_log;
static std::atomic<int> g_last_err{0};
static const size_t kLogMax = 16 * 1024;

static void append_log(const char* text) {
    if (!text) return;
    std::lock_guard<std::mutex> lk(g_log_mu);
    g_log += text;
    if (g_log.size() > kLogMax) g_log.erase(0, g_log.size() - kLogMax);
}
int last_error() { return g_last_err.load(); }
std::string last_log() { std::lock_guard<std::mutex> lk(g_log_mu); return g_log; }
void clear_log() { std::lock_guard<std::mutex> lk(g_log_mu); g_log.clear(); }

// ---- Instrumentasi Spike (sesi 3): log baris "[localify]" ke buffer + logcat; waktu dinding & CPU proses ----
static int64_t now_ns(clockid_t id) {
    timespec ts{};
    clock_gettime(id, &ts);
    return static_cast<int64_t>(ts.tv_sec) * 1000000000LL + ts.tv_nsec;
}
static int64_t wall_ns() { return now_ns(CLOCK_MONOTONIC); }
static int64_t cpu_ns() { return now_ns(CLOCK_PROCESS_CPUTIME_ID); }   // total CPU semua thread proses
static long rss_mb() {   // resident set (MB) dari /proc/self/statm; -1 bila tak terbaca
    FILE* f = std::fopen("/proc/self/statm", "r");
    if (!f) return -1;
    long a = 0, b = 0;
    int n = std::fscanf(f, "%ld %ld", &a, &b);
    std::fclose(f);
    return n == 2 ? (b * 4096L) / (1024L * 1024L) : -1;
}
static void logf_(const char* fmt, ...) {
    char buf[320];
    va_list ap;
    va_start(ap, fmt);
    std::vsnprintf(buf, sizeof(buf), fmt, ap);
    va_end(ap);
    std::string line = std::string("[localify] ") + buf + "\n";
    append_log(line.c_str());
#ifdef __ANDROID__
    __android_log_print(ANDROID_LOG_INFO, "LocalifyWhisper", "%s", line.c_str());
#endif
}

int check_header(const char* path, uint32_t* magic_out) {
    if (!path) return BAD_ARG;
    FILE* f = std::fopen(path, "rb");
    if (!f) return FILE_MISSING;
    uint32_t m = 0;
    size_t n = std::fread(&m, 1, sizeof(m), f);
    std::fclose(f);
    if (magic_out) *magic_out = m;
    if (n != sizeof(m) || m != kGgmlMagic) return BAD_MAGIC;
    return OK;
}

#ifdef LOCALIFY_WITH_WHISPER

struct Ctx {
    whisper_context* wc = nullptr;
    std::atomic<bool> cancel{false};
    std::atomic<int> prog{0};
    std::atomic<bool> running{false};
    // Statistik run (ditulis dari callback whisper, dibaca dari thread lain lewat run_stats()).
    std::atomic<int64_t> t_start_wall{0};
    std::atomic<int64_t> t_start_cpu{0};
    std::atomic<int64_t> t_last_cb{0};
    std::atomic<int> enc_runs{0};
    std::atomic<int> segs{0};
    std::atomic<int64_t> dec_steps{0};   // langkah decode (per decoder) — bukti decoder bergerak di dalam satu jendela
    std::atomic<int64_t> last_seg_t1{0};   // satuan 10 ms
    std::atomic<bool> token_ts{false};     // waktu per token (8.8); bawaan mati
};

static void log_cb(enum ggml_log_level level, const char* text, void*) {
    append_log(text);
#ifdef __ANDROID__
    if (text) __android_log_print(level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO, "LocalifyWhisper", "%s", text);
#else
    (void)level;
#endif
}
static void install_log_once() {
    static std::once_flag once;
    std::call_once(once, [] { whisper_log_set(log_cb, nullptr); });
}

int engine_available() { return 1; }
std::string engine_info() {
    std::string s = "whisper.cpp ";
    s += whisper_version();
    s += " | ";
    s += whisper_print_system_info();
    return s;
}

static Ctx* fail(int code, int* err, const char* why) {
    g_last_err.store(code);
    if (err) *err = code;
    append_log(why);
    return nullptr;
}

Ctx* init(const char* path, int* err) {
    install_log_once();
    g_last_err.store(OK);
    int rc = check_header(path, nullptr);
    if (rc != OK) return fail(rc, err, "[localify] check_header menolak berkas (hilang/bukan GGML)\n");
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    whisper_context* wc = nullptr;
    try {
        wc = whisper_init_from_file_with_params(path, cp);
    } catch (const std::exception& e) {   // jangan biarkan exception C++ menembus JNI
        append_log("[localify] exception C++ saat init: "); append_log(e.what()); append_log("\n");
        return fail(INIT_FAILED, err, "");
    } catch (...) {
        return fail(INIT_FAILED, err, "[localify] exception C++ tak dikenal saat init\n");
    }
    if (!wc) return fail(INIT_FAILED, err, "[localify] whisper_init_from_file_with_params mengembalikan NULL\n");
    // TEMUAN SPIKE F-1: whisper.cpp v1.9.5 menerima berkas ber-magic benar tetapi tanpa tensor ("assuming empty
    // model for testing") dan mengembalikan konteks non-null. Init sukses != model valid -> penjaga sanity.
    if (whisper_n_vocab(wc) <= 0) {
        whisper_free(wc);   // tidak ada objek setengah jadi yang tertinggal
        return fail(INIT_FAILED, err, "[localify] n_vocab <= 0 (model kosong) -> ditolak\n");
    }
    Ctx* c = new Ctx();
    c->wc = wc;
    if (err) *err = OK;
    return c;
}

void free_ctx(Ctx* c) {
    if (!c) return;
    // Pemanggil wajib memastikan transcribe() sudah kembali (state machine ada di sisi Kotlin).
    if (c->wc) whisper_free(c->wc);
    delete c;
}

static bool abort_cb(void* user) { return static_cast<Ctx*>(user)->cancel.load(std::memory_order_relaxed); }

static long ms_since(const Ctx* c) { return static_cast<long>((wall_ns() - c->t_start_wall.load()) / 1000000LL); }
static long cpu_ms_since(const Ctx* c) { return static_cast<long>((cpu_ns() - c->t_start_cpu.load()) / 1000000LL); }

// Callback dipanggil whisper.cpp sekali per jendela (+ sekali per segmen): murah (atomik + satu baris log).
static void progress_cb(whisper_context*, whisper_state*, int p, void* user) {
    Ctx* c = static_cast<Ctx*>(user);
    if (p < 0) p = 0;
    if (p > 100) p = 100;   // whisper menghitung dari posisi seek; pada keluaran sampah bisa >100 -> jepit
    c->prog.store(p, std::memory_order_relaxed);
    c->t_last_cb.store(wall_ns(), std::memory_order_relaxed);
    logf_("progress=%d%% t=%ldms cpu=%ldms rss=%ldMB", p, ms_since(c), cpu_ms_since(c), rss_mb());
}
// Dipanggil whisper.cpp pada setiap langkah decode: hanya satu penambahan atomik (tanpa log, tanpa lock).
static void logits_filter_cb(whisper_context*, whisper_state*, const whisper_token_data*, int, float*, void* user) {
    static_cast<Ctx*>(user)->dec_steps.fetch_add(1, std::memory_order_relaxed);
}
static bool encoder_begin_cb(whisper_context*, whisper_state*, void* user) {
    Ctx* c = static_cast<Ctx*>(user);
    int n = c->enc_runs.fetch_add(1) + 1;
    c->t_last_cb.store(wall_ns(), std::memory_order_relaxed);
    logf_("encoder jendela #%d mulai t=%ldms", n, ms_since(c));
    return true;   // lanjut (pembatalan ditangani abort_cb)
}
static void new_segment_cb(whisper_context*, whisper_state* st, int n_new, void* user) {
    Ctx* c = static_cast<Ctx*>(user);
    int total = whisper_full_n_segments_from_state(st);
    c->segs.store(total, std::memory_order_relaxed);
    if (total > 0) c->last_seg_t1.store(whisper_full_get_segment_t1_from_state(st, total - 1), std::memory_order_relaxed);
    c->t_last_cb.store(wall_ns(), std::memory_order_relaxed);
    logf_("segmen baru +%d total=%d akhir=%lldms-audio t=%ldms", n_new, total,
          static_cast<long long>(c->last_seg_t1.load() * 10), ms_since(c));
}

std::string run_stats(Ctx* c) {
    if (!c) return "tidak ada konteks";
    char b[320];
    long el = c->running.load() ? ms_since(c) : 0;
    long cpu = c->running.load() ? cpu_ms_since(c) : 0;
    long idle = c->t_last_cb.load() ? static_cast<long>((wall_ns() - c->t_last_cb.load()) / 1000000LL) : -1;
    std::snprintf(b, sizeof(b), "running=%d elapsed=%ldms cpu=%ldms (%.2f core-eq) prog=%d%% jendela=%d langkah-decode=%lld segmen=%d audio-sampai=%lldms sejak-callback=%ldms rss=%ldMB",
                  c->running.load() ? 1 : 0, el, cpu, el > 0 ? static_cast<double>(cpu) / el : 0.0, c->prog.load(),
                  c->enc_runs.load(), static_cast<long long>(c->dec_steps.load()), c->segs.load(), static_cast<long long>(c->last_seg_t1.load() * 10), idle, rss_mb());
    return b;
}

int transcribe(Ctx* c, const float* pcm, int n, const char* lang, int threads) {
    if (!c || !c->wc || !pcm || n <= 0) return BAD_ARG;
    const bool autolang = (!lang || !*lang || std::strcmp(lang, "auto") == 0);
    if (!autolang && whisper_lang_id(lang) < 0) {   // kode bahasa tak dikenal: tolak, jangan jatuh diam-diam
        logf_("bahasa tidak dikenal: '%s'", lang);
        return BAD_ARG;
    }
    bool expected = false;
    if (!c->running.compare_exchange_strong(expected, true)) return BUSY;
    c->cancel.store(false);
    c->prog.store(0);
    c->enc_runs.store(0);
    c->segs.store(0);
    c->dec_steps.store(0);
    c->last_seg_t1.store(0);
    c->t_last_cb.store(0);
    c->t_start_wall.store(wall_ns());
    c->t_start_cpu.store(cpu_ns());
    whisper_reset_timings(c->wc);

    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = threads > 0 ? threads : 2;
    p.no_context = true;
    p.print_progress = false;
    p.print_realtime = false;
    p.print_timestamps = false;
    p.print_special = false;
    p.token_timestamps = c->token_ts.load();
    p.language = autolang ? "auto" : lang;
    p.detect_language = false;  // "auto" pada language sudah memicu deteksi di whisper.cpp
    p.abort_callback = abort_cb;
    p.abort_callback_user_data = c;
    p.progress_callback = progress_cb;
    p.progress_callback_user_data = c;
    p.encoder_begin_callback = encoder_begin_cb;
    p.encoder_begin_callback_user_data = c;
    p.logits_filter_callback = logits_filter_cb;
    p.logits_filter_callback_user_data = c;
    p.new_segment_callback = new_segment_cb;
    p.new_segment_callback_user_data = c;

    logf_("whisper_full MULAI: sampel=%d (%.2fs) bahasa=%s threads=%d temp_inc=%.1f rss=%ldMB",
          n, n / 16000.0, p.language, p.n_threads, p.temperature_inc, rss_mb());

    int rc = -1;
    try {
        rc = whisper_full(c->wc, p, pcm, n);
    } catch (const std::exception& e) {
        append_log("[localify] exception C++ saat whisper_full: "); append_log(e.what()); append_log("\n");
    } catch (...) {
        append_log("[localify] exception C++ tak dikenal saat whisper_full\n");
    }
    bool was_cancelled = c->cancel.load();
    long el = ms_since(c), cpu = cpu_ms_since(c);
    int lid = rc == 0 ? whisper_full_lang_id(c->wc) : -1;
    logf_("whisper_full SELESAI rc=%d batal=%d wall=%ldms cpu=%ldms (%.2f core-eq) jendela=%d langkah-decode=%lld segmen=%d bahasa-terpakai=%s rss=%ldMB",
          rc, was_cancelled ? 1 : 0, el, cpu, el > 0 ? static_cast<double>(cpu) / el : 0.0, c->enc_runs.load(), static_cast<long long>(c->dec_steps.load()),
          rc == 0 ? whisper_full_n_segments(c->wc) : 0, lid >= 0 ? whisper_lang_str(lid) : "?", rss_mb());
    whisper_print_timings(c->wc);   // sample/encode/decode/batchd/prompt (ms) lewat log callback
    if (rc != 0 && !was_cancelled) append_log("[localify] whisper_full gagal (rc != 0)\n");
    c->running.store(false);
    if (was_cancelled) return CANCELLED;
    return rc == 0 ? OK : TRANSCRIBE_FAILED;
}

void cancel(Ctx* c) { if (c) c->cancel.store(true); }
int progress(Ctx* c) { return c ? c->prog.load() : 0; }
int seg_count(Ctx* c) { return (c && c->wc) ? whisper_full_n_segments(c->wc) : 0; }
int64_t seg_t0(Ctx* c, int i) { return whisper_full_get_segment_t0(c->wc, i); }
int64_t seg_t1(Ctx* c, int i) { return whisper_full_get_segment_t1(c->wc, i); }
std::string seg_text(Ctx* c, int i) {
    const char* t = whisper_full_get_segment_text(c->wc, i);
    return t ? t : "";
}

void set_token_timestamps(Ctx* c, bool enabled) { if (c) c->token_ts.store(enabled); }

// Indeks token asli bagi token teks ke-j pada segmen seg (token khusus >= EOT dilewati); -1 bila di luar jangkauan.
static int nth_text_token(Ctx* c, int seg, int j) {
    if (!c || !c->wc || seg < 0 || j < 0 || seg >= whisper_full_n_segments(c->wc)) return -1;
    const whisper_token eot = whisper_token_eot(c->wc);
    const int n = whisper_full_n_tokens(c->wc, seg);
    int seen = 0;
    for (int k = 0; k < n; k++) {
        if (whisper_full_get_token_id(c->wc, seg, k) >= eot) continue;
        if (seen == j) return k;
        seen++;
    }
    return -1;
}
int tok_count(Ctx* c, int seg) {
    if (!c || !c->wc || seg < 0 || seg >= whisper_full_n_segments(c->wc)) return 0;
    const whisper_token eot = whisper_token_eot(c->wc);
    const int n = whisper_full_n_tokens(c->wc, seg);
    int count = 0;
    for (int k = 0; k < n; k++) if (whisper_full_get_token_id(c->wc, seg, k) < eot) count++;
    return count;
}
int64_t tok_t0(Ctx* c, int seg, int j) {
    int k = nth_text_token(c, seg, j);
    return k < 0 ? 0 : whisper_full_get_token_data(c->wc, seg, k).t0;
}
int64_t tok_t1(Ctx* c, int seg, int j) {
    int k = nth_text_token(c, seg, j);
    return k < 0 ? 0 : whisper_full_get_token_data(c->wc, seg, k).t1;
}
std::string tok_text(Ctx* c, int seg, int j) {
    int k = nth_text_token(c, seg, j);
    if (k < 0) return "";
    const char* t = whisper_full_get_token_text(c->wc, seg, k);
    return t ? t : "";
}

#else  // ---- STUB: ABI tanpa engine (armeabi-v7a, x86, x86_64) ----

struct Ctx {};
int engine_available() { return 0; }
std::string engine_info() { return "STUB (engine whisper.cpp tidak dikompilasi pada ABI ini)"; }
Ctx* init(const char*, int* err) { g_last_err.store(UNSUPPORTED); if (err) *err = UNSUPPORTED; append_log("[localify] STUB: engine tidak ada pada ABI ini\n"); return nullptr; }
void free_ctx(Ctx*) {}
int transcribe(Ctx*, const float*, int, const char*, int) { return UNSUPPORTED; }
void cancel(Ctx*) {}
int progress(Ctx*) { return 0; }
std::string run_stats(Ctx*) { return "STUB"; }
int seg_count(Ctx*) { return 0; }
int64_t seg_t0(Ctx*, int) { return 0; }
int64_t seg_t1(Ctx*, int) { return 0; }
std::string seg_text(Ctx*, int) { return ""; }
void set_token_timestamps(Ctx*, bool) {}
int tok_count(Ctx*, int) { return 0; }
int64_t tok_t0(Ctx*, int, int) { return 0; }
int64_t tok_t1(Ctx*, int, int) { return 0; }
std::string tok_text(Ctx*, int, int) { return ""; }

#endif

}  // namespace lw
