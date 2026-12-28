package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleBiFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.util.OptionTable;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.BioSequenceFormat;

/**
 * The pairwise alignment of two strings, lists or biomolecular sequences:
 * <code>SequenceAlignment</code>, <code>NeedlemanWunschSimilarity</code> and
 * <code>SmithWatermanSimilarity</code>.
 *
 * <p>
 * All three use the same model: two equal elements score <code>1</code>, two different ones
 * <code>-1</code>, unless the option <code>SimilarityRules</code> says otherwise, and a gap of
 * <code>n</code> elements costs <code>GapPenalty + n</code>. The rules may also score an element
 * which is left out, as its pair with the empty string. A gap in one sequence may directly follow a
 * gap in the other one.
 */
public final class AlignmentFunctions {

  private static class Initializer {

    private static void init() {
      S.NeedlemanWunschSimilarity.setEvaluator(new AlignmentSimilarity(true));
      S.SequenceAlignment.setEvaluator(new SequenceAlignment());
      S.SmithWatermanSimilarity.setEvaluator(new AlignmentSimilarity(false));
    }
  }

  /** What a gap costs: <code>open</code> once and <code>extend</code> for each element. */
  private static final class GapCost {
    final double open;
    final double extend;

    private GapCost(double open, double extend) {
      this.open = open;
      this.extend = extend;
    }

    /**
     * The cost of <code>GapPenalty -&gt; p</code>, which is <code>p + n</code> for <code>n</code>
     * elements, or of <code>GapPenalty -&gt; {first, further}</code>, which is <code>first</code>
     * for the first element of a gap and <code>further</code> for each one after it.
     *
     * @return <code>null</code> if <code>penalty</code> is not numeric
     */
    static GapCost of(IExpr penalty) {
      double open;
      double extend = 1.0;
      if (penalty.isList2()) {
        extend = penalty.second().evalfNaN();
        open = penalty.first().evalfNaN() - extend;
      } else {
        open = penalty.evalfNaN();
      }
      return Double.isNaN(open) || Double.isNaN(extend) ? null : new GapCost(open, extend);
    }
  }

  /** The scores of the pairs of elements of two sequences, looked up a row at a time. */
  private static final class PairScores {
    /** The number of scores which are kept; the rows beyond it are computed when needed. */
    private static final int MAX_CACHED_SCORES = 1_000_000;

    /** The scores of <code>SimilarityRules</code>, <code>null</code> for equal/different only. */
    private final ToDoubleBiFunction<IExpr, IExpr> similarity;
    /** What it adds to the score if this element of the first or second sequence is left out. */
    final double[] gapX;
    final double[] gapY;
    /** The distinct elements of both sequences. */
    private final List<IExpr> elements = new ArrayList<IExpr>();
    /** The sequences as indexes into <code>elements</code>. */
    private final int[] x;
    private final int[] y;
    /** The number of distinct elements of the second sequence. */
    private final int columns;
    private final double[][] rows;
    private int cached = 0;

    PairScores(IExpr[] a, IExpr[] b, ToDoubleBiFunction<IExpr, IExpr> similarity, GapCost gap) {
      this.similarity = similarity;
      Map<IExpr, Integer> index = new HashMap<IExpr, Integer>();
      this.y = indexes(b, index);
      // the elements which only occur in the first sequence come last and need no column
      this.columns = elements.size();
      this.x = indexes(a, index);
      this.rows = new double[elements.size()][];
      double[] gapScores = new double[elements.size()];
      for (int k = 0; k < gapScores.length; k++) {
        double score =
            similarity == null ? Double.NaN : similarity.applyAsDouble(elements.get(k), F.CEmptyString);
        gapScores[k] = Double.isNaN(score) ? -gap.extend : score;
      }
      this.gapX = Arrays.stream(x).mapToDouble(k -> gapScores[k]).toArray();
      this.gapY = Arrays.stream(y).mapToDouble(k -> gapScores[k]).toArray();
    }

