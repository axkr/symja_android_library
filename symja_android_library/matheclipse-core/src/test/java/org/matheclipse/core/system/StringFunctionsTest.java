package org.matheclipse.core.system;

import java.io.File;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;

/** Tests for string functions */
public class StringFunctionsTest extends ExprEvaluatorTestCase {

  /**
   * The longest common contiguous run and its spans; among equal runs the one starting first in the
   * longer argument wins.
   */
  @Test
  public void testLongestCommonSubsequencePositions() {
    check("LongestCommonSubsequencePositions(\"klmnop\", \"zmnoz\")", //
        "{{3,5},{2,4}}");
    check("LongestCommonSubsequencePositions({u, v, 7, w}, {w, 7})", //
        "{{3,3},{2,2}}");
    // the second argument is longer: its first run decides
    check("{LongestCommonSubsequence(\"rs\", \"stttr\"), LongestCommonSubsequencePositions(\"rs\", \"stttr\")}", //
        "{s,{{2,2},{1,1}}}");
    check("{LongestCommonSubsequence(\"pqttrs\", \"rsuupq\"), LongestCommonSubsequencePositions(\"pqttrs\", \"rsuupq\")}", //
        "{pq,{{1,2},{5,6}}}");
    check("LongestCommonSubsequencePositions(\"abc\", \"def\")", //
        "{}");
    check("LongestCommonSubsequencePositions(x, \"def\")", //
        "LongestCommonSubsequencePositions(x,def)");
  }

  /**
   * Strings are ordered by their letters and digits first, then by accents, punctuation and case.
   */
  @Test
  public void testStringCollation() {
    check("Sort({\"q\", \"P\", \"p\", \"-p\", \"p?\", \"p.q\", \"pq\", \"pQ\", \"Pq\", \"pq,\", \"7\", \"70\", \"8\", \".z\", \"y\", \"\", \" \"}) // InputForm", //
        "{\"\",\" \",\"7\",\"70\",\"8\",\"-p\",\"p\",\"P\",\"p?\",\"p.q\",\"pq\",\"pQ\",\"Pq\",\"pq,\",\"q\",\"y\",\".z\"}");
    check("Sort({\"o\", \"\u00F6\", \"n\", \"$\", \"m$\", \"mn\"}) // InputForm", //
        "{\"mn\",\"m$\",\"n\",\"o\",\"\u00F6\",\"$\"}");
    check("Sort({\"..\", \"!\", \" \", \".\"}) // InputForm", //
        "{\"!\",\".\",\" \",\"..\"}");
    // other characters than ASCII punctuation count, after the letters
    check("Sort({\"m\u2022n\", \"mn\", \"m+n\", \"m\u20ACn\", \"m n\", \"\u03B3\", \"y\"}) // InputForm", //
        "{\"m+n\",\"m n\",\"mn\",\"m\u2022n\",\"m\u20ACn\",\"y\",\"\u03B3\"}");
    check("{Order(\".k\", \"j.k\"), Order(\"j\", \"J\"), Order(\"K\", \"j\"), OrderedQ({\"j\", \"K\", \"l\"}), Union({\"K\", \"j\", \"J\", \"k\"})}", //
        "{-1,1,-1,True,{j,J,k,K}}");
  }

  @Test
  public void testCreateUUID() {
    // check("CreateUUID()", //
    // "a13f186a-e9a3-4636-9e97-d0b3cbe7ada3");
    // check("CreateUUID(\"test-\")", //
    // "test-8029ae50-5db7-4bda-80e5-56eab144f5da");
    // check("FromDigits(StringReplace(CreateUUID(), \"-\" -> \"\"), 16)", //
    // "23546719887081055193239286128317645994");
  }

  @Test
  public void testBackspaceAndFormFeedEscapes() {
    // \b and \f in a string literal are the characters 8 and 12
    check("ToCharacterCode(\"p\\bq\\fr\")", //
        "{112,8,113,12,114}");
    // InputForm and FullForm write them back as escapes
    check("ToString(FromCharacterCode({12, 65, 8}), InputForm)", //
        "\"\\fA\\b\"");
    check("FullForm(FromCharacterCode({66, 8, 12}))", //
        "\"B\\b\\f\"");
  }

  @Test
  public void testControlCharacterEscapes() {
    // control characters are written as three digit octal codes, the escape character by name
    check("ToString(FullForm(FromCharacterCode({1, 27, 30, 127, 66})))", //
        "\"\\001\\[RawEscape]\\036\\177B\"");
    check("ToString(FromCharacterCode({7, 10, 13}), InputForm)", //
        "\"\\007\\n\\r\"");
    // and read back
    check("ToCharacterCode(\"x\\001y\\036z\\177\\[RawEscape]\")", //
        "{120,1,121,30,122,127,27}");
    check("ToCharacterCode(ToExpression(ToString(FromCharacterCode({2, 9, 27, 127, 3}), InputForm)))", //
        "{2,9,27,127,3}");
  }

  @Test
  public void testLinearBoxSyntaxInStrings() {
    // an operator of the linear box syntax stays in the string
    check("ToCharacterCode(\"\\!\\(q\\_3\\)\") // Length", //
        "7");
    check("ToString(\"\\!\\(q\\_3\\)\", InputForm)", //
        "\"\\!\\(q\\_3\\)\"");
    check("ToExpression(\"\\!\\(q\\_3\\)\")", //
        "Subscript(q,3)");
  }

  @Test
  public void testMachineRealDisplayRounding() {
    // the shortest decimal digits are rounded half up, not the binary value
    check("{ToString(0.4567885), ToString(-0.4567885), ToString(2.3456785*^-9)}", //
        "{0.456789,-0.456789,2.34568*10^-9}");
    // a carry into a new leading digit moves the exponent
    check("{ToString(N(39999999/40, 3)), ToString(-99999.99*^7)}", //
        "{1.*10^6,-1.*10^12}");
    check("ToString(7.2500065*^11, TeXForm)", //
        "7.25001\\times 10^{11}");
    check("ToString(4.15*^7, TeXForm)", //
        "4.15\\times 10^7");
  }

  @Test
  public void testQuantityStrings() {
    check("ToString(Quantity(37, \"Minutes\"))", "37 minutes");
    check("ToString(Quantity(37, \"Minutes\"), OutputForm)", "37 minutes");
    check("ToString(Quantity(37, \"Minutes\"), FormatType -> OutputForm)", "37 minutes");
    check("TextString(Quantity(37, \"Minutes\"))", "37 min");
    check("\"Saved \" <> TextString(Quantity(37, \"Minutes\")) <> \" ago\"", "Saved 37 min ago");
    check("{StringQ(ToString(Quantity(37, \"Minutes\"))), "
        + "StringQ(TextString(Quantity(37, \"Minutes\")))}", "{True,True}");
    check("ToString /@ {Quantity(1, \"Minutes\"), Quantity(-1, \"Minutes\"), "
        + "Quantity(0, \"Minutes\")}", "{1 minute,-1 minute,0 minutes}");
    check("TextString({Quantity(37, \"Minutes\"), Quantity(2, \"Meters\")})", "{37 min, 2 m}");
    check("ToString({Quantity(37, \"Minutes\"), Quantity(2, \"Meters\")})", "{37 minutes,2 meters}");
    check("TextString(<|\"age\" -> Quantity(37, \"Minutes\")|>)", "<|age -> 37 min|>");
    check("TextString(Quantity(1/2, \"Hours\"))", "0.5 h");
    check("TextString(Quantity(5, \"Meters\"/\"Seconds\"))", "5 m/s");
    check("ToString(Quantity(5, \"Meters\"/\"Seconds\"))", "5 meters per second");
    check("q = Quantity(37, \"Minutes\"); ToExpression(ToString(q, InputForm)) === q", "True");
    check("TextString(Round(DateObject({2026,11,29,12,37,0}) "
        + "- DateObject({2026,11,29,12,0,0})))", "37 min");
  }

  @Test
  public void testQuantityStringsAreParenthesized() {
    check("ToString(Quantity(3, \"Meters\")^n)", "(3 meters)^n");
    check("ToString(Quantity(c+d, \"Meters\"))", "(c+d) meters");
    check("ToString(Quantity(1+I, \"Meters\"))", "(1+I) meters");
    check("ToString(Quantity(-1/2, \"Meters\"))", "-1/2 meters");
    check("ToString(Quantity(c+d, \"Meters\"), OutputForm)", "(c+d) meters");
  }

  @Test
  public void testTextStringOfLargeMachineReals() {
    // all integer digits below 10^16, six significant digits padded with zeros from there on
    check("{TextString(4567890.), TextString(-2.5*^12), TextString(4567890.25), TextString(3.14159265*^19), TextString(87654.)}", //
        "{4567890.,-2500000000000.,4567890.,31415900000000000000.,87654.0}");
    // a small nonzero machine real is written without a power of ten too
    check("{TextString(2.75*^-9), TextString(-4.125*^-7), TextString(0.0)}", //
        "{0.00000000275,-0.0000004125,0.0}");
  }

  @Test
  public void testIntegerStringRomanThousandsUnderABar() {
    check("{IntegerString(4888, \"Roman\"), IntegerString(-2024, \"Roman\")}", //
        "{MMMMDCCCLXXXVIII,MMXXIV}");
    // the thousands above the plain M are a numeral under a bar
    check("ToString({IntegerString(7000, \"Roman\"), IntegerString(48002, \"Roman\"), IntegerString(6000000, \"Roman\")}, InputForm)", //
        "{\"\\!\\(\\(\\\"V\\\"\\)\\&_\\)MM\","
            + "\"\\!\\(\\(\\\"XLV\\\"\\)\\&_\\)MMMII\","
            + "\"\\!\\(\\(\\(\\(\\\"V\\\"\\)\\&_\\)\\)\\&_\\)\\!\\(\\(\\\"M\\\"\\)\\&_\\)\"}");
    // a number which is no integer is reported, a symbol is not
    check("IntegerString(3/4, \"Roman\")", //
        "IntegerString(3/4,Roman)");
    check("{Check(IntegerString(0.5, 16), m), Check(IntegerString(y, 16), m)}", //
        "{m,IntegerString(y,16)}");
  }

