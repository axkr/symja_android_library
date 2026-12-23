package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apfloat.Apfloat;
import org.hipparchus.analysis.UnivariateFunction;
import org.hipparchus.analysis.solvers.BracketedUnivariateSolver;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.LUDecomposition;
import org.hipparchus.ode.DenseOutputModel;
import org.hipparchus.ode.ODEState;
import org.hipparchus.ode.ODEStateAndDerivative;
import org.hipparchus.ode.OrdinaryDifferentialEquation;
import org.hipparchus.ode.events.Action;
import org.hipparchus.ode.events.AdaptableInterval;
import org.hipparchus.ode.events.EventSlopeFilter;
import org.hipparchus.ode.events.FilterType;
import org.hipparchus.ode.events.ODEEventDetector;
import org.hipparchus.ode.events.ODEEventHandler;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.reflection.system.NDSolve.FirstODE;
import org.matheclipse.core.reflection.system.NDSolve.FirstOrderSystem;
import org.matheclipse.core.reflection.system.NDSolve.MethodSettings;
import org.matheclipse.external.apfloat.ApfloatTaylorModel;

/**
 * The integration of a system whose right hand side jumps where a function of the state or a
 * nonlinear function of the independent variable reaches a value: <code>Sign(y(t)-1)</code>,
 * <code>If(y(t)&gt;0&amp;&amp;t&lt;3, a, b)</code>, <code>Floor(y(t))</code>.
 *
 * <p>
 * All of these are written with the switching terms <code>UnitStep(s)</code> and
 * <code>Floor(s)</code>. The system is integrated as a sequence of smooth stretches: inside each
 * one every switching term keeps one value, and the stretch ends where a switching function
 * <code>s</code> reaches the surface at which its term jumps. There the term takes the value of the
 * other side, or - if the flows on both sides point to the surface - the solution slides along it
 * with the value in between which keeps it there. A step size control which stepped across the jump
 * instead would shrink its steps for ever, and an integration which did not slide would chatter
 * across the surface.
 */
final class NDSolveSwitching {

  /** The most changes of the switching terms in one integration. */
  private static final int MAX_SWITCHES = 100_000;

  /** The most stretches in a row which don't get on with the integration. */
  private static final int MAX_STALLED_STRETCHES = 100;

  /**
   * A switching function closer to its surface than this, relative to the size of the state, is on
   * it.
   */
  private static final double SURFACE_TOLERANCE = 1.0e-9;

  /**
   * How far, relative to the size of the state, a switching function goes past its surface before
   * the stretch ends. Where a stretch starts the function is on the surface up to rounding, and
   * often with a zero slope, so that its rounding errors would cross it again and again.
   */
  private static final double SURFACE_MARGIN = 1.0e-10;

  /** The most terms on their surfaces at the same time whose sides are chosen together. */
  private static final int MAX_CONFIGURED = 4;

  /** The most right hand sides with fixed values of the switching terms which are kept. */
  private static final int MAX_FROZEN = 256;

  /** Expressions of more leaves than this aren't expanded. */
  private static final long MAX_EXPANDED_LEAVES = 1000;

  /** What stopped a stretch, besides the number of a switching term. */
  private static final int NOTHING = -1, RESET = -2;

  /** The system, with the symbols {@link #fTerms} in place of the switching terms. */
  private final FirstOrderSystem fSystem;
  private final EvalEngine fEngine;
  /** The symbols in place of the switching terms. */
  private final ISymbol[] fTerms;
  /** The switching functions, of which one may depend on the terms before it. */
  private final IExpr[] fArguments;
  /** <code>true</code> for a term <code>Floor(s)</code>, <code>false</code> for a step. */
  private final boolean[] fIsFloor;
  /** The partial derivatives of the switching functions by the independent variable. */
  private final IExpr[] fTimeRates;
  /**
   * The partial derivatives of the switching functions by the components of the state, or
   * <code>null</code> where they are zero.
   */
  private final IExpr[][] fGradients;
  /** <code>1</code> if the integration runs towards larger times, <code>-1</code> otherwise. */
  private final double fDirection;

  /** The value of the switching function on the surface next to the state: 0 for a step. */
  private final double[] fSurface;
  /**
   * The side of this surface: <code>1</code> above, where <code>UnitStep(s)</code> is 1 and
   * <code>Floor(s)</code> is the value of the surface, <code>-1</code> below, or a value in between
   * for a term which slides along the surface.
   */
  private final double[] fSide;
  /** <code>true</code> for a switching term which slides along its surface. */
  private final boolean[] fSliding;

  /** The right hand sides for the values of the switching terms. */
  private final Map<List<Long>, Frozen> fFrozen = new HashMap<List<Long>, Frozen>();

  /** The switching term whose detector stopped the stretch, {@link #NOTHING} or {@link #RESET}. */
  private int fFired = NOTHING;
  /**
   * The side a sliding term left its surface to, or <code>0</code> if its switching function
   * reached a surface.
   */
  private double fFiredExit = 0.0;
  /** <code>true</code> if the function reached the surface at the other end of its cell. */
  private boolean fFiredOther = false;
  /** The state after the action of an event which stopped the stretch. */
  private double[] fResetState = null;

  /** The right hand sides with fixed values of the terms which don't slide. */
  private static final class Frozen {
    final FirstOrderSystem system;
    final FirstODE ode;
    /** <code>true</code> if the values of sliding terms were solved for. */
    final boolean closed;
    /** The rules for the values of the terms: numbers, and for the closed ones expressions. */
    final IAST values;

    Frozen(FirstOrderSystem system, boolean closed, IAST values, EvalEngine engine) {
      this.system = system;
      this.closed = closed;
      this.values = values;
      this.ode = new FirstODE(engine, system);
    }
  }

  private NDSolveSwitching(FirstOrderSystem system, ISymbol[] terms, IExpr[] arguments,
      boolean[] isFloor, IExpr[] timeRates, IExpr[][] gradients, boolean forward,
      EvalEngine engine) {
    this.fSystem = system;
    this.fEngine = engine;
    this.fTerms = terms;
    this.fArguments = arguments;
    this.fIsFloor = isFloor;
    this.fTimeRates = timeRates;
    this.fGradients = gradients;
    this.fDirection = forward ? 1.0 : -1.0;
    this.fSurface = new double[terms.length];
    this.fSide = new double[terms.length];
    this.fSliding = new boolean[terms.length];
    Arrays.fill(fSide, 1.0);
  }

  // ---- the switching terms of the right hand sides ----------------------------------------------

  /**
   * The switching terms of the right hand sides of <code>system</code>.
   *
   * @return <code>null</code> if there are none
   */
  static NDSolveSwitching create(FirstOrderSystem system, boolean forward, EvalEngine engine) {
    if (system.curve != null || system.constraints != null || !hasSwitch(system)) {
      return null;
    }
    if (system.layout != null) {
      system = elementwise(system, engine);
      if (system == null) {
        return null;
      }
    }
    final int dimension = system.dimension();
    final StepForm form = new StepForm(system, engine);
    final IExpr[] derivatives = new IExpr[dimension];
    for (int i = 0; i < dimension; i++) {
      final IExpr stepped = form.of(system.derivatives[i]);
      derivatives[i] = stepped == system.derivatives[i] ? stepped : engine.evaluate(stepped);
    }
    if (form.fSymbols.isEmpty()) {
      return null;
    }
    final int n = form.fSymbols.size();
    final ISymbol[] symbols = form.fSymbols.toArray(new ISymbol[n]);
    final boolean[] isFloor = new boolean[n];
    // the state components as symbols, by which the switching functions are differentiated
    final ISymbol[] values = new ISymbol[dimension];
    final IASTAppendable toValues = F.ListAlloc(dimension);
    final IASTAppendable fromValues = F.ListAlloc(dimension);
    for (int i = 0; i < dimension; i++) {
      values[i] = F.Dummy("NDSolve$u" + i);
      toValues.append(F.Rule(system.stateExpressions[i], values[i]));
      fromValues.append(F.Rule(values[i], system.stateExpressions[i]));
    }
    final IExpr[] arguments = new IExpr[n];
    final IExpr[] timeRates = new IExpr[n];
    final IExpr[][] gradients = new IExpr[n][dimension];
    for (int k = 0; k < n; k++) {
      isFloor[k] = form.fTerms.get(k).isAST(S.Floor);
      arguments[k] = form.fTerms.get(k).arg1();
      final IExpr argument = F.subst(arguments[k], toValues);
      for (ISymbol function : system.functions) {
        if (!argument.isFree(function)) {
          // a function at another point than the independent variable, or a derivative the
          // state does not carry
          return null;
        }
      }
      timeRates[k] = F.subst(engine.evaluate(F.D(argument, system.timeVar)), fromValues);
      for (int i = 0; i < dimension; i++) {
        if (!argument.isFree(values[i])) {
          gradients[k][i] = F.subst(engine.evaluate(F.D(argument, values[i])), fromValues);
        }
      }
    }
    final FirstOrderSystem switched = system.restart(derivatives, system.t0, system.initialState);
    return new NDSolveSwitching(switched, symbols, arguments, isFloor, timeRates, gradients,
        forward, engine);
  }

