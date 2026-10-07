package com.mindspace.media;

import com.mindspace.common.error.ConflictException;

import java.util.Arrays;

/**
 * Works out what an uploaded file actually is, by looking at its bytes.
 *
 * <h2>Why the browser's Content-Type is ignored completely</h2>
 *
 * <p>The type a browser sends with an upload is derived from the filename
 * extension. It is a hint from the client, and a client can say anything.
 *
 * <p>The attack this prevents is not theoretical and does not need a
 * sophisticated attacker. Rename {@code evil.html} to {@code cat.png}, upload
 * it as an avatar, and if the server trusts the declared type it stores it as
 * an image and later serves it as {@code text/html} from the platform's own
 * domain. Every visitor who views that avatar runs the attacker's JavaScript
 * inside their own logged-in session. On this platform that session can read
 * mood history and clinical notes.
 *
 * <p>So the type is determined here, from the file's own first bytes, and the
 * result is what gets stored and what gets served. An unrecognised file is
 * refused. That is deliberately a whitelist: a blacklist of dangerous types is
 * a list you will always be one entry behind on.
 *
 * <h2>Why this is a hand-written signature check</h2>
 *
 * <p>A library like Apache Tika would recognise a thousand formats. This
 * platform accepts nine, and nine explicit byte comparisons that anyone can
 * read and verify are better here than a large dependency whose behaviour you
 * have to trust. If the accepted list grows past a dozen, revisit that.
 */
public final class FileTypeSniffer {

    private FileTypeSniffer() {
    }

    /** What the sniffer concluded. */
    public record SniffedType(MediaKind kind, String mimeType) {
    }

    /**
     * Identifies a file.
     *
     * @param bytes the uploaded file; only the first few are read
     * @return the kind and the real MIME type
     * @throws ConflictException if the file is not a type we accept
     */
    public static SniffedType sniff(byte[] bytes) {

        if (bytes == null || bytes.length < 12) {
            throw refuse("that file looks empty or truncated");
        }

        // --- Images ---

        // JPEG always starts FF D8 FF.
        if (startsWith(bytes, 0xFF, 0xD8, 0xFF)) {
            return new SniffedType(MediaKind.IMAGE, "image/jpeg");
        }

        // PNG's eight-byte signature. The 0D 0A and 1A parts exist to detect
        // corruption by FTP clients that "helpfully" translate line endings.
        if (startsWith(bytes, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return new SniffedType(MediaKind.IMAGE, "image/png");
        }

        if (asciiAt(bytes, 0, "GIF87a") || asciiAt(bytes, 0, "GIF89a")) {
            return new SniffedType(MediaKind.IMAGE, "image/gif");
        }

        // WebP is a RIFF container: "RIFF" then a length then "WEBP".
        if (asciiAt(bytes, 0, "RIFF") && asciiAt(bytes, 8, "WEBP")) {
            return new SniffedType(MediaKind.IMAGE, "image/webp");
        }

        // --- Video ---

        // MP4 and friends put a four-byte size first, then "ftyp".
        if (asciiAt(bytes, 4, "ftyp")) {
            return new SniffedType(MediaKind.VIDEO, "video/mp4");
        }

        // Matroska/WebM's EBML header.
        if (startsWith(bytes, 0x1A, 0x45, 0xDF, 0xA3)) {
            return new SniffedType(MediaKind.VIDEO, "video/webm");
        }

        // --- Audio ---

        // WAV is also RIFF, with "WAVE" where WebP has "WEBP". Checked after
        // WebP for that reason - order matters here.
        if (asciiAt(bytes, 0, "RIFF") && asciiAt(bytes, 8, "WAVE")) {
            return new SniffedType(MediaKind.AUDIO, "audio/wav");
        }

        if (asciiAt(bytes, 0, "OggS")) {
            return new SniffedType(MediaKind.AUDIO, "audio/ogg");
        }

        // MP3 either starts with an ID3 tag, or with a raw frame sync: eleven
        // set bits, which is FF followed by E0 in the top three bits.
        if (asciiAt(bytes, 0, "ID3")
                || ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xE0) == 0xE0)) {
            return new SniffedType(MediaKind.AUDIO, "audio/mpeg");
        }

        // --- Documents ---

        if (asciiAt(bytes, 0, "%PDF-")) {
            return new SniffedType(MediaKind.DOCUMENT, "application/pdf");
        }

        throw refuse("we only accept JPEG, PNG, GIF and WebP images, MP4 and WebM video, "
                + "MP3, WAV and Ogg audio, and PDF documents");
    }

    /**
     * The refusal message.
     *
     * <p>It says what is accepted rather than what was wrong. Somebody trying
     * to upload a HEIC photo from an iPhone needs to know what to convert to,
     * and "unsupported file type" tells them nothing.
     */
    private static ConflictException refuse(String detail) {
        return new ConflictException("UNSUPPORTED_FILE_TYPE",
                "We couldn't use that file - " + detail + ".");
    }

    /** Whether the file starts with these exact byte values. */
    private static boolean startsWith(byte[] bytes, int... signature) {

        if (bytes.length < signature.length) {
            return false;
        }
        for (int index = 0; index < signature.length; index++) {
            // & 0xFF because Java bytes are signed, so 0x89 arrives as -119
            // and would never equal 0x89 without the mask. This is the single
            // most common bug in hand-written signature checks.
            if ((bytes[index] & 0xFF) != signature[index]) {
                return false;
            }
        }
        return true;
    }

    /** Whether these ASCII characters appear at this offset. */
    private static boolean asciiAt(byte[] bytes, int offset, String expected) {

        if (bytes.length < offset + expected.length()) {
            return false;
        }
        byte[] slice = Arrays.copyOfRange(bytes, offset, offset + expected.length());
        return new String(slice, java.nio.charset.StandardCharsets.US_ASCII).equals(expected);
    }
}