  @Test
  public void testIntegerString() {
    check("IntegerString(255, 16) // InputForm", //
        "\"ff\"");
    check("IntegerString(-37) // InputForm", //
        "\"37\"");
    check("IntegerString(7, 2, 8) // InputForm", //
        "\"00000111\"");
    check("IntegerString(12345, 10, 3) // InputForm", //
        "\"345\"");
    check("IntegerString({5, 10}, 2) // InputForm", //
        "{\"101\",\"1010\"}");
    check("IntegerString(2^70, 36) // InputForm", //
        "\"6x5kxtvuwilukg\"");
    check("{IntegerString(1994, \"Roman\"), IntegerString(3888, \"Roman\")} // InputForm", //
        "{\"MCMXCIV\",\"MMMDCCCLXXXVIII\"}");
    check("IntegerString(-2026, \"Roman\") // InputForm", //
        "\"MMXXVI\"");
  }

  @Test
  public void testStringPadLeftRight() {
    check("StringPadLeft(\"abc\", 6) // InputForm", //
        "\"   abc\"");
    check("StringPadRight(\"abc\", 6) // InputForm", //
        "\"abc   \"");
    check("StringPadLeft(\"abcdef\", 3) // InputForm", //
        "\"def\"");
    check("StringPadRight(\"abcdef\", 3) // InputForm", //
        "\"abc\"");
    check("StringPadLeft(\"7\", 3, \"0\") // InputForm", //
        "\"007\"");
    // the repetitions are lined up with the left end of the finished string (Mathematica)
    check("StringPadRight(\"abc\", 8, \"xy\") // InputForm", //
        "\"abcyxyxy\"");
    check("StringPadLeft({\"a\", \"bbb\", \"cc\"}) // InputForm", //
        "{\"  a\",\"bbb\",\" cc\"}");
    check("StringPadRight({\"a\", \"bbb\"}, 4, \".\") // InputForm", //
        "{\"a...\",\"bbb.\"}");
  }

  @Test
  public void testEditDistance() {
    check("EditDistance(\"kitten\", \"kitchen\")", //
        "2");
    check("EditDistance(\"abc\", \"ac\")", //
        "1");
    check("EditDistance(\"azbc\", \"abxyc\")", //
        "3");
    check("EditDistance(\"time\", \"Thyme\" )", //
        "3");
    check("EditDistance(\"time\", \"Thyme\", IgnoreCase -> True)", //
        "2");
  }

  /**
   * The separator as it has to be written inside a Symja string literal. On Windows that is a
   * backslash, which the Symja parser reads as an escape, so it is doubled there.
   */
  private static String sepIn() {
    return File.separatorChar == '\\' ? "\\\\" : "/";
  }

  /** The separator as it comes back out in the result. */
  private static String sepOut() {
    return File.separator;
  }

  /**
   * <code>FileNameDrop</code> splits on {@link File#separatorChar}, so both the input and the
   * expected result are built from the platform's own separator. Hard coded backslashes are why
   * this used to sit behind an <code>os.name</code> check and run on Windows only.
   */
  @Test
  public void testFileNameDrop() {
    final String i = sepIn();
    final String o = sepOut();
    final String path = "\"" + i + "a" + i + "b" + i + "c\"";

    check("FileNameDrop(" + path + ")", //
        o + "a" + o + "b");

    check("FileNameDrop(" + path + ", 2)", //
        "b" + o + "c");
    check("FileNameDrop(" + path + ", 3)", //
        "c");
    check("FileNameDrop(" + path + ", 4)", //
        "");
    check("FileNameDrop(" + path + ", -1)", //
        o + "a" + o + "b");
    check("FileNameDrop(" + path + ", -2)", //
        o + "a");
    check("FileNameDrop(" + path + ", -3)", //
        o);
    check("FileNameDrop(" + path + ", -4)", //
        "");
    check("FileNameDrop({" + path + ", " + path + "}, 2)", //
        "{b" + o + "c,b" + o + "c}");
  }

  @Test
  public void testFileNameJoin() {
    check("FileNameJoin({\"a\",\"b\",\"c\"})", //
        "a" + sepOut() + "b" + sepOut() + "c");
  }

  /** <code>FileNameTake</code> tries "/" before the platform separator, so this is platform free. */
  @Test
  public void testFileNameTake() {
    check("FileNameTake(\"/a/b/c.txt\")", //
        "c.txt");
    // the segments are taken like elements by Take; the root of an absolute name is one of them
    check("{FileNameTake(\"/u/v/w.dat\", 1), FileNameTake(\"/u/v/w.dat\", 3), FileNameTake(\"/u/v/w.dat\", -1), FileNameTake(\"/u/v/w.dat\", {3}), FileNameTake(\"/u/v/w.dat\", {2, 3}), FileNameTake(\"u/v/\", 1), FileNameTake(\"/u/v/w.dat\", {9})} // InputForm", //
        "{\"/\",\"/u/v\",\"w.dat\",\"v\",\"u/v\",\"u\",\"\"}");
  }

  @Test
  public void testFromLetterNumber() {
    check("FromLetterNumber({1,4,10,17})", //
        "{a,d,j,q}");
    check("FromLetterNumber(26, \"Dutch\")", //
        "ij");
    check("FromLetterNumber(-2, \"Dutch\")", //
        "ij");
    check("FromLetterNumber(-1, \"Greek\")", //
        "ω");
    check("FromLetterNumber(10000)", //
        "Missing(NotApplicable)");
  }

  @Test
  public void testHammingDistance() {
    check("HammingDistance(\"time\", \"dime\")", //
        "1");
    check("HammingDistance(\"TIME\", \"dime\", IgnoreCase -> True)", //
        "1");
    check("HammingDistance({1, 0, 0, 1, 1}, {0, 0, 1, 0, 1})", //
        "3");
    check("HammingDistance({0, 1,-1, 0, 0, 1, 0}, {1, 1, 0, 0, 1, 2, 0})", //
        "4");
    check("HammingDistance({1.0, 0.0, 0, 1, 1 }, {0.0, 0.0, 1.0, 0.0, 1.0})", //
        "4");
  }

  @Test
  public void testAlphabet() {
    // check(
    // "Alphabet(\"Hindi\")", //
    // "{अ,आ,इ,ई,उ,ऊ,ऋ,ए,ऐ,ओ,औ,क,ख,ग,घ,ङ,च,छ,ज,झ,ञ,ट,ठ,ड,ढ,ण,त,थ,द,ध,न,प,फ,ब,भ,म,य,र,ल,व,श,ष,स,ह}");
    check("Alphabet(\"Vietnamese\")", //
        "{a,ă,â,b,c,d,đ,e,ê,f,g,h,i,k,l,m,n,o,ô,ơ,p,q,r,s,t,u,ư,v,x,y}");
    // check(
    // "Alphabet(\"Korean\")", //
    // "{ㄱ,ㄲ,ㄴ,ㄷ,ㄸ,ㄹ,ㅁ,ㅂ,ㅃ,ㅅ,ㅆ,ㅇ,ㅈ,ㅉ,ㅊ,ㅋ,ㅌ,ㅍ,ㅎ,ㅏ,ㅐ,ㅑ,ㅒ,ㅓ,ㅔ,ㅕ,ㅖ,ㅗ,ㅘ,ㅙ,ㅚ,ㅛ,ㅜ,ㅝ,ㅞ,ㅟ,ㅠ,ㅡ,ㅢ,ㅣ}");
    // check(
    // "Alphabet(\"Arabic\")", //
    // "{ا,ب,ت,ث,ج,ح,خ,د,ذ,ر,ز,س,ش,ص,ض,ط,ظ,ع,غ,ف,ق,ك,ل,م,ن,ه,و,ي}");
    // check(
    // "Alphabet(\"Belarusian\")", //
    // "{а,б,в,г,д,е,ё,ж,з,і,й,к,л,м,н,о,п,р,с,т,у,ў,ф,х,ц,ч,ш,ы,ь,э,ю,я,'}");
    // check(
    // "Alphabet(\"Bulgarian\")", //
    // "{а,б,в,г,д,е,ж,з,и,й,к,л,м,н,о,п,р,с,т,у,ф,х,ц,ч,ш,щ,ъ,ь,ю,я}");
    check("Alphabet(\"Dutch\")", //
        "{a,b,c,d,e,f,g,h,i,j,k,l,m,n,o,p,q,r,s,t,u,v,w,x,y,ij,z}");
    check("Alphabet(\"Greek\")", //
        "{α,β,γ,δ,ε,ζ,η,θ,ι,κ,λ,μ,ν,ξ,ο,π,ρ,σ,τ,υ,φ,χ,ψ,ω}");
    // check(
    // "Alphabet(\"Hebrew\")", //
    // "{α,β,γ,δ,ε,ζ,η,θ,ι,κ,λ,μ,ν,ξ,ο,π,ρ,σ,τ,υ,φ,χ,ψ,ω}");
    check("Alphabet(\"German\")", //
        "{a,b,c,d,e,f,g,h,i,j,k,l,m,n,o,p,q,r,s,t,u,v,w,x,y,z}");
    check("Alphabet(\"Polish\")", //
        "{a,ą,b,c,ć,d,e,ę,f,g,h,i,j,k,l,ł,m,n,ń,o,ó,p,r,s,ś,t,u,w,y,z,ź,ż}");
    check("Alphabet( )", //
        "{a,b,c,d,e,f,g,h,i,j,k,l,m,n,o,p,q,r,s,t,u,v,w,x,y,z}");
  }