  private static boolean hasSwitch(FirstOrderSystem system) {
    for (IExpr derivative : system.derivatives) {
      if (!derivative.isFree(NDSolveSwitching::isSwitchingHead, true)) {
        return true;
      }
    }
    return false;
  }

  private static boolean isSwitchingHead(IExpr head) {
    return head == S.Sign || head == S.UnitStep || head == S.HeavisideTheta || head == S.If
        || head == S.Which || head == S.Piecewise || head == S.Boole || head == S.UnitBox
        || head == S.HeavisidePi || isIntegerPart(head);
  }

  private static boolean isIntegerPart(IExpr head) {
    return head == S.Floor || head == S.Ceiling || head == S.Round || head == S.IntegerPart
        || head == S.FractionalPart || head == S.Mod || head == S.Quotient
        || head == S.SawtoothWave || head == S.SquareWave;
  }

  /**
   * The system of the elements of the vectors <code>system</code> is written with: every element is
   * the value of a function of its own.
   *
   * @return <code>null</code> if the values are complex, or a right hand side isn't a list of the
   *         elements
   */
  private static FirstOrderSystem elementwise(FirstOrderSystem system, EvalEngine engine) {
    if (system.layout.isComplex()) {
      return null;
    }
    final int n = system.stateDimension();
    final ISymbol[] functions = new ISymbol[n];
    final IExpr[] elements = new IExpr[n];
    final int[] offset = new int[n];
    for (int i = 0; i < n; i++) {
      functions[i] = F.Dummy("NDSolve$e" + i);
      elements[i] = F.unaryAST1(functions[i], system.timeVar);
      offset[i] = i;
    }
    final IASTAppendable rules = F.ListAlloc(system.dimension());
    for (int i = 0; i < system.dimension(); i++) {
      rules.append(F.Rule(system.stateExpressions[i], system.layout.read(elements, i)));
    }
    final IExpr[] derivatives = new IExpr[n];
    for (int i = 0; i < system.dimension(); i++) {
      if (!system.layout.write(engine.evaluate(F.subst(system.derivatives[i], rules)), derivatives,
          i)) {
        return null;
      }
    }
    return new FirstOrderSystem(system.timeVar, functions, new boolean[n], offset, elements,
        derivatives, system.t0, system.initialState);
  }

  /** <code>true</code> if <code>expr</code> depends neither on the time nor on the state. */
  private static boolean isConstant(IExpr expr, FirstOrderSystem system) {
    if (!expr.isFree(system.timeVar)) {
      return false;
    }
    for (ISymbol function : system.functions) {
      if (!expr.isFree(function)) {
        return false;
      }
    }
    return true;
  }

  /**
   * <code>Ceiling, Round, IntegerPart, FractionalPart, Mod, Quotient, SawtoothWave, SquareWave</code>
   * written with <code>Floor</code>. The values differ at the points where they jump only.
   */
  static IExpr floorForm(IExpr expr, FirstOrderSystem system) {
    return expr.isFree(NDSolveSwitching::isIntegerPart, true) ? expr
        : new StepForm(system, null).of(expr);
  }

  /** Writes an expression with <code>UnitStep(s)</code> and <code>Floor(s)</code>. */
  private static final class StepForm {
    private final FirstOrderSystem fSystem;
    /** <code>null</code> if only the functions which round are written with <code>Floor</code>. */
    private final EvalEngine fEngine;
    /**
     * The terms <code>UnitStep(s)</code> and <code>Floor(s)</code>, the ones inside of a switching
     * function <code>s</code> before its term. The right hand sides hold the symbols in their
     * place, because an evaluation would rewrite them.
     */
    private final List<IAST> fTerms = new ArrayList<IAST>();
    private final List<ISymbol> fSymbols = new ArrayList<ISymbol>();

    StepForm(FirstOrderSystem system, EvalEngine engine) {
      fSystem = system;
      fEngine = engine;
    }

    /** The symbol in place of the switching term <code>head(s)</code>. */
    private ISymbol term(ISymbol head, IExpr s) {
      final IAST term = F.unaryAST1(head, s);
      int k = fTerms.indexOf(term);
      if (k < 0) {
        k = fTerms.size();
        fTerms.add(term);
        fSymbols.add(F.Dummy("NDSolve$term" + k));
      }
      return fSymbols.get(k);
    }

    /** <code>true</code> if <code>expr</code> depends neither on the time nor on the state. */
    private boolean isConstant(IExpr expr) {
      return NDSolveSwitching.isConstant(expr, fSystem)
          && (fSymbols.isEmpty() || expr.isFree(x -> fSymbols.contains(x), false));
    }

    IExpr of(IExpr expr) {
      if (!expr.isAST() || isConstant(expr)) {
        return expr;
      }
      final IAST ast = (IAST) expr;
      IExpr result = fEngine == null ? F.NIL : conditional(ast);
      if (result.isPresent()) {
        return result;
      }
      final IASTAppendable copy = F.ast(of(ast.head()), ast.argSize());
      boolean changed = copy.head() != ast.head();
      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = of(ast.get(i));
        changed |= arg != ast.get(i);
        copy.append(arg);
      }
      final IAST parts = changed ? copy : ast;
      result = rounded(parts);
      if (result.isNIL() && fEngine != null) {
        result = step(parts);
      }
      return result.orElse(parts);
    }

    /** The functions which round to an integer, with <code>Floor</code>. */
    private @AllowNIL IExpr rounded(IAST ast) {
      final IExpr head = ast.head();
      if (!isIntegerPart(head) || ast.argSize() < 1 || ast.argSize() > 3
          || ast.exists(x -> x.isList())) {
        return F.NIL;
      }
      final IExpr x = ast.arg1();
      if (ast.isAST1()) {
        if (head == S.Floor) {
          return floor(x);
        }
        if (head == S.Ceiling) {
          return F.Negate(floor(F.Negate(x)));
        }
        if (head == S.Round) {
          return floor(F.Plus(x, F.C1D2));
        }
        if (head == S.SawtoothWave) {
          return F.Subtract(x, floor(x));
        }
        if (head == S.SquareWave) {
          return F.Plus(F.C1, F.Times(F.CN2, floor(F.Times(F.C2, x))),
              F.Times(F.C4, floor(x)));
        }
        if (head == S.IntegerPart || head == S.FractionalPart) {
          final IExpr integer = F.Plus(floor(x), F.C1, F.Negate(fEngine == null ? F.UnitStep(x) : unitStep(x)));
          return head == S.IntegerPart ? integer : F.Subtract(x, integer);
        }
        return F.NIL;
      }
      final IExpr b = ast.arg2();
      if (!isConstant(b) || b.isZero()) {
        return F.NIL;
      }
      final IExpr shifted = ast.isAST3() ? F.Subtract(x, ast.arg3()) : x;
      if (head == S.Mod) {
        return F.Subtract(x, F.Times(b, floor(F.Divide(shifted, b))));
      }
      if (head == S.Quotient) {
        return floor(F.Divide(shifted, b));
      }
      if (ast.isAST3()) {
        return F.NIL;
      }
      if (head == S.Floor) {
        return F.Times(b, floor(F.Divide(x, b)));
      }
      if (head == S.Ceiling) {
        return F.Times(F.CN1, b, floor(F.Negate(F.Divide(x, b))));
      }
      if (head == S.Round) {
        return F.Times(b, floor(F.Plus(F.Divide(x, b), F.C1D2)));
      }
      return F.NIL;
    }

