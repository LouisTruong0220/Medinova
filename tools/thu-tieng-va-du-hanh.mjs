/**
 * Bộ thử LUẬT TIẾNG NÓI và VÒNG DU HÀNH.
 *
 *     node tools/thu-tieng-va-du-hanh.mjs
 *     node tools/thu-tieng-va-du-hanh.mjs -v    (in nhật ký từng lệnh gọi xuống CAU)
 *
 * Vì sao phải có file này, khác hẳn thu-tim-kiem.mjs: bộ kia thử *nội dung* câu trả
 * lời, còn bộ này thử *hành vi* — robot có im đúng lúc không, mic có đóng đúng lúc
 * không, vòng du hành có chạy hết năm điểm rồi quay lại không.
 *
 * Mấy lỗi nhóm này KHÔNG hiện ra trong ảnh chụp màn hình: nhìn ảnh thì màn hình
 * đúng y như mong đợi, mà robot thật thì vẫn đang nói lải nhải hoặc đã điếc.
 * Cách duy nhất bắt được là ĐẾM LỆNH app gọi xuống tầng Kotlin.
 *
 * Cách làm: mở demo/thu-nghiem.html bằng Chromium, bọc từng hàm của đối tượng CAU
 * lại để ghi nhật ký, rồi bấm nút như người thật và soi nhật ký đó.
 *
 * Sửa doc() · dungDoc() · moMic() · dongMic() · ve() hoặc phần du hành trong
 * khung-app.html xong PHẢI chạy lại file này.
 */
import { existsSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { pathToFileURL, fileURLToPath } from 'node:url';

const HERE = dirname(fileURLToPath(import.meta.url));
const APP = resolve(HERE, '..');
const CHI_TIET = process.argv.includes('-v');

const PW = join(APP, '..', '..', 'tools', 'html-video', 'packages',
                'adapter-hyperframes', 'node_modules', 'playwright', 'index.mjs');
if (!existsSync(PW)) {
  console.error(`Khong thay playwright tai:\n  ${PW}\nChay: cd tools/html-video && pnpm install`);
  process.exit(1);
}
const { chromium } = await import(pathToFileURL(PW).href);

const trinhDuyet = await chromium.launch();
const trang = await trinhDuyet.newPage({ viewport: { width: 1920, height: 1080 } });
const loiJS = [];
trang.on('pageerror', e => loiJS.push('LOI JS: ' + e.message));
trang.on('console', m => { if (m.type() === 'error') loiJS.push('console: ' + m.text()); });

await trang.goto(pathToFileURL(join(APP, 'demo', 'thu-nghiem.html')).href, { waitUntil: 'load' });
await trang.waitForTimeout(600);

/* Bọc CAU để ghi lại mọi lệnh app gọi xuống tầng Kotlin.
   Bọc SAU khi trang đã dựng xong, nên không ảnh hưởng gì tới lúc khởi động. */
await trang.evaluate(() => {
  window.__nk = [];
  const goc = window.CAU;
  const boc = {};
  for (const k of Object.keys(goc)) {
    if (typeof goc[k] !== 'function') { boc[k] = goc[k]; continue; }
    boc[k] = function (...a) {
      window.__nk.push({ ten: k, tham: a.map(x => String(x).slice(0, 60)), luc: Date.now() });
      return goc[k].apply(goc, a);
    };
  }
  window.CAU = boc;
});

const nk = () => trang.evaluate(() => window.__nk.map(x => x.ten));
const xoaNk = () => trang.evaluate(() => { window.__nk = []; });
const man = () => trang.evaluate(() => manDang);

let dat = 0;
const hong = [];
async function kiem(ten, dieuKien, moTa) {
  const ok = await dieuKien();
  if (ok === true) { dat++; if (CHI_TIET) console.log('  ✓ ' + ten); }
  else { hong.push({ ten, moTa, thuc: ok }); }
}

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ① — mic chỉ sống trong màn Trò chuyện
   ═══════════════════════════════════════════════════════════════════════ */
await trang.evaluate(() => moChat());
await trang.waitForTimeout(2200);

/* ⚠ ĐỔI HẲN so với bản trước: mic KHÔNG còn tự mở khi vào màn. Anh Trường chốt
   27/08/2026 — BẤM MỚI NGHE, để robot đang trả lời thì không hứng tạp âm. */
await kiem('vao man Tro chuyen -> mic CHUA mo', async () => {
  const ds = await nk();
  const g = await trang.evaluate(() => micMo);
  if (ds.includes('batMic')) return `da tu mo mic: ${ds.join(' → ')}`;
  return g === false ? true : `micMo=${g}`;
}, 'Mic chi mo khi khach bam nut — khong tu mo nua');

await kiem('bam nut micro -> moi mo mic', async () => {
  await xoaNk();
  await trang.evaluate(() => batTatMic());
  /* 1,7 giây: robot vừa đọc câu chào nên moMic() đợi hết CHO_NIN 1,4 giây rồi mới
     thật sự mở — xem chú thích trong moMic(). */
  await trang.waitForTimeout(1700);
  const ds = await nk();
  const g = await trang.evaluate(() => micMo);
  return (ds.includes('batMic') && g === true) ? true
    : `batMic=${ds.includes('batMic')} micMo=${g}`;
}, 'Bam nut thi phai mo — khong mo duoc thi ca che do vo dung');

await kiem('mo mic thi CAT TIENG truoc', async () => {
  const ds = await nk();
  const iDung = ds.indexOf('dungDoc'), iMic = ds.indexOf('batMic');
  return (iDung >= 0 && iMic > iDung) ? true : `thu tu goi: ${ds.join(' → ')}`;
}, 'Khong cat thi chinh luong chu TTS dong lai cua so nghe vua mo');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ② — chuyển câu là ngắt câu cũ ngay
   ═══════════════════════════════════════════════════════════════════════ */
await xoaNk();
await trang.evaluate(() => hoiNgay('fluomizin bảo quản bao nhiêu độ'));
await trang.waitForTimeout(900);
await kiem('cau moi cat cau cu', async () => {
  const ds = await nk();
  const iDung = ds.indexOf('dungDoc');
  /* `dungDoc` phải là lệnh tiếng nói ĐẦU TIÊN, và phải đứng trước cả lệnh đọc câu
     mới (`doc`) lẫn lệnh hỏi robot (`hoiRobot`). Bản thử trên máy tính đi đường
     `hoiRobot`; trên robot thật `TraLoi.hoi` cắt thêm một lần nữa bên Kotlin. */
  const sau = ['doc', 'hoiRobot'].map(t => ds.indexOf(t)).filter(i => i >= 0);
  if (iDung < 0) return `khong goi dungDoc. Da goi: ${ds.join(' → ')}`;
  if (!sau.length) return `khong thay lenh doc nao. Da goi: ${ds.join(' → ')}`;
  return sau.every(i => i > iDung) ? true : `thu tu goi: ${ds.join(' → ')}`;
}, 'Phai goi dungDoc TRUOC moi lan doc — khong thi SkillApi xep hang doi');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ③ — thoát ra là dừng giọng NGAY và đóng mic NGAY
   ═══════════════════════════════════════════════════════════════════════ */
await xoaNk();
await trang.evaluate(() => veManCho());
await trang.waitForTimeout(400);
await kiem('ve man cho -> cat tieng', async () => {
  const ds = await nk();
  return ds.includes('dungDoc') ? true : `khong goi dungDoc. Da goi: ${ds.join(' → ')}`;
}, 'Roi man Tro chuyen phai cat tieng ngay, khong doc not cau');
await kiem('ve man cho -> dong mic', async () => {
  const g = await trang.evaluate(() => micMo);
  return g === false ? true : `micMo=${g}`;
}, 'Roi man Tro chuyen phai dong mic ngay');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ④ — du hành: mic đóng, robot chỉ đọc câu chào của app
   ═══════════════════════════════════════════════════════════════════════ */
await trang.evaluate(() => moChat());
await trang.waitForTimeout(600);
await trang.evaluate(() => batTatMic());
await trang.waitForTimeout(1700);
await xoaNk();
await trang.evaluate(() => moDuHanh());
await trang.waitForTimeout(500);

await kiem('vao du hanh -> dong mic', async () => {
  const ds = await nk();
  const g = await trang.evaluate(() => micMo);
  return (ds.includes('tatMic') && g === false) ? true
    : `tatMic=${ds.includes('tatMic')} micMo=${g}`;
}, 'Du hanh la che do CHI CO APP NOI — mic phai dong');

await kiem('du hanh -> co goi lenh di', async () => {
  const ds = await nk();
  return ds.includes('diToiDiem') ? true : `da goi: ${ds.join(' → ')}`;
}, 'Phai goi CAU.diToiDiem');

await kiem('du hanh -> doc cau chao ngay luc bat dau di', async () => {
  const ds = await nk();
  const iDoc = ds.indexOf('doc'), iDi = ds.indexOf('diToiDiem');
  return (iDoc >= 0 && iDi >= 0 && iDoc < iDi) ? true : `thu tu goi: ${ds.join(' → ')}`;
}, 'Cau chao phai doc NGAY LUC BAT DAU DI, khong doi toi noi');

await kiem('du hanh -> dung dung diem Diem 1', async () => {
  const t = await trang.evaluate(() =>
    (window.__nk.find(x => x.ten === 'diToiDiem') || {}).tham);
  return (t && t[0] === 'Diem 1') ? true : `tham so: ${JSON.stringify(t)}`;
}, 'Ten diem phai la "Diem 1", khong dau, dung hoa thuong');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑤ — vòng du hành chạy hết năm điểm rồi QUAY LẠI điểm một
   ═══════════════════════════════════════════════════════════════════════ */
/* Robot đang ở chặng Diem 1 (vừa kiểm ở trên). Bấm "Sang điểm tiếp theo" năm lần
   thì phải đi qua Diem 2..5 rồi QUAY LẠI Diem 1 — vòng tròn, không dừng ở điểm cuối. */
await xoaNk();
for (let i = 0; i < 5; i++) {
  await trang.evaluate(() => boQuaChang());
  await trang.waitForTimeout(300);
}
await kiem('vong du hanh quay lai diem dau', async () => {
  const diDuoc = await trang.evaluate(() =>
    window.__nk.filter(x => x.ten === 'diToiDiem').map(x => x.tham[0]));
  const mong = ['Diem 2', 'Diem 3', 'Diem 4', 'Diem 5', 'Diem 1'];
  return JSON.stringify(diDuoc) === JSON.stringify(mong) ? true
    : `di qua: ${diDuoc.join(' → ')}`;
}, 'Het diem thu nam phai quay ve Diem 1, chay lien tuc');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑤b — TỚI ĐIỂM LÀ ĐI TIẾP NGAY, không đứng chờ
              (anh Trường chốt 27/08/2026)

   Giả lập báo "tới nơi" sau 2,5 giây mỗi chặng. Bản trước đứng lại đọc một câu mời
   rồi nghỉ thêm 4 giây, nên trong 6 giây chỉ đi được ĐÚNG MỘT chặng. Đi liền mạch
   thì 6 giây phải qua được ít nhất hai chặng.
   ⚠ Đếm bằng lệnh `diToiDiem` gọi xuống Kotlin chứ không nhìn màn hình: robot đứng
     chờ hay đi tiếp thì ảnh chụp màn hình trông y hệt nhau.
   ═══════════════════════════════════════════════════════════════════════ */
await xoaNk();
await trang.evaluate(() => boQuaChang());     /* bắt đầu một chặng sạch */
await trang.waitForTimeout(6200);             /* du cho 2 lan "toi noi" cua gia lap */
await kiem('toi diem -> di tiep NGAY, khong dung cho', async () => {
  const diDuoc = await trang.evaluate(() =>
    window.__nk.filter(x => x.ten === 'diToiDiem').map(x => x.tham[0]));
  return diDuoc.length >= 3 ? true
    : `trong 6,2 giay chi goi ${diDuoc.length} lenh di: ${diDuoc.join(' → ')}`;
}, 'Toi noi la di tiep, khong doc cau moi roi nghi 4 giay nhu ban truoc');

await kiem('di tiep -> van doc cau chao chang moi', async () => {
  const ds = await nk();
  const soLanDoc = ds.filter(t => t === 'doc').length;
  return soLanDoc >= 2 ? true : `chi doc ${soLanDoc} lan trong 3 chang`;
}, 'Di lien mach nhung moi chang van phai co cau chao — khong duoc im lim');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑥ — bỏ qua chặng thì ngắt câu chào đang đọc dở
   ═══════════════════════════════════════════════════════════════════════ */
await xoaNk();
await trang.evaluate(() => boQuaChang());
await trang.waitForTimeout(300);
await kiem('bo qua chang -> cat cau chao dang doc', async () => {
  const ds = await nk();
  return ds.includes('dungDoc') ? true : `da goi: ${ds.join(' → ')}`;
}, 'Sang diem tiep theo phai ngat cau chao cu ngay');

await kiem('bo qua chang -> dung lenh di cu', async () => {
  const ds = await nk();
  return ds.includes('dungDiChuyen') ? true : `da goi: ${ds.join(' → ')}`;
}, 'Phai goi dungDiChuyen, khong de robot kep hai lenh di');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑦ — một điểm hỏng KHÔNG làm bỏ cuộc cả vòng
   ═══════════════════════════════════════════════════════════════════════ */
/* Dọn hẹn giờ "tới nơi" mà giả lập vừa đặt, rồi mới bơm báo LỖI vào — không dọn
   thì hai cái hẹn đua nhau và phép thử lúc đạt lúc trượt. */
await trang.evaluate(() => CAU.dungDiChuyen());
await trang.waitForTimeout(100);
await xoaNk();
await trang.evaluate(() => window.baoDiChuyen('loi', 'Chưa có điểm này trên bản đồ.'));
await trang.waitForTimeout(4600);
await kiem('diem hong -> tu thu diem ke tiep', async () => {
  const ds = await nk();
  const m = await man();
  return (ds.includes('diToiDiem') && m === 'mh-duhanh') ? true
    : `manDang=${m} da goi: ${ds.join(' → ')}`;
}, 'Mot diem bi chan khong co nghia bon diem kia cung chan');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑧ — dừng du hành thì về màn trò chuyện, robot im, không còn lệnh đi
   ═══════════════════════════════════════════════════════════════════════ */
await xoaNk();
await trang.evaluate(() => dungDuHanh());
await trang.waitForTimeout(400);
await kiem('dung du hanh -> ve TRANG CHINH', async () =>
  (await man()) === 'mh-chinh' ? true : `manDang=${await man()}`,
  'Bam Dung phai quay lai trang chinh, de nguoi bam chon tiep');
await kiem('dung du hanh -> mic VAN DONG', async () => {
  await trang.waitForTimeout(1800);        /* qua CHO_NIN 1400ms */
  const g = await trang.evaluate(() => micMo);
  return g === false ? true : `micMo=${g}`;
}, 'Trang chinh khong phai cho de nghe — mic chi song trong man Tro chuyen');
await kiem('dung du hanh -> cat tieng va dung lenh di', async () => {
  const ds = await nk();
  return (ds.includes('dungDoc') && ds.includes('dungDiChuyen')) ? true
    : `da goi: ${ds.join(' → ')}`;
}, 'Phai cat ca tieng lan lenh di');

/* Không còn hẹn giờ nào tự kéo robot đi tiếp sau khi đã dừng. */
await trang.evaluate(() => { window.__nk = []; });
await trang.waitForTimeout(5000);
await kiem('dung roi thi khong tu di tiep', async () => {
  const ds = await nk();
  return !ds.includes('diToiDiem') ? true : `van goi: ${ds.join(' → ')}`;
}, 'Hen gio con sot lai se keo robot di mat sau khi da bam Dung');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑨ — màn XEM THÔNG TIN: đọc đúng mục, chuyển mục là ngắt, không mic
   ═══════════════════════════════════════════════════════════════════════ */
await xoaNk();
await trang.evaluate(() => moTin());
await trang.waitForTimeout(600);

await kiem('xem thong tin -> doc gioi thieu san pham', async () => {
  const ds = await nk();
  const iDung = ds.indexOf('dungDoc'), iDoc = ds.indexOf('doc');
  return (iDung >= 0 && iDoc > iDung) ? true : `thu tu goi: ${ds.join(' → ')}`;
}, 'Chon san pham thi robot doc phan gioi thieu, va cat cau cu truoc');

await kiem('xem thong tin -> mic DONG', async () => {
  const g = await trang.evaluate(() => micMo);
  return g === false ? true : `micMo=${g}`;
}, 'Man Xem thong tin chi bam, khong nghe — mic phai dong');

/* Đổi tab giữa chừng: phải ngắt câu giới thiệu cũ rồi mới đọc câu mới. */
await xoaNk();
await trang.evaluate(() => chonNhomTin('gynoflor'));
await trang.waitForTimeout(500);
await kiem('doi muc -> ngat giong cu roi moi doc giong moi', async () => {
  const ds = await nk();
  const iDung = ds.indexOf('dungDoc'), iDoc = ds.indexOf('doc');
  return (iDung >= 0 && iDoc > iDung) ? true : `thu tu goi: ${ds.join(' → ')}`;
}, 'Dung luat anh Truong dan: chuyen muc la ngat giong cu ngay');

/* Chọn một chủ đề: đọc NGUYÊN VĂN, và phải lấy qua layCauDoc — mot nguon duy nhat. */
await xoaNk();
await trang.evaluate(() => moChiTietTin('G16'));
await trang.waitForTimeout(500);
await kiem('chon chu de -> doc NGUYEN VAN dung muc', async () => {
  const t = await trang.evaluate(() => {
    const l = window.__nk.filter(x => x.ten === 'doc');
    return l.length ? l[l.length - 1].tham[0] : null;
  });
  const mong = await trang.evaluate(() => window.layCauDoc('G16').slice(0, 60));
  return (t && mong && t.startsWith(mong.slice(0, 40))) ? true
    : `doc: ${JSON.stringify(t)} · mong: ${JSON.stringify(mong)}`;
}, 'Chu doc ra phai la cau tra loi nguyen van cua muc do');

/* Rời màn thông tin: cắt tiếng ngay, không đọc nốt. */
await xoaNk();
await trang.evaluate(() => veTrangChinh());
await trang.waitForTimeout(400);
await kiem('roi man thong tin -> cat tieng ngay', async () => {
  const ds = await nk();
  return ds.includes('dungDoc') ? true : `da goi: ${ds.join(' → ')}`;
}, 'Thoat ra la dung giong ngay, khong doc not cau');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑩ — chào hỏi phải được đáp tử tế, không rơi vào câu dự phòng
   ═══════════════════════════════════════════════════════════════════════ */
await kiem('chao hoi -> co cau xa giao, khong phai cau du phong', async () => {
  const r = await trang.evaluate(() => JSON.parse(window.tomTatChoAI('xin chào')));
  if (!r.xa_giao) return 'khong co xa_giao — se roi vao cau du phong cua Medinova';
  return r.xa_giao.includes('chào') ? true : `xa_giao = ${r.xa_giao}`;
}, 'Do may that 27/08: "Xin chao." bi dap bang cau du phong, khach bo di ngay');

await kiem('cau hoi that KHONG bi nham la xa giao', async () => {
  const r = await trang.evaluate(() =>
    JSON.parse(window.tomTatChoAI('xin chào, cho em hỏi fluomizin bảo quản bao nhiêu độ')));
  return (!r.xa_giao && r.muc === 'chac') ? true
    : `xa_giao=${JSON.stringify(r.xa_giao)} muc=${r.muc}`;
}, 'Cau bat dau bang "xin chao" nhung hoi that thi phai vao bo tra cuu');

/* ═══════════════════════════════════════════════════════════════════════
   LUẬT ⑪ — RANH GIỚI CHẾ ĐỘ GIAO TIẾP AI (anh Trường chốt 27/08/2026)

   "Chỉ bật mic và bật AI khi truy cập vào chế độ giao tiếp AI. Khi thoát ra sẽ
    kết thúc giọng nói và tắt mic luôn."

   ⚠ Luật này KHÁC luật ① và ③, đừng gộp: ① và ③ nói về **micro**, luật này nói về
     **quyền mở miệng** của tầng AI. Hai thứ đó không trùng nhau — khách vào màn trò
     chuyện lúc mạng chưa thông thì mic đóng nhưng vẫn gõ chữ hỏi được.
     Cái lỗ mà mấy phép thử dưới đây canh: mô hình trả lời về sau vài giây, khách đã
     bấm "Kết thúc" từ lâu, robot đứng đọc chuyện liều thuốc trên màn chờ.
   ═══════════════════════════════════════════════════════════════════════ */
await trang.evaluate(() => veManCho());
await trang.waitForTimeout(300);
await xoaNk();
await trang.evaluate(() => moChat());
await trang.waitForTimeout(700);

await kiem('vao man Tro chuyen -> goi vaoAI', async () => {
  const ds = await nk();
  return ds.includes('vaoAI') ? true : `khong goi vaoAI. Da goi: ${ds.join(' → ')}`;
}, 'AI chi duoc danh thuc khi khach vao dung man do');

/* ⚠ `choPhepNoi()` là chốt CỬA RA, không phải "đang ở màn nào". Nó đòi HAI điều:
     còn ở màn Giao tiếp AI, VÀ lượt hỏi này chưa bị bỏ. Nên vừa vào màn mà chưa ai
     hỏi gì thì nó phải là false — chưa có câu nào đang chờ để mà nói. */
await kiem('vua vao man, chua ai hoi -> chua co gi de noi', async () => {
  const g = await trang.evaluate(() => CAU.choPhepNoi());
  return g === false ? true : `choPhepNoi=${g}`;
}, 'Chot cua ra doi phai co mot luot hoi dang cho');

await kiem('hoi mot cau -> duoc phep noi', async () => {
  await trang.evaluate(() => hoiNgay('fluomizin là thuốc gì'));
  const g = await trang.evaluate(() => CAU.choPhepNoi());
  return g === true ? true : `choPhepNoi=${g}`;
}, 'Trong man Giao tiep AI, hoi xong thi tang hoi thoai moi duoc mo mieng');
await trang.waitForTimeout(700);

/* Cái lỗ chính: hỏi xong RỜI MÀN NGAY, trước khi câu trả lời kịp về.
   ⚠ ĐẾM Ở window.hienMuc / window.hienCauCuaApp chứ KHÔNG đếm ở CAU.doc: tầng trả
     lời gọi thẳng hai hàm window đó, không đi qua CAU.doc. Đếm nhầm chỗ là phép thử
     luôn luôn xanh mà chẳng canh gì cả. */
await xoaNk();
await trang.evaluate(() => {
  window.__traLoiMuon = 0;
  for (const t of ['hienMuc', 'hienCauCuaApp']) {
    const goc = window[t];
    window[t] = function (...a) { window.__traLoiMuon++; return goc.apply(window, a); };
  }
  hoiNgay('fluomizin bảo quản bao nhiêu độ');
  veManCho();
});
await trang.waitForTimeout(1200);          /* qua 300ms cua gia lap, du de cau tra loi ve */

await kiem('roi man -> goi roiAI', async () => {
  const ds = await nk();
  return ds.includes('roiAI') ? true : `da goi: ${ds.join(' → ')}`;
}, 'Roi man Giao tiep AI phai ha co cho phep noi ben Kotlin, khong chi tat mic');

await kiem('cau tra loi ve MUON -> tang hoi thoai IM HAN', async () => {
  const n = await trang.evaluate(() => window.__traLoiMuon);
  return n === 0 ? true : `tang hoi thoai van tra loi ${n} lan sau khi khach da bo di`;
}, 'Mo hinh tra loi ve sau vai giay — luc do khach da bo di, robot phai IM');

/* ═══════════════════════════════════════════════════════════════════════
   Lỗ chỉ máy thật mới lộ (27/08/2026): bấm "Kết thúc" thì app còn đọc nốt LỜI KẾT
   của Medinova — đo được TÁM GIÂY. Suốt tám giây đó màn hình vẫn là mh-chat nên
   `roiAI()` chưa chạy. Câu trả lời của mô hình về kịp trong khoảng đó sẽ CẮT NGANG
   lời cảm ơn và đọc chuyện liều thuốc.
   ⚠ Phép thử này KHÔNG được gọi veManCho() — phải bấm đúng nút "Kết thúc" thì mới
     tái hiện được khoảng tám giây đó.
   ═══════════════════════════════════════════════════════════════════════ */
await trang.evaluate(() => moChat());
await trang.waitForTimeout(700);
await trang.evaluate(() => {
  window.__traLoiMuon = 0;
  hoiNgay('fluomizin bảo quản bao nhiêu độ');
  ketThuc();                       /* bấm Kết thúc — app bắt đầu đọc lời kết */
});
await trang.waitForTimeout(1200);

await kiem('bam Ket thuc -> bo cau dang cho NGAY', async () => {
  const ds = await nk();
  return ds.includes('boCauDangCho') ? true : `da goi: ${ds.join(' → ')}`;
}, 'Phai thoi cho cau tra loi ngay luc bam, khong doi doc xong loi ket');

await kiem('bam Ket thuc -> cau ve muon KHONG cat ngang loi ket', async () => {
  const n = await trang.evaluate(() => window.__traLoiMuon);
  return n === 0 ? true : `tang hoi thoai van tra loi ${n} lan trong luc doc loi ket`;
}, 'Do may that: tu luc bam Ket thuc toi luc ve man cho mat 8 giay');

await trang.evaluate(() => veManCho());
await trang.waitForTimeout(300);

await kiem('ngoai man Tro chuyen -> KHONG duoc phep noi', async () => {
  const g = await trang.evaluate(() => CAU.choPhepNoi());
  return g === false ? true : `choPhepNoi=${g}`;
}, 'Ra khoi man Giao tiep AI la tang hoi thoai bi cam mo mieng');

await kiem('ngoai man Tro chuyen -> hienMuc khong ve len man hinh', async () => {
  const g = await trang.evaluate(() => window.hienMuc('F1', ''));
  return g === 0 ? true : `hienMuc tra ve ${g}`;
}, 'Cau tra loi ve muon khong duoc ve bong bong cho luot khach sau nhin thay');

/* Du hành và Xem thông tin KHÔNG được đánh thức AI. */
for (const [ten, mo] of [['du hanh', 'moDuHanh'], ['xem thong tin', 'moTin']]) {
  await trang.evaluate(() => veManCho());
  await trang.waitForTimeout(300);
  await xoaNk();
  await trang.evaluate(m => window[m](), mo);
  await trang.waitForTimeout(500);
  await kiem(`man ${ten} -> KHONG danh thuc AI`, async () => {
    const ds = await nk();
    if (ds.includes('vaoAI')) return `da goi vaoAI. Da goi: ${ds.join(' → ')}`;
    const g = await trang.evaluate(() => CAU.choPhepNoi());
    return g === false ? true : `choPhepNoi=${g}`;
  }, 'Chi man Giao tiep AI moi duoc danh thuc mo hinh — man khac thi khong');
}

await trang.evaluate(() => veManCho());
await trang.waitForTimeout(300);

await trinhDuyet.close();

/* ═══════════════════════════════════════════════════════════════════════ */
if (loiJS.length) {
  console.log('\nLoi JavaScript trong trang:');
  loiJS.forEach(x => console.log('  ✗ ' + x));
}
if (hong.length) {
  console.log(`\n✗ ${hong.length} luat HONG:\n`);
  for (const h of hong) {
    console.log(`   ${h.ten}`);
    console.log(`      y dinh: ${h.moTa}`);
    console.log(`      thuc te: ${h.thuc}\n`);
  }
}
const tong = dat + hong.length;
console.log(`${hong.length || loiJS.length ? '✗' : '✓'} DAT ${dat}/${tong} luat tieng noi & du hanh`);
process.exit(hong.length || loiJS.length ? 1 : 0);
