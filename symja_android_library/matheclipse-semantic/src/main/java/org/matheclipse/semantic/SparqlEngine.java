package org.matheclipse.semantic;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.eclipse.rdf4j.common.exception.RDF4JException;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.RDF4J;
import org.eclipse.rdf4j.query.Binding;
import org.eclipse.rdf4j.query.BindingSet;
import org.eclipse.rdf4j.query.BooleanQuery;
import org.eclipse.rdf4j.query.GraphQuery;
import org.eclipse.rdf4j.query.GraphQueryResult;
import org.eclipse.rdf4j.query.MalformedQueryException;
import org.eclipse.rdf4j.query.Operation;
import org.eclipse.rdf4j.query.Query;
import org.eclipse.rdf4j.query.QueryInterruptedException;
import org.eclipse.rdf4j.query.QueryLanguage;
import org.eclipse.rdf4j.query.TupleQuery;
import org.eclipse.rdf4j.query.TupleQueryResult;
import org.eclipse.rdf4j.query.Update;
import org.eclipse.rdf4j.query.algebra.Load;
import org.eclipse.rdf4j.query.impl.SimpleDataset;
import org.eclipse.rdf4j.query.parser.ParsedQuery;
import org.eclipse.rdf4j.query.parser.QueryParserUtil;
import org.eclipse.rdf4j.repository.RepositoryResult;
import org.eclipse.rdf4j.repository.sail.SailRepository;
import org.eclipse.rdf4j.repository.sail.SailRepositoryConnection;
import org.eclipse.rdf4j.repository.sparql.federation.SPARQLServiceResolver;
import org.eclipse.rdf4j.sail.NotifyingSail;
import org.eclipse.rdf4j.sail.inferencer.fc.SchemaCachingRDFSInferencer;
import org.eclipse.rdf4j.sail.memory.MemoryStore;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.TimeoutException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.io.FileSandbox;

/** Evaluates SPARQL text on a graph in memory. */
final class SparqlEngine {

  /**
   * What the IRI starts with that stands for a blank node where SPARQL has no form for it: in the
   * data of <code>VALUES</code>.
   */
  private static final String BLANK_NODE_IRI = "urn:symja:blank-node:";

  private SparqlEngine() {}

  // ------------------------------------------------------------------------------- queries

  /**
   * The answer to a query: a list of associations, <code>True</code> or <code>False</code>, or an
   * <code>RDFStore</code>.
   *
   * @param base the IRI relative IRIs in the text are resolved with, or <code>null</code>
   */
  static IExpr query(Model model, String sparql, String base, EvalEngine engine) {
    return onStore(model, store(), engine, connection -> {
      Query query =
          prepared(sparql, () -> connection.prepareQuery(QueryLanguage.SPARQL, sparql, base));
      // a FROM in the text is only known to the parsed query
      ParsedQuery parsed = prepared(sparql,
          () -> QueryParserUtil.parseQuery(QueryLanguage.SPARQL, sparql, base));
      if (parsed.getDataset() == null) {
        query.setDataset(dataset(model));
      }
      limitTime(query, engine);
      if (query instanceof BooleanQuery) {
        return F.booleSymbol(((BooleanQuery) query).evaluate());
      }
      if (query instanceof GraphQuery) {
        // a graph holds each statement once
        Model graph = new LinkedHashModel();
        try (GraphQueryResult result = ((GraphQuery) query).evaluate()) {
          while (result.hasNext()) {
            graph.add(result.next());
            engine.checkTimeLimit();
          }
        }
        return RdfGraphs.fromModel(RdfGraphs.withReadableIds(graph));
      }
      try (TupleQueryResult result = ((TupleQuery) query).evaluate()) {
        return solutions(result, engine);
      }
    });
  }

  /** Check a query or an update. */
  static void checkSyntax(String sparql) {
    prepared(sparql, () -> SparqlEndpoint.kind(sparql) == null
        ? QueryParserUtil.parseUpdate(QueryLanguage.SPARQL, sparql, null)
        : QueryParserUtil.parseQuery(QueryLanguage.SPARQL, sparql, null));
  }