    private int[] indexes(IExpr[] sequence, Map<IExpr, Integer> index) {
      int[] result = new int[sequence.length];
      for (int i = 0; i < sequence.length; i++) {
        Integer k = index.get(sequence[i]);
        if (k == null) {
          k = elements.size();
          index.put(sequence[i], k);
          elements.add(sequence[i]);
        }
        result[i] = k;
      }
      return result;
    }

    /** The scores of the i-th element of the first sequence; see {@link #column(int)}. */
    double[] row(int i) {
      int k = x[i];
      double[] row = rows[k];
      if (row != null) {
        return row;
      }
      row = new double[columns];
      if (similarity == null) {
        Arrays.fill(row, -1.0);
        if (k < columns) {
          row[k] = 1.0;
        }
      } else {
        IExpr element = elements.get(k);
        for (int j = 0; j < columns; j++) {
          double score = similarity.applyAsDouble(element, elements.get(j));
          row[j] = Double.isNaN(score) ? (k == j ? 1.0 : -1.0) : score;
        }
      }
      if (cached + columns <= MAX_CACHED_SCORES) {
        cached += columns;
        rows[k] = row;
      }
      return row;
    }

    /** The position of the j-th element of the second sequence in a {@link #row(int)}. */
    int column(int j) {
      return y[j];
    }

    boolean equal(int i, int j) {
      return x[i] == y[j];
    }
  }

  /**
   * The scores which the option <code>SimilarityRules</code> gives: the rules
   * <code>{pattern, pattern} -&gt; score</code>, tried for <code>{x, y}</code> and then for
   * <code>{y, x}</code>, or the substitution matrix with that name, which only knows letters in
   * upper case. The empty string stands for the gap beside an element, and <code>NaN</code> for a
   * pair without a score.
   *
   * @return <code>null</code> if <code>rules</code> has another form
   */
  private static ToDoubleBiFunction<IExpr, IExpr> similarityRules(IExpr rules, boolean ignoreCase,
      EvalEngine engine) {
    if (rules.isString()) {
      BioSequenceFormat bio = BioSequenceFormat.get();
      ToDoubleBiFunction<String, String> matrix =
          bio == null ? null : bio.similarityMatrix(rules.toString());
      return matrix == null ? null
          : (x, y) -> x.isString() && y.isString()
              ? matrix.applyAsDouble(letter(x, ignoreCase), letter(y, ignoreCase))
              : Double.NaN;
    }
    if (!rules.isList()) {
      return null;
    }
    IASTAppendable list = F.ListAlloc(rules.argSize());
    for (IExpr rule : (IAST) rules) {
      if (!rule.isRuleAST() || !rule.first().isList2()) {
        return null;
      }
      if (ignoreCase) {
        IExpr pair = F.subst(rule.first(), x -> x.isString() ? lowerCase(x) : F.NIL);
        rule = ((IAST) rule).setAtCopy(1, pair);
      }
      list.append(rule);
    }
    return (x, y) -> {
      double score = ruleScore(F.list(x, y), list, engine);
      return Double.isNaN(score) ? ruleScore(F.list(y, x), list, engine) : score;
    };
  }

  /**
   * The score of the first rule which matches, <code>NaN</code> if there is none.
   *
   * @throws ScoreException if the score of the rule is not numeric
   */
  private static double ruleScore(IAST pair, IAST rules, EvalEngine engine) {
    engine.checkTimeLimit();
    IExpr score = engine.evaluate(F.Replace(pair, rules));
    if (score.equals(pair) || score.equals(engine.evaluate(pair))) {
      return Double.NaN;
    }
    double value = score.isList() ? Double.NaN : score.evalfNaN();
    if (Double.isNaN(value)) {
      throw new ScoreException();
    }
    return value;
  }

