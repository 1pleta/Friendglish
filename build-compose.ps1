$ErrorActionPreference = 'Stop'
Push-Location (Join-Path $PSScriptRoot 'compose')
try {
    & .\gradlew.bat desktopTest createDistributable
    if ($LASTEXITCODE) {throw "Gradle failed ($LASTEXITCODE)"}
    $app = 'build\compose\binaries\main\app\Friendglish'
    if (!(Test-Path "$app\Friendglish.exe")) { throw 'Launcher missing' }
    $dist = New-Item -ItemType Directory -Force "$PSScriptRoot\dist"
    Compress-Archive "$app" "$dist\Friendglish-v0.3.0.12-win-x64.zip" -Force
} finally { Pop-Location }
