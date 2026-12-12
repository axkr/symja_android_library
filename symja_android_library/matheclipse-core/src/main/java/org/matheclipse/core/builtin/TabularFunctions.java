package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Tables of named columns.
 *
 * <p>
 * The normal form of a table is <code>Tabular(&lt;|key1 -&gt; {v11, v21, ...}, key2 -&gt; {v12,
 * v22, ...}, ...|&gt;)</code>: an association of columns of equal length. A single column is
 * <code>TabularColumn({v1, v2, ...})</code> and a single row <code>TabularRow(&lt;|key1 -&gt; v1,
 * ...|&gt;)</code>; <code>Normal</code> gives the list of rows as associations, the list of values
 * and the association. <code>Part</code>, <code>Length</code> and <code>Dimensions</code> count
 * rows first and columns second, and a column may be given by its key.
 *
 * <p>
 * A table without column keys has the keys <code>1, 2, ..., n</code> in its normal form; its
 * <code>ColumnKeys</code> are <code>None</code>, its rows are lists and a row is
 * <code>TabularRow({v1, v2, ...})</code>.
 */
public final class TabularFunctions {

  private static class Initializer {

    private static void init() {
      S.Tabular.setEvaluator(new Tabular());
      S.ToTabular.setEvaluator(new ToTabular());
      S.ColumnKeys.setEvaluator(new ColumnKeys());
    }
  }

  // ---------------------------------------------------------------- the normal form

  /**
   * The columns of a table in normal form.
   *
   * @return <code>null</code> if <code>expr</code> is not <code>Tabular(&lt;|key -&gt; column,
   *         ...|&gt;)</code> with lists of equal length as columns
   */
  public static IAssociation columns(IExpr expr) {
    if (!expr.isAST(S.Tabular, 2) || !expr.first().isAssociation()) {
      return null;
    }
    IAssociation columns = (IAssociation) expr.first();
    int rows = -1;
    for (int i = 1; i < columns.size(); i++) {
      IExpr column = columns.getRule(i).second();
      if (!column.isList() || (rows >= 0 && column.argSize() != rows)) {
        return null;
      }
      rows = column.argSize();
    }
    return columns;
  }

  /** <code>true</code> if the keys of the columns are <code>1, 2, ..., n</code>: no keys. */
  public static boolean isKeyless(IAssociation columns) {
    for (int j = 1; j < columns.size(); j++) {
      if (!columns.getRule(j).first().equals(F.ZZ(j))) {
        return false;
      }
    }
    return columns.argSize() > 0;
  }

  /** The number of rows of a table in normal form. */
  public static int rowCount(IAssociation columns) {
    return columns.argSize() == 0 ? 0 : columns.getRule(1).second().argSize();
  }

  /** <code>{rows, columns}</code> of a table, or {@link F#NIL} if it is not one. */
  public static @AllowNIL IAST dimensions(IExpr expr) {
    IAssociation columns = columns(expr);
    if (columns == null) {
      return F.NIL;
    }
    return F.list(F.ZZ(rowCount(columns)), F.ZZ(columns.argSize()));
  }

  /**
   * The rows of a table as associations, the values of a <code>TabularColumn</code> and the
   * association of a <code>TabularRow</code>.
   *
   * @return {@link F#NIL} for any other expression
   */
  public static @AllowNIL IExpr normal(IExpr expr) {
    if (expr.isAST(S.TabularColumn, 2) && expr.first().isList()) {
      return expr.first();
    }
    if (expr.isAST(S.TabularRow, 2) && (expr.first().isAssociation() || expr.first().isList())) {
      return expr.first();
    }
    IAssociation columns = columns(expr);
    if (columns == null) {
      return F.NIL;
    }
    int rows = rowCount(columns);
    IASTAppendable list = F.ListAlloc(rows);
    for (int r = 1; r <= rows; r++) {
      list.append(row(columns, r, allColumns(columns)));
    }
    return list;
  }

  private static IExpr tabular(IASTAppendable rules) {
    return F.unaryAST1(S.Tabular, F.assoc(rules));
  }

