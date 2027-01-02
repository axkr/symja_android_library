package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.statistics.IDistribution;
import org.matheclipse.external.fastutil.ints.IntArrayList;

/**
 * The facts which follow from an assumption like
 * <code>x&gt;0 &amp;&amp; Element(n,Integers)</code>.
 *
 * <p>
 * An expression has a set of domains (see {@link #domainMask(IExpr)}), a set of real values it may
 * have, a number it is equal to, and numbers it is not equal to. Every recorded fact holds: the
 * branches of an <code>Or</code> are collected separately, and only what all of them imply is
 * recorded, see {@link #addOr(IAST)}. A part of an assumption which can't be used is ignored, it
 * only weakens the assumptions.
 */
public class Assumptions extends AbstractAssumptions {

  // a domain is the set of the domains it is a subset of
  private static final int COMPLEXES = 1;
  private static final int ALGEBRAICS = 2 | COMPLEXES;
  private static final int REALS = 4 | COMPLEXES;
  private static final int RATIONALS = 8 | REALS | ALGEBRAICS;
  private static final int INTEGERS = 16 | RATIONALS;
  private static final int PRIMES = 32 | INTEGERS;
  private static final int BOOLEANS = 64;

  /** More terms of a chain <code>a&lt;b&lt;c&lt;...</code> are only related to their neighbours. */
  private static final int MAX_CHAIN_PAIRS = 6;

  /** The numbers of rounds in which bounds are passed on along <code>a&lt;b, b&lt;c, ...</code>. */
  private static final int MAX_ORDER_ROUNDS = 8;

  private enum Relation {
    GREATER(1, true, x -> IntervalDataSym.open(x, F.CInfinity)), //
    GREATER_EQUAL(1, false, x -> IntervalDataSym.rOpen(x, F.CInfinity)), //
    LESS(-1, true, x -> IntervalDataSym.open(F.CNInfinity, x)), //
    LESS_EQUAL(-1, false, x -> IntervalDataSym.lOpen(F.CNInfinity, x)), //
    EQUAL(0, false, x -> IntervalDataSym.close(x, x)), //
    UNEQUAL(0, true, null);

    /** <code>1</code> for greater, <code>-1</code> for less, <code>0</code> otherwise. */
    private final int direction;

    private final boolean strict;

    /** The values which are in the relation to a bound. */
    private final UnaryOperator<IExpr> interval;

    Relation(int direction, boolean strict, UnaryOperator<IExpr> interval) {
      this.direction = direction;
      this.strict = strict;
      this.interval = interval;
    }

    IAST interval(IExpr bound) {
      return (IAST) interval.apply(bound);
    }

    /** The relation <code>b ~ a</code> for <code>a ~ b</code>. */
    Relation mirrored() {
      switch (this) {
        case GREATER:
          return LESS;
        case GREATER_EQUAL:
          return LESS_EQUAL;
        case LESS:
          return GREATER;
        case LESS_EQUAL:
          return GREATER_EQUAL;
        default:
          return this;
      }
    }

    /**
     * The relation <code>a ~ c</code> which follows from <code>a ~ b</code> and
     * <code>b ~ c</code>.
     *
     * @return <code>null</code> if none follows
     */
    Relation andThen(Relation next) {
      if (this == EQUAL) {
        return next;
      }
      if (next == EQUAL) {
        return this;
      }
      if (direction == 0 || direction != next.direction) {
        return null;
      }
      return strict ? this : next;
    }

    /** @return <code>null</code> if <code>head</code> isn't a relation */
    static Relation of(IExpr head) {
      if (head instanceof IBuiltInSymbol) {
        switch (((IBuiltInSymbol) head).ordinal()) {
          case ID.Greater:
            return GREATER;
          case ID.GreaterEqual:
            return GREATER_EQUAL;
          case ID.Less:
            return LESS;
          case ID.LessEqual:
            return LESS_EQUAL;
          case ID.Equal:
            return EQUAL;
          case ID.Unequal:
            return UNEQUAL;
          default:
        }
      }
      return null;
    }
  }

  /** The relation <code>greater &gt; less</code>, or <code>&gt;=</code>, of two expressions. */
  private static final class Order {
    final IExpr greater;
    final IExpr less;
    final boolean strict;

    Order(IExpr greater, IExpr less, boolean strict) {
      this.greater = greater;
      this.less = less;
      this.strict = strict;
    }
  }

  /**
   * The domain <code>domain</code> with all domains it is a subset of: a prime number is an
   * integer, a rational, an algebraic, a real and a complex number.
   *
   * @return <code>0</code> if <code>domain</code> isn't a domain of single values
   */
  private static int domainMask(IExpr domain) {
    if (domain instanceof IBuiltInSymbol) {
      switch (((IBuiltInSymbol) domain).ordinal()) {
        case ID.Complexes:
          return COMPLEXES;
        case ID.Algebraics:
          return ALGEBRAICS;
        case ID.Reals:
        case ID.PositiveReals:
        case ID.NegativeReals:
        case ID.NonNegativeReals:
        case ID.NonPositiveReals:
          return REALS;
        case ID.Rationals:
        case ID.PositiveRationals:
        case ID.NegativeRationals:
        case ID.NonNegativeRationals:
          return RATIONALS;
        case ID.Integers:
        case ID.PositiveIntegers:
        case ID.NegativeIntegers:
        case ID.NonNegativeIntegers:
          return INTEGERS;
        case ID.Primes:
          return PRIMES;
        case ID.Booleans:
          return BOOLEANS;
        default:
      }
    }
    return 0;
  }

