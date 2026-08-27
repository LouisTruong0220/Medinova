# -*- coding: utf-8 -*-
"""Ghép khung-app.html + du-lieu/noi-dung.json thành demo/index.html tự chứa,
rồi rải sang chỗ Android build APK.  (App đại sứ Medinova — Fluomizin & Gynoflor)

    python dung-app.py

Vì sao phải nhúng dữ liệu vào thẳng file HTML: Chromium chặn fetch() qua giao thức
file://, nên app mở bằng cách nháy đúp sẽ không tải được file JSON rời. Nhúng vào
rồi thì nháy đúp là chạy, không cần máy chủ web.

Vì sao script tự copy sang android/app/src/main/assets/: trước đây phải copy tay,
và LẦN NÀO CŨNG QUÊN — sửa giao diện xong build APK ra vẫn là bản cũ, ngồi soi nửa
buổi không hiểu vì sao. Ảnh banner cũng đi theo đường này.

Ảnh KHÔNG nhúng base64 vào HTML: ba tấm banner cộng lại ~870 KB nhị phân, nở thành
~1,2 MB chữ, WebView phải phân tích cả file trước khi vẽ được gì — mà đây lại đúng
là thứ phải hiện ra ngay giây đầu tiên. Để rời cạnh index.html, đường dẫn tương đối
chạy giống nhau ở cả file:// trên máy tính lẫn file:///android_asset/.
"""
import io, os, re, sys, json, shutil, subprocess

# Windows mặc định cp1252 -> print tiếng Việt là lỗi charmap. Ép UTF-8 cho stdout.
try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

HERE = os.path.dirname(os.path.abspath(__file__))
KHUNG = os.path.join(HERE, "khung-app.html")
DULIEU = os.path.join(HERE, "du-lieu", "noi-dung.json")
ANH = os.path.join(HERE, "anh-man-cho")
BIEUCAM = os.path.join(HERE, "bieu-cam")
DEMO = os.path.join(HERE, "demo")
ASSETS = os.path.join(HERE, "android", "app", "src", "main", "assets")
RA = os.path.join(DEMO, "index.html")
os.makedirs(DEMO, exist_ok=True)

khung = io.open(KHUNG, encoding="utf-8").read()
data = io.open(DULIEU, encoding="utf-8").read()

MOC = "/*__DU_LIEU__*/"
if MOC not in khung:
    raise SystemExit("Không tìm thấy mốc %s trong khung-app.html" % MOC)

# ── Cổng chất lượng: ảnh khai trong mã phải có thật ──────────────────────
#
# Thiếu một tấm thì màn chờ đứng im ở tấm trước đó và KHÔNG BÁO GÌ — <img> hỏng
# chỉ để lại một ô trắng. Ở gian hàng thì đó là robot chiếu sai banner cả buổi.
i = khung.index("const ANH_CHO = [")
j = khung.index("]", i)
ten_anh = [x.strip().strip("'\"") for x in khung[i + len("const ANH_CHO = ["):j].split(",")]
ten_anh = [x for x in ten_anh if x]
thieu = [t for t in ten_anh if not os.path.isfile(os.path.join(ANH, os.path.basename(t)))]
if thieu:
    raise SystemExit(
        "Thiếu ảnh màn chờ trong anh-man-cho/:\n  " + "\n  ".join(thieu) +
        "\nSửa mảng ANH_CHO trong khung-app.html hoặc bổ sung file rồi chạy lại.")

# Tấm đầu khai cứng trong thẻ <img> để hiện ngay khung hình đầu tiên (xem chú thích
# trong khung-app.html). Hai chỗ lệch nhau thì màn chờ chiếu tấm này rồi nhảy sang
# tấm khác một cách vô nghĩa — mà không có lỗi nào để lần ra.
if ('src="%s"' % ten_anh[0]) not in khung:
    raise SystemExit(
        'Thẻ <img id="anh-a"> phải khai src="%s" cho khớp ANH_CHO[0]. '
        'Sửa trong khung-app.html rồi chạy lại.' % ten_anh[0])

