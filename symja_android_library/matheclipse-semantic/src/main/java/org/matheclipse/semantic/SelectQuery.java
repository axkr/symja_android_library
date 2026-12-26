package org.matheclipse.semantic;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * A <code>SELECT</code> query and the operators applied to its solutions. An operator which comes
 * after a clause it would have to be evaluated before gets a query of its own, with this one as
 * subquery.
 */
final class SelectQuery {

  /** The clauses in the order SPARQL evaluates them. */
  private enum Clause {
    WHERE, GROUP, SELECT, ORDER, DISTINCT, LIMIT
  }

  /** The <code>WHERE</code> clause without the braces. */
  private String where;

  /** The names of the variables of the solutions; empty if they aren't known. */
  private List<String> names;

  /** The items after <code>SELECT</code>, or <code>null</code> for the variables. */
  private String selection;

  private String group = "";

  private String order = "";

  private String distinct = "";

  private String limit = "";

  /** The last clause which is in use. */
  private Clause last = Clause.WHERE;

  private SelectQuery(String where, Set<String> names) {
    this.where = where;
    this.names = new ArrayList<>(names);
  }

  /**
   * The query <code>SPARQLSelect(pattern)</code> or <code>SPARQLSelect(pattern -&gt; items)</code>
   * with its options.
   */
  static SelectQuery of(IAST select) {
    if (select.head() != GraphStore.SPARQLSelect || select.isEmpty()) {
      throw SemanticException.form(select);
    }
    IExpr pattern = select.arg1();
    IExpr projection = F.NIL;
    if (pattern.isRuleAST() && !pattern.first().isString()) {
      projection = pattern.second();
      pattern = pattern.first();
    }
    SparqlWriter writer = new SparqlWriter().pattern(pattern);
    SelectQuery query = new SelectQuery(writer.toString(), writer.variables());

    IExpr orderBy = F.NIL;
    IExpr limitTo = F.CInfinity;
    IExpr offset = F.C0;
    for (int i = 2; i < select.size(); i++) {
      IExpr option = select.get(i);
      String name = option.isRuleAST() ? option.first().toString() : "";
      IExpr value = option.isRuleAST() ? option.second() : F.NIL;
      switch (name) {
        case "Distinct":
          query.distinct = value.isTrue() ? "DISTINCT " : query.distinct;
          break;
        case "Reduced":
          query.distinct = value.isTrue() ? "REDUCED " : query.distinct;
          break;
        case "OrderBy":
          orderBy = value == S.None ? F.NIL : value;
          break;
        case "Limit":
          limitTo = value;
          break;
        case "Offset":
          offset = value;
          break;
        default:
          throw SemanticException.form(option);
      }
    }
    if (projection.isPresent()) {
      query.project(projection);
    }
    if (orderBy.isPresent()) {
      query.orderBy(orderBy);
    }
    if (!limitTo.isInfinity() || !offset.isZero()) {
      query.limit(limitTo, offset);
    } else if (!query.distinct.isEmpty()) {
      query.last = Clause.DISTINCT;
    }
    return query;
  }

  /** A query with the given solutions, a list of associations. */
  static SelectQuery ofSolutions(IAST solutions) {
    Set<IExpr> keys = new LinkedHashSet<>();
    List<IAST> rows = new ArrayList<>();
    for (IExpr solution : solutions) {
      IAST rules = RdfTerms.rules(solution);
      if (rules.isNIL()) {
        throw SemanticException.form(solution);
      }
      rules.forEach((IExpr rule) -> keys.add(rule.first()));
      rows.add(rules);
    }
    // a solution without variables is one, too
    IASTAppendable names = F.ListAlloc(keys.size() + 1);
    keys.forEach(names::append);
    if (keys.isEmpty()) {
      names.append(F.stringx("_"));
    }
    IASTAppendable values = F.ListAlloc(rows.size());
    for (IAST row : rows) {
      IASTAppendable cells = F.ListAlloc(names.argSize());
      for (IExpr name : names) {
        IExpr cell = S.Undefined;
        for (IExpr rule : row) {
          if (rule.first().equals(name)) {
            cell = SparqlEngine.toConstant(rule.second());
          }
        }
        cells.append(cell);
      }
      values.append(cells);
    }
    SparqlWriter writer =
        new SparqlWriter().pattern(F.binaryAST2(GraphStore.SPARQLValues, names, values));
    return new SelectQuery(writer.toString(), writer.variables());
  }

  /** Is <code>expr</code> one of the operators {@link #apply(IAST)} takes? */
  static boolean isModifier(IExpr expr) {
    IExpr head = expr.head();
    return expr.isAST() && (head == GraphStore.SPARQLAggregate || head == GraphStore.SPARQLDistinct
        || head == GraphStore.SPARQLLimit || head == GraphStore.SPARQLOrderBy
        || head == GraphStore.SPARQLProject);
  }

