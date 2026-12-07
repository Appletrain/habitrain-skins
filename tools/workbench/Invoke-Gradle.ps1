param([Parameter(Mandatory=$true)][string[]]$GradleArguments)
$ErrorActionPreference = 'Stop'
$workbenchProject = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$workbenchWorkspace = [IO.Path]::GetFullPath((Join-Path $workbenchProject '..'))
if (-not $workbenchProject.StartsWith($workbenchWorkspace + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) { throw 'Invalid project boundary' }
$workbenchRun = Join-Path $workbenchProject ('build/workbench-process/' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $workbenchRun -Force | Out-Null
$workbenchArgsFile = Join-Path $workbenchRun 'arguments.json'
$workbenchArguments = @($GradleArguments)
if ($workbenchArguments -notcontains '--no-daemon') { $workbenchArguments += '--no-daemon' }
$workbenchArguments += @('--gradle-user-home', (Join-Path $workbenchWorkspace '.gradle-user-home'))
ConvertTo-Json -InputObject $workbenchArguments | Set-Content -LiteralPath $workbenchArgsFile -Encoding utf8
$workbenchDriver = Join-Path $workbenchRun 'driver.ps1'
@'
param([string]$Project,[string]$ArgumentsFile)
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $Project
$workbenchTemporary = Join-Path $Project '../.gradle-build-tmp'
New-Item -ItemType Directory -Path $workbenchTemporary -Force | Out-Null
$env:TEMP = $workbenchTemporary
$env:TMP = $workbenchTemporary
$workbenchWrapperArguments = @(Get-Content -LiteralPath $ArgumentsFile -Raw | ConvertFrom-Json)
& (Join-Path $Project 'gradlew.ps1') @workbenchWrapperArguments
exit $LASTEXITCODE
'@ | Set-Content -LiteralPath $workbenchDriver -Encoding utf8
$workbenchOutput = Join-Path $workbenchRun 'stdout.log'
$workbenchErrors = Join-Path $workbenchRun 'stderr.log'
$workbenchOwned = @{}
$workbenchResult = 1
$workbenchCleanupConfirmed = $true
$workbenchChild = $null
try {
    # A hidden helper prevents a second console window; all output is retained below.
    $workbenchHostExe = (Get-Process -Id $PID).Path
    $workbenchChild = Start-Process -FilePath $workbenchHostExe -WindowStyle Hidden -PassThru `
        -ArgumentList @('-NoProfile','-File', ('"' + $workbenchDriver + '"'), ('"' + $workbenchProject + '"'), ('"' + $workbenchArgsFile + '"')) `
        -RedirectStandardOutput $workbenchOutput -RedirectStandardError $workbenchErrors
    $workbenchTree = [Collections.Generic.HashSet[int]]::new()
    [void]$workbenchTree.Add($workbenchChild.Id)
    while (-not $workbenchChild.HasExited) {
        $workbenchProcesses = @(Get-CimInstance Win32_Process -ErrorAction Stop)
        do {
            $workbenchAdded = $false
            foreach ($workbenchProcess in $workbenchProcesses) {
                if ($workbenchTree.Contains([int]$workbenchProcess.ParentProcessId) -and $workbenchTree.Add([int]$workbenchProcess.ProcessId)) { $workbenchAdded = $true }
                if ($workbenchTree.Contains([int]$workbenchProcess.ProcessId) -and $workbenchProcess.Name -in @('java.exe','javaw.exe')) {
                    $workbenchOwned[[int]$workbenchProcess.ProcessId] = @{ CreationDate=$workbenchProcess.CreationDate; CommandLine=$workbenchProcess.CommandLine }
                }
            }
        } while ($workbenchAdded)
        Start-Sleep -Milliseconds 300
        $workbenchChild.Refresh()
    }
    $workbenchChild.WaitForExit()
    $workbenchResult = $workbenchChild.ExitCode
} finally {
    if ($workbenchChild -and -not $workbenchChild.HasExited) {
        Write-Warning 'Gradle wrapper is still running; cleanup cannot be confirmed.'
        $workbenchCleanupConfirmed = $false
    }
    $workbenchRemaining = @()
    for ($workbenchAttempt=0; $workbenchAttempt -lt 40; $workbenchAttempt++) {
        try {
            $workbenchRemaining = @(Get-CimInstance Win32_Process -ErrorAction Stop | Where-Object {
                $workbenchOwned.ContainsKey([int]$_.ProcessId) -and $_.CreationDate -eq $workbenchOwned[[int]$_.ProcessId].CreationDate
            })
        } catch { $workbenchCleanupConfirmed = $false; Write-Warning $_; break }
        if ($workbenchRemaining.Count -eq 0) { break }
        Start-Sleep -Milliseconds 300
    }
    if ($workbenchRemaining.Count -gt 0) {
        $workbenchCleanupConfirmed = $false
        Write-Warning 'Owned Java processes remain. Do not kill Java by name; inspect this manifest and wrapper --status first.'
        $workbenchRemaining | Select-Object ProcessId,ParentProcessId,CommandLine | Format-List
    }
    $workbenchSerializableOwned = @{}
    foreach ($workbenchKey in $workbenchOwned.Keys) { $workbenchSerializableOwned[[string]$workbenchKey] = $workbenchOwned[$workbenchKey] }
    [pscustomobject]@{ Result=$workbenchResult; CleanupConfirmed=$workbenchCleanupConfirmed; Owned=$workbenchSerializableOwned; Remaining=@($workbenchRemaining.ProcessId) } |
        ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $workbenchRun 'result.json') -Encoding utf8
    if (Test-Path -LiteralPath $workbenchOutput) { Get-Content -LiteralPath $workbenchOutput }
    if (Test-Path -LiteralPath $workbenchErrors) { Get-Content -LiteralPath $workbenchErrors }
    Write-Output "GRADLE_RESULT=$workbenchResult JAVA_CLEANUP_CONFIRMED=$workbenchCleanupConfirmed PROCESS_RECORD=$workbenchRun"
}
if ($workbenchResult -eq 0 -and -not $workbenchCleanupConfirmed) { exit 2 }
exit $workbenchResult
