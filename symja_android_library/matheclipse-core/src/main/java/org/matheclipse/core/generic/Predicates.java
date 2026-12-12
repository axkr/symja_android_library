package org.matheclipse.core.generic;

import java.io.Serializable;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.RealNumberComparison;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IPattern;
import org.matheclipse.core.interfaces.IPatternSequence;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.PatternMatcher;

public class Predicates {
  private static class InASTPredicate implements Predicate<IExpr>, Serializable {
    private static final long serialVersionUID = 0;

    private final IAST target;

    private InASTPredicate(IAST target) {
      this.target = target;
    }

    @Override
    public boolean equals(Object obj) {
      if (this == obj) {
        return true;
      }
      if (obj instanceof InASTPredicate) {
        InASTPredicate that = (InASTPredicate) obj;
        return target.equals(that.target);
      }
      return false;
    }

    @Override
    public int hashCode() {
      return target.hashCode();
    }

    @Override
    public boolean test(IExpr t) {
      for (IExpr expr : target) {
        if (expr.equals(t)) {
          return true;
        }
      }
      return false;
    }

    @Override
    public String toString() {
      return "In(" + target + ")";
    }
  }

  /**
   * Implement a {@link Comparator} and check if the evaluation of a binary AST object gives
   * {@link S#False} or <code>-1</code> and return <code>1</code>, or {@link S#True} or
   * <code>1</code> and return <code>-1</code>.
   */
  public static class IsBinaryFalse
      implements BiPredicate<IExpr, IExpr>, Comparator<IExpr>, Serializable {

    private static final long serialVersionUID = -651160649796790184L;

    protected final EvalEngine engine;

    protected final IExpr head;

    /**
     * Define a binary AST with the header <code>head</code>.
     *
     * @param head the AST's head expression
     */
    public IsBinaryFalse(final IExpr head) {
      this(head, EvalEngine.get());
    }

    public IsBinaryFalse(final IExpr head, EvalEngine engine) {
      this.engine = engine;
      this.head = head;
    }

    @Override
    public int compare(final IExpr firstArg, final IExpr secondArg) {
      if (firstArg.isReal() && secondArg.isReal() && (head == S.Less || head == S.Greater)) {
        // Two numbers are ordered by their value. Less and Greater call nearly equal inexact numbers
        // equal, which is no transitive relation and no order a sort can use.
        final int c = RealNumberComparison.order((IReal) firstArg, (IReal) secondArg);
        return head == S.Less ? c : -c;
      }
      IAST ast = F.binaryAST2(head, firstArg, secondArg);
      IExpr temp = engine.evaluate(ast);
      if (temp.isFalse()) {
        // Less(a, b) is False for a == b as well: unless Less(b, a) holds, the two are equal. A
        // comparator which never answers 0 breaks the sort's contract, and TimSort threw
        // "Comparison method violates its general contract!" on a list with many duplicates
        IExpr reverse = engine.evaluate(F.binaryAST2(head, secondArg, firstArg));
        return reverse.isFalse() ? 0 : 1;
      }
      if (temp.isMinusOne()) {
        return 1;
      }
      if (temp.isTrue() || temp.isOne()) {
        return -1;
      }
      return 0;
    }

    /**
     * Check if the evaluation of a binary AST object gives <code>True</code> by settings it's first
     * argument to <code>firstArg</code> and settings it's second argument to <code>secondArg</code>
     */
    @Override
    public boolean test(final IExpr firstArg, final IExpr secondArg) {
      return F.binaryAST2(head, firstArg, secondArg)//
          .eval(engine)//
          .isFalse();
    }
  }

  /**
   * Implement a {@link Comparator} and check if the evaluation of a binary AST object gives
   * {@link S#True} or <code>1</code> and return <code>1</code>, or {@link S#False} or
   * <code>-1</code> and return <code>-1</code>.
   * 
   */
  public static class IsBinaryTrue
      implements BiPredicate<IExpr, IExpr>, Comparator<IExpr>, Serializable {

    private static final long serialVersionUID = -3680368770544249965L;

    protected final EvalEngine engine;

    protected final IExpr head;

    /**
     * Define a binary AST with the header <code>head</code>.
     *
     * @param head the AST's head expression
     */
    public IsBinaryTrue(final IExpr head) {
      this(head, EvalEngine.get());
    }

    public IsBinaryTrue(final IExpr head, EvalEngine engine) {
      this.engine = engine;
      this.head = head;
    }

    @Override
    public int compare(final IExpr firstArg, final IExpr secondArg) {
      IAST ast = F.binaryAST2(head, firstArg, secondArg);
      IExpr temp = engine.evaluate(ast);
      if (temp.isTrue() || temp.isOne()) {
        return 1;
      }
      if (temp.isFalse() || temp.isMinusOne()) {
        return -1;
      }
      return 0;
    }

    /**
     * Check if the evaluation of a binary AST object gives <code>True</code> by settings it's first
     * argument to <code>firstArg</code> and settings it's second argument to <code>secondArg</code>
     */
    @Override
    public boolean test(final IExpr firstArg, final IExpr secondArg) {
      return F.binaryAST2(head, firstArg, secondArg)//
          .eval(engine)//
          .isTrue();
    }
  }

