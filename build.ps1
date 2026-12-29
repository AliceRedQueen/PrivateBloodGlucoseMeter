# Tests, builds and signs PrivateBloodGlucoseMeter using only the JDK and Android SDK command-line tools. No downloads.
param([string]$Sdk = $env:ANDROID_HOME, [string]$BuildTools = '36.0.0', [string]$Platform = 'android-36')
$ErrorActionPreference = 'Stop'
if (-not $Sdk) { $Sdk = "${env:ProgramFiles(x86)}\Android\android-sdk" }
$bt = "$Sdk\build-tools\$BuildTools"; $jar = "$Sdk\platforms\$Platform\android.jar"
foreach ($p in $bt, $jar) { if (-not (Test-Path $p)) { throw "Missing: $p" } }
Set-Location $PSScriptRoot

function Invoke-Step($name, [scriptblock]$cmd) {
    Write-Host "== $name"
    & $cmd
    if ($LASTEXITCODE -ne 0) { throw "$name failed (exit $LASTEXITCODE)" }
}

if (Test-Path build) { Remove-Item build -Recurse -Force }
$null = New-Item -ItemType Directory build\test, build\gen, build\classes, build\dex
$core = @(Get-ChildItem src\org\privatebloodglucosemeter\core\*.java | ForEach-Object FullName)
$app = @(Get-ChildItem src\org\privatebloodglucosemeter\app\*.java | ForEach-Object FullName)
$test = @(Get-ChildItem test -Recurse -Filter *.java | ForEach-Object FullName)

Invoke-Step 'Compile tests' { javac --release 17 -encoding UTF-8 -d build\test $core $test }
Invoke-Step 'Run tests' { java -cp build\test org.privatebloodglucosemeter.core.CoreTest }
Invoke-Step 'Compile resources' { & "$bt\aapt2.exe" compile --dir res -o build\res.zip }
Invoke-Step 'Link resources' { & "$bt\aapt2.exe" link -o build\app.zip -I $jar --manifest AndroidManifest.xml --java build\gen build\res.zip }
$gen = @(Get-ChildItem build\gen -Recurse -Filter *.java | ForEach-Object FullName)
Invoke-Step 'Compile app' { javac --release 17 -encoding UTF-8 -XDstringConcat=inline -cp $jar -d build\classes $core $app $gen }
Invoke-Step 'Pack classes' { jar --create --file build\classes.jar -C build\classes . }
Invoke-Step 'Convert to DEX' { & "$bt\d8.bat" --release --min-api 33 --lib $jar --output build\dex build\classes.jar }
Invoke-Step 'Add DEX' { jar uMf build\app.zip -C build\dex classes.dex }
Invoke-Step 'Align' { & "$bt\zipalign.exe" -p 4 build\app.zip build\aligned.apk }

$ks = 'local-signing\test.keystore'
if (-not (Test-Path $ks)) {
    $null = New-Item -ItemType Directory -Force local-signing
    Invoke-Step 'Create local test key' { keytool -genkeypair -keystore $ks -storepass android -keypass android -alias test -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=PrivateBloodGlucoseMeter local test key' }
}
Invoke-Step 'Sign' { & "$bt\apksigner.bat" sign --ks $ks --ks-pass pass:android --out build\PrivateBloodGlucoseMeter.apk build\aligned.apk }
Invoke-Step 'Verify signature' { & "$bt\apksigner.bat" verify build\PrivateBloodGlucoseMeter.apk }

# Release gate: exactly these permissions, nothing else.
$want = 'android.permission.BLUETOOTH_CONNECT', 'android.permission.BLUETOOTH_SCAN'
$dump = & "$bt\aapt2.exe" dump permissions build\PrivateBloodGlucoseMeter.apk
if ($LASTEXITCODE -ne 0) { throw 'Could not read APK permissions' }
$got = @($dump | Select-String "permission[^:]*: name='([^']+)'" | ForEach-Object { $_.Matches[0].Groups[1].Value } | Sort-Object -Unique)
if (Compare-Object $want $got) { throw "Unexpected permissions: $($got -join ', ')" }
Write-Host "== Permissions OK: $($got -join ', ')"
Write-Host "Built $PSScriptRoot\build\PrivateBloodGlucoseMeter.apk"
