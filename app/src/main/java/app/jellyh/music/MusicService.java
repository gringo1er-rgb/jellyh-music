package app.jellyh.music;

import android.app.PendingIntent;
import android.content.Intent;
import android.net.Uri;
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
import okhttp3.HttpUrl;

import java.io.IOException;
import java.util.Collections;

@OptIn(markerClass = UnstableApi.class)
public final class MusicService extends MediaSessionService {
    private MediaSession session;
    private ExoPlayer player;

    @Override public void onCreate() {
        super.onCreate();
        DefaultDataSource.Factory data = new DefaultDataSource.Factory(this,
                new OkHttpDataSource.Factory(Jellyfin.HTTP).setUserAgent("JellyH Music/" + BuildConfig.VERSION_NAME));
        ResolvingDataSource.Factory authenticated = new ResolvingDataSource.Factory(data, spec -> {
            Uri uri = spec.uri;
            if ("file".equals(uri.getScheme())) return spec;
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
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MusicActivity.class).setAction("app.jellyh.music.PLAYER"),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        session = new MediaSession.Builder(this, player).setSessionActivity(open)
                .setCallback(new MediaSession.Callback() {
                    @Override public MediaSession.ConnectionResult onConnect(MediaSession s, MediaSession.ControllerInfo c) {
                        if (c.getUid() != android.os.Process.myUid() && !s.isMediaNotificationController(c) && !c.isTrusted())
                            return MediaSession.ConnectionResult.reject();
                        return MediaSession.Callback.super.onConnect(s, c);
                    }
                }).build();
    }

    @Override public MediaSession onGetSession(MediaSession.ControllerInfo info) { return session; }

    @Override public void onDestroy() {
        if (session != null) session.release();
        if (player != null) player.release();
        super.onDestroy();
    }
}
