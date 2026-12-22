package app.jellyh.music;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.AtomicFile;
import android.util.Base64;
import android.webkit.MimeTypeMap;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

final class Downloads {
    static final int ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final String DOCUMENT = "OfflineDocument", TREE = "OfflineTree";
    private final Context context;
    private final ContentResolver resolver;
    private final File dir;
    final String account;

    Downloads(Context c, Jellyfin api) {
        context = c.getApplicationContext(); resolver = context.getContentResolver();
        account = key(api.serverId + "\n" + api.user);
        dir = new File(new File(context.getFilesDir(), "music-offline"), account);
    }

    private static String key(String value) {
        try {
            return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)),
                    Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    Uri target() {
        String tree = Jellyfin.prefs(context).getString("download-folder:" + account, "");
        return tree.isEmpty() ? null : Uri.parse(tree);
    }

    String folderName() { return Jellyfin.prefs(context).getString("download-folder-name:" + account, "Stockage privé de JellyH Music"); }

    void usePrivateStorage() {
        // Keep old grants: previously downloaded tracks may still reference those folders.
        Jellyfin.prefs(context).edit().remove("download-folder:" + account).remove("download-folder-name:" + account).apply();
    }

    private boolean hasGrant(Uri tree, boolean write) {
        for (UriPermission p : resolver.getPersistedUriPermissions())
            if (tree.equals(p.getUri()) && p.isReadPermission() && (!write || p.isWritePermission())) return true;
        return false;
    }

    void setFolder(Uri tree, int flags) throws IOException {
        if (tree == null || !"content".equals(tree.getScheme()) || !DocumentsContract.isTreeUri(tree) || (flags & ACCESS) != ACCESS)
            throw new IOException("Android n’a pas autorisé la lecture et l’écriture dans ce dossier.");
        boolean existing = hasGrant(tree, true);
        try {
            resolver.takePersistableUriPermission(tree, ACCESS);
            Uri folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            try (Cursor row = resolver.query(folder, new String[]{Document.COLUMN_DISPLAY_NAME, Document.COLUMN_FLAGS, Document.COLUMN_MIME_TYPE}, null, null, null)) {
                if (row == null || !row.moveToFirst() || !Document.MIME_TYPE_DIR.equals(row.getString(2)) || (row.getInt(1) & Document.FLAG_DIR_SUPPORTS_CREATE) == 0)
                    throw new IOException("Ce dossier n’autorise pas la création de fichiers.");
                String name = row.getString(0);
                Jellyfin.prefs(context).edit().putString("download-folder:" + account, tree.toString())
                        .putString("download-folder-name:" + account, name == null ? "Dossier Android" : name).apply();
            }
        } catch (RuntimeException | IOException e) {
            if (!existing) try { resolver.releasePersistableUriPermission(tree, ACCESS); } catch (RuntimeException ignored) {}
            throw new IOException("Impossible d’écrire dans ce dossier. Choisissez un autre dossier Android.", e);
        }
    }

    private File path(String id, String extension) { return new File(dir, key(id) + extension); }
    private File audio(String id) { return path(id, ".audio"); }
    File art(String id) { return path(id, ".art"); }

    private JSONObject metadata(String id) {
        try { return new JSONObject(new String(new AtomicFile(path(id, ".json")).readFully(), StandardCharsets.UTF_8)); }
        catch (Exception e) { return null; }
    }

    private Uri source(String id, JSONObject row, boolean verifyDocument) {
        if (row == null) return null;
        if (!row.has(DOCUMENT)) return audio(id).length() > 0 ? Uri.fromFile(audio(id)) : null;
        Uri tree = Uri.parse(row.optString(TREE)), doc = Uri.parse(row.optString(DOCUMENT));
        if (!DocumentsContract.isTreeUri(doc) || !hasGrant(tree, false)) return null;
        if (verifyDocument) {
            try (Cursor result = resolver.query(doc, new String[]{Document.COLUMN_SIZE}, null, null, null)) {
                if (result == null || !result.moveToFirst() || (!result.isNull(0) && result.getLong(0) == 0)) return null;
            } catch (RuntimeException e) { return null; }
        }
        return doc;
    }

    Uri source(String id, boolean verifyDocument) { return source(id, metadata(id), verifyDocument); }
    boolean has(String id) { return source(id, false) != null; }

