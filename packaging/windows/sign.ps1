<#
.SYNOPSIS
    Signs Windows files, or does nothing until signing is set up.

.DESCRIPTION
    Installers are unsigned for now, so Windows SmartScreen warns players on first run. To sign,
    set EDOVIA_SIGN=1 in the build and fill in the command below, for example with Microsoft's
    Artifact Signing (formerly Trusted Signing) through signtool and its dlib, or with a
    certificate's signtool command. build.ps1 calls this for the app's exe and the installer.
#>
param([Parameter(Mandatory = $true)][string[]] $Files)

if ($env:EDOVIA_SIGN -ne '1') {
    Write-Host "Not signing (unsigned build): $($Files -join ', ')"
    return
}

foreach ($file in $Files) {
    Write-Host "Signing $file"
    # Example for Artifact Signing (fill in once the account exists):
    # & signtool.exe sign /v /fd SHA256 /tr http://timestamp.acs.microsoft.com /td SHA256 `
    #     /dlib "$env:SIGNING_DLIB" /dmdf "$env:SIGNING_METADATA" $file
    throw "EDOVIA_SIGN is set, but no signing command is configured in packaging/windows/sign.ps1"
}