  /** The solutions as associations from the names of the variables to their values. */
  static IAST solutions(TupleQueryResult result, EvalEngine engine) {
    IASTAppendable solutions = F.ListAlloc();
    List<String> names = result.getBindingNames();
    while (result.hasNext()) {
      BindingSet row = result.next();
      IASTAppendable rules = F.ListAlloc(names.size());
      for (String name : names) {
        Binding binding = row.getBinding(name);
        if (binding != null) {
          rules.append(F.Rule(F.stringx(name), fromConstant(binding.getValue())));
        }
      }
      solutions.append(F.assoc(rules));
      engine.checkTimeLimit();
    }
    return solutions;
  }

  /** A value which can be written in a query: a blank node becomes an IRI. */
  static IExpr toConstant(IExpr value) {
    return RdfTerms.isNamed(value, GraphStore.RDFBlankNode)
        ? RdfTerms.url(BLANK_NODE_IRI + java.net.URLEncoder.encode(value.first().toString(),
            java.nio.charset.StandardCharsets.UTF_8))
        : value;
  }

  private static IExpr fromConstant(Value value) {
    if (value instanceof IRI && value.stringValue().startsWith(BLANK_NODE_IRI)) {
      return F.unaryAST1(GraphStore.RDFBlankNode,
          F.stringx(java.net.URLDecoder.decode(
              value.stringValue().substring(BLANK_NODE_IRI.length()),
              java.nio.charset.StandardCharsets.UTF_8)));
    }
    return RdfTerms.fromValue(value);
  }

  /** Apply an operator such as <code>SPARQLOrderBy</code> to a list of solutions. */
  static IExpr modify(IAST modifier, IAST solutions, EvalEngine engine) {
    return query(new LinkedHashModel(),
        SelectQuery.ofSolutions(solutions).apply(modifier).toString(), null, engine);
  }

  // ------------------------------------------------------------------------------- updates

  /** The store after an update. */
  static IExpr update(Model model, String sparql, String base, EvalEngine engine) {
    return onStore(model, store(), engine, connection -> {
      if (!FileSandbox.isHostVisible(engine)) {
        // LOAD reads files and addresses
        boolean loads = prepared(sparql,
            () -> QueryParserUtil.parseUpdate(QueryLanguage.SPARQL, sparql, base)).getUpdateExprs()
                .stream().anyMatch(Load.class::isInstance);
        if (loads) {
          throw new SemanticException("sparqlerr", "LOAD can't be used in this session");
        }
      }
      Update update = prepared(sparql,
          () -> connection.prepareUpdate(QueryLanguage.SPARQL, sparql, base));
      if (update.getDataset() == null) {
        update.setDataset(new CurrentGraphs(connection));
      }
      limitTime(update, engine);
      update.execute();
      return RdfGraphs.fromModel(RdfGraphs.withReadableIds(statements(connection, false)));
    });
  }

  // ------------------------------------------------------------------------------- entailment

  /**
   * The graphs, each with the statements which follow from it by the rules of RDFS or of RDF only.
   */
  static Model entailed(Model model, boolean rdfs, EvalEngine engine) {
    Model result = new LinkedHashModel(model);
    if (!rdfs) {
      for (Statement s : model) {
        result.add(s.getPredicate(), RDF.TYPE, RDF.PROPERTY, s.getContext());
      }
      return result;
    }
    Set<Resource> names = new LinkedHashSet<>(model.contexts());
    // it may be empty
    names.add(null);
    for (Resource name : names) {
      // the rules work on the default graph
      Model graph = new LinkedHashModel();
      model.filter(null, null, null, name)
          .forEach(s -> graph.add(s.getSubject(), s.getPredicate(), s.getObject()));
      onStore(graph, new SchemaCachingRDFSInferencer(store()), engine, connection -> {
        for (Statement s : statements(connection, true)) {
          result.add(s.getSubject(), s.getPredicate(), s.getObject(), name);
        }
        return F.NIL;
      });
    }
    return result;
  }

