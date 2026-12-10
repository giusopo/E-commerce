<#
.SYNOPSIS
Lab 5: verifica le specifiche JML con OpenJML, staticamente (ESC) e a runtime (RAC).

.DESCRIPTION
ESC dimostra con il prover Z3 tutti i metodi delle classi di $jmlClasses; l'esito è in
target/openjml-esc.log. RAC compila le stesse classi con i controlli dei contratti ed esegue tutti i test
JUnit su quelle classi (profilo Maven openjml-rac), compresi i test con il tag "rac".

Codici di uscita: 0 se ESC non trova errori o lascia solo obblighi aperti (codice 6 di OpenJML,
riportato come avviso) e i test RAC passano; diverso da 0 per errori di compilazione JML o test falliti.

.EXAMPLE
powershell -ExecutionPolicy Bypass -File scripts/Invoke-OpenJml.ps1
powershell -ExecutionPolicy Bypass -File scripts/Invoke-OpenJml.ps1 -Mode RAC -OpenJmlHome D:\openjml
#>
param(
    [string] $OpenJmlHome = 'C:\ojml',
    [ValidateSet('Both', 'ESC', 'RAC')]
    [string] $Mode = 'Both',
    # Secondi concessi al prover per ogni tentativo di prova. I metodi dimostrati richiedono meno di
    # 3 secondi: il margine evita che l'esito dipenda dalla velocità della macchina.
    [int] $EscTimeout = 10
)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$installMessage = 'Estrarre OpenJML per Windows in C:\ojml o usare -OpenJmlHome con la cartella di installazione.'
if (-not (Test-Path -LiteralPath $OpenJmlHome -PathType Container)) {
    throw $installMessage
}
$OpenJmlHome = (Resolve-Path -LiteralPath $OpenJmlHome).Path
$openjml = Join-Path $OpenJmlHome 'openjml.bat'
$runtime = Join-Path $OpenJmlHome 'jmlruntime.jar'
$racJava = Join-Path $OpenJmlHome 'jdk/bin/java.exe'
$sourceRoot = 'src/main/java'

# Classi con specifiche JML, divise secondo le categorie dello step 7.1 del Lab 5 (verification.md):
# state management (CartBean), data validation (gli altri bean, le funzioni di controllo dei form e
# Html.escape) e security checks (AuthFilter.isAreaAdmin, hashPassword, ordinamento di ProductModel).
# Delle servlet, del filtro e di ProductModel hanno un contratto solo quei metodi: il resto è codice di
# controller o di accesso al database, che lo step 7.1 sconsiglia. RAC compila tutte queste classi con i
# controlli; le altre girano nella versione normale.
$jmlClasses = @(
    'Model.Bean.CartBean', 'Model.Bean.ProductBean', 'Model.Bean.RecensioneBean', 'Model.Bean.OrdineBean',
    'Model.Bean.UserBean', 'control.Html', 'admin.AdminControl', 'control.ProductControl', 'control.CartControl',
    'control.UserControl', 'control.AuthFilter', 'GestioneIMG.GetPicturesControl', 'Model.ProductModel'
)
# Metodi su cui gira ESC: tutti quelli dei bean e, nelle altre classi, solo quelli con un contratto.
$escMethods = @(
    'Model.Bean.*', 'control.Html.*', 'admin.AdminControl.scontoValido', 'admin.AdminControl.prodottoDalForm',
    'control.ProductControl.punteggioValido', 'control.ProductControl.interoPositivo',
    'control.CartControl.sottoGiacenza', 'control.UserControl.datiRegistrazioneValidi', 'control.UserControl.vuoto',
    'control.UserControl.passwordIsValid', 'control.UserControl.isAllLetter', 'control.UserControl.isAlphanumeric',
    'control.UserControl.emailIsValid', 'control.UserControl.phoneNumberIsValid', 'control.UserControl.birthDateIsValid',
    'control.UserControl.hashPassword', 'control.AuthFilter.isAreaAdmin', 'GestioneIMG.GetPicturesControl.tipoImmagine',
    'Model.ProductModel.ordinaPerId'
)
$sources = $jmlClasses | ForEach-Object { "$sourceRoot/" + $_.Replace('.', '/') + '.java' }
# RAC non compila ProductModel: riscrive i try-with-resources e perde le eccezioni soppresse, quindi i test
# con query e chiusura entrambe fallite (17f, 17h) non passerebbero. Il suo contratto, ordinaPerId, è verificato da ESC.
$racSources = $sources | Where-Object { $_ -notlike '*/Model/ProductModel.java' }

if (-not (Test-Path -LiteralPath $openjml -PathType Leaf) -or
    -not (Test-Path -LiteralPath $runtime -PathType Leaf) -or
    -not (Test-Path -LiteralPath $racJava -PathType Leaf)) {
    throw $installMessage
}

