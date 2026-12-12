#define AppName "RocketMonitor"
#define AppVersion "4.0.0"
#define AppExe "RocketMonitor.exe"

[Setup]
AppId={{7B3E5C1A-9D42-4F6B-A8E1-2C5F0D94B7A3}
AppName={#AppName}
AppVersion={#AppVersion}
AppPublisher={#AppName}
DefaultDirName={localappdata}\Programs\{#AppName}
DefaultGroupName={#AppName}
DisableProgramGroupPage=yes
DisableDirPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
OutputDir=Output
OutputBaseFilename={#AppName}-Setup
SetupIconFile=rocket.ico
UninstallDisplayIcon={app}\{#AppExe}
UninstallDisplayName={#AppName}
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
CloseApplications=no

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"
Name: "startup"; Description: "Start with Windows"

[InstallDelete]
Type: filesandordirs; Name: "{app}\_internal"

[Files]
Source: "dist\RocketMonitor\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion
Source: "redist\vc_redist.x64.exe"; Flags: dontcopy

[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "{#AppName}"; ValueData: """{app}\{#AppExe}"""; Tasks: startup
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: none; ValueName: "{#AppName}"; Flags: deletevalue; Tasks: not startup
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: none; ValueName: "IPOverlay"; Flags: deletevalue

[Run]
Filename: "{app}\{#AppExe}"; Description: "Launch {#AppName}"; Flags: nowait postinstall skipifsilent

[Code]
const
  RunKey = 'Software\Microsoft\Windows\CurrentVersion\Run';

procedure KillApp(Name: String);
var R: Integer;
begin
  Exec(ExpandConstant('{sys}\taskkill.exe'), '/F /IM ' + Name, '', SW_HIDE, ewWaitUntilTerminated, R);
end;

function NeedVCRedist: Boolean;
var Installed, Minor: Cardinal;
    Key: String;
begin
  Key := 'SOFTWARE\Microsoft\VisualStudio\14.0\VC\Runtimes\x64';
  Result := not (RegQueryDWordValue(HKLM64, Key, 'Installed', Installed) and (Installed = 1)
    and RegQueryDWordValue(HKLM64, Key, 'Minor', Minor) and (Minor >= 40));
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
var R: Integer;
begin
  Result := '';
  KillApp('{#AppExe}');
  KillApp('IPOverlay.exe');
  if NeedVCRedist then
  begin
    ExtractTemporaryFile('vc_redist.x64.exe');
    if not ShellExec('runas', ExpandConstant('{tmp}\vc_redist.x64.exe'), '/install /quiet /norestart',
                     '', SW_HIDE, ewWaitUntilTerminated, R)
       or ((R <> 0) and (R <> 1638) and (R <> 3010)) then
      SuppressibleMsgBox('Microsoft Visual C++ Redistributable was not installed. Setup will continue; '
        + 'if RocketMonitor does not start, run Setup again and click Yes.', mbInformation, MB_OK, IDOK);
  end;
end;

procedure CurUninstallStepChanged(Step: TUninstallStep);
var Dir: String;
begin
  if Step = usUninstall then
  begin
    KillApp('{#AppExe}');
    RegDeleteValue(HKCU, RunKey, '{#AppName}');
  end;
  if Step = usPostUninstall then
  begin
    Dir := ExpandConstant('{userappdata}\{#AppName}');
    if DirExists(Dir) then
      if SuppressibleMsgBox('Also delete your RocketMonitor settings?', mbConfirmation,
                            MB_YESNO or MB_DEFBUTTON2, IDNO) = IDYES then
        DelTree(Dir, True, True, True);
  end;
end;
