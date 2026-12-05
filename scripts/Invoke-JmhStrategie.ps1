<#
.SYNOPSIS
Lab 6, step 5.3: confronta le strategie di warm-up (fisso e AMBER con oscnn, fcn, rocket) sugli stessi benchmark.

.DESCRIPTION
Esegue i benchmark una volta per strategia, in sequenza nella stessa sessione, così i risultati sono
confrontabili. Per ogni strategia scrive in risultati-jmh/ l'output di JMH (<prefisso>-<strategia>.txt) e il JSON
(.json); le durate e l'alimentazione vanno in <prefisso>-durate.txt.

- fisso: warm-up e misura delle annotazioni dei benchmark (5 + 5 iterazioni da 1 s);
- oscnn, fcn, rocket: warm-up dinamico di AMBER (-hmodel), con iterazioni da 100 ms (-w/-r), che il jar
  precompilato di AMBER non imposta da solo (benchmarking.md, sezione 6).

Prerequisiti: jar dei benchmark (./mvnw -Pjmh clean package -DskipTests) e, per AMBER, jpt_service in
ascolto su localhost:5001 (benchmarking.md e scripts/jpt_service_avvio.py).

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/Invoke-JmhStrategie.ps1
powershell -ExecutionPolicy Bypass -File scripts/Invoke-JmhStrategie.ps1 -Strategie fisso,oscnn -Prefisso 11-prova
#>
param(
    # Java con cui eseguire JMH: la stessa Temurin 21 delle misure precedenti (risultati-jmh/README.md).
    [string] $Java = "$env:USERPROFILE\.jdks\jdk-21.0.13.1+2\bin\java.exe",
    # Strategie separate da virgole, tra fisso, oscnn, fcn e rocket.
    [string] $Strategie = 'fisso,oscnn,fcn,rocket',
    # Due benchmark stabili (escape, contiene) e due instabili (JU2JMH).
    [string] $Benchmark = 'HtmlEscapeBenchmark.escape$|CartBeanBenchmark.contiene|ProductControlTest_JU5Benchmark.benchmark_read|CartBeanTest_JU5Benchmark.benchmark_addProduct',
    # Parametri dei benchmark, separati da spazi.
    [string] $Parametri = '-p tipo=DESCRIZIONE -p prodotti=50',
    [string] $Prefisso = '10-strategia'
)

$ErrorActionPreference = 'Stop'
# Con powershell -File le liste arrivano come un unico testo: si dividono qui.
$elencoStrategie = @($Strategie -split '[,\s]+' | Where-Object { $_ })
$sconosciute = $elencoStrategie | Where-Object { $_ -notin 'fisso', 'oscnn', 'fcn', 'rocket' }
if ($sconosciute) { throw "Strategie sconosciute: $($sconosciute -join ', ') (ammesse: fisso, oscnn, fcn, rocket)." }
$opzioniParametri = @($Parametri -split '\s+' | Where-Object { $_ })
$progetto = Split-Path -Parent $PSScriptRoot
$jar = Join-Path $progetto 'target/jmh/benchmarks.jar'
$risultati = Join-Path $progetto 'risultati-jmh'

if (-not (Test-Path -LiteralPath $Java -PathType Leaf)) { throw "Java non trovato: $Java (parametro -Java)." }
if (-not (Test-Path -LiteralPath $jar -PathType Leaf)) { throw 'Jar dei benchmark assente: ./mvnw -Pjmh clean package -DskipTests' }
if ($elencoStrategie | Where-Object { $_ -ne 'fisso' }) {
    try {
        $stato = Invoke-RestMethod -UseBasicParsing -TimeoutSec 5 -Uri 'http://localhost:5001/'
        Write-Host "jpt_service: $($stato.status)"
    } catch {
        throw 'jpt_service non risponde su localhost:5001: avviarlo (docker start jpt-service) prima delle strategie AMBER.'
    }
}

function Get-Alimentazione {
    $batteria = Get-CimInstance Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $batteria) { return 'nessuna batteria' }
    $fonte = if ($batteria.BatteryStatus -eq 2) { 'alimentatore' } else { 'batteria' }
    "$fonte, carica $($batteria.EstimatedChargeRemaining)%"
}

$durate = Join-Path $risultati "$Prefisso-durate.txt"
$righe = [System.Collections.Generic.List[string]]::new()
$righe.Add("inizio $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') | $(Get-Alimentazione)")

foreach ($strategia in $elencoStrategie) {
    $base = Join-Path $risultati "$Prefisso-$strategia"
    $opzioni = @()
    if ($strategia -ne 'fisso') { $opzioni = @('-hmodel', $strategia, '-w', '100ms', '-r', '100ms') }
    Write-Host "== ${strategia}: $(Get-Date -Format 'HH:mm:ss')"
    $orologio = [System.Diagnostics.Stopwatch]::StartNew()
    # Avvisi su stderr (Mockito, agenti Java) non devono interrompere JMH, nemmeno se l'output è rediretto.
    $ErrorActionPreference = 'Continue'
    & $Java -jar $jar $Benchmark @opzioniParametri @opzioni -rf json -rff "$base.json" -o "$base.txt"
    $codice = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    $orologio.Stop()
    $riga = '{0} exit={1} durata={2:N0}s' -f $strategia, $codice, $orologio.Elapsed.TotalSeconds
    $righe.Add($riga)
    Write-Host $riga
    if ($codice -ne 0) { Write-Warning "JMH terminato con codice ${codice}: vedere $base.txt" }
}

$righe.Add("fine $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') | $(Get-Alimentazione)")
[IO.File]::WriteAllLines($durate, [string[]] $righe, [Text.UTF8Encoding]::new($false))
Write-Host "Durate in $durate"
