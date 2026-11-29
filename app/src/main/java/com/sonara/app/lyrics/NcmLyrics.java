// Imported from HyperMusicCover snapshot 2026-10-30; adapted for Aura Player via HyperChanger.
// Original licenses/notices: see NOTICE and docs/player-source-manifest.json.
package com.sonara.app.lyrics;
import android.media.MediaMetadata;

/**
 * Shared lyric-search plumbing for the online lyric sources (Kuwo, Kugou web, LRCLIB):
 * the Query built from a song's metadata and the name matching helpers every by-name
 * source shares. The NetEase source that originally lived here was removed with the
 * NetEase/QQ source cleanup; the class name is kept because the whole lyrics package
 * references it.
 */
public final class NcmLyrics {

    private NcmLyrics() {
    }

    public static final class Query {
        final String title;
        final String artist;
        final String album;
        final long durationMs;
        /**
         * QQ 音乐's own id for the song (its MEDIA_ID), or null. With it QQ's lyric is asked for
         * by the id, no search: the search is where QQ's renamed songs got lost (QqLyrics).
         */
        final String qqId;

        Query(String title, String artist, String album, long durationMs) {
            this(title, artist, album, durationMs, null);
        }

        Query(String title, String artist, String album, long durationMs, String qqId) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.durationMs = durationMs;
            this.qqId = qqId;
        }

        /** Stable across a track's lifetime, so it can key a cache. */
        String key() {
            return title + '|' + artist + '|' + album + '|' + durationMs + '|' + qqId;
        }

        @Override
        public String toString() {
            return "title=" + q(title) + " artist=" + q(artist) + " album=" + q(album)
                    + " dur=" + durationMs;
        }

