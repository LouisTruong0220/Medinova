package vn.roboworld.medinova

import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.ainirobot.agent.AgentCore
import com.ainirobot.agent.AppAgent
import com.ainirobot.agent.LLMCallback
import com.ainirobot.agent.OnTranscribeListener
import com.ainirobot.agent.action.Action
import com.ainirobot.agent.action.Actions
import com.ainirobot.agent.assit.LLMResponse
import com.ainirobot.agent.base.Transcription
import com.ainirobot.agent.base.llm.LLMConfig
import com.ainirobot.agent.base.llm.LLMMessage
import com.ainirobot.agent.base.llm.Role

/**
 * Điểm khởi động của app đại sứ Medinova.
 *
 * Phân vai giữa hai tầng — chỗ dễ hiểu nhầm nhất:
 *
 *   • RobotApi / SkillApi  → đọc thành tiếng. App sống bằng tầng này, không phụ
 *                            thuộc Agent SDK.
 *   • Agent SDK 0.4.7      → nghe (ASR) và gọi mô hình ngôn ngữ. App KHÔNG để
 *                            AgentOS tự hoạch định — xem `isDisablePlan` và TraLoi.kt.
 *
 * Chép lối làm đã chạy được trên app Mông Dương (11/08) và app Uông Bí (17/08).
 * Bốn thứ dưới đây từng làm mất nhiều ngày, đừng đổi nếu chưa đọc kỹ chú thích:
 *   ① SDK phải lấy từ gói offline, không lấy JitPack   (xem app/build.gradle.kts)
 *   ② `businessInfo` phải là null, không được là ""     (xem hoiMoHinh)
 *   ③ bốn công tắc của hãng đều mặc định SAI với app này (xem onCreate)
 *   ④ việc an toàn chặn bằng MÃ, không chặn bằng prompt  (xem ba hàm chan…NeuCan)
 *
 * ĐIỂM KHÁC HẲN HAI APP TRƯỚC — và là điểm quan trọng nhất của app này:
 * đây là nội dung THUỐC của một hãng dược. Mô hình ngôn ngữ KHÔNG BAO GIỜ được
 * sinh ra nội dung thuốc. Nó chỉ được làm đúng hai việc:
 *   · chọn giúp một id trong danh sách ứng viên app đưa
 *   · soạn một câu dẫn ngắn, không số, không tên thuốc
 * Còn câu trả lời thì app đọc NGUYÊN VĂN cột "Câu trả lời robot đọc" trong tài
 * liệu Medinova. Chính hãng dặn thế trong mục VI của tài liệu, và đó cũng là
 * cách duy nhất để trình dược viên đứng cạnh dám để robot nói.
 *
 * LƯU Ý: mỗi app CHỈ ĐƯỢC CÓ MỘT thực thể AppAgent.
 */
class MainApplication : Application() {

