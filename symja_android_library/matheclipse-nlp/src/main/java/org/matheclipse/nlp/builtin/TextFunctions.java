package org.matheclipse.nlp.builtin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.matheclipse.core.builtin.StringFunctions;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.nlp.text.EnglishDictionary;

/**
 * Words and sentences of English text: <code>TextWords</code>, <code>TextSentences</code>,
 * <code>TextCases</code>, <code>WordCount</code>, <code>WordCounts</code>,
 * <code>WordFrequency</code>, <code>DeleteStopwords</code>, and the dictionary functions
 * <code>DictionaryLookup</code> and <code>DictionaryWordQ</code>.
 *
 * <p>
 * A word is a run of characters between white space with the characters that are neither letters
 * nor digits cut off at both ends, so that inner hyphens and apostrophes stay (<code>"don't"</code>,
 * <code>"YT-1300"</code>). A sentence ends after a period, question mark or exclamation mark that
 * white space and no lower case letter follow, except after a title like <code>Dr.</code>, and at
 * an empty line.
 */
public class TextFunctions {

  public static void initialize() {
    S.TextWords.setEvaluator(new TextWords());
    S.TextSentences.setEvaluator(new TextSentences());
    S.TextCases.setEvaluator(new TextCases());
    S.WordCount.setEvaluator(new WordCount());
    S.WordCounts.setEvaluator(new WordCounts());
    S.WordFrequency.setEvaluator(new WordFrequency());
    S.DeleteStopwords.setEvaluator(new DeleteStopwords());
    S.DictionaryLookup.setEvaluator(new DictionaryLookup());
    S.DictionaryWordQ.setEvaluator(new DictionaryWordQ());
  }

  // ------------------------------------------------------------ words and sentences

  /** Whether a code point is a letter or a digit. */
  private static boolean isLetterOrDigit(int codePoint) {
    return Character.isLetterOrDigit(codePoint);
  }

  /** The words of a text. */
  public static List<String> words(String text) {
    List<String> words = new ArrayList<String>();
    for (String token : text.trim().split("\\s+")) {
      int start = 0;
      int end = token.length();
      while (start < end && !isLetterOrDigit(token.codePointAt(start))) {
        start += Character.charCount(token.codePointAt(start));
      }
      while (end > start && !isLetterOrDigit(token.codePointBefore(end))) {
        end -= Character.charCount(token.codePointBefore(end));
      }
      if (start < end) {
        words.add(token.substring(start, end));
      }
    }
    return words;
  }

  /** The titles before a name, after whose period a sentence goes on. */
  private static final Set<String> TITLES = Set.of("Mr", "Mrs", "Ms", "Dr", "St", "Jr", "Sr");

  /** The characters that end a sentence. */
  private static final String SENTENCE_ENDS = ".?!…";

  /** The closing quotes and brackets that belong to the sentence they follow. */
  private static final String CLOSERS = ")]}\"'”’»";

  /** The sentences of a text, without the white space around them. */
  public static List<String> sentences(String text) {
    return sentences(text, -1);
  }

  /**
   * The sentences of a text, without the white space around them. A sentence ends after a run of
   * <code>.</code>, <code>?</code>, <code>!</code> or <code>…</code> and the closing quotes and
   * brackets after it, when white space and then no lower case letter follow and the period does
   * not end a title (<code>Mr.</code>, <code>Dr.</code>, ...) or an initial; and at an empty line.
   * A single line break does not end a sentence.
   *
   * @param text the text
   * @param max the largest number of pieces, the last of them the rest of the text; all sentences
   *        if <code>max</code> is negative
   */
  public static List<String> sentences(String text, int max) {
    List<String> sentences = new ArrayList<String>();
    int length = text.length();
    int start = 0;
    int i = 0;
    while (i < length && (max < 0 || sentences.size() < max - 1)) {
      char c = text.charAt(i);
      if (c == '\n') {
        int j = i + 1;
        while (j < length && (text.charAt(j) == ' ' || text.charAt(j) == '\t'
            || text.charAt(j) == '\r')) {
          j++;
        }
        if (j < length && text.charAt(j) == '\n') {
          // an empty line ends a paragraph
          addSentence(sentences, text, start, i);
          start = skipWhitespace(text, j);
          i = start;
          continue;
        }
        i++;
        continue;
      }
      if (SENTENCE_ENDS.indexOf(c) < 0) {
        i++;
        continue;
      }
      int end = i;
      while (end < length && SENTENCE_ENDS.indexOf(text.charAt(end)) >= 0) {
        end++;
      }
      int close = end;
      while (close < length && CLOSERS.indexOf(text.charAt(close)) >= 0) {
        close++;
      }
      if (close == length || !Character.isWhitespace(text.charAt(close))) {
        // the end of the text, or a period inside a number or an abbreviation like "e.g."
        i = end;
        continue;
      }
      int next = skipWhitespace(text, close);
      if (next == length || Character.isLowerCase(text.codePointAt(next))
          || (c == '.' && end == i + 1 && close == end && isTitleOrInitial(text, i))) {
        i = end;
        continue;
      }
      addSentence(sentences, text, start, close);
      start = next;
      i = next;
    }
    addSentence(sentences, text, start, length);
    return sentences;
  }

