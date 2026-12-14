<#
.SYNOPSIS
    Builds one server's Windows installer: "<Server> Setup.exe".

.DESCRIPTION
    Reads a build spec (JSON, from Edovia), then:
      1. downloads the launcher jar and writes the server's settings beside it;
      2. makes a small Java runtime for the launcher with jlink;
      3. makes the app icon from the server's icon, or a letter in its accent colour;
      4. packages the app with jpackage (an app image, so no WiX is needed);
      5. copies in the Java the owner picked for the game, under java\;
      6. signs the exe if signing is set up (see sign.ps1);
      7. builds the installer with Inno Setup: per-user, no admin rights, shortcuts and an
         uninstaller.

    Needs a JDK 17 or newer (for jpackage and jlink) as JAVA_HOME or on PATH, and Windows
    PowerShell 5.1 (for System.Drawing). Inno Setup 6 is installed with Chocolatey if it's
    missing.

.PARAMETER Spec
    The build spec JSON file.

.PARAMETER ClientJre
    The Java home to bundle for the game (the version the owner picked).

.PARAMETER LauncherJar
    The launcher jar to package. Without it, the spec's launcher_jar_url is downloaded.

.PARAMETER Out
    Where to write the installer. A "build" folder is used for work files.

.PARAMETER AppImageOnly
    Stop after step 6, to try the app without Inno Setup.
#>
param(
    [Parameter(Mandatory = $true)][string] $Spec,
    [Parameter(Mandatory = $true)][string] $ClientJre,
    # A launcher jar on disk. Without it, the spec's launcher_jar_url is downloaded.
    [string] $LauncherJar,
    [string] $Out = "out",
    # Stop after the app image, for trying it without Inno Setup.
    [switch] $AppImageOnly
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Drawing

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$build = Get-Content -Raw -Encoding UTF8 $Spec | ConvertFrom-Json
$work = Join-Path (Resolve-Path .) 'build'
$Out = [IO.Path]::GetFullPath($Out)
Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force $work, $Out, "$work\input" | Out-Null
$utf8 = New-Object Text.UTF8Encoding $false

# Names Windows and jpackage accept: letters, digits, spaces, dots, dashes and underscores.
$appName = ($build.app_name -replace '[^A-Za-z0-9 ._-]', '').Trim()
if ($appName.Length -lt 2) { $appName = 'Game Launcher' }
if ($appName.Length -gt 40) { $appName = $appName.Substring(0, 40).Trim() }
$version = if ($build.version -match '^\d+\.\d+\.\d+$') { $build.version } else { '1.0.0' }

function Find-Tool([string] $name) {
    if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\$name.exe")) { return "$env:JAVA_HOME\bin\$name.exe" }
    return (Get-Command $name -ErrorAction Stop).Source
}

# 1. The launcher and its settings ------------------------------------------------------------
Write-Host "Launcher jar"
if ($LauncherJar) {
    Copy-Item $LauncherJar "$work\input\edovia-launcher.jar"
} else {
    Invoke-WebRequest -Uri $build.launcher_jar_url -OutFile "$work\input\edovia-launcher.jar" -UseBasicParsing
}
$properties = ($build.properties.TrimEnd() + "`nclient_java=../java`n") -replace "`r", ''
[IO.File]::WriteAllText("$work\input\edovia-launcher.properties", $properties, $utf8)

# 2. A small Java for the launcher itself -----------------------------------------------------
Write-Host "Launcher runtime"
$modules = 'java.base,java.desktop,java.logging,java.naming,java.net.http,java.xml,jdk.crypto.ec,jdk.charsets,jdk.localedata'
& (Find-Tool 'jlink') --add-modules $modules --strip-debug --no-header-files --no-man-pages --compress=2 --output "$work\runtime"
if ($LASTEXITCODE -ne 0) { throw "jlink failed" }

# 3. The icon ---------------------------------------------------------------------------------
Write-Host "Icon"
function New-Bitmap([System.Drawing.Image] $source, [int] $size) {
    $bmp = New-Object System.Drawing.Bitmap $size, $size
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.InterpolationMode = 'HighQualityBicubic'
    $g.SmoothingMode = 'AntiAlias'
    $g.TextRenderingHint = 'AntiAliasGridFit'
    if ($source) {
        $g.DrawImage($source, 0, 0, $size, $size)
    } else {
        $accent = if ($build.accent -match '^#[0-9a-fA-F]{6}$') { [System.Drawing.ColorTranslator]::FromHtml($build.accent) } else { [System.Drawing.Color]::FromArgb(139, 92, 246) }
        $lum = (0.2126 * $accent.R + 0.7152 * $accent.G + 0.0722 * $accent.B) / 255
        $fg = if ($lum -gt 0.6) { [System.Drawing.Color]::FromArgb(24, 24, 27) } else { [System.Drawing.Color]::White }
        $r = [Math]::Max(2, [int]($size * 0.22))
        $path = New-Object System.Drawing.Drawing2D.GraphicsPath
        $path.AddArc(0, 0, $r * 2, $r * 2, 180, 90); $path.AddArc($size - $r * 2 - 1, 0, $r * 2, $r * 2, 270, 90)
        $path.AddArc($size - $r * 2 - 1, $size - $r * 2 - 1, $r * 2, $r * 2, 0, 90); $path.AddArc(0, $size - $r * 2 - 1, $r * 2, $r * 2, 90, 90)
        $path.CloseFigure()
        $g.FillPath((New-Object System.Drawing.SolidBrush $accent), $path)
        $letter = $appName.Substring(0, 1).ToUpper()
        $font = New-Object System.Drawing.Font 'Segoe UI', ([float]($size * 0.56)), ([System.Drawing.FontStyle]::Bold), ([System.Drawing.GraphicsUnit]::Pixel)
        $format = New-Object System.Drawing.StringFormat
        $format.Alignment = 'Center'; $format.LineAlignment = 'Center'
        $g.DrawString($letter, $font, (New-Object System.Drawing.SolidBrush $fg), (New-Object System.Drawing.RectangleF 0, ([float]($size * 0.03)), $size, $size), $format)
    }
    $g.Dispose()
    return $bmp
}

$source = $null
if ($build.icon_url) {
    try {
        Invoke-WebRequest -Uri $build.icon_url -OutFile "$work\icon.png" -UseBasicParsing
        $source = [System.Drawing.Image]::FromFile("$work\icon.png")
    } catch {
        Write-Warning "Couldn't use the server's icon, using a letter instead: $_"
    }
}

# An .ico with PNG frames, which Windows Vista and later read.
$sizes = 256, 64, 48, 32, 16
$frames = foreach ($s in $sizes) {
    $bmp = New-Bitmap $source $s
    $ms = New-Object IO.MemoryStream
    $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    , $ms.ToArray()
}
$ico = New-Object IO.MemoryStream
$w = New-Object IO.BinaryWriter $ico
$w.Write([UInt16]0); $w.Write([UInt16]1); $w.Write([UInt16]$sizes.Count)
$offset = 6 + 16 * $sizes.Count
for ($i = 0; $i -lt $sizes.Count; $i++) {
    $s = $sizes[$i]
    $w.Write([byte]($s % 256)); $w.Write([byte]($s % 256)); $w.Write([byte]0); $w.Write([byte]0)
    $w.Write([UInt16]1); $w.Write([UInt16]32); $w.Write([UInt32]$frames[$i].Length); $w.Write([UInt32]$offset)
    $offset += $frames[$i].Length
}
foreach ($f in $frames) { $w.Write($f) }
$w.Flush()
[IO.File]::WriteAllBytes("$work\app.ico", $ico.ToArray())
if ($source) { $source.Dispose() }

# 4. The app ----------------------------------------------------------------------------------
Write-Host "App image"
& (Find-Tool 'jpackage') --type app-image --name $appName --app-version $version `
    --vendor ($build.publisher -replace '"', '') --description "$appName launcher" `
    --input "$work\input" --main-jar edovia-launcher.jar --main-class com.edovia.launcher.Main `
    --runtime-image "$work\runtime" --icon "$work\app.ico" `
    --java-options '-Dedovia.config=$APPDIR\edovia-launcher.properties' `
    --java-options '-Dsun.java2d.uiScale.enabled=true' `
    --dest "$work\image"
if ($LASTEXITCODE -ne 0) { throw "jpackage failed" }
$image = "$work\image\$appName"

# 5. The game's Java --------------------------------------------------------------------------
Write-Host "Game Java from $ClientJre"
if (-not (Test-Path "$ClientJre\bin\java.exe")) { throw "No Java at $ClientJre" }
Copy-Item -Recurse $ClientJre "$image\java"

# 6. Signing (does nothing until it's set up) ------------------------------------------------
& "$here\sign.ps1" -Files @("$image\$appName.exe")

if ($AppImageOnly) {
    Write-Host "App image at $image"
    return
}

# 7. The installer ----------------------------------------------------------------------------
Write-Host "Installer"
$iscc = @("${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe", "$env:ProgramFiles\Inno Setup 6\ISCC.exe", "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe") | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $iscc) {
    choco install innosetup --no-progress -y | Out-Null
    $iscc = @("${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe", "$env:ProgramFiles\Inno Setup 6\ISCC.exe", "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe") | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $iscc) { throw "Inno Setup isn't installed" }

