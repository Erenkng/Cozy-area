; Kurulum dosyası. Yalnız kullanan kişi için kurulur, yönetici izni istemez; kaldırınca kitaplık ve ayarlar durur.
#ifndef Surum
  #define Surum "0.0.0"
#endif
[Setup]
AppId={{B7C2E5D4-3F0A-4B7C-9C55-6D2B0E1F8A41}
AppName=Müzik
AppVersion={#Surum}
AppPublisher=Müzik
DefaultDirName={autopf}\Muzik
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0.17763
OutputDir=..\cikti
OutputBaseFilename=Muzik-Windows-{#Surum}
SetupIconFile=muzik.ico
UninstallDisplayIcon={app}\Muzik.exe
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
CloseApplications=yes
[Languages]
Name: "tr"; MessagesFile: "compiler:Languages\Turkish.isl"
[Tasks]
Name: "masaustu"; Description: "Masaüstüne kısayol koy"
[InstallDelete]
Type: filesandordirs; Name: "{app}\*"
[Files]
Source: "..\paket\*"; DestDir: "{app}"; Flags: recursesubdirs ignoreversion
[Icons]
Name: "{autoprograms}\Müzik"; Filename: "{app}\Muzik.exe"
Name: "{autodesktop}\Müzik"; Filename: "{app}\Muzik.exe"; Tasks: masaustu
[Run]
Filename: "{app}\Muzik.exe"; Description: "Müzik'i aç"; Flags: nowait postinstall skipifsilent
