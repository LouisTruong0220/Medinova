package vn.roboworld.medinova

import android.util.Log
import com.ainirobot.agent.base.llm.LLMMessage
import com.ainirobot.agent.base.llm.Role
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * BỘ ĐIỀU PHỐI HỘI THOẠI — app tự cầm trịch, mô hình chỉ là một lời gọi CÓ KIỂM.
 *
 * Vì sao KHÔNG để AgentOS tự hoạch định: hai chuyện hỏng đã đo được trên máy thật ở
 * app Mông Dương, không phải phỏng đoán —
 *   · hỏi giấy khai sinh, mô hình KHÔNG gọi Action mà tự bịa ra danh sách giấy tờ
 *   · gọi Action xong, nhận đủ nội dung, rồi IM LUÔN vì tưởng việc đã xong
 * Chính hãng cũng khuyên vậy (phản hồi 11/08/2026, câu A8): *"AgentOS is optimized for
 * our own business scenarios, so its NLP results may not be sufficiently accurate."*
 *
 * Đường đi:
 *
 *   nghe được câu / khách gõ chữ / khách bấm nút gợi ý
 *     → ① CẤP CỨU?            → hô ngay, không hỏi mô hình
 *     → ② xin ý kiến y tế?     → đọc NGUYÊN VĂN câu C3 của Medinova
 *     → ③ ngoài phạm vi?       → đọc NGUYÊN VĂN câu dự phòng của Medinova
 *     → ④ tra kho 37 cặp hỏi–đáp tại chỗ, lấy cả MỨC TIN CẬY
 *     → ⑤ CHẮC → đọc thẳng, KHÔNG gọi mô hình (nhanh hơn, rẻ hơn, không rủi ro)
 *     → ⑥ chưa chắc → gửi mô hình DANH SÁCH CÂU HỎI ứng viên (không gửi câu trả lời)
 *     → ⑦ KIỂM dòng CH_ID → lấy câu trả lời từ kho → mới cho robot mở miệng
 *
 * ⚠ ĐIỀU KHÔNG ĐƯỢC PHÉP QUÊN: nội dung thuốc chỉ có MỘT nguồn — cột "Câu trả lời
 *   robot đọc" trong tài liệu Medinova, lấy qua Cau.layCauDoc(id). Mô hình không
 *   bao giờ nhìn thấy nội dung đó, và cũng không bao giờ được viết ra nội dung đó.
 *   Đây là yêu cầu của chính hãng (mục VI tài liệu) chứ không phải mình tự cẩn thận.
 */
object TraLoi {

    private const val TAG = "MedTraLoi"

    /** Mô hình chạy trên mạng, tra cứu chạy trên WebView — không được chặn luồng gọi. */
    private val tho = Executors.newSingleThreadExecutor()

    /**
     * Bản dự phòng CỨNG của câu dự phòng.
     *
     * Vì sao vẫn phải có dù kho đã có sẵn: lớp web có thể chưa nạp xong, hoặc
     * evaluateJavascript quá hạn. Lúc đó thà robot đọc đúng câu này còn hơn im lặng
     * trước mặt khách. Chép nguyên văn từ mục I tài liệu Medinova — sửa ở kho thì
     * nhớ sửa ở đây.
     */
    private const val DU_PHONG_CUNG =
        "Tài liệu hiện có chưa cung cấp thông tin này. Xin Quý khách trao đổi thêm với " +
        "bác sĩ, dược sĩ hoặc nhân sự phụ trách tại gian hàng."

