#!/usr/bin/env python3
"""Black-box feature checks against a disposable Jellyfin fixture and Android emulator."""
import json, os, re, sys, time, urllib.request
from smoke import APP, adb, find, tap, media_playing, tree, enter
from smoke import login


def start():
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    find('version ' + os.environ.get('JHM_TEST_VERSION', '0.5.2'), wait=7)


def timer():
    login()
    tap('Titres')
    tap('Minuterie', wait=7)
    tap('Annuler')
    tap('01 Horizon')
    media_playing('01 Horizon')
    tap('Minuterie')
    tap('1 minute')
    active = find('Minuterie active')
    assert active is not None
    adb('shell', 'input', 'keyevent', '3')
    deadline = time.monotonic() + 72
    while time.monotonic() < deadline:
        status = adb('shell', 'dumpsys', 'media_session')
        section = status.split('package=' + APP, 1)[-1].split('metadata:', 1)[0]
        if re.search(r'state=PlaybackState \{state=(?:2|PAUSED\(2\))', section):
            print('OK expiration de la minuterie en arrière-plan', flush=True)
            break
        time.sleep(1)
    else:
        raise AssertionError('La lecture ne s’est pas mise en pause')
    start()
    tap('Minuterie')
    tap('5 minutes')
    tap('Minuterie active')
    tap('Annuler la minuterie')
    find('Minuterie')
    print('OK annulation de la minuterie', flush=True)


def startup():
    login()
    adb('shell', 'am', 'force-stop', APP)
    start()
    find('01 Horizon')
    tap('Réglages')
    tap('Tuile au démarrage : Titres')
    tap('Albums')
    find('Tuile au démarrage : Albums')
    adb('shell', 'am', 'force-stop', APP)
    start()
    find('Observatoire')
    tap('Réglages')
    find('Tuile au démarrage : Albums')
    tap('Tuile au démarrage : Albums')
    tap('Titres')
    find('Tuile au démarrage : Titres')
    adb('shell', 'am', 'force-stop', APP)
    start()
    find('01 Horizon')
    print('OK version près du logo, Titres par défaut, choix persistant', flush=True)


def storage_entry():
    start()
    tap('Réglages')
    tap('Choisir le dossier de téléchargement', wait=7)
    find('Use this folder')
    print('OK ouverture du sélecteur Android', flush=True)


def storage_download():
    find('JHM_Offline_Test')
    adb('shell', 'input', 'keyevent', '4')
    find('Supprimer le téléchargement : 01 Horizon')  # download originally made with release 0.1.0
    tap('Télécharger : 02 Orbite')
    find('Supprimer le téléchargement : 02 Orbite')
    files = adb('shell', 'ls', '/sdcard/Music/JHM_Offline_Test')
    assert re.search(r'Orbite.*\.mp3', files), files
    url = os.environ.get('JHM_TEST_URL', 'http://127.0.0.1:18097')
    assert '127.0.0.1' in url
    port = 'tcp:' + url.rsplit(':', 1)[-1]
    adb('reverse', '--remove', port)
    try:
        adb('shell', 'am', 'force-stop', APP)
        start()
        tap('Hors ligne')
        find('01 Horizon')
        tap('02 Orbite')
        media_playing('02 Orbite')
    finally:
        adb('reverse', port, port)
    print('OK téléchargement dans le dossier Android, persistance du dossier et lecture hors ligne ; téléchargement 0.1.0 conservé', flush=True)


def assert_absent(label):
    assert all(label not in (n.get('text'), n.get('content-desc')) for n in tree().iter('node')), label


def account_login(user, password):
    adb('shell', 'pm', 'clear', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    for hint, value in [('Adresse du serveur', os.environ.get('JHM_TEST_URL', 'http://127.0.0.1:18097')),
                        ('Nom d’utilisateur', user), ('Mot de passe', password)]:
        enter(hint, value)
        adb('shell', 'input', 'keyevent', '4')
    tap('Se connecter')
    find('01 Horizon')


def rights():
    account_login(os.environ['JHM_READ_USER'], os.environ['JHM_READ_PASS'])
    assert_absent('Actions pour 02 Orbite')
    assert_absent('Télécharger : 02 Orbite')
    tap('Réglages')
    find('Dossier indisponible : ce compte n’a pas l’autorisation de télécharger ou le serveur est inaccessible.')
    assert_absent('Choisir le dossier de téléchargement')
    print('OK compte sans droit : ni dossier, ni nouveau téléchargement, ni suppression serveur', flush=True)


def deletion_entry():
    with urllib.request.urlopen('http://127.0.0.1:18097/System/Info/Public', timeout=4) as r:
        assert json.load(r)['ServerName'] == 'Music Fixture', 'Refusing to delete on a non-test server'
    tap('Réglages')
    assert any(n.get('text') in ('musicfixture\nhttp://127.0.0.1:18097', 'musiclimited\nhttp://127.0.0.1:18097') for n in tree().iter('node'))
    adb('shell', 'input', 'keyevent', '4')
    find('01 Horizon')
    tap('Actions pour 02 Orbite', wait=7)
    tap('Supprimer du serveur…')
    find('Supprimer définitivement du serveur ?')
    tap('Annuler')
    find('02 Orbite')
    tap('Actions pour 02 Orbite')
    tap('Supprimer du serveur…')
    tap('Supprimer définitivement')
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        find('01 Horizon', wait=5)
        try:
            assert_absent('02 Orbite')
            break
        except AssertionError:
            time.sleep(0.5)
    else:
        raise AssertionError('Le titre est encore dans la bibliothèque')
    print('OK suppression d’un titre et confirmation préalable', flush=True)


def limited_deletion():
    account_login(os.environ['JHM_LIMITED_USER'], os.environ['JHM_READ_PASS'])
    assert_absent('Télécharger : 02 Orbite')
    find('Actions pour 02 Orbite')
    deletion_entry()
    print('OK suppression autorisée uniquement dans la bibliothèque attribuée au compte non administrateur', flush=True)


if __name__ == '__main__':
    globals()[sys.argv[1]]()
