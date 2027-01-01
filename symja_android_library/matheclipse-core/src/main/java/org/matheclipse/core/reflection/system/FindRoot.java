package org.matheclipse.core.reflection.system;

import java.util.Map;
import java.util.function.Supplier;
import org.hipparchus.analysis.UnivariateFunction;
import org.hipparchus.analysis.solvers.BaseAbstractUnivariateSolver;
import org.hipparchus.analysis.solvers.BisectionSolver;
import org.hipparchus.analysis.solvers.BracketingNthOrderBrentSolver;
import org.hipparchus.analysis.solvers.IllinoisSolver;
import org.hipparchus.analysis.solvers.MullerSolver;
import org.hipparchus.analysis.solvers.NewtonRaphsonSolver;
import org.hipparchus.analysis.solvers.PegasusSolver;
import org.hipparchus.analysis.solvers.RegulaFalsiSolver;
import org.hipparchus.analysis.solvers.RiddersSolver;
import org.hipparchus.analysis.solvers.SecantSolver;
import org.hipparchus.complex.Complex;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.AssignedSymbols;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.Assumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.optimization.ProblemPrecision;
import com.google.common.collect.ImmutableMap;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * <pre>
 * <code>FindRoot(f, {x, xmin, xmax})
 * </code>
 * </pre>
 * 
 * <p>
 * searches for a numerical root of <code>f</code> for the variable <code>x</code>, in the range
 * <code>xmin</code> to <code>xmax</code>.
 * </p>
 * 
 * <pre>
 * <code>FindRoot(f, {x, xmin, xmax}, MaxIterations-&gt;maxiter)
 * </code>
 * </pre>
 * 
 * <p>
 * searches for a numerical root of <code>f</code> for the variable <code>x</code>, with
 * <code>maxiter</code> iterations. The default maximum iteraton is <code>100</code>.
 * </p>
 * 
 * <pre>
 * <code>FindRoot(f, {x, xmin, xmax}, Method-&gt;method_name)
 * </code>
 * </pre>
 * 
 * <p>
 * searches for a numerical root of <code>f</code> for the variable <code>x</code>, with one of the
 * method names listed below.
 * </p>
 * 
 * <pre>
 * <code>FindRoot({f(x1,x2,...), g(x1,x2,...), ...}, {{x1, initialValue1}, {x2, initialValue2}, ...})
 * </code>
 * </pre>
 * 
 * <p>
 * searches a multivariate root with Newton's iteration method for a differentiable, multivariate,
 * vector-valued function.
 * </p>
 * 
 * <pre>
 * <code>FindRoot({f(x1,x2,...), g(x1,x2,...), ...}, {x1, initialValue1}, {x2, initialValue2}, ...)
 * </code>
 * </pre>
 * 
 * <p>
 * the same search, with each start specification written as its own argument.
 * </p>
 * 
 * <p>
 * A start specification may name a second value, <code>{x, initialValue, secondValue}</code>. For
 * the bracketing methods listed below it is the other end of the interval to search; otherwise it
 * sets the width of the first step of the difference quotient described below, and the later steps
 * determine their own width.
 * </p>
 * 
 * <p>
 * The default method differentiates the equations. A function which is only defined for numeric
 * arguments - one guarded by <code>NumericQ</code>, or one which wraps a numerical solver like
 * <code>NDSolve</code> - has no derivative to differentiate, so the difference quotient is used
 * instead: for one variable that is the secant method, and for several it is a jacobian matrix
 * built by finite differences once and then kept up to date with the rank one updates of Broyden's
 * method - one evaluation of the equations per step, where a fresh finite difference matrix would
 * cost one per entry. This matters when evaluating the equations is expensive. Steps are halved
 * until they make the residual smaller. From complex start values the same iteration runs in
 * complex arithmetic. The same difference quotient iteration takes over for one variable when the
 * derivative is not a finite number at the start value, where Newton's method could not take a
 * step.
 * </p>
 * 
 * <p>
 * If <code>MaxIterations</code> is used up before the search converges, <code>FindRoot</code>
 * reports it and returns the best point it reached.
 * </p>
 *
 * <p>
 * <code>StepMonitor :&gt; expr</code> evaluates <code>expr</code> after every step the search
 * accepts, with the variables set to the point the step reached; its last evaluation sees the root
 * which is returned.
 * </p>
 * 
 * <p>
 * See
 * </p>
 * <ul>
 * <li><a href="https://en.wikipedia.org/wiki/Root-finding_algorithm">Wikipedia - Root-finding
 * algorithm</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Newton%27s_method#k_variables,_k_functions">Wikipedia
 * - Newton's method - k_variables, _k_functions</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Broyden%27s_method">Wikipedia - Broyden's
 * method</a></li>
 * </ul>
 * <h4>Brent</h4>
 * <p>
 * Implements the Brent algorithm for finding zeros of real univariate functions
 * (<code>BracketingNthOrderBrentSolver</code>). The function should be continuous but not
 * necessarily smooth. The solve method returns a zero <code>x</code> of the function <code>f</code>
 * in the given interval <code>[xmin, xmax]</code>.
 * </p>
 * <p>
 * This is the default method, if no <code>method_name</code> is given.
 * </p>
 * <h4>Newton</h4>
 * <p>
 * Implements Newton's method for finding zeros of real univariate functions. The function should be
 * continuous but not necessarily smooth.
 * </p>
 * <h4>Bisection</h4>
 * <p>
 * Implements the bisection algorithm for finding zeros of univariate real functions. The function
 * should be continuous but not necessarily smooth.
 * </p>
 * <h4>Muller</h4>
 * <p>
 * Implements the Muller's Method for root finding of real univariate functions. For reference, see
 * Elementary Numerical Analysis, ISBN 0070124477, chapter 3. Muller's method applies to both real
 * and complex functions, but here we restrict ourselves to real functions. Muller's original method
 * would have function evaluation at complex point. Since our <code>f(x)</code> is real, we have to
 * find ways to avoid that. Bracketing condition is one way to go: by requiring bracketing in every
 * iteration, the newly computed approximation is guaranteed to be real. Normally Muller's method
 * converges quadratically in the vicinity of a zero, however it may be very slow in regions far
 * away from zeros. For example,
 * <code>FindRoot(Exp(x)-1 == 0,{x,-50,100}, Method-&gt;Muller)</code>. In such case we use
 * bisection as a safety backup if it performs very poorly. The formulas here use divided
 * differences directly.
 * </p>
 * <h4>Ridders</h4>
 * <p>
 * Implements the Ridders' Method for root finding of real univariate functions. For reference, see
 * C. Ridders, A new algorithm for computing a single root of a real continuous function, IEEE
 * Transactions on Circuits and Systems, 26 (1979), 979 - 980. The function should be continuous but
 * not necessarily smooth.
 * </p>
 * <h4>Secant</h4>
 * <p>
 * Implements the Secant method for root-finding (approximating a zero of a univariate real
 * function). The solution that is maintained is not bracketed, and as such convergence is not
 * guaranteed.
 * </p>
 * <h4>RegulaFalsi</h4>
 * <p>
 * Implements the Regula Falsi or False position method for root-finding (approximating a zero of a
 * univariate real function). It is a modified Secant method. The Regula Falsi method is included
 * for completeness, for testing purposes, for educational purposes, for comparison to other
 * algorithms, etc. It is however not intended to be used for actual problems, as one of the bounds
 * often remains fixed, resulting in very slow convergence. Instead, one of the well-known modified
 * Regula Falsi algorithms can be used (Illinois or Pegasus). These two algorithms solve the
 * fundamental issues of the original Regula Falsi algorithm, and greatly out-performs it for most,
 * if not all, (practical) functions. Unlike the Secant method, the Regula Falsi guarantees
 * convergence, by maintaining a bracketed solution. Note however, that due to the finite/limited
 * precision of Java's double type, which is used in this implementation, the algorithm may get
 * stuck in a situation where it no longer makes any progress. Such cases are detected and result in
 * a ConvergenceException exception being thrown. In other words, the algorithm theoretically
 * guarantees convergence, but the implementation does not. The Regula Falsi method assumes that the
 * function is continuous, but not necessarily smooth.
 * </p>
 * <h4>Illinois</h4>
 * <p>
 * Implements the Illinois method for root-finding (approximating a zero of a univariate real
 * function). It is a modified Regula Falsi method. Like the Regula Falsi method, convergence is
 * guaranteed by maintaining a bracketed solution. The Illinois method however, should converge much
 * faster than the original Regula Falsi method. Furthermore, this implementation of the Illinois
 * method should not suffer from the same implementation issues as the Regula Falsi method, which
 * may fail to convergence in certain cases. The Illinois method assumes that the function is
 * continuous, but not necessarily smooth.
 * </p>
 * <h4>Pegasus</h4>
 * <p>
 * Implements the Pegasus method for root-finding (approximating a zero of a univariate real
 * function). It is a modified Regula Falsi method. Like the Regula Falsi method, convergence is
 * guaranteed by maintaining a bracketed solution. The Pegasus method however, should converge much
 * faster than the original Regula Falsi method. The Pegasus method should converge faster than the
 * Illinois method, another Regula Falsi-based method. The Pegasus method assumes that the function
 * is continuous, but not necessarily smooth.
 * </p>
 * <h3>Examples</h3>
 * 
 * <pre>
 * <code>&gt;&gt; FindRoot(Exp(x)==Pi^3,{x,-1,10}, Method-&gt;Bisection)
 * {x-&gt;3.434189647436142}
 * 
 * &gt;&gt; FindRoot(Sin(x), {x, -0.5, 0.5})
 * {x-&gt;0.0} 
 * </code>
 * </pre>
 * <p>
 * Using Newton's method for finding the root of a differentiable, multivariate, vector-valued
 * function.
 * </p>
 * 
 * <pre>
 * <code>&gt;&gt; FindRoot({2*x1+x2==E^(-x1), -x1+2*x2==E^(-x2)},{{x1, 0.0},{x2, 1.0}})
 * {x1-&gt;0.197594,x2-&gt;0.425514}
 * 
 * &gt;&gt; FindRoot({Exp(-Exp(-(x1+x2)))-x2*(1+x1^2), x1*Cos(x2)+x2*Sin(x1)-0.5},{x1,x2})
 * {x1-&gt;0.353247,x2-&gt;0.606082}
 * </code>
 * </pre>
 * 
 * <h3>Related terms</h3>
 * <p>
 * <a href="Factor.md">Factor</a>, <a href="Eliminate.md">Eliminate</a>,
 * <a href="NRoots.md">NRoots</a>, <a href="Solve.md">Solve</a>
 * </p>
 */
public class FindRoot extends AbstractFunctionOptionEvaluator {

  private static class UnivariateSolverSupplier implements Supplier<IExpr> {
    final IExpr originalFunction;
    final IAST variableList;
    /**
     * Starting point or minimum of a user defined interval; <code>min</code> is not allowed to be
     * <code>null</code>
     */
    final IReal min;
    /**
     * Maximum of a user defined interval; the maximum can be <code>null</code>, if no interval was
     * defined
     */
    final IReal maxMaybeNull;
    final int maxIterations;
    final String method;
    final int accuracyGoal;
    final double accuracy;
    final EvalEngine engine;
    /** the monitor of the accepted steps, or <code>null</code> */
    final StepMonitor monitor;
    /**
     * The point which a search without a root got to, or {@link Double#NaN} for a method which
     * narrows down a bracket.
     */
    double reached = Double.NaN;

    /**
     * Keep <code>x</code> as {@link #reached} if <code>f</code> is clearly closer to zero there:
     * of the equal minima of a periodic function the one found first stays.
     */
    private void reach(UnaryNumerical f, double x) {
      if (Double.isFinite(x) && (Double.isNaN(reached)
          || !(Math.abs(f.value(reached)) * (1.0 - 1.0e-6) <= Math.abs(f.value(x))))) {
        reached = x;
      }
    }

    /**
     * 
     * @param function
     * @param variableList
     * @param min starting point or minimum of a given interval; <code>min</code> is not allowed to
     *        be <code>null</code>
     * @param max maximum of a given interval; <code>max</code> can be <code>null</code>, if no
     *        interval was defined
     * @param maxIterations
     * @param method
     * @param accuracyGoal TODO
     * @param monitor the monitor of the accepted steps, or <code>null</code>
     * @param engine
     */
    public UnivariateSolverSupplier(IExpr function, IAST variableList, IReal min, IReal max,
        int maxIterations, String method, int accuracyGoal, StepMonitor monitor,
        EvalEngine engine) {
      this.originalFunction = function;
      this.variableList = variableList;
      this.min = min;
      this.maxMaybeNull = max;
      this.maxIterations = maxIterations;
      this.method = method;
      this.accuracyGoal = accuracyGoal;
      this.accuracy = accuracy(accuracyGoal);
      this.monitor = monitor;
      this.engine = engine;
    }

    /**
     * A few more Newton steps from the root the solver stopped at, taken while they make the
     * residual smaller and only change the last digits: the solver stops once its step is below the
     * accuracy, which leaves the last digits of a simple root off by a few units. At a multiple
     * root the steps stay large and the root is left as the requested accuracy found it.
     */
    @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
        justification = "a zero slope or an unchanged point ends the Newton steps")
    private static double polish(UnaryNumerical f, double x) {
      double fx = Math.abs(f.value(x));
      for (int i = 0; i < 3 && fx > 0.0; i++) {
        double slope = f.derivative().value(x);
        if (!Double.isFinite(slope) || slope == 0.0) {
          break;
        }
        double next = x - f.value(x) / slope;
        double fNext = Math.abs(f.value(next));
        if (!(fNext <= fx) || next == x
            || Math.abs(next - x) > 1.0e-10 * Math.max(1.0, Math.abs(x))) {
          break;
        }
        x = next;
        fx = fNext;
      }
      return x;
    }

    /**
     * Test if the derivative of <code>function</code> keeps an unevaluated
     * <code>Derivative(..)(g)</code>, which only numerical differentiation can give a value.
     */
    private static boolean hasOpaqueDerivative(IExpr function, ISymbol xVar, EvalEngine engine) {
      IExpr derivative = engine.evalQuiet(F.D(function, xVar));
      return !derivative.isFree(e -> e.isAST(S.Derivative), true);
    }

    /**
     * The secant method from the start values <code>x0</code> and <code>x1</code> in complex
     * arithmetic: <code>FindRoot(Log(x) == -2, {x, 0.3, -0.4})</code> reaches the root through
     * values where the logarithm is complex.
     *
     * @return {@link F#NIL} if the iteration doesn't converge
     */
    private IExpr complexSecant(IExpr function, ISymbol xVar, double x0, double x1) {
      Complex previous = new Complex(x0);
      Complex current = new Complex(x1);
      Complex fPrevious = complexValue(function, xVar, previous);
      Complex fCurrent = complexValue(function, xVar, current);
      for (int i = 0; i < maxIterations; i++) {
        if (fPrevious == null || fCurrent == null) {
          return F.NIL;
        }
        Complex slope = fCurrent.subtract(fPrevious);
        if (slope.isZero()) {
          return F.NIL;
        }
        Complex next =
            current.subtract(fCurrent.multiply(current.subtract(previous)).divide(slope));
        previous = current;
        fPrevious = fCurrent;
        current = next;
        fCurrent = complexValue(function, xVar, current);
        if (current.subtract(previous).norm() <= accuracy * Math.max(1.0, current.norm())) {
          if (fCurrent == null) {
            return F.NIL;
          }
          // a few more steps while they make the residual smaller fix the last digits
          for (int j = 0; j < 5; j++) {
            slope = fCurrent.subtract(fPrevious);
            if (slope.isZero() || fCurrent.isZero()) {
              break;
            }
            next = current.subtract(fCurrent.multiply(current.subtract(previous)).divide(slope));
            Complex fNext = complexValue(function, xVar, next);
            if (fNext == null || !(fNext.norm() < fCurrent.norm())) {
              break;
            }
            previous = current;
            fPrevious = fCurrent;
            current = next;
            fCurrent = fNext;
          }
          return complexRoot(current);
        }
      }
      return F.NIL;
    }

    /**
     * Newton's method from the start value <code>x0</code> in complex arithmetic. A step which
     * doesn't make the residual smaller, or leaves the domain of the function, is halved. Near the
     * root the residual is rounding noise, so the size of the step ends the iteration, and the
     * imaginary part of a real root is rounding noise too.
     *
     * @return {@link F#NIL} if the function has a real value at <code>x0</code>, the iteration
     *         doesn't converge or the root is not real
     */
    private IExpr complexNewton(IExpr function, ISymbol xVar, double x0) {
      final IExpr derivative = engine.evalQuiet(F.D(function, xVar));
      Complex current = new Complex(x0);
      Complex fCurrent = complexValue(function, xVar, current);
      if (fCurrent == null || fCurrent.getImaginary() == 0.0) {
        return F.NIL;
      }
      for (int i = 0; i < maxIterations && fCurrent != null; i++) {
        engine.checkTimeLimit();
        Complex slope = complexValue(derivative, xVar, current);
        if (slope == null || slope.isZero()) {
          return F.NIL;
        }
        Complex step = fCurrent.divide(slope);
        if (step.norm() <= accuracy * Math.max(1.0, current.norm())) {
          Complex root = current.subtract(step);
          return Math.abs(root.getImaginary()) <= CHOP * Math.max(1.0, root.norm())
              ? F.num(root.getReal())
              : F.NIL;
        }
        Complex next = null;
        Complex fNext = null;
        for (int j = 0; j < MAX_BACKTRACK_STEPS && fNext == null; j++) {
          next = current.subtract(step);
          fNext = complexValue(function, xVar, next);
          if (fNext != null && !(fNext.norm() < fCurrent.norm())) {
            fNext = null;
          }
          step = step.multiply(0.5);
        }
        current = next;
        fCurrent = fNext;
      }
      return F.NIL;
    }

