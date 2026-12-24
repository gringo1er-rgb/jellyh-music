# JellyH Music — Android

Application Android native de la famille JellyH, réservée à la musique. Elle s’installe à côté de JellyH sans modifier l’application ni le serveur. Elle nécessite un compte sur un serveur Jellyfin.

**[Télécharger l’APK 0.6.0](https://github.com/gringo1er-rgb/jellyh-music/releases/download/v0.6.0/JellyH-Music-0.6.0.apk)** · [Toutes les versions](https://github.com/gringo1er-rgb/jellyh-music/releases)

## Version 0.6.0

- **Refonte moderne de l’interface en Jetpack Compose + Material 3** : thème *Obsidian Pulse* inspiré du logo cyan-violet sur noir profond, icônes vectorielles Material Rounded et transitions fluides (*edge-to-edge*).
- **Lecteur immersif à halo dynamique** : la teinte dominante de la pochette en cours colore subtilement l’arrière-plan du lecteur, de la fiche album et du mode karaoké. Bouton Lecture/Pause circulaire en dégradé cyan-violet, animation légère de la pochette et curseur Material 3.
- **Mini-lecteur flottant** : carte arrondie au-dessus de la barre de navigation avec barre de progression en temps réel.
- **Bibliothèque et navigation épurées** : filtres et tris en pilules compactes, indicateur visuel du titre en cours dans les listes et la file d’attente, feuilles modales Material 3 pour la minuterie de sommeil, la tuile de démarrage et les actions sur les titres.
- **100 % compatible** avec le moteur Media3, Jellyfin, les téléchargements hors ligne, le mode karaoké et les préférences existantes.

## Version 0.5.2

- Correction du bouton de téléchargement du lecteur : il pouvait rester masqué après une reprise de lecture, parce que la file mémorisée par une version précédente ne contenait pas (ou contenait un « non autorisé » hérité) le droit de télécharger du titre. L’application relit désormais ce droit auprès de Jellyfin à la demande.

## Version 0.5.1

- **Télécharger depuis le lecteur** : une petite flèche descendante, à côté du cœur, télécharge le titre en cours (✓ une fois disponible hors ligne, un tap propose alors de supprimer la copie locale). Le bouton n’apparaît que si ton compte Jellyfin a le droit de télécharger.

## Version 0.5.0

- **Mode karaoké** : bouton **Paroles** sur l’écran de lecture. Les paroles affichées par Jellyfin (fichier `.lrc` horodaté, paroles intégrées au fichier ou fournisseur de paroles) s’ouvrent dans un écran dédié, sans interrompre la musique.
- Quand les paroles sont horodatées, la ligne en cours est **surlignée** et l’écran **défile automatiquement**. Touchez une ligne pour reprendre la chanson à ce moment-là.
- Sans horodatage, les paroles restent affichées et lisibles, sans surlignage.
- Les paroles des morceaux téléchargés sont mises en cache : le karaoké fonctionne aussi **hors ligne**.

## Version 0.4.4

- Nouveau cadrage du logo sur fond noir dans l’application. Le lanceur utilise une icône adaptative Android : le symbole reste centré et entier sous un masque circulaire.

## Version 0.4.3

- Un cœur à côté du titre en cours permet de l’ajouter aux favoris Jellyfin ou de l’en retirer. La même action est proposée dans les commandes multimédias Android, dans le volet de notifications et sur l’écran verrouillé. Sa visibilité dépend du système ; développer le lecteur si nécessaire.

## Version 0.4.2

- En mode **Random**, la file d’attente montre le titre en cours, puis les suivants dans l’ordre réel du lecteur. Elle se met à jour au changement de piste et conserve l’ordre lors d’une reprise.

## Version 0.4.1

- Nouveau logo JellyH Music : un H en dégradé cyan-violet avec une note en découpe, sur fond transparent. Il remplace l’ancien logo dans l’application et sur le lanceur Android.

## Version 0.4.0

- **Reprendre** : la file d’attente, la piste et la position sont mémorisées sur l’appareil. Après relance, le bouton de l’accueil reprend la lecture sans la lancer automatiquement. Sans file mémorisée, il lit le premier morceau de la vue **Titres**.
- **Random** dans les filtres : affiche la liste en ordre aléatoire. Un nouvel appui sur **Random ↻** renouvelle le tirage, sans changer la file déjà en cours. Touchez un titre de la liste pour démarrer une nouvelle file dans cet ordre.
- La reprise fonctionne aussi sans serveur pour les titres téléchargés. Après un arrêt brutal, la lecture reprend au dernier point enregistré, à quelques secondes près.

## Version 0.3.0

- **Lire les titres** : depuis l’accueil, démarre au premier morceau de la vue **Titres**, puis poursuit dans le même ordre, quel que soit l’onglet affiché.
- **Tri** : **Nom**, **Date** d’ajout à Jellyfin et **Artiste**. Touchez à nouveau le critère actif pour inverser le sens, indiqué par **↑** ou **↓**. Le tri est mémorisé par tuile de la bibliothèque.
- **Random** remplace « Mélanger » dans le lecteur.

## Version 0.2.0

- **Minuterie** (icône horloge) : coupe la musique au bout de 1 à 90 minutes, même quand l’application est en arrière-plan. La position de lecture est conservée.
- **Tuile de démarrage** : l’application ouvre **Titres** par défaut. Le réglage permet de choisir Albums, Artistes, Titres, Playlists, Favoris ou Récents. La version s’affiche en petit sous le nom.
- **Dossier de téléchargement** : les comptes autorisés à télécharger par Jellyfin peuvent sélectionner un dossier accessible en lecture et écriture dans Android. Le changement s’applique aux prochains téléchargements ; les précédents restent lisibles à leur emplacement.
- **Supprimer du serveur** : le menu `⋮` apparaît pour les morceaux que le compte est autorisé à supprimer. Après confirmation, Jellyfin supprime le titre et son fichier pour tous les utilisateurs. Ce n’est pas la même chose que supprimer une copie hors ligne.
- Mise à jour possible sans désinstaller la version 0.1.0.

## Fonctions de base

- Bibliothèque : albums avec pochettes, artistes, titres, playlists et albums récemment ajoutés.
- Recherche, favoris synchronisés avec Jellyfin et lecture dans l’ordre ou en aléatoire.
- Mini-lecteur, file d’attente, répétition et lecture en arrière-plan avec commandes multimédias Android.
- Téléchargement de titres, d’albums et de playlists, accessibles sous **Hors ligne**. Sans dossier choisi, l’application utilise son stockage privé.

Android 8 et versions suivantes. Saisissez l’adresse de votre serveur et vos identifiants Jellyfin. Utilisez HTTPS sur Internet (HTTP est possible sur un réseau de confiance). La lecture est directe, sans transcodage demandé au serveur dans cette version.

## Compiler

JDK 17, Gradle 8.11.1 et Android SDK 36. La version installable en développement se compile avec `gradle assembleDebug`. Pour construire une version distribuable, utiliser `gradle assembleRelease` avec `JELLYH_SIGNING_FILE` (PKCS12, alias `jellyh`) et `JELLYH_SIGNING_PASSWORD` définis dans l’environnement. Ne pas placer la clé ni le mot de passe dans le projet.

## Vérifier sur Android

`tests/jellyfin_fixture.py` initialise exclusivement un Jellyfin de test vierge. Monter des fichiers audio avec les métadonnées `Observatoire`, `01 Horizon` et `02 Orbite` dans `/media`, et exposer le conteneur sur `127.0.0.1:18097`. Le port est relié à un émulateur via `adb reverse tcp:18097 tcp:18097` ; ne jamais utiliser ses identifiants de test sur un serveur réel.

Installer l’APK sur l’émulateur puis exécuter `tests/smoke.py` avec `JHM_TEST_URL`, `JHM_TEST_USER`, `JHM_TEST_PASS` et éventuellement `JHM_SERIAL` et `ADB`. Le test efface **uniquement** les données de `app.jellyh.music` sur l’émulateur désigné et coupe le tunnel pour contrôler la lecture sans serveur.

`tests/update.py startup` et `tests/update.py timer` vérifient l’écran initial et l’expiration de la minuterie. Pour tester une mise à jour, amorcer un téléchargement avec la 0.1.0, installer la nouvelle version avec `adb install -r`, ouvrir le sélecteur via `tests/update.py storage_entry`, choisir un sous-dossier `Music/JHM_Offline_Test`, puis lancer `tests/update.py storage_download`. Le test de suppression (`limited_deletion`) exige un serveur jetable avec un volume `/media` inscriptible et le compte de test `musiclimited` ; il supprime réellement le fichier de test `02 Orbite` de ce volume. `rights` vérifie le compte sans droits `musicread` (`JHM_READ_USER` et `JHM_READ_PASS`).

[Licences des bibliothèques embarquées](THIRD-PARTY-NOTICES.md)

`tests/playback_sort.py` vérifie le bouton d’accueil, les tris, les playlists, le mode hors ligne et Random. Pour distinguer les tris, préparer `01 Horizon` (artiste `Zénith`, fichier daté du 3 janvier 2024) et `02 Orbite` (artiste `Aurore`, fichier daté du 2 janvier 2024) avec `Studio` comme artiste de l’album `Observatoire`. Les scénarios partent de la vue Titres avec le tri par nom croissant, et se lancent l’un après l’autre : `home`, `sorting`, `random`, `playlists_and_offline`.

`tests/resume_queue.py` vérifie la reprise en ligne (`online`), hors ligne après arrêt du processus en lecture (`offline`), la conservation de la répétition et du mode aléatoire du lecteur (`modes`), et le filtre aléatoire de la bibliothèque (`random`). Utiliser des pistes de test suffisamment longues (30 secondes ou plus).

`tests/shuffle_queue.py` compare l’ordre affiché par la file en mode Random avec les pistes réellement jouées par la commande « suivante », puis le vérifie après relance. Utiliser un émulateur 720 × 1280 à 320 dpi et quatre titres : `01 Horizon`, `02 Orbite`, `03 Aurore`, `04 Zénith`.

`tests/favorite_player.py app` et `tests/favorite_player.py system` vérifient les changements de favori auprès du serveur de test. Pour `system`, activer l’écran de verrouillage sans code sur l’émulateur de test, avec `adb shell locksettings set-disabled false`.

`tests/lyrics.py` vérifie le karaoké (`timed`, `plain`, `none`, `offline`). Préparer sur le serveur jetable : un MP3 dont le nom de base porte un sidecar `.lrc` horodaté, une copie de ce MP3 sans sidecar (paroles intégrées seules) et un titre sans paroles.
