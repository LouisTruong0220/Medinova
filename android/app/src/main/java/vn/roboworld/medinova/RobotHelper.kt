package vn.roboworld.medinova

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.ainirobot.coreservice.client.ApiListener
import com.ainirobot.coreservice.client.Definition
import com.ainirobot.coreservice.client.RobotApi
import com.ainirobot.coreservice.client.listener.ActionListener
import com.ainirobot.coreservice.client.listener.CommandListener
import com.ainirobot.coreservice.client.listener.TextListener
import com.ainirobot.coreservice.client.module.ModuleCallbackApi
import com.ainirobot.coreservice.client.speech.SkillApi
import com.ainirobot.coreservice.client.speech.entity.TTSEntity

/**
 * Lớp bọc RobotApi — gom mọi thứ liên quan tới phần cứng robot vào một chỗ.
 *
 * App dùng hai phần của RobotOS:
 *   · GIỌNG NÓI (SkillApi) — mọi câu app tự soạn đều đi lối này
 *   · ĐI TỚI MỘT ĐIỂM (RobotApi.startNavigation) — chỉ dùng cho CHẾ ĐỘ DU HÀNH
 *
 * Không có "dẫn đường cho khách đi theo" như app lễ tân bệnh viện: ở đây robot đi
 * MỘT MÌNH, vòng qua năm điểm và chào dọc đường. Vì thế không có màn chỉ đường,
 * không có nút "Xin mời đi theo tôi", và mọi diễn biến dọc đường chỉ hiện thành
 * chữ trên màn hình — robot đang đọc câu chào, chen thêm tiếng nói vào là hỏng.
 *
 * Vì sao vẫn phải nối RobotApi dù chỉ đọc thành tiếng: theo tài liệu OrionStar,
 * app chỉ được uỷ quyền dùng SDK khi ĐÃ kết nối RobotOS và giao diện đang ở tiền
 * cảnh; khi có sự kiện hệ thống (pin yếu, OTA, dừng khẩn cấp) app bị treo
 * (onSuspend) và mọi lệnh mất tác dụng cho tới onRecovery.
 */
object RobotHelper {

    private const val TAG = "MedRobot"
    private val main = Handler(Looper.getMainLooper())

    /** reqId chỉ dùng để lần log. Tài liệu hãng khuyến nghị dùng biến static tự tăng. */
    private var reqId = 1000
    private fun nextReqId(): Int = ++reqId

    @Volatile var daKetNoi = false; private set
    @Volatile var biTreo = false; private set

    /** Giọng nói nằm ở SkillApi, KHÁC RobotApi — phải kết nối riêng, rất dễ quên. */
    private val skill = SkillApi()
    @Volatile private var skillSanSang = false

    fun ketNoi(context: Context) {
        skill.connectApi(context, object : ApiListener {
            override fun handleApiConnected() { skillSanSang = true; Log.d(TAG, "Đã kết nối SkillApi (giọng nói)") }
            override fun handleApiDisconnected() { skillSanSang = false }
            override fun handleApiDisabled() { skillSanSang = false; Log.w(TAG, "SkillApi bị từ chối") }
        })

        RobotApi.getInstance().connectServer(context, object : ApiListener {
            override fun handleApiConnected() {
                daKetNoi = true
                biTreo = false
                Log.d(TAG, "Đã kết nối RobotOS")
                RobotApi.getInstance().setCallback(object : ModuleCallbackApi() {
                    override fun onSendRequest(
                        reqId: Int, reqType: String?, reqText: String?, reqParam: String?
                    ): Boolean {
                        Log.d(TAG, "onSendRequest type=$reqType text=$reqText")
                        return false      // trả false để hệ thống xử lý tiếp như bình thường
                    }

                    override fun onSuspend() {
                        biTreo = true
                        Log.w(TAG, "BỊ TREO — hệ thống thu hồi quyền điều khiển")
                    }

                    override fun onRecovery() {
                        biTreo = false
                        Log.d(TAG, "Đã khôi phục quyền điều khiển")
                    }
                })
            }

            override fun handleApiDisconnected() {
                daKetNoi = false
                Log.w(TAG, "Mất kết nối RobotOS")
            }

            override fun handleApiDisabled() {
                daKetNoi = false
                Log.w(TAG, "RobotOS từ chối — app chưa được uỷ quyền. " +
                        "Nhớ khởi động app từ RobotOS Home, không chạy thẳng từ Android Studio.")
            }
        })
    }

    // ───────────────────────── Đọc thành tiếng ─────────────────────────

