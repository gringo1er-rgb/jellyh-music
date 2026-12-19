#!/usr/bin/env python3
"""Android black-box test against a disposable Jellyfin with the test album."""
import os, re, subprocess, time, xml.etree.ElementTree as ET

ADB = os.environ.get("ADB", "/opt/android-sdk/platform-tools/adb")
SERIAL = os.environ.get("JHM_SERIAL", "emulator-5554")
APP = "app.jellyh.music"


def adb(*args):
    return subprocess.check_output([ADB, "-s", SERIAL, *args], text=True, timeout=30)


def tree():
    r = adb("shell", "uiautomator", "dump", "/sdcard/jhm-test.xml")
    if "dumped" not in r:
        raise RuntimeError(r)
    return ET.fromstring(adb("shell", "cat", "/sdcard/jhm-test.xml"))


def find(label, wait=30):
    end = time.monotonic() + wait
    ui = None
    while time.monotonic() < end:
        try:
            ui = tree()
        except (ET.ParseError, RuntimeError):
            continue
        matches = [n for n in ui.iter("node")
                   if label.casefold() in ((n.get("text") or "").casefold(), (n.get("content-desc") or "").casefold())]
        if matches:
            return next((n for n in matches if n.get("clickable") == "true"), matches[0])
    visible = [n.get("text") or n.get("content-desc") for n in ui.iter("node")] if ui is not None else "aucun dump UI disponible"
    raise AssertionError(f"Absent : {label}. Écran : {visible}")


def tap(label, wait=30):
    n = find(label, wait)
    x, y, X, Y = map(int, re.findall(r"\d+", n.get("bounds")))
    adb("shell", "input", "tap", str((x+X)//2), str((y+Y)//2))


def type_text(value):
    adb("shell", "input", "text", value.replace(" ", "%s"))


def enter(label, value):
    tap(label)
    type_text(value)


def media_playing(title, wait=20):
    end = time.monotonic() + wait
    while time.monotonic() < end:
        status = adb("shell", "dumpsys", "media_session")
        if APP in status and title in status and re.search(r"state=PlaybackState \{state=(?:3|PLAYING\(3\)),", status):
            return
        time.sleep(0.5)
    raise AssertionError(status)


def login():
    adb("shell", "pm", "clear", APP)
    out = adb("shell", "am", "start", "-W", "-n", APP + "/.MusicActivity")
    assert "Status: ok" in out, out
    for hint, key in [("Adresse du serveur", "JHM_TEST_URL"),
                      ("Nom d’utilisateur", "JHM_TEST_USER"), ("Mot de passe", "JHM_TEST_PASS")]:
        enter(hint, os.environ[key])
        adb("shell", "input", "keyevent", "4")
    tap("Se connecter")
    if any(n.get("text") == "Titres" for n in tree().iter("node")):
        tap("Albums")
    find("Observatoire")
    print("OK connexion, albums depuis Jellyfin", flush=True)


def player():
    tap("Artistes")
    tap("Studio")
    find("Observatoire")
    adb("shell", "input", "keyevent", "4")
    tap("Playlists")
    tap("Orbitales")
    find("02 Orbite")
    adb("shell", "input", "keyevent", "4")
    find("Orbitales")
    tap("Albums")
    tap("Observatoire")
    find("01 Horizon")
    tap("Lire l’album")
    media_playing("01 Horizon")
    tap("Ouvrir le lecteur")
    find("Lecture en cours")
    adb("shell", "input", "keyevent", "3")
    media_playing("01 Horizon")
    adb("shell", "input", "keyevent", "87")
    media_playing("02 Orbite")
    adb("shell", "am", "start", "-W", "-n", APP + "/.MusicActivity")
    tap("Pause")
    adb("shell", "input", "keyevent", "4")
    print("OK streaming, arrière-plan et commande multimédia suivante", flush=True)


def discovery_and_offline():
    tap("Favori : 01 Horizon")
    find("Retirer des favoris : 01 Horizon")
    tap("Télécharger : 01 Horizon")
    find("Supprimer le téléchargement : 01 Horizon")
    adb("shell", "input", "keyevent", "4")
    tap("Recherche")
    enter("Rechercher dans la musique", "Horizon")
    adb("shell", "input", "keyevent", "4")
    find("01 Horizon")
    tap("Bibliothèque" if any(n.get("content-desc") == "Bibliothèque" for n in tree().iter("node")) else "Albums")
    tap("Favoris")
    find("01 Horizon")
    print("OK recherche et favoris synchronisés", flush=True)
    url = os.environ["JHM_TEST_URL"]
    if "127.0.0.1" in url:
        adb("reverse", "--remove", "tcp:" + url.rsplit(":", 1)[-1])
    else:
        raise AssertionError("Use adb reverse to test offline deterministically")
    adb("shell", "am", "force-stop", APP)
    adb("shell", "am", "start", "-W", "-n", APP + "/.MusicActivity")
    tap("Hors ligne")
    tap("01 Horizon")
    media_playing("01 Horizon")
    tap("Ouvrir le lecteur")
    find("Lecture en cours")
    print("OK fichier téléchargé lu hors ligne après arrêt du processus", flush=True)


if __name__ == "__main__":
    login()
    player()
    discovery_and_offline()
