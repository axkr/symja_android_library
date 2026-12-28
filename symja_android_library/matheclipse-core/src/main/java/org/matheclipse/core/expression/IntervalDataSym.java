package org.matheclipse.core.expression;

import java.util.Comparator;
import java.util.Map;
import java.util.function.BiPredicate;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ReduceVariableIntervalSet;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ArgumentTypeStopException;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <p>
 * Interval sets will be represented by objects with head {@link S#IntervalData} wrapped around a
 * sequence of quadruples of the form, e.g., <code>{a,Less,LessEqual,b}</code> representing the half
 * open interval <code>(a,b]</code>. The empty interval set is represented by
 * <code>IntervalData()</code>.
 * 
 * <p>
 * See:
 * <ul>
 * <li><a href=
 * "https://mathematica.stackexchange.com/questions/162486/operating-with-real-intervals/162505#162505">162486/operating-with-real-intervals/162505#162505</a>
 * <li><a href= "https://en.wikipedia.org/wiki/Interval_%28mathematics%29">Wikipedia: Interval
 * mathematics</a>
 *
 */
public class IntervalDataSym {
  /**
   * The evaluation flag for normalized intervals. Normalized intervals are sorted and overlapping
   * intervals are merged.
   */
  private static final Flag INTERVAL_DATA_NORMALIZED = Flag.BUILT_IN_EVALED;

  /**
   * IExprProcessor interface method boolean process (IExpr min, IExpr max, IASTAppendable result,
   * int index), return true or false;
   */
  @FunctionalInterface
  private static interface IExprProcessor {
    /**
     * Append the transformed interval part <code>[min, max]</code> to the result.
     *
     * @param min minimum limit of a single interval part
     * @param lessMin the left inequality symbol of the minimum limit
     * @param lessMax the right inequality symbol of the maximum limit
     * @param max maximum limit of a single interval part
     * @param result the resulting list of interval parts
     * @param index
     * @return <code>true</code> if a new interval could be appended to result; <code>false</code>
     *         otherwise.
     */
    boolean apply(IExpr min, IBuiltInSymbol lessMin, IBuiltInSymbol lessMax, IExpr max,
        IASTAppendable result, int index);
  }

  private static final Comparator<IExpr> INTERVAL_COMPARATOR = new Comparator<IExpr>() {
    @Override
    public int compare(IExpr o1, IExpr o2) {
      IAST list1 = (IAST) o1;
      IAST list2 = (IAST) o2;
      if (list1.arg1().equals(list2.arg1())) {
        if (!list1.arg2().equals(list2.arg2())) {
          // a closed lower end comes first: the interval may touch the one before it
          return list1.arg2().equals(S.LessEqual) ? -1 : 1;
        }
        if (list1.arg4().equals(list2.arg4())) {
          return list1.arg3().compareTo(list2.arg3());
        }
        IExpr gt1 = list1.arg4().greater(list2.arg4());
        return gt1.isTrue() ? 1 : gt1.isFalse() ? -1 : list1.arg4().compareTo(list2.arg4());
      }
      IExpr gt2 = list1.arg1().greater(list2.arg1());
      return gt2.isTrue() ? 1 : gt2.isFalse() ? -1 : list1.arg1().compareTo(list2.arg1());
    }
  };

  public static IExpr arccos(final IAST ast) {
    return onUnitInterval(ast, S.ArcCos);
  }

  /**
   * Map the intervals inside <code>[-1, 1]</code> by the end points; a decreasing
   * <code>function</code> gets its end points swapped when the result is normalized.
   */
  private static IExpr onUnitInterval(final IAST ast, IBuiltInSymbol function) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.CN1) && engine.evalLessEqual(max, F.C1)) {
        result.append(index, F.List(F.unaryAST1(function, min), lessMin, lessMax,
            F.unaryAST1(function, max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arccosh(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.C1) && engine.evalLessEqual(max, F.CInfinity)) {
        result.append(index, F.List(F.ArcCosh(min), lessMin, lessMax, F.ArcCosh(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arccot(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        result.append(F.List(F.ArcCot(min), lessMin, lessMax, F.ArcCot(max)));
        return true;
      }
      return false;
    }, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        // -Pi/2 is only the limit at 0 from the left, Pi/2 is the value at 0
        result.append(F.List(F.CNPiHalf, S.Less, lessMin, F.ArcCot(min)));
        if (!max.isZero() || lessMax == S.LessEqual) {
          result.append(F.List(F.ArcCot(max), lessMax, S.LessEqual, F.CPiHalf));
        }
        return true;
      }
      return false;
    }, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
        result.append(F.List(F.ArcCot(min), lessMin, lessMax, F.ArcCot(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arcsin(final IAST ast) {
    return onUnitInterval(ast, S.ArcSin);
  }

  public static IExpr arcsinh(final IAST ast) {
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.List(F.ArcSinh(min), lessMin, lessMax, F.ArcSinh(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arctan(final IAST ast) {
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.List(F.ArcTan(min), lessMin, lessMax, F.ArcTan(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arctanh(final IAST ast) {
    return onUnitInterval(ast, S.ArcTanh);
  }

  /**
   * <code>EllipticE(m)</code> is real and decreasing for <code>m &lt;= 1</code>: the end points
   * change places, and their open/closed markers with them.
   */
  public static IExpr ellipticE(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult() && engine.evalLessEqual(max, F.C1)) {
        result.append(index, F.List(F.EllipticE(max), lessMax, lessMin, F.EllipticE(min)));
        return true;
      }
      return false;
    });
  }

  /**
   * <code>EllipticK(m)</code> is real and increasing for <code>m &lt; 1</code>; an interval which
   * reaches the pole at <code>1</code> is not mapped.
   */
  public static IExpr ellipticK(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult() && engine.evalLess(max, F.C1)) {
        result.append(index, F.List(F.EllipticK(min), lessMin, lessMax, F.EllipticK(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr asRelational(IAST expr, IExpr x) {
    if (expr.isIntervalData()) {
      IAST interval = expr;
      if (interval.size() == 1) {
        return S.False;
      }
      // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
      IASTAppendable result = F.ast(S.Or, interval.argSize());
      for (int i = 1; i < interval.size(); i++) {
        IAST list1 = (IAST) interval.get(i);
        if (!list1.isList4()) {
          return F.NIL;
        }
        IExpr min = list1.arg1();
        IBuiltInSymbol minLess = (IBuiltInSymbol) list1.arg2();
        IBuiltInSymbol maxLess = (IBuiltInSymbol) list1.arg3();
        IExpr max = list1.arg4();
        if (min.isNegativeInfinity()) {
        // CPD-ON
          if (max.isInfinity()) {
            return S.True;
          }
          result.append(F.binaryAST2(maxLess, x, max));
          continue;
        }
        if (max.isInfinity()) {
          // let's write the variable on the left-hand-side for normalization
          result.append(F.binaryAST2(minLess == S.Less ? S.Greater : S.GreaterEqual, x, min));
          continue;
        }
        // Both bounds finite: emit a ternary chained inequality
        // min <(=) x <(=) max so the printed form matches the
        // "a<=x<=b" / "a<x<b" / "Inequality(...)" style used by IntervalSym.
        if (minLess == maxLess) {
          // homogeneous chain: Less(min, x, max) or LessEqual(min, x, max)
          result.append(F.ternaryAST3(minLess, min, x, max));
        } else {
          // mixed open/closed boundary: use Inequality(min, op1, x, op2, max)
          result.append(F.Inequality(min, minLess, x, maxLess, max));
        }
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Return an interval including each boundary.
   * 
   * @param lhs left boundary
   * @param rhs right boundary
   * @return <code>IntervalData({lhs, LessEqual, LessEqual, rhs}))</code>
   */
  public static IAST close(final IExpr lhs, final IExpr rhs) {
    return F.IntervalData(//
        F.List(lhs, //
            S.LessEqual, //
            S.LessEqual, //
            rhs));
  }

  public static IAST cos(final IAST ast) {
    return sinOrCos(ast, false);
  }

  // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
  public static IAST cosh(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          result.append(F.List(F.Cosh(min), lessMin, lessMax, F.Cosh(max)));
          // CPD-ON
        } else if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          IAST list4 = maximum(F.Cosh(min), lessMin, F.Cosh(max), lessMax, engine);
          if (list4.isNIL()) {
            return false;
          }
          // 1 is the value at 0
          result.append(F.List(F.C1, max.isZero() ? lessMax : S.LessEqual, list4.arg2(),
              list4.arg1()));
        } else if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
          result.append(F.List(F.Cosh(min), lessMin, lessMax, F.Cosh(max)));
        } else {
          // undecided on which side of 0 the bounds are
          return false;
        }
        return true;
      }
      return false;
    });
  }

  public static IAST cot(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      IAST difference = F.Subtract(max, min);
      if (engine.evalGreaterEqual(difference, S.Pi)) {
        result.append(F.List(F.CNInfinity, S.Less, S.Less, F.CInfinity));
      } else if (engine.evaluate(F.Cot(min)).isComplexInfinity()) {
        if (!engine.evalGreater(difference, F.C0)) {
          return false;
        }
        // decreasing from the pole at the lower bound
        result.append(F.List(F.Cot(max), lessMax, S.Less, F.CInfinity));
      } else if (engine.evaluate(F.Cot(max)).isComplexInfinity()) {
        // decreasing to the pole at the upper bound
        result.append(F.List(F.CNInfinity, S.Less, lessMin, F.Cot(min)));
      } else {
        double dMin = engine.evalDouble(F.Cot(min));
        double dMax = engine.evalDouble(F.Cot(max));
        if (engine.evalLessEqual(difference, F.CPiHalf)) {
          // difference <= 1/2*Pi
          if (dMin < 0) {
            if (dMax >= 0) {
              result.append(F.List(F.CNInfinity, S.Less, lessMin, F.Cot(min)));
              result.append(F.List(F.Cot(max), lessMax, S.Less, F.CInfinity));
            } else {
              result.append(F.List(F.Cot(max), lessMax, lessMin, F.Cot(min)));
            }
          } else {
            result.append(F.List(F.Cot(min), lessMin, lessMax, F.Cot(max)));
          }
        } else { // difference between {Pi/2, Pi}
          if (dMin >= 0) {
            if (dMax < 0) {
              // less than Pi apart, so there is no pole in between
              result.append(F.List(F.Cot(max), lessMax, lessMin, F.Cot(min)));
            // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
            } else {
              if (dMin < dMax) {
                result.append(F.List(F.CNInfinity, S.Less, lessMin, F.Cot(min)));
                result.append(F.List(F.Cot(max), lessMax, S.Less, F.CInfinity));
              } else {
                result.append(F.CRealsRange);
              }
            }
          } else {
          // CPD-ON
            if (dMax < 0) {
              if (dMin < dMax) {
                result.append(F.List(F.Cot(max), lessMax, S.Less, F.CInfinity));
                result.append(F.List(F.CNInfinity, S.Less, lessMin, F.Cot(min)));
              } else {
                result.append(F.List(F.CNInfinity, S.Less, S.Less, F.CInfinity));
              }
            // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
            } else {
              // dMin < 0 <= dMax: the interval crosses a single pole (Cot is decreasing, so the
              // value can only "increase" across a pole). The image splits into two rays with the
              // gap (Cot(min), Cot(max)); it only fills the whole line when Cot(min) >= Cot(max).
              if (dMin < dMax) {
                result.append(F.List(F.CNInfinity, S.Less, lessMin, F.Cot(min)));
                result.append(F.List(F.Cot(max), lessMax, S.Less, F.CInfinity));
              } else {
                result.append(F.CRealsRange);
                // CPD-ON
              }
            }
          }
        }
      }
      return true;
    });
  }

  public static IAST coth(final IAST ast) {
    return decreasingWithPoleAtZero(ast, S.Coth);
  }

  /**
   * Map the intervals by a <code>function</code> like <code>Coth</code> or <code>Csch</code>,
   * which is decreasing on <code>(-Infinity, 0)</code> and on <code>(0, Infinity)</code>, tends to
   * <code>-Infinity</code> at <code>0-</code> and to <code>+Infinity</code> at <code>0+</code>.
   */
  private static IAST decreasingWithPoleAtZero(final IAST ast, IBuiltInSymbol function) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        // decreasing on (0, Infinity), so the bounds (and their open/closed flags) swap.
        // The value at 0+ tends to +Infinity, which is always an open (Less) bound.
        if (min.isZero()) {
          result.append(F.List(F.unaryAST1(function, max), lessMax, S.Less, F.CInfinity));
        } else {
          result.append(F.List(F.unaryAST1(function, max), lessMax, lessMin,
              F.unaryAST1(function, min)));
        }
        return true;
      }
      return false;
    }, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        result.append(F.List(F.CNInfinity, S.Less, lessMin, F.unaryAST1(function, min)));
        if (!max.isZero()) {
          // an end at 0 only adds the limit -Infinity from the left
          result.append(F.List(F.unaryAST1(function, max), lessMax, S.Less, F.CInfinity));
        }
        return true;
      }
      return false;
    }, (min, lessMin, lessMax, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
        // decreasing on (-Infinity, 0) as well: bounds swap
        result.append(F.List(F.unaryAST1(function, max), lessMax, lessMin,
            F.unaryAST1(function, min)));
        return true;
      }
      return false;
    });
  }

  public static IAST csc(final IAST ast) {
    IAST interval = sin(ast);
    if (interval.isPresent()) {
      return inverse(interval);
    }
    return F.NIL;
  }

  public static IAST csch(final IAST ast) {
    return decreasingWithPoleAtZero(ast, S.Csch);
  }

  /**
   * The empty interval set is represented by <code>IntervalData()</code>.
   * 
   * @return
   */
  public static IAST emptySet() {
    return F.IntervalData();
  }

  public static IAST intersection(final IAST interval1, final IAST interval2) {
    return intersection(interval1, interval2, EvalEngine.get());
  }

  /**
   * Returns the intersection of two intervals.
   * 
   * @param interval1 the first interval
   * @param interval2 the second interval
   * @param engine the evaluation engine
   * @return the intersection of the two intervals
   */
  public static IAST intersection(final IAST interval1, final IAST interval2, EvalEngine engine) {
    return intersection(interval1, interval2, engine, false);
  }

  /**
   * Returns the intersection of two intervals.
   *
   * @param interval1 the first interval
   * @param interval2 the second interval
   * @param engine the evaluation engine
   * @param strict if <code>true</code> return {@link F#NIL} if two bounds can't be compared, e.g.
   *        the lower bounds <code>a</code> and <code>b</code> of <code>x&gt;a</code> and
   *        <code>x&gt;b</code>. Otherwise the bound of <code>interval1</code> is kept, which may give
   *        a too wide interval.
   * @return the intersection of the two intervals, or {@link F#NIL} in strict mode
   */
  public static IAST intersection(final IAST interval1, final IAST interval2, EvalEngine engine,
      boolean strict) {
    IASTAppendable result = F.IntervalDataAlloc(interval1.argSize() + interval2.argSize());
    for (int i = 1; i < interval1.size(); i++) {
      IAST list1 = (IAST) interval1.get(i);
      for (int j = 1; j < interval2.size(); j++) {
        IExpr min1 = list1.arg1();
        IBuiltInSymbol left1 = (IBuiltInSymbol) list1.arg2();
        IBuiltInSymbol right1 = (IBuiltInSymbol) list1.arg3();
        IExpr max1 = list1.arg4();

        IAST list2 = (IAST) interval2.get(j);
        IExpr min2 = list2.arg1();
        IBuiltInSymbol left2 = (IBuiltInSymbol) list2.arg2();
        IBuiltInSymbol right2 = (IBuiltInSymbol) list2.arg3();
        IExpr max2 = list2.arg4();
        if (S.Less.ofQ(engine, max1, min2) || S.Less.ofQ(engine, max2, min1)) {
          continue;
        }
        if (S.Equal.ofQ(engine, max1, min2)) {
          if (right1 == S.Less || left2 == S.Less) {
            continue;
          }
        }
        if (S.Equal.ofQ(engine, max2, min1)) {
          if (right2 == S.Less || left1 == S.Less) {
            continue;
          }
        }
        // Narrow to the more restrictive lower bound max(min1, min2). -Infinity is the smallest
        // possible bound and must be handled explicitly: for a symbolic min2 the comparator
        // LessEqual(-Infinity, min2) does not evaluate to True, so the numeric branch below would
        // wrongly keep -Infinity and return a too-wide interval.
        if (min1.isNegativeInfinity()) {
          min1 = min2;
          left1 = left2;
        } else if (!min2.isNegativeInfinity()) {
          if (S.LessEqual.ofQ(engine, min1, min2)) {
            if (S.Equal.ofQ(engine, min1, min2)) {
              if (left2 == S.Less) {
                min1 = min2;
                left1 = left2;
              }
            } else {
              min1 = min2;
              left1 = left2;
            }
          } else if (strict && !S.Greater.ofQ(engine, min1, min2)) {
            // max(min1, min2) is undecided
            return F.NIL;
          }
        }
        // Narrow to the more restrictive upper bound min(max1, max2). +Infinity is the largest
        // possible bound and is handled explicitly for the same reason.
        if (max1.isInfinity()) {
          max1 = max2;
          right1 = right2;
        } else if (!max2.isInfinity()) {
          if (S.GreaterEqual.ofQ(engine, max1, max2)) {
            if (S.Equal.ofQ(engine, max1, max2)) {
              if (right2 == S.Less) {
                max1 = max2;
                right1 = right2;
              }
            } else {
              max1 = max2;
              right1 = right2;
            }
          } else if (strict && !S.Less.ofQ(engine, max1, max2)) {
            // min(max1, max2) is undecided
            return F.NIL;
          }
        }
        result.append(F.List(min1, left1, right1, max1));
      }
    }
    return result;
  }

  /**
   * Compute the complement of <code>interval2</code> in <code>interval1</code>. *
   * <p>
   * See:
   * <a href= "https://en.wikipedia.org/wiki/Complement_(set_theory)#Relative_complement">Complement
   * (set theory) - Relative complement</a>
   * 
   * @param interval1
   * @param interval2
   * @param engine
   * @return the complement of <code>interval2</code> in <code>interval1</code> or {@link F#NIL}
   */
  public static @AllowNIL IAST intervalDataComplement(final IAST interval1, final IAST interval2,
      EvalEngine engine) {
    if (isEmptySet(interval1)) {
      return F.CEmptyIntervalData;
    }
    if (isEmptySet(interval2)) {
      return interval1;
    }
    // A \ B == A intersect (complement of B)
    IAST complementOf2 = complementOnReals(interval2, engine);
    if (complementOf2.isPresent()) {
      return intersection(interval1, complementOf2, engine);
    }
    return F.NIL;
  }

  /**
   * Compute the complement of an interval with respect to the real line.
   *
   * @param interval
   * @param engine
   * @return the complement of <code>interval</code> with respect to the real line or
   *         {@link F#NIL} if the bounds can't be ordered
   */
  private static @AllowNIL IAST complementOnReals(final IAST interval, EvalEngine engine) {
    IAST normalized = normalize(interval, engine);
    if (normalized.isNIL()) {
      normalized = interval;
    }
    if (isEmptySet(normalized)) {
      return reals();
    }

    IASTAppendable result = F.ast(S.IntervalData, normalized.size() + 1);
    IExpr current = F.CNInfinity;
    IBuiltInSymbol currentBoundary = S.Less;

    for (int i = 1; i < normalized.size(); i++) {
      IAST segment = (IAST) normalized.get(i);
      IExpr min2 = segment.arg1();
      IBuiltInSymbol minEnd2 = (IBuiltInSymbol) segment.arg2();
      IExpr max2 = segment.arg4();
      if (!min2.isNegativeInfinity() && !max2.isInfinity()
          && !S.LessEqual.ofQ(engine, min2, max2)) {
        // the parts on both sides of the segment can't be ordered
        return F.NIL;
      }

      if (current.isNegativeInfinity()) {
        // -Infinity is below every other bound, also below a symbolic one
        if (!min2.isNegativeInfinity()) {
          result.append(F.List(current, currentBoundary, toggle(min2, minEnd2), min2));
        }
      } else if (S.Less.ofQ(engine, current, min2)) {
        result.append(F.List(current, currentBoundary, toggle(min2, minEnd2), min2));
      } else if (S.Equal.ofQ(engine, current, min2)) {
        if (currentBoundary == S.LessEqual && minEnd2 == S.Less) {
          // between the open intervals (..., a) and (a, ...) only the point a is missing
          result.append(F.List(min2, S.LessEqual, S.LessEqual, min2));
        }
      } else {
        // undecided whether there is a gap
        return F.NIL;
      }

      current = max2;
      currentBoundary = toggle(current, (IBuiltInSymbol) segment.arg3());
    }

    if (!(current.isInfinity() || current.isNegativeInfinity())) {
      result.append(F.List(current, currentBoundary, S.Less, F.CInfinity));
    }

    if (result.size() == 1) {
      return F.CEmptyIntervalData;
    }
    return result;
  }

  /**
   * Test if every argument of <code>ast</code> is an <code>IntervalData</code> whose segments
   * <code>{min, _, _, max}</code> have real bounds.
   *
   * @param ast the function call with the intervals as arguments
   */
  public static boolean isRealIntervalDataArgs(final IAST ast) {
    for (int i = 1; i < ast.size(); i++) {
      if (!ast.get(i).isIntervalData()) {
        return false;
      }
      IAST interval = (IAST) ast.get(i);
      for (int j = 1; j < interval.size(); j++) {
        if (!interval.get(j).isList4()) {
          return false;
        }
        IAST list1 = (IAST) interval.get(j);
        if (!list1.arg1().isRealResult() || !list1.arg4().isRealResult()) {
          return false;
        }
      }
    }
    return true;
  }

  public static IAST intervalDataIntersection(final IAST ast, EvalEngine engine) {
    if (!isRealIntervalDataArgs(ast)) {
      return F.NIL;
    }
    IAST result = (IAST) ast.arg1();
    result = normalize(result, engine);
    if (result.isNIL()) {
      result = (IAST) ast.arg1();
    }
    for (int i = 2; i < ast.size(); i++) {
      IAST interval = (IAST) ast.get(i);
      IAST normalizedArg = normalize(interval, engine);
      if (normalizedArg.isNIL()) {
        normalizedArg = interval;
      }
      result = intersection(result, normalizedArg, engine);
      if (result.size() == 1) {
        return result;
      }
    }
    IAST normalized = normalize(result, engine);
    return normalized.orElse(result);
  }

  public static IAST intervalDataUnion(final IAST ast, EvalEngine engine) {
    if (!isRealIntervalDataArgs(ast)) {
      return F.NIL;
    }
    int calculatedResultSize = 2;
    for (int i = 1; i < ast.size(); i++) {
      calculatedResultSize += ast.get(i).argSize();
    }
    IASTAppendable result = F.IntervalDataAlloc(calculatedResultSize);
    for (int i = 1; i < ast.size(); i++) {
      IAST interval = (IAST) ast.get(i);
      for (int j = 1; j < interval.size(); j++) {
        result.append(interval.get(j));
      }
    }
    IAST normalized = normalize(result, engine);

    return normalized.orElse(result);
  }


  private static IAST intervalList(ApfloatNum arg) {
    Apfloat apfloat = arg.fApfloat;
    FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
    return F.List(F.num(h.nextDown(apfloat)), //
        S.LessEqual, //
        S.LessEqual, //
        F.num(h.nextUp(apfloat)));
  }

  public static IExpr intervalToOr(IAST andTemplate, IAST interval, IExpr variable) {
    IASTAppendable orAST = F.ast(S.Or, interval.argSize());
    for (int i = 1; i < interval.size(); i++) {
      IAST list = (IAST) interval.get(i);
      if (list.isEmptyList() || list.argSize() != 4) {
        return S.False;
      }
      IASTAppendable andArg = andTemplate.copyAppendable();
      if (list.arg1().isNegativeInfinity()) {
        if (list.arg4().isInfinity()) {
          //
        } else if (list.arg3() == S.Less) {
          andArg.append(F.Less(variable, list.arg4()));
        } else if (list.arg3() == S.LessEqual) {
          andArg.append(F.LessEqual(variable, list.arg4()));
        }
      } else if (list.arg4().isInfinity()) {
        if (list.arg2() == S.Less) {
          andArg.append(F.Greater(variable, list.arg1()));
        } else if (list.arg2() == S.LessEqual) {
          andArg.append(F.GreaterEqual(variable, list.arg1()));
        }
      } else {
        if (list.arg1().equals(list.arg4())//
            && list.arg2() == S.LessEqual//
            && list.arg3() == S.LessEqual) {
          andArg.append(F.Equal(variable, list.arg1()));
        } else {
          //
          // let's write the variable on the left-hand-side for normalization
          andArg.append(F.binaryAST2(list.arg2() == S.Less ? S.Greater : S.GreaterEqual, variable,
              list.arg1()));
          andArg.append(F.binaryAST2(list.arg3(), variable, list.arg4()));
        }
      }
      orAST.append(andArg);
    }
    return orAST;
  }

  public static IExpr intervalToOr(IAST interval, IExpr variable) {
    return intervalToOr(F.ast(S.And, 2), interval, variable);
  }

  /**
   * Compute <code>1 / interval(min,max)</code>.
   *
   * @param interval
   * @return
   */
  public static IAST inverse(final IAST interval) {
    IAST normalizedInterval = normalize(interval);
    if (normalizedInterval.isPresent()) {
      EvalEngine engine = EvalEngine.get();
      IASTAppendable result = F.IntervalDataAlloc(normalizedInterval.size());
      for (int i = 1; i < normalizedInterval.size(); i++) {
        IAST list = (IAST) normalizedInterval.get(i);
        // a bound like Sin(0) has to be recognized as 0
        final IExpr min = engine.evaluate(list.arg1());
        final IExpr lessMin = list.arg2();
        final IExpr lessMax = list.arg3();
        final IExpr max = engine.evaluate(list.arg4());
        if (min.isRealResult() && max.isRealResult()) {
          if (min.isNegativeResult()) {
            if (max.isNegativeResult()) {
              result.append(F.List(min.inverse(), lessMin, lessMax, max.inverse()));
            } else if (max.isNonNegativeResult()) {
              result.append(F.List(F.CNInfinity, S.Less, lessMin, min.inverse()));
              if (!max.isZero()) {
                result.append(F.List(max.inverse(), lessMax, S.Less, F.CInfinity));
              }
            } else {
              return F.NIL;
            }
          } else if (min.isZero()) {
            if (max.isZero()) {
              result.append(F.CRealsRange);
            } else {
              result.append(F.List(max.inverse(), lessMax, S.Less, F.CInfinity));
            }
          } else if (min.isNonNegativeResult()) {
            result.append(F.List(min.inverse(), lessMin, lessMax, max.inverse()));
          } else {
            // 0 may lie in the interval
            return F.NIL;
          }
        } else {
          return F.NIL;
        }
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Compute the inverse of the absolute value of an interval, i.e.,
   * <code>abs(x) in interval</code>.
   * 
   * @param expr the interval expression
   * @return the interval expression representing the inverse of the absolute value
   */
  public static IAST inverseAbs(IAST expr) {
    if (expr.isIntervalData()) {
      IAST interval = expr;
      if (interval.size() == 1) {
        return interval;
      }
      IASTAppendable result = F.ast(S.IntervalData, interval.argSize());
      // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
      EvalEngine engine = EvalEngine.get();
      for (int i = 1; i < interval.size(); i++) {
        IAST list1 = (IAST) interval.get(i);
        if (!list1.isList4()) {
          return F.NIL;
        }
        IExpr min = list1.arg1();
        IBuiltInSymbol minLess = (IBuiltInSymbol) list1.arg2();
        IBuiltInSymbol maxLess = (IBuiltInSymbol) list1.arg3();
        IExpr max = list1.arg4();
        if (max.isNonNegativeResult()) {
        // CPD-ON
          if (min.isNonNegativeResult()) {
            IASTMutable copy = list1.copy();
            result.append(list1);
            copy.set(1, max.negate());
            copy.set(2, maxLess);
            copy.set(3, minLess);
            copy.set(4, min.negate());
            result.append(copy);
            continue;
          } else if (min.isNegativeResult()) {
            // a negative lower bound doesn't restrict Abs(x), only the upper one does:
            // Abs(x) in (min, max] with min < 0 is x in [-max, max]
            IASTMutable copy = list1.copy();
            copy.set(1, max.negate());
            copy.set(2, maxLess);
            result.append(copy);
            continue;
          }
          return F.NIL;
        } else if (max.isNegativeResult() && min.isNegativeResult()) {
          return F.CEmptyIntervalData;
        } else {
          return F.NIL;
        }
      }
      return normalize(result, engine).orElse(result);
    }
    return F.NIL;
  }


  /**
   * Returns <code>true</code> if the given interval is an empty set, i.e., it contains no
   * intervals. The empty interval set is represented by <code>IntervalData()</code>.
   *
   * @param interval the interval to test
   * @return <code>true</code> if the given interval is an empty set, i.e., it contains no
   *         intervals.
   */
  public static boolean isEmptySet(final IExpr interval) {
    return interval.isAST(S.IntervalData, 1);
  }

  public static boolean isMember(final IAST intervalData, IReal num) {
    for (int i = 1; i < intervalData.size(); i++) {
      IAST intervalList = (IAST) intervalData.get(i);
      if (intervalList.isList4()) {
        IExpr min = intervalList.arg1();
        IBuiltInSymbol lessMin = (IBuiltInSymbol) intervalList.arg2();
        IBuiltInSymbol lessMax = (IBuiltInSymbol) intervalList.arg3();
        IExpr max = intervalList.arg4();
        if (lessMin == S.LessEqual && min.lessEqual(num).isTrue()) {
          if (lessMax == S.LessEqual && max.greaterEqual(num).isTrue()) {
            return true;
          } else if (lessMax == S.Less && max.greater(num).isTrue()) {
            return true;
          }
        } else if (lessMin == S.Less && min.less(num).isTrue()) {
          if (lessMax == S.LessEqual && max.greaterEqual(num).isTrue()) {
            return true;
          } else if (lessMax == S.Less && max.greater(num).isTrue()) {
            return true;
          }
        }
      }
    }
    return false;
  }

  /**
   * The method test all intervals if they are in the range
   * <code>{-Infinity, LessEqual, Less,0}</code>.
   *
   * @param intervalData the interval to test
   */
  public static boolean isNegativeResult(IAST intervalData) {
    for (int i = 1; i < intervalData.size(); i++) {
      IAST intervalList = (IAST) intervalData.get(i);
      if (intervalList.isList4()) {
        boolean isNegativePart = //
            intervalList.arg1().isNegativeResult() //
                && (intervalList.arg4().isNegativeResult()
                    || (intervalList.arg3() == S.Less && intervalList.arg4().isZero()));
        if (!isNegativePart) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The method test all intervals if they are in the range
   * <code>{0, LessEqual, LessEqual,Infinity}</code>.
   *
   * @param intervalData the interval to test
   */
  public static boolean isNonNegativeResult(IAST intervalData) {
    for (int i = 1; i < intervalData.size(); i++) {
      IAST intervalList = (IAST) intervalData.get(i);
      if (intervalList.isList4()) {
        boolean isNonNegativePart =
            intervalList.arg1().isNonNegativeResult() && intervalList.arg4().isNonNegativeResult();
        if (!isNonNegativePart) {
          return false;
        }
      }
    }
    return true;
  }


  /**
   * The method test all intervals if they are in the range
   * <code>{-Infinity, LessEqual, LessEqual,0}</code>.
   *
   * @param intervalData the interval to test
   */
  public static boolean isNonPositiveResult(IAST intervalData) {
    for (int i = 1; i < intervalData.size(); i++) {
      IAST intervalList = (IAST) intervalData.get(i);
      if (intervalList.isList4()) {
        boolean isNonPositivePart =
            intervalList.arg1().isNonPositiveResult() && intervalList.arg4().isNonPositiveResult();
        if (!isNonPositivePart) {
          return false;
        }
      }
    }
    return true;
  }

  private static boolean isNormalized(final IAST interval) {
    return interval.hasFlag(Flag.BUILT_IN_EVALED);
  }

  public static boolean isPositiveResult(IAST intervalData) {
    for (int i = 1; i < intervalData.size(); i++) {
      IAST intervalList = (IAST) intervalData.get(i);
      if (intervalList.isList4()) {
        boolean isPositivePart = //
            (intervalList.arg1().isPositiveResult() //
                || (intervalList.arg2() == S.Less && intervalList.arg1().isZero())) //
                && intervalList.arg4().isPositiveResult();
        if (!isPositivePart) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Test all sub-intervals of an <code>IntervalData</code> against a &ldquo;holds everywhere&rdquo;
   * predicate and its negation, returning a ternary result.
   *
   * <p>
   * Both predicates receive an interval bound together with a flag telling whether that bound is
   * <i>closed</i> (i.e. <code>LessEqual</code>, the value belongs to the interval) or <i>open</i>
   * (<code>Less</code>, the value is excluded). The openness matters for strict predicates:
   * <code>IntervalData({0,Less,LessEqual,5})</code> is positive everywhere because zero is
   * excluded, while <code>IntervalData({0,LessEqual,LessEqual,5})</code> is not.
   *
   * @param intervalData the interval to test
   * @param predicate1 holds for a bound if the whole interval satisfies the tested property
   * @param predicate2 holds for a bound if the whole interval satisfies the negated property
   * @return {@link IExpr.COMPARE_TERNARY#TRUE} if every sub-interval satisfies
   *         <code>predicate1</code>, {@link IExpr.COMPARE_TERNARY#FALSE} if every sub-interval
   *         satisfies <code>predicate2</code> throughout, otherwise
   *         {@link IExpr.COMPARE_TERNARY#UNDECIDABLE}
   */
  public static IExpr.COMPARE_TERNARY forAll(IAST intervalData,
      BiPredicate<IExpr, Boolean> predicate1, BiPredicate<IExpr, Boolean> predicate2) {
    if (intervalData.size() <= 1) {
      return IExpr.COMPARE_TERNARY.FALSE;
    }
    // The interval set encloses one unknown value (like WMA): the property holds if it holds on
    // every sub-interval and fails if it fails on every one, e.g. Positive(Interval({-2,-1},{1,2}))
    // is undecided.
    boolean allTrue = true;
    boolean allFalse = true;
    for (int i = 1; i < intervalData.size(); i++) {
      IExpr sub = intervalData.get(i);
      if (!sub.isList4()) {
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      IAST intervalList = (IAST) sub;
      IExpr min = intervalList.arg1();
      IExpr max = intervalList.arg4();
      Boolean lowerClosed = intervalList.arg2() == S.LessEqual;
      Boolean upperClosed = intervalList.arg3() == S.LessEqual;

      if (predicate1.test(min, lowerClosed) && predicate1.test(max, upperClosed)) {
        // the whole sub-interval satisfies predicate1
        allFalse = false;
        continue;
      }
      allTrue = false;
      if (predicate2.test(min, lowerClosed) && predicate2.test(max, upperClosed)) {
        // the whole sub-interval satisfies predicate2 (the negation region)
        continue;
      }
      // Mixed sub-interval. If the predicate2 endpoint is a *closed* zero boundary the interval
      // only touches zero and never reaches the opposite sign region, so the answer is definitely
      // FALSE. An open zero bound excludes zero and can never witness FALSE.
      if (min.isZero() && lowerClosed && predicate2.test(min, lowerClosed)
          && predicate1.test(max, upperClosed)) {
        continue;
      }
      if (max.isZero() && upperClosed && predicate2.test(max, upperClosed)
          && predicate1.test(min, lowerClosed)) {
        continue;
      }
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    if (allTrue) {
      return IExpr.COMPARE_TERNARY.TRUE;
    }
    return allFalse ? IExpr.COMPARE_TERNARY.FALSE : IExpr.COMPARE_TERNARY.UNDECIDABLE;
  }

  /**
   * Returns <code>true</code> if the given interval is a union of intervals, i.e., it contains at
   * least two intervals. The method doesn't test if the intervals are normalized (Normalized
   * intervals are sorted and overlapping intervals are merged)
   *
   * @param interval the interval to test
   * @return <code>true</code> if the given interval is a union of intervals, i.e., it contains at
   *         least two intervals.
   * @see #normalize(IAST)
   */
  public static boolean isUnionSet(final IExpr interval) {
    return interval.isASTSizeGE(S.IntervalData, 2);
  }

  public static IAST log(final IAST ast) {
    if (ast.size() == 1 && ast.isIntervalData()) {
      return F.CEmptyIntervalData;
    }
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isNonNegativeResult() && max.isNonNegativeResult()) {
        min = S.Log.of(engine, min);
        max = S.Log.of(engine, max);
        result.append(index, F.List(min, lessMin, lessMax, max));
        return true;
      }
      return false;
    });
  }

  /**
   * Return an interval not including the left boundary.
   * 
   * @param lhs left boundary
   * @param rhs right boundary
   * @return <code>IntervalData({lhs, Less, LessEqual, rhs}))</code>
   */
  public static IAST lOpen(final IExpr lhs, final IExpr rhs) {
    return F.IntervalData(//
        F.List(lhs, //
            S.Less, //
            S.LessEqual, //
            rhs));
  }

  /**
   * Return an interval with all interval ranges intersected with
   * <code>F.IntervalData(F.List(F.C0, S.LessEqual, S.Less, F.CInfinity))</code>.
   * 
   * @param expr
   * @return an interval data with positive or equal 0 minimum and positive or equal 0 maximum
   *         value. Otherwise {@link F#NIL} if the expression is not an interval data,
   */
  public static IAST makeNonnegative(IExpr expr) {
    if (expr.isIntervalData()) {
      IAST interval = (IAST) expr;
      if (interval.size() == 1) {
        return interval;
      }
      return intersection(interval, F.IntervalData(F.List(F.C0, S.LessEqual, S.Less, F.CInfinity)),
          EvalEngine.get());
      // IASTAppendable logArg = F.IntervalDataAlloc(interval.size());
      // boolean evaled = false;
      // for (int i = 1; i < interval.size(); i++) {
      // IAST list = (IAST) interval.get(i);
      // IExpr min = list.arg1();
      // // IBuiltInSymbol lessMin = (IBuiltInSymbol) list.arg2();
      // // IBuiltInSymbol lessMax = (IBuiltInSymbol) list.arg3();
      // IExpr max = list.arg4();
      // if (max.isNegativeResult()) {
      // // log of negative value is not defined; skip append
      // evaled = true;
      // continue;
      // }
      // if (min.isNegativeResult() && max.isNonNegativeResult()) {
      // IASTMutable copy = list.copy();
      // copy.set(1, F.C0);
      // copy.set(2, S.LessEqual);
      // logArg.append(copy);
      // evaled = true;
      // continue;
      // }
      // logArg.append(list);
      // }
      // return evaled ? logArg : expr;
    }
    return F.NIL;
  }

  /**
   * Return an interval with all interval ranges intersected with
   * <code>F.IntervalData(F.List(F.CNInfinity, S.Less, S.LessEqual, F.C0))</code>.
   * 
   * @param expr
   * @return an interval data with negative or equal 0 minimum and negative or equal 0 maximum
   *         value. Otherwise {@link F#NIL} if the expression is not an interval data,
   */
  public static IAST makeNonpositive(IExpr expr) {
    if (expr.isIntervalData()) {
      IAST interval = (IAST) expr;
      if (interval.size() == 1) {
        return interval;
      }
      return intersection(interval, F.IntervalData(F.List(F.CNInfinity, S.Less, S.LessEqual, F.C0)),
          EvalEngine.get());
    }
    return F.NIL;
  }

  /**
   * Map a monotonic integer valued function (<code>Floor</code>, <code>Ceiling</code>,
   * <code>IntegerPart</code>, <code>Round</code>) over an <code>IntervalData</code>, returning the
   * <code>IntervalData</code> of the resulting integers.
   *
   * <p>
   * In contrast to {@link #mapIntegerFunction(ISymbol, IAST, EvalEngine)}, which only succeeds if
   * the whole interval collapses onto a single integer, this maps each sub-interval onto the range
   * <code>[f(min), f(max)]</code>. An open bound that sits exactly on an integer is nudged inwards,
   * because that integer is not part of the interval: <code>Floor</code> of <code>[0,1)</code> is
   * <code>0</code> while <code>Floor</code> of <code>[0,1]</code> is <code>[0,1]</code>. The image
   * consists of integers, so both result bounds are closed (except for infinite bounds).
   *
   * @param integerFunctionSymbol the integer valued function to map
   * @param intervalData the interval to map
   * @param engine the evaluation engine
   * @return <code>F.NIL</code> if no evaluation is possible.
   */
  public static IExpr mapIntegerFunctionToInterval(ISymbol integerFunctionSymbol,
      final IAST intervalData, EvalEngine engine) {
    IAST interval = normalize(intervalData);
    if (interval.isPresent()) {
      IASTAppendable result = F.IntervalDataAlloc(interval.argSize());
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        IExpr min = list.arg1();
        IExpr max = list.arg4();
        if (!min.isRealResult() && !min.isNegativeInfinity() && !min.isInfinity()) {
          return F.NIL;
        }
        if (!max.isRealResult() && !max.isInfinity() && !max.isNegativeInfinity()) {
          return F.NIL;
        }
        if (list.arg2() == S.Less && isJump(integerFunctionSymbol, min, engine)) {
          min = min.plus(F.QQ(1, 10));
        }
        if (list.arg3() == S.Less && isJump(integerFunctionSymbol, max, engine)) {
          max = max.subtract(F.QQ(1, 10));
        }
        IExpr mappedMin = engine.evaluate(F.unaryAST1(integerFunctionSymbol, min));
        IExpr mappedMax = engine.evaluate(F.unaryAST1(integerFunctionSymbol, max));
        boolean lowerClosed = mappedMin.isInteger();
        boolean upperClosed = mappedMax.isInteger();
        if (!lowerClosed && !mappedMin.isNegativeInfinity() && !mappedMin.isInfinity()) {
          return F.NIL;
        }
        if (!upperClosed && !mappedMax.isInfinity() && !mappedMax.isNegativeInfinity()) {
          return F.NIL;
        }
        result.append(F.List(mappedMin, lowerClosed ? S.LessEqual : S.Less,
            upperClosed ? S.LessEqual : S.Less, mappedMax));
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Test if the integer valued function jumps at <code>bound</code>, so that the value at an open
   * bound isn't the value next to it: <code>Round</code> jumps at the half-integers, the other
   * functions at the integers. An inexact bound like <code>1.0</code> counts as well.
   */
  private static boolean isJump(ISymbol integerFunctionSymbol, IExpr bound, EvalEngine engine) {
    if (bound.isInfinity() || bound.isNegativeInfinity()) {
      return false;
    }
    final IExpr shifted = integerFunctionSymbol == S.Round ? bound.plus(F.C1D2) : bound;
    return engine.evaluate(F.Subtract(shifted, F.Floor(shifted))).isZero();
  }

  public static IInteger mapIntegerFunction(ISymbol integerFunctionSymbol, final IAST interval,
      EvalEngine engine) {
    if (interval.isPresent()) {
      IInteger result = null;
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        IExpr minArg = list.arg1();
        IExpr maxArg = list.arg4();
        if (!minArg.isRealResult() || !maxArg.isRealResult()) {
          return null;
        }
        IExpr min = minArg;
        IExpr max = maxArg;

        IExpr lessMin = list.arg2();
        if (lessMin == S.Less && isJump(integerFunctionSymbol, min, engine)) {
          min = min.plus(F.QQ(1, 10));
        }
        IExpr lessMax = list.arg3();
        if (lessMax == S.Less && isJump(integerFunctionSymbol, max, engine)) {
          max = max.subtract(F.QQ(1, 10));
        }
        IExpr mappedMin = engine.evaluate(F.unaryAST1(integerFunctionSymbol, min));
        IExpr mappedMax = engine.evaluate(F.unaryAST1(integerFunctionSymbol, max));
        if (!mappedMin.equals(mappedMax) || !mappedMin.isInteger()) {
          return null;
        }
        if (result != null && !result.equals(mappedMin)) {
          return null;
        } else {
          result = (IInteger) mappedMin;
        }
      }
      if (result != null) {
        return result;
      }
    }
    return null;
  }

  /**
   * Returns a quadruple list of the maximum value and the {@link S#Less} or {@link S#LessEqual}
   * symbol associated to the maximum value and the minimum value and the {@link S#Less} or
   * {@link S#LessEqual} symbol associated to the minimum value.
   * 
   * @param value1
   * @param s1
   * @param value2
   * @param s2
   * @param engine the evaluation engine
   * @return a pair of the maximum value and the symbol for the maximum value, or <code>NIL</code>
   *         if both values are equal.
   */
  private static IAST maximum(IExpr value1, IBuiltInSymbol s1, IExpr value2, IBuiltInSymbol s2,
      EvalEngine engine) {
    final IExpr v1 = engine.evaluate(value1);
    final IExpr v2 = engine.evaluate(value2);
    if (v1.greaterEqual(v2).isTrue()) {
      if (v2.greaterEqual(v1).isTrue()) {
        // the value is reached if one of the bounds is closed
        final IBuiltInSymbol s = precedenceUnion(s1, s2);
        return F.List(v1, s, v2, s);
      }
      return F.List(v1, s1, v2, s2);
    }
    if (v2.greater(v1).isTrue()) {
      return F.List(v2, s2, v1, s1);
    }
    return F.NIL;
  }

  /**
   * Returns a quadruple list of the minimum value and the {@link S#Less} or {@link S#LessEqual}
   * symbol associated to the minimum value and the maximum value and the {@link S#Less} or
   * {@link S#LessEqual} symbol associated to the maximum value.
   * 
   * @param value1
   * @param s1
   * @param value2
   * @param s2
   * @param engine the evaluation engine
   * @return a pair of the minimum value and the symbol for the minimum value, or <code>NIL</code>
   *         if both values are equal.
   */
  private static IAST minimum(IExpr value1, IBuiltInSymbol s1, IExpr value2, IBuiltInSymbol s2,
      EvalEngine engine) {
    final IExpr v1 = engine.evaluate(value1);
    final IExpr v2 = engine.evaluate(value2);
    if (v1.lessEqual(v2).isTrue()) {
      if (v2.lessEqual(v1).isTrue()) {
        // the value is reached if one of the bounds is closed
        final IBuiltInSymbol s = precedenceUnion(s1, s2);
        return F.List(v1, s, v2, s);
      }
      return F.List(v1, s1, v2, s2);
    }
    if (v2.less(v1).isTrue()) {
      return F.List(v2, s2, v1, s1);
    }
    return F.NIL;
  }

  /**
   * Replaces the most common code. Determines the result depending on the fulfillment of
   * conditions.
   *
   * @param ast
   * @param processors conditions to be met
   * @return IAST result, append value or F.NIL;
   */
  private static IAST mutableProcessorConditions(final IAST ast, IExprProcessor... processors) {
    if (processors != null && processors.length > 0) {
      IAST interval = normalize(ast);
      if (interval.isPresent()) {
        try {
          IASTAppendable result = F.IntervalDataAlloc(interval.size());
          for (int i = 1; i < interval.size(); i++) {
            IAST list = (IAST) interval.get(i);
            IExpr min = list.arg1();
            IBuiltInSymbol lessMin = (IBuiltInSymbol) list.arg2();
            IBuiltInSymbol lessMax = (IBuiltInSymbol) list.arg3();
            IExpr max = list.arg4();

            boolean processed = false;
            for (IExprProcessor processor : processors) {
              processed = processor.apply(min, lessMin, lessMax, max, result, i);
              if (processed) {
                break;
              }
            }

            if (!processed) {
              return F.NIL;
            }
          }
          return result;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          //
        }
      }
    }

    return F.NIL;
  }

  public static IExpr normalizeExpr(final IAST inequality, IExpr variable, EvalEngine engine) {
    IExpr intervalData = toIntervalData(inequality, variable, engine, false);
    if (intervalData.isIntervalData()) {
      return IntervalDataSym.intervalToOr((IAST) intervalData, variable);
    }
    return F.NIL;
  }

  /**
   * The list of intervals are sorted and overlapping intervals are merged.
   *
   * @param intervalList
   * @return throw ArgumentTypeException if the interval could not be normalized
   */
  public static IAST normalize(final IAST intervalList) throws ArgumentTypeException {
    if (isNormalized(intervalList)) {
      return intervalList;
    }
    IAST norm = normalize(intervalList, EvalEngine.get());
    if (norm.isPresent()) {
      return norm;
    }
    if (isNormalized(intervalList)) {
      return intervalList;
    }
    // The expression `1` is not a valid interval.
    String str = Errors.getMessage("nvld", F.list(intervalList));
    throw new ArgumentTypeException(str);
  }


  /**
   * The list of open/close ended intervals are sorted and overlapping intervals are merged.
   *
   * @param intervalList
   * @param engine
   * @return {@link F#NIL} if the interval is already normalized.
   * @throws ArgumentTypeException if the interval could not be normalized.
   */
  private static IAST normalize(final IAST intervalList, EvalEngine engine)
      throws ArgumentTypeException {
    if (!intervalList.isAST(S.IntervalData)) {
      return F.IntervalData(F.List(intervalList, S.LessEqual, S.LessEqual, intervalList));
    }
    IASTAppendable result = intervalList.copyAppendable();
    boolean evaled = false;
    int i = 1;
    while (i < result.size()) {
      // the parts of result move up when an empty part is removed
      IAST temp = normalizeArgument(result.get(i), engine);
      if (temp.isPresent()) {
        evaled = true;
        if (temp.isEmptyList()) {
          result.remove(i);
          continue;
        }
        result.set(i, temp);
      }
      i++;
    }
    if (EvalAttributes.sort(result, INTERVAL_COMPARATOR)) {
      evaled = true;
    }

    if (result.size() > 2) {
      int j = 1;
      IAST list1 = (IAST) result.arg1();
      IExpr min1 = list1.arg1();
      IBuiltInSymbol left1 = (IBuiltInSymbol) list1.arg2();
      IBuiltInSymbol right1 = (IBuiltInSymbol) list1.arg3();
      IExpr max1 = list1.arg4();
      i = 2;
      while (i < result.size()) {
        IAST list2 = (IAST) result.get(i);
        IExpr min2 = list2.arg1();
        IBuiltInSymbol left2 = (IBuiltInSymbol) list2.arg2();
        IBuiltInSymbol right2 = (IBuiltInSymbol) list2.arg3();
        IExpr max2 = list2.arg4();
        if (max1.lessEqual(min2).isTrue()) {
          if (S.Equal.ofQ(max1, min2)) {
            if (precedenceUnion(right1, left2) == S.Less) {
              result.set(j++, list1);
              list1 = list2;
              min1 = list1.arg1();
              left1 = (IBuiltInSymbol) list1.arg2();
              right1 = (IBuiltInSymbol) list1.arg3();
              max1 = list1.arg4();
              i++;
              continue;
            }
          } else {
            result.set(j++, list1);
            list1 = list2;
            min1 = list1.arg1();
            left1 = (IBuiltInSymbol) list1.arg2();
            right1 = (IBuiltInSymbol) list1.arg3();
            max1 = list1.arg4();
            i++;
            continue;
          }
        }
        if (min2.lessEqual(max1).isTrue()) {
          if (min1.lessEqual(min2).isTrue()) {
            if (max1.lessEqual(max2).isTrue()) {
              evaled = true;
              result.remove(i);
              IBuiltInSymbol lNew = S.Equal.ofQ(min1, min2) ? precedenceUnion(left1, left2) : left1;
              IBuiltInSymbol rNew =
                  S.Equal.ofQ(max1, max2) ? precedenceUnion(right1, right2) : right2;
              list1 = F.List(min1, lNew, rNew, max2);
              min1 = list1.arg1();
              left1 = (IBuiltInSymbol) list1.arg2();
              right1 = (IBuiltInSymbol) list1.arg3();
              max1 = list1.arg4();
              continue;
            } else if (max2.less(max1).isTrue()) {
              evaled = true;
              result.remove(i);
              IBuiltInSymbol lNew = S.Equal.ofQ(min1, min2) ? precedenceUnion(left1, left2) : left1;
              list1 = F.List(min1, lNew, right1, max1);
              min1 = list1.arg1();
              left1 = (IBuiltInSymbol) list1.arg2();
              right1 = (IBuiltInSymbol) list1.arg3();
              max1 = list1.arg4();
              continue;
            }
          }
        }

        // The expression `1` is not a valid interval.
        throw new ArgumentTypeException("nvld", F.list(intervalList.get(i)));
      }
      result.set(j, list1);
    }
    if (evaled) {
      result.addFlag(INTERVAL_DATA_NORMALIZED);
      // result.builtinEvaled();
      return result;
    }
    if (intervalList instanceof IASTMutable) {
      intervalList.addFlag(INTERVAL_DATA_NORMALIZED);
      // intervalList.builtinEvaled();
      if (EvalAttributes.sort((IASTMutable) intervalList, INTERVAL_COMPARATOR)) {
        return intervalList;
      }
    }
    return F.NIL;
  }

  /**
   * If the argument is a list of 2 elements, try sorting the elements. If the argument is not a
   * list return a new <code>{argOfIntervalList, argOfIntervalList]</code>
   *
   * @param arg
   * @param engine
   * @return throw ArgumentTypeException if the interval could not be normalized. {@link F#NIL} if
   *         the interval doesn't need to be normalized. {@link F#CEmptyList} if the interval is
   *         empty.
   */
  private static IAST normalizeArgument(final IExpr arg, final EvalEngine engine)
      throws ArgumentTypeException {
    if (arg.isList()) {
      if (arg.argSize() == 4) {
        try {
          IAST list = (IAST) arg;
          IExpr arg1 = list.arg1();
          IBuiltInSymbol left = (IBuiltInSymbol) list.arg2();
          if (left != S.Less && left != S.LessEqual) {
            // The expression `1` is not a valid interval.
            String str = Errors.getMessage("nvld", F.list(arg), engine);
            throw new ArgumentTypeException(str);
          }
          IBuiltInSymbol right = (IBuiltInSymbol) list.arg3();
          if (right != S.Less && right != S.LessEqual) {
            // The expression `1` is not a valid interval.
            String str = Errors.getMessage("nvld", F.list(arg), engine);
            throw new ArgumentTypeException(str);
          }
          IExpr arg4 = list.arg4();
          if (arg1.isReal() && arg4.isReal()) {
            if (arg1.greaterThan(arg4).isTrue()) {
              return F.List(arg4, //
                  list.arg3(), //
                  list.arg2(), //
                  arg1);
            }
            if (S.Equal.ofQ(arg1, arg4)) {
              if (left == S.Less || right == S.Less) {
                return F.CEmptyList;
              }
            }
            return F.NIL;
          }
          IExpr min = arg1.isNumber() ? arg1 : engine.evaluate(arg1);
          IExpr max = arg4.isNumber() ? arg4 : engine.evaluate(arg4);
          if (min.isRealResult() && max.isRealResult()) {
            if (min.greaterThan(max).isTrue()) {
              return F.List(max, //
                  list.arg3(), //
                  list.arg2(), //
                  min);
            }
            if (S.Equal.ofQ(min, max)) {
              if (left == S.Less || right == S.Less) {
                return F.CEmptyList;
              }
            }
          }
          boolean evaled = false;
          if (min.isInfinity() || min.isNegativeInfinity()) {
            if (min.equals(max)) {
              left = S.Less;
              right = S.Less;
              evaled = true;
            } else {
              left = S.Less;
              evaled = true;
            }
          }
          if (max.isInfinity() || max.isNegativeInfinity()) {
            right = S.Less;
            evaled = true;
          }
          if (evaled) {
            return F.List(min, //
                left, //
                right, //
                max);
          }
          return F.NIL;
        } catch (ClassCastException cce) {
          // The expression `1` is not a valid interval.
          String str = Errors.getMessage("nvld", F.list(arg), engine);
          throw new ArgumentTypeException(str);
        }
      }
      // The expression `1` is not a valid interval.
      String str = Errors.getMessage("nvld", F.list(arg), engine);
      throw new ArgumentTypeException(str);
    }
    if (arg instanceof INum) {
      if (arg instanceof ApfloatNum) {
        return intervalList((ApfloatNum) arg);
      }
      double value = ((IReal) arg).doubleValue();
      return F.List(F.num(Math.nextDown(value)), //
          S.LessEqual, //
          S.LessEqual, //
          F.num(Math.nextUp(value)));
    }
    return F.List(arg, //
        S.LessEqual, //
        S.LessEqual, //
        arg);
  }

  public static IAST notInRange(final IExpr arg) {
    return F.IntervalData(//
        F.List(F.CNInfinity, //
            S.Less, //
            S.Less, //
            arg), //
        F.List(arg, //
            S.Less, //
            S.Less, //
            F.CInfinity));
  }

  /**
   * Return an interval including neither boundary.
   * 
   * @param lhs left boundary
   * @param rhs right boundary
   * @return <code>IntervalData({lhs, Less, Less, rhs}))</code>
   */
  public static IAST open(final IExpr lhs, final IExpr rhs) {
    return F.IntervalData(//
        F.List(lhs, //
            S.Less, //
            S.Less, //
            rhs));
  }

  public static IExpr plus(final IAST ast1, final IAST ast2) {
    IAST interval1 = normalize(ast1);
    IAST interval2 = normalize(ast2);
    if (interval1.isPresent() && interval2.isPresent()) {
      IASTAppendable result = F.IntervalDataAlloc(interval1.size() * interval2.size());
      for (int i = 1; i < interval1.size(); i++) {
        IAST list1 = (IAST) interval1.get(i);
        IExpr min1 = list1.arg1();
        IExpr max1 = list1.arg4();
        IBuiltInSymbol left1 = (IBuiltInSymbol) list1.arg2();
        IBuiltInSymbol right1 = (IBuiltInSymbol) list1.arg3();

        for (int j = 1; j < interval2.size(); j++) {
          IAST list2 = (IAST) interval2.get(j);
          IExpr min2 = list2.arg1();
          IExpr max2 = list2.arg4();
          IAST list = F.List(min1.plus(min2), //
              precedence(left1, (IBuiltInSymbol) list2.arg2()), //
              precedence(right1, (IBuiltInSymbol) list2.arg3()), //
              max1.plus(max2));
          result.append(list);
        }
      }
      return result;
    }
    return F.NIL;
  }

  // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
  public static IExpr plus(final IExpr scalar, final IAST ast2) {
    IAST interval2 = normalize(ast2);
    if (scalar.isRealResult() && interval2.isPresent()) {
      IASTAppendable result = F.IntervalDataAlloc(interval2.size());
      for (int j = 1; j < interval2.size(); j++) {
        IAST list2 = (IAST) interval2.get(j);
        IExpr min2 = list2.arg1();
        IExpr max2 = list2.arg4();
        // CPD-ON

        IAST list = F.List(scalar.plus(min2), //
            list2.arg2(), //
            // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
            list2.arg3(), //
            scalar.plus(max2));
        result.append(list);
      }
      return result;
    }
    return F.NIL;
  }

  /** {@link #power(IAST, IReal)} for an integer exponent. */
  public static IExpr power(final IAST baseInterval, IInteger exponent) {
    return power(baseInterval, (IReal) exponent);
  }

  public static IExpr power(final IAST baseInterval, IReal exponent) {
    if (exponent.isNegative()) {
      IExpr positivePower = power(baseInterval, exponent.negate());
      return positivePower.isPresent() ? inverse((IAST) positivePower) : F.NIL;
    }
    IAST interval = normalize(baseInterval);
    if (interval.isPresent()) {
      if (exponent.isOne()) {
        return baseInterval;
      }
      return exponent instanceof IInteger
          ? integerPower(baseInterval, interval, (IInteger) exponent)
          : realPower(baseInterval, interval, exponent);
    }
    return F.NIL;
  }

  /**
   * {@link #power(IAST, IReal)} of the normalized <code>interval</code> for a non-negative integer
   * exponent other than 1.
   */
  private static IExpr integerPower(final IAST baseInterval, IAST interval, IInteger exponent) {
    IASTAppendable result = F.IntervalDataAlloc(baseInterval.argSize());
    // CPD-ON
    for (int i = 1; i < interval.size(); i++) {
      IAST list = (IAST) interval.get(i);
      final IExpr min = list.arg1();
      final IBuiltInSymbol lessMin = (IBuiltInSymbol) list.arg2();
      final IBuiltInSymbol lessMax = (IBuiltInSymbol) list.arg3();
      final IExpr max = list.arg4();
      if (min.isRealResult() && max.isRealResult()) {
        final IExpr minPower = min.power(exponent);
        final IExpr maxPower = max.power(exponent);
        if (exponent.isEven()) {
          if (min.isNonNegativeResult()) {
            result.append(F.List(minPower, lessMin, lessMax, maxPower));
          } else {
            if (max.isNegativeResult()) {
              result.append(F.List(maxPower, lessMax, lessMin, minPower));
            } else {
              final IExpr isGreater = minPower.greater(maxPower);
              final IExpr isLess = minPower.less(maxPower);
              IBuiltInSymbol newRelation;
              IExpr newMax;
              if (isGreater.isTrue()) {
                newRelation = lessMin;
                newMax = minPower;
              } else if (isLess.isTrue()) {
                newRelation = lessMax;
                newMax = maxPower;
              } else if (minPower.equals(maxPower)
                  || S.Equal.ofQ(EvalEngine.get(), minPower, maxPower)) {
                newRelation =
                    (lessMin == S.LessEqual || lessMax == S.LessEqual) ? S.LessEqual : S.Less;
                newMax = maxPower;
              } else {
                return F.NIL;
              }
              // 0 is reached inside, unless it is the upper bound itself
              result.append(
                  F.List(F.C0, max.isZero() ? lessMax : S.LessEqual, newRelation, newMax));
            }
          }
        } else {
          result.append(F.List(minPower, lessMin, lessMax, maxPower));
        }
      } else {
        return F.NIL;
      }
    }
    return result;
  }

  /**
   * {@link #power(IAST, IReal)} of the normalized <code>interval</code> for a non-negative real
   * exponent other than 1, defined for non-negative bounds only.
   */
  private static IExpr realPower(final IAST baseInterval, IAST interval, IReal exponent) {
    IASTAppendable result = F.IntervalDataAlloc(baseInterval.argSize());
    for (int i = 1; i < interval.size(); i++) {
      IAST list = (IAST) interval.get(i);
      final IExpr min = list.arg1();
      final IExpr lessMin = list.arg2();
      final IExpr lessMax = list.arg3();
      final IExpr max = list.arg4();
      if (min.isNonNegativeResult() && max.isNonNegativeResult()) {
        result.append(F.List(min.power(exponent), lessMin, lessMax, max.power(exponent)));
      } else {
        return F.NIL;
      }
    }
    return result;
  }

  public static IExpr power(IExpr base, final IAST intervalExponent) {
    IAST interval = normalize(intervalExponent);
    EvalEngine engine = EvalEngine.get();
    if (interval.isPresent()) {
      if (base.isNegative()) {
        if (base.isMinusOne()) {
          return F.NIL;
        }
        return F.Times(F.Power(-1, intervalExponent), F.Power(base.negate(), intervalExponent));
      }
      IASTAppendable result = F.IntervalDataAlloc(intervalExponent.argSize());
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        IExpr min = list.arg1();
        final IExpr lessMin = list.arg2();
        final IExpr lessMax = list.arg3();
        IExpr max = list.arg4();
        if (base.isZero()) {
          if (min.isNegativeResult() || max.isNegativeResult()) {
            return S.Indeterminate;
          }
          if (min.isPositiveResult() || (min.isZero() && lessMin == S.Less)) {
            // 0^y is 0 for every y>0
            result.append(F.List(base, S.LessEqual, S.LessEqual, base));
            continue;
          }
        } else if (base.isOne()) {
          result.append(F.List(base, S.LessEqual, S.LessEqual, base));
          continue;
        }
        // If 0 < base < 1, the exponentiation function is strictly decreasing
        if (engine.evalLess(base, F.C1) && engine.evalGreater(base, F.C0)) {
          result.append(F.List(base.power(max), lessMax, lessMin, base.power(min)));
        } else {
          result.append(F.List(base.power(min), lessMin, lessMax, base.power(max)));
        }
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Calculate <code>baseInterval ^ intervalExponent</code> for a non-negative base interval.
   *
   * <p>
   * For a base sub-interval <code>[a,b]</code> with <code>0 &lt;= a &lt;= b</code> and an exponent
   * sub-interval <code>[c,d]</code>, the result is the smallest interval enclosing the four corner
   * values <code>a^c, a^d, b^c, b^d</code>. A corner is a closed bound only if both contributing
   * bounds are closed; when several corners attain the same extremum a single closed one makes the
   * resulting bound closed. If a base sub-interval can be negative the result is left unevaluated.
   *
   * @param baseInterval the base interval
   * @param intervalExponent the exponent interval
   * @return <code>F.NIL</code> if no evaluation is possible.
   */
  public static IExpr power(final IAST baseInterval, final IAST intervalExponent) {
    IAST base = normalize(baseInterval);
    IAST exponent = normalize(intervalExponent);
    if (base.isPresent() && exponent.isPresent()) {
      EvalEngine engine = EvalEngine.get();
      IASTAppendable result = F.IntervalDataAlloc(base.argSize() * exponent.argSize());
      for (int i = 1; i < base.size(); i++) {
        IAST baseList = (IAST) base.get(i);
        IExpr a = baseList.arg1();
        IExpr b = baseList.arg4();
        if (!(engine.evalGreaterEqual(a, F.C0) && engine.evalGreaterEqual(b, F.C0))) {
          // negative base part: x^y is not real-interval-monotonic, leave unevaluated
          return F.NIL;
        }
        boolean aClosed = baseList.arg2() == S.LessEqual;
        boolean bClosed = baseList.arg3() == S.LessEqual;
        for (int j = 1; j < exponent.size(); j++) {
          IAST expList = (IAST) exponent.get(j);
          IExpr c = expList.arg1();
          IExpr d = expList.arg4();
          boolean cClosed = expList.arg2() == S.LessEqual;
          boolean dClosed = expList.arg3() == S.LessEqual;

          IExpr[] corners =
              new IExpr[] {engine.evaluate(F.Power(a, c)), engine.evaluate(F.Power(a, d)),
                  engine.evaluate(F.Power(b, c)), engine.evaluate(F.Power(b, d))};
          boolean[] closed = new boolean[] {isClosedCorner(a, aClosed, c, cClosed),
              isClosedCorner(a, aClosed, d, dClosed), isClosedCorner(b, bClosed, c, cClosed),
              isClosedCorner(b, bClosed, d, dClosed)};
          for (IExpr corner : corners) {
            if (!(corner.isRealResult() || corner.isInfinity() || corner.isNegativeInfinity())) {
              // e.g. 0^(negative) -> ComplexInfinity: can't build a real interval
              return F.NIL;
            }
          }
          int minIndex = extremeIndex(corners, false, engine);
          int maxIndex = extremeIndex(corners, true, engine);
          if (minIndex < 0 || maxIndex < 0) {
            return F.NIL;
          }
          boolean lowerClosed = isClosedValue(corners[minIndex], corners, closed);
          boolean upperClosed = isClosedValue(corners[maxIndex], corners, closed);
          result.append(F.List(corners[minIndex], lowerClosed ? S.LessEqual : S.Less,
              upperClosed ? S.LessEqual : S.Less, corners[maxIndex]));
        }
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Test if the value <code>base^exponent</code> of two interval ends is reached: both ends are
   * closed, or the closed one alone fixes the value (<code>0^y, 1^y, x^0</code>).
   */
  private static boolean isClosedCorner(IExpr base, boolean baseClosed, IExpr exponent,
      boolean exponentClosed) {
    return (baseClosed && (exponentClosed || base.isZero() || base.isOne()))
        || (exponentClosed && exponent.isZero());
  }

  /** Test if one of the <code>values</code> which are equal to <code>value</code> is reached. */
  private static boolean isClosedValue(IExpr value, IExpr[] values, boolean[] closed) {
    for (int i = 0; i < values.length; i++) {
      if (closed[i] && (values[i].equals(value) || (values[i].isZero() && value.isZero()))) {
        return true;
      }
    }
    return false;
  }

  /**
   * The index of the smallest or greatest value, ignoring <code>Indeterminate</code> values.
   *
   * @param max <code>true</code> for the greatest, <code>false</code> for the smallest value
   * @return <code>-1</code> if there is no value or if two values can't be ordered
   */
  private static int extremeIndex(IExpr[] values, boolean max, EvalEngine engine) {
    int index = -1;
    for (int i = 0; i < values.length; i++) {
      if (values[i].isIndeterminate()) {
        continue;
      }
      if (index < 0) {
        index = i;
        continue;
      }
      final IExpr first = max ? values[index] : values[i];
      final IExpr second = max ? values[i] : values[index];
      if (engine.evalLess(first, second)) {
        index = i;
      } else if (!first.equals(second) && !engine.evalGreaterEqual(first, second)) {
        return -1;
      }
    }
    return index;
  }

  private static IBuiltInSymbol precedence(IBuiltInSymbol s1, IBuiltInSymbol s2) {
    return (s1 == S.Less || s2 == S.Less) ? S.Less : S.LessEqual;
  }

  private static IBuiltInSymbol precedenceUnion(IBuiltInSymbol s1, IBuiltInSymbol s2) {
    return (s1 == S.LessEqual || s2 == S.LessEqual) ? S.LessEqual : S.Less;
  }

  /**
   * The {@link S#Reals} domain is represented by <code>IntervalData({-oo, Less, Less, oo})</code>.
   */
  public static IAST reals() {
    return F.IntervalData(//
        F.List(F.CNInfinity, //
            S.Less, //
            S.Less, //
            F.CInfinity));
  }

  /**
   * The values between <code>min</code> and <code>max</code>. Reversed bounds like in
   * <code>Pi&lt;x&lt;1</code> give the empty set; {@link #normalize(IAST)} would swap them.
   */
  private static IAST betweenBounds(IExpr min, IBuiltInSymbol left, IBuiltInSymbol right,
      IExpr max) {
    if (min.isRealResult() && max.isRealResult() && min.greaterThan(max).isTrue()) {
      return emptySet();
    }
    return F.IntervalData(F.List(min, left, right, max));
  }

  public static IAST relationToIntervalSet(IAST relation, IExpr variable) {
    int headID = relation.headID();
    if (relation.isAST2()) {
      IExpr lhs = relation.arg1();
      IExpr rhs = relation.arg2();
      // a bound which depends on the variable is no bound
      if (variable.equals(lhs) && rhs.isFree(variable, true)) {
        return relationToIntervalSet(headID, rhs);
      } else if (variable.equals(rhs) && lhs.isFree(variable, true)) {
        IExpr value = lhs;
        // value <relation> symbol
        switch (headID) {
          case ID.Greater:
            return open(F.CNInfinity, value);
          case ID.GreaterEqual:
            return lOpen(F.CNInfinity, value);
          case ID.Less:
            return open(value, F.CInfinity);
          case ID.LessEqual:
            return rOpen(value, F.CInfinity);
          case ID.Equal:
            return close(value, value);
          case ID.Unequal:
            return F.IntervalData(//
                F.List(F.CNInfinity, S.Less, S.Less, value), //
                F.List(value, S.Less, S.Less, F.CInfinity));
        }
      }
    } else if (relation.isAST3()) {
      IExpr lhs = relation.arg1();
      IExpr rhs = relation.arg3();
      if (variable.equals(relation.arg2()) && lhs.isFree(variable, true)
          && rhs.isFree(variable, true)) {
        switch (headID) {
          case ID.Greater:
            return betweenBounds(rhs, S.Less, S.Less, lhs);
          case ID.GreaterEqual:
            return betweenBounds(rhs, S.LessEqual, S.LessEqual, lhs);
          case ID.Less:
            return betweenBounds(lhs, S.Less, S.Less, rhs);
          case ID.LessEqual:
            return betweenBounds(lhs, S.LessEqual, S.LessEqual, rhs);
        }
      }
    } else if (relation.argSize() == 5) {
      if (headID == ID.Inequality) {
        IExpr lhs = relation.arg1();
        IExpr op1 = relation.arg2();
        IExpr v = relation.arg3();
        IExpr op2 = relation.arg4();
        IExpr rhs = relation.arg5();
        if (variable.equals(v) && lhs.isFree(variable, true) && rhs.isFree(variable, true)) {
          if ((op1 == S.Less || op1 == S.LessEqual) && (op2 == S.Less || op2 == S.LessEqual)) {
            return betweenBounds(lhs, (IBuiltInSymbol) op1, (IBuiltInSymbol) op2, rhs);
          }
        }
      }
    }
    return F.NIL;
  }

  public static IAST relationToIntervalSet(int headID, IExpr value) {
    switch (headID) {
      case ID.Greater:
        return open(value, F.CInfinity);
      case ID.GreaterEqual:
        return rOpen(value, F.CInfinity);
      case ID.Less:
        return open(F.CNInfinity, value);
      case ID.LessEqual:
        return lOpen(F.CNInfinity, value);
      case ID.Equal:
        return close(value, value);
      case ID.Unequal:
        return F.IntervalData(//
            F.List(F.CNInfinity, S.Less, S.Less, value), //
            F.List(value, S.Less, S.Less, F.CInfinity));
    }
    throw new ArgumentTypeStopException("Not implemented");
  }

  public static IAST intervalToIntervalSet(IAST interval) {
    if (interval.isInterval()) {
      IASTAppendable result = F.IntervalDataAlloc(interval.size());
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        result.append(F.List(list.arg1(), S.LessEqual, S.LessEqual, list.arg2()));
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Return an interval not including the right boundary.
   * 
   * @param lhs left boundary
   * @param rhs right boundary
   * @return <code>IntervalData({lhs, LessEqual, Less, rhs}))</code>
   */
  public static IAST rOpen(final IExpr lhs, final IExpr rhs) {
    return F.IntervalData(//
        F.List(lhs, //
            S.LessEqual, //
            S.Less, //
            rhs));
  }

  public static IAST sec(final IAST ast) {
    IAST interval = cos(ast);
    if (interval.isPresent()) {
      return inverse(interval);
    }
    return F.NIL;
  }

  // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
  public static IAST sech(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          result.append(F.List(F.Sech(max), lessMax, lessMin, F.Sech(min)));
          // CPD-ON
        } else if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          IAST list4 = minimum(F.Sech(min), lessMin, F.Sech(max), lessMax, engine);
          if (list4.isNIL()) {
            return false;
          }
          // 1 is the value at 0
          result.append(F.List(list4.arg1(), list4.arg2(), max.isZero() ? lessMax : S.LessEqual,
              F.C1));
        } else if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
          result.append(F.List(F.Sech(min), lessMin, lessMax, F.Sech(max)));
        } else {
          // undecided on which side of 0 the bounds are
          return false;
        }
        return true;
      }
      return false;
    });
  }

  /**
   * Create two intervals {@link F#IntervalData(IAST...)} from the relations
   * <code>F.binaryAST2(relationalSymbol1, expr, value1)</code> and from
   * <code>F.binaryAST2(relationalSymbol2, expr, value2)</code> and intersect the two intervals if
   * possible
   * 
   * @param lhs
   * @param relationalSymbol1
   * @param rhsValue1
   * @param relationalSymbol2
   * @param rhsValue2
   * @param variable
   * @param engine
   */
  public static IAST simplifyRelationToInterval(IExpr lhs, IBuiltInSymbol relationalSymbol1,
      IExpr rhsValue1, IBuiltInSymbol relationalSymbol2, IExpr rhsValue2, IExpr variable,
      EvalEngine engine) throws ArgumentTypeStopException {
    IAST f1 = simplifyRelationToInterval(lhs, relationalSymbol1, rhsValue1, variable, engine);
    IAST f2 = simplifyRelationToInterval(lhs, relationalSymbol2, rhsValue2, variable, engine);
    if (f1.isPresent() && f2.isPresent()) {
      IExpr temp = F.IntervalIntersection.of(engine, f1, f2);
      if (temp.isIntervalData()) {
        return (IAST) temp;
      }
    }
    throw new ArgumentTypeStopException("IntervalIntersection failed");
  }

  /**
   * Create an {@link F#IntervalData(IAST...)} from the relation
   * <code>F.binaryAST2(relationalSymbol, expr, value)</code>.
   * 
   * @param lhs
   * @param relationalSymbol one of the symbols
   *        {@link S#Greater},{@link S#GreaterEqual}{@link S#Less}{@link S#LessEqual}{@link S#Unequal}
   * @param rhsValue
   * @param variable
   * @param engine
   */
  public static IAST simplifyRelationToInterval(IExpr lhs, IBuiltInSymbol relationalSymbol,
      IExpr rhsValue, IExpr variable, EvalEngine engine) throws ArgumentTypeStopException {
    IExpr temp = engine.evaluate(F.Simplify(F.binaryAST2(relationalSymbol, lhs, rhsValue)));
    if (temp.isAST2() && temp.first().equals(variable)) {
      IExpr rhs = temp.second();
      int headID = temp.headID();
      switch (headID) {
        case ID.Greater:
          return open(rhs, F.CInfinity);
        case ID.GreaterEqual:
          return rOpen(rhs, F.CInfinity);
        case ID.Less:
          return open(F.CNInfinity, rhs);
        case ID.LessEqual:
          return lOpen(F.CNInfinity, rhs);
        case ID.Equal:
          return close(rhs, rhs);
        case ID.Unequal:
          return F.IntervalData(//
              F.List(F.CNInfinity, S.Less, S.Less, rhs), //
              F.List(rhs, S.Less, S.Less, F.CInfinity));
      }
    }
    throw new ArgumentTypeStopException("Not implemented");
  }

  public static IAST sin(final IAST ast) {
    return sinOrCos(ast, true);
  }

  /**
   * <code>Sin</code> or <code>Cos</code> of every interval of <code>ast</code>. Where both extrema
   * are reached the result is the closed interval <code>[-1, 1]</code>.
   *
   * @param ast the <code>IntervalData</code>
   * @param isSin <code>true</code> for <code>Sin</code>, <code>false</code> for <code>Cos</code>
   */
  private static IAST sinOrCos(final IAST ast, final boolean isSin) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      IAST fMin = isSin ? F.Sin(min) : F.Cos(min);
      IAST fMax = isSin ? F.Sin(max) : F.Cos(max);
      final IExpr length = F.Subtract(max, min);
      if (engine.evalGreater(length, S.Pi) && engine.evalLessEqual(length, F.C2Pi)) {
        final IExpr first = engine.evaluate(fMin);
        final IExpr last = engine.evaluate(fMax);
        final boolean isMaximum = first.isOne() || last.isOne();
        if (isMaximum || first.isMinusOne() || last.isMinusOne()) {
          // the extremum at a bound isn't reached elsewhere, the opposite one lies inside
          final IBuiltInSymbol atBound = reachesExtremum(first, lessMin, isMaximum)
              || reachesExtremum(last, lessMax, isMaximum) ? S.LessEqual : S.Less;
          result.append(index, F.List(F.CN1, isMaximum ? S.LessEqual : atBound,
              isMaximum ? atBound : S.LessEqual, F.C1));
          return true;
        }
      }
      IAST list4;
      switch (IntervalSym.sinOrCosShape(min, max, isSin, false, engine)) {
        case IntervalSym.SIN_COS_INCREASING:
          result.append(index, F.List(fMin, lessMin, lessMax, fMax));
          return true;
        case IntervalSym.SIN_COS_DECREASING:
          result.append(index, F.List(fMax, lessMax, lessMin, fMin));
          return true;
        case IntervalSym.SIN_COS_MAXIMUM_INSIDE:
          list4 = minimum(fMin, lessMin, fMax, lessMax, engine);
          if (list4.isNIL()) {
            return false;
          }
          // 1 is reached inside, unless the maximum lies on the bound itself
          result.append(index, F.List(list4.arg1(), list4.arg2(),
              list4.arg3().isOne() ? list4.arg4() : S.LessEqual, F.C1));
          return true;
        case IntervalSym.SIN_COS_MINIMUM_INSIDE:
          list4 = maximum(fMin, lessMin, fMax, lessMax, engine);
          if (list4.isNIL()) {
            return false;
          }
          // -1 is reached inside, unless the minimum lies on the bound itself
          result.append(index, F.List(F.CN1, list4.arg3().isMinusOne() ? list4.arg4() : S.LessEqual,
              list4.arg2(), list4.arg1()));
          return true;
        default:
          result.append(index, F.List(F.CN1, S.LessEqual, S.LessEqual, F.C1));
          return true;
      }
    });
  }

  /**
   * Test if <code>Sin</code> or <code>Cos</code> takes its maximum <code>1</code> or its minimum
   * <code>-1</code> at a bound with the given <code>value</code>. An inexact value at an open bound
   * counts as reached, because the extremum may lie on either side of the bound.
   */
  private static boolean reachesExtremum(IExpr value, IBuiltInSymbol symbol, boolean maximum) {
    return (maximum ? value.isOne() : value.isMinusOne())
        && (symbol == S.LessEqual || !value.isExactNumber());
  }

  public static IAST sinh(final IAST ast) {
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.List(F.Sinh(min), lessMin, lessMax, F.Sinh(max)));
        return true;
      }
      return false;
    });
  }

  public static IAST tan(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      IAST difference = F.Subtract(max, min);
      if (engine.evalGreaterEqual(difference, S.Pi)) {
        result.append(F.CRealsRange);
      } else {
        double dMin = engine.evalDouble(F.Tan(min));
        double dMax = engine.evalDouble(F.Tan(max));
        if (engine.evalLessEqual(difference, F.CPiHalf)) {
          // difference <= 1/2*Pi
          if (dMin >= 0) {
            if (dMax < 0) {
              result.append(F.List(F.CNInfinity, S.Less, lessMax, F.Tan(max)));
              result.append(F.List(F.Tan(min), lessMin, S.Less, F.CInfinity));
            } else {
              result.append(F.List(F.Tan(min), lessMin, lessMax, F.Tan(max)));
            }
          } else {
            result.append(F.List(F.Tan(min), lessMin, lessMax, F.Tan(max)));
          }
        } else { // difference between {Pi/2, Pi}
          if (dMin >= 0) {
            if ((dMax < 0) || (dMin > dMax)) {
              result.append(F.List(F.CNInfinity, S.Less, lessMax, F.Tan(max)));
              result.append(F.List(F.Tan(min), lessMin, S.Less, F.CInfinity));
            } else {
              result.append(F.CRealsRange);
            }
          } else {
            if (dMax < 0) {
              if (dMin <= dMax) {
                result.append(F.CRealsRange);
              } else {
                result.append(F.List(F.CNInfinity, S.Less, lessMax, F.Tan(max)));
                result.append(F.List(F.Tan(min), lessMin, S.Less, F.CInfinity));
              }
            } else {
              result.append(F.List(F.Tan(min), lessMin, lessMax, F.Tan(max)));
            }
          }
        }
      }
      return true;
    });
  }

  public static IAST tanh(final IAST ast) {
    return mutableProcessorConditions(ast, (min, lessMin, lessMax, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.List(F.Tanh(min), lessMin, lessMax, F.Tanh(max)));
        return true;
      }
      return false;
    });
  }

  /**
   * Appends the given expression to the list, if it is not {@link S#Indeterminate} (NaN).
   * 
   * @param list the list to add the expression to
   * @param expr the expression to append
   */
  private static void appendWithoutNaN(IASTAppendable list, IExpr expr) {
    if (!expr.isIndeterminate()) {
      list.append(expr);
    }
  }

  /**
   * Test if the product of two interval ends is reached: both ends are closed, or a closed end
   * <code>0</code> alone gives the product <code>0</code>.
   */
  private static boolean isClosedProduct(IExpr end1, IBuiltInSymbol symbol1, IExpr end2,
      IBuiltInSymbol symbol2) {
    final boolean closed1 = symbol1 == S.LessEqual;
    final boolean closed2 = symbol2 == S.LessEqual;
    return (closed1 && (closed2 || end1.isZero())) || (closed2 && end2.isZero());
  }

  public static IExpr times(final IAST ast1, final IAST ast2) {

    IAST interval1 = normalize(ast1);
    IAST interval2 = normalize(ast2);
    if (interval1.isPresent() && interval2.isPresent()) {
      final EvalEngine engine = EvalEngine.get();
      IASTAppendable result = F.IntervalDataAlloc(interval1.size() * interval2.size());
      for (int i = 1; i < interval1.size(); i++) {
        IAST list1 = (IAST) interval1.get(i);
        IExpr min1 = list1.arg1();
        IBuiltInSymbol sMin1 = (IBuiltInSymbol) list1.arg2();
        IBuiltInSymbol sMax1 = (IBuiltInSymbol) list1.arg3();
        IExpr max1 = list1.arg4();

        for (int j = 1; j < interval2.size(); j++) {
          IAST list2 = (IAST) interval2.get(j);
          IExpr min2 = list2.arg1();
          IBuiltInSymbol sMin2 = (IBuiltInSymbol) list2.arg2();
          IBuiltInSymbol sMax2 = (IBuiltInSymbol) list2.arg3();
          IExpr max2 = list2.arg4();

          // a product 0*Infinity is Indeterminate and ignored
          IExpr[] products = {min1.times(min2), min1.times(max2), max1.times(min2),
              max1.times(max2)};
          boolean[] closed = {isClosedProduct(min1, sMin1, min2, sMin2),
              isClosedProduct(min1, sMin1, max2, sMax2), isClosedProduct(max1, sMax1, min2, sMin2),
              isClosedProduct(max1, sMax1, max2, sMax2)};
          int minIndex = extremeIndex(products, false, engine);
          int maxIndex = extremeIndex(products, true, engine);
          if (minIndex < 0 || maxIndex < 0) {
            return F.NIL;
          }
          IExpr minVal = products[minIndex];
          IExpr maxVal = products[maxIndex];
          IBuiltInSymbol left =
              !minVal.isNegativeInfinity() && isClosedValue(minVal, products, closed) ? S.LessEqual
                  : S.Less;
          IBuiltInSymbol right =
              !maxVal.isInfinity() && isClosedValue(maxVal, products, closed) ? S.LessEqual
                  : S.Less;
          IAST list = F.List(minVal, left, right, maxVal);
          result.append(list);
        }
      }
      return result;
    }
    return F.NIL;
  }

  // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
  public static IExpr times(final IExpr scalar, final IAST ast2) {
    IAST interval2 = normalize(ast2);
    if (scalar.isRealResult() && interval2.isPresent()) {
      IASTAppendable result = F.IntervalDataAlloc(interval2.size());
      for (int j = 1; j < interval2.size(); j++) {
        IAST list2 = (IAST) interval2.get(j);
        IExpr min2 = list2.arg1();
        IExpr max2 = list2.arg4();
        // CPD-ON
        IExpr min = scalar.times(min2);
        IExpr max = scalar.times(max2);
        IAST list;
        if (min.greaterThan(max).isTrue()) {
          list = F.List( //
              max, //
              list2.arg3(), //
              list2.arg2(), //
              min);
        } else {
          list = F.List( //
              min, //
              list2.arg2(), //
              list2.arg3(), //
              max);
        }
        result.append(list);
      }
      return result;
    }
    return F.NIL;
  }

  private static IBuiltInSymbol toggle(IExpr value, IBuiltInSymbol symbol) {
    if (symbol == S.Less) {
      if (value.isInfinity() || value.isNegativeInfinity()) {
        return S.Less;
      }
      return S.LessEqual;
    }
    if (symbol == S.LessEqual) {
      return S.Less;
    }
    return symbol;
  }

  /**
   * Convert the <code>logicOrDomainExpr</code> to a {@link F#IntervalData(IAST...)} expression.
   * 
   * @param logicOrDomainExpr the logical expression or domain expression to convert
   * @param engine the evaluation engine
   * @return an {@link F#IntervalData(IAST...)} expression representing the interval data, or
   *         {@link F#NIL} if the conversion is not applicable or fails.
   */
  public static IExpr toIntervalData(IExpr logicOrDomainExpr, EvalEngine engine) {
    return toIntervalData(logicOrDomainExpr, S.Nonexistent, engine, false);
  }

  /**
   * Convert the <code>logicOrDomainExpr</code> to a {@link F#IntervalData(IAST...)} expression.
   * 
   * 
   * @param logicOrDomainExpr the logical expression or domain expression to convert
   * @param variable the variable to use in the conversion, if applicable
   * @param engine the evaluation engine
   * @param listAsAnd if {@link S#List} expressions should be treated as {@link S#And} expressions
   *        when converting to interval
   * @return an {@link F#IntervalData(IAST...)} expression representing the interval data, or
   *         {@link F#NIL} if the conversion is not applicable or fails.
   */
  public static IAST toIntervalData(final IExpr logicOrDomainExpr, final IExpr variable,
      final EvalEngine engine, boolean listAsAnd) {
    if (logicOrDomainExpr.isASTSizeGE(S.Or, 2)) {
      IAST orAST = (IAST) logicOrDomainExpr;
      if (orAST.argSize() == 1) {
        return toIntervalData(orAST.arg1(), variable, engine, false);
      }
      IASTAppendable orInterval = F.ast(S.Or, orAST.argSize());
      for (int i = 1; i < orAST.size(); i++) {
        IAST temp = toIntervalData(orAST.get(i), variable, engine, false);
        if (temp.isNIL()) {
          return F.NIL;
        }
        orInterval.append(temp);
      }
      return IntervalDataSym.intervalDataUnion(orInterval, engine);
    } else if (logicOrDomainExpr.isASTSizeGE(S.And, 2)
        || (listAsAnd && logicOrDomainExpr.isASTSizeGE(S.List, 2))) {
      IAST andAST = (IAST) logicOrDomainExpr;
      if (andAST.argSize() == 1) {
        return toIntervalData(andAST.arg1(), variable, engine, false);
      }
      // IASTAppendable list = F.ast(S.IntervalData, andAST.argSize());
      // for (int i = 1; i < andAST.size(); i++) {
      // IExpr temp = toIntervalData(andAST.get(i), variable, engine);
      // if (temp.isNIL()) {
      // return F.NIL;
      // }
      // list.append(temp);
      // }
      IExpr andInterval = andAST.mapThread(x -> toIntervalData(x, variable, engine, false));
      if (andInterval.isASTSizeGE(S.And, 3) || (listAsAnd && andInterval.isASTSizeGE(S.List, 3))) {
        return IntervalDataSym.intervalDataIntersection((IAST) andInterval, engine);
      }
    } else if (logicOrDomainExpr.isNot()) {
      IAST notAST = (IAST) logicOrDomainExpr;
      IExpr interval = toIntervalData(notAST.arg1(), variable, engine, false);
      if (interval.isIntervalData()) {
        return IntervalDataSym.intervalDataComplement(reals(), (IAST) interval, engine);
      }
    } else if (logicOrDomainExpr.isRelationalBinary()) {
      final IAST reducedIntervalData =
          ReduceVariableIntervalSet.reduce((IAST) logicOrDomainExpr, variable, false, engine);
      if (reducedIntervalData.isPresent()) {
        return reducedIntervalData;
      } else {
        return relationToIntervalSet((IAST) logicOrDomainExpr, variable);
      }
    } else if (logicOrDomainExpr.isRelational()) {
      return relationToIntervalSet((IAST) logicOrDomainExpr, variable);
    } else if (logicOrDomainExpr == S.Reals) {
      return F.CRealsIntervalData;
    }
    return F.NIL;
  }

  public static void extractIntervalData(final IASTAppendable remainingInequations,
      final IAST variables, Map<IExpr, IAST> intervalDataMap, final EvalEngine engine,
      boolean listAsAnd) {
    int i = 1;
    while (i < remainingInequations.size()) {
      IExpr expr = remainingInequations.get(i);
      IExpr remainingExpr = extractFromExpr(expr, variables, intervalDataMap, engine, listAsAnd);

      if (remainingExpr.isTrue()) {
        // Expression fully transformed into interval(s); safely discard.
        remainingInequations.remove(i);
      } else {
        // Only partially extracted (or not extracted at all); update the list.
        remainingInequations.set(i, remainingExpr);
        i++;
      }
    }
  }

  /**
   * Recursively attempts to extract interval data for the given variables. * @param expr the
   * expression to extract intervals from
   * 
   * @param variables the target variables
   * @param intervalDataMap the map gathering variable boundary definitions
   * @param engine the evaluation engine
   * @param listAsAnd treat List as And during descent
   * @return S.True if the expression was fully consumed into the interval map, otherwise the
   *         unconsumed leftovers
   */
  private static IExpr extractFromExpr(IExpr expr, IAST variables, Map<IExpr, IAST> intervalDataMap,
      EvalEngine engine, boolean listAsAnd) {
    // Try to extract the entire expression for a specific variable
    for (int v = 1; v < variables.size(); v++) {
      IExpr var = variables.get(v);
      IAST interval = toIntervalData(expr, var, engine, listAsAnd);
      if (interval.isPresent()) {
        if (!isNumericFunctionInterval(expr, interval)) {
          return expr;
        }
        IAST existing = intervalDataMap.get(var);
        if (existing != null) {
          intervalDataMap.put(var, intersection(existing, interval, engine));
        } else {
          intervalDataMap.put(var, interval);
        }
        return S.True;
      }
    }

    // If expression is an And or List, process its arguments recursively
    if (expr.isAnd() || (listAsAnd && expr.isList())) {
      IAST ast = (IAST) expr;
      IASTAppendable newAst = ast.isAnd() ? F.ast(S.And, ast.argSize()) : F.ListAlloc(ast.size());
      boolean changed = false;

      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = ast.get(i);
        IExpr rem = extractFromExpr(arg, variables, intervalDataMap, engine, listAsAnd);

        if (rem.isTrue()) {
          changed = true;
        } else if (rem.isPresent() && !rem.equals(arg)) {
          if (rem.isAST(ast.head())) {
            newAst.appendArgs((IAST) rem); // Flatten nested components
          } else {
            newAst.append(rem);
          }
          changed = true;
        } else {
          newAst.append(arg);
        }
      }

      if (changed) {
        if (newAst.argSize() == 0) {
          return S.True;
        }
        if (newAst.argSize() == 1 && ast.isAnd()) {
          return newAst.arg1(); // Cleanly return the single element instead of And(x)
        }
        return newAst;
      }
    }

    return expr;
  }

  private static boolean isNumericFunctionInterval(IExpr expr, IAST interval) {
    if (interval.isIntervalData()) {
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        if (!list.arg1().isNumericFunction() && !list.arg1().isDirectedInfinity()) {
          return false; // Not a numeric interval, skip
        }
        if (!list.arg4().isNumericFunction() && !list.arg4().isDirectedInfinity()) {
          return false; // Not a numeric interval, skip
        }
      }
      return true;
    }
    return false;
  }

  /**
   * Convert an interval set with only one sub-interval to a single point if the first value of the
   * sub-interval list equals the fourth value of the sub-interval list.
   * 
   * @param interval the interval to convert
   * @return the single point if the interval is a single point, otherwise {@link F#NIL}
   */
  public static IExpr toSinglePoint(IAST interval) {
    if (interval.isIntervalData() && interval.argSize() == 1) {
      IAST list4 = (IAST) interval.first();
      if (list4.arg1().equals(list4.arg4())) {
        return list4.arg1();
      }
    }
    return F.NIL;
  }



  public static IAST union(final IAST interval1, final IAST interval2) {
    return union(interval1, interval2, EvalEngine.get());
  }

  public static IAST union(final IAST interval1, final IAST interval2, EvalEngine engine) {
    IASTAppendable result = F.IntervalDataAlloc(interval1.argSize() + interval2.argSize());
    result.appendArgs(interval1);
    result.appendArgs(interval2);

    IAST normalized = normalize(result, engine);
    return normalized.orElse(result);
  }

  /**
   * Determine the sign of an interval. Return 1 if the interval is strictly positive, -1 if the
   * interval is strictly negative, and Integer.MIN_VALUE if the interval straddles zero or if the
   * sign is indeterminate.
   * 
   * @param intervalAST an interval represented as an AST, expected to be in the form of
   *        {@link F#IntervalData(IExpr)}
   * @param engine the evaluation engine used to evaluate the bounds of the interval
   * @return 1 if the interval is strictly positive, -1 if the interval is strictly negative, and
   *         Integer.MIN_VALUE if the interval straddles zero or if the sign is indeterminate.
   */
  public static int sign(IAST intervalAST, EvalEngine engine) {
    boolean allPos = true;
    boolean allNeg = true;
    for (int i = 1; i <= intervalAST.argSize(); i++) {
      IAST bounds = (IAST) intervalAST.get(i);
      if (bounds.isAST(S.List, 5)) {
        if (!engine.evaluate(F.Greater(bounds.arg1(), F.C0)).isTrue())
          allPos = false;
        if (!engine.evaluate(F.Less(bounds.arg4(), F.C0)).isTrue())
          allNeg = false;
      } else {
        // wrong interval format
        allPos = false;
        allNeg = false;
        break;
      }
    }
    if (allPos)
      return 1;
    if (allNeg)
      return -1;
    return Integer.MIN_VALUE; // intervals that straddle 0 have an indeterminate sign
  }
}
