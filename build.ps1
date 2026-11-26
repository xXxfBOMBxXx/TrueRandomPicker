param(
    [string]$JdkBin = "C:\Program Files\Java\jdk-27\bin"
)

$ErrorActionPreference = "Stop"
$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$BuildDir = Join-Path $Root "build"
$ClassesDir = Join-Path $BuildDir "classes"
$LibsDir = Join-Path $BuildDir "libs"
$DistDir = Join-Path $Root "dist"
$IcoPath = Join-Path $BuildDir "app.ico"
$JarPath = Join-Path $LibsDir "TrueRandomPicker.jar"

if (Test-Path $BuildDir) { Remove-Item $BuildDir -Recurse -Force }
if (Test-Path (Join-Path $DistDir "TrueRandomPicker")) {
    Remove-Item (Join-Path $DistDir "TrueRandomPicker") -Recurse -Force
}

New-Item -ItemType Directory -Force -Path $ClassesDir, $LibsDir, $DistDir | Out-Null

$Sources = Get-ChildItem (Join-Path $Root "src") -Recurse -Filter "*.java" | Select-Object -ExpandProperty FullName

Write-Host "Compiling Java sources..."
& (Join-Path $JdkBin "javac.exe") -encoding UTF-8 -d $ClassesDir $Sources
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "Creating JAR..."
& (Join-Path $JdkBin "jar.exe") --create --file $JarPath --main-class com.truerandom.Main -C $ClassesDir .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }

Write-Host "Generating Windows .ico..."
& (Join-Path $JdkBin "java.exe") -cp $ClassesDir com.truerandom.AppIcon $IcoPath
if ($LASTEXITCODE -ne 0) { throw "AppIcon failed" }

Write-Host "Running self-verification suite..."
& (Join-Path $JdkBin "java.exe") -jar $JarPath --verify
if ($LASTEXITCODE -ne 0) { throw "Verification failed" }

Write-Host "Packaging Windows .exe via jpackage..."
& (Join-Path $JdkBin "jpackage.exe") `
    --type app-image `
    --name "TrueRandomPicker" `
    --app-version "1.0.0" `
    --vendor "TrueRandom" `
    --description "Cryptographic True Random Number Picker" `
    --input $LibsDir `
    --main-jar "TrueRandomPicker.jar" `
    --main-class "com.truerandom.Main" `
    --dest $DistDir `
    --icon $IcoPath `
    --add-modules "java.base,java.desktop,jdk.crypto.mscapi,jdk.crypto.ec" `
    --jlink-options "--strip-debug --no-man-pages --no-header-files --compress=zip-6"
if ($LASTEXITCODE -ne 0) { throw "jpackage failed" }

Write-Host "Done! Executable ready at: $(Join-Path $DistDir 'TrueRandomPicker\TrueRandomPicker.exe')"