function Invoke-OpenJmlCompiler([string] $ArgumentFile, [string[]] $JmlOptions, [string[]] $JavaOptions, [string] $LogFile) {
    # Il file di argomenti evita il limite di lunghezza di cmd.exe per i classpath Maven.
    $lines = $JavaOptions | ForEach-Object { '"' + $_.Replace('\', '\\').Replace('"', '\"') + '"' }
    [IO.File]::WriteAllLines($ArgumentFile, [string[]] $lines, [Text.UTF8Encoding]::new($false))
    # OpenJML scrive le diagnostiche su stderr: con 'Stop', PowerShell 5.1 le tratterebbe come errori dello
    # script. Ogni riga va sia a video, man mano, sia nel log. OpenJML scrive e PowerShell legge in UTF-8,
    # altrimenti la "à" dei nomi dei metodi diventa illeggibile.
    $ErrorActionPreference = 'Continue'
    $consoleEncoding = [Console]::OutputEncoding
    $log = [IO.StreamWriter]::new($LogFile, $false, [Text.UTF8Encoding]::new($false))
    try {
        [Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
        & $openjml '-J-Dstdout.encoding=UTF-8' '-J-Dstderr.encoding=UTF-8' --nullable-by-default @JmlOptions "@$ArgumentFile" 2>&1 |
            ForEach-Object {
                $line = "$_"
                $log.WriteLine($line)
                Write-Host $line
            }
    } finally {
        [Console]::OutputEncoding = $consoleEncoding
        $log.Dispose()
    }
}

Push-Location $projectRoot
try {
    & $openjml --version
    if ($LASTEXITCODE -ne 0) { throw "Avvio di OpenJML fallito (codice $LASTEXITCODE)." }

    $maven = "$PSScriptRoot/Invoke-Maven.ps1"
    $dependencies = 'target/openjml-classpath.txt'
    & $maven -DskipTests test-compile dependency:build-classpath "-Dmdep.outputFile=$dependencies"
    if ($LASTEXITCODE -ne 0) { throw "Compilazione Maven fallita (codice $LASTEXITCODE)." }

    $classpath = 'target/classes;' + (Get-Content -Raw -Encoding UTF8 -LiteralPath $dependencies).Trim()
    $compileOptions = @('-encoding', 'UTF-8', '-cp', $classpath, '--source-path', $sourceRoot) + $sources
    $escOpen = $false
    if ($Mode -ne 'RAC') {
        # ESC verifica solo i metodi elencati in $escMethods: quelli con un contratto.
        $escOptions = @('--esc', '--progress', '--show-summary', '--no-show-skipped', "--timeout=$EscTimeout", "--method=$($escMethods -join ',')")
        Invoke-OpenJmlCompiler (Join-Path $projectRoot 'target/openjml-esc.args') $escOptions $compileOptions `
            (Join-Path $projectRoot 'target/openjml-esc.log')
        # 6 = alcune asserzioni non dimostrate: è l'esito atteso, descritto in verification.md.
        if ($LASTEXITCODE -eq 6) {
            $escOpen = $true
        } elseif ($LASTEXITCODE -ne 0) {
            throw "ESC terminato con errori (codice $LASTEXITCODE): vedere target/openjml-esc.log."
        }
    }

    if ($Mode -ne 'ESC') {
        $racDirectory = Join-Path $projectRoot ('target/rac/' + [guid]::NewGuid().ToString('N'))
        New-Item -ItemType Directory -Force -Path $racDirectory | Out-Null
        Copy-Item -Path 'target/classes/*' -Destination $racDirectory -Recurse
        $racOptions = @('--rac', '--rac-compile-to-java-assert', '--rac-show-source=source')
        $racCompile = @('-implicit:none', '-d', $racDirectory, '-encoding', 'UTF-8', '-cp', $classpath, '--source-path', $sourceRoot) + $racSources
        Invoke-OpenJmlCompiler (Join-Path $projectRoot 'target/openjml-rac.args') $racOptions $racCompile `
            (Join-Path $projectRoot 'target/openjml-rac.log')
        if ($LASTEXITCODE -ne 0) { throw "Compilazione RAC fallita (codice $LASTEXITCODE)." }

        & $maven -Popenjml-rac "-Dopenjml.home=$OpenJmlHome" "-Dopenjml.rac.classes=$racDirectory" dependency:properties surefire:test
        if ($LASTEXITCODE -ne 0) { throw "Test RAC falliti (codice $LASTEXITCODE)." }
    }

    if ($escOpen) {
        Write-Warning 'ESC ha lasciato obblighi aperti: riepilogo in fondo a target/openjml-esc.log.'
    }
    exit 0
} finally {
    Pop-Location
}