  /**
   * The table of rows given as associations. A key missing in a row is
   * <code>Missing("NotAvailable")</code> in that row.
   *
   * @return {@link F#NIL} if a row is not an association
   */
  private static @AllowNIL IExpr fromAssociations(IAST rows) {
    IASTAppendable keys = F.ListAlloc();
    for (IExpr row : rows) {
      if (!row.isAssociation()) {
        return F.NIL;
      }
      IAssociation assoc = (IAssociation) row;
      for (int i = 1; i < assoc.size(); i++) {
        IExpr key = assoc.getRule(i).first();
        if (!keys.contains(key)) {
          keys.append(key);
        }
      }
    }
    IASTAppendable rules = F.ListAlloc(keys.argSize());
    for (IExpr key : keys) {
      IASTAppendable column = F.ListAlloc(rows.argSize());
      for (IExpr row : rows) {
        column.append(((IAssociation) row).getValue(key, () -> F.Missing(F.stringx("NotAvailable"))));
      }
      rules.append(F.Rule(key, column));
    }
    return tabular(rules);
  }

  private static IExpr notAvailable() {
    return F.Missing(F.stringx("NotAvailable"));
  }

  /**
   * The key of the <code>j</code>-th column: the <code>j</code>-th of <code>keys</code>,
   * <code>"Column<i>j</i>"</code> after the last of them and <code>j</code> if there are no keys.
   */
  private static IExpr key(IAST keys, int j) {
    if (keys == null) {
      return F.ZZ(j);
    }
    return j <= keys.argSize() ? keys.get(j) : F.stringx("Column" + j);
  }

  /**
   * The message <code>Tabular::rlist</code> and <code>Failure("TabularRowList", {"MessageParameters"
   * -&gt; {rows}, "MessageTemplate" :&gt; Tabular::rlist})</code>.
   */
  private static IExpr rowListFailure(IAST rows, EvalEngine engine) {
    // Data `1` cannot be converted to a Tabular object since it is not a list of rows that are
    // all associations or lists of the same length.
    Errors.printMessage(S.Tabular, "rlist", F.list(rows), engine);
    return F.binaryAST2(S.Failure, F.stringx("TabularRowList"),
        F.list(F.Rule(F.stringx("MessageParameters"), F.list(rows)),
            F.RuleDelayed(F.stringx("MessageTemplate"),
                F.binaryAST2(S.MessageName, S.Tabular, F.stringx("rlist")))));
  }

  /**
   * The table of rows given as lists of the same length, with the column keys <code>keys</code>.
   * The columns after the last key are named <code>"Column<i>j</i>"</code>; keys after the last
   * column are left out.
   *
   * @param keys the column keys, or <code>null</code> for a table without keys
   * @return a <code>"TabularRowList"</code> failure if a row is not a list or the rows have
   *         different lengths
   */
  private static IExpr fromLists(IAST rows, IAST keys, EvalEngine engine) {
    int n = rows.argSize() == 0 ? (keys == null ? 0 : keys.argSize()) : -1;
    for (IExpr row : rows) {
      if (!row.isList() || (n >= 0 && row.argSize() != n)) {
        return rowListFailure(rows, engine);
      }
      n = row.argSize();
    }
    IASTAppendable rules = F.ListAlloc(n);
    for (int j = 1; j <= n; j++) {
      IASTAppendable column = F.ListAlloc(rows.argSize());
      for (IExpr row : rows) {
        column.append(row.getAt(j));
      }
      rules.append(F.Rule(key(keys, j), column));
    }
    return tabular(rules);
  }

  /**
   * The table of columns given as lists, with the column keys <code>keys</code>. A column shorter
   * than the longest one is filled up with <code>Missing("NotAvailable")</code>; the columns after
   * the last key are named <code>"Column<i>j</i>"</code>; keys after the last column are left out.
   *
   * @param keys the column keys, or <code>null</code> for a table without keys
   * @return {@link F#NIL} if a column is not a list
   */
  private static @AllowNIL IExpr fromColumnLists(IAST columns, IAST keys) {
    int rows = 0;
    for (IExpr column : columns) {
      if (!column.isList()) {
        return F.NIL;
      }
      rows = Math.max(rows, column.argSize());
    }
    IASTAppendable rules = F.ListAlloc(columns.argSize());
    for (int j = 1; j <= columns.argSize(); j++) {
      rules.append(F.Rule(key(keys, j), padded((IAST) columns.get(j), rows)));
    }
    return tabular(rules);
  }