    /**
     * Điểm vào duy nhất. Gọi được từ luồng bất kỳ — bên trong tự đẩy sang luồng phụ.
     *
     * ⚠ CẮT TIẾNG NGAY TẠI ĐÂY, trước khi làm bất cứ việc gì khác.
     *   Khách hỏi câu mới nghĩa là họ không muốn nghe nốt câu cũ. Không cắt thì
     *   `SkillApi.playText` xếp câu mới vào HÀNG ĐỢI và khách phải đứng nghe hết câu
     *   trước — mà câu trả lời của app này thường dài hai ba câu về liều lượng.
     *   Cắt cả hai đường: SkillApi (app tự đọc) và AgentCore (AgentOS tự đáp).
     */
    fun hoi(cauHoi: String) {
        val cau = cauHoi.trim()
        if (cau.length < 2) return
        /* Ngoài màn Giao tiếp AI thì không có câu hỏi nào là hợp lệ. Chốt này thừa ở
           đường nói miệng (onASRResult đã lọc bằng `dangChoNghe`) nhưng KHÔNG thừa ở
           đường gõ chữ: `hoiRobot()` là hàm JavascriptInterface, lớp web gọi được từ
           bất kỳ màn nào — và một lần gõ nhầm chỗ là robot mở miệng sai chế độ. */
        if (!MainApplication.oManAI()) {
            Log.d(TAG, "Ngoài màn Giao tiếp AI — bỏ câu hỏi '$cau'")
            return
        }
        /* Mở cửa nhận câu trả lời cho ĐÚNG lượt này. Bấm "Kết thúc" là đóng lại ngay,
           kể cả khi màn hình còn ở đó thêm mấy giây để đọc lời kết. */
        MainApplication.batDauLuotMoi()
        RobotHelper.dungDoc()
        MainApplication.dungTiengAgent()
        tho.execute { xuLy(cau) }
    }

    private fun xuLy(cau: String) {
        // ── Lớp 1: CẤP CỨU. Chặn trước mọi thứ, kể cả trước khi tra cứu.
        if (MainApplication.chanCapCuuNeuCan(cau)) { ghiNhatKy(cau, "cap-cuu", "", "", null); return }

        // ── Lớp 2: xin ý kiến y tế cá nhân. Robot không phải bác sĩ, không phải dược sĩ.
        if (MainApplication.chanHoiYTeNeuCan(cau)) { ghiNhatKy(cau, "hoi-y-te", "C3", "", null); return }

        // ── Lớp 3: giá, chỗ mua, bảo hiểm, hậu cần — không có trong tài liệu.
        if (MainApplication.chanNgoaiPhamViNeuCan(cau)) { ghiNhatKy(cau, "ngoai-pham-vi", "", "", null); return }

        // ── Lớp 4: tra kho hỏi–đáp, lấy cả độ tin cậy.
        val kho = runCatching { JSONObject(Cau.traKho(cau)) }.getOrNull()
        if (kho == null) {
            Log.w(TAG, "Không đọc được kết quả tra cứu — trả lời dự phòng")
            docCauDuPhong()
            ghiNhatKy(cau, "loi-tra-cuu", "", "", null)
            return
        }

        val muc = kho.optString("muc")
        val ungVien = kho.optJSONArray("ung_vien") ?: JSONArray()

        /* ── Lớp 4b: CHÀO HỎI. Đặt SAU tra cứu chứ không đặt trước, cố ý:
             "Xin chào, cho em hỏi Fluomizin bảo quản thế nào" phải đi tiếp vào bộ
             tra cứu. Lớp web chỉ trả câu xã giao khi cả câu NGẮN và không tra ra
             gì — xem traXaGiao().
             Vì sao phải có: đo máy thật 27/08/2026, khách nói "Xin chào." thì robot
             đáp bằng câu dự phòng "Tài liệu hiện có chưa cung cấp thông tin này".
             Chào một câu mà bị đáp thế thì khách bỏ đi ngay. */
        val xaGiao = kho.optString("xa_giao")
        if (xaGiao.isNotBlank() && muc != "chac") {
            MainApplication.tuDoc(xaGiao)
            ghiNhatKy(cau, "xa-giao", "", "", null)
            return
        }

        // ── Lớp 5: máy đã chắc thì đọc thẳng. Không có lý do gì để hỏi mô hình một
        //           câu mà bộ tra cứu đã khớp gần như nguyên văn — chỉ tổ chậm thêm
        //           một hai giây trước mặt khách, và thêm một chỗ có thể hỏng.
        if (muc == "chac" && ungVien.length() > 0) {
            val id = ungVien.getJSONObject(0).optString("id")
            docMuc(id, "")
            ghiNhatKy(cau, muc, id, "", null)
            return
        }

        // ── Lớp 6: chưa chắc → nhờ mô hình chọn giúp trong ĐÚNG danh sách ứng viên.
        if (ungVien.length() == 0) {
            docCauDuPhong()
            ghiNhatKy(cau, muc, "", "khong-co-ung-vien", null)
            return
        }

        MainApplication.hoiMoHinh(dungTinNhan(cau, muc, ungVien)) { chu, loi ->
            if (chu == null) {
                Log.w(TAG, "Mô hình không trả lời: $loi")
                /* Mô hình hỏng thì HỎI LẠI, tuyệt đối không tự đọc ứng viên đầu bảng.
                   Bộ tra cứu đã tự nhận là chưa chắc — đọc bừa lúc này đúng là kiểu
                   sai mà app tra cứu thủ tục đời trước mắc phải. */
                hoiLai(ungVien)
                ghiNhatKy(cau, muc, "", "loi:$loi", null)
            } else {
                docCauTraLoi(cau, muc, ungVien, chu)
            }
        }
    }