  /**
   * The values of a domain with a sign condition or of the primes; an integer has a closed bound.
   *
   * @return {@link F#NIL} if the domain has no bound
   */
  private static IAST domainInterval(IExpr domain) {
    switch (((IBuiltInSymbol) domain).ordinal()) {
      case ID.PositiveReals:
      case ID.PositiveRationals:
        return Relation.GREATER.interval(F.C0);
      case ID.NegativeReals:
      case ID.NegativeRationals:
        return Relation.LESS.interval(F.C0);
      case ID.NonNegativeReals:
      case ID.NonNegativeRationals:
      case ID.NonNegativeIntegers:
        return Relation.GREATER_EQUAL.interval(F.C0);
      case ID.NonPositiveReals:
        return Relation.LESS_EQUAL.interval(F.C0);
      case ID.PositiveIntegers:
        return Relation.GREATER_EQUAL.interval(F.C1);
      case ID.NegativeIntegers:
        return Relation.LESS_EQUAL.interval(F.CN1);
      case ID.Primes:
        // PrimeQ(-3) is True
        return IntervalDataSym.union(Relation.LESS_EQUAL.interval(F.CN2),
            Relation.GREATER_EQUAL.interval(F.C2));
      default:
        return F.NIL;
    }
  }

  /** Record a fact, or all facts of a conjunction. */
  private void add(IExpr expr) {
    if (!expr.isAST()) {
      if (expr.isFalse()) {
        contradictory = true;
      }
      return;
    }
    final IAST ast = (IAST) expr;
    final IExpr head = ast.head();
    if (!(head instanceof IBuiltInSymbol)) {
      return;
    }
    switch (((IBuiltInSymbol) head).ordinal()) {
      case ID.And:
      case ID.List:
        ast.forEach(x -> add(x));
        return;
      case ID.Or:
        addOr(ast);
        return;
      case ID.Element:
        if (ast.isAST2()) {
          addElement(ast);
        }
        return;
      case ID.Distributed:
        if (ast.isAST2()) {
          addDistribution(ast);
        }
        return;
      case ID.Positive:
        addSign(ast, Relation.GREATER);
        return;
      case ID.Negative:
        addSign(ast, Relation.LESS);
        return;
      case ID.NonNegative:
        addSign(ast, Relation.GREATER_EQUAL);
        return;
      case ID.NonPositive:
        addSign(ast, Relation.LESS_EQUAL);
        return;
      case ID.Inequality:
        addInequality(ast);
        return;
      default:
        Relation relation = Relation.of(head);
        if (relation != null && ast.argSize() >= 2) {
          Relation[] relations = new Relation[ast.argSize() - 1];
          Arrays.fill(relations, relation);
          addChain(ast, relations);
        }
    }
  }

  private void addSign(IAST ast, Relation relation) {
    if (ast.isAST1()) {
      addRelation(ast.arg1(), relation, F.C0);
    }
  }

  /**
   * A distribution <code>Distributed(x, &lt;distribution&gt;)</code>.
   */
  private void addDistribution(IAST distributed) {
    if (distributed.arg2().isAST()) {
      IAST dist = (IAST) distributed.arg2();
      if (dist.head() instanceof IBuiltInSymbol) {
        IEvaluator evaluator = ((IBuiltInSymbol) dist.head()).getEvaluator();
        if (evaluator instanceof IDistribution) {
          IExpr arg1 = distributed.arg1();
          if (arg1.isAlternatives()) {
            ((IAST) arg1).forEach(x -> distributionsMap.put(x, dist));
          } else {
            distributionsMap.put(arg1, dist);
          }
        }
      }
    }
  }

  /**
   * An <code>Element(x, &lt;domain&gt;)</code>; for a domain of single values <code>x</code> may be
   * a list or an <code>Alternatives</code> of expressions which are all in the domain.
   */
  private void addElement(IAST element) {
    final IExpr arg1 = element.arg1();
    final IExpr domain = element.arg2();
    final int mask = domainMask(domain);
    if (arg1.isAlternatives() || (mask != 0 && arg1.isList())) {
      ((IAST) arg1).forEach(x -> addElement(F.binaryAST2(S.Element, x, domain)));
      return;
    }
    if (mask != 0) {
      if (!arg1.isNumber()) {
        addDomain(arg1, mask);
        IAST interval = domainInterval(domain);
        if (interval.isPresent()) {
          addInterval(arg1, interval);
        }
      }
      return;
    }
    if (domain.isAST(S.Arrays, 2, 4)) {
      addTensor(arg1, (IAST) domain, 2, Integer.MAX_VALUE);
    } else if (domain.isAST(S.Matrices, 2, 4)) {
      addTensor(arg1, (IAST) domain, 2, 2);
    } else if (domain.isAST(S.Vectors, 2, 3)) {
      addTensor(arg1, (IAST) domain, 0, 0);
    }
  }

  /**
   * An array domain <code>Arrays(dimensions, domain, symmetry)</code>, <code>Matrices(...)</code>
   * or <code>Vectors(dimension, domain)</code>. The symmetry is part of the domain and
   * <code>TensorSymmetry</code> reads it back out of the stored expression.
   *
   * @param minRank the least number of dimensions, <code>0</code> if the dimension isn't a list
   */
  private void addTensor(IExpr x, IAST arrays, int minRank, int maxRank) {
    IExpr domain = S.Complexes;
    if (arrays.size() > 2 && arrays.arg2().isSymbol()) {
      domain = arrays.arg2();
      if (!S.isDomain((ISymbol) domain)) {
        return;
      }
    }
    final IExpr dimensions = arrays.arg1();
    final boolean valid = minRank == 0 ? !dimensions.isList()
        : dimensions.isList() && dimensions.argSize() >= minRank
            && dimensions.argSize() <= maxRank;
    if (!valid) {
      // The list `1` of dimensions must have length `2`.
      Errors.printMessage((ISymbol) arrays.head(), "rankl", F.list(dimensions, F.C2),
          EvalEngine.get());
      return;
    }
    tensorsMap.put(x, arrays.argSize() == 3 //
        ? F.ternaryAST3(arrays.head(), dimensions, domain, arrays.arg3())
        : F.binaryAST2(arrays.head(), dimensions, domain));
  }