  /**
   * Returns a predicate that evaluates to {@code true} if the object reference being tested is one
   * of the arguments of the given <code>ast</code>. It does not defensively copy the collection
   * passed in, so future changes to it will alter the behavior of the predicate.
   *
   * @param ast the AST those arguments may contain the function input
   * @return a <code>java.util.function.Predicate</code> predicate of one argument.
   */
  public static Predicate<IExpr> in(IAST ast) {
    return new InASTPredicate(ast);
  }

  /**
   * Returns a predicate that evaluates to {@code true} if the object reference being tested is one
   * of the arguments of the given <code>ast</code>. It does not defensively copy the collection
   * passed in, so future changes to it will alter the behavior of the predicate.
   *
   * @param expr the expr which may match the function input
   * @return a <code>java.util.function.Predicate</code> predicate of one argument.
   */
  public static Predicate<IExpr> in(IExpr expr) {
    return new InASTPredicate(F.list(expr));
  }

  /**
   * Returns a predicate that evaluates to {@code true} if the <code>input</code> is an AST list,
   * which equals one of the given <b>header elements</b> with it's header element at index position
   * <code>0</code>.
   *
   * @param heads
   * @return a <code>java.util.function.Predicate</code> predicate of one argument.
   */
  public static Predicate<IExpr> isAST(final ISymbol[] heads) {
    return new Predicate<IExpr>() {
      @Override
      public boolean test(IExpr input) {
        for (int i = 0; i < heads.length; i++) {
          if (input.isAST(heads[i])) {
            return true;
          }
        }
        return false;
      }
    };
  }

  /**
   * Check if the evaluation of the <code>expr</code> object gives <code>False</code>. A <code>
   * IsBinaryFalse</code> predicate will be returned.
   *
   * @param expr
   * @return a <code>java.util.function.BiPredicate</code> predicate of two arguments.
   */
  public static BiPredicate<IExpr, IExpr> isBinaryFalse(IExpr expr) {
    return new IsBinaryFalse(expr, EvalEngine.get());
  }

  /**
   * Check if the evaluation of the <code>expr</code> object gives <code>True</code>. A <code>
   * IsBinaryTrue</code> predicate will be returned.
   *
   * @param expr
   * @return a <code>java.util.function.BiPredicate</code> predicate of two arguments.
   */
  public static BiPredicate<IExpr, IExpr> isBinaryTrue(IExpr expr) {
    return new IsBinaryTrue(expr, EvalEngine.get());
  }

  /**
   * Check if the evaluation of the <code>expr</code> object gives <code>True</code>. If <code>expr
   * </code> is a symbol, which has an assigned <code>Predicate</code> evaluator object, the
   * predicate will be returned. Otherwise a <code>IsUnaryTrue</code> predicate will be returned.
   *
   * @param engine
   * @param head
   * @return
   */
  public static Predicate<IExpr> isTrue(final EvalEngine engine, final IExpr head) {
    if (head.isBuiltInSymbol()) {
      IEvaluator eval = ((IBuiltInSymbol) head).getEvaluator();
      if (eval instanceof Predicate<?>) {
        return (Predicate<IExpr>) eval;
      }
    }
    return x -> engine.evalTrue(head, x);
  }

  public static Predicate<IExpr> isZeroTest(final EvalEngine engine, final IExpr head) {
    if (head.isBuiltInSymbol()) {
      IEvaluator eval = ((IBuiltInSymbol) head).getEvaluator();
      if (eval instanceof Predicate<?>) {
        return (Predicate<IExpr>) eval;
      }
    }
    return x -> x.isExactNumber() ? x.isZero() : engine.evalTrue(head, x);
  }

  /** @return a <code>java.util.function.Predicate</code> predicate of one argument. */
  public static Predicate<IExpr> isUnaryVariableOrPattern() {
    return new Predicate<IExpr>() {
      @Override
      public boolean test(final IExpr firstArg) {
        if (firstArg instanceof ISymbol) {
          return true;
        }
        if (firstArg instanceof IPattern) {
          return true;
        }
        return false;
      }
    };
  }

