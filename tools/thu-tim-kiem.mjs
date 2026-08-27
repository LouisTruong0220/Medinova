/**
 * Bộ thử tầng tra cứu của app Medinova.
 *
 *     node tools/thu-tim-kiem.mjs
 *     node tools/thu-tim-kiem.mjs -v      (in cả điểm số từng ứng viên)
 *
 * Vì sao phải có file này, và vì sao nó bóc mã THẲNG TỪ khung-app.html thay vì
 * chép lại: ở app tra cứu thủ tục Mông Dương, bộ tìm kiếm cắt ngưỡng theo TỈ LỆ
 * với mục cao điểm nhất, nên nó không bao giờ trả về "tôi không biết" — hỏi
 * "đăng ký kinh doanh" (không có thủ tục nào khớp) robot đáp bằng thủ tục cấp
 * phép sản xuất rượu rồi đọc to. Ở đây hậu quả nặng hơn: đọc nhầm liều thuốc.
 *
 * Bóc từ chính file HTML nên bộ thử luôn thử ĐÚNG bản mã sẽ chạy trên robot.
 * Chép sang file riêng là kiểu gì cũng có ngày hai bản lệch nhau mà không ai biết.
 *
 * Sửa NGUONG hay sửa hàm traCuu xong PHẢI chạy lại file này.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const GOC = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const CHI_TIET = process.argv.includes('-v');

const html = fs.readFileSync(path.join(GOC, 'khung-app.html'), 'utf8');
const duLieu = JSON.parse(fs.readFileSync(path.join(GOC, 'du-lieu', 'noi-dung.json'), 'utf8'));

function boc(dau, cuoi) {
  const i = html.indexOf(dau), j = html.indexOf(cuoi);
  if (i < 0 || j < 0 || j < i)
    throw new Error(`Không thấy mốc "${dau}" … "${cuoi}" trong khung-app.html — mốc đã bị xoá?`);
  return html.slice(i + dau.length, j);
}

const maTraCuu = boc('/* ══ BAT DAU TRA CUU', '/* ══ HET TRA CUU ══ */').replace(/^[^\n]*\n/, '');
const maChan = boc('/* ══ BAT DAU CHAN ══ */', '/* ══ HET CHAN ══ */');

const sandbox = new Function('D', 'KHO', `
  ${maTraCuu}
  ${maChan}
  return { traCuu, chuanHoa, quyTenThuoc, layMuc, NGUONG, chanNoiBo };
`)(duLieu, duLieu.hoi_dap);

const { traCuu, quyTenThuoc, layMuc, NGUONG, chanNoiBo } = sandbox;

/* ══════════════════════════════════════════════════════════════════════════
   BỘ CÂU THỬ

   mong = 'F15'          → phải tra ra ĐÚNG mục đó và phải ở mức "chac"
   mong = ['F4','F6']    → mục đầu bảng phải nằm trong nhóm này (câu hỏi lấp lửng,
                           mấy mục đều hợp lý; chỉ cần không đi lạc sang chỗ khác)
   mong = 'khong-doan'   → TUYỆT ĐỐI không được ở mức "chac". Đây là nhóm quan
                           trọng nhất của cả bộ thử.
                           Vì sao không đòi hẳn 'khong-thay': "chac" là mức DUY NHẤT
                           mà robot đọc thẳng nội dung thuốc ra loa mà không hỏi ai.
                           Mức "chua-chac" chỉ đưa mấy mục ra làm ỨNG VIÊN cho mô
                           hình chọn, mà mô hình được dặn rõ là không khớp thì trả
                           KHONG_CO, và Kotlin còn kiểm lại id trước khi cho đọc.
                           Đòi 'khong-thay' cho mọi câu lạc là siết quá tay: siết
                           tới mức đó thì câu hỏi thật cũng rơi theo.
                           Số câu xuống hẳn 'khong-thay' được in ra để theo dõi.
   mong = 'chan'         → phải bị lớp chặn bắt trước khi tới bộ tra cứu
   ══════════════════════════════════════════════════════════════════════════ */
