package app.jellyh.music;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

@OptIn(markerClass = UnstableApi.class)
public final class MusicActivity extends Activity {
    private static final int BG = 0xff11131c, SURFACE = 0xff1a1d2b, RAISED = 0xff23273a, BORDER = 0xff32374d;
    private static final int TEXT = 0xfff6f2ff, DIM = 0xffb6b5cc, ACCENT = 0xffc6b4ff, INK = 0xff241a45;
    private static final int PAGE = 42;
    private static final String[] TILES = {"Albums", "Artistes", "Titres", "Playlists", "Favoris", "Récents"};
    private static final String[] TILE_FILTERS = {"MusicAlbum", "MusicArtist", "Audio", "Playlist", "favorites", "recent"};
    private static final int DEFAULT_TILE = 2;
    private static final int PICK_FOLDER = 301;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService work = Executors.newFixedThreadPool(3);
    private final ExecutorService images = Executors.newFixedThreadPool(3);
    private final ExecutorService saves = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> artCache = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    private final Set<String> downloading = new HashSet<>();
    private final Set<String> deleting = new HashSet<>();
    private final Set<String> deleted = new HashSet<>();
    private final HashMap<String, Boolean> downloadRights = new HashMap<>();
    private final Set<String> rightChecks = new HashSet<>();
    private final ArrayList<Screen> history = new ArrayList<>();
    private Jellyfin api;
    private Downloads downloads;
    private LinearLayout root, body, results, miniSlot;
    private ScrollView scroll;
    private TextView toggle, time, timerButton;
    private TextView homePlay;
    private TextView playerHeart;
    private TextView playerDownload;
    private SeekBar seek;
    private boolean seeking, showPlayerOnStart;
    private Screen view;
    private ListenableFuture<MediaController> future;
    private MediaController player;
    private MediaItem miniItem;
    private Runnable searchTask;
    private String pickerAccount;
    private boolean rightsKnown, rightsPending;
    private long playbackRequest;
    private boolean homePlayPending;
    private Runnable pendingPlay;
    private final ArrayList<TextView> lyricRows = new ArrayList<>();
    private int lyricIndex = -1;

    private static final class Screen {
        final String kind; final Jellyfin.Item item;
        String filter = "MusicAlbum", term = "";
        ListOrder order;
        List<Jellyfin.Item> shuffled;
        final ArrayList<Jellyfin.Item> entries = new ArrayList<>();
        int offset, scrollY, generation;
        boolean loading, loaded, more;
        String error;
        final ArrayList<Jellyfin.Lyric> lyricLines = new ArrayList<>();
        boolean lyricsLoading, lyricsTimed;
        boolean lyricsAttempted;
        String lyricsError;
        Screen(String kind) { this(kind, null); }
        Screen(String kind, Jellyfin.Item item) { this.kind = kind; this.item = item; }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        pickerAccount = state == null ? null : state.getString("pickerAccount");
        showPlayerOnStart = "app.jellyh.music.PLAYER".equals(getIntent().getAction());
        api = Jellyfin.restore(this);
        if (api == null) renderLogin();
        else {
            downloads = new Downloads(this, api);
            view = libraryHome(); render();
        }
        SessionToken token = new SessionToken(this, new ComponentName(this, MusicService.class));
        future = new MediaController.Builder(this, token).setListener(new MediaController.Listener() {
            @Override public void onExtrasChanged(MediaController controller, Bundle extras) { syncHeart(); }
        }).buildAsync();
        future.addListener(() -> {
            if (isDestroyed()) return;
            try {
                player = future.get(); player.addListener(listener);
                if (view != null) {
                    if (showPlayerOnStart && player.getMediaItemCount() > 0) open(new Screen("player"));
                    else updateMini(true);
                }
            } catch (Exception e) { toast("Le service audio est indisponible."); }
        }, main::post);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if ("app.jellyh.music.PLAYER".equals(intent.getAction()) && view != null && !"player".equals(view.kind)) open(new Screen("player"));
    }

