param([string]$JavaHome=$env:JAVA_HOME)
$ErrorActionPreference='Stop'
$taskRoot=Split-Path $PSScriptRoot -Parent
$taskJar=Join-Path $taskRoot 'backend/target/coffee-ordering-0.1.0-SNAPSHOT.jar'
if(-not(Test-Path -LiteralPath $taskJar)){$taskJar=Join-Path $taskRoot 'runtime/coffee-ordering.jar'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$taskArchive=[IO.Compression.ZipFile]::OpenRead($taskJar)
try {
    $taskEntry=$taskArchive.Entries|Where-Object {$_.FullName -match '^BOOT-INF/lib/spring-security-crypto-[^/]+\.jar$'}|Select-Object -First 1
    if(-not $taskEntry){throw 'Missing BCrypt dependency'}
    $taskTemp=Join-Path ([IO.Path]::GetTempPath()) ('coffee-password-'+[Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $taskTemp|Out-Null
    $taskLibrary=Join-Path $taskTemp 'crypto.jar'
    [IO.Compression.ZipFileExtensions]::ExtractToFile($taskEntry,$taskLibrary)
    $taskLogging=$taskArchive.Entries|Where-Object {$_.FullName -match '^BOOT-INF/lib/spring-jcl-[^/]+\.jar$'}|Select-Object -First 1
    $taskLoggingPath=Join-Path $taskTemp 'logging.jar'
    [IO.Compression.ZipFileExtensions]::ExtractToFile($taskLogging,$taskLoggingPath)
}finally{$taskArchive.Dispose()}
try {
    $taskClassPath=$taskLibrary+[IO.Path]::PathSeparator+$taskLoggingPath
    & (Join-Path $JavaHome 'bin/java.exe') '--class-path' $taskClassPath (Join-Path $taskRoot 'tools/PasswordHash.java')
    if($LASTEXITCODE -ne 0){throw 'Password hash generation failed'}
}finally{Remove-Item -LiteralPath $taskLibrary;Remove-Item -LiteralPath $taskLoggingPath;Remove-Item -LiteralPath $taskTemp}
