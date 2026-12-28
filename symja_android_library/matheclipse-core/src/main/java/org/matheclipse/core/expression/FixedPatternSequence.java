package org.matheclipse.core.expression;

import java.util.List;
import org.matheclipse.core.basic.RuleConfig;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.generic.GenericPair;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IPatternSequence;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The sequence pattern behind {@link S#PatternSequence} and {@link S#OrderlessPatternSequence}: a
 * sequence of arguments which match the sub-patterns, one argument each or a run of them for a
 * sub-pattern like {@code x__}.
 *
 * <p>
 * {@code OrderlessPatternSequence} matches the arguments in any order: it takes them in canonical
 * order and gives a sub-pattern the first ones which fit.
 *
 * <p>
 * A sub-pattern which is an {@link IPatternObject} is matched with
 * {@link IPatternObject#matchPattern(IExpr, IPatternMap)}, so a name inside it binds as usual; one
 * which contains no pattern at all has to be equal to the argument. Anything else - a composite
 * pattern such as {@code f(x_)} - is <b>not</b> matched here and makes the whole sequence fail,
 * rather than matching on some weaker rule.
 */
public class FixedPatternSequence extends AbstractPatternSequence {

  private static final long serialVersionUID = 8613299214519854281L;

  /**
   * @param symbol the name the whole sequence binds to, or <code>null</code>
   * @param patterns the sub-patterns, one per argument consumed
   * @param orderless whether the arguments may appear in any order
   */
  public static FixedPatternSequence valueOf(final ISymbol symbol, final IAST patterns,
      final boolean orderless) {
    FixedPatternSequence p = new FixedPatternSequence();
    p.fSymbol = symbol;
    p.fDefault = false;
    p.fZeroArgsAllowed = patterns.argSize() == 0;
    p.fPatterns = patterns;
    p.fOrderless = orderless;
    return p;
  }

  /** The sub-patterns, as the arguments of the original {@code PatternSequence(...)}. */
  protected IAST fPatterns;

  protected boolean fOrderless;

  protected FixedPatternSequence() {
    super();
  }

  public IAST getPatterns() {
    return fPatterns;
  }

  /** There is no single head test: each sub-pattern carries its own. */
  @Override
  public IExpr getHeadTest() {
    return null;
  }

  @Override
  public IExpr copy() {
    return this;
  }

  @Override
  public ISymbol head() {
    return fOrderless ? S.OrderlessPatternSequence : S.PatternSequence;
  }

  @Override
  public boolean matchPatternSequence(final IAST sequence, IPatternMap patternMap,
      ISymbol optionsPatternHead) {
    // the arguments of an orderless sequence are taken in canonical order
    final IAST arguments = fOrderless ? EvalAttributes.copySort(sequence) : sequence;
    if (fOrderless && !matchesSingles(arguments, 1, patternMap)) {
      return false;
    }
    if (!matches(arguments, 1, patternMap, optionsPatternHead)) {
      return false;
    }
    if (fSymbol == null) {
      // the slot of an unnamed sequence counts as assigned only when it is set (ReplaceList)
      if (patternMap.indexOf(this) >= 0) {
        patternMap.setValue(this, sequence);
      }
      return true;
    }
    IExpr value = patternMap.getValue(this);
    if (value != null) {
      return sequence.equals(value);
    }
    return patternMap.setValue(this, sequence);
  }

  /**
   * Whether the sub-patterns from <code>patternIndex</code> which take one argument find different
   * arguments, without looking at the sequences between them. The values of names aren't kept. If
   * this fails, no choice of the arguments for the sequences has to be tried.
   */
  private boolean matchesSingles(final IAST arguments, int patternIndex, IPatternMap patternMap) {
    int index = patternIndex;
    while (index < fPatterns.size() && fPatterns.get(index) instanceof IPatternSequence) {
      index++;
    }
    if (index >= fPatterns.size()) {
      return true;
    }
    for (int i = 1; i < arguments.size(); i++) {
      EvalEngine.get().checkTimeLimit();
      final IExpr[] saved = patternMap.copyPattern();
      final boolean matched = matchesElement(fPatterns.get(index), arguments.get(i), patternMap)
          && matchesSingles(arguments.removeAtCopy(i), index + 1, patternMap);
      patternMap.resetPattern(saved);
      if (matched) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether the sub-pattern can take the argument with the present values of the names;
   * <code>true</code> if this isn't known.
   */
  private static boolean canTake(IExpr pattern, IExpr argument, IPatternMap patternMap) {
    if (pattern instanceof PatternSequence) {
      final IExpr headTest = ((PatternSequence) pattern).getHeadTest();
      return headTest == null || argument.head().equals(headTest);
    }
    if (pattern instanceof IPatternSequence) {
      return true;
    }
    final IExpr[] saved = patternMap.copyPattern();
    final boolean matched = matchesElement(pattern, argument, patternMap);
    patternMap.resetPattern(saved);
    return matched;
  }

  /**
   * Match the sub-patterns from <code>patternIndex</code> with all of the arguments. The
   * sub-patterns may bind names, so a failed choice has to be undone before the next one is tried.
   */
  private boolean matches(final IAST arguments, int patternIndex, IPatternMap patternMap,
      ISymbol optionsPatternHead) {
    final int n = arguments.argSize();
    if (patternIndex >= fPatterns.size()) {
      return n == 0;
    }
    final IExpr pattern = fPatterns.get(patternIndex);
    if (!(pattern instanceof IPatternSequence)) {
      for (int i = 1; i <= (fOrderless ? n : Math.min(1, n)); i++) {
        final IExpr[] saved = patternMap.copyPattern();
        if (matchesElement(pattern, arguments.get(i), patternMap)
            && matches(arguments.removeAtCopy(i), patternIndex + 1, patternMap,
                optionsPatternHead)) {
          return true;
        }
        patternMap.resetPattern(saved);
      }
      return false;
    }
    final int others = fPatterns.count(x -> !(x instanceof IPatternSequence), patternIndex + 1);
    // only a later sequence can take the arguments which this one leaves
    final boolean last =
        !fPatterns.exists(x -> x instanceof IPatternSequence, patternIndex + 1);
    // the arguments which this sequence takes in any case, and the ones it may take or leave
    final boolean[] forced = new boolean[n];
    final int[] free = new int[n];
    int numberOfForced = 0;
    int numberOfFree = 0;
    for (int i = 0; i < n; i++) {
      final IExpr argument = arguments.get(i + 1);
      if (!fOrderless) {
        free[numberOfFree++] = i;
        continue;
      }
      final boolean here = canTake(pattern, argument, patternMap);
      final boolean later =
          fPatterns.exists(x -> canTake(x, argument, patternMap), patternIndex + 1);
      if (!here && !later) {
        return false;
      }
      if (!later) {
        forced[i] = true;
        numberOfForced++;
      } else if (here) {
        free[numberOfFree++] = i;
      }
    }
    final int most = Math.min(numberOfFree, n - others - numberOfForced);
    for (int size = last ? Math.max(0, n - others - numberOfForced) : 0; size <= most; size++) {
      final int[] choice = new int[size];
      for (int i = 0; i < size; i++) {
        choice[i] = i;
      }
      do {
        EvalEngine.get().checkTimeLimit();
        final IExpr[] saved = patternMap.copyPattern();
        final IASTAppendable taken = F.ast(S.Sequence, numberOfForced + size);
        final IASTAppendable rest = F.ast(S.Sequence, n - numberOfForced - size);
        for (int i = 0, next = 0; i < n; i++) {
          if (forced[i]) {
            taken.append(arguments.get(i + 1));
          } else if (next < size && free[choice[next]] == i) {
            taken.append(arguments.get(i + 1));
            next++;
          } else {
            rest.append(arguments.get(i + 1));
          }
        }
        if (((IPatternSequence) pattern).matchPatternSequence(taken, patternMap,
            optionsPatternHead)
            && matches(rest, patternIndex + 1, patternMap, optionsPatternHead)) {
          return true;
        }
        patternMap.resetPattern(saved);
      } while (fOrderless && nextSubset(choice, numberOfFree));
    }
    return false;
  }

  /** The next subset of <code>0..n-1</code> in lexicographic order. */
  private static boolean nextSubset(int[] choice, int n) {
    final int size = choice.length;
    int i = size - 1;
    while (i >= 0 && choice[i] == n - size + i) {
      i--;
    }
    if (i < 0) {
      return false;
    }
    choice[i]++;
    for (int k = i + 1; k < size; k++) {
      choice[k] = choice[k - 1] + 1;
    }
    return true;
  }

  private static boolean matchesElement(IExpr pattern, IExpr argument, IPatternMap patternMap) {
    if (pattern instanceof IPatternObject) {
      return ((IPatternObject) pattern).matchPattern(argument, patternMap);
    }
    if (pattern.isFreeOfPatterns()) {
      return pattern.equals(argument);
    }
    // a composite pattern is not matched here; failing is better than matching it loosely
    return false;
  }

  @Override
  public boolean isConditionMatchedSequence(IAST sequence, IPatternMap patternMap) {
    return matchPatternSequence(sequence, patternMap, S.Missing);
  }

  @Override
  public int[] addPattern(List<GenericPair<IExpr, IPatternObject>> patternIndexMap) {
    IPatternMap.addPattern(patternIndexMap, this);
    // This is an atom, so the walk which builds the pattern map does not reach the sub-patterns.
    // They have to be registered here, or matching one of them would fail for want of a slot.
    for (int i = 1; i < fPatterns.size(); i++) {
      if (fPatterns.get(i) instanceof IPatternObject) {
        ((IPatternObject) fPatterns.get(i)).addPattern(patternIndexMap);
      }
    }
    int[] result = new int[2];
    result[0] = EvalFlags.Mask.CONTAINS_PATTERN_SEQUENCE;
    result[1] = RuleConfig.PRIORITY_REPEATED_PATTERN;
    return result;
  }

  @Override
  public IAST toFullFormAST() {
    IASTAppendable result = F.ast(head(), fPatterns.argSize());
    result.appendArgs(fPatterns);
    return result;
  }

  @Override
  public String fullFormString() {
    StringBuilder buf = new StringBuilder(head().toString());
    buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? '(' : '[');
    for (int i = 1; i < fPatterns.size(); i++) {
      buf.append(fPatterns.get(i).fullFormString());
      if (i < fPatterns.argSize()) {
        buf.append(", ");
      }
    }
    buf.append(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? ')' : ']');
    return buf.toString();
  }

  @Override
  public String toString() {
    StringBuilder buf = new StringBuilder();
    if (fSymbol != null) {
      buf.append(fSymbol.toString());
      buf.append(':');
    }
    buf.append(fullFormString());
    return buf.toString();
  }

  @Override
  public boolean equivalent(final IPatternObject patternExpr2, final IPatternMap pm1,
      IPatternMap pm2) {
    if (!super.equivalent(patternExpr2, pm1, pm2)) {
      return false;
    }
    final FixedPatternSequence other = (FixedPatternSequence) patternExpr2;
    return fOrderless == other.fOrderless && fPatterns.equals(other.fPatterns);
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof FixedPatternSequence) {
      FixedPatternSequence other = (FixedPatternSequence) obj;
      if (fOrderless != other.fOrderless || fDefault != other.fDefault) {
        return false;
      }
      if (fSymbol == null ? other.fSymbol != null : !fSymbol.equals(other.fSymbol)) {
        return false;
      }
      return fPatterns.equals(other.fPatterns);
    }
    return false;
  }

  @Override
  public int hashCode() {
    return (fSymbol == null ? 331 : 47 + fSymbol.hashCode()) + fPatterns.hashCode();
  }
}
