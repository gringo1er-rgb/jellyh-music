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
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.ResolvingDataSource;
import androidx.media3.datasource.okhttp.OkHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionResult;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import okhttp3.HttpUrl;

import java.io.IOException;
import java.util.Collections;

@OptIn(markerClass = UnstableApi.class)
public final class MusicService extends MediaSessionService {
    static final SessionCommand SLEEP_TIMER = new SessionCommand("app.jellyh.music.SLEEP_TIMER", Bundle.EMPTY);
    private static volatile long sleepDeadline;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable expire = this::checkTimer;
    private MediaSession session;
    private ExoPlayer player;

    static long timerRemaining() { return Math.max(0, sleepDeadline - SystemClock.elapsedRealtime()); }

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
        player.addListener(new androidx.media3.common.Player.Listener() {
            @Override public void onIsPlayingChanged(boolean playing) { if (playing) checkTimer(); }
        });
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MusicActivity.class).setAction("app.jellyh.music.PLAYER"),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        session = new MediaSession.Builder(this, player).setSessionActivity(open)
                .setCallback(new MediaSession.Callback() {
                    @Override public MediaSession.ConnectionResult onConnect(MediaSession s, MediaSession.ControllerInfo c) {
                        if (c.getUid() != android.os.Process.myUid() && !s.isMediaNotificationController(c) && !c.isTrusted())
                            return MediaSession.ConnectionResult.reject();
                        if (c.getUid() == android.os.Process.myUid())
                            return new MediaSession.ConnectionResult.AcceptedResultBuilder(s)
                                    .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                                            .add(SLEEP_TIMER).build()).build();
                        return MediaSession.Callback.super.onConnect(s, c);
                    }
                    @Override public ListenableFuture<SessionResult> onCustomCommand(MediaSession s, MediaSession.ControllerInfo c,
                            SessionCommand command, Bundle args) {
                        if (c.getUid() != android.os.Process.myUid() || !SLEEP_TIMER.equals(command))
                            return MediaSession.Callback.super.onCustomCommand(s, c, command, args);
                        int minutes = args.getInt("minutes", -1);
                        if (minutes < 0 || minutes > 180) return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_ERROR_BAD_VALUE));
                        sleepDeadline = minutes == 0 ? 0 : SystemClock.elapsedRealtime() + minutes * 60_000L;
                        checkTimer();
                        return Futures.immediateFuture(new SessionResult(SessionResult.RESULT_SUCCESS));
                    }
                }).build();
    }

    @Override public MediaSession onGetSession(MediaSession.ControllerInfo info) { return session; }

    @Override public void onDestroy() {
        clock.removeCallbacks(expire);
        sleepDeadline = 0;
        if (session != null) session.release();
        if (player != null) player.release();
        super.onDestroy();
    }
}
