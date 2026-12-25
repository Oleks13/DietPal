# Prova rapida del server DietPal, senza scrivere comandi a mano.
#
#   .\prova.ps1                         -> stato + risposta finta
#   .\prova.ps1 foto.jpg      -> analizza una foto vera
#   .\prova.ps1 *.jpg         -> analizza tutte le foto della cartella (tempi + risultati)
#   .\prova.ps1 -Url https://nome.ngrok-free.dev foto.jpg   -> prova passando da ngrok
#
# Se PowerShell blocca lo script:  powershell -ExecutionPolicy Bypass -File .\prova.ps1 ...

param(
    [string]$Foto = "",
    [string]$Url = "http://127.0.0.1:8000"
)

$ErrorActionPreference = "Stop"
$cartella = Split-Path -Parent $MyInvocation.MyCommand.Path      # Altro\benchmark
$radice = (Resolve-Path (Join-Path $cartella "..\..")).Path        # cartella del server (con .env)
$chiave = ((Get-Content (Join-Path $radice ".env")) | Where-Object { $_ -like "API_KEY=*" }) -replace "^API_KEY=", ""
$intestazioni = @("-H", "X-API-Key: $chiave", "-H", "ngrok-skip-browser-warning: 1")

Write-Host "== Stato ($Url/salute)" -ForegroundColor Cyan
& curl.exe -s "$Url/salute" @intestazioni
Write-Host "`n"

if (-not $Foto) {
    Write-Host "== Risposta finta (?finto=1)" -ForegroundColor Cyan
    & curl.exe -s -X POST "$Url/analizza?finto=1" @intestazioni
    Write-Host "`n`nPer una foto vera:  .\prova.ps1 percorso\foto.jpg"
    exit
}

# Percorso relativo: se non esiste dalla cartella corrente, cercalo nella cartella del server
if (-not (Test-Path $Foto) -and -not [IO.Path]::IsPathRooted($Foto)) { $Foto = Join-Path $cartella $Foto }
$foto_trovate = Get-ChildItem $Foto -File -ErrorAction SilentlyContinue | Where-Object { $_.Extension.ToLower() -in ".jpg", ".jpeg", ".png", ".webp" }
if (-not $foto_trovate) { Write-Host "Nessuna foto JPEG/PNG/WebP trovata in: $Foto" -ForegroundColor Red; exit 1 }
foreach ($f in $foto_trovate) {
    $tipo = switch ($f.Extension.ToLower()) { ".png" { "image/png" } ".webp" { "image/webp" } default { "image/jpeg" } }
    Write-Host "== $($f.Name)" -ForegroundColor Cyan
    $t = Measure-Command { $r = & curl.exe -s -X POST "$Url/analizza" @intestazioni -F "foto=@$($f.FullName);type=$tipo" }
    if ($r -match "Troppe richieste|Rate limit exceeded") {
        Write-Host "Limite di 10 foto al minuto raggiunto: aspetto 60 secondi..." -ForegroundColor DarkYellow
        Start-Sleep 60
        $t = Measure-Command { $r = & curl.exe -s -X POST "$Url/analizza" @intestazioni -F "foto=@$($f.FullName);type=$tipo" }
    }
    try {
        $j = $r | ConvertFrom-Json
        if ($j.detail) { Write-Host "Errore: $($j.detail)" -ForegroundColor Red; continue }
        Write-Host ("Piatto: {0}   ({1} s totali, {2} s nel modello)" -f $j.piatto, [math]::Round($t.TotalSeconds, 1), $j.secondi)
        $j.alimenti | Format-Table @{n='alimento'; e={$_.nome}}, grammi, confidenza,
            @{n='voce banca dati'; e={"[{0}] {1}" -f $_.alimento.fonte, $_.alimento.nome}},
            @{n='kcal'; e={[math]::Round($_.valori.kcal)}}, @{n='prot'; e={$_.valori.proteine}},
            @{n='carb'; e={$_.valori.carboidrati}}, @{n='grassi'; e={$_.valori.grassi}} -AutoSize |
            Out-String -Width 200 | Write-Host
        Write-Host ("TOTALE: {0:N0} kcal, proteine {1} g, carboidrati {2} g, grassi {3} g`n" -f `
            $j.totale.kcal, $j.totale.proteine, $j.totale.carboidrati, $j.totale.grassi) -ForegroundColor Yellow
    } catch {
        Write-Host $r
    }
}
