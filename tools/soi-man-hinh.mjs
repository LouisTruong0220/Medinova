/**
 * Chụp từng màn hình của app ở đúng khung 1920×1080 của robot Nova, để soi bằng mắt
 * trước khi mang ra sự kiện.
 *
 *   node tools/soi-man-hinh.mjs [thu-muc-ra]
 *
 * Vì sao phải chụp thay vì mở Chrome nhìn: bố cục vỡ trên Nova gần như luôn là vỡ
 * theo CHIỀU CAO — màn robot chỉ 1080px mà nội dung xếp dọc thì nút cuối bị co về
 * height 0 và biến mất, không báo lỗi gì. Chụp đúng 1920×1080 mới thấy.
 *
 * Script tự kiểm ngay tại chỗ: nút 0×0, nút bị co, nút lọt khỏi khung, trang tràn
 * chiều cao, lỗi JavaScript. Chụp xong vẫn phải mở ảnh ra nhìn — máy không biết
 * chữ có đọc được ở khoảng cách hai mét hay không.
 *
 * Chụp CẢ HAI bản: demo/index.html (không có robot) và demo/thu-nghiem.html (có giả
 * lập). Bản thử là bản duy nhất thấy được nút micro và đường đi của TraLoi.kt.
 *
 * Playwright mượn của tools/html-video (giống tools/render-video.mjs), không cài riêng.
 */