  /**
   * A chained relation with mixed operators: <code>Inequality(e1, op1, e2, op2, e3, ...)</code> is
   * <code>op1(e1,e2) && op2(e2,e3) && ...</code>.
   */
  private void addInequality(IAST inequality) {
    final int argSize = inequality.argSize();
    if (argSize < 3 || (argSize & 1) == 0) {
      return;
    }
    IASTAppendable terms = F.ListAlloc(argSize / 2 + 1);
    Relation[] relations = new Relation[argSize / 2];
    for (int i = 1; i <= argSize; i++) {
      if ((i & 1) == 1) {
        terms.append(inequality.get(i));
      } else {
        // an unknown operator is null and relates nothing
        relations[i / 2 - 1] = Relation.of(inequality.get(i));
      }
    }
    addChain(terms, relations);
  }

  /**
   * The chain <code>t1 r1 t2 r2 t3 ...</code>. It relates each two of its terms, for example
   * <code>0&lt;a&lt;b</code> has <code>0&lt;b</code>.
   */
  private void addChain(IAST terms, Relation[] relations) {
    final int n = terms.argSize();
    for (int i = 0; i < n - 1; i++) {
      Relation relation = relations[i];
      for (int j = i + 1; j < n && relation != null; j++) {
        if (j == i + 1 || n <= MAX_CHAIN_PAIRS) {
          addRelation(terms.get(i + 1), relation, terms.get(j + 1));
        }
        if (j < n - 1) {
          Relation next = relations[j];
          if (relation == Relation.UNEQUAL && next == Relation.UNEQUAL) {
            // the terms of x!=y!=z are pairwise unequal
            continue;
          }
          relation = next == null ? null : relation.andThen(next);
        }
      }
    }
  }

  private void addRelation(IExpr lhs, Relation relation, IExpr rhs) {
    if (relation.direction == 0 && (lhs.isNumber() ^ rhs.isNumber())) {
      // x+1==3 is recorded for the key x
      IExpr tidy = SolveUtils.tidyRelation(F.binaryAST2(//
          relation == Relation.EQUAL ? S.Equal : S.Unequal, lhs, rhs));
      if (tidy.isAST2()) {
        lhs = tidy.first();
        rhs = tidy.second();
      }
    }
    if (lhs.isNumericFunction(false) || lhs.isDirectedInfinity()) {
      IExpr swap = lhs;
      lhs = rhs;
      rhs = swap;
      relation = relation.mirrored();
    }
    if (lhs.isNumericFunction(false) || lhs.isDirectedInfinity()) {
      addNumericRelation(lhs, relation, rhs);
      return;
    }
    if (relation.direction != 0) {
      addRealVariables(lhs);
      addRealVariables(rhs);
    }
    if (rhs.isDirectedInfinity()) {
      if (relation.direction != 0 && relation.strict) {
        // x<Infinity is a real number
        addInterval(lhs, F.CRealsIntervalData);
      }
      return;
    }
    if (rhs.isNumericFunction(false)) {
      addBound(lhs, relation, rhs);
      return;
    }

    // Neither side is a number, the relation is recorded for the difference of the sides: a>b is
    // a-b>0 and b-a<0, so that both differences are found.
    final EvalEngine engine = EvalEngine.get();
    IExpr difference = engine.evaluate(F.Subtract(lhs, rhs));
    if (difference.isNumericFunction(false)) {
      addNumericRelation(difference, relation, F.C0);
      return;
    }
    addBound(difference, relation, F.C0);
    if (relation.direction != 0) {
      addBound(engine.evaluate(F.Negate(difference)), relation.mirrored(), F.C0);
    }
    if (relation != Relation.UNEQUAL) {
      if (relation.direction >= 0) {
        orders.add(new Order(lhs, rhs, relation.strict));
      }
      if (relation.direction <= 0) {
        orders.add(new Order(rhs, lhs, relation.strict));
      }
    }
  }

  /** A relation of two numbers is no fact about an expression, but it may be wrong. */
  private void addNumericRelation(IExpr lhs, Relation relation, IExpr rhs) {
    if (relation.direction != 0 && lhs.isReal() && rhs.isReal()) {
      int compared = ((IReal) lhs).compareTo(rhs) * relation.direction;
      if (relation.strict ? compared <= 0 : compared < 0) {
        contradictory = true;
      }
    } else if (relation.direction == 0 && lhs.isExactNumber() && rhs.isExactNumber()
        && lhs.equals(rhs) == relation.strict) {
      contradictory = true;
    }
  }

  /** The relation of <code>key</code> to the numeric value <code>number</code>. */
  private void addBound(IExpr key, Relation relation, IExpr number) {
    if (relation == Relation.UNEQUAL) {
      if (number.isNumber()) {
        addUnequal(key, (INumber) number);
      } else {
        // x-Pi != 0
        addUnequal(EvalEngine.get().evaluate(F.Subtract(key, number)), F.C0);
      }
    } else if (number.isRealResult()) {
      addInterval(key, relation.interval(number));
    } else if (relation == Relation.EQUAL) {
      IExpr old = valuesMap.put(key, number);
      if (old != null && old.isExactNumber() && number.isExactNumber() && !old.equals(number)) {
        contradictory = true;
      }
    }
  }

