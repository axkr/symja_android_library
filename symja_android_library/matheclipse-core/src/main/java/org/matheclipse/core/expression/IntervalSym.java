package org.matheclipse.core.expression;

import java.util.Comparator;
import java.util.function.Predicate;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.EvalFlags;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IExpr.COMPARE_TERNARY;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;

public class IntervalSym {
  /**
   * The evaluation flag for normalized intervals. Normalized intervals are sorted and overlapping
   * intervals are merged.
   */
  private static final Flag INTERVAL_NORMALIZED = Flag.BUILT_IN_EVALED;

  /**
   * IExprProcessor interface method boolean process (IExpr min, IExpr max, IASTAppendable result,
   * int index), return true or false;
   */
  @FunctionalInterface
  private interface IExprProcessor {
    /**
     * Append the transformed interval part <code>[min, max]</code> to the result.
     *
     * @param min minimum limit of a single interval part
     * @param max maximum limit of a single interval part
     * @param result the resulting list of interval parts
     * @param index
     * @return <code>true</code> if a new interval could be appended to result; <code>false</code>
     *         otherwise.
     */
    boolean apply(IExpr min, IExpr max, IASTAppendable result, int index);
  }

  private static final Comparator<IExpr> INTERVAL_COMPARATOR = new Comparator<IExpr>() {
    @Override
    public int compare(IExpr o1, IExpr o2) {
      if (o1.first().equals(o2.first())) {
        if (o1.second().equals(o2.second())) {
          return 0;
        }
        return (o1.second().greater(o2.second()).isTrue()) ? 1 : -1;
        // return (S.Greater.ofQ(o1.second(), o2.second())) ? 1 : -1;
      }
      return (o1.first().greater(o2.first()).isTrue()) ? 1 : -1;
      // return (S.Greater.ofQ(o1.first(), o2.first())) ? 1 : -1;
    }
  };

