param([string]$Candidate = $env:JAVA_HOME)

$ErrorActionPreference = 'Stop'
$paths = @()
if (-not [string]::IsNullOrWhiteSpace($Candidate)) { $paths += $Candidate.Trim().Trim('"') }
$paths += (Get-ChildItem 'C:\Program Files\Microsoft\jdk-*' -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending | ForEach-Object FullName)
$paths += (Get-ChildItem 'C:\Program Files\Java\jdk-*' -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending | ForEach-Object FullName)
$paths += (Get-ChildItem 'C:\Program Files\Eclipse Adoptium\jdk-*' -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending | ForEach-Object FullName)
$paths += (Get-ChildItem 'C:\Program Files\Zulu\zulu-*' -Directory -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending | ForEach-Object FullName)
$paths += 'C:\Program Files\Android\Android Studio\jbr'
$paths += 'D:\Android\Android Studio\jbr'

$javaCommand = Get-Command java -ErrorAction SilentlyContinue
if ($null -ne $javaCommand) {
    $javaDirectory = Split-Path $javaCommand.Source -Parent
    $paths += (Split-Path $javaDirectory -Parent)
}

$seen = @{}
foreach ($path in $paths) {
    if ([string]::IsNullOrWhiteSpace($path)) { continue }
    $path = $path.Trim().Trim('"')
    try { $path = [System.IO.Path]::GetFullPath($path) } catch { continue }
    if ($seen.ContainsKey($path)) { continue }
    $seen[$path] = $true

    $java = Join-Path $path 'bin\java.exe'
    $keytool = Join-Path $path 'bin\keytool.exe'
    if (-not (Test-Path $java) -or -not (Test-Path $keytool)) { continue }
    $version = $null
    $previousErrorAction = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $version = (& $java -version 2>&1 | Select-Object -First 1) -join ''
    } finally {
        $ErrorActionPreference = $previousErrorAction
    }
    if ($version -match 'version\s+"?(\d+)(?:\.|")' -and [int]$Matches[1] -ge 17) {
        Write-Output $path
        exit 0
    }
}
exit 1
