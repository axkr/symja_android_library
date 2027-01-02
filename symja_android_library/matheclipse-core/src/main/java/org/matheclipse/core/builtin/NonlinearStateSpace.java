package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.FormalSymbol;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * State-space models whose equations need not be linear: {@link S#NonlinearStateSpaceModel}
 * <code>x' = f(x, u), y = g(x, u)</code> and {@link S#AffineStateSpaceModel}
 * <code>x' = a(x) + b(x).u, y = c(x) + d(x).u</code>, their linear approximation and their response
 * to an input.
 */
final class NonlinearStateSpace {

  static void initialize() {
    S.NonlinearStateSpaceModel.setEvaluator(new ModelEvaluator(S.NonlinearStateSpaceModel));
    S.AffineStateSpaceModel.setEvaluator(new ModelEvaluator(S.AffineStateSpaceModel));
  }

  /** The variables <code>{{v1, v10}, v2, ...}</code> of a model with their operating values. */
  private static final class Variables {
    final IExpr[] names;
    /** The operating values, <code>null</code> where none is given. */
    final IExpr[] values;
    /** The symbols which stand for the variables in the equations of a {@link NonlinearModel}. */
    final ISymbol[] symbols;

    Variables(IExpr[] names, IExpr[] values, String letter) {
      this.names = names;
      this.values = values;
      this.symbols = new ISymbol[names.length];
      for (int i = 0; i < names.length; i++) {
        symbols[i] = F.Dummy(letter + (i + 1));
      }
    }

    /** The variables of a specification, <code>null</code> if it isn't one. */
    static Variables of(IExpr specification, String letter) {
      IAST list = specification.makeList();
      IExpr[] names = new IExpr[list.argSize()];
      IExpr[] values = new IExpr[names.length];
      for (int i = 0; i < names.length; i++) {
        IExpr element = list.get(i + 1);
        if (element.isList2()) {
          names[i] = element.first();
          values[i] = element.second();
        } else {
          names[i] = element;
        }
        if (!isName(names[i]) || Arrays.asList(names).subList(0, i).contains(names[i])) {
          return null;
        }
      }
      return new Variables(names, values, letter);
    }

    /** The names <code>Subscript(letter, 1), ...</code> with a formal symbol. */
    static Variables numbered(String letter, int count) {
      IExpr[] names = new IExpr[count];
      ISymbol symbol = FormalSymbol.ofPlainName(letter);
      Arrays.setAll(names, i -> F.binaryAST2(S.Subscript, symbol, F.ZZ(i + 1)));
      return new Variables(names, new IExpr[count], letter);
    }

    /** A symbol, or an expression such as <code>x(t)</code>. */
    private static boolean isName(IExpr expr) {
      return expr.isVariable() || expr.isAST() && !expr.isList() && !expr.isRuleAST()
          && !expr.isNumericFunction() && !expr.isPlusTimesPower();
    }

    int size() {
      return names.length;
    }

    boolean hasValues() {
      return Arrays.stream(values).anyMatch(v -> v != null);
    }

    IExpr value(int i) {
      return values[i] == null ? F.C0 : values[i];
    }

    IAST specification() {
      return F.mapRange(0, size(),
          i -> values[i] == null ? names[i] : F.List(names[i], values[i]));
    }

    IAST list() {
      return F.mapRange(0, size(), i -> symbols[i]);
    }

    private IExpr replaced(IExpr expr, java.util.function.IntFunction<IExpr> from,
        java.util.function.IntFunction<IExpr> to) {
      Map<IExpr, IExpr> map = new LinkedHashMap<>();
      for (int i = 0; i < size(); i++) {
        map.put(from.apply(i), to.apply(i));
      }
      return F.subst(expr, map);
    }

    IExpr toSymbols(IExpr expr) {
      return replaced(expr, i -> names[i], i -> symbols[i]);
    }

    IExpr toNames(IExpr expr) {
      return replaced(expr, i -> symbols[i], i -> names[i]);
    }

    IExpr atValues(IExpr expr) {
      return replaced(expr, i -> symbols[i], this::value);
    }

    /** The functions with other expressions in place of the symbols. */
    IAST withSymbols(IAST functions, IExpr[] expressions, EvalEngine engine) {
      return functions
          .map(e -> engine.evaluate(replaced(e, i -> symbols[i], i -> expressions[i])));
    }

    /** An expression in the symbols of other variables, in the symbols of these. */
    IExpr fromSymbolsOf(Variables other, IExpr expr) {
      return replaced(expr, i -> other.symbols[i], i -> symbols[i]);
    }

    private Variables(IExpr[] names, IExpr[] values, ISymbol[] symbols) {
      this.names = names;
      this.values = values;
      this.symbols = symbols;
    }

    Variables withValues(IExpr[] newValues) {
      return new Variables(names, newValues, symbols);
    }

    /** The variables with the given numbers, which start at 1. */
    Variables select(int[] numbers) {
      return new Variables(Arrays.stream(numbers).mapToObj(i -> names[i - 1]).toArray(IExpr[]::new),
          Arrays.stream(numbers).mapToObj(i -> values[i - 1]).toArray(IExpr[]::new),
          Arrays.stream(numbers).mapToObj(i -> symbols[i - 1]).toArray(ISymbol[]::new));
    }

    Variables joined(Variables other) {
      return new Variables(concat(names, other.names), concat(values, other.values),
          concat(symbols, other.symbols));
    }

    private static <T> T[] concat(T[] a, T[] b) {
      T[] result = Arrays.copyOf(a, a.length + b.length);
      System.arraycopy(b, 0, result, a.length, b.length);
      return result;
    }

    /** These variables with symbols of their own, and with new names if one is used already. */
    Variables distinctFrom(Variables others) {
      boolean isUsed = Arrays.stream(names).anyMatch(Arrays.asList(others.names)::contains);
      return new Variables(isUsed ? numbered("z", size()).names : names, values, "z");
    }

    /** The estimates of these variables. */
    Variables estimates() {
      return new Variables(
          Arrays.stream(names).map(x -> F.unaryAST1(S.OverHat, x)).toArray(IExpr[]::new), values,
          "z");
    }

    boolean isFreeOf(IExpr expr) {
      return Arrays.stream(symbols).allMatch(s -> expr.isFree(s));
    }
  }

  /** The equations <code>x' = f(x, u), y = g(x, u)</code>. */
  private static final class NonlinearModel {
    final IAST f;
    final IAST g;
    final Variables x;
    final Variables u;
    final IAST options;

    /** @param f the right-hand sides, in the symbols of the variables */
    NonlinearModel(IAST f, IAST g, Variables x, Variables u, IAST options) {
      this.f = f;
      this.g = g;
      this.x = x;
      this.u = u;
      this.options = options;
    }

    /** The model of any state-space model, <code>null</code> if <code>expr</code> isn't one. */
    static NonlinearModel of(IExpr expr, EvalEngine engine) {
      if (expr.isAST(S.NonlinearStateSpaceModel) && expr.argSize() >= 3) {
        return ofFunctions((IAST) expr);
      }
      if (expr.isAST(S.AffineStateSpaceModel) && expr.argSize() >= 2) {
        return ofAffine((IAST) expr, engine);
      }
      return expr.isAST(S.StateSpaceModel) ? ofMatrices((IAST) expr, engine) : null;
    }

    private static NonlinearModel ofFunctions(IAST model) {
      IExpr equations = model.arg1();
      if (!equations.isList2() || !equations.first().isList() || !equations.second().isList()) {
        return null;
      }
      Variables x = Variables.of(model.arg2(), "x");
      Variables u = Variables.of(model.arg3(), "u");
      if (x == null || u == null || equations.first().argSize() != x.size()) {
        return null;
      }
      return new NonlinearModel((IAST) u.toSymbols(x.toSymbols(equations.first())),
          (IAST) u.toSymbols(x.toSymbols(equations.second())), x, u, options(model));
    }

    private static NonlinearModel ofAffine(IAST model, EvalEngine engine) {
      IExpr functions = model.arg1();
      Variables x = Variables.of(model.arg2(), "x");
      if (!functions.isList() || functions.argSize() < 2 || functions.argSize() > 4 || x == null
          || !functions.first().isList() || functions.first().argSize() != x.size()) {
        return null;
      }
      IAST list = (IAST) functions;
      int n = x.size();
      IExpr c = list.argSize() >= 3 ? list.arg3() : F.mapRange(0, n, i -> x.names[i]);
      IExpr d = list.argSize() >= 4 ? list.arg4() : F.NIL;
      int[] db = list.arg2().isMatrix(false);
      int[] dd = d.isPresent() ? d.isMatrix(false) : null;
      int m = db != null ? db[1] : dd != null ? dd[1] : -1;
      if (!c.isList() || m < 0 || (n == 0 ? !list.arg2().isEmptyList() : db == null || db[0] != n)
          || d.isPresent() && (dd == null || dd[0] != c.argSize() || dd[1] != m)) {
        return null;
      }
      Variables u = model.argSize() >= 3 && !model.arg3().isRuleAST()
          ? Variables.of(model.arg3(), "u")
          : Variables.numbered("u", m);
      if (u == null || u.size() != m) {
        return null;
      }
      return new NonlinearModel(sum(x.toSymbols(list.arg1()), x.toSymbols(list.arg2()), u, engine),
          sum(x.toSymbols(c), d.isPresent() ? x.toSymbols(d) : F.NIL, u, engine), x, u,
          options(model));
    }

    private static NonlinearModel ofMatrices(IAST model, EvalEngine engine) {
      IAST[] matrices = ControlSystems.matrices(model);
      if (matrices == null || model.has(v -> v.isAST(S.SystemsModelDelay), true)) {
        return null;
      }
      IAST a = matrices[0];
      IAST b = matrices[1];
      if (matrices[4] != null) {
        IExpr inverse = engine.evaluate(F.Inverse(matrices[4]));
        if (!inverse.isList()) {
          return null;
        }
        a = (IAST) LinearAlgebraUtil.dotTogether(engine, inverse, a);
        b = (IAST) LinearAlgebraUtil.dotTogether(engine, inverse, b);
      }
      Variables x = Variables.numbered("x", a.argSize());
      Variables u = Variables.numbered("u", matrices[3].first().argSize());
      return new NonlinearModel(linear(a, x, b, u, engine),
          linear(matrices[2], x, matrices[3], u, engine), x, u, options(model));
    }

    private static IAST linear(IAST a, Variables x, IAST b, Variables u, EvalEngine engine) {
      return F.mapRange(1, Math.max(a.size(), b.size()), i -> {
        IASTAppendable sum = F.PlusAlloc(x.size() + u.size());
        for (int j = 0; j < x.size(); j++) {
          sum.append(F.Times(a.getAST(i).get(j + 1), x.symbols[j]));
        }
        for (int j = 0; j < u.size(); j++) {
          sum.append(F.Times(b.getAST(i).get(j + 1), u.symbols[j]));
        }
        return engine.evaluate(sum);
      });
    }

    /** <code>a + b.u</code>, where <code>b</code> may be {@link F#NIL}. */
    private static IAST sum(IExpr a, IExpr b, Variables u, EvalEngine engine) {
      return F.mapRange(1, a.size(), i -> {
        IASTAppendable sum = F.PlusAlloc(u.size() + 1);
        sum.append(((IAST) a).get(i));
        for (int j = 0; j < u.size() && b.isPresent(); j++) {
          sum.append(F.Times(((IAST) b).getAST(i).get(j + 1), u.symbols[j]));
        }
        return engine.evaluate(sum);
      });
    }

    /**
     * The model of differential equations.
     *
     * @param ast <code>head(equations, states, inputs, outputs, t, options...)</code>
     * @return <code>null</code> if they can't be solved for the derivatives of the states
     */
    static NonlinearModel ofEquations(IAST ast, EvalEngine engine) {
      IExpr t = ast.get(5);
      Variables given = Variables.of(ast.arg2(), "x");
      Variables u = Variables.of(ast.arg3(), "u");
      if (given == null || u == null) {
        return null;
      }
      IAST equations = ast.arg1().isAnd() ? (IAST) ast.arg1() : ast.arg1().makeList();
      Map<IExpr, Integer> orders = new LinkedHashMap<>();
      equations.forEach(e -> collect(e, t, orders));
      IAST outputs = ast.arg4().makeList();
      outputs.forEach(e -> collect(e, t, orders));
      for (IExpr input : u.names) {
        IExpr function = functionOf(input, t);
        if (function.isPresent()) {
          orders.putIfAbsent(function, 0);
        }
      }
      // the names of the functions stand for their values
      equations = equations.map(e -> atTime(e, t, orders));
      outputs = outputs.map(e -> atTime(e, t, orders));
      List<IExpr> states = new ArrayList<>();
      Map<IExpr, IExpr> values = new LinkedHashMap<>();
      for (int i = 0; i < given.size(); i++) {
        IExpr function = functionOf(given.names[i], t);
        int order = orderOf(given.names[i], t);
        if (function.isNIL() || order >= orders.getOrDefault(function, 0)) {
          return null;
        }
        IExpr name = derivative(function, order, t);
        if (!states.contains(name)) {
          states.add(name);
        }
        if (given.values[i] != null) {
          values.put(name, given.values[i]);
        }
      }
      // the states of a function are the derivatives below the highest one; each missing one follows
      // the derivative before it
      for (IExpr name : List.copyOf(states)) {
        IExpr function = functionOf(name, t);
        for (int k = 0; k < orders.get(function); k++) {
          IExpr state = derivative(function, k, t);
          if (!states.contains(state)) {
            states.add(k == 0 ? states.indexOf(name)
                : states.indexOf(derivative(function, k - 1, t)) + 1, state);
          }
        }
      }
      Variables x = new Variables(states.toArray(IExpr[]::new),
          states.stream().map(values::get).toArray(IExpr[]::new), "x");
      for (int i = 0; i < u.size(); i++) {
        IExpr function = functionOf(u.names[i], t);
        if (function.isNIL() || orders.getOrDefault(function, 0) > 0
            || orderOf(u.names[i], t) > 0) {
          return null;
        }
        u.names[i] = derivative(function, 0, t);
      }
      return solve(ast, equations, outputs, orders, x, u, t, engine);
    }

    private static NonlinearModel solve(IAST ast, IAST equations, IAST outputs,
        Map<IExpr, Integer> orders, Variables x, Variables u, IExpr t, EvalEngine engine) {
      // the highest derivatives, and the variables which are neither states nor inputs
      List<IExpr> known = new ArrayList<>(Arrays.asList(x.names));
      known.addAll(Arrays.asList(u.names));
      List<IExpr> unknown = new ArrayList<>();
      orders.forEach((function, order) -> {
        IExpr highest = derivative(function, order, t);
        if (!known.contains(highest)) {
          unknown.add(highest);
        }
      });
      Variables v = new Variables(unknown.toArray(IExpr[]::new), new IExpr[unknown.size()], "v");
      IExpr system = v.toSymbols(u.toSymbols(x.toSymbols(equations.apply(S.List))));
      if (v.size() > 0 && equations.argSize() != v.size() || !isAutonomous(system, t)
          || !((IAST) system).forAll(IExpr::isEqual)) {
        return null;
      }
      IExpr solutions = v.size() == 0 ? F.List(F.CEmptyList)
          : engine.evaluate(F.Solve(system, v.list()));
      if (!solutions.isList1() || !solutions.first().isList()
          || solutions.first().argSize() != v.size()) {
        return null;
      }
      IAST rules = (IAST) solutions.first();
      IASTAppendable f = F.ListAlloc(x.size());
      for (int i = 0; i < x.size(); i++) {
        IExpr rate =
            derivative(functionOf(x.names[i], t), orderOf(x.names[i], t) + 1, t);
        f.append(engine.evaluate(F.ReplaceAll(v.toSymbols(x.toSymbols(rate)), rules)));
      }
      IExpr g = engine
          .evaluate(F.ReplaceAll(v.toSymbols(u.toSymbols(x.toSymbols(outputs))), rules));
      if (!g.isList() || !isAutonomous(F.List(f, g), t) || !v.list().forAll(s -> g.isFree(s))) {
        return null;
      }
      IASTAppendable options = F.ListAlloc();
      options.appendArgs(6, ast.size(), i -> ast.get(i));
      return new NonlinearModel(f, (IAST) g, x, u, options);
    }

    private static boolean isAutonomous(IExpr expr, IExpr t) {
      return expr.isFree(t);
    }

    /** Collect the functions of <code>t</code> with the highest order of their derivatives. */
    private static void collect(IExpr expr, IExpr t, Map<IExpr, Integer> orders) {
      if (expr.isAST1() && expr.first().equals(t)) {
        IExpr function = functionOf(expr, t);
        if (function.isPresent()) {
          orders.merge(function, orderOf(expr, t), Math::max);
          return;
        }
      }
      if (expr.isAST()) {
        ((IAST) expr).forEach(x -> collect(x, t, orders));
      }
    }

    /** Replace the name <code>x</code> of a function by its value <code>x(t)</code>. */
    private static IExpr atTime(IExpr expr, IExpr t, Map<IExpr, Integer> orders) {
      if (orders.containsKey(expr)) {
        return derivative(expr, 0, t);
      }
      if (!expr.isAST() || expr.isAST1() && expr.first().equals(t)) {
        return expr;
      }
      return ((IAST) expr).map(e -> atTime(e, t, orders));
    }

    /** <code>x</code> of <code>x</code>, <code>x(t)</code> and <code>x'(t)</code>. */
    private static @AllowNIL IExpr functionOf(IExpr expr, IExpr t) {
      if (expr.isAST1() && expr.first().equals(t)) {
        IExpr head = expr.head();
        if (head.isAST1() && head.head().isAST(S.Derivative, 2)
            && head.head().first().toIntDefault() >= 0) {
          head = head.first();
        }
        boolean isFunction = head.isSymbol() && !head.isBuiltInSymbol()
            || head.isAST() && !head.head().isAST(S.Derivative);
        return isFunction ? head : F.NIL;
      }
      return expr.isVariable() && !expr.equals(t) ? expr : F.NIL;
    }

    private static int orderOf(IExpr expr, IExpr t) {
      boolean isDerivative = expr.isAST1() && expr.first().equals(t) && expr.head().isAST1()
          && expr.head().head().isAST(S.Derivative, 2);
      return isDerivative ? expr.head().head().first().toIntDefault() : 0;
    }

    private static IExpr derivative(IExpr function, int order, IExpr t) {
      return order == 0 ? F.unaryAST1(function, t)
          : F.unaryAST1(F.unaryAST1(F.Derivative(F.ZZ(order)), function), t);
    }

    private static IAST options(IAST model) {
      return model.select(IExpr::isRuleAST).apply(S.List);
    }

    IExpr withOptions(IASTAppendable model) {
      model.appendArgs(options);
      return model;
    }

    /** The model as a <code>NonlinearStateSpaceModel</code>. */
    IExpr toNonlinear() {
      IASTAppendable model = F.ast(S.NonlinearStateSpaceModel);
      model.append(F.List(u.toNames(x.toNames(f)), u.toNames(x.toNames(g))));
      model.append(x.specification());
      model.append(u.specification());
      return withOptions(model);
    }

    /**
     * The model as an <code>AffineStateSpaceModel</code>, which is linear in the inputs near their
     * operating values.
     */
    @AllowNIL
    IExpr toAffine(EvalEngine engine) {
      IASTAppendable parts = F.ListAlloc(4);
      for (IAST functions : new IAST[] {f, g}) {
        IAST matrix = jacobian(functions, u, u::atValues, engine);
        if (matrix.isNIL()) {
          return F.NIL;
        }
        parts.append(F.mapRange(1, functions.size(), i -> {
          IASTAppendable sum = F.PlusAlloc(u.size() + 1);
          sum.append(u.atValues(functions.get(i)));
          for (int j = 0; j < u.size(); j++) {
            sum.append(F.Times(F.CN1, matrix.getAST(i).get(j + 1), u.value(j)));
          }
          return engine.evaluate(sum);
        }));
        parts.append(matrix);
      }
      if (!isFinite(parts)) {
        return F.NIL;
      }
      IASTAppendable result = F.ast(S.AffineStateSpaceModel);
      // the evaluated names may be derivatives such as x'(t)
      result.append(x.toNames(parts));
      result.append(x.specification());
      result.append(u.specification());
      return withOptions(result);
    }

    /** The linear approximation at the operating values, which are 0 if they aren't given. */
    @AllowNIL
    IExpr toLinear(EvalEngine engine) {
      IASTAppendable matrices = F.ListAlloc(4);
      for (IAST functions : new IAST[] {f, g}) {
        for (Variables v : new Variables[] {x, u}) {
          IAST matrix = x.size() == 0 && (v == x || functions == f) ? F.CEmptyList
              : jacobian(functions, v, e -> u.atValues(x.atValues(e)), engine);
          if (matrix.isNIL()) {
            return F.NIL;
          }
          matrices.append(matrix);
        }
      }
      if (!isFinite(matrices)) {
        return F.NIL;
      }
      IASTAppendable model = F.ast(S.StateSpaceModel);
      model.append(matrices);
      return withOptions(model);
    }

    private static boolean isFinite(IExpr expr) {
      return expr.isFree(e -> e.isIndeterminate() || e.isDirectedInfinity()
          || e.isAST(S.Derivative) || e.isAST(S.D), true);
    }

    /**
     * The derivatives at the operating values.
     *
     * @param at inserts the operating values
     * @return {@link F#NIL} if the derivatives on the sides of a corner such as the one of
     *         <code>Abs</code> at 0 are different
     */
    private static @AllowNIL IAST jacobian(IAST functions, Variables v, UnaryOperator<IExpr> at,
        EvalEngine engine) {
      Set<IExpr> corners = new LinkedHashSet<>();
      IAST result =
          derivatives(branches(functions, at, corners, null, engine), v, at, engine);
      for (IExpr corner : corners) {
        IAST other = derivatives(branches(functions, at, new LinkedHashSet<>(), corner, engine),
            v, at, engine);
        for (int i = 1; i < result.size(); i++) {
          IExpr difference = engine.evaluate(F.Subtract(result.get(i), other.get(i)));
          if (!difference.isList() || !((IAST) difference).forAll(IExpr::isZero)) {
            return F.NIL;
          }
        }
      }
      return result;
    }

    private static IAST derivatives(IExpr functions, Variables v, UnaryOperator<IExpr> at,
        EvalEngine engine) {
      return ((IAST) functions).map(e -> F.mapRange(0, v.size(),
          j -> engine.evaluate(at.apply(engine.evaluate(F.D(e, v.symbols[j]))))));
    }

    /**
     * Replace the functions with corners or jumps by the branch which holds at the operating
     * values. A function whose arguments aren't numbers there stays as it is, and so does one with a
     * jump there.
     *
     * @param corners collects the functions which have a corner at the operating values
     * @param flipped the one of these which is replaced by its other branch, or <code>null</code>
     */
    private static IExpr branches(IExpr expr, UnaryOperator<IExpr> at, Set<IExpr> corners,
        IExpr flipped, EvalEngine engine) {
      if (!expr.isAST()) {
        return expr;
      }
      IAST ast = ((IAST) expr).map(e -> branches(e, at, corners, flipped, engine));
      boolean isMaximum = ast.isAST(S.Max);
      if (isMaximum || ast.isAST(S.Min)) {
        IExpr best = ast;
        double bestValue = isMaximum ? Double.NEGATIVE_INFINITY : Double.POSITIVE_INFINITY;
        for (IExpr argument : ast) {
          double value = engine.evaluate(at.apply(argument)).evalfNaN();
          if (Double.isNaN(value)) {
            return ast;
          }
          if (value == bestValue) {
            corners.add(expr);
          }
          if ((isMaximum ? value > bestValue : value < bestValue)
              || value == bestValue && expr.equals(flipped)) {
            best = argument;
            bestValue = value;
          }
        }
        return best;
      }
      boolean isAbs = ast.isAST(S.Abs, 2) || ast.isAST(S.RealAbs, 2);
      boolean isSign = ast.isAST(S.Sign, 2) || ast.isAST(S.RealSign, 2);
      boolean isStep = ast.isAST(S.UnitStep, 2) || ast.isAST(S.HeavisideTheta, 2);
      if (!isAbs && !isSign && !isStep) {
        return ast;
      }
      double value = engine.evaluate(at.apply(ast.arg1())).evalfNaN();
      if (Double.isNaN(value) || value == 0.0 && !isAbs) {
        return ast;
      }
      if (value == 0.0) {
        corners.add(expr);
      }
      boolean isPositive = value > 0 || value == 0.0 && !expr.equals(flipped);
      if (isAbs) {
        return isPositive ? ast.arg1() : F.Negate(ast.arg1());
      }
      return isPositive ? F.C1 : isSign ? F.CN1 : F.C0;
    }

    // ---------------------------------------------------------------------- the response

    /**
     * The outputs for inputs which are functions of the time.
     *
     * @param start the values of the states at the start
     */
    @AllowNIL
    IExpr response(IAST inputs, IAST start, IExpr t, IExpr t0, IExpr t1, EvalEngine engine) {
      ISymbol time = F.Dummy("t");
      IASTAppendable equations = F.ListAlloc(2 * x.size());
      IExpr[] atTime = new IExpr[x.size()];
      Arrays.setAll(atTime, i -> F.unaryAST1(x.symbols[i], time));
      for (int i = 0; i < x.size(); i++) {
        IExpr rate = functionsOfTime(f.get(i + 1), atTime, inputs, t, time);
        equations.append(
            F.Equal(F.unaryAST1(F.unaryAST1(F.Derivative(F.C1), x.symbols[i]), time), rate));
        equations.append(F.Equal(F.unaryAST1(x.symbols[i], t0), start.get(i + 1)));
      }
      IExpr[] solution = atTime;
      if (x.size() > 0) {
        IExpr rules =
            engine.evaluate(F.ternaryAST3(S.NDSolve, equations, x.list(), F.List(time, t0, t1)));
        if (!rules.isList1() || !rules.first().isList()
            || rules.first().argSize() != x.size()) {
          return F.NIL;
        }
        solution = new IExpr[x.size()];
        for (int i = 0; i < solution.length; i++) {
          IExpr rule = ((IAST) rules.first()).get(i + 1);
          if (!rule.isRuleAST() || !rule.first().equals(x.symbols[i])) {
            return F.NIL;
          }
          solution[i] = F.unaryAST1(rule.second(), time);
        }
      }
      IExpr[] states = solution;
      return g.map(
          e -> engine.evaluate(F.subst(functionsOfTime(e, states, inputs, t, time), time, t)));
    }

    private IExpr functionsOfTime(IExpr expr, IExpr[] states, IAST inputs, IExpr t,
        ISymbol time) {
      IExpr result = u.replaced(expr, i -> u.symbols[i], i -> F.subst(inputs.get(i + 1), t, time));
      return x.replaced(result, i -> x.symbols[i], i -> states[i]);
    }

    /** The outputs of a sampled model for a list of samples of each input. */
    IExpr sampledResponse(IAST inputs, IAST start, EvalEngine engine) {
      int length = inputs.first().argSize();
      IASTAppendable[] outputs = new IASTAppendable[g.argSize()];
      Arrays.setAll(outputs, i -> F.ListAlloc(length));
      IAST state = start;
      for (int k = 1; k <= length; k++) {
        engine.checkTimeLimit();
        int sample = k;
        IAST current = state;
        UnaryOperator<IExpr> at = e -> engine.evaluate(x.replaced(
            u.replaced(e, i -> u.symbols[i], i -> inputs.getAST(i + 1).get(sample)),
            i -> x.symbols[i], i -> current.get(i + 1)));
        for (int i = 0; i < outputs.length; i++) {
          outputs[i].append(at.apply(g.get(i + 1)));
        }
        state = f.map(at::apply);
      }
      return F.mapRange(0, outputs.length, i -> outputs[i]);
    }
  }

  // ------------------------------------------------------------------------ the functions

  /** Whether an expression is a model of this class. */
  static boolean isModel(IExpr expr) {
    return expr.isAST(S.NonlinearStateSpaceModel) || expr.isAST(S.AffineStateSpaceModel);
  }

  /** Whether the arguments are <code>(equations, states, inputs, outputs, t)</code>. */
  static boolean isEquations(IAST ast) {
    return ast.argSize() >= 5 && ast.get(5).isVariable() && !ast.arg4().isRuleAST()
        && (ast.arg1().isEqual() || ast.arg1().isAnd()
            || ast.arg1().isList() && ast.arg1().argSize() > 0
                && ((IAST) ast.arg1()).forAll(IExpr::isEqual));
  }

  /**
   * The <code>StateSpaceModel</code> which approximates a model or differential equations at the
   * operating values.
   *
   * @param ast <code>head(model)</code> or <code>head(equations, states, inputs, outputs, t)</code>
   */
  static @AllowNIL IExpr linearized(IAST ast, EvalEngine engine) {
    NonlinearModel model = isEquations(ast) ? NonlinearModel.ofEquations(ast, engine)
        : NonlinearModel.of(ast.arg1(), engine);
    return model == null ? invalid(ast, engine) : result(ast, model.toLinear(engine), engine);
  }

  private static @AllowNIL IExpr invalid(IAST ast, EvalEngine engine) {
    return Errors.printMessage(ast.topHead(), "error",
        F.List(F.stringx(isEquations(ast)
            ? "the equations can't be solved for the derivatives of the states"
            : "not a valid model: " + ast.arg1())),
        engine);
  }

  private static @AllowNIL IExpr result(IAST ast, IExpr model, EvalEngine engine) {
    return model.isPresent() ? model
        : Errors.printMessage(ast.topHead(), "error",
            F.List(F.stringx("the model has no derivative at the operating values")), engine);
  }

  // ------------------------------------------------------------------------ feedback

  /** The numbers of states, inputs and outputs, <code>null</code> if it isn't a model. */
  static int[] dimensions(IExpr expr, EvalEngine engine) {
    NonlinearModel model = NonlinearModel.of(expr, engine);
    return model == null ? null
        : new int[] {model.x.size(), model.u.size(), model.g.argSize()};
  }

  /** <code>k.(x - x0) - u0</code>, the feedback which is subtracted from the inputs. */
  private static IAST feedbackLaw(NonlinearModel plant, IExpr[] states, ControlSystems.Block k,
      int[] feedback, boolean isNegated, EvalEngine engine) {
    return F.mapRange(0, k.rows, i -> {
      IASTAppendable sum = F.PlusAlloc(k.cols + 1);
      for (int j = 0; j < k.cols; j++) {
        sum.append(F.Times(k.e[i][j], F.Subtract(states[j], plant.x.value(j))));
      }
      sum.append(F.Negate(plant.u.value(feedback[i] - 1)));
      return engine.evaluate(F.Expand(isNegated ? F.Negate(sum) : sum));
    });
  }

  /**
   * The feedback <code>k.(x - x0) - u0</code> for the gains <code>k</code> of the linear
   * approximation.
   *
   * @param feedback the numbers of the inputs it is meant for
   * @param isModel the feedback as a model without states, else as a list
   * @param isNegated the inputs <code>u0 - k.(x - x0)</code> themselves
   */
  static @AllowNIL IExpr feedbackLaw(IExpr model, ControlSystems.Block k, int[] feedback,
      boolean isModel, boolean isNegated, EvalEngine engine) {
    NonlinearModel plant = NonlinearModel.of(model, engine);
    IAST law = feedbackLaw(plant, isModel ? plant.x.symbols : plant.x.names, k, feedback,
        isNegated, engine);
    return isModel
        ? new NonlinearModel(F.CEmptyList, law, new Variables(new IExpr[0], new IExpr[0], "z"),
            plant.x, plant.options).toAffine(engine)
        : law;
  }

  /** Whether the inputs of a model occur only linearly in its form. */
  private static boolean isAffine(IExpr model) {
    return !model.isAST(S.NonlinearStateSpaceModel);
  }

  /**
   * The closed loop with a feedback of the states.
   *
   * @param con another model, a matrix of gains or a list of expressions in the variables of the
   *        model
   * @param states the numbers of the states which are the inputs of <code>con</code>
   * @param inputs the numbers of the inputs from which its outputs are subtracted
   * @return {@link F#NIL} if <code>con</code> is something else
   */
  static @AllowNIL IExpr stateFeedback(IAST sys, IExpr con, int[] states, int[] inputs,
      boolean isNegative, EvalEngine engine) {
    NonlinearModel plant = NonlinearModel.of(sys, engine);
    if (con.isAST(S.TransferFunctionModel)) {
      con = engine.evaluate(F.unaryAST1(S.StateSpaceModel, con));
    }
    IExpr[] measured = new IExpr[states.length];
    Arrays.setAll(measured, i -> plant.x.symbols[states[i] - 1]);
    IAST output;
    IAST rates = F.CEmptyList;
    Variables z = new Variables(new IExpr[0], new IExpr[0], "z");
    if (con.isList()) {
      int[] dimensions = con.isMatrix(false);
      if (con.argSize() != inputs.length
          || dimensions != null && dimensions[1] != states.length) {
        return F.NIL;
      }
      output = dimensions == null ? (IAST) plant.u.toSymbols(plant.x.toSymbols(con))
          : (IAST) engine.evaluate(F.Dot(con, F.List(measured)));
    } else {
      NonlinearModel controller = NonlinearModel.of(con, engine);
      if (controller == null || controller.u.size() != states.length
          || controller.g.argSize() != inputs.length) {
        return F.NIL;
      }
      z = controller.x.distinctFrom(plant.x);
      final Variables own = z;
      java.util.function.UnaryOperator<IExpr> connected =
          e -> own.fromSymbolsOf(controller.x, controller.u.replaced(e,
              i -> controller.u.symbols[i], i -> measured[i]));
      output = (IAST) connected.apply(controller.g);
      rates = (IAST) connected.apply(controller.f);
    }
    IExpr[] inner = Arrays.copyOf(plant.u.symbols, plant.u.size(), IExpr[].class);
    IExpr[] values = plant.u.values.clone();
    boolean hasPoint = plant.x.hasValues() || plant.u.hasValues() || z.hasValues();
    for (int i = 0; i < inputs.length; i++) {
      int k = inputs[i] - 1;
      IExpr feedback = output.get(i + 1);
      IExpr sum = isNegative ? F.Subtract(inner[k], feedback) : F.Plus(inner[k], feedback);
      if (hasPoint) {
        // the external input for which the model stays at its operating point
        IExpr atPoint = z.atValues(plant.x.atValues(plant.u.atValues(feedback)));
        values[k] = engine.evaluate(isNegative ? F.Plus(plant.u.value(k), atPoint)
            : F.Subtract(plant.u.value(k), atPoint));
      }
      inner[k] = sum;
    }
    NonlinearModel result = new NonlinearModel(
        joined(plant.u.withSymbols(plant.f, inner, engine), rates),
        plant.u.withSymbols(plant.g, inner, engine), plant.x.joined(z),
        plant.u.withValues(values), plant.options);
    return isAffine(sys) && isAffine(con)
        && plant.u.isFreeOf(output) ? result.toAffine(engine) : result.toNonlinear();
  }

  private static IAST joined(IAST a, IAST b) {
    IASTAppendable result = a.copyAppendable(b.argSize());
    result.appendArgs(b);
    return result;
  }

  /**
   * The estimator of the states of a nonlinear model, the controller which feeds them back, or the
   * closed loop of the model with it. The estimates <code>z</code> follow
   * <code>z' = f(z, u) + l.(y - g(z, u))</code>.
   *
   * @param l the gains of the estimator
   * @param k the gains of the feedback
   * @param name the name of the property of <code>EstimatorRegulator</code>, or
   *        <code>"StateOutputEstimator"</code> for the estimates of the states and measured outputs
   * @return {@link F#NIL} if there is no such model
   */
  static @AllowNIL IExpr estimator(IExpr model, ControlSystems.Block l, ControlSystems.Block k,
      int[] feedback, int[] exogenous, int[] measured, String name, EvalEngine engine) {
    NonlinearModel plant = NonlinearModel.of(model, engine);
    boolean isLoop = name.equals("ClosedLoopSystem");
    boolean isFedBack = isLoop || name.equals("ControllerModel")
        || name.equals("EstimatorRegulatorFeedbackModel");
    Variables z = isLoop ? plant.x.estimates() : plant.x;
    IAST law = feedbackLaw(plant, z.symbols, k, feedback, false, engine);
    // the inputs of the model inside the estimator
    IExpr[] inputs = new IExpr[plant.u.size()];
    Arrays.setAll(inputs, plant.u::value);
    IExpr[] loopInputs = Arrays.copyOf(plant.u.symbols, plant.u.size(), IExpr[].class);
    IExpr[] loopValues = plant.u.values.clone();
    for (int i : exogenous) {
      inputs[i - 1] = plant.u.symbols[i - 1];
    }
    for (int i = 0; i < feedback.length; i++) {
      int j = feedback[i] - 1;
      IExpr input = plant.u.symbols[j];
      IExpr fedBack = F.Negate(law.get(i + 1));
      loopInputs[j] = F.Plus(input, fedBack);
      loopValues[j] = null;
      inputs[j] = isLoop ? loopInputs[j] : isFedBack ? fedBack : input;
    }
    Variables y = Variables.numbered("y", measured.length);
    IAST outputs = plant.u.withSymbols(plant.g, loopInputs, engine);
    IAST estimated = (IAST) z.fromSymbolsOf(plant.x, plant.g);
    IAST f = plant.u.withSymbols((IAST) z.fromSymbolsOf(plant.x, plant.f), inputs, engine);
    IAST g = plant.u.withSymbols(estimated, inputs, engine);
    IAST rates = F.mapRange(0, z.size(), i -> {
      IASTAppendable sum = F.PlusAlloc(measured.length + 1);
      sum.append(f.get(i + 1));
      for (int j = 0; j < measured.length; j++) {
        IExpr value = isLoop ? outputs.get(measured[j]) : y.symbols[j];
        sum.append(F.Times(l.e[i][j], F.Subtract(value, g.get(measured[j]))));
      }
      return engine.evaluate(sum);
    });
    NonlinearModel result;
    if (isLoop) {
      result = new NonlinearModel(joined(plant.u.withSymbols(plant.f, loopInputs, engine), rates),
          outputs, plant.x.joined(z), plant.u.withValues(loopValues), plant.options);
    } else {
      IAST output = name.equals("StateEstimatorModel") ? z.list()
          : name.equals("StateOutputEstimator")
              ? joined(z.list(), F.mapRange(0, measured.length, j -> g.get(measured[j])))
          : name.equals("ControllerModel")
              ? feedbackLaw(plant, z.symbols, k, feedback, true, engine)
              : law;
      Variables u = isFedBack ? plant.u.select(exogenous)
          : plant.u.select(feedback).joined(plant.u.select(exogenous));
      IExpr[] atPoint = new IExpr[measured.length];
      Arrays.setAll(atPoint, j -> engine
          .evaluate(plant.u.atValues(plant.x.atValues(plant.g.get(measured[j])))));
      Variables measurements =
          Arrays.stream(atPoint).allMatch(IExpr::isZero) ? y : y.withValues(atPoint);
      // the inputs and outputs are other ones than those which have the names of the model
      IAST options = plant.options.select(
          option -> !(option.isRuleAST() && option.first().equals(S.SystemsModelLabels)));
      result = new NonlinearModel(rates, output, z, u.joined(measurements), options);
    }
    return isAffine(model) ? result.toAffine(engine) : result.toNonlinear();
  }

  // --------------------------------------------------------------------- other states

  /** The model whose outputs are its states, for a model of this class. */
  static IExpr withStatesAsOutputs(IExpr expr, EvalEngine engine) throws ControlDesign.Failure {
    NonlinearModel model = NonlinearModel.of(expr, engine);
    if (model == null) {
      throw new ControlDesign.Failure("not a valid model: " + expr);
    }
    return new NonlinearModel(model.f, model.x.list(), model.x, model.u, model.options)
        .toNonlinear();
  }

  /**
   * The part of a model with the inputs, outputs and states with these numbers, which start at 1. The
   * other inputs and states keep their operating values.
   */
  static @AllowNIL IExpr part(IExpr expr, int[] inputs, int[] outputs, int[] states,
      EvalEngine engine) throws ControlDesign.Failure {
    NonlinearModel model = NonlinearModel.of(expr, engine);
    if (model == null) {
      throw new ControlDesign.Failure("not a valid model: " + expr);
    }
    Variables x = model.x.select(states);
    Variables u = model.u.select(inputs);
    IExpr[] xs = withValues(model.x, x);
    IExpr[] us = withValues(model.u, u);
    IAST f = F.mapRange(0, states.length, i -> model.f.get(states[i]));
    IAST g = F.mapRange(0, outputs.length, i -> model.g.get(outputs[i]));
    NonlinearModel result =
        new NonlinearModel(model.u.withSymbols(model.x.withSymbols(f, xs, engine), us, engine),
            model.u.withSymbols(model.x.withSymbols(g, xs, engine), us, engine), x, u,
            model.options);
    return isAffine(expr) ? result.toAffine(engine) : result.toNonlinear();
  }

  /** The symbols of the variables which are kept and the operating values of the other ones. */
  private static IExpr[] withValues(Variables all, Variables kept) {
    IExpr[] result = new IExpr[all.size()];
    Arrays.setAll(result, i -> Arrays.asList(kept.symbols).contains(all.symbols[i])
        ? all.symbols[i]
        : all.value(i));
    return result;
  }

  /**
   * The model for the states <code>z</code> with <code>x = p(z)</code> and <code>z = q(x)</code>, where
   * one of both functions is enough. The derivatives of the states are transformed by the derivatives
   * of these functions, the next states of a discrete-time model by <code>q</code> itself.
   *
   * @param p the rules <code>{x1->p1, ...}</code>, a matrix or <code>Automatic</code>
   * @param q the rules <code>{z1->q1, ...}</code>, the names <code>{z1, ...}</code>, a matrix or
   *        <code>Automatic</code>
   * @return {@link F#NIL} if they aren't a transformation of the states
   */
  static @AllowNIL IExpr transform(IExpr expr, IExpr p, IExpr q, EvalEngine engine) {
    NonlinearModel model = NonlinearModel.of(expr, engine);
    if (model == null) {
      return F.NIL;
    }
    final Variables x = model.x;
    final int n = x.size();
    Variables z = null;
    IAST inner = F.NIL;
    if (q.isMatrix(false) != null) {
      z = Variables.numbered("z", n);
      inner = linear(q, n, x, engine);
    } else if (q.isList() && ((IAST) q).forAll(e -> e.isRuleAST())) {
      z = Variables.of(((IAST) q).map(IExpr::first), "z");
      inner = ((IAST) q).map(rule -> x.toSymbols(rule.second()));
    } else if (q.isList()) {
      z = Variables.of(q, "z");
    } else if (p.isMatrix(false) != null) {
      z = Variables.numbered("z", n);
    }
    if (z == null || z.size() != n || inner.isPresent() && inner.argSize() != n) {
      return F.NIL;
    }
    final Variables names = z;
    IAST outer = F.NIL;
    if (p.isMatrix(false) != null) {
      outer = linear(p, n, z, engine);
    } else if (p.isList() && p.argSize() == n && ((IAST) p).forAll(e -> e.isRuleAST())) {
      outer = F.mapRange(0, n, i -> {
        int k = ((IAST) p).indexOf(rule -> rule.first().equals(x.names[i]));
        return k > 0 ? names.toSymbols(((IAST) p).get(k).second()) : F.NIL;
      });
    } else if (p.equals(S.Automatic) && inner.isPresent()) {
      outer = inverse(inner, x, z, engine);
    }
    if (outer.isNIL() || outer.argSize() != n || outer.exists(IExpr::isNIL)) {
      return F.NIL;
    }
    IExpr[] states = outer.copyTo().toArray(IExpr[]::new);
    IExpr rates;
    if (ControlSystems.isDiscrete((IAST) expr)) {
      IAST next = inner.isPresent() ? inner : inverse(outer, z, x, engine);
      if (next.isNIL()) {
        return F.NIL;
      }
      rates = x.withSymbols(next,
          x.withSymbols(model.f, states, engine).copyTo().toArray(IExpr[]::new), engine);
    } else if (inner.isPresent()) {
      IAST q1 = inner;
      rates = F.Dot(x.withSymbols(F.mapRange(1, n + 1, i -> gradient(q1.get(i), x, engine)),
          states, engine), x.withSymbols(model.f, states, engine));
    } else {
      IAST p1 = outer;
      rates = F.LinearSolve(F.mapRange(1, n + 1, i -> gradient(p1.get(i), names, engine)),
          x.withSymbols(model.f, states, engine));
    }
    rates = engine.evaluate(rates);
    if (!rates.isList() || rates.argSize() != n) {
      return F.NIL;
    }
    IExpr[] point = operatingPoint(x, z, outer, inner, engine);
    if (point == null) {
      return F.NIL;
    }
    NonlinearModel result = new NonlinearModel(
        ((IAST) rates).map(e -> engine.evaluate(F.Simplify(e))),
        x.withSymbols(model.g, states, engine).map(e -> engine.evaluate(F.Simplify(e))),
        z.withValues(point), model.u, StateSpaceStructure.withoutStateNames(model.options));
    return isAffine(expr) ? result.toAffine(engine) : result.toNonlinear();
  }

  private static @AllowNIL IAST linear(IExpr matrix, int n, Variables v, EvalEngine engine) {
    int[] dimensions = matrix.isMatrix(false);
    IExpr result = dimensions[0] == n && dimensions[1] == n
        ? engine.evaluate(F.Dot(matrix, v.list()))
        : F.NIL;
    return result.isList() ? (IAST) result : F.NIL;
  }

  /** <code>x</code> as a function of <code>z = q(x)</code>, if there is only one. */
  private static @AllowNIL IAST inverse(IAST q, Variables x, Variables z, EvalEngine engine) {
    IExpr solutions = engine.evaluate(
        F.Solve(F.mapRange(1, q.size(), i -> F.Equal(q.get(i), z.symbols[i - 1])), x.list()));
    if (!solutions.isList1() || !solutions.first().isList()
        || solutions.first().argSize() != x.size()) {
      return F.NIL;
    }
    IExpr result =
        withoutConstants(engine.evaluate(F.ReplaceAll(x.list(), solutions.first())), engine);
    return result.isList() && x.isFreeOf(result) && hasValue(result) ? (IAST) result : F.NIL;
  }

  /** One of the solutions which differ only in the constants <code>C(1), C(2), ...</code> */
  private static IExpr withoutConstants(IExpr solutions, EvalEngine engine) {
    return solutions.isFree(S.C) ? solutions
        : engine.evaluate(F.ReplaceAll(solutions, F.Rule(F.unaryAST1(S.C, F.$b()), F.C0)));
  }

  private static boolean hasValue(IExpr expr) {
    return expr.isFree(x -> x.isIndeterminate() || x.isDirectedInfinity()
        || x.isAST(S.ConditionalExpression), true);
  }

  /**
   * The values of <code>z</code> at the operating point, <code>null</code> if they aren't known. They
   * are left out if the model has no operating values and the origin has no image, as for polar
   * coordinates.
   */
  private static IExpr[] operatingPoint(Variables x, Variables z, IAST p, IAST q,
      EvalEngine engine) {
    IExpr[] zeros = new IExpr[z.size()];
    if (!x.hasValues()) {
      boolean isOrigin = (q.isPresent() ? q : p)
          .forAll(e -> engine.evalQuiet(x.atValues(z.atValues(e))).isPossibleZero(false));
      if (isOrigin) {
        return zeros;
      }
    }
    if (q.isPresent()) {
      IAST values = q.map(e -> engine.evalQuiet(x.atValues(e)));
      if (hasValue(values)) {
        return values.copyTo().toArray(IExpr[]::new);
      }
    }
    IExpr solutions = engine.evalQuiet(
        F.Solve(F.mapRange(1, p.size(), i -> F.Equal(p.get(i), x.value(i - 1))), z.list()));
    if (solutions.isList1()) {
      IExpr values = withoutConstants(
          engine.evaluate(F.ReplaceAll(z.list(), solutions.first())), engine);
      if (values.isList() && z.isFreeOf(values) && hasValue(values)) {
        return ((IAST) values).copyTo().toArray(IExpr[]::new);
      }
    }
    return x.hasValues() ? null : zeros;
  }

  /**
   * Whether an affine model is controllable or observable, where its functions have no special
   * values: the derivatives of the states along the inputs and the brackets of these vector fields
   * have full rank, or the gradients of the outputs and of their derivatives along the vector fields.
   * For a sampled model see {@link #hasFullRankSampled}.
   *
   * @return {@link F#NIL} if <code>expr</code> isn't a model
   */
  static @AllowNIL IExpr hasFullRank(IExpr expr, boolean isControllability, EvalEngine engine) {
    NonlinearModel model = NonlinearModel.of(expr, engine);
    if (model == null) {
      return F.NIL;
    }
    if (!ControlSystems.samplingPeriodOf((IAST) expr).equals(S.None)) {
      return hasFullRankSampled(model, isControllability, engine);
    }
    final int n = model.x.size();
    java.util.List<IAST> fields = new java.util.ArrayList<>();
    java.util.List<IAST> rows = new java.util.ArrayList<>();
    java.util.List<IExpr> functions = new java.util.ArrayList<>();
    IExpr[] zeros = new IExpr[model.u.size()];
    Arrays.fill(zeros, F.C0);
    fields.add(model.u.withSymbols(model.f, zeros, engine));
    functions.addAll(model.u.withSymbols(model.g, zeros, engine).copyTo());
    for (ISymbol u : model.u.symbols) {
      fields.add(model.f.map(e -> engine.evaluate(F.D(e, u))));
      functions.addAll(model.g.map(e -> engine.evaluate(F.D(e, u))).copyTo());
    }
    if (isControllability) {
      rows.addAll(fields.subList(1, fields.size()));
    } else {
      functions.forEach(e -> rows.add(gradient(e, model.x, engine)));
    }
    int start = 0;
    int rank = -1;
    while (true) {
      IExpr matrix = F.mapRange(0, rows.size(), i -> rows.get(i));
      int next =
          rows.isEmpty() ? 0 : engine.evaluate(F.MatrixRank(matrix)).toIntDefault();
      if (next < 0) {
        return F.NIL;
      }
      if (next == n || next == rank) {
        return F.booleSymbol(next == n);
      }
      rank = next;
      int end = rows.size();
      for (int i = start; i < end; i++) {
        engine.checkTimeLimit();
        for (IAST field : fields) {
          if (isControllability) {
            IAST v = rows.get(i);
            rows.add(F.mapRange(1, n + 1, j -> engine.evaluate(F.Together(F.Subtract(
                along(v.get(j), field, model.x, engine),
                along(field.get(j), v, model.x, engine))))));
          } else {
            IExpr function = along(functions.get(i), field, model.x, engine);
            functions.add(function);
            rows.add(gradient(function, model.x, engine));
          }
        }
      }
      start = end;
    }
  }

  /**
   * Whether the outputs of a sampled model at the first steps determine the state at the start, or
   * whether its inputs can move the state in all directions, for general states and inputs. The state
   * after <code>k</code> steps is a function of the first state and of the inputs of these steps; the
   * matrix of the derivatives must have full rank. If a further step doesn't increase the rank,
   * later ones don't either.
   */
  private static @AllowNIL IExpr hasFullRankSampled(NonlinearModel model,
      boolean isControllability, EvalEngine engine) {
    final int n = model.x.size();
    final int m = model.u.size();
    IAST state = model.x.list();
    java.util.List<ISymbol> inputs = new java.util.ArrayList<>();
    IASTAppendable rows = F.ListAlloc();
    int rank = 0;
    for (int step = 0; step < n; step++) {
      engine.checkTimeLimit();
      IExpr[] u = new IExpr[m];
      for (int i = 0; i < m; i++) {
        ISymbol symbol = F.Dummy("u" + step + "s" + i);
        inputs.add(symbol);
        u[i] = symbol;
      }
      Variables all = model.x.joined(model.u);
      IExpr[] values = Variables.concat(state.copyTo().toArray(IExpr[]::new), u);
      IAST outputs = all.withSymbols(model.g, values, engine);
      state = all.withSymbols(model.f, values, engine);
      IExpr matrix;
      if (isControllability) {
        IAST reached = state;
        matrix = F.mapRange(0, n, i -> F.mapRange(0, inputs.size(),
            j -> engine.evaluate(F.D(reached.get(i + 1), inputs.get(j)))));
      } else {
        outputs.forEach(y -> rows.append(gradient(y, model.x, engine)));
        matrix = rows;
      }
      int next = matrix.isEmptyList() || matrix.first().isEmptyList() ? 0
          : engine.evaluate(F.MatrixRank(matrix)).toIntDefault();
      if (next < 0) {
        return F.NIL;
      }
      if (next == n || next == rank) {
        return F.booleSymbol(next == n);
      }
      rank = next;
    }
    return F.booleSymbol(rank == n);
  }

  private static IAST gradient(IExpr function, Variables x, EvalEngine engine) {
    return F.mapRange(0, x.size(), i -> engine.evaluate(F.D(function, x.symbols[i])));
  }

  /** The derivative of a function along a vector field. */
  private static IExpr along(IExpr function, IAST field, Variables x, EvalEngine engine) {
    return engine.evaluate(F.Dot(gradient(function, x, engine), field));
  }

  /**
   * <code>OutputResponse(model, u, {t, tmin, tmax})</code> and, for a sampled model,
   * <code>OutputResponse(model, {u0, u1, ...})</code>. <code>{model, x0}</code> gives other values
   * of the states at the start than the operating values.
   */
  static @AllowNIL IExpr outputResponse(IAST ast, EvalEngine engine) {
    boolean hasStart = ast.arg1().isList();
    IExpr system = hasStart ? ast.arg1().first() : ast.arg1();
    NonlinearModel model = NonlinearModel.of(system, engine);
    if (model == null) {
      return F.NIL;
    }
    Variables x = model.x;
    IAST start = hasStart ? ast.arg1().second().makeList() : F.mapRange(0, x.size(), x::value);
    IAST inputs = ast.arg2().makeList();
    boolean isSampled = ControlSystems.isDiscrete((IAST) system);
    if (start.argSize() != x.size()) {
      return F.NIL;
    }
    if (ast.isAST2()) {
      if (inputs.argSize() > 0 && !inputs.first().isList()) {
        inputs = F.List(inputs);
      }
      int length = inputs.argSize() == 0 ? 0 : inputs.first().argSize();
      boolean isValid = isSampled && inputs.argSize() == model.u.size()
          && inputs.forAll(s -> s.isList() && s.argSize() == length);
      return isValid ? model.sampledResponse(inputs, start, engine) : F.NIL;
    }
    IExpr range = ast.arg3();
    if (isSampled || inputs.argSize() != model.u.size()) {
      return F.NIL;
    }
    if (range.isVariable()) {
      return hasStart && system.isAST(S.StateSpaceModel)
          ? linearResponse((IAST) system, ast.arg2(), start, range, engine)
          : F.NIL;
    }
    if (!(range.isList2() || range.isList3()) || !range.first().isVariable()) {
      return F.NIL;
    }
    IExpr from = range.isList3() ? range.second() : F.C0;
    IExpr to = ((IAST) range).last();
    if (!(from.evalfNaN() < to.evalfNaN())) {
      return F.NIL;
    }
    return model.response(inputs, start, range.first(), from, to, engine);
  }

  /** The response from rest and the one without an input add up in a linear model. */
  private static @AllowNIL IExpr linearResponse(IAST system, IExpr input, IAST start, IExpr t,
      EvalEngine engine) {
    IAST[] matrices = ControlSystems.matrices(system);
    if (matrices == null || matrices[4] != null || matrices[0].isEmptyList()) {
      return F.NIL;
    }
    IExpr forced = engine.evaluate(F.ternaryAST3(S.OutputResponse, system, input, t));
    IExpr free = LinearAlgebraUtil.dotTogether(engine, matrices[2],
        F.MatrixExp(engine.evaluate(F.Times(t, matrices[0]))), start);
    if (!forced.isList() || !free.isList() || forced.argSize() != free.argSize()) {
      return F.NIL;
    }
    return engine.evaluate(F.Plus(free, forced));
  }

  /**
   * <code>NonlinearStateSpaceModel({f, g}, x, u)</code> and
   * <code>AffineStateSpaceModel({a, b, c, d}, x, u)</code> stay as they are. Another model, or
   * <code>(equations, states, inputs, outputs, t)</code>, is converted.
   */
  private static final class ModelEvaluator extends AbstractFunctionEvaluator {
    private final IBuiltInSymbol symbol;

    ModelEvaluator(IBuiltInSymbol symbol) {
      this.symbol = symbol;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      NonlinearModel model;
      IExpr arg1 = ast.arg1();
      if (isEquations(ast)) {
        model = NonlinearModel.ofEquations(ast, engine);
      } else if (ast.argSize() == 1 && !arg1.isList()) {
        IExpr system = arg1.isAST(S.TransferFunctionModel)
            ? engine.evaluate(F.unaryAST1(S.StateSpaceModel, arg1))
            : arg1;
        if (!isModel(system) && !system.isAST(S.StateSpaceModel)) {
          return F.NIL;
        }
        if (system.isAST(symbol)) {
          return system;
        }
        model = NonlinearModel.of(system, engine);
      } else {
        // the normal form
        return F.NIL;
      }
      if (model == null) {
        return invalid(ast, engine);
      }
      return symbol == S.AffineStateSpaceModel ? result(ast, model.toAffine(engine), engine)
          : model.toNonlinear();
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

  private NonlinearStateSpace() {}
}
