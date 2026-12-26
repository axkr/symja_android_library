package org.matheclipse.semantic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.rio.helpers.NTriplesUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IPatternObject;

/**
 * Writes the patterns, expressions and templates of a symbolic query as SPARQL text. Input without
 * a SPARQL form throws a {@link SemanticException} which names it.
 */
final class SparqlWriter {

  /** The functions of SPARQL 1.1 by their lower case names. */
  private static final Map<String, String> FUNCTIONS = functions("BOUND", "IF", "COALESCE",
      "sameTerm", "isIRI", "isURI", "isBlank", "isLiteral", "isNumeric", "STR", "LANG", "DATATYPE",
      "IRI", "URI", "BNODE", "STRDT", "STRLANG", "UUID", "STRUUID", "STRLEN", "SUBSTR", "UCASE",
      "LCASE", "STRSTARTS", "STRENDS", "CONTAINS", "STRBEFORE", "STRAFTER", "ENCODE_FOR_URI",
      "CONCAT", "langMatches", "REGEX", "REPLACE", "ABS", "ROUND", "CEIL", "FLOOR", "RAND", "NOW",
      "YEAR", "MONTH", "DAY", "HOURS", "MINUTES", "SECONDS", "TIMEZONE", "TZ", "MD5", "SHA1",
      "SHA256", "SHA384", "SHA512", "COUNT", "SUM", "MIN", "MAX", "AVG", "GROUP_CONCAT", "SAMPLE");

  /** The functions of a group of solutions, which take the option <code>"Distinct"</code>. */
  private static final Set<String> AGGREGATES =
      Set.of("count", "sum", "min", "max", "avg", "group_concat", "sample");

  /** Built-in functions which mean the same as a function of SPARQL. */
  private static final Map<IBuiltInSymbol, String> SYMBOLS = Map.ofEntries( //
      Map.entry(S.Abs, "ABS"), //
      Map.entry(S.Ceiling, "CEIL"), //
      Map.entry(S.Floor, "FLOOR"), //
      Map.entry(S.If, "IF"), //
      Map.entry(S.StringContainsQ, "CONTAINS"), //
      Map.entry(S.StringEndsQ, "STRENDS"), //
      Map.entry(S.StringJoin, "CONCAT"), //
      Map.entry(S.StringLength, "STRLEN"), //
      Map.entry(S.StringStartsQ, "STRSTARTS"), //
      Map.entry(S.ToLowerCase, "LCASE"), //
      Map.entry(S.ToUpperCase, "UCASE"));

  private static final Map<IBuiltInSymbol, String> COMPARISONS = Map.of( //
      S.Equal, " = ", S.Unequal, " != ", S.Less, " < ", S.LessEqual, " <= ", S.Greater, " > ",
      S.GreaterEqual, " >= ");

  private static final Pattern VARIABLE_NAME = Pattern.compile("[\\p{L}\\d_]+");

  private final StringBuilder out = new StringBuilder();

  /** The names of the variables in the order they are written. */
  private final Set<String> variables = new LinkedHashSet<>();

  private static Map<String, String> functions(String... names) {
    Map<String, String> functions = new java.util.HashMap<>();
    for (String name : names) {
      functions.put(name.toLowerCase(Locale.ROOT), name);
    }
    return functions;
  }

  Set<String> variables() {
    return variables;
  }

  @Override
  public String toString() {
    return out.toString();
  }

  SparqlWriter append(String text) {
    out.append(text);
    return this;
  }

  // ------------------------------------------------------------------------------- names

  /** The name in <code>SPARQLVariable("name")</code> or <code>"name"</code>. */
  static String variableName(IExpr expr) {
    IExpr name = expr.isAST(GraphStore.SPARQLVariable, 2) ? expr.first() : expr;
    if (!name.isString() || !VARIABLE_NAME.matcher(name.toString()).matches()) {
      throw SemanticException.form(expr);
    }
    return name.toString();
  }

  SparqlWriter variable(String name) {
    variables.add(name);
    out.append('?').append(name);
    return this;
  }

  /** The text of a node, which means the same in SPARQL as in N-Triples. */
  static String node(IExpr expr) {
    return node(RdfTerms.toValue(expr));
  }

  static String node(Value value) {
    return NTriplesUtil.toNTriplesString(value);
  }

  // ------------------------------------------------------------------------------- patterns

