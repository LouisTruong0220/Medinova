# Đại sứ Medinova — app robot giao tiếp tại gian hàng

App chạy trên **GreetingBot Nova**, phục vụ sự kiện của khách hàng **Medinova Switzerland**.
Robot đứng tại gian hàng, chiếu banner khi vắng người, và **trò chuyện với khách** về hai
sản phẩm **Fluomizin®** và **Gynoflor®** theo đúng tài liệu thông tin thuốc hãng gửi.

Rời màn chờ là vào **trang chính có ba lựa chọn**:

| | |
|---|---|
| 🚶 **Du hành** | Robot đi một vòng qua năm điểm, vừa đi vừa chào mừng |
| 📖 **Xem thông tin** | Bấm chọn từng mục, robot đọc nguyên văn mục đó |
| 💬 **Trò chuyện với em** | Hỏi bằng lời hoặc gõ chữ, có mic và mô hình AI |

Mỗi chế độ có tiếng nói riêng: **rời chế độ nào là giọng của chế độ đó tắt ngay.**
**Mic và mô hình AI chỉ bật trong Trò chuyện** — thoát ra là cắt giọng và tắt mic luôn.

| | |
|---|---|
| Trạng thái | **ĐÃ CHẠY TRÊN ROBOT THẬT 27/08/2026** (SN 42DABA16). 63/63 tra cứu · 38/38 luật tiếng nói · 27/27 màn hình. Bản 1.6 **đã cài và chạy thử trên robot 27/08**; phần **du hành chưa cho robot chạy** — xem "Việc còn treo". |
| APK | `apk/su-kien-medinova-v1.6.apk` (6,2 MB) |
| Package | `vn.roboworld.medinova` — khác ba app Nova đang có, cài chung một máy được |
| appId OrionStar | `app_814062e488ba410f9f56256fa5c6fb55` |
| Nội dung | 37 cặp hỏi–đáp: 16 Fluomizin · 17 Gynoflor · 4 câu chung |
| Du hành | 5 điểm `Diem 1`..`Diem 5` · 5 câu chào mừng · vòng tròn, **tới điểm là đi tiếp ngay, không đứng chờ** |
| Nguồn nội dung | Medinova gửi Zalo 21/08/2026 — `10-project/Medinova/tu-lieu/` |
| Biểu cảm | Anh Trường gửi 26/08/2026 — xem `bieu-cam/NGUON.md` |
| Hồ sơ dự án | [`10-project/Medinova/HO-SO.md`](../../10-project/Medinova/HO-SO.md) |

> ### ⚠ ĐỪNG DÙNG BẢN 1.0
> Bản 1.0 có một lỗi làm **robot tự bịt micro của chính mình vĩnh viễn**: nó đặt
> `AgentCore.isMicrophoneMuted = true`, mà công tắc đó là **một chiều** — đặt lại
> `false` không bật lên được. Từ bản 1.1 app không đụng vào công tắc đó nữa.
>
> **Chuyện này đã xảy ra thật.** Cắm dây vào robot ngày 27/08/2026 thì
> `settings get global microphone` trả về **0** — máy đang bị bịt mic. Chữa được
> mà không cần chạm màn hình:
>
> ```powershell
> adb shell settings put global microphone 1
> ```
>
> Hoặc bấm tay nút **"Bật microphone"** trên dải trạng thái của hãng ở đỉnh màn hình.

---

## 🚀 Kỹ thuật viên bắt đầu từ đây

**Chỉ cần cài lên robot, không cần build gì cả:**

1. Tải [`apk/su-kien-medinova-v1.2.apk`](apk/su-kien-medinova-v1.2.apk) — bấm nút
   **Download raw file** (mũi tên tải xuống ở góc phải).
   Hoặc tải cả kho: **Code → Download ZIP**.
2. Nối **cáp USB vào ĐẦU robot**, dùng **adb 1.0.41** của Android SDK
   (⚠ **không** dùng `C:\Windows\adb.exe` bản 1.0.39 của PUDU — hai bản giết tiến trình
   của nhau):
   ```powershell
   adb install -r su-kien-medinova-v1.2.apk
   ```
   Hoặc để script làm hết: `.\tools\cai-len-robot.ps1`
3. **Mở app "Đại sứ Medinova" từ RobotOS Home** bằng cách bấm biểu tượng.
   Tuyệt đối không dùng `am start` — dùng `am start` thì `RobotApi` trả
   `handleApiDisabled`, robot **mất giọng nói mà không báo lỗi gì**.
4. Không cần đẩy media: ba banner và bốn clip biểu cảm đã nằm trong APK.
5. **Muốn dùng chế độ du hành thì phải quét bản đồ** và đặt năm điểm tên
   `Diem 1` … `Diem 5`. Chỉ trò chuyện tại chỗ thì không cần — xem mục
   "Chế độ du hành" bên dưới.

> ⚠ GitHub **không hiển thị** file HTML, nó chỉ hiện mã nguồn. Muốn xem bản thử thì tải
> kho về rồi nháy đúp `demo/thu-nghiem.html`.

---

**Xem app trông thế nào mà chưa có robot:** mở `demo/thu-nghiem.html` bằng Chrome —
có giả lập robot nên hiện được nút micro và đi đúng đường xử lý của `TraLoi.kt`.

---

## Cài lên robot