  @Test
  public void testLetterNumber() {
    // English alphabet has only single character elements
    check("LetterNumber({\"P\", \"Pe\", \"P1\", \"eck\"})", //
        "{16,{16,5},{16,0},{5,3,11}}");
    // Dutch alphabet can have elements with multiple characters
    check("LetterNumber({\"P\", \"Pe\", \"P1\", \"eck\"},  \"Dutch\")", //
        "{16,0,0,0}");

    check("LetterNumber(\"я\",  \"Russian\")", //
        "33");
    check("LetterNumber(Characters(\"Turtle\"))", //
        "{20,21,18,20,12,5}");
    check("LetterNumber(\"\\[Gamma]\", \"Greek\")", //
        "3");
    check("LetterNumber(\"\\[Lambda]\", \"Greek\")", //
        "11");
    // by default "English" alphabet is assumed
    check("LetterNumber(\"\\[Alpha]\")", //
        "0");

    check("LetterNumber(\"a\")", //
        "1");
    check("LetterNumber(\"d\")", //
        "4");
    check("LetterNumber(\"A\")", //
        "1");
    check("LetterNumber(\"D\")", //
        "4");
    check("LetterNumber(\"a\",\"French\")", //
        "1");
    check("LetterNumber(\"ij\",\"Dutch\")", //
        "26");
    check("LetterNumber(\"dzs\",\"Hungarian\")", //
        "8");
  }

  @Test
  public void testLongest() {
    check("StringCases(\"aabaaab\", Longest(\"a\" ~~ __ ~~ \"b\"))", //
        "{aabaaab}");
    check("StringCases(\"aabaaabaaabaaabaaab\", Longest(RegularExpression(\"a+b\")))", //
        "{aab,aaab,aaab,aaab,aaab}");
  }

  @Test
  public void testShortest() {
    check("StringCases(\"-(a)--(bb)--(c)-\", \"(\" ~~ __ ~~ \")\")", //
        "{(a)--(bb)--(c)}");
    check("StringCases(\"-(a)--(bb)--(c)-\", Shortest(\"(\" ~~ __ ~~ \")\"))", //
        "{(a),(bb),(c)}");

    check("StringCases(\"aabaaab\", Shortest(\"a\" ~~ __ ~~ \"b\"))", //
        "{aab,aaab}");
    check("StringCases(\"aabaaabaaabaaabaaab\", Shortest(RegularExpression(\"a+b\")))", //
        "{aab,aaab,aaab,aaab,aaab}");
  }

  @Test
  public void testString() {
    check("Head(\"abc\")", //
        "String");
    check("\"abc\"", //
        "abc");
    check("InputForm(\"abc\")", //
        "\"abc\"");
    check("FullForm(\"abc\" + 2)", //
        "Plus(2, \"abc\")");

    check("\"test\"(x)", //
        "test[x]");
    // a backslash at the end of a line continues the string: the line break is dropped, so that
    // long strings which Put wrote over several lines read back unchanged
    check("\"Hello world!\\\n" //
        + "next line\"", //
        "Hello world!next line");
    check("StringLength(\"ab\\\r\ncd\")", //
        "4");
  }

  @Test
  public void testStringExpression() {
    check("\"a\" ~~ \"b\" ~~ \"c\" // FullForm ", //
        "\"abc\"");
  }

  @Test
  public void testStringForm() {
    // TODO fix case of mixing notations:
    // check("StringForm(\"`1` bla `2` blub `` bla `2`\", a, b, c)", //
    // "a bla b blub c bla b");
    check("StringForm(\"Symbol `` is defined in the Rubi`.` context.\", \"FractionOrNegativeQ\")", //
        "Symbol FractionOrNegativeQ is defined in the Rubi' context.");
    check("StringForm(\"Solution is x=`2`, y=`1`.\", Cos(Pi/11), Sin(Pi/22))", //
        "Solution is x=Sin(Pi/22), y=Cos(Pi/11).");
    check("StringForm(\"Solution is x=``, y=``, z=``.\", a, b, c)", //
        "Solution is x=a, y=b, z=c.");
    check("StringForm(\"``  ``  ``  ``  ``\", e1, e2, e3, e4, e5)", //
        "e1  e2  e3  e4  e5");
  }

  @Test
  public void testStringFormat() {
    check("StringFormat(\"abcd 1234\")", //
        "Text");
    check("StringFormat(\"1 2 3\\n 5 6 7\\n 8 9 0\\n\")", //
        "Table");
    check("StringFormat(\"1,2\\n 3,4\\n 5,6\\n\")", //
        "CSV");
    check("StringFormat(\"1\\t2\\n 3\\t4\\n 5\\t6\\n\")", //
        "TSV");
  }

  @Test
  public void testStringFreeQ() {
    check("StringFreeQ(2^x,\"a\")", //
        "StringFreeQ(2^x,a)");
    check("StringFreeQ(\"symja\", \"s\" ~~__ ~~\"a\")", //
        "False");
    check("StringFreeQ(\"symja\", \"y\" ~~__~~\"s\")", //
        "True");
    check("StringFreeQ(\"Symja\", \"SY\" ,IgnoreCase -> True)", //
        "False");
    check("StringFreeQ({\"g\", \"a\", \"laxy\", \"universe\", \"sun\"}, \"u\")", //
        "{True,True,True,False,False}");
    check(
        "StringFreeQ(\"e\" ~~___ ~~\"u\") /@ {\"The Sun\", \"Mercury\", \"Venus\", \"Earth\", \"Mars\", \"Jupiter\", \"Saturn\", \"Uranus\", \"Neptune\"}", //
        "{False,False,False,True,True,True,True,True,False}");
    check(
        "StringFreeQ({\"A\", \"Galaxy\", \"Far\", \"Far\", \"Away\"}, {\"F\" ~~__ ~~\"r\", \"aw\" ~~___}, IgnoreCase ->True)", //
        "{True,True,False,False,False}");
  }

  @Test
  public void testStringCount() {
    check(
        "StringCount(\"https://github.com/axkr/symja_android_library\", #) & /@ CharacterRange(\"a\", \"z\")", //
        "{4,2,1,2,0,0,1,2,3,1,1,1,2,1,2,1,0,4,2,3,1,0,0,1,2,0}");
    check("StringCount(\"a#ä_123\", WordCharacter)", //
        "5");
    check("StringCount(\"a#ä_123\", LetterCharacter)", //
        "2");
    check(
        "StringCount(\"the cat in the hat\", RegularExpression[\"(?<=the )\"] ~~ WordCharacter ..)", //
        "2");
    check("StringCount({\"ability\", \"argument\", \"listable\"}, \"a\" ~~ ___ ~~ \"l\")", //
        "{1,0,1}");
    check("StringCount(\"abAB\", \"a\")", //
        "1");
    check("StringCount(\"abAB\", \"a\", IgnoreCase -> True)", //
        "2");
    check("StringCount(\"abaababba\", \"a\" ~~ ___ ~~ \"b\")", //
        "1");
  }

  @Test
  public void testStringCases() {

    check("StringCases(\"A\\nB\", StartOfLine ~~ \"B\") // InputForm", //
        "{\"B\"}");
    check("StringCases(\"AaBBccDDeefG\", CharacterRange(\"A\", \"Z\") ..)", //
        "{A,BB,DD,G}");
    check("StringCases(\"a#ä_123\", WordCharacter)", //
        "{a,ä,1,2,3}");
    check("StringCases(\"a#ä_123\", LetterCharacter)", //
        "{a,ä}");

    check("StringCases(\"\",  {})", //
        "{}");
    check("StringCases(\"abcdabcdcd\", \"abc\")", //
        "{abc,abc}");
    check("StringCases(\"abcdabcdcd\", \"abc\" | \"cd\")", //
        "{abc,abc,cd}");
    check("StringCases(\"12341235678\", \"123\" | \"78\")", //
        "{123,123,78}");

    // TODO
    // check("StringCases(\"abcadcacb\", \"a\" ~~ x_ ~~ \"c\" -> x)", //
    // "{b,d}");
    check("StringCases(\"a\" ~~ _ ~~ \"c\")[\"abcadcacb\"]", //
        "{abc,adc}");
    check("StringCases(\"ab bac adaf\", \"a\" ~~ LetterCharacter ..)", //
        "{ab,ac,adaf}");
  }

  @Test
  public void testStringContainsQ() {
    check("StringContainsQ( \"BC\" , IgnoreCase -> True)[\"abcd\"]", //
        "True");
    check("StringContainsQ({\"the quick brown fox\", \"jumps\", \"over the lazy dog\"}, \"the\")", //
        "{True,False,True}");
    check("StringContainsQ({\"a\", \"b\", \"ab\", \"abcd\", \"bcde\"}, \"a\")", //
        "{True,False,True,True,False}");
    check(
        "StringContainsQ(\"C\" ~~ _ ~~ \"C\")/@ {\"CAC1\", \"CTG1\", \"ACT1\", \"CGA1\", \"CTC1\"}", //
        "{True,False,False,False,True}");

    check("StringContainsQ(\"abcd\", \"BC\" , IgnoreCase -> False)", //
        "False");
    check("StringContainsQ(\"abcd\", \"BC\" , IgnoreCase -> True)", //
        "True");

    // StringContainsQ: StringExpression currently only partial supported in StringContainsQ.
    check("StringContainsQ(\"bcde\", \"c\" ~~ __ ~~ \"t\")", //
        "False");
    check("StringContainsQ(\"bcde\", \"c\" ~~ __ ~~ \"e\")", //
        "True");

    check("StringContainsQ(\"bcde\", \"b\" ~~ _ ~~ \"e\")", //
        "False");
    check("StringContainsQ(\"bcde\", \"b\" ~~ __ ~~ \"e\")", //
        "True");
    check("StringContainsQ(\"be\", \"b\" ~~ __ ~~ \"e\")", //
        "False");
    check("StringContainsQ(\"be\", \"b\" ~~ ___ ~~ \"e\")", //
        "True");
  }

