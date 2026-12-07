<#
.SYNOPSIS
Lab 6: esegue i benchmark JMH e salva output e JSON in risultati-jmh/<Nome>.txt e .json.

.DESCRIPTION
Usa la Temurin 21 delle misure precedenti (risultati-jmh/README.md); se non c'è, il java del PATH con un avviso.
Con -Compila, o se il jar manca, installa AMBER nel repository Maven locale (solo la prima volta) e crea
target/jmh/benchmarks.jar con il profilo jmh. Non sovrascrive risultati esistenti senza -Sovrascrivi.
Alla fine stampa la tabella dei risultati.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/Invoke-Jmh.ps1 -Nome 11-progetto
powershell -ExecutionPolicy Bypass -File scripts/Invoke-Jmh.ps1 -Nome 11-escape -Benchmark HtmlEscapeBenchmark -Compila
powershell -ExecutionPolicy Bypass -File scripts/Invoke-Jmh.ps1 -Nome 11-amber -Opzioni '-hmodel','oscnn','-w','100ms','-r','100ms'
#>
param(
    # Nome dei file in risultati-jmh/, senza estensione: per convenzione numero progressivo e contenuto.
    [Parameter(Mandatory = $true)]
    [string] $Nome,
    # Espressione regolare dei benchmark (predefinito: benchmark del progetto e di JU2JMH).
    [string] $Benchmark = 'benchmarks\.(HtmlEscape|CartBean)Benchmark|_JU5Benchmark',
    # Altre opzioni di JMH separate da spazi, per esempio "-p prodotti=50" o "-hmodel oscnn -w 100ms -r 100ms".
    [string] $Opzioni = '',
    [string] $Java = "$env:USERPROFILE\.jdks\jdk-21.0.13.1+2\bin\java.exe",
    [switch] $Compila,
    [switch] $Sovrascrivi
)

$ErrorActionPreference = 'Stop'
$progetto = Split-Path -Parent $PSScriptRoot
$jar = Join-Path $progetto 'target/jmh/benchmarks.jar'
$base = Join-Path $progetto "risultati-jmh/$Nome"

if (-not (Test-Path -LiteralPath $Java -PathType Leaf)) {
    Write-Warning "Java non trovato in ${Java}: uso il java del PATH, i risultati non sono confrontabili con le misure su Temurin 21."
    $Java = 'java'
}
if ((Test-Path -LiteralPath "$base.txt") -and -not $Sovrascrivi) {
    throw "risultati-jmh/$Nome.txt esiste già: scegliere un altro -Nome o aggiungere -Sovrascrivi."
}

if ($Compila -or -not (Test-Path -LiteralPath $jar -PathType Leaf)) {
    $maven = Join-Path $PSScriptRoot 'Invoke-Maven.ps1'
    $amber = Join-Path $env:USERPROFILE '.m2/repository/org/openjdk/jmh/jmh-core/1.37-extended'
    if (-not (Test-Path -LiteralPath $amber)) {
        Write-Host '== Installazione di AMBER (jmh-core 1.37-extended) nel repository Maven locale'
        & $maven -q -B install:install-file '-Dfile=libs/jmh-core-1.37-all.jar' '-DgroupId=org.openjdk.jmh' `
            '-DartifactId=jmh-core' '-Dversion=1.37-extended' '-Dpackaging=jar'
        if ($LASTEXITCODE -ne 0) { throw "Installazione di AMBER fallita (codice $LASTEXITCODE)." }
    }
    Write-Host '== Compilazione del jar dei benchmark'
    Push-Location $progetto
    try {
        & $maven -q -B -Pjmh clean package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw "Compilazione fallita (codice $LASTEXITCODE)." }
    } finally {
        Pop-Location
    }
}

$altreOpzioni = @($Opzioni -split '\s+' | Where-Object { $_ })
Write-Host "== JMH: $Benchmark $Opzioni"
Write-Host "   inizio $(Get-Date -Format 'HH:mm:ss'); l'output va in risultati-jmh/$Nome.txt"
# Avvisi su stderr (Mockito, agenti Java) non devono interrompere JMH, nemmeno se l'output è rediretto.
$ErrorActionPreference = 'Continue'
& $Java -jar $jar $Benchmark @altreOpzioni -rf json -rff "$base.json" -o "$base.txt"
$codice = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if (-not (Test-Path -LiteralPath "$base.txt")) {
    throw "JMH terminato con codice $codice senza scrivere risultati: controllare -Benchmark e -Opzioni."
}

$righe = Get-Content -LiteralPath "$base.txt" -Encoding UTF8
$righe | Select-String -Pattern '^# Run complete|non è passato' | ForEach-Object { Write-Host $_.Line }
$inizio = ($righe | Select-String -Pattern '^Benchmark\s.*Mode' | Select-Object -First 1).LineNumber
if ($inizio) { $righe[($inizio - 1)..($righe.Count - 1)] | Write-Host }
if ($codice -ne 0) { throw "JMH terminato con codice ${codice}: vedere risultati-jmh/$Nome.txt" }
