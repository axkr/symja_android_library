package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/** Pairwise alignment of strings and lists and its similarity scores. */
public class AlignmentFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testGapFollowsGapInOtherString() {
    // replacing XY by ZW costs 18, a gap in each string costs 4
    String rules = "SimilarityRules -> {{\"X\", \"Z\"} -> -9, {\"X\", \"W\"} -> -9, "
        + "{\"Y\", \"Z\"} -> -9, {\"Y\", \"W\"} -> -9}";
    check("NeedlemanWunschSimilarity(\"aXYb\", \"aZWb\", " + rules + ")", //
        "-2.0");
    check("SequenceAlignment(\"aXYb\", \"aZWb\", " + rules + ")", //
        "{a,{XY,ZW},b}");
  }

  @Test
  public void testPatternSimilarityRules() {
    check("NeedlemanWunschSimilarity(\"pqr\", \"psr\", " //
        + "SimilarityRules -> {{x_, x_} -> 3, {_, _} -> -2})", //
        "4.0");
    check("SmithWatermanSimilarity(\"wPQRSw\", \"PQxRS\", GapPenalty -> 1, "
        + "SimilarityRules -> {{x_, x_} -> 2, {_, _} -> -1})", //
        "6.0");
  }

  @Test
  public void testMergeDifferences() {
    check("SequenceAlignment(\"pqrst\", \"pxyst\", MergeDifferences -> False)", //
        "{p,{qr,xy},st}");
    // a deletion beside a substitution stays a pair of its own
    check("SequenceAlignment(\"GATTACA\", \"GCATGCU\")", //
        "{G,{,C},A,{T,},T,{A,G},C,{A,U}}");
    check("SequenceAlignment(\"GATTACA\", \"GCATGCU\", MergeDifferences -> False)", //
        "{G,{,C},A,{T,},T,{A,G},C,{A,U}}");
    check("SequenceAlignment(\"kuvm\", \"kwm\")", //
        "{k,{uv,w},m}");
    check("SequenceAlignment(\"kuvm\", \"kwm\", MergeDifferences -> False)", //
        "{k,{u,},{v,w},m}");
  }

  /** Among alignments with the same score the gaps are as early as possible. */
  @Test
  public void testGapsComeEarly() {
    check("SequenceAlignment(\"kkl\", \"kl\")", //
        "{{k,},kl}");
    check("SequenceAlignment({4, 4, 7}, {4, 4, 4, 7})", //
        "{{{},{4}},{4,4,7}}");
  }

  @Test
  public void testGapInSimilarityRules() {
    // leaving q out costs 5, so it is replaced instead
    check("NeedlemanWunschSimilarity(\"pqr\", \"pr\", SimilarityRules -> {{\"q\", \"\"} -> -5})", //
        "-1.0");
    // each of the five letters is worth 7 if it is left out
    check("NeedlemanWunschSimilarity(\"pr\", \"pqr\", SimilarityRules -> {{\"\", _} -> 7})", //
        "35.0");
    check("SequenceAlignment(\"pr\", \"pqr\", SimilarityRules -> {{\"\", _} -> 7}, "
        + "MergeDifferences -> False)", //
        "{{,pqr},{pr,}}");
  }

  @Test
  public void testIgnoreCaseAndEmptyStrings() {
    check("SequenceAlignment(\"KLMx\", \"klm\", IgnoreCase -> True)", //
        "{klm,{x,}}");
    check("SequenceAlignment(\"\", \"\")", //
        "{}");
    check("Length(SequenceAlignment(\"\", \"\"))", //
        "1");
  }

  @Test
  public void testMethod() {
    check("SequenceAlignment(\"uuKLMvv\", \"wKLMw\", Method -> \"Local\")", //
        "{{uu,w},KLM,{vv,w}}");
    check("SequenceAlignment(\"uKLxMNv\", \"KLMN\", Method -> \"Local\")", //
        "{{u,},KL,{x,},MN,{v,}}");
    check("SequenceAlignment(\"KLM\", \"PQR\", Method -> \"Local\")", //
        "{{KLM,PQR}}");
    check("SequenceAlignment(\"uuKLMvv\", \"wKLMw\", Method -> \"Global\")", //
        "{{uu,w},KLM,{vv,w}}");
    check("SequenceAlignment(\"kl\", \"kl\", Method -> \"Diagonal\")", //
        "SequenceAlignment(kl,kl,Method->Diagonal)");
  }

  @Test
  public void testGapPenalty() {
    check("SequenceAlignment(\"ACGGT\", \"AGTC\", GapPenalty -> 2)", //
        "{A,{C,},G,{GT,TC}}");
    check("NeedlemanWunschSimilarity(\"kl\", \"klm\", GapPenalty -> 0.5)", //
        "0.5");
    check("NeedlemanWunschSimilarity(\"kl\", \"klm\", GapPenalty -> z)", //
        "NeedlemanWunschSimilarity(kl,klm,GapPenalty->z)");
    // the lengths need a gap, so every alignment is as bad as any other
    check("SequenceAlignment(\"kl\", \"klm\", GapPenalty -> Infinity)", //
        "{{kl,klm}}");
    check("SequenceAlignment(\"klm\", \"pq\", GapPenalty -> Infinity)", //
        "{{klm,pq}}");
  }

  /** The default score is compared with a search through all alignments of short nonempty strings. */
  @Test
  public void testRandomStringsAgainstAllAlignments() {
    Random random = new Random(20261223L);
    for (int i = 0; i < 60; i++) {
      String a = randomString(random);
      String b = randomString(random);
      int penalty = random.nextInt(3);
      IAST option = F.Rule(S.GapPenalty, F.ZZ(penalty));
      String message = a + " / " + b + " GapPenalty " + penalty;

      double best = bestScore(a, 0, b, 0, 0, penalty);
      assertEquals(best, value(F.ast(
          new IExpr[] {F.stringx(a), F.stringx(b), option}, S.NeedlemanWunschSimilarity)), 1e-9,
          message);

      double local = 0;
      for (int a1 = 0; a1 < a.length(); a1++) {
        for (int a2 = a1 + 1; a2 <= a.length(); a2++) {
          for (int b1 = 0; b1 < b.length(); b1++) {
            for (int b2 = b1 + 1; b2 <= b.length(); b2++) {
              local = Math.max(local,
                  bestScore(a.substring(a1, a2), 0, b.substring(b1, b2), 0, 0, penalty));
            }
          }
        }
      }
      assertEquals(local, value(F.ast(
          new IExpr[] {F.stringx(a), F.stringx(b), option}, S.SmithWatermanSimilarity)), 1e-9,
          message);

      IExpr parts = evaluator.eval(F.ast(new IExpr[] {F.stringx(a), F.stringx(b), option,
          F.Rule(S.MergeDifferences, S.False)}, S.SequenceAlignment));
      assertAlignment((IAST) parts, a, b, best, penalty, message);
    }
  }

  private double value(IAST ast) {
    return evaluator.eval(ast).evalf();
  }

  private static String randomString(Random random) {
    StringBuilder buf = new StringBuilder();
    for (int n = 1 + random.nextInt(5); n > 0; n--) {
      buf.append((char) ('k' + random.nextInt(3)));
    }
    return buf.toString();
  }

  /**
   * @param gap <code>1</code> if the previous element was left out of <code>a</code>,
   *        <code>2</code> for <code>b</code> and otherwise <code>0</code>
   */
  private static double bestScore(String a, int i, String b, int j, int gap, int penalty) {
    if (i == a.length() && j == b.length()) {
      return 0;
    }
    double best = Double.NEGATIVE_INFINITY;
    if (i < a.length() && j < b.length()) {
      best = (a.charAt(i) == b.charAt(j) ? 1 : -1) + bestScore(a, i + 1, b, j + 1, 0, penalty);
    }
    if (i < a.length()) {
      best = Math.max(best,
          -1 - (gap == 1 ? 0 : penalty) + bestScore(a, i + 1, b, j, 1, penalty));
    }
    if (j < b.length()) {
      best = Math.max(best,
          -1 - (gap == 2 ? 0 : penalty) + bestScore(a, i, b, j + 1, 2, penalty));
    }
    return best;
  }

  /** The parts must join to the two strings and reach the best score. */
  private static void assertAlignment(IAST parts, String a, String b, double best, int penalty,
      String message) {
    StringBuilder joinedA = new StringBuilder();
    StringBuilder joinedB = new StringBuilder();
    double score = 0;
    for (int i = 1; i < parts.size(); i++) {
      IExpr part = parts.get(i);
      if (part.isString()) {
        joinedA.append(part);
        joinedB.append(part);
        score += part.toString().length();
        continue;
      }
      String partA = part.first().toString();
      String partB = part.second().toString();
      joinedA.append(partA);
      joinedB.append(partB);
      score -= Math.max(partA.length(), partB.length());
      if (partA.isEmpty() || partB.isEmpty()) {
        score -= penalty;
      } else {
        assertEquals(partA.length(), partB.length(), message + " " + parts);
      }
    }
    assertEquals(a, joinedA.toString(), message);
    assertEquals(b, joinedB.toString(), message);
    assertEquals(best, score, 1e-9, message + " " + parts);
  }

  /** A rule which gives no number is not the same as no rule. */
  @Test
  public void testScoreWithoutNumber() {
    check("NeedlemanWunschSimilarity(\"pq\", \"pq\", SimilarityRules -> {{\"p\", \"p\"} -> w})", //
        "NeedlemanWunschSimilarity(pq,pq,SimilarityRules->{{p,p}->w})");
    check("SmithWatermanSimilarity(\"pq\", \"pq\", SimilarityRules -> {{x_, x_} -> {1, 2}})//Head", //
        "SmithWatermanSimilarity");
    check("SequenceAlignment(\"pq\", \"pq\", SimilarityRules -> {{\"q\", \"q\"} -> w})//Head", //
        "SequenceAlignment");
    // no rule for the pair
    check("NeedlemanWunschSimilarity(\"pq\", \"pq\", SimilarityRules -> {{\"p\", \"p\"} -> 4})", //
        "5.0");
  }
}
