[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Version,
    [Parameter(Mandatory)][string]$PrivateKey,
    [Parameter(Mandatory)][string]$Changes,
    [string]$MinimumVersion='0.3.0.6',
    [string]$Previous,
    [string]$BuiltApp,
    [string]$Output=(Join-Path $PSScriptRoot 'dist'),
    [string]$OpenSSL='openssl'
)
$ErrorActionPreference='Stop'
if($Version -notmatch '^(0|[1-9]\d{0,5})(\.(0|[1-9]\d{0,5})){2,3}$' -or [version]$Version -lt [version]$MinimumVersion){throw 'Invalid release version'}
$PrivateKey=(Resolve-Path -LiteralPath $PrivateKey).Path
$outDir=[IO.Path]::GetFullPath((Join-Path $Output ("v"+$Version)))
if(Test-Path -LiteralPath $outDir){throw "Choose a fresh output directory: $outDir"}
if(!$BuiltApp){
    Push-Location (Join-Path $PSScriptRoot compose)
    try { & .\gradlew.bat desktopTest createDistributable; if($LASTEXITCODE){throw 'Build failed'} }
    finally {Pop-Location}
    $BuiltApp=Join-Path $PSScriptRoot 'compose\build\compose\binaries\main\app\Friendglish'
}
$app=(Resolve-Path -LiteralPath $BuiltApp).Path
if(!(Test-Path "$app\app\Friendglish.cfg") -or !(Test-Path "$app\Friendglish.exe")){throw 'Expected jpackage app image'}
if($PrivateKey.StartsWith($app+'\',[StringComparison]::OrdinalIgnoreCase) -or $PrivateKey.StartsWith($PSScriptRoot+'\',[StringComparison]::OrdinalIgnoreCase)){throw 'Keep signing keys outside source and distribution'}
if($outDir.StartsWith($app+'\',[StringComparison]::OrdinalIgnoreCase)){throw 'Output overlaps installation'}
$null=New-Item -ItemType Directory -Path $outDir -Force
$utf8=[Text.UTF8Encoding]::new($false)
[IO.File]::WriteAllText("$app\version.txt",$Version,$utf8)
$prefix="https://github.com/1pleta/Friendglish/releases/download/v$Version/"
$changedBytes=[long]0
$files=foreach($f in (Get-ChildItem $app -File -Recurse | Sort-Object FullName)){
    $name=$f.FullName.Substring($app.Length+1).Replace('\','/')
    if($name -notmatch '^(Friendglish\.exe|version\.txt|(?:app|runtime)/.+)$'){throw "Unexpected app content: $name"}
    $hash=(Get-FileHash -LiteralPath $f.FullName).Hash.ToLowerInvariant()
    $asset="$outDir\$hash.bin"
    if(!(Test-Path -LiteralPath $asset)){Copy-Item -LiteralPath $f.FullName -Destination $asset}
    $same=$false
    if($Previous){
        $old=Join-Path $Previous $name
        $same=(Test-Path -LiteralPath $old -PathType Leaf) -and ((Get-FileHash -LiteralPath $old).Hash -eq $hash)
    }
    if(!$same){$changedBytes+=$f.Length}
    [ordered]@{path=$name;size=$f.Length;sha256=$hash;url=$prefix+$hash+'.bin'}
}
Compress-Archive -Path $app -DestinationPath "$outDir\Friendglish-win-x64.zip"
$zip=Get-Item "$outDir\Friendglish-win-x64.zip"
$manifest=[ordered]@{version=$Version;minimumVersion=$MinimumVersion;changelog=$Changes;fullUrl=$prefix+$zip.Name;fullSize=$zip.Length;fullSha256=(Get-FileHash $zip.FullName).Hash.ToLowerInvariant();files=@($files)}
$manifestPath="$outDir\update-manifest.json"
[IO.File]::WriteAllText($manifestPath,($manifest|ConvertTo-Json -Depth 5 -Compress),$utf8)
& $OpenSSL pkeyutl -sign -rawin -inkey $PrivateKey -in $manifestPath -out "$outDir\update-manifest.sig"
if($LASTEXITCODE){throw 'Signature failed'}
& $OpenSSL pkeyutl -verify -rawin -pubin -inkey "$PSScriptRoot\compose\src\desktopMain\resources\update-public.der" -keyform DER -in $manifestPath -sigfile "$outDir\update-manifest.sig"
if($LASTEXITCODE){throw 'Signing key does not match the app trust key'}
Write-Output ("Prepared {0} files. Changed download: {1} bytes. Output: {2}" -f $files.Count,$changedBytes,$outDir)

