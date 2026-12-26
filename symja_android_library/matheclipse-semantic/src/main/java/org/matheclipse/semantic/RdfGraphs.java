package org.matheclipse.semantic;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import org.eclipse.rdf4j.common.exception.RDF4JException;
import org.eclipse.rdf4j.model.BNode;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.eclipse.rdf4j.rio.RDFHandlerException;
import org.eclipse.rdf4j.rio.RDFParser;
import org.eclipse.rdf4j.rio.RDFParserRegistry;
import org.eclipse.rdf4j.rio.RDFWriter;
import org.eclipse.rdf4j.rio.Rio;
import org.eclipse.rdf4j.rio.helpers.BasicParserSettings;
import org.eclipse.rdf4j.rio.helpers.BasicWriterSettings;
import org.eclipse.rdf4j.rio.helpers.JSONLDSettings;
import org.eclipse.rdf4j.rio.helpers.StatementCollector;
import org.eclipse.rdf4j.rio.helpers.XMLParserSettings;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * RDF graphs as expressions
 * <code>RDFStore({triple, ...}, &lt;|name -&gt; {triple, ...}|&gt;)</code>,
 * as models of the RDF library, and as text.
 */
final class RdfGraphs {

  /** How deep blank nodes are written inside of each other. */
  private static final int MAX_NESTING = 100;

  /** The ids which the library makes up, a parser and the value factory of a store. */
  private static final Pattern GENERATED_ID =
      Pattern.compile("genid.*|\\d+[0-9a-f]{32}\\d*|[0-9a-f]{16}");

  /**
   * The library. Its first use starts the logging, and an interrupt at this moment would leave the
   * library unusable until the end of the process.
   */
  private static final Lazy<RDFParserRegistry> LIBRARY = new Lazy<>(RDFParserRegistry::getInstance);

  private RdfGraphs() {}

  /** Call this before the library is used. */
  static void loadLibrary() {
    LIBRARY.get();
  }

  static boolean isStore(IExpr expr) {
    return (expr.isAST(GraphStore.RDFStore, 2) || expr.isAST(GraphStore.RDFStore, 3))
        && expr.first().isList();
  }

  /** The statements of a store; those of the default graph have no context. */
  static Model toModel(IExpr store) {
    if (!isStore(store)) {
      throw new SemanticException("rdfstore", store);
    }
    Model model = new LinkedHashModel();
    new Triples(model, store).addAll(store.first(), null);
    if (store.isAST2()) {
      IAST graphs = RdfTerms.rules(store.second());
      if (graphs.isNIL()) {
        throw new SemanticException("rdfstore", store);
      }
      for (IExpr rule : graphs) {
        Value name = RdfTerms.toValue(rule.first());
        if (!(name instanceof Resource) || !rule.second().isList()) {
          throw new SemanticException("rdfstore", store);
        }
        new Triples(model, store).addAll(rule.second(), (Resource) name);
      }
    }
    return model;
  }

  /**
   * The statements of a list of triples, for the graph <code>context</code>.
   *
   * @param existing the graph they are for, whose blank nodes are different from new ones
   */
  static Model toModel(IExpr triples, Resource context, Model existing) {
    Model model = new LinkedHashModel();
    Triples reader = new Triples(model, triples);
    reader.reserved = existing;
    reader.addAll(triples.makeList(), context);
    return model;
  }

  static IAST fromModel(Collection<Statement> statements) {
    Map<Resource, IASTAppendable> graphs = new LinkedHashMap<>();
    IASTAppendable defaultGraph = F.ListAlloc();
    graphs.put(null, defaultGraph);
    // the nodes occur again and again, and equal ones may be the same object
    Map<Value, IExpr> nodes = new HashMap<>();
    for (Statement statement : statements) {
      graphs.computeIfAbsent(statement.getContext(), c -> F.ListAlloc())
          .append(F.ternaryAST3(GraphStore.RDFTriple,
              nodes.computeIfAbsent(statement.getSubject(), RdfTerms::fromValue),
              nodes.computeIfAbsent(statement.getPredicate(), RdfTerms::fromValue),
              nodes.computeIfAbsent(statement.getObject(), RdfTerms::fromValue)));
    }
    graphs.remove(null);
    if (graphs.isEmpty()) {
      return F.unaryAST1(GraphStore.RDFStore, defaultGraph);
    }
    IASTAppendable named = F.ListAlloc(graphs.size());
    graphs.forEach((name, triples) -> named.append(F.Rule(RdfTerms.fromValue(name), triples)));
    return F.binaryAST2(GraphStore.RDFStore, defaultGraph, F.assoc(named));
  }