  @Test
  public void testStringDrop() {
    check("StringDrop(\"abcdefghijklm\", 4)", //
        "efghijklm");
    check("StringDrop(\"abcdefghijklm\", -4)", //
        "abcdefghi");
    check("StringDrop(\"\",-1)", //
        "StringDrop(,-1)");
    // message: StringDrop: String or list of strings expected at position 1 in StringDrop(x,2).
    check("StringDrop(x, 2)", //
        "StringDrop(x,2)");
  }

  @Test
  public void testStringInsert() {
    check("StringInsert({\"\", \"Symja\"}, \"\", {1, 1, -1})", //
        "{,Symja}");
    check("StringInsert({\"\", \"Symja\"}, \"X\", {1, 1, -1})", //
        "{XXX,XXSymjaX}");
    check("StringInsert({\"abcdefghijklm\", \"Symja\"}, \"X\", {0, 2})", //
        "{StringInsert(abcdefghijklm,X,{0,2}),StringInsert(Symja,X,{0,2})}");
    check("StringInsert(\"abcdefghijklm\", \"X\", {1, -1, 14, -14})", //
        "XXabcdefghijklmXX");
    check("StringInsert(\"adac\", \"he\", {1, 5})", //
        "headache");
    check("StringInsert(\"noting\", \"h\", 4)", //
        "nothing");
    check("StringInsert(\"abcdefghijklm\", \"XYZ\", -4)", //
        "abcdefghijXYZklm");
    check("StringInsert(\"abcdefghijklm\", \"XYZ\", {2, 3, 7})", //
        "aXYZbXYZcdefXYZghijklm");

    // StringInsert: Cannot insert at position 15 in abcdefghijklm.
    check("StringInsert(\"abcdefghijklm\", \"X\", 15)", //
        "StringInsert(abcdefghijklm,X,15)");
    check("StringInsert(\"1234567890123456\", \".\", Range(-16, -4, 3))", //
        "1.234.567.890.123.456");
  }

  @Test
  public void testStringJoin() {
    check("NestList(# <> StringReverse(#) &, \"AB\", 5)", //
        "{AB,ABBA,ABBAABBA,ABBAABBAABBAABBA,ABBAABBAABBAABBAABBAABBAABBAABBA,ABBAABBAABBAABBAABBAABBAABBAABBAABBAABBAABBAABBAABBAABBAABBAABBA}");
    check("StringJoin({\"a\", \"b\"})// InputForm", //
        "\"ab\"");
    check("StringJoin(\"test\")", //
        "test");
    // nothing joined is the empty string
    check("{StringJoin(), StringJoin({}), StringJoin @@ {}} // InputForm", //
        "{\"\",\"\",\"\"}");
    check("\"Hello\" <> \" \" <> \"world!\"", //
        "Hello world!");

    // message String expected at position `1` in `2`.
    check("\"Debian\" <> 6", //
        "Debian<>6");
    check("\"Debian\" <> ToString(6)", //
        "Debian6");
    check("\"Java\" <> ToString(8)", //
        "Java8");
    check("StringJoin(\"Java\", ToString(8))", //
        "Java8");
  }

  @Test
  public void testStringLength() {
    // a backslash before a space only marks it: "a\ b" is "a b", as in Mathematica. The space was
    // dropped with the backslash, which made the string two characters long
    check("StringLength(\"a\\ b\")", //
        "3");
    check("ToCharacterCode(\"a\\ b\")", //
        "{97,32,98}");
    check("\"2\\ \\ \\ \" === \"2   \"", //
        "True");
    check("StringLength(\"a\\\\ b\")", //
        "4");
    check("StringLength(\"symja\")", //
        "5");
  }

  @Test
  public void testStringMatchQ() {
    check("StringMatchQ(\"Q\", Except(\"a\"))", //
        "True");
    check("StringMatchQ(\"\\\\\", Except(\"a\"))", //
        "True");

    // message: StringMatchQ: String or list of strings expected at position 1 in
    // StringMatchQ(1/2,y___).
    check("StringMatchQ(1/2,y___)", //
        "StringMatchQ(1/2,y___)");


    check("StringMatchQ(#, StartOfString ~~\"a\" ~~__) &/@ {\"apple\", \"banana\", \"artichoke\"}", //
        "{True,False,True}");
    check("StringMatchQ(\"15a94xcZ6\", (DigitCharacter | LetterCharacter)..)", //
        "True");
    check("StringMatchQ(\"apppbb\", \"a\" ~~ ___ ~~ \"b\")", //
        "True");
    check("StringMatchQ(\"apppbb\", \"a*b\")", //
        "True");
    check("StringMatchQ(\"a*b\")[\"apppbb\"]", //
        "True");
    check("StringMatchQ(\"acggtaagc\", Characters(\"acgt\") ..)", //
        "True");

    check("StringMatchQ(\"tester\", \"t\" ~~ __ ~~ \"t\")", //
        "False");
    check("StringMatchQ(\"abc 123 a\", RegularExpression(\"a.*\") ~~ DigitCharacter ..)", //
        "False");
    check("StringMatchQ(\"abc 123\", RegularExpression(\"a.*\") ~~ DigitCharacter ..)", //
        "True");

    check("StringMatchQ(\"acggtATTCaagc\", __ ~~ \"aT\" ~~ __, IgnoreCase -> True)", //
        "True");
    check("StringMatchQ(\"acggtATTCaagc\", __ ~~ \"aT\" ~~ __, IgnoreCase -> False)", //
        "False");

    check("StringMatchQ(\"acggtaagc\", RegularExpression(\"[acgt]+\"))", //
        "True");
    check("StringMatchQ({\"ExpandAll\", \"listable\", \"test\"}, RegularExpression(\"li(.+?)le\"))", //
        "{False,True,False}");
    check("StringMatchQ(\"abaababbat\", ___ ~~ \"t\" ~~ EndOfString)", //
        "True");
  }

  @Test
  public void testStringMatchQNumberString() {
    check("StringMatchQ(\"-1.23e-4\", NumberString)", //
        "False");
    check("StringMatchQ(\".5\", NumberString)", //
        "True");
    check("StringMatchQ(\"+42\", NumberString)", //
        "True");

    check("StringMatchQ(\"123.4\", NumberString)", //
        "True");
    check("StringMatchQ(\"123.4567890123456789\", NumberString)", //
        "True");
    check("StringMatchQ(\"123.45678901234567890`\", NumberString)", //
        "False");
    check("StringMatchQ(\"123.456`200\", NumberString)", //
        "False");
    check("StringMatchQ(\"123.456``200\", NumberString)", //
        "False");
    check("StringMatchQ(\"1.234*^6\", NumberString)", //
        "False");
    check("StringMatchQ(\"1.234`200*^6\", NumberString)", //
        "False");
    check("StringMatchQ(\"2^^101.111`200\", NumberString)", //
        "False");
    check("StringMatchQ(\"2^^101.111`200*^6\", NumberString)", //
        "False");
  }

  @Test
  public void testStringPart() {
    check("StringPart(\"abcdefghijlkm\", 14)", //
        "StringPart(abcdefghijlkm,14)");
    check("StringPart(\"abcdefghijlkm\", 13)", //
        "m");
    check("StringPart(\"abcdefghijlkm\", 12)", //
        "k");
    check("StringPart(\"abcdefghijlkm\", 6)", //
        "f");
    check("StringPart(\"abcdefghijlkm\", {1, 3, 5})", //
        "{a,c,e}");
    check("StringPart(\"1234567890\",  {1, 3, 10})", //
        "{1,3,0}");
  }