    private final Player.Listener listener = new Player.Listener() {
        @Override public void onEvents(Player p, Player.Events events) {
            if (view == null) return;
            boolean changed = events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) || events.contains(Player.EVENT_TIMELINE_CHANGED);
            boolean orderChanged = events.contains(Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED) || events.contains(Player.EVENT_REPEAT_MODE_CHANGED);
            if ((changed || orderChanged) && (view.kind.equals("player") || view.kind.equals("queue"))) render();
            else if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) && view.kind.equals("lyrics")) { open(new Screen("lyrics", current())); return; }
            else { updateMini(changed); syncPlayback(); }
        }
        @Override public void onPlayerError(PlaybackException error) { toast("Lecture impossible. Vérifiez le réseau ou le format du morceau."); }
    };

    private final Runnable ticker = new Runnable() {
        @Override public void run() { syncPlayback(); main.postDelayed(this, view != null && view.kind.equals("lyrics") ? 300 : 1500); }
    };
    @Override protected void onStart() { super.onStart(); main.post(ticker); }
    @Override protected void onResume() { super.onResume(); refreshRights(); }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putString("pickerAccount", pickerAccount);
    }
    @Override protected void onStop() { main.removeCallbacks(ticker); super.onStop(); }
    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (future != null) MediaController.releaseFuture(future);
        work.shutdownNow(); images.shutdownNow(); saves.shutdown();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (view == null || history.isEmpty()) { moveTaskToBack(true); return; }
        view = history.remove(history.size() - 1); render();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout column() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); return v; }
    private LinearLayout row() { LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.HORIZONTAL); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
    private void pad(View v, int a, int b, int c, int d) { v.setPadding(dp(a), dp(b), dp(c), dp(d)); }
    private void gap(LinearLayout parent, int size) { View v = new View(this); parent.addView(v, MATCH_PARENT, dp(size)); }
    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable bg = new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(radius));
        if (stroke != 0) bg.setStroke(dp(1), stroke); return bg;
    }
    private void background(View v, int color, int radius, int stroke) { v.setBackground(shape(color, radius, stroke)); }
    private void action(View v, int bg, int radius, int stroke, Runnable run) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33c6b4ff), shape(bg, radius, stroke), shape(Color.WHITE, radius, 0)));
        v.setOnClickListener(w -> run.run()); v.setFocusable(true);
    }
    private TextView label(CharSequence text, int sp, int color, boolean bold) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(sp); v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return v;
    }
    private TextView single(CharSequence text, int sp, int color, boolean bold) {
        TextView v = label(text, sp, color, bold); v.setSingleLine(true); v.setEllipsize(TextUtils.TruncateAt.END); return v;
    }
    private TextView button(String text, String description, boolean filled, Runnable run) {
        TextView v = single(text, 14, filled ? INK : TEXT, true); v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48)); pad(v, 12, 0, 12, 0);
        if (description != null) v.setContentDescription(description);
        action(v, filled ? ACCENT : RAISED, 16, filled ? 0 : BORDER, run); return v;
    }
    private TextView smallButton(String text, String desc, Runnable run) {
        TextView v = button(text, desc, false, run); v.setTextSize(20); pad(v, 0, 0, 0, 0); return v;
    }
    private void full(LinearLayout target, View child) { target.addView(child, MATCH_PARENT, WRAP_CONTENT); }
    private void inline(LinearLayout target, View child, float weight, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP_CONTENT, weight); lp.leftMargin = dp(margin); target.addView(child, lp);
    }
    private void fixed(LinearLayout target, View child, int width, int height, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(width), dp(height)); lp.leftMargin = dp(margin); target.addView(child, lp);
    }
    private void startRoot() {
        miniSlot = null; miniItem = null; toggle = null; seek = null; time = null; timerButton = null;
        homePlay = null; playerHeart = null; seeking = false;
        playerDownload = null;
        root = column(); root.setBackgroundColor(BG); root.setFocusableInTouchMode(true);
        setContentView(root);
    }
    private void scrollBody() {
        scroll = new ScrollView(this); scroll.setFillViewport(false); scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        body = column(); pad(body, 19, 12, 19, 20);
        scroll.addView(body, MATCH_PARENT, WRAP_CONTENT);
        root.addView(scroll, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
    }
    private void overline(LinearLayout parent, String text) {
        TextView t = label(text, 11, ACCENT, true); t.setLetterSpacing(0.17f); full(parent, t);
    }
    private void heading(LinearLayout parent, String title, String subtitle) {
        full(parent, label(title, 32, TEXT, true));
        if (!subtitle.isEmpty()) { gap(parent, 5); full(parent, label(subtitle, 14, DIM, false)); }
        gap(parent, 14);
    }
    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }
    private void hideKeyboard() {
        View f = getCurrentFocus();
        if (f != null) getSystemService(InputMethodManager.class).hideSoftInputFromWindow(f.getWindowToken(), 0);
    }
    private void navigate(Screen next) { hideKeyboard(); history.clear(); view = next; render(); }
    private int startupTile() {
        int tile = Jellyfin.prefs(this).getInt("startup-tile", DEFAULT_TILE);
        return tile >= 0 && tile < TILES.length ? tile : DEFAULT_TILE;
    }
    private Screen libraryHome() {
        Screen home = new Screen("library"); home.filter = TILE_FILTERS[startupTile()]; return home;
    }
    private TextView versionBadge() {
        TextView version = single("v" + BuildConfig.VERSION_NAME, 10, DIM, false);
        version.setContentDescription("version " + BuildConfig.VERSION_NAME);
        return version;
    }
    private void open(Screen next) {
        hideKeyboard(); if (view != null) { view.scrollY = scroll == null ? 0 : scroll.getScrollY(); history.add(view); }
        view = next; render();
        if (next.kind.equals("player") && player != null) player.sendCustomCommand(PlaybackFavorites.REFRESH, Bundle.EMPTY);
    }
    private EditText field(String hint, int input) {
        EditText v = new EditText(this); v.setTextColor(TEXT); v.setHintTextColor(DIM); v.setTextSize(15);
        v.setHint(hint); v.setInputType(input); v.setSingleLine(true); v.setMinHeight(dp(51));
        pad(v, 15, 5, 15, 5); background(v, SURFACE, 13, BORDER); return v;
    }
    private ImageView logo(int width) {
        ImageView logo = new ImageView(this); logo.setImageResource(R.drawable.jellyh_brand); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setLayoutParams(new LinearLayout.LayoutParams(dp(width), dp(width))); return logo;
    }

    private void renderLogin() {
        view = null; startRoot(); scrollBody();
        gap(body, 25); body.addView(logo(84)); gap(body, 17);
        LinearLayout signature = row();
        TextView platform = single("JELLYH  /  ANDROID", 11, ACCENT, true);
        platform.setLetterSpacing(0.17f); signature.addView(platform); TextView version = versionBadge(); pad(version, 8, 0, 0, 0);
        signature.addView(version); full(body, signature); gap(body, 7);
        heading(body, "JellyH Music", "Votre bibliothèque Jellyfin, rien que la musique."); gap(body, 16);
        overline(body, "CONNEXION AU SERVEUR"); gap(body, 10);
        EditText server = field("Adresse du serveur", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        server.setText(Jellyfin.prefs(this).getString("base", "")); full(body, server); gap(body, 8);
        EditText username = field("Nom d’utilisateur", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        full(body, username); gap(body, 8);
        EditText pw = field("Mot de passe", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        full(body, pw); gap(body, 12);
        TextView message = label("Sur Internet, utilisez l’adresse HTTPS de votre serveur.", 13, DIM, false);
        final TextView[] control = new TextView[1];
        control[0] = button("Se connecter", null, true, () -> {
            hideKeyboard(); control[0].setEnabled(false); control[0].setText("Connexion…"); message.setText("Connexion à Jellyfin…");
            String address = server.getText().toString(), name = username.getText().toString(), password = pw.getText().toString();
            async(work, () -> Jellyfin.login(this, address, name, password), a -> {
                pw.setText(""); api = a; downloads = new Downloads(this, api); rightsKnown = false; rightsPending = false;
                navigate(libraryHome()); refreshRights();
            }, err -> { message.setText(errorText(err)); control[0].setEnabled(true); control[0].setText("Se connecter"); });
        });
        full(body, control[0]); gap(body, 13); full(body, message);
    }

    private void toolbar(Screen s) {
        LinearLayout bar = row(); pad(bar, 16, 5, 16, 4);
        if (!history.isEmpty()) { fixed(bar, smallButton("‹", "Retour", this::onBackPressed), 45, 45, 0); }
        else bar.addView(logo(40));
        TextView brand = single("JELLYH MUSIC", 13, TEXT, true); brand.setLetterSpacing(0.15f);
        LinearLayout lockup = column(); full(lockup, brand); full(lockup, versionBadge());
        inline(bar, lockup, 1, 10);
        timerButton = smallButton("◷", "Minuterie", this::timerDialog);
        fixed(bar, timerButton, 49, 45, 6);
        syncTimer();
        if (!s.kind.equals("settings")) fixed(bar, smallButton("⚙", "Réglages", () -> {
            open(new Screen("settings")); refreshRights();
        }), 45, 45, 7);
        full(root, bar);
    }

    private void bottom(Screen s) {
        miniSlot = column(); full(root, miniSlot);
        if (s.kind.equals("player") || s.kind.equals("queue") || s.kind.equals("lyrics")) return;
        LinearLayout bar = row(); pad(bar, 12, 4, 12, 7); bar.setBackgroundColor(SURFACE);
        nav(bar, "▤", "Bibliothèque", "library", s.kind.equals("library") || s.kind.equals("detail"));
        nav(bar, "⌕", "Recherche", "search", s.kind.equals("search"));
        nav(bar, "↓", "Hors ligne", "offline", s.kind.equals("offline")); full(root, bar);
    }
    private void nav(LinearLayout bar, String icon, String name, String id, boolean selected) {
        LinearLayout tab = column(); tab.setGravity(Gravity.CENTER); pad(tab, 3, 5, 3, 5); tab.setMinimumHeight(dp(49));
        TextView glyph = label(icon, 19, selected ? ACCENT : DIM, true); glyph.setGravity(Gravity.CENTER); tab.addView(glyph);
        TextView title = label(name, 12, selected ? ACCENT : DIM, selected); title.setGravity(Gravity.CENTER); tab.addView(title);
        tab.setContentDescription(name); tab.setSelected(selected);
        action(tab, selected ? RAISED : SURFACE, 14, 0, () -> navigate(id.equals("library") ? libraryHome() : new Screen(id))); inline(bar, tab, 1, 3);
    }

    private void render() {
        if (view == null) return;
        Screen s = view; startRoot(); toolbar(s); scrollBody();
        switch (s.kind) {
            case "settings": settings(); break;
            case "player": playerScreen(); break;
            case "queue": queueScreen(); break;
            case "lyrics": lyricsScreen(s); break;
            case "search": searchScreen(s); break;
            case "offline": offlineScreen(s); break;
            case "detail": detailScreen(s); break;
            default: libraryScreen(s);
        }
        bottom(s); updateMini(true);
        ScrollView sc = scroll;
        if (s.scrollY > 0) sc.post(() -> sc.scrollTo(0, s.scrollY));
    }

    private void libraryScreen(Screen s) {
        overline(body, "VOTRE COLLECTION"); gap(body, 5);
        LinearLayout titleRow = row();
        inline(titleRow, label("Bibliothèque", 26, TEXT, true), 1, 0);
        homePlay = button("▶  Lire les titres", "Lire les titres", true, this::playFromHome);
        syncHomePlay();
        LinearLayout.LayoutParams playSize = new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
        playSize.leftMargin = dp(8); titleRow.addView(homePlay, playSize);
        full(body, titleRow); gap(body, 10);
        LinearLayout tabs = row();
        for (int i = 0; i < TILES.length; i++) {
            String f = TILE_FILTERS[i]; TextView v = button(TILES[i], null, s.filter.equals(f), () -> {
                if (!s.filter.equals(f)) { s.filter = f; s.order = null; reset(s); s.scrollY = 0; render(); }
            });
            inline(tabs, v, 1, i % 3 == 0 ? 0 : 7);
            if (i == 2) { full(body, tabs); gap(body, 6); tabs = row(); }
        }
        full(body, tabs); gap(body, 9); sortControls(s); attachResults(s);
    }
    private void searchScreen(Screen s) {
        overline(body, "TROUVER UN MORCEAU"); gap(body, 5); heading(body, "Recherche", "Rechercher un titre, un album ou un artiste.");
        EditText input = field("Rechercher dans la musique", InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); input.setText(s.term);
        full(body, input); gap(body, 8);
        sortControls(s); attachResults(s);
        input.setOnEditorActionListener((v, id, event) -> { hideKeyboard(); return true; });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence v, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence v, int start, int before, int count) {
                if (searchTask != null) main.removeCallbacks(searchTask);
                s.term = v.toString().trim(); reset(s); renderResults(s);
                searchTask = () -> { if (view == s && !s.term.isEmpty()) load(s); }; main.postDelayed(searchTask, 320);
            }
            @Override public void afterTextChanged(Editable e) {}
        });
    }
    private void offlineScreen(Screen s) {
        overline(body, "SUR CET APPAREIL"); gap(body, 5); heading(body, "Téléchargements", "À écouter sans connexion au serveur.");
        sortControls(s); results = column(); full(body, results); loadOffline(s);
    }
    private void loadOffline(Screen s) {
        Downloads store = downloads; int generation = ++s.generation; ListOrder order = order(s);
        s.loading = true; renderResults(s);
        async(work, () -> { List<Jellyfin.Item> entries = store.all(); order.sort(entries); return entries; }, entries -> {
            if (downloads != store || generation != s.generation) return;
            s.entries.clear(); s.entries.addAll(entries); s.loading = false; s.loaded = true;
            if (view == s) renderResults(s);
        }, e -> { if (generation == s.generation) { s.loading = false; if (view == s) { renderResults(s); toast(errorText(e)); } } });
    }
    private void detailScreen(Screen s) {
        Jellyfin.Item item = s.item;
        LinearLayout hero = row(); FrameLayout cover = artwork(item, 108);
        fixed(hero, cover, 105, 105, 0);
        LinearLayout copy = column();
        overline(copy, item.type.equals("Playlist") ? "PLAYLIST" : item.type.equals("MusicArtist") ? "ARTISTE" : "ALBUM");
        TextView title = label(item.title, 24, TEXT, true); title.setMaxLines(3); title.setEllipsize(TextUtils.TruncateAt.END); full(copy, title);
        if (!item.artist.isEmpty()) full(copy, label(item.artist, 14, DIM, false));
        if (item.year > 0) full(copy, label(Integer.toString(item.year), 13, DIM, false));
        inline(hero, copy, 1, 14); full(body, hero); gap(body, 14);
        if (!item.type.equals("MusicArtist")) {
            LinearLayout actions = row();
            inline(actions, button(item.type.equals("Playlist") ? "Lire la playlist" : "Lire l’album", null, true, () -> playAll(s, false)), 1, 0);
            inline(actions, button("Aléatoire", null, false, () -> playAll(s, true)), 0.70f, 7);
            full(body, actions); gap(body, 5);
            if (api.downloadsAllowed) {
                full(body, button(item.type.equals("Playlist") ? "Télécharger la playlist" : "Télécharger l’album", null, false,
                        () -> allTracks(s, tracks -> saveTracks(tracks, s)))); gap(body, 9);
            }
        }
        sortControls(s); attachResults(s);
    }

    private ListOrder savedLibraryOrder(String filter) {
        var prefs = Jellyfin.prefs(this);
        ListOrder fallback = filter.equals("recent") ? ListOrder.RECENT : ListOrder.NAME;
        try {
            return new ListOrder(ListOrder.Key.valueOf(prefs.getString("sort-key:" + filter, fallback.key.name())),
                    prefs.getBoolean("sort-descending:" + filter, fallback.descending), prefs.getLong("sort-seed:" + filter, 0));
        } catch (IllegalArgumentException ex) { return fallback; }
    }

    private ListOrder order(Screen s) {
        if (s.order != null) return s.order;
        if (s.kind.equals("library")) s.order = savedLibraryOrder(s.filter);
        else if (s.kind.equals("detail") && !s.item.type.equals("MusicArtist")) s.order = ListOrder.ORIGINAL;
        else s.order = ListOrder.NAME;
        return s.order;
    }

    private void sortControls(Screen s) {
        ListOrder current = order(s);
        LinearLayout filters = row();
        ListOrder.Key[] keys = {ListOrder.Key.NAME, ListOrder.Key.DATE, ListOrder.Key.ARTIST, ListOrder.Key.RANDOM};
        for (ListOrder.Key key : keys) {
            boolean active = key == current.key;
            String text = current.buttonLabel(key);
            TextView control = button(text, null, false, () -> {
                hideKeyboard();
                s.order = order(s).choose(key);
                if (s.kind.equals("library")) Jellyfin.prefs(this).edit()
                        .putString("sort-key:" + s.filter, s.order.key.name())
                        .putBoolean("sort-descending:" + s.filter, s.order.descending)
                        .putLong("sort-seed:" + s.filter, s.order.seed).apply();
                reset(s); s.scrollY = 0; render();
            });
            control.setSelected(active);
            pad(control, 3, 0, 3, 0);
            if (active) control.setTextColor(ACCENT);
            inline(filters, control, 1, key == ListOrder.Key.NAME ? 0 : 7);
        }
        full(body, filters); gap(body, 9);
    }

    private void attachResults(Screen s) {
        results = column(); full(body, results); renderResults(s);
        if (!s.loaded && !s.loading && !(s.kind.equals("search") && s.term.isEmpty())) load(s);
    }
    private void reset(Screen s) { s.generation++; s.loading = false; s.loaded = false; s.more = false; s.error = null; s.entries.clear(); s.shuffled = null; s.offset = 0; }
    private Jellyfin.Page fetch(Jellyfin server, Screen s, int start, int limit, String term, String filter, ListOrder order) throws Exception {
        switch (s.kind) {
            case "detail":
                if (s.item.type.equals("Playlist")) return order.key == ListOrder.Key.ORIGINAL
                        ? server.playlist(s.item.id, start, limit) : server.sortedPlaylist(s.item.id, order);
                if (s.item.type.equals("MusicArtist")) return server.items("MusicAlbum", "", "", s.item.id, false, order, start, limit);
                return server.items("Audio", "", s.item.id, "", false, order, start, limit);
            case "search": return server.items("MusicAlbum,MusicArtist,Audio", term, "", "", false, order, start, limit);
            default:
                String type = filter.equals("favorites") ? "MusicAlbum,MusicArtist,Audio" : filter.equals("recent") ? "MusicAlbum" : filter;
                return server.items(type, "", "", "", filter.equals("favorites"), order, start, limit);
        }
    }
    private void load(Screen s) {
        if (s.loading || api == null) return;
        if (s.shuffled != null) { appendShuffledPage(s); renderResults(s); return; }
        int generation = s.generation, start = s.offset;
        String filter = s.filter, term = s.term; ListOrder order = order(s);
        Jellyfin server = api; s.loading = true; s.error = null; renderResults(s);
        async(work, () -> fetch(server, s, start, PAGE, term, filter, order), page -> {
            if (generation != s.generation) return;
            s.loading = false; s.loaded = true;
            if (order.key == ListOrder.Key.RANDOM) {
                s.shuffled = page.items;
                appendShuffledPage(s);
            } else {
                s.more = page.more; s.offset = page.next;
                for (Jellyfin.Item item : page.items) if (!deleted.contains(item.id)) s.entries.add(item);
            }
            if (view == s) renderResults(s);
        }, error -> {
            if (generation != s.generation) return;
            s.loading = false; s.loaded = true; s.error = errorText(error);
            if (view == s) renderResults(s);
        });
    }
    private void appendShuffledPage(Screen s) {
        int end = Math.min(s.shuffled.size(), s.offset + PAGE);
        for (int i = s.offset; i < end; i++) {
            Jellyfin.Item item = s.shuffled.get(i);
            if (!deleted.contains(item.id)) s.entries.add(item);
        }
        s.offset = end;
        s.more = end < s.shuffled.size();
    }

    private void renderResults(Screen s) {
        if (view != s || results == null) return;
        results.removeAllViews();
        boolean grid = (s.kind.equals("library") && (s.filter.equals("MusicAlbum") || s.filter.equals("recent"))) ||
                (s.kind.equals("detail") && s.item.type.equals("MusicArtist"));
        if (grid) renderGrid(s);
        else for (Jellyfin.Item item : s.entries) itemRow(results, s, item);
        if (s.loading) info(results, "Chargement…");
        else if (s.error != null) {
            info(results, s.error); gap(results, 6); full(results, button("Réessayer", null, false, () -> load(s)));
        } else if (s.more) {
            gap(results, 5); full(results, button("Voir la suite", null, false, () -> load(s)));
        } else if (s.entries.isEmpty() && (s.loaded || s.kind.equals("search"))) {
            info(results, s.kind.equals("offline") ? "Aucun morceau téléchargé. Utilisez ↓ à côté d’un titre ou téléchargez un album."
                    : s.kind.equals("search") && s.term.isEmpty() ? "Saisissez quelques lettres pour commencer."
                    : "Aucun résultat dans cette vue.");
        }
    }
    private void renderGrid(Screen s) {
        int usable = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density) - 38;
        int columns = Math.max(2, Math.min(5, usable / 155));
        int coverSize = Math.min(248, (usable - (columns - 1) * 9) / columns);
        for (int start = 0; start < s.entries.size(); start += columns) {
            LinearLayout line = row(); line.setGravity(Gravity.TOP);
            for (int j = 0; j < columns; j++) {
                if (start + j >= s.entries.size()) { inline(line, new View(this), 1, j == 0 ? 0 : 9); continue; }
                Jellyfin.Item item = s.entries.get(start + j);
                LinearLayout card = column(); action(card, SURFACE, 17, BORDER, () -> open(new Screen("detail", item)));
                card.setClipToOutline(true);
                FrameLayout img = artwork(item, coverSize); card.addView(img, MATCH_PARENT, dp(coverSize));
                LinearLayout caption = column(); pad(caption, 11, 8, 11, 10);
                full(caption, single(item.title, 15, TEXT, true));
                full(caption, single(item.artist.isEmpty() ? "Album" : item.artist, 12, DIM, false)); full(card, caption);
                inline(line, card, 1, j == 0 ? 0 : 9);
            }
            full(results, line); gap(results, 9);
        }
    }
    private void info(LinearLayout target, String value) {
        TextView text = label(value, 14, DIM, false); pad(text, 14, 13, 14, 13); background(text, SURFACE, 13, BORDER); full(target, text);
    }
    private void itemRow(LinearLayout target, Screen s, Jellyfin.Item item) {
        LinearLayout cell = row(); pad(cell, 6, 6, 7, 6); background(cell, SURFACE, 14, 0);
        LinearLayout link = row(); pad(link, 2, 0, 5, 0);
        action(link, SURFACE, 11, 0, () -> {
            if (!item.audio()) { open(new Screen("detail", item)); return; }
            ArrayList<Jellyfin.Item> tracks = new ArrayList<>();
            for (Jellyfin.Item v : s.shuffled == null ? s.entries : s.shuffled) if (v.audio() && !deleted.contains(v.id)) tracks.add(v);
            int position = tracks.indexOf(item);
            play(tracks, Math.max(0, position), false, s.kind.equals("offline"));
        });
        fixed(link, artwork(item, 46), 46, 46, 0);
        LinearLayout copy = column();
        full(copy, single(item.title, 15, TEXT, true));
        String subtitle = item.artist;
        if (subtitle.isEmpty() && item.type.equals("MusicArtist")) subtitle = "Artiste";
        if (subtitle.isEmpty() && item.type.equals("Playlist")) subtitle = "Playlist";
        if (item.audio() && item.duration > 0) subtitle = (subtitle.isEmpty() ? "" : subtitle + "  ·  ") + duration(item.duration);
        if (!subtitle.isEmpty()) full(copy, single(subtitle, 12, DIM, false));
        inline(link, copy, 1, 10); inline(cell, link, 1, 0);
        if (!s.kind.equals("offline")) {
            TextView star = smallButton(item.starred ? "♥" : "♡", favoriteLabel(item), () -> {});
            action(star, SURFACE, 11, 0, () -> favorite(s, item, star)); star.setTextColor(ACCENT);
            fixed(cell, star, 44, 48, 0);
        }
        boolean local = item.audio() && downloads.has(item.id), busy = downloading.contains(item.id);
        if (item.audio() && (local || busy || (!s.kind.equals("offline") && api.downloadsAllowed && item.canDownload))) {
            TextView save = smallButton(local ? "✓" : busy ? "…" : "↓", downloadLabel(item, local, busy), () -> {
                if (downloads.has(item.id)) askRemove(s, item); else if (!downloading.contains(item.id)) saveTracks(java.util.Collections.singletonList(item), s);
            });
            if (local) save.setTextColor(ACCENT); fixed(cell, save, 46, 48, 3);
        }
        if (!s.kind.equals("offline") && item.audio() && item.canDelete) {
            TextView actions = smallButton("⋮", "Actions pour " + item.title, () -> titleActions(item));
            actions.setEnabled(!deleting.contains(item.id)); fixed(cell, actions, 43, 48, 3);
        }
        full(target, cell); gap(target, 5);
    }

    private void titleActions(Jellyfin.Item item) {
        if (!item.canDelete || deleting.contains(item.id) || deleted.contains(item.id)) return;
        new AlertDialog.Builder(this).setTitle(item.title).setItems(new String[]{"Supprimer du serveur…"}, (d, w) -> confirmDelete(item))
                .setNegativeButton("Annuler", null).show();
    }

    private void confirmDelete(Jellyfin.Item item) {
        String message = "« " + item.title + " » sera supprimé de la bibliothèque Jellyfin et du disque du serveur pour tous les utilisateurs. Cette action est irréversible.";
        if (downloads.has(item.id)) message += " La copie hors ligne sur cet appareil est conservée.";
        new AlertDialog.Builder(this).setTitle("Supprimer définitivement du serveur ?").setMessage(message)
                .setNegativeButton("Annuler", null).setPositiveButton("Supprimer définitivement", (d, w) -> {
                    Jellyfin server = api;
                    if (server == null || deleted.contains(item.id) || !deleting.add(item.id)) return;
                    if (isCatalog(view)) renderResults(view);
                    async(work, () -> { server.deleteAudio(item); return true; }, success -> {
                        if (api != server) return;
                        deleting.remove(item.id); deleted.add(item.id);
                        if (player != null) {
                            for (int i = player.getMediaItemCount() - 1; i >= 0; i--) {
                                if (item.id.equals(player.getMediaItemAt(i).mediaId)) {
                                    player.removeMediaItem(i);
                                }
                            }
                        }
                        for (Screen past : history) if (isCatalog(past)) reset(past);
                        if (isCatalog(view)) { reset(view); if (view.kind.equals("search") && view.term.isEmpty()) renderResults(view); else load(view); }
                        toast("Titre supprimé du serveur.");
                    }, failure -> {
                        if (api != server) return;
                        deleting.remove(item.id); if (isCatalog(view)) renderResults(view);
                        toast(errorText(failure));
                    });
                }).show();
    }

    private boolean isCatalog(Screen s) {
        return s != null && (s.kind.equals("library") || s.kind.equals("detail") || s.kind.equals("search"));
    }
    private String favoriteLabel(Jellyfin.Item item) { return (item.starred ? "Retirer des favoris : " : "Favori : ") + item.title; }
    private String downloadLabel(Jellyfin.Item item, boolean exists, boolean busy) {
        return (exists ? "Supprimer le téléchargement : " : busy ? "Téléchargement : " : "Télécharger : ") + item.title;
    }
    private void favorite(Screen s, Jellyfin.Item item, TextView button) {
        boolean state = !item.starred; Jellyfin server = api; button.setEnabled(false);
        async(work, () -> { server.favorite(item, state); return state; }, result -> {
            item.starred = result; button.setEnabled(true); button.setText(result ? "♥" : "♡"); button.setContentDescription(favoriteLabel(item));
            if (player != null && player.getCurrentMediaItem() != null && item.id.equals(player.getCurrentMediaItem().mediaId))
                player.sendCustomCommand(PlaybackFavorites.REFRESH, Bundle.EMPTY);
            if (view == s && s.filter.equals("favorites") && !result) { s.entries.remove(item); renderResults(s); }
        }, e -> { button.setEnabled(true); toast(errorText(e)); });
    }

    private void allTracks(Screen s, Consumer<List<Jellyfin.Item>> then) {
        if (s.shuffled != null) {
            ArrayList<Jellyfin.Item> tracks = new ArrayList<>(s.shuffled);
            tracks.removeIf(i -> deleted.contains(i.id)); then.accept(tracks); return;
        }
        if (s.loaded && s.error == null && !s.more && !s.loading) { then.accept(new ArrayList<>(s.entries)); return; }
        Jellyfin server = api; ListOrder order = order(s); int generation = s.generation;
        String term = s.term, filter = s.filter; toast("Récupération des titres…");
        async(work, () -> {
            ArrayList<Jellyfin.Item> tracks = new ArrayList<>(); int start = 0;
            for (;;) {
                Jellyfin.Page page = fetch(server, s, start, 100, term, filter, order); tracks.addAll(page.items);
                if (!page.more || page.next <= start) return tracks;
                start = page.next;
            }
        }, items -> { if (api == server && view == s && s.generation == generation) { items.removeIf(i -> deleted.contains(i.id)); then.accept(items); } }, e -> toast(errorText(e)));
    }
    private void playAll(Screen s, boolean random) { allTracks(s, tracks -> play(tracks, 0, random, false)); }

    private void playFromHome() {
        if (player == null || MusicService.restoringQueue()) { homePlayPending = true; return; }
        if (player.getMediaItemCount() > 0) { resumePlayer(); return; }
        loadHomeQueue(api, ++playbackRequest, savedLibraryOrder("Audio"), 0, true);
    }

    private void syncHomePlay() {
        if (homePlay == null) return;
        boolean hasQueue = player != null && player.getMediaItemCount() > 0;
        String label = hasQueue ? "Reprendre la lecture" : "Lire les titres";
        if (!TextUtils.equals(homePlay.getContentDescription(), label)) {
            homePlay.setContentDescription(label);
            homePlay.setText(hasQueue ? "▶  Reprendre" : "▶  Lire les titres");
        }
    }

    private void loadHomeQueue(Jellyfin server, long request, ListOrder order, int start, boolean first) {
        async(work, () -> server.items("Audio", "", "", "", false, order, start, first ? PAGE : 150), page -> {
            if (api != server || playbackRequest != request) return;
            ArrayList<Jellyfin.Item> tracks = new ArrayList<>(page.items);
            tracks.removeIf(item -> deleted.contains(item.id));
            if (first && tracks.isEmpty()) {
                if (page.more && page.next > start) loadHomeQueue(server, request, order, page.next, true);
                else toast("Aucun morceau à lire.");
                return;
            }
            if (first && order.key == ListOrder.Key.RANDOM && tracks.size() > PAGE) {
                play(tracks.subList(0, PAGE), 0, false, false);
                appendHomeTracks(server, playbackRequest, tracks, PAGE);
                return;
            }
            if (first) play(tracks, 0, false, false);
            else if (!tracks.isEmpty()) player.addMediaItems(toMedia(tracks, false));
            if (page.more && page.next > start) loadHomeQueue(server, playbackRequest, order, page.next, false);
        }, error -> {
            if (api == server && playbackRequest == request)
                toast(first ? errorText(error) : "Impossible de charger la suite de la liste de lecture.");
        });
    }
    private void appendHomeTracks(Jellyfin server, long request, List<Jellyfin.Item> tracks, int offset) {
        main.post(() -> {
            if (api != server || playbackRequest != request || isDestroyed()) return;
            int end = Math.min(offset + 150, tracks.size());
            ArrayList<Jellyfin.Item> next = new ArrayList<>(tracks.subList(offset, end));
            next.removeIf(item -> deleted.contains(item.id));
            if (!next.isEmpty()) player.addMediaItems(toMedia(next, false));
            if (end < tracks.size()) appendHomeTracks(server, request, tracks, end);
        });
    }

    private void play(List<Jellyfin.Item> tracks, int position, boolean random, boolean offline) {
        if (tracks.isEmpty()) { toast("Aucun morceau à lire."); return; }
        if (player == null) { toast("Le lecteur démarre. Réessayez dans un instant."); return; }
        // Une sélection explicite pendant la restauration de la file mémorisée doit primer, pas être écrasée.
        if (MusicService.restoringQueue()) {
            ArrayList<Jellyfin.Item> copy = new ArrayList<>(tracks);
            pendingPlay = () -> play(copy, position, random, offline);
            return;
        }
        pendingPlay = null;
        homePlayPending = false;
        playbackRequest++;
        ArrayList<Jellyfin.Item> ordered = new ArrayList<>(tracks);
        if (random) java.util.Collections.shuffle(ordered);
        ArrayList<MediaItem> media = toMedia(ordered, offline);
        if (media.isEmpty()) return;
        player.setShuffleModeEnabled(false); player.setRepeatMode(Player.REPEAT_MODE_OFF);
        player.setMediaItems(media, Math.min(position, media.size() - 1), C.TIME_UNSET);
        player.prepare(); player.play(); updateMini(true);
    }

    private ArrayList<MediaItem> toMedia(List<Jellyfin.Item> tracks, boolean offline) {
        ArrayList<MediaItem> media = new ArrayList<>();
        for (Jellyfin.Item item : tracks) {
            MediaItem entry = new PlaybackTrack(item, offline).media(api, downloads, false);
            if (entry != null) media.add(entry);
        }
        return media;
    }
    private void saveTracks(List<Jellyfin.Item> tracks, Screen from) {
        Jellyfin server = api; Downloads store = downloads;
        if (!server.downloadsAllowed) { toast("Ce compte Jellyfin ne peut pas télécharger de musique."); return; }
        Uri destination = store.target();
        List<Jellyfin.Item> pending = new ArrayList<>();
        int forbidden = 0;
        for (Jellyfin.Item i : tracks) if (i.audio()) {
            if (!canDownloadTrack(i)) { forbidden++; continue; }
            if (!store.has(i.id) && downloading.add(i.id)) pending.add(i);
        }
        if (pending.isEmpty()) { toast(forbidden > 0 ? "Aucun nouveau morceau autorisé au téléchargement." : "Aucun nouveau morceau à télécharger."); return; }
        if (from != null && view == from) renderResults(from);
        toast(pending.size() == 1 ? "Téléchargement du morceau…" : "Téléchargement de " + pending.size() + " morceaux…");
        final int skipped = forbidden;
        saves.submit(() -> {
            int saved = 0; String failure = "";
            boolean permitted = false;
            try {
                permitted = server.currentDownloadRight();
                if (!permitted) failure = "Ce compte Jellyfin ne peut pas télécharger de musique.";
            } catch (Exception e) { failure = errorText(e); }
            for (Jellyfin.Item i : pending) {
                try { if (permitted) { store.save(server, i, destination); saved++; } }
                catch (Exception e) { failure = errorText(e); }
                main.post(() -> {
                    if (isDestroyed()) return;
                    if (api == server) {
                        downloading.remove(i.id);
                        if (view != null && (view.kind.equals("detail") || view.kind.equals("library") || view.kind.equals("search"))) renderResults(view);
                        if (view != null && view.kind.equals("player")) syncPlayerDownload();
                        if (view != null && view.kind.equals("offline")) loadOffline(view);
                    }
                });
                if (permitted) store.saveArt(server, i);
                if (permitted) store.saveLyrics(server, i);
            }
            final String result = failure.isEmpty() ? (saved == 1 ? "Morceau disponible hors ligne." : saved + " morceaux disponibles hors ligne.")
                    : saved + "/" + pending.size() + " enregistré(s). " + failure;
            main.post(() -> { if (!isDestroyed() && api == server) {
                toast(result + (skipped > 0 ? " " + skipped + " non autorisé(s)." : "")); refreshRights();
            } });
        });
    }
    private void askRemove(Screen s, Jellyfin.Item item) {
        new AlertDialog.Builder(this).setTitle("Supprimer le téléchargement ?").setMessage(item.title + " restera disponible sur votre serveur.")
                .setNegativeButton("Annuler", null).setPositiveButton("Supprimer", (d, w) -> {
                    Downloads store = downloads;
                    async(saves, () -> { store.remove(item.id); return true; }, done -> {
                        if (downloads != store || view != s) return;
                        if (s.kind.equals("offline")) loadOffline(s);
                        else if (s.kind.equals("player")) syncPlayerDownload();
                        else renderResults(s);
                    }, e -> toast(errorText(e)));
                }).show();
    }

    private FrameLayout artwork(Jellyfin.Item item, int size) {
        FrameLayout tile = new FrameLayout(this);
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xff303659, 0xff231b40});
        gradient.setCornerRadius(dp(size > 60 ? 16 : 9)); tile.setBackground(gradient); tile.setClipToOutline(true);
        String initial = item == null || item.audio() || item.title.isEmpty() ? "♪" : item.title.substring(0, item.title.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
        TextView placeholder = label(initial, Math.max(18, Math.min(size / 3, 75)), ACCENT, true); placeholder.setGravity(Gravity.CENTER);
        tile.addView(placeholder, MATCH_PARENT, MATCH_PARENT);
        if (item == null || api == null) return tile;
        File file = downloads.art(item.id);
        boolean local = file.isFile();
        if (!local && (item.artId.isEmpty() || (view != null && view.kind.equals("offline")))) return tile;
        ImageView img = new ImageView(this); img.setScaleType(ImageView.ScaleType.CENTER_CROP); tile.addView(img, MATCH_PARENT, MATCH_PARENT);
        Jellyfin server = api;
        int pixels = size <= 60 ? 108 : size <= 170 ? 350 : 640;
        String key = server.serverId + "/" + server.user + "/" + item.artId + "/" + item.artTag + "/" + pixels;
        Bitmap cached = artCache.get(key);
        if (cached != null) img.setImageBitmap(cached);
        else async(images, () -> {
            Bitmap bitmap = local ? BitmapFactory.decodeFile(file.getAbsolutePath()) : Jellyfin.bitmap(server.cover(item.artId, item.artTag, pixels));
            if (bitmap != null) artCache.put(key, bitmap);
            return bitmap;
        }, bitmap -> { if (bitmap != null) img.setImageBitmap(bitmap); }, error -> {});
        return tile;
    }
    private Jellyfin.Item current() {
        PlaybackTrack track = player == null ? null : PlaybackTrack.from(player.getCurrentMediaItem());
        return track == null ? null : track.item;
    }
    private void updateMini(boolean force) {
        if (miniSlot == null || view == null || view.kind.equals("player") || view.kind.equals("queue")) return;
        boolean present = player != null && player.getMediaItemCount() > 0;
        MediaItem current = present ? player.getCurrentMediaItem() : null;
        if (!force && java.util.Objects.equals(current, miniItem) && (!present || miniSlot.getChildCount() != 0)) { syncPlayback(); return; }
        miniSlot.removeAllViews(); miniItem = current; toggle = null;
        if (!present) return;
        Jellyfin.Item item = current();
        LinearLayout bar = row(); pad(bar, 6, 5, 7, 5); background(bar, RAISED, 16, BORDER);
        LinearLayout link = row(); action(link, RAISED, 11, 0, () -> open(new Screen("player")));
        link.setContentDescription("Ouvrir le lecteur"); fixed(link, artwork(item, 47), 47, 47, 0);
        MediaMetadata data = player.getMediaMetadata(); LinearLayout copy = column();
        full(copy, single(data.title == null ? "Lecture" : data.title, 15, TEXT, true));
        if (data.artist != null) full(copy, single(data.artist, 12, DIM, false));
        inline(link, copy, 1, 10); inline(bar, link, 1, 0);
        toggle = smallButton("▶", "Lecture", this::toggle); fixed(bar, toggle, 49, 48, 4);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT); lp.setMargins(dp(10), 0, dp(10), dp(6));
        miniSlot.addView(bar, lp); syncPlayback();
    }
    private void playerScreen() {
        heading(body, "Lecture en cours", "");
        if (player == null || player.getMediaItemCount() == 0) { info(body, "Choisissez un titre dans la bibliothèque."); return; }
        Jellyfin.Item item = current(); MediaMetadata data = player.getMediaMetadata();
        int width = getResources().getConfiguration().screenWidthDp;
        int height = getResources().getConfiguration().screenHeightDp;
        int art = Math.min(width - 55, Math.min(315, Math.max(130, height - 363)));
        FrameLayout artwork = artwork(item, art); LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(dp(art), dp(art)); square.gravity = Gravity.CENTER;
        body.addView(artwork, square); gap(body, 14);
        TextView title = label(data.title == null ? "Titre" : data.title, 25, TEXT, true); title.setMaxLines(2); title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout titleRow = row();
        inline(titleRow, title, 1, 0);
        playerHeart = smallButton("♡", PlaybackFavorites.ADD_LABEL, this::togglePlayerHeart);
        fixed(titleRow, playerHeart, 48, 48, 8);
        playerDownload = smallButton("↓", "Télécharger", this::togglePlayerDownload);
        fixed(titleRow, playerDownload, 48, 48, 4);
        syncPlayerDownload();
        full(body, titleRow); syncHeart();
        if (data.artist != null) full(body, label(data.artist, 15, DIM, false));
        if (data.albumTitle != null && data.albumTitle.length() > 0) full(body, label(data.albumTitle, 13, DIM, false));
        seek = new SeekBar(this); seek.setMax(1000); seek.setContentDescription("Position de lecture"); full(body, seek);
        time = label("", 12, DIM, false); pad(time, 7, 0, 7, 0); full(body, time);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser && player != null && player.getDuration() > 0) {
                    long at = player.getDuration() * progress / 1000;
                    if (seeking) time.setText(duration(at) + "  /  " + duration(player.getDuration()));
                    else player.seekTo(at);
                }
            }
            public void onStartTrackingTouch(SeekBar s) { seeking = true; }
            public void onStopTrackingTouch(SeekBar s) {
                if (player != null && player.getDuration() > 0) player.seekTo(player.getDuration() * s.getProgress() / 1000);
                seeking = false;
            }
        });
        gap(body, 10);
        LinearLayout controls = row();
        inline(controls, button("|◀", "Piste précédente", false, () -> player.seekToPrevious()), 1, 0);
        toggle = button("▶", "Lecture", true, this::toggle); inline(controls, toggle, 1.15f, 7);
        inline(controls, button("▶|", "Piste suivante", false, () -> player.seekToNextMediaItem()), 1, 7);
        full(body, controls); gap(body, 8);
        LinearLayout aux = row();
        boolean random = player.getShuffleModeEnabled(); int repeat = player.getRepeatMode();
        inline(aux, button("Random", random ? "Désactiver Random" : "Activer Random", random, () -> { player.setShuffleModeEnabled(!player.getShuffleModeEnabled()); render(); }), 1, 0);
        String repeatLabel = repeat == Player.REPEAT_MODE_ONE ? "Répéter 1" : repeat == Player.REPEAT_MODE_ALL ? "Répéter tout" : "Répéter";
        inline(aux, button(repeatLabel, null, repeat != Player.REPEAT_MODE_OFF, () -> {
            player.setRepeatMode(switch (player.getRepeatMode()) { case Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; case Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; default -> Player.REPEAT_MODE_OFF; }); render();
        }), 1, 7);
        full(body, aux); gap(body, 8);
        LinearLayout secondaries = row();
        inline(secondaries, button("Paroles", "Paroles", false, () -> open(new Screen("lyrics", item))), 1, 0);
        inline(secondaries, button("File d’attente", null, false, () -> open(new Screen("queue"))), 1, 7);
        full(body, secondaries); syncPlayback();
    }

    private void lyricsScreen(Screen s) {
        Jellyfin.Item item = current();
        if (item == null) { heading(body, "Paroles", ""); info(body, "Aucun titre en cours de lecture."); return; }
        heading(body, "Paroles", item.title + (item.artist.isEmpty() ? "" : " · " + item.artist));
        if (s.lyricsLoading) { info(body, "Chargement des paroles…"); return; }
        if (!s.lyricsAttempted) { s.lyricsAttempted = true; loadLyrics(s); return; }
        if (s.lyricLines.isEmpty()) {
            info(body, s.lyricsError != null ? s.lyricsError : "Aucune parole disponible pour ce titre.");
            if (s.lyricsError != null) { gap(body, 6); full(body, button("Réessayer", null, false, () -> loadLyrics(s))); }
            return;
        }
        full(body, label(s.lyricsTimed ? "Surlignage automatique · touchez une ligne pour y aller" : "Paroles non horodatées", 12, DIM, false));
        gap(body, 10);
        lyricRows.clear(); lyricIndex = -1;
        for (int i = 0; i < s.lyricLines.size(); i++) lyricRow(s, i);
        updateLyricHighlight(true);
    }

    private void lyricRow(Screen s, int index) {
        Jellyfin.Lyric line = s.lyricLines.get(index);
        TextView row = label(line.text, 17, DIM, false);
        row.setTag(line.text);
        pad(row, 10, 9, 10, 9);
        row.setContentDescription("Parole " + (index + 1) + " : " + line.text);
        if (s.lyricsTimed) {
            action(row, SURFACE, 12, 0, () -> {
                if (player == null) return;
                player.seekTo(line.start);
                resumePlayer();
                updateLyricHighlight(true);
            });
        }
        full(body, row); lyricRows.add(row); gap(body, 3);
    }

    private void loadLyrics(Screen s) {
        Jellyfin server = api; Downloads store = downloads; Jellyfin.Item item = current();
        if (server == null || item == null) return;
        String id = item.id;
        s.lyricsLoading = true; s.lyricsError = null; render();
        async(work, () -> {
            List<Jellyfin.Lyric> lines = null;
            try { lines = server.lyrics(id); } catch (Exception ignored) { /* hors ligne ou absence de paroles */ }
            if (lines == null || lines.isEmpty()) return store.readLyrics(id);
            if (store.has(id)) store.saveLyrics(server, item);
            return lines;
        }, lines -> {
            if (api != server || view != s) return;
            s.lyricsLoading = false; s.lyricLines.clear(); s.lyricLines.addAll(lines);
            s.lyricsTimed = !lines.isEmpty() && lines.get(0).timed();
            render();
        }, error -> {
            if (api != server || view != s) return;
            s.lyricsLoading = false; s.lyricsError = errorText(error); render();
        });
    }

    private void updateLyricHighlight(boolean force) {
        if (view == null || !view.kind.equals("lyrics") || lyricRows.isEmpty()) return;
        Screen s = view;
        if (!s.lyricsTimed) {
            if (force) for (TextView row : lyricRows) { row.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL)); row.setTextColor(TEXT); }
            return;
        }
        long position = player == null ? 0 : player.getCurrentPosition();
        int active = -1;
        for (int i = 0; i < s.lyricLines.size(); i++) { if (s.lyricLines.get(i).start <= position) active = i; else break; }
        if (active < 0) active = 0;
        if (!force && active == lyricIndex) return;
        lyricIndex = active;
        for (int i = 0; i < lyricRows.size(); i++) {
            TextView row = lyricRows.get(i);
            String plain = String.valueOf(row.getTag());
            boolean now = i == active;
            row.setText(now ? "▶  " + plain : plain);
            row.setTextColor(now ? TEXT : DIM);
            row.setTypeface(Typeface.create("sans-serif", now ? Typeface.BOLD : Typeface.NORMAL));
            row.setTextSize(now ? 19 : 16);
        }
        TextView target = lyricRows.get(active);
        target.post(() -> { if (scroll != null && target.isShown()) scroll.smoothScrollTo(0, Math.max(0, target.getTop() - dp(130))); });
    }
    private boolean canDownloadTrack(Jellyfin.Item item) {
        return item.canDownload || Boolean.TRUE.equals(downloadRights.get(item.id));
    }

    // Une file mémorisée par une version antérieure ne connaît pas le droit par piste : on le relit sur le serveur.
    private void resolveDownloadRight(Jellyfin.Item item) {
        if (canDownloadTrack(item) || !api.downloadsAllowed
                || !item.id.matches("(?i)([a-f0-9]{32}|[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12})")
                || !rightChecks.add(item.id)) return;
        Jellyfin server = api;
        async(work, () -> server.downloadRight(item.id), allowed -> {
            rightChecks.remove(item.id);
            if (api != server) return;
            downloadRights.put(item.id, allowed);
            if (allowed && view != null && view.kind.equals("player")) syncPlayerDownload();
        }, error -> rightChecks.remove(item.id));
    }

    private void syncPlayerDownload() {
        if (playerDownload == null || api == null || downloads == null) return;
        Jellyfin.Item item = current();
        if (item == null) { playerDownload.setVisibility(View.GONE); return; }
        boolean local = downloads.has(item.id), busy = downloading.contains(item.id);
        if (!local && !busy && !(api.downloadsAllowed && canDownloadTrack(item))) { resolveDownloadRight(item); playerDownload.setVisibility(View.GONE); return; }
        playerDownload.setVisibility(View.VISIBLE);
        String label = downloadLabel(item, local, busy);
        if (!TextUtils.equals(playerDownload.getContentDescription(), label)) {
            playerDownload.setText(local ? "✓" : busy ? "…" : "↓");
            playerDownload.setContentDescription(label);
        }
        playerDownload.setTextColor(local ? ACCENT : TEXT);
        playerDownload.setEnabled(!busy);
        playerDownload.setTag(item);
    }

    private void togglePlayerDownload() {
        Object tag = playerDownload == null ? null : playerDownload.getTag();
        if (!(tag instanceof Jellyfin.Item)) return;
        Jellyfin.Item item = (Jellyfin.Item) tag;
        if (downloads.has(item.id)) askRemove(view, item);
        else if (!downloading.contains(item.id)) saveTracks(java.util.Collections.singletonList(item), view);
    }

    private void syncHeart() {
        if (playerHeart == null || player == null) return;
        MediaItem current = player.getCurrentMediaItem();
        Bundle extras = player.getSessionExtras();
        boolean matches = current != null && current.mediaId.equals(extras.getString(PlaybackFavorites.TRACK));
        boolean saved = matches && extras.getBoolean(PlaybackFavorites.STARRED);
        String label = saved ? PlaybackFavorites.REMOVE_LABEL : PlaybackFavorites.ADD_LABEL;
        if (!TextUtils.equals(playerHeart.getContentDescription(), label)) {
            playerHeart.setText(saved ? "♥" : "♡"); playerHeart.setContentDescription(label);
        }
        playerHeart.setTextColor(saved ? ACCENT : TEXT);
        playerHeart.setEnabled(matches && !extras.getBoolean(PlaybackFavorites.BUSY));
    }

    private void togglePlayerHeart() {
        MediaItem current = player.getCurrentMediaItem();
        if (current == null) return;
        Bundle extras = player.getSessionExtras();
        if (!current.mediaId.equals(extras.getString(PlaybackFavorites.TRACK)) || extras.getBoolean(PlaybackFavorites.BUSY)) return;
        Bundle args = new Bundle(); args.putString(PlaybackFavorites.TRACK, current.mediaId);
        player.sendCustomCommand(extras.getBoolean(PlaybackFavorites.STARRED) ? PlaybackFavorites.REMOVE : PlaybackFavorites.ADD, args);
    }

    private void queueScreen() {
        boolean random = player != null && player.getShuffleModeEnabled();
        int repeat = player == null ? Player.REPEAT_MODE_OFF : player.getRepeatMode();
        String hint = random ? "Random · Ordre réel de lecture" : "Touchez un titre pour y passer.";
        if (repeat == Player.REPEAT_MODE_ONE) hint += "\nLe titre en cours est répété.";
        overline(body, "À SUIVRE"); gap(body, 4); heading(body, "File d’attente", hint);
        if (player == null || player.getMediaItemCount() == 0) { info(body, "La file est vide."); return; }
        Timeline timeline = player.getCurrentTimeline();
        int count = timeline.getWindowCount();
        int active = player.getCurrentMediaItemIndex();
        // Walk Media3's timeline, not the underlying playlist indices. Keep each row's
        // real index for seeking, even if a playlist contains the same title twice.
        int index = random ? active : timeline.getFirstWindowIndex(false);
        int walkRepeat = random && repeat == Player.REPEAT_MODE_ALL ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF;
        int shown = 0;
        while (index != C.INDEX_UNSET && shown < count) {
            queueRow(index, ++shown, index == active);
            index = timeline.getNextWindowIndex(index, walkRepeat, random);
        }
        if (random && shown < count) {
            gap(body, 6); overline(body, "AVANT LE TITRE EN COURS"); gap(body, 7);
            index = timeline.getFirstWindowIndex(true);
            while (index != C.INDEX_UNSET && index != active && shown < count) {
                queueRow(index, ++shown, false);
                index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true);
            }
        }
    }

    private void queueRow(int index, int number, boolean active) {
        CharSequence title = player.getMediaItemAt(index).mediaMetadata.title;
        TextView line = button((active ? "▶   " : number + "   ") + (title == null ? "Titre" : title), null, active,
                () -> { player.seekToDefaultPosition(index); resumePlayer(); });
        line.setGravity(Gravity.CENTER_VERTICAL | Gravity.START); full(body, line); gap(body, 5);
    }
    private void toggle() {
        if (player == null) return;
        if (player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED && player.getPlayerError() == null) player.pause();
        else resumePlayer();
        syncPlayback();
    }

    private void resumePlayer() {
        if (player.getPlaybackState() == Player.STATE_ENDED) {
            int first = player.getCurrentTimeline().getFirstWindowIndex(player.getShuffleModeEnabled());
            if (first != C.INDEX_UNSET) player.seekToDefaultPosition(first);
        }
        if (player.getPlaybackState() == Player.STATE_IDLE) player.prepare();
        player.play();
    }

    private void syncPlayback() {
        syncTimer();
        syncHomePlay();
        syncPlayerDownload();
        if (player == null) return;
        updateLyricHighlight(false);
        if (homePlayPending && api != null && !MusicService.restoringQueue()) {
            homePlayPending = false;
            if (view != null && view.kind.equals("library")) playFromHome();
        }
        if (pendingPlay != null && !MusicService.restoringQueue()) {
            Runnable request = pendingPlay; pendingPlay = null; request.run();
        }
        if (toggle != null) {
            boolean playing = player.getPlayWhenReady() && player.getPlaybackState() != Player.STATE_ENDED && player.getPlayerError() == null;
            String state = playing ? "Pause" : "Lecture";
            if (!TextUtils.equals(toggle.getContentDescription(), state)) {
                toggle.setText(playing ? "Ⅱ" : "▶"); toggle.setContentDescription(state);
            }
        }
        if (seek != null && !seeking) {
            long pos = Math.max(0, player.getCurrentPosition()), len = player.getDuration();
            seek.setEnabled(len > 0); seek.setProgress(len > 0 ? (int)Math.min(1000, pos * 1000 / len) : 0);
            String progress = duration(pos) + "  /  " + (len > 0 ? duration(len) : "—");
            if (time != null && !TextUtils.equals(time.getText(), progress)) time.setText(progress);
        }
    }
    private void syncTimer() {
        if (timerButton == null) return;
        long remaining = MusicService.timerRemaining();
        String text = remaining > 0 ? duration(remaining + 999) : "◷";
        String desc = remaining > 0 ? "Minuterie active" : "Minuterie";
        if (TextUtils.equals(text, timerButton.getText()) && TextUtils.equals(desc, timerButton.getContentDescription())) return;
        timerButton.setText(text); timerButton.setTextSize(remaining > 0 ? 11 : 20);
        timerButton.setTextColor(remaining > 0 ? ACCENT : TEXT);
        timerButton.setContentDescription(desc);
    }

    private void timerDialog() {
        if (player == null) { toast("Le lecteur démarre. Réessayez dans un instant."); return; }
        long remaining = MusicService.timerRemaining();
        String[] times = {"1 minute", "5 minutes", "15 minutes", "30 minutes", "45 minutes", "60 minutes", "90 minutes"};
        int[] values = {1, 5, 15, 30, 45, 60, 90};
        AlertDialog.Builder chooser = new AlertDialog.Builder(this).setTitle(remaining > 0
                ? "Minuterie · " + duration(remaining + 999) + " restantes" : "Arrêter la musique après…")
                .setItems(times, (dialog, index) -> setTimer(values[index]));
        if (remaining > 0) chooser.setNeutralButton("Annuler la minuterie", (d, w) -> setTimer(0));
        chooser.setNegativeButton(remaining > 0 ? "Fermer" : "Annuler", null).show();
    }

    private void setTimer(int minutes) {
        if (player == null) return;
        Bundle args = new Bundle(); args.putInt("minutes", minutes);
        var result = player.sendCustomCommand(MusicService.SLEEP_TIMER, args);
        result.addListener(() -> {
            if (isDestroyed()) return;
            try {
                if (result.get().resultCode != androidx.media3.session.SessionResult.RESULT_SUCCESS) throw new IllegalStateException();
                syncTimer();
            } catch (Exception e) { toast("La minuterie est indisponible."); }
        }, main::post);
    }

    private static String duration(long ms) {
        long n = ms / 1_000;
        return n / 60 + ":" + String.format(Locale.ROOT, "%02d", n % 60);
    }
    private void refreshRights() {
        Jellyfin server = api;
        if (server == null || rightsPending) return;
        rightsPending = true;
        async(work, server::currentDownloadRight, allowed -> {
            if (api != server) return;
            boolean changed = server.downloadsAllowed != allowed;
            server.downloadsAllowed = allowed;
            boolean first = !rightsKnown; rightsKnown = true; rightsPending = false;
            if (view == null) return;
            if ((changed || first) && view.kind.equals("settings")) render();
            else if (changed && view.kind.equals("detail")) render();
            else if (changed && (view.kind.equals("library") || view.kind.equals("search"))) renderResults(view);
        }, err -> {
            if (api != server) return;
            rightsPending = false;
            if (!rightsKnown) { rightsKnown = true; if (view != null && view.kind.equals("settings")) render(); }
        });
    }

    private void pickFolder() {
        if (!api.downloadsAllowed) return;
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .addFlags(Downloads.ACCESS | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        Uri current = downloads.target();
        if (current != null) pick.putExtra(DocumentsContract.EXTRA_INITIAL_URI, current);
        pickerAccount = downloads.account;
        try { startActivityForResult(pick, PICK_FOLDER); }
        catch (android.content.ActivityNotFoundException e) { pickerAccount = null; toast("Aucun sélecteur de dossier Android disponible."); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_FOLDER) return;
        String account = pickerAccount; pickerAccount = null;
        Jellyfin server = api; Downloads store = downloads;
        if (resultCode != RESULT_OK || data == null || store == null || !store.account.equals(account)) return;
        Uri tree = data.getData(); int flags = data.getFlags();
        async(work, () -> {
            if (!server.currentDownloadRight()) throw new IOException("Ce compte Jellyfin ne peut pas télécharger de musique.");
            store.setFolder(tree, flags); return store.folderName();
        }, name -> { if (downloads == store) { toast("Dossier de téléchargement : " + name); if (view.kind.equals("settings")) render(); } },
                e -> { if (downloads == store) { toast(errorText(e)); refreshRights(); } });
    }

    private void settings() {
        overline(body, "COMPTE ET SERVEUR"); gap(body, 4); heading(body, "Réglages", "JellyH Music " + BuildConfig.VERSION_NAME);
        info(body, api.name + "\n" + api.base); gap(body, 12);
        full(body, button("Tuile au démarrage : " + TILES[startupTile()], null, false, () ->
                new AlertDialog.Builder(this).setTitle("Tuile au démarrage")
                        .setSingleChoiceItems(TILES, startupTile(), (dialog, index) -> {
                            Jellyfin.prefs(this).edit().putInt("startup-tile", index).apply();
                            dialog.dismiss(); render();
                        }).setNegativeButton("Annuler", null).show()));
        gap(body, 8);
        overline(body, "TÉLÉCHARGEMENTS HORS LIGNE"); gap(body, 7);
        if (api.downloadsAllowed) {
            info(body, downloads.folderName()); gap(body, 7);
            full(body, button("Choisir le dossier de téléchargement", null, false, this::pickFolder)); gap(body, 7);
            if (downloads.target() != null) {
                full(body, button("Utiliser le stockage privé", null, false, () -> { downloads.usePrivateStorage(); render(); })); gap(body, 7);
            }
            full(body, label("Le choix s’applique aux prochains téléchargements. Les titres déjà enregistrés restent à leur emplacement.", 13, DIM, false));
        } else info(body, rightsKnown ? "Dossier indisponible : ce compte n’a pas l’autorisation de télécharger ou le serveur est inaccessible."
                : "Vérification des droits Jellyfin…");
        gap(body, 12);
        if (api.base.startsWith("http://")) { info(body, "Connexion HTTP non chiffrée. Réservez-la à un réseau de confiance."); gap(body, 8); }
        full(body, button("Se déconnecter", null, false, () -> new AlertDialog.Builder(this).setTitle("Se déconnecter de Jellyfin ?")
                .setMessage("La lecture s’arrête. Vos téléchargements seront de nouveau accessibles après reconnexion au même compte.")
                .setNegativeButton("Annuler", null).setPositiveButton("Se déconnecter", (dialog, which) -> {
                    Jellyfin session = api; if (player != null) { setTimer(0); player.stop(); player.clearMediaItems(); }
                    Jellyfin.clear(this); homePlayPending = false; artCache.evictAll(); downloading.clear(); deleting.clear(); deleted.clear();
                    history.clear(); api = null; downloads = null; rightsKnown = false; rightsPending = false;
                    work.execute(session::logout); renderLogin();
                }).show()));
    }
    private static String errorText(Exception e) {
        if (e instanceof java.net.UnknownHostException) return "Serveur introuvable. Vérifiez son adresse ou votre réseau.";
        if (e instanceof java.net.SocketTimeoutException || e instanceof java.net.ConnectException) return "Serveur inaccessible. Vérifiez votre connexion.";
        if (e instanceof javax.net.ssl.SSLException) return "Certificat HTTPS non valide ou connexion sécurisée impossible.";
        if (e instanceof IOException && e.getMessage() != null && !e.getMessage().contains("://") && !e.getMessage().contains("/data/")) return e.getMessage();
        return "La requête n’a pas abouti. Vérifiez le serveur Jellyfin et réessayez.";
    }
    private <T> void async(ExecutorService pool, Callable<T> task, Consumer<T> success, Consumer<Exception> fail) {
        pool.submit(() -> {
            try { T result = task.call(); main.post(() -> { if (!isDestroyed()) success.accept(result); }); }
            catch (Exception e) { main.post(() -> { if (!isDestroyed()) fail.accept(e); }); }
        });
    }
}
