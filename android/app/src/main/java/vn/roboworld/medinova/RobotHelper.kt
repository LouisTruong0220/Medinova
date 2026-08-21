package vn.roboworld.medinova

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.ainirobot.coreservice.client.ApiListener
import com.ainirobot.coreservice.client.RobotApi
import com.ainirobot.coreservice.client.listener.TextListener
import com.ainirobot.coreservice.client.module.ModuleCallbackApi
import com.ainirobot.coreservice.client.speech.SkillApi
import com.ainirobot.coreservice.client.speech.entity.TTSEntity

/**
 * Lớp bọc RobotApi — gom mọi thứ liên quan tới phần cứng robot vào một chỗ.
 *
 * App này CHỈ dùng phần GIỌNG NÓI. Robot đứng một chỗ trong gian hàng Medinova,
 * không dẫn đường, không đi tuần, nên toàn bộ phần điều hướng (startNavigation,
 * getPlaceList, isRobotEstimate) đã bị bỏ hẳn khỏi đây — chép sang cho "đủ bộ"
 * chỉ tổ để lại một đống mã không ai chạy và không ai thử.
 * Cần dẫn đường về sau thì chép lại từ 11-app-nova/le-tan-benh-vien-uong-bi/.
 *
 * Vì sao vẫn phải nối RobotApi dù chỉ đọc thành tiếng: theo tài liệu OrionStar,
 * app chỉ được uỷ quyền dùng SDK khi ĐÃ kết nối RobotOS và giao diện đang ở tiền
 * cảnh; khi có sự kiện hệ thống (pin yếu, OTA, dừng khẩn cấp) app bị treo
 * (onSuspend) và mọi lệnh mất tác dụng cho tới onRecovery.
 */
object RobotHelper {

    private const val TAG = "MedRobot"
    private val main = Handler(Looper.getMainLooper())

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

    fun dungDoc() {
        if (skillSanSang) runCatching { skill.stopTTS() }
    }

    /** Vì sao robot chưa nói được — chuỗi rỗng nghĩa là sẵn sàng. Dùng để tự kiểm. */
    fun lyDoChuaSanSang(): String? = when {
        !daKetNoi -> "Chưa kết nối RobotOS. Mở app từ màn hình chính của robot, đừng chạy từ máy tính."
        biTreo -> "Robot đang bận việc hệ thống (pin yếu, cập nhật, hoặc dừng khẩn cấp)."
        !skillSanSang -> "Chưa kết nối được bộ đọc giọng nói của robot."
        else -> null
    }
}