    /**
     * <code>Floor(s)</code>, or <code>-1-Floor(-s)</code> if <code>-s</code> is the normal form of
     * the two: the values differ where they jump only.
     */
    private IExpr floor(IExpr s) {
      if (fEngine == null) {
        return F.Floor(s);
      }
      s = fEngine.evaluate(s);
      if (isConstant(s)) {
        return F.Floor(s);
      }
      final IExpr negated = AbstractFunctionEvaluator.getNormalizedNegativeExpression(s);
      return negated.isPresent() ? F.Subtract(F.CN1, term(S.Floor, negated)) : term(S.Floor, s);
    }

    /** The step functions, with <code>UnitStep</code>. */
    private @AllowNIL IExpr step(IAST ast) {
      final IExpr head = ast.head();
      if (head == S.Sign && ast.isAST1()) {
        return F.Plus(F.CN1, F.Times(F.C2, unitStep(ast.arg1())));
      }
      if ((head == S.UnitStep || head == S.HeavisideTheta) && ast.argSize() > 0) {
        final IASTAppendable product = F.TimesAlloc(ast.argSize());
        for (IExpr s : ast) {
          product.append(unitStep(s));
        }
        return product.oneIdentity1();
      }
      if ((head == S.UnitBox || head == S.HeavisidePi) && ast.isAST1()) {
        return simplify(F.Times(unitStep(F.Plus(ast.arg1(), F.C1D2)),
            F.Subtract(F.C1, unitStep(F.Subtract(ast.arg1(), F.C1D2)))));
      }
      return F.NIL;
    }

    /**
     * <code>UnitStep(s)</code>, or <code>1-UnitStep(-s)</code> if <code>-s</code> is the normal
     * form of the two, so that the same surface has the same term everywhere.
     */
    private IExpr unitStep(IExpr s) {
      s = fEngine.evaluate(s);
      if (isConstant(s)) {
        return F.UnitStep(s);
      }
      final IExpr negated = AbstractFunctionEvaluator.getNormalizedNegativeExpression(s);
      return negated.isPresent() ? F.Subtract(F.C1, term(S.UnitStep, negated))
          : term(S.UnitStep, s);
    }

    /** <code>If, Which, Piecewise</code> and <code>Boole</code> with the steps of their tests. */
    private @AllowNIL IExpr conditional(IAST ast) {
      if (ast.isAST(S.Boole, 2)) {
        return indicator(ast.arg1());
      }
      final List<IExpr> tests = new ArrayList<IExpr>();
      final List<IExpr> values = new ArrayList<IExpr>();
      IExpr otherwise = F.NIL;
      if (ast.isAST(S.If, 4)) {
        tests.add(ast.arg1());
        values.add(ast.arg2());
        otherwise = ast.arg3();
      } else if (ast.isAST(S.Which) && ast.argSize() > 0 && (ast.argSize() & 1) == 0) {
        for (int i = 1; i < ast.size(); i += 2) {
          tests.add(ast.get(i));
          values.add(ast.get(i + 1));
        }
      } else if (ast.isAST(S.Piecewise) && (ast.isAST1() || ast.isAST2())
          && ast.arg1().isListOfLists()) {
        for (IExpr piece : (IAST) ast.arg1()) {
          if (piece.argSize() != 2) {
            return F.NIL;
          }
          tests.add(piece.second());
          values.add(piece.first());
        }
        otherwise = ast.isAST2() ? ast.arg2() : F.C0;
      } else {
        return F.NIL;
      }
      final IASTAppendable sum = F.PlusAlloc(tests.size() + 1);
      // 1 where none of the tests up to now holds
      IExpr rest = F.C1;
      for (int i = 0; i < tests.size(); i++) {
        final IExpr holds = indicator(tests.get(i));
        if (holds.isNIL()) {
          return F.NIL;
        }
        // each branch with its own indicator: their difference would cancel the smaller one
        sum.append(F.Times(simplify(F.Times(rest, holds)), of(values.get(i))));
        rest = simplify(F.Times(rest, F.Subtract(F.C1, holds)));
      }
      if (otherwise.isPresent()) {
        sum.append(F.Times(rest, of(otherwise)));
      } else if (!rest.isZero()) {
        // no number where none of the tests holds
        sum.append(F.Times(rest, F.Dummy("NDSolve$undefined")));
      }
      return sum;
    }

    /**
     * The expression which is <code>1</code> where <code>test</code> holds and <code>0</code> where
     * it doesn't.
     *
     * @return {@link F#NIL} for a test which isn't built of inequalities
     */
    private @AllowNIL IExpr indicator(IExpr test) {
      if (isConstant(test)) {
        final IExpr value = fEngine.evaluate(test);
        return value.isTrue() ? F.C1 : value.isFalse() ? F.C0 : F.NIL;
      }
      if (!test.isAST() || test.argSize() < 1) {
        return F.NIL;
      }
      final IAST ast = (IAST) test;
      if (ast.isNot()) {
        final IExpr holds = indicator(ast.arg1());
        return holds.isPresent() ? simplify(F.Subtract(F.C1, holds)) : F.NIL;
      }
      if (ast.isAnd() || ast.isOr()) {
        // a || b is !(!a && !b)
        final boolean or = ast.isOr();
        IExpr all = F.C1;
        for (IExpr part : ast) {
          final IExpr holds = indicator(part);
          if (holds.isNIL()) {
            return F.NIL;
          }
          all = simplify(F.Times(all, or ? F.Subtract(F.C1, holds) : holds));
        }
        return or ? simplify(F.Subtract(F.C1, all)) : all;
      }
      if (ast.isAST(S.Inequality) && ast.argSize() >= 3 && (ast.argSize() & 1) == 1) {
        IExpr all = F.C1;
        for (int i = 1; i + 2 < ast.size(); i += 2) {
          final IExpr holds = compared(ast.get(i + 1), ast.get(i), ast.get(i + 2));
          if (holds.isNIL()) {
            return F.NIL;
          }
          all = simplify(F.Times(all, holds));
        }
        return all;
      }
      if (ast.argSize() < 2) {
        return F.NIL;
      }
      IExpr all = F.C1;
      for (int i = 1; i + 1 < ast.size(); i++) {
        final IExpr holds = compared(ast.head(), ast.get(i), ast.get(i + 1));
        if (holds.isNIL()) {
          return F.NIL;
        }
        all = simplify(F.Times(all, holds));
      }
      return all;
    }

    /** The indicator of <code>u op v</code>. */
    private @AllowNIL IExpr compared(IExpr op, IExpr u, IExpr v) {
      if (op == S.Greater || op == S.GreaterEqual) {
        return unitStep(F.Subtract(of(u), of(v)));
      }
      if (op == S.Less || op == S.LessEqual) {
        return simplify(F.Subtract(F.C1, unitStep(F.Subtract(of(u), of(v)))));
      }
      return F.NIL;
    }