  /** The table of an association of columns, filled up as {@link #fromColumnLists}. */
  private static @AllowNIL IExpr fromColumnAssociation(IAssociation data) {
    IASTAppendable keys = F.ListAlloc(data.argSize());
    IASTAppendable columns = F.ListAlloc(data.argSize());
    for (int j = 1; j < data.size(); j++) {
      IAST rule = data.getRule(j);
      keys.append(rule.first());
      columns.append(rule.second());
    }
    return fromColumnLists(columns, keys);
  }

  private static IAST padded(IAST column, int rows) {
    if (column.argSize() >= rows) {
      return column;
    }
    IASTAppendable result = F.ListAlloc(rows);
    result.appendArgs(column);
    for (int r = column.argSize(); r < rows; r++) {
      result.append(notAvailable());
    }
    return result;
  }

  /**
   * A table from a list of associations, an association of columns, a <code>Dataset</code> or a
   * table.
   *
   * @return {@link F#NIL} for anything else
   */
  private static @AllowNIL IExpr fromData(IExpr data, EvalEngine engine) {
    if (columns(data) != null) {
      return data;
    }
    if (data.isDataset()) {
      IExpr rows = ((IASTDataset) data).normal(false);
      if (!rows.isList()) {
        return F.NIL;
      }
      IAST names = ((IASTDataset) data).columnNames();
      if (names.argSize() == 1 && ((IAST) rows).forAll(x -> !x.isAssociation())) {
        // the rows of a dataset of one column are its values
        return tabular(F.ListAlloc(F.Rule(names.arg1(), rows)));
      }
      return fromAssociations((IAST) rows);
    }
    if (data.isList()) {
      IAST rows = (IAST) data;
      if (rows.forAll(x -> x.isAssociation())) {
        return fromAssociations(rows);
      }
      return fromLists(rows, null, engine);
    }
    if (data.isAssociation()) {
      return fromColumnAssociation((IAssociation) data);
    }
    return F.NIL;
  }

  // ---------------------------------------------------------------- parts

  /**
   * The row <code>r</code> (1-based) restricted to the columns at the 1-based positions: an
   * association, or a list in a table without keys.
   */
  private static IExpr row(IAssociation columns, int r, int[] positions) {
    if (isKeyless(columns)) {
      IASTAppendable values = F.ListAlloc(positions.length);
      for (int j : positions) {
        values.append(columns.getRule(j).second().getAt(r));
      }
      return values;
    }
    IASTAppendable rules = F.ListAlloc(positions.length);
    for (int j : positions) {
      IAST rule = columns.getRule(j);
      rules.append(F.Rule(rule.first(), rule.second().getAt(r)));
    }
    return F.assoc(rules);
  }

  /**
   * <code>true</code> if <code>spec</code> names a column by a key which is not one of the keys
   * of <code>columns</code>.
   */
  private static boolean isMissingKey(IExpr spec, IAssociation columns) {
    if (spec.isList()) {
      return ((IAST) spec).exists(x -> isMissingKey(x, columns));
    }
    if (spec.isInteger() || spec == S.All || spec.isAST(S.Span)) {
      return false;
    }
    for (int j = 1; j < columns.size(); j++) {
      if (columns.getRule(j).first().equals(spec)) {
        return false;
      }
    }
    return true;
  }

  private static int[] allColumns(IAssociation columns) {
    int[] positions = new int[columns.argSize()];
    for (int j = 0; j < positions.length; j++) {
      positions[j] = j + 1;
    }
    return positions;
  }

  /** The 1-based positions a part specification selects; one element and a flag for a single. */
  private static final class Selection {
    final int[] positions;
    final boolean single;

    Selection(int[] positions, boolean single) {
      this.positions = positions;
      this.single = single;
    }
  }