  /** A pattern between braces. */
  SparqlWriter group(IExpr pattern) {
    out.append("{ ");
    pattern(pattern);
    out.append("}");
    return this;
  }

  /** The elements of a group, each with a blank after it. */
  SparqlWriter pattern(IExpr pattern) {
    if (pattern.isList()) {
      return elements(flat((IAST) pattern, new ArrayList<>()));
    }
    if (!pattern.isAST()) {
      throw SemanticException.form(pattern);
    }
    IAST ast = (IAST) pattern;
    IExpr head = ast.head();
    if (head == GraphStore.RDFTriple && ast.isAST3()) {
      term(ast.arg1()).append(" ").term(ast.arg2()).append(" ").term(ast.arg3()).append(" . ");
    } else if (head == S.Condition && ast.isAST2()) {
      pattern(ast.arg1());
      filter(ast.arg2());
    } else if (head == GraphStore.SPARQLFilter && ast.isAST1()) {
      filter(ast.arg1());
    } else if (head == GraphStore.SPARQLOptional && ast.isAST1()) {
      append("OPTIONAL ").group(ast.arg1()).append(" ");
    } else if (head == S.Alternatives && ast.argSize() > 0) {
      for (int i = 1; i < ast.size(); i++) {
        append(i > 1 ? "UNION " : "").group(ast.get(i)).append(" ");
      }
    } else if (head == S.Except && ast.isAST1()) {
      append("MINUS ").group(ast.arg1()).append(" ");
    } else if (head == GraphStore.SPARQLPropertyPath && ast.isAST3()) {
      term(ast.arg1()).append(" ");
      sequence(ast.arg2()).append(" ").term(ast.arg3()).append(" . ");
    } else if (ast.isRuleAST()) {
      append("BIND(").expression(ast.arg2()).append(" AS ").variable(variableName(ast.arg1()))
          .append(") ");
    } else if (head == GraphStore.SPARQLValues && ast.isAST2()) {
      values(ast);
    } else if (head == GraphStore.SPARQLSelect) {
      SelectQuery query = SelectQuery.of(ast);
      variables.addAll(query.names());
      append("{ ").append(query.toString()).append(" } ");
    } else if (head == GraphStore.SPARQLGraph && ast.isAST2()) {
      append("GRAPH ").term(ast.arg1()).append(" ").group(ast.arg2()).append(" ");
    } else if (head == GraphStore.SPARQLService && ast.isAST2()) {
      IExpr address = ast.arg1();
      append("SERVICE ").term(address.isString() ? F.unaryAST1(S.URL, address) : address)
          .append(" ").group(ast.arg2()).append(" ");
    } else {
      throw SemanticException.form(pattern);
    }
    return this;
  }

  /**
   * The elements of a list. A filter in SPARQL is one for its whole group, also for what comes
   * after it. If this can make a difference for a condition, the elements up to it get a group of
   * their own.
   */
  private SparqlWriter elements(List<IExpr> list) {
    int start = out.length();
    Set<String> bound = new HashSet<>();
    for (int i = 0; i < list.size(); i++) {
      IExpr each = list.get(i);
      pattern(each);
      Set<String> tested = new HashSet<>();
      while (each.isAST(S.Condition, 3)) {
        // the condition is held
        variables(EvalEngine.get().evalQuiet(each.second()), tested);
        each = each.first();
      }
      if (each.isAST(GraphStore.RDFTriple) || each.isAST(GraphStore.SPARQLPropertyPath)) {
        variables(each, bound);
      }
      if (i < list.size() - 1 && !bound.containsAll(tested)) {
        out.insert(start, "{ ");
        append("} ");
      }
    }
    return this;
  }

  /** The elements of a list and of the lists in it, which are all in one group. */
  private static List<IExpr> flat(IAST list, List<IExpr> elements) {
    for (IExpr each : list) {
      if (each.isList()) {
        flat((IAST) each, elements);
      } else {
        elements.add(each);
      }
    }
    return elements;
  }

  /** Add the names of the variables in an expression. */
  private static void variables(IExpr expr, Set<String> names) {
    if (expr.isAST(GraphStore.SPARQLVariable, 2)) {
      names.add(expr.first().toString());
    } else if (expr.isAST()) {
      variables(expr.head(), names);
      ((IAST) expr).forEach((Consumer<IExpr>) x -> variables(x, names));
    }
  }

  private void filter(IExpr condition) {
    append("FILTER(").expression(condition).append(") ");
  }

