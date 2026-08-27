/**
 * GIẢ LẬP ROBOT — chỉ có trong demo/thu-nghiem.html, KHÔNG bao giờ nằm trong APK.
 *
 * Dựng lại đối tượng `CAU` của Cau.kt và trình tự xử lý của TraLoi.kt, để thử được
 * trên máy tính đúng cái luồng sẽ chạy trên robot:
 *
 *   · nút micro hiện ra (app chỉ hiện nút khi thongTinAI() báo agentSanSang)
 *   · câu hỏi đi qua CAU.hoiRobot chứ không đi đường trả lời tại chỗ
 *   · câu trả lời hiện bằng window.hienMuc — khung có gạch màu và dòng
 *     "Theo tài liệu thông tin thuốc của Medinova"
 *   · ba lớp chặn chạy TRƯỚC bộ tra cứu, đúng thứ tự
 *
 * Điểm KHÁC bản thật, và là điểm phải nhớ khi nghiệm thu: ở đây KHÔNG có mô hình
 * ngôn ngữ. Trên robot, mức "chưa chắc" được mô hình chọn giúp trong danh sách ứng
 * viên; ở đây robot chỉ hỏi lại. Nghĩa là bản thử này BI QUAN HƠN bản thật — câu
 * nào chạy được ở đây thì trên robot cũng chạy, không có chiều ngược lại.
 *
 * ⚠ Ba biểu thức chặn nằm ở HAI nơi: MainApplication.kt (bản thật) và khối
 *   "BAT DAU CHAN" trong khung-app.html (bản này dùng lại). Sửa một bên phải sửa
 *   cả hai — file này cố ý KHÔNG chép lại chúng lần thứ ba.
 */
