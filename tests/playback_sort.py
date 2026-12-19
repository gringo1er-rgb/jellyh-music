#!/usr/bin/env python3
"""UI check for ordered home playback and list sorting on the disposable music fixture."""
import sys
from smoke import APP, adb, find, media_playing, tap, tree


def titles():
    find('01 Horizon', wait=7)
    find('02 Orbite', wait=7)
    return [n.get('text') for n in tree().iter('node') if n.get('text') in ('01 Horizon', '02 Orbite')]


def ordered(first):
    assert titles()[0] == first, titles()


def stop_and_start():
    adb('shell', 'am', 'force-stop', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    find('01 Horizon', wait=12)


def home():
    tap('Lire les titres', wait=7)
    media_playing('01 Horizon')
    adb('shell', 'input', 'keyevent', '87')
    media_playing('02 Orbite')
    print('OK lecture directe : premier titre, puis le suivant', flush=True)


def sorting():
    find('Nom ↑', wait=7)
    ordered('01 Horizon')
    tap('Nom ↑')
    find('Nom ↓')
    ordered('02 Orbite')
    tap('Artiste')
    find('Artiste ↑')
    ordered('02 Orbite')
    tap('Artiste ↑')
    find('Artiste ↓')
    ordered('01 Horizon')
    tap('Date')
    find('Date ↑')
    ordered('02 Orbite')
    tap('Date ↑')
    find('Date ↓')
    ordered('01 Horizon')
    tap('Nom')
    find('Nom ↑')
    tap('Nom ↑')
    find('Nom ↓')
    stop_and_start()
    find('Nom ↓')
    ordered('02 Orbite')
    tap('Lire les titres')
    media_playing('02 Orbite')
    tap('Nom ↓')
    find('Nom ↑')
    print('OK trois critères réversibles, sens mémorisé et ordre partagé avec le lecteur', flush=True)


def random():
    tap('01 Horizon')
    media_playing('01 Horizon')
    tap('Ouvrir le lecteur')
    find('Random', wait=7)
    tap('Random')
    find('Désactiver Random')
    tap('Random')
    find('Activer Random')
    print('OK commande Random, activation et désactivation', flush=True)


def playlists_and_offline():
    stop_and_start()
    tap('Playlists')
    tap('Orbitales')
    tap('Artiste')
    find('Artiste ↑')
    ordered('02 Orbite')
    tap('Artiste ↑')
    find('Artiste ↓')
    ordered('01 Horizon')
    tap('Lire la playlist')
    media_playing('01 Horizon')
    stop_and_start()
    for label in ('01 Horizon', '02 Orbite'):
        if not any(n.get('content-desc') == 'Supprimer le téléchargement : ' + label for n in tree().iter('node')):
            tap('Télécharger : ' + label)
            find('Supprimer le téléchargement : ' + label)
    offline()


def offline():
    adb('reverse', '--remove', 'tcp:18097')
    try:
        adb('shell', 'am', 'force-stop', APP)
        adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
        find('Serveur inaccessible. Vérifiez votre connexion.', wait=12)
        tap('Hors ligne')
        try:
            find('Téléchargements', wait=4)
        except AssertionError:
            # The first injected tap after a cold launch may be dropped by the emulator.
            tap('Hors ligne')
            find('Téléchargements', wait=7)
        ordered('01 Horizon')
        tap('Artiste')
        ordered('02 Orbite')
        tap('Date')
        ordered('02 Orbite')
        tap('Date ↑')
        ordered('01 Horizon')
    finally:
        adb('reverse', 'tcp:18097', 'tcp:18097')
    print('OK tri réel et réversible dans la playlist et dans les téléchargements sans serveur', flush=True)


if __name__ == '__main__':
    globals()[sys.argv[1]]()
