package org.matheclipse.nlp.system;

import org.junit.jupiter.api.Test;

/** Words, sentences, stopwords and the English dictionary. */
public class TextFunctionsTest extends AbstractTestCase {

  @Test
  public void testTextWords() {
    // inner hyphens and apostrophes stay, punctuation at the ends goes
    check("TextWords(\"The quick-witted fox doesn't jump; it leaps over 3.5 fences!\")", //
        "{The,quick-witted,fox,doesn't,jump,it,leaps,over,3.5,fences}");
    check("TextWords(\"Alpha, beta... gamma!\", 2)", //
        "{Alpha,beta}");
    check("TextWords(\"x\", 0)", //
        "TextWords(x,0)");
    check("TextWords(\"  \")", //
        "{}");
    check("TextWords(42)", //
        "TextWords(42)");
    check("{WordCount(\"Red fish, blue fish - one fish, two fish.\"), WordCount(\"a - b -- c\"), "
        + "WordCount(\"\"), WordCount(\"well-known don't\")}", //
        "{8,3,0,2}");
  }

  @Test
  public void testTextSentences() {
    // titles, times and an ellipsis inside a sentence
    check("TextSentences(\"He met Dr. Brown at 5.30 p.m. on Monday. Was he late? No! "
        + "He waited... then left.\")", //
        "{He met Dr. Brown at 5.30 p.m. on Monday.,Was he late?,No!,He waited... then left.}");
    // a sentence goes on after a title, but not after other abbreviations before a capital or a
    // digit
    check("TextSentences(\"Mr. Smith and Prof. Lee met St. John. It costs approx. 5 dollars, "
        + "e.g. a coffee. Done.\")", //
        "{Mr. Smith and Prof.,Lee met St. John.,It costs approx.,5 dollars, e.g. a coffee.,Done.}");
    // closing quotes and brackets belong to the sentence; a single line break ends none, an
    // empty line ends a paragraph
    check("TextSentences(\"She said \\\"Stop.\\\" Then she left. (A note.) Next line\\n"
        + "without a period\\n\\nNew paragraph\")", //
        "{She said \"Stop.\",Then she left.,(A note.),Next line\n" //
            + "without a period,New paragraph}");
    // the last piece is the rest of the text
    check("TextSentences(\"One. Two. Three.\", 2)", //
        "{One.,Two. Three.}");
    check("TextSentences(\"no end mark\")", //
        "{no end mark}");
    check("TextSentences(42)", //
        "TextSentences(42)");
  }

  @Test
  public void testTextCases() {
    check("TextCases(\"Red fish. Blue fish.\", \"Sentence\", 1)", //
        "{Red fish.}");
    check("TextCases(\"Red fish. Blue fish.\", \"Word\")", //
        "{Red,fish,Blue,fish}");
    // digits joined by hyphens, number words; the exponent of 2.5e3 is no number
    check("TextCases(\"Dial 555-1234; total 1,250.75 euros at -3 degrees, 42 items, three cats "
        + "and 2.5e3 grams.\", \"Number\")", //
        "{555-1234,1,250.75,-3,42,three,2.5}");
    check("TextCases(\"Mail bob@example.org or ann.lee@mail.example.co.uk; see "
        + "https://example.com/a?b=1. Also www.example.net, ftp://files.example.com/x.\", "
        + "{\"EmailAddress\",\"URL\"})", //
        "<|EmailAddress->{bob@example.org,ann.lee@mail.example.co.uk},"
            + "URL->{https://example.com/a?b=1,www.example.net,ftp://files.example.com/x}|>");
    // an unknown type finds nothing
    check("TextCases(\"Red fish.\", \"Color\")", //
        "{}");
  }

  @Test
  public void testWordCounts() {
    // the most frequent first, equally frequent words by their last occurrence
    check("WordCounts(\"red fish blue fish one fish two fish red\")", //
        "<|fish->4,red->2,two->1,one->1,blue->1|>");
    check("WordCounts(\"Red fish red Fish\")", //
        "<|Fish->1,red->1,fish->1,Red->1|>");
    check("WordCounts(\"Red fish red Fish\", IgnoreCase->True)", //
        "<|fish->2,red->2|>");
    check("{WordCounts(\"a b a b a\", 2), WordCounts(\"a b\", 3)}", //
        "{<|{b,a}->2,{a,b}->2|>,<||>}");
    check("WordFrequency(\"red fish blue fish one fish\", \"fish\")", //
        "0.5");
    check("WordFrequency(\"Red fish red\", {\"red\",\"blue\"}, IgnoreCase->True)", //
        "<|red->0.666667,blue->0.0|>");
    check("{WordFrequency(\"Red fish red\", \"red\"), WordFrequency(\"\", \"a\")}", //
        "{0.333333,0.0}");
  }

  @Test
  public void testDeleteStopwords() {
    // the spaces and the punctuation between the words stay
    check("DeleteStopwords(\"The cat sat on the mat, and it wasn't happy.\")", //
        " cat sat   mat,    happy.");
    // the typographic apostrophe separates words
    check("DeleteStopwords(\"THE Cat would have been there, but It’s late; however, "
        + "nobody else came.\")", //
        " Cat    ,  ’s late; ,  else came.");
    check("DeleteStopwords({\"The\",\"cat\",\"is\",\"here\",\"THEY\"})", //
        "{cat}");
    check("DeleteStopwords(<|\"the\"->1|>)", //
        "DeleteStopwords(<|the->1|>)");
    check("DeleteStopwords(42)", //
        "DeleteStopwords(42)");
  }

  @Test
  public void testDictionary() {
    // as written, capitalized or in capitals
    check("{DictionaryWordQ(\"apple\"), DictionaryWordQ(\"Apple\"), DictionaryWordQ(\"APPLE\"), "
        + "DictionaryWordQ(\"aPPle\"), DictionaryWordQ(\"aPPle\", IgnoreCase->True)}", //
        "{True,True,True,False,True}");
    // a proper name is a word only capitalized
    check("{DictionaryWordQ(\"paris\"), DictionaryWordQ(\"Paris\"), DictionaryWordQ(\"PARIS\")}", //
        "{False,True,True}");
    // British spellings and possessives are words
    check("{DictionaryWordQ(\"cats\"), DictionaryWordQ(\"colour\"), DictionaryWordQ(\"dog's\"), "
        + "DictionaryWordQ(\"\"), DictionaryWordQ(\"two words\"), DictionaryWordQ(\"qzxv\")}", //
        "{True,True,True,True,False,False}");
    check("DictionaryLookup(\"zyg\" ~~ ___)", //
        "{zygote,zygotes,zygotic}");
    check("DictionaryLookup(\"cat*\", 3)", //
        "{cat,cataclysm,cataclysmal}");
    check("DictionaryLookup({\"English\", \"q\" ~~ __ ~~ \"z\"})", //
        "{quartz,quiz}");
    check("{DictionaryLookup(\"Aar\" ~~ ___), DictionaryLookup(\"Aar\" ~~ ___, IgnoreCase->True)}", //
        "{{Aaron},{aardvark,aardvarks,Aaron}}");
    // acronyms are not listed; 0 means all matches
    check("{DictionaryLookup(\"a\" ~~ ___, 4), DictionaryLookup(\"A\" ~~ ___, 2), "
        + "DictionaryLookup(\"a\", 0)}", //
        "{{a,aah,aardvark,aardvarks},{Aachen,Aaliyah},{a}}");
    check("DictionaryLookup(\"x\", Language->\"French\")", //
        "DictionaryLookup(x,Language->French)");
  }
}
