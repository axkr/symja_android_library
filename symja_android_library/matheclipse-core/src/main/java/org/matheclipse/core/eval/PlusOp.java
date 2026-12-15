package org.matheclipse.core.eval;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.SymjaMathException;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.units.QuantityOps;

/**
 * Plus operator for adding multiple arguments with the <code>plus(argument)</code> method and
 * returning the result with the <code>getSumIfEvaled()</code> method, which yields {@link F#NIL}
 * when nothing was evaluated. See:
 * <a href="http://www.cs.berkeley.edu/~fateman/papers/newsimp.pdf">Experiments in Hash-coded
 * Algebraic Simplification</a>
 */
public final class PlusOp {

  /**
   * Basic addition of two expressions, which can be a number, interval, interval data or quantity.
   *
   * @param iExpr the first expression
   * @param that the second expression
   * @param returnNilIfUnevaluated TODO check if this parameter can be removed
   * @return the result of the addition or {@link F#NIL}
   */
  public static @AllowNIL org.matheclipse.core.interfaces.IExpr numberLikePlus(
      org.matheclipse.core.interfaces.IExpr iExpr, final org.matheclipse.core.interfaces.IExpr that,
      boolean returnNilIfUnevaluated) {
    if (iExpr.isNumber()) {
      if (that.isInterval()) {
        return IntervalSym.plus(iExpr, (org.matheclipse.core.interfaces.IAST) that);
      }
      if (that.isIntervalData()) {
        return IntervalDataSym.plus(iExpr, (org.matheclipse.core.interfaces.IAST) that);
      }
    } else if (iExpr.isIntervalData()) {
      if (that.isAST()) {
        org.matheclipse.core.interfaces.IAST interval = (org.matheclipse.core.interfaces.IAST) that;
        if (that.isInterval()) {
          interval = IntervalDataSym.intervalToIntervalSet(interval);
        }
        if (interval.isIntervalData()) {
          return IntervalDataSym.plus((org.matheclipse.core.interfaces.IAST) iExpr, interval);
        }
      }
    } else if (iExpr.isInterval()) {
      if (that.isAST()) {
        org.matheclipse.core.interfaces.IAST interval = (org.matheclipse.core.interfaces.IAST) that;
        if (that.isInterval()) {
          return IntervalSym.plus((org.matheclipse.core.interfaces.IAST) iExpr, interval);
        }
      }
    } else if (iExpr.isQuantity()) {
      if (that.isQuantity()) {
        return QuantityOps.plus((org.matheclipse.core.interfaces.IAST) iExpr,
            (org.matheclipse.core.interfaces.IAST) that, EvalEngine.get());
      }
      return F.NIL;
    }

    if (that.isNumber()) {
      if (iExpr.isInterval()) {
        return IntervalSym.plus(that, (org.matheclipse.core.interfaces.IAST) iExpr);
      }
      if (iExpr.isIntervalData()) {
        return IntervalDataSym.plus(that, (org.matheclipse.core.interfaces.IAST) iExpr);
      }
    } else if (that.isIntervalData()) {
      if (iExpr.isAST()) {
        org.matheclipse.core.interfaces.IAST interval =
            (org.matheclipse.core.interfaces.IAST) iExpr;
        if (iExpr.isInterval()) {
          interval = IntervalDataSym.intervalToIntervalSet(interval);
        }
        if (interval.isIntervalData()) {
          return IntervalDataSym.plus(interval, (org.matheclipse.core.interfaces.IAST) that);
        }
      }
    }
    return F.NIL;
  }

  /** Merge IExpr keys by adding their values into this map. */
  private Map<IExpr, IExpr> plusMap;

  /** <code>true</code> if plus was really evaluated */
  private boolean evaled;

  /** <code>true</code> once {@link #foldIntoSeries()} has run for the current set of summands. */
  private boolean seriesFolded;

  /** The value of the addition of numbers. */
  private IExpr numberValue;

  private final int capacity;

  /**
   * Constructor.
   *
   * @param capacity the approximated size of the resulting <code>Plus()</code> AST.
   */
  public PlusOp(final int capacity) {
    this.capacity = capacity;
    this.plusMap = null;
    this.evaled = false;
    this.seriesFolded = false;
    this.numberValue = F.NIL;
  }

