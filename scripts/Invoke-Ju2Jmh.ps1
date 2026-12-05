<#
.SYNOPSIS
Lab 6, step 5.2: converte una classe di test JUnit 5 in un benchmark JMH con JU2JMH (modalità runner).

.DESCRIPTION
Compila i test del progetto, ricava il classpath delle dipendenze (servono per caricare test con Mockito o le API
delle servlet) e lancia il convertitore di junit-to-jmh, che scrive <Classe>_JU5Benchmark.java in src/jmh/java.
JU2JMH converte solo i metodi @Test, non i @ParameterizedTest. Il codice generato va rivisto a mano come gli altri
benchmark di JU2JMH (step 3.4): warm-up, misura e fork, verifica che i test passino, System.out scartato.

junit-to-jmh si scarica una volta, fuori dal progetto:
  git clone https://github.com/alniniclas/junit-to-jmh.git

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/Invoke-Ju2Jmh.ps1 -Classe control.ProductControlTest
#>
param(
    # Nome completo della classe di test, per esempio control.ProductControlTest.
    [Parameter(Mandatory = $true)]
    [string] $Classe,
    [string] $Ju2JmhHome = "$env:USERPROFILE\tools\junit-to-jmh",
    # JDK con cui gira Gradle: la stessa Temurin 21 dei benchmark; se manca, JAVA_HOME attuale.
    [string] $JavaHome = "$env:USERPROFILE\.jdks\jdk-21.0.13.1+2",
    # Cartella dei sorgenti generati.
    [string] $Destinazione
)

$ErrorActionPreference = 'Stop'
$progetto = Split-Path -Parent $PSScriptRoot
if (-not $Destinazione) { $Destinazione = Join-Path $progetto 'src/jmh/java' }
$gradle = Join-Path $Ju2JmhHome 'gradlew.bat'
if (-not (Test-Path -LiteralPath $gradle -PathType Leaf)) {
    throw "junit-to-jmh non trovato in $Ju2JmhHome (parametro -Ju2JmhHome)."
}
New-Item -ItemType Directory -Force -Path $Destinazione | Out-Null
$generato = Join-Path $Destinazione (($Classe -replace '\.', '/') + '_JU5Benchmark.java')
if (Test-Path -LiteralPath $generato) {
    throw "$generato esiste già: rinominarlo o cancellarlo prima di rigenerarlo (contiene le modifiche fatte a mano)."
}

Write-Host '== Compilazione dei test e classpath delle dipendenze'
Push-Location $progetto
try {
    & (Join-Path $PSScriptRoot 'Invoke-Maven.ps1') -q -B -DskipTests test-compile dependency:build-classpath '-Dmdep.outputFile=target/ju2jmh-classpath.txt'
    if ($LASTEXITCODE -ne 0) { throw "Compilazione Maven fallita (codice $LASTEXITCODE)." }
} finally {
    Pop-Location
}
$dipendenze = (Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $progetto 'target/ju2jmh-classpath.txt')).Trim()
$classpath = (Join-Path $progetto 'target/test-classes') + ';' + (Join-Path $progetto 'target/classes') + ';' + $dipendenze
$sorgenti = Join-Path $progetto 'src/test/java'

Write-Host "== Conversione di $Classe con JU2JMH"
$javaHomePrecedente = $env:JAVA_HOME
if (Test-Path -LiteralPath (Join-Path $JavaHome 'bin/java.exe')) { $env:JAVA_HOME = $JavaHome }
Push-Location $Ju2JmhHome
try {
    $argomenti = "`"$sorgenti`" `"$classpath`" `"$Destinazione`" $Classe --ju-runner-benchmark"
    & $gradle -q :converter:run "--args=$argomenti"
    $codice = $LASTEXITCODE
    & $gradle -q --stop | Out-Null
} finally {
    Pop-Location
    $env:JAVA_HOME = $javaHomePrecedente
}
if ($codice -ne 0) { throw "JU2JMH terminato con codice $codice." }
if (Test-Path -LiteralPath $generato) {
    Write-Host "Generato: $generato"
    Write-Host 'Rivederlo a mano come CartBeanTest_JU5Benchmark e ProductControlTest_JU5Benchmark prima di misurarlo.'
} else {
    Write-Warning "JU2JMH non ha generato $generato (la classe ha metodi @Test?)."
}