(function () {
  'use strict';

  var micMo = false;
  /* Khách đang ở màn hội thoại nào — chép đúng enum ManHoiThoai bên MainApplication.kt.
     MỘT trạng thái ba giá trị chứ không phải hai cờ song song: hai cờ thì có trạng thái
     "cả hai cùng bật" vô nghĩa. */
  var man = 'ngoai';           /* 'ngoai' | 'medinova' */
  var nhanCauTraLoi = false;   /* còn chờ câu trả lời cho lượt hỏi này không — xem boCauDangCho */
  var dangNoi = null;
  var henDi = null;

  function noi(t) {
    dangNoi = t;
    try {
      if (window.speechSynthesis) {
        var u = new SpeechSynthesisUtterance(t);
        u.lang = 'vi-VN';
        u.rate = 0.98;
        u.onend = function () { if (window.robotDocXong) window.robotDocXong(); };
        u.onerror = u.onend;
        speechSynthesis.cancel();
        speechSynthesis.speak(u);
      }
    } catch (e) { /* trình duyệt không có giọng tiếng Việt — không sao, chỉ thử giao diện */ }
  }

  window.CAU = {

    /* ── Giọng nói ── */
    doc: function (t) { if (t) noi(t); },
    dungDoc: function () {
      try { if (window.speechSynthesis) speechSynthesis.cancel(); } catch (e) {}
      if (window.robotDocXong) window.robotDocXong();
    },

    /* ── Micro & ranh giới chế độ Giao tiếp AI ──
       Trên máy thật `vaoAI` đánh thức mô hình, `roiAI` hạ cờ cho phép mở miệng, tắt
       mic và cắt cả hai đường phát tiếng. Ở đây chỉ cần dựng lại đủ để bộ thử
       tools/thu-tieng-va-du-hanh.mjs ĐẾM ĐƯỢC hai lệnh đó — lỗi nhóm này không hiện
       ra trong ảnh chụp màn hình, chỉ đếm lệnh mới thấy. */
    vaoAI: function () { man = 'medinova'; nhanCauTraLoi = false; },

    roiAI: function () {
      man = 'ngoai'; nhanCauTraLoi = false; micMo = false;
      try { if (window.speechSynthesis) speechSynthesis.cancel(); } catch (e) {}
    },
    /* Bấm "Kết thúc": thôi chờ câu trả lời NGAY, nhưng không cắt tiếng — app còn đọc
       nốt lời kết. Trên máy thật khoảng đó dài 8 giây, đủ để câu của mô hình về kịp. */
    boCauDangCho: function () { nhanCauTraLoi = false; },
    choPhepNoi: function () { return man !== 'ngoai' && nhanCauTraLoi; },

    batMic: function () { micMo = true; },
    tatMic: function () { micMo = false; },
    micDangMo: function () { return micMo; },

    /* ── Tự kiểm ──
       agentSanSang: true để nút micro hiện ra trong bản thử. Trên máy thật cờ này
       chỉ bật sau khi mô hình trả về status=1 thật. */
    thongTinAI: function () {
      return JSON.stringify({
        appId: 'app_814062e488ba410f9f56256fa5c6fb55',
        coAgent: true, agentSanSang: true, micDangMo: micMo,
        robot: 'gia lap tren may tinh'
      });
    },
    lyDoChuaSanSang: function () { return ''; },
    thuLLM: function (c) {
      if (window.hienCauCuaApp)
        window.hienCauCuaApp('[chẩn đoán] Bản thử trên máy tính không gọi mô hình. Câu hỏi: ' + c);
    },

    /* ── Ngữ cảnh ── */
    xoaNguCanh: function () { dangNoi = null; },
    moTaManHinh: function (m) { console.log('[giả lập] mô tả màn hình:', m); },

    /* ── Chế độ du hành ──
       Giả bộ robot đi mất 2,5 giây mỗi chặng, để thử được trọn vòng năm điểm trên
       máy tính. Điểm KHÁC bản thật: ở đây không có lỗi bản đồ nào cả. Trên robot,
       tên điểm sai một ký tự là ERROR_DESTINATION_NOT_EXIST — chuyện đó chỉ lộ ra
       khi chạy thật, nên đừng coi bản thử này là đã nghiệm thu phần đi lại. */
    diToiDiem: function (ten) {
        console.log('[giả lập] đi tới điểm:', ten);
        if (window.baoDiChuyen) window.baoDiChuyen('bat-dau', '');
        clearTimeout(henDi);
        henDi = setTimeout(function () {
            if (window.baoDiChuyen) window.baoDiChuyen('toi-noi', '');
        }, 2500);
    },
    dungDiChuyen: function () {
        clearTimeout(henDi);
        if (window.baoDiChuyen) window.baoDiChuyen('da-dung', '');
    },
    kiemTraBanDo: function () {
        if (window.baoTinhTrangBanDo)
            window.baoTinhTrangBanDo(JSON.stringify({
                daDinhVi: true,
                danhSachDiem: '(giả lập) Diem 1, Diem 2, Diem 3, Diem 4, Diem 5'
            }));
    },

    /* ── ĐƯỜNG CHÍNH: chép đúng trình tự TraLoi.xuLy() ── */
    hoiRobot: function (cau) {
      if (man !== 'medinova') return;   /* chép theo chốt cửa vào của TraLoi.hoi */
      nhanCauTraLoi = true;             /* mở cửa nhận câu trả lời cho ĐÚNG lượt này */
      setTimeout(function () { xuLy(String(cau || '').trim()); }, 300);
    }
  };

  function duPhong() {
    var c = window.layCauDoc ? window.layCauDoc('DU_PHONG') : '';
    if (!c) c = 'Tài liệu hiện có chưa cung cấp thông tin này. Xin Quý khách trao đổi ' +
                'thêm với bác sĩ, dược sĩ hoặc nhân sự phụ trách tại gian hàng.';
    if (window.hienCauCuaApp) window.hienCauCuaApp(c);
    noi(c);
  }

  function docMuc(id, cauDan) {
    var noiDung = window.layCauDoc ? window.layCauDoc(id) : '';
    if (!noiDung) { duPhong(); return; }
    if (window.hienMuc) window.hienMuc(id, cauDan || '');
    noi((cauDan ? cauDan + ' ' : '') + noiDung);
  }

  function xuLy(cau) {
    if (cau.length < 2) return;

    /* ⚠ Chốt "chỉ nói trong đúng chế độ đó", chép theo TraLoi.hoi + docCauTraLoi.
       Câu hỏi tới đây SAU 300 ms (trên robot là vài giây chờ mô hình) — khách có thể
       đã bấm "Kết thúc" trong khoảng đó. Không có dòng này thì bản thử trên máy tính
       KHÔNG lộ ra được lỗi "robot đọc chuyện thuốc trên màn chờ". */
    if (man !== 'medinova' || !nhanCauTraLoi) {
      console.log('[giả lập] không còn ở lượt hỏi này — bỏ câu:', cau);
      return;
    }

    // ── Lớp 1–3: chặn bằng mã. Dùng lại đúng biểu thức trong khung-app.html.
    var chan = window.chanNoiBo ? window.chanNoiBo(cau) : null;
    if (chan) {
      // Lớp "xin ý kiến y tế" trả về nguyên văn câu C3 — hiện nó trong khung nguyên văn
      var c3 = window.layCauDoc ? window.layCauDoc('C3') : '';
      if (c3 && chan === c3) docMuc('C3', '');
      else { if (window.hienCauCuaApp) window.hienCauCuaApp(chan); noi(chan); }
      return;
    }

    // ── Lớp 4: tra kho, lấy cả mức tin cậy — cùng một hàm với bản chạy trên robot
    var r;
    try { r = JSON.parse(window.tomTatChoAI(cau)); }
    catch (e) { duPhong(); return; }

    // ── Lớp 5: chắc thì đọc thẳng, không cần mô hình
    if (r.muc === 'chac' && r.ung_vien.length) { docMuc(r.ung_vien[0].id, ''); return; }

    // ── Lớp 6: trên robot chỗ này là mô hình chọn giúp. Máy tính không có mô hình,
    //           nên hỏi lại — TUYỆT ĐỐI không đọc bừa ứng viên đầu bảng.
    if (r.ung_vien.length) {
      var ds = r.ung_vien.slice(0, 3).map(function (x) { return '"' + x.hoi + '"'; });
      var c = 'Xin lỗi, em chưa chắc ý của Quý khách. Có phải Quý khách muốn hỏi: ' +
              ds.join(' hay ') + ' không ạ?';
      if (window.hienCauCuaApp) window.hienCauCuaApp(c);
      noi(c);
      return;
    }
    duPhong();
  }
})();
