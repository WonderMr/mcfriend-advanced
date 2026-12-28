# Installs Borya, a cat companion for Minecraft, on Windows 10 or 11. No administrator rights, no accounts, no keys.
#
#   powershell -ExecutionPolicy Bypass -File windows.ps1 [-Player under13|under18|adult] [-Brain local|without] [-Character curious|playful|quiet|grumpy]
#
# It downloads the program from the releases of this project, compares its checksum, installs it for this user and lets it
# set itself up. The program downloads the models, compares their checksums too and adds one profile to the launcher.
# Run it again to continue a stopped download or to change the choice.
#
# -From takes the package from a folder instead of the internet (for tests).
param(
    [ValidateSet('under13', 'under18', 'adult')][string]$Player,
    [ValidateSet('local', 'without')][string]$Brain,
    [ValidateSet('curious', 'playful', 'quiet', 'grumpy')][string]$Character,
    [string]$From
)
$ErrorActionPreference = 'Stop'
# The progress bar of Windows PowerShell makes a download many times slower.
$ProgressPreference = 'SilentlyContinue'

$package = 'Borya-Windows.exe'
$releases = 'https://github.com/WonderMr/mcfriend-advanced/releases/latest/download'

function Fail([string]$why) {
    Write-Output "failed: $why"
    [Console]::Error.WriteLine("failed: $why")
    exit 1
}

if (-not [Environment]::Is64BitOperatingSystem) { Fail 'a 64-bit Windows is needed' }
$minecraft = Join-Path $env:APPDATA '.minecraft'
if (-not (Get-ChildItem -Path $minecraft -Filter 'launcher_profiles*.json' -ErrorAction SilentlyContinue)) {
    Fail 'Minecraft is not found. Install the official launcher, open it once, sign in, close it, then repeat'
}
# The launcher writes its list of profiles when it closes and would lose the new one.
$game = Get-CimInstance Win32_Process -Filter "Name like 'java%'" | Where-Object { $_.CommandLine -match 'Borya data.game' }
if ($game -or (Get-Process -Name 'MinecraftLauncher', 'Minecraft' -ErrorAction SilentlyContinue)) {
    Fail 'Minecraft is open. Close the game and the launcher, then repeat'
}

$work = Join-Path ([IO.Path]::GetTempPath()) ('borya-' + [Guid]::NewGuid())
New-Item -ItemType Directory -Path $work | Out-Null
try {
    foreach ($file in $package, 'SHA256SUMS') {
        if ($From) {
            Copy-Item (Join-Path $From $file) $work
        } else {
            Write-Output "downloading $file"
            [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
            try { Invoke-WebRequest -UseBasicParsing -Uri "$releases/$file" -OutFile (Join-Path $work $file) }
            catch { Fail "$file was not downloaded; check the internet and repeat ($($_.Exception.Message))" }
        }
    }
    $line = Get-Content (Join-Path $work 'SHA256SUMS') | Where-Object { $_ -match "\s\*?$([regex]::Escape($package))$" } | Select-Object -First 1
    $expected = if ($line) { ($line -split '\s+')[0] } else { '' }
    $setup = Join-Path $work $package
    if ((Get-FileHash $setup -Algorithm SHA256).Hash -ne $expected) { Fail "the checksum of $package is wrong; do not use this file" }
    Write-Output "checked: $package"

    # /S installs without questions into the folder of this user.
    $done = Start-Process -FilePath $setup -ArgumentList '/S' -Wait -PassThru
    $program = Join-Path $env:LOCALAPPDATA 'Borya\borya.exe'
    if ($done.ExitCode -ne 0 -or -not (Test-Path $program)) { Fail "the program was not installed (code $($done.ExitCode))" }
    Write-Output "installed: $program"
} finally {
    Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
}

$choice = @()
if ($Player) { $choice += '--player', $Player }
if ($Brain) { $choice += '--brain', $Brain }
if ($Character) { $choice += '--character', $Character }
# The program has no console of its own: the pipe makes PowerShell wait for it and show what it says.
& $program --install @choice | ForEach-Object { Write-Output $_ }
exit $LASTEXITCODE
