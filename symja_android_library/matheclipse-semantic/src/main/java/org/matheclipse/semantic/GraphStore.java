package org.matheclipse.semantic;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.paclet.PackageResolver;

/**
 * The functions of the context <code>GraphStore`</code>: RDF graphs, and SPARQL queries and updates
 * as operators on them. After <code>Needs("GraphStore`")</code> they are found without the context.
 */
final class GraphStore {

  static final String CONTEXT_NAME = "GraphStore`";

  private static final Context CONTEXT = new Context(CONTEXT_NAME);

  // the parts of a graph
  static final IBuiltInSymbol RDFBlankNode = define("RDFBlankNode", new BlankNode());
  static final IBuiltInSymbol RDFCollection = data("RDFCollection", 1, 1);
  static final IBuiltInSymbol RDFLiteral = data("RDFLiteral", 2, 2);
  static final IBuiltInSymbol RDFStore = data("RDFStore", 1, 2);
  static final IBuiltInSymbol RDFString = data("RDFString", 2, 2);
  static final IBuiltInSymbol RDFTriple = data("RDFTriple", 3, 3);

  // the parts of a query
  static final IBuiltInSymbol SPARQLEvaluation = data("SPARQLEvaluation", 1, 2);
  static final IBuiltInSymbol SPARQLFilter = data("SPARQLFilter", 1, 1);
  static final IBuiltInSymbol SPARQLGraph = data("SPARQLGraph", 2, 2);
  static final IBuiltInSymbol SPARQLInverseProperty = data("SPARQLInverseProperty", 1, 1);
  static final IBuiltInSymbol SPARQLOptional = data("SPARQLOptional", 1, 1);
  static final IBuiltInSymbol SPARQLPropertyPath = data("SPARQLPropertyPath", 3, 3);
  static final IBuiltInSymbol SPARQLService = data("SPARQLService", 2, 2);
  static final IBuiltInSymbol SPARQLValues = data("SPARQLValues", 2, 2);
  static final IBuiltInSymbol SPARQLVariable = data("SPARQLVariable", 1, 1);
  static final IBuiltInSymbol SPARQLEntailmentRegime = data("SPARQLEntailmentRegime", 0, 0);

  // queries
  static final IBuiltInSymbol SPARQLSelect = define("SPARQLSelect", new QueryOperator(1, 6));
  static final IBuiltInSymbol SPARQLAsk = define("SPARQLAsk", new QueryOperator(1, 1));
  static final IBuiltInSymbol SPARQLConstruct = define("SPARQLConstruct", new QueryOperator(1, 1));
  static final IBuiltInSymbol SPARQLQuery = define("SPARQLQuery", new QueryText());

  // operators on the solutions of a query
  static final IBuiltInSymbol SPARQLAggregate = define("SPARQLAggregate", new Modifier(1, 4));
  static final IBuiltInSymbol SPARQLDistinct = define("SPARQLDistinct", new Modifier(0, 0));
  static final IBuiltInSymbol SPARQLLimit = define("SPARQLLimit", new Modifier(1, 2));
  static final IBuiltInSymbol SPARQLOrderBy = define("SPARQLOrderBy", new Modifier(1, 1));
  static final IBuiltInSymbol SPARQLProject = define("SPARQLProject", new Modifier(1, 1));

  // updates
  static final IBuiltInSymbol SPARQLClear = define("SPARQLClear", new UpdateOperator(1));
  static final IBuiltInSymbol SPARQLDelete = define("SPARQLDelete", new UpdateOperator(1));
  static final IBuiltInSymbol SPARQLDeleteData = define("SPARQLDeleteData", new UpdateOperator(1));
  static final IBuiltInSymbol SPARQLDeleteInsert =
      define("SPARQLDeleteInsert", new UpdateOperator(3));
  static final IBuiltInSymbol SPARQLInsert = define("SPARQLInsert", new UpdateOperator(1));
  static final IBuiltInSymbol SPARQLInsertData = define("SPARQLInsertData", new UpdateOperator(1));
  static final IBuiltInSymbol SPARQLUpdate = define("SPARQLUpdate", new UpdateText());

  static final IBuiltInSymbol SPARQLExecute = define("SPARQLExecute", new Execute());

  private GraphStore() {}

  /** Loading this class has registered the functions; make the context known to Needs. */
  static void initialize() {
    PackageResolver.registerBuiltinPackage(CONTEXT_NAME);
  }