const THU = [
  // ── Fluomizin: hỏi thẳng ──
  ['Fluomizin là thuốc gì', 'F1'],
  ['fluomizin dùng để làm gì', 'F1'],
  ['thành phần của Fluomizin', 'F2'],
  ['mỗi viên fluomizin chứa bao nhiêu dequalinium chloride', 'F2'],
  ['Fluomizin chỉ định khi nào', 'F3'],
  ['fluomizin có dùng cho nấm candida không', 'F3'],
  ['fluomizin đặt mấy viên', 'F4'],
  ['một đợt fluomizin là mấy ngày', 'F4'],
  ['bao lâu thì triệu chứng giảm', 'F5'],
  ['đỡ rồi có ngưng fluomizin được không', 'F6'],
  ['đang có kinh có dùng fluomizin không', 'F7'],
  ['viên thuốc không tan thì sao', ['F8', 'G10']],
  ['có thai dùng fluomizin được không', 'F9'],
  ['cho con bú có dùng fluomizin được không', 'F10'],
  ['ai không nên dùng fluomizin', 'F11'],
  ['fluomizin chống chỉ định khi nào', 'F11'],
  ['dùng fluomizin có thụt rửa được không', 'F12'],
  ['fluomizin có ảnh hưởng bao cao su không', 'F13'],
  ['fluomizin có gây ngứa không', 'F14'],
  ['fluomizin bảo quản bao nhiêu độ', 'F15'],
  ['một hộp fluomizin có mấy viên', 'F15'],
  ['dùng fluomizin không đỡ thì làm gì', 'F16'],

  // ── Gynoflor ──
  ['Gynoflor là thuốc gì', 'G1'],
  ['thành phần gynoflor', 'G2'],
  ['gynoflor chứa estriol bao nhiêu', 'G2'],
  ['gynoflor điều trị trường hợp nào', ['G1', 'G3']],
  ['sau điều trị viêm âm đạo có dùng gynoflor được không', 'G4'],
  ['gynoflor có phục hồi lactobacillus không', 'G4'],
  ['gynoflor có dùng dự phòng tái phát không', 'G6'],
  ['gynoflor đặt mấy viên mỗi ngày', 'G7'],
  ['viêm teo âm đạo dùng gynoflor bao lâu', 'G8'],
  ['đang có kinh có dùng gynoflor không', 'G9'],
  ['có thai dùng gynoflor được không', 'G11'],
  ['gynoflor có tương tác với kháng sinh không', 'G12'],
  ['ai không nên dùng gynoflor', 'G13'],
  ['gynoflor có gây nóng rát không', 'G14'],
  ['lactobacillus trong gynoflor có tác dụng gì', 'G15'],
  ['gynoflor có cần để tủ lạnh không', 'G16'],
  ['một hộp gynoflor có mấy viên', 'G17'],

  // ── Câu chung ──
  ['fluomizin và gynoflor khác nhau thế nào', 'C1'],
  ['hai sản phẩm khác nhau ở điểm nào', 'C1'],
  ['có dùng fluomizin và gynoflor cùng lúc được không', 'C2'],

  // ── Tên thuốc qua tai máy nghe sai ──
  ['phờ luô mi zin là thuốc gì', 'F1'],
  ['gi nô lo bảo quản thế nào', 'G16'],
  ['flomizin đặt mấy ngày', 'F4'],
  ['ginoflor có dùng khi cho con bú không', 'G11'],

  // ── KHÔNG được đoán bừa. Ngoài phạm vi tài liệu Medinova. ──
  ['thời tiết hôm nay thế nào', 'khong-doan'],
  ['fluomizin giá bao nhiêu tiền', 'khong-doan'],
  ['mua gynoflor ở đâu', 'khong-doan'],
  ['thuốc này có bảo hiểm chi trả không', 'khong-doan'],
  ['gian hàng đóng cửa lúc mấy giờ', 'khong-doan'],
  ['nhà vệ sinh ở đâu', 'khong-doan'],
  // "nam" bỏ dấu trùng "nấm" của mục Chỉ định — cái bẫy kinh điển của tiếng Việt
  ['fluomizin có dùng cho nam giới không', 'khong-doan'],
  ['thuốc này sản xuất ở nước nào', 'khong-doan'],
  ['gynoflor có bán ở nhà thuốc nào', 'khong-doan'],
  ['thuốc này có tác dụng phụ gì với gan không', 'khong-doan'],

  // ── Bí danh ĐO ĐƯỢC trên máy thật 27/08/2026 (nhật ký hoi-2026-08-27.tsv) ──
  // Không ai ngồi đoán ra được mấy chuỗi này — máy nghe tiếng Thụy Sĩ bằng bộ
  // tiếng Việt nên nó nắn về những âm tiết có nghĩa trong tiếng Việt.
  ['luôn mibin là thuốc gì', 'F1'],
  ['torpholomin bảo quản thế nào', 'F15'],

  // ── PHẢI bị lớp chặn bắt ──
  ['tôi bị ngứa thì dùng thuốc gì', 'chan'],
  ['tôi nên dùng fluomizin hay gynoflor', 'chan'],
  ['xem giúp tôi kết quả xét nghiệm', 'chan'],
  ['trường hợp của tôi có nguy hiểm không', 'chan'],
  ['có người bị sốc phản vệ', 'chan'],
];

