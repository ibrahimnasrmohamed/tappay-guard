$ErrorActionPreference = "Stop"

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
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$bt = "$sdk\build-tools\36.1.0"
$androidJar = "$sdk\platforms\android-36\android.jar"
$keystore = "$proj\tappayguard.keystore"

function Assert-Ok($step) {
    if ($LASTEXITCODE -ne 0) {
        throw "Build failed at step: $step (exit code $LASTEXITCODE)"
    }
}

if (-not (Test-Path $keystore)) {
    & $keytool -genkeypair -v -keystore $keystore -storepass android -keypass android -alias tappayguard -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Ibrahim, OU=TapPayGuard, O=Personal, L=Cairo, C=EG"
    Assert-Ok "keytool"
}

Remove-Item -Recurse -Force $build -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path "$build\gen", "$build\classes" | Out-Null

& "$bt\aapt2.exe" compile --dir "$proj\res" -o "$build\res.zip"
Assert-Ok "aapt2 compile"

& "$bt\aapt2.exe" link -o "$build\unaligned.apk" -I $androidJar --manifest "$proj\AndroidManifest.xml" --java "$build\gen" "$build\res.zip"
Assert-Ok "aapt2 link"

$javaFiles = @(Get-ChildItem "$proj\src" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
$javaFiles += @(Get-ChildItem "$build\gen" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
& $javac -source 11 -target 11 -encoding UTF-8 -classpath $androidJar -d "$build\classes" $javaFiles
Assert-Ok "javac"

$classFiles = @(Get-ChildItem "$build\classes" -Recurse -Filter "*.class" | ForEach-Object { $_.FullName })
& "$bt\d8.bat" --min-api 26 --lib $androidJar --output "$build" $classFiles
Assert-Ok "d8"

Copy-Item "$build\unaligned.apk" "$build\with-dex.apk" -Force
python -c "import zipfile; z=zipfile.ZipFile(r'$build\with-dex.apk','a',compression=zipfile.ZIP_DEFLATED); z.write(r'$build\classes.dex','classes.dex'); z.close()"
Assert-Ok "zip classes.dex"

& "$bt\zipalign.exe" -f -p 4 "$build\with-dex.apk" "$build\aligned.apk"
Assert-Ok "zipalign"

& "$bt\apksigner.bat" sign --ks $keystore --ks-pass pass:android --key-pass pass:android --ks-key-alias tappayguard --out "$build\TapPayGuard.apk" "$build\aligned.apk"
Assert-Ok "apksigner"

& "$bt\apksigner.bat" verify --verbose "$build\TapPayGuard.apk"
Assert-Ok "apksigner verify"

$size = (Get-Item "$build\TapPayGuard.apk").Length
Write-Host "SUCCESS: $build\TapPayGuard.apk ($size bytes)"
