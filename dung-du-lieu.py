# -*- coding: utf-8 -*-
"""Bóc file DOCX của Medinova thành du-lieu/noi-dung.json — nguồn sự thật duy nhất của app.

    python dung-du-lieu.py

Vì sao PHẢI đi qua script chứ không gõ tay 37 cặp hỏi–đáp vào JSON:
đây là nội dung THUỐC. Một chữ chép sai là robot đọc sai liều trước mặt khách và
trước mặt trình dược viên. Script đọc thẳng từ file hãng gửi, nên bản JSON luôn
truy ngược được về đúng ô trong bảng — và Medinova gửi bản sửa thì chạy lại một
lệnh, không phải dò từng dòng.

Nguồn: 10-project/Medinova/tu-lieu/huong-dan-noi-dung-robot-gynoflor-fluomizin.docx

CỔNG CHẤT LƯỢNG — script DỪNG, không sinh file, nếu:
  · thiếu một trong ba bảng hỏi–đáp, hoặc số dòng lệch so với bản đã đọc (16/17/4)
  · một cặp hỏi–đáp thiếu câu hỏi chính hoặc thiếu câu trả lời
  · id trùng nhau
Và CẢNH BÁO (vẫn sinh file) nếu câu robot đọc còn chữ số hoặc ký hiệu % / & — tài
liệu Medinova quy định phần robot đọc phải viết số bằng chữ. Cảnh báo chứ không
chặn: có thể hãng cố ý, nhưng phải có người nhìn thấy.
"""
import io, os, re, sys, json, zipfile
import xml.etree.ElementTree as ET

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass

W = "{http://schemas.openxmlformats.org/wordprocessingml/2006/main}"
HERE = os.path.dirname(os.path.abspath(__file__))
GOC = os.path.abspath(os.path.join(HERE, "..", ".."))
DOCX = os.path.join(GOC, "10-project", "Medinova", "tu-lieu",
                    "huong-dan-noi-dung-robot-gynoflor-fluomizin.docx")
RA = os.path.join(HERE, "du-lieu", "noi-dung.json")

CAP_NHAT = "27/08/2026"


# ══════════════════════ Đọc DOCX ══════════════════════

def doc_o(tc):
    """Nội dung một ô — mỗi đoạn một dòng, bỏ đoạn rỗng."""
    ra = []
    for p in tc.findall(W + "p"):
        t = "".join(n.text or "" for n in p.iter(W + "t")).strip()
        if t:
            ra.append(t)
    return ra


def doc_bang(tbl):
    return [[doc_o(tc) for tc in tr.findall(W + "tc")] for tr in tbl.findall(W + "tr")]


def tach_cach_hoi(s):
    """Ô "Các cách hỏi khác" là MỘT đoạn duy nhất, các biến thể dính liền nhau:

        'Fluomizin dùng để làm gì?Fluomizin là viên gì?Fluomizin có hoạt chất gì?'

    Word không giữ ngắt dòng ở đây nên phải cắt sau mỗi dấu hỏi. Cắt tại chỗ dấu '?'
    đứng ngay trước một ký tự không phải khoảng trắng — đúng chỗ hai câu dính nhau,
    và không đụng vào dấu hỏi cuối câu cuối cùng.
    """
    ra = []
    for dong in s:
        for m in re.split(r"(?<=\?)(?=\S)", dong):
            m = m.strip()
            if m:
                ra.append(m)
    return ra


if not os.path.isfile(DOCX):
    raise SystemExit("Không thấy file nguồn:\n  %s" % DOCX)

z = zipfile.ZipFile(DOCX)
body = ET.fromstring(z.read("word/document.xml")).find(W + "body")
bangs = [doc_bang(c) for c in body if c.tag == W + "tbl"]

# Mấy bảng đầu là khung trình bày của Word (lời chào, giới thiệu, lời kết), mỗi bảng
# một ô. Ba bảng hỏi–đáp nhận ra bằng hàng tiêu đề có đúng bốn cột 'STT …'.
def la_bang_hoi_dap(b):
    return len(b) > 1 and len(b[0]) == 4 and b[0][0] and b[0][0][0].strip().upper() == "STT"


bang_qa = [b for b in bangs if la_bang_hoi_dap(b)]
if len(bang_qa) != 3:
    raise SystemExit("Chờ 3 bảng hỏi–đáp, đọc được %d. File nguồn đã đổi cấu trúc?" % len(bang_qa))