  /** Adds triples to a model, with a chain of blank nodes for each <code>RDFCollection</code>. */
  private static final class Triples {
    private final Model model;

    private final IExpr source;

    /** Another graph whose blank nodes must not get mixed up with new ones. */
    private Collection<Statement> reserved = List.of();

    private Set<String> usedIds;

    private int counter = 0;

    Triples(Model model, IExpr source) {
      this.model = model;
      this.source = source;
    }

    void addAll(IExpr triples, Resource context) {
      for (IExpr triple : (IAST) triples) {
        if (!triple.isAST(GraphStore.RDFTriple, 4)) {
          throw SemanticException.node(triple);
        }
        IAST ast = (IAST) triple;
        Value subject = node(ast.arg1(), context);
        Value predicate = RdfTerms.toValue(ast.arg2());
        if (!(subject instanceof Resource)) {
          throw SemanticException.node(ast.arg1());
        }
        if (!(predicate instanceof IRI)) {
          throw SemanticException.node(ast.arg2());
        }
        add((Resource) subject, (IRI) predicate, node(ast.arg3(), context), context);
      }
    }

    private void add(Resource subject, IRI predicate, Value object, Resource context) {
      if (context == null) {
        model.add(subject, predicate, object);
      } else {
        model.add(subject, predicate, object, context);
      }
    }

    private Value node(IExpr expr, Resource context) {
      if (!expr.isAST(GraphStore.RDFCollection, 2) || !expr.first().isList()) {
        return RdfTerms.toValue(expr);
      }
      IAST elements = (IAST) expr.first();
      Resource rest = RDF.NIL;
      for (int i = elements.argSize(); i > 0; i--) {
        BNode cell = newNode();
        add(cell, RDF.FIRST, node(elements.get(i), context), context);
        add(cell, RDF.REST, rest, context);
        rest = cell;
      }
      return rest;
    }

    /** A blank node whose id occurs nowhere in the input. */
    private BNode newNode() {
      if (usedIds == null) {
        usedIds = blankNodeIds(reserved);
        source.isFree(x -> {
          if (RdfTerms.isNamed(x, GraphStore.RDFBlankNode)) {
            usedIds.add(x.first().toString());
          }
          return false;
        }, true);
        model.forEach(s -> {
          if (s.getSubject() instanceof BNode) {
            usedIds.add(((BNode) s.getSubject()).getID());
          }
        });
      }
      String id;
      do {
        id = "list" + ++counter;
      } while (!usedIds.add(id));
      return RdfTerms.VALUES.createBNode(id);
    }
  }

