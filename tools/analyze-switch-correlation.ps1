param(
    [Parameter(Mandatory = $true)][string]$Log
)

$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath $Log)) { throw "log not found: $Log" }

$lines = Get-Content -LiteralPath $Log -Encoding UTF8
$switch = @()
$ticks = @{}
$sources = @{}

foreach ($line in $lines) {
    if ($line -match '\[SwitchCorr\] epoch=(\d+) before=(\d+) after=(\d+) added=(-?\d+) kept=(\d+) dropped=(\d+)') {
        $switch += [pscustomobject]@{
            Epoch   = [int]$Matches[1]
            Before  = [int]$Matches[2]
            After   = [int]$Matches[3]
            Added   = [int]$Matches[4]
            Kept    = [int]$Matches[5]
            Dropped = [int]$Matches[6]
        }
    }
    elseif ($line -match '\[SwitchCorr\] tick epoch=(\d+) pending=(\d+) enqueued=(\d+) sent=(\d+)') {
        $epoch = [int]$Matches[1]
        $enq = [int]$Matches[3]
        if (-not $ticks.ContainsKey($epoch)) { $ticks[$epoch] = [pscustomobject]@{ Epoch = $epoch; Samples = 0; Enqueued = 0; MaxEnqueued = 0; Sent = 0 } }
        $entry = $ticks[$epoch]
        $entry.Samples++
        $entry.Enqueued += $enq
        $entry.Sent += [int]$Matches[4]
        if ($enq -gt $entry.MaxEnqueued) { $entry.MaxEnqueued = $enq }
    }
    elseif ($line -match '\[SwitchCorr\] source epoch=(\d+) enqueued=\d+ frame=(.+)$') {
        $key = $Matches[2].Trim()
        if (-not $sources.ContainsKey($key)) { $sources[$key] = 0 }
        $sources[$key]++
    }
}

"== 切帧前后积压 =="
if ($switch.Count -eq 0) {
    "（日志中没有 [SwitchCorr] epoch=... 行）"
} else {
    $switch | Sort-Object Epoch | Format-Table -AutoSize | Out-String | Write-Output
    $ratio = $switch | ForEach-Object { if ($_.Kept -gt 0) { [math]::Round($_.After / $_.Kept, 2) } else { 0 } }
    "after/kept 比值：$($ratio -join ', ')"
}

"`n== 逐 tick 入队（按 epoch） =="
if ($ticks.Count -eq 0) {
    "（没有 [SwitchCorr] tick 行）"
} else {
    $ticks.Values | Sort-Object Epoch | Format-Table -AutoSize | Out-String | Write-Output
}

"`n== 入队来源 Top 20 =="
if ($sources.Count -eq 0) {
    "（没有 [SwitchCorr] source 行；可能采样未命中或未开启）"
} else {
    $sources.GetEnumerator() | Sort-Object Value -Descending | Select-Object -First 20 |
        ForEach-Object { "{0,6}  {1}" -f $_.Value, $_.Key } | Write-Output
}

"`n== 判定提示 =="
if ($switch.Count -gt 0) {
    $last = $switch | Sort-Object Epoch | Select-Object -Last 1
    if ($last.Kept -gt 0 -and $last.After -gt 2 * $last.Kept) {
        "after 明显大于 kept（$($last.After) vs $($last.Kept)）：大量列在切帧后重新入队。"
    } elseif ($last.After -le 2 * [math]::Max(1, $last.Kept)) {
        "after 与 kept 同量级：更像是旧积压集中发送，而不是全量重新入队。"
    }
}
