# Backup del database DietPal in Altro\backup\dietpal_AAAA-MM-GG_HHMM.dump (formato pg_dump compresso).
# Tiene gli ultimi 7 backup e cancella i più vecchi.
#
#   .\backup.ps1            oppure doppio clic su backup.bat
#
# RIPRISTINO (sostituisce il contenuto attuale del database):
#   docker cp Altro\backup\NOME.dump dietpal-db:/tmp/ripristino.dump
#   docker exec dietpal-db pg_restore -U dietpal -d dietpal --clean --if-exists /tmp/ripristino.dump
#   docker exec dietpal-db rm /tmp/ripristino.dump
#
# Nota: la tabella alimenti si può anche ricreare da zero con Altro\codici passati\dati\pulisci_e_carica.py.

param([int]$Tieni = 7)

$ErrorActionPreference = "Stop"
$cartella = Split-Path -Parent $MyInvocation.MyCommand.Path
$dest = $cartella                                              # i backup stanno accanto a questo script (Altro\backup)
$radice = (Resolve-Path (Join-Path $cartella "..\..")).Path    # cartella del server (con .env)
New-Item -ItemType Directory -Force $dest | Out-Null

$utente = ((Get-Content (Join-Path $radice ".env")) | Where-Object { $_ -like "POSTGRES_USER=*" }) -replace "^POSTGRES_USER=", ""
$db = ((Get-Content (Join-Path $radice ".env")) | Where-Object { $_ -like "POSTGRES_DB=*" }) -replace "^POSTGRES_DB=", ""
$nome = "dietpal_{0}.dump" -f (Get-Date -Format "yyyy-MM-dd_HHmm")
$file = Join-Path $dest $nome

# pg_dump dentro il container, poi copia del file (evita che PowerShell rovini i dati binari)
docker exec dietpal-db pg_dump -U $utente -d $db -Fc -f /tmp/backup.dump
if ($LASTEXITCODE -ne 0) { throw "pg_dump non riuscito: il database è acceso? (docker compose up -d)" }
docker cp dietpal-db:/tmp/backup.dump $file | Out-Null
docker exec dietpal-db rm -f /tmp/backup.dump | Out-Null

$mb = [math]::Round((Get-Item $file).Length / 1MB, 1)
Write-Host "Backup salvato: $file ($mb MB)" -ForegroundColor Green

# tieni solo gli ultimi $Tieni backup
Get-ChildItem $dest -Filter "dietpal_*.dump" | Sort-Object LastWriteTime -Descending |
    Select-Object -Skip $Tieni | ForEach-Object { Remove-Item $_.FullName; Write-Host "Eliminato vecchio backup: $($_.Name)" }