  /**
   * Add or merge the <code>key, value</code> pair into the given <code>plusMap</code>.
   *
   * @param key the key expression
   * @param value the value expression
   */
  private boolean addMerge(final IExpr key, final IExpr value) {
    final Map<IExpr, IExpr> map = getMap();
    IExpr temp = map.get(key);
    if (temp == null) {
      map.put(key, value);
      return false;
    }
    // merge both values
    if (temp.isNumberLike() && value.isNumberLike()) {
      temp = temp.plus(value);
      if (temp.isZero() && !isZeroOfAccuracy(temp)) {
        map.remove(key);
        return true;
      }
    } else if (temp.head() == S.Plus) {
      if (!(temp instanceof IASTAppendable)) {
        temp = ((IAST) temp).copyAppendable();
      }
      ((IASTAppendable) temp).append(value);
    } else {
      temp = F.Plus(temp, value);
    }
    map.put(key, temp);
    return true;
  }

  private Map<IExpr, IExpr> getMap() {
    if (plusMap == null) {
      plusMap = new LinkedHashMap<IExpr, IExpr>();
    }
    return plusMap;
  }

  /**
   * Get the current evaluated result of the summation as a <code>Plus()</code> expression with
   * respecting the <code>OneIdentity</code> attribute.
   *
   * @return the evaluated result of the summation of a {@link S#Plus} function expression
   */
  public IExpr getSum() {
    if (plusMap == null) {
      if (numberValue.isPresent()
          && (!numberValue.isZero() || isZeroOfAccuracy(numberValue))) {
        // a sum of numbers whose digits all cancel keeps its accuracy
        return numberValue;
      }
      return F.C0;
    }
    foldIntoSeries();
    IASTAppendable result = F.PlusAlloc(plusMap.size() + 1);
    if (numberValue.isPresent() && (!numberValue.isZero() || isZeroOfAccuracy(numberValue))) {
      if (numberValue.isComplexInfinity()) {
        return numberValue;
      }
      result.append(numberValue);
    }
    for (Map.Entry<IExpr, IExpr> element : plusMap.entrySet()) {
      final IExpr key = element.getKey();
      final IExpr value = element.getValue();
      if (value.isOne()) {
        if (key.isPlus()) {
          result.appendArgs((IAST) key);
        } else {
          if (key.isTimes()) {
            EvalAttributes.sortWithFlags((IASTMutable) key);
          }
          result.append(key);
        }
      } else if (key.isTimes()) {
        IASTAppendable times = F.TimesAlloc(((IAST) key).size());
        times.append(value);
        times.appendArgs((IAST) key);
        EvalAttributes.sortWithFlags(times);
        result.append(times);
      } else {
        IASTMutable times = F.Times(value, key);
        EvalAttributes.sortWithFlags(times);
        result.append(times);
      }

    }
    IExpr temp = result.oneIdentity0();
    if (temp.isPlus()) {
      EvalAttributes.sortWithFlags((IASTMutable) temp);
    }
    return temp;
  }

