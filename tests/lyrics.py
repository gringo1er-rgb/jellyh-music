#!/usr/bin/env python3
"""Karaoke checks (timed .lrc, embedded ID3 lyrics, none, offline cache) on the test fixture."""
import re, sys, time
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


def open_lyrics():
    reveal('Paroles')
    tap('Paroles')
    find('Paroles', wait=7)


def reveal(label, tries=6):
    for _ in range(tries):
        try:
            return find(label, wait=2)
        except AssertionError:
            adb('shell', 'input', 'swipe', '360', '1000', '360', '380', '400')
    return find(label, wait=5)


def texts():
    return [n.get('text') for n in tree().iter('node') if n.get('text')]


def wait_line(label, wait=12):
    end = time.monotonic() + wait
    while time.monotonic() < end:
        if any(t == label for t in texts()):
            return
        time.sleep(0.3)
    raise AssertionError(f'{label} absent : {texts()[:25]}')


def play(title):
    if not any(n.get('text') == 'Titres' for n in tree().iter('node')):
        login()
    tap('Titres')
    reveal(title)
    tap(title)
    media_playing(title)
    tap('Ouvrir le lecteur')


def paused_position():
    adb('shell', 'input', 'keyevent', '127')
    time.sleep(0.6)
    dump = adb('shell', 'dumpsys', 'media_session')
    block = dump.split('package=' + APP + '\n', 1)[-1]
    match = re.search(r'state=PlaybackState \{state=(?:2|PAUSED\(2\)), position=(\d+)', block)
    assert match, block[:400]
    return int(match.group(1))


def timed():
    play('Shake the ground')
    open_lyrics()
    wait_line('Surlignage automatique · touchez une ligne pour y aller')
    tap('Shake the ground')
    wait_line('▶  Shake the ground')
    tap('Never gonna stop')
    media_playing('Shake the ground')
    wait_line('▶  Never gonna stop')
    position = paused_position()
    assert 13_500 <= position <= 19_000, position
    print('OK paroles horodatées : surlignage, défilement et sauposition par tap', flush=True)


def plain():
    play('Break the ground')
    open_lyrics()
    wait_line('Paroles non horodatées')
    wait_line('[Intro – Percussion and rising bass]')
    assert not any(t.startswith('▶ ') for t in texts()), texts()[:20]
    print('OK paroles intégrées non horodatées affichées sans surlignage', flush=True)


def none():
    play('01 Horizon')
    open_lyrics()
    wait_line('Aucune parole disponible pour ce titre.')
    print('OK message sans parole', flush=True)


def offline():
    play('Shake the ground')
    adb('shell', 'input', 'keyevent', '4')
    reveal('Télécharger : Shake the ground')
    tap('Télécharger : Shake the ground')
    find('Supprimer le téléchargement : Shake the ground')
    adb('reverse', '--remove', 'tcp:18097')
    try:
        adb('shell', 'am', 'force-stop', APP)
        adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
        tap('Hors ligne')
        reveal('Shake the ground')
        tap('Shake the ground')
        media_playing('Shake the ground')
        tap('Ouvrir le lecteur')
        open_lyrics()
        wait_line('Turn it up')
        tap('Turn it up')
        wait_line('▶  Turn it up')
    finally:
        adb('reverse', 'tcp:18097', 'tcp:18097')
    print('OK paroles horodatées rejouées hors ligne depuis le cache local', flush=True)


if __name__ == '__main__':
    {'timed': timed, 'plain': plain, 'none': none, 'offline': offline}[sys.argv[1]]()
