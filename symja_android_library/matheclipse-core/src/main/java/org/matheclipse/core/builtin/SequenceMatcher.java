package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.function.Function;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.Functors;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * Finds the runs of consecutive elements of a list which, taken as a list, match a pattern or the
 * left-hand side of a rule. <code>SequenceCases</code>, <code>SequenceCount</code>,
 * <code>SequencePosition</code>, <code>SequenceReplace</code> and <code>SequenceSplit</code> all
 * use it, so they agree on what a match is.
 */
final class SequenceMatcher {

  /**
   * A run <code>list[start..end-1]</code>; <code>value</code> is the right-hand side of the
   * matching rule, or the run if a pattern without a rule matched.
   */
  record Match(int start, int end, IExpr value, boolean isRule) {
    boolean isEmpty() {
      return start == end;
    }
  }

  /** The number of elements a pattern can match; {@link Integer#MAX_VALUE} is no bound. */
  private record Lengths(int min, int max) {
    static final Lengths ONE = new Lengths(1, 1);
    static final Lengths ANY = new Lengths(0, Integer.MAX_VALUE);

    Lengths plus(Lengths other) {
      return new Lengths(min + other.min, max == Integer.MAX_VALUE || other.max == Integer.MAX_VALUE
          ? Integer.MAX_VALUE
          : max + other.max);
    }

    Lengths or(Lengths other) {
      return new Lengths(Math.min(min, other.min), Math.max(max, other.max));
    }
  }

  /** A pattern or rule, prepared for the elements of one list. */
  private static final class Rule {
    /** The value for a run, or {@link F#NIL} if it doesn't match. */
    private final Function<IExpr, IExpr> value;
    private final boolean isRule;
    private final Lengths lengths;
    /** Try the shorter runs first. */
    private final boolean shortest;
    /** The positions at which a run can start, or <code>null</code> if that isn't known. */
    private final BitSet starts;
    /** The positions of the elements which can end a run, or <code>null</code>. */
    private final BitSet lasts;
    /**
     * For every position the end of the longest run in which each element can be part of a match,
     * or <code>null</code> if that isn't known.
     */
    private final int[] ends;

    Rule(IExpr patternOrRule, IAST list, EvalEngine engine) {
      isRule = patternOrRule.isRuleAST();
      final IExpr lhs = isRule ? patternOrRule.first() : patternOrRule;
      if (isRule) {
        value = Functors.rules(patternOrRule, engine);
      } else {
        IExpr pattern = lhs;
        while (pattern.isAST(S.Shortest, 2) || pattern.isAST(S.Longest, 2)) {
          pattern = pattern.first();
        }
        final IPatternMatcher matcher = engine.evalPatternMatcher(pattern);
        value = run -> matcher.test(run) ? run : F.NIL;
      }
      final IExpr pattern = unwrapped(lhs);
      lengths = runLengths(pattern);
      shortest = prefersShort(pattern);
      final boolean conditional = !pattern.isFree(S.Condition, true);
      final IAST elements = pattern.isList() ? (IAST) pattern : F.CEmptyList;
      starts = conditional || elements.argSize() == 0 ? null
          : positions(elements.arg1(), list, engine);
      lasts = conditional || elements.argSize() == 0 ? null
          : positions(elements.last(), list, engine);
      ends = conditional || elements.argSize() == 0 || lengths.max != Integer.MAX_VALUE ? null
          : ends(elements, list, engine);
    }

    /** The end (exclusive) of the longest run worth trying at <code>start</code>. */
    int limit(int start, IAST list) {
      if (starts != null && !starts.get(start)) {
        return start - 1;
      }
      final int end = ends == null ? list.size() : ends[start];
      return lengths.max == Integer.MAX_VALUE ? end
          : (int) Math.min(end, (long) start + lengths.max);
    }

    /** Whether an element of the pattern has to match the last element of this run and doesn't. */
    boolean isExcluded(int end) {
      return lasts != null && !lasts.get(end - 1);
    }

    /** The positions in the list which match an element of the pattern taking one element. */
    private static BitSet positions(IExpr element, IAST list, EvalEngine engine) {
      if (!elementLengths(element).equals(Lengths.ONE)) {
        return null;
      }
      final IPatternMatcher matcher = engine.evalPatternMatcher(F.List(element));
      final BitSet positions = new BitSet(list.size());
      for (int i = 1; i < list.size(); i++) {
        positions.set(i, matcher.test(F.List(list.get(i))));
      }
      return positions;
    }

    /**
     * An element which no element of the pattern matches ends every run. Without this bound
     * <code>{__Integer}</code> tries every tail of a long list of symbols.
     */
    private static int[] ends(IAST pattern, IAST list, EvalEngine engine) {
      final List<IPatternMatcher> matchers = new ArrayList<>(pattern.argSize());
      for (IExpr element : pattern) {
        IExpr single = element;
        if (single.isAST(S.Repeated) || single.isAST(S.RepeatedNull)) {
          single = single.first();
          if (!elementLengths(single).equals(Lengths.ONE)) {
            return null;
          }
        } else if (!elementLengths(single).equals(Lengths.ONE)
            && !single.isPatternSequence(false) && !single.isPatternSequence(true)
            && !(single.isAST(S.PatternTest, 3) && (single.first().isPatternSequence(false)
                || single.first().isPatternSequence(true)))) {
          return null;
        }
        matchers.add(engine.evalPatternMatcher(F.List(single)));
      }
      final int[] ends = new int[list.size() + 1];
      Arrays.fill(ends, list.size());
      for (int i = list.size() - 1; i > 0; i--) {
        final IAST run = F.List(list.get(i));
        ends[i] = matchers.stream().anyMatch(m -> m.test(run)) ? ends[i + 1] : i;
      }
      return ends;
    }
  }