```powershell
.\tools\cai-len-robot.ps1                    # cáp USB ở ĐẦU robot
.\tools\cai-len-robot.ps1 -Ip 192.168.1.50   # qua Wi-Fi
```

Rồi **mở app từ RobotOS Home** bằng cách bấm biểu tượng. Tuyệt đối không dùng `am start`
hay nút Run của Android Studio — làm vậy thì `RobotApi` trả `handleApiDisabled`, robot
**mất giọng nói mà không báo lỗi gì**.

Không cần đẩy media riêng: ba banner, bốn clip biểu cảm và toàn bộ nội dung đã nằm
trong APK.

Tự kiểm sau khi cài — nối cáp rồi gõ:

```powershell
adb logcat -s MedApp MedTraLoi MedRobot MedWeb
```

Nói vào robot phải thấy dòng `Khách nói: …`. Mất dòng đó nghĩa là mất micro.

### Đặt điểm bản đồ cho chế độ du hành

Chỉ cần khi dùng du hành. Vào **Cài đặt → Bản đồ**, quét khu vực rồi đặt **năm điểm**
tên đúng như sau:

```
Diem 1    Diem 2    Diem 3    Diem 4    Diem 5
```

⚠ **Không dấu tiếng Việt, chữ D viết hoa, đúng một dấu cách.** Sai một ký tự là robot
trả `ERROR_DESTINATION_NOT_EXIST` rồi đứng im giữa lối đi — mà lỗi đó chỉ lộ ra ở hiện
trường. Kiểm bằng máy chứ đừng nhìn bằng mắt: mở DevTools (`chrome://inspect`) rồi gõ

```js
CAU.kiemTraBanDo()
```

Robot sẽ trả về danh sách điểm nó thật sự thấy trên bản đồ.

Đặt điểm ở đâu thì tuỳ mặt bằng, nhưng nên rải quanh lối đi chính của khu triển lãm
để robot đi qua chỗ đông người nhất. Điểm cuối nên gần gian hàng, vì hết `Diem 5` là
robot quay lại `Diem 1`.

---

## Sáu màn hình

### 1. Màn chờ — chiếu banner

Ba tấm banner Medinova, **mỗi tấm 5 giây, vòng lặp liên tục**. Ba chấm dưới đáy cho biết
đang ở tấm thứ mấy.

**Cả màn hình là một nút.** Không có nút "bấm để bắt đầu" — ở gian hàng, khách chạm thẳng
vào mặt robot, mà đặt một nút nhỏ thì phần lớn người đi qua không nhận ra là chạm được.
Chạm vào đâu cũng ra **trang chính**.

> ⚠ Tấm đầu tiên khai `src` **ngay trong thẻ `<img>`**, không để JavaScript gán. Để JS gán
> thì đo được **1,4 giây màn trắng** mỗi lần app khởi động — trình duyệt chỉ bắt đầu tải
> ảnh sau khi chạy xong đoạn mã, rồi hiệu ứng mờ dần lại chờ ảnh giải mã. `dung-app.py`
> có cổng kiểm bắt hai chỗ này lệch nhau.

### 2. Trang chính — ba lựa chọn

Ba thẻ to hết cỡ, không phải nút nhỏ trên thanh đầu: khách đứng cách máy một hai mét,
nút nhỏ thì vừa khó thấy vừa khó chạm.

Thẻ **Du hành** tự **khoá và nói rõ lý do** khi robot chưa đi được (chưa kết nối
RobotOS, đang bận việc hệ thống). Giấu hẳn nút thì người trực tưởng app thiếu chức năng;
hiện mà bấm không ăn thì họ bấm mãi.

### 3. Xem thông tin — chỉ bấm, robot đọc

Ba tab: **Fluomizin®** · **Gynoflor®** · **So sánh hai sản phẩm**.

- Chọn một tab → cột trái hiện banner và phần **giới thiệu nhanh**, robot **đọc** phần đó.
- Cột phải là lưới toàn bộ chủ đề của sản phẩm (16 / 17 / 4 mục) — cả danh sách nằm trọn
  một màn, khách không phải vuốt.
- Chạm một chủ đề → câu trả lời hiện **chữ to** kèm dòng *"Theo tài liệu thông tin thuốc
  của Medinova"*, và robot đọc đúng câu đó. Có nút **🔊 Nghe lại**.

⚠ **Màn này không có micro và không gọi mô hình.** Mọi chữ đọc ra đều lấy qua
`window.layCauDoc()` — cùng một nguồn với màn trò chuyện, không có đường thứ hai.

Phần "giới thiệu" của tab **So sánh** không phải chữ tự nghĩ ra: nó là câu trả lời
**nguyên văn của mục C1** trong tài liệu, vì Medinova không viết đoạn giới thiệu riêng
cho phần so sánh mà app thì không được tự viết một câu nào về thuốc.

### 4. Màn trò chuyện — phần AI

Cột trái là ảnh đại sứ Medinova cộng banner sản phẩm đang nói tới. Cột phải là khung hội
thoại, ba tab sản phẩm, năm nút câu hỏi nhanh, ô gõ chữ và nút micro.

**Mic tự mở khi vào màn này** — bắt khách bấm thêm một nút micro là mất phần lớn người
ngại chạm máy lạ. Mic **chỉ** sống ở màn này; rời màn là đóng ngay, không nghe lỏm gian hàng.