  /** Apply an operator to the solutions of this query. */
  SelectQuery apply(IAST modifier) {
    IExpr head = modifier.head();
    int argSize = modifier.argSize();
    if (head == GraphStore.SPARQLDistinct && argSize == 0) {
      after(Clause.DISTINCT);
      distinct = "DISTINCT ";
    } else if (head == GraphStore.SPARQLLimit && (argSize == 1 || argSize == 2)) {
      limit(modifier.arg1(), argSize == 2 ? modifier.arg2() : F.C0);
    } else if (head == GraphStore.SPARQLOrderBy && argSize == 1) {
      orderBy(modifier.arg1());
    } else if (head == GraphStore.SPARQLProject && argSize == 1) {
      project(modifier.arg1());
    } else if (head == GraphStore.SPARQLAggregate && argSize >= 1 && argSize <= 4) {
      aggregate(modifier);
    } else {
      throw SemanticException.form(modifier);
    }
    return this;
  }

  List<String> names() {
    return names;
  }

  /** Make sure that <code>clause</code> can be added: this query becomes a subquery if not. */
  private void after(Clause clause) {
    if (last.compareTo(clause) >= 0) {
      where = "{ " + this + " } ";
      selection = null;
      group = "";
      order = "";
      distinct = "";
      limit = "";
    }
    last = clause;
  }

  private void project(IExpr items) {
    if (last == Clause.ORDER && selection == null) {
      // the sorted solutions stay sorted by variables which aren't selected
      select(items);
      return;
    }
    after(Clause.SELECT);
    select(items);
  }

  private void select(IExpr items) {
    SparqlWriter writer = new SparqlWriter();
    List<String> selected = new ArrayList<>();
    for (IExpr item : items.makeList()) {
      if (item.isRuleAST()) {
        String name = SparqlWriter.variableName(item.first());
        writer.append("(").expression(item.second()).append(" AS ?" + name + ") ");
        selected.add(name);
      } else {
        String name = SparqlWriter.variableName(item);
        writer.append("?" + name + " ");
        selected.add(name);
      }
    }
    if (selected.isEmpty()) {
      throw SemanticException.form(items);
    }
    selection = writer.toString();
    names = selected;
  }

  private void aggregate(IAST aggregate) {
    after(Clause.GROUP);
    if (aggregate.argSize() >= 2 && aggregate.arg2() != S.None) {
      SparqlWriter writer = new SparqlWriter();
      for (IExpr key : aggregate.arg2().makeList()) {
        if (key.isRuleAST()) {
          writer.append("(").expression(key.second())
              .append(" AS ?" + SparqlWriter.variableName(key.first()) + ") ");
        } else if (key.isString()) {
          writer.append("?" + SparqlWriter.variableName(key) + " ");
        } else {
          writer.append("(").expression(key).append(") ");
        }
      }
      group = writer.toString().isEmpty() ? "" : " GROUP BY " + writer;
    }
    if (aggregate.argSize() >= 3 && !aggregate.arg3().isTrue()) {
      group += " HAVING (" + new SparqlWriter().expression(aggregate.arg3()) + ")";
    }
    last = Clause.SELECT;
    select(aggregate.arg1());
    if (aggregate.argSize() == 4 && aggregate.arg4() != S.None) {
      orderBy(aggregate.arg4());
    }
  }

  private void orderBy(IExpr keys) {
    after(Clause.ORDER);
    SparqlWriter writer = new SparqlWriter();
    for (IExpr key : keys.makeList()) {
      boolean descending = false;
      if (key.isRuleAST()) {
        descending = key.second().isString("Descending");
        if (!descending && !key.second().isString("Ascending")) {
          throw SemanticException.form(key);
        }
        key = key.first();
      }
      writer.append(descending ? " DESC(" : " ASC(");
      if (key.isString()) {
        writer.variable(SparqlWriter.variableName(key));
      } else {
        writer.expression(key);
      }
      writer.append(")");
    }
    order = " ORDER BY" + writer;
  }

  private void limit(IExpr count, IExpr offset) {
    after(Clause.LIMIT);
    int skip = offset.toIntDefault();
    int n = count.toIntDefault();
    if (skip < 0 || (n < 0 && !count.isInfinity())) {
      throw SemanticException.form(F.List(count, offset));
    }
    limit = (n < 0 ? "" : " LIMIT " + n) + (skip == 0 ? "" : " OFFSET " + skip);
  }

  @Override
  public String toString() {
    StringBuilder text = new StringBuilder("SELECT ").append(distinct);
    if (selection != null) {
      text.append(selection);
    } else if (names.isEmpty()) {
      text.append("* ");
    } else {
      names.forEach(name -> text.append('?').append(name).append(' '));
    }
    return text.append("WHERE { ").append(where).append("}").append(group).append(order)
        .append(limit).toString();
  }
}