  // ------------------------------------------------------------------------------- the store

  private static MemoryStore store() {
    MemoryStore store = new MemoryStore();
    store.setEvaluationStrategyFactory(new LateErrorStrategyFactory());
    return store;
  }

  private static List<Statement> statements(SailRepositoryConnection connection,
      boolean inferred) {
    List<Statement> statements = new ArrayList<>();
    try (RepositoryResult<Statement> result =
        connection.getStatements(null, null, null, inferred)) {
      result.forEach(statements::add);
    }
    return statements;
  }

  private static IExpr onStore(Model model, NotifyingSail sail, EvalEngine engine,
      Function<SailRepositoryConnection, IExpr> work) {
    RdfGraphs.loadLibrary();
    SPARQLServiceResolver remote = new SPARQLServiceResolver();
    SailRepository repository = new SailRepository(sail);
    repository.setFederatedServiceResolver(address -> {
      if (!FileSandbox.isHostVisible(engine)) {
        throw new SemanticException("sparqlerr", "SERVICE can't be used in this session");
      }
      return remote.getService(address);
    });
    try (SailRepositoryConnection connection = repository.getConnection()) {
      connection.begin();
      connection.add(model);
      connection.commit();
      return work.apply(connection);
    } catch (QueryInterruptedException ex) {
      throw TimeoutException.TIMED_OUT;
    } finally {
      repository.shutDown();
      remote.shutDown();
    }
  }

  private interface Preparation<T> {
    T get() throws RDF4JException;
  }

  private static <T> T prepared(String sparql, Preparation<T> preparation) {
    RdfGraphs.loadLibrary();
    try {
      return preparation.get();
    } catch (MalformedQueryException ex) {
      // The SPARQL text cannot be parsed: `1`
      throw new SemanticException("sparqlsyn", String.valueOf(ex.getMessage()));
    } catch (Error ex) {
      // the parser reports an invalid escape sequence with an instance of this class itself
      if (ex.getClass() != Error.class) {
        throw ex;
      }
      throw new SemanticException("sparqlsyn", String.valueOf(ex.getMessage()));
    }
  }

  /**
   * The default graph alone answers a pattern outside of <code>GRAPH</code>; without a dataset the
   * library takes the union of all graphs.
   */
  private static SimpleDataset dataset(Model model) {
    SimpleDataset dataset = new SimpleDataset();
    dataset.addDefaultGraph(RDF4J.NIL);
    for (Resource name : model.contexts()) {
      if (name instanceof IRI) {
        dataset.addNamedGraph((IRI) name);
      }
    }
    return dataset;
  }

  /**
   * The graphs of a store while an update changes it: a later operation sees the graphs which an
   * earlier one has created.
   */
  private static final class CurrentGraphs extends SimpleDataset {

    private final SailRepositoryConnection connection;

    CurrentGraphs(SailRepositoryConnection connection) {
      this.connection = connection;
      addDefaultGraph(RDF4J.NIL);
      // DELETE DATA takes RDF4J.NIL for the name of a graph, null is the default graph everywhere
      addDefaultRemoveGraph(null);
    }

    @Override
    public Set<IRI> getNamedGraphs() {
      Set<IRI> names = new LinkedHashSet<>();
      try (RepositoryResult<Resource> contexts = connection.getContextIDs()) {
        for (Resource name : contexts) {
          if (name instanceof IRI) {
            names.add((IRI) name);
          }
        }
      }
      return names;
    }
  }

  /** Stop the evaluation inside of the library when the time of the engine is over. */
  private static void limitTime(Operation operation, EvalEngine engine) {
    double seconds = engine.getRemainingSeconds();
    if (seconds >= 0) {
      operation.setMaxExecutionTime((int) Math.min(Integer.MAX_VALUE, Math.ceil(seconds) + 1));
    }
  }
}
