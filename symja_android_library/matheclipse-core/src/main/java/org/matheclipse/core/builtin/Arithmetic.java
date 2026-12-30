package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import static org.matheclipse.core.expression.F.Arg;
import static org.matheclipse.core.expression.F.BernoulliB;
import static org.matheclipse.core.expression.F.C0;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.CN1;
import static org.matheclipse.core.expression.F.Conjugate;
import static org.matheclipse.core.expression.F.Cos;
import static org.matheclipse.core.expression.F.Factorial;
import static org.matheclipse.core.expression.F.Factorial2;
import static org.matheclipse.core.expression.F.Im;
import static org.matheclipse.core.expression.F.Log;
import static org.matheclipse.core.expression.F.NIL;
import static org.matheclipse.core.expression.F.Negate;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.QQ;
import static org.matheclipse.core.expression.F.Re;
import static org.matheclipse.core.expression.F.Sin;
import static org.matheclipse.core.expression.F.Subtract;
import static org.matheclipse.core.expression.F.Times;
import static org.matheclipse.core.expression.F.x_;
import static org.matheclipse.core.expression.F.y_;
import static org.matheclipse.core.expression.S.Conjugate;
import static org.matheclipse.core.expression.S.E;
import static org.matheclipse.core.expression.S.Power;
import static org.matheclipse.core.expression.S.Times;
import static org.matheclipse.core.expression.S.x;
import static org.matheclipse.core.expression.S.y;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.apfloat.InfiniteExpansionException;
import org.apfloat.LossOfPrecisionException;
import org.apfloat.NumericComputationException;
import org.apfloat.OverflowException;
import org.apfloat.internal.BackingStorageException;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.combinatoric.BinomialCache;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.SimplifyUtil;
import org.matheclipse.core.eval.MachineUnderflow;
import org.matheclipse.core.eval.PlusOp;
import org.matheclipse.core.eval.PrecisionLoss;
import org.matheclipse.core.eval.SymbolicArrayUtil;
import org.matheclipse.core.eval.TimesOp;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.BigIntegerLimitExceeded;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.eval.exception.PolynomialDegreeLimitExceeded;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractArg1;
import org.matheclipse.core.eval.interfaces.AbstractArg2;
import org.matheclipse.core.eval.interfaces.AbstractArgMultiple;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractTrigArg1;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionExpand;
import org.matheclipse.core.eval.interfaces.INumeric;
import org.matheclipse.core.eval.interfaces.IObjectArithmetic;
import org.matheclipse.core.eval.interfaces.IRewrite;
import org.matheclipse.core.eval.interfaces.ISetEvaluator;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.NumberAccumulator;
import org.matheclipse.core.eval.util.OpenIntToIExprHashMap;
import org.matheclipse.core.eval.util.PerLevelIntSpec;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.AbstractIntegerSym;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.expression.UniformFlags;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IDataExpr;
import org.matheclipse.core.interfaces.IEvaluator;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInexactNumber;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numbertheory.AlgebraicNumberField;
import org.matheclipse.core.numbertheory.GaussianInteger;
import org.matheclipse.core.numbertheory.Primality;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcher;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcherPlus;
import org.matheclipse.core.patternmatching.hash.HashedOrderlessMatcherTimes;
import org.matheclipse.core.patternmatching.hash.HashedPatternRulesLog;
import org.matheclipse.core.patternmatching.hash.HashedPatternRulesTimes;
import org.matheclipse.core.patternmatching.hash.HashedPatternRulesTimesPower;
import org.matheclipse.core.polynomials.QuarticSolver;
import org.matheclipse.core.units.QuantityOps;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.external.apfloat.ApfloatSignificance;
import org.matheclipse.parser.client.ParserConfig;

public final class Arithmetic {
  /**
   * Returns the constant symbol if its numeric value is nonzero and inside the machine integer
   * range, else {@link F#NIL}; used by <code>Abs</code> and <code>RealAbs</code>.
   */
  static final class AbsNumericFunction implements DoubleFunction<IExpr> {
    final ISymbol symbol;

    public AbsNumericFunction(ISymbol symbol) {
      this.symbol = symbol;
    }

    @Override
    public @AllowNIL IExpr apply(double value) {
      if (value < Integer.MAX_VALUE && value > Integer.MIN_VALUE) {
        double result = Math.abs(value);
        if (result > 0.0) {
          return symbol;
        }
      }
      return F.NIL;
    }
  }

  /**
   *
   *
   * <pre>
   * Abs(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the absolute value of the real or complex number <code>expr</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Absolute_value">Wikipedia - Absolute value</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Abs(-3)
   * 3
   * </pre>
   */
  private static final class Abs extends AbstractTrigArg1 implements INumeric, DoubleUnaryOperator {



    private static final class AbsTimesFunction implements Function<IExpr, IExpr> {
      @Override
      public @AllowNIL IExpr apply(IExpr expr) {
        if (expr.isNumber()) {
          return expr.abs();
        }
        IExpr temp = F.eval(F.Abs(expr));
        if (!temp.isAbs()) {
          return temp;
        }
        return F.NIL;
      }
    }

    @Override
    public double applyAsDouble(double operand) {
      return Math.abs(operand);
    }

    @Override
    public IExpr e1ApcomplexArg(Apcomplex arg1) {
      return F.num(ApcomplexMath.abs(arg1));
    }

    @Override
    public IExpr e1ApfloatArg(Apfloat arg1) {
      return F.num(ApfloatMath.abs(arg1));
    }

    @Override
    public IExpr e1ComplexArg(final org.hipparchus.complex.Complex arg1) {
      return F.num(ComplexNum.dabs(arg1));
    }

    @Override
    public IExpr e1DblArg(final double arg1) {
      return F.num(Math.abs(arg1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.abs(stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1.isDirectedInfinity()) {
        return F.CInfinity;
      }
      if (arg1.isNumber()) {
        return ((INumber) arg1).abs();
      }
      if (arg1.isOverflow() || arg1.isUnderflow()) {
        // a magnitude beyond the range of numbers carries no sign
        return arg1;
      }
      if (arg1.isQuantity()) {
        // the magnitude, keeping the unit, as Re, Im, Floor, Ceiling and Round already do. For an
        // affine unit that is the magnitude as written, not its absolute temperature.
        return QuantityOps.mapMagnitude((IAST) arg1, S.Abs, engine);
      }
      IExpr temp = engine.evalNumericFunctionNIL(arg1);
      if (temp.isReal()) {
        if (!arg1.isNumber() && arg1.isFree(x -> x.isInexactNumber(), false)) {
          // the machine value may be a rounding error, the sign of the exact value is decided with
          // extra precision: Abs(Sqrt(2)+Sqrt(3)-Sqrt(5+2*Sqrt(6))-10^(-30))
          int sign = CompareUtil.absSign(arg1, (IReal) temp, engine);
          if (sign == CompareUtil.UNCERTAIN) {
            return CompareUtil.printSignUncertain(arg1, engine);
          }
          if (sign != CompareUtil.NOT_COMPARABLE) {
            return sign < 0 ? arg1.negate() : arg1;
          }
        }
        return arg1.copySign((IReal) temp);
      }

      if (arg1.isNegativeResult()) {
        return F.Negate(arg1);
      }
      if (arg1.isNonNegativeResult()) {
        return arg1;
      }
      if (arg1.isNonPositiveResult()) {
        // Abs(0) == -0 == 0, so the non-strict bound is enough here
        return F.Negate(arg1);
      }
      if (arg1.isSymbol()) {
        ISymbol sym = (ISymbol) arg1;
        return sym.mapConstantDouble(new AbsNumericFunction(sym));
      }

      if (arg1.isTimes()) {
        IASTAppendable[] result = ((IAST) arg1).filterNIL(new AbsTimesFunction());
        if (result[0].size() > 1) {
          if (result[1].size() > 1) {
            result[0].append(F.Abs(result[1]));
          }
          return result[0];
        }
      }
      if (arg1.isPower()) {
        IExpr base = arg1.base();
        IExpr exponent = arg1.exponent();
        if (exponent.isRealResult()) {
          return F.Power(F.Abs(base), exponent);
        }
        if (base.isNumericFunction() && base.isPositive()) {
          return F.Power(base, F.Re(exponent));
        }
      }
      if (arg1.isNumericFunction(true) && arg1.isFree(IExpr::isIntervalData, false)) {
        IExpr re = arg1.re();
        if (re.isFree(S.Re) && re.isFree(S.Im)) {
          IExpr im = arg1.im();
          if (im.isFree(S.Re) && im.isFree(S.Im)) {
            return F.Sqrt(F.Plus(F.Sqr(re), F.Sqr(im)));
          }
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.abs((IAST) arg1);
      }
      if (arg1.isAST(S.Sign, 2) && arg1.first().isNonZeroComplexResult()) {
        return F.C1;
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      return ast.argSize() == 1 ? ast.arg1().abs() : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

  }

  /**
   * Return a list with the 2 values <code>Abs(x), Arg(x)</code> for a complex number <code>x</code>
   * .
   */
  private static final class AbsArg extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr z = ast.arg1();
      if (z.isNumber()) {
        return F.list(((INumber) z).abs(), ((INumber) z).complexArg());
      }
      return F.list(F.Abs(z), F.Arg(z));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }
  /**
   *
   *
   * <pre>
   * AddTo(x, dx)
   *
   * x += dx
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is equivalent to <code>x = x + dx</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a = 10
   * &gt;&gt; a += 2
   * 12
   *
   * &gt;&gt; a
   * 12
   * </pre>
   */
  private static class AddTo extends AbstractFunctionEvaluator {

    private IExpr assignPart(IExpr part, IExpr value, EvalEngine engine) {
      IExpr oldValue = engine.evaluate(part);
      IASTMutable operator = getAST(value);
      operator.set(1, oldValue);
      IExpr newResult = engine.evaluate(operator);
      engine.evaluate(F.Set(part, newResult));
      return newResult;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr leftHandSide = ast.arg1();
      final IExpr head = leftHandSide.head();
      try {
        if (leftHandSide.isBuiltInFunction()) {
          IEvaluator eval = ((IBuiltInSymbol) head).getEvaluator();
          if (eval instanceof ISetEvaluator) {
            IExpr temp = engine.evaluateNIL(leftHandSide);
            if (temp.isNIL()) {
              // `1` is not a variable with a value, so its value cannot be changed.
              return Errors.printMessage(getFunctionSymbol(), "rvalue", F.list(leftHandSide),
                  engine);
            }
            IExpr rhs = engine.evaluate(operatorAST(temp, ast.arg2()));
            return ((ISetEvaluator) eval).evaluateSet(leftHandSide, rhs, S.Set, engine);
          }
        }
        if (leftHandSide.isASTSizeGE(S.Part, 3) && leftHandSide.first().isSymbol()) {
          ISymbol sym = (ISymbol) leftHandSide.first();
          if (sym.hasAssignedSymbolValue()) {
            return assignPart(leftHandSide, ast.arg2(), engine);
          }
          // `1` is not a variable with a value, so its value cannot be changed.
          return Errors.printMessage(ast.topHead(), "rvalue", F.list(sym), engine);
        }
        if (leftHandSide.isAST() && leftHandSide.head().isSymbol()
            && !leftHandSide.isBuiltInFunction()) {
          // An indexed target such as `counter["a"] += 1`. The value may come from a specific down
          // value or from a general one like `counter[_] := 0`; either way `Set` writes back the
          // specific rule, which is what makes accumulating into `f[i]` work at all.
          IExpr oldValue = engine.evaluate(leftHandSide);
          if (oldValue.equals(leftHandSide)) {
            // nothing evaluated, so the target has no value to update
            // `1` is not a variable with a value, so its value cannot be changed.
            return Errors.printMessage(getFunctionSymbol(), "rvalue", F.list(leftHandSide), engine);
          }
          return assignPart(leftHandSide, ast.arg2(), engine);
        }
        if (leftHandSide.isSymbol()) {
          ISymbol sym = (ISymbol) leftHandSide;
          if (!sym.hasAssignedSymbolValue()) {
            // `1` is not a variable with a value, so its value cannot be changed.
            return Errors.printMessage(getFunctionSymbol(), "rvalue", F.list(sym), engine);
          }
          IExpr arg2 = engine.evaluate(ast.arg2());
          IExpr[] results = sym.reassignSymbolValue(getAST(arg2), getFunctionSymbol(), engine);
          if (results != null) {
            return results[1];
          }
          return F.NIL;
        }
        if (leftHandSide.isFraction()) {
          // a fraction is the product of its numerator and the inverse of its denominator, and the
          // product has a protected head
          IExpr result = engine.evaluate(operatorAST(leftHandSide, ast.arg2()));
          // Tag `1` in `2` is Protected.
          Errors.printMessage(S.Set, "write", F.list(S.Times, leftHandSide), engine);
          return result;
        }
        if (leftHandSide.isAST() && !leftHandSide.isList() && head.isSymbol()
            && ((ISymbol) head).hasProtectedAttribute()) {
          // an expression with a protected head which evaluates to another value, or a rule, is
          // used with its value, but it can't be assigned to; an expression which keeps its form,
          // such as x^2 or Hold(x), has no value to change
          // the arguments are evaluated once, as the attributes of the head allow, so that a held
          // argument stays held and an argument like n++ isn't evaluated twice
          IAST target = engine.evalArgs((IAST) leftHandSide, ((ISymbol) head).getAttributes(), false)
              .orElse((IAST) leftHandSide);
          IExpr value = engine.evaluate(target);
          if (leftHandSide.isRuleAST() || !value.equals(target)) {
            IExpr result = engine.evaluate(operatorAST(value, ast.arg2()));
            // Tag `1` in `2` is Protected.
            Errors.printMessage(S.Set, "write", F.list(head, target), engine);
            return result;
          }
        }
      } catch (ValidateException ve) {
        return F.NIL;
      }
      // `1` is not a variable with a value, so its value cannot be changed.
      return Errors.printMessage(getFunctionSymbol(), "rvalue", F.list(leftHandSide), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    /**
     * Get the corresponding arithmetic head symbol for the function symbol in <code>
     * getFunctionSymbol()</code>
     *
     * @return
     */
    protected ISymbol getArithmeticSymbol() {
      return S.Plus;
    }

    protected IASTMutable getAST(final IExpr value) {
      return F.Plus(null, value);
    }

    /** The expression which computes the new value from the old one. */
    protected IAST operatorAST(IExpr oldValue, IExpr value) {
      return F.binaryAST2(getArithmeticSymbol(), oldValue, value);
    }

    /**
     * Get the head symbol of this function.
     *
     * @return
     */
    protected ISymbol getFunctionSymbol() {
      return S.AddTo;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  /** <code>ApplyTo(x, f)</code>, <code>x //= f</code> - set <code>x</code> to <code>f(x)</code>. */
  private static final class ApplyTo extends AddTo {
    @Override
    protected ISymbol getArithmeticSymbol() {
      return S.ApplyTo;
    }

    @Override
    protected IASTMutable getAST(final IExpr value) {
      return F.unaryAST1(value, S.Null);
    }

    @Override
    protected IAST operatorAST(IExpr oldValue, IExpr value) {
      return F.unaryAST1(value, oldValue);
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.ApplyTo;
    }
  }

  private static class KeyDropFrom extends AddTo {
    @Override
    protected ISymbol getArithmeticSymbol() {
      return S.KeyDrop;
    }

    @Override
    protected IASTMutable getAST(final IExpr value) {
      return F.KeyDrop(null, value);
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.KeyDropFrom;
    }
  }
  /**
   *
   *
   * <pre>
   * Arg(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the argument of the complex number <code>expr</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Argument_%28complex_analysis%29">Wikipedia - Argument
   * (complex_analysis)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Arg(1+I)
   * Pi/4
   * </pre>
   */
  private static class Arg extends AbstractFunctionEvaluator
      implements INumeric, DoubleUnaryOperator {

    @Override
    public boolean evalIsReal(IAST ast) {
      return (ast.argSize() == 1);
    }

    @Override
    public double applyAsDouble(double operand) {
      if (operand < 0) {
        return Math.PI;
      }
      return 0.0;
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      if (stack[top] < 0) {
        return Math.PI;
      } else if (stack[top] >= 0) {
        return 0;
      }
      throw new UnsupportedOperationException();
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNumber()) {
        return arg1.complexArg();
      } else if (arg1.isIndeterminate()) {
        return S.Indeterminate;
      } else if (arg1.isIntervalData()) {
        // a real number has the argument 0 or Pi
        final IAST zero = F.List(F.C0, S.LessEqual, S.LessEqual, F.C0);
        final IAST pi = F.List(S.Pi, S.LessEqual, S.LessEqual, S.Pi);
        return arg1.isNonNegativeResult() ? F.C0
            : arg1.isNegativeResult() ? S.Pi : F.IntervalData(zero, pi);
      } else if (arg1.isDirectedInfinity()) {
        IAST directedInfininty = (IAST) arg1;
        if (directedInfininty.isAST1()) {
          if (directedInfininty.isInfinity()) {
            return F.C0;
          }
          return F.Arg(directedInfininty.arg1());
        } else if (arg1.isComplexInfinity()) {
          // Indeterminate expression `1` encountered.
          Errors.printMessage(ast.topHead(), "indet", F.list(ast), engine);
          return F.Interval(F.list(F.CNPi, S.Pi));
        }

      } else if (arg1.isTimes() && arg1.first().isRealResult()) {
        IExpr first = arg1.first();
        if (first.isPositive()) {
          return F.Arg(arg1.rest());
        }
        if (first.isNegative() && !first.isMinusOne()) {
          return F.Arg(F.Times(F.CN1, arg1.rest()));
        }
      } else if (arg1.isPower()) {
        if (arg1.exponent().isFraction()) {
          IFraction exponent = (IFraction) arg1.exponent();
          if (exponent.numerator().isOne()) {
            IInteger n = exponent.denominator();
            if (!n.isMinusOne() && !n.isZero()) {
              // Arg(z^(1/n)) => Arg(z)/n
              return F.Divide(F.Arg(arg1.base()), n);
            }
          }
        }
        if (arg1.base().isE()) {
          IExpr exponent = arg1.exponent();
          IExpr imPart = AbstractFunctionEvaluator.imaginaryPart(exponent, false);
          if (imPart.isPresent()) {
            IExpr rePart = AbstractFunctionEvaluator.realPart(exponent, false);
            if (rePart.isZero() && !imPart.isZero()) {
              // Arg(E^(I*z)) => Re(z) + 2*Pi*Floor((Pi - Re(z))/(2*Pi))
              return F.Plus(
                  F.Times(F.C2, S.Pi, F.Floor(
                      F.Times(F.C1D2, F.Power(S.Pi, -1), F.Plus(S.Pi, F.Negate(F.Re(imPart)))))),
                  F.Re(imPart));
            }
            // Arg(E^z) => Im(z) + 2*Pi*Floor((Pi - Im(z))/(2*Pi))
            return F
                .Plus(
                    F.Times(F.C2, S.Pi,
                        F.Floor(
                            F.Times(F.C1D2, F.Power(S.Pi, -1), F.Plus(S.Pi, F.Negate(imPart))))),
                    imPart);
          }
        }
      } else if (arg1.isInterval()) {
        IAST interval = (IAST) arg1;
        if (interval.isAST1()) {
          IAST list = (IAST) interval.arg1();
          IExpr lhs = engine.evaluate(F.Arg(list.arg1()));
          IExpr rhs = engine.evaluate(F.Arg(list.arg2()));
          if (lhs.equals(rhs)) {
            return F.Interval(F.List(lhs, rhs));
          }
        }
      }
      if (arg1.isNumericFunction()) {
        return F.ArcTan(arg1.re(), arg1.im());
      }

      if (AbstractAssumptions.assumeNegative(arg1)) {
        return S.Pi;
      }
      if (AbstractAssumptions.assumePositive(arg1)) {
        return F.C0;
      }
      if (arg1.isAST()) {
        // the sign of a product or a power under the assumptions: Arg(a^2), Arg(-a), Arg(1/a^2)
        // for a>0, as Sign has it
        if (arg1.isPositiveResult()) {
          return F.C0;
        }
        if (arg1.isNegativeResult()) {
          return S.Pi;
        }
        if (arg1.isTimes()) {
          // a factor which is positive under the assumptions does not turn the direction:
          // Arg(a*b) is Arg(b) for a>0
          IAST times = (IAST) arg1;
          IAST rest = times.select(factor -> factor.isNumber() || !factor.isPositiveResult());
          if (rest.argSize() < times.argSize()) {
            return F.Arg(rest.oneIdentity1());
          }
        }
        if (arg1.isPlus()) {
          // a factor of every summand which is positive under the assumptions:
          // Arg(-a-I*Sqrt(3)*a) is Arg(-1-I*Sqrt(3)) for a>0
          IExpr positive = commonPositiveFactor((IAST) arg1);
          if (positive.isPresent()) {
            return F.Arg(engine.evaluate(F.Expand(F.Divide(arg1, positive))));
          }
        }
        if (arg1.isTimes() && arg1.first().isNumber() && arg1.first().re().isZero()) {
          // Arg(I*c*y) for a real c: +-Pi/2 by the sign of c*y
          IExpr imaginary = engine.evaluate(F.Times(F.CNI, arg1));
          if (imaginary.isPositiveResult()) {
            return F.CPiHalf;
          }
          if (imaginary.isNegativeResult()) {
            return F.CNPiHalf;
          }
        }
      }
      return F.NIL;
    }

    /**
     * A symbolic factor of every summand of <code>plus</code> which is positive under the
     * assumptions.
     *
     * @return {@link F#NIL} if there is none
     */
    private static @AllowNIL IExpr commonPositiveFactor(IAST plus) {
      IExpr first = plus.arg1();
      IAST candidates = first.isTimes() ? (IAST) first : F.List(first);
      for (IExpr factor : candidates) {
        if (!factor.isNumber() && factor.isPositiveResult()
            && plus.forAll(term -> term.equals(factor)
                || (term.isTimes() && ((IAST) term).contains(factor)))) {
          return factor;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      return ast.argSize() == 1
          ? PrecisionLoss.part(engine, ast.arg1(), ast.arg1().complexArg(), true)
          : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }
  /**
   * <pre>
   * Chop(numerical - expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * replaces numerical values in the <code>numerical-expr</code> which are close to zero with
   * symbolic value <code>0</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Chop(0.00000000001)
   * 0
   * </pre>
   */
  private static class Chop extends AbstractFunctionEvaluator {

    private static @AllowNIL IExpr chopNumber(final IExpr x, final double tolerance) {
      if (x.isUnderflow()) {
        // a magnitude below the range of numbers is below every tolerance
        return F.C0;
      }
      if (tolerance == Double.POSITIVE_INFINITY) {
        return x.isInexactNumber() ? F.C0 : F.NIL;
      }
      if (tolerance == 0.0) {
        // only the approximate zeros become exact ones
        if (!x.isInexactNumber()) {
          return F.NIL;
        }
        if (x.isZero()) {
          return F.C0;
        }
        return x instanceof org.matheclipse.core.expression.ComplexNum
            ? F.chopNumber((INumber) x, Double.MIN_VALUE)
            : F.NIL;
      }
      return x.isNumber() ? F.chopNumber((INumber) x, tolerance) : F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr expr = ast.arg1();
      double delta;
      if (ast.isAST2()) {
        IExpr tolerance = ast.arg2();
        if (!(tolerance instanceof IReal) && tolerance.isRealResult()
            && tolerance.isNumericFunction()) {
          // an exact numeric tolerance like Pi/10^6
          IExpr numeric = engine.evalN(tolerance);
          if (numeric instanceof IReal) {
            tolerance = numeric;
          }
        }
        if (tolerance instanceof IReal && (tolerance.isPositive() || tolerance.isZero())) {
          delta = tolerance.isZero() ? 0.0 : tolerance.evalfNaN();
        } else if (tolerance.isInfinity()) {
          // every approximate number is below an infinite tolerance
          delta = Double.POSITIVE_INFINITY;
        } else {
          // Tolerance specification `1` must be a non-negative number.
          return Errors.printMessage(S.Chop, "tolnn", F.List(ast.arg2()), engine);
        }
      } else {
        delta = Config.DEFAULT_CHOP_DELTA;
      }
      try {
        return F.subst(expr, x -> chopNumber(x, delta));
      } catch (Exception e) {
        Errors.rethrowsInterruptException(e);
      }

      return expr;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * Complex
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the head of complex numbers.
   *
   * </blockquote>
   *
   * <pre>
   * Complex(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * constructs the complex number <code>a + I * b</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Head(2 + 3*I)
   * Complex
   *
   * &gt;&gt; Complex(1, 2/3)
   * 1+I*2/3
   *
   * &gt;&gt; Abs(Complex(3, 4))
   * 5
   *
   * &gt;&gt; -2 / 3 - I
   * -2/3-I
   *
   * &gt;&gt; Complex(10, 0)
   * 10
   *
   * &gt;&gt; 0. + I
   * I*1.0
   *
   * &gt;&gt; 1 + 0*I
   * 1
   *
   * &gt;&gt; Head(1 + 0*I)
   * Integer
   *
   * &gt;&gt; Complex(0.0, 0.0)
   * 0.0
   *
   * &gt;&gt; 0.*I
   * 0.0
   *
   * &gt;&gt; 0. + 0.*I
   * 0.0
   *
   * &gt;&gt; 1. + 0.*I
   * 1.0
   *
   * &gt;&gt; 0. + 1.*I
   * I*1.0
   * </pre>
   *
   * <p>
   * Check nesting Complex
   *
   * <pre>
   * &gt;&gt; Complex(1, Complex(0, 1))
   * 0
   *
   * &gt;&gt; Complex(1, Complex(1, 0))
   * 1+I
   *
   * &gt;&gt; Complex(1, Complex(1, 1))
   * I
   * </pre>
   */
  private static final class Complex extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        if (ast.head() == S.Complex) {
          if (!ast.isAST2()) {
            return Errors.printArgMessage(ast, ARGS_2_2, engine);
          }
          IExpr realExpr = ast.arg1();
          IExpr imaginaryExpr = ast.arg2();
          if (realExpr.isRational() && imaginaryExpr.isRational()) {
            // already evaluated
          } else if (realExpr instanceof Num && imaginaryExpr instanceof Num) {
            // already evaluated
          } else {
            realExpr = engine.evaluate(realExpr);
            imaginaryExpr = engine.evaluate(imaginaryExpr);
            if (!realExpr.isNumber() || !imaginaryExpr.isNumber()) {
              return F.NIL;
            }
          }

          if (realExpr.isRational() && imaginaryExpr.isRational()) {
            IRational re;
            if (realExpr.isInteger()) {
              re = (IInteger) realExpr; // F.fraction((IInteger) arg1, F.C1);
            } else {
              re = (IFraction) realExpr;
            }
            IRational im;
            if (imaginaryExpr.isInteger()) {
              im = (IInteger) imaginaryExpr; // F.fraction((IInteger) arg2, F.C1);
            } else {
              im = (IFraction) imaginaryExpr;
            }
            return F.CC(re, im);
          }
          if (realExpr instanceof Num && imaginaryExpr instanceof Num) {
            // machine parts; arbitrary precision parts keep their digits in re + I*im below
            return F.complexNum(((INum) realExpr).doubleValue(),
                ((INum) imaginaryExpr).doubleValue());
          }
          if (realExpr.isRational() && imaginaryExpr instanceof Num) {
            // the machine imaginary part keeps a machine complex number, also if it is 0.
            return F.complexNum(realExpr.evalf(), imaginaryExpr.evalf());
          }
          if (realExpr.isNumber() && imaginaryExpr.isNumber()) {
            return F.Plus(realExpr, F.Times(F.CI, imaginaryExpr));
          }

          // don't optimize this way:
          // if (imaginaryExpr.isZero()) {
          // return realExpr;
          // }
          // if (realExpr.isZero()) {
          // return F.Times(F.CI, imaginaryExpr);
          // }
        }
      } catch (Exception e) {
        Errors.rethrowsInterruptException(e);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.NUMERICFUNCTION);
    }
  }
  private static final class ConditionalExpression extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      IExpr arg2Evaled = engine.evaluate(arg2);
      if (arg2Evaled.isTrue()) {
        return ast.arg1();
      }
      if (arg2Evaled.isFalse()) {
        return S.Undefined;
      }
      IAssumptions oldAssumptions = engine.getAssumptions();
      try {
        if (oldAssumptions != null) {
          // oldAssumptions may be set by Refine, Solve,... "wrapping" functions
          // so we add possible assumptions here to the engine,
          // so that they are used for the evaluation of arg1
          engine.setAssumptions(IAssumptions.extend(oldAssumptions, arg2Evaled));
        }

        IExpr arg1Evaled = engine.evaluate(arg1);
        if (arg1Evaled.isConditionalExpression()) {
          return F.ConditionalExpression(arg1Evaled.first(),
              F.And(arg2Evaled, arg1Evaled.second()));
        }
        if (arg1Evaled.equals(arg1) && arg2Evaled.equals(arg2)) {
          return F.NIL;
        }
        return F.ConditionalExpression(arg1Evaled, arg2Evaled);
      } finally {
        engine.setAssumptions(oldAssumptions);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set NUMERICFUNCTION
      // newSymbol.setAttributes(Attribute.NUMERICFUNCTION);
    }
  }
  /**
   *
   *
   * <pre>
   * Conjugate(z)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the complex conjugate of the complex number <code>z</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Conjugate(3 + 4*I)
   * 3 - 4 I
   *
   * &gt;&gt; Conjugate(3)
   * 3
   *
   * &gt;&gt; Conjugate(a + b * I)
   * -I*Conjugate(b)+Conjugate(a)
   *
   * &gt;&gt; Conjugate({{1, 2 + I*4, a + I*b}, {I}})
   * {{1,2-I*4,-I*Conjugate(b)+Conjugate(a)},{-I}}
   *
   * &gt;&gt; {Conjugate(Pi), Conjugate(E)}
   * {Pi,E}
   *
   * &gt;&gt; Conjugate(1.5 + 2.5*I)
   * 1.5+I*(-2.5)
   * </pre>
   */
  private static final class Conjugate extends AbstractTrigArg1 implements INumeric {

    /**
     * Conjugate numbers and special objects like <code>Infinity</code> and <code>Indeterminate
     * </code>.
     *
     * @param arg1
     * @return {@link F#NIL} if the evaluation wasn't possible
     */
    private @AllowNIL IExpr conjugate(IExpr arg1) {
      if (arg1.isNumber()) {
        return arg1.conjugate();
      }
      if (SymbolicArrayUtil.isArrayValued(arg1)) {
        return SymbolicArrayFunctions.conjugateSymbolic(arg1);
      }
      if (arg1.isQuantity()) {
        return QuantityOps.mapMagnitude((IAST) arg1, S.Conjugate, EvalEngine.get());
      }
      if (arg1.isRealResult() || arg1.isRealVector() || arg1.isRealMatrix()) {
        return arg1;
      }
      if (arg1.isAbs() || arg1.isAST(S.Re, 2) || arg1.isAST(S.Im, 2) || arg1.isAST(S.Arg, 2)) {
        // real for every number
        return arg1;
      }
      if (arg1.isDirectedInfinity()) {
        IAST directedInfininty = (IAST) arg1;
        if (directedInfininty.isComplexInfinity()) {
          return F.CComplexInfinity;
        }
        if (directedInfininty.isAST1()) {
          if (directedInfininty.isInfinity()) {
            return F.CInfinity;
          }
          IExpr conjug = F.eval(F.Conjugate(directedInfininty.arg1()));
          return F.Times(conjug, F.CInfinity);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (AroundFunctions.isAround(ast.arg1()) && ast.arg1().first().isReal()) {
        return ast.arg1();
      }
      return super.evaluate(ast, engine);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return stack[top];
    }

    /**
     * The conjugate <code>(-1)^(-r)</code> of <code>(-1)^r == E^(I*Pi*r)</code>, written as
     * <code>-(-1)^(1-r)</code> for a positive <code>r</code> and with <code>Sqrt(3)</code> for the
     * cubic roots.
     */
    private static IExpr conjugateRootOfUnity(IFraction r) {
      if (r.denominator().equals(F.C3)) {
        // 1 and 5 modulo 6 have the real part 1/2, 1 and 2 a positive imaginary part
        final int k = r.numerator().mod(F.C6).toIntDefault();
        return F.Plus(k == 1 || k == 5 ? F.C1D2 : F.CN1D2,
            F.Times(k < 3 ? F.CC(0L, 1L, -1L, 2L) : F.CC(0L, 1L, 1L, 2L), F.CSqrt3));
      }
      return r.isPositive() ? F.Negate(F.Power(F.CN1, F.C1.subtract(r)))
          : F.Power(F.CN1, r.negate());
    }

    private static boolean isReflectionSymmetric(IExpr head) {
      return head == S.Sin || head == S.Cos || head == S.Tan || head == S.Cot || head == S.Sec
          || head == S.Csc || head == S.Sinh || head == S.Cosh || head == S.Tanh || head == S.Coth
          || head == S.Sech || head == S.Csch;
    }

    @Override
    public @AllowNIL IExpr evaluateArg1(final IExpr arg1, EvalEngine engine) {
      if (arg1 == S.Undefined) {
        return S.Undefined;
      }
      if (arg1.isAST(S.Erf, 2) || arg1.isAST(S.Erfc, 2)) {
        // entire functions which are real on the real axis
        return F.unaryAST1(arg1.head(), F.Conjugate(arg1.first()));
      }
      IExpr temp = conjugate(arg1);
      if (temp.isPresent()) {
        return temp;
      }
      if (arg1.isPower()) {
        IExpr base = arg1.base();
        if (base.isPositiveResult()) {
          return F.Power(base, F.Conjugate(arg1.exponent()));
        }
        if (arg1.exponent().isInteger()) {
          // an integer power has no branch cut: Conjugate(z^n) = Conjugate(z)^n
          return F.Power(F.Conjugate(base), arg1.exponent());
        }
        if (base.isMinusOne() && arg1.exponent().isFraction()) {
          return conjugateRootOfUnity((IFraction) arg1.exponent());
        }
      }
      if (arg1.isPlus()) {
        return arg1.mapThread(F.Conjugate(F.Slot1), 1);
      }
      if (arg1.isAST1() && isReflectionSymmetric(arg1.head())) {
        // f(Conjugate(z)) for a function which is real on the real axis and has no branch cut;
        // used only if the conjugate of the argument is known
        IExpr conjugatedArg = engine.evaluate(F.Conjugate(arg1.first()));
        if (conjugatedArg.isFree(S.Conjugate, true)) {
          return F.unaryAST1(arg1.head(), conjugatedArg);
        }
      }
      if (arg1.isTimes()) {
        IASTAppendable result = F.NIL;
        IASTAppendable clone = ((IAST) arg1).copyAppendable();
        int i = 1;
        while (i < clone.size()) {
          temp = conjugate(clone.get(i));
          if (temp.isPresent()) {
            clone.remove(i);
            if (result.isNIL()) {
              result = ((IAST) arg1).copyHead();
            }
            result.append(temp);
            continue;
          }
          i++;
        }
        if (result.isPresent()) {
          if (clone.isAST0()) {
            return result;
          }
          if (clone.isAST0()) {
            result.append(F.Conjugate(clone.arg1()));
            return result;
          }
          result.append(F.Conjugate(clone));
          return result;
        }
      } else if (arg1.isConjugate()) {
        return arg1.first();
      } else if (arg1.isAST(S.Zeta, 2)) {
        return F.Zeta(F.Conjugate(arg1.first()));
      } else if (arg1.isAST(S.Zeta, 3) && arg1.first().isReal() && arg1.second().isReal()) {
        return F.Zeta(F.Conjugate(arg1.first()), F.Conjugate(arg1.second()));
      }
      if (arg1.isNumericFunction(true)) {
        IExpr im = arg1.im();
        if (im.isFree(S.Re) && im.isFree(S.Im)) {
          // arg1 - 2 * im * I
          return F.Subtract(arg1, F.Times(F.C2, F.CI, im));
        }
      }
      if (arg1.isInterval()) {
        return IntervalSym.mapSymbol(S.Conjugate, (IAST) arg1);
      }
      return F.NIL;
    }

    @Override
    public IExpr numericEval(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      return evaluateArg1(arg1, engine);
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      return ast.argSize() == 1 ? ast.arg1().conjugate() : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }
  private static class CubeRoot extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr base = ast.arg1();
      if (base.isNumericFunction(true)) {
        if (base.isComplex() || base.isComplexNumeric()) {
          // The parameter `1` should be real-valued.
          return Errors.printMessage(ast.topHead(), "preal", F.list(base), engine);
        }
        if (base.isPositiveResult()) {
          // only an inexact base: an exact one stays exact also in an input with N(x, p)
          if (engine.isArbitraryMode() && base.isReal() && base.isInexactNumber()) {
            FixedPrecisionApfloatHelper h = EvalEngine.getApfloat(engine);
            try {
              return F.num(h.cbrt(((IReal) base).apfloatValue()));
            } catch (RuntimeException rex) {
              Errors.rethrowsInterruptException(rex);
              //
            }
          }
          return F.Power(base, F.C1D3);
        }
        return F.Times(F.CN1, F.Power(F.Negate(base), F.C1D3));
      }
      return F.Surd(base, F.C3);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }
  /**
   *
   *
   * <pre>
   * Decrement(x)
   *
   * x--
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * decrements <code>x</code> by <code>1</code>, returning the original value of <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a = 5
   * &gt;&gt; a--
   * 5
   *
   * &gt;&gt; a
   * 4
   * </pre>
   */
  private static class Decrement extends AbstractFunctionEvaluator {

    public Decrement() {
      super();
    }

    private IExpr assignPart(IExpr part, IExpr value, EvalEngine engine) {
      IExpr oldResult = engine.evaluate(part);
      IASTMutable operator = getAST();
      operator.set(1, oldResult);
      IExpr newResult = engine.evaluate(operator);
      engine.evaluate(F.Set(part, newResult));
      // return oldResult;
      return getResult(oldResult, newResult);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        // {a, b}++ changes every element and gives the list of their results
        return ((IAST) arg1).map(element -> engine.evaluate(ast.setAtCopy(1, element)), 1);
      }
      try {
        if (arg1.isASTSizeGE(S.Part, 3) && arg1.first().isSymbol()) {
          ISymbol sym = (ISymbol) arg1.first();
          if (sym.hasAssignedSymbolValue()) {
            return assignPart(arg1, F.CN1, engine);
          }
          // `1` is not a variable with a value, so its value cannot be changed.
          return Errors.printMessage(ast.topHead(), "rvalue", F.list(sym), engine);
        }
        if (arg1.isAST() && arg1.head().isSymbol() && !arg1.isBuiltInFunction()) {
          // an indexed target such as `counter["a"]++` - see the same branch in AddTo
          IExpr oldValue = engine.evaluate(arg1);
          if (oldValue.equals(arg1)) {
            // `1` is not a variable with a value, so its value cannot be changed.
            return Errors.printMessage(ast.topHead(), "rvalue", F.list(arg1), engine);
          }
          return assignPart(arg1, F.CN1, engine);
        }
        if (arg1.isSymbol()) {
          ISymbol sym = (ISymbol) arg1;
          if (sym.hasAssignedSymbolValue()) {
            IExpr[] results =
                ((ISymbol) arg1).reassignSymbolValue(getAST(), getFunctionSymbol(), engine);
            if (results != null) {
              return getResult(results[0], results[1]);
            }
          } else {
            // `1` is not a variable with a value, so its value cannot be changed.
            return Errors.printMessage(ast.topHead(), "rvalue", F.list(sym), engine);
          }
        } else {
          // `1` is not a variable with a value, so its value cannot be changed.
          return Errors.printMessage(ast.topHead(), "rvalue", F.list(arg1), engine);
        }
      } catch (ValidateException ve) {
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    protected IASTMutable getAST() {
      return F.Plus(null, F.CN1);
    }

    protected ISymbol getFunctionSymbol() {
      return S.Decrement;
    }

    protected IExpr getResult(IExpr symbolValue, IExpr calculatedResult) {
      return symbolValue;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  private static class Differences extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1 instanceof SparseArrayExpr) {
        final SparseArrayExpr differences =
            sparseDifferences((SparseArrayExpr) arg1, ast, engine);
        if (differences != null) {
          // the differences are a list
          return differences.normal(false);
        }
      }
      int c = 1;
      if (ast.isAST3() || (ast.isAST2() && ast.arg2().isList())) {
        if (arg1.isSparseArray()) {
          arg1 = arg1.normal(false);
        }
        if (arg1.isList()) {
          // Differences(list, {n1, n2, ...}) or Differences(list, n, s) with the step s
          return org.matheclipse.core.reflection.system.Ratios.steppedOperation(ast, ast.arg2(),
              ast.isAST3() ? ast.arg3() : F.C1, (IAST) arg1,
              (later, earlier) -> F.Subtract(later, earlier), engine);
        }
      }

      // Parse the second argument if it exists
      if (ast.isAST2()) {
        int n = ast.arg2().toMachineInt();
        if (n == Config.INVALID_INT) {
          return F.NIL;
        }
        if (n < 0) {
          // Single or list of non-negative machine-sized integers expected at position 2 of 2.
          return Errors.printPositionMessage(ast.topHead(), "ilsmn", ast, 2, engine);
        }
        c = n;
      }

      // Execute for both 1-argument and 2-argument forms
      if (ast.isAST1() || ast.isAST2()) {
        if (arg1.isSparseArray()) {
          arg1 = arg1.normal(false);
        }

        if (arg1.isList()) {
          if (c == 0) {
            return arg1;
          }

          IExpr current = arg1;
          // Apply the first-order difference 'c' times
          for (int i = 0; i < c; i++) {
            if (current.argSize() < 2) {
              return F.CEmptyList;
            }
            current = engine.evaluate(firstDifferences((IAST) current));
          }
          return current;

        } else if (arg1.isNumber()) {
          // List or SparseArray or structured array expected at position 1 in 2.
          return Errors.printPositionMessage(ast.topHead(), "listrp", ast, 1, engine);
        }
      }

      return F.NIL;
    }

    /**
     * The differences of a sparse array for an order and a step or lists of them for the levels.
     *
     * @return <code>null</code> for an invalid specification
     */
    private static SparseArrayExpr sparseDifferences(SparseArrayExpr array, IAST ast,
        EvalEngine engine) {
      final IExpr orderSpec = ast.argSize() >= 2 ? ast.arg2() : F.C1;
      final IExpr stepSpec = ast.isAST3() ? ast.arg3() : F.C1;
      final PerLevelIntSpec orders = PerLevelIntSpec.create(orderSpec);
      final PerLevelIntSpec steps = PerLevelIntSpec.create(stepSpec);
      if (orders == null || steps == null || !orders.allMatch(n -> n >= 0)) {
        return null;
      }
      final int levels = Math.max(orders.levels(), steps.levels());
      if (levels > array.getDimension().length) {
        return null;
      }
      SparseArrayExpr result = array;
      for (int level = 1; level <= levels; level++) {
        // a single order or step is the one of every level
        final int order = orders.levels() == 1 ? orders.get(1) : orders.get(level, 0);
        final int step = steps.levels() == 1 ? steps.get(1) : steps.get(level, 1);
        for (int k = 0; k < order && result.getDimension()[level - 1] > 0; k++) {
          engine.checkTimeLimit();
          final SparseArrayExpr next = result.differences(level, step, engine);
          if (next.equals(result)) {
            break;
          }
          result = next;
        }
      }
      return result;
    }

    /**
     * The successive differences {@code {a2 - a1, a3 - a2, ...}} of the elements at the first
     * level. The elements may themselves be lists (a list of points gives the list of difference
     * vectors), so the subtraction is left to {@code Subtract}, which threads over them.
     *
     * @param list a list with at least two elements
     */
    private static IAST firstDifferences(IAST list) {
      final int n = list.argSize();
      IASTAppendable result = F.ListAlloc(n - 1);
      for (int i = 1; i < n; i++) {
        result.append(F.Subtract(list.get(i + 1), list.get(i)));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class DirectedInfinity extends AbstractFunctionEvaluator {

    public static IExpr timesInf(IAST inf, IExpr a2) {
      if (inf.isAST1()) {
        IExpr result;
        IExpr a1 = inf.arg1();
        if (a1.isNumber()) {
          if (a2.isNumber()) {
            result = a1.times(a2);
            if (result.isReal()) {
              if (result.isNegative()) {
                return F.CNInfinity;
              } else {
                return F.CInfinity;
              }
            } else if (result.isImaginaryUnit()) {
              return F.DirectedInfinity(F.CI);
            } else if (result.isNegativeImaginaryUnit()) {
              return F.DirectedInfinity(F.CNI);
            }
          } else if (a2.isSymbol()) {
            if (a1.isOne()) {
              return F.DirectedInfinity(a2);
            } else if (a1.isMinusOne() || a1.equals(F.CI) || a1.equals(F.CNI)) {
              return F.DirectedInfinity(F.Times(a1, a2));
            }
          }
        } else if (a1.isSymbol()) {
          if (a2.isReal()) {
            if (a2.isNegative()) {
              return F.DirectedInfinity(F.Times(F.CN1, F.Sign(a1)));
            } else {
              return F.DirectedInfinity(a1);
            }
          } else if (a2.equals(F.CI)) {
            return F.DirectedInfinity(F.Times(F.CI, a1));
          } else if (a2.equals(F.CNI)) {
            return F.DirectedInfinity(F.Times(F.CNI, F.Sign(a1)));
          }
        }
        result = F.Divide(F.Times(a1, a2), F.Abs(F.Times(a1, a2)));
        return F.DirectedInfinity(result);
      }
      // ComplexInfinity
      return inf;
    }

    /**
     * Test if the absolute value of an inexact direction is 1 up to the rounding of the division
     * which normalised it. Dividing by such a value again only moves the last digit, possibly
     * back and forth without an end.
     */
    private static boolean isRoundedOne(IExpr abs) {
      if (!abs.isReal()) {
        return false;
      }
      if (abs instanceof ApfloatNum) {
        // the digits of the calculation, which a number of a low precision has too
        Apfloat value = ((ApfloatNum) abs).extendedValue();
        double tolerance = Math.pow(10.0, 1.0 - value.precision());
        return Math.abs(value.subtract(Apfloat.ONE).doubleValue()) <= tolerance;
      }
      return Math.abs(((IReal) abs).subtract(F.C1).evalf()) <= 4.0 * Config.MACHINE_EPSILON;
    }

    /**
     * Fold {@code DirectedInfinity[a1] * a2} when {@code a2} is a symbolic expression whose real
     * and imaginary parts are both real-valued and free of nested {@code Re}/{@code Im} calls.
     *
     * <p>
     * Computes {@code z = a1*a2}, evaluates {@code Re(z)} and {@code Im(z)} symbolically, and
     * returns {@code DirectedInfinity[ z / Sqrt[Re(z)^2 + Im(z)^2] ]}.
     *
     * @param inf a {@code DirectedInfinity[a1]} AST (must satisfy {@code isAST1()})
     * @param a2 the symbolic factor to fold in
     * @return the normalised {@code DirectedInfinity} or {@link F#NIL}
     */
    public static @AllowNIL IExpr timesInfSymbolic(IAST inf, IExpr a2) {
      if (!inf.isAST1()) {
        return F.NIL;
      }
      final EvalEngine engine = EvalEngine.get();
      final IExpr a1 = inf.arg1();

      // Compute product z = a1 * a2
      final IExpr z = engine.evaluate(F.Times(a1, a2));
      if (z.isZero()) {
        return S.Indeterminate;
      }
      // Numeric product: hand off to the existing numeric path
      if (z.isNumber()) {
        return timesInf(F.DirectedInfinity(F.C1), z);
      }

      // Symbolic Re/Im splitter: only proceed when both parts are determinably real and free of
      // nested Re/Im.
      final IExpr re = engine.evaluate(F.Re(z));
      final IExpr im = engine.evaluate(F.Im(z));
      if (re.isRealResult() && im.isRealResult() && re.isFree(S.Re) && re.isFree(S.Im)
          && im.isFree(S.Re) && im.isFree(S.Im)) {

        final IExpr absSquared = engine.evaluate(F.Plus(F.Sqr(re), F.Sqr(im)));
        if (absSquared.isZero()) {
          return S.Indeterminate;
        }
        if (!absSquared.isPositiveResult()) {
          // z isn't known to be unequal 0. Normalising by Sqrt(absSquared) would silently assume
          // it is, e.g. a*Infinity would become Infinity for the assumption a>=0 although it is
          // Indeterminate for a==0. Keep the product unevaluated instead.
          return F.NIL;
        }
        // Normalise: z / Sqrt( Re(z)^2 + Im(z)^2 )
        final IExpr normalised = engine.evaluate(F.Divide(z, F.Sqrt(absSquared)));
        return F.DirectedInfinity(normalised);
      }
      return F.NIL;
    }


    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        boolean numericMode = engine.isNumericMode();
        try {
          engine.setNumericMode(false);
          IExpr arg1 = ast.arg1();
          if (arg1.isIndeterminate() || arg1.isZero()) {
            return F.CComplexInfinity;
          }
          if (arg1.isDirectedInfinity()) {
            // the direction of an infinite quantity is the direction of the quantity itself
            return arg1;
          }
          if (arg1.isReal()) {
            if (arg1.equals(F.C1) || arg1.equals(F.CN1)) {
              return F.NIL;
            }
            if (arg1.isNegative()) {
              return F.CNInfinity;
            } else {
              return F.CInfinity;
            }
          }
          if (arg1.isInterval() || arg1.isIntervalData()) {
            // The direction of an interval normalises to the interval of its signs:
            // DirectedInfinity(Interval({-42,42})) is DirectedInfinity(Interval({-1,1})), and one
            // that stays on a single side of zero collapses to +/-Infinity. Sign() computes
            // exactly that, so ask it rather than dividing by Abs() below: for an interval that
            // quotient is not a direction, and it never settles either, because Abs() of an
            // interval stays unevaluated and every pass wraps the previous quotient in one more.
            IExpr sign = engine.evaluate(F.Sign(arg1));
            if (sign.isPresent() && !sign.isAST(S.Sign) && !sign.equals(arg1)) {
              return F.DirectedInfinity(sign);
            }
            return F.NIL;
          }
          if (!arg1.isOne() && arg1.isNumericFunction(true)) {
            IExpr abs = arg1.abs();
            IExpr a1 = engine.evalN(abs);
            if (!a1.isOne() && !(arg1.isInexactNumber() && isRoundedOne(a1))) {
              IExpr arg1Abs = engine.evaluate(F.Divide(arg1, abs));
              if (!arg1Abs.equals(arg1)) {
                return F.DirectedInfinity(arg1Abs);
              }
            }
          }

          if (arg1.isTimes() || arg1.isPower()) {
            Optional<IExpr[]> parts = AlgebraUtil.fractionalPartsTimesPower((IAST) arg1, true,
                false, false, false, false, false);
            if (parts.isPresent()) {
              final IExpr numerator = parts.get()[0];
              final IExpr denominator = parts.get()[1];
              if (!denominator.isOne() && !(denominator.isAST(S.Sign) || numerator.isAST(S.Sign))) {
                IExpr tmp = engine.evaluate(F.Times(F.Sign(numerator), //
                    F.Power(F.Sign(denominator), F.CN1)));
                if (!tmp.equals(arg1)) {
                  return F.DirectedInfinity(tmp);
                }
              }
            }
          } else if (arg1.isPlus()) {
            // Normalize the direction of a symbolic Plus argument, e.g.
            // DirectedInfinity((-I*3/2*y)/E + I*3/2*E*y) -> DirectedInfinity(I*Sign(y)).
            // Only proceed when Factor turns the sum into a product/power, so that Sign
            // distributes over the factors. A genuinely irreducible direction (e.g. a+I*b)
            // leaves Factor returning a Plus and is left untouched.
            IExpr factored = engine.evaluate(F.Factor(arg1));
            if (factored.isTimes() || factored.isPower()) {
              IExpr dir = engine.evaluate(F.Sign(factored));
              if (dir.isPresent() && !dir.isAST(S.Sign) && !dir.equals(arg1)) {
                return F.DirectedInfinity(dir);
              }
            }
          }
        } finally {
          engine.setNumericMode(numericMode);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set ISymbol.NUMERICFUNCTION);
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * Divide(a, b)
   *
   * a / b
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents the division of <code>a</code> by <code>b</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; 30 / 5
   * 6
   *
   * &gt;&gt; 1 / 8
   * 1/8
   *
   * &gt;&gt; Pi / 4
   * Pi / 4
   * </pre>
   *
   * <p>
   * Use <code>N</code> or a decimal point to force numeric evaluation:
   *
   * <pre>
   * &gt;&gt; Pi / 4.0
   * 0.7853981633974483
   *
   * &gt;&gt; N(1 / 8)
   * 0.125
   * </pre>
   *
   * <p>
   * Nested divisions:
   *
   * <pre>
   * &gt;&gt; a / b / c
   * a/(b*c)
   *
   * &gt;&gt; a / (b / c)
   * (a*c)/b
   *
   * &gt;&gt; a / b / (c / (d / e))
   * (a*d)/(b*c*e)
   *
   * &gt;&gt; a / (b ^ 2 * c ^ 3 / e)
   * (a*e)/(b^2*c^3)
   *
   * &gt;&gt; 1 / 4.0
   * 0.25
   *
   * &gt;&gt; 10 / 3 // FullForm
   * "Rational(10,3)"
   *
   * &gt;&gt; a / b // FullForm
   * "Times(a, Power(b, -1))"
   * </pre>
   */
  private static class Divide extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr numerator = ast.arg1();
      final IExpr denominator = ast.arg2();
      if (denominator.isZero()) {
        // Power decides: a nonzero numerator gives ComplexInfinity, 0/0 Indeterminate
        return F.Times(numerator, F.Power(denominator, F.CN1));
      }
      if (denominator.isReal() && numerator.isReal()
          && (denominator instanceof Num || numerator instanceof Num)
          && !(denominator instanceof ApfloatNum || numerator instanceof ApfloatNum)) {
        // a true division: 3.*(1/10) would multiply with the rounded reciprocal
        final double quotient = numerator.evalf() / denominator.evalf();
        if (Double.isFinite(quotient) && quotient != 0.0) {
          return F.num(quotient);
        }
      }
      // rewrite to arg1 * arg2^(-1)
      return F.Divide(numerator, denominator);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * DivideBy(x, dx)
   *
   * x /= dx
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is equivalent to <code>x = x / dx</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a = 10
   * &gt;&gt; a /= 2
   * 5
   *
   * &gt;&gt; a
   * 5
   * </pre>
   */
  private static class DivideBy extends AddTo {

    @Override
    protected ISymbol getArithmeticSymbol() {
      return S.Divide;
    }

    @Override
    protected IASTMutable getAST(final IExpr value) {
      return F.Times(null, F.Power(value, F.CN1));
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.DivideBy;
    }
  }

  /**
   *
   *
   * <pre>
   * Gamma(z)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the gamma function on the complex number <code>z</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Gamma(8)
   * 5040
   *
   * &gt;&gt; Gamma(1/2)
   * Sqrt(Pi)
   *
   * &gt;&gt; Gamma(2.2)
   * 1.1018024908797128
   * </pre>
   */
  /**
   * Maximum <code>n</code> for which {@code FunctionExpand(Gamma(n,z))} expands the incomplete
   * gamma function into its finite sum. The sum has <code>n</code> terms, so a bound keeps a large
   * first argument from blowing up the expression.
   */
  private static final int MAX_GAMMA_FUNCTION_EXPAND = 256;

  private static final class Gamma extends AbstractFunctionEvaluator implements IFunctionExpand {

    @Override
    public boolean evalIsReal(IAST ast) {
      if (ast.argSize() == 1) {
        IExpr a1 = ast.arg1();
        if (a1.isPositiveResult()) {
          return true;
        }
        if (a1.isNegativeResult()) {
          if (a1.isIntegerResult()) {
            return false;
          }
          return true;
        }
      } else if (ast.argSize() == 2) {
        IExpr a1 = ast.arg1();
        IExpr a2 = ast.arg2();
        if (a2.isPositiveResult()) {
          return true;
        }
        if (a1.isPositiveResult()) {
          if (a2.isNonNegativeResult()) {
            return true;
          }
          if (a1.isIntegerResult()) {
            return true;
          }
        }
      }
      return false;
    }

    /**
     * <code>Gamma(0,from,to)</code>, the integral of <code>E^(-t)/t</code>, if one of its limits is
     * <code>0</code>: the direction of the infinity is known for a number as the other limit.
     */
    private static @AllowNIL IExpr exponentialIntegralFromZero(IExpr a, IExpr from, IExpr to) {
      final boolean isLower = isZeroNumber(from);
      if (!isZeroNumber(a) || isLower == isZeroNumber(to)) {
        return F.NIL;
      }
      final IExpr limit = isLower ? to : from;
      if (limit.isNumericFunction()) {
        return isLower ? F.CInfinity : F.CNInfinity;
      }
      return limit.isDirectedInfinity() ? F.NIL : F.CComplexInfinity;
    }

    /** Is <code>x</code> an exact or an inexact zero, but not a tiny number? */
    private static boolean isZeroNumber(IExpr x) {
      return x.isNumber() && ApfloatNumbers.isZeroValue(((INumber) x).apcomplexValue());
    }

    private static @AllowNIL IExpr basicRewrite2(final IExpr o0, final IExpr z) {
      if (o0.isInfinity() && z.isDirectedInfinity()) {
        return S.Indeterminate;
      }
      if (F.isExactZero(z)) {
        if (F.isExactZero(o0)) {
          return F.CInfinity;
        }
        if (o0.isMathematicalIntegerNegative()) {
          return F.CComplexInfinity;
        }
        if (o0.isPositiveResult()) {
          return F.Gamma(o0);
        }
        IExpr re = o0.re();
        if (re.isNegative()) {
          return F.CComplexInfinity;
        }
        if (re.isPositive()) {
          return F.Gamma(o0);
        }
        if (re.isZero() && o0.isNumber()) {
          // the integral oscillates at its lower limit
          return S.Indeterminate;
        }
      }
      return F.NIL;
    }

    private @AllowNIL IExpr basicRewrite1(final IExpr arg1) {
      if (F.isExactZero(arg1)) {
        return F.CComplexInfinity;
      }
      if (arg1.isMathematicalIntegerNegative()) {
        return F.CComplexInfinity;
      }
      return F.NIL;
    }

    public @AllowNIL IExpr e1ObjArg(final IExpr arg1) {
      IExpr temp = basicRewrite1(arg1);
      if (temp.isPresent()) {
        return temp;
      }
      if (arg1.isIntegerResult()) {
        // negative case handled by basicRewrite1()
        if (arg1.isNonNegativeResult()) {
          temp = arg1.subtract(F.C1);
          return temp.isInteger() ? ((IInteger) temp).factorial() : F.Factorial(temp);
        }
        return F.NIL;
      }
      if (arg1.isFraction()) {
        IFraction frac = (IFraction) arg1;
        if (frac.denominator().equals(C2)) {
          IInteger n = frac.numerator();
          if (F.isNotPresent(n.toIntDefault())) {
            // the double factorial of such a number isn't computed, only its inexact value
            return F.NIL;
          }
          if (arg1.isNegative()) {
            // (-2)^((n+1)/2) * Sqrt(Pi) / n!!
            n = n.negate();
            return Times(Power(F.CN2, Times(C1D2, Plus(C1, n))), F.CSqrtPi,
                Power(Factorial2(n), CN1));
          } else {
            // Sqrt(Pi) * (n-2)!! / 2^((n-1)/2)
            return Times(F.CSqrtPi, Factorial2(n.subtract(C2)),
                Power(C2, Times(C1D2, Subtract(C1, n))));
          }
        }
      } else if (arg1.isAST()) {
        IAST z = (IAST) arg1;
        if (z.isAST(Conjugate, 2)) {
          // mirror symmetry for Conjugate()
          return Conjugate(F.Gamma(z.arg1()));
        }
        if (z.isOverflow() || z.isUnderflow()) {
          return F.Overflow();
        }
      }
      return NIL;
    }

    // @Override
    // public IExpr e1ApcomplexArg(Apcomplex arg1) {
    // if (arg1.isInteger() && arg1.real().compareTo(Apfloat.ZERO) < 0) {
    // return F.CComplexInfinity;
    // }
    // return F.complexNum(ApcomplexMath.gamma(arg1));
    // }
    //
    // @Override
    // public IExpr e1ApfloatArg(Apfloat arg1) {
    // FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
    // try {
    // if (arg1.isInteger() && arg1.compareTo(Apfloat.ZERO) < 0) {
    // return F.CComplexInfinity;
    // }
    // return F.num(h.gamma(arg1));
    // } catch (ArithmeticException aex1) {
    // try {
    // return F.complexNum(h.gamma(new Apcomplex(arg1, Apcomplex.ZERO)));
    // } catch (ArithmeticException aex2) {
    // return F.NIL;
    // }
    // }
    // }
    //
    // @Override
    // public IExpr e1DblComArg(final IComplexNum c) {
    // // Apcomplex gamma =
    // // ApcomplexMath.gamma(c.apcomplexNumValue(Config.MACHINE_PRECISION).apcomplexValue());
    // // return F.complexNum(gamma.real().doubleValue(), gamma.imag().doubleValue());
    // if (c.isNumIntValue() && c.getRealPart() < 0) {
    // return F.CComplexInfinity;
    // }
    //
    // // TODO improve lanczos approx:
    // return F.complexNum(lanczosApproxGamma(c.evalfc()));
    // }
    //
    // @Override
    // public IExpr e1DblArg(final INum arg1) {
    // double d1 = arg1.doubleValue();
    // if (arg1.isNumIntValue() && d1 < 0) {
    // return F.CComplexInfinity;
    // }
    // double gamma = org.hipparchus.special.Gamma.gamma(d1);
    // if (Double.isNaN(gamma)) {
    // if (d1 > 0.0) {
    // // Overflow occurred in computation.
    // Errors.printMessage(S.Gamma, "ovfl", F.CEmptyList, EvalEngine.get());
    // return F.Overflow();
    // }
    // return e1DblComArg(F.complexNum(d1));
    // }
    // return num(gamma);
    // }
    //
    // @Override
    // public IExpr e2DblComArg(final IComplexNum d0, final IComplexNum d1) {
    // if (d0.isZero() && d1.isZero()) {
    // return F.CInfinity;
    // }
    // return F.complexNum(GammaJS.gamma(d0.evalfc(), d1.evalfc()));
    // }
    //
    // @Override
    // public IExpr e2ApcomplexArg(final ApcomplexNum arg1, final ApcomplexNum arg2) {
    // try {
    // return F.complexNum(ApcomplexMath.gamma(arg1.apcomplexValue(), arg2.apcomplexValue()));
    // } catch (ArithmeticException ae) {
    // }
    // return F.NIL;
    // }
    //
    // @Override
    // public IExpr e2ApfloatArg(final ApfloatNum arg1, final ApfloatNum arg2) {
    // try {
    // return F.num(ApfloatMath.gamma(arg1.apfloatValue(), arg2.apfloatValue()));
    // } catch (ArithmeticException aex1) {
    // try {
    // return e2ApcomplexArg(ApcomplexNum.valueOf(arg1.apfloatValue()),
    // ApcomplexNum.valueOf(arg2.apfloatValue()));
    // } catch (ArithmeticException aex2) {
    // }
    // }
    // return F.NIL;
    // }
    //
    // @Override
    // public IExpr e2DblArg(final INum d0, final INum d1) {
    // if (d0.isZero() && d1.isZero()) {
    // return F.CInfinity;
    // }
    // if (d0.isZero() || d0.isNegative() || d1.isNegative()) {
    // return e2DblComArg(d0.evalfc(), d1.evalfc());
    // }
    // return d0.gamma(d1);
    // }


    public @AllowNIL IExpr e2ObjArg(final IExpr o0, final IExpr z) {
      IExpr temp = basicRewrite2(o0, z);
      if (temp.isPresent()) {
        return temp;
      }
      int n = o0.toIntDefault();
      if (n > 0 && z.isNumericFunction(true)) {
        int iterationLimit = EvalEngine.get().getIterationLimit();
        if (iterationLimit >= 0 && iterationLimit <= n + 1) {
          IterationLimitExceeded.throwIt(n, F.Gamma(o0, z));
        }
        // Gamma(n,z) = ((n - 1)! * Sum(z^k/k!, {k, 0, n - 1}))/E^z
        IExpr sum = F.intSum(k -> F.Divide(F.Power(z, k), F.Factorial(F.ZZ(k))), 0, n - 1);
        return F.Times(F.Factorial(F.ZZ(n - 1)), sum, F.Power(E, z.negate()));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        final int argSize = ast.argSize();
        IExpr a = ast.arg1();
        if (argSize == 1) {
          return e1ObjArg(a);
        }
        if (argSize == 2) {
          return e2ObjArg(a, ast.arg2());
        }
        if (argSize == 3) {
          // see GammaRules.m - Gamma(a_, x_, y_) := Gamma(a, x) - Gamma(a, y)
          if (ast.arg2().equals(ast.arg3()) && !ast.arg2().isInexactNumber()) {
            // the integral from z to z
            return F.C0;
          }
          if (a.isMathematicalIntegerNegative()
              && F.isExactZero(ast.arg2()) != F.isExactZero(ast.arg3())
              && (ast.arg2().isNumber() || ast.arg3().isNumber())) {
            // a pole of the integrand at one of the limits
            return F.CComplexInfinity;
          }
          return exponentialIntegralFromZero(a, ast.arg2(), ast.arg3());
        }
      } catch (NumericComputationException | ValidateException e) {

      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr a = ast.arg1();
        IExpr z = ast.arg2();
        if (a.isFraction()) {
          if (a.isRationalValue(F.CN1D2)) {
            // Gamma(-1/2, z_) := 2/(E^z*Sqrt(z)) - 2*Sqrt(Pi)*(1 - Erf(Sqrt(z)))
            return F.Plus(F.Times(F.C2, F.Power(F.Times(F.Exp(z), F.Sqrt(z)), F.CN1)),
                F.Times(F.CN2, F.CSqrtPi, F.Subtract(F.C1, F.Erf(F.Sqrt(z)))));

          }
          if (a.isRationalValue(F.C1D2)) {
            // Gamma(1/2, z_) := Sqrt(Pi)*(1 - Erf(Sqrt(z)))
            return F.Times(F.CSqrtPi, F.Subtract(F.C1, F.Erf(F.Sqrt(z))));
          }
        } else {
          if (a.isInteger() && a.isPositive()) {
            // Gamma(n, z_) := E^(-z) * Sum((n-1)!/k! * z^k, {k, 0, n-1}) for a positive integer n
            int n = a.toIntDefault();
            if (n > 0 && n <= MAX_GAMMA_FUNCTION_EXPAND) {
              java.math.BigInteger coefficient = java.math.BigInteger.ONE;
              for (int i = 2; i < n; i++) {
                coefficient = coefficient.multiply(java.math.BigInteger.valueOf(i));
              }
              IASTAppendable sum = F.PlusAlloc(n);
              for (int k = 0; k < n; k++) {
                sum.append(F.Times(F.ZZ(coefficient), F.Power(z, F.ZZ(k))));
                coefficient = coefficient.divide(java.math.BigInteger.valueOf(k + 1L));
              }
              return F.Times(F.Exp(F.Negate(z)), sum);
            }
          }
          if (a.isMinusOne()) {
            // Gamma(-1, z_) := 1/(E^z*z)+ExpIntegralEi(-z)+(1/2)*(Log(-(1/z))-Log(-z)) +
            // Log(z)
            return F.Plus(F.Power(F.Times(F.Exp(z), z), F.CN1), F.ExpIntegralEi(F.Negate(z)),
                F.Times(F.C1D2, F.Subtract(F.Log(F.Negate(F.Power(z, F.CN1))), F.Log(F.Negate(z)))),
                F.Log(z));
          }
          if (F.isExactZero(a)) {
            // Gamma(0, z) == ExpIntegralE(1, z)
            return HypergeometricFunctions.expIntegralE1Expanded(z);
          }
        }
      } else if (ast.isAST3()) {
        IExpr a = ast.arg1();
        IExpr z0 = ast.arg2();
        IExpr z1 = ast.arg3();
        return F.Subtract(F.Gamma(a, z0), F.Gamma(a, z1));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      final int argSize = ast.argSize();
      switch (argSize) {
        case 1: {
          IInexactNumber z = (IInexactNumber) ast.arg1();
          IExpr temp = basicRewrite1(z);
          if (temp.isPresent()) {
            return temp;
          }
          return z.gamma();
        }
        case 2: {
          IInexactNumber z1 = (IInexactNumber) ast.arg1();
          IInexactNumber z2 = (IInexactNumber) ast.arg2();
          IExpr temp = basicRewrite2(z1, z2);
          if (temp.isPresent()) {
            return temp;
          }
          IExpr result = z1.gamma(z2);
          if (result.isComplexNumeric() && z1.isReal() && z2.isReal() && z1.isPositive()
              && z1.isNumIntValue()) {
            // Gamma(n, z) == (n-1)!*E^(-z)*Sum(z^k/k!, {k, 0, n-1}) is real for a real z
            return ((INumber) result).re();
          }
          return result;
        }
        case 3: {
          IInexactNumber z1 = (IInexactNumber) ast.arg1();
          IInexactNumber z2 = (IInexactNumber) ast.arg2();
          IInexactNumber z3 = (IInexactNumber) ast.arg3();
          IExpr infinite = exponentialIntegralFromZero(z1, z2, z3);
          return infinite.isPresent() ? infinite : z1.gamma(z2, z3);
        }
        default:
          break;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }

  }

  /** The least common multiple of the denominators of the parts of two complex numbers. */
  private static IInteger commonDenominator(IComplex c0, IComplex c1) {
    return c0.getRealPart().denominator().lcm(c0.getImaginaryPart().denominator())
        .lcm(c1.getRealPart().denominator()).lcm(c1.getImaginaryPart().denominator());
  }

  /**
   *
   *
   * <pre>
   * GCD(n1, n2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the greatest common divisor of the given integers.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; GCD(20, 30)
   * 10
   * &gt;&gt; GCD(10, y)
   * GCD(10, y)
   * </pre>
   *
   * <p>
   * 'GCD' is 'Listable':
   *
   * <pre>
   * &gt;&gt; GCD(4, {10, 11, 12, 13, 14})
   * {2, 1, 4, 1, 2}
   * </pre>
   */
  private static final class GCD extends AbstractArgMultiple {

    @Override
    public @AllowNIL IExpr e2ComArg(final IComplex c0, final IComplex c1) {
      Optional<GaussianInteger> gi0 = c0.gaussianInteger();
      Optional<GaussianInteger> gi1 = c1.gaussianInteger();
      if (!gi0.isPresent() || !gi1.isPresent()) {
        // Gaussian rationals are Gaussian integers over a common denominator
        IInteger denominator = commonDenominator(c0, c1);
        IExpr result = F.eval(F.GCD(F.Times(denominator, c0), F.Times(denominator, c1)));
        return result.isNumber() ? F.Divide(result, denominator) : F.NIL;
      }

      if (gi0.isPresent() && gi1.isPresent()) {
        GaussianInteger result = gi0.get().gcd(gi1.get());
        if (result != null) {
          return result.getComplex();
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr e2FraArg(IFraction f0, IFraction f1) {
      return f0.gcd(f1);
    }

    /** Compute gcd of 2 integer numbers */
    @Override
    public IExpr e2IntArg(final IInteger i0, final IInteger i1) {
      return i0.gcd(i1);
    }

    @Override
    public IExpr eComIntArg(final IComplex c0, final IInteger i1) {
      return e2ComArg(c0, F.CC(i1, F.C0));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.C0;
      } else if (ast.isAST1()) {
        if (ast.arg1().isExactNumber()) {
          return ast.arg1().abs();
        }
        return F.NIL;
      }
      return super.evaluate(ast, engine);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ONEIDENTITY, Attribute.ORDERLESS, Attribute.FLAT,
          Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>HarmonicNumber(n)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the <code>n</code>th harmonic number.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Harmonic_number">Wikipedia - Harmonic number</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Table(HarmonicNumber(n), {n, 8})
   * {1,3/2,11/6,25/12,137/60,49/20,363/140,761/280}
   * </code>
   * </pre>
   */
  private static final class HarmonicNumber extends AbstractEvaluator implements IFunctionExpand {

    private static @AllowNIL IExpr harmonic(IExpr arg1, final IAST ast, EvalEngine engine) {
      if (arg1.isNumber()) {
        if (arg1.isMathematicalIntegerNegative()) {
          return F.CComplexInfinity;
        }
        if (engine.isNumericMode()) {
          // with an exact argument PolyGamma(0, n) comes back as HarmonicNumber(n-1)
          IExpr x = arg1.isInexactNumber() ? arg1 : engine.evalN(arg1);
          return F.Plus(S.EulerGamma, F.PolyGamma(F.C0, F.Plus(F.C1, x)));
        }
        if (arg1.isInteger()) {
          if (arg1.isNegativeResult()) {
            return F.CComplexInfinity;
          }
          int n = Validate.checkIntType(ast, 1, Integer.MIN_VALUE);
          if (n < 0) {
            return F.NIL;
          }
          if (n <= HARMONIC_NUMERATOR.length) {
            if (n == 0) {
              return C0;
            }
            if (n == 1) {
              return C1;
            }
            return F.QQ(HARMONIC_NUMERATOR[n - 1], HARMONIC_DENOMINATOR[n - 1]);
          }
          // an iteration limit of n allows the n terms
          int iterationLimit = engine.getIterationLimit();
          if ((iterationLimit >= 0 && iterationLimit < n) || n > MAX_EXACT_HARMONIC_INDEX) {
            // too many terms for the exact sum, whose denominator has about 0.43 n digits;
            // unevaluated, so that N() can still get the value
            return F.NIL;
          }
          return QQ(harmonicNumber(n));
        }
      }
      if (arg1.isInfinity()) {
        return arg1;
      }
      if (arg1.isNegativeInfinity()) {
        return F.CComplexInfinity;
      }
      return F.NIL;
    }

    /**
     * 
     * @param n
     * @param r
     * @param ast
     * @param engine
     * @return
     */
    private static @AllowNIL IExpr harmonic(IExpr n, IExpr r, final IAST ast, EvalEngine engine) {
      if (r.isOne()) {
        return F.HarmonicNumber(n);
      } else {
        // generalized harmonic number
        if (n.isInfinity()) {
          if (r.isOne()) {
            return F.CInfinity;
          }
          if (r.isInteger()) {
            if (r.isPositive()) {
              if (((IInteger) r).isEven()) {
                // Module({v=s/2},((2*Pi)^(2*v)*(-1)^(v+1)*BernoulliB(2*v))/(2*(2*v)!))
                IExpr v = Times(C1D2, r);
                return Times(Power(F.C2Pi, Times(C2, v)), Power(CN1, Plus(v, C1)),
                    BernoulliB(Times(C2, v)), Power(Times(C2, Factorial(Times(C2, v))), CN1));
              }
              return F.Zeta(r);
            }
            return F.NIL;
          }
        }
        if (r.isInteger() && !r.isPositive()) {
          IExpr z = n;
          IInteger ri = ((IInteger) r).negate();
          IInteger m = ri.inc();
          return
          // [$ Expand( (1/m)*(BernoulliB(m, z + 1) + ((-1)^n)* BernoulliB(m)) ) $]
          F.Expand(F.Times(F.Power(m, F.CN1),
              F.Plus(F.BernoulliB(m, F.Plus(z, F.C1)), F.Times(F.Power(-1, ri), F.BernoulliB(m))))); // $$;
        }

        if (n.isInteger()) {
          if (n.isNegative() && r.isNumber() && r.isPositive()) {
            return F.CComplexInfinity;
          }

          int nInt = Validate.checkIntType(ast, 1, Integer.MIN_VALUE);
          if (nInt < 0) {
            return F.NIL;
          }
          if (nInt == 0) {
            return C0;
          }

          if (nInt > MAX_SYMBOLIC_ORDER_TERMS && !r.isNumericFunction(true)) {
            // a symbolic order: only a few terms are written out
            return F.NIL;
          }
          int iterationLimit = EvalEngine.get().getIterationLimit();
          if (iterationLimit >= 0 && iterationLimit < nInt) {
            // too many terms for the exact sum; unevaluated, so that N() can still get the value
            return F.NIL;
          }
          int intArg2 = r.toIntDefault();
          if (F.isPresent(intArg2)) {
            final int exponent = Math.abs(intArg2);
            // added pairwise: the operands of each addition have about the same size
            NumberAccumulator accumulator = NumberAccumulator.sum(F.PlusAlloc(1), false);
            for (int i = 1; i <= nInt; i++) {
              if ((i & 255) == 0) {
                engine.checkTimeLimit();
              }
              final IInteger pow = F.ZZ(i).powerRational(exponent);
              accumulator.add(intArg2 < 0 ? pow : pow.inverse());
            }
            INumber result = accumulator.number();
            return result == null ? F.C0 : result;
          }

          return F.sum(i -> Power(i, r.negate()), 1, nInt);
        }
        return F.NIL;
      }
    }

    /** The largest index for which <code>HarmonicNumber(n, r)</code> of a symbolic r is written out. */
    private static final int MAX_SYMBOLIC_ORDER_TERMS = 4;

    /** The largest index for which <code>HarmonicNumber(n, r, s)</code> is written out. */
    private static final int MAX_HARMONIC_TERMS = 1000;

    /**
     * The harmonic number <code>HarmonicNumber(n, r, s) = Sum(s^k/k^r, {k, 1, n})</code>, which
     * is <code>PolyLog(r, s)</code> for <code>n = Infinity</code>.
     */
    private static @AllowNIL IExpr harmonic(IExpr n, IExpr r, IExpr s, EvalEngine engine) {
      if (s.isOne()) {
        return F.HarmonicNumber(n, r);
      }
      if (n.isInfinity()) {
        // the series converges inside the unit disk only
        if (s.isNumber() && !engine.evalTrue(F.LessEqual(F.Abs(s), F.C1))) {
          return F.NIL;
        }
        return F.PolyLog(r, s);
      }
      if (n.isInteger() && !n.isNegative()) {
        int nInt = n.toIntDefault();
        if (nInt >= 0 && nInt <= MAX_HARMONIC_TERMS) {
          if (nInt == 0) {
            return F.C0;
          }
          return F.sum(k -> F.Times(F.Power(s, k), F.Power(k, r.negate())), 1, nInt);
        }
      }
      return F.NIL;
    }

    /**
     * The Harmonic number at the index specified
     *
     * @param n the index, non-negative.
     * @return the H_1=1 for n=1, H_2=3/2 for n=2 etc. For values of n less than 1, zero is
     *         returned.
     */
    public static BigFraction harmonicNumber(int n) {
      if (n < 1)
        return BigFraction.ZERO;
      else {
        int iterationLimit = EvalEngine.get().getIterationLimit();
        if (iterationLimit >= 0 && iterationLimit < n) {
          IterationLimitExceeded.throwIt(n, F.HarmonicNumber(F.ZZ(n)));
        }
        // Sum(1/i, {i, 1, n}) by binary splitting: the numerators and denominators of the halves
        // are combined without reduction, the fraction is reduced once
        java.math.BigInteger[] pq = harmonicSplit(1, n + 1);
        return new BigFraction(pq[0], pq[1]);
      }
    }

    /**
     * <code>{p, q}</code> with <code>p/q = Sum(1/i, {i, a, b-1})</code>, not reduced.
     */
    private static java.math.BigInteger[] harmonicSplit(int a, int b) {
      if (b - a == 1) {
        return new java.math.BigInteger[] {java.math.BigInteger.ONE, java.math.BigInteger.valueOf(a)};
      }
      if (b - a == 2) {
        long x = a;
        long y = a + 1L;
        return new java.math.BigInteger[] {java.math.BigInteger.valueOf(x + y),
            java.math.BigInteger.valueOf(x * y)};
      }
      int middle = (a + b) >>> 1;
      java.math.BigInteger[] left = harmonicSplit(a, middle);
      java.math.BigInteger[] right = harmonicSplit(middle, b);
      return new java.math.BigInteger[] {
          left[0].multiply(right[1]).add(right[0].multiply(left[1])),
          left[1].multiply(right[1])};
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      try {
        if (ast.isAST3()) {
          return harmonic(arg1, ast.arg2(), ast.arg3(), engine);
        }
        if (ast.isAST2()) {
          IExpr arg2 = ast.arg2();
          return harmonic(arg1, arg2, ast, engine);
        }
        return harmonic(arg1, ast, engine);
      } catch (final ValidateException ve) {
        // int number validation
        return F.NIL;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr n = ast.arg1();
        // EulerGamma+PolyGamma(0,1+n)
        return F.Plus(F.EulerGamma, F.PolyGamma(F.C0, F.Plus(F.C1, n)));
      }
      if (ast.isAST2()) {
        IExpr n = ast.arg1();
        IExpr z = ast.arg2();
        int order = z.toIntDefault();
        if (order >= 2) {
          // for an integer order the HurwitzZeta() is a PolyGamma(). Expand it here, because the
          // matcher which rewrites HurwitzZeta(n_Integer,a_) doesn't run again on this result.
          // Zeta(z)-((-1)^z/(z-1)!)*PolyGamma(z-1,1+n)
          return F.Plus(F.Zeta(z),
              F.Times(F.Power(F.CN1, F.Plus(F.C1, z)),
                  F.Power(F.Factorial(F.Plus(F.CN1, z)), F.CN1),
                  F.PolyGamma(F.Plus(F.CN1, z), F.Plus(F.C1, n))));
        }
        // -HurwitzZeta(z,1+n)+Zeta(z)
        return F.Plus(F.Negate(F.HurwitzZeta(z, F.Plus(F.C1, n))), F.Zeta(z));
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 1) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        if (n.isMathematicalIntegerNegative()) {
          return F.CComplexInfinity;
        }
        return n.harmonicNumber();
      } else if (ast.argSize() == 2) {
        IInexactNumber n = (IInexactNumber) ast.arg1();
        IInexactNumber r = (IInexactNumber) ast.arg2();
        if (n.isMathematicalIntegerNegative() && r.isPositive()) {
          return F.CComplexInfinity;
        }
        return n.harmonicNumber(r);
      } else if (ast.argSize() == 3) {
        IExpr n = ast.arg1();
        if (n.isMathematicalIntegerNonNegative()) {
          int nInt = n.toIntDefault();
          if (nInt >= 0 && nInt <= MAX_HARMONIC_TERMS) {
            IExpr r = ast.arg2();
            IExpr s = ast.arg3();
            return engine.evaluate(
                F.sum(k -> F.Times(F.Power(s, k), F.Power(k, r.negate())), 1, nInt));
          }
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>HyperHarmonicNumber(r, n)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the <code>n</code>th hyperharmonic number of order <code>r</code>.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Hyperharmonic_number">Wikipedia - Hyperharmonic
   * number</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; HyperHarmonicNumber(2, 5)
   * 87/10
   * </code>
   * </pre>
   */
  private static final class HyperHarmonicNumber extends AbstractEvaluator
      implements IFunctionExpand {

    /**
     * The closed form
     * <code>(Gamma(n+r)*(PolyGamma(0,n+r)-PolyGamma(0,r)))/(Gamma(r)*Gamma(1+n))</code> of
     * <code>HyperHarmonicNumber(r, n)</code>.
     */
    private static IAST hyperHarmonicGammaForm(IExpr r, IExpr n) {
      return F.Times(F.Gamma(F.Plus(n, r)),
          F.Power(F.Times(F.Gamma(r), F.Gamma(F.Plus(F.C1, n))), F.CN1),
          F.Subtract(F.PolyGamma(F.C0, F.Plus(n, r)), F.PolyGamma(F.C0, r)));
    }

    /**
     * Hyperharmonic number <code>H(r, n)</code> defined by the iterated sums
     * <code>H(1, n) = HarmonicNumber(n)</code> and
     * <code>H(r, n) = Sum(H(r-1, k), {k, 1, n})</code>.
     */
    private static @AllowNIL IExpr hyperHarmonic(IExpr r, IExpr n, EvalEngine engine) {
      if (r.isOne()) {
        return F.HarmonicNumber(n);
      }
      if (r.isZero()) {
        // H(0, n) = 1/n
        return F.Power(n, F.CN1);
      }
      if (n.isZero()) {
        // H(r, 0) = 0
        return F.C0;
      }
      if (r.isInteger() && r.isPositive()) {
        if (n.isOne()) {
          return F.C1;
        }
        int ri = r.toIntDefault();
        int ni = n.toIntDefault();
        if (ri > 0 && ni > 0) {
          // closed form: Binomial(n+r-1,n)*(HarmonicNumber(n+r-1)-HarmonicNumber(r-1))
          IInteger nr1 = F.ZZ(((long) ni) + ri - 1L);
          return F.Times(F.Binomial(nr1, n),
              F.Subtract(F.HarmonicNumber(nr1), F.HarmonicNumber(F.ZZ(ri - 1L))));
        }
      }
      return F.NIL;
    }

    /**
     * Generalized hyperharmonic number <code>H(r, n, m)</code> defined by
     * <code>H(1, n, m) = HarmonicNumber(n, m)</code> and
     * <code>H(r, n, m) = Sum(H(r-1, k, m), {k, 1, n})</code>.
     */
    private static @AllowNIL IExpr hyperHarmonic(IExpr r, IExpr n, IExpr m, final IAST ast,
        EvalEngine engine) {
      if (m.isOne()) {
        return F.HyperHarmonicNumber(r, n);
      }
      if (r.isOne()) {
        return F.HarmonicNumber(n, m);
      }
      if (r.isZero()) {
        // H(0, n, m) = n^(-m)
        return F.Power(n, m.negate());
      }
      if (n.isZero()) {
        // H(r, 0, m) = 0
        return F.C0;
      }
      if (r.isInteger() && r.isPositive()) {
        if (n.isOne()) {
          return F.C1;
        }
        final int ri = r.toIntDefault();
        final int ni = n.toIntDefault();
        if (ri > 0 && ni > 0) {
          int iterationLimit = engine.getIterationLimit();
          if (iterationLimit >= 0 && iterationLimit <= ni) {
            IterationLimitExceeded.throwIt(ni, ast);
          }
          // H(r, n, m) = Sum(Binomial(n-k+r-1, r-1)*k^(-m), {k, 1, n})
          IExpr mNegate = m.negate();
          return F.sum(k -> F.Times(
              F.Binomial(F.ZZ(((long) ni) - k.toIntDefault() + ri - 1L), F.ZZ(ri - 1L)),
              F.Power(k, mNegate)), 1, ni);
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr r = ast.arg1();
      IExpr n = ast.arg2();
      if (ast.isAST2()) {
        return hyperHarmonic(r, n, engine);
      }
      return hyperHarmonic(r, n, ast.arg3(), ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public @AllowNIL IExpr functionExpand(IAST ast, EvalEngine engine) {
      if (ast.isAST2()) {
        return hyperHarmonicGammaForm(ast.arg1(), ast.arg2());
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() == 2) {
        IInexactNumber r = (IInexactNumber) ast.arg1();
        IInexactNumber n = (IInexactNumber) ast.arg2();
        if (r.isZero() || r.isMathematicalIntegerNegative() || n.isMathematicalIntegerNegative()) {
          // the poles of Gamma(r) resp. Gamma(1+n) are not handled by the generic formula
          return F.NIL;
        }
        return engine.evaluate(hyperHarmonicGammaForm(r, n));
      } else if (ast.argSize() == 3) {
        IInexactNumber r = (IInexactNumber) ast.arg1();
        IInexactNumber n = (IInexactNumber) ast.arg2();
        IInexactNumber m = (IInexactNumber) ast.arg3();
        int ri = r.toIntDefault();
        int ni = n.toIntDefault();
        if (ri > 0 && ni >= 0) {
          IExpr result = hyperHarmonic(F.ZZ(ri), F.ZZ(ni), m, ast, engine);
          if (result.isPresent()) {
            return engine.evaluate(result);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * Im(z)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the imaginary component of the complex number <code>z</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Im(3+4I)
   * 4
   *
   * &gt;&gt; Im(0.5 + 2.3*I)
   * 2.3
   * </pre>
   */
  private static final class Im extends AbstractEvaluator implements IFunctionExpand {

    @Override
    public IExpr functionExpand(IAST ast, EvalEngine engine) {
      return reImFunctionExpand(ast, S.Im);
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return (ast.argSize() == 1);
    }

    private static boolean filterImPlus(IAST plusAST, IASTAppendable result, IASTAppendable rest,
        EvalEngine engine) {
      boolean[] evaled = new boolean[] {false};
      plusAST.forEach(x -> {
        // a number gives its part already when the part is built
        IExpr part = F.Im(x);
        IExpr temp = part.isIm() ? engine.evaluateNIL(part) : part;
        if (temp.isPresent()) {
          evaled[0] = true;
          if (temp.isIm()) {
            rest.append(temp.first());
          } else {
            result.append(temp);
          }
        } else {
          rest.append(x);
        }
      });
      return evaled[0];
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isUniform(UniformFlags.REAL)) {
        return F.C0;
      }
      IExpr expr = ast.arg1();
      if (AroundFunctions.isAround(expr) && expr.first().isNumber()) {
        // the uncertainty is the one of the real part
        return expr.first().isReal() ? F.C0 : expr.first().im();
      }
      if (expr.isDirectedInfinity()) {
        IAST directedInfininty = (IAST) expr;
        if (directedInfininty.isComplexInfinity()) {
          return S.Indeterminate;
        }
        if (directedInfininty.isAST1()) {
          if (directedInfininty.isInfinity()) {
            return F.C0;
          }
          IExpr im = S.Im.of(engine, directedInfininty.arg1());
          if (im.isNumber()) {
            if (im.isZero()) {
              return F.C0;
            }
            return F.Times(F.Sign(im), F.CInfinity);
          }
          IExpr part = Arithmetic.Re.infinitePart(im, engine);
          if (part.isPresent()) {
            return part;
          }
        }
      }
      if (expr.isReal()) {
        // exact also for an inexact number
        return F.C0;
      }
      if (expr.isNumber()) {
        return expr.im();
      }
      if (expr.isQuantity()) {
        return QuantityOps.mapMagnitude((IAST) expr, S.Im, EvalEngine.get());
      }
      if (expr.isRealResult() && !AssumptionFunctions.hasRootOfUnknownSign(expr)) {
        return F.C0;
      }
      if (expr.isRealVector()) {
        return F.constantArray(F.C0, expr.argSize());
      }
      if (expr.isRealMatrix()) {
        ASTRealMatrix matrix = (ASTRealMatrix) expr;
        return F.constantArray(F.C0, matrix.getRowDimension(), matrix.getColumnDimension());
      }
      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(expr);
      if (negExpr.isPresent()) {
        return Negate(Im(negExpr));
      }
      if (expr.isTimes()) {
        IAST timesAST = (IAST) expr;
        int position = timesAST.indexOf(
            x -> x.isRealResult() && !AssumptionFunctions.hasRootOfUnknownSign(x));
        if (position > 0) {
          return F.Times(timesAST.get(position), F.Im(timesAST.splice(position)));
        }
        IExpr first = timesAST.arg1();
        if (first.isNumber()) {
          IExpr rest = timesAST.rest().oneIdentity1();
          if (first.isReal()) {
            return F.Times(first, F.Im(rest));
          }
          return F.Plus(F.Times(first.re(), F.Im(rest)), F.Times(first.im(), F.Re(rest)));
        }
      }
      if (expr.isPlus()) {
        IASTAppendable rest = F.PlusAlloc(expr.size());
        IASTAppendable result = F.PlusAlloc(8);
        if (filterImPlus((IAST) expr, result, rest, engine)) {
          return F.Plus(F.Im(rest.oneIdentity0()), engine.evaluate(result));
        }
        return F.NIL;
      }
      if (expr.isPower()) {
        IExpr base = expr.base();
        if (base.isRealResult() && !AssumptionFunctions.hasRootOfUnknownSign(base)) {
          // test for x^(a+I*b)
          IExpr exponent = expr.exponent();
          if (exponent.isNumber()) {
            // (x^2)^(a/2)*E^(-b*Arg[x])*Sin[a*Arg[x]+1/2*b*Log[x^2]]
            IExpr a = exponent.re();
            IExpr b = exponent.im();
            return imPowerComplex(base, a, b);
          }
          if (exponent.isNumericFunction(true)) {
            // (x^2)^(a/2)*E^(-b*Arg[x])*Sin[a*Arg[x]+1/2*b*Log[x^2]]
            IExpr a = engine.evaluate(F.Re(exponent));
            IExpr b = engine.evaluate(F.Im(exponent));
            return imPowerComplex(base, a, b);
          }
        }
      }
      if (expr.isInterval()) {
        if (expr.size() == 2) {
          IAST list = (IAST) expr.first();
          if (list.first().isRealResult() && list.second().isRealResult()) {
            return F.C0;
          }
        }
        return IntervalSym.mapSymbol(S.Im, (IAST) expr);
      }
      return F.NIL;
    }


    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    /**
     * Evaluate <code>Im(x^(a+I*b))</code>
     *
     * @param x
     * @param a the real part of the exponent
     * @param b the imaginary part of the exponent
     * @return
     */
    private IExpr imPowerComplex(IExpr x, IExpr a, IExpr b) {
      if (x.isE()) {
        // Im(E^(a+I*b)) -> E^a*Sin[b]
        return Times(Power(S.E, a), Sin(b));
      }
      return Times(Times(Power(Power(x, C2), Times(C1D2, a)), Power(E, Times(Negate(b), Arg(x)))),
          Sin(Plus(Times(a, Arg(x)), Times(Times(C1D2, b), Log(Power(x, C2))))));
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() != 1) {
        return F.NIL;
      }
      // exact for a real number
      return PrecisionLoss.part(engine, ast.arg1(),
          ast.arg1().isReal() ? F.C0 : ast.arg1().im(), false);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * Increment(x)
   *
   * x++
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * increments <code>x</code> by <code>1</code>, returning the original value of <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a = 2;
   * &gt;&gt; a++
   * 2
   *
   * &gt;&gt; a
   * 3
   * </pre>
   *
   * <p>
   * Grouping of 'Increment', 'PreIncrement' and 'Plus':<br>
   *
   * <pre>
   * &gt;&gt; ++++a+++++2//Hold//FullForm
   * Hold(Plus(PreIncrement(PreIncrement(Increment(Increment(a)))), 2))
   * </pre>
   */
  private static class Increment extends Decrement {

    @Override
    protected IASTMutable getAST() {
      return F.Plus(null, F.C1);
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.Increment;
    }
  }


  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Plus.setDefaultValue(F.C0);
      S.Plus.setEvaluator(CONST_PLUS);
      S.Times.setDefaultValue(F.C1);
      S.Times.setEvaluator(CONST_TIMES);
      S.Power.setDefaultValue(2, F.C1);
      S.Power.setEvaluator(CONST_POWER);
      S.Sqrt.setEvaluator(new Sqrt());
      S.Surd.setEvaluator(new Surd());
      S.Minus.setEvaluator(new Minus());

      S.Abs.setEvaluator(new Abs());
      S.AbsArg.setEvaluator(new AbsArg());
      S.AddTo.setEvaluator(new AddTo());
      S.ApplyTo.setEvaluator(new ApplyTo());
      S.Arg.setEvaluator(new Arg());
      S.Chop.setEvaluator(new Chop());
      S.Complex.setEvaluator(CONST_COMPLEX);
      S.ConditionalExpression.setEvaluator(new ConditionalExpression());
      S.Conjugate.setEvaluator(new Conjugate());
      S.CubeRoot.setEvaluator(new CubeRoot());
      S.Decrement.setEvaluator(new Decrement());
      S.Differences.setEvaluator(new Differences());
      S.DirectedInfinity.setEvaluator(new DirectedInfinity());
      S.Divide.setEvaluator(new Divide());
      S.DivideBy.setEvaluator(new DivideBy());
      S.Gamma.setEvaluator(new Gamma());
      S.GCD.setEvaluator(new GCD());
      S.HarmonicNumber.setEvaluator(new HarmonicNumber());
      S.HyperHarmonicNumber.setEvaluator(new HyperHarmonicNumber());
      S.Im.setEvaluator(new Im());
      S.Increment.setEvaluator(new Increment());
      S.KeyDropFrom.setEvaluator(new KeyDropFrom());
      S.LCM.setEvaluator(new LCM());
      S.MantissaExponent.setEvaluator(new MantissaExponent());
      S.Overflow.setEvaluator(new Overflow());
      S.Pochhammer.setEvaluator(new Pochhammer());
      S.Accuracy.setEvaluator(new Accuracy());
      S.Precision.setEvaluator(new Precision());
      S.PreDecrement.setEvaluator(new PreDecrement());
      S.PreIncrement.setEvaluator(new PreIncrement());
      S.Rational.setEvaluator(CONST_RATIONAL);
      S.Re.setEvaluator(new Re());
      S.ReIm.setEvaluator(new ReIm());
      S.Sign.setEvaluator(new Sign());
      S.SignCmp.setEvaluator(new SignCmp());
      S.Subtract.setEvaluator(new Subtract());
      S.SubtractFrom.setEvaluator(new SubtractFrom());
      S.TimesBy.setEvaluator(new TimesBy());
      S.Underflow.setEvaluator(new Underflow());
    }
  }


  /**
   *
   *
   * <pre>
   * LCM(n1, n2, ...)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the least common multiple of the given integers.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; LCM(15, 20)
   * 60
   * &gt;&gt; LCM(20, 30, 40, 50)
   * 600
   * </pre>
   */
  private static final class LCM extends AbstractArgMultiple {

    @Override
    public @AllowNIL IExpr e2ComArg(final IComplex c0, final IComplex c1) {
      Optional<GaussianInteger> gi0 = c0.gaussianInteger();
      Optional<GaussianInteger> gi1 = c1.gaussianInteger();
      if (!gi0.isPresent() || !gi1.isPresent()) {
        // Gaussian rationals are Gaussian integers over a common denominator
        IInteger denominator = commonDenominator(c0, c1);
        IExpr result = F.eval(F.LCM(F.Times(denominator, c0), F.Times(denominator, c1)));
        return result.isNumber() ? F.Divide(result, denominator) : F.NIL;
      }

      if (gi0.isPresent() && gi1.isPresent()) {
        GaussianInteger result = gi0.get().lcm(gi1.get());
        if (result != null) {
          return result.getComplex();
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr e2FraArg(IFraction f0, IFraction f1) {
      return f0.lcm(f1);
    }

    /** Compute lcm of 2 integer numbers */
    @Override
    public IExpr e2IntArg(final IInteger i0, final IInteger i1) {
      return i0.lcm(i1);
    }

    @Override
    public @AllowNIL IExpr e2ObjArg(IAST ast, final IExpr arg1, final IExpr arg2) {
      if (arg1.isZero()) {
        return arg1;
      }
      return F.NIL;
    }

    @Override
    public IExpr eComIntArg(final IComplex c0, final IInteger i1) {
      return e2ComArg(c0, F.CC(i1, F.C0));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        if (ast.arg1().isExactNumber()) {
          return ast.arg1().abs();
        }
        return F.NIL;
      }
      return super.evaluate(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ORDERLESS, Attribute.FLAT, Attribute.LISTABLE);
    }
  }


  private static final class MantissaExponent extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr n = ast.arg1();
      IExpr base = F.C10;
      if (ast.size() == 3) {
        base = ast.arg2();
        if (!base.minus(F.C1).isPositiveResult()) {
          // "Base `1` is not a real number greater than 1.",
          return Errors.printMessage(ast.topHead(), "rbase", F.List(base), engine);
        }
      }
      if (n.isZero()) {
        return F.list(n, F.C0);
      }
      if (n.isRational() && base.isRational()) {
        return exactMantissaExponent((IRational) n, (IRational) base);
      }
      if (n instanceof Num && base.isRational() && Double.isFinite(((Num) n).doubleValue())) {
        return machineMantissaExponent(((Num) n).doubleValue(), (IRational) base);
      }
      if (!n.isNumericFunction(true)) {
        // a symbol is no number which is not real
        return F.NIL;
      }
      if (n.isInexactNumber() && !n.isReal()) {
        // "The value `1` is not a real number."
        return Errors.printMessage(ast.topHead(), "realx", F.List(n), engine);
      }
      final long workingDigits = n instanceof ApfloatNum
          ? ((ApfloatNum) n).precision() + GUARD_DIGITS + exponentDigits((ApfloatNum) n)
          : MACHINE_WORKING_DIGITS;
      final IExpr nN = n.isInexactNumber() ? n : numericValue(n, workingDigits, engine);
      if (!nN.isReal()) {
        // "The value `1` is not a real number."
        return Errors.printMessage(ast.topHead(), "realx", F.List(nN), engine);
      }
      final Apfloat b = apfloatOf(numericValue(base, workingDigits, engine), workingDigits);
      if (b == null) {
        return F.NIL;
      }
      final Apfloat x = apfloatOf(nN, workingDigits);
      if (x == null || x.signum() == 0) {
        return F.NIL;
      }
      final Apfloat[] mantissa = new Apfloat[1];
      // a number of its own precision is a power of the base if it is one to that precision
      final long toleranceDigits = n instanceof ApfloatNum ? ((ApfloatNum) n).precision()
          : MACHINE_WORKING_DIGITS - 5L;
      final long e = ApfloatAccuracy.locateExponent(ApfloatMath.abs(x).precision(workingDigits), b,
          toleranceDigits, mantissa);
      if (n instanceof ApfloatNum) {
        Apfloat m = mantissa[0].precision(((ApfloatNum) n).precision());
        return F.list(F.num(x.signum() < 0 ? m.negate() : m), F.ZZ(e));
      }
      if (n instanceof INum) {
        double m = ApfloatNumbers.nearestDouble(mantissa[0]);
        return F.list(F.num(x.signum() < 0 ? -m : m), F.ZZ(e));
      }
      final IInteger exp = F.ZZ(e);
      return F.list(F.Divide(n, F.Power(base, exp)), exp);
    }

    /**
     * <code>{m, e}</code> of a machine number for an exact base: the exponent of the exact value of
     * the double, the mantissa its exact quotient rounded once to the nearest double.
     */
    private static IExpr machineMantissaExponent(double d, IRational b) {
      final java.math.BigDecimal exact = new java.math.BigDecimal(d);
      final IRational x = exact.scale() > 0
          ? F.QQ(exact.unscaledValue(), java.math.BigInteger.TEN.pow(exact.scale())).normalize()
          : F.ZZ(exact.unscaledValue().multiply(java.math.BigInteger.TEN.pow(-exact.scale())));
      final IAST result = (IAST) exactMantissaExponent(x, b);
      final IRational m = (IRational) result.arg1();
      final double mantissa =
          ApfloatNumbers.nearestDouble(new Apfloat(m.toBigNumerator(), MACHINE_WORKING_DIGITS)
              .divide(new Apfloat(m.toBigDenominator(), MACHINE_WORKING_DIGITS)));
      return F.list(F.num(mantissa), result.arg2());
    }

    /** The digits the exponent of a machine number is located with. */
    private static final long MACHINE_WORKING_DIGITS = 40;

    /** The digits added to the precision of an arbitrary precision number to locate it. */
    private static final long GUARD_DIGITS = 20;

    /**
     * The value of <code>expr</code> with <code>digits</code> digits; the precision the evaluation
     * runs with is left as it was.
     */
    private static IExpr numericValue(IExpr expr, long digits, EvalEngine engine) {
      if (expr.isRational()) {
        IRational q = (IRational) expr;
        return F.num(new Apfloat(q.toBigNumerator(), digits)
            .divide(new Apfloat(q.toBigDenominator(), digits)));
      }
      final long precision = engine.getNumericPrecision();
      final boolean numericMode = engine.isNumericMode();
      // N(expr, digits) leaves its digits as the number of figures to display
      final int figures = engine.getSignificantFigures();
      try {
        return engine.evaluate(F.N(expr, F.ZZ(digits)));
      } finally {
        engine.setNumericMode(numericMode, precision, figures);
      }
    }

    /** The decimal digits of the decimal exponent of <code>x</code>. */
    private static long exponentDigits(ApfloatNum x) {
      return Long.toString(Math.abs(x.apfloatValue().scale())).length();
    }

    private static Apfloat apfloatOf(IExpr real, long digits) {
      if (real instanceof ApfloatNum) {
        return ((ApfloatNum) real).apfloatValue();
      }
      if (real instanceof INum) {
        return ApfloatNum.apfloatOf(((INum) real).getRealPart(), digits);
      }
      return null;
    }

    /** <code>{x/b^e, e}</code> with <code>b^(e-1) &lt;= |x| &lt; b^e</code>, exactly. */
    private static IExpr exactMantissaExponent(IRational x, IRational b) {
      final IRational ax = x.abs();
      long e = (long) Math.floor(logAbs(ax) / logAbs(b)) + 1L;
      // the estimate is off by at most a step where |x| is close to a power of the base
      while (ax.isGE(power(b, e))) {
        e++;
      }
      while (ax.isLT(power(b, e - 1L))) {
        e--;
      }
      return F.list(x.divideBy(power(b, e)), F.ZZ(e));
    }

    private static IRational power(IRational b, long e) {
      return e >= 0L ? b.powerRational(e) : F.C1.divideBy(b.powerRational(-e));
    }

    private static double logAbs(IRational r) {
      return log(r.toBigNumerator().abs()) - log(r.toBigDenominator());
    }

    private static double log(java.math.BigInteger n) {
      final int shift = Math.max(0, n.bitLength() - 1000);
      return Math.log(n.shiftRight(shift).doubleValue()) + shift * Math.log(2.0);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }


  /**
   *
   *
   * <pre>
   * Minus(expr)
   *
   *     - expr
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the negation of <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; -a //FullForm
   * "Times(-1, a)"
   * </pre>
   *
   * <p>
   * <code>Minus</code> automatically distributes:
   *
   * <pre>
   * &gt;&gt; -(x - 2/3)
   * 2/3-x
   * </pre>
   *
   * <p>
   * <code>Minus</code> threads over lists:
   *
   * <pre>
   * &gt;&gt; -Range(10)
   * {-1,-2,-3,-4,-5,-6,-7,-8,-9,-10}
   * </pre>
   */
  private static final class Minus extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.Times(F.CN1, ast.arg1());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  private static class Overflow extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public @AllowNIL IExpr numericEval(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /**
   * A sum or product evaluated by the first data object among its arguments which knows how to
   * combine with the others - see {@link IDataExpr#arithmetic(IAST, EvalEngine)}.
   */
  private static @AllowNIL IExpr dataArithmetic(IAST ast, EvalEngine engine) {
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg instanceof IDataExpr) {
        IExpr result = ((IDataExpr<?>) arg).arithmetic(ast, engine);
        if (result.isPresent()) {
          return result;
        }
      }
    }
    return F.NIL;
  }

  /**
   *
   *
   * <pre>
   * Plus(a, b, ...)
   *
   * a + b + ...
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents the sum of the terms <code>a, b, ...</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; 1 + 2
   * 3
   * </pre>
   *
   * <p>
   * <code>Plus</code> performs basic simplification of terms:
   *
   * <pre>
   * &gt;&gt; a + b + a
   * 2*a+b
   *
   * &gt;&gt; a + a + 3 * a
   * 5*a
   *
   * &gt;&gt; a + b + 4.5 + a + b + a + 2 + 1.5 * b
   * 6.5+3.0*a+3.5*b
   * </pre>
   *
   * <p>
   * Apply <code>Plus</code> on a list to sum up its elements:
   *
   * <pre>
   * &gt;&gt; Plus @@ {2, 4, 6}
   * 12
   * </pre>
   *
   * <p>
   * The sum of the first <code>1000</code> integers:
   *
   * <pre>
   * &gt;&gt; Plus @@ Range(1000)
   * 500500
   * </pre>
   *
   * <p>
   * <code>Plus</code> has default value <code>0</code>:
   *
   * <pre>
   * &gt;&gt; a /. n_. + x_ :&gt; {n, x}
   * {0,a}
   *
   * &gt;&gt; -2*a - 2*b
   * -2*a-2*b
   *
   * &gt;&gt; -4+2*x+2*Sqrt(3)
   * -4+2*x+2*Sqrt(3)
   *
   * &gt;&gt; 1 - I * Sqrt(3)
   * 1-I*Sqrt(3)
   *
   * &gt;&gt; Head(3 + 2 I)
   * Complex
   *
   * &gt;&gt; N(Pi, 30) + N(E, 30)
   * 5.85987448204883847382293085463
   *
   * &gt;&gt; N(Pi, 30) + N(E, 30) // Precision
   * 30
   * </pre>
   */
  public static class Plus extends AbstractArgMultiple implements IRewrite, INumeric {

    private static HashedOrderlessMatcherPlus PLUS_ORDERLESS_MATCHER;

    private static HashedOrderlessMatcherPlus initPlusHashMatcher() {
      HashedOrderlessMatcherPlus plusMatcher = new HashedOrderlessMatcherPlus();
      // https://functions.wolfram.com/ZetaFunctionsandPolylogarithms/PolyLog/17/02/02/01/0001/
      // PolyLog(2,z) + PolyLog(2,1-z) == Pi^2/6-Log(1-z)*Log(z)
      plusMatcher.definePatternHashRule(F.PolyLog(C2, x_), F.PolyLog(C2, y_), //
          F.Plus(F.Times(F.QQ(1L, 6L), F.Sqr(F.Pi)),
              F.Times(F.CN1, F.Log(F.Subtract(F.C1, x)), F.Log(x))), //
          F.Equal(F.Plus(F.CN1, y), F.Negate(x)));

      // PolyLog(2,z) + PolyLog(2,-z) == (1/2)*PolyLog(2, z^2)
      plusMatcher.definePatternHashRule(F.PolyLog(C2, x_), F.PolyLog(C2, y_), //
          (F.Times(F.C1D2, F.PolyLog(F.C2, F.Sqr(x)))), //
          F.Equal(F.Plus(x), F.Negate(y)));

      plusMatcher.definePatternHashRule(Power(Sin(x_), C2), Power(Cos(x_), C2), //
          C1);
      plusMatcher.definePatternHashRule(Power(F.Sech(x_), C2), Power(F.Tanh(x_), C2), //
          C1);
      plusMatcher.definePatternHashRule(Power(F.Cosh(x_), C2), Power(F.Sinh(x_), C2), //
          C1, true);
      plusMatcher.definePatternHashRule(Power(F.Csc(x_), C2), Power(F.Cot(x_), C2), //
          C1, true);
      plusMatcher.definePatternHashRule(Power(F.Sec(x_), C2), Power(F.Tan(x_), C2), //
          C1, true);
      plusMatcher.definePatternHashRule(Power(F.Coth(x_), C2), Power(F.Csch(x_), C2), //
          C1, true);
      plusMatcher.definePatternHashRule(F.Erf(x_), F.Erfc(x_), //
          C1);

      // The inverse-trigonometric identities that used to live here — ArcSin(x)+ArcCos(x),
      // ArcTan(x)+ArcCot(x), ArcTan(x)+ArcTan(1/x) and the two numeric ArcTan pairs — have moved to
      // SimplifyUtil:
      // ArcSin[x]+ArcCos[x] stays put until Simplify is asked for. Two of them were also wrong
      // here: they fired on part of a larger sum (a+ArcSin[x]+ArcCos[x]+2/3), and
      // ArcTan(x)+ArcCot(x) == Pi/2 only holds for Re(x) > 0.
      return plusMatcher;
    }

    public Plus() {}

    @Override
    public IExpr e2ComArg(final IComplex c0, final IComplex c1) {
      return c0.add(c1);
    }

    @Override
    public IExpr e2DblArg(final INum d0, final INum d1) {
      return d0.add(d1);
    }

    @Override
    public IExpr e2DblComArg(final IComplexNum d0, final IComplexNum d1) {
      return d0.add(d1);
    }

    @Override
    public IExpr e2FraArg(final IFraction f0, final IFraction f1) {
      return f0.add(f1);
    }

    @Override
    public IExpr e2IntArg(final IInteger i0, final IInteger i1) {
      return i0.add(i1);
    }

    @Override
    public IExpr eComIntArg(final IComplex c0, final IInteger i1) {
      return c0.add(F.CC(i1, F.C0));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      double result = 0;
      for (int i = top - size + 1; i < top + 1; i++) {
        result += stack[i];
      }
      return result;
    }

    /**
     * See: <a href="http://www.cs.berkeley.edu/~fateman/papers/newsimp.pdf">Experiments in
     * Hash-coded Algebraic Simplification</a>
     *
     * @param ast the abstract syntax tree (AST) of the form <code>Plus(...)</code> which should be
     *        evaluated
     * @return the evaluated object or <code>null</code>, if evaluation isn't possible
     */
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      final int size = ast.size();
      if (size > 2) {
        if (ast.head() != S.Plus) {
          return F.NIL;
        }
        // Neither a data expression nor a quantity can occur in a uniformly numeric sum, so the
        // two cheap uniform tests below are done first. Both remaining cases are extremely rare
        // (78 hits in ~2.7 million sums over the whole test suite), so one combined scan decides
        // whether either of them has to be looked at at all.
        if (ast.exists(SymbolicArrayUtil::isArrayValued)) {
          // a summand which stands for an array has to be collected before PlusOp drops a term
          // whose coefficients cancel: a - a is the zero array, not the scalar 0
          IExpr arrayResult = SymbolicArrayFunctions.plusSymbolicArrays(ast, engine);
          if (arrayResult.isPresent()) {
            return arrayResult;
          }
        }
        if (ast.exists(x -> x instanceof IDataExpr || x.isQuantity() || AroundFunctions.isAround(x)
            || AroundFunctions.isVectorAround(x) || AlgebraicNumberField.isObject(x)
            || x.isAST(S.QuantityArray, 3) || IObjectArithmetic.isSummand(x))) {
          final IAST sum = ast;
          IExpr object = sum.findFirst(x -> {
            // objects of an optional module, such as music objects, with their own sums
            IObjectArithmetic arithmetic = IObjectArithmetic.ofSummand(x);
            return arithmetic == null ? F.NIL : arithmetic.plus(sum, engine);
          });
          if (object.isPresent()) {
            return object;
          }
          if (ast.exists(x -> x.isAST(S.QuantityArray, 3))) {
            // arrays of quantities add element-wise
            IExpr quantityArrayResult = QuantityFunctions.quantityArrayArithmetic(ast, engine);
            if (quantityArrayResult.isPresent()) {
              return quantityArrayResult;
            }
          }
          if (ast.exists(AlgebraicNumberField::isObject)) {
            // objects of one number field add in that field
            IExpr algebraicResult = AlgebraicNumberField.plus(ast, engine);
            if (algebraicResult.isPresent()) {
              return algebraicResult;
            }
          }
          if (ast.exists(x -> AroundFunctions.isVectorAround(x))) {
            IExpr vectorResult = AroundFunctions.plusVectorAround(ast, engine);
            if (vectorResult.isPresent()) {
              return vectorResult;
            }
          }
          if (ast.exists(x -> AroundFunctions.isAround(x))) {
            // uncertainties add in quadrature, and this must happen before equal terms are
            // collected - see AroundFunctions#plus
            IExpr aroundResult = AroundFunctions.plus(ast, engine);
            if (aroundResult.isPresent()) {
              return aroundResult;
            }
          }
          if (ast.exists(x -> x instanceof IDataExpr)) {
            IExpr dataResult = dataArithmetic(ast, engine);
            if (dataResult.isPresent()) {
              return dataResult;
            }
            // DateObject(...) + Quantity(1, "Day") and friends
            IExpr dateResult = DateTimeFunctions.plusDateObject(ast);
            if (dateResult.isPresent()) {
              return dateResult;
            }
          }
          if (ast.exists(x -> x.isQuantity())) {
            // T1 - T2 of two absolute temperatures is a temperature difference
            IExpr temperatureResult = QuantityOps.temperatureSubtraction(ast, engine);
            if (temperatureResult.isPresent()) {
              return temperatureResult;
            }
          }
        }
        if (ast.isUniform(UniformFlags.REAL)) {
          INum numResult = (INum) ast.arg1();
          for (int i = 2; i < ast.size(); i++) {
            final INum summand = (INum) ast.get(i);
            final INum sum = numResult.add(summand);
            PrecisionLoss.machineSum(engine, numResult, summand, sum);
            numResult = sum;
          }
          return numResult;
        }
        if (ast.isUniform(UniformFlags.NUMBER)) {
          if (ast.argSize() >= BALANCED_SUM_SIZE && ast.forAll(x -> x.isRational())) {
            return balancedRationalSum(ast, engine);
          }
          INumber numResult = (INumber) ast.arg1();
          for (int i = 2; i < ast.size(); i++) {
            final INumber summand = (INumber) ast.get(i);
            final INumber sum = numResult.plus(summand);
            PrecisionLoss.machineSum(engine, numResult, summand, sum);
            numResult = sum;
          }
          return numResult;
        }
        if (ast.hasFlag(Flag.CONTAINS_NUMERIC_ARG)) {
          IAST temp = engine.evalArgsOrderlessN(ast);
          if (temp.isPresent()) {
            ast = temp;
          }
        }
        return evaluatePlusOp(ast, engine);
      } else {
        if (ast.head() == S.Plus) {
          if (size == 2) {
            return ast.arg1();
          }
          return F.C0;
        }
      }
      // if (engine.isSymbolicMode(S.Plus.getAttributes())) {
      // ast.builtinEvaled();
      // }
      return F.NIL;
    }

    /** The number of exact fractions from which {@link #balancedRationalSum} adds them. */
    private static final int BALANCED_SUM_SIZE = 64;

    /**
     * The sum of the rational arguments of <code>ast</code>, added pairwise: one after the other,
     * the denominators of the partial sums grow with each fraction, and n fractions cost n
     * additions of the full size.
     */
    private static INumber balancedRationalSum(IAST ast, EvalEngine engine) {
      NumberAccumulator accumulator = NumberAccumulator.sum(F.PlusAlloc(1), false);
      for (int i = 1; i < ast.size(); i++) {
        if ((i & 63) == 0) {
          engine.checkTimeLimit();
        }
        accumulator.add(ast.get(i));
      }
      return accumulator.number();
    }

    protected @AllowNIL IExpr evaluatePlusOp(IAST ast, EvalEngine engine) {
      PlusOp plusOp = new PlusOp(ast.size());
      IExpr temp = ast.findFirst(x -> plusOp.plus(x));
      if (temp.isPresent()) {
        return temp;
      }
      IExpr sum = plusOp.getSumIfEvaled();
      if (sum.isPresent()) {
        return sum;
      }

      if (!engine.isNumericMode()) {
        temp = evaluateHashsRepeated(ast, engine);
        if (temp.isAST(S.Plus, 2)) {
          return temp.first();
        }
        return temp;
      }
      return F.NIL;
    }

    /** {@inheritDoc} */
    @Override
    public HashedOrderlessMatcher getHashRuleMap() {
      return PLUS_ORDERLESS_MATCHER;
    }

    /** {@inheritDoc} */
    @Override
    public IExpr numericEval(final IAST ast, EvalEngine engine) {
      // IExpr temp = evalNumericMode(ast);
      // if (temp.isPresent()) {
      // return temp;
      // }
      return evaluate(ast, engine);
    }

    @Override
    public IExpr numericFunction(IAST ast, final EvalEngine engine) {
      final int size = ast.size();
      if (size > 1) {
        IInexactNumber num = (IInexactNumber) ast.arg1();
        for (int i = 2; i < size; i++) {
          final IInexactNumber summand = (IInexactNumber) ast.get(i);
          final IInexactNumber sum = num.plus(summand);
          PrecisionLoss.machineSum(engine, num, summand, sum);
          num = sum;
        }
        return num;
      }
      return F.C0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ONEIDENTITY, Attribute.ORDERLESS, Attribute.FLAT,
          Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
      PLUS_ORDERLESS_MATCHER = initPlusHashMatcher();
      super.setUp(newSymbol);
    }

  }


  /**
   *
   *
   * <pre>
   * Pochhammer(a, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the pochhammer symbol for a rational number <code>a</code> and an integer number
   * <code>n</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Pochhammer_symbol">Wikipedia - Pochhammer symbol</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Pochhammer(4, 8)
   * 6652800
   * </pre>
   */
  private static final class Pochhammer extends AbstractArg2 implements IFunctionExpand {

    @Override
    public @AllowNIL IExpr e2ObjArg(IAST ast, final IExpr a, final IExpr n) {
      if (n.isZero()) {
        return F.C1;
      }
      if (n.isOne()) {
        return a;
      }
      int ni = n.toIntDefault();
      if (ni > Integer.MIN_VALUE) {
        if (ni > 0 && ni < BinomialCache.MAX_N && a.isInteger()) {
          // only an exact integer: a machine integer like 10.0 keeps its machine product
          int ai = a.toIntDefault();
          if (ai > 0 && ai < BinomialCache.MAX_N) {
            long maxBin = ai + ni - 1L;
            if (maxBin < BinomialCache.MAX_N) {
              return AbstractIntegerSym.binomial((int) maxBin, ni)
                  .multiply(AbstractIntegerSym.factorial(ni));
            }
          }
        }
        if (a.isRational()) {
          BigFraction bf = ((IRational) a).toBigFraction();
          return pochhammer(bf, ni);
        }
      }
      // a symbolic Pochhammer(1, n) stays unevaluated and isn't rewritten to n!

      EvalEngine engine = EvalEngine.get();
      if (engine.isDoubleMode() || engine.isArbitraryMode()) {
        if (a.isNumber() && n.isNumber()) {
          if (a.isExactNumber() && n.isInexactNumber()) {
            // an exact first argument of any size, as the kind of inexact number the second one is
            final boolean arbitrary = n.isArbitraryPrecisionNumber();
            final IExpr inexact;
            if (a.isReal()) {
              inexact = arbitrary ? ((IReal) a).apfloatNumValue()
                  : F.num(((IReal) a).doubleValue());
            } else {
              inexact = arbitrary ? ((INumber) a).apcomplexNumValue()
                  : F.complexNum(((INumber) a).evalfc());
            }
            return inexact.pochhammer(n);
          }
          return a.pochhammer(n);
        }
      }
      if (n.isInteger()) {
        if (ni > Integer.MIN_VALUE) {
          if (ni > Config.MAX_POLYNOMIAL_DEGREE) {
            PolynomialDegreeLimitExceeded.throwIt(ni);
          }
          if (ni > 0) {
            // Product(a + k, {k, 0, n - 1})
            return F.product(k -> F.Plus(a, k), 0, ni - 1).eval(engine);
          }
          if (ni < 0) {
            // Product(1/(a - k), {k, 1, -n})
            return Power(F.product(k -> F.Plus(a, k.negate()), 1, -ni), -1).eval(engine);
          }
        }
      }
      if (a.isNumber() && n.isNumber()) {
        // return F.Divide(F.Gamma(F.Plus(a, n)), F.Gamma(a));
        return functionExpand(ast, engine);
      }
      return F.NIL;
    }

    @Override
    public IExpr functionExpand(final IAST ast, EvalEngine engine) {
      IExpr a = ast.arg1();
      IExpr n = ast.arg2();
      return F.Divide(F.Gamma(F.Plus(a, n)), F.Gamma(a));
    }



    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   *
   *
   * <pre>
   * Power(a, b)
   *
   * a ^ b
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents <code>a</code> raised to the power of <code>b</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; 4 ^ (1/2)
   * 2
   *
   * &gt;&gt; 4 ^ (1/3)
   * 4^(1/3)
   *
   * &gt;&gt; 3^123
   * 48519278097689642681155855396759336072749841943521979872827
   *
   * &gt;&gt; (y ^ 2) ^ (1/2)
   * Sqrt(y^2)
   *
   * &gt;&gt; (y ^ 2) ^ 3
   * y^6
   * </pre>
   *
   * <p>
   * Use a decimal point to force numeric evaluation:
   *
   * <pre>
   * &gt;&gt; 4.0 ^ (1/3)
   * 1.5874010519681994
   * </pre>
   *
   * <p>
   * <code>Power</code> has default value <code>1</code> for its second argument:
   *
   * <pre>
   * &gt;&gt; a /. x_ ^ n_. :&gt; {x, n}
   * {a,1}
   * </pre>
   *
   * <p>
   * <code>Power</code> can be used with complex numbers:
   *
   * <pre>
   * &gt;&gt; (1.5 + 1.0*I) ^ 3.5
   * -3.682940057821917+I*6.951392664028508
   *
   * &gt;&gt; (1.5 + 1.0*I) ^ (3.5 + 1.5*I)
   * -3.1918162904562815+I*0.6456585094161581
   * </pre>
   *
   * <p>
   * Infinite expression 0^(negative number)
   *
   * <pre>
   * &gt;&gt; 1/0
   * ComplexInfinity
   *
   * &gt;&gt; 0 ^ -2
   * ComplexInfinity
   *
   * &gt;&gt; 0 ^ (-1/2)
   * ComplexInfinity
   *
   * &gt;&gt; 0 ^ -Pi
   * ComplexInfinity
   * </pre>
   *
   * <p>
   * Indeterminate expression 0 ^ (complex number) encountered.
   *
   * <pre>
   * &gt;&gt; 0 ^ (2*I*E)
   * Indeterminate
   *
   * &gt;&gt; 0 ^ - (Pi + 2*E*I)
   * ComplexInfinity
   * </pre>
   *
   * <p>
   * Indeterminate expression 0 ^ 0 encountered.
   *
   * <pre>
   * &gt;&gt; 0 ^ 0
   *
   * &gt;&gt; Sqrt(-3+2.*I)
   * 0.5502505227003375+I*1.8173540210239707
   *
   * &gt;&gt; Sqrt(-3+2*I)
   * Sqrt(-3+I*2)
   *
   * &gt;&gt; (3/2+1/2I)^2
   * 2+I*3/2
   *
   * &gt;&gt; I ^ I
   * I^I
   *
   * &gt;&gt; 2 ^ 2.0
   * 4.0
   *
   * &gt;&gt; Pi ^ 4.
   * 97.40909103400242
   *
   * &gt;&gt; a ^ b
   * a^b
   * </pre>
   */
  public /* public for steps module */ static class Power extends AbstractFunctionEvaluator
      implements IRewrite, INumeric, IFunctionExpand {

    private static final Flag POWER_EVALED = Flag.BUILT_IN_EVALED;

    public static @AllowNIL IExpr binaryOperator(IAST ast, final IExpr base, final IExpr exponent,
        EvalEngine engine) {
      try {
        if (base.isAST()) {
          // every entry of a symbolic zeros, ones or identity array is 0 or 1, so a positive
          // integer power of one of them reproduces the array
          IExpr arrayResult = SymbolicArrayFunctions.powerSymbolicArray(base, exponent);
          if (arrayResult.isPresent()) {
            return arrayResult;
          }
        }
        if (base.isInexactNumber() && exponent.isInexactNumber()) {
          IExpr result = e2NumericArg(ast, base, exponent);
          if (result.isPresent()) {
            return result;
          }
        }

        if (exponent.isDirectedInfinity()) {
          IExpr temp = evalDirectedInfinityArg2(base, (IAST) exponent, engine);
          if (temp.isPresent()) {
            return temp;
          }
        }
        if (base.isDirectedInfinity()) {
          IExpr temp = evalDirectedInfinityArg1((IAST) base, exponent);
          if (temp.isPresent()) {
            return temp;
          }
        }

        if (base.isFraction() && ((IFraction) base).numerator().isOne() && !exponent.isNumber()
            && exponent.isFree(x -> x.isInterval() || x.isIntervalData() || x.isDirectedInfinity(),
                true)) {
          // (1/2)^b is 2^(-b)
          return F.Power(((IFraction) base).denominator(), F.Negate(exponent));
        }
        if (F.isExactZero(base)) {
          if (exponent.isInterval()) {
            return org.matheclipse.core.expression.IntervalSym.power(base, (IAST) exponent);
          } else if (exponent.isIntervalData()) {
            return org.matheclipse.core.expression.IntervalDataSym.power(base, (IAST) exponent);
          }
          return powerZeroArg1(exponent);
        }
        if (AroundFunctions.isAround(base) || AroundFunctions.isAround(exponent)) {
          // Sqrt and Exp of an uncertain value reduce to a Power, so the propagation lives here
          IExpr aroundResult = AroundFunctions.power(ast, EvalEngine.get());
          if (aroundResult.isPresent()) {
            return aroundResult;
          }
        }
        if (base instanceof IDataExpr) {
          IExpr dataResult =
              ((IDataExpr<?>) base).arithmetic(F.Power(base, exponent), EvalEngine.get());
          if (dataResult.isPresent()) {
            return dataResult;
          }
        }
        if (base.isQuantity()) {
          return QuantityOps.power((IAST) base, exponent, EvalEngine.get());
        } else if (base.isAST()) {
          if (exponent.isInteger() && AlgebraicNumberField.isObject(base)) {
            IExpr algebraicResult =
                AlgebraicNumberField.power(base, (IInteger) exponent, EvalEngine.get());
            if (algebraicResult.isPresent()) {
              return algebraicResult;
            }
          }
          if (base.isInterval()) {
            if (exponent.isInteger()) {
              return IntervalSym.power((IAST) base, (IInteger) exponent);
            }
            if (exponent.isReal()) {
              return IntervalSym.power((IAST) base, (IReal) exponent);
            }
            if (exponent.isInterval()) {
              return IntervalSym.power((IAST) base, (IAST) exponent);
            }
            // } else if (base.isQuantity()) {
            // try {
            // IQuantity q = (IQuantity) base;
            // return q.power(exponent);
            // } catch (MathException mex) {
            // return F.NIL;
            // }
          } else if (base.isIntervalData()) {
            if (exponent.isInteger()) {
              return IntervalDataSym.power((IAST) base, (IInteger) exponent);
            }
            if (exponent.isReal()) {
              return IntervalDataSym.power((IAST) base, (IReal) exponent);
            }
            if (exponent.isIntervalData()) {
              return IntervalDataSym.power((IAST) base, (IAST) exponent);
            }
          } else if (base instanceof ASTSeriesData) {
            IExpr emptyPower = ((ASTSeriesData) base).powerOfEmptySeries(exponent);
            if (emptyPower.isPresent()) {
              return emptyPower;
            }
            if (((ASTSeriesData) base).isEmptySeries() && exponent.isRational()) {
              // the order of the power doesn't fit an int
              return F.NIL;
            }
            int exp = exponent.toIntDefault();
            if (exp == 0 && exponent.isInteger()) {
              // the exact 1, not the series 1+O(x)^n; a machine 0.0 isn't an exact exponent
              return F.C1;
            }
            if (exponent.isRational() || F.isPresent(exp)) {
              // an inexact whole number like 2.0 is an integer power, which is defined for a
              // series without a constant term, too
              IRational p = exponent.isRational() ? (IRational) exponent : F.ZZ(exp);
              IExpr power = ((ASTSeriesData) base).powerSeries(p, engine);
              return power instanceof ASTSeriesData ? power : F.NIL;
            }
            // Exp(exponent*Log(base)) for another inexact or a symbolic exponent, an exponent
            // depending on the variable or a series exponent
            return ((ASTSeriesData) base).powerOfSeries(exponent, engine);
          }
        }

        if (exponent.isInterval()) {
          if (base.isRealResult()) {
            return org.matheclipse.core.expression.IntervalSym.power(base, (IAST) exponent);
          }
        }
        if (exponent.isIntervalData()) {
          if (base.isRealResult()) {
            return org.matheclipse.core.expression.IntervalDataSym.power(base, (IAST) exponent);
          }
        } else if (exponent instanceof ASTSeriesData) {
          ASTSeriesData sd = (ASTSeriesData) exponent;
          IExpr x = sd.expansionVariable();

          if (base.isFree(x)) {
            // Base is independent of x (e.g., c^SeriesData)
            int actualMin = sd.minExponent();
            while (actualMin < 0 && actualMin < sd.truncateOrder()
                && sd.coefficient(actualMin).isZero()) {
              actualMin++;
            }
            // Only proceed if it can be expanded as a power series without an essential singularity
            if (actualMin >= 0) {
              int n = sd.truncateOrder();
              int k = 1;
              while (k < sd.truncateOrder() && sd.coefficient(k).isZero()) {
                k++;
              }

              if (k >= sd.truncateOrder()) {
                // The series is constant
                ASTSeriesData constSeries = new ASTSeriesData(x, sd.expansionPoint(), 0,
                    sd.truncateOrder(), sd.puiseuxDenominator());
                constSeries.setCoeff(0, engine.evaluate(F.Power(base, sd.coefficient(0))));
                return constSeries;
              }

              if (k > 0) {
                int den = sd.puiseuxDenominator();
                int outerN = (n * den + k - 1) / k;
                outerN = Math.max(outerN, 1) + 2;

                IExpr y = F.Dummy("y");
                IExpr u0 = sd.coefficient(0);
                IExpr outerFunc = F.Power(base, y);

                // Compute the Taylor series of outerFunc(y) around y = u0
                ASTSeriesData outerSeries =
                    ASTSeriesData.seriesDataRecursive(outerFunc, y, u0, outerN, 0, engine);
                if (outerSeries != null) {
                  // Compose the outer series with the exponent series
                  ASTSeriesData res = outerSeries.compose(sd);
                  if (res != null) {
                    return res;
                  }
                }
              }
            }
          } else {
            // Base depends on x (e.g., f(x)^SeriesData)
            // Mathematically equivalent to Exp[ SeriesData * Log[base] ]
            int n = sd.truncateOrder();
            ASTSeriesData logSeries = ASTSeriesData.seriesDataRecursive(F.Log(base), x,
                sd.expansionPoint(), n, 0, engine);
            if (logSeries != null) {
              ASTSeriesData expArg = sd.timesPS(logSeries);
              if (expArg != null) {
                int expArgMin = expArg.minExponent();
                while (expArgMin < 0 && expArgMin < expArg.truncateOrder()
                    && expArg.coefficient(expArgMin).isZero()) {
                  expArgMin++;
                }
                // Ensure there is no essential singularity before composing
                if (expArgMin >= 0) {
                  int k = 1;
                  while (k < expArg.truncateOrder() && expArg.coefficient(k).isZero()) {
                    k++;
                  }

                  if (k >= expArg.truncateOrder()) {
                    // The exponent evaluates to a constant
                    ASTSeriesData constSeries = new ASTSeriesData(x, sd.expansionPoint(), 0,
                        expArg.truncateOrder(), expArg.puiseuxDenominator());
                    constSeries.setCoeff(0, engine.evaluate(F.Exp(expArg.coefficient(0))));
                    return constSeries;
                  }

                  if (k > 0) {
                    int expArgTruncate = expArg.truncateOrder();
                    int den = expArg.puiseuxDenominator();
                    int outerN = (expArgTruncate * den + k - 1) / k;
                    outerN = Math.max(outerN, 1) + 2;

                    IExpr y = F.Dummy("y");
                    IExpr u0 = expArg.coefficient(0);

                    // Compute the Taylor series of Exp(y) around y = u0
                    ASTSeriesData outerSeries =
                        ASTSeriesData.seriesDataRecursive(F.Exp(y), y, u0, outerN, 0, engine);
                    if (outerSeries != null) {
                      // Compose the Exp outer series with the combined exponent inner series
                      ASTSeriesData res = outerSeries.compose(expArg);
                      if (res != null) {
                        return res;
                      }
                    }
                  }
                }
              }
            }
          }
        }

        if (exponent.isReal()) {
          if (exponent.isZero()) {
            if (base.isInfinity() || base.isNegativeInfinity()) {
              return S.Indeterminate;
            }
            // x^0. is the inexact one of the exponent's precision
            return exponent.isInexactNumber() ? exponent.plus(F.C1) : F.C1;
          }
          if (exponent.isOne()) {
            return base;
          }
          if (exponent.isInteger()) {
            if (base.isInteger()) {
              return integerInteger((IInteger) base, (IInteger) exponent);
            }
            if (base instanceof IFraction) {
              return fractionInteger((IFraction) base, (IInteger) exponent);
            }
            if (base instanceof IComplex) {
              return complexInteger((IComplex) base, (IInteger) exponent);
            }
            if (base.isAtom()) {
              return F.NIL;
            }

            if (exponent.isNegative() && base.isAST1()) {
              if (base.isFunctionID(ID.Cos, ID.Cosh, ID.Cot, ID.Coth, ID.Csc, ID.Csch, ID.Sec,
                  ID.Sech, ID.Sin, ID.Sinh, ID.Tan, ID.Tanh)) {
                IExpr x = ((IAST) base).arg1();
                IExpr mNeg = exponent.negate();
                boolean disabledTrigRules = engine.isDisabledTrigRules();
                int id = base.headID();
                switch (id) {
                  case ID.Tan:
                    // Tan(x_)^m_?(IntegerQ(#)&&#<0 &):=Cot(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Cot(x), mNeg);
                  case ID.Cot:
                    // Cot(x_)^m_?(IntegerQ(#)&&#<0 &):=Tan(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Tan(x), mNeg);
                  case ID.Sec:
                    // Sec(x_)^m_?(IntegerQ(#)&&#<0 &):=Cos(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Cos(x), mNeg);
                  case ID.Cos:
                    // Cos(x_)^m_?(IntegerQ(#)&&#<0 &):=Sec(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Sec(x), mNeg);
                  case ID.Csc:
                    // Csc(x_)^m_?(IntegerQ(#)&&#<0 &):=Sin(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Sin(x), mNeg);
                  case ID.Sin:
                    // Sin(x_)^m_?(IntegerQ(#)&&#<0 &):=Csc(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Csc(x), mNeg);
                  case ID.Tanh:
                    // Tanh(x_)^m_?(IntegerQ(#)&&#<0 &):=Coth(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Coth(x), mNeg);
                  case ID.Coth:
                    // Coth(x_)^m_?(IntegerQ(#)&&#<0 &):=Tanh(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Tanh(x), mNeg);
                  case ID.Sech:
                    // Sech(x_)^m_?(IntegerQ(#)&&#<0 &):=Cosh(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Cosh(x), mNeg);
                  case ID.Cosh:
                    // Cosh(x_)^m_?(IntegerQ(#)&&#<0 &):=Sech(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Sech(x), mNeg);
                  case ID.Csch:
                    // Csch(x_)^m_?(IntegerQ(#)&&#<0 &):=Sinh(x)^(-m),
                    return disabledTrigRules ? F.NIL : F.Power(F.Sinh(x), mNeg);
                  case ID.Sinh:
                    // Sinh(x_)^m_?(IntegerQ(#)&&#<0 &):=Csch(x)^(-m)
                    return disabledTrigRules ? F.NIL : F.Power(F.Csch(x), mNeg);
                }
              }
            }
          }
        }

        if (base.isOne()) {
          if (!base.isInexactNumber()) {
            return F.C1;
          }
          // an inexact one stays inexact: 1.0^x is 1.0; a sum in the exponent stays, as the
          // powers of other numbers to a sum do
          if (!exponent.isPlus()) {
            return base.re();
          }
        }
        if (base.isMinusOne()) {
          // if (exponent.isInteger()) {
          // return (((IInteger) exponent).isEven()) ? F.C1 : F.CN1;
          // }
          if (exponent.isEvenResult()) {
            return F.C1;
          }
          if (exponent.isOddResult()) {
            return F.CN1;
          }
          if (exponent.isIntegerResult()) {
            if (exponent.isPlus() && exponent.first().isInteger()) {
              IInteger arg1Plus = (IInteger) exponent.first();
              if (!arg1Plus.isOne()) {
                IInteger factor = (((IInteger) exponent.first()).isEven()) ? F.C1 : F.CN1;
                if (factor.isMinusOne()) {
                  return F.Power(-1, F.Plus(1, exponent.rest().oneIdentity1()));
                }
                return F.Times(factor, F.Power(-1, exponent.rest().oneIdentity1()));
              }
            } else if (exponent.isTimes() && exponent.first().isInteger()) {
              IInteger arg1Times = (IInteger) exponent.first();
              return F.Power(F.Power(-1, arg1Times), exponent.rest().oneIdentity1());
            }
          }
        }

        IExpr result = e2ObjArg(ast, base, exponent);
        if (result.isPresent()) {
          return result;
        }

        if (base instanceof IInteger) {
          if (exponent instanceof IFraction) {
            return fractionFraction(F.fraction((IInteger) base, F.C1), (IFraction) exponent);
          }
          // if (exponent instanceof IComplex) {
          // return powerComplexComplex(F.CC((IInteger) base), (IComplex) exponent, engine);
          // }
          return F.NIL;
        }

        if (base instanceof IFraction) {
          if (exponent instanceof IFraction) {
            return fractionFraction((IFraction) base, (IFraction) exponent);
          }
          // if (exponent instanceof IComplex) {
          // return powerComplexComplex(F.CC((IFraction) base), (IComplex) exponent, engine);
          // }
          return F.NIL;
        }

        if (base instanceof IComplex) {
          if (exponent instanceof IFraction) {
            return complexFraction((IComplex) base, (IFraction) exponent);
          }
          // if (exponent instanceof IComplex) {
          // return powerComplexComplex((IComplex) base, (IComplex) exponent, engine);
          // }
        }
      } catch (BackingStorageException | LossOfPrecisionException lpe) {
        // Complete loss of accurate digits (apfloat).
        return Errors.printMessage(S.General, "zzapfloatcld", F.List(), EvalEngine.get());
      } catch (OverflowException | InfiniteExpansionException | ArithmeticException aex) {
        // Overflow occurred in computation.
        return Errors.printMessage(S.General, "ovfl", F.List(), EvalEngine.get());
      }

      if (engine.isSymbolicMode(S.Power.getAttributes())) {
        ast.addFlag(POWER_EVALED);
        // ast.builtinEvaled();
      }
      return F.NIL;
    }

    /**
     * <code> complex-number ^ fraction-number</code>
     *
     * @param base
     * @param exponent
     * @return
     */
    private static @AllowNIL IExpr complexFraction(final IComplex base, final IFraction exponent) {
      if ((exponent.isNumEqualRational(F.C1D2) || exponent.isNumEqualRational(F.CN1D2))
          && !base.isImaginaryUnit() && !base.isNegativeImaginaryUnit()) {
        IExpr sqrt = sqrtGaussianRational(base);
        if (sqrt.isPresent()) {
          return exponent.isNegative() ? F.Power(sqrt, F.CN1) : sqrt;
        }
      }
      if (exponent.denominator().equals(F.C2) && !exponent.numerator().abs().isOne()) {
        // z^(n/2) == Sqrt(z)^n on the principal branch: (2*I)^(3/2) is (1+I)^3
        IExpr sqrt = perfectSquareRoot(base);
        if (sqrt.isPresent()) {
          return F.Power(sqrt, exponent.numerator());
        }
      }
      IRational re = base.getRealPart();
      IRational im = base.getImaginaryPart();
      if (re.isZero() && !im.abs().isOne()) {
        // (r*I)^e == |r|^e * (Sign(r)*I)^e == |r|^e * (-1)^(Sign(r)*e/2), since the positive factor
        // |r| doesn't change the argument
        IRational half = exponent.multiply(F.C1D2);
        return F.Times(F.Power(im.abs(), exponent),
            F.Power(F.CN1, im.isPositive() ? half : half.negate()));
      }
      if (!re.isZero()) {
        // pull the positive rational content c out of (c*w)^e, if the exponent is above 1 in
        // absolute value or c^e has a rational factor: (2+2*I)^(4/3) is 2^(4/3)*(1+I)^(4/3),
        // (4+4*I)^(2/3) is 2*2^(1/3)*(1+I)^(2/3), but (2+2*I)^(1/3) stays
        IInteger denominator = re.denominator().lcm(im.denominator());
        IInteger content =
            re.multiply(denominator).numerator().gcd(im.multiply(denominator).numerator()).abs();
        IRational ratio = F.QQ(content, denominator);
        if (!ratio.isOne()) {
          IExpr contentPower = EvalEngine.get().evaluate(F.Power(ratio, exponent));
          if (exponent.abs().isGT(F.C1) || contentPower.isRational()
              || (contentPower.isTimes() && contentPower.first().isRational())) {
            IComplex primitive = F.CC(re.divideBy(ratio), im.divideBy(ratio));
            return F.Times(contentPower, F.Power(primitive, exponent));
          }
        }
      }
      if (base.getRealPart().isZero()) {
        if (exponent.isNumEqualRational(F.CN1D2) && base.isImaginaryUnit()) {
          // I^(-1/2) == -(-1)^(3/4); another imaginary number has another modulus or argument
          return F.Times(F.CN1, F.Power(-1, F.C3D4));
        }
      }
      if (exponent.isPositive()) {
        if (base.isImaginaryUnit()) {
          return F.Power(-1, F.C1D2.times(exponent));
        } else if (base.isNegativeImaginaryUnit()) {
          IInteger numerator = exponent.numerator();
          IInteger denominator = exponent.denominator();
          IInteger div = numerator.div(denominator);
          if (div.isOdd()) {
            div = div.subtract(F.C1);
          }
          IRational rat = exponent.subtract(div);
          numerator = rat.numerator();
          denominator = rat.denominator().multiply(F.C2);
          return F.Times(F.CN1, F.Power(F.CNI, div),
              F.Power(-1, F.fraction(denominator.subtract(numerator), denominator)));
        }
      }
      return F.NIL;
    }

    /**
     * The principal square root of the Gaussian rational <code>z == p/d</code> as
     * <code>Sqrt(p)/Sqrt(d)</code>, if the Gaussian integer <code>p</code> is a perfect square.
     *
     * @return {@link F#NIL} if <code>p</code> is no perfect square
     */
    private static @AllowNIL IExpr perfectSquareRoot(final IComplex z) {
      IRational re = z.getRealPart();
      IRational im = z.getImaginaryPart();
      IInteger denominator = re.denominator().lcm(im.denominator());
      IComplex root = denominator.isOne() ? z.sqrtCC()
          : F.CC(re.multiply(denominator), im.multiply(denominator)).sqrtCC();
      if (root == null) {
        return F.NIL;
      }
      return denominator.isOne() ? root : F.Times(root, F.Power(denominator, F.CN1D2));
    }

    /**
     * The principal square root of the Gaussian rational <code>z == p/d</code>, with the Gaussian
     * integer <code>p</code> and the common denominator <code>d</code>, if it can be written as
     * <code>Sqrt(p)/Sqrt(d)</code> for a perfect square <code>p</code>, or as
     * <code>(-1)^(1/4)*Sqrt(r)</code> for a pure imaginary <code>z == r*I</code>. The root of
     * <code>I/2</code> is <code>(-1)^(1/4)/Sqrt(2)</code> although <code>(1+I)/2</code> squares to
     * it too: only the numerator is taken as a square.
     *
     * @param z a Gaussian rational number with non-zero imaginary part
     * @return {@link F#NIL} if no such form exists
     */
    private static @AllowNIL IExpr sqrtGaussianRational(final IComplex z) {
      // Sqrt(p/d) -> Sqrt(p)/Sqrt(d) for a perfect square Gaussian integer p
      IExpr root = perfectSquareRoot(z);
      if (root.isPresent()) {
        return root;
      }
      IRational re = z.getRealPart();
      IRational im = z.getImaginaryPart();
      IInteger denominator = re.denominator().lcm(im.denominator());
      if (re.isZero()) {
        if (im.isPositive()) {
          // Sqrt(r*I) -> (-1)^(1/4)*Sqrt(r)
          return F.Times(F.Power(F.CN1, F.C1D4), F.Sqrt(im));
        }
        // Sqrt(-r*I) -> -(-1)^(3/4)*Sqrt(r)
        return F.Times(F.CN1, F.Power(F.CN1, F.C3D4), F.Sqrt(im.negate()));
      }
      return sqrtSquareContent(re, im, denominator);
    }

    /**
     * Pull the square part of the positive rational content <code>gcd(re, im)</code> out of the
     * root of <code>re + im*I</code>: <code>Sqrt(8+8*I)</code> is <code>2*Sqrt(2+2*I)</code> and
     * <code>Sqrt(1/4-I/4)</code> is <code>1/2*Sqrt(1-I)</code>. A positive real factor doesn't
     * change the principal branch.
     *
     * @param re the non-zero real part
     * @param im the non-zero imaginary part
     * @param denominator the least common denominator of both parts
     * @return {@link F#NIL} if the content has no square factor
     */
    private static @AllowNIL IExpr sqrtSquareContent(IRational re, IRational im, IInteger denominator) {
      IInteger content =
          re.multiply(denominator).numerator().gcd(im.multiply(denominator).numerator()).abs();
      IRational ratio = F.QQ(content, denominator);
      IInteger outerNumerator = SimplifyUtil.squareFactor(ratio.numerator());
      IInteger outerDenominator = SimplifyUtil.squareFactor(ratio.denominator());
      if (outerNumerator.isOne() && outerDenominator.isOne()) {
        return F.NIL;
      }
      IRational outer = F.QQ(outerNumerator, outerDenominator).normalize();
      IRational square = outer.multiply(outer);
      IComplex primitive = F.CC(re.divideBy(square), im.divideBy(square));
      return F.Times(outer, F.Sqrt(primitive));
    }


    private static IExpr complexInteger(final IComplex base, final IInteger exponent) {
      if (base.isZero()) {
        return F.C0;
      }

      if (exponent.isZero()) {
        return F.C1;
      }

      return base.pow(exponent.toBigNumerator().intValue());
    }

    /**
     * Split this integer into the nth-root (with prime factors less equal 1021) and the &quot;rest
     * factor&quot;
     *
     * @return <code>{nth-root, rest factor}</code> or <code>null</code> if the root is not
     *         available
     */
    // private static IInteger[] calculateRoot(IInteger a, IInteger root) {
    // if (a.isOne() || a.isMinusOne()) {
    // return null;
    // }
    // int n = root.toIntDefault();
    // if (n > 0) {
    // IInteger[] result = a.nthRootSplit(n);
    // if (result[1].equals(a)) {
    // // no roots found
    // return null;
    // }
    // return result;
    // }
    // return null;
    // }

    private static IExpr e2ApcomplexArg(final ApcomplexNum base, final ApcomplexNum exponent) {
      if (exponent.apcomplexValue().imag().scale() > 1 && base.apcomplexValue().imag().signum() == 0
          && ApfloatNumbers.isEulerE(base.apcomplexValue().real())) {
        // E^z as one exponential: Exp(z*Log(e)) multiplies the rounding of Log(e) by a large
        // imaginary part of z
        return exponent.exp();
      }
      return base.pow(exponent);
    }

    // CPD-OFF same power rules on Apfloat and on double
    private static IExpr e2ApfloatArg(final ApfloatNum base, final ApfloatNum exponent) {
      if (F.isExactZero(base)) {
        if (exponent.isNegative()) {
          // Infinite expression `1` encountered.
          Errors.printMessage(S.Power, "infy", F.list(F.Power(F.C0, exponent)), EvalEngine.get());
          return F.CComplexInfinity;
        }
        if (exponent.isZero()) {
          // 0^0
          // Indeterminate expression `1` encountered.
          Errors.printMessage(S.Power, "indet", F.list(F.Power(F.C0, F.C0)), EvalEngine.get());
          return S.Indeterminate;
        }
      }
      if (exponent.isMinusOne()) {
        return base.inverse();
      }
      try {
        if (exponent.isNumIntValue()) {
          return inRange(base.pow(exponent), base);
        }
        if (base.isNegative()) {
          ApcomplexNum b = base.apcomplexNumValue();
          ApcomplexNum e = exponent.apcomplexNumValue();
          return b.pow(e);
        }
        return inRange(base.pow(exponent), base);
      } catch (OverflowException oex) {
        // beyond the range of the exponent of an arbitrary precision number
        return outOfRange(true);
      }
    }
    // CPD-ON

    /**
     * <code>Underflow()</code> for a power of a number other than zero which came out as an exact
     * zero: its magnitude is below the range of the exponent of an arbitrary precision number.
     */
    private static IExpr inRange(INum power, ApfloatNum base) {
      if (power.isZero() && !base.isZero() && power instanceof ApfloatNum
          && ((ApfloatNum) power).apfloatValue().precision() == org.apfloat.Apfloat.INFINITE) {
        return outOfRange(false);
      }
      return power;
    }

    /**
     * A real arbitrary precision result of an operation of <code>bignum</code> with a machine
     * number at machine precision. A number of machine precision itself keeps its form: in
     * machine numeric mode an exact exponent arrives as a machine number too.
     */
    private static IExpr machineContagion(IExpr result, ApfloatNum bignum) {
      return result instanceof ApfloatNum && bignum.precision() > ParserConfig.MACHINE_PRECISION
          ? ApfloatNum.machineResult((ApfloatNum) result)
          : result;
    }

    /**
     * The machine value of an exact real number, or the arbitrary precision number of machine
     * precision if it lies beyond the double range.
     */
    private static INum machineOrPromoted(IReal x) {
      if (x instanceof IInteger) {
        return F.num((IInteger) x);
      }
      if (x instanceof IFraction) {
        return F.num((IFraction) x);
      }
      return x.numValue();
    }

    // CPD-OFF same power rules on Apfloat and on double
    private static IExpr e2DblArg(final INum base, final INum exponent) {
      return e2DblArg(base, exponent, exponent);
    }

    /**
     * @param shownExponent the exponent as it was given, which a <code>General::munfl</code>
     *        message shows: <code>2</code>, where the computation uses <code>2.0</code>
     */
    private static IExpr e2DblArg(final INum base, final INum exponent,
        final IExpr shownExponent) {
      if (F.isExactZero(base)) {
        if (exponent.isNegative()) {
          Errors.printMessage(S.Power, "infy", F.list(F.Power(F.C0, exponent)), EvalEngine.get());
          // EvalEngine.get().printMessage("Infinite expression 0^(negative number)");
          return F.CComplexInfinity;
        }
        if (exponent.isZero()) {
          // 0^0
          Errors.printMessage(S.Power, "indet", F.list(F.Power(F.C0, F.C0)), EvalEngine.get());
          // EvalEngine.get().printMessage("Infinite expression 0^0");
          return S.Indeterminate;
        }
      }
      if (exponent.isMinusOne()) {
        return base.inverse();
      }
      if (!exponent.isNumIntValue() && base.isNegative()) {
        return e2DblComArg(F.complexNum(base.doubleValue()),
            F.complexNum(exponent.doubleValue()));
      }
      INum pow = base.pow(exponent);
      if (pow.isInfinite()) {
        // an arbitrary precision number of machine precision, e.g. 10.0^400
        IExpr promoted = machinePrecisionPower(base.doubleValue(), exponent.doubleValue());
        return promoted.isPresent() ? promoted : F.Overflow();
      }
      if (MachineUnderflow.isBelowNormal(pow.doubleValue()) && base.doubleValue() != 0.0
          && Double.isFinite(base.doubleValue()) && Double.isFinite(exponent.doubleValue())) {
        // the underflow is 0.0 and reported
        EvalEngine.get().machineUnderflow().report(F.Power(base, shownExponent),
            pow.doubleValue() == 0.0);
      }
      return pow;
    }
    // CPD-ON

    /**
     * <code>base^exponent</code> computed with 17 digits and rounded to machine precision, for a
     * result out of the double range. It is an arbitrary precision number with the precision of the
     * error of the inexact exponent times the condition number <code>Abs(exponent*Log(base))</code>.
     * An exact integer exponent is taken by {@link #machineIntegerPower(Num, IInteger)} before it
     * becomes a machine number.
     *
     * @return {@link F#NIL} if the result is out of the range of arbitrary precision numbers too
     */
    private static @AllowNIL IExpr machinePrecisionPower(double base, double exponent) {
      final long precision = ParserConfig.MACHINE_PRECISION;
      try {
        org.apfloat.FixedPrecisionApfloatHelper h =
            new org.apfloat.FixedPrecisionApfloatHelper(precision + 1);
        org.apfloat.Apfloat b = new org.apfloat.Apfloat(base, precision + 1);
        org.apfloat.Apfloat result;
        if (exponent == Math.rint(exponent) && Math.abs(exponent) < Long.MAX_VALUE / 2) {
          result = h.pow(b, (long) exponent);
        } else {
          result = h.pow(b, new org.apfloat.Apfloat(exponent, precision + 1));
        }
        if (Math.abs(result.scale()) > Integer.MAX_VALUE) {
          // far beyond anything which can still be printed or rounded to an integer
          return F.NIL;
        }
        if (result.signum() == 0) {
          return F.num(result.precision(precision));
        }
        // the error of the machine exponent times Log(base) is the relative error of the power
        return ApfloatNum.promotedByLog(result, exponent * Math.log(Math.abs(base)));
      } catch (RuntimeException rex) {
        // an org.apfloat.OverflowException
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
    }

    /**
     * A machine number to an exact integer power beyond the double range, as an arbitrary precision
     * number of the bits {@link #integerPowerBits(double, long)}: <code>2.^2000</code> has 52 bits,
     * <code>2.^20000</code> 48.
     *
     * @return {@link F#NIL} if the power is inside the double range, or out of the range of
     *         arbitrary precision numbers too
     */
    public static @AllowNIL IExpr machineIntegerPower(final Num base, final IInteger exponent) {
      final double x = base.doubleValue();
      if (x == 0.0 || !Double.isFinite(x)) {
        return F.NIL;
      }
      final long n = exponent.toLongDefault();
      if (n == Long.MIN_VALUE || Math.abs(n) >= Long.MAX_VALUE / 2) {
        if (Math.abs(x) == 1.0) {
          // the parity of the exponent decides, not its rounding to a double
          return F.num(x > 0.0 || exponent.isEven() ? 1.0 : -1.0);
        }
        if (Math.abs(Math.log(Math.abs(x)) * exponent.doubleValue()) < MAX_POWER_LOG) {
          // a base next to 1: an ordinary number beyond the double range, for the general path
          return F.NIL;
        }
        // the exponent of the power is beyond any number, small or large
        return outOfRange(true);
      }
      // Abs(Log2(x)) is at most Abs(Math.getExponent(x)) + 1: a power whose binary exponent stays
      // far inside the double range needs no Math.pow
      if ((Math.abs(Math.getExponent(x)) + 1.0) * Math.abs((double) n) <= 1000.0) {
        return F.NIL;
      }
      final double machinePower = Math.pow(x, n);
      if (MachineUnderflow.isBelowNormal(machinePower)) {
        // a machine underflow, reported with the exponent as it was given
        EvalEngine.get().machineUnderflow().report(F.Power(base, exponent),
            machinePower == 0.0);
        return F.num(machinePower);
      }
      if (Double.isFinite(machinePower)) {
        return F.NIL;
      }
      final long precision = ParserConfig.MACHINE_PRECISION;
      try {
        org.apfloat.FixedPrecisionApfloatHelper h =
            new org.apfloat.FixedPrecisionApfloatHelper(precision + 1);
        org.apfloat.Apfloat result = h.pow(new org.apfloat.Apfloat(x, precision + 1), n);
        if (Math.abs(result.scale()) > Integer.MAX_VALUE || result.signum() == 0) {
          return F.NIL;
        }
        return ApfloatNum.valueOf(result.precision(precision),
            ApfloatNum.bitsToDigits(integerPowerBits(x, n)));
      } catch (RuntimeException rex) {
        // an org.apfloat.OverflowException
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      }
    }

    /**
     * A bound of <code>Abs(Log(x^n))</code> far inside the range of the exponent of an arbitrary
     * precision number.
     */
    private static final double MAX_POWER_LOG = 1.0e15;

    /**
     * The bits of <code>x^n</code>, taken by binary powering: a power inside the double range is a
     * machine number of 53 bits; an even power is the square of <code>x^(n/2)</code>, whose
     * relative error doubles, one bit less; an odd power is <code>x*x^(n-1)</code>, whose machine
     * factor makes it one of machine precision.
     */
    private static int integerPowerBits(final double x, final long n) {
      final double power = Math.pow(x, n);
      if ((Double.isFinite(power) && Math.abs(power) >= Double.MIN_NORMAL) || (n & 1) != 0) {
        return ApfloatNum.MACHINE_BITS;
      }
      return Math.max(1, integerPowerBits(x, n / 2) - 1);
    }

    private static IExpr e2DblComArg(final IComplexNum base, final IComplexNum exponent) {
      IComplexNum pow = base.pow(exponent);
      if (base.isZero() || !isFinite(base) || !isFinite(exponent)) {
        return pow;
      }
      if (isFinite(pow)) {
        return checkUnderflow(pow, base, exponent);
      }
      // a power beyond the double range is an arbitrary precision number of machine precision
      final long precision = ParserConfig.MACHINE_PRECISION;
      try {
        org.apfloat.Apcomplex z = extended(base);
        double n = exponent.reDoubleValue();
        // the products of an integer power keep the digits of a part much smaller than the other
        org.apfloat.Apcomplex result =
            exponent.imDoubleValue() == 0.0 && Math.rint(n) == n && Math.abs(n) <= 1 << 30
                ? org.apfloat.ApcomplexMath.pow(z, (long) n)
                : org.apfloat.ApcomplexMath.pow(z, extended(exponent));
        if (Math.abs(result.scale()) > Integer.MAX_VALUE) {
          return F.Overflow();
        }
        IComplexNum machine = ComplexNum.machine(result);
        if (isFinite(machine)) {
          return checkUnderflow(machine, base, exponent);
        }
        return ApcomplexNum.valueOf(ApfloatNumbers.precisionOfParts(result, precision));
      } catch (OverflowException oex) {
        return F.Overflow();
      } catch (LossOfPrecisionException lope) {
        // no digit of the phase is left
        double logAbs = exponent.reDoubleValue() * Math.log(base.abs().evalf())
            - exponent.imDoubleValue() * base.complexArg().evalf();
        return logAbs > MAX_POWER_LOG ? F.Overflow() : F.CComplexInfinity;
      }
    }

    /**
     * A machine complex number to an exact integer power beyond the double range, with the bits
     * {@link #integerPowerBits(double, long)} if it takes more than one squaring out there.
     *
     * @return {@link F#NIL} for every other power, which keeps machine precision
     */
    public static @AllowNIL IExpr machineIntegerPower(final ComplexNum base,
        final IInteger exponent) {
      final int n = exponent.toIntDefault();
      if (n == Integer.MIN_VALUE || base.isZero() || !isFinite(base)) {
        return F.NIL;
      }
      final int bits = integerPowerBits(base.dabs(), n);
      if (bits >= ApfloatNum.MACHINE_BITS - 1) {
        return F.NIL;
      }
      IExpr power = e2DblComArg(base, F.complexNum(n));
      if (power instanceof ApcomplexNum) {
        org.apfloat.Apcomplex value = ((ApcomplexNum) power).apcomplexValue();
        return ApcomplexNum.valueOf(value,
            ApfloatNum.bitsToDigits(bits) - ApfloatSignificance.log10Abs(value));
      }
      return power;
    }

    /** Report a <code>power</code> of a number other than zero which is a machine underflow. */
    private static IExpr checkUnderflow(IComplexNum power, IComplexNum base,
        IComplexNum exponent) {
      double size = Math.max(Math.abs(power.reDoubleValue()), Math.abs(power.imDoubleValue()));
      if (MachineUnderflow.isBelowNormal(size)) {
        EvalEngine.get().machineUnderflow().report(F.Power(base, exponent), size == 0.0);
      }
      return power;
    }

    private static boolean isFinite(IComplexNum z) {
      return Double.isFinite(z.reDoubleValue()) && Double.isFinite(z.imDoubleValue());
    }

    /** The binary value of a machine number with the digits of a wide calculation. */
    private static org.apfloat.Apcomplex extended(IComplexNum z) {
      return new org.apfloat.Apcomplex(
          ApfloatNum.apfloatOf(z.reDoubleValue(), ApfloatNumbers.MACHINE_ROUNDING_DIGITS),
          ApfloatNum.apfloatOf(z.imDoubleValue(), ApfloatNumbers.MACHINE_ROUNDING_DIGITS));
    }

    /**
     * @param arg1 a number
     * @param arg2 must be a <code>DirectedInfinity[...]</code> expression
     * @return
     */
    private static @AllowNIL IExpr e2NumberDirectedInfinity(final INumber arg1, final IAST arg2) {
      int comp = arg1.compareAbsValueToOne();
      switch (comp) {
        case 1:
          // Abs(arg1) > 1
          if (arg2.isInfinity()) {
            // arg1 ^ Inf
            if (arg1.isReal() && arg1.isPositive()) {
              return F.CInfinity;
            }
            // complex or negative numbers
            return F.CComplexInfinity;
          }
          if (arg2.isNegativeInfinity()) {
            // arg1 ^ (-Inf)
            return F.C0;
          }
          break;
        case -1:
          // Abs(arg1) < 1
          if (arg2.isInfinity()) {
            // arg1 ^ Inf
            return F.C0;
          }
          if (arg2.isNegativeInfinity()) {
            // arg1 ^ (-Inf)
            if (arg1.isReal() && arg1.isPositive()) {
              return F.CInfinity;
            }
            // complex or negative numbers
            return F.CComplexInfinity;
          }
          break;
      }
      return F.NIL;
    }

    /**
     * A machine real to an exact half-integer power is a power times a square root:
     * <code>x^(n+1/2) = x^n*Sqrt(x)</code> and <code>x^-(n+1/2) = (1/x^n)*(1/Sqrt(x))</code>, which
     * differs from <code>Math.pow()</code> in the last bit. The root of a negative base is
     * imaginary.
     *
     * @return {@link F#NIL} if <code>exponent</code> is no half-integer of a small size
     */
    public static @AllowNIL IExpr machineHalfPower(final Num base, final IFraction exponent) {
      if (!exponent.denominator().equals(F.C2)) {
        return F.NIL;
      }
      final int twice = exponent.numerator().toIntDefault();
      final double x = base.doubleValue();
      if (F.isNotPresent(twice) || Math.abs(twice) > 1024 || x == 0.0 || !Double.isFinite(x)) {
        return F.NIL;
      }
      final double magnitude = Math.abs(x);
      final double power = Math.pow(magnitude, (Math.abs(twice) - 1) / 2);
      final double root = Math.sqrt(magnitude);
      final double result = twice > 0 ? power * root : (1.0 / power) * (1.0 / root);
      if (!Double.isFinite(result) || MachineUnderflow.isBelowNormal(result)) {
        return F.NIL;
      }
      if (x > 0.0) {
        return F.num(result);
      }
      // (-x)^(p/2) = x^(p/2)*I^p for an odd p
      return F.complexNum(0.0, (twice & 3) == 1 ? result : -result);
    }

    /** 1 for the exponent 1/2, -1 for -1/2 - exact or as an inexact number - and 0 otherwise. */
    private static int halfExponent(IReal exponent) {
      if (exponent instanceof Num) {
        final double d = ((Num) exponent).doubleValue();
        return d == 0.5 ? 1 : d == -0.5 ? -1 : 0;
      }
      if (exponent instanceof ApfloatNum) {
        final Apfloat a = ((ApfloatNum) exponent).apfloatValue();
        final Apfloat half = new Apfloat("0.5");
        return a.compareTo(half) == 0 ? 1 : a.compareTo(half.negate()) == 0 ? -1 : 0;
      }
      return exponent.equals(F.C1D2) ? 1 : exponent.equals(F.CN1D2) ? -1 : 0;
    }

    // CPD-OFF numeric argument dispatch of separate evaluator hierarchies, kept apart for speed
    private static @AllowNIL IExpr e2NumericArg(IAST ast, final IExpr o0, final IExpr o1) {
      // try {
      IExpr result = F.NIL;
      if (o0.isInexactNumber() && !F.isExactZero(o0) && o1.isReal()) {
        // The square root of an inexact number, not Exp(Log(x)/2): Sqrt(-2.0) has no real part,
        // and N(4,30)^(1/2) is 2, not 1.999... The exponent 1/2 of Sqrt arrives as the inexact
        // number 0.5 here, so that (-15.0)^0.5 is the same root.
        final int half = halfExponent((IReal) o1);
        if (half > 0) {
          return o0.sqrt();
        }
        if (half < 0) {
          return o0.sqrt().inverse();
        }
      }
      if (o0 instanceof ApcomplexNum) {
        if (o1.isNumber()) {
          result = e2ApcomplexArg((ApcomplexNum) o0, ((INumber) o1).apcomplexNumValue());
        }
      } else if (o1 instanceof ApcomplexNum) {
        if (o0.isNumber()) {
          result = e2ApcomplexArg(((INumber) o0).apcomplexNumValue(), (ApcomplexNum) o1);
        }
      } else if (o0 instanceof ComplexNum) {
        if (o1.isNumber()) {
          result = e2DblComArg((ComplexNum) o0, ((INumber) o1).complexNumValue());
        }
      } else if (o1 instanceof ComplexNum) {
        if (o0.isNumber()) {
          result = e2DblComArg(((INumber) o0).complexNumValue(), (ComplexNum) o1);
        }
      }

      if (o0 instanceof ApfloatNum) {
        if (o1.isReal()) {
          result = e2ApfloatArg((ApfloatNum) o0, ((IReal) o1).apfloatNumValue());
          if (o1 instanceof Num) {
            // a machine operand makes a machine number, as in Plus and Times
            result = machineContagion(result, (ApfloatNum) o0);
          }
        }
      } else if (o1 instanceof ApfloatNum) {
        if (o0.isReal()) {
          result = e2ApfloatArg(((IReal) o0).apfloatNumValue(), (ApfloatNum) o1);
          if (o0 instanceof Num) {
            result = machineContagion(result, (ApfloatNum) o1);
          }
        }
      } else if (o0 instanceof Num) {
        if (o1.isReal()) {
          INum exponent = machineOrPromoted((IReal) o1);
          result = exponent instanceof ApfloatNum
              ? e2ApfloatArg(((Num) o0).apfloatNumValue(), (ApfloatNum) exponent)
              : e2DblArg((Num) o0, exponent, o1);
        }
      } else if (o1 instanceof Num) {
        if (o0.isReal()) {
          // an exact base beyond the double range is no Infinity: (10^800+1)^(-0.5)
          INum base = machineOrPromoted((IReal) o0);
          result = base instanceof ApfloatNum
              ? e2ApfloatArg((ApfloatNum) base, ((Num) o1).apfloatNumValue())
              : e2DblArg(base, (Num) o1);
        }
      }
      if (result.isPresent()) {
        return result;
      }
      return e2ObjArg(ast, o0, o1);
      // } catch (RuntimeException rex) {
      // // EvalEngine.get().printMessage(ast.topHead().toString() + ": " + rex.getMessage());
      // }
      //
      // return F.NIL;
    }
    // CPD-ON

    private static @AllowNIL IExpr e2ObjArg(IAST ast, final IExpr base, final IExpr exponent) {
      if (base.isAST(S.Surd, 3)) {
        return powerSurd(base, exponent);
      }
      if (exponent.isOverflow()) {
        // an approximate positive number other than 1, or E, raised to an exponent beyond the
        // range; an exact constant like Pi has no approximate value to grow
        if (base.isInexactNumber() && !base.isOne() && base.isPositiveResult() || base == S.E
            || (base.isPower() && base.base() == S.E && base.exponent().isPositiveResult())) {
          return F.Overflow();
        }
        if (!base.isInexactNumber() && base.isNumericFunction() && !base.isRational()
            && !(base.isPower() && base.base() == S.E) && base.isPositiveResult()) {
          return S.Indeterminate;
        }
        if (isPositiveRationalBase(base)) {
          // a huge positive exponent: above the range for a base above 1, below it otherwise
          return ((IRational) base).isGT(F.C1) ? F.Overflow() : F.Underflow();
        }
      } else if (exponent.isUnderflow()) {
        // an exponent too small to represent acts as 0. for an approximate positive base
        if (base.isInexactNumber() && base.isPositiveResult()) {
          return F.CD1;
        }
        if (isPositiveRationalBase(base)) {
          // the power differs from 1 by a magnitude below the range
          return F.Plus(F.C1, exponent);
        }
      }
      if (base.isReal() || exponent.isReal()) {
        IExpr temp = powerRealBaseOrRealExponent(base, exponent);
        if (temp.isPresent()) {
          return temp;
        }
      }
      if (base.isDirectedInfinity() && !exponent.isReal()) {
        // check negative/positive assumptions about exponent
        if (base.isInfinity()) {
          if (exponent.isNegativeResult()) {
            return F.C0;
          }
          if (exponent.isPositiveResult()) {
            return F.CInfinity;
          }
        }
        if (base.isNegativeInfinity() && exponent.isNegativeResult()) {
          return F.C0;
        }
      } else if (base.isE()) {
        IExpr temp = powerEBase(exponent);
        if (temp.isPresent()) {
          return temp;
        }
      } else {
        if (exponent.isPower()) {
          IAST logBase = F.Log(base);
          IAST pow = (IAST) ast.exponent();
          if (pow.base().equals(logBase) && pow.exponent().isInteger()) {
            // x ^ (Log(x) ^ intExponent) ==> E ^ (Log(x) ^ (intExponent+1))
            IInteger intExponent = (IInteger) pow.exponent();
            if (!intExponent.isZero()) {
              return F.Power(S.E, F.Power(logBase, intExponent.inc()));
            }
          }
        } else if (exponent.isTimes()) {
          IAST logBase = F.Log(base);
          IAST times = (IAST) ast.exponent();
          int index = times.indexOf(x -> x.isPowerInteger() && x.base().equals(logBase));
          if (index > 0) {
            // x ^ (rest_ * Log(x) ^ intExponent) ==> E ^ (rest * Log(x) ^ (intExponent+1))
            IAST pow = (IAST) times.get(index);
            IInteger intExponent = (IInteger) pow.exponent();
            if (!intExponent.isZero()) {
              IASTMutable copy = times.setAtCopy(index, F.Power(logBase, intExponent.inc()));
              return F.Power(S.E, copy);
            }
          }
        }
      }

      if (base.isAST()) {
        IExpr temp = powerASTBase((IAST) base, exponent);
        if (temp.isPresent()) {
          return temp;
        }
      } else if (exponent.isFraction() && base.isRational()) {
        IExpr temp =
            powerRationalBaseAndFractionExponent(ast, (IRational) base, (IFraction) exponent);
        if (temp.isPresent()) {
          return temp;
        }
      }
      return F.NIL;
    }

    /**
     * <code>DirectedInfinity(...) ^ exponent</code>
     *
     * @param directedInfinity
     * @param exponent
     * @return {@link F#NIL} if evaluation is not possible
     */
    private static @AllowNIL IExpr evalDirectedInfinityArg1(final IAST directedInfinity,
        final IExpr exponent) {
      if (exponent.isZero()) {
        return S.Indeterminate;
      }
      if (directedInfinity.isComplexInfinity()) {
        if (exponent.isReal()) {
          if (exponent.isNegative()) {
            return F.C0;
          }
          return F.CComplexInfinity;
        }
        return S.Indeterminate;
      }
      if (exponent.isOne()) {
        return directedInfinity;
      }
      if (exponent.isMinusOne()) {
        return F.C0;
      }
      if (exponent.isRational() && directedInfinity.isAST1()
          && directedInfinity.arg1().isNumericFunction(false)) {
        // (z*Infinity)^r for a rational r: zero for r<0, and for r>0 the infinity in the direction
        // of z^r, because Arg(z*t) is Arg(z) for every t>0
        if (exponent.isNegative()) {
          return F.C0;
        }
        return F.DirectedInfinity(F.Power(directedInfinity.arg1(), exponent));
      }
      return F.NIL;
    }

    /**
     * <code>base ^ DirectedInfinity(...)</code>
     *
     * @param base
     * @param directedInfinity
     * @return {@link F#NIL} if evaluation is not possible
     */
    private static @AllowNIL IExpr evalDirectedInfinityArg2(final IExpr base, final IAST directedInfinity,
        EvalEngine engine) {
      if (directedInfinity.isComplexInfinity()) {
        return S.Indeterminate;
      }

      if (base.isOne() || base.isMinusOne() || base.isImaginaryUnit()
          || base.isNegativeImaginaryUnit()) {
        return S.Indeterminate;
      }
      if (base.isZero()) {
        if (directedInfinity.isInfinity()) {
          // 0 ^ Inf
          return F.C0;
        }
        if (directedInfinity.isNegativeInfinity()) {
          // 0 ^ (-Inf)
          return F.CComplexInfinity;
        }
        return S.Indeterminate;
      }
      if (base.isInfinity()) {
        if (directedInfinity.isInfinity()) {
          // Inf ^ Inf
          return F.CComplexInfinity;
        }
        if (directedInfinity.isNegativeInfinity()) {
          // Inf ^ (-Inf)
          return F.C0;
        }
        return S.Indeterminate;
      }
      if (base.isNegativeInfinity()) {
        if (directedInfinity.isInfinity()) {
          // (-Inf) ^ Inf
          return F.CComplexInfinity;
        }
        if (directedInfinity.isNegativeInfinity()) {
          // (-Inf) ^ (-Inf)
          return F.C0;
        }
        return S.Indeterminate;
      }
      if (base.isComplexInfinity()) {
        if (directedInfinity.isInfinity()) {
          // ComplexInfinity ^ Inf
          return F.CComplexInfinity;
        }
        if (directedInfinity.isNegativeInfinity()) {
          // ComplexInfinity ^ (-Inf)
          return F.C0;
        }
        return S.Indeterminate;
      }
      if (base.isDirectedInfinity()) {
        if (directedInfinity.isInfinity()) {
          return F.CComplexInfinity;
        }
        if (directedInfinity.isNegativeInfinity()) {
          return F.C0;
        }
        return S.Indeterminate;
      }

      if (base.isNumber()) {
        IExpr temp = e2NumberDirectedInfinity((INumber) base, directedInfinity);
        if (temp.isPresent()) {
          return temp;
        }
      } else {
        IExpr a1 = exactBaseRepresentative(base, engine);
        if (a1 == null) {
          // the base lies too close to -1, 0 or 1 to tell on which side
          return F.NIL;
        }
        if (a1.isOne() || a1.isMinusOne()) {
          // a hidden 1 or -1, like 1^Infinity
          return S.Indeterminate;
        }
        if (a1.isNIL()) {
          a1 = engine.evalN(base);
        }
        if (a1.isNumber()) {
          IExpr temp = e2NumberDirectedInfinity((INumber) a1, directedInfinity);
          if (temp.isPresent()) {
            return temp;
          }
        }
        if (isSymbolicPowerOperand(base)) {
          // the magnitude of the base is unknown: x^Infinity
          return indeterminatePower(base, directedInfinity, engine);
        }
      }
      return F.NIL;
    }

    /**
     * <code>true</code> if <code>expr</code> is no numeric value and contains no interval or series,
     * so that neither a sign nor a magnitude can be known.
     */
    private static boolean isSymbolicPowerOperand(IExpr expr) {
      return !expr.isNumericFunction(true) && expr.isFree(
          x -> x.isInterval() || x.isIntervalData() || x.isDirectedInfinity() || x.isIndeterminate()
              || x instanceof ASTSeriesData,
          true);
    }

    /** Print <code>Infinity::indet</code> for <code>base^exponent</code>. */
    private static IExpr indeterminatePower(IExpr base, IExpr exponent, EvalEngine engine) {
      // Indeterminate expression `1` encountered.
      Errors.printMessage(S.Infinity, "indet", F.List(F.Power(base, exponent)), engine);
      return S.Indeterminate;
    }

    /**
     * A number which lies on the same side of <code>-1, 0, 1</code> as the exact real numeric
     * expression <code>base</code>, or is equal to it there: whether <code>base^Infinity</code> is
     * <code>0</code>, <code>Infinity</code> or <code>Indeterminate</code> depends only on that.
     * The sides are decided with the precision they need, and exactly for a hidden algebraic
     * <code>1</code> like <code>1+Sqrt(5+2*Sqrt(6))-Sqrt(2)-Sqrt(3)</code>, whose machine value may
     * be a rounding error above or below <code>1</code>.
     *
     * @return the number, {@link F#NIL} for a base which is no exact real expression, or
     *         <code>null</code> if a side couldn't be told
     */
    @AllowNIL
    private static IExpr exactBaseRepresentative(IExpr base, EvalEngine engine) {
      if (!base.isNumericFunction(true) || !base.isFree(x -> x.isInexactNumber(), false)) {
        return F.NIL;
      }
      final int[] signs = new int[3];
      final IExpr[] points = {F.CN1, F.C0, F.C1};
      for (int i = 0; i < 3; i++) {
        int sign = CompareUtil.numericSignOrExactZero(engine.evaluate(F.Subtract(base, points[i])),
            engine);
        if (sign == CompareUtil.NOT_COMPARABLE) {
          return F.NIL;
        }
        if (sign == CompareUtil.UNCERTAIN) {
          return null;
        }
        if (sign == 0) {
          return points[i];
        }
        signs[i] = sign;
      }
      if (signs[2] > 0) {
        return F.C2;
      }
      if (signs[0] < 0) {
        return F.CN2;
      }
      return signs[1] > 0 ? F.C1D2 : F.CN1D2;
    }

    private static @AllowNIL IExpr fractionFraction(IFraction base, IFraction exponent) {
      IInteger baseNumerator = base.numerator();
      if (baseNumerator.isZero()) {
        return F.C0;
      }

      if (exponent.numerator().isZero()) {
        return F.C1;
      }

      IInteger baseDenominator = base.denominator();
      if (baseNumerator.isOne() && !baseDenominator.isOne()) {
        return F.Power(baseDenominator, exponent.negate());
      }

      // if (exponent.equals(F.C1D2)) {
      // if (base.isNegative()) {
      // done in e2ObjArg
      // return F.Times(F.CI, F.Power(base.negate(), exponent));
      // }
      // }

      if (exponent.equals(F.CN1D2)) {
        if (base.isNegative()) {
          return F.Times(F.CNI, F.Power(base.negate().inverse(), exponent.negate()));
        }
      }

      IInteger exponentDenominator = exponent.denominator();
      if (exponent.isNegative() && !baseDenominator.isOne()) {
        return F.Power(base.inverse(), exponent.negate());
      }
      if (exponentDenominator.isOne()) {
        return fractionInteger(base, exponent.numerator());
      }

      IExpr temp = rationalPower(baseNumerator, baseDenominator, exponent);
      if (temp.isPresent()) {
        return temp;
      }

      return F.NIL;
    }

    private static IExpr fractionInteger(IFraction base, IInteger exponent) {
      if (base.numerator().isZero()) {
        return F.C0;
      }

      if (exponent.isZero()) {
        return F.C1;
      }
      // exponent is integer
      IInteger exp = exponent.numerator();
      if (isBeyondAnyBitLength(
          Math.max(base.toBigNumerator().bitLength(), base.toBigDenominator().bitLength()), exp)) {
        // the powers of numerator and denominator are taken one by one: the larger one overflows,
        // and only a numerator 1 or -1 to a positive power leaves a tiny quotient
        return exactPowerOutOfRange(exp.isNegative() || !base.numerator().abs().isOne());
      }
      // the squarings of a huge power can't be interrupted: refuse it before they start
      BigIntegerLimitExceeded.checkPower(
          Math.max(base.toBigNumerator().bitLength(), base.toBigDenominator().bitLength()),
          exp.toLongDefault(Long.MAX_VALUE));
      final int expInt = exp.toIntDefault();
      if (F.isPresent(expInt)) {
        return base.powerRational(expInt);
      }
      if (exp.isNegative()) {
        IInteger negExponent = exp.negate();
        return F.Rational(base.denominator().power(negExponent),
            base.numerator().power(negExponent));
      }
      return F.Rational(base.numerator().power(exp), base.denominator().power(exp));
    }

    private static @AllowNIL IExpr integerInteger(final IInteger base, final IInteger exponent)
        throws ArithmeticException {
      if (base.isOne()) {
        // also for an exponent beyond the range of a long
        return F.C1;
      }
      if (base.isMinusOne()) {
        return (exponent.isEven()) ? F.C1 : F.CN1;
      }
      if (base.isZero()) {
        // all other cases see e2ObjArg
        return F.NIL;
      }
      if (isBeyondAnyBitLength(base.bitLength(), exponent)) {
        return exactPowerOutOfRange(exponent.isPositive());
      }
      // may throw ArithmeticException
      long n = exponent.toLong();
      BigIntegerLimitExceeded.checkPower(base.bitLength(), n);
      return base.power(n);
    }

    /**
     * Is the bit length of <code>b^n</code>, for a base of <code>bits</code> bits, beyond the range
     * of a <code>long</code>? No memory holds such a number.
     */
    private static boolean isBeyondAnyBitLength(long bits, IInteger n) {
      return bits > 1L && n.toBigNumerator().abs().multiply(java.math.BigInteger.valueOf(bits - 1L))
          .bitLength() >= Long.SIZE - 1;
    }

    /**
     * An exact power whose bit length is beyond any number: the power of the base overflows
     * (<code>General::ovfl</code>), and its reciprocal is <code>Underflow()</code>.
     *
     * @param huge <code>true</code> for <code>Overflow()</code>, <code>false</code> for the
     *        reciprocal of an overflow
     */
    private static IExpr exactPowerOutOfRange(boolean huge) {
      // Overflow occurred in computation.
      Errors.printMessage(S.General, "ovfl", F.List(), EvalEngine.get());
      return huge ? F.Overflow() : F.Underflow();
    }

    /**
     * The product of <code>Underflow()</code> and an inexact number: the zero of the number's
     * precision, <code>0.0</code> for a machine number.
     */
    private static IExpr underflowTimes(INumber factor) {
      if (factor.isDoubleNumber()) {
        return F.CD0;
      }
      return factor.subtract(factor);
    }

    /**
     * <code>Overflow()</code> with the message <code>General::ovfl</code> for a huge power,
     * <code>Underflow()</code> with <code>General::unfl</code> for a tiny one.
     */
    private static IExpr outOfRange(boolean huge) {
      if (huge) {
        // Overflow occurred in computation.
        Errors.printMessage(S.General, "ovfl", F.List(), EvalEngine.get());
        return F.Overflow();
      }
      // Underflow occurred in computation.
      Errors.printMessage(S.General, "unfl", F.List(), EvalEngine.get());
      return F.Underflow();
    }

    /**
     * This method handles the power operation for an {@link IAST} base and an arbitrary exponent.
     *
     * @param base the base of the power operation, which should be an AST
     * @param exponent the exponent of the power operation
     * @return the result of the power operation if it can be computed, otherwise returns
     *         {@link F#NIL}
     */
    /**
     * A symbolic expression which the current assumptions make positive. Numeric constants like
     * <code>Pi</code> are excluded, so that <code>Sqrt(2*Pi)</code> keeps its form.
     */
    private static boolean isAssumedPositiveSymbolic(IExpr x) {
      return EvalEngine.get().getAssumptions() != null && !x.isNumericFunction(true)
          && (x.isPositiveResult() || AbstractAssumptions.assumePositive(x));
    }

    /** Like {@link #isAssumedPositiveSymbolic(IExpr)}, but the expression may be 0. */
    private static boolean isAssumedNonNegativeSymbolic(IExpr x) {
      return EvalEngine.get().getAssumptions() != null && !x.isNumericFunction(true)
          && (x.isNonNegativeResult() || AbstractAssumptions.assumeNonNegative(x));
    }

    /**
     * A symbol which the assumptions make positive, or a real power of a base which they make
     * nonnegative: <code>(a*b^m)^c == a^c*(b^m)^c</code> holds at <code>b == 0</code> too, where
     * both sides are 0 or both are singular.
     */
    private static boolean isAssumedPositiveFactor(IExpr x) {
      return x.isPower() ? x.exponent().isRealResult() && isAssumedNonNegativeSymbolic(x.base())
          : x.isVariable() && isAssumedPositiveSymbolic(x);
    }

    private static @AllowNIL IExpr powerASTBase(final IAST base, final IExpr exponent) {
      if (base.isTimes()) {
        final IAST baseTimes = base;
        if (exponent.isInteger() || exponent.isMinusOne()) {
          return baseTimes.mapThread(F.Power(F.Slot1, exponent), 1);
        }
        IAST[] assumedPositive = baseTimes.filter(x -> isAssumedPositiveFactor(x));
        if (assumedPositive[0].argSize() > 0
            && ((exponent.isReal() && assumedPositive[0].exists(x -> x.isPower()))
                || (assumedPositive[1].exists(x -> !x.isRational() || !x.isPositive())
                    // a positive rest is joined with the positive factors by Times() again:
                    // Sqrt(-x*y) with x<0 and y>0 isn't split into Sqrt(y)*Sqrt(-x)
                    && !EvalEngine.get().evaluate(assumedPositive[1].oneIdentity1())
                        .isNonNegativeResult()))) {
          // (a^m * u)^c => (a^m)^c * u^c /; a > 0, for every u and c, e.g.
          // Refine(Sqrt(x^2*y^2), x>0 && y>0) is x*y. A product of positive factors stays as it
          // is otherwise: Times() would join Sqrt(a)*Sqrt(b) again, and (b/a)^c is the short form.
          IASTAppendable result = F.TimesAlloc(baseTimes.argSize());
          assumedPositive[0].forEach(x -> result.append(F.Power(x, exponent)));
          if (assumedPositive[1].argSize() > 0) {
            result.append(F.Power(assumedPositive[1].oneIdentity1(), exponent));
          }
          return result;
        }
        if (exponent.isFraction()) {
          IExpr temp = ConstantRadicals.power(baseTimes, (IFraction) exponent);
          if (temp.isPresent()) {
            return temp;
          }
          // (a * b * c)^n => a^n * b^n * c^n => result * (rest ^ exponent)
          temp = powerTimesFraction(baseTimes, (IFraction) exponent);
          if (temp.isPresent()) {
            return temp;
          }
        }

        IExpr temp = powerTimesN(baseTimes, exponent);
        if (temp.isPresent()) {
          return temp;
        }

        // following rule produces "iteration limit exceeded"
        // if (baseTimes.first().isMinusOne() && exponent.isReal() &&
        // baseTimes.isNegativeResult())
        // { ((-1) * rest) ^ (exponent) ;rest is real result
        // return F.Times(F.Power(baseTimes.first(), exponent),
        // F.Power(baseTimes.rest().oneIdentity1(), exponent));
        // }
      } else if (base.isPower()) {
        // (a ^ b ) ^ c
        if (exponent.isInteger() || (base.exponent().isReal() && exponent.isReal())) {
          IExpr baseBase = base.base();
          IExpr baseExponent = base.exponent();
          IExpr temp = baseExponent.times(exponent);
          if (temp.isInteger()) {
            final IInteger n = (IInteger) temp;
            // (a^b)^c => a^(b*c) where b*c is an integer n
            if (baseExponent.isNumEqualInteger(C2) && n.isOne()) {
              // Sqrt(x)^2 ==> x
              if (baseBase.isRePositiveResult()) {
                return baseBase;
              }
              if (baseBase.isReNegativeResult()) {
                return F.Negate(baseBase);
              }
            }
            if (baseBase.isNonNegativeResult()) {
              return F.Power(baseBase, n);
            }
            if (baseBase.isRealResult() && base.exponent().isEvenResult()) {
              return F.Power(F.Abs(baseBase), n);
            }
          }
        }
        if (exponent.isInteger()) {
          // (a ^ b )^n => a ^ (b * n)
          if (base.exponent().isNumber()) {
            return F.Power(base.base(), exponent.times(base.exponent()));
          }
          return F.Power(base.base(), F.Times(exponent, base.exponent()));
        }
        final IExpr baseExponent = base.exponent();
        if (!baseExponent.isNumericFunction(true)
            && AbstractAssumptions.assumeAbsLessThanOne(baseExponent)) {
          // (a^b)^c => a^(b*c) /; -1 < b < 1
          return F.Power(base.base(), F.Times(baseExponent, exponent));
        }
        if (isAssumedNonNegativeSymbolic(base.base()) && baseExponent.isRealResult()) {
          // (a^b)^c => a^(b*c) /; a >= 0 && b real, e.g. Refine((x^2)^r, x>0) is x^(2*r)
          return F.Power(base.base(), F.Times(baseExponent, exponent));
        }
        IExpr baseBase = base.base();
        if (baseBase.isNumericFunction(true) && baseExponent.isNumericFunction(true)
            && !baseBase.isInexactNumber() && !baseExponent.isInexactNumber()
            && baseBase.isPositiveResult() && baseExponent.isRealResult()) {
          // (a^b)^c => a^(b*c) for exact constants a > 0 and b real, e.g. (Pi^2)^x is Pi^(2*x)
          return F.Power(baseBase, F.Times(baseExponent, exponent));
        }
        if (baseBase.isNumericFunction(true) && !baseBase.isInexactNumber()
            && baseBase.isPositiveResult() && EvalEngine.get().getAssumptions() != null
            && baseExponent.isRealResult()) {
          // (a^b)^c => a^(b*c) for an exact constant a > 0 and an assumed real b, e.g.
          // Refine(Sqrt(E^x), x>0) is E^(x/2)
          return F.Power(baseBase, F.Times(baseExponent, exponent));
        }
      } else if (base.isAbs() && base.isAST1()) {
        // Abs(u)^n => u^n for a real valued u and an even integer n
        IExpr u = base.first();
        if (exponent.isEvenResult() && u.isRealResult()) {
          return F.Power(u, exponent);
        }
      }
      if (base.isOverflow() || base.isUnderflow()) {
        // a power of a number beyond the range is beyond it as well: at the same end for a
        // positive exponent, at the other one for a negative exponent
        if (exponent.isPositiveResult()) {
          return base;
        }
        if (exponent.isNegativeResult()) {
          return base.isOverflow() ? F.Underflow() : F.Overflow();
        }
      }
      return F.NIL;
    }

    /**
     * Simplify <code>E^(exponent)</code> to a more simple form.
     *
     * @param plus
     * @return
     */
    private static @AllowNIL IExpr powerEBase(final IExpr exponent) {
      // E^exponent_
      if (exponent instanceof ApcomplexNum) {
        // one complex exponential: as Exp(exponent*Log(E)) the rounding of Log(E) was multiplied
        // by the size of a large imaginary part
        try {
          final IExpr unknownPhase = ((ApcomplexNum) exponent)
              .unknownPhaseResult(ApfloatSignificance.Function.EXP);
          if (unknownPhase.isPresent()) {
            return unknownPhase;
          }
          final ApcomplexNum result = ((ApcomplexNum) exponent).exp();
          if (result.isZero() && result.apcomplexValue().precision() == Apfloat.INFINITE) {
            return outOfRange(false);
          }
          return result;
        } catch (OverflowException oex) {
          // beyond the range of the exponent of an arbitrary precision number
          return outOfRange(true);
        }
      }
      IExpr logArgument = logArgument(exponent);
      if (logArgument.isPresent()) {
        // E^Log(x_) := x
        return logArgument;
      }
      if (exponent.isDirectedInfinity()) {
        if (exponent.isDirectedInfinity(F.CI)) {
          return S.Indeterminate;
        }
        if (exponent.isDirectedInfinity(F.CNI)) {
          return S.Indeterminate;
        }
        if (exponent.isComplexInfinity()) {
          return S.Indeterminate;
        }
      }
      if (exponent.isPlusTimesPower()) {
        IExpr expandedFunction = F.evalExpand(exponent);
        if (expandedFunction.isPlus()) {
          return powerEPlus((IAST) expandedFunction);
        }
        if (expandedFunction.isTimes()) {
          IAST times = (IAST) expandedFunction;

          int index = times.indexOf(x -> logArgument(x).isPresent());
          if (index > 0) {
            // E^(rest_*Log(x_)):=x^rest /; FreeQ(rest,x)
            IExpr logArg1 = logArgument(times.get(index));
            IAST rest = times.removeAtCopy(index);
            if (logArg1.isNumber() || rest.isFree(logArg1)) {
              return F.Power(logArg1, rest);
            }
          }
          IExpr i = Times.of(times, F.CNI, F.Power(S.Pi, F.CN1));
          if (!i.isNumber() && i.isIntegerResult()) {
            // E^(I*Pi*n) == (-1)^n for an integer n, and 1 for an even one: E^(2*I*Pi*k) == 1
            return Times.of(F.C1D2, i).isIntegerResult() ? F.C1 : F.Power(F.CN1, i);
          }
          if (i.isRational()) {
            IRational rat = (IRational) i;
            if (rat.isGT(F.C1) || rat.isLE(F.CN1)) {
              IInteger t = rat.trunc();
              t = t.add(t.irem(F.C2));
              // exp(I*(i - t)*Pi)
              return S.Exp.of(F.Times(F.CI, S.Pi, F.Subtract(i, t)));
            } else {
              IRational t1 = rat.multiply(F.C6).normalize();
              IRational t2 = rat.multiply(F.C4).normalize();
              if (t1.isInteger() || t2.isInteger()) {
                // Cos(- I*times) + I*Sin(- I*times)
                IExpr v1 = F.CNI.times(times);
                return S.Plus.of(F.Cos(v1), F.Times(F.CI, F.Sin(v1)));
              }
            }
          }
        }
      }
      return F.NIL;
    }

    /**
     * The argument <code>x</code> of a logarithm <code>Log(x)</code>, where
     * <code>ArcCsch(2)</code> is the evaluated form of <code>Log(GoldenRatio)</code>.
     *
     * @return {@link F#NIL} if <code>expr</code> is no logarithm
     */
    private static @AllowNIL IExpr logArgument(IExpr expr) {
      if (expr.isLog()) {
        return expr.first();
      }
      if (expr.isAST(S.ArcCsch, 2) && expr.first().isInteger() && expr.first().equals(F.C2)) {
        return S.GoldenRatio;
      }
      return F.NIL;
    }

    /**
     * Simplify <code>E^(y+Log(x))</code> to <code>x*E^(y)</code>
     *
     * @param plus
     * @return
     */
    private static IAST powerEPlus(IAST plus) {
      IASTAppendable multiplicationFactors = F.NIL;
      IASTAppendable plusClone = F.NIL;
      for (int i = plus.argSize(); i > 0; i--) {
        final IExpr arg = plus.get(i);
        if (arg.isLog()) {
          if (multiplicationFactors.isNIL()) {
            multiplicationFactors = F.TimesAlloc(8);
            plusClone = plus.copyAppendable();
          }
          multiplicationFactors.append(arg.first());
          plusClone.remove(i);
        } else if (arg.isTimes() && arg.size() == 3 && arg.second().isLog()
            && arg.first().isReal()) {
          IAST times = (IAST) arg;
          IExpr logArgument = times.arg2().first();
          if (multiplicationFactors.isNIL()) {
            multiplicationFactors = F.TimesAlloc(8);
            plusClone = plus.copyAppendable();
          }
          // logArgument ^ times.arg1()
          multiplicationFactors.append(F.Power(logArgument, times.arg1()));
          plusClone.remove(i);
        } else if (arg.isTimes() && !arg.isFree(S.Pi, false)) {
          IExpr k = S.Times.of(arg, F.CNI, F.Power(S.Pi, F.CN1));
          if (!k.isNumber() && k.isIntegerResult()) {
            // E^(y + I*Pi*k) == (-1)^k*E^y for an integer k, and E^y for an even one
            if (multiplicationFactors.isNIL()) {
              multiplicationFactors = F.TimesAlloc(8);
              plusClone = plus.copyAppendable();
            }
            if (!S.Times.of(F.C1D2, k).isIntegerResult()) {
              multiplicationFactors.append(F.Power(F.CN1, k));
            }
            plusClone.remove(i);
          }
        }
      }
      if (multiplicationFactors.isPresent()) {
        multiplicationFactors.append(F.Exp(plusClone));
        return multiplicationFactors;
      }
      return F.NIL;
    }

    /**
     * <code>Power(a,b,c,d)</code> ==> <code>Power(a, Power(b, Power(c, d)))</code>, evaluated one
     * binary power at a time from the innermost one outwards. The loop keeps a long tower like
     * <code>Power(2,1,1,...,1)</code> off the recursion depth of a nested expression.
     *
     * @param ast a <code>Power</code> function with more than 2 arguments
     * @param engine the evaluation engine
     */
    private static IExpr powerFoldRight(final IAST ast, EvalEngine engine) {
      IExpr result = ast.last();
      for (int i = ast.argSize() - 1; i >= 1; i--) {
        result = engine.evaluate(F.Power(ast.get(i), result));
      }
      return result;
    }

    /**
     * Test if <code>
     * (powerAST.base() ^ powerAST.exponent()) ^ exponent ==> powerAST.base() ^ (powerAST.exponent() * exponent)
     * </code> should be performed.
     *
     * @param powerAST
     * @param exponent
     * @return <code>true</code> if the operation can be performed; <code>false</code> otherwise.
     */
    private static boolean powerPowerRealExponent(final IAST powerAST, IReal exponent) {
      final IExpr baseArg1 = powerAST.base();
      final IExpr exponentArg1 = powerAST.exponent();
      if (exponentArg1.isReal() && baseArg1.isNonNegativeResult()) {
        return true;
      }
      if (exponent.isRational() && exponentArg1.isFraction()) {
        // (x^a)^c == x^(a*c) for every x only for an integer c, or for -1 < a < 1, where the
        // argument of x^a is a times the argument of x: (z^(3/2))^(1/3) isn't Sqrt(z) for z < 0
        final IFraction a = (IFraction) exponentArg1;
        return exponent.isInteger() || (a.isGT(F.CN1) && a.isLT(F.C1));
      }
      if (exponent.isNumIntValue() && exponent.isPositive()) {
        if (exponentArg1.isNumIntValue() && exponentArg1.isPositive()) {
          return true;
        }
      }
      return false;
    }

    /**
     * Handles the symbolic power evaluation for a rational base and a fractional exponent.
     *
     * @param ast the abstract syntax tree representing the power operation
     * @param base the base of the power operation, which should be a rational number
     * @param exponent the exponent of the power operation, which should be a fractional number
     * @return the result of the symbolic power evaluation if it can be evaluated, otherwise returns
     *         {@link F#NIL}
     */
    private static @AllowNIL IExpr powerRationalBaseAndFractionExponent(IAST ast, final IRational base,
        final IFraction exponent) {
      if (exponent.isGT(F.C1)) {
        // exponent > 1
        IInteger expNumerator = exponent.numerator();
        IInteger expDenominator = exponent.denominator();
        IInteger expDiv = expNumerator.div(expDenominator);
        IInteger expMod = expNumerator.mod(expDenominator);
        return F.Times(base.power(expDiv), base.power(F.QQ(expMod, expDenominator)));
      } else if (exponent.isLT(F.CN1)) {
        // exponent < -1
        IInteger expNumerator = exponent.numerator().negate();
        IInteger expDenominator = exponent.denominator();
        IInteger expDiv = expNumerator.div(expDenominator);
        IInteger expMod = expNumerator.mod(expDenominator);
        return F.Times(F.Power(base.power(expDiv), F.CN1),
            F.Power(base.power(F.QQ(expMod, expDenominator)), F.CN1));
      } else if (base.isNegative() && exponent.isNegative()) {
        return F.Times(F.CN1, F.Power(-1, F.C1.add(exponent)), F.Power(base.negate(), exponent));
      }
      if (base.isRational() && !ast.isAllExpanded()) {
        // try factorizing base
        IRational num = (base);
        IInteger expNumerator = exponent.numerator();
        IInteger expDenominator = exponent.denominator();
        int denominator = expDenominator.toIntDefault();
        if (denominator > 1) {
          int numerator = 1;
          if (!expNumerator.isOne()) {
            numerator = expNumerator.toIntDefault();
          }
          if (numerator > 0) {
            IAST temp = num.factorSmallPrimes(numerator, denominator);
            if (temp.isPresent()) {
              return temp.oneIdentity1();
            }
          } else if (numerator < 0 && numerator != Integer.MIN_VALUE && num.isPositive()) {
            // -1 < exponent < 0: 1 / (num ^ (-exponent))
            IAST temp = num.factorSmallPrimes(-numerator, denominator);
            if (temp.isPresent()) {
              return F.Power(temp.oneIdentity1(), F.CN1);
            }
          }
        }
        if (ast.isPresent()) {
          ast.addFlag(Flag.IS_ALL_EXPANDED);
        }
      }
      return F.NIL;
    }

    /**
     * This method handles the power operation for real base or real exponent.
     *
     * @param base the base of the power operation
     * @param exponent the exponent of the power operation
     * @return the result of the power operation if it can be computed, otherwise returns
     *         {@link F#NIL}
     * 
     */
    private static @AllowNIL IExpr powerRealBaseOrRealExponent(final IExpr base, final IExpr exponent) {
      if (exponent.isReal()) {
        IReal realExponent = (IReal) exponent;
        if (base.isPower()) {
          if (powerPowerRealExponent((IAST) base, realExponent)) {
            return Power(base.base(), base.exponent().times(realExponent));
          }
        }

        if (base.isInfinity()) {
          if (realExponent.isNegative()) {
            return F.C0;
          } else {
            return F.CInfinity;
          }
        } else if (base.isNegativeInfinity()) {
          if (realExponent.isNegative()) {
            return F.C0;
          }
          if (realExponent.isInteger()) {
            IInteger ii = (IInteger) realExponent;
            if (ii.isOdd()) {
              return F.CNInfinity;
            } else {
              return F.CInfinity;
            }
          } else if (realExponent.isFraction()) {
            return F.DirectedInfinity(F.Power(-1, realExponent));
          } else {
            int exp = realExponent.toIntDefault();
            if (F.isPresent(exp)) {
              if ((exp & 0x1) == 0x1) {
                return F.CNInfinity;
              } else {
                return F.CInfinity;
              }
            }
          }
        }
        if (exponent.isMinusOne() || exponent.isInteger()) {
          if (base.isNumber()) {
            if (exponent.isMinusOne()) {
              return ((INumber) base).inverse();
            }
            try {
              long n = ((IInteger) exponent).toLong();
              return base.power(n);
            } catch (ArithmeticException ae) {

            }
          } else {
            IExpr o1negExpr = F.NIL;
            if (exponent.isInteger() && ((IInteger) exponent).isEven()) {
              o1negExpr = AbstractFunctionEvaluator.getPowerNegativeExpression(base, true);
            } else {
              o1negExpr = AbstractFunctionEvaluator.getPowerNegativeExpression(base, false);
            }
            if (o1negExpr.isPresent()) {
              if (exponent.isMinusOne()) {
                return Times(CN1, Power(o1negExpr, CN1));
              } else {
                IInteger ii = (IInteger) exponent;
                if (ii.isEven()) {
                  return Power(o1negExpr, exponent);
                }
              }
            }
            if (exponent.isMinusOne() && base.isTimes()) {
              IExpr temp = powerTimesInverse((IAST) base, (IReal) exponent);
              if (temp.isPresent()) {
                return temp;
              }
            }
          }
        }
      } else {
        if (base.isRational() && exponent.isTimes() && exponent.first().isFraction()) {
          IExpr split = powerRationalBaseRootExponent((IRational) base, (IAST) exponent);
          if (split.isPresent()) {
            return split;
          }
        }
        if (base.isFraction() && base.isPositive() && ((IFraction) base).isLT(F.C1)) {
          IExpr o1negExpr = AbstractFunctionEvaluator.getPowerNegativeExpression(exponent, true);
          if (o1negExpr.isPresent()) {
            return F.Power(base.inverse(), o1negExpr);
          }
        }
      }

      if (exponent.isNumEqualRational(F.C1D2) && base.isNonPositiveResult()) {
        if (base.isNonNegativeResult()) {
          // both signs: the assumptions make the base 0
          return F.C0;
        }
        // extract I for sqrt; Sqrt(z) == I*Sqrt(-z) holds at z == 0 too
        return F.Times(F.CI, F.Power(F.Negate(base), exponent));
      } else if (exponent.isNumEqualRational(F.CN1D2) && base.isNegativeResult()) {
        // extract I for sqrt
        return F.Times(F.CNI, F.Power(F.Negate(base), exponent));
      }
      return F.NIL;
    }

    /**
     * <code>b^(n/q*s)</code> for a rational <code>b</code> with a <code>q</code>-th power in its
     * numerator or denominator: <code>b = c^q*d</code> gives <code>c^(n*s)*d^(n/q*s)</code>,
     * <code>18^(d/2)</code> is <code>2^(d/2)*3^d</code>, and <code>(-1)^(x/2)</code> is
     * <code>I^x</code>.
     *
     * @param exponent a product whose first factor is a fraction <code>n/q</code>
     * @return {@link F#NIL} if there is no such power
     */
    private static @AllowNIL IExpr powerRationalBaseRootExponent(IRational base, IAST exponent) {
      IFraction fraction = (IFraction) exponent.first();
      IInteger q = fraction.denominator();
      IExpr rest = exponent.rest().oneIdentity1();
      if (base.isMinusOne()) {
        // (-1)^(n/2*s) is I^(n*s)
        return q.equals(F.C2) ? F.Power(F.CI, F.Times(fraction.numerator(), rest)) : F.NIL;
      }
      int root = q.toIntDefault();
      if (root < 2 || root > 64 || base.isZero()) {
        return F.NIL;
      }
      IInteger[] numeratorSplit = base.numerator().abs().nthRootSplit(root);
      IInteger[] denominatorSplit = base.denominator().nthRootSplit(root);
      if (numeratorSplit[0].isOne() && denominatorSplit[0].isOne()) {
        return F.NIL;
      }
      IExpr rootPart = F.Power(F.QQ(numeratorSplit[0], denominatorSplit[0]),
          F.Times(fraction.numerator(), rest));
      IExpr remainder = F.Power(F.QQ(numeratorSplit[1], denominatorSplit[1]), exponent);
      if (base.isNegative()) {
        // (-8)^(x/3) is (-1)^(x/3)*2^x
        return F.Times(F.Power(F.CN1, exponent), rootPart, remainder);
      }
      return F.Times(rootPart, remainder);
    }

    public static @AllowNIL IExpr powerSurd(final IExpr surdAST, final IExpr exponent) {
      IExpr surdArg1 = surdAST.first();
      IExpr surdArg2 = surdAST.second();
      if (surdArg2.isInteger() && exponent.isInteger()) {
        IInteger surdExponent = (IInteger) surdArg2;
        IInteger powExponent = (IInteger) exponent;
        boolean negativeExponent = false;
        if (surdExponent.isPositive() && surdExponent.isOdd()) {
          if (powExponent.isNegative()) {
            powExponent = powExponent.negate();
            negativeExponent = true;
          }
          if (!powExponent.isLT(surdExponent)) {
            IInteger iquo = powExponent.iquo(surdExponent);
            IInteger irem = powExponent.irem(surdExponent);
            if (negativeExponent) {
              return F.Times(F.Power(surdArg1, iquo.negate()), F.Power(surdAST, irem.negate()));
            }
            return F.Times(F.Power(surdArg1, iquo), F.Power(surdAST, irem));
          }
        }
      }
      return F.NIL;
    }

    /**
     * Evaluate expressions <code>Times(...) ^ (fractional-number)</code>
     * 
     * @param baseTimes
     * @param exponent
     * @return
     */
    private static @AllowNIL IExpr powerTimesFraction(IAST baseTimes, final IFraction exponent) {
      IAST positive = signIntoNegativeSum(baseTimes);
      if (positive.isPresent()) {
        return F.Power(positive.oneIdentity1(), exponent);
      }
      IASTAppendable result = F.TimesAlloc(baseTimes.argSize());
      IASTAppendable rest = F.TimesAlloc(baseTimes.argSize());
      boolean evaled = false;
      EvalEngine engine = EvalEngine.get();
      HashMap<IFraction, IASTAppendable> exponent2Times = null;
      // A factor whose own Arg() is nonzero (-1, +-I, a negative rational) is left in `rest` and
      // raised as a whole below. A second such factor must then not be split off on its own: both
      // splits contribute a phase and the two phases add up to a wrong one. E.g.
      // Sqrt(-5*(2-Sqrt(5)))
      // is Sqrt(5)*Sqrt(-1*(2-Sqrt(5))) == +Sqrt(5*(Sqrt(5)-2)), but splitting the negative sum too
      // gives Sqrt(5)*I*I*Sqrt(Sqrt(5)-2), i.e. the negative of the correct (positive) root.
      final boolean phaseInRest = baseTimes.exists(arg -> !arg.isPower() //
          && (arg.isImaginaryUnit() || arg.isNegativeImaginaryUnit() //
              || (arg.isRational() && arg.isNegative())));
      // the same for symbolic factors which the assumptions make negative: Sqrt(x*y) with x<0 and
      // y<0 is Sqrt(-x)*Sqrt(-y), not I*Sqrt(-x)*I*Sqrt(-y) - and Times() joins Sqrt(-x)*Sqrt(-y)
      // to Sqrt(x*y) again
      final boolean severalSymbolicPhases =
          baseTimes.count(arg -> !arg.isNumericFunction() && !arg.isNonNegativeResult()) > 1;
      // a rational factor next to numeric factors only gives up its perfect power part:
      // Sqrt(3/8*(1+Sqrt(2))) is Sqrt(3/2*(1+Sqrt(2)))/2
      final boolean numericRest = exponent.numerator().isOne()
          && baseTimes.forAll(arg -> arg.isRational() || arg.isNumericFunction())
          && baseTimes.exists(arg -> !arg.isRational() && !arg.isPower());
      for (int j = 1; j < baseTimes.size(); j++) {
        IExpr arg = baseTimes.get(j);
        if (!arg.isPower()) {
          if (arg.isMinusOne() || arg.isImaginaryUnit() || arg.isNegativeImaginaryUnit()) {
            rest.append(arg);
            continue;
          }
          if (numericRest && arg.isFraction()) {
            IRational[] split = perfectPowerPart(((IFraction) arg).abs(), exponent, engine);
            if (split != null) {
              result.append(split[0]);
              if (!split[1].isOne()) {
                rest.append(split[1]);
              }
              if (arg.isNegative()) {
                rest.append(F.CN1);
              }
              evaled = true;
              continue;
            }
          }
          if (arg.isRational() && arg.isNegative()) {
            // Only a positive factor can be taken out of a fractional power:
            // (n*u)^e == n^e*u^e needs Arg(n)+Arg(u) to stay in (-Pi,Pi], which holds for every u
            // when n>0, but not when n<0. So take out |n| and leave the sign with the other
            // factors: Sqrt(-2*u) == Sqrt(2)*Sqrt(-u), not I*Sqrt(2)*Sqrt(u) which is off by a
            // sign whenever Arg(u)>0.
            result.append(F.Power(arg.negate(), exponent));
            rest.append(F.CN1);
            evaled = true;
            continue;
          }
          if (arg instanceof IComplex && ((IComplex) arg).getRealPart().isZero()) {
            // the size of a pure imaginary number is positive: Sqrt(4*I*u) == 2*Sqrt(I*u)
            IRational imaginary = ((IComplex) arg).getImaginaryPart();
            result.append(F.Power(imaginary.abs(), exponent));
            rest.append(imaginary.isNegative() ? F.CNI : F.CI);
            evaled = true;
            continue;
          }
          if (arg.isFraction()) {
            IInteger numerator = ((IFraction) arg).numerator();
            IExpr n = F.NIL;
            IExpr d = F.NIL;
            if (!numerator.isOne() && !numerator.isMinusOne()) {
              n = engine.evaluateNIL(F.Power(numerator, exponent));
            }
            IInteger denominator = ((IFraction) arg).denominator();
            if (!denominator.isOne() && !denominator.isMinusOne()) {
              d = engine.evaluateNIL(F.Power(denominator, exponent));
            }
            if (n.isPresent() || d.isPresent()) {
              result.append(F.Power(arg, exponent));
              evaled = true;
              continue;
            }
          } else if (!phaseInRest && (arg.isPositiveResult()
              || (!arg.isNumericFunction() && !(severalSymbolicPhases
                  && (arg.isNegativeResult() || arg.isNonPositiveResult()))))) {
            // a number which isn't positive has a phase of its own, even if its root is closed:
            // Sqrt((3+4*I)*u) is not (2+I)*Sqrt(u), and Sqrt((2-Sqrt(5))*u) is not
            // I*Sqrt(-2+Sqrt(5))*Sqrt(u), for every u
            IExpr temp = engine.evaluateNIL(F.Power(arg, exponent));
            if (temp.isPresent()) {
              if (temp.isTimes()) {
                // filter same fractional exponents into 1 Power expression
                IAST timesAST = (IAST) temp;
                for (int i = 1; i < timesAST.size(); i++) {
                  IExpr element = timesAST.get(i);
                  if (element.isPower() && element.exponent().isFraction()) {
                    IFraction exp = (IFraction) element.exponent();
                    if (exp.equals(exponent)) {
                      rest.append(element.base());
                      continue;
                    }
                    if (exponent2Times == null) {
                      exponent2Times = new HashMap<IFraction, IASTAppendable>();
                    }
                    IASTAppendable times = exponent2Times.get(exp);
                    if (times == null) {
                      times = F.TimesAlloc(4);
                      exponent2Times.put(exp, times);
                    }
                    times.append(element.base());
                  } else {
                    result.append(element);
                  }
                }
              } else {
                result.append(temp);
              }
              evaled = true;
              continue;
            }
          }
        }
        rest.append(arg);
      }
      if (evaled) {
        if (rest.argSize() > 0) {
          result.append(F.Power(rest.oneIdentity1(), exponent));
        }
        if (exponent2Times != null) {
          for (Map.Entry<IFraction, IASTAppendable> entry : exponent2Times.entrySet()) {
            IFraction exp = entry.getKey();
            rest = entry.getValue();
            if (rest.argSize() > 0) {
              result.append(F.Power(rest.oneIdentity1(), exp));
            }
          }
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * A numeric product with a negative rational factor and a sum of negative value, or the
     * reciprocal of one: the sign goes into the sum, <code>-5/(-4+Sqrt(3))</code> is
     * <code>5/(4-Sqrt(3))</code>, a product of positive factors. A root of it keeps the product
     * as it is, while the negative rational factor would be split off as <code>Sqrt(5)</code> next
     * to <code>Sqrt(-1/(-4+Sqrt(3)))</code>.
     *
     * @return {@link F#NIL} if the product isn't of this kind
     */
    private static IAST signIntoNegativeSum(IAST baseTimes) {
      if (!baseTimes.isNumericFunction(true)) {
        return F.NIL;
      }
      int rationalIndex = -1;
      int sumIndex = -1;
      for (int i = 1; i < baseTimes.size(); i++) {
        IExpr arg = baseTimes.get(i);
        if (rationalIndex < 0 && arg.isRational() && arg.isNegative()) {
          rationalIndex = i;
        } else if (sumIndex < 0 && (arg.isPlus()
            || (arg.isPower() && arg.base().isPlus() && arg.exponent().isInteger()
                && ((IInteger) arg.exponent()).isOdd()))) {
          IExpr sum = arg.isPlus() ? arg : arg.base();
          double value = sum.evalfNaN();
          if (value < 0.0) {
            sumIndex = i;
          }
        }
      }
      if (rationalIndex < 0 || sumIndex < 0) {
        return F.NIL;
      }
      EvalEngine engine = EvalEngine.get();
      IASTMutable result = baseTimes.copy();
      result.set(rationalIndex, ((IRational) baseTimes.get(rationalIndex)).negate());
      IExpr sumFactor = baseTimes.get(sumIndex);
      result.set(sumIndex, sumFactor.isPlus() ? engine.evaluate(F.Negate(sumFactor))
          : F.Power(engine.evaluate(F.Negate(sumFactor.base())), sumFactor.exponent()));
      return result;
    }

    /**
     * Split the positive rational <code>q</code> into <code>s^n * r</code> for the exponent
     * <code>1/n</code>, where <code>s</code> is the rational which <code>q^(1/n)</code> pulls out:
     * <code>3/8</code> is <code>(1/2)^2 * 3/2</code> for <code>1/2</code>.
     *
     * @return <code>{s, r}</code> or <code>null</code> if <code>s</code> is <code>1</code>
     */
    private static IRational[] perfectPowerPart(IRational q, IFraction exponent,
        EvalEngine engine) {
      IExpr power = engine.evaluate(F.Power(q, exponent));
      IExpr s = F.NIL;
      if (power.isRational()) {
        s = power;
      } else if (power.isTimes() && power.first().isRational()) {
        s = power.first();
      }
      if (s.isNIL() || s.isOne() || !s.isPositive()) {
        return null;
      }
      IRational factor = (IRational) s;
      IRational r = q.divideBy(factor.powerRational(exponent.denominator().toLong()));
      return new IRational[] {factor, r};
    }

    /**
     * Transform <code>Power(Times(a,b,c,Power(d,-1.0)....), -1.0)</code> to <code>
     * Times(a^(-1.0),b^(-1.0),c^(-1.0),d,....)</code>
     *
     * @param timesAST a <code>Times(...)</code> expression
     * @param arg2 equals <code>-1</code> or <code>-1.0</code>
     * @return {@link F#NIL} if the transformation isn't possible.
     */
    private static @AllowNIL IExpr powerTimesInverse(final IAST timesAST, final IReal arg2) {
      IASTAppendable resultAST = F.NIL;
      for (int i = 1; i < timesAST.size(); i++) {
        final IExpr arg = timesAST.get(i);
        if (arg.isPower() && arg.exponent().isReal()) {
          if (resultAST.isNIL()) {
            resultAST = timesAST.copyAppendable();
            resultAST.map(resultAST, x -> F.Power(x, arg2));
          }
          if (arg.exponent().isMinusOne()) {
            resultAST.set(i, arg.base());
          } else {
            resultAST.set(i, F.Power(arg.base(), arg.exponent().times(arg2)));
          }
        }
      }
      return resultAST;
    }

    /**
     * Evaluate expressions <code>Times(...) ^ exponent</code>.
     * 
     * @param baseTimes
     * @param exponent
     * @return
     */
    private static @AllowNIL IExpr powerTimesN(IAST baseTimes, final IExpr exponent) {
      // for non-rational exponents
      IASTAppendable filterAST = baseTimes.copyHead();
      IASTAppendable restAST = baseTimes.copyHead();
      IASTAppendable simplifiedTimesArgs = baseTimes.copyHead();
      baseTimes.forEach(x -> {
        if (x.isRealResult()) {
          if (x.isMinusOne()
              || !(x.isNegativeResult() || x.isNonNegativeResult())) {
            // (x*y)^e is x^e*y^e for a nonnegative x only: the sign of a real x has to be known
            restAST.append(x);
          } else {
            if (x.isNegativeResult()) {
              filterAST.append(x.negate());
              restAST.append(F.CN1);
            } else {
              if (exponent.isReal() && x.isPower() && x.base().isNumber()) {
                if (powerPowerRealExponent((IAST) x, (IReal) exponent)) {
                  simplifiedTimesArgs.append(F.Power(x.base(), x.exponent().times(exponent)));
                  return;
                }
              }
              filterAST.append(x);
            }
          }
        } else {
          restAST.append(x);
        }
      });
      IExpr temp = EvalEngine.get().evaluate(restAST);
      if (simplifiedTimesArgs.size() == 1 && temp.isNonNegativeResult()) {
        // Times() joins the powers of two nonnegative factors again
        return F.NIL;
      }
      if (simplifiedTimesArgs.size() > 1 || (filterAST.size() > 1 && !temp.isNumber())) {
        if (filterAST.size() > 1) {
          simplifiedTimesArgs.append(Power(filterAST, exponent));
        }
        if (restAST.size() > 1) {
          simplifiedTimesArgs.append(Power(temp, exponent));
        }
        return simplifiedTimesArgs;
      }
      return F.NIL;
    }

    /**
     * Determine <code>0 ^ exponent</code>.
     *
     * @param exponent the exponent of the 0-Power expression
     * @return
     */
    private static @AllowNIL IExpr powerZeroArg1(final IExpr exponent) {
      EvalEngine engine = EvalEngine.get();
      if (exponent.isZeroResult()) {
        // 0^0
        // engine.printMessage("Infinite expression 0^0");
        Errors.printMessage(S.Power, "indet", F.list(F.Power(F.C0, F.C0)), EvalEngine.get());
        return S.Indeterminate;
      }
      if (exponent.isPositiveResult()) {
        // 0^x /; x>0
        return F.C0;
      }
      if (exponent.isNegativeResult()) {
        // 0^x /; x<0
        Errors.printMessage(S.Power, "infy", F.list(F.Power(F.C0, exponent)), EvalEngine.get());
        return F.CComplexInfinity;
      }

      IExpr a = exponent.re();
      if (a.isReal()) {
        if (a.isNegative()) {
          // engine.printMessage("Infinite expression 0^(negative number)");
          Errors.printMessage(S.Power, "infy", F.list(F.Power(F.C0, exponent)), EvalEngine.get());
          return F.CComplexInfinity;
        }
        if (a.isZero()) {
          // engine.printMessage("Infinite expression 0^0.");
          Errors.printMessage(S.Power, "indet", F.list(F.Power(F.C0, F.C0)), EvalEngine.get());
          return S.Indeterminate;
        }
        return F.C0;
      }
      if (a.isNumericFunction(true)) {
        IExpr temp = engine.evalN(a);
        if (temp.isReal()) {
          if (temp.isNegative()) {
            Errors.printMessage(S.Power, "infy", F.list(F.Power(F.C0, temp)), EvalEngine.get());
            // engine.printMessage("Infinite expression 0^(negative number)");
            return F.CComplexInfinity;
          }
          if (temp.isZero()) {
            Errors.printMessage(S.Power, "indet", F.list(F.Power(F.C0, F.C0)), EvalEngine.get());
            // engine.printMessage("Infinite expression 0^0.");
            return S.Indeterminate;
          }
          return F.C0;
        }
        if (temp.isComplex() || temp.isComplexNumeric()) {
          Errors.printMessage(S.Power, "indet", F.list(F.Power(F.C0, temp)), EvalEngine.get());
          // engine.printMessage("Indeterminate expression 0 ^ (complex number) encountered.");
          return S.Indeterminate;
        }
      }

      return F.NIL;
    }

    /**
     * Denests <code>Sqrt()</code> in an expression that contain other square roots if possible,
     * otherwise returns <code>F.NIL</code>.
     *
     * <pre>
     * Example: sqrt(5 + 2*Sqrt(6))
     *
     *   &gt;&gt; sqrtDenest(5, 2*Sqrt(6))
     *   sqrt(2) + sqrt(3)
     * </pre>
     *
     * <p>
     * See:
     * <a href="// https://en.wikipedia.org/wiki/Nested_radical#Two_nested_square_roots">Wikipedia -
     * Nested radical - Two nested square roots</a> Github #166. References for possible
     * improvements of this method:
     *
     * <pre>
     *
     * .. [1] http://researcher.watson.ibm.com/researcher/files/us-fagin/symb85.pdf
     * .. [2] D. J. Jeffrey and A. D. Rich, 'Symplifying Square Roots of Square Roots
     *        by Denesting' (available at http://www.cybertester.com/data/denest.pdf)
     * </pre>
     *
     * @param arg1
     * @param arg2
     * @return <code>F.NIL</code> if no change could be applied
     */
    public static @AllowNIL IExpr sqrtDenest(IRational arg1, IExpr arg2) {
      if (arg1.isNegative()) {
        return sqrtDenest(arg1.negate(), //
            arg2.negate()).mapExpr(x -> F.Times(F.CI, x));
      } else {
        final EvalEngine engine = EvalEngine.get();
        boolean arg2IsNegative = false;
        IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg2);
        if (negExpr.isPresent()) {
          arg2 = negExpr;
          arg2IsNegative = true;
        }
        // (arg2/2) ^ 2
        IExpr squared = engine.evaluate(F.Sqr(F.Divide(arg2, F.C2)));
        if (squared.isRealResult()) {
          // 1*x^2 + arg1.negate() * x + squared == 0
          IAST list = QuarticSolver.quadraticSolve(F.C1, arg1.negate(), squared, false, false);
          if (list.isAST2()) {
            IExpr a = engine.evaluate(list.arg1());
            if (a.isRational()) {
              IExpr b = engine.evaluate(list.arg2());
              if (b.isRational()) {
                if (arg2IsNegative) {
                  return F.Plus(F.Sqrt(a), F.Negate(F.Sqrt(b)));
                }
                return F.Plus(F.Sqrt(a), F.Sqrt(b));
              }
            }
          }
        }
      }
      return F.NIL;
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 2) {
        throw new UnsupportedOperationException();
      }
      return Math.pow(stack[top - 1], stack[top]);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.hasFlag(POWER_EVALED)) {
        return F.NIL;
      }
      final int size = ast.size();
      if (ast.head() == S.Power) {
        switch (size) {
          case 0:
            break;
          case 1:
            return F.C1;
          case 2:
            return ast.arg1();
          case 3:
            IExpr temp = binaryOperator(ast, ast.arg1(), ast.arg2(), engine);
            if (temp.isPresent()) {
              return engine.evaluate(temp);
            }
            return F.NIL;
          default:
            return powerFoldRight(ast, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr functionExpand(final IAST ast, EvalEngine engine) {
      if (ast.isSqrt()) {
        IExpr base = ast.base();
        if (!base.isAST(S.Plus, 3)) {
          // A common factor pulled out of the sum hides it from sqrtDenest():
          // Sqrt(3+Sqrt(13+4*Sqrt(3))) reduces to Sqrt(2*(2+Sqrt(3))), whose base is a Times.
          // Expanding gives back 4+2*Sqrt(3), which denests to 1+Sqrt(3).
          IExpr expanded = engine.evaluate(F.Expand(base));
          if (expanded.isAST(S.Plus, 3)) {
            base = expanded;
          }
        }
        if (base.isAST(S.Plus, 3)) {
          IAST plus = (IAST) base;
          final IExpr arg1 = plus.arg1();
          final IExpr arg2 = plus.arg2();
          if (arg1.isRational()) {
            IExpr denested = sqrtDenest((IRational) arg1, arg2);
            if (denested.isPresent()) {
              return denested;
            }
          }
        }
        return sqrtFactorSplit(ast.base(), engine);
      }
      return F.NIL;
    }

    /**
     * Split <code>Sqrt(poly)</code> into a product of square roots of the factors of
     * <code>poly</code>, e.g. <code>Sqrt(1-x^2)</code> to <code>Sqrt(1-x)*Sqrt(1+x)</code>. Only
     * sums containing a variable are considered, so that the numeric nested radicals handled by
     * {@link #sqrtDenest(IRational, IExpr)} aren't intercepted.
     *
     * @return {@link F#NIL} if <code>poly</code> doesn't factor into more than one factor
     */
    private static @AllowNIL IExpr sqrtFactorSplit(IExpr poly, EvalEngine engine) {
      if (!poly.isPlus() || new VariablesSet(poly).isEmpty()) {
        return F.NIL;
      }
      IExpr factored = engine.evaluate(F.Factor(poly));
      if (factored.isTimes() && factored.size() > 2 && sqrtSplits((IAST) factored, engine)) {
        // don't use F.Sqrt() here; the `mapThread()` template has to be a `Sqrt(#1)` expression and
        // not a `Power(#1, 1/2)` expression
        return ((IAST) factored).mapThread(F.unaryAST1(S.Sqrt, F.Slot1), 1);
      }
      return F.NIL;
    }

    /**
     * Is <code>Sqrt(f1*f2*...)</code> the product of the <code>Sqrt(fi)</code>? If all factors but
     * one are nonnegative reals, the arguments of the factors add up to an argument in
     * <code>(-Pi, Pi]</code>. Otherwise <code>Sqrt(a*b) == Sqrt(a)*Sqrt(b)</code> holds for two
     * products <code>a</code>, <code>b</code> of the factors whose sum is a nonnegative real, and
     * each of them has to split again. <code>Sqrt(1-x^2)</code> splits into
     * <code>Sqrt(1-x)*Sqrt(1+x)</code>, and <code>Sqrt(1-x^4)</code> through
     * <code>(1-x^2)*(1+x^2)</code> into three roots, but <code>Sqrt(x^2-1)</code> doesn't:
     * <code>Sqrt(x-1)*Sqrt(x+1)</code> is <code>-Sqrt(3)</code> at <code>x=-2</code>.
     */
    private static boolean sqrtSplits(IAST factors, EvalEngine engine) {
      if (factors.count(f -> !f.isNonNegativeResult()) <= 1) {
        return true;
      }
      final int n = factors.argSize();
      if (n > 5) {
        return false;
      }
      // every split into two nonempty groups, the first group always holding the first factor
      for (int mask = 1; mask < (1 << (n - 1)); mask++) {
        IASTAppendable a = F.TimesAlloc(n);
        IASTAppendable b = F.TimesAlloc(n);
        a.append(factors.arg1());
        for (int i = 2; i <= n; i++) {
          if ((mask & (1 << (i - 2))) != 0) {
            b.append(factors.get(i));
          } else {
            a.append(factors.get(i));
          }
        }
        IExpr productA = engine.evaluate(a.oneIdentity1());
        IExpr productB = engine.evaluate(b.oneIdentity1());
        if (engine.evaluate(F.Expand(F.Plus(productA, productB))).isNonNegativeResult()
            && (a.argSize() == 1 || sqrtSplits(a, engine))
            && (b.argSize() == 1 || sqrtSplits(b, engine))) {
          return true;
        }
      }
      return false;
    }

    /** {@inheritDoc} */
    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.ONEIDENTITY, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  private static final class Accuracy extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      double accuracy = accuracy(engine.evaluate(ast.arg1()));
      return Double.isInfinite(accuracy) ? F.CInfinity : F.num(accuracy);
    }

    /**
     * The accuracy of an expression, or {@link Double#POSITIVE_INFINITY} when it is exact.
     *
     * <p>
     * A compound expression takes the accuracy of its least accurate part, which is why this
     * recurses over the whole tree rather than looking only at the head argument.
     */
    private static double accuracy(IExpr expr) {
      if (expr instanceof ApcomplexNum && ((ApcomplexNum) expr).isSignificanceTracked()) {
        // the accuracy of the absolute error of the number
        return ((ApcomplexNum) expr).accuracy10();
      }
      if (expr instanceof IComplexNum) {
        INumber z = (INumber) expr;
        double re = accuracy(z.re());
        double im = accuracy(z.im());
        if (Double.isInfinite(re)) {
          return im;
        }
        if (Double.isInfinite(im)) {
          return re;
        }
        // The two uncertainties add in quadrature.
        return -Math.log10(Math.sqrt(Math.pow(10.0, -2.0 * re) + Math.pow(10.0, -2.0 * im)));
      }
      if (expr instanceof ApfloatNum) {
        ApfloatNum number = (ApfloatNum) expr;
        double zeroAccuracy = number.zeroAccuracy10();
        if (!Double.isNaN(zeroAccuracy)) {
          // a zero of a given accuracy
          return zeroAccuracy;
        }
        if (number.isSignificanceTracked() && !number.isZero()) {
          return number.precision10()
              - org.matheclipse.external.apfloat.ApfloatSignificance.log10Abs(number.extendedValue());
        }
      }
      if (expr instanceof INum) {
        INum number = (INum) expr;
        // Symja gives a machine double a nominal precision of 15, but WMA reports
        // $MachinePrecision for it and defines Accuracy in terms of that value.
        double precision =
            number.isMachineNumber() ? ParserConfig.MACHINE_PRECISION_DOUBLE : number.precision();
        double value = number.doubleValue();
        if (value == 0.0) {
          // Zero has no significant digits of its own, so its accuracy is bounded by the
          // smallest representable magnitude instead of by Log10 of the value.
          return precision - Math.log10(Double.MIN_NORMAL);
        }
        return precision - Math.log10(Math.abs(value));
      }
      if (expr.isAST()) {
        IAST ast = (IAST) expr;
        double minimum = Double.POSITIVE_INFINITY;
        for (int i = 0; i < ast.size(); i++) {
          minimum = Math.min(minimum, accuracy(ast.get(i)));
        }
        return minimum;
      }
      // Exact numbers, symbols and strings are known exactly.
      return Double.POSITIVE_INFINITY;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      // Only partial: Symja has no literal for an arbitrary-precision number of a stated
      // precision, so accuracy below machine precision cannot be expressed.
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static final class Precision extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      // a machine number anywhere makes the whole expression one of machine precision, also if a
      // number of a lower precision is in it
      final double machinePrecision = machinePrecision(arg1);
      double precision = Double.isNaN(machinePrecision) ? precision(arg1) : machinePrecision;
      if (Double.isInfinite(precision)) {
        return F.CInfinity;
      }
      double rounded = Math.rint(precision);
      if (Math.abs(precision - rounded) < 1.0e-9) {
        return F.ZZ((long) rounded);
      }
      // a precision of significance arithmetic, a real number
      return F.num(precision);
    }

    /**
     * The precision of an expression, or {@link Long#MAX_VALUE} when it is exact.
     *
     * <p>
     * A compound expression is only as precise as its least precise part, so this recurses over the
     * whole tree. Returning {@code Infinity} for anything that was not itself a number made
     * {@code Precision({1, 1.0})} claim exactness for a list holding an inexact value.
     */
    private static double precision(IExpr expr) {
      if (expr instanceof ApfloatNum) {
        return ((ApfloatNum) expr).precision10();
      }
      if (expr instanceof INum) {
        return ((INum) expr).precision();
      }
      if (expr instanceof ApcomplexNum && ((ApcomplexNum) expr).isSignificanceTracked()) {
        return ((ApcomplexNum) expr).precision10();
      }
      if (expr instanceof IComplexNum) {
        long precision = ((IComplexNum) expr).precision();
        return precision == Long.MAX_VALUE ? Double.POSITIVE_INFINITY : precision;
      }
      if (expr.isAST()) {
        IAST ast = (IAST) expr;
        double minimum = Double.POSITIVE_INFINITY;
        for (int i = 0; i < ast.size(); i++) {
          minimum = Math.min(minimum, precision(ast.get(i)));
        }
        return minimum;
      }
      // Exact numbers, symbols and strings are known exactly.
      return Double.POSITIVE_INFINITY;
    }

    /**
     * The precision of the machine numbers of an expression.
     *
     * @return <code>NaN</code> if the expression has no machine number
     */
    private static double machinePrecision(IExpr expr) {
      // a literal with more digits than a machine number keeps the precision of its digits
      return expr.has(x -> x.isMachineNumber(), false) ? ParserConfig.MACHINE_PRECISION
          : Double.NaN;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   *
   *
   * <pre>
   * PreDecrement(x)
   *
   * --x
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * decrements <code>x</code> by <code>1</code>, returning the new value of <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>--a</code> is equivalent to <code>a = a - 1</code>:
   *
   * <pre>
   * &gt;&gt; a = 2
   * &gt;&gt; --a
   * 1
   *
   * &gt;&gt; a
   * 1
   * </pre>
   */
  private static class PreDecrement extends Decrement {

    @Override
    protected IASTMutable getAST() {
      return F.Plus(null, F.CN1);
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.PreDecrement;
    }

    @Override
    protected IExpr getResult(IExpr symbolValue, IExpr calculatedResult) {
      return calculatedResult;
    }
  }


  /**
   *
   *
   * <pre>
   * PreIncrement(x)
   *
   * ++x
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * increments <code>x</code> by <code>1</code>, returning the new value of <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * <code>++a</code> is equivalent to <code>a = a + 1</code>:
   *
   * <pre>
   * &gt;&gt; a = 2
   * &gt;&gt; ++a
   * 3
   *
   * &gt;&gt; a
   * 3
   * </pre>
   */
  private static class PreIncrement extends PreDecrement {

    @Override
    protected IASTMutable getAST() {
      return F.Plus(null, F.C1);
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.PreIncrement;
    }
  }


  /**
   *
   *
   * <pre>
   * Rational
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the head of rational numbers.
   *
   * </blockquote>
   *
   * <pre>
   * Rational(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * constructs the rational number <code>a / b</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Head(1/2)
   * Rational
   *
   * &gt;&gt; Rational(1, 2)
   * 1/2
   *
   * &gt;&gt; -2/3
   * -2/3
   * </pre>
   */
  private static final class Rational extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.Rational) {
        if (!ast.isAST2()) {
          return Errors.printArgMessage(ast, ARGS_2_2, engine);
        }
        try {
          // try to convert into a fractional number
          IExpr numeratorExpr = ast.arg1();
          IExpr denominatorExpr = ast.arg2();
          if (numeratorExpr.isInteger() && denominatorExpr.isInteger()) {
            // already evaluated
          } else {
            numeratorExpr = engine.evaluate(numeratorExpr);
            denominatorExpr = engine.evaluate(denominatorExpr);
            if (!numeratorExpr.isInteger() || !denominatorExpr.isInteger()) {
              return F.NIL;
            }
          }

          // symbolic mode
          IInteger numerator = (IInteger) numeratorExpr;
          IInteger denominator = (IInteger) denominatorExpr;
          if (denominator.isZero()) {
            if (numerator.isZero()) {
              // 0^0
              // Indeterminate expression `1` encountered.
              Errors.printMessage(S.Divide, "indet", F.List(ast), engine);
              return S.Indeterminate;
            }
            // Infinite expression `1` encountered.
            Errors.printMessage(S.Power, "infy", F.List(ast), engine);
            return F.CComplexInfinity;
          }
          if (numerator.isZero()) {
            return F.C0;
          }
          return F.fraction(numerator, denominator);

        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.Rational, rex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * Re(z)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the real component of the complex number <code>z</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Re(3+4I)
   * 3
   *
   * &gt;&gt; Im(0.5 + 2.3*I)
   * 2.3
   * </pre>
   */
  private static final class Re extends AbstractEvaluator implements IFunctionExpand {

    @Override
    public IExpr functionExpand(IAST ast, EvalEngine engine) {
      return reImFunctionExpand(ast, S.Re);
    }

    @Override
    public boolean evalIsReal(IAST ast) {
      return (ast.argSize() == 1);
    }

    /**
     * The real or imaginary part of an infinity from that part of its direction, which is an exact
     * real value like <code>1/Sqrt(2)</code>.
     *
     * @return <code>Infinity</code>, <code>-Infinity</code> or <code>0</code>; {@link F#NIL} if the
     *         sign of the part isn't known
     */
    static @AllowNIL IExpr infinitePart(IExpr directionPart, EvalEngine engine) {
      if (directionPart.isRealResult() && directionPart.isNumericFunction(false)) {
        final IExpr sign = engine.evaluate(F.Sign(directionPart));
        if (sign.isZero()) {
          return F.C0;
        }
        if (sign.isOne()) {
          return F.CInfinity;
        }
        if (sign.isMinusOne()) {
          return F.CNInfinity;
        }
      }
      return F.NIL;
    }

    public static @AllowNIL IExpr evalRe(IExpr expr, EvalEngine engine) {
      if (expr.isDirectedInfinity()) {
        IAST directedInfininty = (IAST) expr;
        if (directedInfininty.isComplexInfinity()) {
          return S.Indeterminate;
        }
        if (directedInfininty.isAST1()) {
          if (directedInfininty.isInfinity()) {
            return F.CInfinity;
          }
          IExpr re = directedInfininty.arg1().re();
          if (re.isNumber()) {
            if (re.isZero()) {
              return F.C0;
            }
            return F.Times(F.Sign(re), F.CInfinity);
          }
          IExpr part = infinitePart(engine.evaluate(re), engine);
          if (part.isPresent()) {
            return part;
          }
        }
      }
      if (expr.isNumber()) {
        return expr.re();
      }
      if (AroundFunctions.isAround(expr) && expr.first().isNumber()) {
        return ((IAST) expr).setAtCopy(1, expr.first().re());
      }
      if (expr.isQuantity()) {
        return QuantityOps.mapMagnitude((IAST) expr, S.Re, EvalEngine.get());
      }
      if ((expr.isRealResult() && !AssumptionFunctions.hasRootOfUnknownSign(expr))
          || expr.isRealVector() || expr.isRealMatrix()) {
        return expr;
      }

      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(expr);
      if (negExpr.isPresent()) {
        return Negate(Re(negExpr));
      }
      if (expr.isTimes()) {
        IAST timesAST = (IAST) expr;
        int position = timesAST.indexOf(
            x -> x.isRealResult() && !AssumptionFunctions.hasRootOfUnknownSign(x));
        if (position > 0) {
          return F.Times(timesAST.get(position), F.Re(timesAST.splice(position)));
        }
        IExpr first = timesAST.arg1();
        if (first.isNumber()) {
          IExpr rest = timesAST.rest().oneIdentity1();
          if (first.isReal()) {
            return F.Times(first, F.Re(expr.rest()));
          }
          return F.Subtract(F.Times(first.re(), F.Re(rest)), F.Times(first.im(), F.Im(rest)));
        }
      }
      if (expr.isPlus()) {
        IASTAppendable rest = F.PlusAlloc(expr.size());
        IASTAppendable result = F.PlusAlloc(8);
        if (filterRePlus((IAST) expr, result, rest, engine)) {
          return F.Plus(F.Re(rest.oneIdentity0()), engine.evaluate(result));
        }
        return F.NIL;
      }
      if (expr.isPower()) {
        IExpr base = expr.base();
        if (base.isRealResult() && !AssumptionFunctions.hasRootOfUnknownSign(base)) {
          // test for x^(a+I*b)
          IExpr exponent = expr.exponent();
          // if (exponent.isNumber()) {
          // // (x^2)^(a/2)*E^(-b*Arg[x])*Cos[a*Arg[x]+1/2*b*Log[x^2]]
          // return rePowerComplex(x, ((INumber) exponent).re(), ((INumber) exponent).im());
          // }
          // (x^2)^(a/2)*E^(-b*Arg[x])*Cos[a*Arg[x]+1/2*b*Log[x^2]]
          return rePowerComplex(base, exponent.re(), exponent.im());
        }
      }
      if (expr.isInterval()) {
        return IntervalSym.mapSymbol(S.Re, (IAST) expr);
      }
      return F.NIL;
    }

    private static boolean filterRePlus(IAST plusAST, IASTAppendable result, IASTAppendable rest,
        EvalEngine engine) {
      boolean[] evaled = new boolean[] {false};
      plusAST.forEach(x -> {
        // a number gives its part already when the part is built
        IExpr part = F.Re(x);
        IExpr temp = part.isRe() ? engine.evaluateNIL(part) : part;
        if (temp.isPresent()) {
          evaled[0] = true;
          if (temp.isRe()) {
            rest.append(temp.first());
          } else {
            result.append(temp);
          }
        } else {
          rest.append(x);
        }
      });
      return evaled[0];
    }

    /**
     * Evaluate <code>Re(x^(a+I*b))</code>
     *
     * @param x
     * @param a the real part of the exponent
     * @param b the imaginary part of the exponent
     * @return
     */
    private static @AllowNIL IExpr rePowerComplex(IExpr x, IExpr a, IExpr b) {
      if ((a.isNumber() || a.isRealResult()) && //
          (b.isNumber() || b.isRealResult())) {
        if (x.isE()) {
          // Re(E^(a+I*b)) -> E^a*Cos[b]
          return Times(Power(S.E, a), Cos(b));
        }
        return Times(Times(Power(Power(x, C2), Times(C1D2, a)), Power(E, Times(Negate(b), Arg(x)))),
            Cos(Plus(Times(a, Arg(x)), Times(Times(C1D2, b), Log(Power(x, C2))))));
      }
      return F.NIL;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isUniform(UniformFlags.REAL)) {
        return arg1;
      }
      return evalRe(arg1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public @AllowNIL IExpr numericFunction(IAST ast, final EvalEngine engine) {
      return ast.argSize() == 1
          ? PrecisionLoss.part(engine, ast.arg1(), ast.arg1().re(), false)
          : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }


  private static final class ReIm extends AbstractEvaluator {


    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isNumber()) {
        if (arg1.isReal()) {
          return F.List(arg1.re(), F.C0);
        }
        return F.List(PrecisionLoss.part(engine, arg1, arg1.re(), false),
            PrecisionLoss.part(engine, arg1, arg1.im(), false));
      }
      return F.List(F.Re(arg1), F.Im(arg1));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }



  /**
   *
   *
   * <pre>
   * Sign(x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives <code>-1</code>, <code>0</code> or <code>1</code> depending on whether <code>x</code> is
   * negative, zero or positive.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Sign(-2.5)
   * -1
   * </pre>
   */
  private static final class Sign extends AbstractCoreFunctionEvaluator {

    private static final class SignTimesFunction implements Function<IExpr, IExpr> {
      @Override
      public @AllowNIL IExpr apply(IExpr expr) {
        if (expr.isNumber()) {
          return numberSign((INumber) expr);
        }
        IExpr temp = F.eval(F.Sign(expr));
        if (temp.topHead() != S.Sign) {
          return temp;
        }
        return F.NIL;
      }
    }

    public static @AllowNIL IExpr numberSign(INumber arg1) {
      if (arg1.isReal()) {
        final int signum = ((IReal) arg1).complexSign();
        return F.ZZ(signum);
      } else if (arg1.isComplex()) {
        IComplex c = (IComplex) arg1;
        return F.Times(c, F.Power(c.abs(), F.CN1));
      }
      return F.NIL;
    }

    /**
     * Gets the sign value of a number. See
     * <a href="http://en.wikipedia.org/wiki/Sign_function">Wikipedia - Sign function</a>
     */
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr result = F.NIL;
      IExpr evaluated = engine.evaluateNIL(ast.arg1());
      IExpr arg1 = evaluated.isPresent() ? evaluated : ast.arg1();
      if (arg1.isOverflow()) {
        return F.C1;
      }
      if (arg1.isUnderflow()) {
        // below the range of numbers: the sign is lost with the digits
        return F.C0;
      }
      if (arg1.isQuantity()) {
        // the sign of a quantity is the sign of its magnitude, and is dimensionless. Without this
        // the generic path reaches Quantity/Abs(Quantity), which is 0/0 for a zero magnitude.
        return F.Sign(((IAST) arg1).arg1());
      }
      if (evaluated.isPresent() && !arg1.isNumber()) {
        // the result if the sign isn't decided; the sign is the one of the evaluated argument, not
        // the one of the machine value of Sign(arg1)
        result = F.Sign(arg1);
      }
      if (arg1.isList()) {
        return arg1.mapThread(F.Sign(F.Slot1), 1);
      }
      if (arg1 instanceof SparseArrayExpr) {
        return ((SparseArrayExpr) arg1).mapThreadSparse(F.Sign(F.Slot1), 1);
      }

      if (arg1.isAST() && !arg1.isIntervalData() && !arg1.isFree(IExpr::isIntervalData, false)) {
        // a function which has no value for an interval, like Arg(IntervalData(...))
        return result;
      }
      if (arg1.isReal()) {
        // a number is its own value: Sign(1/7^450) must not go through a machine number
        return numberSign((INumber) arg1);
      }
      if (arg1.isNumericFunction()) {
        try {
          final boolean exact = arg1.isFree(x -> x.isInexactNumber(), false);
          if (exact) {
            // decided with as much precision as needed and without General::munfl
            int sign = CompareUtil.numericSignOrExactZero(arg1, engine);
            if (sign == CompareUtil.UNCERTAIN) {
              CompareUtil.printSignUncertain(arg1, engine);
              return result;
            }
            if (sign != CompareUtil.NOT_COMPARABLE) {
              return F.ZZ(sign);
            }
          }
          IExpr evalN;
          try (MachineUnderflow.Quiet quiet = engine.machineUnderflow().quiet()) {
            // the value decides a sign and is no result: no General::munfl
            evalN = engine.evalN(arg1, engine.getNumericPrecision());
          }
          if (evalN.isZero()) {
            return F.C0;
          }
          if (evalN.isPositive()) {
            return F.C1;
          }
          if (evalN.isNegative()) {
            return F.CN1;
          }

        } catch (ArgumentTypeException ate) {
          //
        }
      }
      if (arg1.isNumber()) {
        if (arg1.isZero()) {
          // avoid division by zero for complex numbers
          return F.C0;
        }
        if (arg1 instanceof ApcomplexNum) {
          // a machine number as the absolute value has too few digits, and no error
          return ((ApcomplexNum) arg1).sign();
        }
        if (arg1.isComplexNumeric()) {
          IComplexNum c = (IComplexNum) arg1;
          double dabs = c.dabs();
          if (F.isEqual(dabs, 0.0)) {
            return F.C0;
          }
          return c.divide(F.num(dabs));
        }
        return numberSign((INumber) arg1);
      }
      if (arg1.isIndeterminate()) {
        return S.Indeterminate;
      }
      if (arg1.isDirectedInfinity()) {
        IAST directedInfininty = (IAST) arg1;
        if (directedInfininty.isComplexInfinity()) {
          return S.Indeterminate;
        }
        if (directedInfininty.isAST1()) {
          return F.Sign(directedInfininty.arg1());
        }
      } else if (arg1.isTimes()) {
        IASTAppendable[] res = ((IAST) arg1).filterNIL(new SignTimesFunction());
        if (res[0].size() > 1) {
          if (res[1].size() > 1) {
            res[0].append(F.Sign(res[1]));
          }
          return res[0];
        }
      } else if (arg1.isPower()) {
        if (arg1.exponent().isReal()) {
          return F.Power(F.Sign(arg1.base()), arg1.exponent());
        }
        if (arg1.base().isE()) {
          // E^z == > E^(I*Im(z))
          return F.Power(S.E, F.Times(F.CI, F.Im(arg1.exponent())));
        }
      } else if (arg1.isAST(S.Sign, 2)) {
        return arg1;
      }
      if (arg1.isInterval()) {
        if (arg1.size() == 2) {
          IAST list = (IAST) arg1.first();
          if (list.first().isNegativeResult() && list.second().isNegativeResult()) {
            return F.CN1;
          } else if (list.first().isPositiveResult() && list.second().isPositiveResult()) {
            return F.C1;
          } else if (list.first().isZero() && list.second().isZero()) {
            return F.C0;
          }
        } else if (arg1.size() > 2) {
          // all spans on one side of zero give one sign
          int sign = IntervalSym.sign((IAST) arg1, engine);
          if (sign == 1 || sign == -1) {
            return F.ZZ(sign);
          }
        }
        return IntervalSym.mapSymbol(S.Sign, (IAST) arg1);
      }
      if (arg1.isIntervalData()) {
        // The sign of an interval is the interval of its signs, which is decided by the bounds:
        // which of -1, 0 and 1 the interval actually reaches. Without this the generic
        // arg1/Abs(arg1) below applies, which is not a sign for an interval at all - it divides
        // the interval by itself and answers IntervalData({1/42,...,42}) for {1,...,42}.
        //
        // The bound relations matter, so this is not a plain map over the endpoints: the open
        // interval {-2,Less,Less,0} never takes the value 0, so its sign is exactly -1, where
        // mapping Sign over the endpoints would answer the interval -1 to 0 and lose the -1 end.
        IAST intervalData = (IAST) arg1;
        if (intervalData.isAST0()) {
          return F.NIL;
        }
        boolean hasNegative = false;
        boolean hasZero = false;
        boolean hasPositive = false;
        for (int i = 1; i < intervalData.size(); i++) {
          IExpr sub = intervalData.get(i);
          if (!sub.isList() || ((IAST) sub).size() != 5) {
            return F.NIL;
          }
          IAST bounds = (IAST) sub;
          IExpr lower = bounds.arg1();
          IExpr upper = bounds.arg4();
          boolean lowerBelowZero = lower.isNegativeResult();
          boolean upperAboveZero = upper.isPositiveResult();
          boolean lowerReachesZero =
              lowerBelowZero || (lower.isZero() && bounds.arg2() == S.LessEqual);
          boolean upperReachesZero =
              upperAboveZero || (upper.isZero() && bounds.arg3() == S.LessEqual);
          boolean determined =
              lowerBelowZero || upperAboveZero || (lowerReachesZero && upperReachesZero);
          if (!determined) {
            // a bound that is neither positive, negative nor zero is symbolic, and guessing which
            // side of zero it falls on is exactly what must not happen here
            return F.NIL;
          }
          hasNegative = hasNegative || lowerBelowZero;
          hasPositive = hasPositive || upperAboveZero;
          hasZero = hasZero || (lowerReachesZero && upperReachesZero);
        }
        int lowestSign = hasNegative ? -1 : hasZero ? 0 : 1;
        int highestSign = hasPositive ? 1 : hasZero ? 0 : -1;
        if (lowestSign == highestSign) {
          return F.ZZ(lowestSign);
        }
        return F
            .IntervalData(F.List(F.ZZ(lowestSign), S.LessEqual, S.LessEqual, F.ZZ(highestSign)));
      }
      if (arg1.isNegativeResult() || AbstractAssumptions.assumeNegative(arg1)) {
        return F.CN1;
      }
      if (arg1.isPositiveResult() || AbstractAssumptions.assumePositive(arg1)) {
        return F.C1;
      }
      // arg1/Abs(arg1) is the sign only where arg1 != 0, which Abs(arg1) > 0 certifies: under x>=0
      // Abs(x) is x, and x/x is not Sign(x) at x == 0
      IExpr temp = engine.evaluateNIL(F.Abs(arg1));
      if (temp.isPresent() && !temp.isAST(S.Abs) && temp.isPositiveResult()) {
        return F.Divide(arg1, temp);
      }

      IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(arg1);
      if (negExpr.isPresent()) {
        return F.Times(F.CN1, F.Sign(negExpr));
      }
      IExpr y = AbstractFunctionEvaluator.imaginaryPart(arg1, true);
      if (y.isPresent() && y.isRealResult()) {
        IExpr x = AbstractFunctionEvaluator.realPart(arg1, false);
        if (x.isPresent() && x.isRealResult()) {
          // (x + I*y)/Sqrt(x^2 + y^2)
          return F.Times(F.Plus(x, F.Times(F.CI, y)), F.Power(F.Plus(F.Sqr(x), F.Sqr(y)), F.CN1D2));
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }

  /**
   * Gets the signum value of a complex number <code>cc</code>.
   * 
   * <p>
   * Returns:
   * </p>
   * 
   * <pre>
   *  0 for cc == 0; 
   * +1 for Re(cc) &gt; 0 || ( Re(cc) == 0 &amp;&amp; Im(cc) &gt; 0 );
   * -1 for Re(cc) &lt; 0 || ( Re(cc) == 0 &amp;&amp; Im(cc) &lt; 0 );
   * </pre>
   */
  private static final class SignCmp extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      INumber number = arg1.evalNumber();
      if (number != null) {
        final int signum = number.complexSign();
        return F.ZZ(signum);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }
  /**
   *
   *
   * <pre>
   * Sqrt(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the square root of <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Sqrt(4)
   * 2
   *
   * &gt;&gt; Sqrt(5)
   * Sqrt(5)
   *
   * &gt;&gt; Sqrt(5) // N
   * 2.23606797749979
   *
   * &gt;&gt; Sqrt(a)^2
   * a
   * </pre>
   *
   * <p>
   * Complex numbers:
   *
   * <pre>
   * &gt;&gt; Sqrt(-4)
   * I*2
   *
   * &gt;&gt; I == Sqrt(-1)
   * True
   *
   * &gt;&gt; N(Sqrt(2), 50)
   * 1.41421356237309504880168872420969807856967187537694
   * </pre>
   */
  public static class Sqrt extends AbstractArg1 implements INumeric {

    @Override
    public IExpr e1ObjArg(final IExpr o) {
      if (o.isInexactNumber() && !o.isZero()) {
        // the square root itself, not Exp(Log(x)/2): Sqrt(-2.0) has no real part
        return o.sqrt();
      }
      return Power(o, F.C1D2);
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      if (size != 1) {
        throw new UnsupportedOperationException();
      }
      return Math.sqrt(stack[top]);
    }

    /** {@inheritDoc} */
    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }


  /**
   *
   *
   * <pre>
   * Subtract(a, b)
   *
   * a - b
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents the subtraction of <code>b</code> from <code>a</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; 5 - 3
   * 2
   *
   * &gt;&gt; a - b // FullForm
   * "Plus(a, Times(-1, b))"
   *
   * &gt;&gt; a - b - c
   * a-b-c
   *
   * &gt;&gt; a - (b - c)
   * a-b+c
   * </pre>
   */
  private static class Subtract extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList() && ast.arg2().isList()
          && ast.arg1().argSize() != ast.arg2().argSize()) {
        // lists of different lengths, which threading could not pair: the difference stays as it
        // is
        return F.NIL;
      }
      // arg1 + (-1)*arg2
      return F.Subtract(ast.arg1(), ast.arg2());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    }
  }


  /**
   *
   *
   * <pre>
   * SubtractFrom(x, dx)
   *
   * x -= dx
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is equivalent to <code>x = x - dx</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a = 10
   * &gt;&gt; a -= 2
   * 8
   *
   * &gt;&gt; a
   * 8
   * </pre>
   */
  private static class SubtractFrom extends AddTo {

    @Override
    protected ISymbol getArithmeticSymbol() {
      return S.Subtract;
    }

    @Override
    protected IASTMutable getAST(final IExpr value) {
      return F.Plus(null, F.Negate(value));
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.SubtractFrom;
    }
  }


  /**
   *
   *
   * <pre>
   * Surd(expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the <code>n</code>-th root of <code>expr</code>. If the result is defined, it's a real
   * value.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Surd(16.0,3)
   * 2.51984
   * </pre>
   */
  private static class Surd extends AbstractArg2 implements INumeric {
    private static double doubleSurd(double val, double r) {
      if (r == 0.0d) {
        Errors.printMessage(S.Surd, "indet", F.List(F.Surd(F.num(val), F.num(r))),
            EvalEngine.get());
        return Double.NaN;
      }
      if (val < 0.0d) {
        double root = Math.floor(r);
        if (Double.isFinite(r) && Double.compare(r, root) == 0) {
          // integer type
          int iRoot = (int) root;
          if ((iRoot & 0x0001) == 0x0000) {
            // Surd is not defined for even roots of negative values.
            Errors.printMessage(S.Surd, "nonegs", F.CEmptyList, EvalEngine.get());
            return Double.NaN;
          }
          return -Math.pow(Math.abs(val), 1.0d / r);
        }
        return Double.NaN;
      }
      return Math.pow(val, 1.0d / r);
    }

    @Override
    public IExpr e2ApfloatArg(final ApfloatNum af0, final ApfloatNum af1) {
      if (af1.isZero()) {
        // Indeterminate expression `1` encountered.
        Errors.printMessage(S.Surd, "indet", F.List(F.Surd(af0, af1)), EvalEngine.get());
        return S.Indeterminate;
      }

      if (af0.isNegative()) {
        return af0.abs().pow(af1.inverse()).negate();
      }
      return af0.pow(af1.inverse());
    }

    @Override
    public IExpr e2DblArg(INum d0, INum d1) {
      double val = d0.doubleValue();
      double r = d1.doubleValue();
      double result = doubleSurd(val, r);
      if (Double.isNaN(result)) {
        // Indeterminate expression `1` encountered.
        Errors.printMessage(S.Surd, "indet", F.List(F.Surd(d0, d1)), EvalEngine.get());
        return S.Indeterminate;
      }
      return F.num(result);
    }

    @Override
    public @AllowNIL IExpr e2ObjArg(IAST ast, final IExpr base, final IExpr root) {
      if (base.isNumber() && root.isInteger()) {
        EvalEngine engine = EvalEngine.get();
        if (base.isNumber() && !base.isReal()) {
          // The parameter `1` should be real.
          return Errors.printMessage(S.Surd, "preal", F.List(base), engine);
        }
        if (root.isNumber() && !root.isInteger()) {
          // Integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.Surd, "int", ast, 2, engine);
        }
        if (root.isZero()) {
          // Indeterminate expression `1` encountered.
          Errors.printMessage(S.Surd, "indet", F.List(ast), engine);
          return S.Indeterminate;
        }
        if (base.isNegative()) {
          if (((IInteger) root).isEven()) {
            // Surd is not defined for even roots of negative values.
            Errors.printMessage(ast.topHead(), "nonegs", F.CEmptyList, engine);
            return S.Indeterminate;
          }
          return F.Times(F.CN1, Power(base.negate(), ((IInteger) root).inverse()));
        }

        if (base.isMinusOne()) {
          return F.CN1;
        }
        return Power(base, ((IInteger) root).inverse());
      }
      return F.NIL;
    }

    @Override
    public double evalReal(double[] stack, int top, int size) {
      if (size != 2) {
        throw new UnsupportedOperationException();
      }
      return doubleSurd(stack[top - 1], stack[top]);
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr base = ast.arg1();
      if (base.isComplex() || base.isComplexNumeric()) {
        return Errors.printMessage(ast.topHead(), "preal", F.list(base), engine);
      }
      IExpr arg2 = engine.evaluateNonNumeric(ast.arg2());
      if (arg2.isZero()) {
        // Indeterminate expression `1` encountered.
        Errors.printMessage(ast.topHead(), "indet", F.list(ast), engine);
        return S.Indeterminate;
      }
      if (arg2.isNumber()) {
        if (arg2.isInteger()) {
          IInteger root = (IInteger) arg2;

          if (base.isInfinity()) {
            if (root.isNegative()) {
              return F.C0;
            } else {
              return F.CInfinity;
            }
          } else if (base.isNegativeInfinity()) {
            if (root.isNegative()) {
              return F.C0;
            } else {
              return F.CNInfinity;
            }
          }
          if (base.isNegativeResult()) {
            if (root.isEven()) {
              // Surd is not defined for even roots of negative values.
              Errors.printMessage(ast.topHead(), "nonegs", F.CEmptyList, engine);
              return S.Indeterminate;
            }
            if (root.isNegative()) {
              return F.Times(F.CN1, F.Power(F.Times(F.CN1, base), F.QQ(F.CN1, root.negate())));
            } else {
              return F.Times(F.CN1, F.Power(F.Times(F.CN1, base), F.QQ(F.C1, root)));
            }
          } else if (base.isPositiveResult()) {
            if (root.isNegative()) {
              return F.Power(base, F.QQ(F.CN1, root.negate()));
            } else {
              return F.Power(base, F.QQ(F.C1, root));
            }
          }

          if (root.isNegative()) {
            if (root.isMinusOne()) {
              return F.Power(base, F.CN1);
            }
            return F.Power(F.Surd(base, root.negative()), F.CN1);
          }
        } else {
          // Integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "int", ast, 2, EvalEngine.get());
        }
      }

      return binaryOperator(ast, ast.arg1(), ast.arg2(), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NHOLDREST, Attribute.NUMERICFUNCTION);
      super.setUp(newSymbol);
    }
  }


  /**
   *
   *
   * <pre>
   * Times(a, b, ...)
   *
   * a * b * ...
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents the product of the terms <code>a, b, ...</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; 10*2
   * 20
   *
   * &gt;&gt; a * a
   * a^2
   *
   * &gt;&gt; x ^ 10 * x ^ -2
   * x^8
   *
   * &gt;&gt; {1, 2, 3} * 4
   * {4,8,12}
   *
   * &gt;&gt; Times @@ {1, 2, 3, 4}
   * 24
   *
   * &gt;&gt; IntegerLength(Times@@Range(100))
   * 158
   * </pre>
   *
   * <p>
   * <code>Times</code> has default value <code>1</code>:<br>
   *
   * <pre>
   * &gt;&gt; a /. n_. * x_ :&gt; {n, x}
   * {1,a}
   *
   * &gt;&gt; -a*b // FullForm
   * "Times(-1, a, b)"
   *
   * &gt;&gt; -(x - 2/3)
   * 2/3-x
   *
   * &gt;&gt; -x*2
   * -2 x
   *
   * &gt;&gt; -(h/2) // FullForm
   * "Times(Rational(-1,2), h)"
   *
   * &gt;&gt; x / x
   * 1
   *
   * &gt;&gt; 2*x^2 / x^2
   * 2
   *
   * &gt;&gt; 3.*Pi
   * 9.42477796076938
   *
   * &gt;&gt; Head(3 * I)
   * Complex
   *
   * &gt;&gt; Head(Times(I, 1/2))
   * Complex
   *
   * &gt;&gt; Head(Pi * I)
   * Times
   *
   * &gt;&gt; -2.123456789 * x
   * -2.123456789*x
   *
   * &gt;&gt; -2.123456789 * I
   * I*(-2.123456789)
   *
   * &gt;&gt; N(Pi, 30) * I
   * I*3.14159265358979323846264338327
   *
   * &gt;&gt; N(I*Pi, 30)
   * I*3.14159265358979323846264338327
   *
   * &gt;&gt; N(Pi * E, 30)
   * 8.53973422267356706546355086954
   *
   * &gt;&gt; N(Pi, 30) * N(E, 30)
   * 8.53973422267356706546355086954
   *
   * &gt;&gt; N(Pi, 30) * E
   * 8.53973422267356649108017774746
   *
   * &gt;&gt; N(Pi, 30) * E // Precision
   * 30
   * </pre>
   */
  public /* for steps module */ static class Times extends AbstractArgMultiple
      implements IRewrite, INumeric {
    /** Constructor for the singleton */
    public static final Times CONST = new Times();

    private static HashedOrderlessMatcherTimes TIMES_ORDERLESS_MATCHER;

    /**
     * Distribute a leading integer factor.
     *
     * @param noEvalExpression return this expression if no evaluation step was done
     * @param originalExpr the original expression which is used, if <code>
     *     noEvalExpression.isNIL()</code>
     * @return the evaluated object or <code>noEvalExpression</code>, if the distribution of an
     *         integer factor isn't possible
     */
    private static IExpr distributeLeadingFactor(IExpr noEvalExpression, IAST originalExpr) {
      IExpr expr = noEvalExpression;
      if (expr.isNIL()) {
        expr = originalExpr;
      }
      if (expr.isTimes() && expr.first().isInteger()) {
        IAST times = (IAST) expr;
        IInteger leadingFactor = (IInteger) times.arg1();

        if (leadingFactor.isMinusOne()) {
          return distributeLeadingFactorCN1(noEvalExpression, times);
        } else {
          return distributeLeadingFactorModulus(noEvalExpression, times, leadingFactor);
        }
      }
      return noEvalExpression;
    }

    /**
     * Distribute a leading factor <code>-1</code> to <code>Plus(...)</code> terms of the <code>
     * times</code> expression if possible. <b>Example:</b> <code>-a*(2-x)</code> distribute leading
     * factor <code>-1</code> to the <code>Plus(...)</code> expression <code>(2-x)</code> returns
     * <code>a*(-2+x)</code>
     *
     * @param noEvalExpr return this expression if no evaluation step was done
     * @param times the <code>Times(...)</code> AST
     * @return the evaluated object or <code>noEvalExpression</code>, if the distribution of an
     *         integer factor isn't possible
     */
    private static @AllowNIL IExpr distributeLeadingFactorCN1(IExpr noEvalExpr, IAST times) {
      IASTAppendable result = F.NIL;
      for (int i = 2; i < times.size(); i++) {
        final IExpr arg = times.get(i);
        if (arg.isPlus()) {
          IAST plus = (IAST) arg;
          if (AbstractFunctionEvaluator.isNegativeWeighted(plus, true)) {
            IExpr temp =
                EvalEngine.get().evaluate(plus.mapThread(F.binaryAST2(Times, CN1, F.Slot1), 2));
            result = times.copyAppendable();
            result.set(i, temp);
            result.remove(1);
            return result;
          }
        }
      }
      return noEvalExpr;
    }

    /**
     * Distribute a leading integer factor over the integer powers if available. Example: <code>
     * 12*2^x*3^y</code> distribute leading factor <code>12 == 2*2*3</code> to the Power expressions
     * <code>2^(2+x)*3^(1+y)</code>
     *
     * @param noEvalExpression return this expression if no evaluation step was done
     * @param times the <code>Times(...)</code> AST
     * @param leadingFactor the first factor in <code>Times(...)</code>
     * @return the evaluated object or <code>noEvalExpression</code>, if the distribution of an
     *         integer factor isn't possible
     */
    private static @AllowNIL IExpr distributeLeadingFactorModulus(IExpr noEvalExpression, IAST times,
        IInteger leadingFactor) {
      boolean negative = false;
      if (leadingFactor.isNegative()) {
        leadingFactor = leadingFactor.negate();
        negative = true;
      }
      IASTAppendable result = F.NIL;
      for (int i = 2; i < times.size(); i++) {
        final IExpr arg = times.get(i);
        if (arg.isPower() && arg.base().isInteger() && !arg.exponent().isNumber()) {
          IInteger powArg1 = (IInteger) arg.base();
          if (powArg1.isPositive()) {
            IInteger mod = F.C0;
            int count = 0;
            while (!leadingFactor.isZero()) {
              mod = leadingFactor.mod(powArg1);
              if (mod.isZero()) {
                count++;
                leadingFactor = leadingFactor.div(powArg1);
              } else {
                break;
              }
            }
            if (count > 0) {
              if (result.isNIL()) {
                result = times.copyAppendable();
              }
              result.set(i, F.Power(arg.base(), F.Plus(F.ZZ(count), arg.exponent())));
            }
          }
        }
      }
      if (result.isPresent()) {
        if (negative) {
          leadingFactor = leadingFactor.negate();
        }
        result.set(1, leadingFactor);
        if (leadingFactor.isMinusOne()) {
          return distributeLeadingFactorCN1(result, result);
        }
        return result;
      }
      return noEvalExpression;
    }

    private static @AllowNIL IExpr eInfinity(IAST inf, IExpr o1) {
      if (o1.isUnderflow()) {
        // Indeterminate expression `1` encountered.
        Errors.printMessage(S.Infinity, "indet", F.list(F.Times(inf, o1)), EvalEngine.get());
        return S.Indeterminate;
      }
      if (o1.isOverflow()) {
        // a magnitude beyond the range keeps the direction
        return inf;
      }
      if (inf.isComplexInfinity()) {
        if (o1.isZero()) {
          return S.Indeterminate;
        }
        return F.CComplexInfinity;
      }
      if (inf.isInfinity()) {
        if (o1.isInfinity()) {
          return F.CInfinity;
        }
        if (o1.isNegativeInfinity()) {
          return F.CNInfinity;
        }
        if (o1.isComplexInfinity()) {
          return F.CComplexInfinity;
        }
        if (!o1.isZero()) {
          if (o1.isNegativeResult()) {
            return F.CNInfinity;
          }
          if (o1.isPositiveResult()) {
            return F.CInfinity;
          }
        }
      }
      if (inf.isNegativeInfinity()) {
        if (o1.isInfinity()) {
          return F.CNInfinity;
        }
        if (o1.isNegativeInfinity()) {
          return F.CInfinity;
        }
        if (o1.isComplexInfinity()) {
          return F.CComplexInfinity;
        }
        if (!o1.isZero()) {
          if (o1.isNegativeResult()) {
            return F.CInfinity;
          }
          if (o1.isPositiveResult()) {
            return F.CNInfinity;
          }
        }
      }
      if (inf.isAST1()) {
        if (o1.isNumber()) {
          return DirectedInfinity.timesInf(inf, o1);
        }
        if (o1.isDirectedInfinity() && o1.isAST1()) {
          return F.eval(F.DirectedInfinity(F.Times(inf.first(), o1.first())));
        }
        // symbolic complex factor whose Re/Im parts are real-valued
        IExpr temp = DirectedInfinity.timesInfSymbolic(inf, o1);
        if (temp.isPresent()) {
          return temp;
        }
      }
      return F.NIL;
    }

    /**
     * Return <code>0</code> if <code>zeroArg</code> is an exact number or <code>otherArg</code>
     * contains no quantity or infinity expression.
     * 
     * @param zeroArg {@link IExpr#isZero()} returns true for this expression
     * @param otherArg the second argument of the multiplication
     * @param swappedArgs if <code>true</code> the arguments <code>zeroArg</code> and
     *        <code>otherArg</code> are swapped in the original expression
     * @return
     */
    private static @AllowNIL IExpr evalZeroTimesX(final IExpr zeroArg, final IExpr otherArg,
        boolean swappedArgs) {
      if (otherArg.isQuantity()) {
        return F.Quantity(F.C0, ((IAST) otherArg).arg2());
      }
      if (SymbolicArrayUtil.isArrayValued(otherArg)) {
        // multiplying an array by 0 gives the zero array of the same shape, not the scalar 0
        IAST dimensions = SymbolicArrayUtil.tensorDimensions(otherArg, EvalEngine.get());
        if (dimensions.isPresent()) {
          return SymbolicArrayUtil.zeros(dimensions);
        }
        return F.NIL;
      }
      if (otherArg.isDirectedInfinity() || otherArg.isIndeterminate()) {
        if (otherArg.isDirectedInfinity()) {
          IASTMutable messageAST =
              swappedArgs ? F.Times(otherArg, zeroArg) : F.Times(zeroArg, otherArg);
          // Indeterminate expression `1` encountered.
          Errors.printMessage(S.Infinity, "indet", F.list(messageAST), EvalEngine.get());
        }
        return S.Indeterminate;
      }
      if (zeroArg.isExactNumber()) {
        return F.C0;
      }
      if (zeroArg.equals(F.CD0)) {
        // the machine zero times a symbolic factor is the machine zero
        return F.CD0;
      }
      return F.NIL;
    }

    private static HashedOrderlessMatcherTimes initTimesHashMatcher() {
      HashedOrderlessMatcherTimes timesMatcher = new HashedOrderlessMatcherTimes();
      timesMatcher.defineHashRule(new HashedPatternRulesLog( //
          Log(x_), //
          Log(y_)));

      // Sin(x)*Cot(x) -> Cos(x)
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Sin(x_), //
          F.Cot(x_), //
          F.Cos(x)));
      // Sin(x)*Csc(x) -> 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Sin(x_), //
          F.Csc(x_), //
          F.C1));

      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Tan(x_), //
          F.Cot(x_), //
          F.C1));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Cos(x_), //
          F.Sec(x_), //
          F.C1));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Cos(x_), //
          F.Tan(x_), //
          F.Sin(x)));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Csc(x_), //
          F.Tan(x_), //
          F.Sec(x)));
      // Cot(x)*Sec(x) -> Csc(x)
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Cot(x_), //
          F.Sec(x_), //
          F.Csc(x)));
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Csc(x_), F.m_), //
          F.Power(F.Cot(x_), F.n_DEFAULT), //
          F.Condition(F.Times(F.Power(F.Csc(S.x), F.Plus(S.m, S.n)), F.Power(F.Cos(S.x), S.n)),
              F.And(F.Not(F.NumberQ(S.m)), F.IntegerQ(S.n), F.Greater(S.n, F.C0)))));
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Sec(x_), F.m_), //
          F.Power(F.Tan(x_), F.n_DEFAULT), //
          F.Condition(F.Times(F.Power(F.Sec(S.x), F.Plus(S.m, S.n)), F.Power(F.Sin(S.x), S.n)),
              F.And(F.Not(F.NumberQ(S.m)), F.IntegerQ(S.n), F.Greater(S.n, F.C0)))));
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Csch(x_), F.m_), //
          F.Power(F.Coth(x_), F.n_DEFAULT), //
          F.Condition(F.Times(F.Power(F.Csch(S.x), F.Plus(S.m, S.n)), F.Power(F.Cosh(S.x), S.n)),
              F.And(F.Not(F.NumberQ(S.m)), F.IntegerQ(S.n), F.Greater(S.n, F.C0)))));
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Sech(x_), F.m_), //
          F.Power(F.Tanh(x_), F.n_DEFAULT), //
          F.Condition(F.Times(F.Power(F.Sech(S.x), F.Plus(S.m, S.n)), F.Power(F.Sinh(S.x), S.n)),
              F.And(F.Not(F.NumberQ(S.m)), F.IntegerQ(S.n), F.Greater(S.n, F.C0)))));
      // ProductLog(x_)*E^ProductLog(x_) = x
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.ProductLog(x_), //
          F.Power(S.E, F.ProductLog(x_)), //
          x));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Gamma(x_), //
          F.Gamma(F.Plus(F.C1, F.Times(F.CN1, x_))), //
          // Pi*Csc(x*Pi)
          F.Times(S.Pi, F.Csc(F.Times(x, S.Pi)))));
      // Gamma(x)*Gamma(y) -> Pi*Csc(x*Pi) /; x+y == 1 - the reflection formula for literal
      // rational arguments. The structural rule above cannot match them, because e.g. 3/4 is an
      // atom and not Plus(1, Times(-1, 1/4)); it used to be hardcoded for the pair (1/4, 3/4).
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Gamma(x_), //
          F.Gamma(y_), //
          F.Times(S.Pi, F.Csc(F.Times(x, S.Pi))), //
          F.And(F.Element(x, S.Rationals), F.Equal(F.Plus(x, y), F.C1)), true));


      // Sin(x_)^2/(1-Cos(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Sin(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Cos(x_), F.C2))), F.CN1), //
          F.C1));
      // (1-Cos(x_)^2) * Csc(x_)^2 = 1 ; 1/Sin(x)^2 arrives canonicalized as Csc(x)^2
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Cos(x_), F.C2))), //
          F.Power(F.Csc(x_), F.C2), //
          F.C1));

      // Cos(x_)^2/(1-Sin(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Cos(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Sin(x_), F.C2))), F.CN1), //
          F.C1));
      // (1-Sin(x_)^2) * Sec(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Sin(x_), F.C2))), //
          F.Power(F.Sec(x_), F.C2), //
          F.C1));

      // Sech(x_)^2/(1-Tanh(x_)^2 ) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Sech(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Tanh(x_), F.C2))), F.CN1), //
          F.C1));
      // (1-Tanh(x_)^2) * Cosh(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Tanh(x_), F.C2))), //
          F.Power(F.Cosh(x_), F.C2), //
          F.C1));

      // Tanh(x_)^2/(1-Sech(x_)^2 ) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Tanh(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Sech(x_), F.C2))), F.CN1), //
          F.C1));
      // (1-Sech(x_)^2) * Coth(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Times(F.CN1, F.Power(F.Sech(x_), F.C2))), //
          F.Power(F.Coth(x_), F.C2), //
          F.C1));

      // Cos(2*x_)/(1-2*Sin(x)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Cos(F.Times(F.C2, x_)), //
          F.Power(F.Plus(F.C1, F.Times(F.CN2, F.Power(F.Sin(x_), F.C2))), F.CN1), //
          F.C1));
      // (1-2*Sin(x)^2) * Sec(2*x_) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Times(F.CN2, F.Power(F.Sin(x_), F.C2))), //
          F.Sec(F.Times(F.C2, x_)), //
          F.C1));

      // Cos(2*x_)/(-1+2*Cos(x)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Cos(F.Times(F.C2, x_)), //
          F.Power(F.Plus(F.CN1, F.Times(F.C2, F.Power(F.Cos(x_), F.C2))), F.CN1), //
          F.C1));
      // (-1+2*Cos(x)^2) * Sec(2*x_) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.CN1, F.Times(F.C2, F.Power(F.Cos(x_), F.C2))), //
          F.Sec(F.Times(F.C2, x_)), //
          F.C1));

      // Sec(x_)^2/(1+Tan(x_)^2 ) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Sec(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Power(F.Tan(x_), F.C2)), F.CN1), //
          F.C1));
      // (1+Tan(x_)^2) * Cos(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Power(F.Tan(x_), F.C2)), //
          F.Power(F.Cos(x_), F.C2), //
          F.C1));

      // Csc(x_)^2/(1+Cot(x_)^2 ) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Csc(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Power(F.Cot(x_), F.C2)), F.CN1), //
          F.C1));
      // (1+Cot(x_)^2) * Sin(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Power(F.Cot(x_), F.C2)), //
          F.Power(F.Sin(x_), F.C2), //
          F.C1));

      // Tan(x_)^2/(-1+Sec(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Tan(x_), F.C2), //
          F.Power(F.Plus(F.CN1, F.Power(F.Sec(x_), F.C2)), F.CN1), //
          F.C1));
      // (-1+Sec(x_)^2) * Cot(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.CN1, F.Power(F.Sec(x_), F.C2)), //
          F.Power(F.Cot(x_), F.C2), //
          F.C1));

      // Cot(x_)^2/(-1+Csc(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Cot(x_), F.C2), //
          F.Power(F.Plus(F.CN1, F.Power(F.Csc(x_), F.C2)), F.CN1), //
          F.C1));
      // (-1+Csc(x_)^2) * Tan(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.CN1, F.Power(F.Csc(x_), F.C2)), //
          F.Power(F.Tan(x_), F.C2), //
          F.C1));

      // Sinh(x_)^2/(-1+Cosh(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Sinh(x_), F.C2), //
          F.Power(F.Plus(F.CN1, F.Power(F.Cosh(x_), F.C2)), F.CN1), //
          F.C1));
      // (-1+Cosh(x_)^2) * Csch(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.CN1, F.Power(F.Cosh(x_), F.C2)), //
          F.Power(F.Csch(x_), F.C2), //
          F.C1));

      // Cosh(x_)^2/(1+Sinh(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Cosh(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Power(F.Sinh(x_), F.C2)), F.CN1), //
          F.C1));
      // (1+Sinh(x_)^2) * Sech(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Power(F.Sinh(x_), F.C2)), //
          F.Power(F.Sech(x_), F.C2), //
          F.C1));

      // Coth(x_)^2/(1+Csch(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Coth(x_), F.C2), //
          F.Power(F.Plus(F.C1, F.Power(F.Csch(x_), F.C2)), F.CN1), //
          F.C1));
      // (1+Csch(x_)^2) * Tanh(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Power(F.Csch(x_), F.C2)), //
          F.Power(F.Tanh(x_), F.C2), //
          F.C1));

      // Csch(x_)^2/(-1+Coth(x_)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Power(F.Csch(x_), F.C2), //
          F.Power(F.Plus(F.CN1, F.Power(F.Coth(x_), F.C2)), F.CN1), //
          F.C1));
      // (-1+Coth(x_)^2) * Sinh(x_)^2 = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.CN1, F.Power(F.Coth(x_), F.C2)), //
          F.Power(F.Sinh(x_), F.C2), //
          F.C1));

      // Cosh(2*x_)/(1+2*Sinh(x)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Cosh(F.Times(F.C2, x_)), //
          F.Power(F.Plus(F.C1, F.Times(F.C2, F.Power(F.Sinh(x_), F.C2))), F.CN1), //
          F.C1));
      // (1+2*Sinh(x)^2) * Sech(2*x_) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.C1, F.Times(F.C2, F.Power(F.Sinh(x_), F.C2))), //
          F.Sech(F.Times(F.C2, x_)), //
          F.C1));

      // Cosh(2*x_)/(-1+2*Cosh(x)^2) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Cosh(F.Times(F.C2, x_)), //
          F.Power(F.Plus(F.CN1, F.Times(F.C2, F.Power(F.Cosh(x_), F.C2))), F.CN1), //
          F.C1));
      // (-1+2*Cosh(x)^2) * Sech(2*x_) = 1
      timesMatcher.defineHashRule(new HashedPatternRulesTimesPower( //
          F.Plus(F.CN1, F.Times(F.C2, F.Power(F.Cosh(x_), F.C2))), //
          F.Sech(F.Times(F.C2, x_)), //
          F.C1));

      // TODO: HACK useOnlyEqualFactors = true in the following rules,
      // to avoid stack overflow in integration rules.
      // If true use only rules where both factors are equal,
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Sin(x_), //
          F.Sec(x_), //
          F.Tan(x)));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Cos(x_), //
          F.Csc(x_), //
          F.Cot(x)));

      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Cosh(x_), //
          F.Tanh(x_), //
          F.Sinh(x)));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Coth(x_), //
          F.Sinh(x_), //
          F.Cosh(x)));

      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Csch(x_), //
          F.Tanh(x_), //
          F.Sech(x)));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Coth(x_), //
          F.Sech(x_), //
          F.Csch(x)));

      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Sech(x_), //
          F.Sinh(x_), //
          F.Tanh(x)));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Sech(x_), //
          F.Cosh(x_), //
          F.C1));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Csch(x_), //
          F.Sinh(x_), //
          F.C1));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Cosh(x_), //
          F.Csch(x_), //
          F.Coth(x)));
      timesMatcher.defineHashRule(new HashedPatternRulesTimes( //
          F.Coth(x_), //
          F.Tanh(x_), //
          F.C1));
      return timesMatcher;
    }

    public Times() {}

    @Override
    public IExpr e2ComArg(final IComplex c0, final IComplex c1) {
      return c0.multiply(c1);
    }

    @Override
    public IExpr e2DblArg(final INum d0, final INum d1) {
      return multiplyReal(d0, d1);
    }

    private static INum multiplyReal(final INum d0, final INum d1) {
      return MachineUnderflow.checkProduct(d0, d1, d0.multiply(d1));
    }

    /**
     * The product of the machine numbers of <code>ast</code>, multiplied with a separate binary
     * exponent: a partial product which underflows doesn't make the product <code>0.0</code>, as
     * in <code>1.0*^-200*1.0*^-200*1.0*^250</code>. A product below the normal machine numbers is
     * a machine underflow of the whole product.
     *
     * @return {@link F#NIL} if a factor is no finite machine number which isn't zero, or the product
     *         is above the double range
     */
    public static @AllowNIL IExpr machineRealProduct(final IAST ast) {
      if (ast.argSize() < 3) {
        return F.NIL;
      }
      double mantissa = 1.0;
      long exponent = 0L;
      for (int i = 1; i < ast.size(); i++) {
        if (!(ast.get(i) instanceof Num)) {
          return F.NIL;
        }
        final double factor = ((Num) ast.get(i)).doubleValue();
        if (factor == 0.0 || !Double.isFinite(factor)) {
          return F.NIL;
        }
        // both lie in [1, 2) in magnitude after scaling, a subnormal factor in (0, 2)
        final int factorExponent = Math.getExponent(factor);
        mantissa *= Math.scalb(factor, -factorExponent);
        exponent += factorExponent;
        final int mantissaExponent = Math.getExponent(mantissa);
        mantissa = Math.scalb(mantissa, -mantissaExponent);
        exponent += mantissaExponent;
      }
      if (exponent > Double.MAX_EXPONENT) {
        return F.NIL;
      }
      final double product =
          Math.scalb(mantissa, (int) Math.max(exponent, Double.MIN_EXPONENT - 60L));
      if (MachineUnderflow.isBelowNormal(product)) {
        EvalEngine.get().machineUnderflow().report(ast, product == 0.0);
      }
      return F.num(product);
    }

    @Override
    public IExpr e2DblComArg(final IComplexNum d0, final IComplexNum d1) {
      return MachineUnderflow.checkProduct(d0, d1, d0.multiply(d1));
    }

    @Override
    public IExpr e2FraArg(final IFraction f0, final IFraction f1) {
      return f0.mul(f1);
    }

    @Override
    public IExpr e2IntArg(final IInteger i0, final IInteger i1) {
      return i0.multiply(i1);
    }

    @Override
    public @AllowNIL IExpr e2ObjArg(IAST ast, final IExpr arg1, final IExpr arg2) {
      // Fast path: handle zeros and ones
      if (arg1.isZero())
        return evalZeroTimesX(arg1, arg2, false);
      if (arg2.isZero())
        return evalZeroTimesX(arg2, arg1, true);
      if (arg1.isOne())
        return arg2;
      if (arg2.isOne())
        return arg1;
      if (arg1 == arg2 || arg1.equals(arg2))
        return F.Power(arg1, C2);

      // Fast path: handle numeric overflows
      if (arg1 instanceof INum && arg2.isOverflow())
        return arg2;
      if (arg2 instanceof INum && arg1.isOverflow())
        return arg1;

      // Fast path: both numbers or symbol/atom combinations
      if ((arg1.isNumber() && arg2.isNumber()) || (arg1.isSymbol() && arg2.isAtom())
          || (arg2.isSymbol() && arg1.isAtom())) {
        return F.NIL;
      }

      // Handle special headIDs for arg1
      int arg1Ordinal = arg1.headID();
      if (arg1Ordinal >= ID.DirectedInfinity) {
        switch (arg1Ordinal) {
          case ID.DirectedInfinity:
            if (arg1.isDirectedInfinity()) {
              IExpr temp = eInfinity((IAST) arg1, arg2);
              if (temp.isPresent())
                return temp;
            }
            break;
          case ID.Underflow:
            if (arg1.isUnderflow()) {
              if (arg2.isNumericFunction()) {
                // a factor below the range of numbers: an inexact product is zero
                if (arg2.isInexactNumber())
                  return Arithmetic.Power.underflowTimes((INumber) arg2);
                if (EvalEngine.get().isNumericMode())
                  return F.CD0;
                return arg1;
              }
              if (arg2.isOverflow())
                return S.Indeterminate;
            }
            break;
          case ID.Overflow:
            if (arg1.isOverflow()) {
              if (arg2.isNumericFunction())
                return arg1;
              if (arg2.isUnderflow())
                return S.Indeterminate;
            }
            break;
          case ID.Interval:
            if (arg1.isInterval()) {
              if (arg2.isInterval())
                return IntervalSym.times((IAST) arg1, (IAST) arg2);
              if (arg2.isRealResult())
                return IntervalSym.times(arg2, (IAST) arg1);
              return F.NIL;
            }
            break;
          case ID.IntervalData:
            if (arg1.isIntervalData()) {
              if (arg2.isIntervalData())
                return IntervalDataSym.times((IAST) arg1, (IAST) arg2);
              if (arg2.isRealResult())
                return IntervalDataSym.times(arg2, (IAST) arg1);
              return F.NIL;
            }
            break;
          case ID.Power:
            if (arg1.size() == 3) {
              IExpr power0Base = arg1.base();
              IExpr power0Exponent = arg1.exponent();
              if (arg1.equalsAt(1, arg2)) {
                if ((power0Exponent.isNumber() && !arg2.isRational())
                    || !power0Exponent.isNumber()) {
                  return F.Power(arg2, power0Exponent.inc());
                }
              }
              if (!arg2.isPower() && !arg2.isNumber()) {
                IExpr temp = ConstantRadicals.times(power0Base, power0Exponent, arg2, F.C1);
                if (temp.isPresent()) {
                  return temp;
                }
              }
              if (arg2.isPower()) {
                IExpr power1Base = arg2.base();
                IExpr power1Exponent = arg2.exponent();
                IExpr temp =
                    timesPowerPower(power0Base, power0Exponent, power1Base, power1Exponent);
                if (temp.isPresent())
                  return temp;
              }
            }
            break;
          case ID.SeriesData:
            if (arg1 instanceof ASTSeriesData) {
              ASTSeriesData product = ((ASTSeriesData) arg1).timesExpr(arg2);
              // keep an explicit symbolic product for a factor which cannot be expanded, such as a
              // branch discriminator (-1)^Floor[...Arg[x-x0]...]
              return product == null ? F.NIL : product;
            }
            break;
          default:
        }
      }

      // Handle special headIDs for arg2
      int arg2Ordinal = arg2.headID();
      if (arg2Ordinal >= ID.DirectedInfinity) {
        switch (arg2Ordinal) {
          case ID.DirectedInfinity:
            if (arg2.isDirectedInfinity()) {
              IExpr temp = eInfinity((IAST) arg2, arg1);
              if (temp.isPresent())
                return temp;
            }
            break;
          case ID.Underflow:
            if (arg2.isUnderflow()) {
              if (arg1.isNumericFunction()) {
                // a factor below the range of numbers: an inexact product is zero
                if (arg1.isInexactNumber())
                  return Arithmetic.Power.underflowTimes((INumber) arg1);
                if (EvalEngine.get().isNumericMode())
                  return F.CD0;
                return arg2;
              }
              if (arg1.isOverflow())
                return S.Indeterminate;
            }
            break;
          case ID.Overflow:
            if (arg2.isOverflow()) {
              if (arg1.isNumericFunction())
                return arg2;
              if (arg1.isUnderflow())
                return S.Indeterminate;
            }
            break;
          case ID.Interval:
            if (arg2.isInterval()) {
              if (arg1.isInterval())
                return IntervalSym.times((IAST) arg1, (IAST) arg2);
              return IntervalSym.times(arg1, (IAST) arg2);
            }
            if (arg1.isRealResult())
              return IntervalSym.times(arg1, (IAST) arg2);
            return F.NIL;
          case ID.IntervalData:
            if (arg2.isIntervalData()) {
              if (arg1.isRealResult())
                return IntervalDataSym.times(arg1, (IAST) arg2);
              return F.NIL;
            }
            break;
          case ID.Plus:
            if (arg1.isFraction() && arg2.isPlus() && arg1.isNegative()) {
              return F.Times(arg1.negate(), arg2.negate());
            }
            break;
          case ID.Power:
            if (arg2.size() == 3) {
              IExpr power1Base = arg2.base();
              IExpr power1Exponent = arg2.exponent();
              IExpr temp = timesArgPower(arg1, power1Base, power1Exponent);
              if (temp.isPresent())
                return temp;
            }
            break;
          case ID.Log:
            if (arg1.isReal() && arg2.isLog() && arg1.isNegative() && arg2.first().isFraction()) {
              IFraction f = (IFraction) arg2.first();
              if (f.isPositive() && f.isLT(F.C1)) {
                return arg1.negate().times(F.Log(f.inverse()));
              }
            }
            break;
          case ID.SeriesData:
            if (arg2 instanceof ASTSeriesData) {
              ASTSeriesData product = ((ASTSeriesData) arg2).timesExpr(arg1);
              // keep an explicit symbolic product for a factor which cannot be expanded, such as a
              // branch discriminator (-1)^Floor[...Arg[x-x0]...]
              return product == null ? F.NIL : product;
            }
            break;
          default:
        }
      }

      if (arg1.isAST(S.QuantityArray, 3) || arg2.isAST(S.QuantityArray, 3)) {
        // an array of quantities multiplies element-wise
        IExpr quantityArrayResult =
            QuantityFunctions.quantityArrayArithmetic(F.Times(arg1, arg2), EvalEngine.get());
        if (quantityArrayResult.isPresent()) {
          return quantityArrayResult;
        }
      }
      // Quantities: a non-quantity factor is absorbed into the magnitude
      if (arg1.isQuantity()) {
        if (arg2.isQuantity()) {
          return QuantityOps.times((IAST) arg1, (IAST) arg2, EvalEngine.get());
        }
        return QuantityOps.timesScalar((IAST) arg1, arg2, EvalEngine.get());
      }
      if (arg2.isQuantity()) {
        return QuantityOps.timesScalar((IAST) arg2, arg1, EvalEngine.get());
      }

      return F.NIL;
    }

    @Override
    public IExpr eComIntArg(final IComplex c0, final IInteger i1) {
      return c0.multiply(F.CC(i1));
    }

    @Override
    public double evalReal(final double[] stack, final int top, final int size) {
      double result = 1;
      for (int i = top - size + 1; i < top + 1; i++) {
        result *= stack[i];
      }
      return result;
    }

    /**
     * <code>Infinity*a*b</code> without the factors whose sign the assumptions decide:
     * <code>Infinity*a</code> for <code>b&gt;0</code>.
     *
     * @return {@link F#NIL} if there is no such factor
     */
    private static @AllowNIL IExpr infinityTimesKnownSigns(IAST times) {
      if (!times.arg1().isInfinity() && !times.arg1().isNegativeInfinity()) {
        return F.NIL;
      }
      boolean negative = times.arg1().isNegativeInfinity();
      final IASTAppendable rest = F.TimesAlloc(times.argSize());
      rest.append(times.arg1());
      for (int i = 2; i < times.size(); i++) {
        final IExpr factor = times.get(i);
        if (factor.isNegativeResult()) {
          negative = !negative;
        } else if (!factor.isPositiveResult()) {
          rest.append(factor);
        }
      }
      if (rest.argSize() == times.argSize()) {
        return F.NIL;
      }
      rest.set(1, negative ? F.CNInfinity : F.CInfinity);
      return rest.oneIdentity1();
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      final int size = ast.size();
      if (ast.head() != S.Times) {
        // Times has no operator form, so Times(a,b)[x,y] does not mean "multiply x and y".
        // Evaluation arrives here all the same, because AbstractAST#evaluate() dispatches on
        // topHead(), which looks through nested heads so that Derivative(1)[f] can work. Without
        // this the outer arguments are multiplied as though the head were the plain symbol and
        // (2*Sqrt(5))[3,4] answers 12. The two
        // branches below already made this test for one and two arguments.
        return F.NIL;
      }
      if (size == 1) {
        if (ast.head() == S.Times) {
          return F.C1;
        }
        return F.NIL;
      }
      if (size == 2) {
        // OneIdentity ?
        return (ast.head() == S.Times) ? ast.arg1() : F.NIL;
      }
      if (ast.exists(SymbolicArrayUtil::isArrayValued)) {
        // an array valued factor has to be handled before TimesOp collects the factors, which
        // would turn 0*array into the scalar 0 instead of the zero array
        IExpr arrayResult = SymbolicArrayFunctions.timesSymbolicArrays(ast, engine);
        if (arrayResult.isPresent()) {
          return arrayResult;
        }
      }
      if (ast.exists(AlgebraicNumberField::isObject)) {
        // objects of one number field multiply in that field
        IExpr algebraicResult = AlgebraicNumberField.times(ast, engine);
        if (algebraicResult.isPresent()) {
          return algebraicResult;
        }
      }
      if (ast.exists(x -> AroundFunctions.isAround(x))) {
        // uncertainties propagate through the product, and this must happen before equal factors
        // are collected into a power - see AroundFunctions#times
        IExpr aroundResult = AroundFunctions.times(ast, engine);
        if (aroundResult.isPresent()) {
          return aroundResult;
        }
      }
      if (ast.exists(x -> AroundFunctions.isVectorAround(x))) {
        IExpr vectorResult = AroundFunctions.timesVectorAround(ast, engine);
        if (vectorResult.isPresent()) {
          return vectorResult;
        }
      }
      if (ast.exists(x -> x instanceof IDataExpr)) {
        IExpr dataResult = dataArithmetic(ast, engine);
        if (dataResult.isPresent()) {
          return dataResult;
        }
        if (size == 3) {
          // in relaxed syntax mode DateObject(...)("Day") parses as an implicit multiplication;
          // a date or time object multiplied by a string can only be meant as a property access
          IExpr dateResult = DateTimeFunctions.timesDateObject(ast);
          if (dateResult.isPresent()) {
            return dateResult;
          }
        }
      }
      if (size > 3 && ast.arg1().isAST(S.DirectedInfinity, 2) && engine.getAssumptions() != null) {
        final IExpr infinity = infinityTimesKnownSigns(ast);
        if (infinity.isPresent()) {
          return infinity;
        }
      }
      if (ast.isUniform(UniformFlags.REAL)) {
        final IExpr machineProduct = machineRealProduct(ast);
        if (machineProduct.isPresent()) {
          return machineProduct;
        }
        INum numResult = (INum) ast.arg1();
        for (int i = 2; i < ast.size(); i++) {
          numResult = multiplyReal(numResult, (INum) ast.get(i));
        }
        return numResult;
      }
      if (ast.isUniform(UniformFlags.NUMBER)) {
        final IExpr zero = zeroProduct(ast);
        if (zero.isPresent()) {
          return zero;
        }
        INumber numResult = (INumber) ast.arg1();
        for (int i = 2; i < ast.size(); i++) {
          numResult = numResult.times((INumber) ast.get(i));
        }
        return numResult;
      }
      IExpr timesOP = TimesOp.getProductNIL(ast);
      if (timesOP.isPresent()) {
        if (!timesOP.isTimes()) {
          return timesOP;
        }
        if (timesOP.size() <= 2) {
          return timesOP;
        }
        ast = (IAST) timesOP;
      }
      if (size > 2 && !engine.isNumericMode()) {
        IAST temp = evaluateHashsRepeated(ast, engine);
        if (temp.isPresent()) {
          return temp.oneIdentity1();
        }
      }
      if (ast.hasFlag(Flag.CONTAINS_NUMERIC_ARG)) {
        IAST temp = engine.evalArgsOrderlessN(ast);
        if (temp.isPresent()) {
          // reassign because of resorted arguments
          ast = temp;
        }
      }

      return evaluateTimesOp(ast, engine).orElse(timesOP);
    }

    // public method for steps module
    public @AllowNIL IExpr evaluateTimesOp(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int size = ast.size();
      if (size == 3) {
        // if ((ast1.arg1().isNumeric() || ast1.arg1().isOne() || ast1.arg1().isMinusOne())
        if ((arg1.isOne() || arg1.isMinusOne()) && ast.arg2().isPlus()) {
          if (arg1.isOne()) {
            return ast.arg2();
          }
          // distribute the number over the sum:
          return ast.arg2().mapThread(F.Times(arg1, F.Slot1), 2);
        }
        final IExpr arg2 = ast.arg2();
        // distributeLeadingFactor() returns its first argument unchanged if it cannot distribute,
        // so falling back to it is the same as evaluating the product a second time
        final IExpr binary = binaryOperator(ast, arg1, arg2, engine);
        final IExpr temp = distributeLeadingFactor(binary, ast);
        return temp.isPresent() ? temp : binary;
      }

      if (size > 3) {
        final ISymbol sym = ast.topHead();
        IASTAppendable result = F.NIL;
        IExpr tempArg1 = arg1;
        boolean evaled = false;
        int i = 2;

        IAST argsRemovedTimes = ast;
        // true if args are removed from original Times ast
        boolean isArgsRemovedTimes = false;
        while (i < argsRemovedTimes.size()) {

          IExpr binaryResult =
              binaryOperator(argsRemovedTimes, tempArg1, argsRemovedTimes.get(i), engine);

          if (binaryResult.isNIL()) {

            for (int j = i + 1; j < argsRemovedTimes.size(); j++) {
              binaryResult =
                  binaryOperator(argsRemovedTimes, tempArg1, argsRemovedTimes.get(j), engine);

              if (binaryResult.isPresent()) {
                evaled = true;
                tempArg1 = binaryResult;
                if (isArgsRemovedTimes) {
                  ((IASTAppendable) argsRemovedTimes).remove(j);
                } else {
                  // creates an IASTAppendable
                  argsRemovedTimes = argsRemovedTimes.splice(j);
                  isArgsRemovedTimes = true;
                }
                break;
              }
            }

            if (binaryResult.isNIL()) {
              if (result.isNIL()) {
                result = F.ast(sym, argsRemovedTimes.size() - i + 1);
              }
              result.append(tempArg1);
              if (i == argsRemovedTimes.argSize()) {
                result.append(argsRemovedTimes.get(i));
              } else {
                tempArg1 = argsRemovedTimes.get(i);
              }
              i++;
            }

          } else {
            evaled = true;
            tempArg1 = binaryResult;

            if (i == argsRemovedTimes.argSize()) {
              if (result.isNIL()) {
                result = F.ast(sym, argsRemovedTimes.size() - i + 1);
              }
              result.append(tempArg1);
            }

            i++;
          }
        }

        if (evaled && result.isPresent()) {
          if (sym.hasOneIdentityAttribute() && result.size() > 1) {
            return result.oneIdentity0();
          }

          return distributeLeadingFactor(result, F.NIL);
        }
        return distributeLeadingFactor(F.NIL, argsRemovedTimes);
      }

      // if (engine.isSymbolicMode(S.Times.getAttributes())) {
      // ast.builtinEvaled();
      // }
      return F.NIL;
    }

    /** {@inheritDoc} */
    @Override
    public HashedOrderlessMatcher getHashRuleMap() {
      return TIMES_ORDERLESS_MATCHER;
    }

    /** {@inheritDoc} */
    @Override
    public IExpr numericEval(final IAST ast, EvalEngine engine) {
      // IExpr temp = evalNumericMode(ast);
      // if (temp.isPresent()) {
      // return temp;
      // }
      return evaluate(ast, engine);
    }

    @Override
    public IExpr numericFunction(IAST ast, final EvalEngine engine) {
      if (ast.argSize() > 0) {
        final IExpr zero = zeroProduct(ast);
        if (zero.isPresent()) {
          return zero;
        }
        final IExpr machineProduct = machineRealProduct(ast);
        if (machineProduct.isPresent()) {
          return machineProduct;
        }
        IInexactNumber num = (IInexactNumber) ast.arg1();
        for (int i = 2; i < ast.size(); i++) {
          final IInexactNumber factor = (IInexactNumber) ast.get(i);
          num = MachineUnderflow.checkProduct(num, factor, num.times(factor));
        }
        return num;
      }
      return F.C1;
    }

    /**
     * The product of numbers with a zero factor and an arbitrary-precision factor: the exact zero
     * times numbers which are exact or of a precision of their own is the exact zero, and the
     * machine zero if a machine number is among them; the machine zero times real numbers is the
     * machine zero. A product of exact and machine numbers only is left to the arithmetic of the
     * numbers.
     *
     * @return {@link F#NIL} if the rules don't decide the product
     */
    private static @AllowNIL IExpr zeroProduct(IAST ast) {
      boolean exactZero = false;
      boolean machineZero = false;
      boolean machine = false;
      boolean arbitrary = false;
      boolean complex = false;
      for (int i = 1; i < ast.size(); i++) {
        final IExpr x = ast.get(i);
        if (x instanceof ApfloatNum) {
          arbitrary = true;
          final ApfloatNum number = (ApfloatNum) x;
          if (number.isMachineValue()) {
            machine = true;
            machineZero |= number.isZero();
          } else if (number.isExactValue()) {
            exactZero |= number.isZero();
          } else if (!number.isSignificanceTracked()) {
            // a zero without a precision of its own, like a machine zero in arbitrary-precision
            // mode
            machineZero |= number.isZero();
          }
        } else if (x instanceof ApcomplexNum) {
          arbitrary = true;
          complex = true;
        } else if (x instanceof Num) {
          machine = true;
          machineZero |= x.isZero();
        } else if (x instanceof ComplexNum) {
          machine = true;
          complex = true;
        } else if (x.isExactNumber()) {
          exactZero |= x.isZero();
          complex |= x.isComplex();
        } else {
          return F.NIL;
        }
      }
      if (!arbitrary) {
        return F.NIL;
      }
      if (exactZero) {
        return !machine ? F.C0 : complex ? F.NIL : F.CD0;
      }
      return machineZero && !complex ? F.CD0 : F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ONEIDENTITY, Attribute.ORDERLESS, Attribute.FLAT,
          Attribute.LISTABLE, Attribute.NUMERICFUNCTION);

      TIMES_ORDERLESS_MATCHER = Arithmetic.Times.initTimesHashMatcher();
      super.setUp(newSymbol);
    }

    /**
     * Try simplifying <code>arg1 * ( base2 ^ exponent2 )</code>
     *
     * @param arg1
     * @param base2
     * @param exponent2
     * @return
     */
    private @AllowNIL IExpr timesArgPower(final IExpr arg1, IExpr base2, IExpr exponent2) {
      final IExpr radical = arg1.isRational()
          ? ConstantRadicals.times((IRational) arg1, base2, exponent2, EvalEngine.get())
          : arg1.isComplex()
              ? ConstantRadicals.times((IComplex) arg1, base2, exponent2, EvalEngine.get())
              : arg1.isNumber() ? F.NIL : ConstantRadicals.times(arg1, F.C1, base2, exponent2);
      if (radical.isPresent()) {
        return radical;
      }
      if (arg1.isNumber() && base2.isRational() && exponent2.isFraction()) {
        if (arg1.isExactNumber() && exponent2.isNegative()) {
          // arg1_ * base2_ ^exponent2_ /; expoennt2 negative fraction; base rational; arg1
          // IRational or
          // IComplex
          IRational rat = ((INumber) arg1).rationalFactor();
          if (rat != null) {
            if (base2.equals(rat.numerator())) {
              if (rat.isNegative()) {
                rat = rat.negate();
              }
              IExpr factor = ((INumber) arg1).divide(rat.numerator());
              return F.Times(factor, F.Power(rat.numerator(), F.C1.add((IRational) exponent2)));
            }
          }
        }

        if (base2.isMinusOne()) {
          if (arg1.isImaginaryUnit()) {
            // I * power1Arg1 ^ power1Arg2 -> (-1) ^ (power1Arg2 + (1/2))
            return F.Power(-1, exponent2.plus(F.C1D2));
          }
          if (arg1.isNegativeImaginaryUnit()) {
            // (-I) * power1Arg1 ^ power1Arg2 -> (-1) * (-1) ^ (power1Arg2 + (1/2))
            return F.Times(F.CN1, F.Power(-1, exponent2.plus(F.C1D2)));
          }
        }
        if (arg1.isRational()) {
          IExpr temp = timesRationalPower((IRational) arg1, base2, exponent2);
          if (temp.isPresent()) {
            return temp;
          }
        } else if (arg1.isComplex() && ((IComplex) arg1).getRealPart().isZero()) {
          IComplex complex1 = (IComplex) arg1;
          IRational complex1Im = complex1.getImaginaryPart();
          if (!complex1Im.isOne() && !complex1Im.isMinusOne()) {
            IExpr temp = timesRationalPower(complex1Im, base2, exponent2);
            if (temp.isPresent()) {
              return F.Times(F.CI, temp);
            }
          }
        }
      }

      if (arg1.equals(base2)) {
        if (arg1.isMinusOne() && !exponent2.isNumber()) {
          return F.NIL;
        }
        if (exponent2.isNumber() && !arg1.isRational() || //
            !exponent2.isNumber()) {
          // avoid reevaluation of a root of a rational number (example: 2*Sqrt(2) )
          return F.Power(arg1, exponent2.inc());
        }
      } else if (arg1.negate().equals(base2) && base2.isPositive()) {
        if ((exponent2.isNumber() && !arg1.isRational()) || //
            !exponent2.isNumber()) {
          // avoid reevaluation of a root of a rational number (example: -2*Sqrt(2) )
          return F.Negate(F.Power(base2, exponent2.inc()));
        }
      } else if (arg1.isFraction() && base2.isFraction() && base2.isPositive()) {
        IExpr inverse = base2.inverse();
        IExpr o1negExpr = AbstractFunctionEvaluator.getPowerNegativeExpression(exponent2, true);
        if (o1negExpr.isPresent()) {
          if (arg1.equals(inverse)) {
            return F.Power(base2, F.Plus(F.CN1, exponent2));
          } else if (arg1.negate().equals(inverse)) {
            return F.Negate(F.Power(base2, F.Plus(F.CN1, exponent2)));
          }
        } else {
          if (arg1.equals(inverse)) {
            return F.Power(inverse, F.Subtract(F.C1, exponent2));
          } else if (arg1.negate().equals(inverse)) {
            return F.Negate(F.Power(inverse, F.Subtract(F.C1, exponent2)));
          }
        }
      }

      if (arg1.isRational() && !exponent2.isNumber()) {
        return timesPowerPower(arg1, F.C1, base2, exponent2);
      }
      return F.NIL;
    }

    /**
     * Evaluate <code>&lt;rational-arg1&gt; * base2 ^ exponent2</code>
     *
     * @param rationalArg1
     * @param base2
     * @param exponent2
     * @return
     */
    private @AllowNIL IExpr timesRationalPower(final IRational rationalArg1, IExpr base2, IExpr exponent2) {
      EvalEngine engine = EvalEngine.get();
      if (engine.isTogetherMode()) {
        return F.NIL;
      }
      if (exponent2.isNegative()) {
        IExpr temp = timesPowerPower(rationalArg1.numerator(), rationalArg1.denominator(), F.C1, //
            ((IRational) base2).denominator(), ((IRational) base2).numerator(), exponent2.negate(),
            false);
        if (temp.isPresent()) {
          return temp;
        }
      } else {
        IExpr temp = timesPowerPower(rationalArg1.numerator(), rationalArg1.denominator(), F.C1, //
            ((IRational) base2).numerator(), ((IRational) base2).denominator(), exponent2, false);
        if (temp.isPresent()) {
          return temp;
        }
      }
      return F.NIL;
    }

  }


  /**
   *
   *
   * <pre>
   * TimesBy(x, dx)
   *
   * x *= dx
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is equivalent to <code>x = x * dx</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; a = 10
   * &gt;&gt; a *= 2
   * 20
   *
   * &gt;&gt; a
   * 20
   * </pre>
   */
  private static class TimesBy extends AddTo {

    @Override
    protected ISymbol getArithmeticSymbol() {
      return S.Times;
    }

    @Override
    protected IASTMutable getAST(final IExpr value) {
      return F.Times(null, value);
    }

    @Override
    protected ISymbol getFunctionSymbol() {
      return S.TimesBy;
    }

  }


  private static class Underflow extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return numericEval(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public @AllowNIL IExpr numericEval(final IAST ast, EvalEngine engine) {
      // a power with numeric arguments is evaluated numerically and may return this object:
      // N replaces it by 0.0, products and sums with inexact numbers absorb it
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /** The largest index of an exact harmonic number. */
  static final int MAX_EXACT_HARMONIC_INDEX = 100_000;

  static final long[] HARMONIC_NUMERATOR = new long[] {1, 3, 11, 25, 137, 49, 363, 761, 7129, 7381,
      83711, 86021, 1145993, 1171733, 1195757, 2436559, 42142223, 14274301, 275295799, 55835135,
      18858053, 19093197, 444316699, 1347822955};


  static final long[] HARMONIC_DENOMINATOR =
      new long[] {1, 2, 6, 12, 60, 20, 140, 280, 2520, 2520, 27720, 27720, 360360, 360360, 360360,
          720720, 12252240, 4084080, 77597520, 15519504, 5173168, 5173168, 118982864, 356948592};


  public static final IFunctionEvaluator CONST_PLUS = new Plus();


  public static final IFunctionEvaluator CONST_TIMES = new Times();


  public static final IFunctionEvaluator CONST_POWER = new Power();


  public static final IFunctionEvaluator CONST_COMPLEX = new Complex();


  public static final IFunctionEvaluator CONST_RATIONAL = new Rational();

  /**
   * Gives <code>min</code> for <code>x&lt;min</code> and <code>max</code> for
   * <code>x&gt;max</code>.
   * 
   * @param x
   * @param min
   * @param max
   */
  public static IExpr clip(IExpr x, IExpr min, IExpr max) {
    return clip(x, min, max, min, max);
  }

  /**
   * Gives <code>vMin</code> for <code>x&lt;min</code> and <code>vMax</code> for
   * <code>x&gt;max</code>.
   *
   * <p>
   * The bounds are ordinary expressions, not only {@link IReal} values, so that a one sided range
   * like <code>{0, Infinity}</code> works: <code>Infinity</code> has no {@link IReal}
   * representation, and requiring one is what used to leave <code>Clip(x, {0, Infinity})</code>
   * unevaluated for every <code>x</code>.
   *
   * @param x the expression value
   * @param min minimum value
   * @param max maximum value
   * @param vMin value for x less than minimum
   * @param vMax value for x greater than minimum
   * @return x if x is in the range min to max. Return vMin if x is less than min.Return vMax if x
   *         is greater than max. Return {@link F#NIL} if the comparison against a bound cannot be
   *         decided.
   */
  public static @AllowNIL IExpr clip(IExpr x, IExpr min, IExpr max, IExpr vMin, IExpr vMax) {
    if (isExactNumeric(x) && isExactNumeric(min) && isExactNumeric(max)
        && !(x.isRational() && min.isRational() && max.isRational())) {
      // a machine value can't separate x from a bound it nearly equals
      EvalEngine engine = EvalEngine.get();
      int aboveMax = CompareUtil.numericSignOrExactZero(engine.evaluate(F.Subtract(x, max)), engine);
      if (aboveMax == 1) {
        return vMax;
      }
      int aboveMin = CompareUtil.numericSignOrExactZero(engine.evaluate(F.Subtract(x, min)), engine);
      if (aboveMin == -1) {
        return vMin;
      }
      if ((aboveMax == 0 || aboveMax == -1) && (aboveMin == 0 || aboveMin == 1)) {
        return x;
      }
      if (aboveMax == CompareUtil.UNCERTAIN || aboveMin == CompareUtil.UNCERTAIN) {
        return F.NIL;
      }
    }
    IReal xReal = x.evalReal();
    if (xReal != null) {
      IReal minReal = min.evalReal();
      IReal maxReal = max.evalReal();
      if (minReal != null && maxReal != null) {
        if (xReal.isGT(maxReal)) {
          return vMax;
        }
        if (xReal.isLT(minReal)) {
          return vMin;
        }
        return x;
      }
    }
    // an infinite, quantity or interval operand has no IReal, so decide the two comparisons
    // ternary. greaterThan()/lessThan() answer F.NIL for "undecidable", where greater()/less()
    // would answer an unevaluated Greater(...) and S.Greater#ofQ would collapse it to false.
    IExpr greaterMax = x.greaterThan(max);
    if (greaterMax.isTrue()) {
      return vMax;
    }
    IExpr lessMin = x.lessThan(min);
    if (lessMin.isTrue()) {
      return vMin;
    }
    if (greaterMax.isFalse() && lessMin.isFalse()) {
      return x;
    }
    return F.NIL;
  }

  /** An exact real numeric expression like <code>Sqrt(2)+1/10^20</code>, without machine numbers. */
  private static boolean isExactNumeric(IExpr expr) {
    return expr.isNumericFunction(true) && expr.isFree(x -> x.isInexactNumber(), false);
  }

  public static void initialize() {
    Initializer.init();
  }

  /**
   * <code>FunctionExpand</code> step shared by {@link Re} and {@link Im}: both are additive, so
   * <code>Re(x+y)</code> expands to <code>Re(x)+Re(y)</code>. Everything else is left alone, so
   * that <code>FunctionExpand(Re(x))</code> stays <code>Re(x)</code>.
   *
   * @param ast the <code>Re(...)</code> or <code>Im(...)</code> expression
   * @param head {@link S#Re} or {@link S#Im}
   * @return {@link F#NIL} if the argument isn't a sum
   */
  private static @AllowNIL IExpr reImFunctionExpand(IAST ast, ISymbol head) {
    if (ast.isAST1() && ast.arg1().isPlus()) {
      return ((IAST) ast.arg1()).mapThread(F.unaryAST1(head, F.Slot1), 1);
    }
    return F.NIL;
  }

  /**
   * Compute Pochhammer's symbol (that)_n.
   *
   * @param that
   * @param n The number of product terms in the evaluation.
   * @return Gamma(that+n)/Gamma(that) = that*(that+1)*...*(that+n-1).
   */
  public static IExpr pochhammer(BigFraction that, final int n) {
    if (n < 0) {
      int positiveN = -n;
      int iterationLimit = EvalEngine.get().getIterationLimit();
      if (iterationLimit >= 0 && iterationLimit <= positiveN) {
        IterationLimitExceeded.throwIt(positiveN, F.Pochhammer(F.QQ(that), F.ZZ(n)));
      }
      BigFraction res = BigFraction.ONE;
      for (int i = (-1); i >= n; i--) {
        res = res.multiply(that.add(i));
      }
      if (res.equals(BigFraction.ZERO)) {
        return F.CComplexInfinity;
      }
      return F.fraction(res.reciprocal());
    } else if (n == 0) {
      return F.C1;
    } else if (n == 1) {
      return F.fraction(that);
    } else {
      if (that.equals(BigFraction.ZERO)) {
        return F.C0;
      }

      // recursion is O(log(n)) times - https://github.com/mtommila/apfloat/issues/69
      int k = n / 2;
      return pochhammer(that, k).multiply(pochhammer(that.add(k), n - k));
    }
  }

  /**
   * (p1Numer/p1Denom)^(p1Exp)
   *
   * @return {@link F#NIL} if evaluation wasn't possible
   */
  public static @AllowNIL IExpr rationalPower(IInteger p1Numer, IInteger p1Denom, IRational p1Exp) {
    boolean[] evaled = new boolean[] {false};

    OpenIntToIExprHashMap<IExpr> fn1Map = new OpenIntToIExprHashMap<IExpr>();
    IInteger fn1Rest = Primality.countPrimes1021(p1Numer, p1Exp, fn1Map, true, evaled);
    IInteger fd1Rest = Primality.countPrimes1021(p1Denom, p1Exp.negate(), fn1Map, true, evaled);
    IExpr numerator = powerOfPerfectPower(fn1Rest, p1Exp, evaled);
    IExpr denominator = powerOfPerfectPower(fd1Rest, p1Exp.negate(), evaled);

    if (evaled[0]) {
      IASTAppendable times1 = F.TimesAlloc(fn1Map.size() + 4);
      if (!fn1Rest.isOne()) {
        times1.append(numerator);
      }
      if (!fd1Rest.isOne()) {
        times1.append(denominator);
      }
      OpenIntToIExprHashMap<IExpr>.Iterator iter = fn1Map.iterator();
      while (iter.hasNext()) {
        iter.advance();
        int base = iter.key();
        IExpr exponent = iter.value();
        if (base != 1) {
          times1.append(F.Power(F.ZZ(base), exponent));
        }
      }
      return times1;
    }

    return F.NIL;
  }

  /** The bit length up to which a radicand is tested for a perfect power of a large integer. */
  private static final int MAX_PERFECT_POWER_BITS = 2048;

  /**
   * <code>(r^k)^exponent</code> written as <code>r^(k*exponent)</code>, for an integer without prime
   * factors less equal than 1021: <code>(1000003^5)^(1/7)</code> is <code>1000003^(5/7)</code>.
   *
   * @param evaled <code>evaled[0]</code> is set, if <code>rest</code> is a perfect power
   */
  private static IExpr powerOfPerfectPower(IInteger rest, IRational exponent, boolean[] evaled) {
    if (rest.bitLength() > 20 && rest.bitLength() <= MAX_PERFECT_POWER_BITS) {
      BigInteger[] power = Primality.perfectPower(rest.toBigNumerator(), 11);
      if (!power[1].equals(BigInteger.ONE)) {
        evaled[0] = true;
        return F.Power(F.ZZ(power[0]), F.ZZ(power[1]).times(exponent));
      }
    }
    return F.Power(rest, exponent);
  }

  /**
   * <code>a^c*b^d == (a/b^m)^c</code> for every <code>a</code> if <code>b</code> is a positive
   * rational and <code>d == -m*c</code> for a positive integer <code>m</code>, as
   * <code>b^d == (b^m)^(-c)</code> and <code>Log(a/b^m) == Log(a)-Log(b^m)</code>:
   * <code>Sqrt(2/Pi)/Sqrt(2)</code> is <code>1/Sqrt(Pi)</code> and
   * <code>(Pi/2)^(1/3)/2^(2/3)</code> is <code>Pi^(1/3)/2</code>.
   *
   * @return {@link F#NIL} unless the coefficient of <code>a</code> cancels against
   *         <code>b^m</code>
   */
  private static @AllowNIL IExpr timesPowerQuotient(IExpr a, IFraction c, IExpr b, IFraction d) {
    if (!isPositiveRationalBase(b)) {
      return F.NIL;
    }
    IExpr m = d.divide(c).negate();
    if (!m.isInteger() || !m.isPositive() || ((IInteger) m).isGT(F.C100)) {
      return F.NIL;
    }
    IRational divisor = ((IRational) b).powerRational(((IInteger) m).toLong());
    if (cancelsCoefficient(a, divisor, c)) {
      return F.Power(a.divide(divisor), c);
    }
    return F.NIL;
  }

  private static boolean isPositiveRationalBase(IExpr base) {
    return base.isRational() && base.isPositive() && !base.isOne();
  }

  /**
   * Whether the expression is a product with a rational factor which shares a prime factor with
   * the rational <code>divisor</code>, so that the division cancels (<code>2/Pi</code> and
   * <code>2</code>, but not <code>2*Pi</code> and <code>62093031</code>), or whose quotient by the
   * divisor is a perfect power for the root of the <code>exponent</code> (<code>Pi/2</code> and
   * <code>2</code> for a square root).
   */
  private static boolean cancelsCoefficient(IExpr expr, IRational divisor, IFraction exponent) {
    if (expr.isTimes() && expr.first().isRational() && !expr.first().isMinusOne()) {
      IRational coefficient = (IRational) expr.first();
      if (!coefficient.numerator().gcd(divisor.numerator()).isOne()
          || !coefficient.denominator().gcd(divisor.denominator()).isOne()) {
        return true;
      }
      IRational quotient = coefficient.divideBy(divisor).abs();
      return EvalEngine.get().evaluate(F.Power(quotient, F.QQ(F.C1, exponent.denominator())))
          .isRational();
    }
    return false;
  }

  /**
   * Try simplifying <code>(base1 ^ exponent1) * (base2 ^ exponent2)</code>
   *
   * @param base1
   * @param exponent1
   * @param base2
   * @param exponent2
   * @return
   */
  /**
   * <code>base^exponent * (c*base)^exponent2</code> with positive numeric factors: the product base
   * splits off <code>c^exponent2</code> so that the powers of <code>base</code> combine.
   *
   * @return {@link F#NIL} if <code>product</code> is no such product
   */
  private static @AllowNIL IExpr splitNumericProductBase(IExpr base, IExpr exponent, IExpr product,
      IExpr exponent2) {
    if (!product.isTimes() || !base.isNumericFunction(true) || !base.isPositiveResult()) {
      return F.NIL;
    }
    IAST factors = (IAST) product;
    int position = factors.indexOf(base);
    if (position < 1 || !factors.forAll(x -> x.isNumericFunction(true) && x.isPositiveResult())) {
      return F.NIL;
    }
    return F.Times(F.Power(factors.splice(position).oneIdentity1(), exponent2),
        F.Power(base, F.Plus(exponent, exponent2)));
  }

  /**
   * The quotient <code>base1/base2</code> of two positive exact constant expressions which are no
   * plain numbers and differ only in a rational factor: <code>(Pi/2)/(2*Pi)</code> is
   * <code>1/4</code>. The factors are compared structurally, without evaluating the quotient.
   *
   * @return {@link F#NIL} if a base is a number, not a positive exact constant, or the bases differ
   *         in more than a rational factor
   */
  private static @AllowNIL IExpr rationalQuotientOfConstants(IExpr base1, IExpr base2) {
    if (base1.isNumber() || base2.isNumber()) {
      return F.NIL;
    }
    IRational factor1 = F.C1;
    IExpr rest1 = base1;
    if (base1.isTimes() && base1.first().isRational()) {
      factor1 = (IRational) base1.first();
      rest1 = ((IAST) base1).rest().oneIdentity1();
    }
    IRational factor2 = F.C1;
    IExpr rest2 = base2;
    if (base2.isTimes() && base2.first().isRational()) {
      factor2 = (IRational) base2.first();
      rest2 = ((IAST) base2).rest().oneIdentity1();
    }
    if (!rest1.equals(rest2) || !factor1.isPositive() || !factor2.isPositive()
        || !rest1.isNumericFunction(true) || !rest1.isFree(x -> x.isInexactNumber(), false)
        || !rest1.isPositiveResult()) {
      return F.NIL;
    }
    return factor1.divideBy(factor2);
  }

  private static @AllowNIL IExpr timesPowerPower(IExpr base1, IExpr exponent1, IExpr base2, IExpr exponent2) {
    final IExpr radical = ConstantRadicals.times(base1, exponent1, base2, exponent2);
    if (radical.isPresent()) {
      return radical;
    }
    if (exponent1.isNumber()) {
      if (exponent2.isNumber()) {
        if (base1.equals(base2)) {
          // x^(a)*x^(b) => x ^(a+b)
          return F.Power(base1, exponent1.plus(exponent2));
        }
        if (exponent1.equals(exponent2)) {
          // a positive constant like Pi is split off a power again, so Sqrt(Pi)*Sqrt(nu) with
          // nu>0 merged to Sqrt(nu*Pi) and back forever
          if (!exponent1.isIntegerResult()
              && base1.isNumericFunction(true) == base2.isNumericFunction(true)) {
            IExpr temp = base1.plus(base2);
            if (temp.isNonNegativeResult()) {
              // https://functions.wolfram.com/ElementaryFunctions/Power/16/08/01/0004/
              // a^(c)*b^(c) => (a*b) ^c
              // long leafCountTimes = base1.leafCountSimplify() + base2.leafCountSimplify() + 4;
              // if (leafCountTimes < Config.MAX_SIMPLIFY_FACTOR_LEAFCOUNT) {
              // // hack for RubiIntegrationTest#testRubiRule006()
              // IExpr expanded = F.evalExpand(F.Times(base1, base2));
              // if (expanded.leafCountSimplify() <= leafCountTimes) {
              // return F.Power(expanded, exponent1);
              // }
              // }
              IExpr baseMul = F.evalExpand(base1.times(base2));
              // a power of -3*E is split into 3^(1/4)*(-E)^(1/4), so the two aren't merged again
              final boolean splitAgain = exponent1.isFraction() && baseMul.isTimes()
                  && baseMul.first().isRational() && baseMul.first().isNegative()
                  && !baseMul.first().isMinusOne();
              if (!splitAgain && (baseMul.isRealResult()
                  || (baseMul.isTimes2() && baseMul.first().isRealResult()))) {
                return F.Power(baseMul, exponent1);
              }
              // return Power(F.Times(base1, base2), exponent1);
            }
          }
        } else if (exponent1.negate().equals(exponent2)) {
          if (base1.isPositive() && base2.isPositive() && base1.isReal() && base2.isReal()) {
            // a^(c)*b^(-c) => (a/b)^c
            if (exponent1.isNegative()) {
              return F.Power(base2.divide(base1), exponent2);
            } else {
              return F.Power(base1.divide(base2), exponent1);
            }
          }
          IExpr quotient = rationalQuotientOfConstants(base1, base2);
          if (quotient.isPresent()) {
            // Sqrt(Pi/2)/Sqrt(2*Pi) => (1/4)^(1/2): the constants cancel in the quotient
            return exponent1.isNegative() ? F.Power(quotient.inverse(), exponent2)
                : F.Power(quotient, exponent1);
          }
        }
        if (exponent1.isFraction() && exponent2.isFraction()) {
          IExpr quotient = timesPowerQuotient(base1, (IFraction) exponent1, base2,
              (IFraction) exponent2);
          if (quotient.isPresent()) {
            return quotient;
          }
          quotient = timesPowerQuotient(base2, (IFraction) exponent2, base1, (IFraction) exponent1);
          if (quotient.isPresent()) {
            return quotient;
          }
        }
      }
    }
    if (!exponent1.isNumber() && !exponent2.isNumber()) {
      // an all-numeric product base splits only where a factor combines with the other power:
      // Pi^(D/2)*(2*Pi)^(-D) is 2^(-D)*Pi^(-D/2), while (2*Pi)^b*y stays
      IExpr split = splitNumericProductBase(base1, exponent1, base2, exponent2);
      if (split.isPresent()) {
        return split;
      }
      split = splitNumericProductBase(base2, exponent2, base1, exponent1);
      if (split.isPresent()) {
        return split;
      }
    }
    if (!exponent1.isNumber() && exponent2.equals(exponent1.negate())
        && base1.isNumericFunction(true) && base2.isNumericFunction(true)
        && base1.isPositiveResult() && base2.isPositiveResult()) {
      // positive numeric bases with opposite symbolic exponents: a^c*b^(-c) => (a/b)^c, written
      // with the exponent which has no minus sign: 3^(-a)*5^a is (5/3)^a
      if (exponent1.isNegativeSigned()) {
        return F.Power(F.Divide(base2, base1), exponent2);
      }
      return F.Power(F.Divide(base1, base2), exponent1);
    }
    if (base1.isRational() && base2.isRational()) {
      IExpr temp = timesPowerPower(((IRational) base1).numerator(),
          ((IRational) base1).denominator(), exponent1, //
          ((IRational) base2).numerator(), ((IRational) base2).denominator(), exponent2, false);
      if (temp.isPresent()) {
        return temp;
      }
    }
    // if (power0Arg1.isPlus() && power1Arg1.isPlus() &&
    // power0Arg1.equals(power1Arg1.negate())) {// Issue#128
    // return
    // power0Arg1.power(power0Arg2.plus(power1Arg2)).times(CN1.power(power1Arg2));
    // }

    if (base1.equals(base2)) {
      // x^(a)*x^(b) => x ^(a+b)
      return F.Power(base1, exponent1.plus(exponent2));
    }
    if (exponent1.equals(exponent2) //
        // numeric bases are combined by the rules below, merging them here would compete with
        // the normalization of numbers and constants and can run into an endless recursion
        && !base1.isNumericFunction(true) && !base2.isNumericFunction(true) //
        // (a*b)^n with an integer n is distributed again: an endless recursion
        && !exponent1.isInteger() //
        && base1.isPositiveResult() && base2.isPositiveResult()) {
      // https://functions.wolfram.com/ElementaryFunctions/Power/16/08/01/0004/
      // a^(c)*b^(c) => (a*b)^c holds for arbitrary c if a and b are assumed to be positive
      return F.Power(base1.times(base2), exponent1);
    }
    if (exponent1.equals(exponent2) //
        && (!exponent1.isInteger()) && (!exponent1.isMinusOne())
        // && (!power0Arg2.isNegativeResult())
        && (base1.isNumber() || base1.isRealConstant())//
        && (base2.isNumber() || base2.isRealConstant())
        // a^c*b^c is (a*b)^c only while the two arguments still add up to one, which a base that
        // is a non negative real number guarantees whatever the other one is. Two negative bases
        // do not: (-2)^(1/3)*(-3)^(1/3) is not 6^(1/3) but (-1)^(2/3)*6^(1/3), and the two differ
        // in more than sign.
        && (base1.isNonNegativeResult() || base2.isNonNegativeResult())) {
      // 2^(a+b)*E^(a+b) => (2*E)^(a+b)
      return F.Power(base1.times(base2), exponent1);
    }
    return F.NIL;
  }

  /**
   * Whether the sign of two negative bases is worth collecting into a single power of
   * <code>-1</code>.
   *
   * <p>
   * The sign is one of the factors the prime decomposition separates out, and two negative bases
   * each contribute one: <code>(-2)^(1/3)*(-3)^(1/3)</code> is
   * <code>(-1)^(1/3)*2^(1/3)*(-1)^(1/3)*3^(1/3)</code>, whose signs belong together as
   * <code>(-1)^(2/3)</code>. Splitting a positive factor off a base is always allowed, and
   * <code>(-1)^a*(-1)^b</code> is <code>(-1)^(a+b)</code> for every <code>a</code> and
   * <code>b</code>, so collecting them is exact -- unlike multiplying the two bases, which is what
   * the rules further down would otherwise do.
   *
   * <p>
   * Only worth doing while the collected exponent stays inside one turn. Beyond that
   * <code>(-1)^(4/3)</code> is written back as <code>-(-1)^(1/3)</code>, whose sign this method
   * would collect again, and the two forms would be rewritten into each other for as long as the
   * evaluation loop allows. An exponent which is already a whole number is a plain sign rather than
   * a root, and collecting it buys nothing while risking the same.
   */
  private static boolean isSignToCollect(int base, IExpr exponent1, IExpr exponent2) {
    if (base != -1 || exponent1.isInteger() || exponent2.isInteger()) {
      return false;
    }
    IExpr sum = exponent1.plus(exponent2);
    return sum.isRational() && sum.isPositive() && !sum.subtract(F.C1).isPositive();
  }

  /**
   * (p1Numer/p1Denom)^(p1Exp) * (p2Numer1/p2Denom1)^(p2Exp)
   *
   * @return {@link F#NIL} if evaluation wasn't possible
   */
  private static @AllowNIL IExpr timesPowerPower(IInteger p1Numer, IInteger p1Denom, IExpr p1Exp,
      IInteger p2Numer, IInteger p2Denom, IExpr p2Exp, boolean setEvaled) {
    boolean[] evaled = new boolean[] {false};

    OpenIntToIExprHashMap<IExpr> fn1Map = new OpenIntToIExprHashMap<IExpr>();
    IInteger fn1Rest = Primality.countPrimes1021(p1Numer, p1Exp, fn1Map, setEvaled, evaled);
    IInteger fd2Rest =
        Primality.countPrimes1021(p2Denom, p2Exp.negate(), fn1Map, setEvaled, evaled);

    OpenIntToIExprHashMap<IExpr> fn2Map = new OpenIntToIExprHashMap<IExpr>();
    IInteger fn2Rest = Primality.countPrimes1021(p2Numer, p2Exp, fn2Map, setEvaled, evaled);
    IInteger fd1Rest =
        Primality.countPrimes1021(p1Denom, p1Exp.negate(), fn2Map, setEvaled, evaled);
    if (!evaled[0] && fn2Map.size() > 0) {
      OpenIntToIExprHashMap<IExpr>.Iterator iter = fn2Map.iterator();
      while (iter.hasNext()) {
        iter.advance();
        int base = iter.key();
        IExpr exp1 = fn1Map.get(base);
        if (exp1 != null) {
          if (exp1.isAST()) {
            evaled[0] = true;
            break;
          }
          IExpr exp2 = fn2Map.get(base);
          if (exp2.isAST()) {
            evaled[0] = true;
            break;
          }
          if (isSignToCollect(base, exp1, exp2) || (exp1.isInteger() && exp2.isInteger())
              // roots which share a prime merge it: Sqrt(6)*2^(1/3) is 2^(5/6)*Sqrt(3)
              || (base > 1 && exp1.isFraction() && exp2.isFraction())) {
            evaled[0] = true;
            break;
          }
        }
      }
    }
    if (evaled[0]) {
      if (fn2Map.size() > 0) {
        OpenIntToIExprHashMap<IExpr>.Iterator iter = fn2Map.iterator();
        while (iter.hasNext()) {
          iter.advance();
          int base = iter.key();
          IExpr exponent = iter.value();
          IExpr exp = fn1Map.get(base);
          if (exp == null) {
            fn1Map.put(base, exponent);
          } else {
            fn1Map.put(base, exp.plus(exponent));
          }
        }
      }
      IASTAppendable times1 = F.TimesAlloc(fn1Map.size() + 4);
      if (!fn1Rest.isOne()) {
        times1.append(F.Power(fn1Rest, p1Exp));
      }
      if (!fd2Rest.isOne()) {
        times1.append(F.Power(fd2Rest, p2Exp.negate()));
      }
      if (!fn2Rest.isOne()) {
        times1.append(F.Power(fn2Rest, p2Exp));
      }
      if (!fd1Rest.isOne()) {
        times1.append(F.Power(fd1Rest, p1Exp.negate()));
      }
      if (fn1Map.size() > 0) {
        OpenIntToIExprHashMap<IExpr>.Iterator iter = fn1Map.iterator();
        while (iter.hasNext()) {
          iter.advance();
          int base = iter.key();
          IExpr exponent = iter.value();
          if (base != 1) {
            times1.append(F.Power(F.ZZ(base), F.evalExpand(exponent)));
          }
        }
      }
      return times1;
    }

    return F.NIL;
  }

  private Arithmetic() {}

}
