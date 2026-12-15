// Uji HOST (bukan perangkat): jalur galat inti native. Tidak ada model sungguhan -> tidak menguji inferensi.
#include "localify_whisper_core.h"
#include <cstdio>
#include <cstdlib>
#include <fstream>
#include <vector>
#include <thread>
#include <chrono>
#include <atomic>

static int fails = 0;
#define CHECK(c) do { if (!(c)) { std::printf("FAIL line %d: %s\n", __LINE__, #c); ++fails; } else std::printf("ok   %s\n", #c); } while (0)

int main(int argc, char** argv) {
    const char* dir = argc > 1 ? argv[1] : ".";
    std::string good = std::string(dir) + "/magic_ok.bin", bad = std::string(dir) + "/magic_bad.bin", shortf = std::string(dir) + "/short.bin";
    { std::ofstream f(good, std::ios::binary); unsigned char m[8] = {0x6c, 0x6d, 0x67, 0x67, 0, 0, 0, 0}; f.write((char*)m, 8); }  // 0x67676d6c little-endian
    { std::ofstream f(bad, std::ios::binary); const char x[8] = "NOTGGML"; f.write(x, 8); }
    { std::ofstream f(shortf, std::ios::binary); f.write("ab", 2); }

    std::printf("engine_available=%d\ninfo=%s\n", lw::engine_available(), lw::engine_info().c_str());
    uint32_t m = 0;
    CHECK(lw::check_header((std::string(dir) + "/tidak_ada.bin").c_str(), &m) == lw::FILE_MISSING);
    CHECK(lw::check_header(good.c_str(), &m) == lw::OK && m == 0x67676d6c);
    CHECK(lw::check_header(bad.c_str(), &m) == lw::BAD_MAGIC);
    CHECK(lw::check_header(shortf.c_str(), &m) == lw::BAD_MAGIC);
    CHECK(lw::check_header(nullptr, &m) == lw::BAD_ARG);

    int err = 0;
    if (lw::engine_available()) {
        CHECK(lw::init((std::string(dir) + "/tidak_ada.bin").c_str(), &err) == nullptr && err == lw::FILE_MISSING);
        CHECK(lw::init(bad.c_str(), &err) == nullptr && err == lw::BAD_MAGIC);
        CHECK(lw::init(good.c_str(), &err) == nullptr && err == lw::INIT_FAILED);   // magic benar, isi sampah -> init gagal, tanpa crash
        lw::clear_log();
        CHECK(lw::init(good.c_str(), &err) == nullptr && lw::last_error() == lw::INIT_FAILED && lw::last_log().find("no tensors loaded") != std::string::npos);
        std::printf("ENGINE: tidak ada model asli -> inferensi benar-benar TIDAK diuji di host\n");
        // Sesi 3: jalur transkripsi dengan model uji vocab-only (argv[2], opsional). Model ini TIDAK punya tensor,
        // jadi whisper_full diharapkan gagal bersih (bukan crash); yang diverifikasi: validasi bahasa, log mulai/selesai,
        // run_stats, pembatalan, dan tidak ada resource tertinggal. BUKAN uji inference.
        if (argc > 2) {
            int e2 = 0;
            lw::Ctx* c = lw::init(argv[2], &e2);
            std::printf("vocab-only init -> %s err=%d\n", c ? "ctx" : "null", e2);
            if (c) {
                std::vector<float> pcm(16000 * 2, 0.0f);   // 2 detik hening
                CHECK(lw::transcribe(c, pcm.data(), (int)pcm.size(), "xx-bukan-bahasa", 2) == lw::BAD_ARG);   // bahasa tak dikenal ditolak
                CHECK(lw::last_log().find("bahasa tidak dikenal") != std::string::npos);
                lw::clear_log();
                CHECK(lw::run_stats(c).find("running=0") != std::string::npos);
                int rc = lw::transcribe(c, pcm.data(), (int)pcm.size(), "ja", 2);
                std::printf("transcribe(ja) vocab-only rc=%d\n", rc);
                CHECK(rc == lw::TRANSCRIBE_FAILED || rc == lw::OK);   // gagal bersih atau (tanpa tensor) selesai; tidak crash
                std::string lg = lw::last_log();
                CHECK(lg.find("whisper_full MULAI") != std::string::npos && lg.find("bahasa=ja") != std::string::npos && lg.find("threads=2") != std::string::npos);
                CHECK(lg.find("whisper_full SELESAI") != std::string::npos);
                std::printf("---- log ----\n%s\n---- stats: %s\n", lg.c_str(), lw::run_stats(c).c_str());
                CHECK(lw::run_stats(c).find("running=0") != std::string::npos);   // flag running dilepas
                // Pembatalan + statistik saat berjalan (thread lain): audio 120 s hening, batal setelah ~0,8 s.
                std::vector<float> longp(16000 * 120, 0.0f);
                std::atomic<int> rc2{99};
                auto t0 = std::chrono::steady_clock::now();
                std::thread th([&] { rc2 = lw::transcribe(c, longp.data(), (int)longp.size(), "ja", 2); });
                std::this_thread::sleep_for(std::chrono::milliseconds(800));
                std::string mid = lw::run_stats(c);
                std::printf("stats saat berjalan: %s\n", mid.c_str());
                CHECK(mid.find("running=1") != std::string::npos);
                CHECK(lw::transcribe(c, longp.data(), 16000, "ja", 2) == lw::BUSY);   // run kedua ditolak, tidak merusak run pertama
                auto tc = std::chrono::steady_clock::now();
                lw::cancel(c);
                th.join();
                auto t1 = std::chrono::steady_clock::now();
                long lat = (long)std::chrono::duration_cast<std::chrono::milliseconds>(t1 - tc).count();
                std::printf("latensi batal=%ldms, total=%ldms, rc=%d\n", lat, (long)std::chrono::duration_cast<std::chrono::milliseconds>(t1 - t0).count(), rc2.load());
                CHECK(rc2.load() == lw::CANCELLED);
                CHECK(lw::run_stats(c).find("running=0") != std::string::npos);
                // run ulang setelah batal harus bekerja (flag cancel di-reset)
                CHECK(lw::transcribe(c, pcm.data(), (int)pcm.size(), "en", 2) == lw::OK);
                lw::free_ctx(c);
            }
        }
    } else {
        CHECK(lw::init(good.c_str(), &err) == nullptr && err == lw::UNSUPPORTED);
        CHECK(lw::transcribe(nullptr, nullptr, 0, "id", 1) == lw::UNSUPPORTED);
    }
    lw::cancel(nullptr); lw::free_ctx(nullptr);   // aman terhadap nullptr
    std::printf(fails ? "HASIL: GAGAL (%d)\n" : "HASIL: LULUS\n", fails);
    return fails ? 1 : 0;
}
