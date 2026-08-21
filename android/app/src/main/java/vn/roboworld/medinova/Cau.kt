package vn.roboworld.medinova

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Cây cầu hai chiều giữa giao diện web (index.html) và phần cứng robot.
 *
 *   Web  →  Android :  đối tượng `CAU` trong JavaScript, xem các hàm @JavascriptInterface
 *   Android  →  Web :  gọi hàm JS qua evaluateJavascript, xem hienMuc / guiLoiNoi
 *
 * ⚠ Mọi hàm @JavascriptInterface đều chạy trên LUỒNG RIÊNG của WebView, không phải
 *   luồng giao diện. Đụng tới WebView thì phải post về luồng chính, nếu không app văng.
 *
 * ⚠ ĐIỀU QUAN TRỌNG NHẤT CỦA FILE NÀY: nội dung thuốc chỉ đi MỘT chiều và chỉ đi qua
 *   `layCauDoc(id)`. Kho hỏi–đáp nằm trong lớp web (sinh ra từ file DOCX của Medinova),
 *   Kotlin không giữ bản sao nào — nên không thể có chuyện hai bên lệch nhau sau một
 *   lần sửa nội dung. Muốn đổi câu trả lời: sửa DOCX → chạy dung-du-lieu.py →
 *   dung-app.py. Không phải build lại APK nếu chỉ đổi chữ.
 */
object Cau {

    private const val TAG = "MedCau"

    @Volatile
    private var web: WebView? = null

    fun gan(w: WebView) { web = w }
    fun go() { web = null }

    // ───────────────────── Android → Web ─────────────────────

    /**
     * Đẩy từng mẩu lời nói lên khung hội thoại.
     *
     * @param ai   "nguoi" (robot nghe được khách nói) hoặc "robot" (robot đang đọc)
     * @param chu  nội dung
     * @param xong true = câu đã chốt · false = chữ còn đang chảy, sẽ được thay tiếp
     */
    fun guiLoiNoi(ai: String, chu: String, xong: Boolean) {
        val w = web ?: return
        val js = "window.nhanLoiNoi && window.nhanLoiNoi(${JSONObject.quote(ai)}," +
                 "${JSONObject.quote(chu)},$xong)"
        w.post { w.evaluateJavascript(js, null) }
    }

    /**
     * Hiện MỘT mục nguyên văn trong kho lên màn hình, kèm câu dẫn (có thể rỗng).
     * Chỉ TraLoi mới được gọi, và chỉ sau khi đã kiểm id là hợp lệ.
     */
    fun hienMuc(id: String, cauDan: String) {
        val w = web ?: return
        val js = "window.hienMuc && window.hienMuc(${JSONObject.quote(id)},${JSONObject.quote(cauDan)})"
        w.post { w.evaluateJavascript(js) { kq -> Log.d(TAG, "hienMuc($id) -> $kq") } }
    }

    /** Hiện một câu do CHÍNH APP soạn (câu chặn, câu dự phòng, câu hỏi lại). */
    fun hienCauCuaApp(chu: String) {
        val w = web ?: return
        val js = "window.hienCauCuaApp && window.hienCauCuaApp(${JSONObject.quote(chu)})"
        w.post { w.evaluateJavascript(js, null) }
    }

    /**
     * Báo cho lớp web biết mô hình đã trả lời được thật.
     * Lớp web giấu nút micro cho tới lúc nhận được tin này — nút bấm không phản ứng
     * trước mặt khách còn tệ hơn không có nút.
     */
    fun baoAISanSang(sanSang: Boolean) {
        val w = web ?: return
        w.post { w.evaluateJavascript("window.baoAISanSang && window.baoAISanSang($sanSang)", null) }
    }

