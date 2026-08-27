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

    /** Mic tự tắt sau khi khách dứt câu — lớp web đổi lại nút micro cho khớp. */
    fun baoMicTuTat() {
        val w = web ?: return
        w.post { w.evaluateJavascript("window.baoMicTuTat && window.baoMicTuTat()", null) }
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

    /**
     * Dừng đọc giữa chừng. Web gọi: CAU.dungDoc()
     *
     * ⚠ Phải cắt CẢ HAI đường phát tiếng, không chỉ một:
     *   · `SkillApi.stopTTS`  — đường app tự đọc (mọi câu do app soạn đi lối này)
     *   · `AgentCore.stopTTS` — đường của AgentOS, khi mô hình tự mở miệng
     * Cắt một đường thôi thì có lúc bấm Kết thúc mà robot vẫn nói nốt câu, người bấm
     * tưởng máy treo rồi bấm loạn thêm mấy nút nữa.
     *
     * Lớp web gọi hàm này ở ba chỗ, cả ba đều là yêu cầu của anh Trường:
     *   · rời màn Trò chuyện          → im ngay, không đọc nốt
     *   · trước mỗi câu đọc mới       → chuyển câu là ngắt câu cũ ngay
     *   · dừng hoặc bỏ qua chặng du hành → không kéo câu chào sang chặng sau
     */
    @JavascriptInterface
    fun dungDoc() {
        RobotHelper.dungDoc()
        MainApplication.dungTiengAgent()
    }

    private fun baoDocXong() {
        val w = web ?: return
        w.post { w.evaluateJavascript("window.robotDocXong && window.robotDocXong()", null) }
    }

    // ───────────────── Micro & mô hình hội thoại của hãng ─────────────────
    //
    // ⚠ Đừng quay lại webkitSpeechRecognition của trình duyệt: trên WebView robot hàm
    //   đó TỒN TẠI nhưng start() ném ngay error=not-allowed. App tra cứu thủ tục đời
    //   trước câm micro suốt hai tuần vì chuyện này. Mic PHẢI đi qua Agent SDK.

    /**
     * VÀO / RỜI chế độ Giao tiếp AI. Lớp web gọi đúng ở `ve()`, một chỗ duy nhất.
     *
     * ⚠ Khác `batMic`/`tatMic`: hai hàm kia chỉ đóng mở **micro** (nút micro trong màn
     *   trò chuyện bấm vào là gọi chúng). Hai hàm này đóng mở cả **quyền mở miệng** của
     *   tầng hội thoại và đánh thức mô hình. Khách vào màn trò chuyện lúc mạng chưa
     *   thông thì mic đóng nhưng vẫn gõ chữ hỏi được — nên không gộp làm một được.
     */
    @JavascriptInterface
    fun vaoAI() = MainApplication.vaoCheDoAI()

    /** Rời màn Trò chuyện: cắt tiếng, tắt mic, vứt câu trả lời đang trên đường về. */
    @JavascriptInterface
    fun roiAI() = MainApplication.roiCheDoAI()

    @JavascriptInterface
    fun batMic() {
        MainApplication.batMicro()
        /* BẤM-MỚI-NGHE: đặt trần cứng phòng khi khách bấm rồi bỏ đi. Câu nói đầu tiên
           nghe được sẽ thay cái hẹn này bằng đồng hồ một giây — xem MainApplication. */
        MainApplication.henTatMicNeuKhongAiNoi()
    }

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

    // ═══════════════════════ CHẾ ĐỘ DU HÀNH ═══════════════════════
    //
    // Robot rời gian hàng, đi vòng tròn qua năm điểm, vừa đi vừa đọc câu chào mừng.
    //
    // ⚠ CÂU CHÀO ĐỌC Ở LỚP WEB, KHÔNG đọc ở đây. Lớp web mới biết đang ở chặng thứ
    //   mấy nên mới chọn được câu chào khác nhau cho từng chặng; nhét một câu cố
    //   định vào đây là năm chặng nói y hệt nhau.

    /**
     * Robot đi tới một điểm trên bản đồ.
     *
     * ⚠ Tên điểm do LỚP WEB truyền xuống, lấy nguyên từ noi-dung.json → `du_hanh.diem`,
     *   KHÔNG ghép chuỗi ở đây. App tra cứu thủ tục đời trước ghi cứng "Quay $so" trong
     *   Kotlin nên mỗi lần đổi tên điểm là phải build lại APK. Ở đây đổi tên điểm chỉ
     *   cần sửa dung-du-lieu.py rồi chạy hai script.
     *
     * Tên phải trùng TỪNG KÝ TỰ với điểm kỹ thuật đặt lúc quét bản đồ — không dấu
     * tiếng Việt, đúng hoa/thường, đúng một dấu cách. Sai một ký tự là
     * ERROR_DESTINATION_NOT_EXIST. dung-app.py có cổng kiểm chuyện này.
     */
    @JavascriptInterface
    fun diToiDiem(tenDiem: String?) {
        val diem = tenDiem.orEmpty().trim()
        Log.d(TAG, "Du hành: xin đi tới '$diem'")
        if (diem.isEmpty()) { baoDiChuyen("loi", "Chưa cấu hình điểm đến."); return }

        val vuong = RobotHelper.lyDoChuaSanSang()
        if (vuong != null) { baoDiChuyen("loi", vuong); return }

        baoDiChuyen("bat-dau", "")
        RobotHelper.dieuHuongToi(
            diem,
            khiToiNoi = { baoDiChuyen("toi-noi", "") },
            khiLoi = { loi ->
                // Dừng hẳn lệnh đi, không để robot kẹt ở trạng thái "đang điều hướng"
                RobotHelper.dungDieuHuong()
                baoDiChuyen("loi", loi)
            },
            /* CHỈ đẩy chữ lên màn hình. Tuyệt đối không gọi RobotHelper.doc ở đây:
               robot đang đọc câu chào mừng, một câu "phía trước có vật cản" chen vào
               giữa là cắt mất câu chào — đúng thứ chế độ này sinh ra để làm. */
            khiCapNhat = { tin -> baoDiChuyen("dang-di", tin) }
        )
    }

    /** Dừng đi giữa chừng — người bấm Dừng, hoặc bỏ qua chặng. */
    @JavascriptInterface
    fun dungDiChuyen() {
        RobotHelper.dungDieuHuong()
        baoDiChuyen("da-dung", "")
    }

    private fun baoDiChuyen(trangThai: String, loiNhan: String) {
        val w = web ?: return
        val js = "window.baoDiChuyen && window.baoDiChuyen(${JSONObject.quote(trangThai)}," +
                 "${JSONObject.quote(loiNhan)})"
        w.post { w.evaluateJavascript(js, null) }
    }

    /**
     * Hỏi robot: bản đồ đang có những điểm nào, đã định vị chưa.
     * Kết quả đẩy ngược lên web qua window.baoTinhTrangBanDo(json).
     *
     * Dùng lúc lắp đặt để biết chắc năm điểm "Diem 1".."Diem 5" đã đặt đúng tên chưa,
     * thay vì bấm Du hành rồi ngồi đoán vì sao robot đứng im.
     */
    @JavascriptInterface
    fun kiemTraBanDo() {
        RobotHelper.daDinhVi { dinhVi ->
            RobotHelper.layDanhSachDiem { ds ->
                val w = web ?: return@layDanhSachDiem
                val j = JSONObject()
                j.put("daDinhVi", dinhVi)
                j.put("danhSachDiem", ds ?: "")
                Log.d(TAG, "Bản đồ: đãĐịnhVị=$dinhVi điểm=$ds")
                val js = "window.baoTinhTrangBanDo && " +
                         "window.baoTinhTrangBanDo(${JSONObject.quote(j.toString())})"
                w.post { w.evaluateJavascript(js, null) }
            }
        }
    }
}
