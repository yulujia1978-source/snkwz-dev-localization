[CmdletBinding()]
param(
    [ValidateSet('Gradle','Jdk','AndroidAdb','Ppsspp','AmprPack','PayloadSdk','Zlib','Xenia','NotoSansSC')]
    [string]$Name,

    [string]$WorkspaceRoot = (Split-Path -Parent $PSScriptRoot)
)

$root = (Resolve-Path -LiteralPath $WorkspaceRoot -ErrorAction Stop).Path
$toolPaths = [ordered]@{
    Gradle = '.tools/gradle-8.9/bin/gradle.bat'
    Jdk = '.tools/jdk/jdk-17.0.20.1+1/bin/java.exe'
    AndroidAdb = '.tools/sdk/platform-tools/adb.exe'
    Ppsspp = 'piposaru-zh/test-runtime/ppsspp/PPSSPPWindows64.exe'
    AmprPack = 'ampr-emu-0.4.2.1-fix/ampr-pack-tools-windows-x64/python-tools/ampr_pack.py'
    PayloadSdk = '.tools/ps5-payload-sdk'
    Zlib = '.tools/zlib-1.3.2'
    Xenia = 'xenia_canary_windows/xenia_canary.exe'
    NotoSansSC = '.tools/NotoSansSC-Variable.ttf'
}

if ($Name) {
    $path = Join-Path $root $toolPaths[$Name]
    if (-not (Test-Path -LiteralPath $path)) { throw "Workspace tool unavailable: $path" }
    (Get-Item -LiteralPath $path -Force).FullName
    return
}

foreach ($tool in $toolPaths.GetEnumerator()) {
    $path = Join-Path $root $tool.Value
    [pscustomobject]@{
        Name = $tool.Key
        Available = Test-Path -LiteralPath $path
        Path = $path
    }
}