    /**
     * Chờ lớp web trả lời một biểu thức JS. Dùng cho hai việc: tra kho và lấy câu đọc.
     *
     * ⚠ KHÔNG gọi từ luồng chính: hàm chặn luồng gọi để chờ, mà việc nó chờ lại chạy
     *   trên luồng chính — gọi từ luồng chính là tự khoá chính mình.
     */
    private fun hoiWeb(js: String, hanMs: Long = 1200): String {
        val w = web ?: return ""
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Log.w(TAG, "hoiWeb gọi từ luồng chính — bỏ qua để khỏi treo")
            return ""
        }
        var kq = ""
        val cho = CountDownLatch(1)
        Handler(Looper.getMainLooper()).post {
            w.evaluateJavascript(js) { raw ->
                // evaluateJavascript trả về chuỗi ĐÃ mã hoá JSON: "…" kèm dấu nháy
                kq = runCatching {
                    if (raw.isNullOrBlank() || raw == "null") ""
                    else JSONObject("{\"v\":$raw}").getString("v")
                }.getOrDefault("")
                cho.countDown()
            }
        }
        if (!cho.await(hanMs, TimeUnit.MILLISECONDS)) Log.w(TAG, "hoiWeb quá hạn $hanMs ms")
        return kq
    }

    /**
     * Tra kho hỏi–đáp, TRẢ VỀ JSON gồm mức tin cậy và danh sách ứng viên.
     *
     * ⚠ JSON này KHÔNG chứa câu trả lời, chỉ chứa id và CÂU HỎI của ứng viên. Cố ý:
     *   nó sẽ được gửi lên mô hình ngôn ngữ, mà nội dung thuốc thì tuyệt đối không
     *   được đi qua mô hình để nó diễn đạt lại. Câu đọc lấy riêng bằng layCauDoc().
     */
    fun traKho(cau: String): String =
        hoiWeb("window.tomTatChoAI ? window.tomTatChoAI(${JSONObject.quote(cau)}) : ''")

    /** Câu robot đọc thành tiếng cho một mục — NGUỒN DUY NHẤT của nội dung thuốc. */
    fun layCauDoc(id: String): String =
        hoiWeb("window.layCauDoc ? window.layCauDoc(${JSONObject.quote(id)}) : ''")

    // ───────────────────── Web → Android ─────────────────────

    /** Đọc thành tiếng bằng giọng của robot. Web gọi: CAU.doc("…") */
    @JavascriptInterface
    fun doc(vanBan: String?) {
        val t = vanBan.orEmpty()
        if (t.isBlank()) return
        MainApplication.ghiNhoTuNoi(t)
        RobotHelper.doc(t) { baoDocXong() }
    }

    @JavascriptInterface
    fun dungDoc() = RobotHelper.dungDoc()

    private fun baoDocXong() {
        val w = web ?: return
        w.post { w.evaluateJavascript("window.robotDocXong && window.robotDocXong()", null) }
    }

    // ───────────────── Micro & mô hình hội thoại của hãng ─────────────────
    //
    // ⚠ Đừng quay lại webkitSpeechRecognition của trình duyệt: trên WebView robot hàm
    //   đó TỒN TẠI nhưng start() ném ngay error=not-allowed. App tra cứu thủ tục đời
    //   trước câm micro suốt hai tuần vì chuyện này. Mic PHẢI đi qua Agent SDK.

    @JavascriptInterface
    fun batMic() = MainApplication.batMicro()

    @JavascriptInterface
    fun tatMic() = MainApplication.tatMicro()

    @JavascriptInterface
    fun micDangMo(): Boolean = MainApplication.micDangMo()

    /**
     * Gõ chữ và bấm nút gợi ý — đi CÙNG MỘT ĐƯỜNG với nói miệng.
     *
     * ⚠ Cả hai đều vào `TraLoi.hoi`, để mọi lớp chặn chỉ viết một lần. App đời trước
     *   cho gõ chữ đi `AgentCore.query()` còn nói miệng đi đường khác, nên mỗi lần
     *   thêm một lớp chặn là phải nhớ sửa hai chỗ — kiểu gì cũng có ngày quên.
     */
    @JavascriptInterface
    fun hoiRobot(cau: String?) {
        TraLoi.hoi(cau.orEmpty())
    }

    /** Bắt đầu lượt khách mới — xoá ngữ cảnh để chuyện của người trước không dính sang. */
    @JavascriptInterface
    fun xoaNguCanh() { MainApplication.xoaNguCanh() }

    /** Kể cho mô hình biết màn hình đang hiện gì — xem MainApplication.moTaManHinh. */
    @JavascriptInterface
    fun moTaManHinh(mo: String?) {
        val t = mo.orEmpty()
        if (t.isNotBlank()) MainApplication.moTaManHinh(t)
    }

    /** Tự kiểm lúc lắp đặt: appId đang chạy, Agent SDK bind chưa, mic đang mở hay tắt. */
    @JavascriptInterface
    fun thongTinAI(): String = MainApplication.thongTinAI()

    /** Chẩn đoán đường lên mô hình. DevTools: CAU.thuLLM('Xin chào', false) */
    @JavascriptInterface
    fun thuLLM(cauHoi: String?, @Suppress("UNUSED_PARAMETER") khongDungNua: Boolean) {
        MainApplication.thuLLM(cauHoi.orEmpty().ifBlank { "Xin chào, bạn là ai?" })
    }

    /** Vì sao robot chưa nói được — chuỗi rỗng nghĩa là sẵn sàng. */
    @JavascriptInterface
    fun lyDoChuaSanSang(): String = RobotHelper.lyDoChuaSanSang() ?: ""
}