  private SparqlWriter term(IExpr expr) {
    if (expr.isAST(GraphStore.SPARQLVariable)) {
      return variable(variableName(expr));
    }
    if (expr.isAST(GraphStore.RDFCollection, 2) && expr.first().isList()) {
      append("( ");
      ((IAST) expr.first()).forEach((Consumer<IExpr>) x -> term(x).append(" "));
      return append(")");
    }
    return append(node(expr));
  }

  private void values(IAST ast) {
    IExpr names = ast.arg1();
    if (!ast.arg2().isList()) {
      throw SemanticException.form(ast);
    }
    IAST rows = (IAST) ast.arg2();
    boolean single = !names.isList();
    IAST nameList = names.makeList();
    append("VALUES (");
    nameList.forEach((Consumer<IExpr>) name -> variable(variableName(name)).append(" "));
    append(") { ");
    for (IExpr row : rows) {
      IExpr cells = single ? F.list(row) : row;
      if (!cells.isList() || cells.argSize() != nameList.argSize()) {
        throw SemanticException.form(ast);
      }
      append("(");
      for (IExpr cell : (IAST) cells) {
        append(cell == S.Undefined ? "UNDEF" : node(cell)).append(" ");
      }
      append(") ");
    }
    append("} ");
  }

  // ------------------------------------------------------------------------------- paths

  /** The steps of a path one after the other. */
  private SparqlWriter sequence(IExpr steps) {
    if (!steps.isList() && !steps.isSequence()) {
      return path(steps);
    }
    IAST list = (IAST) steps;
    if (list.isEmpty()) {
      throw SemanticException.form(steps);
    }
    append("(");
    for (int i = 1; i < list.size(); i++) {
      append(i > 1 ? "/" : "").path(list.get(i));
    }
    return append(")");
  }

  private SparqlWriter path(IExpr step) {
    if (RdfTerms.isURL(step)) {
      return append(node(step));
    }
    if (step.isAST(GraphStore.SPARQLInverseProperty, 2)) {
      return append("^").path(step.first());
    }
    if (step.isList() || step.isSequence()) {
      return sequence(step);
    }
    if (step instanceof IPatternObject) {
      // p.. and p... are objects of the pattern matcher
      return path(((IPatternObject) step).toFullFormAST());
    }
    if (step.isAST(S.Alternatives) && step.argSize() > 0) {
      return alternatives((IAST) step, this::path);
    }
    if (step.isAST(S.Repeated, 2)) {
      return append("(").path(step.first()).append(")+");
    }
    if (step.isAST(S.RepeatedNull, 2)) {
      return append("(").path(step.first()).append(")*");
    }
    if (step.isAST(S.RepeatedNull, 3) && step.second().isOne()
        || step.isAST(S.Repeated, 3) && step.second().equals(F.List(F.C0, F.C1))) {
      return append("(").path(step.first()).append(")?");
    }
    if (step.isAST(S.Except, 2)) {
      IExpr excluded = step.first();
      append("!");
      return alternatives(excluded.isAST(S.Alternatives) ? (IAST) excluded : F.list(excluded),
          x -> {
            if (!RdfTerms.isURL(x) && !(x.isAST(GraphStore.SPARQLInverseProperty, 2)
                && RdfTerms.isURL(x.first()))) {
              throw SemanticException.form(step);
            }
            path(x);
          });
    }
    throw SemanticException.form(step);
  }

  private SparqlWriter alternatives(IAST steps, Consumer<IExpr> write) {
    append("(");
    for (int i = 1; i < steps.size(); i++) {
      append(i > 1 ? "|" : "");
      write.accept(steps.get(i));
    }
    return append(")");
  }

  // ------------------------------------------------------------------------------- expressions

  /**
   * An expression of a filter, a binding or an aggregate. It is evaluated first, as
   * <code>/;</code> and <code>:&gt;</code> hold it. A function such as <code>StringLength</code>
   * would complain about a variable of the query.
   */
  SparqlWriter expression(IExpr expr) {
    return evaluated(EvalEngine.get().evalQuiet(expr));
  }