Mic mở **trễ 1,4 giây** cho robot đọc xong câu chào — đo trên máy thật: câu chào bắt đầu
10:41:22.391, mic mở 10:41:23.800. Mở ngay thì chính luồng chữ TTS của câu chào sẽ đóng
lại cửa sổ nghe vừa mở và robot điếc cả lượt khách đó.

Nút micro **tự ẩn** cho tới khi mô hình đám mây trả lời thật một lần. Nút bấm không phản
ứng trước mặt khách của hãng dược còn tệ hơn không có nút. Vẫn gõ chữ hỏi được bình thường.

Vắng khách **90 giây** thì tự về màn chờ, xoá sạch hội thoại và ngữ cảnh.

### 5. Câu hỏi thường gặp

Nút ☰ trên thanh đầu mở bảng **cả 37 câu**, chia ba nhóm, ba cột — gần như nằm trọn một màn
để khách không phải vuốt tìm. Bấm một câu là robot trả lời ngay.

### 6. Du hành — robot đi một vòng chào mừng

Thẻ **🚶 Du hành** ở trang chính. Robot rời gian hàng, đi **vòng tròn không dừng** qua
`Diem 1` → `Diem 5` → quay lại `Diem 1`, **vừa đi vừa đọc câu chào mừng**. Màn hình chiếu
biểu cảm mặt cười; góc trên trái có năm chấm cho biết đang ở chặng nào.

Mỗi chặng đọc **một câu chào khác nhau** (năm câu, xoay vòng) — người đứng gần lối đi
không nghe lặp cùng một câu suốt buổi.

⚠ **Tới điểm là đi tiếp NGAY, không đứng chờ** (anh Trường chốt 27/08/2026). Bản trước
đứng lại mỗi điểm: đọc một câu mời ghé gian hàng rồi nghỉ thêm bốn giây. Ở lối đi hội chợ
đó là robot đứng chắn đường bốn giây một lần, mà chính lúc đứng yên nó lại giống một cái
máy hỏng hơn là một đại sứ thương hiệu.

Vì thế câu `cau_diem` trong `noi-dung.json` **nay không dùng tới** — đọc rồi đi ngay thì
nó bị câu chào của chặng sau cắt ngang sau đúng một nhịp. Giữ lại trường đó phòng khi hãng
đổi kịch bản.

Hai nút dưới màn hình: **Dừng, về gian hàng** và **Sang điểm tiếp theo**.

**Vì sao có bước xác nhận trước khi đi:** bấm nhầm nút này là robot rời gian hàng và đi
mất, có thể ngay giữa lúc đang có khách đứng hỏi. Một cú chạm thêm là đủ chặn, mà người
trực vẫn dùng nhanh.

**Một điểm hỏng KHÔNG làm bỏ cuộc cả vòng.** Điểm nào không đi tới được thì robot hiện
chữ báo rồi tự thử điểm kế tiếp sau bốn giây. Lối đi ở triển lãm bị chắn tạm là chuyện
thường; robot đứng chết giữa đường thì người trực phải chạy đi tìm.

⚠ **Trong suốt chế độ này micro ĐÓNG và AI không được mở miệng.** Robot đang đi giữa
lối đi đông người: nghe tự do nghĩa là nó bắt lời người qua đường rồi trả lời chen vào
giữa câu chào của chính nó. Bấm **Dừng** là robot về **trang chính**, mic vẫn đóng — người bấm nút chưa chắc đã là
người muốn hỏi chuyện.

---

## Micro BẤM-MỚI-NGHE — anh Trường chốt 27/08/2026

> *"Khi người dùng nhấn nút thu âm thì sẽ được thu âm đến khi nào dừng câu. Sau khi dừng
> câu khoảng một giây thì mic sẽ tự tắt, và khi muốn nói tiếp phải nhấn lại nút mic. Đây là
> chức năng để khi Robot đang trả lời thì không bị thu tạp âm hay các câu gây ngắt quãng."*

**Đây là thay đổi hành vi, không phải thêm tính năng.** Bản trước mic **tự mở** lúc vào màn
Trò chuyện và **tự mở lại** sau mỗi câu trả lời. Hậu quả ở gian hàng: robot vừa dứt lời đã
dỏng tai hứng tạp âm, và hai người đứng cạnh nói chuyện riêng cũng bị tính là câu hỏi.

Nay: **bấm nút micro thì mới thu.** Nói xong cứ dừng, một giây sau mic tự tắt. Muốn nói tiếp
thì bấm lại.

### Ba đồng hồ

Cả ba nằm bên **Kotlin**, vì chỉ Kotlin mới thấy cờ `final` của bộ nhận dạng:

| | Việc | Ở đâu |
|---|---|---|
| **250 ms** — hoặc **1,4 giây** nếu robot đang nói | từ lúc bấm nút tới lúc mic mở thật. Đợi luồng chữ TTS chảy hết, không thì chính nó đóng lại cửa sổ nghe vừa mở | `moMic()` trong `khung-app.html` |
| **1 giây** sau mỗi `final` | khách dứt câu thì tắt mic và gửi câu đi | `MainApplication.henTatMicSauKhiDutCau` |
| **15 giây** trần cứng | bấm mic rồi bỏ đi thì tự tắt | `MainApplication.henTatMicNeuKhongAiNoi` |