# ── Cổng chất lượng: video biểu cảm ─────────────────────────────────────
#
# Clip khai trong BIEU_CAM_VUI phải có thật, và phải là H.264 KHÔNG TIẾNG.
# HEVC thì WebView robot không giải mã được: thẻ <video> nằm im, màn hình đen, và
# KHÔNG có lỗi nào được báo — máy phát trong app sẽ quay vòng bốn clip chết mà nhìn
# vẫn tưởng bình thường. Có tiếng thì tiếng đó chồng lên câu chào mừng robot đang đọc.
# Xem bieu-cam/NGUON.md.
i = khung.index("const BIEU_CAM_VUI = [")
j = khung.index("]", i)
ten_bc = [x.strip().strip("'\"") for x in
          khung[i + len("const BIEU_CAM_VUI = ["):j].split(",")]
ten_bc = [x for x in ten_bc if x]

loi_bc = []
for ten in ten_bc:
    d = os.path.join(BIEUCAM, ten + ".mp4")
    if not os.path.isfile(d):
        loi_bc.append("bieu-cam/%s.mp4 — không có file" % ten)
        continue
    try:
        v = subprocess.check_output(
            ["ffprobe", "-v", "error", "-select_streams", "v:0",
             "-show_entries", "stream=codec_name", "-of", "csv=p=0", d],
            stderr=subprocess.STDOUT).decode().strip()
        a = subprocess.check_output(
            ["ffprobe", "-v", "error", "-select_streams", "a",
             "-show_entries", "stream=codec_name", "-of", "csv=p=0", d],
            stderr=subprocess.STDOUT).decode().strip()
        if v and v != "h264":
            loi_bc.append("bieu-cam/%s.mp4: codec '%s' — WebView robot chỉ phát được h264" % (ten, v))
        if a:
            loi_bc.append("bieu-cam/%s.mp4: còn tiếng '%s' — sẽ chồng lên giọng robot" % (ten, a))
    except Exception:
        pass   # không có ffprobe thì bỏ qua, đừng chặn việc dựng app
if loi_bc:
    raise SystemExit("Video biểu cảm không dùng được:\n  " + "\n  ".join(loi_bc) +
                     "\nXem lệnh chuyển đổi trong bieu-cam/NGUON.md.")

# ── Cổng chất lượng: tên điểm bản đồ ────────────────────────────────────
#
# Tên điểm phải trùng TỪNG KÝ TỰ với điểm kỹ thuật đặt lúc quét bản đồ. Sai một
# ký tự là robot trả ERROR_DESTINATION_NOT_EXIST rồi đứng im giữa lối đi — mà lỗi
# đó chỉ hiện ra lúc chạy thật ở hiện trường, không ai thấy trước.
_d = json.loads(data)
_diem = (_d.get("du_hanh") or {}).get("diem") or []
_xau = [x["diem_ban_do"] for x in _diem
        if not re.fullmatch(r"[A-Za-z0-9]+(?: [A-Za-z0-9]+)*", x.get("diem_ban_do", ""))]
if _xau:
    raise SystemExit(
        "Tên điểm bản đồ không hợp lệ: %r\n"
        "Chỉ được dùng chữ không dấu và số, cách nhau đúng một dấu cách." % _xau)

# </script> nằm trong chuỗi JSON sẽ cắt sớm thẻ script — chèn dấu thoát
data_nhung = data.replace("</", "<\\/")
html = khung.replace(MOC, "window.DU_LIEU=" + data_nhung + ";")
with io.open(RA, "w", encoding="utf-8") as f:
    f.write(html)

