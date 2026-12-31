; Installs the portable Windows package for the current user, without administrator rights.
; Build: ISCC /DAppVersion=1.0.0 /DSourceDir=<unpacked package> packaging\windows\soundsphere.iss
#define AppName "Soundsphere"

[Setup]
AppId={{B6B3C0C1-6E0B-4B7E-9C0D-5A1F6E2D7C44}
AppName={#AppName}
AppVersion={#AppVersion}
AppPublisher=Hud-sonn
AppPublisherURL=https://github.com/Hud-sonn/soundsphere
VersionInfoVersion={#AppVersion}
DefaultDirName={localappdata}\Programs\Soundsphere
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
LicenseFile=..\..\LICENSE
SetupIconFile=..\..\desktopApp\src\desktopMain\resources\logo.ico
UninstallDisplayIcon={app}\Soundsphere.exe
UninstallDisplayName={#AppName}
OutputDir=..\..\dist
OutputBaseFilename=soundsphere-installer-windows-x64-{#AppVersion}
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes
RestartApplications=no

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; Flags: unchecked

; Files of an older version must not stay on the class path.
[InstallDelete]
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\Soundsphere.exe"; AppUserModelID: "com.soundsphere.desktop"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\Soundsphere.exe"; AppUserModelID: "com.soundsphere.desktop"; Tasks: desktopicon

; The app opens soundsphere:// links and refreshes these entries itself at every start.
[Registry]
Root: HKCU; Subkey: "Software\Classes\soundsphere"; Flags: uninsdeletekey
Root: HKCU; Subkey: "Software\Classes\AppUserModelId\com.soundsphere.desktop"; Flags: uninsdeletekey

[Run]
Filename: "{app}\Soundsphere.exe"; Description: "{cm:LaunchProgram,{#AppName}}"; Flags: nowait postinstall skipifsilent
