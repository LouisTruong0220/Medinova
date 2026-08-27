# Video biểu cảm — nguồn

Anh Trường gửi ngày **26/08/2026**, thư mục `C:\Users\ADMIN\Downloads\Emoji\`.
Dùng cho **chế độ du hành**: robot đi vòng qua năm điểm, màn hình chiếu mặt cười
trong lúc đi.

| File ở đây | Nguồn | Dùng ở màn |
|---|---|---|
| `vui_01.mp4` | `Emoji/Happy/emoji_happy_01.mp4` | Du hành |
| `vui_02.mp4` | `Emoji/Happy/emoji_happy_02.mp4` | nt |
| `vui_03.mp4` | `Emoji/Happy/emoji_happy_03.mp4` | nt |
| `cho_01.mp4` | `Emoji/Wait/emoji_wait.mp4` | Du hành — lúc robot dừng nghỉ ở mỗi điểm |

Màn chờ của app này **vẫn chiếu ba banner Medinova**, không dùng video — anh Trường
chốt như vậy và giao diện đó giữ nguyên. Bốn clip trên chỉ sống trong chế độ du hành.

## ⚠ ĐÃ CHUYỂN ĐỔI — đừng chép thẳng bản gốc vào đây

Bản gốc là **HEVC (H.265) 1920×1080, có tiếng AAC, 6–7 MB mỗi file**. Cả ba đặc điểm
đó đều hỏng với app này:

1. **HEVC**: WebView của Android **không giải mã được** — thẻ `<video>` nằm im, màn
   hình đen, và **không có lỗi nào được báo**. Máy phát biểu cảm trong app có vòng
   canh gác tự đổi clip khi thấy đồng hồ video không nhích, nên nó sẽ quay vòng bốn
   clip chết liên tục mà nhìn vẫn tưởng "màn hình đen bình thường".
2. **Có tiếng**: clip emoji có track AAC. Tiếng đó phát chồng lên câu chào mừng robot
   đang đọc — đúng thứ chế độ du hành sinh ra để làm.
3. **6–7 MB**: bốn clip là 27 MB nhét vào APK, WebView phải nạp cả file trước khi vẽ.

Lệnh đã dùng (giữ nguyên tỉ lệ 16:9 để phủ kín màn 1920×1080 của Nova, bỏ tiếng):

```bash
ffmpeg -y -i <goc.mp4> -an -vf "scale=1280:720" \
  -c:v libx264 -profile:v main -pix_fmt yuv420p -crf 26 -preset slow \
  -movflags +faststart <dich.mp4>
```

Kết quả: 4 file, tổng **1,5 MB**, h264 yuv420p 1280×720, 10 giây mỗi clip, không tiếng.

⚠ **Đừng scale về 1280×800.** Clip gốc là 16:9; pad về 16:10 rồi lại `contain` lên màn
16:9 thì hình bị thu nhỏ hai lần, mặt robot chỉ còn chiếm nửa màn hình. (1280×800 là
kích thước clip của app lễ tân bệnh viện — clip đó vốn quay ở 16:10.)

`dung-app.py` có **cổng kiểm codec**: file nào trong thư mục này không phải h264 là
script dừng, không sinh app.
