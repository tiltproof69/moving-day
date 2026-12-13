# arrange.ps1 <titlePattern> <x> <y> <w> <h>
param([string]$pat, [int]$x, [int]$y, [int]$w, [int]$h)
Add-Type @"
using System; using System.Runtime.InteropServices;
public static class W4 {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr h, IntPtr a, int x, int y, int cx, int cy, uint f);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
}
"@
[W4]::SetProcessDPIAware() | Out-Null
$p = Get-Process | Where-Object { $_.MainWindowTitle -like $pat } | Select-Object -First 1
if (-not $p) { "no window like $pat"; exit 1 }
[W4]::ShowWindow($p.MainWindowHandle, 9) | Out-Null
[W4]::SetWindowPos($p.MainWindowHandle, [IntPtr]::Zero, $x, $y, $w, $h, 0x0040) | Out-Null
"$($p.ProcessName): $($p.MainWindowTitle)"