⚠ **Trần 15 giây không phải cho đẹp.** Đồng hồ một giây chỉ khởi động **sau khi nghe được
một câu** — không có trần thì khách bấm mic rồi bỏ đi là mic mở suốt, đúng cái "thu tạp âm"
mà cả chế độ này sinh ra để tránh. (Đồng hồ vắng khách 90 giây bên lớp web có tóm được,
nhưng 90 giây mở mic giữa gian hàng đông người là quá dài.)

### ⚠ Gom vế trước khi gửi

Bộ nhận dạng của hãng bắn `final` ở **mỗi lần khách ngắt hơi**, không phải chỉ ở cuối câu.
Gửi ngay từng vế thì khách nói *"Fluomizin ấy… dùng mấy ngày"* là robot **trả lời hai lần**
cho hai nửa câu, mà nửa đầu thì tra ra mục sai.

Nên `MainApplication.gomVe()` gom lại; mỗi `final` mới **đặt lại** đồng hồ một giây; hết một
giây im lặng mới gửi cả câu cho `TraLoi`.

### Đo trên robot thật 27/08/2026 (SN 42DABA16)

Vào màn Trò chuyện — **không** có dòng `Micro: chờ nghe=true`, mic đúng là chưa mở:

```
14:34:48.985  Vào chế độ Giao tiếp AI
14:34:49.025  Đọc: Xin chào Quý khách…
14:34:49.778  Thăm dò AI: THÔNG
```

Bấm nút micro rồi không nói gì:

```
14:35:15.500  Micro: chờ nghe=true                          ← bấm nút
14:35:30.500  Mở mic 15000 ms mà không nghe được gì — tự tắt
14:35:30.506  Micro: chờ nghe=false
```

Và đo bằng chính giọng anh Trường (trong lúc thử bản 1.5, cùng một cơ chế):

```
14:11:55.308  Micro: chờ nghe=true                     ← bấm nút
14:11:58.522  Khách nói: Đây là sự kiện gì nhỉ?
14:11:59.523  Khách dứt câu — tự tắt mic sau 1000 ms   ← đúng 1,0 giây
14:11:59.529  Micro: chờ nghe=false
```

---

## Ba luật tiếng nói — anh Trường chốt 27/08/2026

Áp cho **cả ba chế độ**: du hành, xem thông tin, trò chuyện.

| Luật | Làm ở đâu |
|---|---|
| ① Chỉ phát tiếng trong đúng chế độ đang chạy | cờ `dangOManAI` (Kotlin) + `ve()` (web) |
| ② Thoát ra khỏi chế độ → **dừng giọng ngay**, không đọc nốt câu | `ve()` gọi `dungDoc()` mỗi lần đổi màn |
| ③ Chuyển sang câu mới → **ngắt câu cũ ngay**, không xếp hàng đợi | `doc()` gọi `dungDoc(true)` trước; `TraLoi.hoi` và `tuDoc` cắt thêm lần nữa bên Kotlin |

Luật ③ quan trọng hơn vẻ ngoài của nó: **`SkillApi.playText` XẾP HÀNG**. Không cắt trước
thì khách bấm nút gợi ý thứ hai phải đứng nghe hết câu trả lời thứ nhất — mà câu trả lời
ở app này thường dài hai ba câu về liều lượng.

Mọi lệnh cắt đều phải cắt **cả hai đường phát tiếng**: `SkillApi.stopTTS` (app tự đọc) và
`AgentCore.stopTTS` (AgentOS tự đáp). Cắt một đường thôi thì có lúc bấm Kết thúc mà robot
vẫn nói nốt câu, người bấm tưởng máy treo rồi bấm loạn thêm mấy nút nữa.

### Luật ④ — mic và AI chỉ sống trong màn Trò chuyện (anh Trường chốt 27/08/2026)

> *"Chỉ bật mic và bật AI khi truy cập vào chế độ giao tiếp AI. Khi thoát ra sẽ kết thúc
> giọng nói và tắt mic luôn."*

⚠ **Mic không phải là tất cả.** Ba thứ khác nhau, phải bật/tắt cùng nhau:

| | Là gì | Bật/tắt ở đâu |
|---|---|---|
| ① micro | có thu tiếng không | `CAU.batMic` / `tatMic` → `dangChoNghe` |
| ② nghe tự do của hãng | có bắt lời người đi ngang không | `isEnableWakeFree`, bám theo ① |
| ③ **quyền mở miệng của tầng AI** | tầng hội thoại có được nói không | `CAU.vaoAI` / `roiAI` → `dangOManAI` |

**③ là cái lỗ khó thấy nhất.** Tầng hội thoại chạy trên luồng phụ: mô hình trả lời về sau
vài giây, lúc đó khách đã bấm "Kết thúc". Không có ③ thì robot đứng đọc chuyện liều thuốc
**trên màn chờ**, trước mặt người khách tiếp theo.

⚠ **Vì sao không gộp ① với ③ làm một cờ:** mic chỉ mở khi mô hình đã trả lời được
(`agentSanSang`). Khách vào màn Trò chuyện lúc đường lên đám mây chưa thông thì mic đóng
nhưng họ vẫn **gõ chữ** hỏi được — lấy `dangChoNghe` làm chốt cho phép nói là bịt luôn cả
đường gõ.

`ve()` là **chỗ duy nhất** gọi `vaoAI` / `roiAI`, cố ý: mọi đường vào và ra khỏi màn Trò
chuyện đều đi qua nó, kể cả đường tự về màn chờ khi hết giờ vắng khách. Rải `batMic`/
`tatMic` ở từng nút là kiểu gì cũng sót một đường.