  @Test
  public void testStringPosition() {
    check("StringPosition(1317624576693539401)[2^10007,{x__},1/0]", //
        "StringPosition(1317624576693539401)[2553680789607370732651189968234988907294075944814326342210571455811768170268409\\\n"
            + "1688857550955566329085311143845661707679067592308927249639830520045993083294666\\\n"
            + "0553344598960569942595155856205566662663041112552874387744110188295911739974516\\\n"
            + "1582859471985675582706539265184504529057004879560743612659527284785672348812370\\\n"
            + "4159284539852635682541380125271728846968724192805940176431207373737252524917301\\\n"
            + "0895154641682674809137912458764294864228109627154269867443667527240313991720226\\\n"
            + "3070076083242999592531386790114979797219277590090500020223257366989744415447521\\\n"
            + "5718447747693423682433068114664261952714149889810987419668140272818249082086104\\\n"
            + "4726755850585059016632884775193840100304966434922544502665092784676689830802280\\\n"
            + "1054899407897045976393479861715755817553766559853586855066551295009230309920016\\\n"
            + "7670861109386676233735593369806423670129275207476880440398767025857903506248083\\\n"
            + "3421948742581802416898597525004257234748876933194826772045722175524697811392792\\\n"
            + "5840768535862051316309875273549621485689844666375048736160051968962539809522951\\\n"
            + "5823511109689328733320185910461874204137865477725647842253883664683236743730948\\\n"
            + "3688923308718779170567208575199430505494796451980586128824365720032317036926173\\\n"
            + "1448054583452364723184241492583471211243267538340195222051028169311332366373681\\\n"
            + "8859277902857501764213727760793852933348200916092769149650600010795694028624363\\\n"
            + "6865640773200428501108335238669409035297482546713417857566810167431463371123703\\\n"
            + "2909389235836564042650710029556902515680361397189087410482907552954277185307175\\\n"
            + "8012571661764447776948192350702525822077876168880583227697435999448959077141212\\\n"
            + "2927377464744138460343190929897254193226845880835468341540492864933475179066247\\\n"
            + "4065216140909182439985852662873541226796308327301626767230184338659734674383321\\\n"
            + "4372008268139242498664287977179978254578011172161159458326318362339169179414596\\\n"
            + "7560802887870778661183903501166465043655466344065305442250959799597298629237447\\\n"
            + "9795308145603348818376787050690491356208293534732090399606176556851286787491051\\\n"
            + "2326881800610430254388527989006037399753024971645568315891046628188065220328041\\\n"
            + "5001011562275320428146624187861355388134360143892944811217841963180234258017750\\\n"
            + "2960347015089180894655886103867932121162451390096703260463353307489672851899931\\\n"
            + "8634081536464354889886440147624462331918439414616936815617662263885783746099021\\\n"
            + "4842909412755936229726531153528920615525046604137177703054340126278352488563657\\\n"
            + "4607535147314379744821597932865404194766581176267646924563795765419047892087811\\\n"
            + "9836479920601599010280617418269583184185056382893770464010495794222444307519847\\\n"
            + "7938690972727835824276711505369797996595950365821348529607980627922438873121561\\\n"
            + "8427337091687982280641605547302818563724501587272775316160706141122419096848603\\\n"
            + "0512243391892712083419576329892672733682633537178022637190204305687443721374788\\\n"
            + "2483692314675666198575410067848189299209508527004112395564518074026501995120587\\\n"
            + "1178270457883984527370335080902568697364175929382210363073242225667491164361560\\\n"
            + "0808441280524457107303037683783428373538495727540884560909678581134952671110134\\\n"
            + "52378800128,{x__},ComplexInfinity]");
    check("StringPosition(\"123ABCxyABCzzzABCABC\", \"ABC\")", //
        "{{4,6},{9,11},{15,17},{18,20}}");
    check("StringPosition(\"123ABCxyABCzzzABCABC\", \"ABC\", 2)", //
        "{{4,6},{9,11}}");
  }

  @Test
  public void testStringTrim() {
    // an empty list of strings stays empty
    check("{StringTrim({}), StringTrim(ToString /@ {})}", //
        "{{},{}}");
    check("StringJoin(\"a\", StringTrim(\" \\tb\\n \"), \"c\")", //
        "abc");
    check("StringTrim(\"ababaxababyaabab\", RegularExpression(\"(ab)+\"))", //
        "axababya");

    check("StringTrim(\"   aaa bbb ccc   \") // FullForm", //
        "\"aaa bbb ccc\"");

    check("StringTrim(\"   aaa bbb ccc   \", RegularExpression(\"^ *\")) // FullForm", //
        "\"aaa bbb ccc   \"");
  }

  @Test
  public void testStringQ() {
    check("StringQ(a)", //
        "False");
    check("StringQ(\"a\")", //
        "True");
  }

  @Test
  public void testStringSplit() {
    check("StringSplit(\"a bbb cccc aa d\")", //
        "{a,bbb,cccc,aa,d}");
    check("StringSplit(\"a--bbb---ccc--dddd\", \"--\")", //
        "{a,bbb,-ccc,dddd}");
    check("StringSplit(\"the cat in the hat\")", //
        "{the,cat,in,the,hat}");
    check("StringSplit(\"192.168.0.1\",\".\")", //
        "{192,168,0,1}");
    check("StringSplit(\"123 2.3 4 6\",WhitespaceCharacter ..)", //
        "{123,2.3,4,6}");
    check("StringSplit(StringSplit(\"11:12:13//21:22:23//31:32:33\", \"//\"), \":\" )", //
        "{{11,12,13},{21,22,23},{31,32,33}}");
    check(
        "StringSplit(\"A tree, an apple, four pears. And more: two sacks\",RegularExpression(\"\\\\W+\"))", //
        "{A,tree,an,apple,four,pears,And,more,two,sacks}");
    check(
        "StringSplit(\"primes: 2 two 3 three 5 five ...\", Whitespace ~~ RegularExpression(\"\\\\d\") ~~ Whitespace)", //
        "{primes:,two,three,five ...}");
    check("StringSplit(\"a-b:c-d:e-f-g\", \":\" | \"-\" )", //
        "{a,b,c,d,e,f,g}");
    check("StringSplit(\"a-b:c-d:e-f-g\", {\":\", \"-\"})", //
        "{a,b,c,d,e,f,g}");
    check("StringSplit({\"a:b:c:d\", \"listable:element\"}, \":\" | \"-\" )", //
        "{{a,b,c,d},{listable,element}}");
    // an empty piece at either end is left out
    check("StringSplit(\"cat Cat hat CAT\", \"c\", IgnoreCase -> True) // InputForm", //
        "{\"at \",\"at hat \",\"AT\"}");
    check("StringSplit(\"This is a sentence, which goes on.\",  Except(WordCharacter) ..)", //
        "{This,is,a,sentence,which,goes,on}");

    // TODO fix these forms, which are not implemented yet:
    // ('StringSplit["11a22b3", _?LetterQ]', '{11, 22, 3}'),
    // ('StringSplit["a b::c d::e f g", "::" -> "--"]'), '{a, b, --, c d, --, e f g}'),
    // ('StringSplit["a--b c--d e", x : "--" :> x]', {a, --, b c, --, d e}),
    // ('StringSplit[":a:b:c:", ":", All]', '{"", "a", "b", "c", ""}'),

    check("StringSplit(\"a\\nb\\r\\nc\\rd\", WhitespaceCharacter)//InputForm", //
        "{\"a\",\"b\",\"\",\"c\",\"d\"}");
    check("StringSplit(\"x\", \"x\")", //
        "{}");
    check("StringSplit({\"test,fdfd\", \"fhjagsjdg\"},\",\") // InputForm", //
        "{{\"test\",\"fdfd\"},{\"fhjagsjdg\"}}");
    check("StringSplit(test, \",\")", //
        "StringSplit(test,,)");
    check("StringSplit(\"a, ,c,d,\", \",\") // InputForm", //
        "{\"a\",\" \",\"c\",\"d\"}");
    check("StringSplit(\"abc\\ndef\\nhij\",StartOfLine) // InputForm", //
        "{\"abc\\n\",\"def\\n\",\"hij\"}");
    check("StringSplit(\"13  a22    bbb\", WhitespaceCharacter) // InputForm", //
        "{\"13\",\"\",\"a22\",\"\",\"\",\"\",\"bbb\"}");
    check("StringSplit(\"13 a22 bbb\", WhitespaceCharacter) // InputForm", //
        "{\"13\",\"a22\",\"bbb\"}");
    check("StringSplit(\"13  a22    bbb\", Whitespace) // InputForm", //
        "{\"13\",\"a22\",\"bbb\"}");

    check("StringSplit(\"\")", //
        "{}");
    check("StringSplit(\"test\")", //
        "{test}");

    check("StringSplit(\"128.0.0.1\", \".\")", //
        "{128,0,0,1}");
    check("StringSplit(\"128.0.0.1\", RegularExpression(\"\\\\W+\"))", //
        "{128,0,0,1}");
    check("StringSplit(\"a1b2.2c0.333d4444.0efghijlkm\", NumberString)", //
        "{a,b,c,d,efghijlkm}");
  }

  @Test
  public void testStringExpresion() {
    check("\"ab\" ~~ _", //
        "ab~~_");
  }

  @Test
  public void testStringRepeat() {
    check("StringRepeat(\"abc\", 3)", //
        "abcabcabc");
    check("StringRepeat(\"abc\", 10, 7)", //
        "abcabca");
  }