    void save(Jellyfin api, Jellyfin.Item item, Uri tree) throws Exception {
        if (source(item.id, true) != null) return;
        if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("Stockage indisponible.");
        Uri[] document = {null};
        File tmp = path(item.id, ".part");
        try {
            JSONObject row = new JSONObject();
            for (String k : new String[]{"Id", "Name", "Type", "Album", "Artists", "AlbumArtist", "AlbumId", "ProductionYear", "RunTimeTicks", "ImageTags", "AlbumPrimaryImageTag", "DateCreated", "SortName"})
                if (item.json.has(k)) row.put(k, item.json.get(k));
            if (tree == null) {
                api.download(item, mime -> new FileOutputStream(tmp));
                try (RandomAccessFile sync = new RandomAccessFile(tmp, "rw")) { sync.getFD().sync(); }
                if (!tmp.renameTo(audio(item.id))) throw new IOException("Impossible d’enregistrer le morceau.");
            } else {
                if (!hasGrant(tree, true)) throw new IOException("Accès au dossier perdu. Sélectionnez-le de nouveau dans les réglages.");
                Uri folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
                api.download(item, mime -> {
                    document[0] = DocumentsContract.createDocument(resolver, folder, mime, filename(item, mime));
                    if (document[0] == null) throw new IOException("Impossible de créer le fichier dans le dossier choisi.");
                    OutputStream out = resolver.openOutputStream(document[0], "w");
                    if (out == null) throw new IOException("Impossible d’écrire dans le dossier choisi.");
                    return out;
                });
                row.put(DOCUMENT, document[0].toString()).put(TREE, tree.toString());
            }
            writeAtomically(path(item.id, ".json"), row.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            if (document[0] != null) try { DocumentsContract.deleteDocument(resolver, document[0]); } catch (Exception ignored) {}
            if (tree == null && !has(item.id)) audio(item.id).delete();
            throw e;
        } finally { tmp.delete(); }
    }

    private static String filename(Jellyfin.Item item, String mime) {
        String name = (item.artist.isEmpty() ? "" : item.artist + " - ") + item.title;
        name = name.replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]", "_").trim().replaceFirst("^\\.+", "");
        if (name.isEmpty()) name = "Morceau";
        int count = name.codePointCount(0, name.length());
        if (count > 56) name = name.substring(0, name.offsetByCodePoints(0, 56));
        String ext = item.container.toLowerCase(Locale.ROOT).split(",", -1)[0];
        if (!ext.matches("[a-z0-9]{1,6}")) ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
        return name + (ext == null ? "" : "." + ext);
    }

    void saveArt(Jellyfin api, Jellyfin.Item item) {
        File file = art(item.id);
        if (item.artId.isEmpty() || file.isFile() || !has(item.id)) return;
        try {
            byte[] data = api.cover(item.artId, item.artTag, 640);
            if (has(item.id)) writeAtomically(file, data);
        } catch (Exception ignored) { /* Artwork is optional. */ }
    }

    /** Les paroles sont mises en cache avec le morceau pour rester lisibles sans serveur. */
    void saveLyrics(Jellyfin api, Jellyfin.Item item) {
        if (!has(item.id) || path(item.id, ".lyrics.json").isFile()) return;
        try {
            List<Jellyfin.Lyric> lines = api.lyrics(item.id);
            if (lines == null || lines.isEmpty()) return;
            JSONArray array = new JSONArray();
            for (Jellyfin.Lyric line : lines) array.put(new JSONObject().put("text", line.text).put("start", line.start));
            writeAtomically(path(item.id, ".lyrics.json"), new JSONObject().put("lines", array).toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { /* Les paroles restent optionnelles. */ }
    }

    List<Jellyfin.Lyric> readLyrics(String id) {
        try {
            JSONArray array = new JSONObject(new String(new AtomicFile(path(id, ".lyrics.json")).readFully(), StandardCharsets.UTF_8)).getJSONArray("lines");
            ArrayList<Jellyfin.Lyric> lines = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row != null) lines.add(new Jellyfin.Lyric(row.getString("text"), row.getLong("start")));
            }
            return lines;
        } catch (Exception e) { return List.of(); }
    }

    private static void writeAtomically(File file, byte[] data) throws IOException {
        AtomicFile atomic = new AtomicFile(file);
        FileOutputStream out = atomic.startWrite();
        try { out.write(data); atomic.finishWrite(out); }
        catch (IOException e) { atomic.failWrite(out); throw e; }
    }

    List<Jellyfin.Item> all() {
        ArrayList<Jellyfin.Item> items = new ArrayList<>();
        File[] files = dir.listFiles((d, n) -> n.endsWith(".json"));
        if (files != null) for (File file : files) {
            try {
                JSONObject row = new JSONObject(new String(new AtomicFile(file).readFully(), StandardCharsets.UTF_8));
                Jellyfin.Item item = new Jellyfin.Item(row, file.lastModified());
                if (item.audio() && source(item.id, row, true) != null) items.add(item);
            } catch (Exception ignored) { /* Ignore incomplete metadata left by an interrupted write. */ }
        }
        items.sort(Comparator.comparing((Jellyfin.Item i) -> i.album, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(i -> i.title, String.CASE_INSENSITIVE_ORDER));
        return items;
    }

    void remove(String id) throws IOException {
        JSONObject row = metadata(id);
        if (row != null && row.has(DOCUMENT)) {
            Uri tree = Uri.parse(row.optString(TREE));
            if (!hasGrant(tree, true)) throw new IOException("Accès au dossier perdu. Sélectionnez-le de nouveau dans les réglages.");
            Uri doc = Uri.parse(row.optString(DOCUMENT));
            if (source(id, row, true) != null && !DocumentsContract.deleteDocument(resolver, doc))
                throw new IOException("Le dossier n’autorise pas la suppression de ce fichier.");
        }
        File file = audio(id);
        if (file.exists() && !file.delete()) throw new IOException("Impossible de supprimer ce morceau.");
        new AtomicFile(path(id, ".json")).delete();
        new AtomicFile(art(id)).delete();
    }
}