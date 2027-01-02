package org.matheclipse.core.builtin;

import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.FilterPrototype.Family;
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

  /** The conversion for an input which is constant between the samples. */
  private static final int ZERO_ORDER_HOLD = 3;

  /** The conversion for an input which is linear between the samples. */
  private static final int FIRST_ORDER_HOLD = 4;

  private static final int BODE = 0;
  private static final int NYQUIST = 1;
  private static final int NICHOLS = 2;

  /** Output samples of a simulated response. */
  private static final int OUTPUT_INTERVALS = 1000;

  /** Frequencies sampled by a frequency-response plot. */
  static final int FREQUENCY_POINTS = 400;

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
      S.ButterworthFilterModel.setEvaluator(new FilterDesign.FilterModel(Family.BUTTERWORTH));
      S.Chebyshev1FilterModel.setEvaluator(new FilterDesign.FilterModel(Family.CHEBYSHEV1));
      S.Chebyshev2FilterModel.setEvaluator(new FilterDesign.FilterModel(Family.CHEBYSHEV2));
      S.EllipticFilterModel.setEvaluator(new FilterDesign.FilterModel(Family.ELLIPTIC));
      S.BesselFilterModel.setEvaluator(new FilterDesign.FilterModel(Family.BESSEL));
      S.RecurrenceFilter.setEvaluator(new FilterDesign.RecurrenceFilter());
      S.SystemsModelSeriesConnect.setEvaluator(new Connect(SERIES));
      S.SystemsModelParallelConnect.setEvaluator(new Connect(PARALLEL));
      S.SystemsModelFeedbackConnect.setEvaluator(new Connect(FEEDBACK));
      S.SystemsModelSimplify.setEvaluator(new SystemsModelSimplify());
      FilterKernels.initialize();
      ControlDesign.initialize();
      TransferFunctionForms.initialize();
      StabilityMargins.initialize();
      NonlinearStateSpace.initialize();
      PIDTuning.initialize();
    }
  }

  /** A transfer-function matrix: numerator, denominator and delay of every element. */
  static final class Model {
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

  /**
   * The model of <code>{zeros, poles, gains}</code>: matrices with the list of the zeros, the list of
   * the poles and the gain of every element; one list of poles belongs to all elements.
   *
   * @return <code>null</code> if <code>expr</code> hasn't this form
   */
  private static Model zeroPoleModel(IExpr expr, IExpr s, IAST template, EvalEngine engine) {
    if (!expr.isList3()) {
      return null;
    }
    final IExpr zeros = expr.first();
    final IExpr poles = expr.second();
    final IExpr gains = ((IAST) expr).arg3();
    final int[] dims = gains.isMatrix(false);
    if (dims == null || dims[0] == 0 || dims[1] == 0 || !isListMatrix(zeros, dims)
        || !(isListMatrix(poles, dims) || isValues(poles))) {
      return null;
    }
    Model model = new Model(dims[0], dims[1], s, template);
    for (int i = 0; i < dims[0]; i++) {
      for (int j = 0; j < dims[1]; j++) {
        IExpr elementPoles = isValues(poles) ? poles : poles.getAt(i + 1).getAt(j + 1);
        model.num[i][j] = F.Times(gains.getAt(i + 1).getAt(j + 1),
            linearFactors(zeros.getAt(i + 1).getAt(j + 1), s, engine));
        model.den[i][j] = linearFactors(elementPoles, s, engine);
        model.delay[i][j] = F.C0;
      }
    }
    return model;
  }

  /** The product of <code>s - r</code> for all <code>r</code> of a list. */
  private static IExpr linearFactors(IExpr roots, IExpr s, EvalEngine engine) {
    IASTAppendable product = F.TimesAlloc(roots.argSize());
    ((IAST) roots).forEach(r -> product.append(F.Subtract(s, r)));
    return engine.evaluate(product.oneIdentity1());
  }

  private static boolean isValues(IExpr expr) {
    return expr.isList() && !((IAST) expr).exists(x -> x.isList());
  }

  private static boolean isListMatrix(IExpr expr, int[] dims) {
    return expr.isList() && expr.argSize() == dims[0] && ((IAST) expr).forAll(row -> row.isList()
        && row.argSize() == dims[1] && ((IAST) row).forAll(x -> isValues(x)));
  }

  /** A model from an expression or a matrix of expressions in <code>s</code>. */
  private static Model modelOf(IExpr expr, IExpr s, IAST template, EvalEngine engine) {
    IAST matrix = expr.isMatrix(false) != null ? (IAST) expr : F.list(F.list(expr));
    Model model = new Model(matrix.argSize(), matrix.first().argSize(), s, template);
    for (int i = 0; i < model.rows(); i++) {
      for (int j = 0; j < model.cols(); j++) {
        IExpr element = matrix.getAST(i + 1).get(j + 1);
        if (element.isList()) {
          return null;
        }
        IExpr[] parts = elementParts(element, s, engine);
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
   * the normal form itself or <code>TransferFunctionModel({zeros, poles, gains}, s)</code>, with
   * options such as <code>SamplingPeriod-&gt;T</code>;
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
      if (NonlinearStateSpace.isModel(ast.arg1())) {
        IExpr linear = engine.evaluate(F.unaryAST1(S.StateSpaceModel, ast.arg1()));
        return linear.isAST(S.StateSpaceModel) && !NonlinearStateSpace.isModel(linear.first())
            ? ast.setAtCopy(1, linear)
            : F.NIL;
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
      Model model = zeroPoleModel(ast.arg1(), ast.arg2(), ast, engine);
      if (model == null) {
        model = modelOf(ast.arg1(), ast.arg2(), ast, engine);
      }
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

  /**
   * The matrices <code>{a, b, c, d, e}</code> of a <code>StateSpaceModel</code>, with
   * <code>null</code> for <code>e</code> if it is the identity.
   *
   * @return <code>null</code> if <code>expr</code> isn't such a model
   */
  static IAST[] matrices(IExpr expr) {
    final StateSpace ss = StateSpace.of(expr);
    return ss == null ? null : new IAST[] {ss.a, ss.b, ss.c, ss.d, ss.e};
  }

  /**
   * The ascending coefficients of the numerator and the denominator and the delay
   * <code>{tau}</code> of a model with one input and one output.
   *
   * @return <code>null</code> if <code>expr</code> isn't such a model or has other values than
   *         numbers
   */
  static double[][] numericElement(IExpr expr, EvalEngine engine) {
    java.util.List<NumericElement> elements = new java.util.ArrayList<>();
    if (!addElements(expr, elements, engine) || elements.size() != 1) {
      return null;
    }
    NumericElement element = elements.get(0);
    return new double[][] {element.num, element.den, {element.tau}};
  }

  /** Whether a model has a <code>SamplingPeriod</code> other than <code>None</code>. */
  static boolean isDiscrete(IAST model) {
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

  static IAST matrix(IExpr[][] entries, int cols) {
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
  static IAST identity(int n) {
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
    IExpr g = engine.evaluate(F.Plus(LinearAlgebraUtil.dotTogether(engine, ss.c, resolvent,
        ss.b), ss.d));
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
    if (ss.n > 0 && ss.e == null && ssm.first().has(x -> x.isInexactNumber(), false)) {
      return inexactTransferFunction(ssm, ss, var, engine);
    }
    IExpr g = transferMatrix(ss, var, engine);
    if (g.isNIL()) {
      return F.NIL;
    }
    IExpr det = ss.n == 0 ? F.C1 : engine.evaluate(F.Expand(F.Det(ss.pencil(var))));
    IASTAppendable template = F.ast(S.TransferFunctionModel);
    template.append(F.CEmptyList);
    template.append(var);
    // the variables with their operating values, which may stand before the options, are dropped
    template.appendArgs(ssm.rest().select(IExpr::isRuleAST));
    IAST nums = ((IAST) g).map(row -> ((IAST) row)
        .map(e -> engine.evaluate(F.Expand(F.Cancel(F.Together(F.Times(e, det)))))));
    if (nums.forAll(row -> ((IAST) row).forAll(e -> e.isPolynomial(var)))) {
      return template.setAtCopy(1, F.list(nums, det));
    }
    Model model = modelOf(g, var, template, engine);
    return model == null ? F.NIL : model.toExpr(engine);
  }

  /**
   * {@link #transferFunction(IAST, StateSpace, IExpr, EvalEngine)} for inexact matrices, whose common
   * factors can't be cancelled. The coefficients of the adjugate and of the characteristic polynomial
   * by the recurrence of Faddeev and Le Verrier: <code>m(1) = 1</code>,
   * <code>p(k) = -Tr(a.m(k))/k</code>, <code>m(k+1) = a.m(k) + p(k)</code>.
   */
  private static @AllowNIL IExpr inexactTransferFunction(IAST ssm, StateSpace ss, IExpr var,
      EvalEngine engine) {
    final int n = ss.n;
    final IAST one = identity(n);
    IExpr m = one;
    IASTAppendable det = F.PlusAlloc(n + 1);
    det.append(F.Power(var, F.ZZ(n)));
    final IExpr[] gains = new IExpr[n];
    for (int k = 1; k <= n; k++) {
      gains[k - 1] = LinearAlgebraUtil.dotTogether(engine, ss.c, m, ss.b);
      if (gains[k - 1].isMatrix(false) == null) {
        return F.NIL;
      }
      IExpr am = LinearAlgebraUtil.dotTogether(engine, ss.a, m);
      IExpr p = engine.evaluate(F.Times(F.QQ(-1L, k), F.Tr(am)));
      det.append(F.Times(p, F.Power(var, F.ZZ(n - k))));
      m = engine.evaluate(F.Plus(am, F.Times(p, one)));
      engine.checkTimeLimit();
    }
    final IExpr denominator = engine.evaluate(F.Expand(det));
    final int rows = ss.d.argSize();
    final int columns = ss.d.first().argSize();
    IAST nums = F.matrix((i, j) -> {
      IASTAppendable sum = F.PlusAlloc(n + 1);
      sum.append(F.Times(ss.d.getPart(i + 1, j + 1), denominator));
      for (int k = 1; k <= n; k++) {
        sum.append(F.Times(gains[k - 1].getAt(i + 1).getAt(j + 1), F.Power(var, F.ZZ(n - k))));
      }
      return engine.evaluate(F.Expand(sum));
    }, rows, columns);
    IASTAppendable result = F.ast(S.TransferFunctionModel);
    result.append(F.list(nums, denominator));
    result.append(var);
    result.appendArgs(ssm.rest().select(IExpr::isRuleAST));
    return result;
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
   * transfer-function model; <code>StateSpaceModel(model)</code> - the linear approximation of a
   * <code>NonlinearStateSpaceModel</code> or an <code>AffineStateSpaceModel</code> at the operating
   * values of its variables; <code>StateSpaceModel(equations, states, inputs, outputs, t)</code> -
   * the one of differential equations. A model applied to an argument is <code>Missing()</code>.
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
      if (ast.isAST1() && NonlinearStateSpace.isModel(arg1) || NonlinearStateSpace.isEquations(ast)) {
        return NonlinearStateSpace.linearized(ast, engine);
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
          block = engine.evaluate(controllability ? LinearAlgebraUtil.dotTogether(engine, a,
              block) : LinearAlgebraUtil.dotTogether(engine, block, a));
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
  static IAST roots(IExpr p, IExpr s, EvalEngine engine) {
    IASTAppendable result = F.ListAlloc();
    if (p.isFree(s)) {
      return result;
    }
    // square-free factors give the multiplicities; inexact coefficients are solved as they are
    IExpr factors = p.has(x -> x.isInexactNumber(), false) ? F.list(F.list(p, F.C1))
        : Algebra.squareFreeFactors(p, engine);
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
   * <code>OutputResponse(model, {u0, u1, ...})</code> is the list of the outputs of a sampled model
   * for the samples of its input, with several inputs for a list of their samples. The equations of
   * a <code>NonlinearStateSpaceModel</code> and an <code>AffineStateSpaceModel</code> are solved
   * numerically. <code>{model, x0}</code> is a state-space model with the states <code>x0</code> at
   * the start.
   */
  private static final class OutputResponse extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr system = ast.arg1();
      if (NonlinearStateSpace.isModel(system) || system.isList2()) {
        return NonlinearStateSpace.outputResponse(ast, engine);
      }
      if (ast.isAST2() && ast.arg2().isList()) {
        final IAST inputs = sampledInputs(ast.arg2());
        final IExpr outputs = inputs.isPresent() ? stateOutputs(system, inputs, engine) : F.NIL;
        if (outputs.isPresent()) {
          return outputs;
        }
      }
      if (system.isAST(S.StateSpaceModel)) {
        system = engine.evaluate(F.unaryAST1(S.TransferFunctionModel, system));
      }
      Model model = Model.of(system, engine);
      if (model == null) {
        return F.NIL;
      }
      boolean sampled = !model.samplingPeriod().equals(S.None);
      if (ast.isAST2() && !sampled && ast.arg2().isList()
          && !((IAST) ast.arg2()).exists(x -> !x.isNumericFunction() && !x.isList())) {
        // Cannot compute the response of a continuous-time system `1` to a discrete input sequence
        // `2`. ...
        return Errors.printMessage(S.OutputResponse, "cntd", F.list(ast.arg1(), ast.arg2()),
            engine);
      }
      if (ast.isAST2() || sampled) {
        return ast.isAST2() && sampled ? sampledResponse(model, ast.arg2(), engine) : F.NIL;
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
          // the model starts at rest at the time t0
          final IExpr t = spec.first();
          final IExpr start = t0 == 0.0 ? F.C0 : spec.second();
          IExpr exact = symbolicResponse(model, t0 == 0.0 ? inputs
              : inputs.map(u -> engine.evaluate(F.subst(u, t, F.Plus(t, start)))), t, engine);
          if (exact.isPresent()) {
            return t0 == 0.0 ? exact : engine.evaluate(F.subst(exact, t, F.Subtract(t, start)));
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
      return ARGS_2_3;
    }
  }

  /**
   * The list of the samples of every input, all of the same length, from this list or from the
   * samples of a single input.
   */
  private static @AllowNIL IAST sampledInputs(IExpr samples) {
    if (!samples.isList() || samples.argSize() == 0) {
      return F.NIL;
    }
    final IAST inputs = samples.first().isList() ? (IAST) samples : F.list(samples);
    return inputs.forAll(x -> x.isList() && x.argSize() == inputs.first().argSize()
        && !((IAST) x).exists(y -> y.isList())) ? inputs : F.NIL;
  }

  /**
   * The outputs of a sampled <code>StateSpaceModel</code> which starts at rest, by the steps
   * <code>y(k) = c.x(k) + d.u(k)</code>, <code>x(k+1) = a.x(k) + b.u(k)</code> of its states. The
   * recurrence of the transfer function isn't used, because a growing state which doesn't reach the
   * output is a common factor of it and amplifies the rounding errors.
   *
   * @param inputs one list of samples for every input; a sample may be an array
   * @return one list for every output, or {@link F#NIL} if <code>system</code> isn't a sampled model
   *         with matrices of its own, or doesn't have this number of inputs
   */
  static @AllowNIL IAST stateOutputs(IExpr system, IAST inputs, EvalEngine engine) {
    final StateSpace ss = StateSpace.of(system);
    if (ss == null || ss.e != null || !isDiscrete((IAST) system)
        || ss.d.first().argSize() != inputs.argSize()
        || system.first().has(x -> x.isAST(S.SystemsModelDelay), true)) {
      return F.NIL;
    }
    final boolean machine = system.first().has(x -> x.isMachineNumber(), false)
        || inputs.has(x -> x.isMachineNumber(), false);
    final IAST a = machine ? (IAST) engine.evalN(ss.a) : ss.a;
    final IAST b = machine ? (IAST) engine.evalN(ss.b) : ss.b;
    final IAST c = machine ? (IAST) engine.evalN(ss.c) : ss.c;
    final IAST d = machine ? (IAST) engine.evalN(ss.d) : ss.d;
    final IAST u = machine ? (IAST) engine.evalN(inputs) : inputs;
    final IExpr zero = machine ? F.CD0 : F.C0;
    final int length = u.first().argSize();
    final IExpr[] input = new IExpr[u.argSize()];
    IExpr[] state = new IExpr[ss.n];
    java.util.Arrays.fill(state, F.C0);
    final IASTAppendable[] outputs = new IASTAppendable[d.argSize()];
    for (int i = 0; i < outputs.length; i++) {
      outputs[i] = F.ListAlloc(length);
    }
    for (int k = 1; k <= length; k++) {
      engine.checkTimeLimit();
      for (int j = 0; j < input.length; j++) {
        input[j] = u.getAST(j + 1).get(k);
      }
      for (int i = 0; i < outputs.length; i++) {
        outputs[i].append(
            rowSum(ss.n == 0 ? F.CEmptyList : c.getAST(i + 1), state, d.getAST(i + 1), input, zero,
                engine));
      }
      final IExpr[] next = new IExpr[ss.n];
      for (int i = 0; i < next.length; i++) {
        next[i] = rowSum(a.getAST(i + 1), state, b.getAST(i + 1), input, zero, engine);
      }
      state = next;
    }
    final IASTAppendable result = F.ListAlloc(outputs.length);
    for (IASTAppendable output : outputs) {
      result.append(output);
    }
    return result;
  }

  /** The number of the states of a <code>StateSpaceModel</code>. */
  static int stateCount(IExpr system) {
    final StateSpace ss = StateSpace.of(system);
    return ss == null ? 0 : ss.n;
  }

  /** <code>row1.x + row2.u</code>, in the shape of <code>u</code>. */
  private static IExpr rowSum(IAST row1, IExpr[] x, IAST row2, IExpr[] u, IExpr zero,
      EvalEngine engine) {
    IASTAppendable sum = F.PlusAlloc(x.length + u.length + 1);
    for (int j = 0; j < x.length; j++) {
      if (!row1.get(j + 1).isZero() && !x[j].isZero()) {
        sum.append(F.Times(row1.get(j + 1), x[j]));
      }
    }
    for (int j = 0; j < u.length; j++) {
      if (!row2.get(j + 1).isZero()) {
        sum.append(F.Times(row2.get(j + 1), u[j]));
      }
    }
    if (sum.isEmpty()) {
      return u[0].isList() ? engine.evaluate(F.Times(zero, u[0])) : zero;
    }
    return engine.evaluate(sum.oneIdentity0());
  }

  /**
   * The outputs of a sampled model for the samples of its inputs: the sum over the inputs of the
   * recurrences of the elements.
   */
  private static @AllowNIL IExpr sampledResponse(Model model, IExpr samples, EvalEngine engine) {
    final IAST inputs = model.hasDelay() ? F.NIL : sampledInputs(samples);
    if (inputs.isNIL() || inputs.argSize() != model.cols()) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(model.rows());
    for (int i = 0; i < model.rows(); i++) {
      IASTAppendable sum = F.PlusAlloc(model.cols());
      for (int j = 0; j < model.cols(); j++) {
        IExpr filter = FilterDesign.RecurrenceFilter.coefficients(model.num[i][j], model.den[i][j],
            model.var, engine);
        if (filter.isNIL()) {
          return F.NIL;
        }
        sum.append(F.binaryAST2(S.RecurrenceFilter, filter, inputs.get(j + 1)));
      }
      result.append(engine.evaluate(sum.oneIdentity0()));
    }
    return result;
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
  static double[] rootModuli(double[] p) {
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

  /** The setting of the <code>Method</code> option or {@link F#NIL}. */
  private static @AllowNIL IExpr methodOption(IAST ast, int from) {
    for (int i = from; i < ast.size(); i++) {
      IExpr option = ast.get(i);
      if (option.isRuleAST() && option.first().equals(S.Method)) {
        return option.second();
      }
    }
    return F.NIL;
  }

  /** The conversion method of the <code>Method</code> option, <code>-1</code> if unknown. */
  private static int method(IAST ast, int from) {
    IExpr option = methodOption(ast, from);
    if (option.isPresent()) {
      String name = option.toString();
      return name.equals("BilinearTransform") ? BILINEAR
          : name.equals("ForwardRectangularRule") ? FORWARD
              : name.equals("BackwardRectangularRule") ? BACKWARD
                  : name.equals("ZeroOrderHold") ? ZERO_ORDER_HOLD
                      : name.equals("FirstOrderHold") ? FIRST_ORDER_HOLD
                          : name.equals("Automatic") ? BILINEAR : -1;
    }
    return BILINEAR;
  }

  /**
   * <code>ToDiscreteTimeModel(model, T, z)</code> and <code>ToContinuousTimeModel(model, s)</code>
   * by the bilinear transform (the default) or a rectangular rule. Each element is written as a
   * ratio of polynomials in the new variable by the substitution <code>old = a/b</code>, clearing
   * the power of <code>b</code> from numerator and denominator alike. The hold methods of
   * <code>ToDiscreteTimeModel</code> also take a <code>StateSpaceModel</code>.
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
      if (toDiscrete && ast.argSize() >= 2 && !ast.arg2().isRuleAST()) {
        int varPosition = ast.argSize() >= 3 && !ast.arg3().isRuleAST() ? 4 : 3;
        int method = method(ast, varPosition);
        if (method < 0) {
          IExpr name = methodOption(ast, varPosition);
          if (!name.isString() || !name.toString().equals("ZeroPoleMapping")) {
            // The method `1` is not "ZeroOrderHold", "FirstOrderHold", ...
            return Errors.printMessage(ast.topHead(), "method", F.list(name), engine);
          }
          IExpr var = varPosition == 4 ? ast.arg3() : S.z;
          return var.isVariable() ? zeroPoleMapping(system, ast.arg2(), var, engine) : F.NIL;
        }
        if (method >= ZERO_ORDER_HOLD || system.isAST(S.StateSpaceModel)) {
          IExpr var = varPosition == 4 ? ast.arg3() : S.z;
          return var.isVariable() ? hold(system, ast.arg2(), var, method, engine) : F.NIL;
        }
      }
      if (!toDiscrete && system.isAST(S.StateSpaceModel)) {
        return continuous((IAST) system, method(ast, 2), engine);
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
      if (!var.isVariable() || method < 0 || method >= ZERO_ORDER_HOLD) {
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
      Model result = new Model(model.rows(), model.cols(), var,
          sampledTemplate(model, toDiscrete ? period : S.None, var));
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

    /**
     * The sampled model whose output at the samples is that of the continuous model for an input
     * which is constant or linear between the samples. The matrices are blocks of the exponential of
     * <code>{{a, b, 0}, {0, 0, 1}, {0, 0, 0}}*period</code>, with the entry <code>1</code> not
     * multiplied. For a state-space model also the other methods, see
     * {@link #rule(StateSpace, IExpr, int, EvalEngine)}.
     */
    private static @AllowNIL IExpr hold(IExpr system, IExpr period, IExpr var, int method,
        EvalEngine engine) {
      if (system.isAST(S.TransferFunctionModel)) {
        return holdElements(system, period, var, method, engine);
      }
      final StateSpace ss = StateSpace.of(system);
      if (ss == null || ss.e != null || isDiscrete((IAST) system) || period.equals(S.None)) {
        return F.NIL;
      }
      final int n = ss.n;
      final IExpr discrete;
      if (n == 0) {
        discrete = system.first();
      } else if (method < ZERO_ORDER_HOLD) {
        discrete = rule(ss, period, method, engine);
      } else {
        final int m = ss.b.first().argSize();
        final int size = n + (method == FIRST_ORDER_HOLD ? 2 : 1) * m;
        IExpr[][] block = zeros(size, size);
        for (int i = 0; i < n; i++) {
          for (int j = 0; j < n; j++) {
            block[i][j] = F.Times(period, ss.a.getPart(i + 1, j + 1));
          }
          for (int j = 0; j < m; j++) {
            block[i][n + j] = F.Times(period, ss.b.getPart(i + 1, j + 1));
          }
        }
        for (int i = n; i + m < size; i++) {
          block[i][i + m] = F.C1;
        }
        IExpr exp = matrixExp(matrix(block, size), engine);
        if (exp.isNIL()) {
          return F.NIL;
        }
        IExpr phi = part(exp, n, 1, n, engine);
        IExpr gamma = part(exp, n, n + 1, n + m, engine);
        IExpr b = gamma;
        IExpr d = ss.d;
        if (method == FIRST_ORDER_HOLD) {
          IExpr ramp = part(exp, n, n + m + 1, n + 2 * m, engine);
          b = engine.evaluate(F.Plus(gamma, F.Times(F.CN1, ramp),
              LinearAlgebraUtil.dotTogether(engine, phi, ramp)));
          d = engine.evaluate(F.Plus(d, LinearAlgebraUtil.dotTogether(engine, ss.c, ramp)));
        }
        discrete = F.List(phi, b, ss.c, d);
      }
      if (discrete.isNIL()) {
        return F.NIL;
      }
      IASTAppendable result = F.ast(S.StateSpaceModel);
      result.append(discrete);
      for (int i = 2; i < system.size(); i++) {
        IExpr option = ((IAST) system).get(i);
        if (!option.isRuleAST() || !option.first().equals(S.SamplingPeriod)) {
          result.append(option);
        }
      }
      result.append(F.Rule(S.SamplingPeriod, period));
      return result;
    }

    /**
     * {@link #hold(IExpr, IExpr, IExpr, int, EvalEngine)} for the elements of a transfer function, each
     * of them on its own: the poles of a common state-space model would belong to all elements.
     */
    private static @AllowNIL IExpr holdElements(IExpr system, IExpr period, IExpr var, int method,
        EvalEngine engine) {
      final Model model = Model.of(system, engine);
      if (model == null || model.hasDelay() || !model.samplingPeriod().equals(S.None)
          || period.equals(S.None)) {
        return F.NIL;
      }
      final Model result =
          new Model(model.rows(), model.cols(), var, sampledTemplate(model, period, var));
      for (int i = 0; i < model.rows(); i++) {
        for (int j = 0; j < model.cols(); j++) {
          Model element = new Model(1, 1, model.var,
              F.binaryAST2(S.TransferFunctionModel, F.CEmptyList, model.var));
          element.num[0][0] = model.num[i][j];
          element.den[0][0] = model.den[i][j];
          element.delay[0][0] = F.C0;
          final IExpr stateSpace = realization(element, engine);
          final IExpr sampled = stateSpace.isPresent() //
              ? hold(stateSpace, period, var, method, engine)
              : F.NIL;
          final StateSpace ss = StateSpace.of(sampled);
          if (ss == null) {
            return F.NIL;
          }
          final Model converted =
              Model.of(transferFunction((IAST) sampled, ss, var, engine), engine);
          if (converted == null) {
            return F.NIL;
          }
          result.num[i][j] = converted.num[0][0];
          result.den[i][j] = converted.den[0][0];
          result.delay[i][j] = F.C0;
        }
      }
      return result.toExpr(engine);
    }

    /** The variable and the options of <code>model</code> with the sampling period. */
    private static IAST sampledTemplate(Model model, IExpr period, IExpr var) {
      IASTAppendable template = F.ast(S.TransferFunctionModel);
      template.append(F.CEmptyList);
      template.append(var);
      for (int i = 3; i < model.template.size(); i++) {
        IExpr option = model.template.get(i);
        if (!option.isRuleAST() || !option.first().equals(S.SamplingPeriod)) {
          template.append(option);
        }
      }
      template.append(F.Rule(S.SamplingPeriod, period));
      return template;
    }

    /**
     * The matrices of the sampled model by the bilinear transform or a rectangular rule: with
     * <code>m = Inverse(1 - a*t)</code>, where <code>t</code> is the period or, for the bilinear
     * transform, half of it, the implicit rules are
     * <code>{m, period*m.b, c.m, t*c.m.b + d}</code> and
     * <code>{m.(1 + a*t), m.b, period*c.m, t*c.m.b + d}</code>.
     */
    private static @AllowNIL IExpr rule(StateSpace ss, IExpr period, int method,
        EvalEngine engine) {
      final IAST one = identity(ss.n);
      if (method == FORWARD) {
        return engine.evaluate(F.List(F.Plus(one, F.Times(period, ss.a)), F.Times(period, ss.b),
            ss.c, ss.d));
      }
      final boolean bilinear = method == BILINEAR;
      final IExpr t = bilinear ? F.Times(F.C1D2, period) : period;
      IExpr m = engine.evaluate(F.Inverse(F.Subtract(one, F.Times(t, ss.a))));
      if (m.isMatrix(false) == null) {
        return F.NIL;
      }
      IExpr mb = LinearAlgebraUtil.dotTogether(engine, m, ss.b);
      IExpr cm = LinearAlgebraUtil.dotTogether(engine, ss.c, m);
      IExpr d = F.Plus(F.Times(t, LinearAlgebraUtil.dotTogether(engine, ss.c, mb)), ss.d);
      return engine.evaluate(bilinear
          ? F.List(LinearAlgebraUtil.dotTogether(engine, m, F.Plus(one, F.Times(t, ss.a))), mb,
              F.Times(period, cm), d)
          : F.List(m, F.Times(period, mb), cm, d));
    }

    /** The continuous state-space model with the sampled model <code>system</code>. */
    private static @AllowNIL IExpr continuous(IAST system, int method, EvalEngine engine) {
      final StateSpace ss = StateSpace.of(system);
      if (ss == null || ss.e != null || ss.n == 0 || method < 0 || method >= ZERO_ORDER_HOLD) {
        return F.NIL;
      }
      IExpr period = F.NIL;
      IASTAppendable result = F.ast(S.StateSpaceModel);
      result.append(F.C0);
      for (int i = 2; i < system.size(); i++) {
        IExpr option = system.get(i);
        if (option.isRuleAST() && option.first().equals(S.SamplingPeriod)) {
          period = option.second();
        } else {
          result.append(option);
        }
      }
      if (period.isNIL() || period.equals(S.None)) {
        return F.NIL;
      }
      result.append(F.Rule(S.SamplingPeriod, S.None));
      final IAST one = identity(ss.n);
      final IExpr rate = F.Power(period, F.CN1);
      if (method == FORWARD) {
        result.set(1, engine.evaluate(F.List(F.Times(rate, F.Subtract(ss.a, one)),
            F.Times(rate, ss.b), ss.c, ss.d)));
        return result;
      }
      final boolean bilinear = method == BILINEAR;
      IExpr m = engine.evaluate(F.Inverse(bilinear ? F.Plus(ss.a, one) : ss.a));
      if (m.isMatrix(false) == null) {
        return F.NIL;
      }
      final IExpr factor = bilinear ? F.Times(F.C2, rate) : rate;
      result.set(1, engine.evaluate(F.List( //
          F.Times(factor, bilinear ? LinearAlgebraUtil.dotTogether(engine, m, F.Subtract(ss.a,
              one)) : F.Subtract(one, m)),
          F.Times(bilinear ? F.C2 : rate, LinearAlgebraUtil.dotTogether(engine, m, ss.b)), //
          bilinear ? F.Times(factor, LinearAlgebraUtil.dotTogether(engine, ss.c, m)) :
              LinearAlgebraUtil.dotTogether(engine, ss.c, m),
          F.Subtract(ss.d, LinearAlgebraUtil.dotTogether(engine, ss.c, m, ss.b)))));
      return result;
    }

    /**
     * The sampled model with the zeros and poles <code>E^(r*period)</code> of those of the continuous
     * model. The gain keeps the value at the frequency <code>0</code> or, for an element with a zero
     * or pole there, the magnitude at the frequency <code>1</code>. An element <code>0</code> stays.
     */
    private static @AllowNIL IExpr zeroPoleMapping(IExpr system, IExpr period, IExpr var,
        EvalEngine engine) {
      Model model = system.isAST(S.TransferFunctionModel) ? Model.of(system, engine) : null;
      if (model == null || model.hasDelay() || !model.samplingPeriod().equals(S.None)
          || period.equals(S.None)) {
        return F.NIL;
      }
      Model result =
          new Model(model.rows(), model.cols(), var, sampledTemplate(model, period, var));
      for (int i = 0; i < model.rows(); i++) {
        for (int j = 0; j < model.cols(); j++) {
          final IExpr num = model.num[i][j];
          final IExpr den = model.den[i][j];
          result.delay[i][j] = F.C0;
          if (num.isPossibleZero(true)) {
            result.num[i][j] = F.C0;
            result.den[i][j] = F.C1;
            continue;
          }
          IAST zeros = roots(num, model.var, engine);
          IAST poles = roots(den, model.var, engine);
          if (zeros == null || poles == null) {
            return F.NIL;
          }
          final boolean atZero = zeros.exists(r -> r.isZero()) || poles.exists(r -> r.isZero());
          final IExpr frequency = atZero ? F.CI : F.C0;
          final IExpr denValue = engine.evaluate(F.subst(den, model.var, frequency));
          final IExpr numValue = engine.evaluate(F.subst(num, model.var, frequency));
          if (denValue.isPossibleZero(true) || numValue.isPossibleZero(true)) {
            return F.NIL;
          }
          IExpr zeroFactors = linearFactors(mapped(zeros, period, engine), var, engine);
          IExpr poleFactors = linearFactors(mapped(poles, period, engine), var, engine);
          final IExpr point = atZero ? F.Exp(F.Times(F.CI, period)) : F.C1;
          IExpr gain = F.Times(numValue, F.Power(denValue, F.CN1), F.subst(poleFactors, var, point),
              F.Power(F.subst(zeroFactors, var, point), F.CN1));
          if (atZero) {
            IExpr lead = F.Divide(F.Coefficient(num, model.var, F.Exponent(num, model.var)),
                F.Coefficient(den, model.var, F.Exponent(den, model.var)));
            gain = F.Times(F.Sign(lead), F.Abs(gain));
          }
          gain = engine.evaluate(gain);
          if (gain.isInexactNumber()) {
            gain = engine.evaluate(F.Chop(gain));
          }
          result.num[i][j] = F.Times(gain, zeroFactors);
          result.den[i][j] = poleFactors;
        }
      }
      return result.toExpr(engine);
    }

    private static IAST mapped(IAST roots, IExpr period, EvalEngine engine) {
      return roots.map(r -> engine.evaluate(F.Exp(F.Times(r, period))));
    }

    private static @AllowNIL IExpr matrixExp(IExpr matrix, EvalEngine engine) {
      IExpr exp = engine.evaluate(F.MatrixExp(matrix));
      return exp.isMatrix(false) == null ? F.NIL : exp;
    }

    /** The first <code>rows</code> rows of the columns <code>from</code> to <code>to</code>. */
    private static IExpr part(IExpr matrix, int rows, int from, int to, EvalEngine engine) {
      return engine.evaluate(
          F.Part(matrix, F.Span(F.C1, F.ZZ(rows)), F.Span(F.ZZ(from), F.ZZ(to))));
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
  static final class NumericElement {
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

  static final class FrequencyResponsePlot extends AbstractFunctionEvaluator {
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

    static IExpr listPlot(ISymbol head, IAST data, IAST options, EvalEngine engine) {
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

  /** The element of a transfer-function model with one input and one output. */
  static final class Element {
    final IExpr num;
    final IExpr den;
    final IExpr delay;
    final IExpr var;
    final IExpr period;

    private Element(Model model) {
      num = model.num[0][0];
      den = model.den[0][0];
      delay = model.delay[0][0];
      var = model.var;
      period = model.samplingPeriod();
    }

    /** The element, <code>null</code> if <code>expr</code> isn't such a model. */
    static Element of(IExpr expr, EvalEngine engine) {
      Model model = Model.of(expr, engine);
      return model == null || model.rows() != 1 || model.cols() != 1 ? null : new Element(model);
    }
  }

  /** Add the numeric elements of a model; <code>false</code> if it has a non-numeric one. */
  static boolean addElements(IExpr expr, java.util.List<NumericElement> elements,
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
  static double[] automaticRange(java.util.List<NumericElement> elements) {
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
  static IExpr samplingPeriodOf(IAST model) {
    for (int i = 2; i < model.size(); i++) {
      IExpr option = model.get(i);
      if (option.isRuleAST() && option.first().equals(S.SamplingPeriod)) {
        return option.second();
      }
    }
    return S.None;
  }

  /** A matrix with its dimensions; a matrix with no rows still knows its number of columns. */
  static final class Block {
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

    /** The block of a matrix expression, <code>null</code> if it isn't one. */
    static Block of(IExpr m) {
      int[] dimensions = m.isList() ? m.isMatrix(false) : null;
      return dimensions == null ? null : of((IAST) m.normal(false), dimensions[0], dimensions[1]);
    }

    Block transpose() {
      Block result = zero(cols, rows);
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          result.e[j][i] = e[i][j];
        }
      }
      return result;
    }

    /** The columns with the given numbers, which start at 1. */
    Block columns(int[] numbers) {
      return transpose().rows(numbers).transpose();
    }

    /** The rows with the given numbers, which start at 1. */
    Block rows(int[] numbers) {
      Block result = zero(numbers.length, cols);
      for (int i = 0; i < numbers.length; i++) {
        result.e[i] = e[numbers[i] - 1].clone();
      }
      return result;
    }

    Block map(java.util.function.UnaryOperator<IExpr> function) {
      Block result = zero(rows, cols);
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          result.e[i][j] = function.apply(e[i][j]);
        }
      }
      return result;
    }

    boolean has(java.util.function.Predicate<IExpr> predicate) {
      for (IExpr[] row : e) {
        for (IExpr x : row) {
          if (x.has(predicate, true)) {
            return true;
          }
        }
      }
      return false;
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
          result = LinearAlgebraUtil.dotTogether(engine, g2, g1);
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
              engine.evaluate(F.Inverse(F.Plus(identity(d1[0]),
                  LinearAlgebraUtil.dotTogether(engine, g1, g2))));
          if (inverse.isMatrix(false) == null) {
            return F.NIL;
          }
          result = LinearAlgebraUtil.dotTogether(engine, inverse, g1);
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
