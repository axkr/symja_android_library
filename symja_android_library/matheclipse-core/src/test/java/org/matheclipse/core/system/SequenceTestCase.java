package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Tests for Sequence... functions
 */
public class SequenceTestCase extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testSequenceCases() {
    check("SequenceCases({a, b, x, x, a, c}, Overlaps->True)", //
        "SequenceCases({a,b,x,x,a,c},Overlaps->True)");

    check("SequenceCases({a, b, c, d}, {__}, Overlaps -> All)", //
        "{{a,b,c,d},{a,b,c},{a,b},{a},{b,c,d},{b,c},{b},{c,d},{c},{d}}");

    check("SequenceCases({0,0,0,101},y__->True)", //
        "{True}");

    check("SequenceCases({a, b, x, x, a, c}, {a, _})", //
        "{{a,b},{a,c}}");

    check("SequenceCases(Range(1000), {_?PrimeQ, _, _?PrimeQ})", //
        "{{3,4,5},{11,12,13},{17,18,19},{29,30,31},{41,42,43},{59,60,61},{71,72,73},{101,\n"//
            + "102,103},{107,108,109},{137,138,139},{149,150,151},{179,180,181},{191,192,193},{\n"//
            + "197,198,199},{227,228,229},{239,240,241},{269,270,271},{281,282,283},{311,312,\n"//
            + "313},{347,348,349},{419,420,421},{431,432,433},{461,462,463},{521,522,523},{569,\n"//
            + "570,571},{599,600,601},{617,618,619},{641,642,643},{659,660,661},{809,810,811},{\n"//
            + "821,822,823},{827,828,829},{857,858,859},{881,882,883}}");

    check("SequenceCases(Range(10), list_ /; Length(list)==6, Overlaps -> True)", //
        "{{1,2,3,4,5,6},{2,3,4,5,6,7},{3,4,5,6,7,8},{4,5,6,7,8,9},{5,6,7,8,9,10}}");

    check("SequenceCases({a, b, c, d}, {__}, Overlaps -> True)", //
        "{{a,b,c,d},{b,c,d},{c,d},{d}}");

    check("SequenceCases({a, b, c, d}, {__}, Overlaps -> False)", //
        "{{a,b,c,d}}");

