# Instala o OmniFlash no Windows sem instalador: copia a pasta portátil e cria um atalho na área de trabalho.
# Os dados ficam em %USERPROFILE%\.omniflash e não são tocados.
#
# Uso:  pwsh scripts/install-desktop.ps1            # compila (JDK 21) e instala
#       pwsh scripts/install-desktop.ps1 -NoBuild   # só copia o que já está em desktopApp/build
param([switch]$NoBuild)

$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')
function Fail($msg) { Write-Host "ERRO: $msg" -ForegroundColor Red; exit 1 }

$app = 'desktopApp/build/compose/binaries/main/app/OmniFlash'
if (-not $NoBuild) {
    # O jpackage não existe no JBR 25: usa um JDK 21 baixado pelo Gradle.
    $jdk21 = Get-ChildItem (Join-Path $HOME '.gradle/jdks') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '21' -and (Test-Path (Join-Path $_.FullName 'bin/jpackage.exe')) } | Select-Object -First 1
    if (-not $jdk21) { Fail 'JDK 21 com jpackage não encontrado em ~/.gradle/jdks' }
    $oldJava = $env:JAVA_HOME; $env:JAVA_HOME = $jdk21.FullName
    & ./gradlew.bat :desktopApp:createDistributable --console=plain
    $env:JAVA_HOME = $oldJava
    if ($LASTEXITCODE -ne 0) { Fail 'compilação falhou' }
}
if (-not (Test-Path "$app/OmniFlash.exe")) { Fail "não achei $app/OmniFlash.exe" }

if (Get-Process OmniFlash -ErrorAction SilentlyContinue) { Fail 'feche o OmniFlash antes de instalar' }

$dest = Join-Path $env:LOCALAPPDATA 'Programs/OmniFlash'
if (Test-Path $dest) { Remove-Item $dest -Recurse -Force }
New-Item -ItemType Directory -Force (Split-Path $dest) | Out-Null
Copy-Item $app $dest -Recurse

$exe = Join-Path $dest 'OmniFlash.exe'
$shell = New-Object -ComObject WScript.Shell
foreach ($folder in @([Environment]::GetFolderPath('Desktop'), (Join-Path ([Environment]::GetFolderPath('Programs')) ''))) {
    $lnk = $shell.CreateShortcut((Join-Path $folder 'OmniFlash.lnk'))
    $lnk.TargetPath = $exe
    $lnk.WorkingDirectory = $dest
    $lnk.IconLocation = "$exe,0"
    $lnk.Description = 'OmniFlash: seus erros viram nível'
    $lnk.Save()
}
Write-Host "OK: OmniFlash em $dest, atalho na área de trabalho e no menu Iniciar" -ForegroundColor Green
