# JellyH Music — Android

Application Android native de la famille JellyH, réservée à la musique. Elle s’installe à côté de JellyH sans modifier l’application ni le serveur. Elle nécessite un compte sur un serveur Jellyfin.

## Version 0.1.0

- Bibliothèque : albums avec pochettes, artistes, titres, playlists et albums récemment ajoutés.
- Recherche, favoris synchronisés avec Jellyfin et lecture dans l’ordre ou en aléatoire.
- Mini-lecteur, file d’attente, répétition et lecture en arrière-plan avec commandes multimédias Android.
- Téléchargement de titres, d’albums et de playlists, conservés dans le stockage privé de l’application et accessibles sous **Hors ligne**. La permission de téléchargement doit être activée pour le compte Jellyfin.

Android 8 et versions suivantes. Saisissez l’adresse de votre serveur et vos identifiants Jellyfin. Utilisez HTTPS sur Internet (HTTP est possible sur un réseau de confiance). La lecture est directe, sans transcodage demandé au serveur dans cette version.

## Compiler

JDK 17, Gradle 8.11.1 et Android SDK 36. La version installable en développement se compile avec `gradle assembleDebug`. Pour construire une version distribuable, utiliser `gradle assembleRelease` avec `JELLYH_SIGNING_FILE` (PKCS12, alias `jellyh`) et `JELLYH_SIGNING_PASSWORD` définis dans l’environnement. Ne pas placer la clé ni le mot de passe dans le projet.

## Vérifier sur Android

`tests/jellyfin_fixture.py` initialise exclusivement un Jellyfin de test vierge. Monter des fichiers audio avec les métadonnées `Observatoire`, `01 Horizon` et `02 Orbite` dans `/media`, et exposer le conteneur sur `127.0.0.1:18097`. Le port est relié à un émulateur via `adb reverse tcp:18097 tcp:18097` ; ne jamais utiliser ses identifiants de test sur un serveur réel.

Installer l’APK sur l’émulateur puis exécuter `tests/smoke.py` avec `JHM_TEST_URL`, `JHM_TEST_USER`, `JHM_TEST_PASS` et éventuellement `JHM_SERIAL` et `ADB`. Le test efface **uniquement** les données de `app.jellyh.music` sur l’émulateur désigné et coupe le tunnel pour contrôler la lecture sans serveur.
