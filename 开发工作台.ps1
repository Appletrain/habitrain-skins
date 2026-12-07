param([switch]$Online,[switch]$Verify,[switch]$WithFirstPerson,[string]$FirstPersonJar)
$workbenchResultPath = Join-Path $PSScriptRoot 'build/workbench-client-result.txt'
if ($Verify -and (Test-Path -LiteralPath $workbenchResultPath)) { Remove-Item -LiteralPath $workbenchResultPath }
Write-Host '正在启动皮肤开发工作台；关闭客户端后会检查本次 Java 进程退出。'
Write-Host '修改资源后自动重载。Esc 进入本地世界，F8 重新打开工作台。'
$workbenchArguments = @('-I','tools/workbench.gradle','runClient')
if (-not $Online) { $workbenchArguments += '--offline' }
if ($Verify) { $workbenchArguments += '-PworkbenchSmoke' }
if ($WithFirstPerson) {
    if (-not $FirstPersonJar) {
        $workbenchFirstPersonCandidates = @(
            (Join-Path $PSScriptRoot 'build/smoke-inputs/firstperson-fabric-2.7.1-mc1.21.1.jar'),
            (Join-Path $PSScriptRoot '../临时/[更真实的第一人称模型] firstperson-fabric-2.7.1-mc1.21.1.jar'),
            (Join-Path $PSScriptRoot '../临时/firstperson-fabric-2.7.1-mc1.21.1.jar')
        )
        $FirstPersonJar = $workbenchFirstPersonCandidates | Where-Object { Test-Path -LiteralPath $_ -PathType Leaf } | Select-Object -First 1
    }
    if (-not $FirstPersonJar) { throw '缺少 FirstPerson Model 的 Fabric 1.21.1 JAR；使用 -FirstPersonJar 指定本工作区中的文件。' }
    if (-not [IO.Path]::IsPathRooted($FirstPersonJar)) { $FirstPersonJar = Join-Path $PSScriptRoot $FirstPersonJar }
    $FirstPersonJar = [IO.Path]::GetFullPath($FirstPersonJar)
    $workbenchWorkspacePath = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')) + [IO.Path]::DirectorySeparatorChar
    if (-not $FirstPersonJar.StartsWith($workbenchWorkspacePath,[StringComparison]::OrdinalIgnoreCase) -or
        $FirstPersonJar.StartsWith((Join-Path $workbenchWorkspacePath 'backup') + [IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)) { throw 'FirstPerson JAR 必须在允许的工作区中。' }
    $workbenchArguments += @('-PwithFirstPerson',('-PfirstPersonJar=' + $FirstPersonJar))
}
& (Join-Path $PSScriptRoot 'tools/workbench/Invoke-Gradle.ps1') -GradleArguments $workbenchArguments
if ($LASTEXITCODE -eq 0 -and $Verify) {
    if (-not (Test-Path -LiteralPath $workbenchResultPath) -or (Get-Content -LiteralPath $workbenchResultPath -Raw) -notmatch '^WORKBENCH_CLIENT_OK') {
        Write-Error '客户端自动验证未完成；检查 build/workbench-run/logs/latest.log。'
        exit 3
    }
}
exit $LASTEXITCODE
