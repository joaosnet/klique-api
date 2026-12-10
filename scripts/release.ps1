# Publica uma versão do OmniFlash no GitHub Releases (este mesmo repositório).
# Só publica se: árvore git limpa, branch enviada, testes passam, APK de release assinado.
# A chave fica fora do git: ~/.omniflash/signing/signing.properties (ou variável OMNIFLASH_SIGNING).
#
# Uso:  pwsh scripts/release.ps1            # usa versionName do androidApp/build.gradle.kts
#       pwsh scripts/release.ps1 -DryRun    # compila e testa, mas não publica
param([switch]$DryRun)

$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot '..')

function Fail($msg) { Write-Host "ERRO: $msg" -ForegroundColor Red; exit 1 }

$gradleFile = Get-Content androidApp/build.gradle.kts -Raw
$version = [regex]::Match($gradleFile, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
if (-not $version) { Fail 'versionName não encontrado' }
$tag = "v$version"
$branch = (git rev-parse --abbrev-ref HEAD).Trim()

if (git status --porcelain) { Fail 'há alterações sem commit' }
git fetch -q origin $branch
if ((git rev-parse HEAD) -ne (git rev-parse "origin/$branch")) { Fail "branch $branch não está igual ao GitHub (faça push)" }
if (git tag -l $tag) { Fail "tag $tag já existe: suba versionName/versionCode" }
if (git ls-remote --tags origin "refs/tags/$tag") { Fail "tag $tag já existe no GitHub" }

$signing = if ($env:OMNIFLASH_SIGNING) { $env:OMNIFLASH_SIGNING } else { Join-Path $HOME '.omniflash/signing/signing.properties' }
if (-not (Test-Path $signing)) { Fail "chave de assinatura não encontrada em $signing" }

& ./gradlew.bat :core:domain:desktopTest :core:data:desktopTest :androidApp:assembleRelease :desktopApp:compileKotlin --console=plain
if ($LASTEXITCODE -ne 0) { Fail 'build ou testes falharam' }

$apk = 'androidApp/build/outputs/apk/release/androidApp-release.apk'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
$bt = Get-ChildItem (Join-Path $sdk 'build-tools') | Sort-Object Name | Select-Object -Last 1
& (Join-Path $bt.FullName 'apksigner.bat') verify $apk 2>$null
if ($LASTEXITCODE -ne 0) { Fail 'APK sem assinatura válida' }

$out = Join-Path 'build' "OmniFlash-$version.apk"
New-Item -ItemType Directory -Force build | Out-Null
Copy-Item $apk $out -Force

# Windows: pasta portátil (sem instalador) em zip. O jpackage não existe no JBR 25: usa um JDK 21.
$desktopVersion = [regex]::Match((Get-Content desktopApp/build.gradle.kts -Raw), 'packageVersion\s*=\s*"([^"]+)"').Groups[1].Value
if ($desktopVersion -ne $version) { Fail "versão do Windows ($desktopVersion) diferente da do Android ($version)" }
$jdk21 = Get-ChildItem (Join-Path $HOME '.gradle/jdks') -Directory -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -match '21' -and (Test-Path (Join-Path $_.FullName 'bin/jpackage.exe')) } | Select-Object -First 1
if (-not $jdk21) { Fail 'JDK 21 com jpackage não encontrado em ~/.gradle/jdks' }
$oldJava = $env:JAVA_HOME; $env:JAVA_HOME = $jdk21.FullName
& ./gradlew.bat :desktopApp:createDistributable --console=plain
$env:JAVA_HOME = $oldJava
if ($LASTEXITCODE -ne 0) { Fail 'pacote do Windows falhou' }
$zip = Join-Path 'build' "OmniFlash-$version-windows.zip"
Compress-Archive -Path 'desktopApp/build/compose/binaries/main/app/OmniFlash' -DestinationPath $zip -Force
Write-Host "OK: $out e $zip prontos ($tag)" -ForegroundColor Green
if ($DryRun) { exit 0 }

$notes = @"
OmniFlash $version (Android + Windows)

Android: baixe ``OmniFlash-$version.apk`` no celular e abra. Na primeira vez o Android pede para
permitir instalar apps desta origem. Versões novas instalam por cima, sem perder os dados.

Windows (sem instalador): baixe ``OmniFlash-$version-windows.zip``, extraia e abra ``OmniFlash\OmniFlash.exe``.
Os dados ficam em ``%USERPROFILE%\.omniflash`` e continuam ao trocar de versão.
"@
gh release create $tag $out $zip --target $branch --title "OmniFlash $version" --notes $notes --latest
if ($LASTEXITCODE -ne 0) { Fail 'gh release create falhou' }
gh release view $tag --json tagName,assets --jq '.tagName + " " + (.assets | map(.name) | join(","))'
