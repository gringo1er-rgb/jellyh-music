#!/usr/bin/env python3
"""Favorite toggle from the JellyH Music player and Android media surfaces (test fixture only)."""
import json, os, re, sys, time, urllib.parse, urllib.request
from smoke import APP, adb, find, tap, tree
from resume_queue import state

ADD = 'Ajouter aux favoris'
REMOVE = 'Retirer des favoris'
WAIT_SURFACE = 10


def fixture_reader():
    url = os.environ.get('JHM_TEST_URL', 'http://127.0.0.1:18097')
    assert url == 'http://127.0.0.1:18097', 'Le test utilise uniquement le serveur jetable local'
    headers = {'Authorization': 'MediaBrowser Client="FavoriteTest", Device="Test", DeviceId="music-heart-probe", Version="1"',
               'Content-Type': 'application/json'}

    def get(path, body=None):
        data = None if body is None else json.dumps(body).encode()
        req = urllib.request.Request(url + path, data=data, headers=headers)
        with urllib.request.urlopen(req, timeout=5) as r:
            return json.load(r)

    assert get('/System/Info/Public')['ServerName'] == 'Music Fixture'
    auth = get('/Users/AuthenticateByName', {'Username': os.environ['JHM_TEST_USER'], 'Pw': os.environ['JHM_TEST_PASS']})
    headers['Authorization'] += ', Token="' + auth['AccessToken'] + '"'
    user = auth['User']['Id']
    result = get('/Items?' + urllib.parse.urlencode(dict(userId=user, recursive='true', includeItemTypes='Audio')))
    ids = {x['Name']: x['Id'] for x in result['Items']}
    return lambda title: get('/UserItems/' + ids[title] + '/UserData?userId=' + user)['IsFavorite']


def wait_favorite(check, title, enabled):
    deadline = time.monotonic() + 10
    while time.monotonic() < deadline:
        if check(title) == enabled:
            return
        time.sleep(0.35)
    raise AssertionError(f'Jellyfin : {title} devait avoir IsFavorite={enabled}')


def play():
    adb('shell', 'am', 'force-stop', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    tap('Titres')
    tap('01 Horizon')
    state('01 Horizon')
    tap('Ouvrir le lecteur')


def in_app():
    check = fixture_reader()
    play()
    start = check('01 Horizon')
    other = check('02 Orbite')
    tap(REMOVE if start else ADD, wait=7)
    wait_favorite(check, '01 Horizon', not start)
    adb('shell', 'input', 'keyevent', '87')
    state('02 Orbite')
    find(REMOVE if other else ADD, wait=7)
    adb('shell', 'input', 'keyevent', '88')
    try:
        state('01 Horizon', wait=3)
    except AssertionError:
        adb('shell', 'input', 'keyevent', '88')
        state('01 Horizon')
    tap(ADD if start else REMOVE, wait=7)
    wait_favorite(check, '01 Horizon', start)
    assert check('02 Orbite') == other, 'Le favori du titre non ciblé a été modifié'
    print('OK cœur du lecteur, suivi du titre courant, ajout et retrait vérifiés côté Jellyfin', flush=True)


def system():
    check = fixture_reader()
    play()
    start = check('01 Horizon')
    # A running seek animation can prevent uiautomator from reaching its idle state.
    adb('shell', 'input', 'keyevent', '127')
    state('01 Horizon', playing=False)
    adb('shell', 'input', 'keyevent', '3')
    adb('shell', 'cmd', 'statusbar', 'expand-notifications')
    try:
        tap(REMOVE if start else ADD, wait=WAIT_SURFACE)
        wait_favorite(check, '01 Horizon', not start)
    finally:
        adb('shell', 'cmd', 'statusbar', 'collapse')
    adb('shell', 'input', 'keyevent', '223')
    time.sleep(0.7)
    adb('shell', 'input', 'keyevent', '224')
    try:
        flags = adb('shell', 'dumpsys', 'window', 'policy')
        assert re.search(r'(?:showing|isStatusBarKeyguard)=true', flags), 'Le verrouillage de l’écran n’est pas actif'
        tap(ADD if start else REMOVE, wait=WAIT_SURFACE)
        wait_favorite(check, '01 Horizon', start)
        find(REMOVE if start else ADD, wait=WAIT_SURFACE)
    finally:
        adb('shell', 'input', 'keyevent', '82')
    print('OK cœur de la notification et de l’écran verrouillé, état synchronisé sur Jellyfin', flush=True)


if __name__ == '__main__':
    {'app': in_app, 'system': system}[sys.argv[1]]()
