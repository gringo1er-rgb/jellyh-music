#!/usr/bin/env python3
"""Check that the Android queue matches the actual Media3 next-track order."""
import re, sys, time
from smoke import APP, adb, find, tap, tree, login
from resume_queue import state

TRACKS = ['01 Horizon', '02 Orbite', '03 Aurore', '04 Zénith']


def rows():
    found = []
    for node in tree().iter('node'):
        match = re.fullmatch(r'(?:▶|\d+)\s+(\d\d .+)', node.get('text') or '')
        if match and match[1] in TRACKS:
            found.append(match[1])
    assert len(found) == len(TRACKS) and set(found) == set(TRACKS), found
    return found


def active_track():
    status = adb('shell', 'dumpsys', 'media_session')
    match = re.search(r'description=(\d\d [^,]+),', status.split('package=' + APP + '\n', 1)[-1])
    return match[1] if match else ''


def next_track(previous):
    adb('shell', 'input', 'keyevent', '87')
    end = time.monotonic() + 8
    while time.monotonic() < end:
        track = active_track()
        if track in TRACKS and track != previous:
            state(track, queue=4)
            return track
        time.sleep(0.25)
    raise AssertionError('Le lecteur reste sur ' + previous)


def open_queue():
    # Full player is scrollable; the queue button is below the fold on a short AVD.
    find('Random', wait=7)
    adb('shell', 'input', 'swipe', '702', '1120', '702', '430', '380')
    tap('File d’attente', wait=7)


def scenario():
    login()
    tap('Titres')
    tap('02 Orbite')
    state('02 Orbite', queue=4)
    adb('shell', 'input', 'keyevent', '127')
    state('02 Orbite', playing=False, queue=4)
    tap('Ouvrir le lecteur')
    open_queue()
    assert rows() == TRACKS, 'Le mode normal doit conserver l’ordre de la liste'
    tap('Retour')
    tap('Activer Random')
    find('Désactiver Random')
    tap('Répéter')
    find('Répéter tout')
    open_queue()
    order = rows()
    adb('shell', 'input', 'keyevent', '126')
    state('02 Orbite', queue=4)
    observed = ['02 Orbite']
    for _ in range(3):
        observed.append(next_track(observed[-1]))
    assert order == observed, f'File affichée={order}, ordre joué par le lecteur={observed}'
    assert rows() == observed[-1:] + observed[:-1], 'La file doit se mettre à jour au changement de piste'
    tap(next(n.get('text') for n in tree().iter('node') if (n.get('text') or '').endswith(order[1]) and re.match(r'^\d+\s+', n.get('text') or '')))
    state(order[1], queue=4)
    adb('shell', 'input', 'keyevent', '127')
    state(order[1], playing=False, queue=4)
    adb('shell', 'am', 'force-stop', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    tap('Ouvrir le lecteur')
    find('Désactiver Random')
    open_queue()
    assert rows() == order[1:] + order[:1], 'Le redémarrage doit conserver le même ordre Random'
    tap('Retour')
    tap('Désactiver Random')
    find('Activer Random')
    open_queue()
    assert rows() == TRACKS, 'Désactiver Random doit rétablir l’ordre normal'
    print('OK file normale, ordre Random identique à la lecture, sélection, changement de piste, reprise et retour à l’ordre normal', flush=True)


if __name__ == '__main__':
    scenario()
