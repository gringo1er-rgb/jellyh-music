package app.jellyh.music;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

import okhttp3.*;

final class Jellyfin {
    static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false)
            .connectTimeout(8, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build();
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final String KEY = "jellyh-music-session";
    private static final String FIELDS = "DateCreated,SortName,ChildCount,CanDownload,CanDelete";
    final String base, user, name, token, device, serverId;
    volatile boolean downloadsAllowed;

    private Jellyfin(String base, String user, String name, String token, String device, String serverId) {
        this.base = base; this.user = user; this.name = name; this.token = token; this.device = device; this.serverId = serverId;
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("music", Context.MODE_PRIVATE); }

    static String normalize(String value) throws IOException {
        String s = value.trim();
        if (s.isEmpty()) throw new IOException("Saisissez l’adresse de votre serveur Jellyfin.");
        if (!s.contains("://")) s = "https://" + s;
        HttpUrl u = HttpUrl.parse(s);
        if (u == null || !u.username().isEmpty() || !u.password().isEmpty() || u.query() != null || u.fragment() != null)
            throw new IOException("Adresse invalide. Exemple : https://musique.example.org");
        String path = u.encodedPath().replaceFirst("/web(?:/index\\.html)?/?$", "");
        return u.newBuilder().encodedPath(path.isEmpty() ? "/" : path).build().toString().replaceFirst("/+$", "");
    }

    static Jellyfin login(Context context, String input, String username, String password) throws Exception {
        if (username.trim().isEmpty()) throw new IOException("Saisissez votre nom d’utilisateur.");
        SharedPreferences p = prefs(context);
        String deviceId = p.getString("device", "");
        if (deviceId.isEmpty()) {
            deviceId = UUID.randomUUID().toString();
            p.edit().putString("device", deviceId).apply();
        }
        Jellyfin connection = new Jellyfin(normalize(input), "", "", "", deviceId, "");
        JSONObject response = connection.json("POST", "/Users/AuthenticateByName",
                new JSONObject().put("Username", username.trim()).put("Pw", password));
        JSONObject profile = response.optJSONObject("User");
        String token = response.optString("AccessToken");
        if (profile == null || profile.optString("Id").isEmpty() || token.isEmpty())
            throw new IOException("Le serveur n’a pas renvoyé de session Jellyfin valide.");
        String serverId = response.optString("ServerId", profile.optString("ServerId", connection.base));
        if (serverId.isEmpty()) serverId = connection.base;
        Jellyfin api = new Jellyfin(connection.base, profile.getString("Id"), profile.optString("Name", username), token, deviceId, serverId);
        api.downloadsAllowed = allowsDownload(profile);
        api.save(context);
        return api;
    }

    private static SecretKey sessionKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        SecretKey existing = (SecretKey) ks.getKey(KEY, null);
        if (existing != null) return existing;
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return kg.generateKey();
    }

    private void save(Context c) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, sessionKey());
        String secret = Base64.encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
        String iv = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP);
        prefs(c).edit().putString("base", base).putString("user", user).putString("name", name)
                .putString("server", serverId).putString("secret", secret).putString("iv", iv).apply();
    }

    static Jellyfin restore(Context c) {
        SharedPreferences p = prefs(c);
        String packed = p.getString("secret", "");
        if (packed.isEmpty()) return null;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, sessionKey(), new GCMParameterSpec(128, Base64.decode(p.getString("iv", ""), Base64.DEFAULT)));
            String token = new String(cipher.doFinal(Base64.decode(packed, Base64.DEFAULT)), StandardCharsets.UTF_8);
            return new Jellyfin(p.getString("base", ""), p.getString("user", ""), p.getString("name", ""), token,
                    p.getString("device", ""), p.getString("server", ""));
        } catch (Exception e) { clear(c); return null; }
    }

    static void clear(Context c) {
        prefs(c).edit().remove("secret").remove("iv").remove("server").remove("user").remove("name").apply();
    }

    private static boolean allowsDownload(JSONObject profile) {
        JSONObject policy = profile.optJSONObject("Policy");
        return policy != null && policy.optBoolean("EnableContentDownloading", false);
    }

    boolean currentDownloadRight() throws Exception {
        JSONObject profile = json("GET", "/Users/Me", null);
        return user.equals(profile.optString("Id")) && allowsDownload(profile);
    }

    String authorization() {
        return "MediaBrowser Client=\"JellyH Music\", Device=\"Android\", DeviceId=\"" + quoted(device)
                + "\", Version=\"" + BuildConfig.VERSION_NAME + "\"" + (token.isEmpty() ? "" : ", Token=\"" + quoted(token) + "\"");
    }

    private static String quoted(String value) { return value.replace("\\", "").replace("\"", "").replaceAll("[^\\x20-\\x7e]", ""); }

    private static final class HttpFailure extends IOException {
        final int status;
        HttpFailure(int status, String message) { super(message); this.status = status; }
    }

    private Response request(String method, String path, JSONObject body) throws IOException {
        Request.Builder b = new Request.Builder().url(base + path).header("Authorization", authorization());
        if ("GET".equals(method)) b.get();
        else if ("DELETE".equals(method)) b.delete();
        else b.post(RequestBody.create(body == null ? "" : body.toString(), JSON));
        Response r = HTTP.newCall(b.build()).execute();
        if (r.isSuccessful()) return r;
        int code = r.code(); r.close();
        if (code == 401) throw new HttpFailure(code, token.isEmpty() ? "Identifiants refusés par Jellyfin." : "Session expirée. Reconnectez-vous dans les réglages.");
        if (code == 403) throw new HttpFailure(code, "Ce compte Jellyfin n’a pas l’autorisation requise.");
        if (code >= 300 && code < 400) throw new HttpFailure(code, "Le serveur redirige la requête. Saisissez son adresse finale.");
        throw new HttpFailure(code, "Jellyfin a répondu avec l’erreur " + code + ".");
    }

    private JSONObject json(String method, String path, JSONObject body) throws Exception {
        try (Response r = request(method, path, body)) {
            String data = Objects.requireNonNull(r.body()).string();
            return data.isEmpty() ? new JSONObject() : new JSONObject(data);
        }
    }

    static String query(String... pairs) {
        Uri.Builder b = new Uri.Builder();
        for (int i = 0; i < pairs.length; i += 2) if (pairs[i+1] != null && !pairs[i+1].isEmpty()) b.appendQueryParameter(pairs[i], pairs[i+1]);
        String value = b.build().getEncodedQuery();
        return value == null ? "" : "?" + value;
    }

    Page items(String type, String term, String parent, String artist, boolean favorite, ListOrder order, int start, int limit) throws Exception {
        if (order.key == ListOrder.Key.RANDOM) {
            // Jellyfin would reshuffle on each Random request, duplicating or omitting items between pages.
            ArrayList<Item> all = new ArrayList<>();
            int offset = 0;
            for (;;) {
                Page current = items(type, term, parent, artist, favorite, ListOrder.NAME, offset, 200);
                all.addAll(current.items);
                if (!current.more || current.next <= offset) break;
                offset = current.next;
            }
            order.sort(all);
            return new Page(all, all.size(), false);
        }
        boolean artists = "MusicArtist".equals(type);
        JSONObject data = json("GET", (artists ? "/Artists/AlbumArtists" : "/Items") + query(
                "userId", user, "recursive", artists ? "" : "true", "includeItemTypes", artists ? "" : type,
                "mediaTypes", "Playlist".equals(type) ? "Audio" : "",
                "searchTerm", term, "parentId", parent, "albumArtistIds", artist, "isFavorite", favorite ? "true" : "",
                "sortBy", order.serverKeys(type, !parent.isEmpty()), "sortOrder", order.serverDirection(), "enableUserData", "true",
                "fields", FIELDS, "startIndex", Integer.toString(start), "limit", Integer.toString(limit)), null);
        return page(data, start, limit, false);
    }

    Page playlist(String id, int start, int limit) throws Exception {
        JSONObject data = json("GET", "/Playlists/" + Uri.encode(id) + "/Items" + query("userId", user,
                "startIndex", Integer.toString(start), "limit", Integer.toString(limit), "enableUserData", "true", "fields", FIELDS), null);
        return page(data, start, limit, true);
    }

    Page sortedPlaylist(String id, ListOrder order) throws Exception {
        ArrayList<Item> tracks = new ArrayList<>();
        int offset = 0;
        for (;;) {
            Page page = playlist(id, offset, 150);
            tracks.addAll(page.items);
            if (!page.more || page.next <= offset) break;
            offset = page.next;
        }
        order.sort(tracks);
        return new Page(tracks, tracks.size(), false);
    }

    private static Page page(JSONObject data, int start, int limit, boolean onlyAudio) {
        JSONArray array = data.optJSONArray("Items");
        ArrayList<Item> result = new ArrayList<>();
        int n = array == null ? 0 : array.length();
        for (int i = 0; i < n; i++) {
            JSONObject row = array.optJSONObject(i);
            if (row != null) {
                Item item = new Item(row);
                if (!item.id.isEmpty() && (!onlyAudio || item.audio())) result.add(item);
            }
        }
        return new Page(result, start + n, n > 0 && start + n < data.optInt("TotalRecordCount", start + n + (n == limit ? 1 : 0)));
    }

    void favorite(Item item, boolean enabled) throws Exception {
        favorite(item.id, enabled);
    }

    void favorite(String id, boolean enabled) throws Exception {
        json(enabled ? "POST" : "DELETE", "/UserFavoriteItems/" + Uri.encode(id) + query("userId", user), null);
    }

    /** Droit de télécharger d’un titre précis, quand la liste ou la file mémorisée ne le connaît pas. */
    boolean downloadRight(String id) throws Exception {
        JSONArray items = json("GET", "/Items" + query("ids", id, "userId", user, "recursive", "true",
                "includeItemTypes", "Audio", "fields", "CanDownload"), null).optJSONArray("Items");
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject row = items.optJSONObject(i);
            if (row != null && id.equals(row.optString("Id"))) return row.optBoolean("CanDownload", false);
        }
        return false;
    }

    boolean isFavoriteTrack(String id) throws Exception {
        JSONArray items = json("GET", "/Items" + query("ids", id, "userId", user, "recursive", "true",
                "includeItemTypes", "Audio", "enableUserData", "true"), null).optJSONArray("Items");
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject row = items.optJSONObject(i);
            if (row == null || !id.equals(row.optString("Id")) || !"Audio".equals(row.optString("Type"))) continue;
            JSONObject info = row.optJSONObject("UserData");
            if (info != null && !info.isNull("IsFavorite")) return info.getBoolean("IsFavorite");
        }
        throw new IOException("État du favori indisponible sur Jellyfin.");
    }

    /** Paroles du titre : lignes horodatées (.lrc ou fournisseur) ou simple texte (paroles intégrées). */
    java.util.List<Lyric> lyrics(String itemId) throws Exception {
        try {
            JSONObject data = json("GET", "/Audio/" + Uri.encode(itemId) + "/Lyrics" + query("userId", user), null);
            JSONArray rows = data.optJSONArray("Lyrics");
            ArrayList<Lyric> lines = new ArrayList<>();
            for (int i = 0; rows != null && i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                String text = row.optString("Text", "").trim();
                if (text.isEmpty()) continue;
                long start = row.isNull("Start") ? -1 : Math.max(0, row.optLong("Start") / 10_000);
                lines.add(new Lyric(text, start));
            }
            return lines;
        } catch (HttpFailure e) {
            if (e.status == 404) return null;
            throw e;
        }
    }

    static final class Lyric {
        final String text; final long start;
        Lyric(String text, long start) { this.text = text; this.start = start; }
        boolean timed() { return start >= 0; }
    }

    private Item findAudio(String id) throws Exception {
        String path = "/Items" + query("ids", id, "userId", user, "recursive", "true", "includeItemTypes", "Audio", "fields", "CanDelete");
        for (Item match : page(json("GET", path, null), 0, 1, true).items) if (id.equals(match.id)) return match;
        return null;
    }

    void deleteAudio(Item item) throws Exception {
        if (!item.audio() || !item.canDelete || !item.id.matches("(?i)([a-f0-9]{32}|[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12})"))
            throw new IOException("Ce titre ne peut pas être supprimé.");
        Item current = findAudio(item.id);
        if (current == null || !current.canDelete) throw new IOException("Ce compte ne peut plus supprimer ce titre dans Jellyfin.");
        try (Response response = request("DELETE", "/Items/" + Uri.encode(item.id), null)) {
            if (response.code() != 204) throw new IOException("Jellyfin n’a pas confirmé la suppression.");
        } catch (HttpFailure e) {
            if (e.status == 401 || e.status == 403) throw new IOException("Jellyfin a refusé la suppression de ce titre.");
            throw e;
        }
        try {
            if (findAudio(item.id) == null) return;
        } catch (Exception e) { throw new IOException("Suppression demandée ; impossible de vérifier le résultat auprès de Jellyfin.", e); }
        throw new IOException("Le titre apparaît encore sur le serveur. Actualisez la bibliothèque.");
    }

    void logout() { try (Response ignored = request("POST", "/Sessions/Logout", null)) {} catch (IOException ignored) {} }

    String stream(Item item) { return base + "/Audio/" + Uri.encode(item.id) + "/stream?static=true"; }

    byte[] cover(String id, String tag, int size) throws IOException {
        try (Response r = request("GET", "/Items/" + Uri.encode(id) + "/Images/Primary" +
                query("maxWidth", Integer.toString(size), "maxHeight", Integer.toString(size), "quality", "85", "tag", tag), null)) {
            InputStream in = Objects.requireNonNull(r.body()).byteStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) != -1) {
                if (out.size() + n > 3_000_000) throw new IOException("Pochette trop volumineuse.");
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    interface DownloadTarget { OutputStream open(String mime) throws IOException; }

    void download(Item item, DownloadTarget target) throws IOException {
        try (Response r = request("GET", "/Items/" + Uri.encode(item.id) + "/Download", null);
             InputStream in = Objects.requireNonNull(r.body()).byteStream()) {
            MediaType contentType = r.body().contentType();
            if (contentType != null && ("text".equals(contentType.type()) || "json".equals(contentType.subtype())))
                throw new IOException("Le serveur n’a pas envoyé de fichier audio.");
            String mime = contentType == null ? "application/octet-stream" : contentType.type() + "/" + contentType.subtype();
            try (OutputStream out = target.open(mime)) {
                byte[] buf = new byte[65536]; long count = 0; int n;
                while ((n = in.read(buf)) != -1) { out.write(buf, 0, n); count += n; }
                long expected = r.body().contentLength();
                if (count == 0 || (expected >= 0 && count != expected)) throw new IOException("Téléchargement incomplet.");
            }
        }
    }

    static Bitmap bitmap(byte[] data) {
        if (data == null || data.length == 0) return null;
        BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null;
        opts.inSampleSize = 1;
        while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 768) opts.inSampleSize *= 2;
        opts.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
    }

    static final class Page {
        final List<Item> items; final int next; final boolean more;
        Page(List<Item> items, int next, boolean more) { this.items = items; this.next = next; this.more = more; }
    }

    static final class Item {
        final JSONObject json;
        final String id, title, type, artist, album, artId, artTag, container;
        final String sortName;
        final java.time.Instant sortDate;
        final long duration; final int year;
        final boolean canDownload, canDelete;
        boolean starred;
        Item(JSONObject row) { this(row, 0); }
        Item(JSONObject row, long fallbackDate) {
            json = row; id = row.optString("Id"); title = row.optString("Name", "Sans titre"); type = row.optString("Type");
            sortName = row.optString("SortName", title);
            sortDate = ListOrder.date(row.optString("DateCreated", ""), fallbackDate);
            container = row.optString("Container", "");
            canDownload = row.optBoolean("CanDownload", false); canDelete = row.optBoolean("CanDelete", false);
            album = row.optString("Album", ""); year = row.optInt("ProductionYear", 0); duration = row.optLong("RunTimeTicks", 0) / 10000;
            JSONArray artists = row.optJSONArray("Artists");
            ArrayList<String> names = new ArrayList<>();
            if (artists != null) for (int i = 0; i < artists.length(); i++) if (!artists.optString(i).isEmpty()) names.add(artists.optString(i));
            artist = names.isEmpty() ? row.optString("AlbumArtist", "") : String.join(", ", names);
            JSONObject tags = row.optJSONObject("ImageTags");
            String own = tags == null ? "" : tags.optString("Primary", "");
            String albumId = row.optString("AlbumId", ""), albumTag = row.optString("AlbumPrimaryImageTag", "");
            artId = row.optString("SavedArtId", !own.isEmpty() ? id : (albumTag.isEmpty() ? "" : albumId));
            artTag = row.optString("SavedArtTag", !own.isEmpty() ? own : albumTag);
            JSONObject userData = row.optJSONObject("UserData"); starred = userData != null && userData.optBoolean("IsFavorite");
        }
        boolean audio() { return "Audio".equals(type); }
    }
}
