package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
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

public class Assumptions extends AbstractAssumptions {
  private static class ComplexRelations {

    private final ArrayList<INumber> unequalValues;

    public ComplexRelations() {
      this.unequalValues = new ArrayList<INumber>();
    }

    public final void addUnequals(INumber expr) {
      for (int i = 0; i < unequalValues.size(); i++) {
        if (unequalValues.get(i).equals(expr)) {
          return;
        }
      }
      unequalValues.add(expr);
    }

    public ComplexRelations copy() {
      ComplexRelations clone = new ComplexRelations();
      clone.unequalValues.addAll(this.unequalValues);
      return clone;
    }

    public final ArrayList<INumber> getUnequals() {
      return unequalValues;
    }
  }

  private static class RealRelations {

    EvalEngine engine;
    IAST interval = F.NIL;

    public RealRelations() {
      this.engine = EvalEngine.get();
      this.interval = F.CRealsIntervalData;
    }

    public final void addEqual(IExpr expr, boolean intersection) {
      if (intersection) {
        interval = IntervalDataSym.intersection(interval, //
            IntervalDataSym.close(expr, expr), engine);
      } else {
        interval = IntervalDataSym.union(interval, //
            IntervalDataSym.close(expr, expr), engine);
      }
    }

    public final void addGreater(IExpr expr, boolean intersection) {
      if (intersection) {
        interval = IntervalDataSym.intersection(interval, //
            IntervalDataSym.open(expr, F.CInfinity), engine);
      } else {
        interval = IntervalDataSym.union(interval, //
            IntervalDataSym.open(expr, F.CInfinity), engine);
      }
    }

    public final void addGreaterEqual(IExpr expr, boolean intersection) {
      if (intersection) {
        interval = IntervalDataSym.intersection(interval, //
            IntervalDataSym.rOpen(expr, F.CInfinity), engine);
      } else {
        interval = IntervalDataSym.union(interval, //
            IntervalDataSym.rOpen(expr, F.CInfinity), engine);
      }
    }

    public final void addLess(IExpr expr, boolean intersection) {
      if (intersection) {
        interval = IntervalDataSym.intersection(interval, //
            IntervalDataSym.open(F.CNInfinity, expr), engine);
      } else {
        interval = IntervalDataSym.union(interval, //
            IntervalDataSym.open(F.CNInfinity, expr), engine);
      }
    }

    public final void addLess(IExpr lhs, IExpr rhs, boolean intersection) {
      if (intersection) {
        interval = IntervalDataSym.intersection(interval, //
            IntervalDataSym.open(lhs, rhs), engine);
      } else {
        interval = IntervalDataSym.union(interval, //
            IntervalDataSym.open(lhs, rhs), engine);
      }
    }

    public final void addLessEqual(IExpr expr, boolean intersection) {
      if (intersection) {
        interval = IntervalDataSym.intersection(interval, //
            IntervalDataSym.lOpen(F.CNInfinity, expr), engine);
      } else {
        interval = IntervalDataSym.union(interval, //
            IntervalDataSym.lOpen(F.CNInfinity, expr), engine);
      }
    }

    public final void addLessEqual(IExpr lhs, IExpr rhs, boolean intersection) {
      if (intersection) {
        interval = IntervalDataSym.intersection(interval, //
            IntervalDataSym.close(lhs, rhs), engine);
      } else {
        interval = IntervalDataSym.union(interval, //
            IntervalDataSym.close(lhs, rhs), engine);
      }
    }

    public RealRelations copy() {
      RealRelations clone = new RealRelations();
      clone.engine = this.engine;
      clone.interval = this.interval;
      return clone;
    }

    public IAST getInterval() {
      return interval;
    }
  }

  private enum RelationalOperator {
    GREATER(S.Greater, RealRelations::addGreater, RealRelations::addLess), //
    GREATER_EQUAL(S.GreaterEqual, RealRelations::addGreaterEqual, RealRelations::addLessEqual), //
    LESS(S.Less, RealRelations::addLess, RealRelations::addGreater), //
    LESS_EQUAL(S.LessEqual, RealRelations::addLessEqual, RealRelations::addGreaterEqual);

    private final ISymbol operator;
    private final TriConsumer<RealRelations, IExpr, Boolean> direct;
    private final TriConsumer<RealRelations, IExpr, Boolean> swapped;

    RelationalOperator(ISymbol operator, TriConsumer<RealRelations, IExpr, Boolean> direct,
        TriConsumer<RealRelations, IExpr, Boolean> swapped) {
      this.operator = operator;
      this.direct = direct;
      this.swapped = swapped;
    }

    public void applyDirect(RealRelations relations, IExpr expr, boolean intersection) {
      direct.accept(relations, expr, intersection);
    }

    public void applySwapped(RealRelations relations, IExpr expr, boolean intersection) {
      swapped.accept(relations, expr, intersection);
    }

    public ISymbol getOperator() {
      return operator;
    }
  }

  @FunctionalInterface
  private interface TriConsumer<T, U, V> {
    void accept(T t, U u, V v);
  }