        private static String q(String s) {
            return s == null || s.isEmpty() ? "(none)" : '"' + s + '"';
        }
    }

    /**
     * The four raw fields, rearranged into something searchable.
     *
     * Split out from queryOf so the diagnostic can drive it with fields typed by hand: this is
     * where every player-specific quirk lives, so it is the part a "no lyrics for this song"
     * report needs to be able to re-run.
     */
    public static Query build(String title, String artist, String album, long dur) {
        title = title == null ? "" : title.trim();
        artist = artist == null ? "" : artist.trim();
        album = album == null ? "" : album.trim();
        title = TrackName.undecorated(title);
        // 汽水 sings into TITLE as well, with "歌名 — 歌手" in ARTIST - the song first, an em dash
        // between. Searched as published, it asked for a song called "作曲：AKA时空恋人" (#56).
        java.util.List<TrackName.Split> em = TrackName.splits(artist);
        if (!em.isEmpty() && artist.contains(TrackName.EM)) {
            title = em.get(0).song;
            artist = em.get(0).singer;
        }
        // Salt Player publishes "Artist - Song" in ARTIST, so the song name is in there as well
        // as - or instead of - TITLE. The first " - " splits it: a dash inside the song name
        // ("i'm so tired... (Stripped - Live in LA)") comes after the one that matters, and
        // taking the first keeps the whole remainder as the title.
        int dash = artist.indexOf(" - ");
        if (dash > 0) {
            String head = artist.substring(0, dash).trim();
            String tail = artist.substring(dash + 3).trim();
            if (!head.isEmpty() && !tail.isEmpty()) {
                if (title.isEmpty()) {
                    title = tail;
                    artist = head;
                } else if (tail.equals(title)) {
                    // The tail is only repeating what we already know; drop it so the search
                    // gets a clean artist. An artist whose own name contains a dash and whose
                    // title is published properly keeps it.
                    artist = head;
                } else if (tail.equals(album)) {
                    // ARTIST and ALBUM agree on a name that TITLE does not carry - which is Salt
                    // Player with its status-bar lyric switched on, where TITLE is the line being
                    // sung. Searched as published it asks NetEase for a song called
                    // "抹去雨水双眼无故地仰望": measured 2026-09-22 the right track came back
                    // anyway, on the artist, with its duration matching to the millisecond, and
                    // pick() threw it away because the name scored zero. Two fields against one,
                    // and the two that agree are the two that hold still through a song.
                    title = tail;
                    artist = head;
                }
            }
        }
        // Only now, and only as a last resort: a single's album is the single, which is true
        // often enough to be worth trying and not often enough to be tried first. It was tried
        // first once, and Salt playing 逃跑计划's 夜空中最亮的星 off the album 世界 went looking
        // for a song called 世界 and found nothing.
        if (title.isEmpty()) {
            title = album;
        }
        if (title.isEmpty() && artist.isEmpty()) {
            return null;
        }
        return new Query(title, artist, album, dur);
    }

    private static String str(MediaMetadata md, String key) {
        try {
            String s = md.getString(key);
            return s == null ? "" : s.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * A string field, or null when the field is absent, null, or not a string at all.
     *
     * Deliberately not optString(key, ""), which is not the same question on the two platforms
     * this code runs on. On the JVM a JSON null answers the fallback; on Android it is a sentinel
     * object, and optString answers String.valueOf(that) - the four characters "null" - so a
     * field that is explicitly null reads as a string that says "null".
     *
     * That is not a hypothetical: it is what this endpoint sends for the yrc slot of every song
     * whose lyric is the newer rich kind, and 带你飞 is one. The "null" came back as a lyric, and
     * being neither null nor blank it won the yrc-over-lrc choice in fetch() over the lrc beside
     * it, which held all 24 lines of the song. What the lock screen got was a four-character body
     * that parses to nothing, and because the answer is cached per track, the song played out
     * with no lyrics at all. Measured against the live response on the device, not reasoned.
     */
    static String str(org.json.JSONObject o, String key) {
        Object v = o.opt(key);
        if (!(v instanceof String)) {
            return null;
        }
        String s = ((String) v).trim();
        return s.isEmpty() ? null : s;
    }

    static String terms(Query q) {
        return joined(TrackName.untranslated(q.title), TrackName.unaliased(firstArtist(q.artist)));
    }

    private static String joined(String a, String b) {
        if (a == null || a.isEmpty()) {
            return b == null ? "" : b;
        }
        return b == null || b.isEmpty() ? a : a + ' ' + b;
    }

    /**
     * The first credited name out of a session's artist string.
     *
     * Only the first, for a search: "LAUV/Troye Sivan" as a whole matches nothing, and the search
     * ranks on the primary artist anyway. Whether a result is by this artist is a different
     * question and is asked of the whole string - see byArtist.
     */
    static String firstArtist(String artist) {
        int slash = artist.indexOf('/');
        return (slash > 0 ? artist.substring(0, slash) : artist).trim();
    }

    /**
     * 4 when the names are the same, 2 when one contains the other, 0 when they are unrelated.
     *
     * Asked of titles and of album names alike, which are the same problem: one name typed by two
     * catalogues.
     */
    static int nameScore(String wanted, String got) {
        if (got.isEmpty()) {
            return 0;
        }
        if (wanted.equals(got)) {
            return 4;
        }
        return wanted.contains(got) || got.contains(wanted) ? 2 : 0;
    }

    /**
     * A title with everything that varies between catalogues taken out.
     *
     * Case, spaces, punctuation and brackets all differ for the same song depending on who typed
     * it in - "i'm so tired... (Stripped - Live in LA)" against "i'm so tired...(Stripped - Live
     * in LA)" is the same recording with one space missing. What is left is letters and digits,
     * in order, which is enough to tell two titles apart and not enough to be upset by a comma.
     *
     * The script is the other thing that varies, and it is folded first - see folded().
     */
    static String norm(String s) {
        if (s == null) {
            return "";
        }
        s = folded(s);
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                sb.append(Character.toLowerCase(ch));
            }
        }
        return sb.toString();
    }

    /**
     * The same name written in simplified Chinese, because the two catalogues do not agree on the
     * script and neither of them says so.
     *
     * Measured 2026-09-20, playing 林忆莲's 是你治癒了我的孤单: Apple Music publishes the traditional
     * 癒 and NetEase the simplified 愈, and the one candidate that was the right song - 681ms from
     * the session's duration, right artist - differed from the session's title by that character
     * alone. Nothing else about them disagreed, norm() read them as two different songs, and the
     * song played with no lyrics while its lyrics sat one row down the same response. The split
     * runs through the names of people too (林憶蓮 against 林忆莲), which is why the whole name is
     * folded rather than the title.
     *
     * ICU's own transform, which this device has and which does exactly this. If a build ever
     * lacks it the name is compared as it is: that is the comparison that was here before, and it
     * is a better failure than every song with a character variant losing its lyrics.
     */
    static String folded(String s) {
        android.icu.text.Transliterator t = TRANSLIT;
        if (t == null) {
            return s;
        }
        try {
            // Not thread-safe, and the lookups arrive on more than one thread.
            synchronized (t) {
                return t.transliterate(s);
            }
        } catch (Throwable e) {
            return s;
        }
    }

    private static final android.icu.text.Transliterator TRANSLIT = transliterator();
    private static android.icu.text.Transliterator transliterator() {
        try {
            return android.icu.text.Transliterator.getInstance("Traditional-Simplified");
        } catch (Throwable t) {
            Xp.log("[MCNcm] no traditional-to-simplified transform here: " + t);
            return null;
        }
    }
}
