param(
    [Parameter(Mandatory=$true)][string]$SelfTestJson,
    [Parameter(Mandatory=$true)][string]$TracePath,
    [Parameter(Mandatory=$true)][string]$OutJson
)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName UIAutomationClient
Add-Type -AssemblyName UIAutomationTypes

$st = Get-Content $SelfTestJson -Raw -Encoding UTF8 | ConvertFrom-Json
$hwnd = [IntPtr]$st.hwnd
$root = [System.Windows.Automation.AutomationElement]::FromHandle($hwnd)
if (-not $root) { throw "AutomationElement.FromHandle returned null" }

$trueCond = [System.Windows.Automation.Condition]::TrueCondition
$all = $root.FindAll([System.Windows.Automation.TreeScope]::Descendants, $trueCond)
$items = @()
foreach ($el in $all) {
    $c = $el.Current
    $isOffscreen = $false
    try { $isOffscreen = $c.IsOffscreen } catch {}
    $items += [PSCustomObject]@{ Name = $c.Name; ControlType = $c.ControlType.ProgrammaticName; ClassName = $c.ClassName; IsKeyboardFocusable = $c.IsKeyboardFocusable; IsOffscreen = $isOffscreen }
}
$visibleButtons = @($items | Where-Object { $_.ControlType -eq "ControlType.Button" -and -not $_.IsOffscreen })
$edits = @($items | Where-Object { $_.ControlType -eq "ControlType.Edit" -and -not $_.IsOffscreen })

function Find-Button([string]$name) {
    $cond = New-Object System.Windows.Automation.AndCondition(
        (New-Object System.Windows.Automation.PropertyCondition([System.Windows.Automation.AutomationElement]::ControlTypeProperty, [System.Windows.Automation.ControlType]::Button)),
        (New-Object System.Windows.Automation.PropertyCondition([System.Windows.Automation.AutomationElement]::NameProperty, $name))
    )
    $btns = $root.FindAll([System.Windows.Automation.TreeScope]::Descendants, $cond)
    foreach ($b in $btns) { if (-not $b.Current.IsOffscreen) { return $b } }
    return $null
}

function Get-TraceText() {
    if (Test-Path $TracePath) { return [System.IO.File]::ReadAllText($TracePath, [System.Text.Encoding]::UTF8) } else { return "" }
}

$results = [ordered]@{}
$results.uia_root_title = $root.Current.Name
$results.visible_button_count = $visibleButtons.Count
$results.edit_count = $edits.Count
$results.edit_names = @($edits | ForEach-Object { $_.Name })
$results.button_names = @($visibleButtons | ForEach-Object { $_.Name })
$results.keyboard_focusable_buttons = @($visibleButtons | Where-Object { $_.IsKeyboardFocusable }).Count
$results.check_edit_present = ($edits.Count -ge 1)
$results.check_buttons_present = ($visibleButtons.Count -ge 6)

$queryChar = [string][char]0x4fa0
$valueOk = $false
if ($edits.Count -ge 1) {
    $targetEdit = $edits[0]
    try {
        $vp = $targetEdit.GetCurrentPattern([System.Windows.Automation.ValuePattern]::Pattern)
        if ($vp -and -not $vp.Current.IsReadOnly) {
            $vp.SetValue($queryChar)
            Start-Sleep -Milliseconds 500
            $valNow = $vp.Current.Value
            $results.valuepattern_readback = $valNow
            $vp.SetValue("")
            Start-Sleep -Milliseconds 300
            $trText = Get-TraceText
            $valueOk = ($valNow -eq $queryChar) -and ($trText.Contains("search_changed"))
        }
    } catch { $results.valuepattern_error = $_.Exception.Message }
}
$results.check_valuepattern_search = $valueOk

$labelNovel = (-join @([char]0x5c0f,[char]0x8bf4))
$labelComic = (-join @([char]0x6f2b,[char]0x753b))
$labelAll = (-join @([char]0x5168,[char]0x90e8))
$invokeResults = @{}
foreach ($label in @($labelNovel, $labelComic, $labelAll)) {
    $btn = Find-Button $label
    if ($btn) {
        try {
            $before = (Get-TraceText).Length
            $ip = $btn.GetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern)
            $ip.Invoke()
            Start-Sleep -Milliseconds 450
            $tr = Get-TraceText
            $invokeResults[$label] = ($tr.Length -gt $before)
        } catch { $invokeResults[$label] = $false; $results["invoke_err_" + $label] = $_.Exception.Message }
    } else { $invokeResults[$label] = $false }
}
$results.invoke_results = $invokeResults
$results.check_invoke_buttons = ($invokeResults[$labelNovel] -and $invokeResults[$labelComic] -and $invokeResults[$labelAll])
Start-Sleep -Milliseconds 300
$trAll = Get-TraceText
foreach ($id in @(205, 206, 204)) { if (-not $trAll.Contains('"id":' + $id)) { $results.check_invoke_buttons = $false } }

$ok = $results.check_edit_present -and $results.check_buttons_present -and $results.check_valuepattern_search -and $results.check_invoke_buttons
$results.ok = $ok
$results.note = "Tested via UIAutomationClient (same UIA provider contract as Narrator/NVDA). No mouse/keyboard simulation, no voice Narrator audio launched (avoid disturbing user)."
$outObj = [PSCustomObject]$results
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText($OutJson, ($outObj | ConvertTo-Json -Depth 6), $utf8NoBom)
if ($ok) { Write-Output "UIA_VERIFY_OK" } else { Write-Output "UIA_VERIFY_FAIL" }