**AI cũng chỉ được đánh thức ở đây.** Trước bản 1.3, app thăm dò mô hình 4 giây sau khi
khởi động — tức robot đứng ở màn chờ chiếu banner mà bên dưới đã có một lượt gọi lên đám
mây. Nay `vaoCheDoAI()` mới gọi `thamDoAI()`, và chỉ gọi lại nếu lần trước chưa thông.

Chốt nằm ở **bốn** chỗ, cố ý trùng nhau:

| Chỗ | Chặn cái gì |
|---|---|
| `TraLoi.hoi` | câu hỏi gõ vào từ màn khác |
| `TraLoi.docCauTraLoi` | câu mô hình trả về muộn — bỏ trước khi ghi nhật ký |
| `TraLoi.docMuc` | lối ra của nội dung thuốc |
| `MainApplication.tuDoc` | lối ra của mọi câu app tự soạn |

#### ⚠ Nấc thứ hai: `nhanCauTraLoi` — tám giây đọc lời kết

Cờ `dangOManAI` một mình **chưa đủ**. Đo trên máy thật 27/08/2026: từ lúc bấm "Kết thúc"
tới lúc thật sự về màn chờ mất **tám giây**, vì app còn đọc nốt lời kết của Medinova.
Suốt tám giây đó màn hình vẫn là màn Trò chuyện nên `roiAI()` chưa chạy — câu trả lời của
mô hình về kịp trong khoảng đó sẽ **cắt ngang lời cảm ơn** và đọc chuyện liều thuốc.

Nên `choPhepNoi()` đòi **hai** điều: còn ở màn Giao tiếp AI **và** lượt hỏi này chưa bị bỏ.

| Hàm | Khi nào | Làm gì |
|---|---|---|
| `TraLoi.hoi` → `batDauLuotMoi()` | khách vừa hỏi | mở cửa nhận câu trả lời cho đúng lượt này |
| `ketThuc()` → `CAU.boCauDangCho()` | bấm "Kết thúc" | đóng cửa **ngay**, nhưng KHÔNG cắt tiếng — lời kết còn đang đọc |
| `ve()` → `CAU.roiAI()` | rời màn thật sự | hạ cả hai cờ, tắt mic, cắt cả hai đường phát tiếng |

Đo lại sau khi vá — hỏi một câu phải qua mô hình rồi bấm "Kết thúc" ngay:

```
12:13:01.250  Bỏ câu đang chờ — khách đã bấm Kết thúc
12:13:01.267  Đọc: Cảm ơn Quý khách đã quan tâm…
12:13:01.592  hoiMoHinh: status=1 · content=CH_ID: C2      ← câu thuốc về TỚI NƠI
12:13:01.592  Mô hình trả lời muộn, khách đã rời màn Giao tiếp AI — bỏ
12:13:09.355  Rời chế độ Giao tiếp AI — đã tắt mic và cắt tiếng
```

Chênh **342 ms**.

⚠ **Còn một chuyện chưa sửa:** bấm "Kết thúc" *giữa lúc robot đang đọc dở một câu* thì lời
kết chỉ phát được ~0,5 giây rồi đứt — sự kiện "đọc xong" của câu vừa bị cắt chạy nhầm vào
hàm gọi-khi-xong của lời kết, kéo `veManCho()` chạy sớm. Không nguy hiểm (khách đã bấm
thoát thì robot im sớm là đúng ý) nhưng lời kết của Medinova bị mất.

Thêm hai lớp bên màn hình: `window.hienMuc` và `window.hienCauCuaApp` không vẽ gì khi
đã rời màn Trò chuyện — không thì lượt khách sau vào thấy bong bóng của người trước.

### AgentOS tự nói thì cắt ở MỌI chế độ

Bản trước chỉ cắt khi đang ở màn Trò chuyện. Nếu AgentOS mở miệng lúc robot **đang du
hành** hoặc **đang đọc mục Xem thông tin** thì không ai cắt nó — nó chen ngang đúng vào
giữa câu chào mừng của chính app. Từ bản 1.3, mẩu chữ nào không phải của app là cắt,
bất kể đang ở chế độ nào.

### Chặn "trả lời hai lần"

`isDisablePlan = true` **chỉ tắt bộ hoạch định Action, KHÔNG cấm AgentOS tự mở miệng.**
Đo trên máy thật 26/08/2026 ở app sự kiện Long An: hỏi một câu thì robot đọc đúng nội dung
của app, **rồi đọc thêm một câu nữa mà app không hề có** — 335 lượt agent tự nói.

Ở gian hàng dược câu tự nói đó nguy hiểm gấp bội: nó dùng chính PERSONA mình đặt nên nghe
rất giống app, mà nội dung là mô hình tự bịa.

Chặn ở **ĐẦU RA**: trong `onTTSResult`, mẩu chữ nào không nằm trong câu app vừa soạn thì
`AgentCore.stopTTS()` cắt ngay từ mẩu đầu, không đợi `final`.

⚠ **Đừng chặn ở đầu vào.** Đã thử hai cách và hỏng cả hai: bỏ `registerAction(SAY)` →
mất luôn đường nghe; trả `true` ở `onASRResult` để "nuốt" câu nói → cũng mất luôn đường
nghe. Robot điếc hẳn mà không có một dòng lỗi nào.

### Cái bẫy "robot chỉ nghe được đúng một câu"

