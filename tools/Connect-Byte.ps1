# Run in Windows PowerShell as the same Windows user that runs Nuvio.
param([switch]$Remove)
$ErrorActionPreference = 'Stop'
$path = Join-Path $HOME '.nuvio-byte'
if ($Remove) {
    if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
    return
}
$issue = (Read-Host 'Private Brain action bridge GitHub issue URL').Trim()
if ($issue -notmatch '^https://github\.com/[a-zA-Z0-9-]+/[a-zA-Z0-9_.-]+/issues/[1-9][0-9]*$') { throw 'Expected an issue URL' }
$secret = Read-Host 'Fine-grained token (Brain repo only, Issues read/write)' -AsSecureString
try {
    if ($secret.Length -lt 20) { throw 'Token missing or too short' }
    # Windows DPAPI, tied to this user. No token in the command line or app settings.
    @($issue, (ConvertFrom-SecureString $secret)) | Set-Content -LiteralPath $path -Encoding Ascii
} finally { $secret.Dispose() }
Write-Host 'Open What to watch > Byte > Settings, then enable Connect Byte on your own profile.'