    private static IExpr complexRoot(Complex root) {
      return root.getImaginary() == 0.0 ? F.num(root.getReal())
          : F.complexNum(root.getReal(), root.getImaginary());
    }

    /** @return <code>null</code> if the function has no finite value at <code>z</code> */
    private Complex complexValue(IExpr function, ISymbol xVar, Complex z) {
      IExpr value = engine.evalQuiet(F.N(F.subst(function, xVar, F.complexNum(z))));
      if (!value.isNumber()) {
        return null;
      }
      Complex c = value.evalfc();
      return c.isNaN() || c.isInfinite() ? null : c;
    }

    /**
     * Newton's method from the start value with steps which are shortened until the function gets
     * smaller, for a search whose full steps found no root.
     *
     * @param last the point where the full steps ended, or {@link Double#NaN}
     * @return the root or {@link F#NIL}, with the point of the shortened steps in {@link #reached}
     */
    private @AllowNIL IExpr dampedNewton(IExpr function, ISymbol xVar, UnaryNumerical f,
        double last) {
      final double start = min.doubleValue();
      final double[] closest = {Double.NaN};
      final IExpr rules = boundedNewton(function, xVar, start, Double.NEGATIVE_INFINITY,
          Double.POSITIVE_INFINITY, maxIterations, accuracyGoal, closest, monitor, engine);
      if (rules.isPresent()) {
        final double root = rules.first().second().evalfNaN();
        // far out, where the function underflows to zero, is no root
        final double h = 1.0e-3 * Math.max(1.0, Math.abs(root));
        return f.value(root - h) != 0.0 && f.value(root + h) != 0.0 ? F.num(root) : F.NIL;
      }
      reach(f, closest[0]);
      final double fStart = f.value(start);
      final double fLast = Double.isNaN(last) ? Double.NaN : f.value(last);
      if (fStart * fLast < 0.0) {
        // the full steps jumped across a root
        try {
          final double root =
              new BracketingNthOrderBrentSolver(BRACKET_RELATIVE_ACCURACY, accuracy, 0.0, 5)
                  .solve(maxIterations, f, Math.min(start, last), Math.max(start, last));
          if (Math.abs(f.value(root)) <= accuracy) {
            if (monitor != null) {
              monitor.step(F.list(xVar), new double[] {root});
            }
            return F.num(polish(f, root));
          }
        } catch (MathRuntimeException mre) {
          // no root is found between the points
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr get() {
      ISymbol xVar = (ISymbol) variableList.arg1();
      IAssumptions oldAssumptions = engine.getAssumptions();
      try {
        IAssumptions assum = Assumptions.getInstance(F.Element(xVar, S.Reals));
        engine.setAssumptions(assum);
        IExpr function =
            AssignedSymbols.replaceIn(engine.evaluate(originalFunction), F.list(xVar));
        if (function.isEqual()) {
          IAST equalAST = (IAST) function;
          function = F.Plus(equalAST.arg1(), F.Negate(equalAST.arg2()));
        }
        UnaryNumerical f = new UnaryNumerical(function, xVar, true, true, Double.NaN, engine);
        BaseAbstractUnivariateSolver<UnivariateFunction> solver = null;
        // the bracketing methods narrow the interval down to the precision of x, not just to the
        // accuracy goal: the accuracy goal as the width of the last interval left a root with 7
        // correct digits; a small function value doesn't end the search either, its scale is the
        // function's
        // the absolute width a few ulps of the ends of the bracket: below the spacing of the
        // doubles there a bisection doesn't end
        double scale = Math.max(1.0, Math.abs(min.doubleValue()));
        if (maxMaybeNull != null) {
          scale = Math.max(scale, Math.abs(maxMaybeNull.doubleValue()));
        }
        final StepMonitor evaluationMonitor = EVALUATION_MONITOR.get();
        final UnivariateFunction sampled = evaluationMonitor == null ? f : x -> {
          evaluationMonitor.step(F.list(xVar), new double[] {x});
          return f.value(x);
        };
        solver = bracketingSolver(method, BRACKET_RELATIVE_ACCURACY,
            Math.min(accuracy, BRACKET_RELATIVE_ACCURACY * scale), 0.0);
        if (maxMaybeNull == null && method.equalsIgnoreCase("Secant")) {
          // one start value: the second point of the first secant is next to it
          final boolean quiet = engine.isQuietMode();
          final double[] root;
          try {
            // the caller reports a search without a root
            engine.setQuietMode(true);
            root = new BroydenSolver(F.list(function), F.list(xVar), //
                new double[] {min.doubleValue()}, new double[] {0.0}, accuracy, maxIterations,
                monitor, engine).solve();
          } finally {
            engine.setQuietMode(quiet);
          }
          if (root != null) {
            if (Math.abs(f.value(root[0])) <= accuracy) {
              return F.num(polish(f, root[0]));
            }
            reach(f, root[0]);
          }
          throw new MathIllegalStateException(LocalizedCoreFormats.CONVERGENCE_FAILED,
              maxIterations);
        }
        if (solver != null) {
          try {
            return maxMaybeNull == null //
                ? F.num(solver.solve(maxIterations, sampled, min.doubleValue()))
                : F.num(solver.solve(maxIterations, sampled, min.doubleValue(),
                    maxMaybeNull.doubleValue()));
          } catch (MathIllegalStateException mise) {
            // a multiple root at 0 isn't narrowed down to a few ulps within the evaluations: the
            // accuracy goal as the width of the last interval
            solver = bracketingSolver(method, 1.0e-14, accuracy, 1.0e-15);
          }
        } else {
          // Newton's method is the only one here which needs a derivative, and a function which is
          // only defined for numeric arguments does not have one which can be evaluated -
          // D(f(x),x) stays f'(x). NewtonRaphsonSolver then spends its whole evaluation budget on a
          // derivative which is never a number, without ever sampling the function itself, and
          // reports that the count was exceeded. Iterate with the difference quotient instead,
          // which is what the multivariate path does for the same reason - Broyden's method for one
          // variable is the secant method, and a second start value sets the width of its first
          // step exactly as it does there.
          // Two start values ask for the secant method. A derivative which stays a
          // Derivative(..)(g) of an opaque function (g(x_?NumericQ) := ...) is evaluated by
          // numerical differentiation, a dozen or more calls of g for every Newton step - the
          // secant method needs none of them.
          double startValue = min.doubleValue();
          final boolean noDerivative = hasOpaqueDerivative(function, xVar, engine)
              || !Double.isFinite(f.derivative().value(startValue));
          if (maxMaybeNull != null || noDerivative) {
            double stepWidth = (maxMaybeNull == null) //
                ? 0.0 //
                : Math.abs(maxMaybeNull.doubleValue() - startValue);
            double[] root = new BroydenSolver(F.list(function), F.list(xVar), //
                new double[] {startValue}, //
                new double[] {stepWidth > 1e-14 ? stepWidth : 0.0}, //
                accuracy, maxIterations, monitor, engine).solve();
            // a point which isn't a root (Cos(x)+2 has none) goes on to Newton's method, which
            // reports the failure
            if (root != null) {
              if (noDerivative || Math.abs(f.value(root[0])) <= accuracy) {
                return F.num(root[0]);
              }
              reach(f, root[0]);
            }
            if (root == null && noDerivative && !Double.isFinite(f.value(startValue))) {
              // no real value at the start
              IAST found = complexRootSearch(F.list(function), F.list(xVar),
                  F.list(F.num(startValue)), F.list(variableList), accuracy, maxIterations, engine);
              if (found.isPresent()) {
                return found.arg1().second();
              }
              if (printNotNumeric(F.list(function), F.list(xVar), F.list(F.num(startValue)),
                  engine)) {
                return F.NIL;
              }
            }
          }
          // try {
          MonitoredNewtonSolver nrs = new MonitoredNewtonSolver(accuracy, maxIterations,
              monitor == null ? null : x -> monitor.step(F.list(xVar), new double[] {x}));
          final int evaluations = nrs.maxEvaluations();
          if (maxMaybeNull == null) {
            try {
              return F.num(
                  polish(f, nrs.solve(evaluations, monitored(f, xVar), min.doubleValue())));
            } catch (SingularJacobian sj) {
              // the steps ran away from a root which shorter steps reach, as for ArcTan(x) at 3
              IExpr root = dampedNewton(function, xVar, f, sj.x);
              if (root.isPresent()) {
                return root;
              }
              throw sj;
            } catch (MathIllegalStateException mise) {
              IExpr damped = dampedNewton(function, xVar, f, Double.NaN);
              if (damped.isPresent()) {
                return damped;
              }
              // a start value where the function has no real value: the iteration goes on with
              // complex numbers
              IExpr root = complexNewton(function, xVar, min.doubleValue());
              if (root.isPresent()) {
                return root;
              }
              if (printNotNumeric(F.list(function), F.list(xVar), F.list(min), engine)) {
                return F.NIL;
              }
              reach(f, nrs.bestPoint);
              throw mise;
            }
          }
          try {
            return F.num(polish(f,
                nrs.solve(evaluations, monitored(f, xVar), min.doubleValue(),
                    maxMaybeNull.doubleValue())));
          } catch (MathIllegalStateException mise) {
            // the two start values of a secant step, which goes on with complex numbers where the
            // function has no real value
            IExpr root =
                complexSecant(function, xVar, min.doubleValue(), maxMaybeNull.doubleValue());
            if (root.isPresent()) {
              return root;
            }
            reach(f, nrs.bestPoint);
            throw mise;
          }
          // } catch (MathRuntimeException mex) {
          // // switch to BracketingNthOrderBrentSolver
          // solver = new BracketingNthOrderBrentSolver(accuracy, 5);
          // }
          // } else {
          // // default: NewtonRaphsonSolver
          // try {
          // NewtonRaphsonSolver nrs = new NewtonRaphsonSolver(accuracy);
          // return F
          // .num(nrs.solve(maxIterations, f, min.doubleValue(), maxMaybeNull.doubleValue()));
          // } catch (MathRuntimeException mex) {
          // // org.hipparchus.exception.MathIllegalArgumentException: interval does not bracket a
          // // root
          //
          // if (mex instanceof org.hipparchus.exception.MathIllegalArgumentException) {
          // MathIllegalArgumentException mie = (MathIllegalArgumentException) mex;
          // // try {
          // // NewtonRaphsonSolver nrs = new NewtonRaphsonSolver(accuracy);
          // // return F.num(
          // // nrs.solve(maxIterations, f, min.doubleValue(), maxMaybeNull.doubleValue()));
          // // } catch (MathRuntimeException mre) {
          // // }
          // return F.NIL;
          // }
          //
          // // solver = new BisectionSolver(accuracy);
          // }
        }

        if (maxMaybeNull == null) {
          return F.num(solver.solve(maxIterations, sampled, min.doubleValue()));
        }
        return F.num(
            solver.solve(maxIterations, sampled, min.doubleValue(), maxMaybeNull.doubleValue()));
      } finally {
        engine.setAssumptions(oldAssumptions);
      }
    }
  }

  /**
   * The expression of the option <code>StepMonitor :> expr</code>. It is evaluated after every step
   * the search accepts, with the variables set to the point the step reached, as the body of a
   * <code>Block</code> which sets them. The last evaluation sees the root which is reported: a root
   * which is changed after the last step - by the final polishing steps, by a higher
   * <code>WorkingPrecision</code>, or by a method which does not show its steps - is shown once
   * more.
   */
  private static final class StepMonitor {
    private final IExpr expr;
    private final EvalEngine engine;
    /** the values of the variables at the last evaluation, or {@link F#NIL} */
    private IAST lastValues = F.NIL;
    /** the steps of a trial run, kept until it is known whether they are shown, or null */
    private final java.util.List<IAST[]> recorded;

    StepMonitor(IExpr expr, EvalEngine engine) {
      this(expr, engine, null);
    }

    private StepMonitor(IExpr expr, EvalEngine engine, java.util.List<IAST[]> recorded) {
      this.expr = expr;
      this.engine = engine;
      this.recorded = recorded;
    }

    /**
     * A monitor which keeps the steps of a trial run instead of evaluating them, see
     * {@link #replayTo(StepMonitor)}.
     */
    StepMonitor recorder() {
      return new StepMonitor(expr, engine, new java.util.ArrayList<>());
    }

    /** Evaluate the steps this recorder kept with <code>target</code>, in their order. */
    void replayTo(StepMonitor target) {
      if (recorded != null) {
        for (IAST[] step : recorded) {
          target.step(step[0], step[1]);
        }
      }
    }

    /** Evaluate the monitor with the <code>variables</code> set to <code>values</code>. */
    void step(IAST variables, IAST values) {
      if (recorded != null) {
        recorded.add(new IAST[] {variables, values});
        return;
      }
      lastValues = values;
      IASTAppendable block = F.ListAlloc(variables.argSize());
      for (int i = 1; i < variables.size() && i < values.size(); i++) {
        if (variables.get(i).isSymbol()) {
          block.append(F.Set(variables.get(i), values.get(i)));
        }
      }
      engine.evalBlock(expr, block);
    }

    void step(IAST variables, double[] point) {
      step(variables, F.mapRange(0, point.length, i -> F.num(point[i])));
    }

    /**
     * Evaluate the monitor at the reported root <code>result</code>, if the last step did not reach
     * exactly that point.
     *
     * @param result the list of rules <code>{x -> x0, ...}</code> which is reported
     * @return <code>result</code>
     */
    IExpr finish(IExpr result) {
      if (result.isListOfRules()) {
        IAST rules = (IAST) result;
        IAST variables = F.mapRange(1, rules.size(), i -> rules.get(i).first());
        IAST values = F.mapRange(1, rules.size(), i -> rules.get(i).second());
        if (!values.equals(lastValues)) {
          step(variables, values);
        }
      }
      return result;
    }
  }

  /**
   * Newton's iteration of {@link NewtonRaphsonSolver}, which tells <code>stepConsumer</code> every
   * point it steps to. A step below the accuracy ends the iteration only if the function value
   * there is below the accuracy too, or the step is at the rounding level of the point: near a pole
   * of a steep function the steps are small while the root is still far away. A step to a larger
   * absolute value of the function is halved until the value gets smaller, so that the search stays
   * near its start value.
   */
  private static final class MonitoredNewtonSolver extends NewtonRaphsonSolver {
    /** the consumer of the steps or <code>null</code> */
    private final java.util.function.DoubleConsumer stepConsumer;
    /** the point with the smallest absolute value of the function so far */
    double bestPoint = Double.NaN;

    /** the most steps; the function is evaluated more often in the line search */
    private final int maxSteps;

    MonitoredNewtonSolver(double absoluteAccuracy, int maxSteps,
        java.util.function.DoubleConsumer stepConsumer) {
      super(absoluteAccuracy);
      this.maxSteps = maxSteps;
      this.stepConsumer = stepConsumer;
    }

    /** The bound of the function evaluations of {@link #maxSteps} steps. */
    int maxEvaluations() {
      return (int) Math.min(Integer.MAX_VALUE, (2L + MAX_LINE_SEARCH_HALVINGS) * (maxSteps + 1L));
    }

    @Override
    protected double doSolve() throws MathIllegalStateException {
      final double absoluteAccuracy = getAbsoluteAccuracy();
      double x0 = getStartValue();
      // the last point, its value and slope, for the exponential model of the function
      double xPrevious = Double.NaN;
      double fPrevious = Double.NaN;
      double dPrevious = Double.NaN;
      double bestValue = Double.POSITIVE_INFINITY;
      for (int steps = 0; steps <= maxSteps; steps++) {
        org.hipparchus.analysis.differentiation.UnivariateDerivative1 y0 =
            computeObjectiveValueAndDerivative1(x0);
        // a step out of the real domain of the function, past the branch point of
        // 1/Sqrt(1-x^2) at x == 1, is halved back towards the last point until the function has
        // a real value; the value at the new point is needed anyway
        for (int i = 0; i < MAX_BACKTRACK_STEPS && !Double.isFinite(y0.getValue())
            && Double.isFinite(fPrevious); i++) {
          x0 = xPrevious + 0.5 * (x0 - xPrevious);
          y0 = computeObjectiveValueAndDerivative1(x0);
        }
        if (Math.abs(y0.getValue()) > Math.abs(fPrevious)) {
          double x = x0;
          for (int i = 0; i < MAX_LINE_SEARCH_HALVINGS; i++) {
            x = xPrevious + 0.5 * (x - xPrevious);
            // a trial point may be a pole, which is only left out
            final double trial = x;
            final org.hipparchus.analysis.differentiation.UnivariateDerivative1 y =
                EvalEngine.get().withQuietMode(() -> computeObjectiveValueAndDerivative1(trial));
            if (Math.abs(y.getValue()) < Math.abs(fPrevious)) {
              x0 = x;
              y0 = y;
              break;
            }
          }
        }
        if (steps > 0 && stepConsumer != null) {
          // only now it is known where the step ends
          stepConsumer.accept(x0);
        }
        final double f0 = y0.getValue();
        final double d0 = y0.getPartialDerivative(1);
        if (Math.abs(f0) < bestValue) {
          bestValue = Math.abs(f0);
          bestPoint = x0;
        }
        if (f0 == 0.0 && (d0 != 0.0 || x0 == getStartValue())) {
          // a root, also a start value where the slope is zero. Far out, where the function and its
          // slope underflow to 0, it is no root
          return x0;
        }
        if (d0 == 0.0 && f0 != 0.0 && Double.isFinite(f0)) {
          // a horizontal tangent: Newton's step goes nowhere
          throw new SingularJacobian(x0);
        }
        double x1 = x0 - (f0 / d0);
        final double modelStep = exponentialModelStep(x0, f0, d0, xPrevious, fPrevious, dPrevious);
        if (!Double.isNaN(modelStep)) {
          x1 = x0 + modelStep;
        }
        xPrevious = x0;
        fPrevious = f0;
        dPrevious = d0;
        final double change = Math.abs(x1 - x0);
        if (change <= absoluteAccuracy && (change <= ROUNDING_STEP * Math.max(1.0, Math.abs(x1))
            || Math.abs(computeObjectiveValue(x1)) <= absoluteAccuracy)) {
          if (stepConsumer != null) {
            stepConsumer.accept(x1);
          }
          return x1;
        }
        x0 = x1;
      }
      throw new MathIllegalStateException(
          org.hipparchus.exception.LocalizedCoreFormats.MAX_COUNT_EXCEEDED, maxSteps);
    }
  }

  /**
   * Newton's iteration of one variable reached a point where the derivative is zero and the
   * function isn't.
   */
  private static final class SingularJacobian extends RuntimeException {
    private static final long serialVersionUID = 1L;
    /** the point */
    final double x;

    SingularJacobian(double x) {
      super(null, null, false, false);
      this.x = x;
    }
  }

  /**
   * Set while a builtin searches for roots with <code>FindRoot</code>: a point where the jacobian
   * matrix is singular is not returned to it, which would take it for a root.
   */
  private static final ThreadLocal<Boolean> ROOTS_ONLY = ThreadLocal.withInitial(() -> false);

  /**
   * Set when the last search ended at a point which is no root, at a singular jacobian matrix or
   * without iterations left: such a point isn't refined to a higher working precision.
   */
  private static final ThreadLocal<Boolean> NO_ROOT_POINT = ThreadLocal.withInitial(() -> false);

  /**
   * Evaluate a <code>FindRoot</code> call for a builtin which takes every list of rules as a root:
   * a search which stops at a singular jacobian matrix stays unevaluated, without a message.
   *
   * @param search the evaluation of the <code>FindRoot</code> call
   * @return its result
   */
  public static IExpr rootsOnly(Supplier<IExpr> search) {
    final boolean previous = ROOTS_ONLY.get();
    ROOTS_ONLY.set(true);
    try {
      return search.get();
    } finally {
      ROOTS_ONLY.set(previous);
    }
  }

  /**
   * The message <code>FindRoot::jsing</code> for a singular jacobian matrix at <code>point</code>,
   * and the point as the result, or {@link F#NIL} for a builtin's search in
   * {@link #rootsOnly(Supplier)}.
   */
  private static @AllowNIL IAST singularJacobian(IAST variables, IAST point, EvalEngine engine) {
    if (ROOTS_ONLY.get()) {
      return F.NIL;
    }
    NO_ROOT_POINT.set(true);
    // Encountered a singular Jacobian at the point `1` = `2`. Try perturbing the initial point(s).
    Errors.printMessage(S.FindRoot, "jsing", F.list(variables, point), engine);
    return variables.mapThread(point, (a, b) -> F.Rule(a, b));
  }

  /**
   * Whether the numeric square matrix <code>jacobian</code> is singular to machine precision: its
   * determinant is small against the product of the norms of its rows (Hadamard's bound).
   */
  private static boolean isSingular(IExpr jacobian, EvalEngine engine) {
    if (!jacobian.isList()) {
      return false;
    }
    double bound = 1.0;
    for (IExpr row : (IAST) jacobian) {
      bound *= engine.evalQuiet(F.Norm(row)).evalfNaN();
    }
    double determinant = engine.evalQuiet(F.Abs(F.Det(jacobian))).evalfNaN();
    if (Double.isNaN(bound) || Double.isNaN(determinant)) {
      return false;
    }
    return determinant <= SINGULAR_TOLERANCE * bound;
  }

  /** A determinant below this, relative to Hadamard's bound, is zero to machine precision. */
  private static final double SINGULAR_TOLERANCE = 1.0e-13;

  /**
   * The step to the root of the model <code>A*E^(c*x)+B</code> fitted to the values and slopes at
   * the last two points, if it is a much longer step than Newton's: far from the root of a steep
   * exponential the Newton step is about <code>1/c</code> whatever the distance. The model is
   * accepted only if the two points agree with it to one percent.
   *
   * @return the step, or {@link Double#NaN} to take Newton's step
   */
  private static double exponentialModelStep(double x, double f, double d, double xPrevious,
      double fPrevious, double dPrevious) {
    final double h = x - xPrevious;
    if (!(h != 0.0) || !Double.isFinite(f) || !Double.isFinite(d) || !Double.isFinite(dPrevious)
        || d == 0.0 || dPrevious == 0.0 || d / dPrevious <= 0.0 || d == dPrevious) {
      return Double.NaN;
    }
    final double c = Math.log(d / dPrevious) / h;
    if (!Double.isFinite(c) || c == 0.0) {
      return Double.NaN;
    }
    // f - fPrevious = (d - dPrevious)/c for the model
    final double consistency = (f - fPrevious) / (d - dPrevious) * c;
    if (!(Math.abs(consistency - 1.0) <= 0.01)) {
      return Double.NaN;
    }
    final double t = 1.0 - c * f / d;
    if (t >= 0.1) {
      // Newton advances at least half as far as the model: it converges
      return Double.NaN;
    }
    // t <= 0: the constant B is lost in the rounding of f
    final double step = (t > 0.0 ? Math.log(t) : Math.log(1.0e-12)) / c;
    return Double.isFinite(step) ? step : Double.NaN;
  }

  /** A Newton step below this, relative to the point, is rounding noise. */
  private static final double ROUNDING_STEP = 1.0e-13;

  /** An imaginary part of the root of a complex iteration below this, relative to it, is zero. */
  private static final double CHOP = 1.0e-12;

  /** The number of iterations a search takes when <code>MaxIterations</code> is not given. */
  private static final int DEFAULT_MAX_ITERATIONS = 100;

  /**
   * How often one step of the quasi Newton iteration may be halved before the step is given up on.
   */
  private static final int MAX_BACKTRACK_STEPS = 60;

  /** How often a step of the multivariate Newton iteration is halved in its line search. */
  private static final int MAX_LINE_SEARCH_HALVINGS = 10;

  /** How often the backtracking line search of a system shortens a step before it gives up. */
  private static final int MAX_SYSTEM_BACKTRACKS = 20;

  /** The longest Newton step of a system, relative to the norm of the current point. */
  private static final double MAX_RELATIVE_STEP_SIZE = 10.0;

  /**
   * After how many steps in a row whose line search found no decrease of the merit the damped
   * iteration of a system gives up: it sits at a minimum of the merit which isn't a root, and the
   * full steps are tried instead.
   */
  private static final int MAX_STALLED_STEPS = 5;

  /** The names of the methods. */
  private static final String[] METHODS = {"Newton", "Secant", "Brent", "Bisection", "Muller",
      "Ridders", "RegulaFalsi", "Illinois", "Pegasus"};

  /** The options of the method <code>{"Newton", ...}</code>. */
  private static final IAST NEWTON_OPTIONS =
      F.List(F.stringx("StepControl"), F.stringx("UpdateJacobian"));

  /**
   * Check the options of the method <code>{"Newton", "option" -> value, ...}</code>.
   *
   * @return <code>false</code> after a message about an unknown option or an invalid value
   */
  private static boolean isValidNewtonMethod(IAST method, EvalEngine engine) {
    for (int i = 2; i < method.size(); i++) {
      final IExpr option = method.get(i);
      final String name = option.isRuleAST() ? option.first().toString() : option.toString();
      if (!option.isRuleAST()
          || !NEWTON_OPTIONS.exists(x -> x.toString().equalsIgnoreCase(name))) {
        // Method option `1` in `2` is not one of `3`.
        Errors.printMessage(S.FindRoot, "moptx",
            F.list(option.isRuleAST() ? option.first() : option, method, NEWTON_OPTIONS), engine);
        return false;
      }
      if (name.equalsIgnoreCase("UpdateJacobian") && !option.second().isAutomatic()
          && option.second().toIntDefault() < 0) {
        // The value of the option `1` -> `2` should be a non-negative machine-sized integer.
        Errors.printMessage(S.FindRoot, "iopnm", F.list(option.first(), option.second()), engine);
        return false;
      }
    }
    return true;
  }

  private static boolean isMethod(String method) {
    // a method for systems is Newton's method with another step control
    return method.equalsIgnoreCase("Automatic") || method.equalsIgnoreCase("AffineCovariantNewton")
        || java.util.Arrays.stream(METHODS).anyMatch(name -> name.equalsIgnoreCase(method));
  }

  /**
   * The solver of one of the bracketing methods by name.
   *
   * @return <code>null</code> for another method
   */
  private static BaseAbstractUnivariateSolver<UnivariateFunction> bracketingSolver(String method,
      double relative, double absolute, double functionValue) {
    if (method.equalsIgnoreCase("Brent")) {
      return new BracketingNthOrderBrentSolver(relative, absolute, functionValue, 5);
    } else if (method.equalsIgnoreCase("Bisection")) {
      return new BisectionSolver(relative, absolute);
    } else if (method.equalsIgnoreCase("Muller")) {
      return new MullerSolver(relative, absolute);
    } else if (method.equalsIgnoreCase("Ridders")) {
      return new RiddersSolver(relative, absolute);
    } else if (method.equalsIgnoreCase("Secant")) {
      return new SecantSolver(relative, absolute);
    } else if (method.equalsIgnoreCase("RegulaFalsi")) {
      return new RegulaFalsiSolver(relative, absolute);
    } else if (method.equalsIgnoreCase("Illinois")) {
      return new IllinoisSolver(relative, absolute);
    } else if (method.equalsIgnoreCase("Pegasus")) {
      return new PegasusSolver(relative, absolute);
    }
    return null;
  }

  /**
   * <code>f</code> which runs the monitor of the option <code>EvaluationMonitor</code> at every
   * evaluation, also of its derivative, or <code>f</code> itself without a monitor.
   */
  private static org.hipparchus.analysis.differentiation.UnivariateDifferentiableFunction monitored(
      UnaryNumerical f, ISymbol x) {
    final StepMonitor evaluationMonitor = EVALUATION_MONITOR.get();
    if (evaluationMonitor == null) {
      return f;
    }
    return new org.hipparchus.analysis.differentiation.UnivariateDifferentiableFunction() {
      @Override
      public double value(double t) {
        evaluationMonitor.step(F.list(x), new double[] {t});
        return f.value(t);
      }

      @Override
      public <T extends org.hipparchus.analysis.differentiation.Derivative<T>> T value(T t) {
        evaluationMonitor.step(F.list(x), new double[] {t.getReal()});
        return f.value(t);
      }
    };
  }

  /** The monitor of the option <code>EvaluationMonitor</code> of the running search, or null. */
  private static final ThreadLocal<StepMonitor> EVALUATION_MONITOR =
      new ThreadLocal<StepMonitor>();

  /** The relative width of the last interval of a bracketing method: a few ulps of the root. */
  private static final double BRACKET_RELATIVE_ACCURACY = 1.0e-15;

  /** relative size of a Broyden step below which a step without progress ends the search */
  private static final double NOISE_FLOOR_STEP = 1.0e-10;

  public FindRoot() {}

  /** The options which are accepted and have no influence on the result. */
  private static final String[] IGNORED_OPTIONS =
      {"Compiled", "DampingFactor", "Jacobian", "PerformanceGoal"};

  @Override
  public IAST withoutIgnoredOptions(IAST ast) {
    return ProblemPrecision.withoutOptions(ast, 3, IGNORED_OPTIONS);
  }

  /** A rule behind the first search specification is an option. */
  @Override
  public int ruleOptionPosition() {
    return 3;
  }

  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    if (argSize > 0 && argSize < ast.size()) {
      ast = ast.copyUntil(argSize + 1);
    }
    if (options.length > 3
        && !ProblemPrecision.isValidWorkingPrecision(S.FindRoot, options[3], engine)) {
      return F.NIL;
    }
    IExpr functionRoot = functionRoot(ast, originalAST, engine);
    if (functionRoot.isPresent()) {
      return functionRoot;
    }
    if (ast.arg1().isAnd()) {
      // eq1 && eq2 is the system {eq1, eq2}
      ast = ast.setAtCopy(1, ((IAST) ast.arg1()).setAtCopy(0, S.List));
    }
    final java.util.Map<IExpr, IExpr> vectors = new java.util.LinkedHashMap<IExpr, IExpr>();
    final IAST scalar = withVectorComponents(ast, vectors);
    if (scalar.isPresent()) {
      // the monitors refer to the vector too: StepMonitor :> Sow(v)
      final IExpr result = evaluate((IAST) scalar.setAtCopy(1, engine.evaluate(scalar.arg1())),
          scalar.argSize(), withReplacedVariables(options, vectors), engine, originalAST);
      if (!result.isListOfRules()) {
        return F.NIL;
      }
      return ((IAST) ast.arg2()).first().isList()
          ? ((IAST) ast.arg2()).map(S.List, spec -> vectorRule(spec.first(), vectors, result))
          : F.list(vectorRule(ast.arg2().first(), vectors, result));
    }
    ast = threadVectorEquations(ast);
    ast = flattenNestedEquations(ast);
    ast = unwrapSingleResidual(ast);
    java.util.Map<IExpr, IExpr> renamed = indexedVariables(ast);
    if (!renamed.isEmpty()) {
      // a variable like T(1) or x(1)(0) is searched for as a symbol
      java.util.Map<IExpr, IExpr> back = new java.util.HashMap<IExpr, IExpr>();
      for (java.util.Map.Entry<IExpr, IExpr> entry : renamed.entrySet()) {
        back.put(entry.getValue(), entry.getKey());
      }
      IAST withSymbols = (IAST) F.subst(ast, renamed);
      // the monitors refer to the variables too: StepMonitor :> Sow(T(1))
      IExpr result = evaluate(withSymbols, withSymbols.argSize(),
          withReplacedVariables(options, renamed), engine, originalAST);
      return result.isPresent() ? F.subst(result, back) : F.NIL;
    }
    IAST components = vectorEquation(ast);
    if (components.isPresent()) {
      ast = components;
    }
    IExpr withValues = AssignedSymbols.replaceIn(ast.arg1(), startVariables(ast));
    if (withValues != ast.arg1()) {
      ast = ast.setAtCopy(1, withValues);
    }
    StepMonitor monitor = options.length > 4 && options[4] != S.None //
        ? new StepMonitor(options[4], engine) //
        : null;
    // EvaluationMonitor :> expr runs at every evaluation of the functions of the search
    final StepMonitor previousEvaluationMonitor = EVALUATION_MONITOR.get();
    EVALUATION_MONITOR.set(options.length > 5 && options[5] != S.None //
        ? new StepMonitor(options[5], engine) //
        : null);
    IExpr result;
    final boolean previousNoRoot = NO_ROOT_POINT.get();
    boolean singular;
    try {
      NO_ROOT_POINT.set(false);
      result = machineRoot(ast, options, monitor, engine);
      singular = NO_ROOT_POINT.get();
    } finally {
      EVALUATION_MONITOR.set(previousEvaluationMonitor);
      NO_ROOT_POINT.set(previousNoRoot);
    }
    if (monitor != null) {
      result = monitor.finish(result);
    }
    int precision = workingPrecision(options.length > 3 ? options[3] : S.MachinePrecision);
    if (precision > 0 && result.isListOfRules() && !singular) {
      // WorkingPrecision -> p: the machine root is the start of a Newton iteration with p digits
      IAST equations = ast.arg1().makeList();
      IASTAppendable functions = F.ListAlloc(equations.argSize());
      for (int i = 1; i < equations.size(); i++) {
        IExpr equation = equations.get(i);
        functions.append(
            equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation);
      }
      final IExpr evaluated = engine.evaluate(functions);
      if (evaluated.isList() && ProblemPrecision.isLower(evaluated, precision)) {
        ProblemPrecision.warn(S.FindRoot,
            evaluated.argSize() == 1 ? evaluated.first() : evaluated, precision, engine);
        functions = ((IAST) ProblemPrecision.exact(evaluated, precision, engine)).copyAppendable();
      }
      IExpr refined = refine(functions, (IAST) result, precision, engine);
      if (refined.isNIL()) {
        // a machine number in the input, like the start value 1.5, gives the engine the machine
        // precision, to which it would lower the digits of the iterates
        final long enginePrecision = engine.getNumericPrecision();
        engine.setNumericPrecision(precision + 5L);
        try {
          if (functions.argSize() == 1 && result.argSize() == 1) {
            // a function without a symbolic derivative, like f(x_?NumericQ) := ...
            refined = secantRefine(functions.arg1(), (IAST) result, precision, engine);
          } else if (functions.argSize() == result.argSize()) {
            refined = differenceNewtonRefine(functions, (IAST) result, precision, engine);
          }
        } finally {
          engine.setNumericPrecision(enginePrecision);
        }
      }
      if (refined.isPresent()) {
        return monitor == null ? refined : monitor.finish(refined);
      }
    }
    return result;
  }

  /**
   * <code>FindRoot(v(x, y) == {a, b}, {{x, x0}, {y, y0}})</code>: an equation of a function with a
   * list value and a list of one entry per variable is the system of the equations of the
   * components, <code>{Indexed(v(x, y), {1}) == a, Indexed(v(x, y), {2}) == b}</code>.
   *
   * @return {@link F#NIL} if the call isn't of this form
   */
  private static IAST vectorEquation(IAST ast) {
    if (!ast.arg1().isEqual() || ast.argSize() < 2 || !ast.arg2().isListOfLists()) {
      return F.NIL;
    }
    IExpr lhs = ast.arg1().first();
    IExpr rhs = ast.arg1().second();
    if (lhs.isList() == rhs.isList()) {
      return F.NIL;
    }
    IExpr values = lhs.isList() ? lhs : rhs;
    IExpr function = lhs.isList() ? rhs : lhs;
    int n = values.argSize();
    if (n < 2 || n != ast.arg2().argSize() || !function.isAST()) {
      return F.NIL;
    }
    IAST equations = F.mapRange(1, n + 1,
        i -> F.Equal(F.binaryAST2(S.Indexed, function, F.list(F.ZZ(i))), values.getAt(i)));
    return ast.setAtCopy(1, equations);
  }

  /**
   * The secant iteration with <code>precision</code> digits for a root of <code>function</code>,
   * started at the machine precision root <code>rules = {x -> x0}</code>. It needs no derivative.
   *
   * @return the rule with the refined value, or {@link F#NIL} if the function has no numeric
   *         value, the iteration doesn't settle or it leaves the root it started from
   */
  private static IExpr secantRefine(IExpr function, IAST rules, int precision,
      EvalEngine engine) {
    final IExpr variable = rules.arg1().first();
    final double start = rules.arg1().second().evalfNaN();
    if (Double.isNaN(start)) {
      return complexSecantRefine(function, rules, precision, engine);
    }
    final long digits = precision + 5L;
    final org.apfloat.FixedPrecisionApfloatHelper h =
        new org.apfloat.FixedPrecisionApfloatHelper(digits);
    org.apfloat.Apfloat x0 = new org.apfloat.Apfloat(start).precision(digits);
    org.apfloat.Apfloat x1 = h.add(x0, new org.apfloat.Apfloat(1.0e-8 * (1.0 + Math.abs(start))));
    org.apfloat.Apfloat f0 = secantValue(function, variable, x0, digits, engine);
    org.apfloat.Apfloat f1 = secantValue(function, variable, x1, digits, engine);
    if (f0 == null || f1 == null) {
      return F.NIL;
    }
    for (int iteration = 0; iteration < 40; iteration++) {
      engine.checkTimeLimit();
      if (f1.signum() == 0) {
        break;
      }
      org.apfloat.Apfloat denominator = h.subtract(f1, f0);
      if (denominator.signum() == 0) {
        return F.NIL;
      }
      org.apfloat.Apfloat step = h.divide(h.multiply(f1, h.subtract(x1, x0)), denominator);
      x0 = x1;
      f0 = f1;
      x1 = h.subtract(x1, step);
      if (step.signum() == 0 || step.scale() < Math.max(x1.scale(), 1L) - precision - 2) {
        break;
      }
      f1 = secantValue(function, variable, x1, digits, engine);
      if (f1 == null) {
        return F.NIL;
      }
      if (iteration == 39) {
        return F.NIL;
      }
    }
    if (!(Math.abs(x1.doubleValue() - start) <= 1e-6 * (1.0 + Math.abs(start)))) {
      return F.NIL;
    }
    return F.list(rootRule(variable, x1, precision));
  }

  /**
   * Newton's iteration with <code>precision</code> digits and a Jacobian of forward differences
   * for the system <code>functions == 0</code>, started at the machine precision root
   * <code>rules</code>. A difference step of half the digits gains about half of them per step.
   *
   * @return the rules with the refined values, or {@link F#NIL} if a function has no numeric value,
   *         the iteration doesn't settle or it leaves the root it started from
   */
  private static IExpr differenceNewtonRefine(IAST functions, IAST rules, int precision,
      EvalEngine engine) {
    final int n = rules.argSize();
    final long digits = precision + 5L;
    final org.apfloat.FixedPrecisionApfloatHelper h =
        new org.apfloat.FixedPrecisionApfloatHelper(digits);
    final double[] start = new double[n];
    org.apfloat.Apfloat[] x = new org.apfloat.Apfloat[n];
    for (int i = 0; i < n; i++) {
      start[i] = rules.get(i + 1).second().evalfNaN();
      if (Double.isNaN(start[i])) {
        return F.NIL;
      }
      x[i] = new org.apfloat.Apfloat(start[i]).precision(digits);
    }
    final org.apfloat.Apfloat stepSize =
        new org.apfloat.Apfloat("1e-" + Math.max(8L, digits / 2L), digits);
    for (int iteration = 0; iteration < 12; iteration++) {
      engine.checkTimeLimit();
      org.apfloat.Apfloat[] f = systemValues(functions, rules, x, digits, engine);
      if (f == null) {
        return F.NIL;
      }
      org.apfloat.Apfloat[][] jacobian = new org.apfloat.Apfloat[n][n + 1];
      for (int j = 0; j < n; j++) {
        org.apfloat.Apfloat[] shifted = x.clone();
        org.apfloat.Apfloat dx = h.multiply(stepSize,
            h.add(org.apfloat.Apfloat.ONE, org.apfloat.ApfloatMath.abs(x[j])));
        shifted[j] = h.add(x[j], dx);
        org.apfloat.Apfloat[] g = systemValues(functions, rules, shifted, digits, engine);
        if (g == null) {
          return F.NIL;
        }
        for (int i = 0; i < n; i++) {
          jacobian[i][j] = h.divide(h.subtract(g[i], f[i]), dx);
        }
      }
      for (int i = 0; i < n; i++) {
        jacobian[i][n] = h.negate(f[i]);
      }
      org.apfloat.Apfloat[] step = solveLinear(jacobian, digits, engine);
      if (step == null) {
        return F.NIL;
      }
      boolean settled = true;
      for (int i = 0; i < n; i++) {
        x[i] = h.add(x[i], step[i]);
        if (step[i].signum() != 0
            && step[i].scale() >= Math.max(x[i].scale(), 1L) - precision - 2) {
          settled = false;
        }
      }
      if (settled) {
        for (int i = 0; i < n; i++) {
          if (!(Math.abs(x[i].doubleValue() - start[i]) <= 1e-6 * (1.0 + Math.abs(start[i])))) {
            return F.NIL;
          }
        }
        final org.apfloat.Apfloat[] root = x;
        return F.mapRange(1, n + 1, i -> rootRule(rules.get(i).first(), root[i - 1], precision));
      }
    }
    return F.NIL;
  }

  /** The values of the functions at the point <code>x</code>, <code>null</code> if one has none. */
  private static org.apfloat.Apfloat[] systemValues(IAST functions, IAST rules,
      org.apfloat.Apfloat[] x, long digits, EvalEngine engine) {
    final int n = x.length;
    IASTAppendable substitution = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      substitution.append(F.Rule(rules.get(i + 1).first(), F.num(x[i])));
    }
    org.apfloat.Apfloat[] values = new org.apfloat.Apfloat[functions.argSize()];
    for (int i = 1; i < functions.size(); i++) {
      IExpr value =
          engine.evalQuiet(F.N(F.subst(functions.get(i), substitution), F.ZZ(digits)));
      if (!value.isReal() || value.isMachineNumber()) {
        return null;
      }
      values[i - 1] = ((org.matheclipse.core.interfaces.IReal) value).apfloatValue()
          .precision(digits);
    }
    return values;
  }