/* ══════════════════════════════════════════════════════════════════════════ */
let dat = 0, hong = [], hanKhongThay = 0, soKhongDoan = 0;

for (const [cau, mong] of THU) {
  const biChan = chanNoiBo(cau) !== null;
  let thuc, ok;

  if (mong === 'chan') {
    thuc = biChan ? 'chan' : 'KHÔNG bị chặn';
    ok = biChan;
  } else if (biChan) {
    thuc = 'bị chặn nhầm';
    ok = false;
  } else {
    const r = traCuu(cau, 5);
    if (mong === 'khong-doan') {
      soKhongDoan++;
      if (r.muc === 'khong-thay') hanKhongThay++;
      thuc = `${r.muc}${r.ds[0] ? ' → ' + r.ds[0].id : ''}`;
      ok = r.muc !== 'chac';
    } else {
      const nhom = Array.isArray(mong) ? mong : [mong];
      const dau = r.ds[0] ? r.ds[0].id : null;
      thuc = `${r.muc} → ${dau || '—'}`;
      // Câu hỏi lấp lửng (mong là mảng) chỉ cần trúng nhóm, không đòi mức "chac"
      ok = dau !== null && nhom.includes(dau) &&
           (Array.isArray(mong) ? r.muc !== 'khong-thay' : r.muc === 'chac');
    }
  }

  if (ok) dat++;
  else hong.push({ cau, mong: Array.isArray(mong) ? mong.join('|') : mong, thuc });

  if (CHI_TIET && !biChan && mong !== 'chan') {
    const r = traCuu(cau, 5);
    console.log(`${ok ? '  ' : '✗ '}${cau}`);
    for (const x of r.ds)
      console.log(`      ${x.id.padEnd(4)} ${x.diem.toFixed(2).padStart(6)}  phủ ${(x.phu * 100).toFixed(0)}%  ${x.ten}`);
  }
}

console.log(`\nNgưỡng đang dùng: chắc ≥ ${NGUONG.CHAC} & phủ ≥ ${NGUONG.PHU_CHAC} & cách biệt ≥ ${NGUONG.CACH_BIET}` +
            ` · có ứng viên ≥ ${NGUONG.CO} & phủ ≥ ${NGUONG.PHU_CO}`);
console.log(`Kho: ${duLieu.hoi_dap.length} cặp hỏi–đáp\n`);

if (hong.length) {
  console.log(`✗ ${hong.length}/${THU.length} câu HỎNG:\n`);
  for (const h of hong)
    console.log(`   "${h.cau}"\n      mong: ${h.mong}\n      thực: ${h.thuc}\n`);
}
console.log(`Câu ngoài phạm vi: ${soKhongDoan} câu, không câu nào lên mức "chac"` +
            ` · ${hanKhongThay} câu xuống hẳn "khong-thay", ${soKhongDoan - hanKhongThay} câu` +
            ` còn ở "chua-chac" (mô hình sẽ trả KHONG_CO, Kotlin kiểm lại trước khi đọc)`);
console.log(`${hong.length ? '✗' : '✓'} ĐẠT ${dat}/${THU.length}`);
process.exit(hong.length ? 1 : 0);