  @Test
  public void testStringReplace() {
    // StringReplace: String or list of strings expected at position 1 in StringReplace(x,a->b).
    check("StringReplace(x, \"a\" -> \"b\")", //
        "StringReplace(x,a->b)");
    // rules held in a variable
    check("srl = {\"a\" -> \"b\"}; StringReplace(\"abc\", srl)", //
        "bbc");
    check("srl2 = {}; StringReplace(\"abc\", srl2)", //
        "abc");
    // TODO use MMA logic for lists of rules
    // check("StringReplace(\"ABBA\", {\"A\" -> \"AB\", \"B\" -> \"BA\"})", //
    // "ABBABAAB ");
    check(
        "StringReplace(\"The number 17 is a prime number, 42 is not\", WordBoundary ~~ x:DigitCharacter.. ~~ WordBoundary /; PrimeQ(ToExpression(x)) :> \"*\" <> x <> \"*\")", //
        "The number *17* is a prime number, 42 is not");
    check("StringReplace(\"this is a text\", WordBoundary ~~ x_ :> ToUpperCase(x))", //
        "This Is A Text");

    check("StringReplace(\"this is text\", CharacterRange(\"a\", \"z\") -> \"X\")", //
        "XXXX XX XXXX");
    check("StringReplace(\"01101100010\", \"01\" .. -> \"x\")", //
        "x1x100x0");
    check("StringReplace(\"ab\" .. -> \"X\")[\"ababbabbaaababa\"]", //
        "XbXbaaXa");
    check("StringReplace(\"abc abcb abdc\", \"ab\" ~~ _ -> \"X\")", //
        "X Xb Xc");
    check("StringReplace(\"abc abcd abcd\", WordBoundary ~~ \"abc\" ~~ WordBoundary -> \"XX\")", //
        "XX abcd abcd");
    check("StringReplace(\"abcd acbd\", RegularExpression(\"[ab]\") -> \"XX\")", //
        "XXXXcd XXcXXd");
    check("StringReplace(\"abcdabcdaabcabcd\", {\"abc\" -> \"Y\", \"d\" -> \"XXX\"})", //
        "YXXXYXXXaYYXXX");
    check("StringReplace(\"product: A \\[CirclePlus] B\" , \"\\[CirclePlus]\" -> \"x\")", //
        "product: A x B");
    check("StringReplace({\"aaabbbbaaaa\", \"bbbaaaab\", \"aaabab\"}, \"ab\" -> \"X\")", //
        "{aaXbbbaaaa,bbbaaaX,aaXX}");

    check("StringReplace(\"The cat in the hat.\", \"the\" -> \"a\", IgnoreCase -> True)", //
        "a cat in a hat.");

    check("StringReplace(\"the quick brown fox jumps over the lazy dog\", \"the\" -> \"a\")", //
        "a quick brown fox jumps over a lazy dog");
    // operator form:
    check("StringReplace(\"ab\" -> \"X\")[\"abbaabbaa\"]", //
        "XbaXbaa");

    check("StringReplace(\"abbaabbaa\", \"ab\" -> \"X\")", //
        "XbaXbaa");
    check("StringReplace(\"ababbabbaaaCb\", LetterCharacter ~~ EndOfString -> \"t\")", //
        "ababbabbaaaCt");
    check(
        "StringReplace(\"  see you later alligator.  \", (Whitespace ~~ EndOfString) ->  \"\")// FullForm", //
        "\"  see you later alligator.\"");
  }

  @Test
  public void testStringReplace_List() {
    // https://en.wikipedia.org/wiki/Palindrome
    check("StringReplace({\"abbaabbaa\",\"abababa\"}, \"ab\" -> \"X\")", //
        "{XbaXbaa,XXXa}");
  }

  @Test
  public void testStringReverse() {
    // https://en.wikipedia.org/wiki/Palindrome
    check("StringReverse(\"Never odd or even\")", //
        "neve ro ddo reveN");
  }

  @Test
  public void testStringRiffle() {
    check("StringRiffle({\"a\", \"b\", \"c\", \"d\", \"e\"})", //
        "a b c d e");

    check("StringRiffle({\"a\", \"b\", \"c\", \"d\", \"e\"}, \", \")", //
        "a, b, c, d, e");

    check("StringRiffle({\"a\", \"b\", \"c\", \"d\", \"e\"}, {\"(\", \" \", \")\"})", //
        "(a b c d e)");

    check("StringRiffle({{\"a\", \"b\", \"c\"}, {\"d\", \"e\", \"f\"}}, \"test\",0)", //
        "StringRiffle({{a,b,c},{d,e,f}},test,0)");
    check("StringRiffle({\"a\", \"b\", \"c\", \"d\", \"e\"})", //
        "a b c d e");
    check("StringRiffle({\"a\", \"b\", \"c\", \"d\", \"e\"}, {\"(\", \" \", \")\"})", //
        "(a b c d e)");
    check("StringRiffle({{\"a\", \"b\", \"c\"}, {\"d\", \"e\", \"f\"}})", //
        "a b c\n" + "d e f");
    check("StringRiffle({{\"a\", \"b\", \"c\"}, {\"d\", \"e\", \"f\"}}, \"\\n\", \"\\t\")", //
        "a	b	c\n" + "d	e	f");
    check("StringRiffle(Range(10), \", \")", //
        "1, 2, 3, 4, 5, 6, 7, 8, 9, 10");
    check(
        "StringRiffle({{\"a\", \"b\", \"c\"}, {\"d\", \"e\", \"f\"}}, {\"(\", \"\\n\", \")\"},\"-\")", //
        "(a-b-c\n" + "d-e-f)");
  }

  @Test
  public void testStringTake() {
    // a Span is the same specification as the equivalent list
    check("StringTake(\"hello\", 2;;4)", //
        "ell");
    check("StringTake(\"hello\", ;;-2)", //
        "hell");
    check("StringTake(\"hello\", 2;;)", //
        "ello");
    check("StringDrop(\"hello\", 2;;4)", //
        "ho");
    // the list form of StringDrop, which the Span rewrite needs
    check("StringDrop(\"hello\", {2,4})", //
        "ho");
    check("StringDrop(\"hello\", {2})", //
        "hllo");
    check("StringDrop(\"hello\", {-2,-1})", //
        "hel");

    // TODO
    // check(
    // "StringTake( \"abc\",{{1,1},{1,3},{0,0},{1,2},{-1},{4}}) // InputForm", //
    // " ");

    check("StringTake({\"abcdef\", \"stuv\", \"xyzw\"}, -2) ", //
        "{ef,uv,zw}");

    check("StringTake(\"abc\",{1,3,0,2,-1,4}) // InputForm", //
        "{\"a\",\"abc\",\"\",\"ab\",\"c\",StringTake(\"abc\",4)}");
    check("StringTake(\"abcde\",{2,-3,0})", //
        "{ab,cde,}");
    check("StringTake(\"abcde\", 2)", //
        "ab");
    check("StringTake(\"abcde\", 0)", //
        "");
    check("StringTake(\"abcde\", -2)", //
        "de");
    check("StringTake(\"abcde\", {2})", //
        "b");
    check("StringTake(\"abcd\", {2,3})", //
        "bc");
    check("StringTake(\"abcdefgh\", {1, 5, 2})", //
        "ace");
    check("StringTake(\"abcdef\", All)", //
        "abcdef");

    check("StringTake(\"abcdefghijklm\", {1, -1, 2})", //
        "acegikm");
    check("StringTake(\"abcdefghijklm\", {1, -1, 3})", //
        "adgjm");
    check("StringTake(\"abcdefghijklm\", {1, 7, 2})", //
        "aceg");
    check("StringTake(\"abcdefghijklm\", {-6, 7, 2})", //
        "");
    check("StringTake(\"abcdefghijklm\", {-7, 7, 2})", //
        "g");
    check("StringTake(\"abcdefghijklm\", {-100, 7, 2})", //
        "StringTake(abcdefghijklm,{-100,7,2})");

    check("StringTake(\"abcdefghijklm\", {5})", //
        "e");
    check("StringTake(\"abcdefghijklm\", {-4})", //
        "j");
    // StringTake: Cannot take positions 0 through 0 in abcdefghijklm.
    check("StringTake(\"abcdefghijklm\", {0})", //
        "StringTake(abcdefghijklm,{0})");

    check("StringTake(\"abcdefghijklm\", {5, 10})", //
        "efghij");
    check("StringTake(\"abcdefghijklm\", {5, -4})", //
        "efghij");
    check("StringTake(\"abcdefghijklm\", {-6, -4})", //
        "hij");
    check("StringTake(\"abcdefghijklm\", {5, 100})", //
        "StringTake(abcdefghijklm,{5,100})");

    check("StringTake(\"abcdefghijklm\", UpTo(-100))", //
        "StringTake(abcdefghijklm,UpTo(-100))");
    check("StringTake(\"abcdefghijklm\", UpTo(Infinity))", //
        "abcdefghijklm");
    check("StringTake(\"abcdefghijklm\", UpTo(20))", //
        "abcdefghijklm");
    check("StringTake(\"abcdefghijklm\", UpTo(11))", //
        "abcdefghijk");
    check("StringTake(\"abcdefghijklm\", UpTo(12))", //
        "abcdefghijkl");
    check("StringTake(\"abcdefghijklm\", UpTo(13))", //
        "abcdefghijklm");
    check("StringTake(\"abcdefghijklm\", UpTo(14))", //
        "abcdefghijklm");
    check("StringTake(\"abcdefghijklm\", UpTo(0))", //
        "");

    // StringTake: Cannot take positions 1 through 1 in .
    check("StringTake(\"\", 1)", //
        "StringTake(,1)");
    // StringTake: Cannot take positions 1 through 6 in abc.
    check("StringTake(\"abc\", 6)", //
        "StringTake(abc,6)");

    check("StringTake(\"abcdefghijklm\", 6)", //
        "abcdef");
    check("StringTake(\"abcdefghijklm\", -4)", //
        "jklm");
  }

  @Test
  public void testStringTemplate() {
    // operator form
    check(
        "StringTemplate(\"The quick brown `a` jumps over the lazy `b`.\")[<|\"a\" -> \"fox\", \"b\" -> \"dog\"|>]", //
        "The quick brown fox jumps over the lazy dog.");
  }

