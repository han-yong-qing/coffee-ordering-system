param([string]$JavaHome = $env:JAVA_HOME, [string]$Maven = 'mvn.cmd')
$ErrorActionPreference = 'Stop'
if (-not $JavaHome -or -not (Test-Path -LiteralPath (Join-Path $JavaHome 'bin/javac.exe'))) {
    throw '请设置 JAVA_HOME 为 JDK 21 目录，或传入 -JavaHome。'
}
$compilerVersion = & (Join-Path $JavaHome 'bin/javac.exe') '-version' 2>&1 | Out-String
if ($LASTEXITCODE -ne 0 -or $compilerVersion.Trim() -notmatch '^javac 21(?:\.|\s|$)') {
    throw '当前 JAVA_HOME 不是 JDK 21。请传入 -JavaHome 指定 JDK 21，详见 README。'
}
$env:JAVA_HOME = $JavaHome
$env:PATH = (Join-Path $JavaHome 'bin') + [IO.Path]::PathSeparator + $env:PATH
Push-Location (Split-Path $PSScriptRoot -Parent)
try {
    & $Maven '-Dfile.encoding=UTF-8' 'spring-boot:run'
    if ($LASTEXITCODE -ne 0) { throw "启动失败，退出码 $LASTEXITCODE" }
} finally { Pop-Location }