  private SparqlWriter evaluated(IExpr expr) {
    if (expr.isAST(GraphStore.SPARQLVariable)) {
      return variable(variableName(expr));
    }
    if (expr.isFraction()) {
      IFraction fraction = (IFraction) expr;
      return append("(" + fraction.numerator() + " / " + fraction.denominator() + ")");
    }
    if (!expr.isAST()) {
      return append(node(expr));
    }
    IAST ast = (IAST) expr;
    IExpr head = ast.head();
    if (head.isAST(GraphStore.SPARQLEvaluation)) {
      return function((IAST) head, ast);
    }
    if (head.isBuiltInSymbol()) {
      String comparison = COMPARISONS.get(head);
      if (comparison != null && ast.argSize() > 1) {
        append("(");
        for (int i = 1; i < ast.argSize(); i++) {
          append(i > 1 ? " && " : "").evaluated(ast.get(i)).append(comparison)
              .evaluated(ast.get(i + 1));
        }
        return append(")");
      }
      String function = SYMBOLS.get(head);
      if (function != null) {
        return call(function, ast);
      }
      if (ast.argSize() > 0) {
        if (head == S.And) {
          return infix(" && ", ast);
        }
        if (head == S.Or) {
          return infix(" || ", ast);
        }
        if (head == S.Plus) {
          return infix(" + ", ast);
        }
        if (head == S.Times) {
          return product(ast);
        }
      }
      if (head == S.Not && ast.isAST1()) {
        return append("(!").evaluated(ast.arg1()).append(")");
      }
      if (ast.isPower() && ast.exponent().isInteger()) {
        return power(ast);
      }
      if (head == S.MemberQ && ast.isAST2() && ast.arg1().isList()) {
        return append("(").evaluated(ast.arg2()).append(" IN ").arguments((IAST) ast.arg1())
            .append(")");
      }
      if (head == S.StringMatchQ && ast.isAST2() && ast.arg2().isAST(S.RegularExpression, 2)
          && ast.arg2().first().isString()) {
        return append("REGEX(").evaluated(ast.arg1())
            .append(", " + node(F.stringx("^(?:" + ast.arg2().first() + ")$")) + ")");
      }
    }
    return append(node(expr));
  }

