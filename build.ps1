# Windows PowerShell 5.1+ or PowerShell 7. JDK 17 or newer is required.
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
$api = Get-HeartHomeLibrary 'spigot-1.16.5.jar' 'https://hub.spigotmc.org/nexus/content/repositories/snapshots/org/spigotmc/spigot-api/1.16.5-R0.1-SNAPSHOT/spigot-api-1.16.5-R0.1-20210611.041013-99-shaded.jar' '0041D10074BAB41D0B646D574A3A5B27E4D9D219C48D35B57657A4B03118EC50'
$papi = Get-HeartHomeLibrary 'papi.jar' 'https://repo.extendedclip.com/releases/me/clip/placeholderapi/2.11.6/placeholderapi-2.11.6.jar' 'B20CB09DB1CD79F76B9172E5114DFDE6F34C558069E3BD7B72B14F718BC5DFFD'
$h2 = Get-HeartHomeLibrary 'h2.jar' 'https://repo.maven.apache.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar' '8DAE62D22DB8982C3DCB3826EDB9C727C5D302063A67EEF7D63D82DE401F07D3'
$bundleDir = Join-Path 'target' ([Guid]::NewGuid().ToString('N'))
$mainDir = Join-Path $bundleDir 'main'
$testDir = Join-Path $bundleDir 'test'
$null = New-Item -ItemType Directory -Force -Path $mainDir,$testDir
$production = (Get-ChildItem -LiteralPath 'src/main/java' -Recurse -Filter '*.java').FullName
$tests = (Get-ChildItem -LiteralPath 'src/test/java' -Recurse -Filter '*.java').FullName
& javac --release 16 -encoding UTF-8 -proc:none -cp "$api;$papi" -d $mainDir $production
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }
& javac --release 16 -encoding UTF-8 -proc:none -cp "$mainDir;$api;$papi;$h2" -d $testDir $tests
if ($LASTEXITCODE -ne 0) { throw 'Test compilation failed' }
& java -cp "$testDir;$mainDir;src/main/resources;$api;$papi;$h2" cn.hearthome.FamilyTest $bundleDir
if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
$version = Select-String -LiteralPath 'src/main/resources/plugin.yml' -Pattern '^version: ([0-9.]+)$'
if (-not $version) { throw 'Missing plugin version' }
$jar = "target/HeartHome-$($version.Matches[0].Groups[1].Value).jar"
& jar --create --file $jar -C $mainDir . -C src/main/resources .
if ($LASTEXITCODE -ne 0) { throw 'Packaging failed' }
Get-FileHash -LiteralPath $jar -Algorithm SHA256
