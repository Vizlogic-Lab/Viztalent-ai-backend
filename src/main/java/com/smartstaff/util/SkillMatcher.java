package com.smartstaff.util;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Does a CV show a JD skill? True when the CV contains the skill name or one of its aliases
 *  as a whole word/phrase (case-insensitive; "-", "/" and extra spaces between words are
 *  tolerated, and a trailing plural "s" is allowed). Deterministic — no AI per CV. */
public final class SkillMatcher {

    private SkillMatcher() {}

    public static boolean matches(String cvText, String skill, Map<String, List<String>> aliases) {
        if (cvText == null || cvText.isBlank() || skill == null || skill.isBlank()) return false;
        if (pattern(skill).matcher(cvText).find()) return true;
        List<String> al = aliases == null ? null : aliases.get(skill.toLowerCase(Locale.ROOT));
        if (al != null) {
            for (String a : al) {
                if (a != null && !a.isBlank() && pattern(a).matcher(cvText).find()) return true;
            }
        }
        // Word-form match: every content word of the skill appears in the CV in some form, close
        // together and in any order ("commercial negotiations" ~ "negotiated commercial terms",
        // "account planning" ~ "account plans").
        List<String> cvStems = stems(cvText);
        if (stemsNear(cvStems, skill)) return true;
        if (al != null) {
            for (String a : al) {
                if (a != null && !a.isBlank() && stemsNear(cvStems, a)) return true;
            }
        }
        return false;
    }

    /** Words of a multi-word phrase must all fall within this many CV words of each other. */
    static final int WINDOW = 8;

    private static final java.util.Set<String> STOP = java.util.Set.of(
            "and", "or", "of", "the", "a", "an", "to", "for", "with", "in", "on", "at", "by", "from", "&");

    static boolean stemsNear(List<String> cvStems, String phrase) {
        List<String> want = stems(phrase).stream().filter(w -> !STOP.contains(w)).distinct().toList();
        // One-word skills are already covered exactly by the regex; stemming them alone risks
        // false hits ("sales" in "salesforce" is blocked, but "plan" in any CV is too loose).
        if (want.size() < 2) return false;
        for (int i = 0; i < cvStems.size(); i++) {
            if (!want.contains(cvStems.get(i))) continue;
            java.util.Set<String> seen = new java.util.HashSet<>();
            int end = Math.min(cvStems.size(), i + WINDOW);
            for (int j = i; j < end; j++) {
                if (want.contains(cvStems.get(j))) seen.add(cvStems.get(j));
            }
            if (seen.size() == want.size()) return true;
        }
        return false;
    }

    static List<String> stems(String text) {
        List<String> out = new java.util.ArrayList<>();
        if (text == null) return out;
        for (String w : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}+#]+")) {
            if (!w.isEmpty()) out.add(stem(w));
        }
        return out;
    }

    /** A small, fixed stemmer: strips common English endings and keeps at most 5 letters, so
     *  "negotiations", "negotiated" and "negotiating" all become "negot". */
    static String stem(String w) {
        if (w.length() <= 3 || w.matches(".*\\d.*")) return w;
        String[] suffixes = {"ations", "ation", "ments", "ment", "ings", "ing", "ions", "ion",
                "ers", "er", "ies", "ied", "ed", "es", "s", "y"};
        for (String s : suffixes) {
            if (w.length() - s.length() >= 4 && w.endsWith(s)) {
                w = w.substring(0, w.length() - s.length());
                break;
            }
        }
        int n = w.length();
        if (n > 4 && w.charAt(n - 1) == w.charAt(n - 2) && "aeiou".indexOf(w.charAt(n - 1)) < 0) {
            w = w.substring(0, n - 1);   // planning -> plann -> plan
        }
        if (w.length() > 4 && w.endsWith("e")) w = w.substring(0, w.length() - 1);   // manage -> manag
        return w.length() > 5 ? w.substring(0, 5) : w;
    }

    static Pattern pattern(String phrase) {
        String[] words = phrase.strip().split("[\\s\\-/]+");
        StringBuilder sb = new StringBuilder("(?<![\\w+#.])");
        for (int i = 0; i < words.length - 1; i++) {
            sb.append(Pattern.quote(words[i])).append("[\\s\\-/]+");
        }
        // The last word matches in singular or plural, whichever way the JD or CV wrote it
        // ("escalations" ~ "escalation", "dependency" ~ "dependencies"), but not a longer word.
        sb.append(singularOrPlural(words[words.length - 1].toLowerCase(Locale.ROOT)));
        sb.append("(?![\\w+#])");
        return Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE);
    }

    static String singularOrPlural(String w) {
        if (w.length() > 4 && w.endsWith("ies")) {
            return Pattern.quote(w.substring(0, w.length() - 3)) + "(?:y|ies)";
        }
        if (w.length() > 3 && w.endsWith("y") && !isVowel(w.charAt(w.length() - 2))) {
            return Pattern.quote(w.substring(0, w.length() - 1)) + "(?:y|ies)";
        }
        // Strip a plain plural "s", but leave words that just end in s ("analysis", "process", "aws").
        if (w.length() > 4 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("is") && !w.endsWith("us")) {
            String base = w.endsWith("es") && (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("xes"))
                    ? w.substring(0, w.length() - 2) : w.substring(0, w.length() - 1);
            return Pattern.quote(base) + "(?:s|es)?";
        }
        return Pattern.quote(w) + "(?:s|es)?";
    }

    private static boolean isVowel(char c) {
        return "aeiou".indexOf(c) >= 0;
    }
}