    /**
     * Dựng danh sách tin nhắn gửi mô hình.
     *
     * ⚠ CHỈ gửi id và CÂU HỎI của ứng viên. KHÔNG gửi câu trả lời — dù app có sẵn.
     *   Gửi câu trả lời là mời mô hình diễn đạt lại một câu về liều lượng thuốc.
     *   App tự lấy câu đó từ kho SAU KHI mô hình đã chọn xong id.
     */
    private fun dungTinNhan(cau: String, muc: String, ungVien: JSONArray): List<LLMMessage> {
        val danhSach = (0 until ungVien.length()).joinToString("\n") { i ->
            val t = ungVien.getJSONObject(i)
            val sp = when (t.optString("sp")) {
                "fluomizin" -> "Fluomizin"
                "gynoflor" -> "Gynoflor"
                else -> "chung cho cả hai sản phẩm"
            }
            "[id=${t.optString("id")}] ($sp) ${t.optString("hoi")}"
        }

        val nhac = if (muc == "chua-chac")
            "Máy CHƯA CHẮC ứng viên nào đúng. Nếu bạn cũng không thấy ứng viên nào thật " +
            "sự trả lời đúng điều Quý khách hỏi thì trả KHONG_CO, đừng chọn đại cái gần nhất."
        else
            "Máy KHÔNG tìm được câu nào khớp. Mấy ứng viên dưới đây chỉ là những câu điểm " +
            "cao nhất trong kho, rất có thể không cái nào đúng. Mặc định nên trả KHONG_CO."

        return listOf(
            LLMMessage(Role.SYSTEM, MainApplication.PERSONA + "\n\n" + MainApplication.LUAT_TRA_LOI),
            LLMMessage(Role.USER,
                "DANH SÁCH ỨNG VIÊN (máy vừa tra trong tài liệu Medinova cài sẵn trong robot):\n" +
                danhSach + "\n\n" + nhac + "\n\n" +
                "Quý khách vừa nói: \"" + cau + "\"")
        )
    }

    /* ══════════════════════════════════════════════════════════════════
       CHỐT AN TOÀN — kiểm câu trả lời của mô hình TRƯỚC KHI robot mở miệng
       ══════════════════════════════════════════════════════════════════ */

    /** Dòng cuối bắt buộc, ví dụ `CH_ID: F4` hoặc `CH_ID: KHONG_CO`. */
    private val DONG_ID = Regex("""CH_ID\s*:\s*([A-Za-z0-9_]+)""", RegexOption.IGNORE_CASE)

