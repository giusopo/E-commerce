<#
.SYNOPSIS
Lab 6: avvia jpt_service, il servizio dei modelli di AMBER, e aspetta che risponda su localhost:5001.

.DESCRIPTION
Se il container esiste lo riavvia, altrimenti lo crea dall'immagine jpt-service con scripts/jpt_service_avvio.py
al posto di service.py (correzioni descritte nello script e in benchmarking.md), come il workflow
benchmarks.yml. L'immagine si costruisce una volta dal repository di AMBER, al commit usato nel progetto:
  git clone https://github.com/AntonioTrovato/AMBER.git
  git -C AMBER checkout dcc5c654be1e87bf78079830b27c6a67eb8b8d25
  docker build -t jpt-service AMBER/jpt_service
Con -Ferma arresta il container.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/Start-JptService.ps1
powershell -ExecutionPolicy Bypass -File scripts/Start-JptService.ps1 -Ferma
#>
param(
    [string] $Container = 'jpt-service',
    [string] $Immagine = 'jpt-service',
    # Secondi di attesa massima: il caricamento di TensorFlow e dei modelli richiede circa un minuto.
    [int] $Attesa = 180,
    [switch] $Ferma
)

$ErrorActionPreference = 'Stop'
$progetto = Split-Path -Parent $PSScriptRoot

function Test-Servizio {
    try {
        $stato = Invoke-RestMethod -UseBasicParsing -TimeoutSec 3 -Uri 'http://localhost:5001/'
        return $stato.status
    } catch {
        return $null
    }
}

docker version --format '{{.Server.Version}}' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Docker non risponde: avviare Docker Desktop.' }

$stato = docker ps -a --filter "name=^/$Container$" --format '{{.State}}'

if ($Ferma) {
    if ($stato -eq 'running') { docker stop $Container | Out-Null; Write-Host "$Container fermato." }
    else { Write-Host "$Container non è in esecuzione." }
    return
}

if ($stato -eq 'running') {
    Write-Host "$Container è già in esecuzione."
} elseif ($stato) {
    Write-Host "Riavvio di $Container ($stato)."
    docker start $Container | Out-Null
} else {
    docker image inspect $Immagine --format '{{.Id}}' 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "Immagine $Immagine assente: costruirla come indicato in Get-Help di questo script." }
    $avvio = Join-Path $progetto 'scripts/jpt_service_avvio.py'
    Write-Host "Creazione di $Container dall'immagine $Immagine."
    docker run -d --name $Container -p 5001:5001 -v "${avvio}:/service/jpt_service_avvio.py:ro" $Immagine python jpt_service_avvio.py | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "docker run fallito (codice $LASTEXITCODE)." }
}

$fine = (Get-Date).AddSeconds($Attesa)
while (-not ($risposta = Test-Servizio)) {
    if ((Get-Date) -gt $fine) {
        $ErrorActionPreference = 'Continue'   # docker logs scrive anche su stderr
        docker logs --tail 20 $Container 2>&1 | ForEach-Object { "$_" }
        throw "jpt_service non risponde su localhost:5001 dopo $Attesa secondi."
    }
    Start-Sleep -Seconds 5
}
Write-Host "jpt_service pronto su localhost:5001: $risposta"
$ErrorActionPreference = 'Continue'   # docker logs scrive anche su stderr
docker logs $Container 2>&1 | ForEach-Object { "$_" } | Select-String -Pattern 'Modelli caricati' | ForEach-Object { Write-Host $_.Line }