# ── Bản THỬ có giả lập robot ─────────────────────────────────────────────
#
# Sinh cùng lúc với bản thường, cố ý. Bản demo trần không có đối tượng CAU nên nút
# micro tự ẩn và câu hỏi đi đường trả lời tại chỗ — tức là ba thứ quan trọng nhất
# (nút mic, khung nguyên văn có gạch màu, đường TraLoi bên Kotlin) không thử được
# trên máy tính. Bản này nhét gia-lap-robot.js vào để dựng lại CAU và đúng trình tự
# của TraLoi.kt.
#
# Nhét NGAY SAU khối dữ liệu, TRƯỚC mã chính: app kiểm coMicRobot() ngay lúc dựng
# màn hình, giả lập tới muộn thì nút vẫn ẩn.
#
# ⚠ Bản thử KHÔNG rải sang android assets. APK phải là mã thật, không mang giả lập.
GIALAP = os.path.join(HERE, "gia-lap-robot.js")
RA_THU = os.path.join(DEMO, "thu-nghiem.html")
if os.path.isfile(GIALAP):
    gl = io.open(GIALAP, encoding="utf-8").read()
    html_thu = html.replace(
        "</script>\n<script>\n'use strict';",
        "</script>\n<script>\n" + gl + "\n</script>\n<script>\n'use strict';", 1)
    if html_thu == html:
        raise SystemExit("Không tìm thấy chỗ chèn giả lập — khung-app.html đã đổi cấu trúc?")
    html_thu = html_thu.replace("<title>", "<title>[BẢN THỬ] ", 1)
    with io.open(RA_THU, "w", encoding="utf-8") as f:
        f.write(html_thu)
else:
    RA_THU = None


def rai_anh(dich):
    """Copy ảnh banner sang một chỗ, ghi đè từng file một.

    Không dùng shutil.rmtree rồi copy lại: theo quy tắc 2 của workspace, không xoá
    hàng loạt."""
    if not os.path.isdir(ANH):
        return 0
    os.makedirs(dich, exist_ok=True)
    n = 0
    for ten in sorted(os.listdir(ANH)):
        nguon = os.path.join(ANH, ten)
        if not os.path.isfile(nguon) or ten.lower().endswith(".md"):
            continue
        shutil.copy2(nguon, os.path.join(dich, ten))
        n += 1
    return n


def rai_bieu_cam(dich):
    """Copy video biểu cảm sang một chỗ, ghi đè từng file một.

    Video KHÔNG nhúng base64 vào HTML: 1,5 MB nhị phân nở thành ~2 MB chữ và WebView
    phải phân tích cả file trước khi vẽ được gì. Để rời cạnh index.html thì đường dẫn
    tương đối chạy giống nhau ở cả file:// trên máy tính lẫn file:///android_asset/."""
    if not os.path.isdir(BIEUCAM):
        return 0
    os.makedirs(dich, exist_ok=True)
    n = 0
    for ten in sorted(os.listdir(BIEUCAM)):
        nguon = os.path.join(BIEUCAM, ten)
        if not os.path.isfile(nguon) or ten.lower().endswith(".md"):
            continue
        shutil.copy2(nguon, os.path.join(dich, ten))
        n += 1
    return n


so_anh = rai_anh(os.path.join(DEMO, "anh"))
so_bc = rai_bieu_cam(os.path.join(DEMO, "bieu-cam"))
d = json.loads(data)

print("→ %s" % RA)
print("   %.2f MB · %d cặp hỏi–đáp · %d ảnh màn chờ (%d tấm đang chiếu)"
      % (os.path.getsize(RA) / 1024 / 1024, len(d["hoi_dap"]), so_anh, len(ten_anh)))
print("   %d video biểu cảm (%d clip dùng ở màn du hành) · %d điểm du hành"
      % (so_bc, len(ten_bc), len(_diem)))
print("   Mở bằng cách nháy đúp file, hoặc: start %s" % RA)
if RA_THU:
    print("→ %s" % RA_THU)
    print("   BẢN THỬ — có giả lập robot: hiện nút micro, đi đúng đường của TraLoi.kt.")

# ── Rải sang assets của Android để build APK ──
if os.path.isdir(ASSETS):
    shutil.copy2(RA, os.path.join(ASSETS, "index.html"))
    rai_anh(os.path.join(ASSETS, "anh"))
    rai_bieu_cam(os.path.join(ASSETS, "bieu-cam"))
    print("→ %s  (index.html + anh/ + bieu-cam/)" % ASSETS)
else:
    print("! Không thấy %s — bỏ qua bước chép sang Android" % ASSETS)