  /**
   * Create a predicate, which represents the {@link S#SameTest} option.
   * 
   * @param head if the <code>head ==
   * {@link S#Automatic}</code> use {@link IExpr#isSame(IExpr)}, otherwise evaluate the binary
   *        function <code>head(x,y)</code> to <code>true</code> ({@link S#True})
   * @param engine
   * @return
   */
  public static BiPredicate<IExpr, IExpr> sameTest(final IExpr head, final EvalEngine engine) {
    return head == S.Automatic ? //
        (x, y) -> x.isSame(y) : //
        (x, y) -> engine.evalTrue(head, x, y);
  }

  /**
   * The test of the set operations <code>Union</code>, <code>Complement</code>,
   * <code>Intersection</code>, <code>SubsetQ</code>, ...: as {@link #sameTest(IExpr, EvalEngine)},
   * but by default two real numbers are the same element only if they are identical, so that
   * <code>1.</code> and <code>1.+2.^-52</code> are two elements.
   */
  public static BiPredicate<IExpr, IExpr> identicalTest(final IExpr head,
      final EvalEngine engine) {
    return head == S.Automatic ? //
        (x, y) -> x.isReal() && y.isReal() ? x.equals(y) : x.isSame(y) : //
        (x, y) -> engine.evalTrue(head, x, y);
  }

  /**
   * <code>SameQ</code> for two expressions: two inexact real numbers are the same, if they differ
   * in at most their last bit, also as arguments of the same expression; everything else must be
   * identical.
   */
  public static boolean isSameQ(IExpr x, IExpr y) {
    // the last argument is compared in the loop, not recursively: a chain like f(f(f(...))) can be
    // deeper than the Java stack
    while (true) {
      if (x instanceof INum && y instanceof INum && !x.isNaN() && !y.isNaN()) {
        return RealNumberComparison.isSameWithTolerance((INum) x, (INum) y);
      }
      // a data object like a Dataset holds more than its arguments: it is compared as a whole
      if (x.isAST() && y.isAST() && x.size() == y.size() && !x.isSparseArray()
          && !y.isSparseArray() && !(x instanceof IASTDataset) && !(y instanceof IASTDataset)) {
        if (x == y) {
          return true;
        }
        // the inexact real numbers in the arguments, as {0.3} === {0.1+0.2}
        IAST xAST = (IAST) x;
        IAST yAST = (IAST) y;
        final int last = xAST.size() - 1;
        for (int i = 0; i < last; i++) {
          if (!isSameQ(xAST.get(i), yAST.get(i))) {
            return false;
          }
        }
        x = xAST.get(last);
        y = yAST.get(last);
        continue;
      }
      return x.isSame(y);
    }
  }

  /**
   * Whether two expressions are one element for <code>DeleteDuplicates</code>,
   * <code>DuplicateFreeQ</code> and <code>Tally</code>: as {@link #isSameQ(IExpr, IExpr)}, but a
   * machine number and an arbitrary precision number are two elements, although
   * <code>SameQ</code> takes them for the same: <code>DeleteDuplicates({1., N(1,30)})</code> keeps
   * both.
   */
  public static boolean isDuplicate(IExpr x, IExpr y) {
    return (x instanceof Num) == (y instanceof Num) && isSameQ(x, y);
  }

  /**
   * The test of <code>DeleteDuplicates</code>, <code>DuplicateFreeQ</code> and <code>Tally</code>:
   * {@link #isDuplicate(IExpr, IExpr)} by default, which needs no evaluation, every other
   * <code>head</code> is evaluated as <code>head(x,y)</code>.
   */
  public static BiPredicate<IExpr, IExpr> duplicateTest(final IExpr head) {
    return head == S.SameQ ? Predicates::isDuplicate : isBinaryTrue(head);
  }

