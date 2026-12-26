package org.matheclipse.core.builtin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.data.FormulaCatalogue;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * {@link S#FormulaData} - named scientific formulas, written as equations over
 * {@link S#QuantityVariable}.
 *
 * <p>
 * The catalogue here is a small set which is always available. A {@link FormulaCatalogue} installed
 * by a feature module adds its formulas, and answers for the names both have.
 */
public class FormulaDataFunctions {

  private static class Initializer {

    private static void init() {
      S.FormulaData.setEvaluator(new FormulaData());
      S.FormulaLookup.setEvaluator(new FormulaLookup());
    }
  }

  /**
   * The formula catalogue, built on first use.
   *
   * <p>
   * Built lazily rather than in a static initializer, because every entry evaluates {@code F.}
   * factory calls and the symbol table has to be up before that happens.
   */
  private static final class Catalogue {

    private static final Map<String, IAST> FORMULAS = build();

    /** The names of all formulas in alphabetical order. */
    static Set<String> names() {
      FormulaCatalogue installed = FormulaCatalogue.get();
      if (installed == null) {
        return FORMULAS.keySet();
      }
      Set<String> names = new TreeSet<>(FORMULAS.keySet());
      names.addAll(installed.names());
      return names;
    }

    /** The equation of a formula, or <code>null</code> if there is none of this name. */
    static IAST equation(String name) {
      FormulaCatalogue installed = FormulaCatalogue.get();
      IAST equation = installed == null ? null : installed.equation(name);
      return equation == null ? FORMULAS.get(name) : equation;
    }

    private static Map<String, IAST> build() {
      Map<String, IAST> formulas = new TreeMap<>();
      // electricity
      formulas.put("OhmsLaw", F.Equal(variable("V", "ElectricPotential"),
          F.Times(variable("I", "ElectricCurrent"), variable("R", "ElectricResistance"))));
      formulas.put("ElectricPower", F.Equal(variable("P", "Power"),
          F.Times(variable("V", "ElectricPotential"), variable("I", "ElectricCurrent"))));
      formulas.put("ElectricCharge", F.Equal(variable("Q", "ElectricCharge"),
          F.Times(variable("I", "ElectricCurrent"), variable("t", "Time"))));
      formulas.put("Capacitance", F.Equal(variable("C", "Capacitance"),
          F.Divide(variable("Q", "ElectricCharge"), variable("V", "ElectricPotential"))));
      // mechanics
      formulas.put("NewtonsSecondLaw", F.Equal(variable("F", "Force"),
          F.Times(variable("m", "Mass"), variable("a", "Acceleration"))));
      formulas.put("Momentum", F.Equal(variable("p", "Momentum"),
          F.Times(variable("m", "Mass"), variable("v", "Speed"))));
      formulas.put("KineticEnergy", F.Equal(variable("E", "Energy"),
          F.Times(F.C1D2, variable("m", "Mass"), F.Sqr(variable("v", "Speed")))));
      formulas.put("Work", F.Equal(variable("W", "Energy"),
          F.Times(variable("F", "Force"), variable("d", "Length"))));
      formulas.put("AverageSpeed", F.Equal(variable("v", "Speed"),
          F.Divide(variable("d", "Length"), variable("t", "Time"))));
      formulas.put("Pressure", F.Equal(variable("P", "Pressure"),
          F.Divide(variable("F", "Force"), variable("A", "Area"))));
      // waves
      formulas.put("WaveSpeed", F.Equal(variable("v", "Speed"),
          F.Times(variable("f", "Frequency"), variable("lambda", "Length"))));
      return formulas;
    }

    private static IExpr variable(String identifier, String physicalQuantity) {
      return F.binaryAST2(S.QuantityVariable, F.stringx(identifier), F.stringx(physicalQuantity));
    }
  }

  /**
   * <code>FormulaData(name)</code> - the equation of the named formula.
   *
   * <p>
   * <code>FormulaData()</code> lists the known names, <code>FormulaData(name, {var -> quantity,
   * ...})</code> substitutes those values and solves for the one that is left, and
   * <code>FormulaData(name, "property")</code> reads a property of the formula.
   */
  private static final class FormulaData extends AbstractFunctionEvaluator {

    /** The physical quantities whose values are never negative. */
    private static final Set<String> NON_NEGATIVE = Set.of("Area", "Depth", "Distance", "Duration",
        "Frequency", "Height", "Length", "Mass", "MassDensity", "Period", "Radius", "Speed",
        "Temperature", "Time", "Volume", "Wavelength");

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        Set<String> names = Catalogue.names();
        IASTAppendable result = F.ListAlloc(names.size());
        for (String name : names) {
          result.append(F.stringx(name));
        }
        return result;
      }
      IExpr arg1 = ast.arg1();
      if (!arg1.isString()) {
        return F.NIL;
      }
      if (arg1.isString("Properties")) {
        Set<String> properties = new TreeSet<>(
            List.of("Equation", "QuantityVariableNames", "QuantityVariables"));
        FormulaCatalogue installed = FormulaCatalogue.get();
        if (installed != null) {
          properties.addAll(installed.properties());
        }
        IASTAppendable result = F.ListAlloc(properties.size());
        for (String property : properties) {
          result.append(F.stringx(property));
        }
        return result;
      }
      IAST equation = Catalogue.equation(arg1.toString());
      if (equation == null) {
        return F.NIL;
      }
      if (ast.isAST1()) {
        return equation;
      }

      IExpr arg2 = ast.arg2();
      if (arg2.isString()) {
        return property(arg1.toString(), equation, arg2.toString());
      }
      IAST rules =
          arg2.isRuleAST() ? F.List(arg2) : (arg2.isListOfRules(false) ? (IAST) arg2 : F.NIL);
      if (rules.isNIL()) {
        return F.NIL;
      }
      return solve(equation, rules, engine);
    }

    /** A named property of a formula. */
    private static @AllowNIL IExpr property(String formula, IAST equation, String name) {
      IAST variables = quantityVariables(equation);
      switch (name) {
        case "Equation":
          return equation;
        case "QuantityVariables":
          return variables;
        case "QuantityVariableNames":
          return variables.mapThread(F.unaryAST1(S.QuantityVariableIdentifier, F.Slot1), 1);
        default:
          FormulaCatalogue installed = FormulaCatalogue.get();
          return installed == null ? F.NIL : installed.property(formula, name);
      }
    }

    /**
     * Substitute the given quantities and solve for the single variable that is left.
     *
     * <p>
     * The solving happens on plain magnitudes, not on quantities: each given value is expressed in
     * its own variable's canonical unit, the equation is solved over ordinary numbers, and the
     * canonical unit of the unknown is attached to the answer. Solving the quantity equation
     * directly is not an option - <code>Solve</code> cannot do it. A constant of the equation, such
     * as the gravitational constant, is replaced by its magnitude in SI base units, the system the
     * canonical units belong to.
     *
     * @return the solved equation, or the substituted equation when the unknown is not unique
     */
    private static @AllowNIL IExpr solve(IAST equation, IAST rules, EvalEngine engine) {
      IAST variables = quantityVariables(equation);
      IASTAppendable substitutions = F.ListAlloc(rules.size());
      IASTAppendable unknowns = F.ListAlloc(variables.size());

      for (int i = 1; i < variables.size(); i++) {
        IExpr variable = variables.get(i);
        IExpr identifier = engine.evaluate(F.unaryAST1(S.QuantityVariableIdentifier, variable));
        IExpr given = F.NIL;
        for (int j = 1; j < rules.size(); j++) {
          IAST rule = (IAST) rules.get(j);
          if (rule.arg1().equals(identifier)) {
            given = rule.arg2();
            break;
          }
        }
        if (given.isNIL()) {
          unknowns.append(variable);
          continue;
        }
        IExpr unit = engine.evaluate(F.unaryAST1(S.QuantityVariableCanonicalUnit, variable));
        IExpr magnitude =
            given.isQuantity() ? engine.evaluate(F.QuantityMagnitude(given, unit)) : given;
        if (!magnitude.isNumericFunction(true)) {
          return F.NIL;
        }
        substitutions.append(F.Rule(variable, magnitude));
      }

      // the constants come first: an evaluated equation has them in the units of its quantities
      IExpr plain = F.subst(equation,
          x -> x.isAST(S.Quantity) || x.isQuantity()
              ? engine.evaluate(
                  F.QuantityMagnitude(F.binaryAST2(S.UnitConvert, x, F.stringx("SIBase"))))
              : F.NIL);
      IExpr substituted = engine.evaluate(F.ReplaceAll(plain, substitutions));
      if (unknowns.argSize() != 1) {
        return substituted;
      }

      IExpr unknown = unknowns.arg1();
      ISymbol x = F.Dummy("x");
      IExpr solutions = engine.evaluate(F.SolveDistinct(F.subst(substituted, unknown, x), x));
      IExpr value = solution(solutions, isNonNegative(unknown));
      if (value.isNIL()) {
        return substituted;
      }
      IExpr unit = engine.evaluate(F.unaryAST1(S.QuantityVariableCanonicalUnit, unknown));
      return F.Equal(unknown, engine.evaluate(F.Quantity(value, unit)));
    }

    /**
     * The value of the only solution, or of the only one which is not negative if the unknown can't
     * be negative.
     */
    private static @AllowNIL IExpr solution(IExpr solutions, boolean isNonNegative) {
      if (!solutions.isListOfLists()) {
        return F.NIL;
      }
      IExpr value = F.NIL;
      for (IExpr solution : (IAST) solutions) {
        if (solution.argSize() != 1 || !solution.first().isRuleAST()) {
          return F.NIL;
        }
        IExpr candidate = solution.first().second();
        if (solutions.argSize() > 1) {
          if (!isNonNegative || !candidate.isNumericFunction(true)) {
            return F.NIL;
          }
          if (candidate.isNegativeResult() || !candidate.isRealResult()) {
            continue;
          }
        }
        if (value.isPresent()) {
          return F.NIL;
        }
        value = candidate;
      }
      return value;
    }

    private static boolean isNonNegative(IExpr variable) {
      return variable.isAST(S.QuantityVariable, 3)
          && NON_NEGATIVE.contains(variable.second().toString());
    }

    /** The {@link S#QuantityVariable} expressions of a formula, in the order they appear. */
    private static IAST quantityVariables(IAST equation) {
      IASTAppendable variables = F.ListAlloc(4);
      equation.forAll(x -> collect(x, variables), 0);
      return variables;
    }

    private static boolean collect(IExpr expr, IASTAppendable variables) {
      if (expr.isAST(S.QuantityVariable)) {
        if (!variables.contains(expr)) {
          variables.append(expr);
        }
        return true;
      }
      if (expr.isAST()) {
        ((IAST) expr).forAll(x -> collect(x, variables), 0);
      }
      return true;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /**
   * <code>FormulaLookup("query")</code> - the names of the formulas which match every word of the
   * query, case ignored: a word matches a part of the name or a physical quantity of one of the
   * formula's variables. <code>FormulaLookup("query", n)</code> gives at most <code>n</code> names,
   * <code>FormulaLookup(All)</code> all of them.
   */
  private static final class FormulaLookup extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int max = Integer.MAX_VALUE;
      if (ast.isAST2()) {
        max = ast.arg2().toIntDefault();
        if (max < 0) {
          // Non-negative machine-sized integer expected at position `2` in `1`
          return org.matheclipse.core.eval.Errors.printPositionMessage(S.FormulaLookup, "intnm",
              ast, 2, engine);
        }
      }
      IExpr query = ast.arg1();
      String[] words;
      if (query == S.All) {
        words = new String[0];
      } else if (query.isString()) {
        words = query.toString().toLowerCase(java.util.Locale.ROOT).trim().split("\\s+");
      } else {
        return F.NIL;
      }
      IASTAppendable names = F.ListAlloc();
      FormulaCatalogue installed = FormulaCatalogue.get();
      for (String name : Catalogue.names()) {
        if (names.argSize() >= max) {
          break;
        }
        String keywords = installed == null ? "" : installed.keywords(name);
        if (matches(name + ' ' + keywords, Catalogue.equation(name), words)) {
          names.append(F.stringx(name));
        }
      }
      return names;
    }

    private static boolean matches(String name, IAST equation, String[] words) {
      StringBuilder text = new StringBuilder(name.toLowerCase(java.util.Locale.ROOT));
      equation.forAll(x -> quantities(x, text), 0);
      String haystack = text.toString();
      for (String word : words) {
        if (!word.isEmpty() && haystack.indexOf(word) < 0) {
          return false;
        }
      }
      return true;
    }

    /** Append the physical quantity names of the variables in <code>expr</code>. */
    private static boolean quantities(IExpr expr, StringBuilder text) {
      if (expr.isAST(S.QuantityVariable, 3)) {
        text.append(' ').append(expr.second().toString().toLowerCase(java.util.Locale.ROOT));
      } else if (expr.isAST()) {
        ((IAST) expr).forAll(x -> quantities(x, text), 0);
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private FormulaDataFunctions() {}
}
