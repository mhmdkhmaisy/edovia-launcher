<#
.SYNOPSIS
    Builds one server's Windows installer for Edovia, start to finish.

.DESCRIPTION
    What the windows-installer workflow runs, and what you can run by hand:
      1. fetches the build's spec and the launcher jar from Edovia;
      2. downloads the Java the owner picked for the game (Eclipse Temurin JRE);
      3. runs build.ps1;
      4. uploads the installer to Edovia, or reports the failure.

    Edovia's builder API is authenticated with the shared builder secret
    (EDOVIA_BUILDER_SECRET here and in Edovia's .env). The secret is never printed.

.PARAMETER Api
    Edovia's address, such as https://edovia.com.

.PARAMETER BuildId
    The build's ID from Edovia.
#>
param(
    [Parameter(Mandatory = $true)][string] $Api,
    [Parameter(Mandatory = $true)][string] $BuildId,
    [string] $Out = "out"
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

if (-not $env:EDOVIA_BUILDER_SECRET) { throw "EDOVIA_BUILDER_SECRET isn't set" }
if ($BuildId -notmatch '^[0-9A-Za-z]{26}$') { throw "That isn't a build ID" }
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$base = $Api.TrimEnd('/') + "/api/v1/builder/builds/$BuildId"
$headers = @{ Authorization = "Bearer $env:EDOVIA_BUILDER_SECRET"; Accept = 'application/json' }
$work = Join-Path (Resolve-Path .) 'edovia-build'
New-Item -ItemType Directory -Force $work | Out-Null

try {
    Write-Host "Spec for build $BuildId"
    $spec = Invoke-RestMethod -Uri "$base/spec" -Headers $headers -UseBasicParsing
    $spec | ConvertTo-Json -Depth 5 | Set-Content -Encoding utf8 "$work\spec.json"
    Write-Host "$($spec.app_name), launcher $($spec.version), game Java $($spec.java_version)"
    Invoke-WebRequest -Uri "$base/launcher.jar" -Headers $headers -OutFile "$work\edovia-launcher.jar" -UseBasicParsing

    $java = [int]$spec.java_version
    if (@(8, 11, 17, 21, 25) -notcontains $java) { throw "Java $java isn't offered" }
    $jre = "$work\jre-$java"
    if (-not (Test-Path "$jre\bin\java.exe")) {
        Write-Host "Java $java (Eclipse Temurin JRE)"
        $zip = "$work\jre-$java.zip"
        Invoke-WebRequest -Uri "https://api.adoptium.net/v3/binary/latest/$java/ga/windows/x64/jre/hotspot/normal/eclipse?project=jdk" -OutFile $zip -UseBasicParsing
        Remove-Item -Recurse -Force "$work\jre-unzip" -ErrorAction SilentlyContinue
        Expand-Archive $zip "$work\jre-unzip"
        Move-Item (Get-ChildItem "$work\jre-unzip" -Directory | Select-Object -First 1).FullName $jre
        Remove-Item -Recurse -Force "$work\jre-unzip", $zip
    }

    & "$here\build.ps1" -Spec "$work\spec.json" -LauncherJar "$work\edovia-launcher.jar" -ClientJre $jre -Out $Out
    $setup = Get-ChildItem $Out -Filter '*Setup.exe' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $setup) { throw "No installer was made" }

    Write-Host "Uploading $($setup.Name)"
    $hash = (Get-FileHash -Algorithm SHA256 $setup.FullName).Hash.ToLower()
    $up = $headers.Clone()
    $up['X-Sha256'] = $hash
    Invoke-RestMethod -Method Put -Uri "$base/installer" -Headers $up -InFile $setup.FullName -ContentType 'application/octet-stream' -UseBasicParsing | Out-Null
    Write-Host "Done: $($setup.Name), sha256 $hash"
} catch {
    $message = "$($_.Exception.Message)"
    if ($message.Length -gt 400) { $message = $message.Substring(0, 400) }
    Write-Warning "Build failed: $message"
    try {
        Invoke-RestMethod -Method Post -Uri "$base/failed" -Headers $headers -ContentType 'application/json' -UseBasicParsing `
            -Body (@{ error = $message } | ConvertTo-Json) | Out-Null
    } catch {
        Write-Warning "Couldn't report the failure to Edovia: $($_.Exception.Message)"
    }
    exit 1
}