  /**
   * The positions <code>spec</code> selects among <code>n</code> rows or columns: an integer
   * (negative from the end), <code>All</code>, a <code>Span</code> or a list. Where
   * <code>keys</code> is not <code>null</code>, a key also selects its column.
   *
   * @return <code>null</code> if a position does not exist
   */
  private static Selection select(IExpr spec, int n, IAssociation keys) {
    if (spec == S.All) {
      int[] positions = new int[n];
      for (int i = 0; i < n; i++) {
        positions[i] = i + 1;
      }
      return new Selection(positions, false);
    }
    if (spec.isList()) {
      IAST list = (IAST) spec;
      int[] positions = new int[list.argSize()];
      for (int i = 1; i <= list.argSize(); i++) {
        Selection one = select(list.get(i), n, keys);
        if (one == null || !one.single) {
          return null;
        }
        positions[i - 1] = one.positions[0];
      }
      return new Selection(positions, false);
    }
    if (spec.isAST(S.Span) && (spec.argSize() == 2 || spec.argSize() == 3)) {
      int start = spec.first() == S.All ? 1 : index(spec.first(), n);
      int end = spec.second() == S.All ? n : index(spec.second(), n);
      int step = spec.argSize() == 3 ? spec.getAt(3).toIntDefault() : 1;
      if (start <= 0 || end <= 0 || step == 0 || step == Integer.MIN_VALUE) {
        return null;
      }
      int count = step > 0 ? (end >= start ? (end - start) / step + 1 : 0)
          : (start >= end ? (start - end) / -step + 1 : 0);
      int[] positions = new int[count];
      for (int i = 0; i < count; i++) {
        positions[i] = start + i * step;
      }
      return new Selection(positions, false);
    }
    if (keys != null && !spec.isInteger()) {
      for (int j = 1; j < keys.size(); j++) {
        if (keys.getRule(j).first().equals(spec)) {
          return new Selection(new int[] {j}, true);
        }
      }
      return null;
    }
    int i = index(spec, n);
    return i <= 0 ? null : new Selection(new int[] {i}, true);
  }

  /** The 1-based position of an integer part, negative counted from the end; 0 if none. */
  private static int index(IExpr spec, int n) {
    int i = spec.toIntDefault();
    if (i == Integer.MIN_VALUE || i == 0) {
      return 0;
    }
    if (i < 0) {
      i += n + 1;
    }
    return i >= 1 && i <= n ? i : 0;
  }

  /**
   * <code>table[[rows, columns, more...]]</code>: a value, a <code>TabularRow</code>, a
   * <code>TabularColumn</code> or a table of the selected rows and columns. Parts after the second
   * are parts of the value.
   *
   * @param specs the part specifications
   * @return {@link F#NIL} if <code>table</code> is not a table in normal form
   */
  public static @AllowNIL IExpr part(IExpr table, IAST specs, EvalEngine engine) {
    IAssociation columns = columns(table);
    if (columns == null || specs.argSize() == 0) {
      return F.NIL;
    }
    if (specs.argSize() == 1 && specs.arg1().isZero()) {
      return S.Tabular;
    }
    int rowCount = rowCount(columns);
    Selection rows = select(specs.arg1(), rowCount, null);
    if (rows == null) {
      // Part `1` of `2` does not exist.
      return Errors.printMessage(S.Part, "partw", F.list(specs.arg1(), table), engine);
    }
    Selection cols = specs.argSize() >= 2 ? select(specs.arg2(), columns.argSize(), columns)
        : select(S.All, columns.argSize(), columns);
    if (cols == null) {
      if (isMissingKey(specs.arg2(), columns)) {
        // The column part specification `1` includes columns that are not in the column keys.
        return Errors.printMessage(S.Part, "pcmiss", F.list(specs.arg2()), engine);
      }
      // Part `1` of `2` does not exist.
      return Errors.printMessage(S.Part, "partw", F.list(specs.arg2(), table), engine);
    }
    if (rows.single && cols.single) {
      IExpr value = columns.getRule(cols.positions[0]).second().getAt(rows.positions[0]);
      if (specs.argSize() > 2) {
        IASTAppendable rest = F.ast(S.Part, specs.argSize());
        rest.append(value);
        for (int i = 3; i < specs.size(); i++) {
          rest.append(specs.get(i));
        }
        return engine.evaluate(rest);
      }
      return value;
    }
    if (specs.argSize() > 2) {
      return F.NIL;
    }
    if (rows.single) {
      return F.unaryAST1(S.TabularRow, row(columns, rows.positions[0], cols.positions));
    }
    if (cols.single) {
      return F.unaryAST1(S.TabularColumn,
          pick((IAST) columns.getRule(cols.positions[0]).second(), rows.positions));
    }
    boolean keyless = isKeyless(columns);
    IASTAppendable rules = F.ListAlloc(cols.positions.length);
    for (int k = 0; k < cols.positions.length; k++) {
      IAST rule = columns.getRule(cols.positions[k]);
      // the columns of a table without keys are numbered again
      IExpr key = keyless ? F.ZZ(k + 1) : rule.first();
      rules.append(F.Rule(key, pick((IAST) rule.second(), rows.positions)));
    }
    return tabular(rules);
  }