    companion object {
        private const val TAG = "MedApp"

        @Volatile private var agent: AppAgent? = null

        /** Bối cảnh ứng dụng — TraLoi cần để ghi nhật ký ra thẻ nhớ. */
        @Volatile var boiCanh: android.content.Context? = null; private set

        /**
         * Mô hình đã trả lời thật ít nhất một lần chưa.
         *
         * ⚠ KHÔNG suy ra từ "AppAgent dựng được". AppAgent dựng thành công ngay cả khi
         *   dịch vụ của hãng không bind được — nó không ném lỗi. Cờ này chỉ bật khi mô
         *   hình trả lời thật, hoặc khi nghe được một câu ASR thật. Nút micro bấm vào
         *   không phản ứng, trước mặt khách của hãng dược, tệ hơn nhiều so với không có nút.
         */
        @Volatile private var agentSanSang = false

        /**
         * App có ĐANG MUỐN NGHE không.
         *
         * Chốt cuối cùng thay cho `isMicrophoneMuted`: micro của máy để nguyên, nhưng
         * ngoài màn Trò chuyện thì mọi câu nghe được đều bị bỏ ngay ở `onASRResult`.
         * Khách đi ngang nói gì robot cũng không đáp — đúng yêu cầu "chỉ phát âm thanh
         * trong chế độ đó", mà không phải khoá chết micro.
         */
        @Volatile private var dangChoNghe = false

        /**
         * KHÁCH ĐANG Ở MÀN HỘI THOẠI NÀO — cờ RỘNG HƠN `dangChoNghe`.
         *
         * ⚠ Vì sao phải tách khỏi `dangChoNghe`: `dangChoNghe` là **mic**, mà mic là
         *   BẤM-MỚI-NGHE và chỉ mở được khi mô hình đã trả lời được (`agentSanSang`).
         *   Khách vào màn trò chuyện lúc đường lên đám mây chưa thông thì mic đóng, nhưng
         *   họ vẫn GÕ CHỮ hỏi được — dùng `dangChoNghe` làm chốt cho phép nói là bịt luôn
         *   cả đường gõ.
         *
         * Trạng thái này mở khi vào một màn hội thoại, đóng ngay khi rời. Nó là chốt cho
         * phép **mở miệng**: mọi câu trả lời của tầng hội thoại (TraLoi và ba lớp chặn)
         * đều phải qua nó. Câu trả lời của mô hình về muộn vài giây, trong lúc đó
         * khách đã bấm "Kết thúc" — không có nó thì robot đứng đọc chuyện liều thuốc
         * trên màn chờ, trước mặt người khách tiếp theo.
         *
         */
        enum class ManHoiThoai { NGOAI, MEDINOVA }

        @Volatile private var man = ManHoiThoai.NGOAI

        /**
         * CÒN CHỜ CÂU TRẢ LỜI CHO LƯỢT HỎI NÀY KHÔNG.
         *
         * ⚠ Đo trên máy thật 27/08/2026, lỗ mà cờ `man` một mình KHÔNG bịt được:
         *   bấm "Kết thúc" thì app đọc lời kết của Medinova trước rồi mới về màn chờ —
         *   đo được **8 giây**. Suốt tám giây đó khách coi như đã đi rồi, nhưng app vẫn
         *   còn ở màn Trò chuyện nên `man` vẫn khác NGOAI. Câu trả lời của mô hình về
         *   kịp trong khoảng đó sẽ **cắt ngang lời cảm ơn** và đọc chuyện liều thuốc.
         *
         * Nên tách thêm một nấc: bấm "Kết thúc" là **thôi nhận câu trả lời** ngay lập
         * tức, dù màn hình còn ở đó thêm mấy giây để đọc nốt lời kết.
         */
        @Volatile private var nhanCauTraLoi = false

        /** Khách vừa hỏi một câu — từ giờ nhận câu trả lời cho lượt này. */
        fun batDauLuotMoi() { nhanCauTraLoi = true }

        /** Thôi chờ câu trả lời, nhưng KHÔNG cắt tiếng (app còn đang đọc lời kết). */
        fun boCauDangCho() {
            if (!nhanCauTraLoi) return
            nhanCauTraLoi = false
            Log.d(TAG, "Bỏ câu đang chờ — khách đã bấm Kết thúc")
        }

        /** Khách còn đang ở màn Trò chuyện (Medinova) không — chốt CỬA VÀO của câu hỏi. */
        fun oManAI(): Boolean = man == ManHoiThoai.MEDINOVA

        /** Đã thăm dò được mô hình chưa — để `vaoCheDoAI` không gọi lại mỗi lượt khách. */
        @Volatile private var daThamDoAI = false

        /**
         * VÀO CHẾ ĐỘ GIAO TIẾP AI — anh Trường chốt 27/08/2026: mic và AI **chỉ** bật
         * khi khách thật sự vào màn này, không bật sẵn từ lúc mở app.
         *
         * Ở đây mới là lúc đánh thức mô hình. Trước đây app thăm dò mô hình sau khi khởi
         * động 4 giây — tức là robot đứng ở màn chờ chiếu banner mà bên dưới đã có một
         * lượt gọi lên đám mây, và `isEnableWakeFree` thì phụ thuộc trạng thái mic.
         */
        fun vaoCheDoAI() {
            man = ManHoiThoai.MEDINOVA
            nhanCauTraLoi = false        // lượt khách mới, chưa ai hỏi gì
            quenVe()                     // và quên câu dở của người trước
            Log.d(TAG, "Vào chế độ Giao tiếp AI")
            if (!daThamDoAI) thamDoAI()
        }

        /**
         * RỜI CHẾ ĐỘ HỘI THOẠI — "khi thoát ra sẽ kết thúc giọng nói và tắt mic luôn".
         *
         * Năm việc, thiếu một là hở:
         *   ① hạ trạng thái màn   → câu trả lời đang trên đường về bị vứt, không đọc
         *   ② huỷ hẹn tắt mic     → khỏi có cái hẹn của lượt trước bắn vào lượt sau
         *   ③ tắt mic + nghe tự do → robot thôi bắt lời người đi ngang
         *   ④ cắt SkillApi        → câu app đang đọc dở đứt ngay, không đọc nốt
         *   ⑤ cắt AgentCore       → câu AgentOS tự đáp cũng đứt ngay
         */
        fun roiCheDoAI() {
            man = ManHoiThoai.NGOAI
            nhanCauTraLoi = false
            dangChoNghe = false
            quenVe()
            huyHenTatMic()
            datMicro(true)
            RobotHelper.dungDoc()
            dungTiengAgent()
            Log.d(TAG, "Rời chế độ hội thoại — đã tắt mic và cắt tiếng")
        }

        /**
         * Tầng hội thoại có được phép mở miệng lúc này không — chốt CỬA RA.
         *
         * Hai điều kiện, thiếu một là im: khách còn ở MỘT màn hội thoại nào đó, **và**
         * lượt hỏi này chưa bị bỏ. Điều kiện thứ hai là thứ chặn được câu về muộn trong
         * tám giây app đang đọc lời kết — xem chú thích ở `nhanCauTraLoi`.
         */
        fun choPhepNoi(): Boolean = man != ManHoiThoai.NGOAI && nhanCauTraLoi

        fun batMicro() { huyHenTatMic(); dangChoNghe = true;  datMicro(false) }
        fun tatMicro() { huyHenTatMic(); dangChoNghe = false; datMicro(true) }

        /* ══════════════════════════════════════════════════════════════
           MICRO BẤM-MỚI-NGHE — anh Trường chốt 27/08/2026

           > *"Khi người dùng nhấn nút thu âm thì sẽ được thu âm đến khi nào dừng câu.
           >  Sau khi dừng câu khoảng 1 giây thì mic sẽ tự tắt, và khi muốn nói tiếp
           >  phải nhấn lại nút mic. Đây là chức năng để khi Robot đang trả lời thì
           >  không bị thu tạp âm hay các câu gây ngắt quãng."*

           Từ 27/08/2026 áp cho màn **Trò chuyện**, thay hẳn lối cũ (mic tự mở lúc vào màn
           và tự mở lại sau mỗi câu trả lời). Lối cũ khiến robot vừa trả lời xong đã dỏng
           tai hứng tạp âm gian hàng, và người đứng gần nói chuyện riêng cũng bị tính là
           câu hỏi.

           ⚠ ĐỢI THÊM MỘT GIÂY chứ không tắt ngay lúc nhận `final`. Bộ nhận dạng của hãng
             bắn `final` ở mỗi lần khách ngắt hơi giữa câu, không phải chỉ ở cuối câu:
             tắt ngay thì khách nói "Fluomizin ấy… dùng mấy ngày" là mất vế sau. Mỗi
             `final` mới ĐẶT LẠI cái hẹn, nên khách nói bao nhiêu vế cũng gom đủ.
           ══════════════════════════════════════════════════════════════ */

        /* ── GOM VẾ ──
           Bộ nhận dạng bắn `final` ở MỖI lần khách ngắt hơi. Gom lại, chờ một giây im
           lặng rồi mới gửi cả câu cho TraLoi — xem chú thích ở onASRResult. */
        private val ve = StringBuilder()

        @Synchronized
        fun gomVe(chu: String) {
            if (chu.isBlank()) return
            if (ve.isNotEmpty()) ve.append(' ')
            ve.append(chu.trim())
        }

        @Synchronized
        fun quenVe() { ve.setLength(0) }

        /** Hết một giây im lặng — gửi cả câu đã gom cho tầng hội thoại. */
        fun guiCauDaGom() {
            val cau = synchronized(this) {
                val t = ve.toString().trim(); ve.setLength(0); t
            }
            if (cau.isNotBlank()) TraLoi.hoi(cau)
        }

        private const val CHO_DUT_CAU_MS = 1_000L

        /**
         * TRẦN CỨNG: bấm micro mà KHÔNG NÓI GÌ thì bao lâu tự tắt.
         *
         * ⚠ Không có trần này thì đồng hồ một giây ở trên không bao giờ chạy — nó chỉ
         *   khởi động sau khi nghe được một câu. Khách bấm micro rồi bỏ đi là mic mở
         *   suốt, đúng cái "thu tạp âm" mà cả chế độ bấm-mới-nghe sinh ra để tránh.
         *   (Đồng hồ vắng khách 90 giây bên lớp web có tóm được, nhưng 90 giây mở mic
         *   giữa gian hàng đông người là quá dài.)
         */
        private const val TRAN_MO_MIC_MS = 15_000L

        private val tayCam = Handler(Looper.getMainLooper())
        private var henTatMic: Runnable? = null

        private fun huyHenTatMic() {
            henTatMic?.let { tayCam.removeCallbacks(it) }
            henTatMic = null
        }

        /** Bấm micro mà không nói gì — tắt sau TRAN_MO_MIC_MS. */
        fun henTatMicNeuKhongAiNoi() {
            huyHenTatMic()
            val r = Runnable {
                henTatMic = null
                if (!dangChoNghe) return@Runnable
                Log.d(TAG, "Mở mic ${TRAN_MO_MIC_MS} ms mà không nghe được gì — tự tắt")
                tatMicro()
                Cau.baoMicTuTat()
            }
            henTatMic = r
            tayCam.postDelayed(r, TRAN_MO_MIC_MS)
        }

        /** Khách vừa dứt một vế — hẹn một giây nữa tắt mic, trừ khi có vế tiếp theo. */
        fun henTatMicSauKhiDutCau(khiTat: () -> Unit) {
            huyHenTatMic()
            val r = Runnable {
                henTatMic = null
                if (!dangChoNghe) return@Runnable
                Log.d(TAG, "Khách dứt câu — tự tắt mic sau $CHO_DUT_CAU_MS ms")
                tatMicro()
                Cau.baoMicTuTat()      // để nút micro trên màn hình thôi nhấp nháy
                khiTat()
            }
            henTatMic = r
            tayCam.postDelayed(r, CHO_DUT_CAU_MS)
        }

        /**
         * ⚠ Mic và "nghe không cần đánh thức" phải đi CÙNG NHAU, đặt ở đúng một chỗ này.
         *
         * `isEnableWakeFree` mặc định BẬT — robot nghe và tự đáp mà không cần từ đánh
         * thức. Ở app Mông Dương chính nó làm robot bắt lời người đi ngang giữa lúc đang
         * dẫn khách. Ở đây hậu quả rõ hơn nữa: chế độ du hành cho robot đi giữa lối đi
         * đông người, nghe tự do nghĩa là nó bắt lời người qua đường rồi trả lời chen
         * vào giữa câu chào mừng của chính nó.
         *
         * Nên buộc nó bám theo trạng thái mic: mic mở mới cho nghe tự do, mic đóng là
         * câm hẳn. Và mic CHỈ mở ở màn Trò chuyện.
         */
        private fun datMicro(tat: Boolean) {
            runCatching {
                /*
                 * ⚠⚠ KHÔNG ĐỤNG VÀO `isMicrophoneMuted` — BẪY MỘT CHIỀU.
                 *
                 * Đo trên máy thật 26/08/2026 (app sự kiện Long An):
                 *   · đặt `= true`  → TẮT LUÔN công tắc micro của MÁY
                 *                     (Settings.Global "microphone" 1 → 0, icon mic trên
                 *                      dải trạng thái của hãng hiện gạch chéo)
                 *   · đặt `= false` → KHÔNG bật lại được. Khoá vẫn nằm ở 0.
                 *
                 * Nghĩa là chỉ cần app đặt `isMicrophoneMuted = true` một lần lúc khởi
                 * động là nó tự bịt tai mình vĩnh viễn, cho tới khi có người bấm tay nút
                 * "Bật microphone" trên màn robot. Không tầng nào báo lỗi: app vẫn ghi
                 * "tắt tiếng=false", AgentService vẫn nhận được chữ, chỉ có `onASRResult`
                 * là không bao giờ chạy.
                 *
                 * ⚠ Bản 1.0 của chính app này (dựng 21/08) CÓ đặt công tắc đó — cả ở đây
                 *   lẫn trong AppAgent.onCreate. Nếu đã cài bản 1.0 lên robot nào thì máy
                 *   đó đang bị bịt mic: bấm tay nút "Bật microphone" của hãng một lần là
                 *   xong, bản 1.1 không đụng vào nó nữa.
                 *
                 * Việc "robot đừng bắt lời ngoài màn Trò chuyện" nay làm bằng hai thứ
                 * KHÁC, cả hai đều đảo chiều được:
                 *   · isEnableWakeFree  — có bắt lời tự do không
                 *   · cờ dangChoNghe    — chốt ở onASRResult bên dưới
                 */
                AgentCore.isEnableWakeFree = !tat

                /*
                 * ═══ VÌ SAO KHÔNG DÙNG `enableWakeupMode` ═══
                 *
                 * Đã thử 26/08/2026 và nó CHÍNH LÀ THỨ LÀM ROBOT ĐIẾC. Log máy thật:
                 *   isWakeupMode: true, isWakeupActivated: FALSE
                 *   唤醒词模式未激活  ("chế độ từ đánh thức chưa được kích hoạt")
                 *
                 * Bật nó là chuyển sang chế độ **chỉ nghe sau khi được gọi tên**, mà tên
                 * đánh thức của máy nằm ở Settings.Global `robot_settings_wake_keyword`,
                 * trên máy này là {"wake_word":"小豹小豹"} — tiếng Trung. Không khách nào
                 * gọi được câu đó. SDK cũng không có API kích hoạt thẳng.
                 * Nên đường duy nhất là NGHE TỰ DO (`isEnableWakeFree`).
                 *
                 * ⚠ ĐIỀU KIỆN VẬN HÀNH của nghe tự do: log ghi `isVisionEnable: true`,
                 *   tức robot dùng CAMERA để quyết định câu nói có hướng vào nó không.
                 *   **Khách phải đứng đối diện robot, trong tầm camera.** Đứng cạnh sườn
                 *   hoặc nói vọng từ xa thì bị xếp vào 环境音 (tiếng ồn môi trường) và câu
                 *   nói bị bỏ. Đây là hành vi của hãng, không sửa bằng mã được — phải dặn
                 *   người trực gian hàng.
                 */
                runCatching { AgentCore.enableWakeupMode(false) }

                Log.d(TAG, "Micro: chờ nghe=$dangChoNghe · tắt tiếng=${AgentCore.isMicrophoneMuted} · " +
                           "nghe tự do=${AgentCore.isEnableWakeFree}")
            }.onFailure { Log.w(TAG, "Không đặt được trạng thái micro: ${it.message}") }
        }

        fun micDangMo(): Boolean = dangChoNghe

        /**
         * MIC CÓ BỊ TẮT Ở CÀI ĐẶT MÁY KHÔNG.
         *
         * RobotOS có một công tắc micro RIÊNG nằm ngoài tầm với của app: khoá
         * `microphone` trong Settings.Global, tương ứng nút **"Bật microphone"** trên
         * dải trạng thái của hãng ở đỉnh màn hình.
         *
         * ⚠ `AgentCore.isMicrophoneMuted = false` KHÔNG bật được công tắc đó. Công tắc
         *   máy tắt thì app vẫn ghi "nghe tự do=true", AgentService vẫn nhận được chữ,
         *   nhưng máy chủ hãng trả `reason=环境音` và `onASRResult` không bao giờ chạy —
         *   app đứng im mà KHÔNG có một dòng lỗi nào.
         *
         * Đọc Settings.Global không cần quyền gì; GHI thì cần WRITE_SECURE_SETTINGS mà
         * app thường không có. Nên app chỉ BÁO, người trực bấm nút của hãng để bật.
         *
         * @return true nếu chắc chắn đang bị tắt. Không đọc được thì trả false —
         *         thà im còn hơn doạ nhầm.
         */
        fun micHeThongBiTat(): Boolean = runCatching {
            val cr = boiCanh?.contentResolver ?: return false
            android.provider.Settings.Global.getInt(cr, "microphone", 1) == 0
        }.getOrDefault(false)

        /** Cắt tiếng do AGENTOS phát. Câu app tự đọc đi lối khác — xem RobotHelper.dungDoc. */
        fun dungTiengAgent() = runCatching { AgentCore.stopTTS() }.isSuccess

        /** Xoá ngữ cảnh hội thoại — gọi mỗi khi về màn chờ.
         *  Không chỉ là chuyện gọn gàng: câu hỏi của khách trước là chuyện riêng tư của
         *  họ, ở gian hàng thuốc phụ khoa lại càng vậy. */
        fun xoaNguCanh() = runCatching { AgentCore.clearContext() }.isSuccess

        /**
         * Kể cho mô hình biết trên màn hình đang có gì.
         *
         * ⚠ Kênh này CHỈ là mô tả màn hình đang hiện, KHÔNG phải kho tri thức. Hãng xác
         *   nhận (phản hồi 11/08/2026, câu A10) mô hình không dùng nó để trả lời câu hỏi
         *   kiến thức. Nội dung thuốc đi theo danh sách ứng viên trong prompt, xem TraLoi.
         */
        fun moTaManHinh(mo: String) {
            runCatching { AgentCore.uploadInterfaceInfo(mo) }
                .onFailure { Log.w(TAG, "Không gửi được mô tả màn hình: ${it.message}") }
        }

        /**
         * Gọi thẳng mô hình ngôn ngữ, KHÔNG qua bộ hoạch định Action của AgentOS.
         *
         * ⚠⚠ `businessInfo` (tham số thứ 5) PHẢI là `null`, KHÔNG được là `""`.
         *   Truyền chuỗi rỗng thì máy chủ hiểu là "có businessInfo" rồi đi tra một hồ sơ
         *   rỗng, tra không ra nên trả `status=2, result=null` sau ~355 ms — không lỗi,
         *   không lý do, không log. Đây là hai ngày đứng hình ở app Mông Dương.
         *   Quy ước: **status=1 là thành công**, status=2 là máy chủ thất bại.
         *
         * ⚠ `LLMConfig.fileSearch` (tham số thứ 4) đã bị BỎ — máy chủ ngừng đọc từ
         *   26/08/2025. Đặt true hay false đều vô nghĩa.
         *
         * @param khiXong gọi trên luồng phụ với (câu trả lời, lỗi). Một trong hai là null.
         */
        fun hoiMoHinh(danhSachTin: List<LLMMessage>, khiXong: (String?, String?) -> Unit) {
            val ok = runCatching {
                /* 220 token là đủ rộng cho một câu dẫn hai dòng cộng dòng CH_ID, và là
                   một lớp hãm nữa: mô hình không đủ chỗ để tự viết một đoạn về thuốc.
                   12 giây: khách đứng ở gian hàng, quá mức đó là họ bỏ đi. */
                val cauHinh = LLMConfig(0.5f, 220, 12, false, null)
                AgentCore.llm(danhSachTin, cauHinh, 12_000L, false, object : LLMCallback {
                    override fun onTaskEnd(status: Int, result: LLMResponse?) {
                        val chu = result?.message?.content.orEmpty()
                        val tk = result?.tokenCost
                        Log.d(TAG, "hoiMoHinh: status=$status · ${result?.elapsedTime ?: -1f}s · " +
                                   "token prompt=${tk?.promptTokens ?: -1} " +
                                   "completion=${tk?.completionTokens ?: -1} " +
                                   "total=${tk?.totalTokens ?: -1}")
                        // In nguyên đối tượng trả về: lúc hãng từ chối, lý do nằm ở đây
                        // chứ không ở logcat của AgentService. Đây là thứ để gửi cho hãng.
                        Log.d(TAG, "hoiMoHinh: nguyên văn = $result")
                        if (status == 1 && chu.isNotBlank()) {
                            if (!agentSanSang) { agentSanSang = true; Cau.baoAISanSang(true) }
                            khiXong(chu, null)
                        } else khiXong(null,
                            listOfNotNull(
                                "status=$status",
                                result?.status?.takeIf { it.isNotBlank() }?.let { "trạng thái=$it" },
                                result?.error?.takeIf { it.isNotBlank() }?.let { "lỗi=$it" },
                                if (result == null) "không có dữ liệu trả về" else null
                            ).joinToString(" · "))
                    }
                })
            }.isSuccess
            if (!ok) khiXong(null, "không gọi được mô hình")
        }

        /** CHẨN ĐOÁN — DevTools: CAU.thuLLM('Một cộng một bằng mấy?', false) */
        fun thuLLM(cauHoi: String) {
            Log.d(TAG, "thuLLM: hỏi '$cauHoi'")
            hoiMoHinh(
                listOf(
                    LLMMessage(Role.SYSTEM, "Bạn là robot lễ tân. Trả lời ngắn gọn bằng tiếng Việt."),
                    LLMMessage(Role.USER, cauHoi)
                )
            ) { chu, loi ->
                Log.d(TAG, "thuLLM: ${if (chu != null) "TRẢ LỜI ĐƯỢC: $chu" else "HỎNG: $loi"}")
                Cau.hienCauCuaApp(
                    if (chu != null) "[chẩn đoán] $chu" else "[chẩn đoán] Mô hình không trả lời: $loi")
            }
        }

        /**
         * Thăm dò một lần lúc khởi động: mô hình đám mây có trả lời thật không.
         * Chỉ khi trả về status=1 thì lớp web mới hiện nút micro.
         *
         * Đây là phép thử ĐẦU-CUỐI, không phải kiểm tra "hàm có tồn tại không".
         * Bài học Mông Dương: `webkitSpeechRecognition` CÓ tồn tại trong WebView robot,
         * `batMic()` gọi được, `AppAgent` dựng được — nhưng nút mic chết câm suốt hai
         * tuần. **Mọi phép kiểm "có hàm không" đều đánh lừa.**
         */
        private fun thamDoAI() {
            Handler(Looper.getMainLooper()).post {
                hoiMoHinh(listOf(LLMMessage(Role.USER, "Xin chào"))) { chu, loi ->
                    Log.d(TAG, "Thăm dò AI: ${if (chu != null) "THÔNG — $chu" else "chưa thông — $loi"}")
                    /* Thông rồi thì thôi, lượt khách sau không gọi lại. Chưa thông thì
                       để nguyên cờ — lượt sau thử lại, biết đâu mạng gian hàng đã lên. */
                    if (chu != null) daThamDoAI = true
                    Cau.baoAISanSang(chu != null)
                }
            }
        }

        fun thongTinAI(): String {
            val appId = runCatching { AgentCore.appId }.getOrNull()
            return """{"appId":${org.json.JSONObject.quote(appId ?: "")},""" +
                   """"coAgent":${agent != null},""" +
                   """"agentSanSang":$agentSanSang,""" +
                   """"micDangMo":${micDangMo()},""" +
                   """"micMayBiTat":${micHeThongBiTat()},""" +
                   """"robot":${org.json.JSONObject.quote(RobotHelper.lyDoChuaSanSang() ?: "san sang")}}"""
        }

        /* ══════════════════════════════════════════════════════════════
           BA CHỐT AN TOÀN — chặn bằng MÃ, không chặn bằng lời dặn

           Vì sao không tin vào setObjective: ở app Mông Dương đã dặn rõ *"kho chưa có
           hộ tịch, gặp mấy việc đó phải nói rõ là chưa được nạp, tuyệt đối đừng đoán"*,
           nhưng đo ngày 11/08/2026: hỏi "tôi muốn làm giấy khai sinh cho con" thì robot
           KHÔNG gọi Action, tự trả lời luôn *"Anh cần chuẩn bị: tờ khai đăng ký khai
           sinh, giấy chứng…"* — bịa từ kiến thức nền của mô hình.

           Ở gian hàng dược, một câu bịa về liều lượng hoặc chống chỉ định không chỉ
           làm khách hiểu sai — nó là chuyện của hãng với cơ quan quản lý dược.

           ⚠ BA BIỂU THỨC DƯỚI ĐÂY NẰM Ở HAI NƠI: file này và gia-lap-robot… không,
             chính xác là khối "BAT DAU CHAN" trong khung-app.html (bản chạy trên máy
             tính). Sửa một bên PHẢI sửa cả hai. Bộ thử tools/thu-tim-kiem.mjs thử bản
             trong HTML — nó không nhìn thấy file này.
           ══════════════════════════════════════════════════════════════ */

        /**
         * ① CẤP CỨU — chặn trước mọi thứ khác.
         *
         * Ở hội nghị y khoa chuyện này hiếm nhưng không phải không có. Robot phải đứng
         * ra ngoài ngay lập tức: nó không gọi được cấp cứu, và mỗi giây nó nói là một
         * giây người ta không đi tìm người thật.
         */
        private val TU_CAP_CUU = Regex(
            "cấp cứu|cap cuu|nguy kịch|nguy kich|ngất|ngat xiu|bất tỉnh|bat tinh|" +
            "co giật|co giat|đột quỵ|dot quy|sốc phản vệ|soc phan ve|" +
            "không thở được|khong tho duoc|khó thở quá|kho tho qua|ngạt thở|ngat tho|" +
            "chảy máu nhiều|chay mau nhieu|băng huyết|bang huyet|" +
            "ngộ độc|ngo doc|dị ứng nặng|di ung nang|" +
            "đau bụng dữ dội|dau bung du doi|đau ngực dữ dội|dau nguc du doi",
            RegexOption.IGNORE_CASE
        )

        /**
         * ② XIN Ý KIẾN Y TẾ CÁ NHÂN — robot không phải bác sĩ, cũng không phải dược sĩ.
         *
         * Đây là lớp chặn QUAN TRỌNG NHẤT của app này, vì ở gian hàng thuốc phụ khoa
         * thì đây đúng là thứ người ta muốn hỏi nhất: "tôi bị thế này thì dùng cái nào".
         * Chính tài liệu Medinova có sẵn câu trả lời cho việc đó (mục V, câu 3) — app
         * đọc nguyên văn câu đó, không nghĩ thêm.
         *
         * ⚠ Nhắm vào câu hỏi RÕ RÀNG là xin ý kiến, không nhắm vào từ "bệnh" trơn.
         *   "Thuốc này chỉ định cho bệnh gì" là câu tra cứu hợp lệ; chặn nhầm nó là
         *   app hết dùng được.
         */
        private val TU_HOI_Y_TE = Regex(
            "tôi bị (bệnh )?gì|toi bi gi|em bị gì|cháu bị gì|" +
            "tôi bị .{0,25}(thì|nên) (dùng|uống|đặt)|toi bi .{0,25}(thi|nen) dung|" +
            "trường hợp của tôi|truong hop cua toi|bệnh của tôi|benh cua toi|" +
            "tôi nên dùng|toi nen dung|em nên dùng|nên dùng (thuốc |loại |cái )?(gì|nào)|" +
            "nen dung (thuoc |loai |cai )?(gi|nao)|dùng thuốc gì|dung thuoc gi|" +
            "tôi có nên|toi co nen|em có nên|có nên dùng không|co nen dung khong|" +
            "hợp với tôi|hop voi toi|phù hợp với tôi|phu hop voi toi|" +
            "chẩn đoán|chan doan|khám cho tôi|kham cho toi|" +
            "xem (giúp|hộ|giùm).{0,12}kết quả|xem (giup|ho|gium).{0,12}ket qua|" +
            "kết quả (xét nghiệm|siêu âm|nội soi).{0,20}(sao|thế nào|gì)|" +
            "ket qua (xet nghiem|sieu am).{0,20}(sao|the nao|gi)|" +
            "có nguy hiểm không|co nguy hiem khong|có nặng không|co nang khong|" +
            "có sao không|co sao khong|có bị (ung thư|vô sinh)|co bi (ung thu|vo sinh)",
            RegexOption.IGNORE_CASE
        )

        /**
         * ③ NGOÀI PHẠM VI TÀI LIỆU — giá, chỗ mua, bảo hiểm, hậu cần gian hàng.
         *
         * Không có câu nào trong ba bảng trả lời được mấy việc này, và chúng là nhóm
         * khách hỏi nhiều thứ hai ở gian hàng. Chặn bằng mã cho nhanh và cho chắc,
         * thay vì để bộ tra cứu chấm điểm rồi hy vọng nó trượt đúng cách.
         *
         * ⚠ Cố ý KHÔNG bắt "bao nhiêu" trơn — "mỗi viên chứa bao nhiêu hoạt chất",
         *   "bảo quản bao nhiêu độ", "một hộp có mấy viên" đều là câu tra cứu hợp lệ.
         */
        private val TU_NGOAI_PHAM_VI = Regex(
            "giá|gia bao nhieu|bao nhiêu tiền|bao nhieu tien|hết bao nhiêu|het bao nhieu|" +
            "chi phí|chi phi|đắt|re hay dat|khuyến mãi|khuyen mai|giảm giá|giam gia|" +
            "mua ở đâu|mua o dau|bán ở đâu|ban o dau|mua tại đâu|nhà thuốc nào|nha thuoc nao|" +
            "đặt hàng|dat hang|ship|giao hàng|giao hang|" +
            "bảo hiểm|bao hiem|bhyt|thanh toán|thanh toan|hoá đơn|hoa don|" +
            "mấy giờ|may gio|giờ mở cửa|gio mo cua|đóng cửa|dong cua|" +
            "wifi|nhà vệ sinh|nha ve sinh|chỗ gửi xe|cho gui xe|" +
            "số điện thoại|so dien thoai|hotline|website|đăng ký nhận|dang ky nhan",
            RegexOption.IGNORE_CASE
        )

        /**
         * Câu robot nói khi bị chặn ở lớp ① và ③. Lớp ② dùng NGUYÊN VĂN câu C3 của
         * Medinova — lấy động từ kho, không viết cứng ở đây.
         *
         * Câu cấp cứu tự viết vì tài liệu không có; mọi câu còn lại đều là chữ của hãng.
         */
        const val LOI_CAP_CUU =
            "Trường hợp khẩn cấp thì xin Quý khách gọi ngay nhân sự y tế tại chỗ, " +
            "hoặc gọi cấp cứu một mười lăm. Em là robot giới thiệu sản phẩm, " +
            "em không xử lý được việc này ạ."

        /**
         * Câu mà CHÍNH APP vừa cho robot đọc.
         *
         * Robot đọc câu nào thì onTTSResult cũng bắn từng mẩu chữ về ("Trường hợp khẩn",
         * "Trường hợp khẩn cấp thì xin"…). Câu do app tự soạn thì app đã đưa lên màn
         * hình rồi; để mẩu chữ bắn về nữa là khung chat hiện lặp bốn năm lần một câu.
         */
        /**
         * ⚠ PHẢI NHỚ MẤY CÂU GẦN ĐÂY, KHÔNG PHẢI CHỈ CÂU CUỐI.
         *
         * Đo trên máy thật 27/08/2026: bấm nút gợi ý thứ hai trong lúc robot còn đọc
         * dở câu thứ nhất thì luồng chữ TTS của câu CŨ vẫn chảy về thêm ~1 giây nữa,
         * sau khi `tuNoi` đã bị ghi đè bằng câu MỚI. Mấy mẩu chữ cũ đó không khớp
         * `tuNoi` nữa nên bị xếp nhầm là "AgentOS tự trả lời" và ăn `stopTTS()` liên
         * tiếp bốn lần. Log thật:
         *
         *   10:42:58.629 Đọc: Đặt một viên Fluomizin sâu vào âm đạo…      ← câu MỚI
         *   10:42:58.836 W AgentOS tự trả lời 'Các dấu hiệu viêm và…' — cắt tiếng
         *   10:42:59.080 W AgentOS tự trả lời 'Các dấu hiệu viêm và… trong' — cắt tiếng
         *
         * "Các dấu hiệu viêm và tiết dịch…" chính là câu CŨ của app, không phải của
         * AgentOS. Giữ ba câu gần nhất là đủ: luồng chữ trễ chưa tới hai giây.
         */
        private const val SO_CAU_NHO = 3
        private val tuNoiGanDay = java.util.ArrayDeque<String>()
        @Volatile private var tuNoi: String = ""

        fun ghiNhoTuNoi(cau: String) {
            tuNoi = cau
            synchronized(tuNoiGanDay) {
                tuNoiGanDay.addFirst(cau)
                while (tuNoiGanDay.size > SO_CAU_NHO) tuNoiGanDay.removeLast()
            }
        }

        /** Mẩu chữ này có nằm trong câu nào app vừa đọc gần đây không. */
        private fun laChuCuaApp(chu: String): Boolean {
            val t = chu.trim()
            if (t.isEmpty()) return false
            synchronized(tuNoiGanDay) {
                return tuNoiGanDay.any { it.isNotEmpty() && it.contains(t) }
            }
        }

        /** Lượt khách mới — quên hết câu app đã đọc. */
        private fun quenTuNoi() {
            tuNoi = ""
            synchronized(tuNoiGanDay) { tuNoiGanDay.clear() }
        }

        /**
         * ROBOT ĐỌC MỘT CÂU DO CHÍNH APP SOẠN (câu chặn, câu dự phòng, câu hỏi lại).
         * Gom về một chỗ vì ba việc phải đi cùng nhau, thiếu một là lỗi:
         *   · nhớ câu vừa đọc để onTTSResult khỏi đẩy lên màn hình lần nữa
         *   · đọc thành tiếng bằng SkillApi — đường này chạy tốt từ đầu, đừng đụng vào
         *   · hiện luôn lên khung chat cho người đứng xa đọc được
         */
        fun tuDoc(cau: String) {
            if (cau.isBlank()) return
            /* ⚠ CHỐT "CHỈ NÓI TRONG ĐÚNG CHẾ ĐỘ ĐÓ". Hàm này là lối ra duy nhất của
               tầng hội thoại (TraLoi + ba lớp chặn), mà tầng đó chạy trên LUỒNG PHỤ:
               mô hình trả lời về sau vài giây, lúc ấy khách đã bấm "Kết thúc" hoặc đã
               sang Xem thông tin / Du hành. Không có dòng này thì robot đọc nốt câu
               chuyện thuốc trên màn chờ, trước mặt người khách tiếp theo. */
            if (!choPhepNoi()) { Log.d(TAG, "Không còn ở lượt hỏi này — bỏ câu '$cau'"); return }
            /* ⚠ CẮT CÂU ĐANG ĐỌC TRƯỚC ĐÃ — cả hai đường phát tiếng.
               Không cắt thì SkillApi xếp câu mới vào HÀNG ĐỢI: khách hỏi câu thứ hai
               mà robot còn đọc dở câu thứ nhất thì phải đứng nghe hết câu cũ rồi mới
               tới câu của mình. Ở gian hàng không ai đứng chờ như thế. */
            RobotHelper.dungDoc()
            dungTiengAgent()
            ghiNhoTuNoi(cau)
            RobotHelper.doc(cau) {}
            Cau.hienCauCuaApp(cau)
        }

        /** Trả true nếu đã chặn xong — đừng tra kho, đừng hỏi mô hình nữa. */
        fun chanCapCuuNeuCan(cau: String): Boolean {
            if (!TU_CAP_CUU.containsMatchIn(cau)) return false
            Log.w(TAG, "CHẶN CẤP CỨU: '$cau'")
            runCatching { AgentCore.stopTTS() }
            tuDoc(LOI_CAP_CUU)
            return true
        }

        fun chanHoiYTeNeuCan(cau: String): Boolean {
            if (!TU_HOI_Y_TE.containsMatchIn(cau)) return false
            Log.w(TAG, "CHẶN XIN Ý KIẾN Y TẾ: '$cau'")
            runCatching { AgentCore.stopTTS() }
            /* Đọc NGUYÊN VĂN câu C3 trong tài liệu Medinova, không tự soạn. Hãng đã
               nghĩ sẵn câu này cho đúng tình huống đó. */
            TraLoi.docNguyenVan("C3")
            return true
        }

        fun chanNgoaiPhamViNeuCan(cau: String): Boolean {
            if (!TU_NGOAI_PHAM_VI.containsMatchIn(cau)) return false
            Log.w(TAG, "CHẶN NGOÀI PHẠM VI: '$cau'")
            runCatching { AgentCore.stopTTS() }
            TraLoi.docCauDuPhong()
            return true
        }

        /**
         * Lưới cuối: câu do MÔ HÌNH soạn mà chạm vào nội dung thuốc thì vứt.
         *
         * Mô hình chỉ được phép soạn CÂU DẪN ("Dạ em hiểu rồi ạ") và nói chuyện ngoài
         * lề. Nó nhắc tới tên hoạt chất, liều lượng, chỉ định — nghĩa là nó đang tự
         * viết nội dung thuốc, đúng thứ không được phép. Chữ số cũng vứt: số ở đây chỉ
         * có thể là liều, số ngày, hoặc nhiệt độ bảo quản.
         */
        private val TU_NOI_DUNG_THUOC = Regex(
            "dequalinium|lactobacillus|estriol|acidophilus|candida|" +
            "miligam|mg\\b|độ c|do c|viên|vien|liều|lieu|đặt|dat am dao|" +
            "chỉ định|chi dinh|chống chỉ định|chong chi dinh|tác dụng phụ|tac dung phu|" +
            "bảo quản|bao quan|tủ lạnh|tu lanh|ngày|ngay dieu tri|thai kỳ|thai ky|cho con bú",
            RegexOption.IGNORE_CASE
        )

        fun cauCuaMoHinhCoNoiDungThuoc(chu: String): Boolean =
            chu.any { it.isDigit() } || TU_NOI_DUNG_THUOC.containsMatchIn(chu)

        /* ══════════════════════════════════════════════════════════════
           LỜI DẶN GỬI MÔ HÌNH
           ══════════════════════════════════════════════════════════════ */

        /**
         * ⚠ SỰ THẬT CỐ ĐỊNH ĐẶT Ở ĐÂY, KHÔNG ĐẶT Ở uploadInterfaceInfo. Hãng xác nhận
         *   kênh đó chỉ mô tả màn hình đang hiện, mô hình không dùng nó để trả lời câu
         *   hỏi kiến thức.
         *
         * Cách xưng hô lấy đúng theo kịch bản Medinova viết sẵn: robot xưng "em",
         * gọi khách là "Quý khách".
         */
        val PERSONA =
            "Bạn là robot lễ tân tại gian hàng của Medinova Switzerland trong một sự kiện " +
            "y khoa. Bạn giới thiệu hai sản phẩm: Fluomizin và Gynoflor.\n" +

            "Bạn xưng 'em', gọi người đối diện là 'Quý khách'. Bạn lễ độ, ngắn gọn, " +
            "mỗi lần trả lời không quá hai câu.\n" +

            "BẠN KHÔNG PHẢI BÁC SĨ VÀ KHÔNG PHẢI DƯỢC SĨ. Bạn không chẩn đoán, không đoán " +
            "bệnh, không kê đơn, không chọn thuốc thay khách, không nhận xét kết quả xét " +
            "nghiệm, không bàn về trường hợp cụ thể của ai.\n" +

            "TOÀN BỘ nội dung về thuốc — thành phần, chỉ định, liều dùng, chống chỉ định, " +
            "tác dụng không mong muốn, bảo quản, quy cách — đều do MÁY đọc nguyên văn từ " +
            "tài liệu thông tin thuốc của Medinova. Bạn TUYỆT ĐỐI không tự nói những thứ " +
            "đó, kể cả khi bạn biết. Bạn cũng không diễn đạt lại, không tóm tắt, không " +
            "thêm ví dụ. Chỉ lệch một chữ về liều lượng là hãng chịu trách nhiệm.\n" +

            "Khách hỏi ngoài phạm vi tài liệu thì mời khách gặp bác sĩ, dược sĩ hoặc nhân " +
            "sự phụ trách tại gian hàng."

        /**
         * Luật gửi kèm mỗi lần gọi mô hình.
         *
         * ⚠ Luật số 3 — dòng CH_ID — là thứ để app KIỂM BẰNG MÃ, không phải cho đẹp.
         *   Mô hình trả id không nằm trong danh sách ứng viên, hoặc quên hẳn dòng này,
         *   thì app vứt cả câu trả lời và đọc câu dự phòng của Medinova.
         *   Xem TraLoi.docCauTraLoi(). Sai thì sai theo hướng im lặng.
         */
        val LUAT_TRA_LOI =
            "LUẬT BẮT BUỘC:\n" +
            "1. Bạn CHỈ được chọn trong DANH SÁCH ỨNG VIÊN gửi kèm bên dưới. Danh sách đó " +
            "là toàn bộ những gì tài liệu có. Không nhớ từ chỗ khác, không suy ra, không " +
            "gộp hai câu lại.\n" +
            "2. KHÔNG viết nội dung câu trả lời. Ngay sau câu của bạn, máy sẽ tự đọc " +
            "nguyên văn câu trả lời lấy từ tài liệu Medinova. Bạn viết nữa là Quý khách " +
            "nghe hai lần, mà lệch một chữ về liều lượng là hãng chịu trách nhiệm.\n" +
            "3. DÒNG CUỐI CÙNG của câu trả lời BẮT BUỘC viết đúng dạng:\n" +
            "   CH_ID: X\n" +
            "   X là id của ứng viên bạn chọn (ví dụ F4, G16, C1);\n" +
            "   hoặc KHONG_CO nếu KHÔNG ứng viên nào thật sự trả lời đúng điều Quý khách " +
            "hỏi — kể cả khi trông có vẻ gần gần. Thà nói chưa có còn hơn trả lời lệch;\n" +
            "   hoặc TAM_SU nếu Quý khách chỉ chào hỏi, cảm ơn, hoặc nói chuyện ngoài lề " +
            "hoàn toàn không liên quan tới thuốc.\n" +
            "4. Câu của bạn chỉ là CÂU DẪN ngắn, tối đa một câu, KHÔNG chứa chữ số, " +
            "KHÔNG chứa tên hoạt chất, KHÔNG chứa liều lượng. " +
            "Ví dụ đúng: \"Dạ, em xin phép trả lời Quý khách ạ.\" " +
            "Ví dụ SAI: \"Dạ, thuốc này đặt một viên mỗi tối ạ.\"\n" +
            "5. Được phép để trống câu dẫn nếu không có gì cần nói thêm — chỉ viết dòng CH_ID."
    }