  /**
   * Convert the pattern into a pattern-matching predicate used in {@link F#FreeQ(IExpr, IExpr)}.
   * FreeQ does test for subsequences (MemberQ does not test for subsequences).
   *
   * @param pattern
   * @return
   * @see IExpr#isFree(Predicate, boolean)
   */
  public static Predicate<IExpr> toFreeQ(IExpr pattern) {
    if (pattern.isSymbol()) {
      return x -> x == pattern;
    }
    if (pattern instanceof Num) {
      // a machine real also occurs one bit apart, as for a pattern (PatternMatcher.isSameLiteral)
      return x -> PatternMatcher.isSameLiteral(pattern, x);
    }
    if (pattern.isAtomicConstant()) {
      return x -> x.equals(pattern);
    }
    if (pattern.isOrderlessAST()) {
      // append a BlankNullSequence[] to match the parts of an Orderless expression:
      // a*f(1)*f(2) contains x_f*y_f
      IPatternSequence blankNullRest = F.$ps(null, true);
      IASTAppendable newPattern = ((IAST) pattern).appendClone(blankNullRest);
      final IPatternMatcher partsMatcher = new PatternMatcher(newPattern);
      if (pattern.isFreeOfPatterns()) {
        return partsMatcher;
      }
      // the whole pattern is still tested on its own, because a default value like x_. in
      // x_.*y_f may stand for a missing factor: f(1) contains x_.*y_f
      return wholeOrParts((IAST) pattern, partsMatcher);
    }
    if (pattern.isFlatAST()) {
      // only consecutive arguments are parts of a Flat expression: d**a**b**c contains a**b
      IAST form = (IAST) pattern;
      IASTAppendable newPattern = F.ast(form.head(), form.argSize() + 2);
      newPattern.append(F.$ps(null, true));
      newPattern.appendArgs(form);
      newPattern.append(F.$ps(null, true));
      return wholeOrParts(form, new PatternMatcher(newPattern));
    }
    final Predicate<IExpr> alternatives = literalAlternatives(pattern);
    if (alternatives != null) {
      return alternatives;
    }
    return new PatternMatcher(pattern);
  }

  /**
   * The smallest number of symbols and strings among the alternatives of
   * <code>Alternatives(...)</code> for which {@link #literalAlternatives(IExpr)} looks them up in a
   * hash set.
   */
  private static final int LITERAL_ALTERNATIVES_THRESHOLD = 4;

  /**
   * A test for <code>Alternatives(a1, a2, ...)</code> with many symbols and strings among the
   * alternatives, like a list of heads in <code>FreeQ(expr, Alternatives @@ heads)</code>: a symbol
   * or a string matches only an equal expression, so they are looked up in a hash set, and the other
   * alternatives are tried by a pattern matcher in their order. Without it every subexpression was
   * compared with every alternative in turn.
   *
   * @return <code>null</code> if <code>pattern</code> isn't such an <code>Alternatives</code>
   */
  private static Predicate<IExpr> literalAlternatives(IExpr pattern) {
    if (!pattern.isAlternatives() || pattern.argSize() < LITERAL_ALTERNATIVES_THRESHOLD) {
      return null;
    }
    final IAST alternatives = (IAST) pattern;
    final Set<IExpr> literals = new HashSet<IExpr>();
    final IASTAppendable rest = F.ast(S.Alternatives, alternatives.argSize());
    for (IExpr alternative : alternatives) {
      if (alternative.isSymbol() || alternative instanceof IStringX) {
        literals.add(alternative);
      } else {
        rest.append(alternative);
      }
    }
    if (literals.size() < LITERAL_ALTERNATIVES_THRESHOLD) {
      return null;
    }
    if (rest.argSize() == 0) {
      return literals::contains;
    }
    final IPatternMatcher restMatcher = new PatternMatcher(rest);
    return x -> literals.contains(x) || restMatcher.test(x);
  }

  /**
   * The test for <code>form</code> itself, or with <code>partsMatcher</code> for an expression with
   * the head of <code>form</code> and more arguments.
   */
  private static Predicate<IExpr> wholeOrParts(IAST form, IPatternMatcher partsMatcher) {
    final IPatternMatcher matcher = new PatternMatcher(form);
    final IExpr head = form.head();
    final int argSize = form.argSize();
    return x -> matcher.test(x)
        || (x.isAST() && x.head().equals(head) && x.argSize() > argSize && partsMatcher.test(x));
  }

  /**
   * Convert the pattern into a pattern-matching predicate used in {@link F#MemberQ(IExpr, IExpr)}.
   * MemberQ does not test for subsequences(FreeQ does test for subsequences).
   *
   * @param pattern
   * @return
   */
  public static Predicate<IExpr> toMemberQ(IExpr pattern) {
    if (pattern.isSymbol()) {
      return x -> x == pattern;
    }
    if (pattern.isNumber() || pattern.isString()) {
      return x -> x.equals(pattern);
    }
    final Predicate<IExpr> alternatives = literalAlternatives(pattern);
    if (alternatives != null) {
      return alternatives;
    }
    return new PatternMatcher(pattern);
  }

  private Predicates() {}
}
