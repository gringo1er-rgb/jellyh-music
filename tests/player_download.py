#!/usr/bin/env python3
"""Download button on the player screen (test fixture only)."""
import time
from smoke import APP, adb, enter, find, media_playing, tap, tree
from resume_queue import state


def login():
    import os
    adb('shell', 'pm', 'clear', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    for hint, key in [('Adresse du serveur', 'JHM_TEST_URL'), ('Nom d’utilisateur', 'JHM_TEST_USER'), ('Mot de passe', 'JHM_TEST_PASS')]:
        enter(hint, os.environ[key])
        adb('shell', 'input', 'keyevent', '4')
    tap('Se connecter')
    find('Titres', wait=20)


def texts():
    return [n.get('text') for n in tree().iter('node') if n.get('text')]


def open_player():
    tap('Titres')
    tap('01 Horizon')
    media_playing('01 Horizon')
    tap('Ouvrir le lecteur')
    find('Lecture en cours', wait=7)


def scenario():
    login()
    open_player()
    find('Télécharger : 01 Horizon', wait=7)
    tap('Télécharger : 01 Horizon')
    find('Supprimer le téléchargement : 01 Horizon', wait=30)
    # La file mémorisée doit conserver le droit : le bouton reste disponible après relance.
    adb('shell', 'am', 'force-stop', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    tap('Reprendre la lecture')
    state('01 Horizon')
    tap('Ouvrir le lecteur')
    find('Supprimer le téléchargement : 01 Horizon', wait=7)
    tap('Supprimer le téléchargement : 01 Horizon')
    tap('Supprimer définitivement')
    find('Télécharger : 01 Horizon', wait=10)
    print('OK bouton de téléchargement du lecteur : téléchargement, état après relance et suppression', flush=True)


if __name__ == '__main__':
    scenario()