# Thứ tự trong tài liệu: III. Fluomizin · IV. Gynoflor · V. Câu hỏi chung
NHOM = [("fluomizin", "F", 16), ("gynoflor", "G", 17), ("chung", "C", 4)]

hoi_dap = []
for (sp, tien_to, so_cho), bang in zip(NHOM, bang_qa):
    hang = bang[1:]
    if len(hang) != so_cho:
        raise SystemExit(
            "Bảng %s: chờ %d dòng, đọc được %d. Medinova đã sửa tài liệu — "
            "kiểm lại rồi cập nhật con số trong biến NHOM." % (sp, so_cho, len(hang)))
    for h in hang:
        if len(h) < 4:
            raise SystemExit("Bảng %s có dòng thiếu cột: %r" % (sp, h))
        stt, hoi, khac, doc = h[0], h[1], h[2], h[3]
        hoi_c = " ".join(hoi).strip()
        doc_c = " ".join(doc).strip()
        if not hoi_c or not doc_c:
            raise SystemExit("Bảng %s dòng %s thiếu câu hỏi hoặc câu trả lời." % (sp, stt))
        hoi_dap.append({
            "id": tien_to + (stt[0].strip() if stt else "?"),
            "sp": sp,
            "hoi": hoi_c,
            "khac": tach_cach_hoi(khac),
            "doc": doc_c,
        })

ids = [x["id"] for x in hoi_dap]
if len(set(ids)) != len(ids):
    raise SystemExit("Có id trùng nhau: %r" % [i for i in ids if ids.count(i) > 1])


# ══════════════════════ Mấy khối văn xuôi ══════════════════════
#
# Lấy theo TIÊU ĐỀ trong bảng một ô, không lấy theo thứ tự bảng — hãng chèn thêm
# một bảng là lệch hết.

def tim_khoi(nhan):
    for b in bangs:
        if len(b) == 2 and len(b[0]) == 1 and b[0][0] and nhan in b[0][0][0]:
            return " ".join(b[1][0]).strip()
    return ""


def tim_du_phong():
    for b in bangs:
        for tr in b:
            for o in tr:
                for d in o:
                    if "Câu trả lời dự phòng" in d:
                        m = re.search(r"[“\"](.+)[”\"]", d)
                        if m:
                            return m.group(1).strip()
    return ""


loi_chao = tim_khoi("Lời chào chung")
gt_flu = tim_khoi("Giới thiệu nhanh Fluomizin")
gt_gyn = tim_khoi("Giới thiệu nhanh Gynoflor")
loi_ket = tim_khoi("Lời kết")
du_phong = tim_du_phong()

for ten, giatri in [("lời chào", loi_chao), ("giới thiệu Fluomizin", gt_flu),
                    ("giới thiệu Gynoflor", gt_gyn), ("lời kết", loi_ket),
                    ("câu dự phòng", du_phong)]:
    if not giatri:
        raise SystemExit("Không bóc được %s trong file DOCX." % ten)


# ══════════════════════ Thứ app tự thêm, không có trong DOCX ══════════════════════
#
# Ba khối dưới đây KHÔNG phải nội dung thuốc — chúng chỉ giúp robot NHẬN RA khách
# đang hỏi gì. Không khối nào đẻ ra câu trả lời mới: câu robot đọc luôn lấy nguyên
# văn từ cột "Câu trả lời robot đọc" ở trên.

# Tên thuốc qua tai máy nghe ra đủ kiểu. Đây là danh sách thu được từ cách người
# Việt đọc hai cái tên này; thiếu một biến thể là cả câu hỏi trượt sang "không biết".
BI_DANH = {
    "fluomizin": [
        "fluomizin", "fluomizine", "fluomizin", "fluo mizin", "flo mizin", "flu mizin",
        "phờ luô mi zin", "phlu o mi zin", "flu o mi zin", "fluomi zin", "fluomizinne",
        "phlomizin", "flomizin", "flumizin", "phlumizin", "fluomixin", "fluomidin",
        "luomizin", "lu mi zin", "phu lu mi zin",
    ],
    "gynoflor": [
        "gynoflor", "gyno flor", "gynoflo", "ginoflor", "gi no flo", "gi nô lo",
        "dinoflor", "zinoflor", "ginophlo", "ghi nô pho lo", "gynophlor", "ginofor",
        "gynofor", "kinoflor", "ji no flo", "gynoflour", "gynoplor",
    ],
}