  /**
   * Read the text of a graph. Nothing else is read for it: no DTD, no external entity and no
   * context of a JSON-LD document.
   */
  static Collection<Statement> parse(String text, RDFFormat format) throws IOException {
    loadLibrary();
    RDFParser parser = Rio.createParser(format);
    parser.getParserConfig().set(BasicParserSettings.PRESERVE_BNODE_IDS, true);
    parser.getParserConfig().set(XMLParserSettings.LOAD_EXTERNAL_DTD, false);
    parser.getParserConfig().set(XMLParserSettings.EXTERNAL_GENERAL_ENTITIES, false);
    parser.getParserConfig().set(XMLParserSettings.EXTERNAL_PARAMETER_ENTITIES, false);
    // an OWL file often abbreviates its namespaces by entities of its own
    parser.getParserConfig().set(XMLParserSettings.DISALLOW_DOCTYPE_DECL, false);
    parser.getParserConfig().set(JSONLDSettings.SECURE_MODE, true);
    parser.getParserConfig().set(JSONLDSettings.WHITELIST, Set.of());
    List<Statement> statements = new ArrayList<>();
    // In ( . ) the parser of the library takes the point for a number without digits, again and
    // again. An item of a list makes two statements, so a text can't have more of them than this.
    boolean isTurtle = format.equals(RDFFormat.TURTLE) || format.equals(RDFFormat.TRIG);
    long limit = isTurtle ? 2L * text.length() : Long.MAX_VALUE;
    EvalEngine engine = EvalEngine.get();
    parser.setRDFHandler(new StatementCollector(statements) {
      @Override
      public void handleStatement(Statement statement) {
        engine.checkTimeLimit();
        if (statements.size() >= limit) {
          throw new RDFHandlerException("a list with an item which is no value");
        }
        super.handleStatement(statement);
      }
    });
    try {
      // without an address the relative IRIs of a text have no meaning, and are an error
      parser.parse(new StringReader(text), "");
    } catch (RDF4JException ex) {
      throw new IOException(ex.getMessage(), ex);
    }
    // a graph holds each statement once
    return new LinkedHashModel(withReadableIds(statements));
  }

  /** The statements with new names for the blank nodes which are in <code>other</code>, too. */
  static Collection<Statement> disjoint(Collection<Statement> statements,
      Collection<Statement> other) {
    Set<String> used = blankNodeIds(other);
    Set<String> own = blankNodeIds(statements);
    Map<String, BNode> renamed = new HashMap<>();
    for (String id : own) {
      if (used.contains(id)) {
        int counter = 1;
        while (used.contains(id + "_" + counter) || own.contains(id + "_" + counter)) {
          counter++;
        }
        used.add(id + "_" + counter);
        renamed.put(id, RdfTerms.VALUES.createBNode(id + "_" + counter));
      }
    }
    return renamed.isEmpty() ? statements
        : rename(statements, node -> renamed.getOrDefault(node.getID(), node));
  }

  private static Set<String> blankNodeIds(Collection<Statement> statements) {
    Set<String> ids = new HashSet<>();
    for (Statement s : statements) {
      for (Value node : new Value[] {s.getSubject(), s.getObject(), s.getContext()}) {
        if (node instanceof BNode) {
          ids.add(((BNode) node).getID());
        }
      }
    }
    return ids;
  }

  private static List<Statement> rename(Collection<Statement> statements,
      UnaryOperator<BNode> names) {
    UnaryOperator<Value> rename =
        node -> node instanceof BNode ? names.apply((BNode) node) : node;
    List<Statement> result = new ArrayList<>(statements.size());
    for (Statement s : statements) {
      result.add(RdfTerms.VALUES.createStatement((Resource) rename.apply(s.getSubject()),
          s.getPredicate(), rename.apply(s.getObject()), (Resource) rename.apply(s.getContext())));
    }
    return result;
  }

  private static boolean isGenerated(BNode node) {
    return GENERATED_ID.matcher(node.getID()).matches();
  }

  /** Give the nodes without a label in the text the ids <code>b1, b2, ...</code>. */
  static List<Statement> withReadableIds(Collection<Statement> statements) {
    Set<String> labels = blankNodeIds(statements);
    Map<String, BNode> renamed = new HashMap<>();
    int[] counter = {0};
    return rename(statements,
        node -> !isGenerated(node) ? node : renamed.computeIfAbsent(node.getID(), id -> {
          String name;
          do {
            name = "b" + ++counter[0];
          } while (labels.contains(name));
          return RdfTerms.VALUES.createBNode(name);
        }));
  }

