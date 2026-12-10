# Gera desktopApp/icons/omniflash.ico (16, 32, 48 e 256 px) com o mesmo desenho do logo do app
# (OmniIcons.Logo / ícone do Android). Só precisa rodar de novo se o logo mudar.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root 'desktopApp/icons/omniflash.ico'
New-Item -ItemType Directory -Force (Split-Path $out) | Out-Null

function New-RoundRect([float]$l, [float]$t, [float]$r, [float]$b, [float]$rad) {
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $d = 2 * $rad
    $p.AddArc($l, $t, $d, $d, 180, 90)
    $p.AddArc($r - $d, $t, $d, $d, 270, 90)
    $p.AddArc($r - $d, $b - $d, $d, $d, 0, 90)
    $p.AddArc($l, $b - $d, $d, $d, 90, 90)
    $p.CloseFigure()
    return $p
}

function New-LogoPng([int]$size) {
    $bmp = New-Object System.Drawing.Bitmap $size, $size, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'
    $g.Clear([System.Drawing.Color]::Transparent)
    $s = $size / 108.0
    $g.ScaleTransform($s, $s)
    $brush = { param($hex) New-Object System.Drawing.SolidBrush ([System.Drawing.ColorTranslator]::FromHtml($hex)) }
    $g.FillPath((& $brush '#6C4DFF'), (New-RoundRect 4 4 104 104 24))
    $g.FillPath((& $brush '#B9A8FF'), (New-RoundRect 32 22 74 72 6))
    $g.FillPath((& $brush '#FFFFFF'), (New-RoundRect 28 28 70 80 6))
    $bolt = [System.Drawing.PointF[]]@(
        [System.Drawing.PointF]::new(55, 34), [System.Drawing.PointF]::new(38, 58), [System.Drawing.PointF]::new(49, 58),
        [System.Drawing.PointF]::new(44, 76), [System.Drawing.PointF]::new(62, 50), [System.Drawing.PointF]::new(51, 50)
    )
    $g.FillPolygon((& $brush '#FFB020'), $bolt)
    $g.Dispose()
    $ms = New-Object System.IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    return , $ms.ToArray()
}

$sizes = 16, 32, 48, 256
$pngs = $sizes | ForEach-Object { , (New-LogoPng $_) }

$fs = [System.IO.File]::Create($out)
$w = New-Object System.IO.BinaryWriter $fs
$w.Write([UInt16]0); $w.Write([UInt16]1); $w.Write([UInt16]$sizes.Count)
$offset = 6 + 16 * $sizes.Count
for ($i = 0; $i -lt $sizes.Count; $i++) {
    $dim = if ($sizes[$i] -ge 256) { 0 } else { $sizes[$i] }
    $w.Write([byte]$dim); $w.Write([byte]$dim); $w.Write([byte]0); $w.Write([byte]0)
    $w.Write([UInt16]1); $w.Write([UInt16]32)
    $w.Write([UInt32]$pngs[$i].Length); $w.Write([UInt32]$offset)
    $offset += $pngs[$i].Length
}
foreach ($p in $pngs) { $w.Write($p) }
$w.Close()
Write-Host "Ícone gerado: $out"
