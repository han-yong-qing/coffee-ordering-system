param([string]$OutputDirectory = 'releases')
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path $PSScriptRoot -Parent
$taskOutput = [IO.Path]::GetFullPath((Join-Path $taskRoot $OutputDirectory))
New-Item -ItemType Directory -Force -Path $taskOutput | Out-Null
$taskName = 'coffee-ordering-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
$taskStage = Join-Path $taskOutput $taskName
New-Item -ItemType Directory -Path $taskStage | Out-Null
# 明确允许的源目录；过滤本地凭证、依赖、运行数据及编译缓存。
$taskDirectories = @('backend/src','backend/scripts','admin-web/src','miniprogram','sql','docs','scripts','deploy','tools')
$taskFiles = @('README.md','.gitignore','backend/pom.xml','backend/application-local.example.yml','admin-web/index.html','admin-web/package.json','admin-web/package-lock.json','admin-web/vite.config.js','admin-web/.env.example')
foreach ($taskDirectory in $taskDirectories) {
    $taskFiles += Get-ChildItem -LiteralPath (Join-Path $taskRoot $taskDirectory) -File -Recurse | ForEach-Object { [IO.Path]::GetRelativePath($taskRoot,$_.FullName) }
}
foreach ($taskRelative in $taskFiles | Sort-Object -Unique) {
    $taskNormalized = $taskRelative.Replace('\','/')
    if ($taskNormalized -match '(^|/)(node_modules|miniprogram_npm|target|dist|uploads|logs|\.local|backups)/|(^|/)application-local\.(yml|yaml|properties)$|(^|/)project\.private\.config\.json$|(^|/)(\.env(\.local|\..*\.local)?|env\.local\.js)$|\.(log|pid)$') { continue }
    $taskSource = Join-Path $taskRoot $taskRelative
    if (-not (Test-Path -LiteralPath $taskSource)) { throw "Missing source: $taskRelative" }
    $taskTarget = Join-Path $taskStage $taskRelative
    New-Item -ItemType Directory -Force -Path (Split-Path $taskTarget -Parent) | Out-Null
    Copy-Item -LiteralPath $taskSource -Destination $taskTarget
}
$taskJar = Join-Path $taskRoot 'backend/target/coffee-ordering-0.1.0-SNAPSHOT.jar'
if (-not (Test-Path -LiteralPath $taskJar)) { throw 'Build the backend first' }
if (-not (Test-Path -LiteralPath (Join-Path $taskRoot 'admin-web/dist/index.html'))) { throw 'Build admin-web first' }
New-Item -ItemType Directory -Path (Join-Path $taskStage 'runtime') | Out-Null
Copy-Item -LiteralPath $taskJar -Destination (Join-Path $taskStage 'runtime/coffee-ordering.jar')
Copy-Item -LiteralPath (Join-Path $taskRoot 'admin-web/dist') -Destination (Join-Path $taskStage 'runtime/admin-web') -Recurse
$taskManifest = Get-ChildItem -LiteralPath $taskStage -Recurse -File | ForEach-Object { [pscustomobject]@{path=[IO.Path]::GetRelativePath($taskStage,$_.FullName).Replace('\','/');sha256=(Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLower();bytes=$_.Length} }
$taskManifest | ConvertTo-Json -Depth 3 | Set-Content -LiteralPath (Join-Path $taskStage 'manifest.json') -Encoding UTF8
# 检查常见 API Key 格式，输出仅含路径，不打印匹配内容。
foreach ($taskFile in Get-ChildItem -LiteralPath $taskStage -Recurse -File | Where-Object { $_.Extension -in '.js','.cjs','.java','.yml','.json','.md','.sql','.env','.example' }) {
    $taskContent = [IO.File]::ReadAllText($taskFile.FullName)
    if ($taskContent -match '[0-9a-f]{32}\.[A-Za-z0-9]{16,}|sk-[A-Za-z0-9_-]{20,}') { throw "Credential pattern detected in $($taskFile.FullName)" }
}
$taskZip = Join-Path $taskOutput ($taskName + '.zip')
Compress-Archive -LiteralPath $taskStage -DestinationPath $taskZip
Get-FileHash -LiteralPath $taskZip -Algorithm SHA256 | Select-Object Path,Hash
