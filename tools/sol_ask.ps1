param(
    [Parameter(Mandatory = $true)][string]$PromptFile,
    [Parameter(Mandatory = $true)][string]$OutFile,
    [string]$Model = 'gpt-6.2-sol',
    [string]$Effort = 'high',
    [int]$MaxTokens = 16000
)

# Calls the OpenAI Responses API through the user's local proxy.
# The key is read from %USERPROFILE%\.dsh-secrets\openai.key and never printed.

$ErrorActionPreference = 'Stop'
$env:HTTPS_PROXY = 'http://127.0.0.1:17891'
$env:HTTP_PROXY = 'http://127.0.0.1:17891'
$key = (Get-Content "$env:USERPROFILE\.dsh-secrets\openai.key" -Raw).Trim()
$base = 'https://api.openai.com/v1'
$baseFile = "$env:USERPROFILE\.dsh-secrets\openai.base"
if (Test-Path $baseFile) {
    $base = (Get-Content $baseFile -Raw).Trim()
}

$prompt = Get-Content $PromptFile -Raw -Encoding UTF8
$escaped = $prompt.Replace('\', '\\').Replace('"', '\"').Replace("`r", '').Replace("`n", '\n').Replace("`t", '\t')
# PowerShell 5.1's ConvertTo-Json wraps long strings in {"value": ...}; build the body by hand.
$payload = '{"model":"' + $Model + '","input":"' + $escaped + '","reasoning":{"effort":"' + $Effort +
    '"},"max_output_tokens":' + $MaxTokens + ',"store":false}'

$bodyFile = [System.IO.Path]::GetTempFileName()
[System.IO.File]::WriteAllText($bodyFile, $payload, (New-Object System.Text.UTF8Encoding($false)))

$headers = @("-H", "Authorization: Bearer $key", "-H", "Content-Type: application/json")
$args = @('-sS', '-m', '900', "$base/responses", '--data-binary', "@$bodyFile") + $headers
$response = & curl.exe @args
Remove-Item $bodyFile -Force

$obj = $response | ConvertFrom-Json
if ($obj.error) {
    throw "API error: $($obj.error.message)"
}

$text = $obj.output_text
if (-not $text) {
    $text = ($obj.output | Where-Object { $_.type -eq 'message' } | ForEach-Object {
        $_.content | Where-Object { $_.type -eq 'output_text' } | ForEach-Object { $_.text }
    }) -join "`n"
}
if (-not $text) { throw "empty response" }

[System.IO.File]::WriteAllText($OutFile, $text, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "written: $OutFile ($($text.Length) chars, model=$($obj.model))"