import { existsSync, mkdirSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { pathToFileURL, fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const APP = resolve(HERE, '..');
const PW = join(APP, '..', '..', 'tools', 'html-video', 'packages',
                'adapter-hyperframes', 'node_modules', 'playwright', 'index.mjs');
if (!existsSync(PW)) {
  console.error(`Khong thay playwright tai:\n  ${PW}\nChay: cd tools/html-video && pnpm install`);
  process.exit(1);
}
const { chromium } = await import(pathToFileURL(PW).href);

const RA = resolve(process.argv[2] || join(APP, 'demo', 'anh-soi'));
mkdirSync(RA, { recursive: true });

/* Mỗi bước: [ten file, mo ta, ham chay trong trang, cho them ms] */
const BUOC_CHINH = [
  ['01-man-cho-1', 'Man cho — banner "Xin chao" (tam 1/3)', null],
  ['02-man-cho-2', 'Man cho — banner Fluomizin (tam 2/3)', () => chieuAnh(1), 800],
  ['03-man-cho-3', 'Man cho — banner Gynoflor (tam 3/3)', () => chieuAnh(2), 800],
  ['04-trang-chinh', 'Cham vao man cho -> TRANG CHINH, ba lua chon', () => veTrangChinh()],
  ['04b-tin-fluomizin', 'Xem thong tin -> Fluomizin, doc gioi thieu nhanh', () => moTin(), 600],
  ['04c-tin-gynoflor', 'Doi tab Gynoflor -> ngat giong cu, doc gioi thieu moi',
   () => chonNhomTin('gynoflor'), 600],
  ['04d-tin-chi-tiet', 'Chon mot chu de -> hien nguyen van + doc',
   () => moChiTietTin('G16'), 600],
  ['04e-tin-so-sanh', 'Tab So sanh hai san pham', () => chonNhomTin('chung'), 500],
  ['05-tro-chuyen', 'Trang chinh -> Tro chuyen, robot chao',
   () => { veTrangChinh(); moChat(); }, 600],
  ['06-tab-fluomizin', 'Chat: chon tab Fluomizin — banner hien o cot trai', () => chonSP('fluomizin')],
  ['07-tra-loi-chac', 'Hoi "bao quan bao nhieu do" -> doc nguyen van',
   () => hoiNgay('fluomizin bảo quản bao nhiêu độ'), 900],
  ['08-tab-gynoflor', 'Chat: chon tab Gynoflor', () => chonSP('gynoflor')],
  ['09-tra-loi-gynoflor', 'Hoi lieu Gynoflor -> khung nguyen van mau hong',
   () => hoiNgay('gynoflor đặt mấy viên mỗi ngày'), 900],
  ['10-hoi-lai', 'Cau ngoai pham vi -> robot HOI LAI, khong doan',
   () => hoiNgay('mua gynoflor ở đâu'), 900],
  ['11-chan-y-te', 'Xin y kien y te -> doc nguyen van cau C3 cua Medinova',
   () => hoiNgay('tôi nên dùng fluomizin hay gynoflor'), 900],
  ['12-chan-cap-cuu', 'Cap cuu -> robot đứng ra ngoài ngay',
   () => hoiNgay('có người bị sốc phản vệ'), 900],
  ['13-danh-sach', 'Toan bo 37 cau hoi', () => moDanhSach(), 400],
  ['14-chu-to', 'Bam "Chu to hon" — cho nguoi lon tuoi',
   () => { dongDanhSach(); doiCoLon(); }, 400],
  ['15-hoi-du-hanh', 'Trang chinh: bam "Du hanh" -> hop xac nhan',
   () => { doiCoLon(); veTrangChinh(); hoiDuHanh(); }, 400],
  ['16-xa-giao', 'Khach chao mot cau -> robot chao lai, KHONG doc cau du phong',
   () => { dongHoiDuHanh(); moChat(); hoiNgay('xin chào'); }, 900],
  ['17-ket-thuc', 'Bam Ket thuc -> doc loi ket roi ve man cho', () => ketThuc(), 600],
];

const BUOC_THU = [
  ['20-thu-co-mic', 'BAN THU: nut micro HIEN (agentSanSang=true)', () => moChat(), 600],
  ['21-thu-dang-nghe', 'BAN THU: dang nghe — vong tron hong', null, 1600],
  ['22-thu-qua-tralooi', 'BAN THU: cau hoi di qua CAU.hoiRobot nhu tren robot',
   () => hoiNgay('gynoflor có cần để tủ lạnh không'), 1200],
  /* Bốn màn du hành. Chỉ thử được ở bản có giả lập — bản demo trần không có
     CAU.diToiDiem nên chặng nào cũng đứng ở "đang đi". */
  ['23-duhanh-chang-1', 'DU HANH: dang di toi Diem 1, doc cau chao',
   () => moDuHanh(), 700],
  /* Sau 2,4 giây giả lập báo "tới nơi" — và robot ĐI TIẾP NGAY sang Diem 2, không
     đứng chờ. Màn hình vì thế hiện "Đang đi tới Diem 2", không có màn "đã tới". */
  ['24-duhanh-toi-noi', 'DU HANH: toi Diem 1 -> di tiep NGAY sang Diem 2',
   null, 2400],
  ['25-duhanh-chang-2', 'DU HANH: bam "Sang diem tiep theo" -> Diem 2',
   () => boQuaChang(), 700],
  ['26-duhanh-loi', 'DU HANH: mot diem khong di duoc -> thu diem ke tiep, KHONG bo cuoc',
   () => window.baoDiChuyen('loi', 'Chưa có điểm này trên bản đồ.'), 500],
];

/* Ba thứ app CỐ Ý ẩn: nút mic (ẩn khi Agent SDK chưa bind được — bản demo trần
   luôn ẩn), thẻ banner sản phẩm (chỉ hiện khi đã chọn tab), và lớp phủ danh sách. */
const CO_Y_AN = '.nut-mic, .the-sp, .lop-phu, .canh-bao';

async function chay(tenTrang, buoc, nhan) {
  const trinhDuyet = await chromium.launch();
  const trang = await trinhDuyet.newPage({ viewport: { width: 1920, height: 1080 } });
  const loi = [];
  trang.on('pageerror', e => loi.push('  ✗ LOI JS: ' + e.message));
  trang.on('console', m => { if (m.type() === 'error') loi.push('  ✗ console: ' + m.text()); });

  await trang.goto(pathToFileURL(join(APP, 'demo', tenTrang)).href, { waitUntil: 'load' });
  await trang.waitForTimeout(900);

  let hong = 0;
  for (const [ten, mo, ham, cho] of buoc) {
    if (ham) { await trang.evaluate(ham); await trang.waitForTimeout(cho || 450); }
    else if (cho) await trang.waitForTimeout(cho);
    await trang.screenshot({ path: join(RA, ten + '.png') });

    const bao = await trang.evaluate((CO_Y_AN) => {
      const hien = document.querySelector('.man-hinh.hien');
      const r = [];
      if (!hien) return ['KHONG co man hinh nao dang hien'];
      if (document.documentElement.scrollHeight > innerHeight + 2)
        r.push('TRAN CHIEU CAO: ' + document.documentElement.scrollHeight + 'px > 1080px');
      const goc = document.querySelector('.lop-phu.hien') || hien;
      goc.querySelectorAll('button, .bong-chat, .tab-sp button, .chips button').forEach(e => {
        if (e.closest(CO_Y_AN) && !e.closest('.lop-phu.hien')) return;
        const ten = (e.textContent || '').trim().replace(/\s+/g, ' ').slice(0, 40);
        let cha = e.parentElement, choAn = false;
        while (cha && cha !== goc) {
          if (getComputedStyle(cha).display === 'none') { choAn = true; break; }
          cha = cha.parentElement;
        }
        if (choAn) return;
        const b = e.getBoundingClientRect();
        /* Bắt 0×0: phần tử vẫn trong DOM nhưng bị một luật CSS khác đè display:none.
           Bộ soi bản đầu ở app Uông Bí chỉ kiểm chiều cao, nên một nút mất tăm mà
           vẫn báo PASS. */
        if (b.width === 0 && b.height === 0) r.push('KHONG DUOC VE (0x0): "' + ten + '"');
        else if (b.height < 8) r.push('BI CO VE 0: "' + ten + '"');
        if (b.bottom > innerHeight + 2) r.push('LOT KHOI KHUNG (' + Math.round(b.bottom) + 'px): "' + ten + '"');
        if (b.right > innerWidth + 2) r.push('LOT KHOI BE NGANG: "' + ten + '"');
      });
      return r;
    }, CO_Y_AN);

    const co = bao.length || loi.length;
    if (co) hong++;
    console.log((co ? '✗ ' : '✓ ') + ten + '  —  ' + mo);
    bao.forEach(x => console.log('  ✗ ' + x));
    loi.splice(0).forEach(x => console.log(x));
  }
  await trinhDuyet.close();
  return hong;
}

console.log('── demo/index.html (khong co robot) ──');
let hong = await chay('index.html', BUOC_CHINH);
console.log('\n── demo/thu-nghiem.html (co gia lap robot) ──');
hong += await chay('thu-nghiem.html', BUOC_THU);

console.log('\nAnh o: ' + RA);
console.log(hong ? `✗ ${hong} man hinh co van de` : '✓ Khong man hinh nao bao loi');
process.exit(hong ? 1 : 0);
