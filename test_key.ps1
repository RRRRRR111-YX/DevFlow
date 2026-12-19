# DevFlow API Key 诊断脚本
# 用法: .\test_key.ps1
$key = $env:ZHIPU_API_KEY
if (-not $key) {
    Write-Output "[FAIL] 未设置环境变量 ZHIPU_API_KEY"
    exit 1
}
Write-Output ("Key 长度: {0}  开头4位: {1}  结尾4位: {2}" -f $key.Length, $key.Substring(0, 4), $key.Substring($key.Length - 4))

$headers = @{
    "Content-Type"  = "application/json"
    "Authorization" = "Bearer $key"
}
$body = '{"model":"glm-4-flash","messages":[{"role":"user","content":"hi"}]}'

try {
    $resp = Invoke-RestMethod -Uri "https://open.bigmodel.cn/api/paas/v4/chat/completions" `
        -Method Post -Headers $headers `
        -Body ([System.Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 60
    Write-Output "[SUCCESS] API 调用成功!"
    Write-Output ("模型回复: " + $resp.choices[0].message.content)
} catch {
    Write-Output "[FAIL] API 调用失败"
    $resp2 = $_.Exception.Response
    if ($resp2 -ne $null) {
        Write-Output ("HTTP 状态码: {0}" -f [int]$resp2.StatusCode)
        $stream = $resp2.GetResponseStream()
        $reader = New-Object System.IO.StreamReader($stream, [System.Text.Encoding]::UTF8)
        Write-Output ("响应详情: " + $reader.ReadToEnd())
    } else {
        Write-Output ("错误信息: {0}" -f $_.Exception.Message)
    }
}