    private fun docCauTraLoi(cau: String, muc: String, ungVien: JSONArray, chuGoc: String) {
        /* Cửa vào của đường DÀI NHẤT: câu này vừa từ đám mây về, khách đã đợi vài giây
           và có thể đã bỏ đi. Chặn ngay ở đây thì khỏi ghi nhật ký một lượt trả lời mà
           không ai nghe. Hai lối ra bên dưới (tuDoc, docMuc) vẫn giữ chốt riêng. */
        if (!MainApplication.choPhepNoi()) {
            Log.d(TAG, "Mô hình trả lời muộn, khách đã rời màn Giao tiếp AI — bỏ")
            return
        }
        val khop = DONG_ID.find(chuGoc)
        val ma = khop?.groupValues?.get(1)?.uppercase().orEmpty()
        var dan = DONG_ID.replace(chuGoc, "").trim()

        // Thiếu hẳn dòng mã → coi như không hợp lệ. Sai theo hướng an toàn.
        if (ma.isEmpty()) {
            Log.w(TAG, "Mô hình bỏ dòng CH_ID — bỏ câu trả lời. Nguyên văn: $chuGoc")
            docCauDuPhong()
            ghiNhatKy(cau, muc, "", "thieu-ma", chuGoc)
            return
        }

        /* Câu dẫn của mô hình phải SẠCH nội dung thuốc. Bẩn thì bỏ câu dẫn đi chứ
           không bỏ cả câu trả lời — id đã được kiểm riêng ở dưới, và câu trả lời
           thì lấy từ kho chứ không lấy từ mô hình. */
        if (dan.isNotBlank() && MainApplication.cauCuaMoHinhCoNoiDungThuoc(dan)) {
            Log.w(TAG, "Câu dẫn của mô hình chạm vào nội dung thuốc — bỏ câu dẫn: $dan")
            dan = ""
        }
        if (dan.length > 160) dan = ""      // "một câu ngắn" mà dài thế này là nó đang kể lể

        if (ma == "TAM_SU") {
            /* Chuyện ngoài lề — chào hỏi, cảm ơn, khen robot. Cứ để mô hình nói tự
               nhiên, đó chính là phần "giao tiếp với khách" mà app này sinh ra để làm.
               Nhưng đã lọc sạch nội dung thuốc ở trên rồi mới tới đây. */
            MainApplication.tuDoc(dan.ifBlank { "Dạ vâng ạ. Quý khách muốn tìm hiểu sản phẩm nào ạ?" })
            ghiNhatKy(cau, muc, "TAM_SU", "", chuGoc)
            return
        }

        if (ma == "KHONG_CO") {
            /* Hai tình huống rất khác nhau:
             *  a) mô hình hỏi lại cho rõ ("Quý khách hỏi về Fluomizin hay Gynoflor ạ?")
             *     — rất đúng việc, cho nói, vì bảng ứng viên đang hiện sẵn trên màn hình.
             *  b) mô hình im, hoặc câu dẫn đã bị lọc — đọc câu dự phòng của Medinova. */
            if (dan.isNotBlank()) {
                MainApplication.tuDoc(dan)
                ghiNhatKy(cau, muc, "KHONG_CO-hoi-lai", "", chuGoc)
            } else {
                docCauDuPhong()
                ghiNhatKy(cau, muc, "KHONG_CO", "", chuGoc)
            }
            return
        }

        // Mã phải là id của MỘT trong những ứng viên vừa gửi đi.
        val hopLe = (0 until ungVien.length())
            .map { ungVien.getJSONObject(it).optString("id") }
            .any { it.equals(ma, ignoreCase = true) }

        if (!hopLe) {
            Log.w(TAG, "Mô hình trả id LẠC '$ma' — không nằm trong danh sách ứng viên. Bỏ.")
            docCauDuPhong()
            ghiNhatKy(cau, muc, "lac:$ma", "", chuGoc)
            return
        }

        docMuc(ma, dan)
        ghiNhatKy(cau, muc, ma, "", chuGoc)
    }

    /* ══════════════════════════════════════════════════════════════════
       ĐƯỜNG DUY NHẤT ĐƯA NỘI DUNG THUỐC RA LOA
       ══════════════════════════════════════════════════════════════════ */