# ── BÍ DANH ĐO ĐƯỢC TRÊN MÁY THẬT ────────────────────────────────────────
#
# Mấy chuỗi dưới đây KHÔNG phải đoán. Chúng là thứ bộ nhận dạng giọng nói của hãng
# thật sự trả về khi người ta nói "Fluomizin" trước mặt robot, lấy từ nhật ký
# /sdcard/Android/data/vn.roboworld.medinova/files/nhat-ky/ ngày 27/08/2026.
#
# Nhìn "Luôn mibin" hay "Torpholomin" thì không ai nghĩ ra được bằng cách ngồi đoán
# — máy nghe tiếng Thụy Sĩ bằng bộ tiếng Việt nên nó nắn về những âm tiết có nghĩa
# trong tiếng Việt. Mỗi lần chạy máy thật xong PHẢI kéo nhật ký về và bổ sung vào
# đây, không thì đúng câu hỏi phổ biến nhất ("thuốc này là thuốc gì") lại trượt.
BI_DANH["fluomizin"] += [
    "luon mibin", "luôn mibin", "luon mi bin", "torpholomin", "tor pho lo min",
    "thophlomin", "to pho lo min", "phu lo mi din", "lu o mi bin", "luomibin",
]
BI_DANH["gynoflor"] += [
    "di no flo", "gi no pho", "chi no flo", "ghi no flo",
]

# ── CÂU XÃ GIAO — chữ của APP, KHÔNG phải nội dung thuốc ─────────────────
#
# Vì sao phải có: đo trên máy thật 27/08/2026, khách nói "Xin chào." thì robot đáp
# *"Tài liệu hiện có chưa cung cấp thông tin này. Xin Quý khách trao đổi thêm với
# bác sĩ, dược sĩ…"* — vì bộ tra cứu không tìm được ứng viên nào nên rơi thẳng vào
# câu dự phòng. Chào một câu mà bị đáp như thế thì khách bỏ đi ngay.
#
# ⚠ TUYỆT ĐỐI không có chữ nào về thuốc trong khối này. Đây là phần "giao tiếp",
#   nó chỉ được chào, cảm ơn, và mời khách hỏi tiếp. Script có cổng kiểm bên dưới.
#
# Chặn bằng MÃ chứ không hỏi mô hình: nhanh hơn, rẻ hơn, và không có đường nào để
# mô hình chen nội dung thuốc vào một câu chào.
XA_GIAO = [
    {
        "ten": "chao-hoi",
        "tu": ["xin chao", "chao em", "chao ban", "chao robot", "hello", "helo", "hi ban",
               "alo", "chao buoi sang", "chao buoi chieu"],
        "dap": "Em xin chào Quý khách. Em là đại sứ Medinova đến từ Thụy Sĩ. "
               "Quý khách muốn tìm hiểu sản phẩm nào ạ?",
    },
    {
        "ten": "hoi-robot-la-ai",
        "tu": ["ban la ai", "em la ai", "ten gi", "ten la gi", "ban ten", "em ten",
               "robot gi", "ai lam ra ban", "ban cua hang nao"],
        "dap": "Dạ, em là robot lễ tân của Medinova Switzerland. Em giới thiệu hai sản "
               "phẩm Fluomizin và Gynoflor theo đúng tài liệu thông tin thuốc ạ.",
    },
    {
        "ten": "cam-on",
        "tu": ["cam on", "cam on em", "cam on ban", "thank", "tot lam", "gioi qua",
               "hay qua", "de thuong"],
        "dap": "Dạ không có gì ạ. Quý khách cần hỏi gì thêm cứ nói với em.",
    },
    {
        "ten": "tam-biet",
        "tu": ["tam biet", "chao tam biet", "bye", "em di day", "toi di day", "di nhe"],
        "dap": "Em cảm ơn Quý khách đã ghé gian hàng Medinova. Kính chúc Quý khách "
               "nhiều sức khỏe ạ.",
    },
    {
        "ten": "khong-nghe-ro",
        "tu": ["noi lai", "nhac lai", "doc lai", "khong nghe ro", "noi to hon",
               "nghe khong ro"],
        "dap": "Dạ, Quý khách chạm vào câu hỏi trên màn hình thì em đọc lại ạ.",
    },
]