Robot **đóng cửa sổ nghe ngay khi chính nó cất tiếng** (`onAIResponseReceived: closed
question listening window`), sau đó mọi câu bị `过滤VAD数据`. Hai việc phải làm, thiếu một
là mic vẫn câm:

1. **Mở mic TRỄ 1,4 giây** cho robot nín hẳn — `CHO_NIN` trong `khung-app.html`
2. **Mở LẠI cửa sổ nghe sau MỖI lần robot trả lời xong** — `window.robotDocXong`

### ⚠⚠ Công tắc một chiều: `isMicrophoneMuted`

Đo trên máy thật 26/08/2026:

- đặt `= true` → **tắt luôn công tắc micro của MÁY** (`Settings.Global "microphone"` 1→0)
- đặt `= false` → **không bật lại được**

Chỉ cần app đặt nó `true` một lần lúc khởi động là tự bịt tai mình vĩnh viễn, cho tới khi
có người bấm tay nút "Bật microphone" của hãng. Không tầng nào báo lỗi.

App này **không đụng vào công tắc đó**. Việc "robot đừng bắt lời ngoài màn Trò chuyện"
làm bằng `isEnableWakeFree` và cờ `dangChoNghe` — cả hai đều đảo chiều được.

`CAU.thongTinAI()` có trường `micMayBiTat` để app tự phát hiện và hiện lời nhắc.

---

## Điều quan trọng nhất: nội dung thuốc chỉ có MỘT nguồn

Đây không phải app tra cứu thông thường. Đây là **nội dung thuốc của một hãng dược**, và
chính Medinova đã dặn trong mục VI tài liệu:

> *"Giới hạn câu trả lời đúng theo cột 'Câu trả lời robot đọc'; không tự động mở rộng bằng
> kiến thức ngoài tài liệu."*

App làm đúng thế, và **ép bằng mã** chứ không bằng lời dặn trong prompt:

| Ai | Được làm gì |
|---|---|
| Kho hỏi–đáp (sinh từ DOCX của hãng) | Giữ **toàn bộ** 37 câu trả lời. Nguồn duy nhất. |
| Bộ tra cứu trong app | Chọn ra ứng viên, chấm mức tin cậy |
| Mô hình ngôn ngữ | **Chỉ** chọn giúp một id, và soạn một câu dẫn ngắn |
| Kotlin | Kiểm id, lọc câu dẫn, rồi lấy câu trả lời **nguyên văn từ kho** |

Mô hình **không bao giờ nhìn thấy** câu trả lời — prompt chỉ gửi id và *câu hỏi* của ứng
viên. Nó cũng không được viết ra nội dung thuốc: câu dẫn nào có chữ số, tên hoạt chất, hay
từ về liều lượng đều bị vứt trước khi robot mở miệng (`cauCuaMoHinhCoNoiDungThuoc`).

Trên màn hình, câu nguyên văn nằm trong khung có **gạch màu bên trái** kèm dòng *"Theo tài
liệu thông tin thuốc của Medinova"* — để trình dược viên đứng cạnh nhìn một cái là biết đâu
là chữ của hãng, đâu là câu robot tự nói.

### Ba lớp chặn chạy TRƯỚC cả bộ tra cứu

| Lớp | Bắt gì | Robot nói gì |
|---|---|---|
| ① Cấp cứu | ngất, co giật, sốc phản vệ, khó thở… | Mời gọi nhân sự y tế / 115 ngay. Robot đứng ra ngoài. |
| ② Xin ý kiến y tế cá nhân | *"tôi bị… thì dùng gì"*, *"tôi nên dùng cái nào"*, *"xem giúp kết quả"* | **Nguyên văn câu C3** của Medinova — hãng đã soạn sẵn cho đúng tình huống này |
| ③ Ngoài phạm vi | giá, mua ở đâu, bảo hiểm, giờ mở cửa, nhà vệ sinh | **Nguyên văn câu dự phòng** của Medinova |

Vì sao chặn bằng mã: ở app Mông Dương đã dặn rõ trong `setObjective` là *"chưa có dữ liệu
hộ tịch, tuyệt đối đừng đoán"*, đo ngày 11/08/2026 mô hình vẫn tự bịa ra danh sách giấy tờ
khai sinh. **Prompt không phải một lớp bảo vệ.**

---

## Bộ tra cứu và ngưỡng tin cậy

Chấm điểm bằng IDF: từ càng hiếm trong kho càng nặng điểm. Không dùng danh sách từ dừng
viết tay — *"bao nhiêu"* trông rất thường nhưng ở kho này lại là dấu hiệu câu hỏi liều
lượng; IDF tự lo việc đó.

Ba mức, và **chỉ mức "chắc" mới cho robot đọc thẳng**:

| Mức | Điều kiện | Robot làm gì |
|---|---|---|
| `chac` | điểm ≥ 5,0 · độ phủ ≥ 0,62 · hơn mục nhì ≥ 1,0 · **không có từ hiếm nào lạc** | Đọc nguyên văn ngay, không gọi mô hình |
| `chua-chac` | điểm ≥ 3,0 · độ phủ ≥ 0,30 · nhiều nhất một từ lạc | Gửi mô hình chọn giúp trong danh sách ứng viên |
| `khong-thay` | còn lại | Đọc câu dự phòng của Medinova |

