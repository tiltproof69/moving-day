# Records the Minecraft dev window as numbered PNG frames: record.ps1 <dir> <seconds>
param([string]$dir, [int]$seconds)
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public static class W3 {
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool ClientToScreen(IntPtr h, ref POINT p);
  public struct RECT { public int L, T, R, B; }
  public struct POINT { public int X, Y; }
}
"@
[W3]::SetProcessDPIAware() | Out-Null
New-Item -ItemType Directory -Force $dir | Out-Null
$p = Get-Process java | Where-Object { $_.MainWindowTitle -like 'Minecraft NeoForge*' } | Select-Object -First 1
$h = $p.MainWindowHandle
$sw = [Diagnostics.Stopwatch]::StartNew(); $i = 0
while ($sw.Elapsed.TotalSeconds -lt $seconds) {
  $r = New-Object W3+RECT; [W3]::GetClientRect($h, [ref]$r) | Out-Null
  $pt = New-Object W3+POINT; [W3]::ClientToScreen($h, [ref]$pt) | Out-Null
  $bmp = New-Object System.Drawing.Bitmap ($r.R - $r.L), ($r.B - $r.T)
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.CopyFromScreen($pt.X, $pt.Y, 0, 0, $bmp.Size)
  $bmp.Save(("{0}\f{1:D4}_{2:D6}.png" -f $dir, $i, [int]$sw.Elapsed.TotalMilliseconds), [System.Drawing.Imaging.ImageFormat]::Png)
  $g.Dispose(); $bmp.Dispose(); $i++
  $wait = 125 - ($sw.ElapsedMilliseconds % 125); Start-Sleep -Milliseconds $wait
}
"$i frames"