# Cổng kiểm: câu xã giao chạm vào nội dung thuốc là DỪNG. Cho phép đúng hai tên sản
# phẩm (để mời khách), cấm mọi từ về liều lượng, hoạt chất, chỉ định.
TU_CAM_XA_GIAO = re.compile(
    r"\d|miligam|\bmg\b|liều|lieu|viên|vien|đặt|chỉ định|chi dinh|chống chỉ định|"
    r"tác dụng|tac dung|bảo quản|bao quan|dequalinium|lactobacillus|estriol|"
    r"candida|âm đạo|am dao|thai kỳ|thai ky|cho con bú", re.IGNORECASE)
for x in XA_GIAO:
    if TU_CAM_XA_GIAO.search(x["dap"]):
        raise SystemExit(
            "Câu xã giao '%s' chạm vào nội dung thuốc — không được phép.\n  %s"
            % (x["ten"], x["dap"]))

# Nút bấm nhanh ở màn trò chuyện. Chọn tay theo câu khách hay hỏi ở gian hàng, KHÔNG
# lấy máy móc năm câu đầu bảng — hai câu đầu mỗi bảng đều là "thuốc gì / thành phần",
# bày cả hai lên là chiếm chỗ mà không thêm thông tin.
GOI_Y = {
    "fluomizin": ["F1", "F4", "F5", "F9", "F15"],
    "gynoflor": ["G1", "G7", "G11", "G16", "G4"],
    "chung": ["C1", "C2"],
}
co = set(ids)
for nhom, ds in GOI_Y.items():
    thieu = [i for i in ds if i not in co]
    if thieu:
        raise SystemExit("Gợi ý nhóm %s trỏ tới id không có: %r" % (nhom, thieu))

# ── CHẾ ĐỘ DU HÀNH ────────────────────────────────────────────────────────
#
# Robot rời gian hàng, đi vòng tròn không dừng qua năm điểm, vừa đi vừa đọc câu
# chào mừng. Đây là chế độ CHỈ CÓ APP NÓI: micro đóng, AI của hãng không được mở
# miệng. Robot đang đi giữa lối đi đông người, bắt lời người qua đường rồi trả lời
# chen vào giữa câu chào là hỏng cả mạch.
#
# ⚠ TÊN ĐIỂM phải trùng TỪNG KÝ TỰ với tên kỹ thuật đặt lúc quét bản đồ: không dấu
#   tiếng Việt, đúng hoa/thường, đúng một dấu cách. Sai một ký tự là robot trả
#   ERROR_DESTINATION_NOT_EXIST rồi đứng im. Anh Trường chốt "Diem 1".."Diem 5".
#   Trường `ten` chỉ để hiện lên màn hình, sửa thoải mái.
DU_HANH_DIEM = [
    {"ten": "Điểm 1", "diem_ban_do": "Diem 1"},
    {"ten": "Điểm 2", "diem_ban_do": "Diem 2"},
    {"ten": "Điểm 3", "diem_ban_do": "Diem 3"},
    {"ten": "Điểm 4", "diem_ban_do": "Diem 4"},
    {"ten": "Điểm 5", "diem_ban_do": "Diem 5"},
]

# ⚠ VIẾT SỐ BẰNG CHỮ, theo đúng nguyên tắc mục I của Medinova. Mấy câu này đi thẳng
#   ra loa, không qua bộ tra cứu nào.
#
# ⚠ KHÔNG nhắc liều lượng, hoạt chất, chỉ định trong mấy câu chào dọc đường. Người
#   nghe đang đi ngang, nghe được nửa câu — đó là cách tệ nhất để phát thông tin
#   thuốc. Câu chào chỉ mời khách ghé gian hàng; nội dung thuốc để dành cho màn
#   Trò chuyện, nơi khách đứng lại và app đọc nguyên văn từ tài liệu.
DU_HANH_CAU_CHAO = [
    "Xin kính chào Quý khách. Em là đại sứ Medinova đến từ Thụy Sĩ. "
    "Medinova xin nhiệt liệt chào mừng Quý khách đã đến với sự kiện hôm nay.",

    "Kính chào Quý khách. Rất hân hạnh được đồng hành cùng Quý khách. "
    "Mời Quý khách ghé thăm gian hàng Medinova để tìm hiểu thêm ạ.",

    "Xin chào Quý khách. Em là robot lễ tân của Medinova Switzerland. "
    "Chúc Quý khách một ngày làm việc thật nhiều kết nối.",

    "Kính chào Quý khách. Chào mừng Quý khách đến với gian hàng Medinova. "
    "Em có thể giới thiệu về Fluomizin và Gynoflor khi Quý khách ghé qua ạ.",

    "Xin kính chào Quý khách. Cảm ơn Quý khách đã quan tâm tới Medinova. "
    "Mời Quý khách chạm vào màn hình của em bất cứ lúc nào để trò chuyện.",
]

