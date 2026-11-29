// Entry point for offline packages assembled from installed Windows runtime files.
using System;
using System.Diagnostics;
using System.IO;
using System.Windows.Forms;

internal static class PortableLauncher {
    [STAThread] static int Main(string[] args) {
        string root = AppDomain.CurrentDomain.BaseDirectory;
        string host = Path.Combine(root, "runtime", "dotnet.exe");
        string app = Path.Combine(root, "Friendglish.dll");
        try {
            var start = new ProcessStartInfo(host, "\"" + app + "\"" +
                (Array.IndexOf(args, "--tray") >= 0 ? " --tray" : "")) {
                WorkingDirectory = root, UseShellExecute = false, CreateNoWindow = true
            };
            using (Process child = Process.Start(start)) { }
            return 0;
        } catch (Exception e) {
            MessageBox.Show("Please extract the complete Friendglish ZIP.\n" + e.Message, "Friendglish");
            return 1;
        }
    }
}