  @Test
  public void testTemplateApply() {
    check(
        "TemplateApply(\"The quick brown `a` jumps over the lazy `b`.\",<|\"a\" -> \"fox\", \"b\" -> \"dog\"|>)", //
        "The quick brown fox jumps over the lazy dog.");
    check(
        "TemplateApply(StringTemplate(\"The quick brown `a` jumps over the lazy `b`.\"),<|\"a\" -> \"fox\", \"b\" -> \"dog\"|>)", //
        "The quick brown fox jumps over the lazy dog.");
    check("t = TemplateSlot(\"dd\") -> TemplateIf(\n" //
        + "    MatchQ(TemplateSlot(\"dd\"), _Integer),\n" + "    Fibonacci(TemplateSlot(\"dd\")),\n"
        + "    None);\n" + "TemplateApply(t, <|\"dd\" -> 10|>)", //
        "10->55");
    check("t = TemplateSlot(1);TemplateApply({\"Variable t is:\", t})", //
        "{Variable t is:,Missing(SlotAbsent,1)}");
    check(
        "t = TemplateSlot(1, DefaultValue->\"No data found\");TemplateApply({\"Variable t is:\", t})", //
        "{Variable t is:,No data found}");
    check(
        "t = TemplateSlot(\"data\", InsertionFunction -> Total);TemplateApply(t, <|\"data\" -> Range(10)|>)", //
        "55");
    check(
        "TemplateApply(\"The orbit of `planet` has period `period`.\", <|\"planet\" -> \"Jupiter\", \"period\" -> Quantity(11.8707, \"Years\")|>)", //
        "The orbit of Jupiter has period 11.8707 Years.");
    check("TemplateApply({1, 2, 3, TemplateSlot(\"element\"), 5}, <|\"element\" -> 4|>)", //
        "{1,2,3,4,5}");
    // check(
    // "TemplateApply( \"We use the `` template ``.\" , {\"Pebble\", \"engine\"})", //
    // "We use the Pebble template engine.");
    // check(
    // "TemplateApply(StringTemplate(\"We use the `` template ``.\"), {\"Pebble\",
    // \"engine\"})", //
    // "We use the Pebble template engine.");
    check(
        "TemplateApply(StringTemplate(\"We use the `2` template `1`.\"), {\"engine\", \"Pebble\"})", //
        "We use the Pebble template engine.");
    check(
        "TemplateApply(StringTemplate(\"We use the `name` template `motor`.\"), <|\"name\"->\"Pebble\", \"motor\"->\"engine\"|>)", //
        "We use the Pebble template engine.");
  }

  @Test
  public void testTemplateIf() {
    check(
        "t=TemplateIf( TemplateSlot(\"summer\"), \"in summer ice cream is delicious\", \"ice cream is boring in winter\"); TemplateApply(t, <|\"summer\" -> True|>)", //
        "in summer ice cream is delicious");
    check(
        "t = TemplateIf( TemplateSlot(\"tt\"), True, False); TemplateApply(t, <|\"tt\" -> True === True|>)", //
        "True");
  }

  @Test
  public void testToLowerCase() {
    check("ToLowerCase(\"This is a Test\")", //
        "this is a test");
  }

  @Test
  public void testUpperCaseQ() {
    // the string type is checked on the evaluated argument
    check("strUQ = \"KLM\"; {UpperCaseQ(strUQ), LowerCaseQ(strUQ), UpperCaseQ(\"KlM\")}", //
        "{True,False,False}");
    check("UpperCaseQ(7)", //
        "UpperCaseQ(7)");
    check("{PrintableASCIIQ(\"x+1\"), LowerCaseQ(\"xyz\"), LowerCaseQ(5)}", //
        "{True,True,LowerCaseQ(5)}");
  }

  @Test
  public void testToUpperCase() {
    check("ToUpperCase(\"This is a Test\")", //
        "THIS IS A TEST");
  }

  @Test
  public void testWhitespace() {
    check("StringMatchQ(\"\\r \\n\", Whitespace)", //
        "True");

    check("StringSplit(\"a \\n b \\r\\n c d\", Whitespace)", //
        "{a,b,c,d}");
  }

  @Test
  public void testWhitespaceCharacter() {
    check("StringMatchQ(\"\\n\", WhitespaceCharacter)", //
        "True");
    check("StringSplit(\"a\\nb\\nc d\", WhitespaceCharacter)", //
        "{a,b,c,d}");
  }

  @Test
  public void testWordBoundary() {
    check("StringReplace(\"apple banana orange artichoke\", \"e\" ~~ WordBoundary -> \"E\")", //
        "applE banana orangE artichokE");
  }

  @Test
  public void testWordCharacter() {
    check("StringMatchQ(#, WordCharacter) &/@ {\"1\", \"a\", \"A\", \",\", \" \"}", //
        "{True,True,True,False,False}");
    check("StringMatchQ(\"abc123DEF\", WordCharacter..)", //
        "True");
    check("StringMatchQ(\"$b;123\",WordCharacter..)", //
        "False");
  }

  @Test
  public void testStringDelete() {
    check("StringDelete(\"banana\", \"an\") // InputForm", //
        "\"ba\"");
    check("StringDelete({\"x1y\", \"22z\"}, DigitCharacter) // InputForm", //
        "{\"xy\",\"z\"}");
    check("StringDelete(\"XxYy\", \"x\", IgnoreCase -> True) // InputForm", //
        "\"Yy\"");
    // operator form
    check("StringDelete(\"o\")[\"foo\"] // InputForm", //
        "\"f\"");
  }

  @Test
  public void testStringTakeDrop() {
    check("StringTakeDrop(\"hello\", 3) // InputForm", //
        "{\"hel\",\"lo\"}");
    check("StringTakeDrop(\"hello\", -1) // InputForm", //
        "{\"o\",\"hell\"}");
    check("StringTakeDrop(\"hello\", {2, 3}) // InputForm", //
        "{\"el\",\"hlo\"}");
    check("StringTakeDrop({\"ab\", \"xyz\"}, 1) // InputForm", //
        "{{\"a\",\"b\"},{\"x\",\"yz\"}}");
  }

  @Test
  public void testStringRotateLeftRight() {
    check("StringRotateLeft(\"12345\", 3) // InputForm", //
        "\"45123\"");
    check("StringRotateLeft(\"12345\") // InputForm", //
        "\"23451\"");
    check("StringRotateRight(\"12345\", -2) // InputForm", //
        "\"34512\"");
    // the shift is taken modulo the length
    check("StringRotateRight(\"xyz\", 5) // InputForm", //
        "\"yzx\"");
    check("StringRotateLeft(\"\", 4) // InputForm", //
        "\"\"");
    // a character above U+FFFF is one character
    check("StringRotateLeft(\"a\\|01F600b\", 1) // ToCharacterCode", //
        "{128512,98,97}");
  }

  @Test
  public void testStringReplaceList() {
    check("StringReplaceList(\"abab\", \"ab\" -> \"X\") // InputForm", //
        "{\"Xab\",\"abX\"}");
    check("StringReplaceList(\"xyz\", {\"x\" -> \"1\", \"z\" -> \"3\"}) // InputForm", //
        "{\"1yz\",\"xy3\"}");
    // overlapping matches, at most 2 results
    check("StringReplaceList(\"bbbb\", \"bb\" -> \"c\", 2) // InputForm", //
        "{\"cbb\",\"bcb\"}");
    check("StringReplaceList({\"pq\", \"q\"}, \"q\" -> \"r\") // InputForm", //
        "{{\"pr\"},{\"r\"}}");
  }

  @Test
  public void testCapitalizeDecapitalize() {
    check("Capitalize(\"\\:00fcber alles\") // ToCharacterCode // First", //
        "220");
    check("Capitalize({\"x\", \"yz\"}) // InputForm", //
        "{\"X\",\"Yz\"}");
    check("Decapitalize(\"ABC\") // InputForm", //
        "\"aBC\"");
    check("Capitalize(\"\") // InputForm", //
        "\"\"");
  }

  @Test
  public void testStringPatternTestAndCondition() {
    // DigitQ in a pattern means the ASCII digits
    check("StringCases(\"xy12z3\\:0663\", __?DigitQ) // InputForm", //
        "{\"12\",\"3\"}");
    check("StringCases(\"Hello World\", _?UpperCaseQ) // InputForm", //
        "{\"H\",\"W\"}");
    check("StringCases(\"aXbYc\", x_?(# == \"Y\" &) :> x <> \"!\") // InputForm", //
        "{\"Y!\"}");
    check("StringCases(\"pq7r88\", x:DigitCharacter.. /; StringLength(x) == 2) // InputForm", //
        "{\"88\"}");
    check("StringCases(\"xxyz\", (a_ ~~ b_) /; a != b :> b <> a) // InputForm", //
        "{\"yx\"}");
    check(
        "StringCases(\"k1k22\", (l:LetterCharacter) ~~ (d:DigitCharacter..) /; StringLength(d) == 2 :> d) // InputForm", //
        "{\"22\"}");
    check("StringReplace(\"a1b22\", x:DigitCharacter.. /; StringLength(x) > 1 :> \"#\") // InputForm", //
        "\"a1b#\"");
    check("StringTrim(\"qrq\", x_ /; x == \"q\") // InputForm", //
        "\"r\"");
  }

  @Test
  public void testStringPatternRepeatedNames() {
    check("StringMatchQ(\"xyzxyz\", s__ ~~ s__)", //
        "True");
    check("StringMatchQ(\"xyzxy\", s__ ~~ s__)", //
        "False");
    // a name inside of a repetition stands for one string
    check("StringCases(\"ppqqqr\", (c:LetterCharacter)..) // InputForm", //
        "{\"pp\",\"qqq\",\"r\"}");
    check("StringCases(\"ppqqqr\", (c:LetterCharacter).. :> c) // InputForm", //
        "{\"p\",\"q\",\"r\"}");
    // a name of an alternative which didn't match is the empty string
    check("StringCases(\"pq\", (u:\"p\") | (v:\"q\") :> {u, v}) // InputForm", //
        "{{\"p\",\"\"},{\"\",\"q\"}}");
  }

