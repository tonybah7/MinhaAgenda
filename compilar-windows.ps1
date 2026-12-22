$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not $env:JAVA_HOME) {
  $jbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
  if (Test-Path "$jbr\bin\java.exe") { $env:JAVA_HOME = $jbr }
}
if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
  throw 'Instale o Android Studio (com JDK 17 ou 21) ou configure JAVA_HOME.'
}
if (-not $env:ANDROID_HOME) {
  if ($env:ANDROID_SDK_ROOT) { $env:ANDROID_HOME = $env:ANDROID_SDK_ROOT }
  else { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
}
if (-not (Test-Path "$env:ANDROID_HOME\platforms\android-35\android.jar")) {
  throw 'No Android Studio, abra SDK Manager e instale Android 15 (API 35) e Android SDK Build-Tools 35.0.0.'
}
$cache = Join-Path $env:LOCALAPPDATA 'MinhaAgendaBuild'
$gradle = Join-Path $cache 'gradle-8.9\bin\gradle.bat'
if (-not (Test-Path $gradle)) {
  New-Item -ItemType Directory -Force $cache | Out-Null
  $file = Join-Path $cache 'gradle-8.9-bin.zip'
  Write-Host 'Baixando o Gradle oficial (somente na primeira compilacao)...'
  Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-8.9-bin.zip' -OutFile $file
  Expand-Archive -Path $file -DestinationPath $cache -Force
}
& $gradle --no-daemon assembleDebug
if ($LASTEXITCODE -ne 0) { throw 'O Gradle encontrou um erro durante a compilacao.' }
Copy-Item 'app\build\outputs\apk\debug\app-debug.apk' 'MinhaAgenda.apk' -Force
Write-Host 'APK criado na pasta do projeto: MinhaAgenda.apk' -ForegroundColor Green
