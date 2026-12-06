$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.Windows.Forms
$tx=(Resolve-Path -LiteralPath $PSScriptRoot).Path
$root=[IO.Path]::GetFullPath($env:FG_INSTALL_ROOT)
$parent=[IO.Path]::GetDirectoryName($root)
if ([IO.Path]::GetDirectoryName($tx) -ne $parent -or [IO.Path]::GetFileName($tx) -notmatch '^\.friendglish-update-[0-9]+$') {throw 'Invalid update location'}
$next=Join-Path $tx 'next'
$previous=Join-Path $tx 'previous'
foreach ($path in @($tx,$root,$next)) {
    if ((Get-Item -LiteralPath $path).Attributes -band [IO.FileAttributes]::ReparsePoint) {throw 'Linked directory'}
}
foreach ($folder in @($root,$next)) {
    if (!(Test-Path -LiteralPath "$folder\Friendglish.exe" -PathType Leaf) -or !(Test-Path -LiteralPath "$folder\app\Friendglish.cfg")) {throw 'Invalid installation'}
}
$profile=[IO.Path]::GetFullPath("$env:LOCALAPPDATA\Friendglish")+'\'
if ($profile.StartsWith($root+'\',[StringComparison]::OrdinalIgnoreCase) -or ($root+'\').StartsWith($profile,[StringComparison]::OrdinalIgnoreCase)) {throw 'Profile overlaps installation'}
$form=New-Object Windows.Forms.Form
$form.Text='Friendglish Update'
$form.Width=380
$form.Height=100
$form.ControlBox=$false
$bar=New-Object Windows.Forms.ProgressBar
$bar.Dock='Fill'
$form.Controls.Add($bar)
$form.Show()
function Progress([int]$value){$bar.Value=$value;[Windows.Forms.Application]::DoEvents()}
$swapped=$false
$newInPlace=$false
try {
    [IO.File]::WriteAllText((Join-Path $tx 'armed'),'OK')
    $old=Get-Process -Id ([int]$env:FG_OLD_PID) -ErrorAction SilentlyContinue
    if ($old -and !$old.WaitForExit(30000)) {throw 'Friendglish is still running'}
    Progress 15
    [IO.Directory]::Move($root,$previous)
    $swapped=$true
    Progress 40
    [IO.Directory]::Move($next,$root)
    $newInPlace=$true
    Progress 70
    $env:FG_UPDATE_READY=Join-Path $tx 'ready'
    $child=Start-Process -FilePath "$root\Friendglish.exe" -WorkingDirectory $root -PassThru
    for ($i=0;$i -lt 180;$i++){
        if($child.HasExited){throw 'Startup failed'}
        if(Test-Path -LiteralPath $env:FG_UPDATE_READY){Progress 100;return}
        [Windows.Forms.Application]::DoEvents()
        Start-Sleep -Milliseconds 250
    }
    throw 'Startup confirmation timed out'
} catch {
    if($swapped){
        if($child -and !$child.HasExited){$child.Kill();$child.WaitForExit()}
        if($newInPlace){[IO.Directory]::Move($root,(Join-Path $tx 'failed'))}
        [IO.Directory]::Move($previous,$root)
        Remove-Item Env:FG_UPDATE_READY -ErrorAction SilentlyContinue
        Start-Process -FilePath "$root\Friendglish.exe" -WorkingDirectory $root
    }
    if(!$swapped -and (!$old -or $old.HasExited) -and (Test-Path "$root\Friendglish.exe")){Start-Process -FilePath "$root\Friendglish.exe" -WorkingDirectory $root}
    [IO.File]::WriteAllText((Join-Path $tx 'install-error.txt'),$_.Exception.GetType().Name)
    if($env:FG_TEST_SILENT -ne '1'){[Windows.Forms.MessageBox]::Show('Обновление не установлено. Предыдущая версия сохранена.','Friendglish')}
    exit 1
} finally {$form.Dispose()}