  private static int skipWhitespace(String text, int index) {
    while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
      index++;
    }
    return index;
  }

  private static void addSentence(List<String> sentences, String text, int start, int end) {
    if (start < end) {
      String sentence = text.substring(start, end).strip();
      if (!sentence.isEmpty()) {
        sentences.add(sentence);
      }
    }
  }

  /** Whether the period at <code>index</code> ends a title or a single capital letter. */
  private static boolean isTitleOrInitial(String text, int index) {
    int start = index;
    while (start > 0 && Character.isLetter(text.charAt(start - 1))) {
      start--;
    }
    if (start == index) {
      return false;
    }
    String word = text.substring(start, index);
    return TITLES.contains(word)
        || (word.length() == 1 && Character.isUpperCase(word.charAt(0)));
  }

  /** The first <code>n</code> items, all of them if <code>n</code> is negative. */
  private static IAST strings(List<String> items, int n) {
    int count = n < 0 ? items.size() : Math.min(n, items.size());
    IASTAppendable result = F.ListAlloc(count);
    for (int i = 0; i < count; i++) {
      result.append(F.stringx(items.get(i)));
    }
    return result;
  }

  /**
   * The count <code>n</code> of the second argument of <code>f(text, n)</code>, <code>-1</code>
   * without one, or <code>Integer.MIN_VALUE</code> after the message <code>intp</code>.
   */
  private static int count(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2) {
      return -1;
    }
    int n = ast.arg2().toIntDefault();
    if (n <= 0) {
      // Positive integer expected at position `2` in `1`.
      Errors.printMessage(ast.topHead(), "intp", F.List(ast, F.C2), engine);
      return Integer.MIN_VALUE;
    }
    return n;
  }

  private abstract static class TextEvaluator extends AbstractFunctionEvaluator {

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>TextWords(text)</code> - the words of a text; <code>TextWords(text, n)</code> - the first
   * <code>n</code> of them.
   */
  private static class TextWords extends TextEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isString()) {
        // String expected at position `1` in `2`.
        return Errors.printMessage(ast.topHead(), "string", F.List(F.C1, ast), engine);
      }
      int n = count(ast, engine);
      return n == Integer.MIN_VALUE ? F.NIL : strings(words(ast.arg1().toString()), n);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>TextSentences(text)</code> - the sentences of a text;
   * <code>TextSentences(text, n)</code> - the first <code>n - 1</code> sentences and the rest of
   * the text.
   */
  private static class TextSentences extends TextEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isString()) {
        // String expected at position `1` in `2`.
        return Errors.printMessage(ast.topHead(), "string", F.List(F.C1, ast), engine);
      }
      int n = count(ast, engine);
      return n == Integer.MIN_VALUE ? F.NIL : strings(sentences(ast.arg1().toString(), n), -1);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** The number words; runs of them joined by hyphens or spaces are one number. */
  private static final String NUMBER_WORD = "(?:zero|one|two|three|four|five|six|seven|eight"
      + "|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen"
      + "|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety|hundred|thousand|million"
      + "|billion|trillion)";

  /**
   * A number: digits with an optional sign, groups of three digits separated by commas or groups
   * of digits joined by hyphens (<code>555-1234</code>), and decimals; or number words. Digits
   * that follow a letter belong to a word and are no number.
   */
  private static final Pattern NUMBER = Pattern.compile( //
      "(?<![\\p{L}\\p{N}_.,])[-+]?(?:\\d{1,3}(?:,\\d{3})+|\\d+(?:-\\d+)*)(?:\\.\\d+)?" //
          + "|(?i:\\b" + NUMBER_WORD + "(?:[- ]" + NUMBER_WORD + ")*\\b)");

  private static final Pattern EMAIL_ADDRESS =
      Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}");

  private static final Pattern URL =
      Pattern.compile("(?:https?|ftp)://[^\\s<>\"]+|www\\.[^\\s<>\"]+");

  /** The matches of a regular expression, a final period or comma of a URL cut off. */
  private static List<String> matches(Pattern pattern, String text) {
    List<String> result = new ArrayList<String>();
    Matcher matcher = pattern.matcher(text);
    while (matcher.find()) {
      String match = matcher.group();
      if (pattern == URL) {
        match = match.replaceFirst("[.,;:!?)]+$", "");
      }
      result.add(match);
    }
    return result;
  }

  /**
   * The text units of a type, none for an unknown string type, or <code>null</code> if the type
   * is no string.
   */
  private static List<String> textCases(String text, IExpr type) {
    if (!type.isString()) {
      return null;
    }
    switch (type.toString()) {
      case "Word":
        return words(text);
      case "Sentence":
        return sentences(text);
      case "Number":
        return matches(NUMBER, text);
      case "EmailAddress":
        return matches(EMAIL_ADDRESS, text);
      case "URL":
        return matches(URL, text);
      default:
        return List.of();
    }
  }

  /**
   * <code>TextCases(text, type)</code> - the units of a type in a text: <code>"Word"</code>,
   * <code>"Sentence"</code>, <code>"Number"</code>, <code>"EmailAddress"</code> or
   * <code>"URL"</code>; <code>TextCases(text, type, n)</code> - the first <code>n</code>;
   * <code>TextCases(text, {type1, type2, ...})</code> - an association of the units of each type.
   */
  private static class TextCases extends TextEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isString()) {
        return F.NIL;
      }
      String text = ast.arg1().toString();
      int n = -1;
      if (ast.argSize() == 3) {
        n = ast.arg3().toIntDefault();
        if (n <= 0) {
          // Positive integer expected at position `2` in `1`.
          return Errors.printMessage(ast.topHead(), "intp", F.List(ast, F.C3), engine);
        }
      }
      IExpr type = ast.arg2();
      if (type.isList()) {
        IASTAppendable rules = F.ListAlloc(type.argSize());
        for (IExpr t : (IAST) type) {
          List<String> units = textCases(text, t);
          if (units == null) {
            return F.NIL;
          }
          rules.append(F.Rule(t, strings(units, n)));
        }
        return F.assoc(rules);
      }
      List<String> units = textCases(text, type);
      return units == null ? F.NIL : strings(units, n);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /** <code>WordCount(text)</code> - the number of words of a text. */
  private static class WordCount extends TextEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isString()) {
        return F.NIL;
      }
      return F.ZZ(words(ast.arg1().toString()).size());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private abstract static class TextOptionEvaluator extends AbstractFunctionOptionEvaluator {

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>WordCounts(text)</code> - an association of the words of a text and how often each
   * occurs, the most frequent first and of equally frequent words the one that occurs last first;
   * <code>WordCounts(text, n)</code> - of the sequences of <code>n</code> consecutive words, keyed
   * by the list of the words. <code>IgnoreCase -&gt; True</code> counts the words in lower case.
   */
  private static class WordCounts extends TextOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (!ast.arg1().isString()) {
        return F.NIL;
      }
      String text = ast.arg1().toString();
      if (options[0].isTrue()) {
        text = text.toLowerCase(Locale.ROOT);
      }
      int n = 1;
      if (argSize == 2) {
        n = ast.arg2().toIntDefault();
        if (n <= 0) {
          // Positive integer expected at position `2` in `1`.
          return Errors.printMessage(S.WordCounts, "intp", F.List(ast, F.C2), engine);
        }
      }
      List<String> words = words(text);
      // key -> {count, last position}
      Map<List<String>, int[]> counts = new LinkedHashMap<List<String>, int[]>();
      for (int i = 0; i + n <= words.size(); i++) {
        int[] entry = counts.computeIfAbsent(words.subList(i, i + n), k -> new int[2]);
        entry[0]++;
        entry[1] = i;
      }
      List<Map.Entry<List<String>, int[]>> entries =
          new ArrayList<Map.Entry<List<String>, int[]>>(counts.entrySet());
      entries.sort((a, b) -> a.getValue()[0] != b.getValue()[0]
          ? Integer.compare(b.getValue()[0], a.getValue()[0])
          : Integer.compare(b.getValue()[1], a.getValue()[1]));
      IASTAppendable rules = F.ListAlloc(entries.size());
      for (Map.Entry<List<String>, int[]> entry : entries) {
        IExpr key = argSize == 2 ? strings(entry.getKey(), -1) : F.stringx(entry.getKey().get(0));
        rules.append(F.Rule(key, F.ZZ(entry.getValue()[0])));
      }
      return F.assoc(rules);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, new IBuiltInSymbol[] {S.IgnoreCase}, new IExpr[] {S.False});
    }
  }

  /**
   * <code>WordFrequency(text, word)</code> - the fraction of the words of a text that are
   * <code>word</code>; <code>WordFrequency(text, {word1, word2, ...})</code> - an association of the
   * fractions. <code>IgnoreCase -&gt; True</code> compares in lower case.
   */
  private static class WordFrequency extends TextOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (!ast.arg1().isString()) {
        return F.NIL;
      }
      boolean ignoreCase = options[0].isTrue();
      Map<String, Integer> counts = new HashMap<String, Integer>();
      List<String> words = words(ast.arg1().toString());
      for (String word : words) {
        counts.merge(ignoreCase ? word.toLowerCase(Locale.ROOT) : word, 1, Integer::sum);
      }
      int total = words.size();
      java.util.function.Function<String, IExpr> frequency = word -> {
        Integer count = counts.get(ignoreCase ? word.toLowerCase(Locale.ROOT) : word);
        return F.num(total == 0 || count == null ? 0.0 : (double) count / total);
      };
      IExpr target = ast.arg2();
      if (target.isString()) {
        return frequency.apply(target.toString());
      }
      if (target.isList() && ((IAST) target).forAll(x -> x.isString())) {
        IASTAppendable rules = F.ListAlloc(target.argSize());
        for (IExpr word : (IAST) target) {
          rules.append(F.Rule(word, frequency.apply(word.toString())));
        }
        return F.assoc(rules);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, new IBuiltInSymbol[] {S.IgnoreCase}, new IExpr[] {S.False});
    }
  }

  // ------------------------------------------------------------ stopwords

  /**
   * The English stopwords: the digits, articles, pronouns, prepositions, conjunctions, common
   * adverbs and the forms of the common auxiliary and modal verbs, with their contractions.
   */
  private static final Set<String> STOPWORDS = Set.of("0", "1", "2", "3", "4", "5", "6", "7",
      "8", "9", "across", "almost", "alone", "along", "already", "also", "although", "always",
      "among", "another", "anybody", "anyone", "anything", "anywhere", "around", "away", "either",
      "ever", "every", "everybody", "everyone", "everything", "everywhere", "however", "may",
      "might", "must", "neither", "nobody", "none", "nothing", "nowhere", "often", "perhaps",
      "rather", "shall", "since", "somebody", "someone", "something", "somewhere", "though",
      "thus", "toward", "towards", "upon", "whether", "will", "within", "without", "yet", //
      "a", "about", "above", "after", "again",
      "against", "all", "am", "an", "and", "any", "are", "aren't", "as", "at", "be", "because",
      "been", "before", "being", "below", "between", "both", "but", "by", "can", "can't",
      "cannot", "could", "couldn't", "did", "didn't", "do", "does", "doesn't", "doing", "don't",
      "down", "during", "each", "few", "for", "from", "further", "had", "hadn't", "has", "hasn't",
      "have", "haven't", "having", "he", "he'd", "he'll", "he's", "her", "here", "here's", "hers",
      "herself", "him", "himself", "his", "how", "how's", "i", "i'd", "i'll", "i'm", "i've", "if",
      "in", "into", "is", "isn't", "it", "it's", "its", "itself", "let's", "me", "more", "most",
      "mustn't", "my", "myself", "no", "nor", "not", "of", "off", "on", "once", "only", "or",
      "other", "ought", "our", "ours", "ourselves", "out", "over", "own", "same", "shan't", "she",
      "she'd", "she'll", "she's", "should", "shouldn't", "so", "some", "such", "than", "that",
      "that's", "the", "their", "theirs", "them", "themselves", "then", "there", "there's",
      "these", "they", "they'd", "they'll", "they're", "they've", "this", "those", "through", "to",
      "too", "under", "until", "up", "very", "was", "wasn't", "we", "we'd", "we'll", "we're",
      "we've", "were", "weren't", "what", "what's", "when", "when's", "where", "where's", "which",
      "while", "who", "who's", "whom", "why", "why's", "with", "won't", "would", "wouldn't", "you",
      "you'd", "you'll", "you're", "you've", "your", "yours", "yourself", "yourselves");

  /** Whether a word is a stopword in any case. */
  private static boolean isStopword(String word) {
    return STOPWORDS.contains(word.toLowerCase(Locale.ROOT));
  }

  /**
   * Whether a code point belongs to a word for <code>DeleteStopwords</code>: letters, digits and
   * the straight apostrophe. The typographic apostrophe separates words.
   */
  private static boolean isWordCharacter(int codePoint) {
    return isLetterOrDigit(codePoint) || codePoint == '\'';
  }

  /**
   * <code>DeleteStopwords(text)</code> - the text without its stopwords; the white space and the
   * punctuation between the words stay. <code>DeleteStopwords({word1, word2, ...})</code> - the
   * words that are no stopwords.
   */
  private static class DeleteStopwords extends TextEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isString()) {
        String text = arg1.toString();
        StringBuilder result = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
          int codePoint = text.codePointAt(i);
          if (!isWordCharacter(codePoint)) {
            result.appendCodePoint(codePoint);
            i += Character.charCount(codePoint);
            continue;
          }
          int end = i;
          while (end < text.length() && isWordCharacter(text.codePointAt(end))) {
            end += Character.charCount(text.codePointAt(end));
          }
          String word = text.substring(i, end);
          if (!isStopword(word)) {
            result.append(word);
          }
          i = end;
        }
        return F.stringx(result.toString());
      }
      if (arg1.isList() && ((IAST) arg1).forAll(x -> x.isString())) {
        return ((IAST) arg1).filter(F.ListAlloc(arg1.argSize()), x -> !isStopword(x.toString()));
      }
      // String or list of strings expected at position `1` in `2`.
      return Errors.printMessage(S.DeleteStopwords, "strse", F.List(F.C1, ast), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  // ------------------------------------------------------------ dictionary

  /**
   * Whether the options select the English dictionary: <code>Language -&gt; "English"</code> or
   * <code>Automatic</code>.
   */
  private static boolean isEnglish(IExpr language) {
    return language == S.Automatic || language.isString("English");
  }

  /**
   * <code>DictionaryLookup(patt)</code> - the words of the English dictionary that match the
   * string pattern <code>patt</code>; <code>DictionaryLookup(patt, n)</code> - the first
   * <code>n</code>, all of them for <code>n = 0</code>; <code>DictionaryLookup()</code> - all
   * words. <code>{"English", patt}</code> names the language with the pattern.
   */
  private static class DictionaryLookup extends TextOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      List<String> words = EnglishDictionary.words();
      if (argSize == 0) {
        return strings(words, -1);
      }
      IExpr pattern = ast.arg1();
      if (pattern.isList2() && pattern.first().isString()) {
        if (!pattern.first().isString("English")) {
          return F.NIL;
        }
        pattern = pattern.second();
      }
      int n = -1;
      if (argSize == 2) {
        IExpr arg2 = ast.arg2();
        if (arg2.isRuleAST()) {
          // Unknown option `1` in `2`.
          return Errors.printMessage(S.DictionaryLookup, "optx", F.List(arg2.first(), ast),
              engine);
        }
        n = arg2.toIntDefault();
        if (n < 0) {
          return F.NIL;
        }
        if (n == 0) {
          n = -1;
        }
      }
      Predicate<String> matcher =
          StringFunctions.stringMatcher(pattern, options[0].isTrue(), ast, engine);
      if (matcher == null) {
        return F.NIL;
      }
      List<String> result = new ArrayList<String>();
      for (int i = 0; i < words.size() && (n < 0 || result.size() < n); i++) {
        if ((i & 0xFFF) == 0) {
          engine.checkTimeLimit();
        }
        if (matcher.test(words.get(i))) {
          result.add(words.get(i));
        }
      }
      return strings(result, -1);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.IgnoreCase, S.False);
    }
  }

  /**
   * <code>DictionaryWordQ(word)</code> - whether a string is a word of the English dictionary as
   * written there, capitalized or in capitals; with <code>IgnoreCase -&gt; True</code> in any case.
   */
  private static class DictionaryWordQ extends TextOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (!ast.arg1().isString() || !isEnglish(options[1])) {
        return F.NIL;
      }
      return F.booleSymbol(EnglishDictionary.contains(ast.arg1().toString(), options[0].isTrue()));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, new IBuiltInSymbol[] {S.IgnoreCase, S.Language},
          new IExpr[] {S.False, S.Automatic});
    }
  }

  private TextFunctions() {}
}