# Câu đọc khi robot dừng nghỉ ở mỗi điểm, trước khi đi tiếp.
DU_HANH_CAU_DIEM = (
    "Mời Quý khách ghé gian hàng Medinova. Em xin phép đi tiếp một vòng nữa ạ."
)

if len(DU_HANH_CAU_CHAO) < len(DU_HANH_DIEM):
    raise SystemExit(
        "Có %d điểm du hành mà chỉ %d câu chào — robot sẽ lặp lại câu ngay trong "
        "một vòng. Viết đủ mỗi điểm một câu." % (len(DU_HANH_DIEM), len(DU_HANH_CAU_CHAO)))

CHU_SO_TAM = re.compile(r"\d")
for c in DU_HANH_CAU_CHAO + [DU_HANH_CAU_DIEM]:
    if CHU_SO_TAM.search(c):
        raise SystemExit("Câu chào du hành còn CHỮ SỐ, robot sẽ đọc sai: %r" % c)

du_lieu = {
    "su_kien": "Sự kiện Medinova",
    "khach_hang": "Medinova Switzerland",
    "gioi_thieu_robot": "Đại sứ Medinova",
    "cap_nhat": CAP_NHAT,
    "nguon": "Hướng dẫn nội dung giao tiếp robot lễ tân Gynoflor và Fluomizin — Medinova gửi 21/08/2026",
    "loi_chao": loi_chao,
    "loi_ket": loi_ket,
    "du_phong": du_phong,
    # Ba mục cho màn "Xem thông tin". Mục "chung" KHÔNG phải chữ tự nghĩ ra: nó là
    # câu trả lời NGUYÊN VĂN của C1 ("Fluomizin và Gynoflor khác nhau thế nào?") —
    # tài liệu Medinova không có đoạn giới thiệu riêng cho phần so sánh, mà app thì
    # không được tự viết một câu nào về thuốc.
    "gioi_thieu": [
        {"sp": "fluomizin", "ten": "Fluomizin®", "doc": gt_flu},
        {"sp": "gynoflor", "ten": "Gynoflor®", "doc": gt_gyn},
        {"sp": "chung", "ten": "So sánh hai sản phẩm",
         "doc": next(x["doc"] for x in hoi_dap if x["id"] == "C1")},
    ],
    "xa_giao": XA_GIAO,
    "bi_danh": BI_DANH,
    "goi_y": GOI_Y,
    "du_hanh": {
        "diem": DU_HANH_DIEM,
        "cau_chao": DU_HANH_CAU_CHAO,
        "cau_diem": DU_HANH_CAU_DIEM,
    },
    "hoi_dap": hoi_dap,
}

os.makedirs(os.path.dirname(RA), exist_ok=True)
with io.open(RA, "w", encoding="utf-8") as f:
    json.dump(du_lieu, f, ensure_ascii=False, indent=1)

# ══════════════════════ Cảnh báo (không chặn) ══════════════════════
CHU_SO = re.compile(r"\d")
KY_HIEU = re.compile(r"[%&/]")
canh_bao = []
for x in hoi_dap:
    if CHU_SO.search(x["doc"]):
        canh_bao.append("%s còn CHỮ SỐ trong câu robot đọc" % x["id"])
    if KY_HIEU.search(x["doc"]):
        canh_bao.append("%s còn ký hiệu %% & hoặc /" % x["id"])
    if not x["khac"]:
        canh_bao.append("%s không có cách hỏi khác nào — dễ trượt khi khách hỏi vòng" % x["id"])

print("→ %s" % RA)
print("   %d cặp hỏi–đáp: %d Fluomizin · %d Gynoflor · %d câu chung"
      % (len(hoi_dap),
         sum(1 for x in hoi_dap if x["sp"] == "fluomizin"),
         sum(1 for x in hoi_dap if x["sp"] == "gynoflor"),
         sum(1 for x in hoi_dap if x["sp"] == "chung")))
print("   %d cách hỏi khác · %d bí danh tên thuốc"
      % (sum(len(x["khac"]) for x in hoi_dap), sum(len(v) for v in BI_DANH.values())))
if canh_bao:
    print("\n!  %d điểm cần người nhìn lại:" % len(canh_bao))
    for c in canh_bao:
        print("   - %s" % c)
else:
    print("   Không có cảnh báo.")
