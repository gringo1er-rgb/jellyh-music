package app.jellyh.music;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import android.util.Base64;

final class Downloads {
    private final File dir;
    Downloads(Context c, Jellyfin api) {
        dir = new File(new File(c.getFilesDir(), "music-offline"), key(api.serverId + "\n" + api.user));
    }

    private static String key(String value) {
        try {
            return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)),
                    Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private File path(String id, String extension) { return new File(dir, key(id) + extension); }
    File audio(String id) { return path(id, ".audio"); }
    File art(String id) { return path(id, ".art"); }
    boolean has(String id) { return audio(id).length() > 0 && path(id, ".json").isFile(); }

    void save(Jellyfin api, Jellyfin.Item item) throws Exception {
        if (has(item.id)) return;
        if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("Stockage indisponible.");
        File tmp = path(item.id, ".part");
        try {
            api.download(item, tmp);
            if (!tmp.renameTo(audio(item.id))) throw new IOException("Impossible d’enregistrer le morceau.");
            // Store only presentation metadata, not media source data or server paths.
            JSONObject row = new JSONObject();
            for (String k : new String[]{"Id", "Name", "Type", "Album", "Artists", "AlbumArtist", "AlbumId", "ProductionYear", "RunTimeTicks", "ImageTags", "AlbumPrimaryImageTag"})
                if (item.json.has(k)) row.put(k, item.json.get(k));
            writeAtomically(path(item.id, ".json"), row.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            if (!has(item.id)) audio(item.id).delete();
            throw e;
        } finally { tmp.delete(); }
    }

    void saveArt(Jellyfin api, Jellyfin.Item item) {
        File file = art(item.id);
        if (item.artId.isEmpty() || file.isFile() || !has(item.id)) return;
        try {
            byte[] data = api.cover(item.artId, item.artTag, 640);
            if (has(item.id)) writeAtomically(file, data);
        } catch (Exception ignored) { /* Artwork is optional. */ }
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
                Jellyfin.Item item = new Jellyfin.Item(row);
                if (item.audio() && has(item.id)) items.add(item);
            } catch (Exception ignored) { /* Ignore incomplete metadata left by an interrupted write. */ }
        }
        items.sort(Comparator.comparing((Jellyfin.Item i) -> i.album, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(i -> i.title, String.CASE_INSENSITIVE_ORDER));
        return items;
    }

    void remove(String id) throws IOException {
        File file = audio(id);
        if (file.exists() && !file.delete()) throw new IOException("Impossible de supprimer ce morceau.");
        new AtomicFile(path(id, ".json")).delete();
        new AtomicFile(art(id)).delete();
    }
}