**⚠ Ngưỡng phải TUYỆT ĐỐI, không được lấy theo tỉ lệ với mục cao điểm nhất.** Bài học app
Mông Dương: cắt bằng `kq[0].diem * 0,42` thì bộ tìm kiếm **không bao giờ nói được "tôi
không biết"** — hỏi "đăng ký kinh doanh" nó đáp bằng thủ tục cấp phép sản xuất rượu rồi
đọc to. Ở đây cái giá cao hơn: đọc nhầm liều thuốc.

**Chốt an toàn quan trọng nhất — từ hiếm bị lạc.** Khách nói một từ hiếm mà mục đang xét
không hề có từ đó thì gần như chắc chắn khách hỏi chuyện khác. Ví dụ thật:
*"fluomizin có dùng cho nam giới không"* — bỏ dấu xong **"nam" trùng "nấm"** của mục Chỉ
định, cả câu còn lại cũng trùng, chỉ mỗi "giới" là lạ. Không có chốt này thì robot đọc to
phần chỉ định cho nấm Candida như thể đó là câu trả lời về nam giới.

Kho cũng có **37 bí danh tên thuốc** cho bộ nhận dạng giọng nói: *"phờ luô mi zin"*,
*"gi nô lo"*, *"flomizin"*, *"ginoflor"*… Thiếu một biến thể là cả câu hỏi trượt.

### Sửa bộ tra cứu xong PHẢI chạy bộ thử

```powershell
node tools\thu-tim-kiem.mjs           # 61 câu — nội dung câu trả lời
node tools\thu-tim-kiem.mjs -v        # kèm điểm số từng ứng viên
node tools\thu-tieng-va-du-hanh.mjs   # 38 luật tiếng nói & vòng du hành
node tools\soi-man-hinh.mjs           # chụp 21 màn ở đúng 1920x1080
```

`thu-tieng-va-du-hanh.mjs` thử thứ khác hẳn: không phải *nội dung* câu trả lời mà là
*hành vi* — robot có im đúng lúc không, mic có đóng đúng lúc không, vòng du hành có chạy
hết năm điểm rồi quay lại không. Mấy lỗi nhóm này **không hiện ra trong ảnh chụp màn
hình**: nhìn ảnh thì đúng y như mong đợi, mà robot thật thì vẫn đang nói lải nhải hoặc
đã điếc. Cách duy nhất bắt được là **đếm lệnh app gọi xuống tầng Kotlin**.

Bộ thử **bóc mã thẳng từ `khung-app.html`**, nên nó luôn thử đúng bản sẽ chạy trên robot.
Nhóm quan trọng nhất là 10 câu ngoài phạm vi: **không câu nào được lên mức "chac".**

---

## Sửa nội dung

Medinova gửi bản sửa → **không cần build lại APK nếu chỉ đổi chữ**:

```powershell
# 1. Thay file DOCX mới vào 10-project/Medinova/tu-lieu/ (giữ nguyên tên)
python dung-du-lieu.py     # DOCX -> du-lieu/noi-dung.json
python dung-app.py         # + khung-app.html -> demo/ và android assets
node tools\thu-tim-kiem.mjs
node tools\soi-man-hinh.mjs
```

`dung-du-lieu.py` có **cổng chất lượng**: thiếu bảng, lệch số dòng (16/17/4), thiếu câu hỏi
hoặc câu trả lời, id trùng → **dừng, không sinh file**. Và cảnh báo nếu câu robot đọc còn
chữ số hoặc ký hiệu `% & /` — tài liệu Medinova quy định phần robot đọc phải viết số bằng
chữ ("mười miligam", "hai đến tám độ C").

Đổi **giao diện** thì sửa `khung-app.html` rồi chạy `dung-app.py`. Đổi **thứ tự hay thời
lượng banner** thì sửa `ANH_CHO` và `GIAY_MOI_ANH` ngay đầu khối JavaScript.

Sửa xong build lại APK: `.\tools\build-apk.ps1`

---

## Bốn cái bẫy của Nova — đã tránh sẵn, đừng gỡ ra

1. **Agent SDK phải lấy từ gói offline của hãng** (`android/app/libs/sdk-0.4.7.aar`).
   Mọi bản trên JitPack ghi cứng sai tên gói dịch vụ nên `AgentCore` im lặng không làm gì —
   không lỗi, không log. App Mông Dương câm micro suốt hai tuần vì chuyện này.
2. **`businessInfo` (tham số thứ 5 của `LLMConfig`) phải là `null`, không được là `""`.**
   Chuỗi rỗng thì máy chủ trả `status=2, result=null` sau ~355 ms, không lỗi không lý do.
3. **Bốn công tắc của hãng đều mặc định SAI** với app này — `isEnableVoiceBar`,
   `isDisablePlan`, `isMicrophoneMuted`, `isEnableWakeFree`. Đặt trong `AppAgent.onCreate`.
4. **Màn Nova là 1920×1080 nhưng ở 560 dpi**, WebView chỉ cho trang khung 548×308 CSS px.
   Chữa bằng `meta viewport width=1920` + `useWideViewPort`. Bố cục xếp dọc mà không có
   `min-height` thì nút bị co về 0 và **biến mất không báo lỗi**.

Ngoài ra: **`robotservice.jar` cần Gson nhưng không đóng gói kèm** — thiếu dòng gson trong
`build.gradle.kts` thì app văng ngay lúc kết nối. Và **khai quyền micro trong Manifest là
chưa đủ**, phải `requestPermissions()` lúc chạy.

---