  private void addUnequal(IExpr key, INumber number) {
    List<INumber> old = unequalsMap.get(key);
    if (old == null) {
      unequalsMap.put(key, Collections.singletonList(number));
    } else if (!old.contains(number)) {
      List<INumber> unequals = new ArrayList<INumber>(old);
      unequals.add(number);
      unequalsMap.put(key, unequals);
    }
  }

  private void addDomain(IExpr key, int mask) {
    if (mask != 0) {
      domainsMap.merge(key, mask, (x, y) -> x | y);
    }
  }

  /** <code>key</code> is a real number in <code>interval</code>. */
  private void addInterval(IExpr key, IAST interval) {
    IAST old = intervalsMap.get(key);
    if (old != null) {
      interval = IntervalDataSym.intersection(old, interval, EvalEngine.get());
    }
    intervalsMap.put(key, interval);
    monomialKeys = null;
  }

  /**
   * The variables which appear algebraically in an inequality are real, unless they are assumed to
   * be complex. The variables of <code>Abs(z)&lt;1</code> or <code>Re(z)&gt;0</code> aren't.
   */
  private void addRealVariables(IExpr expr) {
    if (expr.isVariable()) {
      if (expr.isSymbol()) {
        realVariables.add(expr);
      }
    } else if (expr.isPlus() || expr.isTimes()) {
      ((IAST) expr).forEach(x -> addRealVariables(x));
    } else if (expr.isPower() && expr.exponent().isInteger()) {
      addRealVariables(expr.base());
    }
  }

  /**
   * Record what every branch of the <code>Or</code> expression implies: for
   * <code>x&lt;-1 || x&gt;2</code> the values of <code>x</code> are the union of the intervals. A
   * contradictory branch doesn't hold, and a branch without a fact about an expression leaves
   * nothing to be said about it.
   */
  private void addOr(IAST or) {
    List<Assumptions> branches = new ArrayList<Assumptions>(or.argSize());
    for (IExpr arg : or) {
      if (arg.isTrue()) {
        return;
      }
      Assumptions branch = new Assumptions();
      branch.add(arg);
      branch.passBoundsOn();
      if (!branch.isContradictory()) {
        branches.add(branch);
      }
    }
    if (branches.isEmpty()) {
      contradictory = true;
      return;
    }
    final Assumptions first = branches.get(0);
    if (branches.size() == 1) {
      addAll(first);
      return;
    }

    LinkedHashSet<IExpr> keys = new LinkedHashSet<IExpr>();
    for (Assumptions branch : branches) {
      keys.addAll(branch.domainsMap.keySet());
      keys.addAll(branch.intervalsMap.keySet());
      keys.addAll(branch.realVariables);
    }
    for (IExpr key : keys) {
      int mask = -1;
      for (Assumptions branch : branches) {
        mask &= branch.domains(key) | (branch.isReal(key) ? REALS : 0);
      }
      addDomain(key, mask);
    }
    for (IExpr key : first.intervalsMap.keySet()) {
      IAST union = null;
      for (Assumptions branch : branches) {
        IAST interval = branch.intervalsMap.get(key);
        if (interval == null) {
          union = null;
          break;
        }
        union = union == null ? interval : IntervalDataSym.union(union, interval);
      }
      if (union != null) {
        addInterval(key, union);
      }
    }
    for (Map.Entry<IExpr, IExpr> entry : first.valuesMap.entrySet()) {
      if (branches.stream()
          .allMatch(branch -> entry.getValue().equals(branch.valuesMap.get(entry.getKey())))) {
        valuesMap.put(entry.getKey(), entry.getValue());
      }
    }
    for (Map.Entry<IExpr, IAST> entry : first.tensorsMap.entrySet()) {
      if (branches.stream()
          .allMatch(branch -> entry.getValue().equals(branch.tensorsMap.get(entry.getKey())))) {
        tensorsMap.put(entry.getKey(), entry.getValue());
      }
    }
    // x != 0 || x > 1 implies x != 0
    for (Assumptions branch : branches) {
      for (Map.Entry<IExpr, List<INumber>> entry : branch.unequalsMap.entrySet()) {
        for (INumber number : entry.getValue()) {
          if (branches.stream().allMatch(other -> other.isUnequal(entry.getKey(), number))) {
            addUnequal(entry.getKey(), number);
          }
        }
      }
    }
  }

  /** Record all facts of <code>other</code>. */
  private void addAll(Assumptions other) {
    contradictory |= other.contradictory;
    distributionsMap.putAll(other.distributionsMap);
    tensorsMap.putAll(other.tensorsMap);
    valuesMap.putAll(other.valuesMap);
    realVariables.addAll(other.realVariables);
    orders.addAll(other.orders);
    other.domainsMap.forEach((key, mask) -> addDomain(key, mask));
    other.intervalsMap.forEach((key, interval) -> addInterval(key, interval));
    other.unequalsMap
        .forEach((key, numbers) -> numbers.forEach(number -> addUnequal(key, number)));
  }

  /**
   * Pass numeric bounds on along the relations of two expressions: <code>a&gt;b</code> and
   * <code>b&gt;=1</code> imply <code>a&gt;1</code>.
   */
  private void passBoundsOn() {
    if (orders.isEmpty()) {
      return;
    }
    for (int round = 0; round < MAX_ORDER_ROUNDS; round++) {
      boolean changed = false;
      for (Order order : orders) {
        IAST less = intervalsMap.get(order.less);
        if (less != null && less.argSize() > 0) {
          IAST lowest = (IAST) less.first();
          if (!lowest.arg1().isNegativeInfinity()) {
            boolean strict = order.strict || lowest.arg2() == S.Less;
            changed |= narrow(order.greater,
                (strict ? Relation.GREATER : Relation.GREATER_EQUAL).interval(lowest.arg1()));
          }
        }
        IAST greater = intervalsMap.get(order.greater);
        if (greater != null && greater.argSize() > 0) {
          IAST highest = (IAST) greater.last();
          if (!highest.arg4().isInfinity()) {
            boolean strict = order.strict || highest.arg3() == S.Less;
            changed |= narrow(order.less,
                (strict ? Relation.LESS : Relation.LESS_EQUAL).interval(highest.arg4()));
          }
        }
      }
      if (!changed) {
        return;
      }
    }
  }

