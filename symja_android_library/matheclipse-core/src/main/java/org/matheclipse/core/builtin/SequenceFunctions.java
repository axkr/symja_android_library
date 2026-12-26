package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

public class SequenceFunctions {
  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.AllSameBy.setEvaluator(new AllSameBy());
      S.ComapApply.setEvaluator(new ComapApply());
      S.FindRepeat.setEvaluator(new FindRepeat());
      S.FindTransientRepeat.setEvaluator(new FindTransientRepeat());
      S.PositionLargest.setEvaluator(new PositionExtreme(true));
      S.PositionSmallest.setEvaluator(new PositionExtreme(false));
      S.SequenceCases.setEvaluator(new SequenceCases());
      S.SequenceCount.setEvaluator(new SequenceCount());
      S.SequencePosition.setEvaluator(new SequencePosition());
      S.SequenceReplace.setEvaluator(new SequenceReplace());
      S.SequenceSplit.setEvaluator(new SequenceSplit());
      S.Subsequences.setEvaluator(new Subsequences());
      S.SymmetricDifference.setEvaluator(new SymmetricDifference());
      S.Upsample.setEvaluator(new Upsample());
    }
  }

  /**
   * The largest number of matches, an optional argument.
   *
   * @return <code>-1</code> after a message if the argument isn't a non-negative integer or
   *         <code>Infinity</code>
   */
  private static int maxMatches(IAST ast, int position, EvalEngine engine) {
    final IExpr n = engine.evaluate(ast.get(position));
    if (n.isInfinity()) {
      return Integer.MAX_VALUE;
    }
    if (!n.isInteger() || n.isNegative()) {
      // Non-negative integer or Infinity expected at position `1` in `2`.
      Errors.printPositionMessage(ast.topHead(), "innf", ast, position, engine);
      return -1;
    }
    return ((IInteger) n).toIntDefault(Integer.MAX_VALUE);
  }

  /**
   * <code>f(list, pattern)</code> with the option <code>Overlaps</code>: checks the option and the
   * arguments, then calls {@link #apply} with the matches.
   */
  private abstract static class AbstractSequenceOverlaps extends AbstractFunctionOptionEvaluator {

    /** Whether a third argument may bound the number of matches. */
    protected boolean isBounded() {
      return true;
    }

    /** Whether the pattern may be a rule. */
    protected boolean isRuleAllowed() {
      return false;
    }

    protected abstract IExpr apply(IAST list, List<SequenceMatcher.Match> matches);

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, int argSize, IExpr[] options,
        EvalEngine engine, IAST originalAST) {
      try {
        if (argSize == 3 && !isBounded()) {
          return Errors.printNonOption(ast.topHead(), ast, 3, 2, engine);
        }
        final IExpr overlaps = options[0];
        if (!(overlaps == S.All || overlaps.isFalse() || overlaps.isTrue())) {
          // Value of option `1` must be True, False or All.
          return Errors.printOptionValue(ast.topHead(), "ovls", S.Overlaps, overlaps, engine);
        }
        final IExpr arg1 = engine.evaluate(ast.arg1());
        if (!arg1.isList()) {
          // List expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
        }
        final IExpr pattern = engine.evalPattern(ast.arg2());
        final boolean isRule = pattern.isRuleAST();
        if ((isRule && !isRuleAllowed())
            || !SequenceMatcher.matchesLists(isRule ? pattern.first() : pattern)) {
          // List or pattern matching a list expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "lstpat", ast, 2, engine);
        }
        final int maxMatches = argSize == 3 ? maxMatches(ast, 3, engine) : Integer.MAX_VALUE;
        if (maxMatches < 0) {
          return F.NIL;
        }
        return apply((IAST) arg1, SequenceMatcher.matches((IAST) arg1, F.List(pattern),
            overlaps, maxMatches, engine));
      } catch (final ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Overlaps, S.False);
    }
  }

  private static final class SequenceCases extends AbstractSequenceOverlaps {

    @Override
    protected boolean isRuleAllowed() {
      return true;
    }

    @Override
    protected IExpr apply(IAST list, List<SequenceMatcher.Match> matches) {
      return F.mapRange(0, matches.size(), i -> matches.get(i).value());
    }
  }

  private static final class SequenceCount extends AbstractSequenceOverlaps {

    @Override
    protected boolean isBounded() {
      return false;
    }

    @Override
    protected IExpr apply(IAST list, List<SequenceMatcher.Match> matches) {
      return F.ZZ(matches.size());
    }
  }

  private static final class SequencePosition extends AbstractSequenceOverlaps {

    @Override
    protected IExpr apply(IAST list, List<SequenceMatcher.Match> matches) {
      return F.mapRange(0, matches.size(),
          i -> F.List(F.ZZ(matches.get(i).start()), F.ZZ(matches.get(i).end() - 1)));
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Overlaps, S.True);
    }
  }

  private static final class SequenceReplace extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      try {
        final IExpr arg1 = engine.evaluate(ast.arg1());
        if (!arg1.isList()) {
          // List expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
        }
        final IExpr arg2 = engine.evalPattern(ast.arg2());
        final IAST rules = arg2.isListOfRules() ? (IAST) arg2 : F.List(arg2);
        if (!rules.forAll(rule -> rule.isRuleAST())) {
          // `1` is neither a rule nor a list of replacement rules, and so cannot be used for
          // replacing.
          return Errors.printMessage(S.SequenceReplace, "reps", F.List(arg2), engine);
        }
        if (!rules.forAll(rule -> SequenceMatcher.matchesLists(rule.first()))) {
          return Errors.printMessage(S.SequenceReplace, "lstpat", F.CEmptyList, engine);
        }
        final int maxMatches = ast.isAST3() ? maxMatches(ast, 3, engine) : Integer.MAX_VALUE;
        if (maxMatches < 0) {
          return F.NIL;
        }
        final IAST list = (IAST) arg1;
        final IASTAppendable result = F.ListAlloc(list.argSize());
        int end = 1;
        int count = 0;
        for (SequenceMatcher.Match m : SequenceMatcher.matches(list, rules, S.False,
            Integer.MAX_VALUE, engine)) {
          // an empty run has nothing to replace
          if (!m.isEmpty()) {
            if (count++ == maxMatches) {
              break;
            }
            result.appendArgs(end, m.start(), i -> list.get(i));
            result.append(m.value());
            end = m.end();
          }
        }
        result.appendArgs(end, list.size(), i -> list.get(i));
        return result;
      } catch (final ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "lstpat",
          F.stringx(Errors.SEQUENCEREPLACE_LSTPAT));
      newSymbol.putMessage(IPatternMatcher.SET, "reps", F.stringx(Errors.SEQUENCEREPLACE_REPS));
    }
  }

  private static final class SequenceSplit extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      try {
        final IExpr arg1 = engine.evaluate(ast.arg1());
        if (!arg1.isList()) {
          // List expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
        }
        int maxParts = Integer.MAX_VALUE;
        if (ast.isAST3()) {
          final IExpr arg3 = engine.evaluate(ast.arg3());
          if (!arg3.isInfinity()) {
            if (!arg3.isInteger() || !arg3.isPositive()) {
              // Positive integer or Infinity expected at position `1` in `2`.
              return Errors.printPositionMessage(ast.topHead(), "ipnf", ast, 3, engine);
            }
            maxParts = ((IInteger) arg3).toIntDefault(Integer.MAX_VALUE);
          }
        }
        final IExpr arg2 = engine.evalPattern(ast.arg2());
        final IAST patterns = arg2.isListOfRules() || arg2.isListOfLists() ? (IAST) arg2 //
            : F.List(arg2);
        if (!patterns.forAll(
            p -> SequenceMatcher.matchesLists(p.isRuleAST() ? p.first() : p))) {
          // List or pattern matching a list expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "lstpat", ast, 2, engine);
        }
        return split((IAST) arg1, patterns, maxParts, engine);
      } catch (final ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      }
    }

    /** The non-empty parts between the matches, with the values of the rules between them. */
    private static IExpr split(IAST list, IAST patterns, int maxParts, EvalEngine engine) {
      final List<SequenceMatcher.Match> matches =
          SequenceMatcher.matches(list, patterns, S.False, Integer.MAX_VALUE, engine);
      if (matches.isEmpty()) {
        return F.List(list);
      }
      final IASTAppendable result = F.ListAlloc(2 * matches.size() + 1);
      int end = 1;
      // an empty part counts, except for the one before the first match
      int parts = 0;
      for (int i = 0; i < matches.size() && parts + 1 < maxParts; i++) {
        final SequenceMatcher.Match m = matches.get(i);
        if (m.start() > end) {
          result.append(list.subList(end, m.start()));
          parts++;
        } else if (i > 0) {
          parts++;
        }
        if (m.isRule()) {
          result.append(m.value());
        }
        end = m.end();
      }
      if (end < list.size()) {
        result.append(list.subList(end, list.size()));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class Subsequences extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.argSize() <= 3) {
        IExpr arg1 = ast.arg1();
        if (arg1.isAST()) {
          IAST list = (IAST) arg1;
          int size = list.argSize();
          if (ast.isAST3() && ast.arg3() != S.All && ast.arg3().toIntDefault() < 0) {
            return selected(ast, engine);
          }
          int limit = ast.isAST3() ? ast.arg3().toIntDefault(Integer.MAX_VALUE) : Integer.MAX_VALUE;

          // the lengths from, from+step, ... through; they may be larger than the list
          BigInteger bigSize = BigInteger.valueOf(size);
          BigInteger from = BigInteger.ZERO;
          BigInteger through = bigSize;
          BigInteger step = BigInteger.ONE;
          if (ast.argSize() >= 2) {
            IExpr arg2 = ast.arg2();
            if (arg2.isList() && arg2.argSize() >= 1 && arg2.argSize() <= 3) {
              IAST list2 = (IAST) arg2;
              // the shortest length is finite
              from = list2.arg1().isInfinity() ? null : subsequenceLength(list2.arg1(), bigSize);
              through = list2.argSize() >= 2 ? subsequenceLength(list2.arg2(), bigSize) : from;
              if (list2.argSize() == 3) {
                step = list2.arg3().isInteger() ? ((IInteger) list2.arg3()).toBigNumerator()
                    : null;
              }
              if (from == null || through == null || step == null || step.signum() == 0) {
                return invalidLengths(ast, engine);
              }
            } else if (arg2.isInteger() || arg2.isInfinity()) {
              through = subsequenceLength(arg2, bigSize);
              if (through == null) {
                return invalidLengths(ast, engine);
              }
            } else if (arg2 != S.All) {
              return invalidLengths(ast, engine);
            }
          }

          BigInteger absStep = step.abs();
          if (step.signum() < 0 && from.compareTo(bigSize) > 0) {
            // skip the lengths beyond the list in whole steps
            BigInteger skip =
                from.subtract(bigSize).add(absStep).subtract(BigInteger.ONE).divide(absStep);
            from = from.subtract(skip.multiply(absStep));
          }
          IASTAppendable result = F.ListAlloc();
          for (BigInteger length = from; result.argSize() < limit; length = length.add(step)) {
            if (step.signum() > 0 ? length.compareTo(through) > 0 || length.compareTo(bigSize) > 0
                : length.compareTo(through) < 0 || length.signum() < 0) {
              break;
            }
            int len = length.intValue();
            if (len == 0) {
              // exactly one empty subsequence (retaining the input's head)
              result.append(list.subList(1, 1));
            } else {
              // all contiguous windows of this length, left to right
              for (int i = 1; i <= size - len + 1 && result.argSize() < limit; i++) {
                result.append(list.subList(i, i + len));
              }
            }
          }
          if (limit < Integer.MAX_VALUE && result.argSize() < limit) {
            return notAllTaken(ast, F.list(F.C1, F.ZZ(limit), F.C1), result.argSize(), engine);
          }
          return result;
        }
      }
      return F.NIL;
    }

    /**
     * The subsequences which the third argument selects as in <code>Take</code>:
     * <code>-m</code>, <code>{m}</code>, <code>{m, n}</code> or <code>{m, n, s}</code>.
     */
    private static @AllowNIL IExpr selected(IAST ast, EvalEngine engine) {
      IExpr spec = ast.arg3();
      if (spec == S.None) {
        return ((IAST) ast.arg1()).copyHead();
      }
      final int argSize = spec.isList() ? spec.argSize() : 0;
      final boolean integers = spec.isList()
          ? argSize >= 1 && argSize <= 3 && ((IAST) spec).forAll(x -> F.isPresent(x.toIntDefault()))
              && (argSize < 3 || !((IAST) spec).arg3().isZero())
          : F.isPresent(spec.toIntDefault());
      if (!integers) {
        // Position `1` of `2` must be All, None, m, {m}, {m, n} or {m, n, s}, ...
        return Errors.printMessage(S.Subsequences, "seq", F.List(F.C3, ast), engine);
      }
      if (argSize == 1 && spec.first().isZero()) {
        return F.CEmptyList;
      }
      IExpr all = engine.evaluate(ast.most());
      if (!all.isList()) {
        return F.NIL;
      }
      final int size = all.argSize();
      IExpr from = argSize == 0 ? spec : spec.first();
      IExpr through = argSize == 0 ? F.CN1 : argSize == 1 ? spec.first() : spec.second();
      final int m = from.toIntDefault();
      final int n = through.toIntDefault();
      if (m == 0 || n == 0 || Math.abs((long) m) > size || Math.abs((long) n) > size) {
        IExpr step = argSize == 3 ? ((IAST) spec).arg3() : F.C1;
        return notAllTaken(ast, F.list(from, through, step), size, engine);
      }
      return engine.evaluate(F.Take(all, spec));
    }

    private static IExpr notAllTaken(IAST ast, IAST sequence, int size, EvalEngine engine) {
      // Not all elements were found when attempting to take the sequence `1` from `2`, which has
      // length `3`.
      return Errors.printMessage(S.Subsequences, "seqtake",
          F.List(sequence, ast.most(), F.ZZ(size)), engine);
    }

    private static IExpr invalidLengths(IAST ast, EvalEngine engine) {
      // Position `1` of `2` must be All, Infinity, nmax, {nmin}, {nmin, nmax} or {nmin, nmax,
      // dn}, ...
      return Errors.printMessage(S.Subsequences, "nninfseq", F.List(F.C2, ast), engine);
    }

    /**
     * A length of a subsequence: a non-negative integer, <code>Infinity</code> is the length of the
     * list.
     *
     * @return <code>null</code> if <code>expr</code> is no length
     */
    private static BigInteger subsequenceLength(IExpr expr, BigInteger size) {
      if (expr.isInfinity()) {
        return size;
      }
      if (expr.isInteger() && !expr.isNegative()) {
        return ((IInteger) expr).toBigNumerator();
      }
      return null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * <code>AllSameBy(list, f)</code> - test if <code>f</code> gives the same value for all elements
   * of <code>list</code>. <code>AllSameBy(f)</code> is the operator form.
   */
  private static final class AllSameBy extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!ast.arg1().isListOrAssociation()) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg1();
      IExpr function = ast.arg2();
      IExpr first = F.NIL;
      for (int i = 1; i < list.size(); i++) {
        IExpr value = engine.evaluate(F.unaryAST1(function, list.get(i)));
        if (first.isNIL()) {
          first = value;
        } else if (!Predicates.isSameQ(first, value)) {
          return S.False;
        }
      }
      return S.True;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }

  /**
   * <code>ComapApply(f(g, h), {x, y})</code> - apply each element of the first argument to the
   * sequence of the elements of the second argument. With <code>Heads -&gt; True</code> the head of
   * the first argument is applied too.
   */
  private static final class ComapApply extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      if (argSize != 2) {
        return F.NIL;
      }
      IExpr functions = ast.arg1();
      if (!functions.isASTOrAssociation()) {
        return functions;
      }
      IExpr arguments = ast.arg2();
      IAST result = ((IAST) functions).map(x -> F.Apply(x, arguments));
      if (option[0].isTrue() && !functions.isAssociation()) {
        return result.setAtCopy(0, F.Apply(functions.head(), arguments));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  /**
   * The elements of the first argument of <code>FindRepeat, FindTransientRepeat</code>: a list, an
   * association or a string.
   */
  private static final class RepeatElements {
    private final IExpr sequence;
    private final IExpr[] items;
    private final BiPredicate<IExpr, IExpr> sameTest;

    private RepeatElements(IExpr sequence, IExpr[] items, BiPredicate<IExpr, IExpr> sameTest) {
      this.sequence = sequence;
      this.items = items;
      this.sameTest = sameTest;
    }

    /**
     * @return <code>null</code> if <code>sequence</code> is no list, association or string
     */
    static RepeatElements of(IExpr sequence, IExpr sameTest, EvalEngine engine) {
      IExpr[] items;
      if (sequence.isString()) {
        int[] codePoints = sequence.toString().codePoints().toArray();
        items = new IExpr[codePoints.length];
        for (int i = 0; i < codePoints.length; i++) {
          items[i] = F.stringx(new String(Character.toChars(codePoints[i])));
        }
      } else if (sequence.isListOrAssociation()) {
        items = new IExpr[sequence.argSize()];
        for (int i = 0; i < items.length; i++) {
          items[i] = ((IAST) sequence).get(i + 1);
        }
      } else {
        return null;
      }
      return new RepeatElements(sequence, items, Predicates.identicalTest(sameTest, engine));
    }

    int length() {
      return items.length;
    }

    boolean same(int i, int j) {
      return sameTest.test(items[i], items[j]);
    }

    /** The elements <code>from &lt;= i &lt; to</code> (counted from 0) with the input's type. */
    IExpr slice(int from, int to) {
      if (sequence.isString()) {
        StringBuilder buf = new StringBuilder();
        for (int i = from; i < to; i++) {
          buf.append(items[i].toString());
        }
        return F.stringx(buf.toString());
      }
      if (sequence.isAssociation()) {
        IAssociation assoc = F.assoc();
        for (int i = from; i < to; i++) {
          assoc.appendRule(((IAssociation) sequence).getRule(i + 1));
        }
        return assoc;
      }
      return ((IAST) sequence).subList(from + 1, to + 1);
    }
  }

  /**
   * <code>FindRepeat(seq)</code> - the shortest sequence which, repeated, reproduces
   * <code>seq</code>; the last repetition may be incomplete. <code>FindRepeat(seq, n)</code> needs
   * at least <code>n</code> whole repetitions and gives the empty sequence if there is no such
   * period; <code>{n}</code> is the same for the only level of the sequence. The option
   * <code>SameTest</code> decides which elements are the same.
   */
  private static final class FindRepeat extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      int minRepeats = 1;
      if (argSize == 2 && ast.arg2().isList() && ast.arg2().argSize() > 1) {
        return arrayBlock(ast, engine);
      }
      if (argSize == 2) {
        minRepeats = (ast.arg2().isList1() ? ast.arg2().first() : ast.arg2()).toIntDefault();
        if (minRepeats < 1) {
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intpm", ast, 2, engine);
        }
      }
      RepeatElements elements = RepeatElements.of(ast.arg1(), option[0], engine);
      if (elements == null) {
        // The first argument `1` to `2` is expected to be a list, an association or a string.
        return Errors.printMessage(ast.topHead(), "arg1", F.list(ast.arg1(), ast.topHead()),
            engine);
      }
      int length = elements.length();
      for (int period = 1; period <= length / minRepeats; period++) {
        engine.checkTimeLimit();
        boolean repeats = true;
        for (int i = period; repeats && i < length; i++) {
          repeats = elements.same(i, i % period);
        }
        if (repeats) {
          return elements.slice(0, period);
        }
      }
      return elements.slice(0, 0);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /** The permutation of the levels which exchanges the first one and <code>level</code>. */
    private static IAST exchange(int level, int depth) {
      return F.mapRange(1, depth + 1, k -> F.ZZ(k == 1 ? level : k == level ? 1 : k));
    }

    /**
     * The smallest block of an array which repeats at least <code>{n1, n2, ...}</code> times in the
     * directions of the first levels, one level after the other.
     */
    private static @AllowNIL IExpr arrayBlock(IAST ast, EvalEngine engine) {
      final IAST counts = (IAST) ast.arg2();
      if (!counts.forAll(x -> x.toIntDefault() > 0)) {
        // Positive machine-sized integer expected at position `2` in `1`.
        return Errors.printPositionMessage(ast.topHead(), "intpm", ast, 2, engine);
      }
      final IExpr array = ast.arg1();
      final IExpr depth = array.isList() ? engine.evaluate(F.ArrayDepth(array)) : F.C0;
      if (depth.toIntDefault(0) < counts.argSize()) {
        // The length of the repetition specification `1` should be less than or equal to the array
        // depth of `2`.
        return Errors.printMessage(ast.topHead(), "incl", F.list(counts, array), engine);
      }
      IExpr block = array;
      for (int level = 1; level <= counts.argSize(); level++) {
        // the slices along this level as the elements of a list
        final IAST exchange = exchange(level, depth.toIntDefault());
        final IExpr slices =
            level == 1 ? block : engine.evaluate(F.Transpose(block, exchange));
        final IExpr repeated =
            engine.evaluate(F.binaryAST2(S.FindRepeat, slices, counts.get(level)));
        if (!repeated.isList() || repeated.isEmptyList()) {
          return F.CEmptyList;
        }
        block = level == 1 ? repeated : engine.evaluate(F.Transpose(repeated, exchange));
      }
      return block;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "incl",
          F.stringx("The length of the repetition specification `1` should be less than or equal "
              + "to the array depth of `2`."));
      newSymbol.putMessage(IPatternMatcher.SET, "arg1",
          F.stringx("The first argument `1` to `2` is expected to be a list, an association "
              + "or a string."));
      setOptions(newSymbol, S.SameTest, S.Automatic);
    }
  }

  /**
   * <code>FindTransientRepeat(seq, n)</code> - split <code>seq</code> into
   * <code>{transient, repeat}</code>, where <code>repeat</code> occurs at least <code>n</code>
   * times at the end of <code>seq</code>. Among all such splits the shortest transient is chosen,
   * and among those the shortest repeat. The option <code>SameTest</code> decides which elements
   * are the same.
   */
  private static final class FindTransientRepeat extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      int minRepeats = ast.arg2().toIntDefault();
      if (minRepeats < 1) {
        // Positive machine-sized integer expected at position `2` in `1`.
        return Errors.printPositionMessage(ast.topHead(), "intpm", ast, 2, engine);
      }
      RepeatElements elements = RepeatElements.of(ast.arg1(), option[0], engine);
      if (elements == null) {
        return F.NIL;
      }
      int length = elements.length();
      int bestTransient = length;
      int bestPeriod = 0;
      for (int period = 1; period <= length; period++) {
        engine.checkTimeLimit();
        int repeats = 1;
        while ((repeats + 1) * period <= length
            && sameBlock(elements, length - (repeats + 1) * period, length - period, period)) {
          repeats++;
        }
        int transientLength = length - repeats * period;
        if (repeats >= minRepeats && transientLength < bestTransient) {
          bestTransient = transientLength;
          bestPeriod = period;
        }
      }
      return F.list(elements.slice(0, bestTransient),
          elements.slice(bestTransient, bestTransient + bestPeriod));
    }

    private static boolean sameBlock(RepeatElements elements, int start1, int start2, int length) {
      for (int i = 0; i < length; i++) {
        if (!elements.same(start1 + i, start2 + i)) {
          return false;
        }
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.SameTest, S.Automatic);
    }
  }

  /**
   * <code>PositionLargest(list)</code>, <code>PositionSmallest(list)</code> - the positions of the
   * extreme value of <code>list</code>; with a number <code>n</code> as second argument one list of
   * positions for each of the <code>n</code> extreme values; a third argument is an ordering
   * function, which gives <code>1</code> if its arguments are in order, <code>-1</code> if they are
   * not and <code>0</code> if they tie. Without it the elements must be numeric.
   */
  private static final class PositionExtreme extends AbstractFunctionEvaluator {
    /** The result of a comparison which gave no order. */
    private static final int NO_ORDER = Integer.MIN_VALUE;

    private final boolean largest;

    PositionExtreme(boolean largest) {
      this.largest = largest;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.arg1().isAssociation() && ast.arg1().argSize() > 0) {
        // the positions of the values of an association
        IAssociation association = (IAssociation) ast.arg1();
        return ast.setAtCopy(1,
            F.mapRange(1, association.size(), i -> association.getValue(i)));
      }
      if (!ast.arg1().isAST() || ast.arg1().isAssociation()) {
        return F.NIL;
      }
      IAST list = (IAST) ast.arg1();
      int count = -1;
      if (ast.argSize() >= 2 && ast.arg2() != S.Automatic) {
        IExpr countSpec = ast.arg2().isAST(S.UpTo, 2) ? ast.arg2().first() : ast.arg2();
        count = countSpec.toIntDefault();
        if (count < 0) {
          // Positive machine-sized integer or Automatic expected at position `2` in `1`.
          return Errors.printMessage(ast.topHead(), "intpma", F.list(ast, F.C2), engine);
        }
      }
      if (list.argSize() == 0) {
        // no element, no position
        return F.CEmptyList;
      }
      if (list.argSize() == 1 && count != 0) {
        // the only element needs no comparison
        return ast.argSize() >= 2 && ast.arg2() != S.Automatic ? F.list(F.list(F.C1))
            : F.list(F.C1);
      }
      IExpr orderFunction = ast.isAST3() ? ast.arg3() : F.NIL;
      if (orderFunction.isNIL() && !list.forAll(x -> !Double.isNaN(x.evalfNaN()))) {
        // Input `1` is not a real-valued vector.
        return Errors.printMessage(ast.topHead(), "rvec2", F.list(list), engine);
      }

      // the distinct values in ascending order, with the ascending positions of each one
      List<IExpr> values = new ArrayList<>();
      List<IASTAppendable> groups = new ArrayList<>();
      for (int i = 1; i < list.size(); i++) {
        engine.checkTimeLimit();
        IExpr element = list.get(i);
        int low = 0;
        int high = values.size();
        int group = -1;
        while (group < 0 && low < high) {
          int middle = (low + high) >>> 1;
          int order = compare(orderFunction, values.get(middle), element, engine);
          if (order == NO_ORDER) {
            // Input `1` is not a real-valued vector.
            return Errors.printMessage(ast.topHead(), "rvec2", F.list(list), engine);
          }
          if (order == 0) {
            group = middle;
          } else if (order > 0) {
            low = middle + 1;
          } else {
            high = middle;
          }
        }
        if (group < 0) {
          values.add(low, element);
          groups.add(low, F.ListAlloc());
          group = low;
        }
        groups.get(group).append(F.ZZ(i));
      }
      return extremeGroups(groups, count);
    }

    /** The result of the ordering function, or the numeric order if there is none. */
    private static int compare(IExpr orderFunction, IExpr x, IExpr y, EvalEngine engine) {
      if (orderFunction.isNIL()) {
        if (x.isRational() && y.isRational()) {
          return -Integer.signum(x.compareTo(y));
        }
        return -Double.compare(x.evalfNaN(), y.evalfNaN());
      }
      int order = engine.evaluate(F.binaryAST2(orderFunction, x, y)).toIntDefault();
      return order >= -1 && order <= 1 ? order : NO_ORDER;
    }

    /**
     * Take the <code>count</code> extreme groups from the groups of positions, which are given in
     * ascending order of their values. The largest values are built as the reversal of the
     * ascending structure, so the positions of a group run downwards if more than one value was
     * asked for.
     *
     * @param count the number of values, or <code>-1</code> for the positions of the extreme value
     */
    private IExpr extremeGroups(List<IASTAppendable> groups, int count) {
      int size = groups.size();
      if (count < 0) {
        return groups.get(largest ? size - 1 : 0);
      }
      int kept = Math.min(count, size);
      IASTAppendable result = F.ListAlloc(kept);
      for (int i = 0; i < kept; i++) {
        if (!largest) {
          result.append(groups.get(i));
        } else {
          IASTAppendable group = groups.get(size - 1 - i);
          result.append(count == 1 ? group : group.reverse(F.ListAlloc(group.size())));
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "intpma", F.stringx(
          "Positive machine-sized integer or Automatic expected at position `2` in `1`."));
      newSymbol.putMessage(IPatternMatcher.SET, "rvec2",
          F.stringx("Input `1` is not a real-valued vector."));
    }
  }

  /**
   * <code>SymmetricDifference(list1, list2, ...)</code> - the sorted elements which are in an odd
   * number of the lists. The option <code>SameTest</code> decides which elements are the same.
   */
  private static final class SymmetricDifference extends AbstractFunctionOptionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] option, EvalEngine engine,
        IAST originalAST) {
      if (argSize == 1 && ast.arg1().isAST() && !ast.arg1().isList()) {
        // a single expression which is no list is its own symmetric difference
        return ast.arg1();
      }
      for (int i = 1; i <= argSize; i++) {
        if (!ast.get(i).isAST()) {
          return F.NIL;
        }
        if (!ast.get(i).head().equals(ast.arg1().head())) {
          // Heads `1` and `2` at positions `3` and `4` are expected to be the same.
          return Errors.printMessage(ast.topHead(), "heads2",
              F.List(ast.get(i).head(), ast.arg1().head(), F.ZZ(i), F.C1), engine);
        }
      }
      IASTAppendable result = option[0] == S.Automatic ? identicalElements(ast, argSize)
          : elementsBySameTest(ast, argSize, option[0], engine);
      EvalAttributes.sort(result);
      if (option[0] == S.Automatic) {
        return result;
      }
      // one representative of the elements which the test takes to be the same
      BiPredicate<IExpr, IExpr> test = Predicates.identicalTest(option[0], engine);
      IASTAppendable representatives = ((IAST) ast.arg1()).copyHead();
      for (int i = 1; i < result.size(); i++) {
        IExpr element = result.get(i);
        if (!representatives.exists(x -> test.test(element, x))) {
          representatives.append(element);
        }
      }
      return representatives;
    }

    private static IASTAppendable identicalElements(IAST ast, int argSize) {
      Map<IExpr, int[]> counts = new HashMap<>();
      for (int i = 1; i <= argSize; i++) {
        IAST list = (IAST) ast.get(i);
        LinkedHashSet<IExpr> distinct = new LinkedHashSet<>();
        for (int j = 1; j < list.size(); j++) {
          distinct.add(list.get(j));
        }
        for (IExpr element : distinct) {
          counts.computeIfAbsent(element, x -> new int[1])[0]++;
        }
      }
      IASTAppendable result = ((IAST) ast.arg1()).copyHead();
      counts.forEach((element, count) -> {
        if ((count[0] & 1) == 1) {
          result.append(element);
        }
      });
      return result;
    }

    private static IASTAppendable elementsBySameTest(IAST ast, int argSize, IExpr sameTest,
        EvalEngine engine) {
      BiPredicate<IExpr, IExpr> test = Predicates.identicalTest(sameTest, engine);
      IASTAppendable result = ((IAST) ast.arg1()).copyHead();
      for (int k = 1; k <= argSize; k++) {
        IAST list = (IAST) ast.get(k);
        for (int i = 1; i < list.size(); i++) {
          engine.checkTimeLimit();
          IExpr element = list.get(i);
          int count = 1;
          for (int m = 1; m <= argSize; m++) {
            if (m != k && ((IAST) ast.get(m)).exists(x -> test.test(element, x))) {
              count++;
            }
          }
          if ((count & 1) == 1) {
            result.append(element);
          }
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.SameTest, S.Automatic);
    }
  }

  /**
   * <code>Upsample(list, n)</code> - insert <code>n-1</code> zeros behind each element of
   * <code>list</code>. <code>Upsample(list, n, offset)</code> puts each element at position
   * <code>offset</code> of its block of <code>n</code> elements.
   */
  private static final class Upsample extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList()) {
        return F.NIL;
      }
      // a single step or offset applies to every level of the array
      final int depth =
          Math.max(1, LinearAlgebraUtil.dimensions((IAST) ast.arg1()).size());
      if (!isArray(ast.arg1(), depth)) {
        // Expecting an image, a sound, audio or a nonempty array instead of `1`.
        return Errors.printMessage(ast.topHead(), "arrdata", F.list(ast.arg1()), engine);
      }
      final IExpr offset = ast.argSize() >= 3 ? ast.arg3() : F.C1;
      final int[] steps = new int[depth];
      final int[] offsets = new int[depth];
      final boolean stepsFit = !ast.arg2().isList() || ast.arg2().argSize() == depth;
      final boolean offsetsFit = !offset.isList() || offset.argSize() == depth;
      for (int k = 0; k < depth; k++) {
        steps[k] = !stepsFit ? 0
            : (ast.arg2().isList() ? ast.arg2().getAt(k + 1) : ast.arg2()).toIntDefault();
        if (steps[k] <= 0) {
          // `1` is not a positive machine integer or a vector of such numbers of length `2`.
          return Errors.printMessage(ast.topHead(), "factor", F.list(ast.arg2(), F.ZZ(depth)),
              engine);
        }
        offsets[k] = !offsetsFit ? 0
            : (offset.isList() ? offset.getAt(k + 1) : offset).toIntDefault();
        if (offsets[k] <= 0 || offsets[k] > steps[k]) {
          // `1` is not a positive machine integer not larger than a corresponding factor or a vector
          // of such numbers of length `2`.
          return Errors.printMessage(ast.topHead(), "phase", F.list(offset, F.ZZ(depth)), engine);
        }
      }
      if (ast.argSize() == 4 && !ast.arg4().isRealResult()) {
        // `1` is not a machine-sized real number.
        return Errors.printMessage(ast.topHead(), "valarr", F.list(ast.arg4()), engine);
      }
      return upsample((IAST) ast.arg1(), steps, offsets, 0,
          // the value of the inserted elements
          ast.argSize() == 4 ? ast.arg4() : F.C0);
    }

    /** Whether <code>expr</code> is a rectangular array of the given depth without empty lists. */
    private static boolean isArray(IExpr expr, int depth) {
      if (depth == 0) {
        return !expr.isList();
      }
      return expr.argSize() > 0 && ((IAST) expr).forAll(x -> isArray(x, depth - 1));
    }

    private static IAST upsample(IAST list, int[] steps, int[] offsets, int level, IExpr padding) {
      final int n = steps[level];
      long size = (long) n * list.argSize();
      if (size > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(size);
      }
      final boolean inner = level + 1 < steps.length;
      IASTAppendable result = F.ListAlloc((int) size);
      IExpr inserted = padding;
      for (int i = 1; i < list.size(); i++) {
        IExpr element = list.get(i);
        if (inner) {
          element = upsample((IAST) element, steps, offsets, level + 1, padding);
        }
        if (i == 1 && element.isList()) {
          inserted = filled((IAST) element, padding);
        }
        for (int j = 1; j <= n; j++) {
          result.append(j == offsets[level] ? element : inserted);
        }
      }
      return result;
    }

    /** An array of the shape of <code>shape</code> filled with <code>value</code>. */
    private static IAST filled(IAST shape, IExpr value) {
      return shape.map(x -> x.isList() ? filled((IAST) x, value) : value);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private SequenceFunctions() {}
}