  /**
   * Fold the symbolic terms collected in {@link #plusMap} into the series held in
   * {@link #numberValue}, so that a polynomial term like <code>x</code> lands in the coefficient of
   * its own power instead of being kept as a separate <code>Plus()</code> summand.
   *
   * <p>
   * Runs at most once per set of summands: {@link ASTSeriesData#plusExpr(IExpr)} expands each term
   * with <code>seriesDataRecursive()</code>, which evaluates, differentiates and takes limits.
   *
   * @return <code>true</code> if at least one term was absorbed into the series
   */
  private boolean foldIntoSeries() {
    if (seriesFolded || plusMap == null || plusMap.isEmpty()
        || !(numberValue instanceof ASTSeriesData)) {
      return false;
    }
    seriesFolded = true;
    boolean folded = false;
    Iterator<Entry<IExpr, IExpr>> iterator = plusMap.entrySet().iterator();
    // equations whose sides were expanded beside the series
    java.util.List<IExpr> equations = new java.util.ArrayList<IExpr>();
    try {
      while (iterator.hasNext()) {
        Entry<IExpr, IExpr> entry = iterator.next();
        final IExpr key = entry.getKey();
        final IExpr value = entry.getValue();
        if (value.isOne() && key.isAST(S.Equal, 3)) {
          IExpr equation = ((ASTSeriesData) numberValue).equationWithSeriesSides(key,
              EvalEngine.get());
          if (equation.isPresent()) {
            equations.add(equation);
            iterator.remove();
            folded = true;
            continue;
          }
        }
        IExpr term = value.isOne() ? key : F.eval(F.Times(value, key));
        ASTSeriesData merged = ((ASTSeriesData) numberValue).plusExpr(term);
        if (merged != null) {
          // commit before removing, so a throw further down cannot lose an absorbed summand
          numberValue = merged;
          iterator.remove();
          folded = true;
        }
      }
    } catch (ValidateException | LimitException e) {
      throw e;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      // leave the remaining terms in plusMap; numberValue already holds what was absorbed
    }
    for (IExpr equation : equations) {
      addMerge(equation, F.C1);
    }
    return folded;
  }

  /**
   * Test if any evaluation occurred by calling the <code>plus()</code> method
   *
   * @return <code>true</code> if an evaluation occurred.
   */
  public boolean isEvaled() {
    return evaled;
  }

  /**
   * The evaluated result of the summation, or {@link F#NIL} if neither {@link #plus(IExpr)} nor the
   * series folding changed anything.
   *
   * <p>
   * Prefer this over {@link #isEvaled()} followed by {@link #getSum()}: folding a symbolic term into
   * a series is an evaluation too, but it can only be detected once every summand has been seen.
   *
   * @return the sum, or {@link F#NIL}
   */
  public @AllowNIL IExpr getSumIfEvaled() {
    boolean folded = foldIntoSeries();
    return (evaled || folded) ? getSum() : F.NIL;
  }

  /** Test if <code>arg</code> is a zero of a given accuracy, like <code>0``10</code>. */
  private static boolean isZeroOfAccuracy(IExpr arg) {
    return arg instanceof ApfloatNum && !Double.isNaN(((ApfloatNum) arg).zeroAccuracy10());
  }

  /** A constant like <code>I*Pi</code>: a finite number, possibly complex. */
  private static boolean isFiniteConstant(IExpr arg) {
    return !arg.isNumber() && arg.isNumericFunction(true)
        && arg.isFreeOfInfinityOrIndeterminate()
        && arg.evalNumber() != null;
  }

  private IExpr negativeInfinityPlus(final IExpr o1) {
    if (o1.isInfinity()) {
      // Indeterminate expression `1` encountered.
      Errors.printMessage(S.Infinity, "indet", F.List(F.Plus(F.CInfinity, F.CNInfinity)));
      return S.Indeterminate;
    } else if (o1.isNegativeInfinity()) {
      return F.CNInfinity;
    }
    return F.CNInfinity;
  }

