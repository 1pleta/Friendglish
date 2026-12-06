[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$Changes,
    [Parameter(Mandatory)][string]$Output,
    [string]$BuildTools = (Join-Path $env:ANDROID_HOME 'build-tools\35.0.0')
)
$ErrorActionPreference = 'Stop'
$Apk = (Resolve-Path -LiteralPath $Apk).Path
$certificate = & (Join-Path $BuildTools 'apksigner.bat') verify --print-certs $Apk
if ($LASTEXITCODE -or ($certificate -notcontains 'Signer #1 certificate SHA-256 digest: be6011deeb66530b8da8580a7127830d0c6fa96b0247deaeb208d667122ea3eb')) {
    throw 'Invalid signature or incompatible Friendglish certificate'
}
$info = & (Join-Path $BuildTools 'aapt.exe') dump badging $Apk
if ($LASTEXITCODE -or $info[0] -notmatch "^package: name='org\.friendglish\.reader' versionCode='([0-9]+)' versionName='([0-9]+(?:\.[0-9]+){2,3})'") {
    throw 'Invalid Friendglish package or version'
}
$metadata = [ordered]@{
    versionCode = [int]$Matches[1]
    version = $Matches[2]
    notes = $Changes
    size = (Get-Item -LiteralPath $Apk).Length
    sha256 = (Get-FileHash -LiteralPath $Apk -Algorithm SHA256).Hash.ToLowerInvariant()
}
$null = New-Item -ItemType Directory -Path $Output -Force
$target = [IO.Path]::GetFullPath((Join-Path $Output 'Friendglish-android.apk'))
if ($Apk -ne $target) { Copy-Item -LiteralPath $Apk -Destination $target -Force }
[IO.File]::WriteAllText((Join-Path $Output 'android-update.json'), ($metadata | ConvertTo-Json), [Text.UTF8Encoding]::new($false))

