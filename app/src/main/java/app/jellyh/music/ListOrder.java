package app.jellyh.music;

import java.text.Collator;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

final class ListOrder {
    enum Key {
        ORIGINAL("Ordre d’origine"), NAME("Nom"), DATE("Date"), ARTIST("Artiste"), RANDOM("Random");
        final String label;
        Key(String label) { this.label = label; }
    }

    static final ListOrder ORIGINAL = new ListOrder(Key.ORIGINAL, false);
    static final ListOrder NAME = new ListOrder(Key.NAME, false);
    static final ListOrder RECENT = new ListOrder(Key.DATE, true);

    final Key key;
    final boolean descending;
    final long seed;

    ListOrder(Key key, boolean descending) { this(key, descending, 0); }
    ListOrder(Key key, boolean descending, long seed) { this.key = key; this.descending = descending; this.seed = seed; }

    ListOrder choose(Key selected) {
        return selected == Key.RANDOM ? new ListOrder(selected, false, ThreadLocalRandom.current().nextLong())
                : new ListOrder(selected, selected == key && !descending);
    }

    String buttonLabel(Key choice) { return choice.label + (choice != key ? "" : key == Key.RANDOM ? " ↻" : descending ? " ↓" : " ↑"); }

    String serverKeys(String type, boolean inAlbum) {
        switch (key) {
            case DATE: return "DateCreated,SortName";
            case ARTIST:
                if ("MusicArtist".equals(type) || "Playlist".equals(type)) return "SortName";
                return "MusicAlbum".equals(type) ? "AlbumArtist,SortName" : "Artist,SortName";
            case ORIGINAL: return inAlbum ? "ParentIndexNumber,IndexNumber,SortName" : "SortName";
            default: return "SortName";
        }
    }

    String serverDirection() { return descending ? "Descending" : "Ascending"; }

    void sort(List<Jellyfin.Item> items) {
        if (key == Key.ORIGINAL) return;
        if (key == Key.RANDOM) {
            // Same seed and set of IDs => same random list, independently of server tie order.
            items.sort(Comparator.comparing(i -> i.id));
            Collections.shuffle(items, new Random(seed));
            return;
        }
        Collator alphabet = Collator.getInstance(Locale.FRENCH);
        alphabet.setStrength(Collator.SECONDARY);
        Comparator<Jellyfin.Item> byName = Comparator.comparing(i -> i.sortName, alphabet::compare);
        Comparator<Jellyfin.Item> order = byName;
        if (key == Key.DATE) order = Comparator.comparing((Jellyfin.Item i) -> i.sortDate).thenComparing(byName);
        if (key == Key.ARTIST) order = Comparator.comparing((Jellyfin.Item i) -> i.artist, alphabet::compare).thenComparing(byName);
        items.sort(descending ? order.reversed() : order);
    }

    static Instant date(String value, long fallbackMillis) {
        if (!value.isEmpty()) try { return Instant.parse(value); } catch (DateTimeParseException ignored) {}
        return Instant.ofEpochMilli(fallbackMillis);
    }
}