  private SequenceMatcher() {}

  /** The pattern without a name, a condition, a test and wrappers which match nothing. */
  private static IExpr unwrapped(IExpr pattern) {
    while (true) {
      if (pattern.isAST(S.HoldPattern, 2) || pattern.isAST(S.Condition, 3)
          || pattern.isAST(S.PatternTest, 3) || pattern.isAST(S.Shortest, 2)
          || pattern.isAST(S.Longest, 2)) {
        pattern = pattern.first();
      } else if (pattern.isAST(S.Pattern, 3)) {
        pattern = pattern.second();
      } else {
        return pattern;
      }
    }
  }

  /** Whether the pattern can match a list: a symbol, a number or a rule can't. */
  static boolean matchesLists(IExpr pattern) {
    final IExpr inner = unwrapped(pattern);
    return inner.isList() || inner.isAlternatives() || !inner.isFree(
        x -> x instanceof IPatternObject || x == S.Except || x == S.Repeated, true);
  }

  private static Lengths runLengths(IExpr pattern) {
    final IExpr inner = unwrapped(pattern);
    if (inner.isList()) {
      Lengths sum = new Lengths(0, 0);
      for (IExpr element : (IAST) inner) {
        sum = sum.plus(elementLengths(element));
      }
      return sum;
    }
    if (inner.isAlternatives() && inner.argSize() > 0) {
      Lengths union = runLengths(inner.first());
      for (IExpr alternative : (IAST) inner) {
        union = union.or(runLengths(alternative));
      }
      return union;
    }
    return Lengths.ANY;
  }

  /** The number of elements which an element of a list pattern matches. */
  private static Lengths elementLengths(IExpr element) {
    final IExpr inner = unwrapped(element);
    if (inner.isPatternSequence(true)) {
      return Lengths.ANY;
    }
    if (inner.isPatternSequence(false)) {
      return new Lengths(1, Integer.MAX_VALUE);
    }
    if (inner.isPatternDefault()) {
      return new Lengths(0, 1);
    }
    if (inner.isAlternatives() || inner.isAST(S.Repeated) || inner.isAST(S.RepeatedNull)
        || inner.isAST(S.PatternSequence) || inner.isAST(S.OrderlessPatternSequence)
        || inner.isAST(S.OptionsPattern) || inner.isAST(S.Except) || inner.isAST(S.Sequence)
        || (inner instanceof IPatternObject && !inner.isPattern() && !inner.isBlank())) {
      return inner.isAlternatives() && ((IAST) inner).forAll(
          x -> elementLengths(x).equals(Lengths.ONE)) ? Lengths.ONE : Lengths.ANY;
    }
    return Lengths.ONE;
  }

  /** Whether the first element without a fixed length is <code>Shortest(...)</code>. */
  private static boolean prefersShort(IExpr pattern) {
    if (pattern.isList()) {
      for (IExpr element : (IAST) pattern) {
        final Lengths lengths = elementLengths(element);
        if (lengths.min != lengths.max) {
          return element.isAST(S.Shortest, 2);
        }
      }
    }
    return false;
  }

  /**
   * The matches in <code>list</code> from left to right. At each position the rules are tried in
   * their order, and the longer runs before the shorter ones.
   *
   * <p>
   * An empty run matches at every position, also behind the last element, but not directly behind a
   * match which took elements, unless matches may overlap. The pattern <code>{}</code> itself
   * matches nowhere.
   *
   * @param patternsOrRules patterns, or rules whose left-hand side is the pattern
   * @param overlaps <code>True</code>: one match at each position; <code>All</code>: all of them;
   *        <code>False</code>: the search continues behind a match
   * @param maxMatches the largest number of matches
   */
  static List<Match> matches(IAST list, IAST patternsOrRules, IExpr overlaps, int maxMatches,
      EvalEngine engine) {
    final List<Match> result = new ArrayList<>();
    final List<Rule> rules = new ArrayList<>(patternsOrRules.argSize());
    for (IExpr patternOrRule : patternsOrRules) {
      if (!unwrapped(patternOrRule.isRuleAST() ? patternOrRule.first() : patternOrRule)
          .isEmptyList()) {
        rules.add(new Rule(patternOrRule, list, engine));
      }
    }
    int start = 1;
    int lastEnd = 0;
    while (start <= list.size() && result.size() < maxMatches) {
      engine.checkTimeLimit();
      final int emptyFrom = start == lastEnd && overlaps.isFalse() ? start + 1 : start;
      int next = start + 1;
      for (Rule rule : rules) {
        final Match match =
            matchesAt(list, rule, start, emptyFrom, overlaps == S.All, maxMatches, result);
        if (match != null) {
          if (overlaps.isFalse() && !match.isEmpty()) {
            next = match.end;
            lastEnd = next;
          }
          if (overlaps != S.All) {
            break;
          }
        }
      }
      start = next;
    }
    return result;
  }

  /** Append the first match of a rule at a position, or all of them, and return the last one. */
  private static Match matchesAt(IAST list, Rule rule, int start, int minEnd, boolean all,
      int maxMatches, List<Match> result) {
    final int low = Math.max(minEnd, (int) Math.min(list.size() + 1L, start + rule.lengths.min));
    final int high = rule.limit(start, list);
    Match last = null;
    for (int i = 0; i <= high - low && result.size() < maxMatches; i++) {
      final int end = rule.shortest ? low + i : high - i;
      if (rule.isExcluded(end)) {
        continue;
      }
      final IExpr value =
          rule.value.apply(start == end ? F.CEmptyList : list.subList(start, end));
      if (value.isPresent()) {
        last = new Match(start, end, value, rule.isRule);
        result.add(last);
        if (!all) {
          break;
        }
      }
    }
    return last;
  }
}