    check("SequenceCases({a, b, c, d}, {__}, Overlaps -> All)", //
        "{{a,b,c,d},{a,b,c},{a,b},{a},{b,c,d},{b,c},{b},{c,d},{c},{d}}");
  }

  @Test
  public void testSequenceCasesWithReplacement() {
    // TODO
    // check("SequenceCases({a, b, b, a, b, b, b}, {p : Repeated(b)} :> Length({p}))", //
    // "");


    check("SequenceCases({a, b, x, x, a, c}, {a, x_} :> f(x))", //
        "{f(b),f(c)}");


  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSequenceCount() {
    check("SequenceCount({a, b, a, b, a, b}, {a, b})", //
        "3");
    check("SequenceCount({1, 2, a, b, 3, c, d, 4, 5, 6, e, f, g, 7}, {__Symbol})", //
        "3");
    check("SequenceCount(Range(1000), {_?PrimeQ, _, _?PrimeQ})", //
        "34");

    check("SequenceCount(Range(10), list_ /; Length(list) == 6, Overlaps -> True)", //
        "5");
    check("SequenceCases(Range(10), list_ /; Length(list) == 6, Overlaps -> True)", //
        "{{1,2,3,4,5,6},{2,3,4,5,6,7},{3,4,5,6,7,8},{4,5,6,7,8,9},{5,6,7,8,9,10}}");

    check("SequenceCount({a, b, a, b, a, b, a, b}, {a, b, a, b},Overlaps -> True)", //
        "3");
    check("SequenceCount({a, b, a, b, a, b, a, b}, {a, b, a, b},Overlaps -> False)", //
        "2");
  }

  @Test
  public void testSequencePosition() {
    check("SequencePosition({a, b, b, a, b, b, b}, {Repeated(b)})", //
        "{{2,3},{3,3},{5,7},{6,7},{7,7}}");
    check("SequencePosition({a, b, c, d}, {b, c})", //
        "{{2,3}}");
    check("SequencePosition({a, b, a, b, a, b}, {a, b})", //
        "{{1,2},{3,4},{5,6}}");

    check("SequencePosition(Range(10), list_ /; Length(list) == 6, Overlaps -> True)", //
        "{{1,6},{2,7},{3,8},{4,9},{5,10}}");
    check("SequencePosition(Range(10), list_ /; Length(list) == 6, Overlaps -> False)", //
        "{{1,6}}");
  }

  @Test
  public void testSequenceSplit() {
    check("SequenceSplit({1,1,1,1},y__)", //
        "{}");

    check("SequenceSplit({x, x, a, b, y, a, c, z}, {a, _})", //
        "{{x,x},{y},{z}}");
    check("SequenceSplit({x, x, a, b, y, a, c, z}, {a, _}, 2)", //
        "{{x,x},{y,a,c,z}}");
    check("SequenceSplit({x, x, a, b, y, a, c, z}, {a, _}, 1)", //
        "{{x,x,a,b,y,a,c,z}}");


    check("SequenceSplit({1, \"a\", \"a\", 2, 3, \"b\", \"b\", 4, 5}, {\"a\", \"a\"})", //
        "{{1},{2,3,b,b,4,5}}");

    check("SequenceSplit({1, 2, 3, 4, 5, 6, 7}, {2, 3} | {6})", //
        "{{1},{4,5},{7}}");

    check("SequenceSplit({a, b, 1, 2, c, d, 3, 4, e, f}, {__Integer})", //
        "{{a,b},{c,d},{e,f}}");

    check("SequenceSplit({a, b, 1, 2, c, d, 3, 4}, {__Symbol})", //
        "{{1,2},{3,4}}");



  }

  @Test
  public void testSequenceSplitWithInsertion() {
    check("SequenceSplit({x, x, a, b, y, a, c, z}, {a, e_} :> {e})", //
        "{{x,x},{b},{y},{c},{z}}");
    check("SequenceSplit({1, 2, 3, 4, 5}, {2, 3} -> {a, b})", //
        "{{1},{a,b},{4,5}}");
    check("SequenceSplit({1, 2, 3, 4, 5}, {2, 3} -> Sequence(a, b))", //
        "{{1},a,b,{4,5}}");

    check("t = \"On friday we left, and on sunday we came back.\";", //
        "");
    check("Map(StringJoin, SequenceSplit(Characters(t), {\"w\", \"e\"} -> \"they\"))", //
        "{On friday ,they, left, and on sunday ,they, came back.}");
  }

  @Test
  public void testSequenceReplace() {
    // SequenceReplace: ({x}) is neither a list of replacement rules nor a valid dispatch table and
    // cannot be used for replacing.
    check("SequenceReplace({1,2,3},x)", //
        "SequenceReplace({1,2,3},x)");
    // operator form
    check("SequenceReplace({a, e_} :> e)[{a, b, x, x, a, c}]", //
        "{b,x,x,c}");


    check("SequenceReplace({a, b, x, x, a, c}, {a, e_} :> e)", //
        "{b,x,x,c}");
    check("SequenceReplace({a, b, x, x, a, c}, {{a, e_} :> e, {x} -> y})", //
        "{b,y,y,c}");
    check("SequenceReplace({a, b, x, x, a, c}, {{a, e_} :> e, {x} -> y}, 2)", //
        "{b,y,x,a,c}");

    check("SequenceReplace({a, b, 1, 2, c, d, 3, 4}, {__Symbol} -> \"X\")", //
        "{X,1,2,X,3,4}");

    check("t = \"On friday we left, and on sunday we came back.\";", //
        "");
    check("StringJoin(SequenceReplace(Characters(t), {\"w\", \"e\"} -> \"they\"))", //
        "On friday they left, and on sunday they came back.");
    check("StringReplace(t, \"we\" -> \"they\")", //
        "On friday they left, and on sunday they came back.");

    check("SequenceReplace({1, a, 2, 3, a, b, c}, {a, x_Integer} :> f(x))", //
        "{1,f(2),3,a,b,c}");

    // a condition on a fixed-length pattern
    check("SequenceReplace({1, 2, 3, 4}, {a_, b_} /; a > 1 :> a + b)", //
        "{1,5,4}");
    // fixed-length rules over a long list stay linear; every tail of the list used to be copied at
    // every position, and the WLJS notebook loader never finished
    check("Length(SequenceReplace(Table(Mod(i, 7), {i, 7000}), {{5, 6} -> x, {9, 9, 9} -> y}))", //
        "6000");
  }

  // The tests below run over the 7000 values of Table(Mod(i, 7),{i, 7000}), in which {5, 6}
  // occurs 1000 times. A fixed-length pattern keeps each scan linear; every tail of the list used
  // to
  // be copied at every position, which takes hours at this length. (The test harness caps a list at
  // Config.MAX_AST_SIZE = 20000 elements, so a longer one cannot be built here.)

  @Test
  public void testSequenceCasesOnALongList() {
    check("Length(SequenceCases(Table(Mod(i, 7), {i, 7000}), {5, 6}))", //
        "1000");
    check("Length(SequenceCases(Table(Mod(i, 7), {i, 7000}), {5, x_} :> x))", //
        "1000");
    check("Length(SequenceCases(Table(Mod(i, 7), {i, 7000}), {5, 6}, Overlaps -> All))", //
        "1000");
  }

  /**
   * <code>Overlaps -> All</code> tries every length at every position; it used to stop at the first
   * length that did not match, so no pattern of two or more elements was ever found.
   */
  @Test
  public void testSequenceCasesOverlapsAll() {
    check("SequenceCases({a, b, a, b}, {a, b}, Overlaps -> All)", //
        "{{a,b},{a,b}}");
    check("SequenceCases({a, b, a, b}, {a, x_} :> x, Overlaps -> All)", //
        "{b,b}");
    // no match at lengths 1 and 2, a match at 3
    check("SequenceCases({1, 2, 3}, {1, _, _}, Overlaps -> All)", //
        "{{1,2,3}}");
    // the longest first at each position
    check("SequenceCases({1, 2, 3}, {__}, Overlaps -> All)", //
        "{{1,2,3},{1,2},{1},{2,3},{2},{3}}");
  }

  @Test
  public void testSequencePositionOnALongList() {
    check(
        "With({p = SequencePosition(Table(Mod(i, 7), {i, 7000}), {5, 6})}, {Length(p), First(p)})", //
        "{1000,{5,6}}");
  }

  @Test
  public void testSequenceCountOnALongList() {
    check("SequenceCount(Table(Mod(i, 7), {i, 7000}), {5, 6})", //
        "1000");
  }

  @Test
  public void testSequenceSplitOnALongList() {
    // 1000 separators, never adjacent and never at the ends, leave 1001 pieces
    check("Length(SequenceSplit(Table(Mod(i, 7), {i, 7000}), {5, 6}))", //
        "1001");
  }

  /** Strings are compared character by character, a prefix comes first. */
  @Test
  public void testLexicographicSortOfStrings() {
    check("LexicographicSort({\"pear\",\"fig\",\"apple\",\"figs\"})", //
        "{apple,fig,figs,pear}");
    check("LexicographicSort({\"ba\",\"b\",\"ab\",\"a\"})", //
        "{a,ab,b,ba}");
    check("LexicographicSort({{3,1},{2,5,7},{2,5}})", //
        "{{2,5},{2,5,7},{3,1}}");
  }
}
