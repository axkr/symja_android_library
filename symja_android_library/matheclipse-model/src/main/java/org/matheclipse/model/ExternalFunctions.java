package org.matheclipse.model;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The functions of the standard library which aren't written in Modelica there: the interpolation
 * of tables, and the ones for strings, random numbers and matrices.
 */
final class ExternalFunctions {

  private static final String TABLE = "Modelica.Blocks.Types.ExternalCombiTable1D";
  private static final String TABLES = "Modelica.Blocks.Tables.Internal.getTable1D";
  private static final String STRINGS = "Modelica.Utilities.Strings.";

  /** The names of the arguments of a function. */
  private static final Map<String, List<String>> ARGUMENTS = Map.of(TABLE,
      List.of("tableName", "fileName", "table", "columns", "smoothness", "extrapolation",
          "verboseRead", "delimiter", "nHeaderLines"),
      TABLES + "Value", List.of("tableID", "icol", "u"), //
      TABLES + "ValueNoDer", List.of("tableID", "icol", "u"), //
      TABLES + "ValueNoDer2", List.of("tableID", "icol", "u"), //
      TABLES + "AbscissaUmin", List.of("tableID"), //
      TABLES + "AbscissaUmax", List.of("tableID"), //
      STRINGS + "substring", List.of("string", "startIndex", "endIndex"), //
      STRINGS + "compare", List.of("string1", "string2", "caseSensitive"), //
      STRINGS + "length", List.of("string"));

  /** The settings of a table, whose value is the list of them. */
  private static final List<String> SETTINGS =
      List.of("table", "columns", "smoothness", "extrapolation");

  private ExternalFunctions() {}

  static boolean isExternal(String name) {
    return ARGUMENTS.containsKey(name) || RandomNumbers.ARGUMENTS.containsKey(name)
        || MatrixFunctions.ARGUMENTS.containsKey(name);
  }

  /**
   * The values of the outputs of a function.
   *
   * @param known gives the value of an expression with parameters
   */
  static List<IExpr> call(String name, List<IExpr> arguments, Map<String, IExpr> named,
      UnaryOperator<IExpr> known, EvalEngine engine) {
    boolean isRandom = RandomNumbers.ARGUMENTS.containsKey(name);
    boolean isMatrix = MatrixFunctions.ARGUMENTS.containsKey(name);
    List<String> names = (isRandom ? RandomNumbers.ARGUMENTS
        : isMatrix ? MatrixFunctions.ARGUMENTS : ARGUMENTS).get(name);
    Map<String, IExpr> values = new HashMap<>(named);
    for (int i = 0; i < arguments.size() && i < names.size(); i++) {
      values.put(names.get(i), arguments.get(i));
    }
    if (arguments.size() > names.size() || !Set.copyOf(names).containsAll(values.keySet())) {
      throw FlatModel.unsupported("not the arguments of the function " + name);
    }
    return isRandom ? RandomNumbers.call(name, values, known, engine)
        : isMatrix ? MatrixFunctions.call(name, values, known, engine)
        : List.of(value(name, values, known, engine));
  }

  private static IExpr value(String name, Map<String, IExpr> values, UnaryOperator<IExpr> known,
      EvalEngine engine) {
    if (name.equals(TABLE)) {
      if (known.apply(argument(values, "fileName", name)).toString().equals("NoName")) {
        IASTAppendable table = F.ListAlloc(SETTINGS.size());
        for (String setting : SETTINGS) {
          table.append(values.containsKey(setting) || !setting.equals("extrapolation")
              ? ModelicaArrays.map(argument(values, setting, name), known)
              : F.C2);
        }
        return table;
      }
      throw FlatModel.unsupported("a table in a file can't be simulated");
    }
    if (name.equals(STRINGS + "compare")) {
      boolean isExact = !values.containsKey("caseSensitive")
          || known.apply(values.get("caseSensitive")).isTrue();
      String first = known.apply(argument(values, "string1", name)).toString();
      String second = known.apply(argument(values, "string2", name)).toString();
      // the numbers of the elements Less, Equal and Greater
      return F.ZZ(2 + Integer
          .signum(isExact ? first.compareTo(second) : first.compareToIgnoreCase(second)));
    }
    if (name.startsWith(STRINGS)) {
      String string = known.apply(argument(values, "string", name)).toString();
      if (name.endsWith("length")) {
        return F.ZZ(string.length());
      }
      int start = known.apply(argument(values, "startIndex", name)).toIntDefault();
      int end = known.apply(argument(values, "endIndex", name)).toIntDefault();
      if (start < 1 || end > string.length() || end < start - 1) {
        throw FlatModel.unsupported("the string " + string + " has no part from " + start + " to "
            + end);
      }
      return F.stringx(string.substring(start - 1, end));
    }
    IExpr object = known.apply(argument(values, "tableID", name));
    if (!object.isList() || object.argSize() != SETTINGS.size()) {
      throw FlatModel.unsupported("not a table: " + object);
    }
    Map<String, IExpr> settings = new HashMap<>();
    for (int i = 0; i < SETTINGS.size(); i++) {
      settings.put(SETTINGS.get(i), object.getAt(i + 1));
    }
    TableSignal table =
        new TableSignal("of " + name, SystemModelFactory.ARGUMENT_TABLE, settings, engine);
    if (values.containsKey("u")) {
      int column = known.apply(argument(values, "icol", name)).toIntDefault();
      if (column < 1 || column > table.signals()) {
        throw FlatModel.unsupported("the table has no column " + column);
      }
      return engine.evaluate(table.signal(column - 1, values.get("u")));
    }
    return F.num(table.bound(name.endsWith("Umax")));
  }

  static IExpr argument(Map<String, IExpr> values, String id, String function) {
    IExpr value = values.get(id);
    if (value == null) {
      throw FlatModel.unsupported("the argument " + id + " of " + function + " has no value");
    }
    return value;
  }
}
