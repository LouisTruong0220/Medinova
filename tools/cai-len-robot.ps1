<#
    Cài app đại sứ Medinova lên robot GreetingBot Nova.

        .\cai-len-robot.ps1                       # cáp USB — tự nhận, không cần IP
        .\cai-len-robot.ps1 -Ip 192.168.1.50      # qua Wi-Fi
        .\cai-len-robot.ps1 -ChiKiemTra           # chỉ xem máy đang có gì, không cài
        .\cai-len-robot.ps1 -LayNhatKy            # kéo nhật ký câu hỏi về máy tính

    KHÔNG cần đẩy media riêng: ba tấm banner và toàn bộ 37 cặp hỏi–đáp đã nằm trong
    APK (assets/). Khác app lễ tân bệnh viện — bên đó video biểu cảm nặng nên phải
    để ngoài thẻ nhớ.

    Robot phải BẬT "Gỡ lỗi lâu dài" và ĐÃ KHỞI ĐỘNG LẠI thì adb mới thấy.
    Bật mỗi "Gỡ lỗi" thôi thì mất sau khi reboot.

    ⚠ Phải dùng adb của Android SDK (1.0.41). Bản C:\Windows\adb.exe là adb 1.0.39
      của PUDU, lệch phiên bản với adb server nên hai bên giết tiến trình của nhau.
#>
param(
    [string]$Ip,
    [switch]$ChiKiemTra,
    [switch]$LayNhatKy
)

$ErrorActionPreference = "Stop"
$Goc = Split-Path -Parent $PSScriptRoot
$Apk = Join-Path $Goc "android\app\build\outputs\apk\debug\app-debug.apk"
$Goi = "vn.roboworld.medinova"

$AdbExe = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $AdbExe)) {
    Write-Host "Khong thay adb 1.0.41 cua Android SDK — dung tam ban tren PATH" -ForegroundColor Yellow
    $AdbExe = "adb"
}
function Adb { & $AdbExe @args }

function Buoc($n, $chu) { Write-Host "`n[$n] $chu" -ForegroundColor Cyan }
function Loi($chu)      { Write-Host "  x $chu" -ForegroundColor Red }
function Xong($chu)     { Write-Host "  OK $chu" -ForegroundColor Green }

# ── 1. Kết nối ────────────────────────────────────────────────
Buoc 1 "Ket noi robot"
if ($Ip) { Adb connect "${Ip}:5555" | Write-Host }
else     { Write-Host "  Dung cap USB (cam vao cong o PHAN DAU robot)" }

$ds = (Adb devices) -split "`n" | Where-Object { $_ -match "\sdevice$" }
if (-not $ds) {
    Loi "Khong thay robot nao."
    Write-Host @"
  Kiem tra lai:
   - Robot da bat 'Go loi lau dai' va DA KHOI DONG LAI chua?
   - May tinh va robot co cung mang Wi-Fi khong?
   - Dia chi IP co dung khong? Xem trong Cai dat cua robot.
"@ -ForegroundColor Yellow
    exit 1
}
Xong "Da ket noi: $($ds -join ', ')"

$rom = (Adb shell "getprop ro.build.display.id").Trim()
$sn  = (Adb shell "getprop ro.serialno").Trim()
Write-Host "  SN may  : $sn"
Write-Host "  Ban ROM : $rom"

# ── 2. Nhật ký (nếu chỉ cần lấy về) ───────────────────────────
if ($LayNhatKy) {
    Buoc 2 "Keo nhat ky cau hoi ve may tinh"
    $dich = Join-Path $Goc "nhat-ky"
    New-Item -ItemType Directory -Force $dich | Out-Null
    Adb pull "/sdcard/Android/data/$Goi/files/nhat-ky" $dich | Write-Host
    Xong "Nhat ky o: $dich"
    Write-Host @"

  LUU Y RIENG TU: file nay ghi lai cau khach hoi o mot gian hang thuoc phu khoa.
  Dung de hieu chinh xong thi XOA, dung de ton tren may, va dung gui ra ngoai
  khi chua hoi anh Truong va Medinova.
"@ -ForegroundColor Yellow
    exit 0
}

# ── 3. Xem app đang cài ───────────────────────────────────────
Buoc 3 "Kiem tra app tren may"
$dangCo = (Adb shell "pm list packages $Goi").Trim()
if ($dangCo) { Write-Host "  Da cai: $dangCo" } else { Write-Host "  Chua cai lan nao" }

if ($ChiKiemTra) { exit 0 }

# ── 4. Cài APK ────────────────────────────────────────────────
Buoc 4 "Cai app"
if (-not (Test-Path $Apk)) {
    Loi "Chua co file APK."
    Write-Host "  Build truoc bang:  .\tools\build-apk.ps1" -ForegroundColor Yellow
    exit 1
}
$mb = [math]::Round((Get-Item $Apk).Length / 1MB, 2)
Write-Host "  $Apk ($mb MB)"
Adb install -r $Apk | Write-Host

# ── 5. Việc cuối ──────────────────────────────────────────────
Write-Host "`n--------------------------------------------" -ForegroundColor DarkGray
Write-Host "VIEC CUOI — lam tren man hinh robot:" -ForegroundColor Yellow
Write-Host "  1. Mo app 'Dai su Medinova' bang cach bam bieu tuong tren RobotOS Home."
Write-Host "     KHONG mo bang 'am start' hay bang nut Run cua Android Studio — lam vay"
Write-Host "     thi RobotApi tra handleApiDisabled, robot MAT GIONG NOI ma khong bao loi."
Write-Host "  2. Cho ~5 giay: nut micro chi hien ra sau khi mo hinh tra loi that."
Write-Host "     Khong hien = duong len dam may chua thong, van go chu de hoi duoc."
Write-Host "  3. Tu kiem — noi cap USB roi go:"
Write-Host "       adb logcat -s MedApp MedTraLoi MedRobot MedWeb"
Write-Host "     Noi vao robot phai thay dong 'Khach noi: ...'. Mat dong do la mat mic."
Write-Host "--------------------------------------------`n" -ForegroundColor DarkGray