  /** A rule of <code>SimilarityRules</code> gives no number for a pair of elements. */
  private static final class ScoreException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    ScoreException() {
      super("SimilarityRules", null, false, false);
    }
  }

  private static @AllowNIL IExpr unsupportedRules(IAST ast, IExpr rules, EvalEngine engine) {
    // `1` currently not supported in `2`.
    return Errors.printMessage(ast.topHead(), "unsupported",
        F.list(F.Rule(S.SimilarityRules, rules), ast.topHead()), engine);
  }

  private static String letter(IExpr x, boolean ignoreCase) {
    return ignoreCase ? x.toString().toUpperCase(Locale.ROOT) : x.toString();
  }

  private static IExpr lowerCase(IExpr x) {
    return x.isString() ? F.stringx(x.toString().toLowerCase(Locale.ROOT)) : x;
  }

  /**
   * The characters of a string, the letters of a biomolecular sequence or the elements of a list.
   *
   * @return <code>null</code> if <code>expr</code> is none of them
   */
  private static IExpr[] elementsOf(IExpr expr) {
    if (expr.isList()) {
      return ((IAST) expr).toArray(1);
    }
    IExpr letters = BioSequenceStrings.letters(expr);
    if (!letters.isString()) {
      return null;
    }
    return letters.toString().codePoints()
        .mapToObj(c -> F.stringx(new String(Character.toChars(c)))).toArray(IExpr[]::new);
  }

  private static IExpr[] reversed(IExpr[] elements) {
    IExpr[] result = new IExpr[elements.length];
    for (int i = 0; i < elements.length; i++) {
      result[i] = elements[elements.length - 1 - i];
    }
    return result;
  }

  /** The elements in the form in which they are compared. */
  private static IExpr[] compared(IExpr[] elements, boolean ignoreCase) {
    if (!ignoreCase) {
      return elements;
    }
    IExpr[] result = new IExpr[elements.length];
    for (int i = 0; i < elements.length; i++) {
      result[i] = lowerCase(elements[i]);
    }
    return result;
  }

  /**
   * <code>NeedlemanWunschSimilarity(a, b)</code> - the score of the best global alignment of two
   * sequences, and <code>SmithWatermanSimilarity(a, b)</code> the score of the best local one.
   */
  private static final class AlignmentSimilarity extends AbstractFunctionOptionEvaluator {
    private final boolean global;

    /**
     * @param global align the whole inputs and not only their best matching parts
     */
    AlignmentSimilarity(boolean global) {
      this.global = global;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      boolean ignoreCase = option[1].isTrue();
      ToDoubleBiFunction<IExpr, IExpr> similarity = null;
      if (!option[2].isAutomatic()) {
        similarity = similarityRules(option[2], ignoreCase, engine);
        if (similarity == null) {
          return unsupportedRules(ast, option[2], engine);
        }
      }
      if (argSize != 2) {
        return F.NIL;
      }
      GapCost gap = GapCost.of(option[0]);
      if (gap == null) {
        // `1` is not a valid GapPenalty value.
        return Errors.printMessage(ast.topHead(), "biogap", F.list(option[0]), engine);
      }
      IExpr[] a = elementsOf(ast.arg1());
      IExpr[] b = elementsOf(ast.arg2());
      if (a == null || b == null) {
        return F.NIL;
      }
      try {
        PairScores scores =
            new PairScores(compared(a, ignoreCase), compared(b, ignoreCase), similarity, gap);
        if (global && (a.length == 0 || b.length == 0)) {
          // the single gap is counted as its cost here
          double score = Arrays.stream(a.length == 0 ? scores.gapY : scores.gapX).sum();
          return F.num(a.length == b.length ? 0.0 : gap.open - score);
        }
        return F.num(similarity(a.length, b.length, scores, gap, engine));
      } catch (ScoreException e) {
        return unsupportedRules(ast, option[2], engine);
      }
    }

    /** The score only needs the row above, so the memory is linear in the length. */
    private double similarity(int n, int m, PairScores scores, GapCost gap, EvalEngine engine) {
      double[] previous = new double[m + 1];
      double[] current = new double[m + 1];
      // the best scores which end with a gap in b, one for each position of b
      double[] gapInB = new double[m + 1];
      Arrays.fill(gapInB, Double.NEGATIVE_INFINITY);
      double gapScore = -gap.open;
      for (int j = 1; global && j <= m; j++) {
        gapScore += scores.gapY[j - 1];
        previous[j] = gapScore;
      }
      gapScore = -gap.open;
      double best = 0.0;
      for (int i = 1; i <= n; i++) {
        engine.checkTimeLimit();
        double[] row = scores.row(i - 1);
        double leaveOutX = scores.gapX[i - 1];
        gapScore += leaveOutX;
        current[0] = global ? gapScore : 0.0;
        double gapInA = Double.NEGATIVE_INFINITY;
        for (int j = 1; j <= m; j++) {
          gapInB[j] = Math.max(previous[j] - gap.open, gapInB[j]) + leaveOutX;
          gapInA = Math.max(current[j - 1] - gap.open, gapInA) + scores.gapY[j - 1];
          double score = previous[j - 1] + row[scores.column(j - 1)];
          score = Math.max(score, Math.max(gapInB[j], gapInA));
          current[j] = global ? score : Math.max(score, 0.0);
          best = Math.max(best, current[j]);
        }
        double[] swap = previous;
        previous = current;
        current = swap;
      }
      return global ? previous[m] : best;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, new IBuiltInSymbol[] {S.GapPenalty, S.IgnoreCase, S.SimilarityRules},
          new IExpr[] {F.C0, S.False, S.Automatic});
    }
  }

  /**
   * <code>SequenceAlignment(a, b)</code>: the alignment of two strings, two lists or two
   * biomolecular sequences, as a list of the common runs and of the pairs
   * <code>{partOfA, partOfB}</code> where they differ. <code>Method -&gt; "Local"</code> aligns
   * the best matching parts only; what is before and after them differs. The parts of a
   * biomolecular sequence are strings, and with <code>IgnoreCase -&gt; True</code> the parts are in
   * lower case.
   */
  private static final class SequenceAlignment extends AbstractFunctionEvaluator {
    /** The largest table of traceback bits, a few MB for each kind of bit. */
    private static final long MAX_ALIGNMENT_CELLS = 25_000_000L;

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() > 2 && !OptionTable.checkOptions(ast, 3, engine)) {
        return F.NIL;
      }
      final OptionArgs options = new OptionArgs(ast.topHead(), ast, 3, engine);
      final IExpr gapPenalty = options.getOption(S.GapPenalty);
      final GapCost gap = GapCost.of(gapPenalty);
      if (gap == null) {
        // `1` is not a valid GapPenalty value.
        return Errors.printMessage(ast.topHead(), "biogap", F.list(gapPenalty), engine);
      }
      final IExpr method = options.getOption(S.Method);
      final boolean local = method.isString("Local");
      if (!local && !method.isString("Global") && !method.isAutomatic()) {
        // `1` is not a known alignment Method.
        return Errors.printMessage(ast.topHead(), "biomethod", F.list(method), engine);
      }
      final boolean ignoreCase = options.isTrue(S.IgnoreCase);
      final IExpr rules = options.getOption(S.SimilarityRules);
      ToDoubleBiFunction<IExpr, IExpr> similarity = null;
      if (!rules.isAutomatic()) {
        similarity = similarityRules(rules, ignoreCase, engine);
        if (similarity == null) {
          return unsupportedRules(ast, rules, engine);
        }
      }
      final IExpr arg1 = ast.arg1();
      final IExpr arg2 = ast.arg2();
      if (arg1.isList() != arg2.isList()) {
        return F.NIL;
      }
      final IExpr[] a = elementsOf(arg1);
      final IExpr[] b = elementsOf(arg2);
      if (a == null || b == null) {
        return F.NIL;
      }
      final long cells = (a.length + 1L) * (b.length + 1L);
      if (cells > MAX_ALIGNMENT_CELLS) {
        // the traceback table grows with the product of the lengths
        ASTElementLimitExceeded.throwIt(cells);
      }
      final IExpr[] x = compared(a, ignoreCase);
      final IExpr[] y = compared(b, ignoreCase);
      final Parts parts = arg1.isList() //
          ? new Parts(a, b, true, !options.isFalse(S.MergeDifferences))
          : new Parts(x, y, false, !options.isFalse(S.MergeDifferences));
      try {
        final PairScores scores = new PairScores(reversed(x), reversed(y), similarity, gap);
        new Traceback(a.length, b.length, scores, gap, local, engine).walk(parts);
      } catch (ScoreException e) {
        return unsupportedRules(ast, rules, engine);
      }
      return parts.result();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.List( //
          F.Rule(S.GapPenalty, F.C0), //
          F.Rule(S.IgnoreCase, S.False), //
          F.Rule(S.MergeDifferences, S.True), //
          F.Rule(S.Method, F.stringx("Global")), //
          F.Rule(S.SimilarityRules, S.Automatic)));
    }
  }

  /**
   * The optimal alignment of <code>x</code> and <code>y</code>, walked from its start.
   *
   * <p>
   * With <code>score(i, j)</code> the best score of aligning <code>x[i..]</code> with
   * <code>y[j..]</code>, the walk only asks which steps are optimal at <code>(i, j)</code>. These
   * bits are kept for each cell; the scores themselves only need the row below.
   *
   * <p>
   * <code>x</code> and <code>y</code> are the two sequences reversed, so the walk starts at their
   * ends. Among alignments with the same score that is the one with its gaps as early as possible.
   */
  private static final class Traceback {
    private final int n;
    private final int m;
    private final PairScores scores;
    /** Aligning x[i] with y[j] is optimal. */
    private final BitSet diagonalBest = new BitSet();
    /** Starting a gap in y, a step down x, is optimal. */
    private final BitSet downBest = new BitSet();
    /** A gap in y which reached (i, j) has to go on. */
    private final BitSet downGoesOn = new BitSet();
    /** A gap in x which reached (i, j) has to go on. */
    private final BitSet rightGoesOn = new BitSet();
    /** Nothing after (i, j) improves a local alignment. */
    private final BitSet end = new BitSet();
    private int startI = 0;
    private int startJ = 0;

    Traceback(int n, int m, PairScores scores, GapCost gap, boolean local, EvalEngine engine) {
      this.n = n;
      this.m = m;
      this.scores = scores;
      double[] below = new double[m + 1];
      double[] current = new double[m + 1];
      // the best scores behind (i + 1, j) and (i, j) if a gap in y is open there
      double[] downBelow = new double[m + 1];
      double[] down = new double[m + 1];
      double best = 0.0;
      startI = local ? n : 0;
      startJ = local ? m : 0;
      for (int i = n; i >= 0; i--) {
        engine.checkTimeLimit();
        final double[] row = i < n ? scores.row(i) : null;
        double right = Double.NEGATIVE_INFINITY;
        for (int j = m; j >= 0; j--) {
          final int cell = cell(i, j);
          final double byDiagonal = i < n && j < m ? below[j + 1] + row[scores.column(j)]
              : Double.NEGATIVE_INFINITY;
          final double byDown = i < n ? downBelow[j] + scores.gapX[i] : Double.NEGATIVE_INFINITY;
          final double byRight = j < m ? right + scores.gapY[j] : Double.NEGATIVE_INFINITY;
          double score = Math.max(byDiagonal, Math.max(byDown, byRight) - gap.open);
          if (i == n && j == m) {
            score = 0.0;
          }
          if (local && score <= 0.0) {
            score = 0.0;
            end.set(cell);
          } else {
            if (score == byDiagonal) {
              diagonalBest.set(cell);
            }
            if (score == byDown - gap.open) {
              downBest.set(cell);
            }
          }
          if (byDown > score) {
            downGoesOn.set(cell);
          }
          if (byRight > score) {
            rightGoesOn.set(cell);
          }
          down[j] = Math.max(score, byDown);
          right = Math.max(score, byRight);
          current[j] = score;
          if (local && score > 0.0 && score >= best) {
            best = score;
            startI = i;
            startJ = j;
          }
        }
        double[] swap = below;
        below = current;
        current = swap;
        swap = downBelow;
        downBelow = down;
        down = swap;
      }
    }

    private int cell(int i, int j) {
      return i * (m + 1) + j;
    }

    void walk(Parts parts) {
      int i = startI;
      int j = startJ;
      final List<int[]> steps = new ArrayList<int[]>();
      while (i < n || j < m) {
        final int cell = cell(i, j);
        if (end.get(cell)) {
          break;
        }
        if (i < n && j < m && diagonalBest.get(cell)) {
          steps.add(new int[] {i++, j++});
        } else if (i < n && (j == m || downBest.get(cell))) {
          do {
            steps.add(new int[] {i++, -1});
          } while (i < n && downGoesOn.get(cell(i, j)));
        } else {
          do {
            steps.add(new int[] {-1, j++});
          } while (j < m && rightGoesOn.get(cell(i, j)));
        }
      }
      // back to the order of the sequences themselves
      parts.unaligned(0, n - i, 0, m - j);
      for (int k = steps.size() - 1; k >= 0; k--) {
        final int[] step = steps.get(k);
        if (step[1] < 0) {
          parts.onlyInA(n - 1 - step[0]);
        } else if (step[0] < 0) {
          parts.onlyInB(m - 1 - step[1]);
        } else if (scores.equal(step[0], step[1])) {
          parts.common(n - 1 - step[0]);
        } else {
          parts.substitution(n - 1 - step[0], m - 1 - step[1]);
        }
      }
      parts.unaligned(n - startI, n, m - startJ, m);
    }
  }

  /** Collects the steps of an alignment as common runs and pairs of differing parts. */
  private static final class Parts {
    private enum Kind {
      NONE, COMMON, SUBSTITUTION, ONLY_A, ONLY_B, UNALIGNED
    }

    private final IExpr[] a;
    private final IExpr[] b;
    /** Whether the parts are lists, and strings otherwise. */
    private final boolean lists;
    /** Whether neighboring substitutions and gaps form one pair. */
    private final boolean merge;
    private final IASTAppendable result = F.ListAlloc();
    private final List<IExpr> partOfA = new ArrayList<IExpr>();
    private final List<IExpr> partOfB = new ArrayList<IExpr>();
    private Kind kind = Kind.NONE;

    Parts(IExpr[] a, IExpr[] b, boolean lists, boolean merge) {
      this.a = a;
      this.b = b;
      this.lists = lists;
      this.merge = merge;
    }

    void common(int i) {
      start(Kind.COMMON);
      partOfA.add(a[i]);
    }

    /** The elements before or after a local alignment. */
    void unaligned(int fromA, int toA, int fromB, int toB) {
      if (fromA < toA || fromB < toB) {
        start(Kind.UNALIGNED);
        partOfA.addAll(Arrays.asList(a).subList(fromA, toA));
        partOfB.addAll(Arrays.asList(b).subList(fromB, toB));
      }
    }

    void substitution(int i, int j) {
      start(Kind.SUBSTITUTION);
      partOfA.add(a[i]);
      partOfB.add(b[j]);
    }

    void onlyInA(int i) {
      start(Kind.ONLY_A);
      partOfA.add(a[i]);
    }

    void onlyInB(int j) {
      start(Kind.ONLY_B);
      partOfB.add(b[j]);
    }

    private void start(Kind next) {
      boolean sameRun =
          kind == next || (merge && kind != Kind.COMMON && next != Kind.COMMON);
      if (!sameRun) {
        finish();
      }
      kind = next;
    }

    private void finish() {
      if (kind == Kind.COMMON) {
        result.append(join(partOfA));
      } else if (kind != Kind.NONE) {
        result.append(F.list(join(partOfA), join(partOfB)));
      }
      partOfA.clear();
      partOfB.clear();
      kind = Kind.NONE;
    }

    IExpr result() {
      finish();
      if (a.length == 0 && b.length == 0) {
        // two empty sequences have the empty part in common
        result.append(join(List.of()));
      }
      return result;
    }

    private IExpr join(List<IExpr> elements) {
      if (lists) {
        IASTAppendable list = F.ListAlloc(elements.size());
        elements.forEach(list::append);
        return list;
      }
      StringBuilder buf = new StringBuilder();
      elements.forEach(c -> buf.append(c.toString()));
      return F.stringx(buf.toString());
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private AlignmentFunctions() {}
}
