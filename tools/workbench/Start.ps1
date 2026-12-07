param([switch]$Online,[switch]$Verify,[switch]$WithFirstPerson,[string]$FirstPersonJar)
& (Join-Path $PSScriptRoot '../../开发工作台.ps1') @PSBoundParameters
exit $LASTEXITCODE
