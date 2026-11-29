param(
    [Parameter(Mandatory = $true)]
    [string] $PaymentCode,

    [Parameter(Mandatory = $true)]
    [ValidateRange(1, 999999999999)]
    [long] $Amount,

    [string] $ApiBase = 'http://127.0.0.1:8080'
)

$ErrorActionPreference = 'Stop'
$PaymentCode = $PaymentCode.Trim().ToUpperInvariant()
if ($PaymentCode -cnotmatch '^LYRA[0-9A-F]{16}$') {
    throw 'Mã phải là LYRA và 16 ký tự 0-9 hoặc A-F. Hãy sao chép mã trên trang QR; chữ O rất dễ nhầm với số 0.'
}
if ($PaymentCode.ToUpperInvariant() -eq 'LYRA0123456789ABCDEF') {
    throw 'Đây là mã ví dụ trong README. Hãy nhập mã thanh toán của đơn đang hiển thị QR.'
}
$envPath = Join-Path $PSScriptRoot '..\.env'
if (-not (Test-Path -LiteralPath $envPath)) {
    throw 'Không tìm thấy .env của backend.'
}

$settings = @{}
foreach ($line in Get-Content -LiteralPath $envPath -Encoding UTF8) {
    if ($line -match '^\s*([A-Z][A-Z0-9_]*)\s*=\s*(.*)$') {
        $value = $Matches[2].Trim()
        if ($value.Length -ge 2 -and
            (($value.StartsWith('"') -and $value.EndsWith('"')) -or
             ($value.StartsWith("'") -and $value.EndsWith("'")))) {
            $value = $value.Substring(1, $value.Length - 2)
        }
        $settings[$Matches[1]] = $value
    }
}

foreach ($name in @('SEPAY_WEBHOOK_SECRET', 'SEPAY_ACCOUNT_NUMBER', 'SEPAY_BANK_CODE')) {
    if ([string]::IsNullOrWhiteSpace($settings[$name])) {
        throw "Thiếu $name trong .env của backend."
    }
}

try {
    $baseUri = [Uri]::new($ApiBase.TrimEnd('/') + '/')
} catch {
    throw 'ApiBase phải là URL HTTP trên máy local, ví dụ http://127.0.0.1:8080.'
}
if ($baseUri.Scheme -ne 'http' -or $baseUri.Host -notin @('127.0.0.1', 'localhost', '::1') -or
    $baseUri.AbsolutePath -ne '/' -or $baseUri.Query -or $baseUri.Fragment -or $baseUri.UserInfo) {
    throw 'Script chỉ gửi webhook đến HTTP trên máy local.'
}

$code = $PaymentCode.ToUpperInvariant()
$transactionId = ([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() * 1000) +
    (Get-Random -Minimum 0 -Maximum 1000)
$payload = [ordered]@{
    gateway = $settings['SEPAY_BANK_CODE']
    transactionDate = (Get-Date).ToString('yyyy-MM-dd HH:mm:ss')
    accountNumber = $settings['SEPAY_ACCOUNT_NUMBER']
    subAccount = ''
    code = $code
    content = $code
    transferType = 'in'
    description = $code
    transferAmount = $Amount
    referenceCode = "LOCALTEST$transactionId"
    accumulated = 0
    id = $transactionId
} | ConvertTo-Json -Compress

$utf8 = [System.Text.Encoding]::UTF8
$body = $utf8.GetBytes($payload)
$timestamp = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds().ToString()
$hmac = [System.Security.Cryptography.HMACSHA256]::new($utf8.GetBytes($settings['SEPAY_WEBHOOK_SECRET']))
try {
    $signed = $utf8.GetBytes("$timestamp.") + $body
    $signature = [BitConverter]::ToString($hmac.ComputeHash($signed)).Replace('-', '').ToLowerInvariant()
} finally {
    $hmac.Dispose()
}

$endpoint = [Uri]::new($baseUri, 'api/v1/payments/sepay/webhook')
try {
    $response = Invoke-WebRequest -UseBasicParsing -Uri $endpoint -Method Post -Body $body -ContentType 'application/json' -Headers @{
        'X-SePay-Timestamp' = $timestamp
        'X-SePay-Signature' = "sha256=$signature"
    }
} catch {
    $status = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 'không kết nối được' }
    throw "Webhook trả về $status. Kiểm tra backend đã chạy và đã nạp lại SEPAY_WEBHOOK_SECRET."
}

if ([int]$response.StatusCode -ne 201) {
    throw "Webhook trả về HTTP $([int]$response.StatusCode), mong đợi 201."
}

Write-Host "Đã gửi giao dịch thử $transactionId cho mã $code, số tiền $Amount VND."
Write-Host 'Đợi tối đa 10 giây để trang QR cập nhật. HTTP 201 chỉ xác nhận webhook đã nhận request; nếu đơn vẫn chưa PAID, kiểm tra mã, số tiền và tài khoản ngân hàng.'
