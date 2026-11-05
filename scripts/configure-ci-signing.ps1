param([string]$Repository = 'Pyrexus/Quanta-Share-Android')
$ErrorActionPreference = 'Stop'
if ($Repository -notmatch '^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$') { throw 'Use an owner/repository name.' }
$quantaRoot = [System.IO.Path]::GetFullPath((Split-Path -Parent $PSScriptRoot))
$quantaProperties = Join-Path $quantaRoot '.signing/signing.properties'
$quantaValues = @{}
foreach ($quantaLine in [System.IO.File]::ReadAllLines($quantaProperties)) {
    if ($quantaLine -match '^(QS_[A-Z_]+)=(.*)$') { $quantaValues[$Matches[1]] = $Matches[2] }
}
foreach ($quantaName in @('QS_KEYSTORE_FILE', 'QS_KEYSTORE_PASSWORD', 'QS_KEY_ALIAS', 'QS_KEY_PASSWORD')) {
    if ([string]::IsNullOrWhiteSpace($quantaValues[$quantaName])) { throw "Missing local signing property: $quantaName" }
}
$quantaKeystore = [System.IO.Path]::GetFullPath((Join-Path $quantaRoot $quantaValues['QS_KEYSTORE_FILE']))
if (-not $quantaKeystore.StartsWith($quantaRoot + [System.IO.Path]::DirectorySeparatorChar, [System.StringComparison]::OrdinalIgnoreCase)) { throw 'The signing key must be inside this project.' }
$quantaSecrets = @{
    QS_KEYSTORE_BASE64 = [Convert]::ToBase64String([System.IO.File]::ReadAllBytes($quantaKeystore))
    QS_KEYSTORE_PASSWORD = $quantaValues['QS_KEYSTORE_PASSWORD']
    QS_KEY_ALIAS = $quantaValues['QS_KEY_ALIAS']
    QS_KEY_PASSWORD = $quantaValues['QS_KEY_PASSWORD']
}
$quantaGhPath = (Get-Command gh -CommandType Application).Source
try {
    foreach ($quantaSecret in $quantaSecrets.GetEnumerator()) {
        # Write directly to stdin, without a newline, shell interpolation, or secret arguments.
        $quantaStart = New-Object System.Diagnostics.ProcessStartInfo
        $quantaStart.FileName = $quantaGhPath
        $quantaStart.Arguments = "secret set $($quantaSecret.Key) --repo $Repository"
        $quantaStart.UseShellExecute = $false
        $quantaStart.CreateNoWindow = $true
        $quantaStart.RedirectStandardInput = $true
        $quantaStart.RedirectStandardOutput = $true
        $quantaStart.RedirectStandardError = $true
        $quantaProcess = [System.Diagnostics.Process]::Start($quantaStart)
        try {
            $quantaProcess.StandardInput.Write([string]$quantaSecret.Value)
            $quantaProcess.StandardInput.Close()
            if (-not $quantaProcess.WaitForExit(45000)) { $quantaProcess.Kill(); throw "GitHub timed out while setting $($quantaSecret.Key)." }
            if ($quantaProcess.ExitCode -ne 0) { throw "Could not configure $($quantaSecret.Key). Check GitHub CLI authentication and repository permissions." }
            Write-Output "Configured encrypted Actions secret: $($quantaSecret.Key)"
        } finally { $quantaProcess.Dispose() }
    }
} finally { $quantaSecrets.Clear(); $quantaValues.Clear() }
