package app.jellyh.music;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import androidx.annotation.OptIn;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.CommandButton;
import androidx.media3.session.MediaSession;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.SettableFuture;
import java.io.IOException;
import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Keeps the in-app and system hearts tied to the same current Jellyfin title. */
@OptIn(markerClass = UnstableApi.class)
final class PlaybackFavorites {
    static final SessionCommand ADD = new SessionCommand("app.jellyh.music.FAVORITE_ADD", Bundle.EMPTY);
    static final SessionCommand REMOVE = new SessionCommand("app.jellyh.music.FAVORITE_REMOVE", Bundle.EMPTY);
    static final SessionCommand REFRESH = new SessionCommand("app.jellyh.music.FAVORITE_REFRESH", Bundle.EMPTY);
    static final String TRACK = "favoriteTrack", STARRED = "favoriteStarred", BUSY = "favoriteBusy";
    static final String ADD_LABEL = "Ajouter aux favoris", REMOVE_LABEL = "Retirer des favoris";

    private final Context context;
    private final MediaSession session;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private String trackId;
    private Boolean starred;
    private boolean busy, closed;
    private long revision;

    PlaybackFavorites(Context context, MediaSession session) {
        this.context = context; this.session = session;
    }

    private String currentId() {
        PlaybackTrack track = PlaybackTrack.from(session.getPlayer().getCurrentMediaItem());
        return track == null ? null : track.item.id;
    }

    void refresh(boolean forced) {
        if (closed) return;
        String id = currentId();
        boolean changed = !Objects.equals(id, trackId);
        if (!changed && (!forced || busy)) return;
        if (changed) { trackId = id; starred = null; busy = false; publish(); }
        long request = ++revision;
        if (id == null) return;
        io.execute(() -> {
            Jellyfin api = Jellyfin.restore(context);
            Boolean state = null;
            if (api != null) try { state = api.isFavoriteTrack(id); } catch (Exception ignored) {}
            Boolean verified = state;
            main.post(() -> {
                if (closed || request != revision) return;
                if (verified != null) starred = verified;
                publish();
            });
        });
    }

    ListenableFuture<SessionResult> set(boolean enable, String expectedId) {
        refresh(false);
        String id = trackId;
        if (closed || id == null || busy || (expectedId != null && !id.equals(expectedId)))
            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_ERROR_INVALID_STATE));
        Jellyfin api = Jellyfin.restore(context);
        if (api == null) return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_ERROR_SESSION_AUTHENTICATION_EXPIRED));
        long request = ++revision;
        busy = true;
        publish();
        SettableFuture<SessionResult> result = SettableFuture.create();
        io.execute(() -> {
            Boolean state = null;
            try {
                Jellyfin active = Jellyfin.restore(context);
                if (active == null || !active.token.equals(api.token) || !active.user.equals(api.user) || !active.base.equals(api.base))
                    throw new IOException("Session modifiée");
                // Re-read the exact title after the update before changing the heart.
                api.favorite(id, enable);
                state = api.isFavoriteTrack(id);
            } catch (Exception ignored) {}
            Boolean verified = state;
            main.post(() -> {
                if (!closed && request == revision) {
                    busy = false;
                    if (verified != null) starred = verified;
                    publish();
                }
                boolean ok = verified != null && verified == enable;
                if (!closed && !ok) Toast.makeText(context, "Favori non confirmé. Vérifiez la connexion à Jellyfin.", Toast.LENGTH_SHORT).show();
                result.set(new SessionResult(ok ? SessionResult.RESULT_SUCCESS : SessionResult.RESULT_ERROR_IO));
            });
        });
        return result;
    }

    private void publish() {
        Bundle extras = new Bundle();
        boolean saved = Boolean.TRUE.equals(starred);
        if (trackId != null) {
            extras.putString(TRACK, trackId);
            extras.putBoolean(STARRED, saved);
            extras.putBoolean(BUSY, busy);
        }
        session.setSessionExtras(extras);
        if (trackId == null) {
            session.setMediaButtonPreferences(Collections.emptyList());
        } else {
            CommandButton heart = new CommandButton.Builder(saved ? CommandButton.ICON_HEART_FILLED : CommandButton.ICON_HEART_UNFILLED)
                    .setDisplayName(saved ? REMOVE_LABEL : ADD_LABEL).setSessionCommand(saved ? REMOVE : ADD)
                    .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW).build();
            session.setMediaButtonPreferences(Collections.singletonList(heart));
        }
    }

    void close() { closed = true; io.shutdown(); }
}
