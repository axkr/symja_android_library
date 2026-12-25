package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Contiguous sublists found by patterns, with overlaps and a maximal number of matches. */
public class SequenceMatchingTest extends ExprEvaluatorTestCase {

  @Test
  public void testCases() {
    check("SequenceCases({4,7,4,7,9,4,7},{4,7})", //
        "{{4,7},{4,7},{4,7}}");
    check("SequenceCases({3,8,1,6,9,2,5},{a_,b_}/;b>a)", //
        "{{3,8},{1,6},{2,5}}");
    check("SequenceCases({3,8,1,6,9,2,5},{a_,b_}:>b-a,1)", //
        "{5}");
    check("SequenceCases({2,2,2,2},{2,2},Overlaps->True)", //
        "{{2,2},{2,2},{2,2}}");
    check("SequenceCases({1,5,5,5,2},{x_,x_},Overlaps->All)", //
        "{{5,5},{5,5}}");
  }

  @Test
  public void testCountAndPosition() {
    check("{SequenceCount({6,6,6,6,6},{6,6}),SequenceCount({6,6,6,6,6},{6,6},Overlaps->True)}", //
        "{2,4}");
    check("SequencePosition({8,3,8,3,8},{8,3,8})", //
        "{{1,3},{3,5}}");
    check("SequencePosition({a,b,c,a,b},{a,b},1)", //
        "{{1,2}}");
  }

  @Test
  public void testReplaceAndSplit() {
    check("SequenceReplace({1,4,4,4,2,4,4},{4,4}->q)", //
        "{1,q,4,2,q}");
    check("SequenceReplace({5,2,7,1},{x_,y_}/;x>y:>{y,x})", //
        "{{2,5},{1,7}}");
    check("SequenceReplace({3,1,3,1,3,1},{3,1}->r,2)", //
        "{r,r,3,1}");
    check("SequenceSplit({1,0,0,2,3,0,0,4},{0,0})", //
        "{{1},{2,3},{4}}");
    check("SequenceSplit({1,0,2,0,3},{0}->z)", //
        "{{1},z,{2},z,{3}}");
    check("SequenceSplit({7,0,8,0,9},{0},2)", //
        "{{7},{8,0,9}}");
  }

  /** A sequence pattern between two literals is only tried where both occur. */
  @Test
  public void testLongList() {
    check("SequenceCases(Join(Range(300),{5}),{5,__,9})", //
        "{{5,6,7,8,9}}");
  }
}
