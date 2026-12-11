package io.souqly.listing;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Produces references like {@code SQ-261212-4K7P2M}.
 *
 * <p>Deliberately not the primary key: a sequential id in a public URL tells a competitor how
 * many adverts the site has and lets anyone walk the whole catalogue by counting up. The random
 * suffix uses an alphabet without the characters people misread aloud (0/O, 1/I, 5/S).
 */
@Component
public class ReferenceGenerator {

    private static final DateTimeFormatter DATE_PART = DateTimeFormatter.ofPattern("yyMMdd");
    private static final char[] ALPHABET = "23456789ABCDEFGHJKLMNPQRTUVWXYZ".toCharArray();
    private static final int SUFFIX_LENGTH = 6;

    private final SecureRandom random = new SecureRandom();
    private final Clock clock;

    public ReferenceGenerator(Clock clock) {
        this.clock = clock;
    }

    public String next() {
        StringBuilder suffix = new StringBuilder(SUFFIX_LENGTH);
        for (int i = 0; i < SUFFIX_LENGTH; i++) {
            suffix.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return "SQ-" + LocalDate.now(clock).format(DATE_PART) + "-" + suffix;
    }
}