  /** A product, with one division for all factors with a negative exponent. */
  private SparqlWriter product(IAST times) {
    IASTAppendable numerator = F.ast(S.Times);
    IASTAppendable denominator = F.ast(S.Times);
    for (IExpr factor : times) {
      if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isNegative()) {
        IExpr exponent = factor.exponent().negate();
        denominator.append(exponent.isOne() ? factor.base() : F.Power(factor.base(), exponent));
      } else if (factor.isFraction()) {
        numerator.append(((IFraction) factor).numerator());
        denominator.append(((IFraction) factor).denominator());
      } else {
        numerator.append(factor);
      }
    }
    if (denominator.isEmpty()) {
      return infix(" * ", times);
    }
    if (numerator.isEmpty()) {
      numerator.append(F.C1);
    }
    return append("(").infix(" * ", numerator).append(" / ").infix(" * ", denominator).append(")");
  }

  /** A power with a small exponent as product; SPARQL has no operator for it. */
  private SparqlWriter power(IAST power) {
    int n = ((IInteger) power.exponent()).toIntDefault();
    if (n == 0 || Math.abs(n) > 16) {
      throw SemanticException.form(power);
    }
    append(n < 0 ? "(1 / (" : "((");
    for (int i = 0; i < Math.abs(n); i++) {
      append(i > 0 ? " * " : "").evaluated(power.base());
    }
    return append("))");
  }

  private SparqlWriter infix(String operator, IAST ast) {
    append("(");
    for (int i = 1; i < ast.size(); i++) {
      append(i > 1 ? operator : "").evaluated(ast.get(i));
    }
    return append(")");
  }

  private SparqlWriter call(String name, IAST ast) {
    return append(name).arguments(ast);
  }

  private SparqlWriter arguments(IAST ast) {
    append("(");
    for (int i = 1; i < ast.size(); i++) {
      append(i > 1 ? ", " : "").evaluated(ast.get(i));
    }
    return append(")");
  }

  /**
   * <code>SPARQLEvaluation("name", options)(args)</code>; a <code>URL</code> as name is a function
   * with this IRI, such as a conversion to a datatype. The options are <code>"Distinct"</code> of
   * an aggregate and <code>"Separator"</code> of <code>"GROUP_CONCAT"</code>.
   */
  private SparqlWriter function(IAST operator, IAST call) {
    IExpr name = operator.argSize() > 0 ? operator.arg1() : F.NIL;
    String key = name.isString() ? name.toString().toLowerCase(Locale.ROOT) : "";
    boolean isAggregate = AGGREGATES.contains(key);
    String distinct = "";
    String separator = "";
    for (int i = 2; i < operator.size(); i++) {
      IExpr option = operator.get(i);
      IExpr value = option.isRuleAST() ? option.second() : F.NIL;
      if (isAggregate && value.isPresent() && option.first().isString("Distinct")
          && (value.isTrue() || value.isFalse())) {
        distinct = value.isTrue() ? "DISTINCT " : "";
      } else if (key.equals("group_concat") && value.isString()
          && option.first().isString("Separator")) {
        separator = "; SEPARATOR=" + node(value);
      } else {
        throw SemanticException.form(call);
      }
    }
    if (RdfTerms.isURL(name)) {
      return call(node(name), call);
    }
    if (isAggregate) {
      if (call.isAST1()) {
        return append(FUNCTIONS.get(key) + "(" + distinct).evaluated(call.arg1())
            .append(separator + ")");
      }
      if (key.equals("count") && call.isAST0()) {
        return append("COUNT(" + distinct + "*)");
      }
      throw SemanticException.form(call);
    }
    switch (key) {
      case "exists":
      case "not exists":
        if (call.isAST1()) {
          return append(key.toUpperCase(Locale.ROOT)).append(" ").group(call.arg1());
        }
        break;
      case "in":
      case "not in":
        if (call.isAST2() && call.arg2().isList()) {
          return append("(").evaluated(call.arg1())
              .append(" " + key.toUpperCase(Locale.ROOT) + " ").arguments((IAST) call.arg2())
              .append(")");
        }
        break;
      case "logical-and":
        return infix(" && ", call);
      case "logical-or":
        return infix(" || ", call);
      default:
        break;
    }
    String function = FUNCTIONS.get(key);
    if (function == null) {
      throw SemanticException.form(call);
    }
    return call(function, call);
  }

  // ------------------------------------------------------------------------------- updates

  /** The text of an update. */
  static String update(IAST update) {
    IExpr head = update.head();
    SparqlWriter w = new SparqlWriter();
    if (head == GraphStore.SPARQLInsertData && update.isAST1()) {
      return w.append("INSERT DATA ").group(update.arg1()).toString();
    }
    if (head == GraphStore.SPARQLDeleteData && update.isAST1()) {
      return w.append("DELETE DATA ").group(update.arg1()).toString();
    }
    if (head == GraphStore.SPARQLInsert && update.isAST1() && update.arg1().isRuleAST()) {
      return w.append("INSERT ").group(update.arg1().second()).append(" WHERE ")
          .group(update.arg1().first()).toString();
    }
    if (head == GraphStore.SPARQLDelete && update.isAST1()) {
      if (update.arg1().isRuleAST()) {
        return w.append("DELETE ").group(update.arg1().second()).append(" WHERE ")
            .group(update.arg1().first()).toString();
      }
      return w.append("DELETE WHERE ").group(update.arg1()).toString();
    }
    if (head == GraphStore.SPARQLDeleteInsert && update.isAST3()) {
      return w.append("DELETE ").group(update.arg1()).append(" INSERT ")
          .group(update.arg2()).append(" WHERE ").group(update.arg3()).toString();
    }
    if (head == GraphStore.SPARQLClear && update.isAST1()) {
      IExpr graph = update.arg1();
      if (RdfTerms.isURL(graph)) {
        return "CLEAR GRAPH " + node(graph);
      }
      if (graph.isString("Default") || graph.isString("Named") || graph.isString("All")) {
        return "CLEAR " + graph.toString().toUpperCase(Locale.ROOT);
      }
    }
    throw SemanticException.form(update);
  }

  /** The text of a query <code>SPARQLAsk(...)</code> or <code>SPARQLConstruct(...)</code>. */
  static String askOrConstruct(IAST query) {
    SparqlWriter w = new SparqlWriter();
    if (query.isAST(GraphStore.SPARQLAsk, 2)) {
      return w.append("ASK ").group(query.arg1()).toString();
    }
    if (query.isAST(GraphStore.SPARQLConstruct, 2)) {
      boolean isRule = query.arg1().isRuleAST();
      IExpr pattern = isRule ? query.arg1().first() : query.arg1();
      IExpr template = isRule ? query.arg1().second() : pattern;
      return w.append("CONSTRUCT ").group(template).append(" WHERE ").group(pattern).toString();
    }
    throw SemanticException.form(query);
  }
}
