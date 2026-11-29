using System;
using System.ComponentModel;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;
using System.Windows;
using System.Windows.Interop;
using Microsoft.Win32;

namespace Friendglish;
internal static class Desktop {
    [StructLayout(LayoutKind.Sequential)] struct LastInput {public uint Size,Tick;}
    [StructLayout(LayoutKind.Sequential)] struct Rect {public int Left,Top,Right,Bottom;}
    [StructLayout(LayoutKind.Sequential)] struct MonitorInfo {public int Size; public Rect Bounds,Work; public int Flags;}
    [DllImport("user32.dll")] static extern bool GetLastInputInfo(ref LastInput data);
    [DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] static extern bool GetWindowRect(IntPtr hwnd,out Rect rect);
    [DllImport("user32.dll")] static extern IntPtr MonitorFromWindow(IntPtr hwnd,int flags);
    [DllImport("user32.dll")] static extern bool GetMonitorInfo(IntPtr monitor,ref MonitorInfo info);
    [DllImport("user32.dll",CharSet=CharSet.Unicode)] static extern int GetClassName(IntPtr hwnd,System.Text.StringBuilder buf,int count);
    [DllImport("user32.dll")] static extern IntPtr OpenInputDesktop(uint flags,bool inherit,uint access);
    [DllImport("user32.dll")] static extern bool CloseDesktop(IntPtr desktop);
    [DllImport("user32.dll")] static extern int GetWindowLong(IntPtr hwnd,int index);
    [DllImport("user32.dll")] static extern int SetWindowLong(IntPtr hwnd,int index,int style);
    public static bool Active() {
        var input=new LastInput {Size=(uint)Marshal.SizeOf<LastInput>()};
        if(!GetLastInputInfo(ref input)||unchecked((uint)Environment.TickCount-input.Tick)>=60000) return false;
        var desk=OpenInputDesktop(0,false,0x0100);
        if(desk==IntPtr.Zero) return false;
        CloseDesktop(desk); return true;
    }
    public static bool Fullscreen() {
        var hwnd=GetForegroundWindow();
        var info=new MonitorInfo {Size=Marshal.SizeOf<MonitorInfo>()};
        if(hwnd==IntPtr.Zero || !GetWindowRect(hwnd,out var r)||!GetMonitorInfo(MonitorFromWindow(hwnd,2),ref info)) return false;
        var name=new System.Text.StringBuilder(100);GetClassName(hwnd,name,100);
        if(name.ToString() is "Progman" or "WorkerW" or "Shell_TrayWnd")return false;
        return r.Left<=info.Bounds.Left&&r.Top<=info.Bounds.Top&&r.Right>=info.Bounds.Right&&r.Bottom>=info.Bounds.Bottom;
    }
    public static void NoActivate(Window w) {
        var hwnd=new WindowInteropHelper(w).Handle;
        SetWindowLong(hwnd,-20,GetWindowLong(hwnd,-20)|0x08000000|0x80);
    }
    const string RunKey=@"Software\Microsoft\Windows\CurrentVersion\Run";
    public static bool Startup() {using var k=Registry.CurrentUser.OpenSubKey(RunKey);return k?.GetValue("Friendglish") is string;}
    public static void Startup(bool enabled) {
        using var k=Registry.CurrentUser.CreateSubKey(RunKey);
        if(enabled) k.SetValue("Friendglish","\""+Path.Combine(AppContext.BaseDirectory,"Friendglish.exe")+"\" --tray");
        else k.DeleteValue("Friendglish",false);
    }
}
public static class Program {
    [STAThread] public static void Main(string[] args) {
        using var gate=new Mutex(true,@"Local\Pleta.Friendglish.Alpha",out bool first);
        using var wake=new EventWaitHandle(false,EventResetMode.AutoReset,@"Local\Pleta.Friendglish.Open");
        if(!first){if(!Array.Exists(args,s=>s=="--tray"))wake.Set();return;}
        var app=new Application {ShutdownMode=ShutdownMode.OnExplicitShutdown};
        try {
            var window=new Shell(new Store());
            app.MainWindow=window;
            var registration=ThreadPool.RegisterWaitForSingleObject(wake,(_,__)=>app.Dispatcher.BeginInvoke(new Action(window.Open)),null,-1,false);
            if(!Array.Exists(args,s=>s=="--tray"))window.Show();
            app.Run(); registration.Unregister(null);
        } catch(Exception e) {MessageBox.Show("Не удалось открыть Friendglish. Распакуйте архив целиком.\n"+e.GetBaseException().Message,"Friendglish");}
    }
}