  /** @return <code>true</code> if the values of <code>key</code> are fewer than before */
  private boolean narrow(IExpr key, IAST interval) {
    IAST old = intervalsMap.get(key);
    addInterval(key, interval);
    return !intervalsMap.get(key).equals(old);
  }

  @Override
  public IAssumptions copy() {
    Assumptions copy = new Assumptions();
    // the values of the maps are never modified
    copy.contradictory = contradictory;
    copy.distributionsMap.putAll(distributionsMap);
    copy.tensorsMap.putAll(tensorsMap);
    copy.valuesMap.putAll(valuesMap);
    copy.realVariables.addAll(realVariables);
    copy.orders.addAll(orders);
    copy.domainsMap.putAll(domainsMap);
    copy.intervalsMap.putAll(intervalsMap);
    copy.unequalsMap.putAll(unequalsMap);
    return copy;
  }

  /**
   * Create a new empty <code>IAssumptions</code>.
   * 
   * @return the empty assumptions instance
   */
  public static IAssumptions getInstance() {
    return new Assumptions();
  }

  public static IAssumptions getInstance(IExpr expr) {
    return getInstance(expr, EvalEngine.get());
  }

  /**
   * Create a new <code>IAssumptions</code> from the given expression. If the creation is not
   * possible return <code>null</code>
   *
   * @param expr
   * @param engine the evaluation engine
   * @return <code>null</code> if <code>Assumptions</code> could not be created from the given
   *         expression.
   */
  public static IAssumptions getInstance(IExpr expr, EvalEngine engine) {
    return getInstance(expr, S.$Assumptions, engine);
  }

  /**
   * Create a new <code>IAssumptions</code> from the given expression.
   *
   * @param expr
   * @param head the symbol which owns the messages about contradictory assumptions
   * @param engine the evaluation engine
   * @return <code>null</code> if <code>Assumptions</code> could not be created from the given
   *         expression.
   */
  public static IAssumptions getInstance(IExpr expr, ISymbol head, EvalEngine engine) {
    if (expr.isAST()) {
      // Refine() and Assuming() hold their arguments, so the assumption can still be unevaluated
      // here. Evaluate it first, so that the recorded keys and interval bounds are in the same
      // canonical form as the expressions they are compared against later on. Without this the
      // bound of -Pi/2 < Re(x) < Pi/2 would be recorded as the unevaluated (-1)*1/2*Pi and no
      // lookup with the canonical -Pi/2 would match it.
      final IExpr evaled = evaluateAssumption(expr, engine);
      if (evaled.isFalse()) {
        // Warning: one or more assumptions evaluated to False.
        Errors.printMessage(head, "fas", F.CEmptyList, engine);
        return null;
      }
      if (evaled.isAST()) {
        expr = evaled;
      }
      Assumptions assumptions = new Assumptions();
      assumptions.addAssumption(expr);
      if (assumptions.isContradictory()) {
        // Warning: contradictory assumption(s) `1` encountered.
        Errors.printMessage(head, "cas", F.List(expr), engine);
        return null;
      }
      return assumptions;
    }
    return null;
  }

  /**
   * Evaluate an assumption without the assumptions in force: these would turn a part they imply
   * into <code>True</code>, and it is lost if the new assumptions replace them.
   */
  private static IExpr evaluateAssumption(IExpr expr, EvalEngine engine) {
    final IAssumptions inForce = engine.getAssumptions();
    if (inForce == null) {
      return engine.evaluate(expr);
    }
    engine.setAssumptions(null);
    try {
      return engine.evaluate(expr);
    } finally {
      engine.setAssumptions(inForce);
    }
  }

  /** The domains of an expression, see {@link #domainMask(IExpr)}. */
  private final HashMap<IExpr, Integer> domainsMap = new HashMap<IExpr, Integer>();

  private final HashMap<IExpr, IAST> distributionsMap = new HashMap<IExpr, IAST>();

  private final HashMap<IExpr, IAST> tensorsMap = new HashMap<IExpr, IAST>();

  /** The <code>IntervalData</code> with the possible values of a real expression. */
  private final HashMap<IExpr, IAST> intervalsMap = new HashMap<IExpr, IAST>();

  /** The value of an expression which is equal to a number that isn't known to be real. */
  private final HashMap<IExpr, IExpr> valuesMap = new HashMap<IExpr, IExpr>();

  /** The numbers which an expression isn't equal to. */
  private final HashMap<IExpr, List<INumber>> unequalsMap = new HashMap<IExpr, List<INumber>>();

  /** The variables of the inequalities, see {@link #addRealVariables(IExpr)}. */
  private final Set<IExpr> realVariables = new HashSet<IExpr>();

  private final List<Order> orders = new ArrayList<Order>();

  /** A part of the assumptions is <code>False</code>. */
  private boolean contradictory = false;

  /** The hash value of the facts, <code>0</code> if it is not computed yet. */
  private int hashValue = 0;

  private Assumptions() {}