  /**
   * Add an argument <code>arg</code> to this <code>Plus()</code> expression.
   *
   * @param arg
   * @return <code>F.Indeterminate</code> if the result is indeterminated, <code>F.NIL</code>
   *         otherwise.
   */
  public @AllowNIL IExpr plus(final IExpr arg) {
    if (arg.isIndeterminate()) {
      return S.Indeterminate;
    }
    // a new summand invalidates a fold that has already been computed
    seriesFolded = false;

    try {
      if (numberValue.isPresent() && numberValue.isDirectedInfinity() && numberValue.isAST1()
          && !numberValue.isInfinity() && !numberValue.isNegativeInfinity()
          && numberValue.first().isNumericFunction(true)
          && (!arg.isDirectedInfinity() || arg.isComplexInfinity()
              || (arg.isAST1() && arg.first().isNumericFunction(true)))) {
        // only for directions which are numbers: two symbolic directions may be the same
        // an infinity in a complex direction: a finite summand doesn't change it, an infinity in
        // the same direction neither, one in another direction makes the sum indeterminate
        if (arg.isDirectedInfinity()) {
          if (arg.equals(numberValue)) {
            evaled = true;
            return F.NIL;
          }
          // Indeterminate expression `1` encountered.
          Errors.printMessage(S.Infinity, "indet", F.list(F.Plus(numberValue, arg)),
              EvalEngine.get());
          return S.Indeterminate;
        }
        if (arg.isNumber()) {
          evaled = true;
          return F.NIL;
        }
      }
      if (numberValue.isPresent() && numberValue.isDirectedInfinity()) {
        if (numberValue.isComplexInfinity()) {
          if (arg.isDirectedInfinity()) {
            return S.Indeterminate;
          }
          numberValue = F.CComplexInfinity;
          evaled = true;
          return F.NIL;
        } else if (numberValue.isInfinity()) {
          if (arg.isInfinity()) {
            evaled = true;
            return F.NIL;
          }
          if (arg.isDirectedInfinity()) {
            return S.Indeterminate;
          }
          if (arg.isRealResult() || isFiniteConstant(arg) || arg.isOutOfRange()) {
            evaled = true;
            return F.NIL;
          }
        } else if (numberValue.isNegativeInfinity()) {
          if (arg.isNegativeInfinity()) {
            evaled = true;
            return F.NIL;
          }
          if (arg.isDirectedInfinity()) {
            // Indeterminate expression `1` encountered.
            Errors.printMessage(S.Infinity, "indet", F.list(F.Plus(numberValue, arg)),
                EvalEngine.get());
            return S.Indeterminate;
          }
          if (arg.isRealResult() || isFiniteConstant(arg) || arg.isOutOfRange()) {
            evaled = true;
            return F.NIL;
          }
        }
      }

      if (numberValue.isOverflow() && arg.isNumericFunction()) {
        evaled = true;
        return F.NIL;
      }

      if (arg.isNumber()) {
        if (arg.isZero()) {
          if (!isZeroOfAccuracy(arg)) {
            evaled = true;
            return F.NIL;
          }
          // a zero of a given accuracy adds its error to the other numbers; next to symbolic
          // terms it stays as the error bound of the sum: 0``3+y
          if (numberValue.isNIL()) {
            numberValue = arg;
          } else {
            if (numberValue.isNumber()) {
              numberValue = ((INumber) numberValue).plusExpr((INumber) arg);
            }
            // a quantity, an infinity or a series absorbs it as it absorbs a machine zero
            evaled = true;
          }
          return F.NIL;
        }
        if (numberValue.isNIL()) {
          numberValue = arg;
          return F.NIL;
        }
        if (numberValue.isNumber()) {
          IExpr temp = ((INumber) numberValue).plusExpr((INumber) arg);
          if (temp.isNumber()) {
            PrecisionLoss.machineSum(numberValue, arg, temp);
            numberValue = temp;
            evaled = true;
            return F.NIL;
          }
        }
        if (numberValue.isInfinity()) {
          if (arg.isNegativeInfinity()) {
            // Indeterminate expression `1` encountered.
            Errors.printMessage(S.Infinity, "indet", F.list(F.Plus(numberValue, arg)),
                EvalEngine.get());
            return S.Indeterminate;
          }
          numberValue = F.CInfinity;
          evaled = true;
          return F.NIL;
        }
        if (numberValue.isNegativeInfinity()) {
          numberValue = negativeInfinityPlus(arg);
          if (numberValue.isIndeterminate()) {
            return S.Indeterminate;
          }
          evaled = true;
          return F.NIL;
        }
        if (numberValue.isUnderflow() && arg.isInexactNumber()) {
          // an inexact term absorbs a magnitude below its last digit
          numberValue = arg;
          evaled = true;
          return F.NIL;
        }
        return F.NIL;
      } else if (arg.isQuantity()) {
        if (numberValue.isNIL()) {
          numberValue = arg;
          return F.NIL;
        }
        if (isZeroOfAccuracy(numberValue)) {
          // a quantity absorbs a zero of a given accuracy as it absorbs a machine zero
          numberValue = arg;
          evaled = true;
          return F.NIL;
        }
        IExpr temp = F.NIL;
        if (numberValue.isQuantity()) {
          // the accumulated (leftmost) quantity's unit wins - WMA behavior
          temp = QuantityOps.plus((IAST) numberValue, (IAST) arg, EvalEngine.get());
          if (temp.isNIL()) {
            Errors.printMessage(S.Quantity, "compat",
                F.list(((IAST) numberValue).arg2(), ((IAST) arg).arg2()), EvalEngine.get());
          }
        }
        if (temp.isPresent()) {
          evaled = true;
          numberValue = temp;
        } else {
          if (addMerge(arg, F.C1)) {
            evaled = true;
          }
        }
        return F.NIL;
      } else if (arg.isAST()) {
        final IAST ast = (IAST) arg;
        final int headID = arg.headID();
        if (headID >= ID.DirectedInfinity) {
          switch (headID) {
            case ID.DirectedInfinity:
              if (arg.isDirectedInfinity()) {
                if (numberValue.isNIL()) {
                  numberValue = arg;
                  if (arg.isComplexInfinity()) {
                    if (plusMap != null && plusMap.size() > 0) {
                      evaled = true;
                    }
                  } else {
                    if (plusMap != null) {
                      Iterator<Entry<IExpr, IExpr>> iterator = plusMap.entrySet().iterator();
                      while (iterator.hasNext()) {
                        Entry<IExpr, IExpr> entry = iterator.next();
                        if (entry.getKey().isRealResult()) {
                          iterator.remove();
                          evaled = true;
                        }
                      }
                    }
                  }
                  return F.NIL;
                }
                if (arg.isInfinity()) {
                  if (numberValue.isNegativeInfinity()) {
                    // Indeterminate expression `1` encountered.
                    Errors.printMessage(S.Infinity, "indet", F.list(F.Plus(arg, numberValue)),
                        EvalEngine.get());
                    return S.Indeterminate;
                  }
                  numberValue = F.CInfinity;
                  evaled = true;
                  return F.NIL;
                } else if (arg.isNegativeInfinity()) {
                  numberValue = negativeInfinityPlus(numberValue);
                  if (numberValue.isIndeterminate()) {
                    return S.Indeterminate;
                  }
                  evaled = true;
                  return F.NIL;
                } else if (arg.isComplexInfinity()) {
                  if (numberValue.isDirectedInfinity()) {
                    // Indeterminate expression `1` encountered.
                    Errors.printMessage(S.Infinity, "indet", F.list(F.Plus(arg, numberValue)),
                        EvalEngine.get());
                    return S.Indeterminate;
                  }
                  numberValue = F.CComplexInfinity;
                  evaled = true;
                  return F.NIL;
                } else if (arg.isAST1() && numberValue.isNumber()
                    && arg.first().isNumericFunction(true)) {
                  // a finite number plus an infinity in a complex direction
                  numberValue = arg;
                  evaled = true;
                  return F.NIL;
                }
              }
              break;
            case ID.Times:
              if (ast.size() > 1) {
                if (ast.isNumericFunction() && plusInterval(ast)) {
                  return F.NIL;
                }
                if (ast.arg1().isNumberLike()) {
                  if (addMerge(ast.rest().oneIdentity1(), ast.arg1())) {
                    evaled = true;
                  }
                  return F.NIL;
                }
                if (addMerge(ast, F.C1)) {
                  evaled = true;
                }
              }
              return F.NIL;
            case ID.Interval:
              if (arg.isInterval()) {
                if (numberValue.isNIL()) {
                  numberValue = arg;
                  return F.NIL;
                }
                IExpr temp;
                if (numberValue.isInterval()) {
                  temp = IntervalSym.plus((IAST) numberValue, (IAST) arg);
                } else {
                  temp = IntervalSym.plus(numberValue, (IAST) arg);
                }
                if (temp.isPresent()) {
                  numberValue = temp;
                  evaled = true;
                } else {
                  if (addMerge(arg, F.C1)) {
                    evaled = true;
                  }
                }
                return F.NIL;
              }
              break;
            case ID.IntervalData:
              if (arg.isIntervalData()) {
                if (numberValue.isNIL()) {
                  numberValue = arg;
                  return F.NIL;
                }
                IExpr temp = F.NIL;
                if (numberValue.isIntervalData()) {
                  temp = IntervalDataSym.plus((IAST) numberValue, (IAST) arg);
                } else {
                  if (!numberValue.isInterval()) {
                    temp = IntervalDataSym.plus(numberValue, (IAST) arg);
                  }
                }
                if (temp.isPresent()) {
                  numberValue = temp;
                  evaled = true;
                } else {
                  if (addMerge(arg, F.C1)) {
                    evaled = true;
                  }
                }
                return F.NIL;
              }
              break;
            // case ID.Quantity:
            // if (arg.isQuantity()) {
            // if (numberValue.isNIL()) {
            // numberValue = arg;
            // return F.NIL;
            // }
            // IQuantity q = (IQuantity) arg;
            // numberValue = q.plus(numberValue);
            // if (numberValue.isPresent()) {
            // evaled = true;
            // }
            // return F.NIL;
            // }
            // break;
            case ID.SeriesData:
              if (arg instanceof ASTSeriesData) {
                if (numberValue.isNIL()) {
                  numberValue = arg;
                  return F.NIL;
                }
                if (numberValue instanceof ASTSeriesData) {
                  // series in different variables nest; about different points they stay apart
                  ASTSeriesData sum =
                      ((ASTSeriesData) arg).combineSeries((ASTSeriesData) numberValue, false);
                  if (sum == null) {
                    addMerge(arg, F.C1);
                    return F.NIL;
                  }
                  numberValue = sum;
                  evaled = true;
                  return F.NIL;
                }
                numberValue = ((ASTSeriesData) arg).plus(numberValue);
                evaled = true;
                return F.NIL;
              }
              break;
            case ID.Overflow:
              if (arg.isAST0()) {
                if (numberValue.isNIL()) {
                  numberValue = arg;
                  return F.NIL;
                } else if (numberValue.isUnderflow() || numberValue.isOverflow()) {
                  // a sum of magnitudes beyond the range is beyond it as well
                  numberValue = arg;
                  evaled = true;
                  return F.NIL;
                } else if (numberValue.isNumericFunction()) {
                  numberValue = arg;
                  evaled = true;
                  return F.NIL;
                }
              }
              break;
            case ID.Underflow:
              if (arg.isAST0()) {
                if (numberValue.isNIL()) {
                  if (EvalEngine.get().isNumericMode()) {
                    // same as 0.0
                    numberValue = F.CD0;
                    evaled = true;
                    return F.NIL;
                  }
                  numberValue = arg;
                  return F.NIL;
                } else if (numberValue.isOverflow() || numberValue.isUnderflow()
                    || numberValue.isInexactNumber()) {
                  // an inexact term absorbs a magnitude below its last digit; a sum of two
                  // magnitudes below the range is below it as well
                  evaled = true;
                  return F.NIL;
                } else if (EvalEngine.get().isNumericMode()) {
                  // same as 0.0
                  evaled = true;
                  return F.NIL;
                }
              }
              break;
          }
        }
      }
      if (arg.isNumericFunction() && plusInterval(arg)) {
        return F.NIL;
      }
      if (addMerge(arg, F.C1)) {
        evaled = true;
      }
    } catch (ValidateException | LimitException e) {
      throw e;
    } catch (SymjaMathException sme) {
      // `1`.
      Errors.printMessage(S.Plus, sme, EvalEngine.get());
    }
    return F.NIL;
  }

  private boolean plusInterval(final IExpr arg) {
    IExpr tempValue = F.NIL;
    if (numberValue.isInterval()) {
      if (arg.isInterval()) {
        tempValue = IntervalSym.plus((IAST) numberValue, (IAST) arg);
      } else {
        tempValue = IntervalSym.plus(arg, (IAST) numberValue);
      }
    } else if (numberValue.isIntervalData()) {
      if (arg.isIntervalData()) {
        tempValue = IntervalDataSym.plus((IAST) numberValue, (IAST) arg);
      } else {
        tempValue = IntervalDataSym.plus(arg, (IAST) numberValue);
      }
    }
    if (tempValue.isPresent()) {
      numberValue = tempValue;
      evaled = true;
      return true;
    }
    return false;
  }

}
