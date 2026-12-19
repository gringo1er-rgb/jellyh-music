#!/usr/bin/env python3
"""Seed a newly started isolated Jellyfin; do not use on an existing server."""
import json, sys, time, urllib.error, urllib.parse, urllib.request

base = "http://127.0.0.1:18097"
auth = 'MediaBrowser Client="Fixture", Device="Test", DeviceId="music-fixture", Version="1"'
user = "musicfixture"
password = "MusicFixture2026"


def api(path, method="GET", data=None):
    body = json.dumps(data).encode() if data is not None else (b"" if method == "POST" else None)
    req = urllib.request.Request(base + path, data=body, method=method,
                                 headers={"Authorization": auth, "Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=20) as r:
        raw = r.read()
        return json.loads(raw) if raw else None


for i in range(60):
    try:
        info = api("/System/Info/Public")
        if "StartupWizardCompleted" in info:
            break
        time.sleep(2)
    except (OSError, urllib.error.URLError):
        time.sleep(2)
else:
    sys.exit("Jellyfin fixture did not start")
assert info.get("StartupWizardCompleted") is False, "Refusing to modify a configured server"
api("/Startup/Configuration", "POST", {"ServerName": "Music Fixture", "UICulture": "fr", "MetadataCountryCode": "FR", "PreferredMetadataLanguage": "fr"})
api("/Startup/FirstUser")
api("/Startup/User", "POST", {"Name": user, "Password": password})
api("/Startup/RemoteAccess", "POST", {"EnableRemoteAccess": True})
api("/Startup/Complete", "POST")
a = api("/Users/AuthenticateByName", "POST", {"Username": user, "Pw": password})
auth += ', Token="' + a["AccessToken"] + '"'
api("/Library/VirtualFolders?name=Musique&collectionType=music&paths=%2Fmedia&refreshLibrary=true", "POST", {"LibraryOptions": {"EnableRealtimeMonitor": False, "PathInfos": [{"Path": "/media"}]}})
for i in range(60):
    result = api("/Items?recursive=true&includeItemTypes=Audio,MusicAlbum&userId=" + a["User"]["Id"])
    names = {x["Name"] for x in result["Items"]}
    if i == 5 and not names:
        api("/Library/Refresh", "POST")
    if {"Observatoire", "01 Horizon", "02 Orbite"} <= names:
        api("/Playlists", "POST", {"Name": "Orbitales", "Ids": [x["Id"] for x in result["Items"] if x["Type"] == "Audio"],
                                 "UserId": a["User"]["Id"], "MediaType": "Audio", "IsPublic": False})
        music = next(x for x in api("/Library/VirtualFolders") if x["Name"] == "Musique")
        for username, folders in [("musicread", []), ("musiclimited", [music["ItemId"]])]:
            account = api("/Users/New", "POST", {"Name": username, "Password": "LocalFixtureRead2026"})
            policy = account["Policy"]
            policy.update(IsAdministrator=False, EnableContentDownloading=False, EnableContentDeletion=False,
                          EnableContentDeletionFromFolders=folders, EnableAllFolders=True)
            api("/Users/" + account["Id"] + "/Policy", "POST", policy)
        print("Jellyfin", info["Version"], "fixture ready:", sorted(names))
        break
    time.sleep(2)
else:
    sys.exit(f"Fixture was not indexed: {names}")