  private static IBuiltInSymbol define(String name, SemanticFunction evaluator) {
    return define(CONTEXT, name, evaluator);
  }

  static IBuiltInSymbol define(Context context, String name, SemanticFunction evaluator) {
    IBuiltInSymbol symbol = F.contextFunction(context, name, ISymbol.NOATTRIBUTE, evaluator);
    ContextPath.registerSystemAlias(context.completeContextName() + name, symbol);
    return symbol;
  }

  private static IBuiltInSymbol data(String name, int minArgs, int maxArgs) {
    return define(name, new SemanticFunction(minArgs, maxArgs));
  }

  /** <code>RDFBlankNode()</code> is a node which is different from all others. */
  private static final class BlankNode extends SemanticFunction {
    private static final AtomicLong COUNTER = new AtomicLong();

    BlankNode() {
      super(0, 1);
    }

    @Override
    protected @AllowNIL IExpr evaluateArgs(IAST ast, EvalEngine engine) {
      return ast.isAST0()
          ? F.unaryAST1(ast.head(), F.stringx("node$" + COUNTER.incrementAndGet()))
          : F.NIL;
    }
  }

  /** <code>query[store]</code> for a symbolic query. */
  private static final class QueryOperator extends SemanticFunction {
    QueryOperator(int minArgs, int maxArgs) {
      super(minArgs, maxArgs);
    }

    @Override
    protected @AllowNIL IExpr applyTo(IAST operator, IExpr argument, EvalEngine engine) {
      return SparqlEngine.query(RdfGraphs.toModel(argument), queryText(operator), null, engine);
    }
  }

  /** <code>operator[solutions]</code> for a list of associations. */
  private static final class Modifier extends SemanticFunction {
    Modifier(int minArgs, int maxArgs) {
      super(minArgs, maxArgs);
    }

    @Override
    protected @AllowNIL IExpr applyTo(IAST operator, IExpr argument, EvalEngine engine) {
      return argument.isList() ? SparqlEngine.modify(operator, (IAST) argument, engine) : F.NIL;
    }
  }

  /**
   * The SPARQL text of a symbolic query: <code>SPARQLSelect</code>, <code>SPARQLAsk</code>,
   * <code>SPARQLConstruct</code>, or a composition of <code>SPARQLSelect</code> with operators on
   * its solutions.
   */
  static String queryText(IExpr query) {
    List<IExpr> operators = operators(query);
    if (!operators.get(0).isAST(SPARQLSelect)) {
      if (operators.size() > 1 || !query.isAST()) {
        throw SemanticException.form(query);
      }
      return SparqlWriter.askOrConstruct((IAST) query);
    }
    SelectQuery select = SelectQuery.of((IAST) operators.get(0));
    for (IExpr modifier : operators.subList(1, operators.size())) {
      if (!SelectQuery.isModifier(modifier)) {
        throw SemanticException.form(modifier);
      }
      select.apply((IAST) modifier);
    }
    return select.toString();
  }

  /** The operators of a composition in the order they are applied. */
  private static List<IExpr> operators(IExpr expr) {
    if ((expr.isAST(S.Composition) || expr.isAST(S.RightComposition)) && expr.argSize() > 0) {
      List<IExpr> operators = new java.util.ArrayList<>();
      ((IAST) expr).forEach((IExpr x) -> operators.addAll(operators(x)));
      if (expr.isAST(S.Composition)) {
        java.util.Collections.reverse(operators);
      }
      return operators;
    }
    return List.of(expr);
  }

  private static boolean isUpdate(IExpr expr) {
    IExpr head = expr.head();
    return head == SPARQLUpdate || head == SPARQLClear || head == SPARQLDelete
        || head == SPARQLDeleteData || head == SPARQLDeleteInsert || head == SPARQLInsert
        || head == SPARQLInsertData;
  }

