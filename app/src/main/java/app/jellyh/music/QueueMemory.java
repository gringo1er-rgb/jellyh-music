package app.jellyh.music;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class QueueMemory {
    // Serialized I/O across service lifetimes: a new service reads after the last write.
    static final ExecutorService DISK = Executors.newSingleThreadExecutor();
    final String account;
    private final AtomicFile queueFile, cursorFile;

    QueueMemory(Context context, Downloads downloads) {
        account = downloads.account;
        File dir = new File(context.getFilesDir(), "playback-" + account);
        queueFile = new AtomicFile(new File(dir, "queue.json"));
        cursorFile = new AtomicFile(new File(dir, "cursor.json"));
    }

    static final class Cursor {
        final int index, repeatMode;
        final long positionMs;

        Cursor(int index, long positionMs, int repeatMode) {
            this.index = index; this.positionMs = Math.max(0, positionMs);
            this.repeatMode = repeatMode == Player.REPEAT_MODE_ONE || repeatMode == Player.REPEAT_MODE_ALL
                    ? repeatMode : Player.REPEAT_MODE_OFF;
        }

        JSONObject encode(String revision) throws Exception {
            return new JSONObject().put("revision", revision).put("index", index).put("position", positionMs).put("repeat", repeatMode);
        }

        static Cursor decode(JSONObject row) {
            return new Cursor(row.optInt("index"), row.optLong("position"), row.optInt("repeat"));
        }
    }

    static final class Saved {
        final List<MediaItem> media;
        final int[] shuffle;
        final Cursor cursor;

        Saved(List<MediaItem> media, int[] shuffle, Cursor cursor) {
            this.media = media; this.shuffle = shuffle; this.cursor = cursor;
        }
    }

    Saved read(Jellyfin api, Downloads downloads) {
        try {
            JSONObject row = readJson(queueFile);
            if (row.optInt("format") != 1) return null;
            JSONObject point = row.getJSONObject("initial");
            String revision = point.getString("revision");
            try {
                JSONObject latest = readJson(cursorFile);
                if (revision.equals(latest.optString("revision"))) point = latest;
            } catch (Exception ignored) { /* Initial cursor still belongs to this queue. */ }
            Cursor previous = Cursor.decode(point);
            JSONArray entries = row.getJSONArray("tracks");
            if (entries.length() == 0) return null;
            int[] map = new int[entries.length()];
            Arrays.fill(map, -1);
            ArrayList<MediaItem> media = new ArrayList<>();
            for (int i = 0; i < entries.length(); i++) {
                MediaItem entry = PlaybackTrack.decode(entries.getJSONObject(i)).media(api, downloads, true);
                if (entry != null) { map[i] = media.size(); media.add(entry); }
            }
            if (media.isEmpty()) return null;
            int[] shuffled = readShuffle(row.optJSONArray("shuffle"), map, media.size());
            int previousIndex = Math.max(0, Math.min(map.length - 1, previous.index));
            int next = map[previousIndex];
            if (next >= 0) return new Saved(media, shuffled, new Cursor(next, previous.positionMs, previous.repeatMode));
            // A downloaded file can be deleted outside the app. Skip missing offline tracks.
            for (int i = previousIndex + 1; i < map.length; i++) if (map[i] >= 0) { next = map[i]; break; }
            return new Saved(media, shuffled, new Cursor(Math.max(0, next), 0, previous.repeatMode));
        } catch (Exception ignored) { return null; }
    }

    private static int[] readShuffle(JSONArray array, int[] map, int remaining) {
        if (array == null || array.length() != map.length) return null;
        int[] order = new int[remaining];
        boolean[] seen = new boolean[map.length];
        int out = 0;
        for (int i = 0; i < array.length(); i++) {
            int index = array.optInt(i, -1);
            if (index < 0 || index >= map.length || seen[index]) return null;
            seen[index] = true;
            if (map[index] >= 0) order[out++] = map[index];
        }
        return out == remaining ? order : null;
    }

    String save(List<PlaybackTrack> tracks, int[] shuffle, Cursor cursor) {
        String revision = UUID.randomUUID().toString();
        DISK.execute(() -> {
            try {
                JSONArray rows = new JSONArray();
                for (PlaybackTrack track : tracks) rows.put(track.encode());
                JSONObject queue = new JSONObject().put("format", 1).put("initial", cursor.encode(revision)).put("tracks", rows);
                if (shuffle != null) {
                    JSONArray order = new JSONArray();
                    for (int index : shuffle) order.put(index);
                    queue.put("shuffle", order);
                }
                writeJson(queueFile, queue);
            } catch (Exception e) { Log.w("JellyHQueue", "Impossible de mémoriser la file de lecture"); }
        });
        return revision;
    }

    void saveCursor(String revision, Cursor cursor) {
        DISK.execute(() -> {
            try { writeJson(cursorFile, cursor.encode(revision)); }
            catch (Exception e) { Log.w("JellyHQueue", "Impossible de mémoriser la position"); }
        });
    }

    void clear() { DISK.execute(() -> { queueFile.delete(); cursorFile.delete(); }); }

    private static JSONObject readJson(AtomicFile file) throws Exception {
        return new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
    }

    private static void writeJson(AtomicFile file, JSONObject row) throws IOException {
        FileOutputStream out = file.startWrite();
        try {
            out.write(row.toString().getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (IOException e) { file.failWrite(out); throw e; }
    }
}
