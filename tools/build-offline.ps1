param([Parameter(Mandatory)][string]$out)
$ErrorActionPreference='Stop'
$null=New-Item -Type Directory -Force $out
$fx=Split-Path (Get-Command dotnet).Source
$version=Get-ChildItem "$fx/shared/Microsoft.WindowsDesktop.App" -Directory | Where-Object { $_.Name -like "10.0.*" -and (Test-Path "$fx/shared/Microsoft.NETCore.App/$($_.Name)") } | Sort-Object { [version]$_.Name } -Descending | Select-Object -First 1 -ExpandProperty Name
if (!$version) { throw 'Install the x64 .NET 10 Desktop Runtime or use the SDK build.' }
Add-Type -Path "$PSHOME/Microsoft.CodeAnalysis.dll"
Add-Type -Path "$PSHOME/Microsoft.CodeAnalysis.CSharp.dll"
$references=@{}
foreach($folder in @("$fx/shared/Microsoft.NETCore.App/$version","$fx/shared/Microsoft.WindowsDesktop.App/$version")){
    foreach($f in (Get-ChildItem $folder -Filter '*.dll')) {
        try { $id=[Reflection.AssemblyName]::GetAssemblyName($f.FullName);$references[$id.Name]=[Microsoft.CodeAnalysis.MetadataReference]::CreateFromFile($f.FullName) } catch [System.BadImageFormatException]{}
    }
}
$trees = [Collections.Generic.List[Microsoft.CodeAnalysis.SyntaxTree]]::new()
$appVersion=([xml](Get-Content src/Friendglish.csproj -Raw)).Project.PropertyGroup.Version
$metadata = "[assembly:System.Reflection.AssemblyVersion(`"$appVersion`")][assembly:System.Reflection.AssemblyFileVersion(`"$appVersion.0`")][assembly:System.Reflection.AssemblyProduct(`"Friendglish`")]"
$trees.Add([Microsoft.CodeAnalysis.CSharp.CSharpSyntaxTree]::ParseText($metadata))
foreach($f in Get-ChildItem src/*.cs){$trees.Add([Microsoft.CodeAnalysis.CSharp.CSharpSyntaxTree]::ParseText([IO.File]::ReadAllText($f.FullName),$null,$f.Name))}
$options=[Microsoft.CodeAnalysis.CSharp.CSharpCompilationOptions]::new([Microsoft.CodeAnalysis.OutputKind]::WindowsApplication).WithOptimizationLevel([Microsoft.CodeAnalysis.OptimizationLevel]::Release)
$comp=[Microsoft.CodeAnalysis.CSharp.CSharpCompilation]::Create('Friendglish',$trees,[Microsoft.CodeAnalysis.MetadataReference[]]$references.Values,$options)
$dest=[IO.File]::Create("$out/Friendglish.dll")
try {$result=$comp.Emit($dest)} finally {$dest.Dispose()}
if(!$result.Success){$result.Diagnostics | Where-Object Severity -eq 'Error' | ForEach-Object ToString;throw 'Compile failed'}
Copy-Item themes $out -Recurse -Force
$null=New-Item -ItemType Directory -Force "$out/assets","$out/content"
Get-ChildItem assets -File | Where-Object Name -ne 'Reading.xaml' | Copy-Item -Destination "$out/assets" -Force
foreach ($name in 'story','dictionary','tips','motivation'){Copy-Item "content/$name.json" "$out/content" -Force}
Copy-Item LICENSE,THIRD_PARTY_NOTICES.md $out -Force
'{"runtimeOptions":{"tfm":"net10.0","frameworks":[{"name":"Microsoft.NETCore.App","version":"10.0.0"},{"name":"Microsoft.WindowsDesktop.App","version":"10.0.0"}]}}' | Set-Content -Encoding utf8NoBOM "$out/Friendglish.runtimeconfig.json"

$runtime=Join-Path $out runtime
foreach ($path in @("host/fxr/$version","shared/Microsoft.NETCore.App/$version","shared/Microsoft.WindowsDesktop.App/$version")) {
    $folder=Join-Path $runtime $path
    $null=New-Item -Type Directory -Force $folder
    Copy-Item "$fx/$path/*" $folder -Recurse -Force
}
Copy-Item "$fx/dotnet.exe","$fx/LICENSE.txt","$fx/ThirdPartyNotices.txt" $runtime -Force
$csc="$env:WINDIR/Microsoft.NET/Framework64/v4.0.30319/csc.exe"
$metadataFile=Join-Path ([IO.Path]::GetTempPath()) ("friendglish-version-"+[guid]::NewGuid()+".cs")
try {
    [IO.File]::WriteAllText($metadataFile,$metadata)
    & $csc /nologo /optimize+ /target:winexe /platform:x64 "/out:$out/Friendglish.exe" /win32icon:assets\Friendglish.ico /r:System.Windows.Forms.dll tools\PortableLauncher.cs $metadataFile
if ($LASTEXITCODE) {throw 'Portable launcher compilation failed.'}
} finally { Remove-Item -LiteralPath $metadataFile }
