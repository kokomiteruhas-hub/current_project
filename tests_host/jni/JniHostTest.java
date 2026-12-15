import com.localify.app.spike.WhisperNative;
import java.nio.file.*;

// Uji HOST JNI (JVM x86_64). args: <dir kerja> [model uji vocab-only dari repo whisper.cpp: models/for-tests-ggml-base.bin]
public class JniHostTest {
    static int fails = 0;
    static void check(boolean c, String what) { System.out.println((c ? "ok   " : "FAIL ") + what); if (!c) fails++; }
    static long rssKb() throws Exception {
        for (String l : Files.readAllLines(Paths.get("/proc/self/status"))) if (l.startsWith("VmRSS:")) return Long.parseLong(l.replaceAll("[^0-9]", ""));
        return -1;
    }
    public static void main(String[] a) throws Exception {
        Path dir = Paths.get(a[0]); Files.createDirectories(dir);
        Path bad = dir.resolve("bad.bin"), empty = dir.resolve("magic_only.bin");
        Files.write(bad, "NOTGGML!".getBytes());
        Files.write(empty, new byte[]{0x6c, 0x6d, 0x67, 0x67, 0, 0, 0, 0});
        System.out.println("engine=" + WhisperNative.nativeEngineAvailable() + " info=" + WhisperNative.nativeEngineInfo());

        // --- demonstrasi akar bug B-1 (aritmetika murni; nilai contoh pointer ber-tag Android arm64) ---
        long tagged = 0xb40000781ea1cab0L;
        check(tagged < 0 && (int) tagged == 513919664, "pointer ber-tag 0xb40000781ea1cab0: negatif sbg long, toInt()==513919664 (= 'KODE_513919664' di log perangkat)");

        long h = WhisperNative.nativeInit(dir.resolve("tidak_ada.bin").toString());
        check(h == 0 && WhisperNative.nativeLastError() == -2, "berkas hilang -> handle 0, FILE_MISSING");
        h = WhisperNative.nativeInit(bad.toString());
        check(h == 0 && WhisperNative.nativeLastError() == -3, "magic salah -> handle 0, BAD_MAGIC");
        WhisperNative.nativeClearLog();
        h = WhisperNative.nativeInit(empty.toString());
        String log = WhisperNative.nativeLastLog();
        check(h == 0 && WhisperNative.nativeLastError() == -4, "magic benar tapi kosong -> handle 0, INIT_FAILED");
        check(log.contains("no tensors loaded") && log.contains("[localify] n_vocab <= 0"), "log asli whisper.cpp tertangkap + alasan localify");
        System.out.println("---- cuplikan log native ----");
        String[] ls = log.split("\n"); for (int i = Math.max(0, ls.length - 6); i < ls.length; i++) System.out.println("  | " + ls[i]);

        // --- kebocoran pada jalur gagal: 300x init gagal (tiap init mengalokasi ~40 MB lalu harus dibebaskan) ---
        for (int i = 0; i < 20; i++) WhisperNative.nativeInit(empty.toString());
        long r0 = rssKb();
        for (int i = 0; i < 300; i++) WhisperNative.nativeInit(empty.toString());
        long r1 = rssKb();
        System.out.println("RSS sebelum=" + r0 + " kB sesudah 300 init gagal=" + r1 + " kB (delta " + (r1 - r0) + " kB)");
        check(r1 - r0 < 20_000, "tidak ada pertumbuhan RSS berarti pada jalur gagal (<20 MB untuk 300 kali)");

        if (a.length > 1 && WhisperNative.nativeEngineAvailable() == 1) {
            // --- jalur SUKSES + siklus muat/bebas (model uji vocab-only resmi dari repo; BUKAN model H1) ---
            WhisperNative.nativeClearLog();
            h = WhisperNative.nativeInit(a[1]);
            check(h != 0 && WhisperNative.nativeLastError() == 0, "model uji -> handle != 0 (0x" + Long.toHexString(h) + "), OK");
            // Sesi 3: jalur transkripsi lewat JNI (model uji tanpa tensor => BUKAN uji inference).
            float[] sil = new float[16000 * 2];
            check(WhisperNative.nativeTranscribe(h, sil, "xx-bukan-bahasa", 2) == -8, "bahasa tak dikenal -> BAD_ARG(-8) lewat JNI");
            WhisperNative.nativeClearLog();
            int trc = WhisperNative.nativeTranscribe(h, sil, "ja", 2);
            String st = WhisperNative.nativeRunStats(h);
            System.out.println("transcribe rc=" + trc + " stats=" + st);
            check(trc == 0 && st.startsWith("running=0") && st.contains("langkah-decode="), "transkripsi pendek kembali; nativeRunStats terbaca (ASCII)");
            check(WhisperNative.nativeLastLog().contains("whisper_full SELESAI") && WhisperNative.nativeProgress(h) == 100, "log mulai/selesai + progres terjepit 0..100");
            final long hh = h; final float[] lng = new float[16000 * 120]; final int[] rc2 = {99};
            Thread th = new Thread(() -> rc2[0] = WhisperNative.nativeTranscribe(hh, lng, "ja", 2));
            th.start(); Thread.sleep(600);
            check(WhisperNative.nativeRunStats(h).startsWith("running=1"), "nativeRunStats dari thread lain saat berjalan: running=1");
            WhisperNative.nativeCancel(h); th.join();
            check(rc2[0] == -5, "batal dari thread lain -> CANCELLED(-5)");
            WhisperNative.nativeFree(h);
            for (int i = 0; i < 10; i++) WhisperNative.nativeFree(WhisperNative.nativeInit(a[1]));
            long s0 = rssKb();
            for (int i = 0; i < 100; i++) { long x = WhisperNative.nativeInit(a[1]); if (x == 0) { fails++; break; } WhisperNative.nativeFree(x); }
            long s1 = rssKb();
            System.out.println("RSS sebelum=" + s0 + " kB sesudah 100 siklus muat/bebas=" + s1 + " kB (delta " + (s1 - s0) + " kB)");
            check(s1 - s0 < 20_000, "tidak ada pertumbuhan RSS berarti pada 100 siklus muat/bebas");
        }
        System.out.println(fails == 0 ? "HASIL: LULUS" : "HASIL: GAGAL (" + fails + ")");
        System.exit(fails == 0 ? 0 : 1);
    }
}