  public static IExpr abs(final IAST ast) {
    IAST interval = normalize(ast);
    if (interval.isPresent()) {
      IASTAppendable result = F.IntervalAlloc(interval.size());
      EvalEngine engine = EvalEngine.get();
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        IExpr min = list.arg1();
        IExpr max = list.arg2();
        if (min.isRealResult() && max.isRealResult()) {
          result.append(F.list(mig(min, max, engine), mag(min, max, engine)));
        } else {
          return F.NIL;
        }
      }
      return result;
    }
    return F.NIL;
  }

  public static IExpr arccos(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.CN1) && engine.evalLessEqual(max, F.C1)) {
        result.append(index, F.list(F.ArcCos(max), F.ArcCos(min)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arccosh(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.C1) && engine.evalLessEqual(max, F.CInfinity)) {
        result.append(index, F.list(F.ArcCosh(min), F.ArcCosh(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arccot(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        result.append(F.list(F.ArcCot(min), F.ArcCot(max)));
        return true;
      }
      return false;
    }, (min, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        result.append(F.list(F.CNPiHalf, F.ArcCot(min)));
        result.append(F.list(F.ArcCot(max), F.CPiHalf));
        return true;
      }
      return false;
    }, (min, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
        result.append(F.list(F.ArcCot(min), F.ArcCot(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arcsin(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.CN1) && engine.evalLessEqual(max, F.C1)) {
        result.append(index, F.list(F.ArcSin(min), F.ArcSin(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arcsinh(final IAST ast) {
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.list(F.ArcSinh(min), F.ArcSinh(max)));
        return true;
      }
      return false;
    });
  }


  public static IExpr arctan(final IAST ast) {
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.list(F.ArcTan(min), F.ArcTan(max)));
        return true;
      }
      return false;
    });
  }

  /**
   * <code>EllipticE(m)</code> is real and decreasing for <code>m &lt;= 1</code>; the result is the
   * exact image of the interval.
   */
  public static IExpr ellipticE(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult() && engine.evalLessEqual(max, F.C1)) {
        result.append(index, F.list(F.EllipticE(max), F.EllipticE(min)));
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
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult() && engine.evalLess(max, F.C1)) {
        result.append(index, F.list(F.EllipticK(min), F.EllipticK(max)));
        return true;
      }
      return false;
    });
  }

  public static IExpr arctanh(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.CN1) && engine.evalLessEqual(max, F.C1)) {
        result.append(index, F.list(F.ArcTanh(min), F.ArcTanh(max)));
        return true;
      }
      return false;
    });
  }

  /**
   * Converts a potentially disjoint multi-part interval into a single bounding box (hull).
   * 
   * @param interval the IAST interval to bound
   * @return a single continuous Interval AST, or F.NIL
   */
  public static IAST boundingBox(IAST interval) {
    if (!interval.isPresent()) {
      return F.NIL;
    }
    if (interval.isInterval() && interval.argSize() > 1) {
      IExpr minVal = min(interval);
      IExpr maxVal = max(interval);
      if (minVal.isPresent() && maxVal.isPresent()) {
        return IntervalSym.of(F.eval(minVal), F.eval(maxVal));
      }
      return F.NIL;
    }
    if (!interval.isAST1() || !interval.arg1().isList2()) {
      // Interval() has no bounds
      return F.NIL;
    }
    IAST list = (IAST) interval.arg1();
    IExpr arg1 = list.arg1();
    IExpr arg2 = list.arg2();
    if (arg1.isReal() && arg2.isReal()) {
      if (((IReal) arg1).isGT((IReal) arg2)) {
        return IntervalSym.of(arg2, arg1);
      }
      return IntervalSym.of(arg1, arg2);
    }
    return IntervalSym.of(F.eval(arg1), F.eval(arg2));
  }

  /**
   * Converts a potentially disjoint multi-part interval into a single bounding box (hull).
   * 
   * @param expr the IExpr to bound
   * @return a single continuous Interval IExpr, or F.NIL
   */
  public static IExpr boundingBox(IExpr expr) {
    if (!expr.isPresent()) {
      return F.NIL;
    }
    if (expr.isInterval()) {
      return boundingBox((IAST) expr);
    }
    return expr;
  }

  public static IAST cos(final IAST ast) {
    return sinOrCos(ast, false);
  }

  // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
  public static IAST cosh(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          result.append(F.list(F.Cosh(min), F.Cosh(max)));
          // CPD-ON
        } else if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          result.append(F.list(F.C1, F.Max(F.Cosh(min), F.Cosh(max))));
        } else if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
          result.append(F.list(F.Cosh(min), F.Cosh(max)));
        }
        return true;
      }
      return false;
    });
  }

  // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
  public static IAST cot(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      IAST difference = F.Subtract(max, min);
      if (engine.evalGreaterEqual(difference, S.Pi)) {
        result.append(F.list(F.CNInfinity, F.CInfinity));
      } else {
        double dMin = engine.evalDouble(F.Cot(min));
        // CPD-ON
        double dMax = engine.evalDouble(F.Cot(max));
        if (engine.evalLessEqual(difference, F.CPiHalf)) {
          // difference <= 1/2*Pi
          if (dMin < 0) {
            if (dMax >= 0) {
              result.append(F.list(F.CNInfinity, F.Cot(min)));
              result.append(F.list(F.Cot(max), F.CInfinity));
            } else {
              result.append(F.list(F.Cot(max), F.Cot(min)));
            }
          } else {
            result.append(F.list(F.Cot(min), F.Cot(max)));
          }
        } else { // difference between {Pi/2, Pi}
          if (dMin >= 0) {
            if (dMax < 0) {
              result.append(F.list(F.CNInfinity, F.Cot(max)));
              result.append(F.list(F.Cot(min), F.CInfinity));
            // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
            } else {
              if (dMin < dMax) {
                result.append(F.list(F.CNInfinity, F.Cot(min)));
                result.append(F.list(F.Cot(max), F.CInfinity));
              } else {
                result.append(F.list(F.CNInfinity, F.CInfinity));
              }
            }
          } else {
          // CPD-ON
            if (dMax < 0) {
              if (dMin < dMax) {
                result.append(F.list(F.Cot(max), F.CInfinity));
                result.append(F.list(F.CNInfinity, F.Cot(min)));
              } else {
                result.append(F.list(F.CNInfinity, F.CInfinity));
              }
            // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
            } else {
              // dMin < 0 <= dMax: the interval crosses a single pole (Cot is decreasing, so the
              // value can only "increase" across a pole). The image splits into two rays with a
              // gap (Cot(min), Cot(max)); it only fills the whole line when Cot(min) >= Cot(max).
              if (dMin < dMax) {
                result.append(F.list(F.CNInfinity, F.Cot(min)));
                result.append(F.list(F.Cot(max), F.CInfinity));
              } else {
                result.append(F.list(F.CNInfinity, F.CInfinity));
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
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        // Coth is decreasing on (0, Infinity) with a pole at 0: Coth(0+) -> +Infinity.
        result.append(F.list(F.Coth(max), min.isZero() ? F.CInfinity : F.Coth(min)));
        return true;
      }
      return false;
    }, (min, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        result.append(F.list(F.CNInfinity, F.Coth(min)));
        if (!max.isZero()) {
          // an end at 0 only adds the limit -Infinity from the left
          result.append(F.list(F.Coth(max), F.CInfinity));
        }
        return true;
      }
      return false;
    }, (min, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
        result.append(F.list(F.Coth(min), F.Coth(max)));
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
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        // Csch is decreasing on (0, Infinity) with a pole at 0: Csch(0+) -> +Infinity.
        result.append(F.list(F.Csch(max), min.isZero() ? F.CInfinity : F.Csch(min)));
        return true;
      }
      return false;
    }, (min, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
        result.append(F.list(F.CNInfinity, F.Csch(min)));
        if (!max.isZero()) {
          // an end at 0 only adds the limit -Infinity from the left
          result.append(F.list(F.Csch(max), F.CInfinity));
        }
        return true;
      }
      return false;
    }, (min, max, result, index) -> {
      if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
        result.append(F.list(F.Csch(min), F.Csch(max)));
        return true;
      }
      return false;
    });
  }

  private static Apfloat[] interval(Apfloat x) {
    FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
    return new Apfloat[] {h.nextDown(x), h.nextUp(x)};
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
      IASTAppendable result = F.IntervalAlloc(normalizedInterval.size());
      for (int i = 1; i < normalizedInterval.size(); i++) {
        IAST list = (IAST) normalizedInterval.get(i);
        if (list.arg1().isRealResult() && list.arg2().isRealResult()) {
          if (list.arg1().isNegativeResult()) {
            if (list.arg2().isNegativeResult()) {
              result.append(F.list(list.arg1().inverse(), list.arg2().inverse()));
            } else {
              result.append(F.list(F.CNInfinity, list.arg1().inverse()));
              if (!list.arg2().isZero()) {
                result.append(F.list(list.arg2().inverse(), F.CInfinity));
              }
            }
          } else {
            if (list.arg1().isZero()) {
              if (list.arg2().isZero()) {
                result.append(F.list(F.CNInfinity, F.CInfinity));
              } else {
                result.append(F.list(list.arg2().inverse(), F.CInfinity));
              }
            } else {
              result.append(F.list(list.arg1().inverse(), list.arg2().inverse()));
            }
          }
        } else {
          return F.NIL;
        }
      }
      normalizedInterval = normalize(result);
      if (normalizedInterval.isPresent()) {
        return normalizedInterval;
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Map an interval through a reciprocal function like <code>ArcSec(x) == ArcCos(1/x)</code>: the
   * function <code>function</code> is applied to <code>1 / interval</code>.
   *
   * @param function the function of the reciprocal argument
   * @param interval the interval
   * @param engine the evaluation engine
   * @return the image interval or {@link F#NIL} if the function doesn't map the reciprocal interval
   */
  public static IExpr ofReciprocal(ISymbol function, final IAST interval, EvalEngine engine) {
    IAST reciprocal = inverse(interval);
    if (reciprocal.isPresent()) {
      IExpr result = engine.evaluate(F.unaryAST1(function, reciprocal));
      if (result.isInterval()) {
        return result;
      }
    }
    return F.NIL;
  }

  /**
   * The rectangle <code>{reMin, reMax, imMin, imMax}</code> covered by
   * <code>CenteredInterval(c, r)</code>, a real or complex number or the bounding box of a real
   * <code>Interval</code>.
   *
   * @param expr the expression
   * @param engine the evaluation engine
   * @return <code>null</code> if <code>expr</code> has no numeric rectangle
   */
  public static IExpr[] rectangle(IExpr expr, EvalEngine engine) {
    if (expr.isAST(S.CenteredInterval, 3)) {
      IExpr center = expr.first();
      IExpr radius = expr.second();
      if (!center.isNumericFunction(true) || !radius.isNumericFunction(true)) {
        return null;
      }
      IExpr reCenter = engine.evaluate(F.Re(center));
      IExpr imCenter = engine.evaluate(F.Im(center));
      IExpr reRadius = engine.evaluate(F.Abs(F.Re(radius)));
      IExpr imRadius = engine.evaluate(F.Abs(F.Im(radius)));
      if (reCenter.isRealResult() && imCenter.isRealResult() && reRadius.isRealResult()
          && imRadius.isRealResult()) {
        return new IExpr[] {engine.evaluate(F.Subtract(reCenter, reRadius)),
            engine.evaluate(F.Plus(reCenter, reRadius)),
            engine.evaluate(F.Subtract(imCenter, imRadius)),
            engine.evaluate(F.Plus(imCenter, imRadius))};
      }
      return null;
    }
    if (expr.isInterval()) {
      IAST interval = normalize((IAST) expr);
      if (interval.isPresent() && interval.argSize() > 0) {
        IExpr min = interval.first().first();
        IExpr max = interval.last().second();
        if (min.isRealResult() && max.isRealResult()) {
          return new IExpr[] {min, max, F.C0, F.C0};
        }
      }
      return null;
    }
    if (expr.isNumericFunction(true)) {
      IExpr re = engine.evaluate(F.Re(expr));
      IExpr im = engine.evaluate(F.Im(expr));
      if (re.isRealResult() && im.isRealResult()) {
        return new IExpr[] {re, re, im, im};
      }
    }
    return null;
  }

  /**
   * Test if the rectangle <code>inner</code> lies inside the rectangle <code>outer</code>.
   *
   * @param outer <code>{reMin, reMax, imMin, imMax}</code>
   * @param inner <code>{reMin, reMax, imMin, imMax}</code>
   * @param engine the evaluation engine
   */
  public static boolean rectangleContains(IExpr[] outer, IExpr[] inner, EvalEngine engine) {
    return engine.evalLessEqual(outer[0], inner[0]) && engine.evalLessEqual(inner[1], outer[1])
        && engine.evalLessEqual(outer[2], inner[2]) && engine.evalLessEqual(inner[3], outer[3]);
  }

  /**
   * The part of <code>CenteredInterval(c, r)</code> on the real axis as an <code>Interval</code>.
   *
   * @param expr a <code>CenteredInterval(c, r)</code> expression
   * @param realOnly if <code>true</code> only a centered interval without imaginary extent is
   *        converted
   * @param engine the evaluation engine
   * @return {@link F#NIL} if <code>expr</code> isn't a numeric centered interval
   */
  public static IAST centeredToInterval(IExpr expr, boolean realOnly, EvalEngine engine) {
    if (expr.isAST(S.CenteredInterval, 3)) {
      IExpr[] rect = rectangle(expr, engine);
      if (rect != null) {
        if (realOnly && !(rect[2].isZero() && rect[3].isZero())) {
          return F.NIL;
        }
        if (engine.evalLessEqual(rect[2], F.C0) && engine.evalLessEqual(F.C0, rect[3])) {
          return F.Interval(F.list(rect[0], rect[1]));
        }
        return F.CEmptyInterval;
      }
    }
    return F.NIL;
  }

  private static boolean isNormalized(final IAST interval) {
    return interval.hasFlag(Flag.BUILT_IN_EVALED);
  }

  public static IAST log(final IAST ast) {
    if (ast.size() == 1 && ast.isInterval()) {
      return F.CEmptyIntervalData;
    }
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isNonNegativeResult() && max.isNonNegativeResult()) {
        min = S.Log.of(engine, min);
        max = S.Log.of(engine, max);
        result.append(index, F.list(min, max));
        return true;
      }
      return false;
    });
  }

  /**
   * The absolute value of the magnitude of an interval.
   *
   * @param inf infimum
   * @param sup supremum
   * @param engine
   * @return
   */
  private static IExpr mag(IExpr inf, IExpr sup, EvalEngine engine) {
    if (engine.evalGreaterEqual(inf, F.C0)) {
      // inf >= 0
      return sup;
    } else if (engine.evalLessEqual(sup, F.C0)) {
      // sup <= 0
      return inf.negate();
    }
    return F.Max(inf.negate(), sup);
  }

  /**
   * @param symbol
   * @param ast
   * @return
   */
  public static IExpr mapSymbol(ISymbol symbol, final IAST ast) {
    IAST interval = normalize(ast);
    if (interval.isPresent()) {
      IASTAppendable result = F.IntervalAlloc(interval.size());
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        IExpr min = list.arg1();
        IExpr max = list.arg2();
        if (min.isRealResult() && max.isRealResult()) {
          result.append(F.list(F.unaryAST1(symbol, min), F.unaryAST1(symbol, max)));
        } else {
          return F.NIL;
        }
      }
      return result;
    }
    return F.NIL;
  }

  public static IExpr max(final IAST ast) {
    return normalize(ast).ifPresent(//
        interval -> F.eval(F.mapFunction(S.Max, (IAST) interval, list -> list.second())));
  }

  private static IExpr maximum(IExpr value1, IExpr value2, EvalEngine engine) {
    final IExpr v1 = engine.evaluate(value1);
    final IExpr v2 = engine.evaluate(value2);
    if (v1.greaterEqual(v2).isTrue()) {
      return v1;
    }
    if (v2.greater(v1).isTrue()) {
      return v2;
    }
    return F.NIL;
  }

  /**
   * The absolute value of the mignitude of an interval.
   *
   * @param inf infimum
   * @param sup supremum
   * @param engine
   * @return
   */
  private static IExpr mig(IExpr inf, IExpr sup, EvalEngine engine) {
    if (engine.evalGreater(inf, F.C0)) {
      // inf > 0
      return inf;
    } else if (engine.evalLess(sup, F.C0)) {
      // sup < 0
      return sup.negate();
    }
    return F.C0;
  }

  public static IExpr min(final IAST ast) {
    return normalize(ast).ifPresent(//
        interval -> F.eval(F.mapFunction(S.Min, (IAST) interval, list -> list.first())));
  }

  private static IExpr minimum(IExpr value1, IExpr value2, EvalEngine engine) {
    IExpr v1 = engine.evaluate(value1);
    IExpr v2 = engine.evaluate(value2);
    if (v1.lessEqual(v2).isTrue()) {
      return v1;
    }
    if (v2.less(v1).isTrue()) {
      return v2;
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
          IASTAppendable result = F.IntervalAlloc(interval.size());
          for (int i = 1; i < interval.size(); i++) {
            IAST list = (IAST) interval.get(i);
            IExpr min = list.arg1();
            IExpr max = list.arg2();

            boolean processed = false;
            for (IExprProcessor processor : processors) {
              processed = processor.apply(min, max, result, i);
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

  /**
   * Test if every argument of <code>ast</code> is an <code>Interval</code> whose segments
   * <code>{min, max}</code> have real bounds.
   *
   * @param ast the function call with the intervals as arguments
   */
  public static boolean isRealIntervalArgs(final IAST ast) {
    for (int i = 1; i < ast.size(); i++) {
      if (!ast.get(i).isInterval()) {
        return false;
      }
      IAST interval = (IAST) ast.get(i);
      for (int j = 1; j < interval.size(); j++) {
        if (!interval.get(j).isList2()) {
          return false;
        }
        IAST list1 = (IAST) interval.get(j);
        if (!list1.arg1().isRealResult() || !list1.arg2().isRealResult()) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * The list of intervals are sorted and overlapping intervals are merged.
   *
   * @param intervalList
   * @return <code>F.NIL</code> if the interval could not be normalized
   */
  public static IAST normalize(final IAST intervalList) {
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
    return F.NIL;
  }

  /**
   * The list of intervals are sorted and overlapping intervals are merged.
   *
   * @param intervalList
   * @param engine
   * @return <code>F.NIL</code> if the interval could not be normalized
   */
  public static IAST normalize(final IAST intervalList, EvalEngine engine) {
    try {
      if (!intervalList.isAST(S.Interval)) {
        return F.Interval(F.List(intervalList, intervalList));
      }
      IASTAppendable result = intervalList.copyAppendable();
      boolean evaled = false;
      for (int i = 1; i < intervalList.size(); i++) {
        IAST temp = normalizeArgument(intervalList.get(i), engine);
        if (temp.isPresent()) {
          evaled = true;
          result.set(i, temp);
        }
      }
      if (EvalAttributes.sort(result, INTERVAL_COMPARATOR)) {
        evaled = true;
      }
      if (result.size() > 2) {
        int j = 1;
        IAST list1 = (IAST) result.arg1();
        IExpr min1 = list1.arg1();
        IExpr max1 = list1.arg2();
        int i = 2;
        while (i < result.size()) {
          IAST list2 = (IAST) result.get(i);
          IExpr min2 = list2.arg1();
          IExpr max2 = list2.arg2();
          if (min2.lessEqual(max1).isTrue()) {
            if (max2.lessEqual(max1).isTrue()) {
              evaled = true;
              result.remove(i);
            } else {
              evaled = true;
              result.remove(i);
              list1 = F.list(min1, max2);
              max1 = max2;
            }
          } else {
            result.set(j++, list1);
            list1 = list2;
            min1 = min2;
            max1 = max2;
            i++;
          }
        }
        result.set(j, list1);
      }
      if (evaled) {
        result.addFlag(INTERVAL_NORMALIZED);
        // result.builtinEvaled();
        return result;
      }
      if (intervalList instanceof IASTMutable) {
        intervalList.addFlag(INTERVAL_NORMALIZED);
        // intervalList.builtinEvaled();
        if (EvalAttributes.sort((IASTMutable) intervalList, INTERVAL_COMPARATOR)) {
          return intervalList;
        }
      }
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      // The expression `1` is not a valid interval.
      String str = Errors.getMessage("nvld", F.list(intervalList), engine);
      throw new ArgumentTypeException(str);
    }
  }

  /**
   * If the argument is a list of 2 elements, try sorting the elements. If the argument is not a
   * list return a new <code>{argOfIntervalList, argOfIntervalList]</code>
   *
   * @param arg
   * @param engine
   * @return
   */
  private static IAST normalizeArgument(final IExpr arg, final EvalEngine engine)
      throws ArgumentTypeException {
    if (arg.isList()) {
      if (arg.size() == 3) {
        IAST list = (IAST) arg;
        IExpr arg1 = list.arg1();
        IExpr arg2 = list.arg2();
        if (arg1.isReal() && arg2.isReal()) {
          if (arg1.greaterThan(arg2).isTrue()) {
            return F.list(arg2, arg1);
          }
          return F.NIL;
        }
        IExpr min = arg1.isNumber() ? arg1 : engine.evaluate(arg1);
        IExpr max = arg2.isNumber() ? arg2 : engine.evaluate(arg2);
        if (min.isRealResult() && max.isRealResult()) {
          if (min.greaterThan(max).isTrue()) {
            return F.list(max, min);
          }
        }
        return F.NIL;
      }
      // The expression `1` is not a valid interval.
      String str = Errors.getMessage("nvld", F.list(arg), engine);
      throw new ArgumentTypeException(str);
    }
    if (arg instanceof INum) {
      if (arg instanceof ApfloatNum) {
        Apfloat apfloat = ((ApfloatNum) arg).fApfloat;
        Apfloat[] values = interval(apfloat);
        return F.list(F.num(values[0]), //
            F.num(values[1]));
      }
      double value = ((IReal) arg).doubleValue();
      return F.list(F.num(Math.nextDown(value)), //
          F.num(Math.nextUp(value)));
    }
    if (!arg.isNumericFunction(true) && !arg.isInfinity() && !arg.isNegativeInfinity()) {
      // a symbolic point like Interval(x) stays as it is
      return F.NIL;
    }
    return F.list(arg, arg);
  }

  /**
   * Creates a Symja {@code Interval({min, max})} AST that backs an AccumBounds.
   *
   * @param min lower bound
   * @param max upper bound
   * @return {@code Interval({min, max})}
   */
  public static IAST of(IExpr min, IExpr max) {
    return F.Interval(F.list(min, max));
  }

  // CPD-OFF interval plus and times share the bound loop, only the pair operation differs
  public static IExpr plus(final IAST ast1, final IAST ast2) {
    IAST interval1 = normalize(ast1);
    IAST interval2 = normalize(ast2);
    if (interval1.isPresent() && interval2.isPresent()) {
      IASTAppendable result = F.IntervalAlloc(interval1.size() * interval2.size());
      for (int i = 1; i < interval1.size(); i++) {
        IAST list1 = (IAST) interval1.get(i);
        IExpr min1 = list1.arg1();
        IExpr max1 = list1.arg2();

        for (int j = 1; j < interval2.size(); j++) {
          IAST list2 = (IAST) interval2.get(j);
          IExpr min2 = list2.arg1();
          IExpr max2 = list2.arg2();

          IAST list = F.list(min1.plus(min2), //
              max1.plus(max2));
          result.append(list);
        }
      }
      return result;
    }
    return F.NIL;
  }

  public static IExpr plus(final IExpr scalar, final IAST ast2) {
    IAST interval2 = normalize(ast2);
    if (scalar.isRealResult() && interval2.isPresent()) {
      IASTAppendable result = F.IntervalAlloc(interval2.size());
      for (int j = 1; j < interval2.size(); j++) {
        IAST list2 = (IAST) interval2.get(j);
        IExpr min2 = list2.arg1();
        IExpr max2 = list2.arg2();

        IAST list = F.list(scalar.plus(min2), //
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

  /**
   * Calculate <code>Interval({lower, upper},...,...) ^ exponent</code>.
   *
   * <p>
   * See: <a href= "https://en.wikipedia.org/wiki/Interval_arithmetic#Elementary_functions">Interval
   * arithmetic - Elementary functions</a>
   *
   * @param baseInterval
   * @param exponent
   * @return
   */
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
          // CPD-ON
          : realPower(baseInterval, interval, exponent);
    }
    return F.NIL;
  }

  /**
   * {@link #power(IAST, IReal)} of the normalized <code>interval</code> for a non-negative integer
   * exponent other than 1.
   */
  private static IExpr integerPower(final IAST baseInterval, IAST interval, IInteger exponent) {
    IASTAppendable result = F.IntervalAlloc(baseInterval.size());
    for (int i = 1; i < interval.size(); i++) {
      IAST list = (IAST) interval.get(i);
      if (list.arg1().isRealResult() && list.arg2().isRealResult()) {
        if (exponent.isEven()) {
          if (list.arg1().isNonNegativeResult()) {
            result.append(F.list(list.arg1().power(exponent), list.arg2().power(exponent)));
          } else {
            if (list.arg2().isNegativeResult()) {
              result.append(F.list(list.arg2().power(exponent), list.arg1().power(exponent)));
            } else {
              result.append(
                  F.list(F.C0, F.Max(list.arg1().power(exponent), list.arg2().power(exponent))));
            }
          }
        } else {
          result.append(F.list(list.arg1().power(exponent), list.arg2().power(exponent)));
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
    IASTAppendable result = F.IntervalAlloc(baseInterval.size());
    for (int i = 1; i < interval.size(); i++) {
      IAST list = (IAST) interval.get(i);
      if (list.arg1().isNonNegativeResult() && list.arg2().isNonNegativeResult()) {
        result.append(F.list(list.arg1().power(exponent), list.arg2().power(exponent)));
      } else {
        return F.NIL;
      }
    }
    return result;
  }

  /**
   * Calculate <code>base ^ intervalExponent</code>.
   *
   * @param base
   * @param intervalExponent
   * @return <code>F.NIL</code> if no evauation is possible.
   */
  public static IExpr power(IExpr base, final IAST intervalExponent) {
    IAST interval = normalize(intervalExponent);
    if (interval.isPresent()) {
      if (base.isNegative()) {
        if (base.isMinusOne()) {
          return F.NIL;
        }
        return F.Times(F.Power(-1, intervalExponent), F.Power(base.negate(), intervalExponent));
      }
      IASTAppendable result = F.IntervalAlloc(intervalExponent.size());
      for (int i = 1; i < interval.size(); i++) {
        IAST list = (IAST) interval.get(i);
        if (base.isZero()) {
          if (list.arg1().isNegativeResult() || list.arg2().isNegativeResult()) {
            return S.Indeterminate;
          }
        }
        result.append(F.list(base.power(list.arg1()), base.power(list.arg2())));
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
   * values <code>a^c, a^d, b^c, b^d</code>. If any base sub-interval can be negative the result is
   * left unevaluated ({@link F#NIL}).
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
      IASTAppendable result = F.IntervalAlloc(base.size() * exponent.size());
      for (int i = 1; i < base.size(); i++) {
        IAST baseList = (IAST) base.get(i);
        IExpr a = baseList.arg1();
        IExpr b = baseList.arg2();
        if (!(engine.evalGreaterEqual(a, F.C0) && engine.evalGreaterEqual(b, F.C0))) {
          // negative base part: x^y is not real-interval-monotonic, leave unevaluated
          return F.NIL;
        }
        for (int j = 1; j < exponent.size(); j++) {
          IAST expList = (IAST) exponent.get(j);
          IExpr c = expList.arg1();
          IExpr d = expList.arg2();
          IExpr[] corners =
              new IExpr[] {engine.evaluate(F.Power(a, c)), engine.evaluate(F.Power(a, d)),
                  engine.evaluate(F.Power(b, c)), engine.evaluate(F.Power(b, d))};
          for (IExpr corner : corners) {
            if (!(corner.isRealResult() || corner.isInfinity() || corner.isNegativeInfinity())) {
              // e.g. 0^(negative) -> ComplexInfinity: can't build a real interval
              return F.NIL;
            }
          }
          IExpr min = engine.evaluate(F.Min(corners[0], corners[1], corners[2], corners[3]));
          IExpr max = engine.evaluate(F.Max(corners[0], corners[1], corners[2], corners[3]));
          result.append(F.list(min, max));
        }
      }
      return result;
    }
    return F.NIL;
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
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        if (engine.evalGreaterEqual(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          result.append(F.list(F.Sech(max), F.Sech(min)));
          // CPD-ON
        } else if (engine.evalLess(min, F.C0) && engine.evalGreaterEqual(max, F.C0)) {
          result.append(F.list(F.Min(F.Sech(min), F.Sech(max)), F.C1));
        } else if (engine.evalLess(min, F.C0) && engine.evalLess(max, F.C0)) {
          result.append(F.list(F.Sech(min), F.Sech(max)));
        }
        return true;
      }
      return false;
    });
  }

  /**
   * Determine the sign of an interval. Return 1 if the interval is strictly positive, -1 if the
   * interval is strictly negative, and Integer.MIN_VALUE if the interval straddles zero or if the
   * sign is indeterminate.
   * 
   * @param intervalAST an interval represented as an AST, expected to be in the form of
   *        {@link F#Interval(IExpr)}
   * @param engine the evaluation engine used to evaluate the bounds of the interval
   * @return 1 if the interval is strictly positive, -1 if the interval is strictly negative, and
   *         Integer.MIN_VALUE if the interval straddles zero or if the sign is indeterminate.
   */
  public static int sign(IAST intervalAST, EvalEngine engine) {
    boolean allPos = true;
    boolean allNeg = true;
    for (int i = 1; i <= intervalAST.argSize(); i++) {
      IAST bounds = (IAST) intervalAST.get(i);
      if (bounds.isAST(S.List, 3)) {
        if (!engine.evaluate(F.Greater(bounds.arg1(), F.C0)).isTrue())
          allPos = false;
        if (!engine.evaluate(F.Less(bounds.arg2(), F.C0)).isTrue())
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
    return Integer.MIN_VALUE;
  }

  public static IAST sin(final IAST ast) {
    return sinOrCos(ast, true);
  }

  /** <code>Sin</code> or <code>Cos</code> takes every value of <code>[-1, 1]</code>. */
  static final int SIN_COS_FULL = 0;
  /** <code>Sin</code> or <code>Cos</code> increases from the lower to the upper bound. */
  static final int SIN_COS_INCREASING = 1;
  /** <code>Sin</code> or <code>Cos</code> decreases from the lower to the upper bound. */
  static final int SIN_COS_DECREASING = 2;
  /** The maximum <code>1</code> lies inside, the minimum at one of the bounds. */
  static final int SIN_COS_MAXIMUM_INSIDE = 3;
  /** The minimum <code>-1</code> lies inside, the maximum at one of the bounds. */
  static final int SIN_COS_MINIMUM_INSIDE = 4;

  /**
   * The shape of <code>Sin</code> or <code>Cos</code> between <code>min</code> and
   * <code>max</code>. Within less than a full period the sign of the slope at the two bounds tells
   * whether the maximum <code>1</code> or the minimum <code>-1</code> lies inside the interval.
   *
   * @param isSin <code>true</code> for <code>Sin</code>, <code>false</code> for <code>Cos</code>
   * @param fullAtTwoPi whether an interval of length <code>2*Pi</code> already gives the full
   *        range, rather than only a longer one
   * @return one of the <code>SIN_COS_...</code> constants
   */
  static int sinOrCosShape(IExpr min, IExpr max, boolean isSin, boolean fullAtTwoPi,
      EvalEngine engine) {
    IAST difference = F.Subtract(max, min);
    if (fullAtTwoPi ? engine.evalGreaterEqual(difference, F.C2Pi)
        : engine.evalGreater(difference, F.C2Pi)) {
      return SIN_COS_FULL;
    }
    // slope from 1st derivative
    double dMin = engine.evalDouble(isSin ? F.Cos(min) : F.Sin(min).negate());
    double dMax = engine.evalDouble(isSin ? F.Cos(max) : F.Sin(max).negate());
    // up to half a period the slopes at the bounds decide monotony; between Pi and 2*Pi the
    // same slopes mean that both extrema lie inside
    boolean halfPeriod = engine.evalLessEqual(difference, S.Pi);
    if (dMin >= 0) {
      if (halfPeriod ? dMax >= 0 : dMax > 0) {
        return halfPeriod ? SIN_COS_INCREASING : SIN_COS_FULL;
      }
      return SIN_COS_MAXIMUM_INSIDE;
    }
    if (dMax < 0) {
      return halfPeriod ? SIN_COS_DECREASING : SIN_COS_FULL;
    }
    return SIN_COS_MINIMUM_INSIDE;
  }

  /**
   * <code>Sin</code> or <code>Cos</code> of every interval of <code>ast</code>.
   *
   * @param ast the <code>Interval</code>
   * @param isSin <code>true</code> for <code>Sin</code>, <code>false</code> for <code>Cos</code>
   */
  private static IAST sinOrCos(final IAST ast, final boolean isSin) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      IAST fMin = isSin ? F.Sin(min) : F.Cos(min);
      IAST fMax = isSin ? F.Sin(max) : F.Cos(max);
      switch (sinOrCosShape(min, max, isSin, true, engine)) {
        case SIN_COS_INCREASING:
          result.append(index, F.list(fMin, fMax));
          return true;
        case SIN_COS_DECREASING:
          result.append(index, F.list(fMax, fMin));
          return true;
        case SIN_COS_MAXIMUM_INSIDE:
          IExpr minimum = minimum(fMin, fMax, engine);
          if (minimum.isNIL()) {
            return false;
          }
          result.append(index, F.list(minimum, F.C1));
          return true;
        case SIN_COS_MINIMUM_INSIDE:
          IExpr maximum = maximum(fMin, fMax, engine);
          if (maximum.isNIL()) {
            return false;
          }
          result.append(index, F.list(F.CN1, maximum));
          return true;
        default:
          result.append(index, F.list(F.CN1, F.C1));
          return true;
      }
    });
  }

  public static IAST sinh(final IAST ast) {
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.list(F.Sinh(min), F.Sinh(max)));
        return true;
      }
      return false;
    });
  }

  // CPD-OFF the same interval operation on 2-tuple and on 4-tuple intervals
  public static IAST tan(final IAST ast) {
    EvalEngine engine = EvalEngine.get();
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      IAST difference = F.Subtract(max, min);
      if (engine.evalGreaterEqual(difference, S.Pi)) {
        result.append(F.list(F.CNInfinity, F.CInfinity));
      } else {
        double dMin = engine.evalDouble(F.Tan(min));
        // CPD-ON
        double dMax = engine.evalDouble(F.Tan(max));
        if (engine.evalLessEqual(difference, F.CPiHalf)) {
          // difference <= 1/2*Pi
          if (dMin >= 0) {
            if (dMax < 0) {
              result.append(F.list(F.CNInfinity, F.Tan(max)));
              result.append(F.list(F.Tan(min), F.CInfinity));
            } else {
              result.append(F.list(F.Tan(min), F.Tan(max)));
            }
          } else {
            result.append(F.list(F.Tan(min), F.Tan(max)));
          }
        } else { // difference between {Pi/2, Pi}
          if (dMin >= 0) {
            if ((dMax < 0) || (dMin > dMax)) {
              result.append(F.list(F.CNInfinity, F.Tan(max)));
              result.append(F.list(F.Tan(min), F.CInfinity));
            } else {
              result.append(F.list(F.CNInfinity, F.CInfinity));
            }
          } else {
            if (dMax < 0) {
              if (dMin <= dMax) {
                result.append(F.list(F.CNInfinity, F.CInfinity));
              } else {
                result.append(F.list(F.CNInfinity, F.Tan(max)));
                result.append(F.list(F.Tan(min), F.CInfinity));
              }
            } else {
              result.append(F.list(F.Tan(min), F.Tan(max)));
            }
          }
        }
      }
      return true;
    });
  }

  public static IAST tanh(final IAST ast) {
    return mutableProcessorConditions(ast, (min, max, result, index) -> {
      if (min.isRealResult() && max.isRealResult()) {
        result.append(index, F.list(F.Tanh(min), F.Tanh(max)));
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

  // CPD-OFF interval plus and times share the bound loop, only the pair operation differs
  public static IExpr times(final IAST ast1, final IAST ast2) {
    IAST interval1 = normalize(ast1);
    IAST interval2 = normalize(ast2);
    if (interval1.isPresent() && interval2.isPresent()) {
      IASTAppendable result = F.IntervalAlloc(interval1.size() * interval2.size());
      for (int i = 1; i < interval1.size(); i++) {
        IAST list1 = (IAST) interval1.get(i);
        IExpr min1 = list1.arg1();
        IExpr max1 = list1.arg2();

        for (int j = 1; j < interval2.size(); j++) {
          IAST list2 = (IAST) interval2.get(j);
          IExpr min2 = list2.arg1();
          IExpr max2 = list2.arg2();

          IASTAppendable min = F.ast(S.Min, 4);
          appendWithoutNaN(min, min1.times(min2));
          appendWithoutNaN(min, min1.times(max2));
          appendWithoutNaN(min, max1.times(min2));
          appendWithoutNaN(min, max1.times(max2));
          IASTAppendable max = F.ast(S.Max, 4);
          appendWithoutNaN(max, min1.times(min2));
          appendWithoutNaN(max, min1.times(max2));
          appendWithoutNaN(max, max1.times(min2));
          appendWithoutNaN(max, max1.times(max2));
          IAST list = F.list(min, max);
          result.append(list);
        }
      }
      return result;
    }
    return F.NIL;
  }

  public static IExpr times(final IExpr scalar, final IAST ast2) {
    IAST interval2 = normalize(ast2);
    if (scalar.isRealResult() && interval2.isPresent()) {
      IASTAppendable result = F.IntervalAlloc(interval2.size());
      for (int j = 1; j < interval2.size(); j++) {
        IAST list2 = (IAST) interval2.get(j);
        IExpr min2 = list2.arg1();
        IExpr max2 = list2.arg2();
        // CPD-ON

        IExpr min = scalar.times(min2);
        IExpr max = scalar.times(max2);
        IAST list = F.list( //
            F.Min(min, max), //
            F.Max(min, max));
        result.append(list);
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * Converts a potentially disjoint multi-part interval into a single bounding box (hull). If the
   * result is a single point, returns that point instead of an interval. Otherwise, returns
   * {@link S#Indeterminate}.
   *
   * @param expr the expression or interval to bound
   * @return a single point, or {@link S#Indeterminate}
   */
  public static IExpr toAccumBoundsIndeterminate(IExpr expr) {
    if (expr.isInterval()) {
      IExpr result = IntervalSym.boundingBox(expr);
      if (result.isNIL()) {
        return expr;
      }
      IAST bounds = (IAST) ((IAST) result).arg1();
      IExpr lo = bounds.arg1();
      IExpr hi = bounds.arg2();
      IAST list2 = (IAST) expr.first();
      if (lo.equals(hi)) {
        return list2.arg1();
      }
      if (lo.isInfinity() && hi.isInfinity()) {
        return F.CInfinity;
      }
      if (lo.isNegativeInfinity() && hi.isNegativeInfinity()) {
        return F.CNInfinity;
      }
      return S.Indeterminate;
    }
    return expr;
  }

  /**
   * Convert an interval set with only one sub-interval to a single point if the first value of the
   * sub-interval list equals the fourth value of the sub-interval list.
   * 
   * @param interval the interval to convert
   * @return the single point if the interval is a single point, otherwise {@link F#NIL}
   */
  public static IExpr toSinglePoint(IExpr interval) {
    if (interval.argSize() == 1 && interval.isInterval()) {
      IAST list2 = (IAST) interval.first();
      if (list2.arg1().equals(list2.arg2())) {
        return list2.arg1();
      }
    }
    return F.NIL;
  }

  public static COMPARE_TERNARY forAll(IAST interval, Predicate<IExpr> predicate1,
      Predicate<IExpr> predicate2) {
    if (interval.size() <= 1) {
      return COMPARE_TERNARY.FALSE;
    }
    // The interval set encloses one unknown value (like WMA): the property holds if it holds on
    // every sub-interval and fails if it fails on every one, e.g. Positive(Interval({-2,-1},{1,2}))
    // is undecided.
    boolean allTrue = true;
    boolean allFalse = true;
    for (int i = 1; i < interval.size(); i++) {
      IAST list = (IAST) interval.get(i);
      IExpr min = list.arg1();
      IExpr max = list.arg2();
      boolean p1Min = predicate1.test(min);
      boolean p1Max = predicate1.test(max);
      if (p1Min && p1Max) {
        // the whole sub-interval satisfies predicate1
        allFalse = false;
        continue;
      }
      allTrue = false;
      boolean p2Min = predicate2.test(min);
      boolean p2Max = predicate2.test(max);
      if (p2Min && p2Max) {
        // the whole sub-interval satisfies predicate2 (the negation region)
        continue;
      }
      // The sub-interval is mixed: one endpoint satisfies predicate1, the other predicate2.
      // When the predicate2 endpoint is exactly the zero boundary (e.g. Positive(Interval({0,5}))
      // where 0 is not positive but the rest of the interval is), the result is definitely FALSE:
      // the interval never reaches into the opposite sign region, it only touches zero. A sub-
      // interval that straddles zero with a non-zero part on the other side (e.g.
      // Positive(Interval({-1,5}))) stays undecidable.
      if (min.isZero() && p2Min && p1Max) {
        continue;
      }
      if (max.isZero() && p2Max && p1Min) {
        continue;
      }
      return COMPARE_TERNARY.UNDECIDABLE;
    }
    if (allTrue) {
      return COMPARE_TERNARY.TRUE;
    }
    return allFalse ? COMPARE_TERNARY.FALSE : COMPARE_TERNARY.UNDECIDABLE;
  }
}