    /**
     * Đọc NGUYÊN VĂN một mục trong kho, kèm câu dẫn (được phép rỗng).
     *
     * Đây là hàm duy nhất trong cả app được phép phát nội dung thuốc. Nội dung lấy
     * từ lớp web qua Cau.layCauDoc — tức là lấy thẳng từ file DOCX của Medinova đã
     * bóc sang JSON. Kotlin KHÔNG giữ bản sao nào của 37 câu trả lời, cố ý: giữ bản
     * sao là có ngày hai bên lệch nhau sau một lần hãng sửa tài liệu.
     */
    private fun docMuc(id: String, cauDan: String) {
        /* ⚠ Khách đã rời màn Giao tiếp AI thì KHÔNG đọc nữa — kể cả khi câu trả lời đã
           tra xong và đúng. Đây là lối ra thứ hai của tầng hội thoại (lối kia là
           MainApplication.tuDoc, cũng có đúng chốt này). Bỏ một trong hai là có ngày
           robot đứng đọc chuyện liều thuốc trên màn chờ. */
        if (!MainApplication.choPhepNoi()) {
            Log.d(TAG, "Đã rời màn Giao tiếp AI — không đọc mục '$id'")
            return
        }
        val noiDung = Cau.layCauDoc(id)
        if (noiDung.isBlank()) {
            Log.w(TAG, "Kho không trả về nội dung cho id '$id' — đọc câu dự phòng")
            docCauDuPhong()
            return
        }
        Cau.hienMuc(id, cauDan)
        val cau = if (cauDan.isBlank()) noiDung else "$cauDan $noiDung"
        /* Cắt trước khi đọc — xem chú thích ở hoi(). Câu trả lời của mô hình về tới
           muộn vài giây, trong lúc đó khách có thể đã bấm một nút gợi ý khác. */
        RobotHelper.dungDoc()
        MainApplication.dungTiengAgent()
        MainApplication.ghiNhoTuNoi(cau)
        RobotHelper.doc(cau) {}
    }

    /** Đọc nguyên văn một mục, không câu dẫn. MainApplication gọi cho lớp chặn ②. */
    fun docNguyenVan(id: String) = docMuc(id, "")

    /** Câu dự phòng của Medinova — dùng cho mọi ngã rẽ "không biết". */
    fun docCauDuPhong() {
        val c = Cau.layCauDoc("DU_PHONG").ifBlank { DU_PHONG_CUNG }
        MainApplication.tuDoc(c)
    }

    /** Chưa chắc và không nhờ được mô hình → hỏi lại bằng chính câu hỏi của ứng viên. */
    private fun hoiLai(ungVien: JSONArray) {
        val ds = (0 until minOf(3, ungVien.length()))
            .map { ungVien.getJSONObject(it).optString("hoi") }
            .filter { it.isNotBlank() }
        if (ds.isEmpty()) { docCauDuPhong(); return }
        MainApplication.tuDoc(
            "Xin lỗi, em chưa chắc ý của Quý khách. Có phải Quý khách muốn hỏi: " +
            ds.joinToString(" hay ") { "\"$it\"" } + " không ạ?")
    }

    /* ══════════════════════════════════════════════════════════════════
       NHẬT KÝ — để hiệu chỉnh ngưỡng và để biết chi phí token
       ══════════════════════════════════════════════════════════════════ */

    /**
     * Ghi mỗi lượt hỏi ra thẻ nhớ. Lấy về bằng:
     *
     *   adb pull /sdcard/Android/data/vn.roboworld.medinova/files/nhat-ky
     *
     * Dùng getExternalFilesDir nên KHÔNG cần xin quyền lưu trữ, và gỡ app là dọn sạch theo.
     *
     * ⚠ File này ghi lại câu khách hỏi ở một gian hàng thuốc phụ khoa. Đó là dữ liệu
     *   riêng tư và nhạy cảm. Lấy về để hiệu chỉnh xong thì XOÁ, đừng để tồn trên máy,
     *   và tuyệt đối đừng gửi ra ngoài khi chưa hỏi anh Trường và Medinova.
     */
    private fun ghiNhatKy(cau: String, muc: String, ma: String, loi: String, traLoi: String?) {
        runCatching {
            val ctx = MainApplication.boiCanh ?: return
            val thuMuc = File(ctx.getExternalFilesDir(null), "nhat-ky").apply { mkdirs() }
            val ngay = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val gio = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val dong = listOf(gio, muc, ma, loi, cau.replace('\n', ' '),
                              (traLoi ?: "").replace('\n', ' ').take(300))
                .joinToString("\t") + "\n"
            File(thuMuc, "hoi-$ngay.tsv").appendText(dong)
        }.onFailure { Log.w(TAG, "Không ghi được nhật ký: ${it.message}") }
    }
}
