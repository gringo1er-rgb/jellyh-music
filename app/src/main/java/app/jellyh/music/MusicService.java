package app.jellyh.music;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.ShuffleOrder;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import okhttp3.HttpUrl;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.ThreadLocalRandom;

@OptIn(markerClass = UnstableApi.class)
public final class MusicService extends MediaSessionService {
    static final SessionCommand SLEEP_TIMER = new SessionCommand("app.jellyh.music.SLEEP_TIMER", Bundle.EMPTY);
    private static volatile long sleepDeadline;
    private static volatile boolean restoringQueue;
    private static final long CHECKPOINT_MS = 2500;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable expire = this::checkTimer;
    private final Runnable checkpoint = this::checkpoint;
    private MediaSession session;
    private PlaybackFavorites favorites;
    private ExoPlayer player;
    private QueueMemory memory;
    private String revision;
    private boolean closed, playlistChanged;

    static long timerRemaining() { return Math.max(0, sleepDeadline - SystemClock.elapsedRealtime()); }
    static boolean restoringQueue() { return restoringQueue; }

    private void checkTimer() {
        clock.removeCallbacks(expire);
        if (sleepDeadline == 0) return;
        long remaining = timerRemaining();
        if (remaining > 0) clock.postDelayed(expire, remaining);
        else {
            sleepDeadline = 0;
            player.pause();
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        DefaultDataSource.Factory data = new DefaultDataSource.Factory(this,
                new OkHttpDataSource.Factory(Jellyfin.HTTP).setUserAgent("JellyH Music/" + BuildConfig.VERSION_NAME));
        ResolvingDataSource.Factory authenticated = new ResolvingDataSource.Factory(data, spec -> {
            Uri uri = spec.uri;
            if ("file".equals(uri.getScheme()) || "content".equals(uri.getScheme())) return spec;
            Jellyfin api = Jellyfin.restore(this);
            if (api == null) throw new IOException("Session Jellyfin indisponible.");
            HttpUrl base = HttpUrl.parse(api.base), stream = HttpUrl.parse(uri.toString());
            if (base == null || stream == null || !base.host().equals(stream.host()) || base.port() != stream.port()
                    || !base.scheme().equals(stream.scheme()) || !stream.encodedPath().startsWith(base.encodedPath().replaceFirst("/$", "") + "/Audio/"))
                throw new IOException("Adresse de lecture non autorisée.");
            return spec.withAdditionalHeaders(Collections.singletonMap("Authorization", api.authorization()));
        });
        player = new ExoPlayer.Builder(this).setMediaSourceFactory(new DefaultMediaSourceFactory(authenticated))
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
                .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build();
        restoreQueue();
        player.addListener(new Player.Listener() {
            @Override public void onIsPlayingChanged(boolean playing) { if (playing) checkTimer(); }
            @Override public void onTimelineChanged(Timeline timeline, int reason) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) playlistChanged = true;
            }
            @Override public void onEvents(Player p, Player.Events events) {
                if (favorites != null && (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) || events.contains(Player.EVENT_TIMELINE_CHANGED)))
                    favorites.refresh(false);
                boolean queueChanged = playlistChanged || events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED);
                playlistChanged = false;
                if (queueChanged || events.contains(Player.EVENT_POSITION_DISCONTINUITY) || events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)
                        || events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) || events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)
                        || events.contains(Player.EVENT_IS_PLAYING_CHANGED) || events.contains(Player.EVENT_REPEAT_MODE_CHANGED)) {
                    saveQueue(queueChanged);
                    scheduleCheckpoint();
                }
            }
        });
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MusicActivity.class).setAction("app.jellyh.music.PLAYER"),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        session = new MediaSession.Builder(this, player).setSessionActivity(open)
                .setCallback(new MediaSession.Callback() {
                    @Override public MediaSession.ConnectionResult onConnect(MediaSession s, MediaSession.ControllerInfo c) {
                        boolean app = c.getUid() == android.os.Process.myUid();
                        boolean notification = s.isMediaNotificationController(c);
                        if (!app && !notification && !c.isTrusted())
                            return MediaSession.ConnectionResult.reject();
                        if (app || notification) {
                            var commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                                    .add(PlaybackFavorites.ADD).add(PlaybackFavorites.REMOVE);
                            if (app) commands.add(SLEEP_TIMER).add(PlaybackFavorites.REFRESH);
                            return new MediaSession.ConnectionResult.AcceptedResultBuilder(s)
                                    .setAvailableSessionCommands(commands.build()).build();
                        }
                        return MediaSession.Callback.super.onConnect(s, c);
                    }
                    @Override public ListenableFuture<SessionResult> onCustomCommand(MediaSession s, MediaSession.ControllerInfo c,
                            SessionCommand command, Bundle args) {
                        boolean app = c.getUid() == android.os.Process.myUid();
                        if ((app || s.isMediaNotificationController(c)) && (PlaybackFavorites.ADD.equals(command) || PlaybackFavorites.REMOVE.equals(command)))
                            return favorites.set(PlaybackFavorites.ADD.equals(command), args.getString(PlaybackFavorites.TRACK));
                        if (app && PlaybackFavorites.REFRESH.equals(command)) {
                            favorites.refresh(true);
                            return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                        }
                        if (c.getUid() != android.os.Process.myUid() || !SLEEP_TIMER.equals(command))
                            return MediaSession.Callback.super.onCustomCommand(s, c, command, args);
                        int minutes = args.getInt("minutes", -1);
                        if (minutes < 0 || minutes > 180) return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE));
                        sleepDeadline = minutes == 0 ? 0 : SystemClock.elapsedRealtime() + minutes * 60_000L;
                        checkTimer();
                        return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                    }
                }).build();
        favorites = new PlaybackFavorites(this, session);
    }

    @Override public MediaSession onGetSession(MediaSession.ControllerInfo info) { return session; }

    private void restoreQueue() {
        Jellyfin api = Jellyfin.restore(this);
        restoringQueue = api != null;
        if (api == null) return;
        Downloads downloads = new Downloads(this, api);
        QueueMemory store = new QueueMemory(this, downloads);
        memory = store;
        QueueMemory.DISK.execute(() -> {
            QueueMemory.Saved saved = store.read(api, downloads);
            clock.post(() -> {
                if (closed) return;
                restoringQueue = false;
                // A manual selection made while restoring takes precedence.
                if (saved == null || memory != store || player.getMediaItemCount() > 0) return;
                Jellyfin current = Jellyfin.restore(this);
                if (current == null || !current.token.equals(api.token)) return;
                player.setMediaItems(saved.media, saved.cursor.index, saved.cursor.positionMs);
                player.setRepeatMode(saved.cursor.repeatMode);
                if (saved.shuffle != null) {
                    player.setShuffleOrder(new ShuffleOrder.DefaultShuffleOrder(saved.shuffle, ThreadLocalRandom.current().nextLong()));
                    player.setShuffleModeEnabled(true);
                }
            });
        });
    }

    private void scheduleCheckpoint() {
        clock.removeCallbacks(checkpoint);
        if (player.isPlaying()) clock.postDelayed(checkpoint, CHECKPOINT_MS);
    }

    private void checkpoint() { saveQueue(false); scheduleCheckpoint(); }

    private void saveQueue(boolean queueChanged) {
        if (closed) return;
        int size = player.getMediaItemCount();
        if (size == 0) {
            if (!restoringQueue && memory != null && revision != null) { memory.clear(); revision = null; }
            return;
        }
        Timeline timeline = player.getCurrentTimeline();
        boolean random = player.getShuffleModeEnabled();
        int index = player.getCurrentMediaItemIndex();
        long position = player.getContentPosition();
        if (player.getPlaybackState() == Player.STATE_ENDED) { index = timeline.getFirstWindowIndex(random); position = 0; }
        QueueMemory.Cursor cursor = new QueueMemory.Cursor(index, position, player.getRepeatMode());
        if (queueChanged || revision == null) {
            Jellyfin api = Jellyfin.restore(this);
            if (api == null) return;
            Downloads downloads = new Downloads(this, api);
            if (memory == null || !memory.account.equals(downloads.account)) {
                memory = new QueueMemory(this, downloads); revision = null;
            }
            ArrayList<PlaybackTrack> tracks = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                PlaybackTrack track = PlaybackTrack.from(player.getMediaItemAt(i));
                if (track == null) return;
                tracks.add(track);
            }
            int[] shuffle = null;
            if (random) {
                shuffle = new int[size];
                int next = timeline.getFirstWindowIndex(true);
                for (int i = 0; i < size; i++) {
                    if (next == C.INDEX_UNSET) { shuffle = null; break; }
                    shuffle[i] = next;
                    next = timeline.getNextWindowIndex(next, Player.REPEAT_MODE_OFF, true);
                }
            }
            revision = memory.save(tracks, shuffle, cursor);
        } else if (memory != null) memory.saveCursor(revision, cursor);
    }

    @Override public void onDestroy() {
        if (player != null && !restoringQueue) saveQueue(false);
        closed = true; restoringQueue = false;
        clock.removeCallbacks(checkpoint);
        clock.removeCallbacks(expire);
        sleepDeadline = 0;
        if (favorites != null) favorites.close();
        if (session != null) session.release();
        if (player != null) player.release();
        super.onDestroy();
    }
}
