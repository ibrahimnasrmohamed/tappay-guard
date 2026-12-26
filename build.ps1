$ErrorActionPreference = "Stop"

# Ensure Rust/Cargo is on PATH
if (Test-Path "$env:USERPROFILE\.cargo\bin") {
    $env:PATH = "$env:USERPROFILE\.cargo\bin;$env:PATH"
}

# Auto-detect JDK (prefer jdk-25 or PATH javac/keytool)
if (Test-Path "C:\Program Files\Java\jdk-25\bin\keytool.exe") {
    $env:JAVA_HOME = "C:\Program Files\Java\jdk-25"
    $keytool = "$env:JAVA_HOME\bin\keytool.exe"
    $javac = "$env:JAVA_HOME\bin\javac.exe"
} else {
    $keytool = "keytool"
    $javac = "javac"
}

$proj = $PSScriptRoot
$build = "$proj\build"
$rustDir = "$proj\rust"
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$bt = "$sdk\build-tools\36.1.0"
$androidJar = "$sdk\platforms\android-36\android.jar"
$keystore = "$proj\tappayguard.keystore"

# Auto-detect Android NDK
$ndkRoot = "$sdk\ndk"
$ndkDir = Get-ChildItem $ndkRoot -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1 -ExpandProperty FullName
if (-not $ndkDir) {
    throw "Android NDK not found under $ndkRoot. Install Android NDK r27c+ first."
}
$ndkBin = "$ndkDir\toolchains\llvm\prebuilt\windows-x86_64\bin"
$arm64Linker = "$ndkBin\aarch64-linux-android26-clang.cmd"
$armv7Linker = "$ndkBin\armv7a-linux-androideabi26-clang.cmd"
if (-not (Test-Path $arm64Linker)) {
    throw "NDK clang linker not found: $arm64Linker"
}

function Assert-Ok($step) {
    if ($LASTEXITCODE -ne 0) {
        throw "Build failed at step: $step (exit code $LASTEXITCODE)"
    }
}

Write-Host "=== 1/6 Running Rust Unit Tests ==="
Push-Location $rustDir
try {
    cargo test
    Assert-Ok "cargo test"

    Write-Host "=== 2/6 Compiling Rust Native Library (arm64-v8a & armeabi-v7a) ==="
    $env:CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER = $arm64Linker
    $env:CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS = "-C link-arg=-Wl,-z,max-page-size=16384"
    cargo build --release --target aarch64-linux-android
    Assert-Ok "cargo build arm64-v8a"

    $env:CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER = $armv7Linker
    $env:CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_RUSTFLAGS = "-C link-arg=-Wl,-z,max-page-size=16384"
    cargo build --release --target armv7-linux-androideabi
    Assert-Ok "cargo build armeabi-v7a"
} finally {
    Pop-Location
}

$soArm64 = "$rustDir\target\aarch64-linux-android\release\libtappay_rust.so"
$soArmv7 = "$rustDir\target\armv7-linux-androideabi\release\libtappay_rust.so"

if (-not (Test-Path $keystore)) {
    & $keytool -genkeypair -v -keystore $keystore -storepass android -keypass android -alias tappayguard -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Ibrahim, OU=TapPayGuard, O=Personal, L=Cairo, C=EG"
    Assert-Ok "keytool"
}

Remove-Item -Recurse -Force $build -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path "$build\gen", "$build\classes" | Out-Null

Write-Host "=== 3/6 Compiling Android Resources (aapt2) ==="
& "$bt\aapt2.exe" compile --dir "$proj\res" -o "$build\res.zip"
Assert-Ok "aapt2 compile"

& "$bt\aapt2.exe" link -o "$build\unaligned.apk" -I $androidJar --manifest "$proj\AndroidManifest.xml" --java "$build\gen" "$build\res.zip"
Assert-Ok "aapt2 link"

Write-Host "=== 4/6 Compiling Thin Android System Bridge (javac + d8) ==="
$javaFiles = @(Get-ChildItem "$proj\src" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
$javaFiles += @(Get-ChildItem "$build\gen" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
& $javac -source 11 -target 11 -encoding UTF-8 -classpath $androidJar -d "$build\classes" $javaFiles
Assert-Ok "javac"

$classFiles = @(Get-ChildItem "$build\classes" -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& "$bt\d8.bat" --min-api 26 --lib $androidJar --output "$build" $classFiles
Assert-Ok "d8"

Write-Host "=== 5/6 Packaging classes.dex + Rust libtappay_rust.so ==="
Copy-Item "$build\unaligned.apk" "$build\with-dex.apk" -Force
python -c @"
import zipfile
with zipfile.ZipFile(r'$build\with-dex.apk', 'a', compression=zipfile.ZIP_DEFLATED) as z:
    z.write(r'$build\classes.dex', 'classes.dex')
    z.write(r'$soArm64', 'lib/arm64-v8a/libtappay_rust.so')
    z.write(r'$soArmv7', 'lib/armeabi-v7a/libtappay_rust.so')
"@
Assert-Ok "zip classes.dex and rust libs"

Write-Host "=== 6/6 Aligning & Signing APK ==="
& "$bt\zipalign.exe" -f -p 4 "$build\with-dex.apk" "$build\aligned.apk"
Assert-Ok "zipalign"

& "$bt\apksigner.bat" sign --ks $keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias tappayguard --out "$build\TapPayGuard.apk" "$build\aligned.apk"
Assert-Ok "apksigner"

& "$bt\apksigner.bat" verify --verbose "$build\TapPayGuard.apk"
Assert-Ok "apksigner verify"

$size = (Get-Item "$build\TapPayGuard.apk").Length
$arm64Size = (Get-Item $soArm64).Length
$armv7Size = (Get-Item $soArmv7).Length
Write-Host "SUCCESS: $build\TapPayGuard.apk ($size bytes | arm64=$arm64Size B, armv7=$armv7Size B)"
