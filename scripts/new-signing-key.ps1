param()
$ErrorActionPreference = 'Stop'
$quantaRoot = [System.IO.Path]::GetFullPath((Split-Path -Parent $PSScriptRoot))
$quantaSigning = Join-Path $quantaRoot '.signing'
$quantaKeyPath = Join-Path $quantaSigning 'quanta-share-release.p12'
$quantaProperties = Join-Path $quantaSigning 'signing.properties'
if ((Test-Path -LiteralPath $quantaKeyPath) -or (Test-Path -LiteralPath $quantaProperties)) {
    throw 'A signing file already exists. Preserve the existing key for app updates.'
}
New-Item -ItemType Directory -Path $quantaSigning -Force | Out-Null
$quantaRandom = New-Object byte[] 32
$quantaGenerator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$quantaGenerator.GetBytes($quantaRandom)
$quantaPassword = [Convert]::ToBase64String($quantaRandom)
$quantaGenerator.Dispose()
$env:QS_SIGNING_BUILD_PASSWORD = $quantaPassword
try {
    $quantaLines = @('QS_KEYSTORE_FILE=.signing/quanta-share-release.p12', "QS_KEYSTORE_PASSWORD=$quantaPassword", 'QS_KEY_ALIAS=quanta-share', "QS_KEY_PASSWORD=$quantaPassword")
    $quantaTemp = Join-Path $quantaSigning 'signing.properties.tmp'
    [System.IO.File]::WriteAllLines($quantaTemp, $quantaLines, [System.Text.Encoding]::ASCII)
    Move-Item -LiteralPath $quantaTemp -Destination $quantaProperties
    # keytool reports successful generation to stderr; Windows PowerShell treats it as an error record.
    $ErrorActionPreference = 'Continue'
    & keytool -genkeypair -storetype PKCS12 -keystore $quantaKeyPath -alias quanta-share -keyalg RSA -keysize 3072 -sigalg SHA256withRSA -validity 10000 -dname 'CN=Quanta Share, OU=Android, O=Pyrexus, C=IN' -storepass:env QS_SIGNING_BUILD_PASSWORD -keypass:env QS_SIGNING_BUILD_PASSWORD -noprompt *> (Join-Path $quantaSigning 'key-generation.log')
    $quantaGenerationExit = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    if ($quantaGenerationExit -ne 0) { throw 'Key generation failed. Inspect the local signing log.' }
    $ErrorActionPreference = 'Continue'
    & keytool -list -v -keystore $quantaKeyPath -storetype PKCS12 -storepass:env QS_SIGNING_BUILD_PASSWORD *> (Join-Path $quantaSigning 'public-certificate.txt')
    $ErrorActionPreference = 'Stop'
    Write-Output 'Release signing key created locally in the ignored .signing directory.'
} finally {
    Remove-Item Env:QS_SIGNING_BUILD_PASSWORD -ErrorAction SilentlyContinue
    [Array]::Clear($quantaRandom, 0, $quantaRandom.Length)
    $quantaPassword = $null
}
