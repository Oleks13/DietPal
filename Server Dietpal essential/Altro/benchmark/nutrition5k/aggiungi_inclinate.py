"""Rende il benchmark più simile all'uso dell'app: metà dei 300 piatti scelti usa una foto INCLINATA invece
di quella dall'alto. Nutrition5k ha le riprese inclinate come brevi video da 4 telecamere (side_angles,
camera_A..D): per ogni piatto si scarica un solo video (telecamera A o D, alternate), se ne estrae
un fotogramma a metà e il video si cancella. Le telecamere B e C spesso riprendono il piatto da sotto il
vetro o capovolto (non è come una foto fatta col telefono): non si usano. Serve PyAV (venv a parte .venv_video).

Uso: .venv_video\\Scripts\\python.exe aggiungi_inclinate.py
Aggiorna dati\\piatti.json (campo "foto": "alto" o "inclinata") e dati\\foto\\ID.jpg per le inclinate.
"""

import io
import json
import time
from pathlib import Path

import av
import httpx
from PIL import Image

CARTELLA = Path(__file__).resolve().parent / "dati"
URL = "https://storage.googleapis.com/nutrition5k_dataset/nutrition5k_dataset/imagery/side_angles"


def fotogramma(video: bytes, quota: float = 0.5) -> Image.Image | None:
    with av.open(io.BytesIO(video), format="h264") as c:
        frames = [f for f in c.decode(video=0)]
    if not frames:
        return None
    return frames[min(int(len(frames) * quota), len(frames) - 1)].to_image()


if __name__ == "__main__":
    piatti = json.loads((CARTELLA / "piatti.json").read_text(encoding="utf-8"))
    # alternanza: pari = dall'alto, dispari = inclinata; i gruppi taratura/verifica contengono entrambi i tipi
    for k, p in enumerate(piatti):
        p["foto"] = "alto" if k % 2 == 0 else "inclinata"
        p["gruppo"] = "taratura" if (k // 2) % 2 == 0 else "verifica"
    fatti = mancanti = 0
    with httpx.Client(timeout=120) as client:
        for k, p in enumerate(piatti):
            if p["foto"] != "inclinata":
                continue
            dest = CARTELLA / "foto" / f"{p['id']}.jpg"
            if dest.exists() and p.get("camera") in ("A", "D"):
                continue
            img = None
            for cam in [("A", "D")[(k // 2) % 2], "A", "D"]:
                r = client.get(f"{URL}/{p['id']}/camera_{cam}.h264")
                if r.status_code == 200:
                    img = fotogramma(r.content)
                    if img is not None:
                        p["camera"] = cam
                        break
            if img is None:
                p["foto"] = "alto"  # niente video: resta la foto dall'alto
                mancanti += 1
                continue
            img.convert("RGB").save(dest, quality=90)
            fatti += 1
            if fatti % 25 == 0:
                print(fatti, flush=True)
            time.sleep(0.1)
    # le foto dall'alto non più usate si possono togliere
    for p in piatti:
        png = CARTELLA / "foto" / f"{p['id']}.png"
        if p["foto"] == "inclinata" and png.exists():
            png.unlink()
    (CARTELLA / "piatti.json").write_text(json.dumps(piatti, ensure_ascii=False, indent=1), encoding="utf-8")
    print(f"inclinate nuove: {fatti}, senza video: {mancanti}; "
          f"totale inclinate {sum(p['foto'] == 'inclinata' for p in piatti)}, dall'alto {sum(p['foto'] == 'alto' for p in piatti)}")
