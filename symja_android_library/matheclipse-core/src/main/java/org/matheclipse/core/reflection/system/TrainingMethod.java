package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * The option <code>Method -> name</code> or <code>Method -> {name, "suboption" -> value,
 * ...}</code> of a function which is trained with data, and the numbers of the data.
 */
final class TrainingMethod {

  /** The number of arguments in front of the options. */
  final int argSize;
  /** <code>null</code> for the automatic choice */
  final String name;
  private final IAST suboptions;

  private TrainingMethod(int argSize, String name, IAST suboptions) {
    this.argSize = argSize;
    this.name = name;
    this.suboptions = suboptions;
  }

  /**
   * @param known the names of all methods
   * @param implemented the names of the methods which are possible here
   * @return <code>null</code> after a message for an unknown option or method
   */
  static TrainingMethod of(IAST ast, List<String> known, List<String> implemented,
      EvalEngine engine) {
    final ISymbol head = ast.topHead();
    int argSize = ast.argSize();
    // a rule in the first argument is training data
    while (argSize > 1 && ast.get(argSize).isRuleAST()) {
      argSize--;
    }
    String name = null;
    IAST suboptions = F.CEmptyList;
    for (int i = argSize + 1; i < ast.size(); i++) {
      final IExpr option = ast.get(i);
      if (option.first() != S.Method && !option.first().isString("Method")) {
        // Unknown option `1` in `2`.
        Errors.printUnknownOption(head, option, ast, engine);
        return null;
      }
      IExpr value = option.second();
      if (value.isList() && value.argSize() > 0) {
        suboptions = ((IAST) value).rest();
        value = value.first();
      }
      if (value == S.Automatic) {
        continue;
      }
      if (!value.isString() || !known.contains(value.toString())) {
        // "`1`" is not an available method. Possible methods include `2` and Automatic.
        Errors.printMessage(head, "elmntavl", F.list(value, F.stringx(
            known.stream().map(x -> "\"" + x + "\"").collect(Collectors.joining(", ")))), engine);
        return null;
      }
      if (!implemented.contains(value.toString())) {
        // `1` currently not supported in `2`.
        Errors.printMessage(head, "unsupported", F.list(option, head), engine);
        return null;
      }
      name = value.toString();
      if (!suboptions.forAll(x -> x.isRuleAST() && x.first().isString())) {
        invalid(head, option, engine);
        return null;
      }
    }
    return new TrainingMethod(argSize, name, suboptions);
  }

  /**
   * The value of the suboption, a positive integer, or <code>0</code> if there is none.
   *
   * @return <code>-1</code> after a message for another suboption or value
   */
  int positiveInteger(ISymbol head, String suboption, EvalEngine engine) {
    int result = 0;
    for (IExpr rule : suboptions) {
      final int value = rule.second().toIntDefault(-1);
      if (!rule.first().isString(suboption) || (value < 1 && rule.second() != S.Automatic)) {
        invalidSuboption(head, engine);
        return -1;
      }
      result = Math.max(value, 0);
    }
    return result;
  }

  /**
   * The value of the suboption, a finite number which isn't negative.
   *
   * @return <code>NaN</code> after a message for another suboption or value
   */
  double nonNegative(ISymbol head, String suboption, double automatic, EvalEngine engine) {
    double result = automatic;
    for (IExpr rule : suboptions) {
      final double value = rule.second() == S.Automatic ? automatic : number(rule.second());
      if (!rule.first().isString(suboption) || !(value >= 0.0) || Double.isInfinite(value)) {
        invalidSuboption(head, engine);
        return Double.NaN;
      }
      result = value;
    }
    return result;
  }

  private void invalidSuboption(ISymbol head, EvalEngine engine) {
    final IASTAppendable specification = F.ListAlloc(suboptions.size());
    specification.append(F.stringx(name));
    specification.appendArgs(suboptions);
    invalid(head, F.Rule(S.Method, specification), engine);
  }

  private static @AllowNIL IExpr invalid(ISymbol head, IExpr option, EvalEngine engine) {
    // Value of option `1` is not valid.
    return Errors.printMessage(head, "bdmtd", F.list(option), engine);
  }

  static void putMessages(ISymbol symbol) {
    symbol.putMessage(IPatternMatcher.SET, "bdmtd",
        F.stringx("Value of option `1` is not valid."));
    symbol.putMessage(IPatternMatcher.SET, "elmntavl", F.stringx(
        "\"`1`\" is not an available method. Possible methods include `2` and Automatic."));
  }

  /** The expression with lists in place of the sparse arrays in it. */
  static IExpr dense(IExpr expr) {
    return expr.isSparseArray() ? expr.normal(false)
        : expr.isASTOrAssociation()
            ? expr.replaceAll(x -> x.isSparseArray() ? x.normal(false) : F.NIL).orElse(expr)
            : expr;
  }

  /**
   * The rows of a matrix of finite real numbers; a vector is a matrix with one column.
   *
   * @return <code>null</code> for other data
   */
  static double[][] rows(IExpr data) {
    data = dense(data);
    if (!data.isList() || data.argSize() == 0) {
      return null;
    }
    final IAST list = (IAST) data;
    final double[][] rows = new double[list.argSize()][];
    for (int i = 0; i < rows.length; i++) {
      rows[i] = row(list.get(i + 1));
      if (rows[i] == null || rows[i].length != rows[0].length
          || list.get(i + 1).isList() != list.arg1().isList()) {
        return null;
      }
    }
    return rows;
  }

  /** The finite real numbers of a vector or a single number, or <code>null</code>. */
  static double[] row(IExpr x) {
    x = dense(x);
    if (x.isList()) {
      final double[] row = new double[x.argSize()];
      for (int j = 0; j < row.length; j++) {
        row[j] = number(x.getAt(j + 1));
        if (!Double.isFinite(row[j])) {
          return null;
        }
      }
      return row.length == 0 ? null : row;
    }
    final double value = number(x);
    return Double.isFinite(value) ? new double[] {value} : null;
  }

  private static double number(IExpr x) {
    return x.isNumericFunction(true) ? x.evalfNaN() : Double.NaN;
  }

  static IAST vector(double[] row) {
    return F.mapRange(0, row.length, j -> F.num(row[j]));
  }

  static IAST matrix(double[][] rows) {
    return F.mapRange(0, rows.length, i -> vector(rows[i]));
  }

  /** The names as a list of strings. */
  static IAST strings(List<String> names) {
    final IASTAppendable result = F.ListAlloc(names.size());
    names.forEach(x -> result.append(F.stringx(x)));
    return result;
  }

  static List<String> names(String... names) {
    return Arrays.asList(names);
  }
}