# The same server always gets the same AppId, so a new installer upgrades the old install.
$md5 = [Security.Cryptography.MD5]::Create().ComputeHash([Text.Encoding]::UTF8.GetBytes("edovia-launcher:" + $build.server_id))
$appId = ([Guid]::new($md5)).ToString().ToUpper()
$setupName = "$appName Setup"
$iss = (Get-Content -Raw "$here\installer.iss").
    Replace('@APP_ID@', $appId).
    Replace('@APP_NAME@', $appName).
    Replace('@APP_VERSION@', $version).
    Replace('@PUBLISHER@', ($build.publisher -replace '[";{}]', '')).
    Replace('@URL@', [string]$build.website_url).
    Replace('@SOURCE@', $image).
    Replace('@ICON@', "$work\app.ico").
    Replace('@OUT@', $Out).
    Replace('@SETUP_NAME@', $setupName)
[IO.File]::WriteAllText("$work\installer.iss", $iss, $utf8)
& $iscc /Qp "$work\installer.iss"
if ($LASTEXITCODE -ne 0) { throw "Inno Setup failed" }

$setup = Join-Path $Out "$setupName.exe"
& "$here\sign.ps1" -Files @($setup)
$hash = (Get-FileHash -Algorithm SHA256 $setup).Hash.ToLower()
Write-Host "Built $setup ($((Get-Item $setup).Length) bytes, sha256 $hash)"
if ($env:GITHUB_OUTPUT) {
    "setup=$setup" | Out-File -Append -Encoding utf8 $env:GITHUB_OUTPUT
    "sha256=$hash" | Out-File -Append -Encoding utf8 $env:GITHUB_OUTPUT
}
