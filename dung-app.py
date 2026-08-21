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
import io, os, sys, json, shutil

# Windows mặc định cp1252 -> print tiếng Việt là lỗi charmap. Ép UTF-8 cho stdout.
try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

HERE = os.path.dirname(os.path.abspath(__file__))
KHUNG = os.path.join(HERE, "khung-app.html")
DULIEU = os.path.join(HERE, "du-lieu", "noi-dung.json")
ANH = os.path.join(HERE, "anh-man-cho")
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


so_anh = rai_anh(os.path.join(DEMO, "anh"))
d = json.loads(data)

print("→ %s" % RA)
print("   %.2f MB · %d cặp hỏi–đáp · %d ảnh màn chờ (%d tấm đang chiếu)"
      % (os.path.getsize(RA) / 1024 / 1024, len(d["hoi_dap"]), so_anh, len(ten_anh)))
print("   Mở bằng cách nháy đúp file, hoặc: start %s" % RA)
if RA_THU:
    print("→ %s" % RA_THU)
    print("   BẢN THỬ — có giả lập robot: hiện nút micro, đi đúng đường của TraLoi.kt.")

# ── Rải sang assets của Android để build APK ──
if os.path.isdir(ASSETS):
    shutil.copy2(RA, os.path.join(ASSETS, "index.html"))
    rai_anh(os.path.join(ASSETS, "anh"))
    print("→ %s  (index.html + anh/)" % ASSETS)
else:
    print("! Không thấy %s — bỏ qua bước chép sang Android" % ASSETS)