  /** Two assumptions are equal if the same facts are recorded. */
  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (!(obj instanceof Assumptions)) {
      return false;
    }
    Assumptions other = (Assumptions) obj;
    return hashCode() == other.hashCode() && contradictory == other.contradictory
        && intervalsMap.equals(other.intervalsMap) && domainsMap.equals(other.domainsMap)
        && valuesMap.equals(other.valuesMap) && unequalsMap.equals(other.unequalsMap)
        && realVariables.equals(other.realVariables) && tensorsMap.equals(other.tensorsMap)
        && distributionsMap.equals(other.distributionsMap);
  }

  @Override
  public int hashCode() {
    if (hashValue == 0) {
      hashValue = Objects.hash(intervalsMap, domainsMap, valuesMap, unequalsMap, realVariables,
          tensorsMap, distributionsMap);
    }
    return hashValue;
  }

  @Override
  public IAssumptions addAssumption(IExpr expr) {
    hashValue = 0;
    try {
      add(expr);
      passBoundsOn();
    } finally {
      // assumptions which aren't in force change no result
      final EvalEngine engine = EvalEngine.get();
      if (engine.getAssumptions() == this) {
        engine.engineStateChanged();
      }
    }
    return this;
  }

  /**
   * Test if all values which <code>expr</code> may have are in the <code>relation</code> to
   * <code>number</code>.
   */
  private boolean hasBound(IExpr expr, Relation relation, IExpr number) {
    IAST interval = intervalsMap.get(expr);
    if (interval == null || interval.argSize() == 0) {
      return false;
    }
    if (number.isReal()) {
      // the sub-intervals are sorted
      final boolean greater = relation.direction > 0;
      final IAST outermost = (IAST) (greater ? interval.first() : interval.last());
      final IExpr bound = greater ? outermost.arg1() : outermost.arg4();
      if (bound.isDirectedInfinity()) {
        return false;
      }
      if (bound.isReal()) {
        // x>=1 && x!=1 is x>1
        final boolean open = (greater ? outermost.arg2() : outermost.arg3()) == S.Less
            || isExcluded(expr, bound);
        final int compared = ((IReal) bound).compareTo(number) * relation.direction;
        if (compared > 0 || (compared == 0 && (!relation.strict || open))) {
          return true;
        }
        if (bound.isInteger() && open && isInteger(expr)) {
          // an integer x>0 is x>=1, and x>=2 with x!=1
          IReal next = (IReal) bound;
          do {
            next = next.add(greater ? F.C1 : F.CN1);
          } while (isExcluded(expr, next));
          final int nextCompared = next.compareTo(number) * relation.direction;
          return nextCompared > 0 || (nextCompared == 0 && !relation.strict);
        }
        return false;
      }
    }
    return interval.equals(IntervalDataSym.intersection(interval, relation.interval(number)));
  }

  /** Whether <code>expr != number</code> is one of the assumptions. */
  private boolean isExcluded(IExpr expr, IExpr number) {
    final List<INumber> unequals = unequalsMap.get(expr);
    return unequals != null && unequals.contains(number);
  }

  @Override
  public final IAST distribution(IExpr expr) {
    IAST dist = distributionsMap.get(expr);
    return (dist == null) ? F.NIL : dist;
  }

  @Override
  public Map<IExpr, IAST> getTensorsMap() {
    return tensorsMap;
  }

  @Override
  public IAST intervalData(IExpr expr) {
    IAST interval = intervalsMap.get(expr);
    return interval == null ? F.NIL : interval;
  }

  @Override
  public IAST relationalKeys() {
    IASTAppendable result = F.ListAlloc(intervalsMap.size());
    intervalsMap.keySet().forEach(key -> result.append(key));
    return result;
  }

  @Override
  public IAST domainElements(ISymbol domain) {
    final int mask = domainMask(domain);
    IASTAppendable result = F.ListAlloc(domainsMap.size());
    if (mask != 0) {
      domainsMap.forEach((key, domains) -> {
        if ((domains & mask) == mask) {
          result.append(key);
        }
      });
    }
    return result;
  }

  @Override
  public IAST pointValues() {
    IASTAppendable result = F.ListAlloc(intervalsMap.size() + valuesMap.size());
    for (Map.Entry<IExpr, IAST> entry : intervalsMap.entrySet()) {
      if (entry.getKey().isVariable()) {
        IExpr point = IntervalDataSym.toSinglePoint(entry.getValue());
        if (point.isPresent()) {
          result.append(F.Rule(entry.getKey(), point));
        }
      }
    }
    for (Map.Entry<IExpr, IExpr> entry : valuesMap.entrySet()) {
      if (entry.getKey().isVariable()) {
        result.append(F.Rule(entry.getKey(), entry.getValue()));
      }
    }
    return result;
  }

  @Override
  public IAST zeroPolynomials() {
    IASTAppendable result = F.ListAlloc(intervalsMap.size() + valuesMap.size());
    for (Map.Entry<IExpr, IAST> entry : intervalsMap.entrySet()) {
      IExpr point = IntervalDataSym.toSinglePoint(entry.getValue());
      if (point.isPresent()) {
        // key == point, so key-point is forced to vanish
        result.append(point.isZero() ? entry.getKey() : F.Subtract(entry.getKey(), point));
      }
    }
    valuesMap.forEach((key, value) -> result.append(F.Subtract(key, value)));
    return result;
  }

  @Override
  public boolean isAlgebraic(IExpr expr) {
    return isDomain(expr, ALGEBRAICS);
  }

  @Override
  public boolean isBoolean(IExpr expr) {
    return isDomain(expr, BOOLEANS);
  }

  @Override
  public boolean isComplex(IExpr expr) {
    return isDomain(expr, COMPLEXES);
  }

  @Override
  public boolean isFree(IExpr x) {
    return Stream
        .of(domainsMap, intervalsMap, valuesMap, unequalsMap, distributionsMap, tensorsMap)
        .allMatch(map -> map.keySet().stream().allMatch(key -> key.isFree(x)))
        && !realVariables.contains(x);
  }

  @Override
  public boolean isContradictory() {
    if (contradictory) {
      return true;
    }
    // x==0 && x!=0 isn't reported, x==0 is used
    return intervalsMap.entrySet().stream()
        .anyMatch(entry -> IntervalDataSym.isEmptySet(entry.getValue())
            || valuesMap.containsKey(entry.getKey()));
  }

  @Override
  public boolean hasRelations() {
    return !unequalsMap.isEmpty() || !intervalsMap.isEmpty() || !valuesMap.isEmpty();
  }

  private int domains(IExpr expr) {
    Integer mask = domainsMap.get(expr);
    return mask == null ? 0 : mask;
  }

  private boolean isDomain(IExpr expr, int mask) {
    return (domains(expr) & mask) == mask;
  }

  @Override
  public boolean isEqual(IExpr expr, IExpr number) {
    IExpr value = valuesMap.get(expr);
    if (value != null) {
      return value.equals(number);
    }
    IAST interval = intervalsMap.get(expr);
    if (interval == null || interval.argSize() != 1) {
      return false;
    }
    IExpr point = IntervalDataSym.toSinglePoint(interval);
    return point.isPresent() && (point.equals(number) || interval
        .equals(IntervalDataSym.intersection(interval, Relation.EQUAL.interval(number))));
  }

  @Override
  public boolean isGreaterEqual(IExpr expr, IExpr number) {
    return hasBound(expr, Relation.GREATER_EQUAL, number)
        || (number.isZero() && monomialSign(expr) > 0);
  }

  @Override
  public boolean isGreaterThan(IExpr expr, IExpr number) {
    return hasBound(expr, Relation.GREATER, number)
        || (number.isZero() && monomialSign(expr) > 0);
  }

  /** A monomial key of {@link #intervalsMap}: the key, its exponents and its sign. */
  private static final class MonomialKey {
    final IExpr key;
    final Map<IExpr, Integer> exponents;
    final int sign;

    MonomialKey(IExpr key, Map<IExpr, Integer> exponents, int sign) {
      this.key = key;
      this.exponents = exponents;
      this.sign = sign;
    }
  }

  /** The monomial keys of {@link #intervalsMap}, <code>null</code> if they are not built yet. */
  private List<MonomialKey> monomialKeys = null;

  private List<MonomialKey> monomialKeys() {
    if (monomialKeys == null) {
      List<MonomialKey> keys = new ArrayList<MonomialKey>();
      for (IExpr key : intervalsMap.keySet()) {
        if (key.isAtom()) {
          continue;
        }
        Map<IExpr, Integer> keyExponents = new HashMap<IExpr, Integer>();
        int[] keySign = {1};
        if (monomial(key, 1, keyExponents, keySign) && !keyExponents.isEmpty()) {
          keys.add(new MonomialKey(key, keyExponents, keySign[0]));
        }
      }
      monomialKeys = keys;
    }
    return monomialKeys;
  }

  /**
   * The sign of the monomial <code>expr</code> from the assumed sign of a monomial in the same
   * symbols whose exponents differ by even numbers: <code>b/a == a*b/a^2</code> is positive with
   * <code>a*b &gt; 0</code> and a real <code>a</code>. The symbols have to be the same, so that no
   * factor of <code>expr</code> can be 0. The ones whose square is a factor of the quotient have to
   * be real: the symbols of an inequality are, unless they are assumed complex, where
   * <code>a == I, b == -I</code> has <code>a*b == 1</code> and <code>b/a == -1</code>. The symbols
   * of an equation like <code>x^2 == -1</code> aren't.
   *
   * @return <code>1</code>, <code>-1</code> or <code>0</code> if the sign isn't decided this way
   */
  private int monomialSign(IExpr expr) {
    if (expr.isAtom() || intervalsMap.isEmpty()) {
      return 0;
    }
    Map<IExpr, Integer> exponents = new HashMap<IExpr, Integer>();
    int[] sign = {1};
    if (!monomial(expr, 1, exponents, sign)) {
      return 0;
    }
    for (MonomialKey monomialKey : monomialKeys()) {
      final IExpr key = monomialKey.key;
      final Map<IExpr, Integer> keyExponents = monomialKey.exponents;
      final int[] keySign = {monomialKey.sign};
      if (!keyExponents.keySet().equals(exponents.keySet())) {
        continue;
      }
      boolean evenDifferences = true;
      for (Map.Entry<IExpr, Integer> e : exponents.entrySet()) {
        int difference = e.getValue() - keyExponents.get(e.getKey());
        if ((difference & 1) != 0 || (difference != 0 && !isReal(e.getKey()))) {
          evenDifferences = false;
          break;
        }
      }
      if (!evenDifferences) {
        continue;
      }
      if (hasBound(key, Relation.GREATER, F.C0)) {
        return sign[0] * keySign[0];
      }
      if (hasBound(key, Relation.LESS, F.C0)) {
        return -sign[0] * keySign[0];
      }
    }
    return 0;
  }

  /**
   * Collect the integer exponents of the symbols of the product <code>x^power</code> and the sign
   * of its number factor.
   *
   * @return <code>false</code> if <code>x</code> isn't a product of powers of symbols and a
   *         nonzero rational number
   */
  private static boolean monomial(IExpr x, int power, Map<IExpr, Integer> exponents,
      int[] sign) {
    if (x.isRational()) {
      if (x.isZero()) {
        return false;
      }
      if (x.isNegative() && (power & 1) != 0) {
        sign[0] = -sign[0];
      }
      return true;
    }
    if (x.isSymbol() && x.isVariable()) {
      int sum = exponents.getOrDefault(x, 0) + power;
      if (sum == 0) {
        exponents.remove(x);
      } else {
        exponents.put(x, sum);
      }
      return true;
    }
    if (x.isPower() && x.exponent().isInteger()) {
      int n = x.exponent().toIntDefault();
      if (n == Integer.MIN_VALUE || Math.abs(n) > 64) {
        return false;
      }
      return monomial(x.base(), power * n, exponents, sign);
    }
    if (x.isTimes()) {
      for (IExpr factor : (IAST) x) {
        if (!monomial(factor, power, exponents, sign)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  @Override
  public boolean isInteger(IExpr expr) {
    return isDomain(expr, INTEGERS);
  }

  @Override
  public boolean isLessEqual(IExpr expr, IExpr number) {
    return hasBound(expr, Relation.LESS_EQUAL, number)
        || (number.isZero() && monomialSign(expr) < 0);
  }

  @Override
  public boolean isLessThan(IExpr expr, IExpr number) {
    return hasBound(expr, Relation.LESS, number)
        || (number.isZero() && monomialSign(expr) < 0);
  }

  @Override
  public boolean isNegative(IExpr expr) {
    return isLessThan(expr, F.C0);
  }

  @Override
  public boolean isNegativeRational(IExpr expr) {
    return isRational(expr) && isNegative(expr);
  }

  @Override
  public boolean isNegativeReal(IExpr expr) {
    return isReal(expr) && isNegative(expr);
  }

  @Override
  public IExpr substituteValues(IAST function) {
    if (intervalsMap.isEmpty()) {
      return F.NIL;
    }
    IExpr substituted = function.replaceAll(x -> {
      IAST interval = intervalsMap.get(x);
      return interval == null ? F.NIL : interval;
    });
    if (substituted.isNumericFunction(true)
        && substituted.isFree(x -> isExtremeOfInterval(x), true)) {
      // a function with a pole inside of the interval has no enclosure; that is not worth a
      // message to the user
      return EvalEngine.get().evalQuiet(substituted);
    }
    return F.NIL;
  }

  /**
   * <code>Min</code> and <code>Max</code> give the least and the greatest number of an interval,
   * which isn't an enclosure of the values of <code>Min(1/2,x)</code>.
   */
  private static boolean isExtremeOfInterval(IExpr x) {
    return (x.isAST(S.Min) || x.isAST(S.Max)) && !x.isFree(IExpr::isIntervalData, false);
  }

  @Override
  public boolean isNonNegative(IExpr expr) {
    return isGreaterEqual(expr, F.C0);
  }

  @Override
  public boolean isNonNegativeRational(IExpr expr) {
    return isRational(expr) && isNonNegative(expr);
  }

  @Override
  public boolean isNonNegativeReal(IExpr expr) {
    return isReal(expr) && isNonNegative(expr);
  }

  @Override
  public boolean isNonPositive(IExpr expr) {
    return isLessEqual(expr, F.C0);
  }

  @Override
  public boolean isPositive(IExpr expr) {
    return isGreaterThan(expr, F.C0);
  }

  @Override
  public boolean isPositiveRational(IExpr expr) {
    return isRational(expr) && isPositive(expr);
  }

  @Override
  public boolean isPositiveReal(IExpr expr) {
    return isReal(expr) && isPositive(expr);
  }

  @Override
  public boolean isPrime(IExpr expr) {
    return isDomain(expr, PRIMES);
  }

  @Override
  public boolean isRational(IExpr expr) {
    return isDomain(expr, RATIONALS);
  }

  @Override
  public boolean isReal(IExpr expr) {
    if (intervalsMap.containsKey(expr) || isDomain(expr, REALS)) {
      return true;
    }
    if (realVariables.contains(expr) && !isComplex(expr) && !valuesMap.containsKey(expr)) {
      return true;
    }
    return !intervalsMap.isEmpty() && expr.isVariable() && isEqual(F.Im(expr), F.C0);
  }

  @Override
  public boolean isUnequal(IExpr expr, INumber number) {
    if (isExcluded(expr, number)) {
      return true;
    }
    if (number.isReal()) {
      IAST interval = intervalsMap.get(expr);
      if (interval != null && !IntervalDataSym.isMember(interval, (IReal) number)) {
        return true;
      }
    } else if (number.isExactNumber() && isReal(expr)) {
      return true;
    }
    IExpr value = valuesMap.get(expr);
    return value != null && value.isExactNumber() && number.isExactNumber()
        && !value.equals(number);
  }

  @Override
  public int[] reduceRange(IExpr x, final int[] xRange) {
    if (domainsMap.containsKey(x) || distributionsMap.containsKey(x)) {
      return null;
    }
    IAST intInterval = intervalsMap.get(x);
    if (intInterval != null) {
      IntArrayList iList = new IntArrayList();
      IAST intersection = IntervalDataSym.intersection(intInterval, //
          IntervalDataSym.close(F.ZZ(xRange[0]), F.ZZ(xRange[1])));
      for (int i = 1; i < intersection.size(); i++) {
        IAST list = (IAST) intersection.get(i);
        IExpr min = list.arg1();
        // IBuiltInSymbol left = (IBuiltInSymbol) list.arg2();
        // IBuiltInSymbol right = (IBuiltInSymbol) list.arg3();
        IExpr max = list.arg4();
        int iMin = min.toIntDefault();
        if (F.isNotPresent(iMin)) {
          return null;
        }
        int iMax = max.toIntDefault();
        if (F.isNotPresent(iMax)) {
          return null;
        }
        iList.add(iMin);
        iList.add(iMax);
      }
      if (iList.isEmpty()) {
        return null;
      }
      return iList.toIntArray();
    }
    return null;
  }

  @Override
  public final IAST tensors(IExpr expr) {
    IAST tensor = tensorsMap.get(expr);
    return (tensor == null) ? F.NIL : tensor;
  }
}
