package org.matheclipse.nlp.text;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * The English word list of <code>DictionaryLookup</code> and <code>DictionaryWordQ</code>: the
 * American spellings of size 60 of the English Speller Database (SCOWL) by Kevin Atkinson, without
 * possessive forms and acronyms, in dictionary order, and the British spellings and common variants
 * of the same database, which are words but are not listed. See <code>data/LICENSE-SCOWL.txt</code>
 * for the license.
 */
public final class EnglishDictionary {

  private static final String WORDS_RESOURCE = "/org/matheclipse/nlp/data/english_words.txt.gz";

  /** British spellings and common variants, which are words but are not listed. */
  private static final String VARIANTS_RESOURCE =
      "/org/matheclipse/nlp/data/english_variants.txt.gz";

  /** Loaded on first use. */
  private static final class Holder {
    static final List<String> WORDS = load(WORDS_RESOURCE);

    /** The words and their variants keyed by their lower case form. */
    static final Map<String, List<String>> BY_LOWER_CASE =
        index(WORDS, load(VARIANTS_RESOURCE));
  }

  private static List<String> load(String resource) {
    try (InputStream stream = EnglishDictionary.class.getResourceAsStream(resource)) {
      if (stream == null) {
        return Collections.emptyList();
      }
      List<String> words = new ArrayList<String>(91000);
      try (BufferedReader reader = new BufferedReader(
          new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8))) {
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
          if (!line.isEmpty()) {
            words.add(line);
          }
        }
      }
      return Collections.unmodifiableList(words);
    } catch (IOException ioe) {
      throw new UncheckedIOException(ioe);
    }
  }

  private static Map<String, List<String>> index(List<String> words, List<String> variants) {
    Map<String, List<String>> map =
        new HashMap<String, List<String>>((words.size() + variants.size()) * 2);
    for (List<String> list : List.of(words, variants)) {
      for (String word : list) {
        map.computeIfAbsent(word.toLowerCase(Locale.ROOT), k -> new ArrayList<String>(1))
            .add(word);
      }
    }
    return map;
  }

  /** The words in dictionary order. */
  public static List<String> words() {
    return Holder.WORDS;
  }

  /**
   * Whether a string is a word: as written in the list or its variants, capitalized or in
   * capitals, or in any case if <code>ignoreCase</code>. The possessive <code>word's</code> of a
   * word is a word. The empty string counts as a word.
   */
  public static boolean contains(String str, boolean ignoreCase) {
    if (str.isEmpty()) {
      return true;
    }
    if (isListed(str, ignoreCase)) {
      return true;
    }
    int length = str.length();
    if (length > 2 && (str.charAt(length - 2) == '\'' || str.charAt(length - 2) == '’')
        && (str.charAt(length - 1) == 's' || str.charAt(length - 1) == 'S')) {
      return isListed(str.substring(0, length - 2), ignoreCase);
    }
    return false;
  }

  private static boolean isListed(String str, boolean ignoreCase) {
    List<String> entries = Holder.BY_LOWER_CASE.get(str.toLowerCase(Locale.ROOT));
    if (entries == null) {
      return false;
    }
    if (ignoreCase) {
      return true;
    }
    for (String entry : entries) {
      String capitalized = entry.substring(0, entry.offsetByCodePoints(0, 1))
          .toUpperCase(Locale.ROOT) + entry.substring(entry.offsetByCodePoints(0, 1));
      if (str.equals(entry) || str.equals(capitalized)
          || str.equals(entry.toUpperCase(Locale.ROOT))) {
        return true;
      }
    }
    return false;
  }

  private EnglishDictionary() {}
}
