$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $out = Join-Path $PSScriptRoot 'dist/Friendglish-v0.2.2-win-x64'
    New-Item -ItemType Directory -Force $out | Out-Null
    if (dotnet --list-sdks | Where-Object { $_ -match '^10\.' }) {
        dotnet publish src/Friendglish.csproj -c Release -r win-x64 --self-contained true -o $out
        if ($LASTEXITCODE -ne 0) { throw 'Publishing failed.' }
    } else {
        & "$PSScriptRoot/tools/build-offline.ps1" -out $out
    }
    Copy-Item LICENSE,THIRD_PARTY_NOTICES.md -Destination $out
    $lic = Join-Path (Split-Path (Get-Command dotnet).Source) 'ThirdPartyNotices.txt'
    if (Test-Path $lic) { Copy-Item $lic (Join-Path $out 'DOTNET-ThirdPartyNotices.txt') }
    New-Item -ItemType Directory -Force dist | Out-Null
    $archive = Join-Path $PSScriptRoot 'dist/Friendglish-v0.2.2-win-x64.zip'
    Compress-Archive -Path "$out/*" -DestinationPath $archive -Force
    Write-Output $archive
} finally { Pop-Location }