    private boolean isStep(IExpr expr) {
      final int k = fSymbols.indexOf(expr);
      return k >= 0 && fTerms.get(k).isAST(S.UnitStep);
    }

    /** A polynomial in steps, whose squares are the steps themselves. */
    private IExpr simplify(IExpr indicators) {
      final IExpr expanded = fEngine.evaluate(F.ExpandAll(indicators));
      return fEngine.evaluate(F.subst(expanded, x -> x.isPower() && isStep(x.base())
          && x.exponent().isInteger() && x.exponent().isPositive() ? x.base() : F.NIL));
    }
  }

  // ---- the integration --------------------------------------------------------------------------

  /**
   * Integrate to <code>target</code>.
   *
   * @param head <code>NDSolve</code> or <code>NDSolveValue</code>, for the messages
   * @param given the system as it was given, whose names the events and monitors use
   * @param end receives the state the integration ended in at index 0, or <code>null</code> there
   *        if it stopped before <code>target</code>; may be <code>null</code>
   */
  DenseOutputModel propagate(ISymbol head, FirstOrderSystem given, double target,
      MethodSettings method, double[][] end) {
    final List<ODEEventDetector> userDetectors = new ArrayList<ODEEventDetector>();
    for (ODEEventDetector detector : method.eventDetectors(given, target >= given.t0, fEngine)) {
      userDetectors.add(new StoppingDetector(detector));
    }
    DenseOutputModel whole = null;
    double from = given.t0;
    double[] state = given.initialState.clone();
    choose(from, state, NOTHING, 0.0);
    int evaluations = 0;
    // the stretches in a row which made no progress: switching terms which chatter
    int stalled = 0;
    final double progress = 1.0e-10 * Math.max(1.0, Math.abs(target - given.t0));
    for (int switches = 0;; switches++) {
      fEngine.checkTimeLimit();
      final Frozen frozen = frozen();
      final boolean smooth = frozen.closed || !isSliding();
      final List<ODEEventDetector> detectors = new ArrayList<ODEEventDetector>(userDetectors);
      detectors.addAll(detectors(state, method));
      fFired = NOTHING;
      final NDSolve.Stretch stretch = new NDSolve.Stretch();
      final int budget = method.evaluationBudget(frozen.ode);
      try {
        if (switches >= MAX_SWITCHES || stalled > MAX_STALLED_STRETCHES || evaluations >= budget) {
          throw new MathIllegalStateException(LocalizedCoreFormats.MAX_COUNT_EXCEEDED, budget);
        }
        final DenseOutputModel model = NDSolve.propagateStretch(head,
            frozen.system.restart(frozen.system.derivatives, from, state), given,
            smooth ? new BranchODE(frozen) : new SlidingODE(), smooth, target, method,
            budget - evaluations, detectors, stretch, fEngine);
        whole = NDSolve.join(whole, model);
      } catch (MathRuntimeException | NDSolve.NonNumericDerivative ex) {
        if (whole == null) {
          // not one step was taken, so there is nothing to hand back
          throw ex;
        }
        // At `1` == `2`, step size is effectively zero; singularity or stiff system suspected.
        Errors.printMessage(head, "ndsz", F.list(given.timeVar, F.num(whole.getFinalTime())),
            fEngine);
        return whole;
      }
      evaluations += stretch.evaluations;
      if (stretch.last == null) {
        // the stepping gave up
        return whole;
      }
      final double reached = stretch.last.getTime();
      state = fFired == RESET ? fResetState : stretch.last.getPrimaryState().clone();
      if (Math.abs(reached - target) <= 1.0e-9 * Math.max(1.0, Math.abs(target))) {
        if (end != null) {
          end[0] = state;
        }
        return whole;
      }
      if (fFired == NOTHING) {
        // an event of the equations stopped the integration
        return whole;
      }
      // a switching function reached its surface: the integration goes on from there, with the
      // values the switching terms take on the other side
      stalled = Math.abs(reached - from) <= progress ? stalled + 1 : 0;
      state = cross(from, reached, state, whole);
      from = reached;
    }
  }

  /**
   * The longest time, relative to the size of the time, in which the rates count as constant
   * beyond a surface.
   */
  private static final double MAX_LATE = 1.0e-6;

  /** The steps from a surface to the end of a stretch which went on longer beyond it. */
  private static final int LATE_STEPS = 16;

  /**
   * Choose the values of the switching terms after the end of a stretch.
   *
   * @param from the start of the stretch
   * @param t its end
   * @param state the state at its end
   * @param solution the solution up to there
   * @return the state the integration goes on with: the stretch went on for a little beyond the
   *         surface, and for this time the state gets the rates of the new values
   */
  private double[] cross(double from, double t, double[] state, DenseOutputModel solution) {
    double[] before = null;
    double surface = Double.NaN;
    double late = 0.0;
    if (fFired >= 0 && fFiredExit == 0.0) {
      final double[] sides = fSide.clone();
      before = derivatives(t, state, sides);
      final IAST rules = rules(fSystem.substitutions(t, state), sides);
      final double past = distance(fFired, rules) - (fFiredOther ? fSide[fFired] : 0.0);
      late = past / rate(fFired, rules, before);
      if (!(late > 0.0 && late <= MAX_LATE * Math.max(1.0, Math.abs(t)))) {
        before = null;
        // the function reached its surface with hardly any slope
        surface = surfaceTime(from, t, solution);
      }
    }
    toNextValues(t, state);
    if (Double.isFinite(surface)) {
      return follow(surface, solution.getInterpolatedState(surface).getPrimaryState(), t, state);
    }
    if (before == null) {
      return state;
    }
    final double[] after = derivatives(t, state, fSide.clone());
    final double[] result = state.clone();
    for (int i = 0; i < result.length; i++) {
      result[i] += fDirection * late * (after[i] - before[i]);
    }
    return isFinite(result) ? result : state;
  }

  /**
   * The time at which term {@link #fFired} was on the surface which it has gone past at
   * <code>t</code>.
   *
   * @return {@link Double#NaN} if it wasn't away from the surface since <code>from</code>
   */
  private double surfaceTime(double from, double t, DenseOutputModel solution) {
    double beyond = t;
    double back = MAX_LATE * Math.max(1.0, Math.abs(t));
    double inside = t;
    do {
      inside -= fDirection * back;
      back *= 2.0;
      if (fDirection * (inside - from) <= 0.0) {
        return Double.NaN;
      }
    } while (!(insideDistance(inside, solution) > 0.0));
    for (int i = 0; i < 60; i++) {
      final double middle = 0.5 * (inside + beyond);
      if (insideDistance(middle, solution) > 0.0) {
        inside = middle;
      } else {
        beyond = middle;
      }
    }
    return beyond;
  }

  /** The distance of term {@link #fFired} to the surface it reached, positive in its stretch. */
  private double insideDistance(double t, DenseOutputModel solution) {
    final double[] state = solution.getInterpolatedState(t).getPrimaryState();
    final double inside =
        fSide[fFired] * distance(fFired, rules(fSystem.substitutions(t, state), fSide));
    return fFiredOther ? 1.0 - inside : inside;
  }

  /**
   * The state at <code>end</code> with the current values of the terms, by the classical
   * Runge-Kutta method over the short time from <code>t</code>.
   *
   * @param otherwise the state if the rates have no value
   */
  private double[] follow(double t, double[] state, double end, double[] otherwise) {
    final double h = (end - t) / LATE_STEPS;
    double[] y = state;
    for (int step = 0; step < LATE_STEPS; step++) {
      final double time = t + step * h;
      final double[] k1 = derivatives(time, y, fSide.clone());
      final double[] k2 = derivatives(time + 0.5 * h, moved(y, 0.5 * h, k1), fSide.clone());
      final double[] k3 = derivatives(time + 0.5 * h, moved(y, 0.5 * h, k2), fSide.clone());
      final double[] k4 = derivatives(time + h, moved(y, h, k3), fSide.clone());
      y = moved(moved(moved(moved(y, h / 6.0, k1), h / 3.0, k2), h / 3.0, k3), h / 6.0, k4);
    }
    return isFinite(y) ? y : otherwise;
  }

  private static double[] moved(double[] y, double h, double[] rates) {
    final double[] result = y.clone();
    for (int i = 0; i < result.length; i++) {
      result[i] += h * rates[i];
    }
    return result;
  }

  /** Choose the values after the term {@link #fFired} reached a surface or left its one. */
  private void toNextValues(double t, double[] state) {
    if (fFired >= 0 && fFiredOther) {
      fSurface[fFired] += fSide[fFired];
      fSide[fFired] = -fSide[fFired];
    }
    choose(t, state, fFired >= 0 && fFiredExit != 0.0 ? fFired : NOTHING, fFiredExit);
  }

  // ---- the integration with more digits ---------------------------------------------------------

  /** A function which is positive in a stretch, and what its zero is for the switching term. */
  private static final class Watch {
    final int term;
    final double exit;
    final boolean other;
    final IExpr function;

    Watch(int term, double exit, boolean other, IExpr function) {
      this.term = term;
      this.exit = exit;
      this.other = other;
      this.function = function;
    }
  }

  /**
   * Integrate with <code>digits</code> digits to both ends of the range. The crossings of the
   * surfaces are located with these digits, too.
   *
   * @return <code>null</code> if there are no switching terms, or the solution has no Taylor series
   *         on one of its stretches
   */
  static ApfloatTaylorModel solvePrecisely(FirstOrderSystem system, IExpr tMin, IExpr tMax,
      int digits, int maxSteps, EvalEngine engine) {
    final List<ApfloatTaylorModel.Piece> pieces = new ArrayList<ApfloatTaylorModel.Piece>();
    try {
      for (int direction = -1; direction <= 1; direction += 2) {
        final NDSolveSwitching switching = create(system, direction > 0, engine);
        if (switching == null || !switching.propagatePrecisely(system,
            direction > 0 ? tMax : tMin, direction, digits, maxSteps, pieces)) {
          return null;
        }
      }
    } catch (NDSolveTaylor.UnsupportedFunction ex) {
      return null;
    }
    return pieces.isEmpty() ? null
        : new ApfloatTaylorModel(pieces, NDSolveTaylor.workingDigits(digits), digits);
  }

  /** @return <code>false</code> if the switching terms chatter or can't be solved for */
  private boolean propagatePrecisely(FirstOrderSystem system, IExpr end, int direction, int digits,
      int maxSteps, List<ApfloatTaylorModel.Piece> pieces) {
    final NDSolveTaylor numbers = new NDSolveTaylor(system.timeVar, fSystem.stateExpressions,
        new IExpr[0], new IExpr[0], new boolean[0], digits, pieces, fEngine);
    final Apfloat target = numbers.number(end);
    Apfloat t = numbers.number(system.exactStart);
    if (target.subtract(t).signum() != direction) {
      return true;
    }
    Apfloat[] state = new Apfloat[system.exactState.length];
    for (int i = 0; i < state.length; i++) {
      state[i] = numbers.number(system.exactState[i]);
    }
    choose(t.doubleValue(), machine(state), NOTHING, 0.0);
    final int first = pieces.size();
    final double progress =
        1.0e-10 * Math.max(1.0, Math.abs(target.doubleValue() - t.doubleValue()));
    int stalled = 0;
    while (true) {
      final Frozen frozen = frozen();
      final int steps = maxSteps - (pieces.size() - first);
      if (steps <= 0 || stalled > MAX_STALLED_STRETCHES || (isSliding() && !frozen.closed)) {
        return false;
      }
      final List<Watch> watches = watches(frozen.values);
      final IExpr[] functions = new IExpr[watches.size()];
      final boolean[] mayTouch = new boolean[functions.length];
      for (int i = 0; i < functions.length; i++) {
        functions[i] = watches.get(i).function;
        // a sliding term may take the value at one of its ends for a moment
        mayTouch[i] = watches.get(i).exit != 0.0;
      }
      final NDSolveTaylor integrator = new NDSolveTaylor(system.timeVar, fSystem.stateExpressions,
          frozen.system.derivatives, functions, mayTouch, digits, pieces, fEngine);
      final double from = t.doubleValue();
      t = integrator.advance(t, state, target, direction, steps);
      state = integrator.endState();
      if (integrator.fired() < 0) {
        return true;
      }
      stalled = Math.abs(t.doubleValue() - from) <= progress ? stalled + 1 : 0;
      final Watch watch = watches.get(integrator.fired());
      fFired = watch.term;
      fFiredExit = watch.exit;
      fFiredOther = watch.other;
      toNextValues(t.doubleValue(), machine(state));
    }
  }

  private static double[] machine(Apfloat[] state) {
    final double[] result = new double[state.length];
    for (int i = 0; i < result.length; i++) {
      result[i] = state[i].doubleValue();
    }
    return result;
  }

  /** The functions which are positive in the stretch with the current values. */
  private List<Watch> watches(IAST values) {
    final List<Watch> result = new ArrayList<Watch>();
    for (int k = 0; k < fSide.length; k++) {
      if (fSliding[k]) {
        final IExpr value = F.subst(fTerms[k], values);
        final IExpr high = F.ZZ(Math.round(value(k, 1.0)));
        final IExpr low = F.ZZ(Math.round(value(k, -1.0)));
        result.add(new Watch(k, 1.0, false, fEngine.evaluate(F.Subtract(high, value))));
        result.add(new Watch(k, -1.0, false, fEngine.evaluate(F.Subtract(value, low))));
      } else {
        final IExpr inside = fEngine.evaluate(F.Times(F.ZZ(Math.round(fSide[k])),
            F.Subtract(F.subst(fArguments[k], values), F.ZZ(Math.round(fSurface[k])))));
        result.add(new Watch(k, 0.0, false, inside));
        if (fIsFloor[k]) {
          result.add(new Watch(k, 0.0, true, fEngine.evaluate(F.Subtract(F.C1, inside))));
        }
      }
    }
    return result;
  }

  private boolean isSliding() {
    for (boolean s : fSliding) {
      if (s) {
        return true;
      }
    }
    return false;
  }

  /** The value of a switching term on the side <code>side</code> of the surface next to it. */
  private double value(int k, double side) {
    return fIsFloor[k] ? fSurface[k] + 0.5 * (side - 1.0) : 0.5 * (side + 1.0);
  }

  /** The right hand sides for the current values, with the sliding terms solved for if possible. */
  private Frozen frozen() {
    return frozen(fSide, true);
  }

  /**
   * The right hand sides for the values of the terms on the sides <code>sides</code>. The terms
   * which slide stay symbols, unless <code>close</code> is <code>true</code> and they can be solved
   * for.
   */
  private Frozen frozen(double[] sides, boolean close) {
    final List<Long> key = new ArrayList<Long>(sides.length + 1);
    for (int k = 0; k < sides.length; k++) {
      key.add(fSliding[k] ? Long.valueOf(Long.MIN_VALUE) : Long.valueOf(Math.round(value(k, sides[k]))));
    }
    key.add(close && isSliding() ? 1L : 0L);
    Frozen result = fFrozen.get(key);
    if (result == null) {
      if (fFrozen.size() >= MAX_FROZEN) {
        fFrozen.clear();
      }
      final IAST rules = exactValues(sides);
      final IExpr[] derivatives = substitute(fSystem.derivatives, rules);
      final IASTAppendable values = rules.copyAppendable();
      IExpr[] closed = close && isSliding() ? closed(derivatives, rules, values) : null;
      result = new Frozen(fSystem.restart(closed != null ? closed : derivatives, fSystem.t0,
          fSystem.initialState), closed != null, values, fEngine);
      fFrozen.put(key, result);
    }
    return result;
  }

  /** The rules for the integer values of the terms which don't slide. */
  private IAST exactValues(double[] sides) {
    final IASTAppendable rules = F.ListAlloc(sides.length);
    for (int k = 0; k < sides.length; k++) {
      if (!fSliding[k]) {
        rules.append(F.Rule(fTerms[k], F.ZZ(Math.round(value(k, sides[k])))));
      }
    }
    return rules;
  }

  /** The terms multiplied by an exact zero vanish, whether they have a value there or not. */
  private IExpr[] substitute(IExpr[] expressions, IAST rules) {
    final IExpr[] result = new IExpr[expressions.length];
    for (int i = 0; i < result.length; i++) {
      final IExpr replaced = F.subst(expressions[i], rules);
      result[i] = replaced == expressions[i] ? replaced : fEngine.evaluate(replaced);
    }
    return result;
  }

  /**
   * The right hand sides with the values of one or two sliding terms solved for, if the rates of
   * their switching functions are linear in them.
   *
   * @param values receives the rules for the values of the sliding terms
   * @return <code>null</code> if they aren't
   */
  private IExpr[] closed(IExpr[] derivatives, IAST rules, IASTAppendable values) {
    final List<Integer> slide = new ArrayList<Integer>();
    for (int k = 0; k < fSliding.length; k++) {
      if (fSliding[k]) {
        slide.add(k);
      }
    }
    final int m = slide.size();
    if (m > 2 || fSystem.massMatrix != null) {
      return null;
    }
    // the rates c + a.T of the switching functions
    final IExpr[] c = new IExpr[m];
    final IExpr[][] a = new IExpr[m][m];
    for (int i = 0; i < m; i++) {
      final int k = slide.get(i);
      final IASTAppendable sum = F.PlusAlloc(derivatives.length + 1);
      sum.append(F.subst(fTimeRates[k], rules));
      for (int j = 0; j < derivatives.length; j++) {
        if (fGradients[k][j] != null) {
          sum.append(F.Times(F.subst(fGradients[k][j], rules), derivatives[j]));
        }
      }
      final IExpr rate = fEngine.evaluate(sum);
      for (int j = 0; j < m; j++) {
        a[i][j] = fEngine.evaluate(F.D(rate, fTerms[slide.get(j)]));
      }
      IExpr constant = rate;
      for (int j = 0; j < m; j++) {
        constant = F.subst(constant, fTerms[slide.get(j)], F.C0);
        for (int l = 0; l < m; l++) {
          if (!a[i][j].isFree(fTerms[slide.get(l)])) {
            return null;
          }
        }
      }
      c[i] = constant;
    }
    final IExpr determinant = fEngine.evaluate(
        m == 1 ? a[0][0] : F.Subtract(F.Times(a[0][0], a[1][1]), F.Times(a[0][1], a[1][0])));
    if (determinant.isPossibleZero(true)) {
      return null;
    }
    final IASTAppendable solution = F.ListAlloc(m);
    if (m == 1) {
      solution.append(F.Rule(fTerms[slide.get(0)], F.Negate(F.Divide(c[0], determinant))));
    } else {
      for (int j = 0; j < 2; j++) {
        final int o = 1 - j;
        final IExpr numerator = F.Subtract(F.Times(c[o], a[j][o]), F.Times(c[j], a[o][o]));
        solution.append(F.Rule(fTerms[slide.get(j)], F.Divide(numerator, determinant)));
      }
    }
    values.appendArgs(solution);
    final IExpr[] result = substitute(derivatives, solution);
    for (int i = 0; i < result.length; i++) {
      if (result[i].leafCount() <= MAX_EXPANDED_LEAVES) {
        // what keeps the solution on the surface cancels here
        result[i] = F.evalExpandAll(result[i], fEngine);
      }
    }
    return result;
  }

  /** The rules of the state, together with the values of the switching terms on their sides. */
  private IAST rules(IAST stateRules, double[] sides) {
    final IASTAppendable rules = F.ListAlloc(stateRules.argSize() + sides.length);
    rules.appendArgs(stateRules);
    for (int k = 0; k < sides.length; k++) {
      rules.append(F.Rule(fTerms[k], fSliding[k] ? F.num(value(k, sides[k]))
          : F.ZZ(Math.round(value(k, sides[k])))));
    }
    return rules;
  }

  /** The distance of switching function <code>k</code> from its surface. */
  private double distance(int k, IAST rules) {
    return fEngine.evalN(F.subst(fArguments[k], rules)).evalfNaN() - fSurface[k];
  }

  /**
   * The derivative of switching function <code>k</code> along the integration, where the state has
   * the derivative <code>stateDot</code>.
   */
  private double rate(int k, IAST rules, double[] stateDot) {
    double rate = fEngine.evalN(F.subst(fTimeRates[k], rules)).evalfNaN();
    for (int i = 0; i < stateDot.length; i++) {
      if (fGradients[k][i] != null) {
        rate += fEngine.evalN(F.subst(fGradients[k][i], rules)).evalfNaN() * stateDot[i];
      }
    }
    return fDirection * rate;
  }

  /** The size of the state, which the tolerances of the switching functions are relative to. */
  private static double scale(double[] state) {
    double scale = 1.0;
    for (double value : state) {
      scale = Math.max(scale, Math.abs(value));
    }
    return scale;
  }

  private static boolean isFinite(double[] values) {
    for (double value : values) {
      if (!Double.isFinite(value)) {
        return false;
      }
    }
    return true;
  }

  /** The derivative of the state for the terms on the sides <code>sides</code>. */
  private double[] derivative(double t, double[] state, IAST stateRules, double[] sides) {
    final Frozen frozen = frozen(sides, false);
    if (isSliding()) {
      return frozen.ode.evaluate(rules(stateRules, sides));
    }
    final double[] stateDot = frozen.ode.computeDerivatives(t, state);
    return isFinite(stateDot) ? stateDot : beyond(t, state, stateRules, stateDot);
  }

  /**
   * The derivative at a state beyond the surface at which a stretch ends, where the branch of the
   * stretch may have no value, like <code>Sqrt(y(t))</code> below <code>y == 0</code>: the one of
   * the branch which holds there.
   *
   * @param stateDot the derivative of the branch, which isn't finite
   */
  private double[] beyond(double t, double[] state, IAST stateRules, double[] stateDot) {
    if (!isFinite(state)) {
      return stateDot;
    }
    final double[] surface = fSurface.clone();
    try {
      final double[] sides = fSide.clone();
      boolean changed = false;
      for (int k = 0; k < sides.length; k++) {
        final double s = distance(k, rules(stateRules, sides));
        final double before = value(k, sides[k]);
        settle(k, s, sides);
        changed |= value(k, sides[k]) != before;
      }
      return changed ? frozen(sides, false).ode.computeDerivatives(t, state) : stateDot;
    } finally {
      System.arraycopy(surface, 0, fSurface, 0, surface.length);
    }
  }

  /** Set the surface and side of term <code>k</code>, <code>s</code> away from its surface. */
  private void settle(int k, double s, double[] sides) {
    if (fIsFloor[k] && Double.isFinite(s)) {
      final double shift = Math.floor(s);
      if (shift != 0.0 && shift != -1.0) {
        fSurface[k] += shift;
        sides[k] = 1.0;
        return;
      }
    }
    sides[k] = s >= 0.0 ? 1.0 : -1.0;
  }

  /**
   * The derivative of the state, with the sides of the sliding switching terms solved for, by
   * Newton's method, so that their switching functions don't change.
   *
   * @param sides the sides of the switching terms, where the search for those of the sliding ones
   *        starts; receives them
   */
  private double[] derivatives(double t, double[] state, double[] sides) {
    final IAST stateRules = fSystem.substitutions(t, state);
    double[] stateDot = derivative(t, state, stateRules, sides);
    int m = 0;
    final int[] slide = new int[sides.length];
    for (int k = 0; k < sides.length; k++) {
      if (fSliding[k]) {
        slide[m++] = k;
      }
    }
    if (m == 0) {
      return stateDot;
    }
    final double h = 1.0e-4;
    for (int iteration = 0; iteration < 10; iteration++) {
      final double[] residual = new double[m];
      double norm = 0.0;
      double scale = 1.0;
      IAST rules = rules(stateRules, sides);
      for (int a = 0; a < m; a++) {
        residual[a] = rate(slide[a], rules, stateDot);
        norm = Math.max(norm, Math.abs(residual[a]));
      }
      for (double d : stateDot) {
        scale = Math.max(scale, Math.abs(d));
      }
      if (!(norm > 1.0e-15 * scale)) {
        break;
      }
      final double[][] jacobian = new double[m][m];
      for (int b = 0; b < m; b++) {
        final double[] shifted = sides.clone();
        shifted[slide[b]] += h;
        final double[] shiftedDot = derivative(t, state, stateRules, shifted);
        rules = rules(stateRules, shifted);
        for (int a = 0; a < m; a++) {
          jacobian[a][b] = (rate(slide[a], rules, shiftedDot) - residual[a]) / h;
        }
      }
      final double[] step;
      try {
        step = new LUDecomposition(new Array2DRowRealMatrix(jacobian, false)).getSolver()
            .solve(new ArrayRealVector(residual, false)).toArray();
      } catch (MathRuntimeException mre) {
        // the switching terms don't change how the switching functions move
        break;
      }
      for (int a = 0; a < m; a++) {
        sides[slide[a]] -= step[a];
      }
      stateDot = derivative(t, state, stateRules, sides);
      if (NDSolve.maxNorm(step) <= 1.0e-15) {
        break;
      }
    }
    return stateDot;
  }

  /**
   * Choose the values of the switching terms at <code>t</code>: the side of every switching
   * function which is away from its surface, and for the ones which are on it the sides the flow
   * leads to, or sliding where the flows on both sides lead to the surface.
   *
   * @param exit the sliding term which left its surface, or {@link #NOTHING}
   * @param exitSide the side it left it to
   */
  private void choose(double t, double[] state, int exit, double exitSide) {
    final IAST stateRules = fSystem.substitutions(t, state);
    final double tolerance = SURFACE_TOLERANCE * scale(state);
    if (exit >= 0) {
      fSide[exit] = exitSide;
      fSliding[exit] = false;
    }
    // a switching function may depend on the values of other terms, which are chosen here
    for (int pass = 0; pass < 4; pass++) {
      final double[] before = fSide.clone();
      final List<Integer> onSurface = new ArrayList<Integer>();
      for (int k = 0; k < fSide.length; k++) {
        double s = distance(k, rules(stateRules, fSide));
        if (fIsFloor[k] && Double.isFinite(s) && Math.abs(s) > tolerance) {
          // the surface next to the function
          final double nearest = Math.rint(s);
          fSurface[k] += nearest;
          s -= nearest;
        }
        if (Math.abs(s) <= tolerance) {
          onSurface.add(k);
        } else {
          fSide[k] = s > 0.0 ? 1.0 : -1.0;
          fSliding[k] = false;
        }
      }
      if (onSurface.isEmpty()) {
        return;
      }
      if (onSurface.size() > MAX_CONFIGURED
          || !(configure(t, state, stateRules, onSurface, exit)
              || (exit >= 0 && configure(t, state, stateRules, onSurface, NOTHING)))) {
        for (int k : onSurface) {
          if (k != exit) {
            chooseSide(t, state, stateRules, k);
          }
        }
      }
      if (Arrays.equals(before, fSide)) {
        return;
      }
    }
  }

  /**
   * Find sides for the terms which are on their surfaces which agree with the flow they lead to:
   * the switching function of a term on the upper side rises, on the lower side it falls, and one
   * which slides is led back to the surface from both sides. The configurations with the fewest
   * sliding terms are tried first, and of these the ones next to the current sides.
   *
   * @param fixed a term whose side isn't changed, or {@link #NOTHING}
   * @return <code>false</code> if there are none; the sides are unchanged then
   */
  private boolean configure(double t, double[] state, IAST stateRules, List<Integer> onSurface,
      int fixed) {
    final double[] sides = fSide.clone();
    final boolean[] sliding = fSliding.clone();
    final int m = onSurface.size();
    int count = 1;
    for (int i = 0; i < m; i++) {
      count *= 3;
    }
    final List<int[]> configurations = new ArrayList<int[]>(count);
    for (int c = 0; c < count; c++) {
      // 0: the current side, 1: the other side, 2: sliding
      final int[] choice = new int[m + 1];
      boolean admissible = true;
      for (int i = 0, rest = c; i < m; i++, rest /= 3) {
        choice[i] = rest % 3;
        choice[m] += choice[i] == 2 ? m + 1 : choice[i];
        admissible &= choice[i] == 0 || onSurface.get(i) != fixed;
      }
      if (admissible) {
        configurations.add(choice);
      }
    }
    configurations.sort((x, y) -> Integer.compare(x[m], y[m]));
    for (int strict = 1; strict >= 0; strict--) {
      for (int[] choice : configurations) {
        fEngine.checkTimeLimit();
        for (int i = 0; i < m; i++) {
          final int k = onSurface.get(i);
          final double current = sides[k] >= 0.0 ? 1.0 : -1.0;
          fSliding[k] = choice[i] == 2;
          fSide[k] = choice[i] == 2 ? (sliding[k] ? sides[k] : 0.0)
              : choice[i] == 1 ? -current : current;
        }
        if (isConsistent(t, state, stateRules, onSurface, fixed, strict == 1)) {
          return true;
        }
      }
    }
    System.arraycopy(sides, 0, fSide, 0, sides.length);
    System.arraycopy(sliding, 0, fSliding, 0, sliding.length);
    return false;
  }

  /**
   * Whether the current sides agree with the flow, solving for the ones which slide.
   *
   * @param strict <code>false</code> to allow a flow along the surface of a term which doesn't
   *        slide
   */
  private boolean isConsistent(double t, double[] state, IAST stateRules, List<Integer> onSurface,
      int fixed, boolean strict) {
    final double[] stateDot = derivatives(t, state, fSide);
    double speed = 1.0;
    for (double d : stateDot) {
      if (Double.isNaN(d)) {
        return false;
      }
      speed = Math.max(speed, Math.abs(d));
    }
    // a rate which is zero up to the error of the state is zero: at the edge of a sliding region
    // the flow on one side runs along the surface
    final double tolerance = SURFACE_TOLERANCE * speed;
    final IAST rules = rules(stateRules, fSide);
    for (int k : onSurface) {
      final double rate = rate(k, rules, stateDot);
      if (!fSliding[k]) {
        if (k != fixed && !(fSide[k] * rate > (strict ? tolerance : -tolerance))) {
          return false;
        }
        continue;
      }
      if (!(Math.abs(rate) <= tolerance) || !(Math.abs(fSide[k]) <= 1.0 + SURFACE_TOLERANCE)) {
        return false;
      }
      final double ratePlus = sideRate(t, state, stateRules, k, 1.0);
      final double rateMinus = sideRate(t, state, stateRules, k, -1.0);
      if (!(ratePlus <= tolerance && rateMinus >= -tolerance
          && rateMinus - ratePlus > tolerance)) {
        return false;
      }
    }
    return true;
  }

  /** The rate of switching function <code>k</code> with its term on the side <code>side</code>. */
  private double sideRate(double t, double[] state, IAST stateRules, int k, double side) {
    final double[] sides = fSide.clone();
    sides[k] = side;
    return rate(k, rules(stateRules, sides), derivative(t, state, stateRules, sides));
  }

  /** Choose the value of one term on its surface, the other ones given. */
  private void chooseSide(double t, double[] state, IAST stateRules, int k) {
    double ratePlus = sideRate(t, state, stateRules, k, 1.0);
    double rateMinus = sideRate(t, state, stateRules, k, -1.0);
    final double tolerance =
        SURFACE_TOLERANCE * Math.max(1.0, Math.max(Math.abs(ratePlus), Math.abs(rateMinus)));
    ratePlus = Math.abs(ratePlus) <= tolerance ? 0.0 : ratePlus;
    rateMinus = Math.abs(rateMinus) <= tolerance ? 0.0 : rateMinus;
    fSliding[k] = false;
    if (ratePlus > 0.0 && rateMinus >= 0.0) {
      fSide[k] = 1.0;
    } else if (rateMinus < 0.0 && ratePlus <= 0.0) {
      fSide[k] = -1.0;
    } else if (ratePlus <= 0.0 && rateMinus >= 0.0 && ratePlus != rateMinus) {
      fSliding[k] = true;
      fSide[k] = Math.max(-1.0, Math.min(1.0, (ratePlus + rateMinus) / (rateMinus - ratePlus)));
    } else {
      // flows which lead away on both sides, or along the surface: the side stays
      fSide[k] = fSide[k] >= 0.0 ? 1.0 : -1.0;
    }
  }

  /**
   * The detectors of the stretch which starts with the current values: where a switching function
   * reaches a surface, or a sliding term reaches one of the sides.
   */
  private List<ODEEventDetector> detectors(double[] state, MethodSettings method) {
    final double margin = SURFACE_MARGIN * scale(state);
    final List<SwitchDetector> detectors = new ArrayList<SwitchDetector>();
    for (int k = 0; k < fSide.length; k++) {
      if (fSliding[k]) {
        detectors.add(new SwitchDetector(k, 1.0, false, 0.0, method));
        detectors.add(new SwitchDetector(k, -1.0, false, 0.0, method));
      } else {
        detectors.add(new SwitchDetector(k, 0.0, false, margin, method));
        if (fIsFloor[k]) {
          detectors.add(new SwitchDetector(k, 0.0, true, margin, method));
        }
      }
    }
    // A function which rises through zero is not looked for at all: near the start of a stretch,
    // or along a sliding region, it may stay within its rounding errors of zero for a while, and
    // every crossing of them would be located.
    final FilterType decreasing = fDirection > 0.0 ? FilterType.TRIGGER_ONLY_DECREASING_EVENTS
        : FilterType.TRIGGER_ONLY_INCREASING_EVENTS;
    final List<ODEEventDetector> result = new ArrayList<ODEEventDetector>();
    for (SwitchDetector detector : detectors) {
      result.add(new EventSlopeFilter<>(detector, decreasing));
    }
    return result;
  }

  /** The right hand sides of a stretch, in which no term slides or all which do are solved for. */
  private final class BranchODE implements OrdinaryDifferentialEquation {
    private final Frozen fBranch;

    BranchODE(Frozen branch) {
      this.fBranch = branch;
    }

    @Override
    public int getDimension() {
      return fSystem.stateDimension();
    }

    @Override
    public double[] computeDerivatives(double t, double[] state) {
      final double[] stateDot = fBranch.ode.computeDerivatives(t, state);
      return fBranch.closed || isFinite(stateDot) ? stateDot
          : beyond(t, state, fSystem.substitutions(t, state), stateDot);
    }
  }

  /** The right hand sides of a stretch with sliding terms, which are solved for at every state. */
  private final class SlidingODE implements OrdinaryDifferentialEquation {
    @Override
    public int getDimension() {
      return fSystem.stateDimension();
    }

    @Override
    public double[] computeDerivatives(double t, double[] state) {
      return derivatives(t, state, fSide);
    }
  }

  /**
   * Stops the integration where a switching function reaches its surface, or a sliding switching
   * term leaves the interval between its values.
   */
  private final class SwitchDetector implements ODEEventDetector {
    private final int fSwitch;
    /** The side a sliding term leaves its surface to, or <code>0</code>. */
    private final double fExit;
    /** <code>true</code> for the surface at the other end of the cell of <code>Floor(s)</code>. */
    private final boolean fOther;
    /** The side of the term inside the stretch. */
    private final double fInside;
    /** How far the switching function goes past the surface before the stretch ends. */
    private final double fMargin;
    private final MethodSettings fSettings;
    private final BracketedUnivariateSolver<UnivariateFunction> fSolver;

    SwitchDetector(int k, double exit, boolean other, double margin, MethodSettings settings) {
      this.fSwitch = k;
      this.fExit = exit;
      this.fOther = other;
      this.fInside = fSide[k];
      this.fMargin = margin;
      this.fSettings = settings;
      this.fSolver = settings.createSolver();
    }

    /**
     * Positive inside the stretch: the distance from the surface, or for a sliding term the one of
     * its side from {@link #fExit}; both shifted by a margin, so that the rounding errors of a
     * function which starts at zero don't make it cross zero.
     */
    @Override
    public double g(ODEStateAndDerivative state) {
      if (fExit != 0.0) {
        final double[] sides = fSide.clone();
        derivatives(state.getTime(), state.getPrimaryState(), sides);
        return 1.0 + SURFACE_MARGIN - fExit * sides[fSwitch];
      }
      final IAST stateRules = fSystem.substitutions(state.getTime(), state.getPrimaryState());
      final double inside = fInside * distance(fSwitch, rules(stateRules, fSide));
      return fMargin + (fOther ? 1.0 - inside : inside);
    }

    @Override
    public AdaptableInterval getMaxCheckInterval() {
      return AdaptableInterval.of(fSettings.eventCheckInterval);
    }

    @Override
    public int getMaxIterationCount() {
      return fSettings.eventMaxIterations;
    }

    @Override
    public BracketedUnivariateSolver<UnivariateFunction> getSolver() {
      return fSolver;
    }

    @Override
    public ODEEventHandler getHandler() {
      return (state, detector, increasing) -> {
        // only a function which decreases to zero along the integration leaves the stretch; one
        // which rises from zero is the start of the stretch
        if (increasing == (fDirection > 0.0)) {
          return Action.CONTINUE;
        }
        fFired = fSwitch;
        fFiredExit = fExit;
        fFiredOther = fOther;
        return Action.STOP;
      };
    }
  }

  /**
   * An event of the equations. An action which changes the state stops the stretch, because the
   * switching functions jump with the state.
   */
  private final class StoppingDetector implements ODEEventDetector {
    private final ODEEventDetector fDetector;

    StoppingDetector(ODEEventDetector detector) {
      this.fDetector = detector;
    }

    @Override
    public void init(ODEStateAndDerivative initial, double finalTime) {
      fDetector.init(initial, finalTime);
    }

    @Override
    public void reset(ODEStateAndDerivative intermediate, double finalTime) {
      fDetector.reset(intermediate, finalTime);
    }

    @Override
    public double g(ODEStateAndDerivative state) {
      return fDetector.g(state);
    }

    @Override
    public AdaptableInterval getMaxCheckInterval() {
      return fDetector.getMaxCheckInterval();
    }

    @Override
    public int getMaxIterationCount() {
      return fDetector.getMaxIterationCount();
    }

    @Override
    public BracketedUnivariateSolver<UnivariateFunction> getSolver() {
      return fDetector.getSolver();
    }

    @Override
    public ODEEventHandler getHandler() {
      final ODEEventHandler handler = fDetector.getHandler();
      return (state, detector, increasing) -> {
        final Action action = handler.eventOccurred(state, fDetector, increasing);
        if (action != Action.RESET_STATE) {
          return action;
        }
        final ODEState changed = handler.resetState(fDetector, state);
        fResetState = changed.getPrimaryState().clone();
        fFired = RESET;
        return Action.STOP;
      };
    }
  }
}