  /**
   * The values of the options after the first argument, also of those in lists, by their names.
   *
   * @param names the names of the options which the function has
   */
  private static Map<String, IExpr> options(IAST ast, String... names) {
    Map<String, IExpr> options = new HashMap<>();
    for (int i = 2; i < ast.size(); i++) {
      for (IExpr option : ast.get(i).makeList()) {
        IExpr key = option.isRuleAST() ? option.first() : F.NIL;
        String text = key.isSymbol() ? ((ISymbol) key).getSymbolName() : key.toString();
        String name = !key.isString() && !key.isSymbol() ? null
            : Arrays.stream(names)
                .filter(x -> key.isString() ? x.equals(text) : x.equalsIgnoreCase(text)).findFirst()
                .orElse(null);
        if (name == null) {
          throw SemanticException.form(option);
        }
        // the first one counts
        options.putIfAbsent(name, option.second());
      }
    }
    return options;
  }

  /** The IRI of the option <code>"Base"</code>, or <code>null</code>. */
  private static String base(Map<String, IExpr> options) {
    IExpr base = options.getOrDefault("Base", F.NIL);
    if (base.isNIL() || base == S.Automatic || base == S.None) {
      return null;
    }
    IExpr url = base.isString() ? F.unaryAST1(S.URL, base) : base;
    return RdfTerms.toValue(url).stringValue();
  }

  /**
   * <code>SPARQLQuery(query, options)[store]</code> for a symbolic query or a text, with the
   * options <code>"Base"</code>, <code>"From"</code>, <code>"FromNamed"</code> and
   * <code>SPARQLEntailmentRegime</code>.
   */
  private static final class QueryText extends SemanticFunction {
    QueryText() {
      super(1, 5);
    }

    @Override
    protected @AllowNIL IExpr applyTo(IAST operator, IExpr argument, EvalEngine engine) {
      IExpr query = operator.arg1();
      String text = query.isString() ? query.toString() : queryText(query);
      Map<String, IExpr> options =
          options(operator, "Base", "From", "FromNamed", "SPARQLEntailmentRegime");
      Model model = selectGraphs(options, RdfGraphs.toModel(argument));
      IExpr regime = options.getOrDefault("SPARQLEntailmentRegime", F.NIL);
      if (regime.isPresent() && regime != S.None) {
        if (!regime.isString("RDF") && !regime.isString("RDFS")) {
          throw SemanticException.form(F.Rule(SPARQLEntailmentRegime, regime));
        }
        model = SparqlEngine.entailed(model, regime.isString("RDFS"), engine);
      }
      return SparqlEngine.query(model, text, base(options), engine);
    }

    /** The dataset of the options <code>"From"</code> and <code>"FromNamed"</code>. */
    private static Model selectGraphs(Map<String, IExpr> options, Model model) {
      IExpr from = options.getOrDefault("From", F.NIL);
      IExpr fromNamed = options.getOrDefault("FromNamed", F.NIL);
      boolean isFrom = from.isPresent() && from != S.Automatic;
      boolean isFromNamed = fromNamed.isPresent() && fromNamed != S.Automatic;
      if (!isFrom && !isFromNamed) {
        return model;
      }
      Model dataset = new LinkedHashModel();
      if (isFrom) {
        for (IExpr name : from.makeList()) {
          for (Statement s : model.filter(null, null, null, graphName(name))) {
            dataset.add(s.getSubject(), s.getPredicate(), s.getObject());
          }
        }
      }
      if (isFromNamed) {
        for (IExpr name : fromNamed.makeList()) {
          dataset.addAll(model.filter(null, null, null, graphName(name)));
        }
      }
      return dataset;
    }

    private static Resource graphName(IExpr name) {
      Value value = RdfTerms.toValue(name.isString() ? F.unaryAST1(S.URL, name) : name);
      if (!(value instanceof IRI)) {
        throw SemanticException.node(name);
      }
      return (IRI) value;
    }
  }

  /** <code>update[store]</code> for a symbolic update. */
  private static final class UpdateOperator extends SemanticFunction {
    UpdateOperator(int args) {
      super(args, args);
    }

    @Override
    protected @AllowNIL IExpr applyTo(IAST operator, IExpr argument, EvalEngine engine) {
      Model model = RdfGraphs.toModel(argument);
      IExpr head = operator.head();
      if (head != SPARQLInsertData && head != SPARQLDeleteData) {
        return SparqlEngine.update(model, SparqlWriter.update(operator), null, engine);
      }
      // the blank nodes in the data are those of the store, which a text can't express
      Model result = new LinkedHashModel(model);
      for (IExpr part : operator.arg1().makeList()) {
        boolean isNamed = part.isAST(SPARQLGraph, 3);
        Resource graph = null;
        if (isNamed) {
          Value name = RdfTerms.toValue(part.first());
          if (!(name instanceof Resource)) {
            throw SemanticException.node(part.first());
          }
          graph = (Resource) name;
        }
        Model data = RdfGraphs.toModel(isNamed ? part.second() : part, graph, result);
        if (head == SPARQLInsertData) {
          result.addAll(data);
        } else {
          result.removeAll(data);
        }
      }
      return RdfGraphs.fromModel(result);
    }
  }