  @Test
  public void testStringReplaceValues() {
    // a replacement which is not a string gives a StringExpression
    check("StringReplace(\"x7\", \"7\" :> 7) // FullForm", //
        "StringExpression(\"x\", 7)");
    check("StringReplace(\"7\", \"7\" :> 7) // FullForm", //
        "StringExpression(7)");
    check("StringReplace(\"q\", \"q\" :> Sequence()) // InputForm", //
        "\"\"");
    check("StringReplace(\"xyxy\", \"x\" -> \"-\", 1) // InputForm", //
        "\"-yxy\"");
    // the rules are tried together, not one after another
    check("StringReplace(\"xy\", {\"x\" -> \"y\", \"y\" -> \"x\"}) // InputForm", //
        "\"yx\"");
    // $0, $1 only refer to the groups of a regular expression
    check("StringReplace(\"qrs\", \"r\" -> \"$0\") // InputForm", //
        "\"q$0s\"");
    check("StringReplace(\"qrs\", RegularExpression(\"(r)\") -> \"[$1$0]\") // InputForm", //
        "\"q[rr]s\"");
    check("StringReplace(\"aaa\", \"\" -> \"-\") // InputForm", //
        "\"-a-a-a-\"");
  }

  @Test
  public void testStringSplitRules() {
    check("StringSplit(\"p:q:r\", \":\" -> \"|\") // InputForm", //
        "{\"p\",\"|\",\"q\",\"|\",\"r\"}");
    check("StringSplit(\"x1y\", d:DigitCharacter :> ToExpression(d) + 1) // InputForm", //
        "{\"x\",2,\"y\"}");
    check("StringSplit(\",p,,q,\", \",\") // InputForm", //
        "{\"p\",\"\",\"q\"}");
    check("StringSplit(\",p,,q,\", \",\", All) // InputForm", //
        "{\"\",\"p\",\"\",\"q\",\"\"}");
  }

  @Test
  public void testStringOverlapsAndLimits() {
    check("StringCount(\"bbbb\", \"bb\", Overlaps -> True)", //
        "3");
    check("StringCount(\"bbbb\", \"bb\")", //
        "2");
    // StringPosition finds overlapping matches unless told otherwise
    check("StringPosition(\"bbb\", \"bb\")", //
        "{{1,2},{2,3}}");
    check("StringPosition(\"bbbb\", \"bb\", Overlaps -> False)", //
        "{{1,2},{3,4}}");
    check("StringCases(\"xyz\", __, Overlaps -> All) // InputForm", //
        "{\"xyz\",\"xy\",\"x\",\"yz\",\"y\",\"z\"}");
    check("StringCases(\"pppp\", \"pp\", 1) // InputForm", //
        "{\"pp\"}");
    // a list of patterns is a choice between them
    check("StringCases(\"wxyz\", {\"wx\", \"xy\", \"yz\"}) // InputForm", //
        "{\"wx\",\"yz\"}");
  }

  @Test
  public void testStringLiteralWildcards() {
    check("StringMatchQ(\"hello\", \"h*o\")", //
        "True");
    check("StringMatchQ(\"line1\\nline2\", \"line*\")", //
        "True");
    // only StringMatchQ reads * as a wildcard
    check("StringContainsQ(\"h*o\", \"h*o\")", //
        "True");
    check("StringContainsQ(\"hello\", \"h*o\")", //
        "False");
    check("StringFreeQ(\"hello\", \"h*\")", //
        "True");
  }

  @Test
  public void testStringTrimPattern() {
    // one match is removed at each end
    check("StringTrim(\"--x--\", \"-\") // InputForm", //
        "\"-x-\"");
    check("StringTrim(\"XYzxy\", \"xy\", IgnoreCase -> True) // InputForm", //
        "\"z\"");
    // the no-break space is whitespace
    check("StringTrim(\" \\:00a0q\\t\") // InputForm", //
        "\"q\"");
    check("StringTrim({\"a\", 1}) // InputForm", //
        "StringTrim({\"a\",1})");
  }

  @Test
  public void testStringTakeDropPartSpecs() {
    check("StringTake(\"abcdefg\", {1, -1, 3}) // InputForm", //
        "\"adg\"");
    check("StringTake(\"abcdefg\", {-1, 1, -3}) // InputForm", //
        "\"gda\"");
    check("StringTake(\"abc\", None) // InputForm", //
        "\"\"");
    check("StringTake(\"abcd\", {{1, 2}, All, UpTo(9)}) // InputForm", //
        "{\"ab\",\"abcd\",\"abcd\"}");
    check("StringDrop(\"abcdefg\", {2, -1, 2}) // InputForm", //
        "\"aceg\"");
    check("StringDrop(\"abc\", All) // InputForm", //
        "\"\"");
    check("StringDrop(\"abc\", None) // InputForm", //
        "\"abc\"");
    check("StringPart(\"wxyz\", All) // InputForm", //
        "{\"w\",\"x\",\"y\",\"z\"}");
    check("StringPart(\"wxyz\", -1 ;; 1 ;; -2) // InputForm", //
        "{\"z\",\"x\"}");
    check("StringPart(\"wxyz\", {1, -1}) // InputForm", //
        "{\"w\",\"z\"}");
    check("StringPart({\"ab\", \"c\"}, 1) // InputForm", //
        "{\"a\",\"c\"}");
    check("StringReplacePart(\"wxyz\", \"Q\", 2) // InputForm", //
        "\"Qyz\"");
    // a range overlapping one listed before it is left out
    check("StringReplacePart(\"wxyz\", \"Q\", {{1, 2}, {2, 4}}) // InputForm", //
        "\"Qyz\"");
    check("StringReplacePart(\"wxy\", {\"1\", \"2\"}, {{3, 2}, {3, 2}}) // InputForm", //
        "\"wx12y\"");
  }

  @Test
  public void testStringJoinNestedLists() {
    check("StringJoin(\"p\", {\"q\", {\"r\", {}}}, \"s\") // InputForm", //
        "\"pqrs\"");
    check("StringJoin({\"x\"}, {\"y\", \"z\"}) // InputForm", //
        "\"xyz\"");
  }

  @Test
  public void testInputFormStringEscapes() {
    check("InputForm(\"x\\\"y\")", //
        "\"x\\\"y\"");
    check("InputForm(\"p\\tq\\\\r\")", //
        "\"p\\tq\\\\r\"");
    check("StringLength(ToString(\"a\\\"b\", InputForm))", //
        "6");
  }

  @Test
  public void testParseColonPatterns() {
    check("FullForm(Hold(y__))", //
        "Hold(Pattern(y, BlankSequence()))");
    check("FullForm(Hold(p:q:r))", //
        "Hold(Optional(Pattern(p, q), r))");
    check("FullForm(Hold(u_:2 ~~ v))", //
        "Hold(StringExpression(Optional(Pattern(u, Blank()), 2), v))");
  }

  /** The JUnit setup method */
  @Override
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = 1000000;
    EvalEngine.get().setIterationLimit(50000);
  }

  @Test
  public void testStringPatternTestRepeatedSymbol() {
    // the second x_?DigitQ is the same digit as the first one
    check("{StringMatchQ(\"77\", x_?DigitQ ~~ x_?DigitQ), StringMatchQ(\"78\", x_?DigitQ ~~ x_?DigitQ)}", //
        "{True,False}");
    check("StringCases(\"xxy pqq rrs\", c_?LetterQ ~~ c_?LetterQ)", //
        "{xx,qq,rr}");
    check("StringSplit(\"a11b22c34d\", x_?DigitQ ~~ x_?DigitQ)", //
        "{a,b,c34d}");
    // in the branches of an alternative the name is bound by the branch which matches; without
    // the parentheses x:a|x:b is Optional(x:(a|x), b)
    check("{StringMatchQ(\"q\", x_?DigitQ | x_?LetterQ), StringMatchQ(\"q\", (x:DigitCharacter) | (x:LetterCharacter))}", //
        "{True,True}");
    check("StringReplace(\"q7\", x_?DigitQ | x_?LetterQ :> \"[\"<>x<>\"]\")", //
        "[q][7]");
  }

  @AfterEach
  public void tearDown() throws Exception {
    // super.tearDown();
    Config.SHORTEN_STRING_LENGTH = 80;
  }

  @Test
  public void testStringJoinAdjacentStrings() {
    // the neighbouring strings are joined, the rest stays
    check("StringJoin(\"p\", \"q\", y, \"r\") // InputForm", //
        "\"pq\"<>y<>\"r\"");
  }

  @Test
  public void testVerbatimStringPattern() {
    // * and @ stand for themselves
    check("{StringContainsQ(\"a*b\",Verbatim(\"*\")),StringContainsQ(\"ab\",Verbatim(\"*\"))}", //
        "{True,False}");
    check("{StringMatchQ(\"axb\",\"a*b\"),StringMatchQ(\"axb\",Verbatim(\"a*b\")),StringMatchQ(\"a*b\",Verbatim(\"a*b\"))}", //
        "{True,False,True}");
    check("StringReplace(\"a*b*c\",Verbatim(\"*\")->\"+\")", //
        "a+b+c");
    check("StringCases(\"a*xx\",Verbatim(\"*\")~~x_~~x_)", //
        "{*xx}");
  }

  @Test
  public void testRepeatAndPadCountCharacters() {
    check("{StringRepeat(\"a😋\",3,5),StringLength(StringRepeat(\"a😋\",3,5))}", //
        "{a😋a😋a,5}");
    check("StringLength(StringPadRight(\"h😋a\",5))", //
        "5");
    check("{StringPadLeft(\"h😋a\",2),StringPadRight(\"h😋a\",2)}", //
        "{😋a,h😋}");
    check("{StringPadLeft(\"x\",6,\"a😋\"),StringPadRight(\"x\",6,\"a😋\")}", //
        "{a😋a😋ax,x😋a😋a😋}");
    check("StringLength(StringPadRight({\"a\",\"😋😋\",\"bcd\"}))", //
        "{3,3,3}");
    check("StringRepeat(\"abc\",10^9,7)", //
        "abcabca");
  }
}