  /**
   * The solution of the linear system of the augmented matrix <code>a</code> by
   * <code>LinearSolve</code> with <code>digits</code> digits, the same solver as the Newton step of
   * {@link #refineExact}; <code>null</code> if it has no unique real solution.
   */
  static org.apfloat.Apfloat[] solveLinear(org.apfloat.Apfloat[][] a, long digits,
      EvalEngine engine) {
    final int n = a.length;
    IAST matrix = F.mapRange(0, n, i -> F.mapRange(0, n, j -> F.num(a[i][j])));
    IAST vector = F.mapRange(0, n, i -> F.num(a[i][n]));
    IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, vector));
    if (!solution.isList() || solution.argSize() != n) {
      return null;
    }
    org.apfloat.Apfloat[] result = new org.apfloat.Apfloat[n];
    for (int i = 0; i < n; i++) {
      IExpr value = solution.getAt(i + 1);
      if (!value.isReal() || value.isMachineNumber()) {
        return null;
      }
      result[i] = ((org.matheclipse.core.interfaces.IReal) value).apfloatValue().precision(digits);
    }
    return result;
  }

  /**
   * The rule <code>variable -> x</code> of a root found to the absolute accuracy
   * <code>10^-(precision+1)</code> where it is below 1: a root next to 0 has fewer correct
   * significant digits than that, and a root 0 is a zero of that accuracy.
   */
  private static IExpr rootRule(IExpr variable, org.apfloat.Apfloat x, int precision) {
    if (x.signum() == 0) {
      return F.Rule(variable, ApfloatNum.zero(precision));
    }
    long significant = x.scale() >= 0L ? precision : Math.max(1L, precision + x.scale());
    return F.Rule(variable, F.num(x.precision(significant)));
  }

  /** {@link #secantRefine} for a complex root. */
  private static IExpr complexSecantRefine(IExpr function, IAST rules, int precision,
      EvalEngine engine) {
    final IExpr variable = rules.arg1().first();
    final Complex start = rules.arg1().second().evalfc();
    if (start.isNaN() || start.isInfinite()) {
      return F.NIL;
    }
    final long digits = precision + 5L;
    final org.apfloat.FixedPrecisionApcomplexHelper h =
        new org.apfloat.FixedPrecisionApcomplexHelper(digits);
    org.apfloat.Apcomplex x0 =
        new org.apfloat.Apcomplex(new org.apfloat.Apfloat(start.getReal()).precision(digits),
            new org.apfloat.Apfloat(start.getImaginary()).precision(digits));
    org.apfloat.Apcomplex x1 =
        h.add(x0, new org.apfloat.Apfloat(1.0e-8 * (1.0 + start.norm())).precision(digits));
    org.apfloat.Apcomplex f0 = complexSecantValue(function, variable, x0, digits, engine);
    for (int iteration = 0; iteration < 40; iteration++) {
      engine.checkTimeLimit();
      org.apfloat.Apcomplex f1 = complexSecantValue(function, variable, x1, digits, engine);
      if (f0 == null || f1 == null) {
        return F.NIL;
      }
      org.apfloat.Apcomplex step = org.apfloat.Apcomplex.ZERO;
      if (!f1.equals(org.apfloat.Apcomplex.ZERO)) {
        org.apfloat.Apcomplex denominator = h.subtract(f1, f0);
        if (denominator.equals(org.apfloat.Apcomplex.ZERO)) {
          return F.NIL;
        }
        step = h.divide(h.multiply(f1, h.subtract(x1, x0)), denominator);
      }
      x0 = x1;
      f0 = f1;
      x1 = h.subtract(x1, step);
      if (step.equals(org.apfloat.Apcomplex.ZERO)
          || step.scale() < Math.max(x1.scale(), 1L) - precision - 2) {
        Complex root = new Complex(x1.real().doubleValue(), x1.imag().doubleValue());
        return root.subtract(start).norm() <= 1e-6 * (1.0 + start.norm())
            ? F.list(F.Rule(variable, F.complexNum(x1.precision(precision))))
            : F.NIL;
      }
    }
    return F.NIL;
  }

  /**
   * The value of <code>function</code> at the complex number <code>x</code>, <code>null</code> if
   * it has none.
   */
  private static org.apfloat.Apcomplex complexSecantValue(IExpr function, IExpr variable,
      org.apfloat.Apcomplex x, long digits, EvalEngine engine) {
    IExpr value = engine.evalQuiet(
        F.N(F.subst(function, v -> v.equals(variable) ? F.complexNum(x) : F.NIL), F.ZZ(digits)));
    return value.isNumber() && !value.isMachineNumber()
        ? ((org.matheclipse.core.interfaces.INumber) value).apcomplexValue().precision(digits)
        : null;
  }

  /** The real value of <code>function</code> at <code>x</code>, <code>null</code> if it has none. */
  private static org.apfloat.Apfloat secantValue(IExpr function, IExpr variable,
      org.apfloat.Apfloat x, long digits, EvalEngine engine) {
    IExpr value = engine.evalQuiet(
        F.N(F.subst(function, v -> v.equals(variable) ? F.num(x) : F.NIL), F.ZZ(digits)));
    if (value.isReal() && !value.isMachineNumber()) {
      return ((org.matheclipse.core.interfaces.IReal) value).apfloatValue().precision(digits);
    }
    return null;
  }

  /**
   * <code>FindRoot(f, {x0})</code> for a function <code>f</code> - a symbol like <code>Cos</code>
   * or a pure function - searches a root of <code>f</code> itself from the start value
   * <code>x0</code> and gives the plain list <code>{x}</code> of the root.
   *
   * @return {@link F#NIL} if the arguments have not this form or no root is found
   */
  private static IExpr functionRoot(IAST ast, IAST originalAST, EvalEngine engine) {
    if (ast.argSize() != 2 || !ast.arg2().isList() || ast.arg2().argSize() != 1) {
      return F.NIL;
    }
    IExpr function = ast.arg1();
    IExpr start = ast.arg2().first();
    if (!(function.isSymbol() || function.isFunction()) || !start.isNumericFunction(true)) {
      return F.NIL;
    }
    ISymbol x = F.Dummy("x");
    IASTAppendable findRoot = F.ast(S.FindRoot, originalAST.size() + 1);
    findRoot.append(F.unaryAST1(function, x));
    findRoot.append(F.list(x, start));
    for (int i = 3; i < originalAST.size(); i++) {
      findRoot.append(originalAST.get(i));
    }
    IExpr result = engine.evaluate(findRoot);
    if (result.isListOfRules() && result.argSize() == 1) {
      return F.list(result.first().second());
    }
    return F.NIL;
  }

  /**
   * <code>FindRoot(m.v == b, {v, {1, 1}})</code>: a variable whose start value is a vector is
   * replaced by a list of symbols with the components as their start values.
   *
   * @param vectors gets the list of symbols of each such variable
   * @return {@link F#NIL} if there is no such variable
   */
  private static @AllowNIL IAST withVectorComponents(IAST ast,
      java.util.Map<IExpr, IExpr> vectors) {
    if (ast.argSize() != 2 || !ast.arg2().isList() || ast.arg2().argSize() == 0) {
      return F.NIL;
    }
    final IAST specs =
        ast.arg2().first().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
    final IASTAppendable components = F.ListAlloc();
    for (IExpr spec : specs) {
      if (!spec.isList()) {
        return F.NIL;
      }
      if (spec.isList2() && spec.first().isVariable() && spec.second().isList()
          && spec.second().argSize() > 0
          && ((IAST) spec.second()).forAll(x -> x.isNumericFunction(true))) {
        final IAST start = (IAST) spec.second();
        final IAST symbols = F.mapRange(1, start.size(), i -> F.Dummy());
        vectors.put(spec.first(), symbols);
        for (int i = 1; i < start.size(); i++) {
          components.append(F.list(symbols.get(i), start.get(i)));
        }
      } else {
        components.append(spec);
      }
    }
    return vectors.isEmpty() ? F.NIL
        : F.binaryAST2(ast.head(), F.subst(ast.arg1(), vectors), components);
  }

  /** The options with the expressions which stand for the variables of the search. */
  private static IExpr[] withReplacedVariables(IExpr[] options,
      java.util.Map<IExpr, IExpr> variables) {
    final IExpr[] result = new IExpr[options.length];
    for (int i = 0; i < options.length; i++) {
      result[i] = options[i] == null ? null : F.subst(options[i], variables);
    }
    return result;
  }

  private static IExpr vectorRule(IExpr variable, java.util.Map<IExpr, IExpr> vectors,
      IExpr rules) {
    final IExpr symbols = vectors.get(variable);
    return F.Rule(variable, F.subst(symbols == null ? variable : symbols, (IAST) rules));
  }

  /**
   * The variables of the search specifications which are no symbols, as <code>T(1)</code> or
   * <code>x(1)(0)</code>, each with a new symbol in its place.
   */
  private static java.util.Map<IExpr, IExpr> indexedVariables(IAST ast) {
    java.util.Map<IExpr, IExpr> renamed = new java.util.HashMap<IExpr, IExpr>();
    for (int i = 2; i < ast.size(); i++) {
      IExpr spec = ast.get(i);
      if (!spec.isList() || spec.argSize() == 0) {
        break;
      }
      IAST specs = spec.first().isList() ? (IAST) spec : F.list(spec);
      for (IExpr variableSpec : specs) {
        if (!variableSpec.isList() || variableSpec.argSize() == 0) {
          continue;
        }
        IExpr variable = variableSpec.first();
        if (variable.isAST() && !variable.isList() && !variable.isNumericFunction(true)
            && !renamed.containsKey(variable)) {
          renamed.put(variable, F.Dummy("x" + (renamed.size() + 1)));
        }
      }
    }
    return renamed;
  }

  /**
   * An equation between two lists of the same length is the list of the equations of their
   * elements: <code>FindRoot({x, y} - {1, 1} == {1, 2}, ...)</code> solves
   * <code>{x - 1 == 1, y - 1 == 2}</code>.
   */
  private static IAST threadVectorEquations(IAST ast) {
    if (ast.argSize() < 2) {
      return ast;
    }
    IAST equations = ast.arg1().makeList();
    IASTAppendable threaded = F.NIL;
    for (int i = 1; i < equations.size(); i++) {
      IExpr equation = equations.get(i);
      if (equation.isEqual() && equation.first().isList() && equation.second().isList()
          && equation.first().argSize() == equation.second().argSize()
          && equation.first().argSize() > 1) {
        if (threaded.isNIL()) {
          threaded = F.ListAlloc(equations.argSize() + equation.first().argSize());
          threaded.appendArgs(equations, i);
        }
        IAST lhs = (IAST) equation.first();
        IAST rhs = (IAST) equation.second();
        for (int k = 1; k < lhs.size(); k++) {
          threaded.append(F.Equal(lhs.get(k), rhs.get(k)));
        }
      } else if (threaded.isPresent()) {
        threaded.append(equation);
      }
    }
    return threaded.isPresent() ? ast.setAtCopy(1, threaded) : ast;
  }

  /**
   * Equations and residuals in nested lists are the flat list of them, and an equation between a
   * nested list and a scalar is the list of the equations of its elements:
   * <code>FindRoot({{x^2}} == 4, {x, 1})</code> solves <code>x^2 == 4</code>. A call without nested
   * lists is returned unchanged.
   */
  private static IAST flattenNestedEquations(IAST ast) {
    if (ast.argSize() < 2 || !hasNestedList(ast.arg1())) {
      return ast;
    }
    IASTAppendable flat = F.ListAlloc();
    flattenEquations(ast.arg1(), flat);
    return ast.setAtCopy(1, flat.argSize() == 1 ? flat.arg1() : flat);
  }

  /**
   * <code>true</code> if a list in <code>equations</code> has a list or an equation of lists as an
   * element.
   */
  private static boolean hasNestedList(IExpr equations) {
    if (equations.isEqual()) {
      return hasNestedList(equations.first()) || hasNestedList(equations.second());
    }
    if (equations.isList()) {
      return ((IAST) equations)
          .exists(x -> x.isList() || (x.isEqual() && (x.first().isList() || x.second().isList())));
    }
    return false;
  }

  private static void flattenEquations(IExpr equations, IASTAppendable flat) {
    if (equations.isList()) {
      for (IExpr equation : (IAST) equations) {
        flattenEquations(equation, flat);
      }
      return;
    }
    if (equations.isEqual()) {
      IExpr lhs = equations.first();
      IExpr rhs = equations.second();
      if (lhs.isList() && rhs.isList() && lhs.argSize() == rhs.argSize()) {
        for (int i = 1; i <= lhs.argSize(); i++) {
          flattenEquations(F.Equal(lhs.getAt(i), rhs.getAt(i)), flat);
        }
        return;
      }
      if (lhs.isList() && !rhs.isList()) {
        for (IExpr element : (IAST) lhs) {
          flattenEquations(F.Equal(element, rhs), flat);
        }
        return;
      }
      if (rhs.isList() && !lhs.isList()) {
        for (IExpr element : (IAST) rhs) {
          flattenEquations(F.Equal(lhs, element), flat);
        }
        return;
      }
    }
    flat.append(equations);
  }

  /**
   * A list of one residual is the residual itself: <code>FindRoot({2*x} == 1, {x, 1})</code>,
   * <code>FindRoot({2*x} == {1}, {x, 1})</code> and <code>FindRoot({2*x - 1}, {x, 1})</code> are
   * all <code>FindRoot(2*x == 1, {x, 1})</code>.
   */
  private static IAST unwrapSingleResidual(IAST ast) {
    if (ast.argSize() < 2) {
      return ast;
    }
    IExpr equation = ast.arg1();
    if (equation.isList1()) {
      equation = equation.first();
    }
    if (equation.isEqual() && (equation.first().isList1() || equation.second().isList1())) {
      IExpr lhs = equation.first().isList1() ? equation.first().first() : equation.first();
      IExpr rhs = equation.second().isList1() ? equation.second().first() : equation.second();
      if (!lhs.isList() && !rhs.isList()) {
        equation = F.Equal(lhs, rhs);
      }
    }
    return equation == ast.arg1() ? ast : ast.setAtCopy(1, equation);
  }

  /**
   * The digits of the option <code>WorkingPrecision -> p</code>, or <code>0</code> for
   * <code>MachinePrecision</code> and for a precision which is no more than that.
   */
  public static int workingPrecision(IExpr option) {
    int precision = option.toIntDefault();
    return precision > 16 ? precision : 0;
  }

  /** {@link #refine(IAST, IAST, int, EvalEngine)} for the other numeric functions. */
  public static @AllowNIL IExpr refineRoot(IAST functions, IAST rules, int precision,
      EvalEngine engine) {
    return refine(functions, rules, precision, engine);
  }

  /**
   * Newton's iteration with <code>precision</code> digits for the system
   * <code>functions == 0</code>, started at the machine precision solution <code>rules</code>. It
   * doubles the number of correct digits in every step, so the 16 digits of the start are more than
   * <code>precision</code> digits after a few steps.
   *
   * @param functions as many expressions as there are rules
   * @param rules <code>{x -> x0, y -> y0, ...}</code>
   * @return the rules with the refined values, or {@link F#NIL} if the functions have no
   *         derivative, the iteration doesn't settle or it leaves the solution it started from
   */
  static IExpr refine(IAST functions, IAST rules, int precision, EvalEngine engine) {
    IExpr exact = refineExact(functions, rules, precision, engine);
    if (exact.isNIL()) {
      return F.NIL;
    }
    final IAST refined = (IAST) engine.evalN(
        F.subst(F.mapRange(1, rules.size(), i -> rules.get(i).first()), (IAST) exact), precision);
    return F.mapRange(1, rules.size(), i -> F.Rule(rules.get(i).first(),
        ((IAST) exact).get(i).second().isZero() ? ApfloatNum.zero(precision) : refined.get(i)));
  }

  /**
   * Like {@link #refine}, with the refined values as exact rational numbers: an expression in them
   * is evaluated with <code>precision</code> digits by <code>N(expr /. rules, precision)</code>.
   */
  static IExpr refineExact(IAST functions, IAST rules, int precision, EvalEngine engine) {
    final int n = rules.argSize();
    if (functions.argSize() != n || n == 0) {
      return F.NIL;
    }
    IAST variables = F.mapRange(1, n + 1, i -> rules.get(i).first());
    IAST jacobian = F.mapRange(1, n + 1,
        i -> F.mapRange(1, n + 1, j -> F.D(functions.get(i), variables.get(j))));
    IExpr evaluatedJacobian = engine.evaluate(jacobian);
    if (!evaluatedJacobian.isFree(S.Derivative) || !evaluatedJacobian.isFree(S.D)) {
      return F.NIL;
    }
    // a few guard digits for the last step
    final long digits = precision + 5L;
    // The iterate is kept as an exact rational number. Numbers of a higher precision are only
    // combined with that precision inside of N(), and N() evaluates its argument before it raises
    // the precision - an iterate of 45 digits would be cut back to machine precision on the way.
    IExpr exactPoint = org.matheclipse.core.builtin.NumberTheory.Rationalize
        .exact(engine.evaluate(F.mapRange(1, n + 1, i -> rules.get(i).second())));
    if (!exactPoint.isList() || !((IAST) exactPoint).forAll(x -> x.isRational())) {
      return F.NIL;
    }
    IAST point = (IAST) exactPoint;
    IExpr tolerance = F.Power(F.C10, F.ZZ(-precision));
    if (functions.leafCount() + evaluatedJacobian.leafCount() > LARGE_FUNCTION) {
      // the exact value of a sum of many fractions has a huge common denominator
      final IAST refined =
          newtonWithNumbers(functions, evaluatedJacobian, variables, point, precision, engine);
      if (refined.isPresent()) {
        return staysAtRoot(refined, rules)
            ? F.mapRange(1, n + 1, i -> F.Rule(variables.get(i), refined.get(i)))
            : F.NIL;
      }
    }
    boolean settled = false;
    for (int iteration = 0; iteration < 16 && !settled; iteration++) {
      final IAST current = point;
      IAST substitution = F.mapRange(1, n + 1, i -> F.Rule(variables.get(i), current.get(i)));
      IExpr step = newtonStep(functions, evaluatedJacobian, substitution, digits, engine);
      if (step.isNIL()) {
        return F.NIL;
      }
      IExpr next = engine.evaluate(F.Plus(point, step));
      if (!next.isList()) {
        return F.NIL;
      }
      point = (IAST) next;
      settled = engine.evaluate(F.Less(F.Max(F.Abs(step)), tolerance)).isTrue();
    }
    if (!settled) {
      return F.NIL;
    }
    if (!staysAtRoot(point, rules)) {
      return F.NIL;
    }
    final IAST exactPointResult = point;
    return F.mapRange(1, n + 1, i -> F.Rule(variables.get(i), exactPointResult.get(i)));
  }

  /** The leaf count of functions and Jacobian from which the iterates aren't exact fractions. */
  private static final long LARGE_FUNCTION = 200L;

  /**
   * The same solution the machine search found, not another one the iteration jumped to.
   */
  private static boolean staysAtRoot(IAST point, IAST rules) {
    for (int i = 1; i < rules.size(); i++) {
      double start = rules.get(i).second().evalfNaN();
      double end = point.get(i).evalfNaN();
      if (!Double.isNaN(start) && !(Math.abs(end - start) <= 1e-4 * (1.0 + Math.abs(start)))) {
        return false;
      }
    }
    return true;
  }

  /**
   * The step of Newton's iteration at the point <code>substitution</code>, as exact rational
   * numbers.
   */
  @AllowNIL
  private static IExpr newtonStep(IAST functions, IExpr jacobian, IAST substitution, long digits,
      EvalEngine engine) {
    IExpr values = engine.evalN(F.subst(functions, substitution), digits);
    IExpr matrix = engine.evalN(F.subst(jacobian, substitution), digits);
    IExpr step = org.matheclipse.core.builtin.NumberTheory.Rationalize
        .exact(engine.evaluate(F.LinearSolve(matrix, F.Negate(values))));
    return step.isList() && step.argSize() == functions.argSize()
        && ((IAST) step).forAll(x -> x.isRational()) ? step : F.NIL;
  }

  /**
   * Newton's iteration with iterates which are numbers of <code>precision</code> digits and some
   * guard digits. The last point is checked with more digits: a function which loses the digits
   * by cancellation has another step there.
   *
   * @param start the exact machine precision solution
   * @return the exact rational values of the solution, or {@link F#NIL} if the iteration doesn't
   *         settle or the check fails
   */
  @AllowNIL
  private static IAST newtonWithNumbers(IAST functions, IExpr jacobian, IAST variables, IAST start,
      int precision, EvalEngine engine) {
    final int n = variables.argSize();
    final IExpr tolerance = F.Power(F.C10, F.ZZ(-precision));
    final long enginePrecision = engine.getNumericPrecision();
    IAST point = start;
    try {
      boolean settled = false;
      for (int iteration = 0; iteration < 16; iteration++) {
        engine.checkTimeLimit();
        final long digits = settled ? precision + 30L : precision + 10L;
        engine.setNumericPrecision(digits);
        final IAST current = point;
        IAST substitution = F.mapRange(1, n + 1, i -> F.Rule(variables.get(i),
            F.num(((IRational) current.get(i)).apfloatNumValue().apfloatValue()
                .precision(digits))));
        IExpr step = newtonStep(functions, jacobian, substitution, digits, engine);
        if (step.isNIL()) {
          return F.NIL;
        }
        final boolean small =
            engine.evaluate(F.Less(F.Max(F.Abs(step)), tolerance)).isTrue();
        if (settled) {
          return small ? point : F.NIL;
        }
        IExpr next = engine.evaluate(F.Plus(point, step));
        if (!next.isList()) {
          return F.NIL;
        }
        point = (IAST) next;
        settled = small;
      }
      return F.NIL;
    } finally {
      engine.setNumericPrecision(enginePrecision);
    }
  }

  /** The root in machine precision. */
  private IExpr machineRoot(IAST ast, final IExpr[] options, StepMonitor monitor,
      final EvalEngine engine) {
    // default: BracketingNthOrderBrentSolver
    String method = "Newton";
    int accuracyGoal = 6;
    // S.MaxIterations
    int maxIterations = optionMaxIterations(options[0], S.FindRoot, engine);
    if (maxIterations < 0) {
      return F.NIL;
    }
    if (options[2] != S.Automatic) {
      if (options[2].isInteger()) {
        // S.AccuracyGoal
        accuracyGoal = options[2].toIntDefault();
      } else {
        // Value of option `1` is not Automatic or a machine-sized integer.
        return Errors.printOptionValue(S.FindRoot, "accg", S.AccuracyGoal, options[2], engine);
      }
    }

    // The search specifications are the leading run of list arguments behind the equations. One
    // list is the single variable form FindRoot(f, {x,x0}) or the nested multivariate form
    // FindRoot({f1,f2}, {{x,x0},{y,y0}}).
    int lastSpecPosition = 1;
    for (int i = 2; i < ast.size(); i++) {
      if (!ast.get(i).isList()) {
        break;
      }
      lastSpecPosition = i;
    }
    if (lastSpecPosition < 2) {
      // Search specification `1` should be a list with 1 to 3 elements.
      return Errors.printMessage(S.FindRoot, "fdss", F.List(ast.arg2()), engine);
    }

    if (!options[1].isAutomatic()) {
      if (!options[1].isString("Automatic")
          && (options[1].isSymbol() || options[1].isString())) {
        // S.Method
        method = options[1].toString();
      } else if (options[1].isList() && options[1].argSize() > 0
          && (options[1].first().isString() || options[1].first().isSymbol())) {
        // {"method", "suboption" -> value, ...}
        method = options[1].first().toString();
        if (method.equalsIgnoreCase("Automatic")) {
          method = "Newton";
        }
        if (method.equalsIgnoreCase("Newton")
            && !isValidNewtonMethod((IAST) options[1], engine)) {
          return F.NIL;
        }
      }
    } else if (lastSpecPosition < ast.argSize() && ast.last().isSymbol()) {
      // FindRoot(f, {x, xmin, xmax}, methodName) - the bare method name behind the specifications
      method = ast.last().toString();
    }

    if (!isMethod(method)) {
      // `1`.
      return Errors.printMessage(S.FindRoot, "error",
          F.list(F.$str("Method " + method + " is not one of " + String.join(", ", METHODS))),
          engine);
    }

    IAST listOfEquations = ast.arg1().makeList();
    final IAST finalAST = ast;
    IAST arg2 = lastSpecPosition == 2 //
        ? (IAST) ast.arg2() //
        : F.mapRange(2, lastSpecPosition + 1, i -> finalAST.get(i));
    boolean needsComplexComputation = needsComplexComputation(listOfEquations, arg2);
    if (!arg2.isListOfLists()) {
      arg2 = F.List(arg2);
    }
    int l1 = listOfEquations.isVector();
    int l2 = arg2.argSize();
    if ((needsComplexComputation || l2 > 1) && l1 == l2 && listOfEquations.isList()
        && arg2.isList()) {
      double accuracy = accuracy(accuracyGoal);
      return multivariateFindRoot(listOfEquations, arg2, F.NIL, accuracy, maxIterations, monitor,
          engine);
    } else if (l2 > 1 && l1 == 1 && ast.arg1().isAST() && !ast.arg1().isList()
        && !ast.arg1().isEqual() && arg2.isListOfLists()) {
      // a vector valued function like g(a_?NumericQ, b_?NumericQ) := {...}, which only gives its
      // components for numbers
      double accuracy = accuracy(accuracyGoal);
      return multivariateFindRoot(listOfEquations, arg2, (IAST) ast.arg1(), accuracy,
          maxIterations, monitor, engine);
    } else if ((arg2.isList2() || arg2.isList3()) && !arg2.isListOfLists()) {
      return univariateFindRootOrPoint(ast.arg1(), arg2, method, maxIterations, accuracyGoal,
          monitor, engine);
    } else if (arg2.isList1() && (arg2.first().isList2() || arg2.first().isList3())) {
      return univariateFindRootOrPoint(ast.arg1(), (IAST) arg2.first(), method, maxIterations,
          accuracyGoal, monitor, engine);
    } else if (arg2.isList1() && (arg2.first().isAST(S.List, 5) || arg2.first().isAST(S.List, 6))) {
      // {x, x0, xmin, xmax} or {x, x0, x1, xmin, xmax}
      return boundedFindRoot(ast.arg1(), (IAST) arg2.first(), method, maxIterations, accuracyGoal,
          monitor, engine);
    }
    return F.NIL;
  }

  /**
   * <code>FindRoot(f, {x, x0, xmin, xmax})</code> and <code>FindRoot(f, {x, x0, x1, xmin,
   * xmax})</code>: the search starts at <code>x0</code> (with the secant through <code>x0</code>
   * and <code>x1</code>) and stays in <code>[xmin, xmax]</code>. A root the search from the start
   * finds outside the region is not taken; the region is then searched as a bracket if
   * <code>f</code> changes its sign on it.
   */
  private static IExpr boundedFindRoot(IExpr equations, IAST spec, String method, int maxIterations,
      int accuracyGoal, StepMonitor monitor, EvalEngine engine) {
    IExpr variable = spec.arg1();
    final int boundsPosition = spec.argSize() - 1;
    IExpr lower = spec.get(boundsPosition);
    IExpr upper = spec.get(boundsPosition + 1);
    double xmin = lower.evalfNaN();
    double xmax = upper.evalfNaN();
    if (!variable.isSymbol() || Double.isNaN(xmin) || Double.isNaN(xmax) || xmin > xmax) {
      return F.NIL;
    }
    if (spec.argSize() == 4 && method.equalsIgnoreCase("Newton")) {
      double x0 = spec.arg2().evalfNaN();
      if (x0 >= xmin && x0 <= xmax) {
        IExpr root = boundedNewton(equations, (ISymbol) variable, x0, xmin, xmax, maxIterations,
            accuracyGoal, new double[1], monitor, engine);
        if (root.isPresent()) {
          return root;
        }
      }
    }
    boolean quiet = engine.isQuietMode();
    final boolean previousRootsOnly = ROOTS_ONLY.get();
    try {
      engine.setQuietMode(true);
      ROOTS_ONLY.set(true);
      IExpr fromStart;
      try {
        fromStart = univariateFindRoot(equations, spec.copyUntil(boundsPosition), method,
            maxIterations, accuracyGoal, monitor, engine);
      } catch (SingularJacobian sj) {
        // no root from the start: the region is searched as a bracket
        fromStart = F.NIL;
      }
      if (fromStart.isList1() && fromStart.first().isRuleAST()) {
        double root = fromStart.first().second().evalfNaN();
        if (root >= xmin && root <= xmax) {
          return fromStart;
        }
      }
      IExpr bracketed = univariateFindRoot(equations, F.list(variable, lower, upper), "Brent",
          maxIterations, accuracyGoal, monitor, engine);
      if (bracketed.isList1() && bracketed.first().isRuleAST()
          && bracketed.first().second().isNumber()) {
        return bracketed;
      }
    } finally {
      ROOTS_ONLY.set(previousRootsOnly);
      engine.setQuietMode(quiet);
    }
    // The point `1` is at the edge of the search region `2` in coordinate `3` and the computed
    // search direction points outside the region.
    Errors.printMessage(S.FindRoot, "reged",
        F.list(F.List(spec.arg2()), F.List(F.List(lower, upper)), F.C1), engine);
    return F.NIL;
  }

  /**
   * Newton's method in the region <code>[xmin, xmax]</code> with a line search on the merit
   * function <code>f(x)^2/2</code>. A Newton step which leaves the region is shortened to end on
   * its edge; a step which doesn't decrease the merit function enough is shortened to the minimum
   * of the quadratic, and from the second trial on the cubic, model of the merit function along the
   * step, but by no more than a factor of 10 at a time. If the search stands on an edge of the
   * region and the Newton step points outside, the search stops there with the
   * <code>reged</code> message.
   *
   * @param closest receives the last point the search stepped to
   * @return {@link F#NIL} if the function or its derivative has no finite value or the search
   *         doesn't converge to a root
   */
  @SuppressFBWarnings(value = "FE_FLOATING_POINT_EQUALITY",
      justification = "a zero slope or a step of length zero ends the search")
  private static IExpr boundedNewton(IExpr equations, ISymbol xVar, double x0, double xmin,
      double xmax, int maxIterations, int accuracyGoal, double[] closest, StepMonitor monitor,
      EvalEngine engine) {
    final double accuracy = accuracy(accuracyGoal);
    final double sufficientDecrease = 1.0e-4;
    IAssumptions oldAssumptions = engine.getAssumptions();
    boolean quiet = engine.isQuietMode();
    double x = x0;
    boolean onEdge = false;
    try {
      engine.setAssumptions(Assumptions.getInstance(F.Element(xVar, S.Reals)));
      engine.setQuietMode(true);
      IExpr function = AssignedSymbols.replaceIn(engine.evaluate(equations), F.list(xVar));
      if (function.isEqual()) {
        function = F.Subtract(function.first(), function.second());
      } else if (function.isList()) {
        return F.NIL;
      }
      UnaryNumerical numerical = new UnaryNumerical(function, xVar, true, true, Double.NaN, engine);
      org.hipparchus.analysis.differentiation.UnivariateDifferentiableFunction f =
          monitored(numerical, xVar);
      double fx = f.value(x);
      for (int iteration = 0; iteration < maxIterations; iteration++) {
        engine.checkTimeLimit();
        if (!Double.isFinite(fx)) {
          return F.NIL;
        }
        if (fx == 0.0) {
          break;
        }
        double slopeOfF =
            f.value(new org.hipparchus.analysis.differentiation.UnivariateDerivative1(x, 1.0))
                .getFirstDerivative();
        if (!Double.isFinite(slopeOfF) || slopeOfF == 0.0) {
          return F.NIL;
        }
        double step = -fx / slopeOfF;
        if (x + step < xmin) {
          step = xmin - x;
        } else if (x + step > xmax) {
          step = xmax - x;
        }
        if (step == 0.0) {
          onEdge = true;
          break;
        }
        // the square of a large value overflows: the function is scaled by a power of 2, which
        // doesn't change the rounding
        final double scale = Math.scalb(1.0, -Math.max(0, Math.getExponent(fx)));
        final double scaledValue = scale * fx;
        final double merit = 0.5 * scaledValue * scaledValue;
        final double meritSlope = scaledValue * (scale * slopeOfF) * step;
        double alpha = 1.0;
        double previousAlpha = 0.0;
        double previousMerit = 0.0;
        double next;
        double fNext;
        while (true) {
          engine.checkTimeLimit();
          next = x + alpha * step;
          fNext = f.value(next);
          final double scaledNext = scale * fNext;
          final double nextMerit = 0.5 * scaledNext * scaledNext;
          if (Double.isFinite(fNext) && Math.abs(fNext) > accuracy
              && f.value(new org.hipparchus.analysis.differentiation.UnivariateDerivative1(next,
                  1.0)).getFirstDerivative() == 0.0) {
            // no Newton step goes on from there: a step onto the flat part of Tanh is too long
            fNext = Double.NaN;
          }
          if (Double.isFinite(fNext)
              && nextMerit <= merit + sufficientDecrease * alpha * meritSlope) {
            break;
          }
          if (alpha < 1.0e-12) {
            return F.NIL;
          }
          final boolean hasMerit = Double.isFinite(fNext) && Double.isFinite(nextMerit);
          double trial;
          if (!hasMerit) {
            trial = 0.1 * alpha;
          } else if (previousAlpha == 0.0) {
            trial = -meritSlope / (2.0 * (nextMerit - merit - meritSlope));
          } else {
            trial = Math.min(cubicLineSearchStep(alpha, nextMerit, previousAlpha, previousMerit,
                merit, meritSlope), 0.5 * alpha);
          }
          if (hasMerit) {
            previousAlpha = alpha;
            previousMerit = nextMerit;
          }
          // a model of values which are too large for it has no minimum
          alpha = Double.isFinite(trial) ? Math.max(trial, 0.1 * alpha) : 0.1 * alpha;
        }
        if (monitor != null) {
          monitor.step(F.list(xVar), new double[] {next});
        }
        double change = Math.abs(next - x);
        x = next;
        fx = fNext;
        closest[0] = x;
        if (change <= accuracy) {
          if (Math.abs(fx) <= accuracy) {
            x = UnivariateSolverSupplier.polish(numerical, x);
            return F.list(F.Rule(xVar, F.num(x)));
          }
          if (change <= ROUNDING_STEP * Math.max(1.0, Math.abs(x))) {
            // a minimum of |f| which isn't a root
            return F.NIL;
          }
        }
      }
      if (!onEdge && fx != 0.0) {
        return F.NIL;
      }
    } finally {
      engine.setQuietMode(quiet);
      engine.setAssumptions(oldAssumptions);
    }
    if (onEdge) {
      // The point `1` is at the edge of the search region `2` in coordinate `3` and the computed
      // search direction points outside the region.
      Errors.printMessage(S.FindRoot, "reged",
          F.list(F.List(F.num(x)), F.List(F.List(F.num(xmin), F.num(xmax))), F.C1), engine);
    }
    return F.list(F.Rule(xVar, F.num(x)));
  }

  /**
   * The minimum of the cubic through the merit values at the step fractions <code>0</code>,
   * <code>alpha</code> and <code>previousAlpha</code> with the slope <code>meritSlope</code> at
   * <code>0</code>.
   */
  private static double cubicLineSearchStep(double alpha, double merit, double previousAlpha,
      double previousMerit, double merit0, double meritSlope) {
    double rhs1 = merit - merit0 - alpha * meritSlope;
    double rhs2 = previousMerit - merit0 - previousAlpha * meritSlope;
    double a = (rhs1 / (alpha * alpha) - rhs2 / (previousAlpha * previousAlpha))
        / (alpha - previousAlpha);
    double b = (-previousAlpha * rhs1 / (alpha * alpha)
        + alpha * rhs2 / (previousAlpha * previousAlpha)) / (alpha - previousAlpha);
    if (a == 0.0) {
      return -meritSlope / (2.0 * b);
    }
    double discriminant = b * b - 3.0 * a * meritSlope;
    if (discriminant < 0.0) {
      return 0.5 * alpha;
    }
    if (b <= 0.0) {
      return (-b + Math.sqrt(discriminant)) / (3.0 * a);
    }
    return -meritSlope / (b + Math.sqrt(discriminant));
  }

  /**
   * Determine the value of the <code>MaxIterations</code> option.
   *
   * @param option the value of the {@link S#MaxIterations} option
   * @param head the symbol which prints the message
   * @param engine the evaluation engine
   * @return the maximum number of iterations, {@link Integer#MAX_VALUE} for {@link S#Infinity}, or
   *         <code>-1</code> if the value is not a valid option value - the <code>ioppfa</code>
   *         message was printed in that case
   */
  static int optionMaxIterations(IExpr option, ISymbol head, EvalEngine engine) {
    if (option.isAutomatic()) {
      return DEFAULT_MAX_ITERATIONS;
    }
    if (option.isInfinity()) {
      return Integer.MAX_VALUE;
    }
    if (option.isInteger()) {
      int maxIterations = option.toIntDefault();
      if (maxIterations > 0) {
        return maxIterations;
      }
    }
    // The value of the option MaxIterations -> `1` should be a positive integer, Infinity or
    // Automatic.
    Errors.printOptionValue(head, "ioppfa", S.MaxIterations, option, engine);
    return -1;
  }

  /**
   * Test if the computation requires complex number calculations.
   * 
   * @param listOfEquations
   * @param varValuePairs
   * @return
   */
  private static boolean needsComplexComputation(IAST listOfEquations, IAST varValuePairs) {
    boolean needsComplexComputation = false;
    for (int i = 1; i < listOfEquations.size(); i++) {
      if (listOfEquations.get(i).hasComplexNumber()) {
        needsComplexComputation = true;
      }
    }
    if ((varValuePairs.isList2() || varValuePairs.isList3()) && !varValuePairs.isListOfLists()) {
      for (int i = 2; i < varValuePairs.size() && !needsComplexComputation; i++) {
        IExpr startValue = varValuePairs.get(i);
        needsComplexComputation =
            Double.isNaN(startValue.evalfNaN()) || isComplexStart(startValue);
      }
    }
    return needsComplexComputation;
  }

  /**
   * {@link #univariateFindRoot}, or the point where the derivative is zero with the message
   * <code>FindRoot::jsing</code>.
   */
  /**
   * Whether the start value is a complex number, also one like <code>1.0+0.0*I</code> with a zero
   * imaginary part: the search goes on in complex arithmetic. <code>Abs(3+4*I)</code> is the real
   * start value <code>5</code>.
   */
  private static boolean isComplexStart(IExpr startValue) {
    IExpr value = EvalEngine.get().evalQuiet(F.N(startValue));
    return value.isNumber() && !value.isReal();
  }

  private static @AllowNIL IExpr univariateFindRootOrPoint(IExpr listOfEquations, IAST varValuePairs,
      String method, int maxIterations, int accuracyGoal, StepMonitor monitor,
      final EvalEngine engine) {
    try {
      return univariateFindRoot(listOfEquations, varValuePairs, method, maxIterations,
          accuracyGoal, monitor, engine);
    } catch (SingularJacobian sj) {
      return singularJacobian(F.list(varValuePairs.arg1()), F.list(F.num(sj.x)), engine);
    }
  }

  private static IExpr univariateFindRoot(IExpr listOfEquations, IAST varValuePairs, String method,
      int maxIterations, int accuracyGoal, StepMonitor monitor, final EvalEngine engine) {
    IAST list = varValuePairs;
    if (list.size() >= 2 && list.arg1().isSymbol()) {
      IReal min = F.CD1;
      if (list.argSize() > 1) {
        min = list.arg2().evalReal();
      }
      if (min != null) {
        IReal max = null;
        if (list.size() > 3) {
          max = list.arg3().evalReal();
        }
        final UnivariateSolverSupplier optimizeSupplier = new UnivariateSolverSupplier(
            listOfEquations, list, min, max, maxIterations, method, accuracyGoal, monitor, engine);
        try {
          // a SingularJacobian goes to the caller: the point is no root
          IExpr result = optimizeSupplier.get();
          // engine.evalBlock(optimizeSupplier, list);
          return result.isPresent() ? F.list(F.Rule(list.arg1(), result)) : F.NIL;
        } catch (MathIllegalStateException mise) {
          if (mise.getSpecifier() == LocalizedCoreFormats.CONVERGENCE_FAILED
              || mise.getSpecifier() == LocalizedCoreFormats.MAX_COUNT_EXCEEDED) {
            // Failed to converge to the requested accuracy or precision within `1` iterations.
            Errors.printMessage(S.FindRoot, "cvmit", F.list(F.ZZ(maxIterations)), engine);
            if (!Double.isFinite(optimizeSupplier.reached) || ROOTS_ONLY.get()) {
              return F.NIL;
            }
            NO_ROOT_POINT.set(true);
            return F.list(F.Rule(list.arg1(), F.num(optimizeSupplier.reached)));
          }
          // `1`.
          return Errors.printMessage(S.FindRoot, "error", F.list(F.$str(mise.getMessage())),
              engine);
        } catch (MathRuntimeException mre) {
          if (mre.getSpecifier() == LocalizedCoreFormats.NOT_BRACKETING_INTERVAL
              || mre.getSpecifier() == LocalizedCoreFormats.ENDPOINTS_NOT_AN_INTERVAL) {
            // `1` is only applicable to univariate real functions and requires two real starting
            // values that bracket the root.
            return Errors.printMessage(S.FindRoot, "bbrac", F.list(F.Rule(S.Method, method)),
                engine);
          }
          return Errors.printMessage(S.FindRoot, "error", F.list(F.$str(mre.getMessage())), engine);
        }
      }
    }
    return F.NIL;
  }

  /**
   * Call Newton's method for finding the root of a differentiable, multivariate, vector-valued
   * function.
   * <p>
   * See:
   * <a href="https://en.wikipedia.org/wiki/Newton%27s_method#k_variables,_k_functions">Wikipedia -
   * Newton's method - k_variables, _k_functions</a>
   * 
   * @param listOfEquations a list of equations
   * @param matrixOfVarValuePairs a matrix of variables and their initial values
   * @param tolerance the tolerance where the iteration should stop
   * @param maxIterations maximum iterations
   * @param monitor the monitor of the accepted steps, or <code>null</code>
   * @param engine
   * @return
   */
  private static IExpr multivariateFindRoot(IAST listOfEquations, IAST matrixOfVarValuePairs,
      IAST vectorFunction, double tolerance, int maxIterations, StepMonitor monitor,
      EvalEngine engine) {
    // convert parameters from FindRoot to be suitable for Newtons method
    final int numberOfVariables = matrixOfVarValuePairs.argSize();
    IASTAppendable vectorValuedFunction = F.ListAlloc(numberOfVariables);
    IASTAppendable vectorOfVariables = F.ListAlloc(numberOfVariables);
    IASTAppendable initialGuess = F.ListAlloc(numberOfVariables);
    // the real start values, and the width of the first finite difference step for each of them,
    // for the numerical fallback below; `0.0` asks it to determine a width of its own
    double[] realInitialGuess = new double[numberOfVariables];
    double[] initialStepWidths = new double[numberOfVariables];
    // the bounds of {x, x0, xmin, xmax}, unbounded otherwise
    double[] lower = new double[numberOfVariables];
    double[] upper = new double[numberOfVariables];
    java.util.Arrays.fill(lower, Double.NEGATIVE_INFINITY);
    java.util.Arrays.fill(upper, Double.POSITIVE_INFINITY);
    boolean allStartValuesAreReal = true;
    for (int i = 1; i < matrixOfVarValuePairs.size(); i++) {
      IExpr variableInitialGuessPair = matrixOfVarValuePairs.get(i);
      if (variableInitialGuessPair.isAST(S.List, 5) || variableInitialGuessPair.isAST(S.List, 6)) {
        // {x, x0, xmin, xmax} or {x, x0, x1, xmin, xmax}
        final int boundsPosition = variableInitialGuessPair.argSize() - 1;
        double min = variableInitialGuessPair.getAt(boundsPosition).evalfNaN();
        double max = variableInitialGuessPair.getAt(boundsPosition + 1).evalfNaN();
        if (Double.isNaN(min) || Double.isNaN(max) || min > max) {
          // Search specification `1` should be a list with 1 to 3 elements.
          return Errors.printMessage(S.FindRoot, "fdss", F.List(variableInitialGuessPair), engine);
        }
        lower[i - 1] = min;
        upper[i - 1] = max;
        variableInitialGuessPair = ((IAST) variableInitialGuessPair).copyUntil(boundsPosition);
      }
      if (variableInitialGuessPair.isList2() || variableInitialGuessPair.isList3()) {
        IExpr variable = variableInitialGuessPair.first();
        if (!variable.isVariable()) {
          // The variables become the keys of a substitution map, so two pairs naming the same
          // non-variable collided there: FindRoot({x,1+Sqrt(2)},{{1,1},{1,1}}) failed with
          // "Multiple entries with same key: 1=1.0 and 1=1.0" from the map builder rather than
          // saying what was wrong with the argument.
          // `1` is not a valid variable.
          return Errors.printMessage(S.FindRoot, "ivar", F.list(variable), engine);
        }
        vectorOfVariables.append(variable);
        IExpr guessedValue = variableInitialGuessPair.second();
        // a non-numeric or non-finite guess falls back to the complex computation
        double doubleValue = isComplexStart(guessedValue) ? Double.NaN : guessedValue.evalfNaN();
        if (Double.isFinite(doubleValue)) {
          initialGuess.append(doubleValue);
          realInitialGuess[i - 1] = doubleValue;
        } else {
          Complex complexValue = engine.evalComplex(guessedValue);
          initialGuess.append(complexValue);
          allStartValuesAreReal = false;
        }
        if (variableInitialGuessPair.isList3()) {
          // A second start value {x, x0, x1} only says how wide the first step of the numerical
          // jacobian matrix should be, the way it seeds the secant method in the single variable
          // form. It is deliberately not kept for the later steps: once the iteration has moved
          // away from x0 that width is both coarser than the one determined from the current point
          // and liable to probe outside the range the caller implied was a sensible one.
          double secondValue = variableInitialGuessPair.get(3).evalfNaN();
          if (Double.isFinite(secondValue) && Double.isFinite(doubleValue)) {
            double width = Math.abs(secondValue - doubleValue);
            if (width > 1e-14) {
              initialStepWidths[i - 1] = width;
            }
          }
        }
      } else {
        // Search specification `1` should be a list with 1 to 3 elements.
        return Errors.printMessage(S.FindRoot, "fdss", F.List(variableInitialGuessPair), engine);
      }
      if (vectorFunction.isPresent()) {
        continue;
      }
      IExpr equation = listOfEquations.get(i);
      if (equation.isEqual()) {
        vectorValuedFunction
            .append(engine.evaluate(F.Subtract(equation.first(), equation.second())));
      } else {
        // assume equation == 0
        vectorValuedFunction.append(equation);
      }
    }

    IExpr result = F.NIL;
    if (vectorFunction.isPresent()) {
      if (!allStartValuesAreReal) {
        return F.NIL;
      }
      // the function gives the list of the residuals itself
    } else {
      // The steps of a system are first damped by a line search on the merit ||f||^2/2. On a
      // badly scaled system that search may only creep towards the root; if it runs out of
      // iterations, Newton's full steps take over from the start value, and the better point wins.
      // The monitor is shown only the steps of the run whose point is reported.
      // {residual, 1.0 if the run stopped at a singular jacobian matrix}
      double[] dampedResidual = new double[2];
      StepMonitor dampedSteps = monitor == null ? null : monitor.recorder();
      result = multivariateNewton(vectorValuedFunction, vectorOfVariables, initialGuess,
          tolerance, maxIterations, dampedSteps, true, dampedResidual, engine);
      StepMonitor shownSteps = dampedSteps;
      if (result.isPresent() && vectorOfVariables.argSize() > 1
          && !(dampedResidual[0] <= tolerance)) {
        double[] fullResidual = new double[2];
        StepMonitor fullSteps = monitor == null ? null : monitor.recorder();
        IExpr full = multivariateNewton(vectorValuedFunction, vectorOfVariables, initialGuess,
            tolerance, maxIterations, fullSteps, false, fullResidual, engine);
        if (full.isPresent() && fullResidual[0] < dampedResidual[0]) {
          result = full;
          dampedResidual[0] = fullResidual[0];
          dampedResidual[1] = fullResidual[1];
          shownSteps = fullSteps;
        }
      }
      if (shownSteps != null) {
        shownSteps.replayTo(monitor);
      }
      if (result.isListOfRules() && dampedResidual[1] != 0.0) {
        // the point of the run which is kept stopped at a singular jacobian matrix
        final IExpr found = result;
        return singularJacobian(vectorOfVariables,
            F.mapRange(1, found.size(), j -> found.getAt(j).second()), engine);
      }
      if (result.isPresent() && !(dampedResidual[0] <= tolerance)) {
        // Failed to converge to the requested accuracy or precision within `1` iterations.
        Errors.printMessage(S.FindRoot, "cvmit", F.list(F.ZZ(maxIterations)), engine);
      }
    }
    if (result.isNIL() && allStartValuesAreReal) {
      // The jacobian matrix could not be determined symbolically, or could not be evaluated to
      // numbers - a function which is only defined for numeric arguments has no derivative to
      // differentiate. Determine the jacobian matrix numerically instead and keep it up to date
      // with Broyden's rank one updates, which costs one function evaluation per step where a
      // fresh finite difference matrix would cost one per entry.
      result = new BroydenSolver(vectorFunction.isPresent() ? vectorFunction : vectorValuedFunction,
          vectorOfVariables, realInitialGuess, initialStepWidths, tolerance, maxIterations,
          monitor, engine).get();
    }
    if (result.isNIL() && vectorFunction.isNIL()) {
      result = complexRootSearch(vectorValuedFunction, vectorOfVariables, initialGuess,
          matrixOfVarValuePairs, tolerance, maxIterations, engine);
    }
    if (result.isNIL()) {
      printNotNumeric(vectorFunction.isPresent() ? vectorFunction : vectorValuedFunction,
          vectorOfVariables, initialGuess, engine);
    }
    if (result.isListOfRules()) {
      for (int i = 1; i < result.size(); i++) {
        double value = result.getAt(i).second().evalfNaN();
        if (!Double.isNaN(value) && (value < lower[i - 1] || value > upper[i - 1])) {
          // the root lies outside of the region the search was confined to
          // The point `1` is at the edge of the search region `2` in coordinate `3` and the
          // computed search direction points outside the region.
          final IExpr found = result;
          IAST point = F.mapRange(1, found.size(), j -> found.getAt(j).second());
          return Errors.printMessage(S.FindRoot, "reged",
              F.list(point, F.list(F.num(lower[i - 1]), F.num(upper[i - 1])), F.ZZ(i)), engine);
        }
      }
    }
    return result;
  }

  /**
   * {@link ComplexRootSearch} for functions without a derivative which can be evaluated.
   *
   * @param startSpecifications <code>{{x, x0}, {y, y0, y1}, ...}</code>, a second start value gives
   *        the width of the first difference quotient
   * @return {@link F#NIL} if a function has no finite value at the start
   */
  private static @AllowNIL IAST complexRootSearch(IAST functions, IAST variables, IAST start,
      IAST startSpecifications, double tolerance, int maxIterations, EvalEngine engine) {
    final int n = variables.argSize();
    Complex[] x = new Complex[n];
    Complex[] widths = new Complex[n];
    for (int i = 0; i < n; i++) {
      x[i] = start.get(i + 1).evalfc();
      IExpr spec = startSpecifications.get(i + 1);
      Complex second = spec.isList3() ? engine.evalN(spec.getAt(3)).evalfc() : x[i];
      widths[i] = second.isNaN() ? Complex.ZERO : second.subtract(x[i]);
    }
    ComplexRootSearch search = new ComplexRootSearch(functions, variables, engine);
    Complex[] root = search.solve(x, widths, maxIterations);
    if (root == null) {
      return F.NIL;
    }
    if (!(search.residual() <= tolerance)) {
      // Failed to converge to the requested accuracy or precision within `1` iterations.
      Errors.printMessage(S.FindRoot, "cvmit", F.list(F.ZZ(maxIterations)), engine);
    }
    return F.mapRange(0, n,
        i -> F.Rule(variables.get(i + 1), ComplexRootSearch.toExpr(root[i])));
  }

  /**
   * Print <code>FindRoot::nlnum</code> if a function has no numeric value at the start.
   *
   * @return <code>false</code> if all functions have a numeric value
   */
  private static boolean printNotNumeric(IAST functions, IAST variables, IAST start,
      EvalEngine engine) {
    IExpr value = engine.evalQuiet(F.N(F.subsList(functions, createSubsMap(variables, start))));
    if (isNumericVector(value, variables.argSize())
        || !value.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity(), true)) {
      return false;
    }
    // The function value `1` is not a list of numbers with dimensions `2` at `3` = `4`.
    Errors.printMessage(S.FindRoot, "nlnum",
        F.List(value, F.list(F.ZZ(variables.argSize())), variables, engine.evalN(start)), engine);
    return true;
  }

  /**
   * Newton's method for finding the root of a differentiable, multivariate, vector-valued function.
   * <p>
   * See:
   * <a href="https://en.wikipedia.org/wiki/Newton%27s_method#k_variables,_k_functions">Wikipedia -
   * Newton's method - k_variables, _k_functions</a>
   * 
   * @param vectorValuedFunction
   * @param vectorOfVariables
   * @param initialGuessVector
   * @param tolerance
   * @param maxIterations maximum iterations
   * @param monitor the monitor of the accepted steps, or <code>null</code>
   * @param engine
   * @return
   */
  private static IExpr multivariateNewton(IAST vectorValuedFunction, IAST vectorOfVariables,
      IAST initialGuessVector, double tolerance, int maxIterations, StepMonitor monitor,
      boolean damped, double[] residualOut, EvalEngine engine) {
    residualOut[0] = 0.0;
    residualOut[1] = 0.0;

    IExpr jacobianMatrix = S.Grad.ofNIL(engine, vectorValuedFunction, vectorOfVariables);
    if (jacobianMatrix.isMatrix(false) == null) {
      return F.NIL;
    }
    final int argSize = vectorOfVariables.argSize();
    IAST xCurr = initialGuessVector.copy();
    // the point with the smallest residual which was seen, and that residual. An iteration which
    // runs out of steps settles on it rather than on wherever it happened to stop.
    IAST bestPoint = F.NIL;
    double bestResidual = Double.MAX_VALUE;
    // the negated function value at xCurr, known from the line search of the last step
    IExpr nextValue = F.NIL;
    // the damped steps in a row whose line search failed
    int stalledSteps = 0;
    for (int k = 0; k < maxIterations; k++) {
      engine.checkTimeLimit();
      Map<IExpr, IExpr> map = createSubsMap(vectorOfVariables, xCurr);
      IExpr fValue = nextValue.isPresent() ? nextValue
          : engine.evalN(F.Negate(F.subsList(vectorValuedFunction, map)));
      IExpr jValue = engine.evalN(F.subsList(jacobianMatrix, map));
      if (!isNumericVector(fValue, argSize) || !isNumericMatrix(jValue, argSize)) {
        // Grad builds the jacobian matrix as Outer(D, ...), so a function which cannot be
        // differentiated still gives a matrix - one of unevaluated Derivative(...) entries. Only
        // evaluating it at a point says whether it can be used, and handing a symbolic matrix to
        // LinearSolve below would produce a symbolic step whose Norm is not a number.
        return F.NIL;
      }
      double residual = normOf(fValue, engine);
      if (residual < bestResidual) {
        bestResidual = residual;
        bestPoint = xCurr;
      }
      IExpr y = engine.evalQuiet(F.LinearSolve(jValue, fValue));
      if (!isNumericVector(y, argSize)) {
        if (residual > tolerance && isSingular(jValue, engine)) {
          // the caller reports the point with FindRoot::jsing if it keeps it
          residualOut[0] = residual;
          residualOut[1] = 1.0;
          return vectorOfVariables.mapThread(xCurr, (a, b) -> F.Rule(a, b));
        }
        break;
      }
      double norm = engine.evalDouble(F.Norm(y));
      if (norm < tolerance) {
        IExpr temp = engine.evaluate(F.Plus(xCurr, y));
        if (!isNumericVector(temp, argSize)) {
          break;
        }
        if (monitor != null) {
          monitor.step(vectorOfVariables, (IAST) temp);
        }
        // convert result vector to list of rules
        return vectorOfVariables.mapThread((IAST) temp, (a, b) -> F.Rule(a, b));
      }
      // Armijo line search for one variable: a full step far from the root may leave the region
      // where the function is well behaved; the step is halved until the residual decreases
      // enough. A system keeps its full steps, the residual of a badly scaled one may grow on the
      // way to the root.
      IAST xNext = F.NIL;
      nextValue = F.NIL;
      double lambda = 1.0;
      boolean numericTrial = false;
      final int halvings = argSize == 1 ? MAX_LINE_SEARCH_HALVINGS : -1;
      if (halvings >= 0) {
        // a step is at most MAX_RELATIVE_STEP_SIZE times the size of the point (at least 1): the
        // halvings alone can't shorten a step of 10^6 from Exp(x)==10^6 at 0 to one whose value
        // doesn't overflow
        double pointNorm = Math.max(normOf(xCurr, engine), 1.0);
        double stepNorm = normOf(y, engine);
        if (Double.isFinite(stepNorm) && stepNorm > MAX_RELATIVE_STEP_SIZE * pointNorm) {
          IExpr capped =
              engine.evaluate(F.Times(F.num(MAX_RELATIVE_STEP_SIZE * pointNorm / stepNorm), y));
          if (isNumericVector(capped, argSize)) {
            y = capped;
          }
        }
      }
      if (halvings < 0) {
        IAST step = systemStep(vectorValuedFunction, vectorOfVariables, xCurr, (IAST) y,
            (IAST) fValue, damped, engine);
        if (step.isNIL()) {
          break;
        }
        if (step.arg2().isPresent() && step.arg2().isList()) {
          nextValue = step.arg2();
          stalledSteps = 0;
        } else if (damped && ++stalledSteps >= MAX_STALLED_STEPS) {
          break;
        }
        xNext = (IAST) step.arg1();
      }
      for (int halving = 0; halving <= halvings; halving++) {
        engine.checkTimeLimit();
        // the full step as it is, the shorter ones by exact powers of 1/2
        IExpr temp = engine.evaluate(
            halving == 0 ? F.Plus(xCurr, y) : F.Plus(xCurr, F.Times(F.QQ(1, 1L << halving), y)));
        if (isNumericVector(temp, argSize)) {
          IExpr value = engine.evalN(F.Negate(
              F.subsList(vectorValuedFunction, createSubsMap(vectorOfVariables, (IAST) temp))));
          numericTrial |= isNumericVector(value, argSize);
          if (isNumericVector(value, argSize)
              && normOf(value, engine) <= (1.0 - 1.0e-4 * lambda) * residual) {
            xNext = (IAST) temp;
            nextValue = value;
            break;
          }
        }
        lambda *= 0.5;
      }
      if (xNext.isNIL() && !numericTrial) {
        // the function has no value along the step: the methods without a derivative may do
        return F.NIL;
      }
      if (xNext.isNIL()) {
        // The line search decreased the step size to within the tolerance but was unable to find a
        // sufficient decrease in the residual.
        Errors.printMessage(S.FindRoot, "lstol", F.CEmptyList, engine);
        return vectorOfVariables.mapThread(bestPoint, (a, b) -> F.Rule(a, b));
      }
      if (monitor != null) {
        monitor.step(vectorOfVariables, xNext);
      }
      xCurr = xNext;
    }
    // The residual of the point the last step reached has not been looked at yet - the loop only
    // sees the residual of a point before stepping away from it - and it is usually the best one.
    // FindRoot(..., MaxIterations->1) would otherwise report the untouched start value.
    Map<IExpr, IExpr> map = createSubsMap(vectorOfVariables, xCurr);
    IExpr fValue = engine.evalN(F.subsList(vectorValuedFunction, map));
    if (isNumericVector(fValue, argSize)) {
      double residual = normOf(fValue, engine);
      if (residual < bestResidual) {
        bestResidual = residual;
        bestPoint = xCurr;
      }
    }
    if (!bestPoint.isPresent()) {
      return F.NIL;
    }
    residualOut[0] = bestResidual;
    return vectorOfVariables.mapThread(bestPoint, (a, b) -> F.Rule(a, b));
  }

  /**
   * One damped Newton step of a system. The Newton step <code>y</code> is first cut back to at most
   * {@link #MAX_RELATIVE_STEP_SIZE} times the norm of the current point (at least 1), so a step from
   * a poor start can't jump far outside the region the start values imply. It is then shortened by
   * a backtracking line search on the merit <code>||f||^2/2</code>: a trial which doesn't decrease
   * the merit enough is replaced by the minimum of the quadratic model of the merit along the step,
   * kept between a tenth and a half of the trial. A trial whose residual isn't a vector of numbers
   * (an overflow far from the root) shrinks by a tenth. When no trial decreases the merit the capped
   * step is taken as it is, since the residual of a badly scaled system may grow on the way to the
   * root.
   *
   * @param vectorValuedFunction the functions whose root is searched
   * @param vectorOfVariables the variables
   * @param xCurr the current point
   * @param y the Newton step at <code>xCurr</code>
   * @param residual the norm of the function values at <code>xCurr</code>
   * @param engine the evaluation engine
   * @return <code>{xNext, negatedValue}</code> where <code>negatedValue</code> is the negated
   *         function value at <code>xNext</code> or <code>Null</code> if it isn't known, or
   *         {@link F#NIL} if no step could be taken
   */
  @AllowNIL
  private static IAST systemStep(IAST vectorValuedFunction, IAST vectorOfVariables, IAST xCurr,
      IAST y, IAST negatedValue, boolean damped, EvalEngine engine) {
    final int argSize = vectorOfVariables.argSize();
    final double residual = normOf(negatedValue, engine);
    double pointNorm = Math.max(normOf(xCurr, engine), 1.0);
    double stepNorm = normOf(y, engine);
    double scale = 1.0;
    if (Double.isFinite(stepNorm) && stepNorm > MAX_RELATIVE_STEP_SIZE * pointNorm) {
      scale = MAX_RELATIVE_STEP_SIZE * pointNorm / stepNorm;
    }
    final double merit0 = 0.5 * residual * residual;
    // the directional derivative of the merit along the scaled Newton step
    final double slope = -2.0 * merit0 * scale;
    if (damped && Double.isFinite(merit0)) {
      double t = 1.0;
      // the previous trial and its merit, for the cubic model
      double tPrevious = Double.NaN;
      double meritPrevious = Double.NaN;
      for (int i = 0; i < MAX_SYSTEM_BACKTRACKS; i++) {
        engine.checkTimeLimit();
        IExpr trial = engine.evaluate(F.Plus(xCurr, F.Times(F.num(t * scale), y)));
        if (!isNumericVector(trial, argSize)) {
          break;
        }
        IExpr value = engine.evalN(F.Negate(
            F.subsList(vectorValuedFunction, createSubsMap(vectorOfVariables, (IAST) trial))));
        double norm = isNumericVector(value, argSize) ? normOf(value, engine) : Double.NaN;
        double merit = 0.5 * norm * norm;
        if (!Double.isFinite(merit)) {
          tPrevious = Double.NaN;
          t *= 0.1;
          continue;
        }
        if (merit <= merit0 + 1.0e-4 * t * slope) {
          return F.list(trial, value);
        }
        double next = Double.isNaN(tPrevious) ? quadraticMinimum(merit0, slope, t, merit)
            : cubicMinimum(merit0, slope, t, merit, tPrevious, meritPrevious);
        tPrevious = t;
        meritPrevious = merit;
        t = Math.min(Math.max(next, 0.1 * t), 0.5 * t);
      }
    }
    IExpr full = engine.evaluate(scale == 1.0 ? F.Plus(xCurr, y)
        : F.Plus(xCurr, F.Times(F.num(scale), y)));
    if (!isNumericVector(full, argSize)) {
      return F.NIL;
    }
    return F.list(full, S.Null);
  }

  /**
   * The minimum of the quadratic with value <code>merit0</code> and slope <code>slope</code> at 0
   * and value <code>merit</code> at <code>t</code>, or <code>t/2</code> if it has none.
   */
  private static double quadraticMinimum(double merit0, double slope, double t, double merit) {
    double denominator = 2.0 * (merit - merit0 - slope * t);
    return denominator > 0.0 ? -slope * t * t / denominator : 0.5 * t;
  }

  /**
   * The minimum of the cubic with value <code>merit0</code> and slope <code>slope</code> at 0 and
   * the values <code>merit</code> at <code>t</code> and <code>meritPrevious</code> at
   * <code>tPrevious</code>, or <code>t/2</code> if it has none.
   */
  private static double cubicMinimum(double merit0, double slope, double t, double merit,
      double tPrevious, double meritPrevious) {
    double r1 = (merit - merit0 - slope * t) / (t * t);
    double r2 = (meritPrevious - merit0 - slope * tPrevious) / (tPrevious * tPrevious);
    double a = (r1 - r2) / (t - tPrevious);
    double b = (-tPrevious * r1 + t * r2) / (t - tPrevious);
    double next;
    if (a == 0.0) {
      next = b == 0.0 ? 0.5 * t : -slope / (2.0 * b);
    } else {
      double discriminant = b * b - 3.0 * a * slope;
      if (discriminant < 0.0) {
        next = 0.5 * t;
      } else if (b <= 0.0) {
        next = (-b + Math.sqrt(discriminant)) / (3.0 * a);
      } else {
        next = -slope / (b + Math.sqrt(discriminant));
      }
    }
    return Double.isFinite(next) ? next : 0.5 * t;
  }

  /**
   * The euclidean norm of a vector of numbers.
   *
   * @param vector a vector of numbers
   * @param engine the evaluation engine
   * @return the norm, or {@link Double#NaN} if it is not a real number
   */
  private static double normOf(IExpr vector, EvalEngine engine) {
    return engine.evalN(F.Norm(vector)).evalfNaN();
  }

  /**
   * Test if <code>expr</code> is a list of <code>size</code> numbers.
   *
   * @param expr the expression to test
   * @param size the expected number of elements
   */
  private static boolean isNumericVector(IExpr expr, int size) {
    return expr.isList() && expr.argSize() == size && ((IAST) expr).forAll(x -> x.isNumber());
  }

  /**
   * Test if <code>expr</code> is a <code>size</code> x <code>size</code> matrix of numbers.
   *
   * @param expr the expression to test
   * @param size the expected number of rows and columns
   */
  private static boolean isNumericMatrix(IExpr expr, int size) {
    return expr.isList() && expr.argSize() == size
        && ((IAST) expr).forAll(row -> isNumericVector(row, size));
  }

  /**
   * Damped Broyden's method for the root of a multivariate, vector-valued function whose jacobian
   * matrix cannot be determined symbolically - because a function is only defined for numeric
   * arguments, for instance, or because it wraps a numerical solver like <code>NDSolve</code>.
   *
   * <p>
   * The jacobian matrix is built by finite differences once and then kept up to date with rank one
   * updates from the step which was just taken, so that each further iteration costs only the
   * evaluations the residual itself needs rather than the two per entry a fresh finite difference
   * matrix would. A step is only taken when it makes the residual smaller, and is halved until it
   * does; when no step does, the estimate of the jacobian matrix has drifted too far from the
   * derivative and is seeded again from the current point.
   *
   * <p>
   * Real start values only. The finite differences and the residual comparison are real arithmetic,
   * and a complex problem stays with the symbolic jacobian matrix of
   * {@link #multivariateNewton(IAST, IAST, IAST, double, int, StepMonitor, boolean, double[], EvalEngine)}.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/Broyden%27s_method">Wikipedia - Broyden's
   * method</a>
   */
  private static class BroydenSolver implements Supplier<IExpr> {
    final IAST vectorValuedFunction;
    final IAST vectorOfVariables;
    final double[] initialGuess;
    final double[] initialStepWidths;
    final double tolerance;
    final int maxIterations;
    /** the monitor of the accepted steps, or <code>null</code> */
    final StepMonitor monitor;
    final EvalEngine engine;
    final int argSize;

    BroydenSolver(IAST vectorValuedFunction, IAST vectorOfVariables, double[] initialGuess,
        double[] initialStepWidths, double tolerance, int maxIterations, StepMonitor monitor,
        EvalEngine engine) {
      this.vectorValuedFunction = vectorValuedFunction;
      this.vectorOfVariables = vectorOfVariables;
      this.initialGuess = initialGuess;
      this.initialStepWidths = initialStepWidths;
      this.tolerance = tolerance;
      this.maxIterations = maxIterations;
      this.monitor = monitor;
      this.engine = engine;
      this.argSize = vectorOfVariables.argSize();
    }

    @Override
    public IExpr get() {
      double[] result = solve();
      if (result == null) {
        return F.NIL;
      }
      return F.mapRange(0, argSize, i -> F.Rule(vectorOfVariables.get(i + 1), F.num(result[i])));
    }

    /**
     * Iterate to the root.
     *
     * @return the point with the smallest residual which was reached, or <code>null</code> if the
     *         equations are not real valued at the start value
     */
    public double[] solve() {
      double[] x = initialGuess.clone();
      double[] f = evalVector(x);
      if (f == null) {
        // the equations are not real valued at the start value, so there is nothing to iterate on
        return null;
      }
      double[] bestPoint = x.clone();
      double bestResidual = maxAbs(f);
      double[][] jacobian = finiteDifferenceJacobian(x, f, initialStepWidths);
      boolean jacobianWasReseeded = false;
      int iteration = 0;
      for (; iteration < maxIterations && bestResidual > 0.0; iteration++) {
        double[] step = solveStep(jacobian, f);
        double[] xNext = null;
        double[] fNext = null;
        if (step != null) {
          double residual = maxAbs(f);
          // How far the full step moves the point, relative to where the point is. Halving a step
          // which is already this small cannot change the point at all, so the backtracking below
          // stops there rather than spending its whole budget on trials which all evaluate at the
          // same place - which is what an iteration does once it has converged, and which costs
          // real time when one evaluation of the equations runs a numerical solver of its own.
          double stepScale = 0.0;
          for (int i = 0; i < argSize; i++) {
            stepScale = Math.max(stepScale, Math.abs(step[i]) / Math.max(1.0, Math.abs(x[i])));
          }
          double shrink = 1.0;
          for (int backtrack = 0; backtrack < MAX_BACKTRACK_STEPS; backtrack++) {
            if (stepScale * shrink < Config.DOUBLE_EPSILON) {
              break;
            }
            double[] xTrial = new double[argSize];
            for (int i = 0; i < argSize; i++) {
              xTrial[i] = x[i] + step[i] * shrink;
            }
            // A residual which wraps a numerical solver can fail outright at a wild trial point
            // rather than only come back as a number which is not finite. Both are the same thing
            // here - the trial is rejected and the step halved - and neither gives up the search.
            double[] fTrial = evalVector(xTrial);
            // strictly smaller: a trial which is unchanged to the last bit is not progress, and
            // accepting it would keep the iteration going in place until it runs out of steps
            if (fTrial != null && maxAbs(fTrial) < residual) {
              xNext = xTrial;
              fNext = fTrial;
              step = scale(step, shrink);
              break;
            }
            if (stepScale < NOISE_FLOOR_STEP) {
              // a full step this small which does not lower the residual is at the noise floor of
              // the equations (an inner numerical solver rounds to its goal): halving it cannot get
              // closer, only a fresh jacobian matrix below can
              break;
            }
            shrink *= 0.5;
          }
        }
        if (xNext == null) {
          if (jacobianWasReseeded) {
            // the jacobian matrix was already built afresh at this point and still no step
            // improves on it, so this is as close as the iteration gets
            break;
          }
          jacobian = finiteDifferenceJacobian(x, f, null);
          jacobianWasReseeded = true;
          continue;
        }
        jacobianWasReseeded = false;
        broydenUpdate(jacobian, step, f, fNext);
        x = xNext;
        f = fNext;
        if (monitor != null) {
          monitor.step(vectorOfVariables, x);
        }
        double residual = maxAbs(f);
        if (residual < bestResidual) {
          bestResidual = residual;
          bestPoint = x.clone();
        }
      }
      if (iteration >= maxIterations && bestResidual > tolerance) {
        // Failed to converge to the requested accuracy or precision within `1` iterations.
        Errors.printMessage(S.FindRoot, "cvmit", F.list(F.ZZ(maxIterations)), engine);
      }
      return bestPoint;
    }

    /**
     * Evaluate the vector valued function at <code>point</code>.
     *
     * @param point the values of the variables
     * @return the value of each equation, or <code>null</code> if one of them is not a finite real
     *         number there
     */
    private double[] evalVector(double[] point) {
      StepMonitor evaluationMonitor = EVALUATION_MONITOR.get();
      if (evaluationMonitor != null) {
        evaluationMonitor.step(vectorOfVariables, point);
      }
      IAST values = F.mapRange(0, argSize, i -> F.num(point[i]));
      Map<IExpr, IExpr> map = createSubsMap(vectorOfVariables, values);
      IExpr values0;
      try {
        values0 = engine.evalQuiet(F.subsList(vectorValuedFunction, map));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return null;
      }
      if (!values0.isList() || values0.argSize() != argSize) {
        return null;
      }
      double[] result = new double[argSize];
      for (int i = 0; i < argSize; i++) {
        IExpr value = ((IAST) values0).get(i + 1);
        // a residual which is a list of one value, as g(s_?NumericQ) := {2*s} gives, is that value
        result[i] = value.isList1() ? value.first().evalfNaN() : value.evalfNaN();
        if (!Double.isFinite(result[i])) {
          return null;
        }
      }
      return result;
    }

    /**
     * Build the jacobian matrix at <code>point</code> by forward differences.
     *
     * @param point the values of the variables
     * @param fPoint the value of the equations at <code>point</code>
     * @param stepWidths the width of the difference for each variable, where a width of
     *        <code>0.0</code> and a <code>null</code> array both ask for one determined from the
     *        point itself
     * @return the jacobian matrix
     */
    private double[][] finiteDifferenceJacobian(double[] point, double[] fPoint,
        double[] stepWidths) {
      double[][] jacobian = new double[argSize][argSize];
      for (int j = 0; j < argSize; j++) {
        double width = (stepWidths == null || stepWidths[j] <= 0.0) //
            ? 1.0e-7 * Math.max(1.0, Math.abs(point[j])) //
            : stepWidths[j];
        double[] shifted = point.clone();
        shifted[j] += width;
        double[] fShifted = evalVector(shifted);
        if (fShifted == null) {
          // step to the other side instead, in case the function is undefined beyond this one
          shifted[j] = point[j] - width;
          fShifted = evalVector(shifted);
          width = -width;
        }
        for (int i = 0; i < argSize; i++) {
          jacobian[i][j] = fShifted == null ? 0.0 : (fShifted[i] - fPoint[i]) / width;
        }
      }
      return jacobian;
    }

    /**
     * Broyden's rank one update <code>J += (df - J.dx) dx^T / (dx.dx)</code>, which is the change
     * of the jacobian matrix which makes it reproduce the step which was just taken.
     *
     * @param jacobian the jacobian matrix, updated in place
     * @param step the step which was taken
     * @param f the value of the equations before the step
     * @param fNext the value of the equations after the step
     */
    private void broydenUpdate(double[][] jacobian, double[] step, double[] f, double[] fNext) {
      double stepSquared = 0.0;
      for (int i = 0; i < argSize; i++) {
        stepSquared += step[i] * step[i];
      }
      if (stepSquared <= 1e-300) {
        return;
      }
      for (int i = 0; i < argSize; i++) {
        double jacobianTimesStep = 0.0;
        for (int k = 0; k < argSize; k++) {
          jacobianTimesStep += jacobian[i][k] * step[k];
        }
        double coefficient = (fNext[i] - f[i] - jacobianTimesStep) / stepSquared;
        for (int k = 0; k < argSize; k++) {
          jacobian[i][k] += coefficient * step[k];
        }
      }
    }

    /**
     * Solve <code>jacobian . step == -f</code> for the Newton step.
     *
     * @param jacobian the current estimate of the jacobian matrix
     * @param f the value of the equations at the current point
     * @return the step, or <code>null</code> if the matrix is singular. The solve is quiet because
     *         a singular estimate is answered by building the matrix again rather than by a
     *         message.
     */
    private double[] solveStep(double[][] jacobian, double[] f) {
      IAST matrix = F.matrix((i, j) -> F.num(jacobian[i][j]), argSize, argSize);
      IAST vector = F.vector(i -> F.num(-f[i]), argSize);
      IExpr solution = engine.evalQuiet(F.LinearSolve(matrix, vector));
      if (!isNumericVector(solution, argSize)) {
        return null;
      }
      double[] step = new double[argSize];
      for (int i = 0; i < argSize; i++) {
        step[i] = ((IAST) solution).get(i + 1).evalfNaN();
        if (!Double.isFinite(step[i])) {
          return null;
        }
      }
      return step;
    }

    /** Multiply every element of <code>vector</code> by <code>factor</code>. */
    private static double[] scale(double[] vector, double factor) {
      double[] result = new double[vector.length];
      for (int i = 0; i < vector.length; i++) {
        result[i] = vector[i] * factor;
      }
      return result;
    }

    /** The largest absolute value in <code>vector</code>, which is the residual of a point. */
    private static double maxAbs(double[] vector) {
      double result = 0.0;
      for (double value : vector) {
        result = Math.max(result, Math.abs(value));
      }
      return result;
    }
  }

  /**
   * Convert the accuracyGoal in to a <code>double</code> tolerance value.
   * 
   * @param accuracyGoal
   * @return <code>1e- accuracyGoal </code>
   */
  private static double accuracy(int accuracyGoal) {
    if (accuracyGoal > 0) {
      switch (accuracyGoal) {
        case 1:
          return 1e-1;
        case 2:
          return 1e-2;
        case 3:
          return 1e-4;
        case 4:
          return 1e-4;
        case 5:
          return 1e-5;
        case 6:
          return 1e-6;
        case 7:
          return 1e-7;
        case 8:
          return 1e-8;
        case 9:
          return 1e-9;
        case 10:
          return 1e-10;
        case 11:
          return 1e-11;
        case 12:
          return 1e-12;
        case 13:
          return 1e-13;
        case 14:
          return 1e-14;
        case 15:
          return 1e-15;
        case 16:
          return 1e-16;
        default:
          break;
      }
    }
    // default
    return 1e-6;
  }

  /**
   * Create the substitution map.
   * 
   * @param variables
   * @param xCurr
   * @return
   */
  private static Map<IExpr, IExpr> createSubsMap(IAST variables, IAST xCurr) {
    ImmutableMap.Builder<IExpr, IExpr> builder = ImmutableMap.builder();
    for (int i = 1; i < variables.size(); i++) {
      builder.put(variables.get(i), xCurr.get(i));
    }
    return builder.build();
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
  }

  /**
   * The variables of the search specifications are local: <code>x = 0.3; FindRoot(x^2 - 2, {x,
   * 1})</code> searches for the root in <code>x</code> and not in the value of <code>x</code>.
   */
  @Override
  public boolean localIterators() {
    return true;
  }

  /**
   * The variables of <code>{x, x0, ...}</code> and of <code>{{x, x0, ...}, {y, y0, ...}}</code>.
   */
  @Override
  protected IAST localVariables(IAST held) {
    return startVariables(held);
  }

  /**
   * The variables of the start specifications <code>{x, x0, ...}</code> and
   * <code>{{x, x0, ...}, {y, y0, ...}}</code> behind the first argument of <code>held</code>. A
   * symbol given alone isn't local: <code>y = 3; FindMinimum(f, y)</code> gets the specification
   * <code>3</code>, which has no variable, and stays unevaluated with a message.
   */
  static IAST startVariables(IAST held) {
    IASTAppendable variables = F.ListAlloc();
    for (int i = 2; i < held.size(); i++) {
      IExpr arg = held.get(i);
      if (!arg.isList() || arg.argSize() == 0) {
        break;
      }
      if (arg.first().isList()) {
        for (IExpr spec : (IAST) arg) {
          if (spec.isList() && spec.argSize() > 0) {
            appendLocalVariable(spec.first(), variables);
          }
        }
      } else {
        appendLocalVariable(arg.first(), variables);
      }
    }
    return variables;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {//
            S.MaxIterations, S.Method, S.AccuracyGoal, S.WorkingPrecision, S.StepMonitor,
            S.EvaluationMonitor, S.PrecisionGoal, S.Evaluated}, //
        new IExpr[] {//
            F.C100, S.Automatic, S.Automatic, S.MachinePrecision, S.None, S.None,
            S.Automatic, S.True});
  }
}
