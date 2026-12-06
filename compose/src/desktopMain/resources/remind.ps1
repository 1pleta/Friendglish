$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$id = 'Friendglish.Desktop'
# Only fall back if no submission has been attempted.
$result = 'unavailable'
try {
    $path = "HKCU:\Software\Classes\AppUserModelId\$id"
    if (!(Test-Path -LiteralPath $path)) {
        $null = New-Item -Path $path -Force
    }
    if ((Get-ItemPropertyValue -LiteralPath $path -Name DisplayName -ErrorAction SilentlyContinue) -ne 'Friendglish') {
        $null = New-ItemProperty -LiteralPath $path -Name DisplayName -Value 'Friendglish' -PropertyType String -Force
    }
    $manager = [Windows.UI.Notifications.ToastNotificationManager,Windows.UI.Notifications,ContentType=WindowsRuntime]
    $notifier = $manager::CreateToastNotifier($id)
    if ($null -eq $notifier) { throw 'No notifier' }
    $setting = $notifier.Setting
    if ($null -ne $setting -and $setting.ToString() -ne 'Enabled') {
        $result = 'disabled'
    } else {
        $xml = $manager::GetTemplateContent([Windows.UI.Notifications.ToastTemplateType]::ToastText02)
        $nodes = $xml.GetElementsByTagName('text')
        $null = $nodes.Item(0).AppendChild($xml.CreateTextNode('Friendglish'))
        $null = $nodes.Item(1).AppendChild($xml.CreateTextNode($env:FRIENDGLISH_REMINDER_TEXT))
        $toast = [Windows.UI.Notifications.ToastNotification,Windows.UI.Notifications,ContentType=WindowsRuntime]::new($xml)
        $toast.Tag = 'study'
        $toast.Group = 'reminders'
        $toast.ExpirationTime = [DateTimeOffset]::Now.AddMinutes(10)
        $result = 'submission-error'
        $notifier.Show($toast)
        $result = 'submitted'
    }
} catch {}
[Console]::WriteLine($result)
