#!/usr/bin/env python3
"""Exercise the saved queue and Random on the Jellyfin/Android test fixture."""
import re, sys, time
from smoke import APP, adb, find, tap, tree


def start(cold=True):
    if cold:
        adb('shell', 'am', 'force-stop', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    find('Titres', wait=15)


def has(label):
    return any(label in (n.get('text'), n.get('content-desc')) for n in tree().iter('node'))


def state(title, playing=True, at_least=0, queue=None, wait=15):
    code = '3|PLAYING\\(3\\)' if playing else '2|PAUSED\\(2\\)'
    stop = time.monotonic() + wait
    while time.monotonic() < stop:
        dump = adb('shell', 'dumpsys', 'media_session')
        block = dump.split('package=' + APP + '\n', 1)[-1].split('queueTitle=', 1)
        if len(block) == 2:
            match = re.search(r'PlaybackState \{state=(?:' + code + r'), position=(\d+), [^\n]*?updated=(\d+)', block[0])
            if match and title in block[0] and (queue is None or re.match(r'null, size=' + str(queue) + r'\b', block[1])):
                position = int(match.group(1))
                if playing:
                    now = float(adb('shell', 'cat', '/proc/uptime').split()[0]) * 1000
                    position += max(0, int(now) - int(match.group(2)))
                if position >= at_least:
                    return position
        time.sleep(0.35)
    raise AssertionError(f'Lecture de {title} à ≥{at_least} ms attendue : {block[0][-1700:]}')


def online():
    start()
    tap('Playlists')
    tap('Orbitales')
    # Fix the fixture's order to Horizon then Orbite, independently of server playlist insertion order.
    tap('Nom')
    tap('Lire la playlist')
    state('01 Horizon', queue=2)
    adb('shell', 'input', 'keyevent', '87')
    state('02 Orbite', queue=2, at_least=6200)
    adb('shell', 'input', 'keyevent', '127')
    before = state('02 Orbite', playing=False, queue=2, at_least=6200)
    adb('shell', 'am', 'force-stop', APP)
    adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
    resume_button = 'Reprendre la lecture' if has('Reprendre la lecture') else 'Lire les titres'
    before_press = adb('shell', 'dumpsys', 'media_session')
    assert not re.search(r'package=' + APP + r'\n[^\n]*(?:\n[^\n]*){0,8}\n[^\n]*state=PlaybackState \{state=(?:3|PLAYING\(3\)),', before_press)
    tap(resume_button)
    after = state('02 Orbite', queue=2, wait=12)
    assert before - 1300 <= after < before + 7000, (before, after)
    print('OK reprise sans démarrage automatique : même file, deuxième titre et position de la pause', flush=True)


def random():
    start()
    tap('Titres')
    tap('Random', wait=7)
    find('Random ↻', wait=7)
    original = listed_pair()
    start()
    find('Random ↻', wait=7)
    assert listed_pair() == original
    tap('Random ↻')
    assert set(listed_pair()) == set(original)
    tap('Nom')
    find('Nom ↑', wait=7)
    print('OK filtre Random mémorisé et relançable ; retour au tri par nom', flush=True)


def listed_pair():
    find('01 Horizon')
    find('02 Orbite')
    return [n.get('text') for n in tree().iter('node') if n.get('text') in ('01 Horizon', '02 Orbite')][:2]


def modes():
    start()
    tap('01 Horizon')
    state('01 Horizon', queue=2)
    tap('Ouvrir le lecteur')
    tap('Activer Random')
    find('Désactiver Random')
    tap('Répéter')
    find('Répéter tout')
    start()
    tap('Ouvrir le lecteur')
    find('Désactiver Random')
    find('Répéter tout')
    print('OK réglages Random et répétition conservés avec la file', flush=True)


def random_paged():
    # Run after indexing the two original fixture tracks plus 43 tracks “Page 01” to “Page 43”.
    from smoke import login
    login()
    tap('Titres')
    tap('Random')
    find('Random ↻')
    first = ''
    for _ in range(12):
        tracks = [n.get('text') for n in tree().iter('node') if re.fullmatch(r'Page \d+|01 Horizon|02 Orbite', n.get('text') or '')]
        if tracks:
            first = tracks[0]
            break
    assert first, 'La liste aléatoire est vide'
    tap('Lire les titres')
    state(first, queue=45)
    start()
    tap('Reprendre la lecture')
    state(first, queue=45)
    print('OK file aléatoire de 45 titres, même premier titre que le filtre et file conservée après redémarrage', flush=True)


def offline():
    start()
    tap('Titres')
    for label in ('01 Horizon', '02 Orbite'):
        if not has('Supprimer le téléchargement : ' + label):
            tap('Télécharger : ' + label)
            find('Supprimer le téléchargement : ' + label)
    tap('Hors ligne')
    tap('01 Horizon')
    state('01 Horizon', queue=2, at_least=6600)
    adb('shell', 'input', 'keyevent', '3')
    before = state('01 Horizon', queue=2, at_least=9400)
    adb('shell', 'am', 'force-stop', APP)
    adb('reverse', '--remove', 'tcp:18097')
    try:
        adb('shell', 'am', 'start', '-W', '-n', APP + '/.MusicActivity')
        tap('Reprendre la lecture')
        after = state('01 Horizon', queue=2)
        assert before - 3400 <= after < before + 7000, (before, after)
        adb('shell', 'input', 'keyevent', '87')
        state('02 Orbite', queue=2)
    finally:
        adb('reverse', 'tcp:18097', 'tcp:18097')
    print('OK reprise hors ligne de la file et du point mémorisé pendant la lecture de fond', flush=True)


if __name__ == '__main__':
    {'online': online, 'random': random, 'offline': offline, 'modes': modes, 'random_paged': random_paged}[sys.argv[1]]()
