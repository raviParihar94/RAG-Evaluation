package com.beelive.rag_eval.service;

import java.util.Locale;
import java.util.regex.Pattern;

/** Recognises answers that decline to answer. Wording is matched, so unusual phrasing can be missed. */
public final class Refusals {

    /** A refusal opens the answer. Later text may quote a source that contains similar words. */
    private static final int OPENING_LENGTH = 250;

    private static final Pattern REFUSAL = Pattern.compile(
            "(?:do not|does not|don't|doesn't) (?:have|contain|provide|include) (?:enough|sufficient|any)\\b"
                    + "[^.]{0,40}\\b(?:information|context|evidence|details)"
                    + "|(?:cannot|can't|can not|unable to|not able to) (?:answer|determine|find)\\b"
                    + "[^.]{0,40}\\b(?:question|context|documents?|sources?|information)"
                    + "|(?:cannot|can't|can not|unable to|not able to) provide (?:an? |any )?(?:\\w+ )?(?:answer|information)\\b"
                    + "|(?:is|are) not (?:mentioned|provided|specified|stated|available|included|present)"
                    + " in the (?:provided |given |supplied )?(?:context|documents?|sources?|text)"
                    + "|(?:there is|contains?|has|have|found) no (?:relevant )?(?:information|mention)\\b");

    private Refusals() {
    }

    public static boolean isRefusal(String answer) {
        if (answer == null || answer.isBlank()) {
            return false;
        }
        String normalized = answer.replace('\u2019', '\'').strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return REFUSAL.matcher(normalized.substring(0, Math.min(OPENING_LENGTH, normalized.length()))).find();
    }
}