    /**
     * Đọc một đoạn bằng giọng của robot.
     *
     * ⚠ PHẢI dùng bản playText(TTSEntity, …), KHÔNG dùng playText(String, …).
     *   Bản nhận String đã lỗi thời: ROM trên máy Nova đọc tham số đó bằng Gson và mong
     *   một đối tượng JSON, đưa chuỗi trần vào là nó ném
     *   "JsonSyntaxException: Expected BEGIN_OBJECT but was STRING" — robot IM RE hoàn toàn,
     *   app không hề báo lỗi vì ngoại lệ xảy ra bên phía dịch vụ, không bắn ngược về.
     *   Trình biên dịch chỉ cảnh báo "deprecated", rất dễ bỏ qua.
     *
     * @param khiXong gọi khi đọc xong hoặc bị lỗi — để giao diện đổi lại trạng thái.
     */
    fun doc(vanBan: String, khiXong: () -> Unit) {
        if (!skillSanSang) {
            Log.w(TAG, "SkillApi chưa sẵn sàng, bỏ qua lệnh đọc")
            main.post { khiXong() }
            return
        }
        Log.d(TAG, "Đọc: ${vanBan.take(60)}…")
        skill.playText(TTSEntity(vanBan), object : TextListener() {
            override fun onStart() { Log.d(TAG, "Bắt đầu đọc") }
            override fun onComplete() { Log.d(TAG, "Đọc xong"); main.post { khiXong() } }
            override fun onError() { Log.w(TAG, "Lỗi khi đọc"); main.post { khiXong() } }
            override fun onStop() { main.post { khiXong() } }
        })
    }

    /**
     * Cắt tiếng đang đọc NGAY LẬP TỨC.
     *
     * ⚠ Đây mới chỉ là MỘT trong hai đường phát tiếng. Đường kia là AgentOS
     *   (`AgentCore.stopTTS`). Muốn robot câm hẳn thì phải cắt cả hai — xem
     *   `Cau.dungDoc()`. Cắt một đường thôi thì có lúc bấm Kết thúc mà robot vẫn
     *   nói nốt câu, người bấm tưởng máy treo rồi bấm loạn thêm mấy nút nữa.
     */
    fun dungDoc() {
        if (skillSanSang) runCatching { skill.stopTTS() }
    }

    // ───────────────────────── Định vị ─────────────────────────

    /**
     * Robot đã định vị trên bản đồ chưa.
     * Chưa định vị thì mọi lệnh đi đều trả lỗi ERROR_NOT_ESTIMATE (-116).
     */
    fun daDinhVi(ketQua: (Boolean) -> Unit) {
        if (!sanSang()) { main.post { ketQua(false) }; return }
        RobotApi.getInstance().isRobotEstimate(nextReqId(), object : CommandListener() {
            override fun onResult(result: Int, message: String?) {
                main.post { ketQua("true" == message) }
            }
        })
    }

    /** Danh sách điểm đã đặt trên bản đồ hiện tại — để tự kiểm lúc lắp đặt. */
    fun layDanhSachDiem(ketQua: (String?) -> Unit) {
        if (!sanSang()) { main.post { ketQua(null) }; return }
        RobotApi.getInstance().getPlaceList(nextReqId(), object : CommandListener() {
            override fun onResult(result: Int, message: String?) {
                main.post { ketQua(message) }
            }
        })
    }

    // ───────────────────────── Đi tới một điểm ─────────────────────────

