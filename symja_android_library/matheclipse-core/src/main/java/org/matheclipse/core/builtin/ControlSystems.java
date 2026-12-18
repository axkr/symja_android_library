package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.InterpolatingFunctionExpr;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Linear control systems: {@link S#TransferFunctionModel}, its poles, zeros and responses, the
 * conversions between continuous and sampled models and the frequency-response plots.
 *
 * <p>
 * A model is kept in the normal form <code>TransferFunctionModel({nums, den}, s, options...)</code>:
 * <code>nums</code> is the matrix of numerators (one row per output, one column per input) and
 * <code>den</code> either the denominator all elements share or a matrix of denominators. A time
 * delay <code>E^(-tau*s)</code> stays a factor of its numerator. Nothing is cancelled.
 */
public class ControlSystems {
  private static final int BILINEAR = 0;
  private static final int FORWARD = 1;
  private static final int BACKWARD = 2;

  private static final int BODE = 0;
  private static final int NYQUIST = 1;
  private static final int NICHOLS = 2;

  /** Output samples of a simulated response. */
  private static final int OUTPUT_INTERVALS = 1000;

  /** Frequencies sampled by a frequency-response plot. */
  private static final int FREQUENCY_POINTS = 400;

  private static class Initializer {
    private static void init() {
      S.TransferFunctionModel.setEvaluator(new TransferFunctionModel());
      S.StateSpaceModel.setEvaluator(new StateSpaceModel());
      S.SystemsModelDelay.setEvaluator(new SystemsModelDelay());
      S.ControllabilityMatrix.setEvaluator(new StructureMatrix(true));
      S.ObservabilityMatrix.setEvaluator(new StructureMatrix(false));
      S.TransferFunctionPoles.setEvaluator(new TransferFunctionRoots(true));
      S.TransferFunctionZeros.setEvaluator(new TransferFunctionRoots(false));
      S.OutputResponse.setEvaluator(new OutputResponse());
      S.ToDiscreteTimeModel.setEvaluator(new ConvertModel(true));
      S.ToContinuousTimeModel.setEvaluator(new ConvertModel(false));
      S.BodePlot.setEvaluator(new FrequencyResponsePlot(BODE));
      S.NyquistPlot.setEvaluator(new FrequencyResponsePlot(NYQUIST));
      S.NicholsPlot.setEvaluator(new FrequencyResponsePlot(NICHOLS));
      S.RootLocusPlot.setEvaluator(new RootLocusPlot());
      S.ButterworthFilterModel.setEvaluator(new FilterDesign.ButterworthFilterModel());
      S.RecurrenceFilter.setEvaluator(new FilterDesign.RecurrenceFilter());
      S.SystemsModelSeriesConnect.setEvaluator(new Connect(SERIES));
      S.SystemsModelParallelConnect.setEvaluator(new Connect(PARALLEL));
      S.SystemsModelFeedbackConnect.setEvaluator(new Connect(FEEDBACK));
      S.SystemsModelSimplify.setEvaluator(new SystemsModelSimplify());
    }
  }

  /** A transfer-function matrix: numerator, denominator and delay of every element. */
  private static final class Model {
    final IExpr[][] num;
    final IExpr[][] den;
    /** The delay <code>tau</code> of an element <code>E^(-tau*s)*num/den</code>. */
    final IExpr[][] delay;
    /** Whether the delay of an element is written as <code>SystemsModelDelay(tau)</code>. */
    final boolean[][] delayMarked;
    final IExpr var;
    /** The model expression; its arguments from the third on are the options. */
    final IAST template;

    Model(int rows, int cols, IExpr var, IAST template) {
      num = new IExpr[rows][cols];
      den = new IExpr[rows][cols];
      delay = new IExpr[rows][cols];
      delayMarked = new boolean[rows][cols];
      this.var = var;
      this.template = template;
    }

    int rows() {
      return num.length;
    }

    int cols() {
      return num[0].length;
    }

    /** The model in normal form, or <code>null</code> if <code>expr</code> isn't one. */
    static Model of(IExpr expr, EvalEngine engine) {
      if (!expr.isAST(S.TransferFunctionModel) || expr.argSize() < 2
          || !isNormalForm(expr.first())) {
        return null;
      }
      IAST nums = (IAST) expr.first().first();
      IExpr dens = expr.first().second();
      int cols = nums.first().argSize();
      Model model = new Model(nums.argSize(), cols, expr.second(), (IAST) expr);
      for (int i = 0; i < model.rows(); i++) {
        for (int j = 0; j < cols; j++) {
          IExpr[] split = splitDelay(nums.getAST(i + 1).get(j + 1), model.var, engine);
          model.num[i][j] = split[1];
          model.delay[i][j] = engine.evaluate(F.Negate(split[0]));
          model.delayMarked[i][j] = split[2].isTrue();
          model.den[i][j] = dens.isList() ? ((IAST) dens).getAST(i + 1).get(j + 1) : dens;
        }
      }
      return model;
    }

    boolean hasDelay() {
      for (IExpr[] row : delay) {
        for (IExpr tau : row) {
          if (!tau.isZero()) {
            return true;
          }
        }
      }
      return false;
    }

    /** The value of the <code>SamplingPeriod</code> option, <code>None</code> if not given. */
    IExpr samplingPeriod() {
      for (int i = 3; i < template.size(); i++) {
        IExpr option = template.get(i);
        if (option.isRuleAST() && option.first().equals(S.SamplingPeriod)) {
          return option.second();
        }
      }
      return S.None;
    }

    /**
     * The transfer-function matrix at <code>x</code>; the delay of an element is the factor
     * <code>SystemsModelDelay(tau)</code>.
     */
    IExpr valueAt(IExpr x, EvalEngine engine) {
      IASTAppendable rows = F.ListAlloc(rows());
      for (int i = 0; i < rows(); i++) {
        IASTAppendable row = F.ListAlloc(cols());
        for (int j = 0; j < cols(); j++) {
          IExpr value = F.Divide(F.subst(num[i][j], var, x), F.subst(den[i][j], var, x));
          if (!delay[i][j].isZero()) {
            value = F.Times(value, F.unaryAST1(S.SystemsModelDelay, delay[i][j]));
          }
          row.append(engine.evaluate(value));
        }
        rows.append(row);
      }
      return rows;
    }

    /** The normal form, with the variable and options of <code>template</code>. */
    IExpr toExpr(EvalEngine engine) {
      IASTAppendable nums = F.ListAlloc(rows());
      IASTAppendable dens = F.ListAlloc(rows());
      boolean shared = true;
      for (int i = 0; i < rows(); i++) {
        IASTAppendable numRow = F.ListAlloc(cols());
        IASTAppendable denRow = F.ListAlloc(cols());
        for (int j = 0; j < cols(); j++) {
          IExpr delayFactor = delayMarked[i][j] ? F.unaryAST1(S.SystemsModelDelay, delay[i][j])
              : F.Exp(F.Times(F.CN1, delay[i][j], var));
          numRow.append(engine.evaluate(F.Times(num[i][j], delayFactor)));
          denRow.append(den[i][j]);
          shared &= den[i][j].equals(den[0][0]);
        }
        nums.append(numRow);
        dens.append(denRow);
      }
      IASTMutable result = template.setAtCopy(1, F.list(nums, shared ? den[0][0] : dens));
      result.set(2, var);
      return result;
    }
  }

  /**
   * Numerator, denominator and variable of a model with one input and one output and no delay.
   *
   * @return <code>null</code> if <code>expr</code> isn't such a model
   */
  static IExpr[] singleElement(IExpr expr, EvalEngine engine) {
    Model model = Model.of(expr, engine);
    if (model == null || model.rows() != 1 || model.cols() != 1 || model.hasDelay()) {
      return null;
    }
    return new IExpr[] {model.num[0][0], model.den[0][0], model.var};
  }

  /**
   * <code>{nums, den}</code> with a matrix <code>nums</code> and a denominator which is a single
   * expression or a matrix of the same shape.
   */
  private static boolean isNormalForm(IExpr expr) {
    if (!expr.isList2() || !expr.first().isList()) {
      return false;
    }
    int[] dims = expr.first().isMatrix(false);
    if (dims == null || expr.first().first().first().isList()) {
      return false;
    }
    IExpr den = expr.second();
    if (!den.isList()) {
      return true;
    }
    int[] denDims = den.isMatrix(false);
    return denDims != null && denDims[0] == dims[0] && denDims[1] == dims[1];
  }

  /**
   * Split the factors <code>E^(c*s)</code> and <code>SystemsModelDelay(-c)</code> off
   * <code>expr</code>.
   *
   * @return <code>{c, rest, marked}</code>, the sum of the exponent coefficients, the other factors
   *         and <code>True</code> if a <code>SystemsModelDelay</code> was among them
   */
  private static IExpr[] splitDelay(IExpr expr, IExpr s, EvalEngine engine) {
    IExpr c = F.C0;
    boolean marked = false;
    IASTAppendable rest = F.TimesAlloc(4);
    for (IExpr factor : expr.isTimes() ? (IAST) expr : F.list(expr)) {
      if (factor.isAST(S.SystemsModelDelay, 2)) {
        c = engine.evaluate(F.Subtract(c, factor.first()));
        marked = true;
        continue;
      }
      IExpr coefficient = factor.isPower() && factor.base().equals(S.E)
          ? engine.evaluate(F.D(factor.exponent(), s))
          : F.C0;
      if (!coefficient.isZero() && coefficient.isFree(s) && engine
          .evaluate(F.Expand(F.Subtract(factor.exponent(), F.Times(coefficient, s)))).isZero()) {
        c = engine.evaluate(F.Plus(c, coefficient));
      } else {
        rest.append(factor);
      }
    }
    return new IExpr[] {c, rest.oneIdentity1(), F.booleSymbol(marked)};
  }

  /**
   * Numerator, denominator and delay of one element given as an expression. A ratio of polynomials
   * keeps its own numerator and denominator; anything else is combined with
   * <code>Together</code>.
   *
   * @return <code>null</code> if the element isn't a rational function times a delay
   */
  private static IExpr[] elementParts(IExpr element, IExpr s, EvalEngine engine) {
    IExpr[] num = splitDelay(engine.evaluate(F.Numerator(element)), s, engine);
    IExpr[] den = splitDelay(engine.evaluate(F.Denominator(element)), s, engine);
    IExpr n = num[1];
    IExpr d = den[1];
    if (!n.isPolynomial(s) || !d.isPolynomial(s)) {
      IExpr together = engine.evaluate(F.Together(F.Divide(n, d)));
      n = engine.evaluate(F.Numerator(together));
      d = engine.evaluate(F.Denominator(together));
      if (!n.isPolynomial(s) || !d.isPolynomial(s)) {
        return null;
      }
    }
    IExpr tau = engine.evaluate(F.Subtract(den[0], num[0]));
    if (tau.isInexactNumber()) {
      // an inexact delay is written exactly; the rest of the element becomes inexact
      IExpr exact = engine.evaluate(F.Rationalize(tau));
      tau = exact.isInexactNumber() ? engine.evaluate(F.Rationalize(tau, F.C0)) : exact;
      n = engine.evalN(n);
    }
    return new IExpr[] {n, d, tau, num[2]};
  }

  /** A model from an expression or a matrix of expressions in <code>s</code>. */
  private static Model modelOf(IExpr expr, IExpr s, IAST template, EvalEngine engine) {
    IAST matrix = expr.isMatrix(false) != null ? (IAST) expr : F.list(F.list(expr));
    Model model = new Model(matrix.argSize(), matrix.first().argSize(), s, template);
    for (int i = 0; i < model.rows(); i++) {
      for (int j = 0; j < model.cols(); j++) {
        IExpr[] parts = elementParts(matrix.getAST(i + 1).get(j + 1), s, engine);
        if (parts == null) {
          return null;
        }
        model.num[i][j] = parts[0];
        model.den[i][j] = parts[1];
        model.delay[i][j] = parts[2];
        model.delayMarked[i][j] = parts[3].isTrue();
      }
    }
    return model;
  }

  /**
   * <code>TransferFunctionModel(expr, s)</code>, <code>TransferFunctionModel({{...}}, s)</code> and
   * the normal form itself, with options such as <code>SamplingPeriod-&gt;T</code>;
   * <code>TransferFunctionModel(ssm)</code> and <code>TransferFunctionModel(ssm, s)</code> - the
   * transfer function of a state-space model; <code>model(x)</code> - the transfer-function matrix
   * at <code>x</code>, a delay written as <code>SystemsModelDelay(tau)</code>.
   */
  private static final class TransferFunctionModel extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.head().isAST(S.TransferFunctionModel)) {
        Model model = Model.of(ast.head(), engine);
        return model == null || !ast.isAST1() ? F.NIL : model.valueAt(ast.arg1(), engine);
      }
      StateSpace ss = StateSpace.of(ast.arg1());
      if (ss != null) {
        IExpr var = ast.argSize() >= 2 && !ast.arg2().isRuleAST() ? ast.arg2()
            : isDiscrete((IAST) ast.arg1()) ? S.z : S.s;
        return var.isVariable() ? transferFunction((IAST) ast.arg1(), ss, var, engine) : F.NIL;
      }
      if (ast.argSize() < 2 || !ast.arg2().isVariable() || isNormalForm(ast.arg1())) {
        return F.NIL;
      }
      Model model = modelOf(ast.arg1(), ast.arg2(), ast, engine);
      return model == null ? F.NIL : model.toExpr(engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ast.head().isAST() ? null : ARGS_1_INFINITY;
    }
  }

  // ------------------------------------------------------------ state-space models

  /**
   * A state-space model <code>e.x' = a.x + b.u</code>, <code>y = c.x + d.u</code> with
   * <code>n</code> states, <code>m</code> inputs and <code>p</code> outputs. The normal form
   * <code>StateSpaceModel({a, b, c, d, e}, options...)</code> may leave out <code>e</code> (the
   * identity), <code>d</code> (zero) and <code>c</code> (the identity); a model without states is
   * <code>StateSpaceModel({{}, {}, {}, d})</code>.
   */
  private static final class StateSpace {
    final IAST a;
    final IAST b;
    final IAST c;
    final IAST d;
    /** The descriptor matrix, <code>null</code> for the identity. */
    final IAST e;
    final int n;

    private StateSpace(IAST a, IAST b, IAST c, IAST d, IAST e, int n) {
      this.a = a;
      this.b = b;
      this.c = c;
      this.d = d;
      this.e = e;
      this.n = n;
    }

    /** The model, or <code>null</code> if <code>expr</code> is no state-space model. */
    static StateSpace of(IExpr expr) {
      if (!expr.isAST(S.StateSpaceModel) || expr.argSize() < 1 || !expr.first().isList()) {
        return null;
      }
      IAST list = (IAST) expr.first();
      int count = list.argSize();
      if (count < 2 || count > 5) {
        return null;
      }
      if (count == 4 && list.arg1().isEmptyList() && list.arg2().isEmptyList()
          && list.arg3().isEmptyList()) {
        return list.arg4().isMatrix(false) == null ? null
            : new StateSpace(F.CEmptyList, F.CEmptyList, F.CEmptyList, (IAST) list.arg4(), null,
                0);
      }
      int[] da = list.arg1().isMatrix(false);
      int[] db = list.arg2().isMatrix(false);
      if (da == null || db == null || da[0] != da[1] || db[0] != da[0]) {
        return null;
      }
      int n = da[0];
      int m = db[1];
      IExpr c = count >= 3 ? list.arg3() : identity(n);
      int[] dc = c.isMatrix(false);
      if (dc == null || dc[1] != n) {
        return null;
      }
      int p = dc[0];
      IExpr d = count >= 4 ? list.arg4() : matrix(zeros(p, m), m);
      int[] dd = d.isMatrix(false);
      if (dd == null || dd[0] != p || dd[1] != m) {
        return null;
      }
      IAST e = null;
      if (count == 5) {
        int[] de = list.get(5).isMatrix(false);
        if (de == null || de[0] != n || de[1] != n) {
          return null;
        }
        e = (IAST) list.get(5);
      }
      return new StateSpace((IAST) list.arg1(), (IAST) list.arg2(), (IAST) c, (IAST) d, e, n);
    }

    /** <code>x*e - a</code>. */
    IExpr pencil(IExpr x) {
      return F.Subtract(F.Times(x, e == null ? identity(n) : e), a);
    }
  }

  /** Whether a model has a <code>SamplingPeriod</code> other than <code>None</code>. */
  private static boolean isDiscrete(IAST model) {
    for (int i = 2; i < model.size(); i++) {
      IExpr option = model.get(i);
      if (option.isRuleAST() && option.first().equals(S.SamplingPeriod)
          && !option.second().equals(S.None)) {
        return true;
      }
    }
    return false;
  }

  /** A <code>rows x cols</code> matrix of zeros. */
  private static IExpr[][] zeros(int rows, int cols) {
    IExpr[][] result = new IExpr[rows][cols];
    for (IExpr[] row : result) {
      java.util.Arrays.fill(row, F.C0);
    }
    return result;
  }

  private static IAST matrix(IExpr[][] entries, int cols) {
    IASTAppendable result = F.ListAlloc(entries.length);
    for (IExpr[] row : entries) {
      IASTAppendable list = F.ListAlloc(cols);
      for (IExpr x : row) {
        list.append(x);
      }
      result.append(list);
    }
    return result;
  }

  /** The <code>n x n</code> identity matrix. */
  private static IAST identity(int n) {
    IExpr[][] entries = zeros(n, n);
    for (int i = 0; i < n; i++) {
      entries[i][i] = F.C1;
    }
    return matrix(entries, n);
  }

  /** <code>c . Inverse(x*e - a) . b + d</code>, each element brought together. */
  private static @AllowNIL IExpr transferMatrix(StateSpace ss, IExpr x, EvalEngine engine) {
    if (ss.n == 0) {
      return ss.d;
    }
    IExpr resolvent = engine.evaluate(F.Inverse(ss.pencil(x)));
    if (!resolvent.isList()) {
      return F.NIL;
    }
    IExpr g = engine.evaluate(F.Plus(F.Dot(ss.c, resolvent, ss.b), ss.d));
    if (g.isMatrix(false) == null) {
      return F.NIL;
    }
    return ((IAST) g).map(row -> ((IAST) row).map(e -> engine.evaluate(F.Together(e))));
  }

  /**
   * The transfer-function model of a state-space model, with its options: the numerators
   * <code>c . Adjugate(s*e - a) . b + d*Det(s*e - a)</code> over the characteristic polynomial
   * <code>Det(s*e - a)</code>, no common factor cancelled.
   */
  private static @AllowNIL IExpr transferFunction(IAST ssm, StateSpace ss, IExpr var,
      EvalEngine engine) {
    IExpr g = transferMatrix(ss, var, engine);
    if (g.isNIL()) {
      return F.NIL;
    }
    IExpr det = ss.n == 0 ? F.C1 : engine.evaluate(F.Expand(F.Det(ss.pencil(var))));
    IASTAppendable template = F.ast(S.TransferFunctionModel);
    template.append(F.CEmptyList);
    template.append(var);
    template.appendArgs(2, ssm.size(), i -> ssm.get(i));
    IAST nums = ((IAST) g).map(row -> ((IAST) row)
        .map(e -> engine.evaluate(F.Expand(F.Cancel(F.Together(F.Times(e, det)))))));
    if (nums.forAll(row -> ((IAST) row).forAll(e -> e.isPolynomial(var)))) {
      return template.setAtCopy(1, F.list(nums, det));
    }
    Model model = modelOf(g, var, template, engine);
    return model == null ? F.NIL : model.toExpr(engine);
  }

  /** The ascending coefficients of a polynomial in <code>s</code>, or <code>null</code>. */
  private static IAST coefficientList(IExpr p, IExpr s, EvalEngine engine) {
    IExpr list = engine.evaluate(F.CoefficientList(p, s));
    return list.isList() ? (IAST) list : null;
  }

  private static IExpr coefficient(IAST coefficients, int k) {
    return k < coefficients.argSize() ? coefficients.get(k + 1) : F.C0;
  }

  /**
   * The realization of a transfer-function model. For every input <code>j</code> the column is
   * written over the monic least common denominator <code>a_j</code> of its elements as
   * <code>q_ij + r_ij/a_j</code>; the strictly proper parts <code>r_ij/a_j</code> share a
   * controllable companion block. A column whose polynomial parts <code>q_ij</code> have degree
   * <code>k &gt;= 1</code> gets a nilpotent descriptor block of <code>k+1</code> states for them
   * and the descriptor matrix <code>e</code> is added; otherwise the constants <code>q_ij</code>
   * are the direct term. A delay <code>tau</code> of an element is the factor
   * <code>SystemsModelDelay(tau)</code> of its output row.
   */
  private static @AllowNIL IExpr realization(Model model, EvalEngine engine) {
    int p = model.rows();
    int m = model.cols();
    IExpr s = model.var;
    IExpr[][] alphas = new IExpr[m][];
    IExpr[][][] betas = new IExpr[m][p][];
    IAST[][] polynomials = new IAST[m][p];
    int[] polynomialSize = new int[m];
    IExpr[][] delays = new IExpr[p][m];
    int n = 0;
    int descriptorStates = 0;
    for (int j = 0; j < m; j++) {
      IExpr lcm = model.den[0][j];
      for (int i = 1; i < p; i++) {
        if (!model.den[i][j].equals(lcm)) {
          lcm = engine.evaluate(F.binaryAST2(S.PolynomialLCM, lcm, model.den[i][j]));
        }
      }
      IAST list = coefficientList(lcm, s, engine);
      if (list == null || list.argSize() == 0 || list.last().isZero()) {
        return F.NIL;
      }
      int k = list.argSize() - 1;
      IExpr lead = list.last();
      IExpr monic = engine.evaluate(F.Expand(F.Divide(lcm, lead)));
      alphas[j] = new IExpr[k];
      for (int r = 0; r < k; r++) {
        alphas[j][r] = engine.evaluate(F.Divide(list.get(r + 1), lead));
      }
      int degree = 0;
      for (int i = 0; i < p; i++) {
        IExpr factor = model.den[i][j].equals(lcm) ? F.C1
            : F.PolynomialQuotient(lcm, model.den[i][j], s);
        IExpr numerator =
            engine.evaluate(F.Expand(F.Divide(F.Times(model.num[i][j], factor), lead)));
        IExpr quotient = engine.evaluate(F.PolynomialQuotient(numerator, monic, s));
        IExpr remainder = engine.evaluate(F.PolynomialRemainder(numerator, monic, s));
        IAST q = coefficientList(quotient, s, engine);
        IAST r = coefficientList(remainder, s, engine);
        if (q == null || r == null) {
          return F.NIL;
        }
        polynomials[j][i] = q;
        degree = Math.max(degree, q.argSize() - 1);
        betas[j][i] = new IExpr[k];
        for (int l = 0; l < k; l++) {
          betas[j][i][l] = coefficient(r, l);
        }
        IExpr tau = model.delay[i][j];
        delays[i][j] = tau.isZero() ? F.C1
            : engine.evaluate(F.unaryAST1(S.SystemsModelDelay, tau));
      }
      polynomialSize[j] = degree >= 1 ? degree + 1 : 0;
      n += k;
      descriptorStates += polynomialSize[j];
      engine.checkTimeLimit();
    }
    int total = n + descriptorStates;
    IExpr[][] d = zeros(p, m);
    for (int i = 0; i < p; i++) {
      for (int j = 0; j < m; j++) {
        if (polynomialSize[j] == 0) {
          d[i][j] = engine.evaluate(F.Times(coefficient(polynomials[j][i], 0), delays[i][j]));
        }
      }
    }
    IASTAppendable result = F.ast(S.StateSpaceModel);
    if (total == 0) {
      result.append(F.List(F.CEmptyList, F.CEmptyList, F.CEmptyList, matrix(d, m)));
    } else {
      IExpr[][] a = zeros(total, total);
      IExpr[][] b = zeros(total, m);
      IExpr[][] c = zeros(p, total);
      IExpr[][] e = descriptorStates > 0 ? zeros(total, total) : null;
      int offset = 0;
      for (int j = 0; j < m; j++) {
        // the companion block of the strictly proper part
        int k = alphas[j].length;
        for (int r = 0; r < k; r++) {
          if (r < k - 1) {
            a[offset + r][offset + r + 1] = F.C1;
          }
          a[offset + k - 1][offset + r] = engine.evaluate(F.Negate(alphas[j][r]));
          for (int i = 0; i < p; i++) {
            c[i][offset + r] = engine.evaluate(F.Times(betas[j][i][r], delays[i][j]));
          }
          if (e != null) {
            e[offset + r][offset + r] = F.C1;
          }
        }
        if (k > 0) {
          b[offset + k - 1][j] = F.C1;
        }
        offset += k;
      }
      for (int j = 0; j < m; j++) {
        // the nilpotent block of the polynomial part: x_(r+1)' = x_r, 0 = x_size + u
        int size = polynomialSize[j];
        for (int r = 0; r < size; r++) {
          a[offset + r][offset + r] = F.C1;
          if (r < size - 1) {
            e[offset + r][offset + r + 1] = F.C1;
          }
          for (int i = 0; i < p; i++) {
            IExpr q = coefficient(polynomials[j][i], size - 1 - r);
            c[i][offset + r] = engine.evaluate(F.Times(F.CN1, q, delays[i][j]));
          }
        }
        if (size > 0) {
          b[offset + size - 1][j] = F.C1;
        }
        offset += size;
      }
      IASTAppendable matrices = F.ListAlloc(5);
      matrices.append(matrix(a, total));
      matrices.append(matrix(b, m));
      matrices.append(matrix(c, total));
      matrices.append(matrix(d, m));
      if (e != null) {
        matrices.append(matrix(e, total));
      }
      result.append(matrices);
    }
    result.appendArgs(3, model.template.size(), i -> model.template.get(i));
    return result;
  }

  /**
   * <code>StateSpaceModel({a, b, c, d})</code> - the model <code>x' = a.x + b.u</code>,
   * <code>y = c.x + d.u</code>; <code>StateSpaceModel({a, b, c, d, e})</code> - the descriptor
   * model <code>e.x' = a.x + b.u</code>; <code>StateSpaceModel(tfm)</code> - the realization of a
   * transfer-function model. A model applied to an argument is <code>Missing()</code>.
   */
  private static final class StateSpaceModel extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.head().isAST(S.StateSpaceModel)) {
        return StateSpace.of(ast.head()) == null ? F.NIL : F.ast(S.Missing);
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.TransferFunctionModel)) {
        Model model = Model.of(arg1, engine);
        return model == null ? F.NIL : realization(model, engine);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ast.head().isAST() ? null : ARGS_1_INFINITY;
    }
  }

  /** <code>SystemsModelDelay(tau)</code> - a delay; <code>SystemsModelDelay(0)</code> is 1. */
  private static final class SystemsModelDelay extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      return ast.arg1().isZero() ? F.C1 : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>ControllabilityMatrix(ssm)</code> - the columns <code>b, a.b, ..., a^(n-1).b</code>;
   * <code>ObservabilityMatrix(ssm)</code> - the rows <code>c, c.a, ..., c.a^(n-1)</code>.
   */
  private static final class StructureMatrix extends AbstractFunctionEvaluator {
    private final boolean controllability;

    StructureMatrix(boolean controllability) {
      this.controllability = controllability;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      StateSpace ss = StateSpace.of(ast.arg1());
      if (ss == null) {
        // `1` is not a valid StateSpaceModel object.
        return Errors.printMessage(ast.topHead(), "invss", F.list(ast.arg1()), engine);
      }
      if (ss.e != null || ss.n == 0) {
        return F.NIL;
      }
      IAST a = ss.a;
      int n = ss.n;
      IExpr block = controllability ? ss.b : ss.c;
      IAST[] blocks = new IAST[n];
      for (int k = 0; k < n; k++) {
        if (k > 0) {
          block = engine.evaluate(controllability ? F.Dot(a, block) : F.Dot(block, a));
        }
        if (block.isMatrix(false) == null) {
          return F.NIL;
        }
        blocks[k] = (IAST) block;
      }
      if (!controllability) {
        IASTAppendable rows = F.ListAlloc(n * blocks[0].argSize());
        for (IAST rowBlock : blocks) {
          rows.appendArgs(rowBlock);
        }
        return rows;
      }
      IASTAppendable rows = F.ListAlloc(n);
      for (int i = 1; i <= n; i++) {
        IASTAppendable row = F.ListAlloc(n * blocks[0].first().argSize());
        for (IAST columnBlock : blocks) {
          row.appendArgs(columnBlock.getAST(i));
        }
        rows.append(row);
      }
      return rows;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * The roots of a polynomial in <code>s</code>, repeated by multiplicity, or <code>null</code>.
   */
  private static IAST roots(IExpr p, IExpr s, EvalEngine engine) {
    IASTAppendable result = F.ListAlloc();
    if (p.isFree(s)) {
      return result;
    }
    // square-free factors give the multiplicities; inexact coefficients are solved as they are
    IExpr factors = p.has(x -> x.isInexactNumber(), false) ? F.list(F.list(p, F.C1))
        : engine.evaluate(F.FactorSquareFreeList(p));
    if (!factors.isList()) {
      return null;
    }
    for (IExpr factor : (IAST) factors) {
      if (!factor.isList2() || factor.first().isFree(s)) {
        continue;
      }
      IExpr solutions = engine.evaluate(F.SolveDistinct(F.Equal(factor.first(), F.C0), s));
      if (!solutions.isListOfLists()) {
        return null;
      }
      for (int k = 0; k < factor.second().toIntDefault(1); k++) {
        for (IExpr rules : (IAST) solutions) {
          if (!rules.isList1() || !rules.first().isRuleAST()) {
            return null;
          }
          result.append(rules.first().second());
        }
      }
    }
    return result;
  }

  /** <code>TransferFunctionPoles(model)</code> and <code>TransferFunctionZeros(model)</code>. */
  private static final class TransferFunctionRoots extends AbstractFunctionEvaluator {
    private final boolean poles;

    TransferFunctionRoots(boolean poles) {
      this.poles = poles;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      Model model = Model.of(ast.arg1(), engine);
      if (model == null) {
        return F.NIL;
      }
      IASTAppendable result = F.ListAlloc(model.rows());
      for (int i = 0; i < model.rows(); i++) {
        IASTAppendable row = F.ListAlloc(model.cols());
        for (int j = 0; j < model.cols(); j++) {
          IAST roots = roots(poles ? model.den[i][j] : model.num[i][j], model.var, engine);
          if (roots == null) {
            return F.NIL;
          }
          row.append(roots);
        }
        result.append(row);
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>OutputResponse(model, u, t)</code> as a closed form and
   * <code>OutputResponse(model, u, {t, tmin, tmax})</code>, simulated as
   * <code>{InterpolatingFunction(...)(t), ...}</code> where no closed form is found. <code>u</code>
   * is one input or a list with one per model input; the system starts at rest.
   */
  private static final class OutputResponse extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      Model model = Model.of(ast.arg1(), engine);
      if (model == null || !model.samplingPeriod().equals(S.None)) {
        return F.NIL;
      }
      IAST inputs = ast.arg2().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
      if (inputs.argSize() != model.cols()) {
        return F.NIL;
      }
      IExpr spec = ast.arg3();
      if (spec.isVariable()) {
        if (model.hasDelay()) {
          return Errors.printMessage(S.OutputResponse, "delaysm", F.CEmptyList, engine);
        }
        return symbolicResponse(model, inputs, spec, engine);
      }
      if ((spec.isList2() || spec.isList3()) && spec.first().isVariable()) {
        double t0 = spec.isList3() ? spec.second().evalfNaN() : 0.0;
        double t1 = spec.last().evalfNaN();
        if (!(t1 > t0)) {
          return F.NIL;
        }
        if (!model.hasDelay()) {
          IExpr exact = symbolicResponse(model, inputs, spec.first(), engine);
          if (exact.isPresent()) {
            return exact;
          }
        }
        return simulatedResponse(model, inputs, (ISymbol) spec.first(), t0, t1, engine);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }
  }

  /** The responses by the inverse Laplace transform, or <code>F.NIL</code>. */
  private static @AllowNIL IExpr symbolicResponse(Model model, IAST inputs, IExpr t, EvalEngine engine) {
    IExpr s = model.var;
    IExpr[] transforms = new IExpr[model.cols()];
    for (int j = 0; j < transforms.length; j++) {
      transforms[j] = engine.evaluate(F.LaplaceTransform(inputs.get(j + 1), t, s));
      if (!transforms[j].isFree(S.LaplaceTransform)) {
        return F.NIL;
      }
    }
    // the response to an input switched on at 0 starts there
    IExpr start = inputs.has(S.DiracDelta) ? F.HeavisideTheta(t)
        : inputs.has(S.UnitStep) || inputs.has(S.HeavisideTheta) ? F.UnitStep(t) : F.C1;
    IASTAppendable result = F.ListAlloc(model.rows());
    for (int i = 0; i < model.rows(); i++) {
      IASTAppendable sum = F.PlusAlloc(model.cols());
      for (int j = 0; j < model.cols(); j++) {
        IExpr y = engine.evaluate(F.InverseLaplaceTransform(
            F.Times(model.num[i][j], F.Power(model.den[i][j], F.CN1), transforms[j]), s, t));
        if (!y.isFree(S.InverseLaplaceTransform)) {
          return F.NIL;
        }
        sum.append(y);
      }
      result.append(engine.evaluate(F.Times(sum.oneIdentity0(), start)));
    }
    return result;
  }

  /** Ascending numeric coefficients of a polynomial in <code>s</code>, or <code>null</code>. */
  private static double[] coefficients(IExpr p, IExpr s, EvalEngine engine) {
    IExpr list = engine.evaluate(F.CoefficientList(p, s));
    if (!list.isList() || list.argSize() == 0) {
      return list.isList() ? new double[] {0.0} : null;
    }
    double[] result = new double[list.argSize()];
    for (int k = 0; k < result.length; k++) {
      result[k] = list.get(k + 1).evalfNaN();
      if (!Double.isFinite(result[k])) {
        return null;
      }
    }
    return result;
  }

  /** The moduli of the roots of a polynomial with ascending coefficients. */
  private static double[] rootModuli(double[] p) {
    if (p.length < 2) {
      return new double[0];
    }
    Complex[] roots = RootsFunctions.allComplexRootsLaguerre(p);
    if (roots == null) {
      return new double[0];
    }
    double[] result = new double[roots.length];
    for (int k = 0; k < roots.length; k++) {
      result[k] = roots[k].norm();
    }
    return result;
  }

  /**
   * Simulate <code>b(s)/a(s)</code> (proper) with the classical Runge-Kutta method on its
   * controllable canonical realisation, from rest at <code>times[0]</code>.
   *
   * @param u the input
   * @param times the increasing times to give the output at
   * @param refine the number of steps between two of the <code>times</code>
   * @return the output at the <code>times</code>, or <code>null</code>
   */
  private static double[] simulate(double[] b, double[] a, UnaryNumerical u, double[] times,
      int refine) {
    int n = a.length - 1;
    double lead = a[n];
    double d = b.length > n ? b[n] / lead : 0.0;
    // y = d*u + c.x
    double[] c = new double[n];
    double[] an = new double[n];
    for (int k = 0; k < n; k++) {
      an[k] = a[k] / lead;
      c[k] = (k < b.length ? b[k] / lead : 0.0) - d * an[k];
    }
    double[] x = new double[n];
    double[] y = new double[times.length];
    for (int index = 0; index < times.length; index++) {
      double out = d == 0.0 ? 0.0 : d * u.value(times[index]);
      for (int k = 0; k < n; k++) {
        out += c[k] * x[k];
      }
      if (!Double.isFinite(out)) {
        return null;
      }
      y[index] = out;
      if (index + 1 == times.length || n == 0) {
        continue;
      }
      double h = (times[index + 1] - times[index]) / refine;
      // the input is sampled just inside each step, so that a jump at a step boundary takes effect
      // from that boundary on
      double inside = h * 1e-6;
      for (int step = 0; step < refine; step++) {
        double t = times[index] + step * h;
        double uStart = u.value(t + inside);
        double uMid = u.value(t + h / 2);
        double uEnd = u.value(t + h - inside);
        if (!Double.isFinite(uStart) || !Double.isFinite(uMid) || !Double.isFinite(uEnd)) {
          return null;
        }
        double[] k1 = derivative(x, an, uStart);
        double[] k2 = derivative(axpy(x, k1, h / 2), an, uMid);
        double[] k3 = derivative(axpy(x, k2, h / 2), an, uMid);
        double[] k4 = derivative(axpy(x, k3, h), an, uEnd);
        for (int k = 0; k < n; k++) {
          x[k] += h / 6 * (k1[k] + 2 * k2[k] + 2 * k3[k] + k4[k]);
        }
      }
    }
    return y;
  }

  /** The state derivative of the controllable canonical form. */
  private static double[] derivative(double[] x, double[] a, double u) {
    int n = x.length;
    double[] result = new double[n];
    double last = u;
    for (int k = 0; k < n; k++) {
      if (k < n - 1) {
        result[k] = x[k + 1];
      }
      last -= a[k] * x[k];
    }
    result[n - 1] = last;
    return result;
  }

  private static double[] axpy(double[] x, double[] dx, double h) {
    double[] result = new double[x.length];
    for (int k = 0; k < x.length; k++) {
      result[k] = x[k] + h * dx[k];
    }
    return result;
  }

  /** The simulated responses as <code>{InterpolatingFunction(...)(t), ...}</code>. */
  private static @AllowNIL IExpr simulatedResponse(Model model, IAST inputs, ISymbol t, double t0, double t1,
      EvalEngine engine) {
    double[][] outputs = new double[model.rows()][OUTPUT_INTERVALS + 1];
    double dt = (t1 - t0) / OUTPUT_INTERVALS;
    for (int i = 0; i < model.rows(); i++) {
      for (int j = 0; j < model.cols(); j++) {
        double[] b = coefficients(model.num[i][j], model.var, engine);
        double[] a = coefficients(model.den[i][j], model.var, engine);
        double tau = model.delay[i][j].evalfNaN();
        if (b == null || a == null || a.length < b.length || a[a.length - 1] == 0.0
            || !Double.isFinite(tau)) {
          return F.NIL;
        }
        // a step small against the fastest pole
        double fastest = 0.0;
        for (double modulus : rootModuli(a)) {
          fastest = Math.max(fastest, modulus);
        }
        int refine = (int) Math.min(200, Math.max(1, Math.ceil(dt * fastest / 0.02)));
        // a delay shifts the response: the delay-free response is simulated at the shifted times
        int first = 0;
        while (first <= OUTPUT_INTERVALS && first * dt - tau < dt * 1e-9) {
          first++;
        }
        double[] shifted = new double[OUTPUT_INTERVALS + 2 - first];
        shifted[0] = t0;
        for (int k = first; k <= OUTPUT_INTERVALS; k++) {
          shifted[k - first + 1] = t0 + k * dt - tau;
        }
        double[] y = simulate(b, a, new UnaryNumerical(inputs.get(j + 1), t, Double.NaN, engine),
            shifted, refine);
        if (y == null) {
          return F.NIL;
        }
        for (int k = first; k <= OUTPUT_INTERVALS; k++) {
          outputs[i][k] += y[k - first + 1];
        }
        if (first > 0 && Math.abs((first - 1) * dt - tau) < dt * 1e-9) {
          // the output time the delay ends at
          outputs[i][first - 1] += y[0];
        }
      }
    }
    double[] times = new double[OUTPUT_INTERVALS + 1];
    for (int k = 0; k < times.length; k++) {
      times[k] = t0 + k * dt;
    }
    IASTAppendable result = F.ListAlloc(model.rows());
    for (double[] output : outputs) {
      result.append(F.unaryAST1(InterpolatingFunctionExpr.newSampled(times, output), t));
    }
    return result;
  }

  /** The conversion method of the <code>Method</code> option, <code>-1</code> if unknown. */
  private static int method(IAST ast, int from) {
    for (int i = from; i < ast.size(); i++) {
      IExpr option = ast.get(i);
      if (option.isRuleAST() && option.first().equals(S.Method)) {
        String name = option.second().toString();
        return name.equals("BilinearTransform") ? BILINEAR
            : name.equals("ForwardRectangularRule") ? FORWARD
                : name.equals("BackwardRectangularRule") ? BACKWARD : -1;
      }
    }
    return BILINEAR;
  }

  /**
   * <code>ToDiscreteTimeModel(model, T, z)</code> and <code>ToContinuousTimeModel(model, s)</code>
   * by the bilinear transform (the default) or a rectangular rule. Each element is written as a
   * ratio of polynomials in the new variable by the substitution <code>old = a/b</code>, clearing
   * the power of <code>b</code> from numerator and denominator alike.
   */
  private static final class ConvertModel extends AbstractFunctionEvaluator {
    private final boolean toDiscrete;

    ConvertModel(boolean toDiscrete) {
      this.toDiscrete = toDiscrete;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr system = ast.arg1();
      if (!system.isAST(S.TransferFunctionModel) && !system.isAST(S.StateSpaceModel)
          && !system.isAST("AffineStateSpaceModel") && !system.isAST("NonlinearStateSpaceModel")
          && !system.isSymbol()) {
        // `1` is not a valid TransferFunctionModel, StateSpaceModel, AffineStateSpaceModel or
        // NonlinearStateSpaceModel.
        return Errors.printMessage(ast.topHead(), toDiscrete ? "invsys4" : "invsys",
            F.list(system), engine);
      }
      Model model = Model.of(system, engine);
      if (model == null || model.hasDelay()) {
        return F.NIL;
      }
      IExpr period = toDiscrete ? (ast.argSize() >= 2 ? ast.arg2() : F.NIL) : model.samplingPeriod();
      if (!period.isPresent() || period.isRuleAST() || period.equals(S.None)
          || toDiscrete != model.samplingPeriod().equals(S.None)) {
        return F.NIL;
      }
      int varPosition = toDiscrete ? 3 : 2;
      IExpr var = ast.size() > varPosition && !ast.get(varPosition).isRuleAST()
          ? ast.get(varPosition)
          : toDiscrete ? S.z : S.s;
      int method = method(ast, varPosition);
      if (!var.isVariable() || method < 0) {
        return F.NIL;
      }
      IExpr a;
      IExpr b;
      IExpr one = F.C1;
      if (toDiscrete) {
        // s = a/b
        IExpr zm1 = F.Plus(F.CN1, var);
        a = method == BILINEAR ? F.Times(F.C2, zm1)
            : method == FORWARD ? F.Divide(zm1, period) : zm1;
        b = method == BILINEAR ? F.Times(period, F.Plus(one, var))
            : method == FORWARD ? one : F.Times(period, var);
      } else {
        // z = a/b
        IExpr sT = F.Times(period, var);
        a = method == BILINEAR ? F.Plus(F.C2, sT) : method == FORWARD ? F.Plus(one, sT) : one;
        b = method == BILINEAR ? F.Subtract(F.C2, sT)
            : method == FORWARD ? one : F.Subtract(one, sT);
      }
      IASTAppendable template = F.ast(S.TransferFunctionModel);
      template.append(F.CEmptyList);
      template.append(var);
      for (int i = 3; i < model.template.size(); i++) {
        IExpr option = model.template.get(i);
        if (!option.isRuleAST() || !option.first().equals(S.SamplingPeriod)) {
          template.append(option);
        }
      }
      template.append(F.Rule(S.SamplingPeriod, toDiscrete ? period : S.None));
      Model result = new Model(model.rows(), model.cols(), var, template);
      for (int i = 0; i < model.rows(); i++) {
        for (int j = 0; j < model.cols(); j++) {
          int n = Math.max(degree(model.num[i][j], model.var, engine),
              degree(model.den[i][j], model.var, engine));
          result.num[i][j] = homogenize(model.num[i][j], model.var, a, b, n, period, engine);
          result.den[i][j] = homogenize(model.den[i][j], model.var, a, b, n, period, engine);
          result.delay[i][j] = F.C0;
          if (!result.num[i][j].isPresent() || !result.den[i][j].isPresent()) {
            return F.NIL;
          }
        }
      }
      return result.toExpr(engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return toDiscrete ? ARGS_2_INFINITY : ARGS_1_INFINITY;
    }
  }

  private static int degree(IExpr p, IExpr x, EvalEngine engine) {
    return engine.evaluate(F.Exponent(p, x)).toIntDefault(0);
  }

  /**
   * <code>Sum(c_k * a^k * b^(n-k))</code> for the coefficients <code>c_k</code> of <code>p</code>
   * in <code>x</code>: the polynomial <code>p(a/b)</code> cleared of its denominator
   * <code>b^n</code>. With an inexact sampling <code>period</code> a non-constant result is
   * inexact too.
   */
  private static @AllowNIL IExpr homogenize(IExpr p, IExpr x, IExpr a, IExpr b, int n, IExpr period,
      EvalEngine engine) {
    IExpr list = engine.evaluate(F.CoefficientList(p, x));
    if (!list.isList()) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(list.argSize());
    for (int k = 0; k < list.argSize(); k++) {
      sum.append(F.Times(list.get(k + 1), F.Power(a, F.ZZ(k)), F.Power(b, F.ZZ(n - k))));
    }
    IExpr result = engine.evaluate(F.Expand(sum.oneIdentity0()));
    return period.isInexactNumber() && !result.isNumber() ? engine.evalN(result) : result;
  }

  /** One element as numbers for its frequency response. */
  private static final class NumericElement {
    final double[] num;
    final double[] den;
    final double tau;
    /** The sampling period of a discrete model, 0 for a continuous one. */
    final double period;

    NumericElement(double[] num, double[] den, double tau, double period) {
      this.num = num;
      this.den = den;
      this.tau = tau;
      this.period = period;
    }

    /** The response <code>G(I*w)</code>, or <code>G(E^(I*w*T))</code> for a sampled model. */
    Complex at(double omega) {
      Complex x = period > 0 ? new Complex(0, omega * period).exp() : new Complex(0, omega);
      Complex delay = new Complex(0, -omega * tau).exp();
      return horner(num, x).divide(horner(den, x)).multiply(delay);
    }

    private static Complex horner(double[] p, Complex x) {
      Complex result = Complex.ZERO;
      for (int k = p.length - 1; k >= 0; k--) {
        result = result.multiply(x).add(p[k]);
      }
      return result;
    }
  }

  /**
   * <code>BodePlot(model)</code> (magnitude in decibels over phase in degrees against a logarithmic
   * frequency axis, as a two-row <code>Grid</code>), <code>NyquistPlot(model)</code> (the frequency
   * response in the complex plane with its mirror image) and <code>NicholsPlot(model)</code>
   * (magnitude in decibels against phase in degrees). The model may be a list of models or an
   * expression followed by its variable; a frequency range <code>{wmin, wmax}</code> may follow.
   */
  /**
   * <code>RootLocusPlot(g, {k, kmin, kmax})</code> - the paths in the complex plane of the roots of
   * the numerator of <code>1 + g</code>, the characteristic polynomial of the closed loop, as the
   * parameter <code>k</code> runs from <code>kmin</code> to <code>kmax</code>. Every root is a line
   * from its place at <code>kmin</code> to its place at <code>kmax</code>, and the roots at
   * <code>kmin</code> are marked.
   */
  private static final class RootLocusPlot extends AbstractFunctionEvaluator {
    /** The number of steps of the parameter. */
    private static final int STEPS = 200;

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr range = ast.arg2();
      if (!range.isList3() || !range.first().isVariable()) {
        return F.NIL;
      }
      IExpr k = range.first();
      double kMin = range.second().evalfNaN();
      double kMax = range.getAt(3).evalfNaN();
      if (!Double.isFinite(kMin) || !Double.isFinite(kMax) || kMax <= kMin) {
        return F.NIL;
      }
      IExpr g = ast.arg1();
      IExpr variables = engine.evaluate(F.Variables(g));
      if (!variables.isList()) {
        return F.NIL;
      }
      IExpr s = F.NIL;
      for (IExpr v : (IAST) variables) {
        if (!v.equals(k)) {
          if (s.isPresent()) {
            return F.NIL;
          }
          s = v;
        }
      }
      if (s.isNIL()) {
        return F.NIL;
      }
      IExpr characteristic = engine.evaluate(F.Numerator(F.Together(F.Plus(F.C1, g))));
      IExpr coefficientList = engine.evaluate(F.CoefficientList(characteristic, s));
      if (!coefficientList.isList() || coefficientList.argSize() < 2
          || coefficientList.argSize() > 31) {
        return F.NIL;
      }
      IAST coefficients = (IAST) coefficientList;
      final int degree = coefficients.argSize() - 1;
      Complex[] previous = null;
      java.util.List<java.util.List<Complex>> paths = new java.util.ArrayList<>();
      for (int step = 0; step <= STEPS; step++) {
        engine.checkTimeLimit();
        double kValue = kMin + (kMax - kMin) * step / STEPS;
        Complex[] a = new Complex[degree + 1];
        for (int i = 0; i <= degree; i++) {
          IExpr c = engine.evalN(F.subst(coefficients.get(i + 1), k, F.num(kValue)));
          if (!c.isNumber()) {
            return F.NIL;
          }
          a[i] = c.evalfc();
        }
        Complex[] roots = polynomialRoots(a);
        if (roots == null) {
          // the leading coefficient vanishes for this parameter
          continue;
        }
        if (previous == null || previous.length != roots.length) {
          paths.clear();
          for (Complex root : roots) {
            java.util.List<Complex> path = new java.util.ArrayList<>();
            path.add(root);
            paths.add(path);
          }
        } else {
          // every path goes on with the nearest root which no other path took
          boolean[] taken = new boolean[roots.length];
          for (java.util.List<Complex> path : paths) {
            Complex last = path.get(path.size() - 1);
            int best = -1;
            for (int j = 0; j < roots.length; j++) {
              if (!taken[j] && (best < 0
                  || roots[j].subtract(last).norm() < roots[best].subtract(last).norm())) {
                best = j;
              }
            }
            taken[best] = true;
            path.add(roots[best]);
          }
        }
        previous = roots;
      }
      if (paths.isEmpty()) {
        return F.NIL;
      }
      IASTAppendable lines = F.ListAlloc(paths.size());
      IASTAppendable starts = F.ListAlloc(paths.size());
      for (java.util.List<Complex> path : paths) {
        IASTAppendable points = F.ListAlloc(path.size());
        for (Complex z : path) {
          points.append(F.list(F.num(z.getReal()), F.num(z.getImaginary())));
        }
        lines.append(F.Line(points));
        starts.append(points.arg1());
      }
      IASTAppendable graphics = F.ast(S.Graphics);
      graphics.append(F.list(F.list(F.RGBColor(0.24, 0.6, 0.8), lines),
          F.list(F.PointSize(F.num(0.02)), F.GrayLevel(F.C0), F.Point(starts))));
      graphics.append(F.Rule(S.Axes, S.True));
      graphics.append(F.Rule(S.AspectRatio, F.C1));
      graphics.append(F.Rule(S.PlotRange, S.All));
      return graphics;
    }

    /**
     * The roots of <code>a[0] + a[1]*z + ... + a[n]*z^n</code> by the simultaneous iteration of
     * Durand and Kerner, or <code>null</code> if <code>a[n]</code> is zero.
     */
    private static Complex[] polynomialRoots(Complex[] a) {
      final int n = a.length - 1;
      Complex lead = a[n];
      if (lead.norm() < 1e-14) {
        return null;
      }
      Complex[] monic = new Complex[n + 1];
      double bound = 0.0;
      for (int i = 0; i <= n; i++) {
        monic[i] = a[i].divide(lead);
        if (i < n) {
          bound = Math.max(bound, monic[i].norm());
        }
      }
      Complex[] z = new Complex[n];
      Complex seed = new Complex(0.4, 0.9);
      for (int i = 0; i < n; i++) {
        z[i] = seed.pow(i).multiply(1.0 + bound);
      }
      for (int iteration = 0; iteration < 500; iteration++) {
        double change = 0.0;
        for (int i = 0; i < n; i++) {
          Complex value = Complex.ONE;
          for (int j = n - 1; j >= 0; j--) {
            value = value.multiply(z[i]).add(monic[j]);
          }
          Complex denominator = Complex.ONE;
          for (int j = 0; j < n; j++) {
            if (j != i) {
              denominator = denominator.multiply(z[i].subtract(z[j]));
            }
          }
          if (denominator.norm() == 0.0) {
            denominator = new Complex(1e-12);
          }
          Complex delta = value.divide(denominator);
          z[i] = z[i].subtract(delta);
          change = Math.max(change, delta.norm());
        }
        if (change < 1e-14) {
          break;
        }
      }
      return z;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }

  private static final class FrequencyResponsePlot extends AbstractFunctionEvaluator {
    private final int kind;

    FrequencyResponsePlot(int kind) {
      this.kind = kind;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IAST models = ast.arg1().isList() ? (IAST) ast.arg1() : F.list(ast.arg1());
      int next = 2;
      if (!models.forAll(m -> m.isAST(S.TransferFunctionModel))) {
        if (ast.argSize() < 2 || !ast.arg2().isVariable()) {
          return F.NIL;
        }
        models = F.list(engine.evaluate(F.binaryAST2(S.TransferFunctionModel, ast.arg1(), ast.arg2())));
        next = 3;
      }
      java.util.List<NumericElement> elements = new java.util.ArrayList<>();
      for (IExpr expr : models) {
        if (!addElements(expr, elements, engine)) {
          return F.NIL;
        }
      }
      double[] range = automaticRange(elements);
      if (ast.size() > next && ast.get(next).isList2()) {
        range = new double[] {ast.get(next).first().evalfNaN(), ast.get(next).second().evalfNaN()};
        next++;
        if (!(range[0] > 0 && range[1] > range[0])) {
          return F.NIL;
        }
      }
      IASTAppendable options = F.ListAlloc();
      for (int i = next; i < ast.size(); i++) {
        if (ast.get(i).isRuleAST()) {
          options.append(ast.get(i));
        }
      }
      return plot(elements, range, options, engine);
    }

    private IExpr plot(java.util.List<NumericElement> elements, double[] range, IAST options,
        EvalEngine engine) {
      IASTAppendable magnitudes = F.ListAlloc();
      IASTAppendable phases = F.ListAlloc();
      IASTAppendable curves = F.ListAlloc();
      for (NumericElement element : elements) {
        IASTAppendable magnitude = F.ListAlloc(FREQUENCY_POINTS);
        IASTAppendable phase = F.ListAlloc(FREQUENCY_POINTS);
        IASTAppendable curve = F.ListAlloc(FREQUENCY_POINTS);
        IASTAppendable mirror = F.ListAlloc(FREQUENCY_POINTS);
        double previous = Double.NaN;
        for (int k = 0; k < FREQUENCY_POINTS; k++) {
          double omega =
              range[0] * Math.pow(range[1] / range[0], k / (double) (FREQUENCY_POINTS - 1));
          Complex g = element.at(omega);
          double db = 20 * Math.log10(g.norm());
          double arg = g.getArgument();
          if (!Double.isFinite(db) || !Double.isFinite(arg)) {
            continue;
          }
          // a continuous phase: without jumps, starting in [-180, 180)
          arg = Double.isNaN(previous) ? (arg >= Math.PI ? arg - 2 * Math.PI : arg)
              : arg + 2 * Math.PI * Math.round((previous - arg) / (2 * Math.PI));
          previous = arg;
          double degrees = Math.toDegrees(arg);
          magnitude.append(F.list(F.num(omega), F.num(db)));
          phase.append(F.list(F.num(omega), F.num(degrees)));
          curve.append(kind == NYQUIST ? F.list(F.num(g.getReal()), F.num(g.getImaginary()))
              : F.list(F.num(degrees), F.num(db)));
          mirror.append(F.list(F.num(g.getReal()), F.num(-g.getImaginary())));
        }
        magnitudes.append(magnitude);
        phases.append(phase);
        curves.append(curve);
        if (kind == NYQUIST) {
          curves.append(mirror);
        }
      }
      if (kind == BODE) {
        return F.unaryAST1(S.Grid, F.list(F.list(listPlot(S.ListLogLinearPlot, magnitudes, options, engine)),
            F.list(listPlot(S.ListLogLinearPlot, phases, options, engine))));
      }
      return listPlot(S.ListLinePlot, curves, options, engine);
    }

    private static IExpr listPlot(ISymbol head, IAST data, IAST options, EvalEngine engine) {
      IASTAppendable plot = F.ast(head);
      plot.append(data);
      plot.append(F.Rule(S.Joined, S.True));
      plot.appendArgs(options);
      return engine.evaluate(plot);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /** Add the numeric elements of a model; <code>false</code> if it has a non-numeric one. */
  private static boolean addElements(IExpr expr, java.util.List<NumericElement> elements,
      EvalEngine engine) {
    Model model = Model.of(expr, engine);
    if (model == null) {
      return false;
    }
    IExpr periodExpr = model.samplingPeriod();
    double period = periodExpr.equals(S.None) ? 0.0 : periodExpr.evalfNaN();
    for (int i = 0; i < model.rows(); i++) {
      for (int j = 0; j < model.cols(); j++) {
        double[] num = coefficients(model.num[i][j], model.var, engine);
        double[] den = coefficients(model.den[i][j], model.var, engine);
        double tau = model.delay[i][j].evalfNaN();
        if (num == null || den == null || !Double.isFinite(tau) || !(period >= 0)) {
          return false;
        }
        elements.add(new NumericElement(num, den, tau, period));
      }
    }
    return true;
  }

  /**
   * A decade and a third either side of the corner frequencies (the moduli of the poles and zeros),
   * from <code>0.001</code> when one lies at the origin, <code>{0.1, 10}</code> without any; a
   * sampled model up to its Nyquist frequency <code>Pi/T</code>.
   */
  private static double[] automaticRange(java.util.List<NumericElement> elements) {
    double low = Double.POSITIVE_INFINITY;
    double high = 0.0;
    boolean origin = false;
    double nyquist = Double.POSITIVE_INFINITY;
    for (NumericElement element : elements) {
      if (element.period > 0) {
        nyquist = Math.min(nyquist, Math.PI / element.period);
        continue;
      }
      for (double[] p : new double[][] {element.num, element.den}) {
        for (double modulus : rootModuli(p)) {
          if (modulus < 1e-10) {
            origin = true;
          } else {
            low = Math.min(low, modulus / 20);
            high = Math.max(high, modulus * 20);
          }
        }
      }
    }
    if (high == 0.0) {
      low = 0.1;
      high = 10.0;
    }
    if (origin) {
      low = Math.min(low, 0.001);
    }
    if (nyquist < Double.POSITIVE_INFINITY) {
      high = nyquist;
      low = Math.min(low, nyquist / 1000);
    }
    return new double[] {low, high};
  }

  // ------------------------------------------------------------ connections of models

  private static final int SERIES = 0;
  private static final int PARALLEL = 1;
  private static final int FEEDBACK = 2;

  /** The value of the <code>SamplingPeriod</code> option of a model, <code>None</code> if not given. */
  private static IExpr samplingPeriodOf(IAST model) {
    for (int i = 2; i < model.size(); i++) {
      IExpr option = model.get(i);
      if (option.isRuleAST() && option.first().equals(S.SamplingPeriod)) {
        return option.second();
      }
    }
    return S.None;
  }

  /** A matrix with its dimensions; a matrix with no rows still knows its number of columns. */
  private static final class Block {
    final int rows;
    final int cols;
    final IExpr[][] e;

    Block(int rows, int cols, IExpr[][] e) {
      this.rows = rows;
      this.cols = cols;
      this.e = e;
    }

    static Block zero(int rows, int cols) {
      return new Block(rows, cols, zeros(rows, cols));
    }

    static Block identity(int n) {
      Block result = zero(n, n);
      for (int i = 0; i < n; i++) {
        result.e[i][i] = F.C1;
      }
      return result;
    }

    /** The block of a matrix <code>m</code> with the given dimensions (<code>{}</code> if empty). */
    static Block of(IAST m, int rows, int cols) {
      Block result = zero(rows, cols);
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          result.e[i][j] = m.getAST(i + 1).get(j + 1);
        }
      }
      return result;
    }

    Block times(Block other, EvalEngine engine) {
      Block result = zero(rows, other.cols);
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < other.cols; j++) {
          IASTAppendable sum = F.PlusAlloc(cols);
          for (int k = 0; k < cols; k++) {
            sum.append(F.Times(e[i][k], other.e[k][j]));
          }
          result.e[i][j] = engine.evaluate(sum.oneIdentity0());
        }
      }
      return result;
    }

    Block plus(Block other, EvalEngine engine) {
      Block result = zero(rows, cols);
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          result.e[i][j] = engine.evaluate(F.Plus(e[i][j], other.e[i][j]));
        }
      }
      return result;
    }

    Block negate(EvalEngine engine) {
      Block result = zero(rows, cols);
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          result.e[i][j] = engine.evaluate(F.Negate(e[i][j]));
        }
      }
      return result;
    }

    /** The matrix of the blocks <code>{{b11, b12}, {b21, b22}}</code>. */
    static Block join(Block b11, Block b12, Block b21, Block b22) {
      Block result = zero(b11.rows + b21.rows, b11.cols + b12.cols);
      copy(b11, result, 0, 0);
      copy(b12, result, 0, b11.cols);
      copy(b21, result, b11.rows, 0);
      copy(b22, result, b11.rows, b11.cols);
      return result;
    }

    private static void copy(Block from, Block to, int row, int col) {
      for (int i = 0; i < from.rows; i++) {
        for (int j = 0; j < from.cols; j++) {
          to.e[row + i][col + j] = from.e[i][j];
        }
      }
    }

    IAST toList() {
      return matrix(e, cols);
    }
  }

  /** The four blocks <code>a, b, c, d</code> of a state-space model without a descriptor. */
  private static Block[] blocks(StateSpace ss) {
    int[] dd = ss.d.isMatrix(false);
    if (dd == null || ss.e != null) {
      return null;
    }
    int p = dd[0];
    int m = dd[1];
    int n = ss.n;
    return new Block[] {Block.of(ss.a, n, n), Block.of(ss.b, n, m), Block.of(ss.c, p, n),
        Block.of(ss.d, p, m)};
  }

  /**
   * <code>SystemsModelSeriesConnect(sys1, sys2)</code> - the outputs of <code>sys1</code> drive the
   * inputs of <code>sys2</code>; <code>SystemsModelParallelConnect(sys1, sys2)</code> - both get the
   * same inputs and their outputs are added; <code>SystemsModelFeedbackConnect(sys1, sys2)</code> -
   * the outputs of <code>sys1</code> go through <code>sys2</code> and are subtracted from its inputs,
   * <code>SystemsModelFeedbackConnect(sys)</code> with unity feedback. Two transfer-function models
   * give a transfer-function model, a state-space model among them gives a state-space model.
   */
  private static final class Connect extends AbstractFunctionEvaluator {
    private final int kind;

    Connect(int kind) {
      this.kind = kind;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr sys1 = ast.arg1();
      IExpr sys2 = ast.isAST2() ? ast.arg2() : null;
      if (sys2 == null && kind != FEEDBACK) {
        return F.NIL;
      }
      if (!isModel(sys1) || (sys2 != null && !isModel(sys2))) {
        return F.NIL;
      }
      if (sys2 != null && !samplingPeriodOf((IAST) sys1).equals(samplingPeriodOf((IAST) sys2))) {
        // a continuous-time and a discrete-time model, or two different sampling periods
        return F.NIL;
      }
      if (sys1.isAST(S.StateSpaceModel) || (sys2 != null && sys2.isAST(S.StateSpaceModel))) {
        return stateSpaceConnect((IAST) sys1, sys2, engine);
      }
      return transferFunctionConnect(sys1, sys2, engine);
    }

    private static boolean isModel(IExpr sys) {
      return StateSpace.of(sys) != null || sys.isAST(S.TransferFunctionModel);
    }

    private @AllowNIL IExpr transferFunctionConnect(IExpr sys1, IExpr sys2, EvalEngine engine) {
      Model m1 = Model.of(sys1, engine);
      Model m2 = sys2 == null ? null : Model.of(sys2, engine);
      if (m1 == null || (sys2 != null && m2 == null)) {
        return F.NIL;
      }
      IExpr var = m1.var;
      IExpr g1 = m1.valueAt(var, engine);
      IExpr g2 = m2 == null ? identity(m1.rows()) : m2.valueAt(var, engine);
      int[] d1 = g1.isMatrix(false);
      int[] d2 = g2.isMatrix(false);
      if (d1 == null || d2 == null) {
        return F.NIL;
      }
      IExpr result;
      switch (kind) {
        case SERIES:
          if (d2[1] != d1[0]) {
            return F.NIL;
          }
          result = F.Dot(g2, g1);
          break;
        case PARALLEL:
          if (d1[0] != d2[0] || d1[1] != d2[1]) {
            return F.NIL;
          }
          result = F.Plus(g1, g2);
          break;
        default:
          // y == g1.(r - g2.y), so y == Inverse(1 + g1.g2).g1.r
          if (d2[0] != d1[1] || d2[1] != d1[0]) {
            return F.NIL;
          }
          IExpr inverse =
              engine.evaluate(F.Inverse(F.Plus(identity(d1[0]), F.Dot(g1, g2))));
          if (inverse.isMatrix(false) == null) {
            return F.NIL;
          }
          result = F.Dot(inverse, g1);
          break;
      }
      IExpr matrix = engine.evaluate(result);
      if (matrix.isMatrix(false) == null) {
        return F.NIL;
      }
      matrix = ((IAST) matrix)
          .map(row -> ((IAST) row).map(e -> engine.evaluate(F.Together(e))));
      Model model = modelOf(matrix, var, m1.template, engine);
      return model == null ? F.NIL : model.toExpr(engine);
    }

    private @AllowNIL IExpr stateSpaceConnect(IAST sys1, IExpr sys2, EvalEngine engine) {
      StateSpace ss1 = toStateSpace(sys1, engine);
      if (ss1 == null) {
        return F.NIL;
      }
      Block[] s1 = blocks(ss1);
      Block[] s2;
      if (sys2 == null) {
        // unity feedback: a static gain without states
        if (s1 == null || s1[3].rows != s1[3].cols) {
          return F.NIL;
        }
        int p = s1[3].rows;
        s2 = new Block[] {Block.zero(0, 0), Block.zero(0, p), Block.zero(p, 0),
            Block.identity(p)};
      } else {
        StateSpace ss2 = toStateSpace(sys2, engine);
        s2 = ss2 == null ? null : blocks(ss2);
      }
      if (s1 == null || s2 == null) {
        return F.NIL;
      }
      Block a1 = s1[0], b1 = s1[1], c1 = s1[2], d1 = s1[3];
      Block a2 = s2[0], b2 = s2[1], c2 = s2[2], d2 = s2[3];
      int n1 = a1.rows;
      int n2 = a2.rows;
      Block a, b, c, d;
      switch (kind) {
        case SERIES:
          if (d2.cols != d1.rows) {
            return F.NIL;
          }
          a = Block.join(a1, Block.zero(n1, n2), b2.times(c1, engine), a2);
          b = Block.join(b1, Block.zero(n1, 0), b2.times(d1, engine), Block.zero(n2, 0));
          c = Block.join(d2.times(c1, engine), c2, Block.zero(0, n1), Block.zero(0, n2));
          d = d2.times(d1, engine);
          break;
        case PARALLEL:
          if (d1.rows != d2.rows || d1.cols != d2.cols) {
            return F.NIL;
          }
          a = Block.join(a1, Block.zero(n1, n2), Block.zero(n2, n1), a2);
          b = Block.join(b1, Block.zero(n1, 0), b2, Block.zero(n2, 0));
          c = Block.join(c1, c2, Block.zero(0, n1), Block.zero(0, n2));
          d = d1.plus(d2, engine);
          break;
        default: {
          // u1 == r - y2, y2 == c2.x2 + d2.y1 and y1 == c1.x1 + d1.u1
          if (d2.cols != d1.rows || d2.rows != d1.cols) {
            return F.NIL;
          }
          int p1 = d1.rows;
          int m1 = d1.cols;
          IExpr inverse = engine.evaluate(
              F.Inverse(Block.identity(p1).plus(d1.times(d2, engine), engine).toList()));
          if (inverse.isMatrix(false) == null) {
            return F.NIL;
          }
          Block f = Block.of((IAST) inverse, p1, p1);
          Block y1x1 = f.times(c1, engine);
          Block y1x2 = f.times(d1, engine).times(c2, engine).negate(engine);
          Block y1r = f.times(d1, engine);
          Block u1x1 = d2.times(y1x1, engine).negate(engine);
          Block u1x2 = c2.plus(d2.times(y1x2, engine), engine).negate(engine);
          Block u1r = Block.identity(m1).plus(d2.times(y1r, engine).negate(engine), engine);
          a = Block.join(a1.plus(b1.times(u1x1, engine), engine), b1.times(u1x2, engine),
              b2.times(y1x1, engine), a2.plus(b2.times(y1x2, engine), engine));
          b = Block.join(b1.times(u1r, engine), Block.zero(n1, 0), b2.times(y1r, engine),
              Block.zero(n2, 0));
          c = Block.join(y1x1, y1x2, Block.zero(0, n1), Block.zero(0, n2));
          d = y1r;
          break;
        }
      }
      IASTAppendable result = F.ast(S.StateSpaceModel);
      if (a.rows == 0) {
        result.append(F.List(F.CEmptyList, F.CEmptyList, F.CEmptyList, d.toList()));
      } else {
        result.append(F.List(a.toList(), b.toList(), c.toList(), d.toList()));
      }
      // the options of the first model
      IAST first = sys1.isAST(S.StateSpaceModel) ? sys1
          : (IAST) engine.evaluate(F.unaryAST1(S.StateSpaceModel, sys1));
      for (int i = 2; i < first.size(); i++) {
        result.append(first.get(i));
      }
      return result;
    }

    /** The state-space model of <code>sys</code>, converted from a transfer-function model. */
    private static StateSpace toStateSpace(IExpr sys, EvalEngine engine) {
      StateSpace ss = StateSpace.of(sys);
      if (ss != null) {
        return ss;
      }
      return StateSpace.of(engine.evaluate(F.unaryAST1(S.StateSpaceModel, sys)));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return kind == FEEDBACK ? ARGS_1_2 : ARGS_2_2;
    }
  }

  /**
   * <code>SystemsModelSimplify(sys)</code> - cancel the common factors of the numerators and
   * denominators of a transfer-function model; a state-space model gets the realization of its
   * simplified transfer function.
   */
  private static final class SystemsModelSimplify extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr sys = ast.arg1();
      StateSpace ss = StateSpace.of(sys);
      if (ss != null) {
        if (ss.e != null) {
          return F.NIL;
        }
        IExpr tf = engine.evaluate(F.unaryAST1(S.TransferFunctionModel, sys));
        IExpr simplified = simplify(tf, engine);
        return simplified.isNIL() ? F.NIL
            : engine.evaluate(F.unaryAST1(S.StateSpaceModel, simplified));
      }
      return simplify(sys, engine);
    }

    private static @AllowNIL IExpr simplify(IExpr sys, EvalEngine engine) {
      Model model = Model.of(sys, engine);
      if (model == null) {
        return F.NIL;
      }
      IExpr g = model.valueAt(model.var, engine);
      if (g.isMatrix(false) == null) {
        return F.NIL;
      }
      g = ((IAST) g)
          .map(row -> ((IAST) row).map(e -> engine.evaluate(F.Cancel(F.Together(e)))));
      Model simplified = modelOf(g, model.var, model.template, engine);
      return simplified == null ? F.NIL : simplified.toExpr(engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private ControlSystems() {}
}
