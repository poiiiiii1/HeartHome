# Windows PowerShell 5.1+ or PowerShell 7. JDK 21 or newer is required.
param([string]$DependencyDirectory = (Join-Path $PSScriptRoot 'target/deps'))
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$null = New-Item -ItemType Directory -Force -Path $DependencyDirectory
function Get-HeartHomeLibrary([string]$Filename,[string]$Url,[string]$Digest) {
    $destination = Join-Path $DependencyDirectory $Filename
    if (-not (Test-Path -LiteralPath $destination)) {
        & curl.exe -fsSL --retry 2 --max-time 160 -o $destination $Url
        if ($LASTEXITCODE -ne 0) { throw "Download failed: $Filename" }
    }
    if ((Get-FileHash -LiteralPath $destination -Algorithm SHA256).Hash -ne $Digest) {
        throw "SHA-256 mismatch: $destination"
    }
    return (Resolve-Path -LiteralPath $destination).Path
}
$api = Get-HeartHomeLibrary 'api.jar' 'https://hub.spigotmc.org/nexus/content/repositories/snapshots/org/spigotmc/spigot-api/1.21.1-R0.1-SNAPSHOT/spigot-api-1.21.1-R0.1-20241022.152140-54-shaded.jar' 'CA73C014C34073A379DA186EADF2B65D9E24875686AA79C7A7D9BB536BF34AF7'
$papi = Get-HeartHomeLibrary 'papi.jar' 'https://repo.extendedclip.com/releases/me/clip/placeholderapi/2.11.6/placeholderapi-2.11.6.jar' 'B20CB09DB1CD79F76B9172E5114DFDE6F34C558069E3BD7B72B14F718BC5DFFD'
$h2 = Get-HeartHomeLibrary 'h2.jar' 'https://repo.maven.apache.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar' '8DAE62D22DB8982C3DCB3826EDB9C727C5D302063A67EEF7D63D82DE401F07D3'
$bundleDir = Join-Path 'target' ([Guid]::NewGuid().ToString('N'))
$mainDir = Join-Path $bundleDir 'main'
$testDir = Join-Path $bundleDir 'test'
$null = New-Item -ItemType Directory -Force -Path $mainDir,$testDir
$production = (Get-ChildItem -LiteralPath 'src/main/java' -Recurse -Filter '*.java').FullName
$tests = (Get-ChildItem -LiteralPath 'src/test/java' -Recurse -Filter '*.java').FullName
& javac --release 21 -encoding UTF-8 -proc:none -cp "$api;$papi" -d $mainDir $production
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }
& javac --release 21 -encoding UTF-8 -proc:none -cp "$mainDir;$api;$papi;$h2" -d $testDir $tests
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed' }
& java -cp "$testDir;$mainDir;src/main/resources;$api;$papi;$h2" cn.hearthome.FamilyTest $bundleDir
if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
& jar --create --file target/HeartHome-1.3.0.jar -C $mainDir . -C src/main/resources .
if ($LASTEXITCODE -ne 0) { throw 'Packaging failed' }
Get-FileHash -LiteralPath target/HeartHome-1.3.0.jar -Algorithm SHA256