  /**
   * Add a distribution.
   *
   * @param element a <code>Distributed(x, &lt;distribution&gt;)</code> expression
   * @param assumptions
   * @return
   */
  private static boolean addDistribution(IAST element, Assumptions assumptions) {
    if (element.arg2().isAST()) {
      IAST dist = (IAST) element.arg2();

      ISymbol head = (ISymbol) dist.head();
      if (head instanceof IBuiltInSymbol) {
        IEvaluator evaluator = ((IBuiltInSymbol) head).getEvaluator();
        if (evaluator instanceof IDistribution) {
          IExpr arg1 = element.arg1();
          if (arg1.isAST(S.Alternatives)) {
            ((IAST) arg1).forEach(x -> assumptions.distributionsMap.put(x, dist));
          } else {
            assumptions.distributionsMap.put(arg1, dist);
          }
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Add a domain. Domain can be <code>
   * Algebraics, Booleans, Complexes, Integers, Primes, Rationals, Reals</code>
   *
   * @param element a <code>Element(x, &lt;domain&gt;)</code> expression
   * @param assumptions
   * @return
   */
  /** Is <code>domain</code> one of <code>PositiveIntegers, NonNegativeIntegers, NegativeIntegers</code>? */
  private static boolean isSignedIntegerDomain(IExpr domain) {
    return domain == S.PositiveIntegers || domain == S.NonNegativeIntegers
        || domain == S.NegativeIntegers;
  }

  private static boolean addElement(IAST element, Assumptions assumptions) {
    if (element.size() >= 3) {
      IExpr arg1 = element.arg1();
      if (arg1.isAlternatives()
          || (arg1.isList() && element.arg2().isSymbol() && S.isDomain((ISymbol) element.arg2()))) {
        // a list of expressions in a number domain is a statement about each of them
        IAST list = ((IAST) arg1).apply(S.List);
        list = list.mapThread(element, 1);
        for (int i = 1; i < list.size(); i++) {
          final IExpr arg = list.get(i);
          if (!arg.isAST()) {
            return false;
          }
          if (!addElement((IAST) arg, assumptions)) {
            return false;
          }
        }
        return true;
      }
      if (isSignedIntegerDomain(element.arg2())) {
        // an integer with a sign condition
        ISymbol domain = (ISymbol) element.arg2();
        final IExpr zero = F.C0;
        if (arg1.isList() || arg1.isAST(S.Alternatives)) {
          for (int i = 1; i < arg1.size(); i++) {
            if (!addElement(F.Element(((IAST) arg1).get(i), domain), assumptions)) {
              return false;
            }
          }
          return true;
        }
        assumptions.elementsMap.put(arg1, S.Integers);
        // the integer bound: x >= 1 for a positive integer, x <= -1 for a negative one
        if (domain == S.PositiveIntegers) {
          return addGreaterEqual(F.GreaterEqual(arg1, F.C1), true, assumptions);
        }
        if (domain == S.NonNegativeIntegers) {
          return addGreaterEqual(F.GreaterEqual(arg1, zero), true, assumptions);
        }
        return addLessEqual(F.LessEqual(arg1, F.CN1), true, assumptions);
      }
      if (element.arg2().isSymbol()) {
        ISymbol domain = (ISymbol) element.arg2();
        if (S.isDomain(domain)) {
          if (arg1.isAST(S.Alternatives)) {
            ((IAST) arg1).forEach(x -> assumptions.elementsMap.put(x, domain));
          } else {
            assumptions.elementsMap.put(arg1, domain);
          }
          return true;
        }
      } else if (element.arg2().isAST(S.Arrays, 2, 4)) {
        IAST arrays = (IAST) element.arg2();
        ISymbol domain = S.Complexes;
        if (arrays.size() > 2 && arrays.arg2().isSymbol()) {
          domain = (ISymbol) arrays.arg2();
          if (S.isDomain(domain)) {
            // pass
          } else {
            return false;
          }
        }
        if (arrays.arg1().isList() && arrays.arg1().argSize() >= 2) {
          // the symmetry is part of the domain and TensorSymmetry reads it back out of the
          // stored expression, so it must not be dropped here
          assumptions.tensorsMap.put(arg1, arrays.argSize() == 3
              ? F.Arrays(arrays.arg1(), domain, arrays.arg3())
              : F.Arrays(arrays.arg1(), domain));
          return true;
        } else {
          // The list `1` of dimensions must have length `2`.
          Errors.printMessage(S.Arrays, "rankl", F.list(arrays.arg1(), F.C2), EvalEngine.get());
        }
      } else if (element.arg2().isAST(S.Matrices, 2, 4)) {
        IAST matrices = (IAST) element.arg2();
        ISymbol domain = S.Complexes;
        if (matrices.size() > 2 && matrices.arg2().isSymbol()) {
          domain = (ISymbol) matrices.arg2();
          if (S.isDomain(domain)) {
            // pass
          } else {
            return false;
          }
        }
        if (matrices.arg1().isList() && matrices.arg1().argSize() == 2) {
          assumptions.tensorsMap.put(arg1, matrices.argSize() == 3
              ? F.Matrices(matrices.arg1(), domain, matrices.arg3())
              : F.Matrices(matrices.arg1(), domain));
          return true;
        } else {
          // The list `1` of dimensions must have length `2`.
          Errors.printMessage(S.Matrices, "rankl", F.list(matrices.arg1(), F.C2), EvalEngine.get());
        }
      } else if (element.arg2().isAST(S.Vectors, 2, 3)) {
        IAST vectors = (IAST) element.arg2();
        ISymbol domain = S.Complexes;
        if (vectors.size() > 2 && vectors.arg2().isSymbol()) {
          domain = (ISymbol) vectors.arg2();
          if (S.isDomain(domain)) {
            // pass
          } else {
            return false;
          }
        }
        if (!vectors.arg1().isList()) {
          assumptions.tensorsMap.put(arg1, F.Vectors(vectors.arg1(), domain));
          return true;
        } else {
          // The list `1` of dimensions must have length `2`.
          Errors.printMessage(S.Vectors, "rankl", F.list(vectors.arg1(), F.C2), EvalEngine.get());
        }
      }
    }
    return false;
  }

  /**
   * Add an equal relation.
   *
   * @param equalsAST a <code>Equal(x, y)</code> or <code>Equal(x, y, z)</code> expression
   * @param intersection if <code>true</code> the assumptions are added as intersection
   *        (corresponding to the {@link S#List} {@link S#And} head) to the existing interval set;
   *        if <code>false</code> the assumptions are added as union (corresponding to the
   *        {@link S#Or} head) to the existing interval set
   * @param assumptions
   * @return <code>true</code> if the assumption was added successfully, otherwise
   *         <code>false</code>
   */
  private static boolean addEqual(IAST equalsAST, boolean intersection, Assumptions assumptions) {
    // x+1==3 is recorded for the key x
    IExpr tidy = SolveUtils.tidyRelation(equalsAST);
    if (tidy.isAST(S.Equal, 3)) {
      equalsAST = (IAST) tidy;
    }
    // arg1 == arg2
    if (equalsAST.arg2().isNumericFunction(false)) {
      IExpr num = equalsAST.arg2();
      IExpr key = equalsAST.arg1();
      RealRelations relations = assumptions.realRelationsMap.get(key);
      if (relations == null) {
        relations = new RealRelations();
      }
      relations.addEqual(num, intersection);
      assumptions.realRelationsMap.put(key, relations);
      return true;
    }
    if (equalsAST.arg1().isNumericFunction(false)) {
      IExpr num = equalsAST.arg1();
      IExpr key = equalsAST.arg2();
      RealRelations relations = assumptions.realRelationsMap.get(key);
      if (relations == null) {
        relations = new RealRelations();
      }
      relations.addEqual(num, intersection);
      assumptions.realRelationsMap.put(key, relations);
      return true;
    }
    if (intersection) {
      // a==b is recorded as a-b==0, so that Refine(a==b, a==b) finds it in zeroPolynomials()
      IExpr key = EvalEngine.get().evaluate(F.Subtract(equalsAST.arg1(), equalsAST.arg2()));
      if (!key.isNumber()) {
        RealRelations relations = assumptions.realRelationsMap.get(key);
        if (relations == null) {
          relations = new RealRelations();
        }
        relations.addEqual(F.C0, intersection);
        assumptions.realRelationsMap.put(key, relations);
        return true;
      }
    }
    return false;
  }

  /**
   * Add a greater than relation.
   *
   * @param greaterAST a <code>Greater(x, y)</code> or <code>Greater(x, y, z)</code> expression
   * @param intersection if <code>true</code> the assumptions are added as intersection
   *        (corresponding to the {@link S#List} {@link S#And} head) to the existing interval set;
   *        if <code>false</code> the assumptions are added as union (corresponding to the
   *        {@link S#Or} head) to the existing interval set
   * @param assumptions
   * @return <code>true</code> if the assumption was added successfully, otherwise <code>false
   *     </code>
   */
  private static boolean addGreater(IAST greaterAST, boolean intersection,
      Assumptions assumptions) {
    return addRelationalAssumption(greaterAST, intersection, assumptions,
        RelationalOperator.GREATER);
  }

  /**
   * Add a greater equal relation.
   *
   * @param greaterEqualAST a <code>GreaterEqual(x, y)</code> or <code>GreaterEqual(x, y, z)</code>
   *        expression
   * @param intersection if <code>true</code> the assumptions are added as intersection
   *        (corresponding to the {@link S#List} {@link S#And} head) to the existing interval set;
   *        if <code>false</code> the assumptions are added as union (corresponding to the
   *        {@link S#Or} head) to the existing interval set
   * @param assumptions
   * @return <code>true</code> if the assumption was added successfully, otherwise <code>false
   *     </code>
   */
  private static boolean addGreaterEqual(IAST greaterEqualAST, boolean intersection,
      Assumptions assumptions) {
    return addRelationalAssumption(greaterEqualAST, intersection, assumptions,
        RelationalOperator.GREATER_EQUAL);
  }

  /**
   * Add a less than relation.
   *
   * @param lessAST a <code>Less(x, y)</code> or <code>Less(x, y, z)</code> expression
   * @param intersection if <code>true</code> the assumptions are added as intersection
   *        (corresponding to the {@link S#List} {@link S#And} head) to the existing interval set;
   *        if <code>false</code> the assumptions are added as union (corresponding to the
   *        {@link S#Or} head) to the existing interval set
   * @param assumptions
   * @return <code>true</code> if the assumption was added successfully, otherwise <code>false
   *     </code>
   */
  private static boolean addLess(IAST lessAST, boolean intersection, Assumptions assumptions) {
    return addRelationalAssumption(lessAST, intersection, assumptions, RelationalOperator.LESS);
  }

  /**
   * Add a less equal relation.
   *
   * @param lessEqualAST a <code>LessEqual(x, y)</code> or <code>LessEqual(x, y, z)</code>
   *        expression
   * @param intersection if <code>true</code> the assumptions are added as intersection
   *        (corresponding to the {@link S#List} {@link S#And} head) to the existing interval set;
   *        if <code>false</code> the assumptions are added as union (corresponding to the
   *        {@link S#Or} head) to the existing interval set
   * @param assumptions
   * @return <code>true</code> if the assumption was added successfully, otherwise <code>false
   *     </code>
   */
  private static boolean addLessEqual(IAST lessEqualAST, boolean intersection,
      Assumptions assumptions) {
    return addRelationalAssumption(lessEqualAST, intersection, assumptions,
        RelationalOperator.LESS_EQUAL);
  }

  /**
   * Add assumptions from the given <code>ast</code> expression to the existing interval set.
   * 
   * @param ast the {@link IAST} expression containing the assumptions to be added as an expression
   *        with head {@link S#List},{@link S#And},{@link S#Or}
   * @param intersection if <code>true</code> the assumptions are added as intersection
   *        (corresponding to the {@link S#List} {@link S#And} head) to the existing interval set;
   *        if <code>false</code> the assumptions are added as union (corresponding to the
   *        {@link S#Or} head) to the existing interval set
   * @param assumptions
   * @return <code>null</code> if assumptions couldn't be assigned
   */
  private static IAssumptions addList(IAST ast, boolean intersection, Assumptions assumptions) {
    if (!intersection) {
      addUnequalsOfOr(ast, assumptions);
    }
    if (ast.size() > 1 && ast.arg1().isAST()) {
      IAST temp = (IAST) ast.arg1();
      // the first interval of an Or is intersected with the reals, but an unequal inside an Or
      // isn't a fact
      boolean firstIntersection = intersection || !temp.isAST(S.Unequal, 3);
      if (!addSingleRelation(temp, firstIntersection, assumptions)) {
        return null;
      }
    }
    for (int i = 2; i < ast.size(); i++) {
      if (ast.get(i).isAST()) {
        IAST temp = (IAST) ast.get(i);
        if (!addSingleRelation(temp, intersection, assumptions)) {
          return null;
        }
      }
    }
    return assumptions;
  }

  /**
   * Add a chained relation with mixed operators.
   *
   * <p>
   * An <code>Inequality(e1, op1, e2, op2, e3, ...)</code> expression is equivalent to the
   * conjunction <code>op1(e1,e2) && op2(e2,e3) && ...</code> and is added as such. A chain with a
   * single operator like <code>-1 &lt; b &lt; 1</code> is parsed as <code>Less(-1, b, 1)</code> and
   * doesn't reach this method, but a chain with mixed operators like <code>2 &lt; x &lt;= 3</code>
   * does.
   *
   * @param inequality an <code>Inequality(e1, op1, e2, op2, e3, ...)</code> expression
   * @param intersection if <code>true</code> the assumptions are added as intersection to the
   *        existing interval set, if <code>false</code> as union
   * @param assumptions
   * @return <code>true</code> if the assumption was added successfully, otherwise
   *         <code>false</code>
   */
  private static boolean addInequality(IAST inequality, boolean intersection,
      Assumptions assumptions) {
    final int size = inequality.size();
    if (size < 4 || (size & 0x01) == 1) {
      // an Inequality() always has an odd number of arguments, i.e. an even size
      return false;
    }
    for (int i = 2; i < size; i += 2) {
      final IExpr operator = inequality.get(i);
      if (!operator.isBuiltInSymbol()) {
        return false;
      }
      IAST binary = F.binaryAST2(operator, inequality.get(i - 1), inequality.get(i + 1));
      if (!addSingleRelation(binary, intersection, assumptions)) {
        return false;
      }
    }
    return true;
  }

  private static boolean addSingleRelation(IAST temp, boolean intersection,
      Assumptions assumptions) {
    if (temp.isAST(S.Element, 3)) {
      if (!addElement(temp, assumptions)) {
        return false;
      }
    } else if (temp.isAST(S.Greater, 3, 4)) {
      if (!addGreater(temp, intersection, assumptions)) {
        return false;
      }
    } else if (temp.isAST(S.GreaterEqual, 3, 4)) {
      if (!addGreaterEqual(temp, intersection, assumptions)) {
        return false;
      }
    } else if (temp.isAST(S.Less, 3, 4)) {
      if (!addLess(temp, intersection, assumptions)) {
        return false;
      }
    } else if (temp.isAST(S.LessEqual, 3, 4)) {
      if (!addLessEqual(temp, intersection, assumptions)) {
        return false;
      }
    } else if (temp.isEqual()) {
      if (!addEqual(temp, intersection, assumptions)) {
        return false;
      }
    } else if (temp.isAST(S.Unequal, 3)) {
      if (!addUnequal(temp, intersection, assumptions)) {
        return false;
      }
    } else if (temp.isAST(S.Inequality)) {
      return addInequality(temp, intersection, assumptions);
    } else if (temp.isSameHeadSizeGE(S.And, 2) || temp.isSameHeadSizeGE(S.List, 2)) {
      // a nested conjunction, e.g. Assuming(x>=0 && y<0, ...) assigns the
      // {And(x>=0, y<0)} list to $Assumptions
      return addList(temp, true, assumptions) != null;
    } else if (temp.isSameHeadSizeGE(S.Or, 2)) {
      return addList(temp, false, assumptions) != null;
    }
    return true;
  }

  private static boolean addRelationalAssumption(IAST relationalAST, boolean intersection,
      Assumptions assumptions, RelationalOperator operator) {
    EvalEngine engine = EvalEngine.get();
    if (relationalAST.isAST3()) {
      // arg1 > arg2 > arg3
      IExpr arg1 = relationalAST.arg1();
      IExpr arg2 = relationalAST.arg2();
      IExpr arg3 = relationalAST.arg3();
      if (arg1.isNumericFunction(false) && arg3.isNumericFunction(false) && !arg2.isNumber()) {
        if (engine.evalTrue(F.binary(operator.getOperator(), arg1, arg3))) {
          IExpr num1 = arg1;
          IExpr num3 = arg3;
          IExpr key = arg2;
          RealRelations relations = assumptions.realRelationsMap.get(key);
          if (relations == null) {
            relations = new RealRelations();
          }
          if (operator == RelationalOperator.GREATER) {
            relations.addLess(num3, num1, intersection);
          } else if (operator == RelationalOperator.GREATER_EQUAL) {
            relations.addLessEqual(num3, num1, intersection);
          } else if (operator == RelationalOperator.LESS) {
            relations.addLess(num1, num3, intersection);
          } else if (operator == RelationalOperator.LESS_EQUAL) {
            relations.addLessEqual(num1, num3, intersection);
          }
          assumptions.realRelationsMap.put(key, relations);
          return true;
        }
      }
      if (intersection && !(arg1.isNumericFunction(false) && arg3.isNumericFunction(false))) {
        // a > b > c is a > b and b > c, and with them a > c
        IExpr head = relationalAST.head();
        boolean first = addRelationalAssumption(F.binaryAST2(head, arg1, arg2), true,
            assumptions, operator);
        boolean second = addRelationalAssumption(F.binaryAST2(head, arg2, arg3), true,
            assumptions, operator);
        boolean third = addRelationalAssumption(F.binaryAST2(head, arg1, arg3), true,
            assumptions, operator);
        return first || second || third;
      }
      return false;
    }

    // arg1 > arg2
    IExpr num = null;
    if (relationalAST.arg2().isNumericFunction(false)) {
      num = relationalAST.arg2();
    }
    if (num != null) {
      IExpr key = relationalAST.arg1();
      RealRelations relations = assumptions.realRelationsMap.get(key);
      if (relations == null) {
        relations = new RealRelations();
      } else {
        // check for contradictory assumptions
      }
      operator.applyDirect(relations, num, intersection);
      assumptions.realRelationsMap.put(key, relations);
      return true;
    }

    num = null;
    if (relationalAST.arg1().isNumericFunction(false)) {
      num = relationalAST.arg1();
    }
    if (num != null) {
      IExpr key = relationalAST.arg2();
      RealRelations relations = assumptions.realRelationsMap.get(key);
      if (relations == null) {
        relations = new RealRelations();
      } else {
        // check for contradictory assumptions
      }
      operator.applySwapped(relations, num, intersection);
      assumptions.realRelationsMap.put(key, relations);
      return true;
    }

    // Neither side is a number, so there is no symbol the relation could be attached to.
    // Normalize the relation to its difference instead: a>b is recorded as a-b>0.
    IExpr difference = engine.evaluate(F.Subtract(relationalAST.arg1(), relationalAST.arg2()));
    if (difference.isNumericFunction(false) || difference.isZero()) {
      return false;
    }
    // Record the negated difference too, so that a>b and b<a both answer a lookup of a-b
    addDifference(difference, F.C0, operator, true, intersection, assumptions);
    addDifference(engine.evaluate(F.Negate(difference)), F.C0, operator, false, intersection,
        assumptions);
    return true;
  }

  /**
   * Record a relation of the <code>key</code> expression against <code>num</code>.
   *
   * @param key the expression the relation is attached to
   * @param num the bound
   * @param operator the relational operator
   * @param direct if <code>true</code> apply the operator as is, if <code>false</code> apply the
   *        mirrored operator, i.e. record <code>num operator key</code>
   * @param intersection if <code>true</code> intersect with the existing interval set, otherwise
   *        build the union
   * @param assumptions
   */
  private static void addDifference(IExpr key, IExpr num, RelationalOperator operator,
      boolean direct, boolean intersection, Assumptions assumptions) {
    RealRelations relations = assumptions.realRelationsMap.get(key);
    if (relations == null) {
      relations = new RealRelations();
    }
    if (direct) {
      operator.applyDirect(relations, num, intersection);
    } else {
      operator.applySwapped(relations, num, intersection);
    }
    assumptions.realRelationsMap.put(key, relations);
  }

  /**
   * An unequal <code>key != c</code> of a branch of the <code>Or</code> expression is a fact, if
   * every branch implies it. For example <code>x != 0 || x &gt; 1</code> implies
   * <code>x != 0</code>.
   */
  private static void addUnequalsOfOr(IAST or, Assumptions assumptions) {
    Assumptions[] branches = new Assumptions[or.argSize()];
    for (int i = 1; i < or.size(); i++) {
      if (!or.get(i).isAST()) {
        return;
      }
      Assumptions branch = new Assumptions();
      if (branch.addAssumption(or.get(i)) == null) {
        return;
      }
      branches[i - 1] = branch;
    }
    for (Assumptions branch : branches) {
      for (Map.Entry<IExpr, ComplexRelations> entry : branch.complexRelationsMap.entrySet()) {
        for (INumber value : entry.getValue().getUnequals()) {
          boolean implied = true;
          for (Assumptions other : branches) {
            if (!other.isUnequal(entry.getKey(), value)) {
              implied = false;
              break;
            }
          }
          if (implied) {
            ComplexRelations relations = assumptions.complexRelationsMap.get(entry.getKey());
            if (relations == null) {
              relations = new ComplexRelations();
            }
            relations.addUnequals(value);
            assumptions.complexRelationsMap.put(entry.getKey(), relations);
          }
        }
      }
    }
  }

  /**
   * Add the assumption <code>arg1 != arg2</code>.
   *
   * @param intersection <code>false</code> if the assumption is part of an <code>Or</code>
   *        expression; an unequal isn't a fact in this case and is ignored here, see
   *        {@link #addUnequalsOfOr(IAST, Assumptions)}
   * @return always <code>true</code>, an unsupported unequal only weakens the assumptions
   */
  private static boolean addUnequal(IAST equalsAST, boolean intersection,
      Assumptions assumptions) {
    if (!intersection) {
      return true;
    }
    // 2*x!=4 is recorded for the key x
    IExpr tidy = SolveUtils.tidyRelation(equalsAST);
    if (tidy.isAST(S.Unequal, 3)) {
      equalsAST = (IAST) tidy;
    }
    // arg1 != arg2
    IExpr key;
    INumber num;
    if (equalsAST.arg2().isNumber()) {
      num = (INumber) equalsAST.arg2();
      key = equalsAST.arg1();
    } else if (equalsAST.arg1().isNumber()) {
      num = (INumber) equalsAST.arg1();
      key = equalsAST.arg2();
    } else {
      // arg1 - arg2 != 0
      key = EvalEngine.get().evaluate(F.Subtract(equalsAST.arg1(), equalsAST.arg2()));
      if (key.isNumber()) {
        return true;
      }
      num = F.C0;
    }
    ComplexRelations relations = assumptions.complexRelationsMap.get(key);
    if (relations == null) {
      relations = new ComplexRelations();
    }
    relations.addUnequals(num);
    assumptions.complexRelationsMap.put(key, relations);
    return true;
  }

  @Override
  public IAssumptions copy() {
    Assumptions assumptions = new Assumptions();
    assumptions.distributionsMap = new HashMap<>(distributionsMap);
    assumptions.elementsMap = new HashMap<>(elementsMap);

    assumptions.realRelationsMap = new HashMap<>();
    for (Map.Entry<IExpr, RealRelations> entry : realRelationsMap.entrySet()) {
      assumptions.realRelationsMap.put(entry.getKey(), entry.getValue().copy());
    }

    assumptions.complexRelationsMap = new HashMap<>();
    for (Map.Entry<IExpr, ComplexRelations> entry : complexRelationsMap.entrySet()) {
      assumptions.complexRelationsMap.put(entry.getKey(), entry.getValue().copy());
    }
    return assumptions;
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
    if (expr.isAST()) {
      // Refine() and Assuming() hold their arguments, so the assumption can still be unevaluated
      // here. Evaluate it first, so that the recorded keys and interval bounds are in the same
      // canonical form as the expressions they are compared against later on. Without this the
      // bound of -Pi/2 < Re(x) < Pi/2 would be recorded as the unevaluated (-1)*1/2*Pi and no
      // lookup with the canonical -Pi/2 would match it.
      IExpr evaled = engine.evaluate(expr);
      if (evaled.isAST()) {
        expr = evaled;
      }
      Assumptions assumptions = new Assumptions();
      // assumptions.$assumptions = expr;
      if (expr.isAnd() || expr.isSameHeadSizeGE(S.List, 2)) {
        Assumptions.addList((IAST) expr, true, assumptions);
      } else if (expr.isAST()) {
        assumptions.addAssumption(expr);
      }
      if (assumptions.isContradictory()) {
        Errors.printMessage(S.$Assumptions, "cas", F.List(expr));
        return null;
      }
      return assumptions;
    }
    return null;
  }

  /** Map for storing the domain of an expression */
  private HashMap<IExpr, ISymbol> elementsMap = new HashMap<IExpr, ISymbol>();

  private HashMap<IExpr, IAST> distributionsMap = new HashMap<IExpr, IAST>();

  private Map<IExpr, IAST> tensorsMap = new HashMap<IExpr, IAST>();

  private HashMap<IExpr, RealRelations> realRelationsMap = new HashMap<IExpr, RealRelations>();

  private HashMap<IExpr, ComplexRelations> complexRelationsMap =
      new HashMap<IExpr, ComplexRelations>();

  private Assumptions() {}

  @Override
  public IAssumptions addAssumption(IExpr expr) {
    if (expr.isAST()) {
      try {
        IAST ast = (IAST) expr;
        if (ast.isAST(S.Element, 3)) {
          if (addElement(ast, this)) {
            return this;
          }
        } else if (ast.isAST(S.Greater, 3, 4)) {
          if (addGreater(ast, true, this)) {
            return this;
          }
        } else if (ast.isAST(S.GreaterEqual, 3, 4)) {
          if (addGreaterEqual(ast, true, this)) {
            return this;
          }
        } else if (ast.isAST(S.Less, 3, 4)) {
          if (addLess(ast, true, this)) {
            return this;
          }
        } else if (ast.isAST(S.LessEqual, 3, 4)) {
          if (addLessEqual(ast, true, this)) {
            return this;
          }
        } else if (ast.isEqual()) {
          if (addEqual(ast, true, this)) {
            return this;
          }
        } else if (ast.isAST(S.Unequal, 3)) {
          if (addUnequal(ast, true, this)) {
            return this;
          }
        } else if (ast.isAST(S.Inequality)) {
          if (addInequality(ast, true, this)) {
            return this;
          }
        } else if (ast.isSameHeadSizeGE(S.And, 2) || ast.isSameHeadSizeGE(S.List, 2)) {
          return addList(ast, true, this);
        } else if (ast.isSameHeadSizeGE(S.Or, 2)) {
          return addList(ast, false, this);
        } else if (ast.isAST(S.Distributed, 3)) {
          if (addDistribution(ast, this)) {
            return this;
          }
        }
      } finally {
        EvalEngine.incEpoch();
      }
    }
    return this;
  }

  private boolean checkDomainProperty(IExpr expr, IExpr number,
      java.util.function.BiFunction<IAST, IExpr, IAST> intervalFunction) {
    RealRelations relations = realRelationsMap.get(expr);
    if (relations != null) {
      IAST interval = relations.getInterval();
      IAST newInterval =
          IntervalDataSym.intersection(interval, intervalFunction.apply(interval, number));
      if (interval.equals(newInterval)) {
        return true;
      }
    }
    return false;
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
    RealRelations relations = realRelationsMap.get(expr);
    if (relations != null) {
      return relations.getInterval();
    }
    return F.NIL;
  }

  @Override
  public IAST relationalKeys() {
    IASTAppendable result = F.ListAlloc(realRelationsMap.size());
    for (IExpr key : realRelationsMap.keySet()) {
      result.append(key);
    }
    return result;
  }

  @Override
  public IAST domainElements(ISymbol domain) {
    IASTAppendable result = F.ListAlloc(elementsMap.size());
    for (Map.Entry<IExpr, ISymbol> entry : elementsMap.entrySet()) {
      if (domain.equals(entry.getValue())) {
        result.append(entry.getKey());
      }
    }
    return result;
  }

  @Override
  public IAST pointValues() {
    IASTAppendable result = F.ListAlloc(realRelationsMap.size());
    for (Map.Entry<IExpr, RealRelations> entry : realRelationsMap.entrySet()) {
      if (entry.getKey().isVariable()) {
        IExpr point = IntervalDataSym.toSinglePoint(entry.getValue().getInterval());
        if (point.isPresent()) {
          result.append(F.Rule(entry.getKey(), point));
        }
      }
    }
    return result;
  }

  @Override
  public IAST zeroPolynomials() {
    IASTAppendable result = F.ListAlloc(realRelationsMap.size());
    for (Map.Entry<IExpr, RealRelations> entry : realRelationsMap.entrySet()) {
      IExpr point = IntervalDataSym.toSinglePoint(entry.getValue().getInterval());
      if (point.isPresent()) {
        // key == point, so key-point is forced to vanish
        result.append(point.isZero() ? entry.getKey() : F.Subtract(entry.getKey(), point));
      }
    }
    return result;
  }

  @Override
  public boolean isAlgebraic(IExpr expr) {
    return isDomain(expr, S.Algebraics);
  }

  @Override
  public boolean isBoolean(IExpr expr) {
    return isDomain(expr, S.Booleans);
  }

  @Override
  public boolean isComplex(IExpr expr) {
    return isDomain(expr, S.Complexes);
  }

  @Override
  public boolean isContradictory() {
    if (realRelationsMap.isEmpty()) {
      return false;
    }
    for (Map.Entry<IExpr, RealRelations> entry : realRelationsMap.entrySet()) {
      IAST interval = entry.getValue().getInterval();
      if (IntervalDataSym.isEmptySet(interval)) {
        return true;
      }
    }
    return false;
  }

  @Override
  public boolean hasRelations() {
    return !complexRelationsMap.isEmpty() || !realRelationsMap.isEmpty();
  }

  private final boolean isDomain(IExpr expr, ISymbol domain) {
    ISymbol mappedDomain = elementsMap.get(expr);
    return mappedDomain != null && mappedDomain.equals(domain);
  }

  @Override
  public boolean isEqual(IExpr expr, IExpr number) {
    return checkDomainProperty(expr, number, (i, n) -> IntervalDataSym.close(n, n));
  }

  @Override
  public boolean isGreaterEqual(IExpr expr, IExpr number) {
    return checkDomainProperty(expr, number, (i, n) -> IntervalDataSym.rOpen(n, F.CInfinity))
        || (number.isZero() && monomialSign(expr) > 0);
  }

  @Override
  public boolean isGreaterThan(IExpr expr, IExpr number) {
    return checkDomainProperty(expr, number, (i, n) -> IntervalDataSym.open(n, F.CInfinity))
        || (number.isZero() && monomialSign(expr) > 0);
  }

  /** A monomial key of {@link #realRelationsMap}: the key, its exponents and its sign. */
  private static final class MonomialKey {
    final IExpr key;
    final java.util.Map<IExpr, Integer> exponents;
    final int sign;

    MonomialKey(IExpr key, java.util.Map<IExpr, Integer> exponents, int sign) {
      this.key = key;
      this.exponents = exponents;
      this.sign = sign;
    }
  }

  /** The monomial keys of {@link #realRelationsMap}, built for {@link #monomialKeysSize} keys. */
  private transient java.util.List<MonomialKey> monomialKeys = null;

  private transient int monomialKeysSize = -1;

  /**
   * The monomial keys of the relations, decomposed once: keys are only added, so the number of
   * keys tells whether the list is current.
   */
  private java.util.List<MonomialKey> monomialKeys() {
    if (monomialKeys == null || monomialKeysSize != realRelationsMap.size()) {
      java.util.List<MonomialKey> keys = new ArrayList<MonomialKey>();
      for (IExpr key : realRelationsMap.keySet()) {
        if (key.isAtom()) {
          continue;
        }
        java.util.Map<IExpr, Integer> keyExponents = new HashMap<IExpr, Integer>();
        int[] keySign = {1};
        if (monomial(key, 1, keyExponents, keySign) && !keyExponents.isEmpty()) {
          keys.add(new MonomialKey(key, keyExponents, keySign[0]));
        }
      }
      monomialKeys = keys;
      monomialKeysSize = realRelationsMap.size();
    }
    return monomialKeys;
  }

  /**
   * The sign of the monomial <code>expr</code> from the assumed sign of a monomial in the same
   * symbols whose exponents differ by even numbers: <code>b/a == a*b/a^2</code> is positive with
   * <code>a*b &gt; 0</code> and a real <code>a</code>. The symbols have to be the same, so that no
   * factor of <code>expr</code> can be 0. The ones whose square is a factor of the quotient have to
   * be real: the symbols of an inequality are, unless they are assumed complex, where
   * <code>a == I, b == -I</code> has <code>a*b == 1</code> and <code>b/a == -1</code>.
   *
   * @return <code>1</code>, <code>-1</code> or <code>0</code> if the sign isn't decided this way
   */
  private int monomialSign(IExpr expr) {
    if (expr.isAtom() || realRelationsMap.isEmpty()) {
      return 0;
    }
    java.util.Map<IExpr, Integer> exponents = new HashMap<IExpr, Integer>();
    int[] sign = {1};
    if (!monomial(expr, 1, exponents, sign)) {
      return 0;
    }
    for (MonomialKey monomialKey : monomialKeys()) {
      final IExpr key = monomialKey.key;
      final java.util.Map<IExpr, Integer> keyExponents = monomialKey.exponents;
      final int[] keySign = {monomialKey.sign};
      if (!keyExponents.keySet().equals(exponents.keySet())) {
        continue;
      }
      boolean evenDifferences = true;
      for (Map.Entry<IExpr, Integer> e : exponents.entrySet()) {
        int difference = e.getValue() - keyExponents.get(e.getKey());
        if ((difference & 1) != 0 || (difference != 0 && isComplexSymbol(e.getKey()))) {
          evenDifferences = false;
          break;
        }
      }
      if (!evenDifferences) {
        continue;
      }
      if (checkDomainProperty(key, F.C0, (i, n) -> IntervalDataSym.open(n, F.CInfinity))) {
        return sign[0] * keySign[0];
      }
      if (checkDomainProperty(key, F.C0, (i, n) -> IntervalDataSym.open(F.CNInfinity, n))) {
        return -sign[0] * keySign[0];
      }
    }
    return 0;
  }

  /** Whether the symbol is assumed complex and not known to be real. */
  private boolean isComplexSymbol(IExpr symbol) {
    return isDomain(symbol, S.Complexes) && !isReal(symbol);
  }

  /**
   * Collect the integer exponents of the symbols of the product <code>x^power</code> and the sign
   * of its number factor.
   *
   * @return <code>false</code> if <code>x</code> isn't a product of powers of symbols and a
   *         nonzero rational number
   */
  private static boolean monomial(IExpr x, int power, java.util.Map<IExpr, Integer> exponents,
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
    return isDomain(expr, S.Integers);
  }

  @Override
  public boolean isLessEqual(IExpr expr, IExpr number) {
    return checkDomainProperty(expr, number, (i, n) -> IntervalDataSym.lOpen(F.CNInfinity, n))
        || (number.isZero() && monomialSign(expr) < 0);
  }

  @Override
  public boolean isLessThan(IExpr expr, IExpr number) {
    return checkDomainProperty(expr, number, (i, n) -> IntervalDataSym.open(F.CNInfinity, n))
        || (number.isZero() && monomialSign(expr) < 0);
  }

  @Override
  public boolean isNegative(IExpr expr) {
    return isLessThan(expr, F.C0);
  }

  @Override
  public boolean isNegativeRational(IExpr expr) {
    return isDomain(expr, S.NegativeRationals);
  }

  @Override
  public boolean isNegativeReal(IExpr expr) {
    return isDomain(expr, S.NegativeReals);
  }

  @Override
  public IExpr substituteValues(IAST function) {
    IExpr substituted = function.replaceAll(x -> {
      RealRelations relations = realRelationsMap.get(x);
      if (relations != null) {
        return relations.getInterval();
      }
      return F.NIL;
    });
    if (substituted.isNumericFunction(true)) {
      // a function with a pole inside of the interval has no enclosure; that is not worth a
      // message to the user
      return EvalEngine.get().evalQuiet(substituted);
    }
    return F.NIL;
  }

  @Override
  public boolean isNonNegative(IExpr expr) {
    return isGreaterEqual(expr, F.C0);
  }

  @Override
  public boolean isNonNegativeRational(IExpr expr) {
    return isDomain(expr, S.NonNegativeRationals);
  }

  @Override
  public boolean isNonNegativeReal(IExpr expr) {
    return isDomain(expr, S.NonNegativeReals);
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
    return isDomain(expr, S.PositiveRationals);
  }

  @Override
  public boolean isPositiveReal(IExpr expr) {
    return isDomain(expr, S.PositiveReals);
  }

  @Override
  public boolean isPrime(IExpr expr) {
    return isDomain(expr, S.Primes);
  }

  @Override
  public boolean isRational(IExpr expr) {
    return isDomain(expr, S.Rationals);
  }

  @Override
  public boolean isReal(IExpr expr) {
    RealRelations relations = realRelationsMap.get(expr);
    if (relations != null) {// && relation.isLessOrGreaterRelation()) {
      return true;
    }
    if (isDomain(expr, S.Reals)) {
      return true;
    }
    return isDomain(expr, S.Complexes) && isEqual(F.Im(expr), F.C0);
  }

  @Override
  public boolean isUnequal(IExpr expr, INumber number) {
    ComplexRelations complexRelations = complexRelationsMap.get(expr);
    if (complexRelations != null) {
      ArrayList<INumber> unequals = complexRelations.getUnequals();
      if (unequals.contains(number)) {
        return true;
      }
    }
    if (number.isReal()) {
      RealRelations relations = realRelationsMap.get(expr);
      if (relations != null) {
        IAST interval = relations.getInterval();
        if (interval.isPresent() && !IntervalDataSym.isMember(interval, (IReal) number)) {
          return true;
        }
      }
    }
    return false;
  }

  @Override
  public int[] reduceRange(IExpr x, final int[] xRange) {
    IExpr temp = elementsMap.get(x);
    if (temp != null) {
      return null;
    }
    temp = distributionsMap.get(x);
    if (temp != null) {
      return null;
    }
    RealRelations rr = realRelationsMap.get(x);
    if (rr != null) {
      IntArrayList iList = new IntArrayList();
      IAST intInterval = rr.getInterval();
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