  /** <code>SPARQLUpdate(update)[store]</code> for a symbolic update or a text. */
  private static final class UpdateText extends SemanticFunction {
    UpdateText() {
      super(1, 2);
    }

    @Override
    protected @AllowNIL IExpr applyTo(IAST operator, IExpr argument, EvalEngine engine) {
      String base = base(options(operator, "Base"));
      if (operator.arg1().isString()) {
        return SparqlEngine.update(RdfGraphs.toModel(argument), operator.arg1().toString(), base,
            engine);
      }
      IExpr store = argument;
      for (IExpr update : operators(operator.arg1())) {
        if (!isUpdate(update)) {
          throw SemanticException.form(update);
        }
        store = engine.evaluate(F.unaryAST1(update, store));
        if (!RdfGraphs.isStore(store)) {
          return F.NIL;
        }
      }
      return store;
    }
  }

  /**
   * <code>SPARQLExecute(address, query)</code> asks a SPARQL endpoint,
   * <code>SPARQLExecute(store, query)</code> a graph.
   */
  private static final class Execute extends SemanticFunction {
    Execute() {
      super(2, 2);
    }

    @Override
    protected @AllowNIL IExpr evaluateArgs(IAST ast, EvalEngine engine) {
      IExpr target = ast.arg1();
      IExpr query = ast.arg2();
      if (RdfGraphs.isStore(target)) {
        IExpr operator = query;
        if (query.isString()) {
          operator = F.unaryAST1(
              SparqlEndpoint.kind(query.toString()) == null ? SPARQLUpdate : SPARQLQuery, query);
        }
        IExpr call = F.unaryAST1(operator, target);
        IExpr result = engine.evaluate(call);
        return result.equals(call) ? F.NIL : result;
      }
      if (!target.isString() && !RdfTerms.isURL(target)) {
        return F.NIL;
      }
      String address = target.isString() ? target.toString() : target.first().toString();
      try {
        List<IExpr> operators = operators(query);
        if (isUpdate(operators.get(0))) {
          StringBuilder text = new StringBuilder();
          for (IExpr update : operators) {
            text.append(updateText(update)).append(" ;\n");
          }
          return SparqlEndpoint.update(address, text.toString(), engine);
        }
        if (query.isString() && SparqlEndpoint.kind(query.toString()) == null) {
          // a text which is no update either isn't sent
          SparqlEngine.checkSyntax(query.toString());
          return SparqlEndpoint.update(address, query.toString(), engine);
        }
        return SparqlEndpoint.query(address, text(query), engine);
      } catch (IOException ex) {
        // The query cannot be evaluated: `1`
        Errors.printMessage(SPARQLExecute, "sparqlerr",
            F.list(F.stringx(String.valueOf(ex.getMessage()))), engine);
        return S.$Failed;
      }
    }

    private static String updateText(IExpr update) {
      if (!isUpdate(update) || (update.isAST(SPARQLUpdate) && update.argSize() != 1)) {
        // the options are for a graph in memory
        throw SemanticException.form(update);
      }
      if (update.isAST(SPARQLUpdate) && update.first().isString()) {
        return update.first().toString();
      }
      if (update.isAST(SPARQLUpdate)) {
        StringBuilder text = new StringBuilder();
        for (IExpr each : operators(update.first())) {
          text.append(text.length() == 0 ? "" : " ;\n").append(updateText(each));
        }
        return text.toString();
      }
      return SparqlWriter.update((IAST) update);
    }
  }

  /** The text of a query, also of <code>SPARQLQuery(query)</code> without options. */
  static String text(IExpr query) {
    if (query.isString()) {
      return query.toString();
    }
    if (query.isAST(SPARQLQuery)) {
      if (!query.isAST1()) {
        // the options select what a graph in memory answers with
        throw SemanticException.form(query);
      }
      return text(query.first());
    }
    return queryText(query);
  }
}