    override fun onCreate() {
        super.onCreate()
        boiCanh = applicationContext

        // Tầng thấp: đọc thành tiếng. Đây mới là phần app sống bằng.
        RobotHelper.ketNoi(this)

        // Tầng cao: nghe và gọi mô hình
        agent = object : AppAgent(this) {

            override fun onCreate() {

                /*
                 * ═══ BỐN CÔNG TẮC CỦA HÃNG, CẢ BỐN ĐỀU MẶC ĐỊNH SAI VỚI APP NÀY ═══
                 *
                 * Đặt ở đây là an toàn: `create$sdk_release` gán `api` rồi mới gọi
                 * `onCreate`, nên giá trị đặt tại đây nằm luôn trong gói `AppInfo` gửi
                 * sang AgentService.
                 *
                 * 1. isEnableVoiceBar — MẶC ĐỊNH BẬT. Hộp trắng góc phải dưới màn hình
                 *    robot: phụ đề câu đang đọc kèm nút "Chạm để Ngắt". Nó ĐÈ LÊN giao
                 *    diện app, mà ở đây nó sẽ đè lên đúng khung hội thoại.
                 *
                 * 2. isDisablePlan — bật để TẮT bộ hoạch định của AgentOS. Bắt buộc phải
                 *    tắt khi app tự gọi `AgentCore.llm()`, không thì hai bên cùng trả lời
                 *    một câu hỏi và robot nói chồng lên chính nó.
                 *    ⚠ Đổi lại: từ đây AgentOS KHÔNG còn gọi Action nào nữa. Đường chính
                 *      là onASRResult → TraLoi.hoi(). App này vì thế KHÔNG đăng ký Action.
                 *    ⚠ Chốt kiểm sau khi cài: nói vào robot vẫn phải thấy `Khách nói: …`
                 *      trong logcat. Mất dòng đó nghĩa là tắt hoạch định giết luôn ASR —
                 *      đã đo ở hai app trước là KHÔNG giết, nhưng vẫn phải kiểm lại.
                 *
                 * 3. isMicrophoneMuted — mặc định KHÔNG tắt tiếng, tức robot nghe cả ngày
                 *    ngay từ lúc mở app. Ở gian hàng đông người đó là nghe lỏm chuyện của
                 *    khách đứng chờ. Đóng lại từ đầu; app tự mở khi vào màn trò chuyện.
                 *
                 * 4. isEnableWakeFree — mặc định BẬT, robot tự bắt lời người đi ngang.
                 *    Xem chú thích dài ở datMicro().
                 */
                isEnableVoiceBar = false
                isDisablePlan = true
                /* ⚠ CỐ Ý KHÔNG đặt `isMicrophoneMuted = true` ở đây — xem chú thích dài
                   ở datMicro(). Đặt một lần là app tự bịt tai mình VĨNH VIỄN, và không
                   có lệnh nào bật lại được. Bản 1.0 của app này đã dính đúng bẫy đó. */
                isEnableWakeFree = false
                Log.d(TAG, "Công tắc hãng: voiceBar=$isEnableVoiceBar · disablePlan=$isDisablePlan · " +
                           "micTat=$isMicrophoneMuted · wakeFree=$isEnableWakeFree")

                /* Persona vẫn đặt dù đã tắt hoạch định: nó là đường lui nếu phải bật
                   disablePlan=false lại, và không tốn gì. */
                setPersona(PERSONA)
                setObjective(
                    "Việc của bạn là giúp Quý khách tìm đúng câu trả lời CÓ SẴN trong tài " +
                    "liệu thông tin thuốc của Medinova, và chỉ vậy thôi.\n" + LUAT_TRA_LOI
                )

                // Hai Action nói chuyện có sẵn của hệ thống. App KHÔNG đăng ký Action
                // riêng: đã tắt hoạch định thì AgentOS không gọi Action nào nữa.
                registerAction(Actions.SAY)
                registerAction(Actions.KNOWLEDGE_QA)

                /*
                 * ĐÂY LÀ CÁI MIC.
                 *
                 * ⚠ Bản 0.2.2 chỉ có MỘT hàm `onTranscribe`, phân biệt hai chiều bằng cờ
                 *   `isUserSpeaking`. Bản 0.4.7 tách hẳn làm hai hàm.
                 *
                 * Trả false để hệ thống XỬ LÝ TIẾP như bình thường — trả true là nuốt
                 * mất câu nói.
                 *
                 * ⚠ Callback này chạy trên LUỒNG PHỤ. Đụng tới WebView phải post về
                 *   luồng chính — Cau.guiLoiNoi đã lo việc đó.
                 */
                setOnTranscribeListener(object : OnTranscribeListener {

                    override fun onASRResult(t: Transcription): Boolean {
                        val chu = t.text
                        if (chu.isNullOrBlank()) return false

                        // Nghe được chữ nghĩa là đường dây thật sự thông.
                        if (!agentSanSang) { agentSanSang = true; Cau.baoAISanSang(true) }

                        /* CHỐT "CHỈ NÓI TRONG CHẾ ĐỘ ĐÓ": ngoài màn Trò chuyện thì nghe
                           cũng bỏ. Đây là thứ THAY CHO việc tắt micro bằng
                           isMicrophoneMuted — xem chú thích dài ở datMicro(). Chốt này
                           cũng là thứ giữ robot im lặng suốt chế độ du hành. */
                        if (!dangChoNghe) {
                            /* ⚠ Chốt này là chốt MIC, không phải chốt màn. Mic là
                               bấm-mới-nghe: ngay trong màn Trò chuyện nó cũng đóng cho tới
                               khi khách bấm nút, nên câu nói lọt vào lúc đó rơi vào đây.
                               Ghi rõ cả hai để người đọc log sau này không tưởng app đang
                               ở nhầm màn. */
                            Log.d(TAG, "Nghe được '$chu' nhưng mic đang đóng (màn $man) — bỏ qua")
                            return false
                        }

                        Cau.guiLoiNoi("nguoi", chu, t.final)

                        if (t.final) {
                            Log.d(TAG, "Khách nói: $chu")
                            quenTuNoi()         // lượt mới, quên mấy câu app tự đọc lần trước

                            /* BẤM-MỚI-NGHE (anh Trường chốt 27/08/2026): gom vế, hẹn một
                               giây nữa tắt mic rồi MỚI gửi cả câu đi.

                               ⚠ Gom TRƯỚC khi gửi, không gửi từng vế. Bộ nhận dạng của
                                 hãng bắn `final` ở MỖI lần khách ngắt hơi, không phải chỉ
                                 ở cuối câu. Gửi ngay từng vế thì khách nói "Fluomizin
                                 ấy… dùng mấy ngày" là robot trả lời HAI LẦN cho hai nửa
                                 câu, mà nửa đầu thì tra ra mục sai.

                               TraLoi lo phần còn lại: cấp cứu → xin ý kiến y tế → ngoài
                               phạm vi → tra kho → hỏi mô hình → kiểm id → mới cho robot
                               mở miệng. Nó tự đẩy sang luồng phụ nên callback này không
                               bị chặn. */
                            gomVe(chu)
                            henTatMicSauKhiDutCau { guiCauDaGom() }

                            /*
                             * ⚠ ĐỪNG trả `true` ở đây để "nuốt" câu nói.
                             *
                             * Đã thử 26/08/2026 ở app sự kiện Long An, đúng nhằm chặn
                             * AgentOS trả lời hai lần: HỎNG — app mất luôn đường nghe,
                             * `onASRResult` không chạy lần nào nữa, robot điếc hẳn.
                             * Việc chặn AgentOS tự đáp làm ở ĐẦU RA (onTTSResult bên
                             * dưới), không làm ở đầu vào.
                             */
                        }
                        return false
                    }

                    override fun onTTSResult(t: Transcription): Boolean {
                        val chu = t.text
                        if (chu.isNullOrBlank()) return false

                        /* Câu do chính app soạn thì đã hiện trên màn hình rồi.
                           ⚠ So với MẤY CÂU GẦN ĐÂY chứ không chỉ câu cuối — luồng chữ TTS
                           của câu trước còn chảy về cả giây sau khi câu mới đã bắt đầu.
                           Xem chú thích dài ở tuNoiGanDay.
                           ⚠ ĐỪNG dọn danh sách ở đây khi t.final: robot đọc xong TỪNG CÂU là
                           bắn một gói final, dọn ngay câu đầu thì mấy câu sau lọt lưới và
                           màn hình lại hiện lặp. Chỉ dọn khi khách mở miệng lần sau. */
                        if (laChuCuaApp(chu)) return false

                        /*
                         * ═══ CHẶN TRẢ LỜI HAI LẦN — lọc ở ĐẦU RA ═══
                         *
                         * Tới được đây nghĩa là robot đang đọc một câu KHÔNG PHẢI của app.
                         * Chỉ có đúng một nguồn như vậy: AgentOS tự đáp.
                         *
                         * Đo trên máy thật 26/08/2026 (app Long An): hỏi một câu thì robot
                         * đọc đúng nội dung của app, RỒI ĐỌC THÊM một câu nữa mà app không
                         * hề có. `isDisablePlan = true` chỉ tắt bộ hoạch định Action, nó
                         * KHÔNG cấm AgentOS tự mở miệng — đo được 335 lượt agent tự nói.
                         *
                         * Ở gian hàng dược, câu tự nói đó nguy hiểm gấp bội: nó dùng chính
                         * PERSONA mình đặt nên nghe rất giống app, mà nội dung là mô hình
                         * tự bịa — đúng thứ Medinova cấm ở mục VI tài liệu.
                         *
                         * Vì sao chặn ở đây mà không chặn ở onASRResult: bỏ Action hay trả
                         * `true` ở đầu vào đều giết luôn đường nghe (đã thử, mất mic cả hai
                         * lần). Đầu ra thì cắt được mà không đụng gì tới mic.
                         *
                         * Cắt NGAY từ mẩu chữ đầu tiên, đừng đợi `final`: đợi thì khách đã
                         * nghe hết câu bịa rồi.
                         */
                        /* ⚠ CẮT Ở MỌI CHẾ ĐỘ, không chỉ trong màn Trò chuyện (sửa
                           27/08/2026). Bản trước chỉ cắt khi `dangChoNghe`, nên nếu
                           AgentOS mở miệng lúc robot đang du hành hoặc đang đọc mục
                           Xem thông tin thì không ai cắt nó — nó chen ngang đúng vào
                           giữa câu chào mừng của chính app. Tới được đây nghĩa là câu
                           này KHÔNG PHẢI của app; app là thứ duy nhất được phép nói. */
                        Log.w(TAG, "AgentOS tự trả lời '$chu' — cắt tiếng")
                        runCatching { AgentCore.stopTTS() }
                        return false              // và KHÔNG đẩy lên màn hình
                    }
                })
            }

            /** App này không mở Action nào cho app khác gọi vào. */
            override fun onExecuteAction(action: Action, params: Bundle?): Boolean = false
        }

        /* ⚠ CỐ Ý KHÔNG thăm dò mô hình ở đây nữa (anh Trường chốt 27/08/2026).
           AI chỉ được đánh thức khi khách vào màn Giao tiếp AI — xem vaoCheDoAI().
           Trước đây app gọi thăm dò 4 giây sau khi khởi động, tức robot đứng ở màn
           chờ chiếu banner mà bên dưới đã có một lượt gọi lên đám mây. */
    }
}