    /**
     * Robot tự đi tới một điểm đã đặt tên trên bản đồ. Dùng cho chế độ du hành.
     *
     * @param tenDiem  phải khớp TUYỆT ĐỐI với tên đặt trong Công cụ bản đồ —
     *                 không dấu tiếng Việt, đúng hoa/thường, đúng một dấu cách.
     *                 Sai một ký tự là ERROR_DESTINATION_NOT_EXIST.
     * @param khiToiNoi  gọi khi tới nơi
     * @param khiLoi     gọi kèm câu tiếng Việt đã dịch sẵn từ mã lỗi
     * @param khiCapNhat sự kiện dọc đường (gặp vật cản, vật cản đã dọn, sắp tới nơi)
     */
    fun dieuHuongToi(
        tenDiem: String,
        khiToiNoi: () -> Unit,
        khiLoi: (String) -> Unit,
        khiCapNhat: (String) -> Unit = {}
    ) {
        if (!sanSang()) { main.post { khiLoi("Robot chưa sẵn sàng — chưa kết nối RobotOS.") }; return }

        // coordinateDeviation 0,2 m và time 30 s là giá trị tài liệu hãng khuyến nghị.
        // GHI LẠI MÃ TRẢ VỀ: lệnh bị từ chối ngay thì ActionListener không bao giờ được
        // gọi — không ghi mã này thì robot đứng im mà không có lấy một dòng log.
        val ma = RobotApi.getInstance().startNavigation(
            nextReqId(), tenDiem, 0.2, 30_000L,
            object : ActionListener() {

                override fun onResult(status: Int, response: String?) {
                    main.post {
                        if (status == Definition.RESULT_OK && "true" == response) khiToiNoi()
                        else khiLoi("Robot chưa đi tới nơi được.")
                    }
                }

                override fun onError(errorCode: Int, errorString: String?) {
                    main.post { khiLoi(dichMaLoi(errorCode)) }
                }

                /**
                 * Dọc đường robot bắn ra rất nhiều trạng thái. Ba nhóm phải phân biệt:
                 *  · tạm thời (đang tránh vật cản) → chỉ hiện chữ, vẫn đang đi
                 *  · HỎNG HẲN (không tìm được đường, ra ngoài bản đồ) → phải báo THẤT BẠI,
                 *    không thì màn hình đứng ở "đang đi" mãi mà robot không nhúc nhích
                 *  · đã tới nơi
                 */
                override fun onStatusUpdate(status: Int, data: String?) {
                    Log.d(TAG, "Đi tới điểm onStatusUpdate: status=$status data=$data")
                    when (status) {
                        // ── hỏng hẳn ──
                        Definition.STATUS_NAVI_GLOBAL_PATH_FAILED -> main.post {
                            khiLoi("Không tìm được đường tới điểm này. Lối đi có thể đang bị chắn, " +
                                   "hoặc robot đang đứng ngoài vùng đã quét bản đồ.")
                        }
                        Definition.STATUS_NAVI_OUT_MAP -> main.post {
                            khiLoi("Robot đang ở ngoài vùng bản đồ nên chưa tự đi được.")
                        }
                        Definition.STATUS_GOAL_OCCLUDED -> main.post {
                            khiCapNhat("Chỗ đứng ở điểm đến đang bị chắn, robot chờ một chút.")
                        }
                        // ── tạm thời ──
                        Definition.STATUS_NAVI_AVOID,
                        Definition.STATUS_NAVI_OBSTACLES_AVOID -> main.post {
                            khiCapNhat("Phía trước có vật cản, robot chờ một chút.")
                        }
                        Definition.STATUS_NAVI_AVOID_END,
                        Definition.STATUS_NAVI_OBSTACLES_DISAPPEAR -> main.post {
                            khiCapNhat("Đường đã thông, robot đi tiếp.")
                        }
                        Definition.STATUS_DEST_NEAR -> main.post {
                            khiCapNhat("Sắp tới nơi rồi ạ.")
                        }
                        else -> return
                    }
                }
            }
        )
        Log.d(TAG, "startNavigation('$tenDiem') trả mã = $ma")
        if (ma < 0) {
            main.post { khiLoi("Robot chưa nhận lệnh đi (mã $ma). Nhờ nhân viên kỹ thuật kiểm tra giúp.") }
        }
    }

    fun dungDieuHuong() {
        if (!sanSang()) return
        RobotApi.getInstance().stopNavigation(nextReqId())
    }

    /** Dịch mã lỗi thành câu người thường đọc được. */
    private fun dichMaLoi(code: Int): String = when (code) {
        Definition.ERROR_NOT_ESTIMATE ->
            "Robot chưa định vị được trên bản đồ. Nhờ nhân viên kỹ thuật định vị lại giúp."
        Definition.ERROR_DESTINATION_NOT_EXIST ->
            "Chưa có điểm này trên bản đồ. Nhờ nhân viên kỹ thuật đặt điểm giúp."
        Definition.ERROR_IN_DESTINATION ->
            "Robot đang đứng ngay tại điểm đó rồi."
        Definition.ERROR_DESTINATION_CAN_NOT_ARRAIVE ->
            "Đường đi đang bị chắn nên robot không tới được."
        Definition.ACTION_RESPONSE_ALREADY_RUN,
        Definition.ACTION_RESPONSE_REQUEST_RES_ERROR ->
            "Robot đang bận một việc khác. Chờ xong việc rồi bấm lại."
        else -> "Có trục trặc khi di chuyển (mã $code). Nhờ nhân viên kỹ thuật kiểm tra giúp."
    }

    private fun sanSang(): Boolean = lyDoChuaSanSang() == null

    /** Vì sao robot chưa nhận lệnh được — chuỗi rỗng nghĩa là sẵn sàng. Dùng để tự kiểm. */
    fun lyDoChuaSanSang(): String? = when {
        !daKetNoi -> "Chưa kết nối RobotOS. Mở app từ màn hình chính của robot, đừng chạy từ máy tính."
        biTreo -> "Robot đang bận việc hệ thống (pin yếu, cập nhật, hoặc dừng khẩn cấp)."
        !skillSanSang -> "Chưa kết nối được bộ đọc giọng nói của robot."
        else -> null
    }
}
