package app.jellyh.music;

import android.net.Uri;
import android.os.Bundle;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import org.json.JSONException;
import org.json.JSONObject;

/** A queue entry holds metadata and an item ID, never a stream URL, token or local path. */
final class PlaybackTrack {
    private static final String TRACK = "app.jellyh.music.TRACK";
    final Jellyfin.Item item;
    final boolean offlineOnly;

    PlaybackTrack(Jellyfin.Item item, boolean offlineOnly) { this.item = item; this.offlineOnly = offlineOnly; }

    JSONObject encode() throws JSONException {
        return new JSONObject().put("Id", item.id).put("Name", item.title).put("Type", "Audio")
                .put("CanDownload", item.canDownload)
                .put("Album", item.album).put("AlbumArtist", item.artist)
                .put("RunTimeTicks", item.duration * 10_000).put("SavedArtId", item.artId)
                .put("SavedArtTag", item.artTag).put("OfflineOnly", offlineOnly);
    }

    static PlaybackTrack decode(JSONObject row) throws JSONException {
        if (row.getString("Id").isEmpty() || !"Audio".equals(row.optString("Type"))) throw new JSONException("Invalid track");
        return new PlaybackTrack(new Jellyfin.Item(row), row.optBoolean("OfflineOnly"));
    }

    static PlaybackTrack from(MediaItem media) {
        if (media == null || media.mediaMetadata.extras == null) return null;
        String encoded = media.mediaMetadata.extras.getString(TRACK, "");
        try {
            PlaybackTrack track = decode(new JSONObject(encoded));
            return media.mediaId.equals(track.item.id) ? track : null;
        } catch (JSONException e) { return null; }
    }

    MediaItem media(Jellyfin api, Downloads downloads, boolean verifyLocal) {
        Uri local = downloads.source(item.id, verifyLocal);
        if (local == null && offlineOnly) return null;
        Uri source = local != null ? local : Uri.parse(api.stream(item));
        Bundle extras = new Bundle();
        try { extras.putString(TRACK, encode().toString()); }
        catch (JSONException e) { throw new IllegalStateException(e); }
        MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                .setTitle(item.title).setArtist(item.artist).setAlbumTitle(item.album).setExtras(extras);
        if (downloads.art(item.id).isFile()) metadata.setArtworkUri(Uri.fromFile(downloads.art(item.id)));
        return new MediaItem.Builder().setMediaId(item.id).setUri(source).setMediaMetadata(metadata.build()).build();
    }
}