  private static IAST pick(IAST column, int[] positions) {
    IASTAppendable list = F.ListAlloc(positions.length);
    for (int r : positions) {
      list.append(column.get(r));
    }
    return list;
  }

  // ---------------------------------------------------------------- the functions

  /**
   * <code>Tabular(rows, {key1, key2, ...})</code> - a table of the rows given as lists;
   * <code>Tabular(rows)</code> - without column keys;
   * <code>Tabular({assoc1, assoc2, ...})</code> - of the rows given as associations;
   * <code>Tabular(&lt;|key -&gt; column, ...|&gt;)</code> is the normal form.
   * <code>table[rows, columns]</code> is <code>table[[rows, columns]]</code>.
   */
  private static class Tabular extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head().isAST(S.Tabular, 2)) {
        return part(ast.head(), ast, engine);
      }
      if (ast.isAST1()) {
        if (columns(ast) != null) {
          return F.NIL;
        }
        if (ast.arg1().isAST(S.Tabular, 2)) {
          return columns(ast.arg1()) == null ? F.NIL : ast.arg1();
        }
        return fromData(ast.arg1(), engine);
      }
      if (ast.isAST2() && ast.arg1().isList() && ast.arg2().isList()) {
        return fromLists((IAST) ast.arg1(), (IAST) ast.arg2(), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ast.head().isAST() ? null : ARGS_1_2;
    }
  }

  /**
   * <code>ToTabular(data)</code> - a table from a list of associations, an association of columns
   * or a <code>Dataset</code>; <code>ToTabular(rows, "Rows", "ColumnKeys" -&gt; keys)</code> and
   * <code>ToTabular(columns, "Columns", "ColumnKeys" -&gt; keys)</code> - from lists of values.
   */
  private static class ToTabular extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr data = ast.arg1();
      if (ast.isAST1()) {
        return fromData(data, engine);
      }
      IExpr orientation = ast.arg2();
      IExpr keys = F.NIL;
      for (int i = 3; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (option.isRuleAST() && option.first().isString("ColumnKeys")
            && option.second().isList()) {
          keys = option.second();
        } else {
          return F.NIL;
        }
      }
      if (orientation.isString("Rows")) {
        if (keys.isPresent() && data.isList()) {
          return fromLists((IAST) data, (IAST) keys, engine);
        }
        return keys.isPresent() ? F.NIL : fromData(data, engine);
      }
      if (orientation.isString("Columns")) {
        if (data.isList()) {
          return fromColumnLists((IAST) data, keys.isPresent() ? (IAST) keys : null);
        }
        return keys.isPresent() || !data.isAssociation() ? F.NIL
            : fromColumnAssociation((IAssociation) data);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /**
   * <code>ColumnKeys(table)</code> - the keys of the columns of a table, <code>None</code> for a
   * table without keys.
   */
  private static class ColumnKeys extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAssociation columns = columns(ast.arg1());
      if (columns == null) {
        return F.NIL;
      }
      if (isKeyless(columns)) {
        return S.None;
      }
      IASTAppendable keys = F.ListAlloc(columns.argSize());
      for (int j = 1; j < columns.size(); j++) {
        keys.append(columns.getRule(j).first());
      }
      return keys;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private TabularFunctions() {}
}
