# Prova della chat dei consigli alimentari dal terminale, senza l'app.
#
#   .\prova_chat.ps1                                   apre la chat con Altro\benchmark\diario_esempio.json:
#                                                      scrivi le domande, "esci" per chiudere
#   .\prova_chat.ps1 -Saluto                           come sopra, ma il modello inizia con un commento
#   .\prova_chat.ps1 -Domanda "Come va la settimana?"  una sola domanda, poi chiude
#   .\prova_chat.ps1 -Diario mio_diario.json -Url https://nome.ngrok-free.dev
#
# Alla fine la chat viene sempre chiusa: il server cancella diario e conversazione.
# Se PowerShell blocca lo script:  powershell -ExecutionPolicy Bypass -File .\prova_chat.ps1 ...

param(
    [string]$Diario = "diario_esempio.json",
    [string]$Url = "http://127.0.0.1:8000",
    [string[]]$Domanda = @(),
    [switch]$Saluto
)

$ErrorActionPreference = "Stop"
$cartella = Split-Path -Parent $MyInvocation.MyCommand.Path      # Altro\benchmark
$radice = (Resolve-Path (Join-Path $cartella "..\..")).Path        # cartella del server (con .env)
if (-not (Test-Path $Diario)) { $Diario = Join-Path $cartella $Diario }
$Diario = (Resolve-Path $Diario).Path  # percorso completo: .NET non usa la cartella corrente di PowerShell
$chiave = ((Get-Content (Join-Path $radice ".env")) | Where-Object { $_ -like "API_KEY=*" }) -replace "^API_KEY=", ""
$intestazioni = @{ "X-API-Key" = $chiave; "ngrok-skip-browser-warning" = "1" }

function Send-Richiesta([string]$Metodo, [string]$Percorso, $Oggetto) {
    $parametri = @{ Method = $Metodo; Uri = "$Url$Percorso"; Headers = $intestazioni; UseBasicParsing = $true }
    if ($null -ne $Oggetto) {
        $parametri.Body = [Text.Encoding]::UTF8.GetBytes(($Oggetto | ConvertTo-Json -Depth 10 -Compress))
        $parametri.ContentType = "application/json; charset=utf-8"
    }
    try {
        $r = Invoke-WebRequest @parametri
    } catch {
        $dettaglio = $_.ErrorDetails.Message
        throw "Errore $($_.Exception.Response.StatusCode.value__) su $Percorso : $dettaglio"
    }
    return [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray()) | ConvertFrom-Json
}

$corpo = [Text.Encoding]::UTF8.GetString([IO.File]::ReadAllBytes($Diario)) | ConvertFrom-Json
$corpo | Add-Member -NotePropertyName saluto -NotePropertyValue ([bool]$Saluto) -Force

$t = Measure-Command { $chat = Send-Richiesta POST "/chat" $corpo }
$r = $chat.riepilogo
Write-Host ("Chat aperta in {0:N1} s - modello {1}, contesto {2} token (diario circa {3} token)" -f `
    $t.TotalSeconds, $chat.modello, $chat.contesto_token, $chat.token_diario_stimati) -ForegroundColor Cyan
Write-Host ("Diario: {0} giorni, {1} con pasti, {2} voci ({3} stimate dal nome); media {4:N0} kcal al giorno`n" -f `
    $r.giorni, $r.giorni_con_pasti, $r.voci, $r.voci_stimate, $r.media_giornaliera.kcal) -ForegroundColor Cyan
if ($chat.messaggio_iniziale) { Write-Host "DietPal: $($chat.messaggio_iniziale)`n" -ForegroundColor Green }

try {
    $coda = [System.Collections.Generic.Queue[string]]::new()
    foreach ($d in $Domanda) { $coda.Enqueue($d) }
    while ($true) {
        if ($Domanda.Count -gt 0) {
            if ($coda.Count -eq 0) { break }
            $testo = $coda.Dequeue()
            Write-Host "Tu: $testo"
        } else {
            $testo = Read-Host "Tu (esci per chiudere)"
            if ($testo -eq "esci" -or [string]::IsNullOrWhiteSpace($testo)) { break }
        }
        $risposta = Send-Richiesta POST "/chat/$($chat.id_chat)/messaggi" @{ testo = $testo }
        Write-Host "DietPal: $($risposta.risposta)" -ForegroundColor Green
        Write-Host ("  ({0} s, contesto {1} token, usati circa {2})`n" -f $risposta.secondi, $risposta.contesto_token, $risposta.token_stimati) -ForegroundColor DarkGray
    }
} finally {
    $fine = Send-Richiesta DELETE "/chat/$($chat.id_chat)" $null
    Write-Host "Chat chiusa: diario e conversazione cancellati dal server (era aperta: $($fine.era_aperta))." -ForegroundColor Cyan
}