  /**
   * Can the blank nodes be written inside of each other? A node of two graphs needs a name, and so
   * does one which leads back to itself; the writers of the library don't notice either. They write
   * the nodes recursively, so a long list gets names as well.
   */
  private static boolean isNested(Model model) {
    Map<BNode, Resource> graphs = new HashMap<>();
    Map<BNode, List<BNode>> objects = new HashMap<>();
    Map<BNode, Integer> references = new HashMap<>();
    for (Statement s : model) {
      if (s.getContext() instanceof BNode) {
        return false;
      }
      for (Value node : new Value[] {s.getSubject(), s.getObject()}) {
        if (node instanceof BNode) {
          if (graphs.containsKey(node) && !Objects.equals(graphs.get(node), s.getContext())) {
            return false;
          }
          graphs.put((BNode) node, s.getContext());
          references.putIfAbsent((BNode) node, 0);
        }
      }
      if (s.getSubject() instanceof BNode && s.getObject() instanceof BNode) {
        objects.computeIfAbsent((BNode) s.getSubject(), n -> new ArrayList<>())
            .add((BNode) s.getObject());
        references.merge((BNode) s.getObject(), 1, Integer::sum);
      }
    }
    // take away the nodes nothing refers to, one after the other: only a cycle is left
    Deque<BNode> open = new ArrayDeque<>();
    references.forEach((node, count) -> {
      if (count == 0) {
        open.push(node);
      }
    });
    Map<BNode, Integer> depths = new HashMap<>();
    int removed = 0;
    while (!open.isEmpty()) {
      removed++;
      BNode node = open.pop();
      int depth = depths.getOrDefault(node, 1) + 1;
      for (BNode object : objects.getOrDefault(node, List.of())) {
        if (depth > MAX_NESTING) {
          return false;
        }
        depths.merge(object, depth, Math::max);
        if (references.merge(object, -1, Integer::sum) == 0) {
          open.push(object);
        }
      }
    }
    return removed == references.size();
  }

  /**
   * The statements with blank nodes whose names are labels in every format. The writers of the
   * library replace other characters by their codes, which can make two nodes the same.
   */
  private static Model withLabels(Model model, String illegal) {
    Set<String> used = blankNodeIds(model);
    Map<String, BNode> renamed = new HashMap<>();
    for (String id : List.copyOf(used)) {
      String label = id.replaceAll(illegal, "");
      if (label.isEmpty() || !Character.isLetter(label.charAt(0))) {
        label = "b" + label;
      }
      if (!label.equals(id)) {
        String unique = label;
        for (int counter = 1; !used.add(unique); counter++) {
          unique = label + "x" + counter;
        }
        renamed.put(id, RdfTerms.VALUES.createBNode(unique));
      }
    }
    return renamed.isEmpty() ? model
        : new LinkedHashModel(rename(model, node -> renamed.getOrDefault(node.getID(), node)));
  }

  /** Some characters can't be written in XML in any way. */
  private static void checkXml(Model graph) {
    for (Value object : graph.objects()) {
      if (object instanceof Literal && !OpenMathXml.isText(((Literal) object).getLabel())) {
        throw SemanticException.node(RdfTerms.fromValue(object));
      }
    }
  }

  /** The text of a graph, with the given prefixes for its IRIs. */
  static String write(Model graph, RDFFormat format, Map<String, String> prefixes) {
    loadLibrary();
    if (format.equals(RDFFormat.RDFXML)) {
      checkXml(graph);
    }
    boolean isLineBased = format.equals(RDFFormat.NTRIPLES) || format.equals(RDFFormat.NQUADS);
    Model model = withLabels(graph, isLineBased ? "[^A-Za-z0-9]" : "[^A-Za-z0-9_]");
    StringWriter out = new StringWriter();
    RDFWriter writer = Rio.createWriter(format, out);
    // [ ... ] and ( ... ) for the nodes without a name, where a format has them
    writer.getWriterConfig().set(BasicWriterSettings.INLINE_BLANK_NODES, isNested(model));
    writer.startRDF();
    prefixes.forEach(writer::handleNamespace);
    for (Statement statement : model) {
      writer.handleStatement(statement);
    }
    writer.endRDF();
    return out.toString();
  }
}