## Bố cục thư mục

```
su-kien-medinova/
  khung-app.html        Giao diện + bộ tra cứu. SỬA Ở ĐÂY, không sửa demo/index.html
  du-lieu/noi-dung.json Kho 37 cặp hỏi–đáp — SINH RA, đừng sửa tay
  anh-man-cho/          Ba banner Medinova (màn chờ) + NGUON.md
  bieu-cam/             Bốn clip biểu cảm H.264 (màn du hành) + NGUON.md
  dung-du-lieu.py       DOCX của hãng  -> noi-dung.json     (có cổng chất lượng)
  dung-app.py           khung + dữ liệu -> demo/ + android assets
  gia-lap-robot.js      Giả lập robot cho bản thử trên máy tính
  demo/                 index.html · thu-nghiem.html · anh-soi/  (sinh ra)
  android/              Mã Kotlin + Gradle
    app/src/main/java/vn/roboworld/medinova/
      MainApplication.kt  Agent SDK · ba lớp chặn · persona · luật gửi mô hình
      TraLoi.kt           Bộ điều phối hội thoại — ĐƯỜNG DUY NHẤT đưa nội dung thuốc ra loa
      Cau.kt              Cầu nối Web ↔ Android
      RobotHelper.kt      Bọc RobotApi/SkillApi (chỉ giọng nói, không dẫn đường)
      MainActivity.kt     WebView
  tools/
    build-apk.ps1       Build APK bằng dòng lệnh, tự trỏ JDK 17
    cai-len-robot.ps1   Cài lên robot · -LayNhatKy để kéo nhật ký về
    thu-tim-kiem.mjs         61 phép thử tra cứu — CHẠY SAU MỖI LẦN SỬA
    thu-tieng-va-du-hanh.mjs 38 luật tiếng nói & vòng du hành — CHẠY SAU MỖI LẦN SỬA
    soi-man-hinh.mjs         Chụp 21 màn hình ở đúng 1920×1080 + tự bắt lỗi bố cục
  apk/                  APK đã đóng gói
```

---

## Nhật ký câu hỏi

App ghi mỗi lượt hỏi ra thẻ nhớ để hiệu chỉnh ngưỡng và biết chi phí token:

```powershell
.\tools\cai-len-robot.ps1 -LayNhatKy
```

Mỗi dòng: giờ · mức tin cậy · id đã chọn · lỗi · câu khách hỏi · nguyên văn mô hình trả về.

> ⚠ **Riêng tư.** File này ghi lại câu khách hỏi ở một gian hàng thuốc phụ khoa. Lấy về để
> hiệu chỉnh xong thì **xoá**, đừng để tồn trên máy, và đừng gửi ra ngoài Roboworld khi
> chưa hỏi anh Trường và Medinova.

---

## Việc còn treo

- [ ] **Chưa chạy trên robot thật.** Phải kiểm: robot có đọc được tên thuốc
      *"Fluomizin"* / *"Gynoflor"* ra tiếng nghe được không — đây là hai từ tiếng Thụy Sĩ
      đưa vào bộ đọc tiếng Việt. Nếu đọc méo thì phải viết phiên âm vào cột `doc`.
- [ ] **Chế độ du hành chưa chạm bánh xe lần nào.** Ngày 27/08 đã cắm dây, cài lên robot
      và bấm tới hộp xác nhận rồi DỪNG — không cho robot chạy vì máy đang cắm cáp và có
      người đứng cạnh. Chưa thử được: tên điểm có đúng không, robot có định vị được không,
      lối đi ở triển lãm có đủ rộng cho Nova không. Buổi chạy đầu tiên phải là buổi **đo
      đạc**, có người đứng canh và rút cáp trước.
- [ ] **Chưa nghe được robot phát âm "Fluomizin" và "Gynoflor".** Máy đã đọc đúng chữ
      (log xác nhận), nhưng máy tính không nghe được tiếng ra loa. Đứng cạnh robot bấm một
      chủ đề bất kỳ ở màn Xem thông tin rồi nghe: méo thì phải viết phiên âm vào cột `doc`.
- [ ] **Kéo nhật ký về sau mỗi buổi chạy máy thật** rồi bổ sung `BI_DANH`. Lần 27/08 nhặt
      được `luôn mibin`, `torpholomin` — không ai đoán ra được mấy chuỗi đó.
- [ ] **Chốt xem có thật sự dùng du hành ở sự kiện này không.** Du hành đòi quét bản đồ cả
      khu triển lãm — mà mặt bằng triển lãm thường chỉ dựng xong sát giờ khai mạc. Nếu
      không kịp quét thì bỏ hẳn nút đó đi, app vẫn chạy đủ phần trò chuyện.
- [ ] **Chưa biết ngày và địa điểm sự kiện** — hỏi anh Trường để ghi vào `HO-SO.md`.
- [ ] **Chưa biết hình thức: thuê ngày hay nằm trong gói nào** — chưa có báo giá.
- [ ] Thử bộ nhận dạng giọng nói với **37 bí danh tên thuốc** trên máy thật, ở chỗ ồn như
      gian hàng. Nghe sai kiểu nào thì bổ sung vào `BI_DANH` trong `dung-du-lieu.py`.
- [ ] Hỏi Medinova: có muốn thêm **màn để lại số điện thoại** như app sự kiện RBW không —
      hiện app chỉ tư vấn, không thu được gì sau buổi triển lãm.
