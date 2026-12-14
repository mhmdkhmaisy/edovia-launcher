; Inno Setup script for one server's launcher. build.ps1 fills in the @...@ values.
; Installs for the current user only (no admin rights), adds Start menu and optional desktop
; shortcuts, and an uninstaller. The game's files live in %APPDATA%\Edovia and are left alone
; on uninstall, so a reinstall doesn't download the game again.

[Setup]
AppId={{@APP_ID@}
AppName=@APP_NAME@
AppVersion=@APP_VERSION@
AppVerName=@APP_NAME@
AppPublisher=@PUBLISHER@
AppPublisherURL=@URL@
AppSupportURL=@URL@
DefaultDirName={autopf}\@APP_NAME@
DefaultGroupName=@APP_NAME@
DisableProgramGroupPage=yes
DisableDirPage=auto
PrivilegesRequired=lowest
PrivilegesRequiredOverridesAllowed=dialog
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=@OUT@
OutputBaseFilename=@SETUP_NAME@
SetupIconFile=@ICON@
UninstallDisplayIcon={app}\@APP_NAME@.exe
UninstallDisplayName=@APP_NAME@
Compression=lzma2/ultra64
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "@SOURCE@\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\@APP_NAME@"; Filename: "{app}\@APP_NAME@.exe"
Name: "{autodesktop}\@APP_NAME@"; Filename: "{app}\@APP_NAME@.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\@APP_NAME@.exe"; Description: "{cm:LaunchProgram,@APP_NAME@}"; Flags: nowait postinstall skipifsilent

[InstallDelete]
; A new installer may bundle a different Java for the game: drop the old one first.
Type: filesandordirs; Name: "{app}\java"
Type: filesandordirs; Name: "{app}\runtime"
