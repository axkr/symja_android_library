package org.matheclipse.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;

/** Queries and updates of a graph. */
public class SparqlTest extends AbstractSemanticTest {

  @BeforeEach
  public void graph() {
    evaluator.eval("ex(x_) := URL(\"http://ex.org/\"<>x); v(x_) := SPARQLVariable(x);");
    evaluator.eval("g = ImportString(\"@prefix ex: <http://ex.org/> . "
        + "ex:oak ex:height 30 ; ex:in ex:park . ex:elm ex:height 25 ; ex:in ex:park . "
        + "ex:yew ex:height 25 ; ex:in ex:yard ; ex:name \\\"Eibe\\\"@de . "
        + "ex:park ex:in ex:town . ex:yard ex:in ex:town . ex:town ex:in ex:county .\", "
        + "\"Turtle\");");
    evaluator.eval("height = RDFTriple(v(\"t\"), ex(\"height\"), v(\"h\"));");
  }

  @Test
  public void testSelect() {
    check("g // SPARQLSelect(height->\"h\", \"OrderBy\"->\"h\")", //
        "{<|h->25|>,<|h->25|>,<|h->30|>}");
    check("g // SPARQLSelect(height->\"h\", \"Distinct\"->True, \"OrderBy\"->v(\"h\")->"
        + "\"Descending\")", //
        "{<|h->30|>,<|h->25|>}");
    check("g // SPARQLSelect(height, \"OrderBy\"->{v(\"h\")->\"Descending\",\"t\"}, \"Limit\"->1, "
        + "\"Offset\"->1)", //
        "{<|t->URL(http://ex.org/elm),h->25|>}");
  }

  @Test
  public void testPatterns() {
    check("g // SPARQLSelect(height /; v(\"h\")>25 -> {\"d\"->2*v(\"h\")})", "{<|d->60|>}");
    check("g // SPARQLSelect({RDFTriple(v(\"t\"), ex(\"in\"), ex(\"yard\")), "
        + "SPARQLOptional(RDFTriple(v(\"t\"), ex(\"name\"), v(\"n\"))), "
        + "SPARQLOptional(RDFTriple(v(\"t\"), ex(\"age\"), v(\"a\")))} -> {\"n\",\"a\"})", //
        "{<|n->RDFString(Eibe,de)|>}");
    check("g // SPARQLSelect({height, Except(RDFTriple(v(\"t\"), ex(\"in\"), ex(\"park\")))}"
        + "->\"t\")", //
        "{<|t->URL(http://ex.org/yew)|>}");
    check("Length(g // SPARQLSelect(RDFTriple(v(\"x\"), ex(\"in\"), ex(\"town\")) | "
        + "RDFTriple(v(\"x\"), ex(\"height\"), 30)))", "3");
    check("g // SPARQLSelect({height, SPARQLValues(\"h\", {30}), \"k\"->v(\"h\")+1} -> \"k\")", //
        "{<|k->31|>}");
  }

  @Test
  public void testPropertyPaths() {
    evaluator.eval("follow(p__) := g // "
        + "SPARQLSelect(SPARQLPropertyPath(ex(\"yew\"), {p}, v(\"x\"))) // "
        + "Map(StringReplace(First(#(\"x\")), \"http://ex.org/\"->\"\")&, #)&");
    check("follow(ex(\"in\")..)", "{yard,town,county}");
    check("follow(ex(\"in\")...)", "{yew,yard,town,county}");
    check("follow(Repeated(ex(\"in\"), {0,1}))", "{yew,yard}");
    check("follow(ex(\"in\"), ex(\"in\"))", "{town}");
    check("follow(ex(\"in\"), ex(\"in\"), SPARQLInverseProperty(ex(\"in\")))", "{park,yard}");
    check("follow(Except(ex(\"height\")|ex(\"name\")))", "{yard}");
  }

  @Test
  public void testAggregate() {
    String count = "SPARQLAggregate({\"h\", \"n\"->SPARQLEvaluation(\"count\")[]}, \"h\")";
    check("q = SPARQLSelect(height) /* " + count + " /* SPARQLOrderBy(v(\"n\")->\"Descending\"); "
        + "q[g]", //
        "{<|h->25,n->2|>,<|h->30,n->1|>}");
    // the steps one after the other
    check("g // SPARQLSelect(height) // " + count + " // "
        + "SPARQLOrderBy(v(\"n\")->\"Descending\")", //
        "{<|h->25,n->2|>,<|h->30,n->1|>}");
    check("SPARQLQuery(q)[g] === q[g]", "True");
    assertEquals(
        "SELECT ?h (COUNT(*) AS ?n) WHERE { ?t <http://ex.org/height> ?h . } GROUP BY ?h "
            + "ORDER BY DESC(?n)", //
        text("ExportString(SPARQLQuery(q), \"SPARQLQuery\")"));
  }

  @Test
  public void testAskAndConstruct() {
    check("g // SPARQLAsk(RDFTriple(ex(\"oak\"), ex(\"in\"), v(\"x\")))", "True");
    check("g // SPARQLAsk(RDFTriple(ex(\"town\"), ex(\"height\"), v(\"x\")))", "False");
    check("g // SPARQLConstruct(RDFTriple(v(\"x\"), ex(\"in\"), ex(\"town\")) -> "
        + "RDFTriple(ex(\"town\"), ex(\"has\"), v(\"x\"))) // First // Length", "2");
  }

  @Test
  public void testText() {
    check("g // SPARQLQuery(\"PREFIX ex: <http://ex.org/> SELECT (MAX(?h) AS ?m) "
        + "WHERE { ?t ex:height ?h }\")", //
        "{<|m->30|>}");
    check("g // SPARQLQuery(\"SELECT ?x WHERE { <oak> <in> ?x }\", "
        + "\"Base\"->\"http://ex.org/\")", //
        "{<|x->URL(http://ex.org/park)|>}");
    check("Head(SPARQLQuery(\"SELECT WHERE\")[g])", "SPARQLQuery(SELECT WHERE)");
    check("Head(SPARQLSelect(RDFTriple(a, b, c))[g])", "SPARQLSelect(RDFTriple(a,b,c))");
  }

  @Test
  public void testQuotesStayInTheString() {
    check("g // SPARQLAsk(RDFTriple(v(\"x\"), ex(\"name\"), "
        + "\"a\\\" . ?s ?p ?o . ?x ?q \\\"b\"))", //
        "False");
    check("Head(SPARQLAsk(RDFTriple(v(\"x} #\"), v(\"p\"), 1))[g])", //
        "SPARQLAsk(RDFTriple(SPARQLVariable(x} #),SPARQLVariable(p),1))");
  }

  @Test
  public void testEntailment() {
    evaluator.eval("type = URL(\"http://www.w3.org/1999/02/22-rdf-syntax-ns#type\"); "
        + "sub = URL(\"http://www.w3.org/2000/01/rdf-schema#subClassOf\"); "
        + "k = RDFStore({RDFTriple(ex(\"oak\"), type, ex(\"Tree\")), "
        + "RDFTriple(ex(\"Tree\"), sub, ex(\"Plant\"))}); "
        + "plant = SPARQLAsk(RDFTriple(ex(\"oak\"), type, ex(\"Plant\")));");
    check("plant[k]", "False");
    check("SPARQLQuery(plant, SPARQLEntailmentRegime->\"RDFS\")[k]", "True");
  }

  @Test
  public void testUpdates() {
    evaluator.eval("t(o_) := RDFTriple(ex(\"s\"), ex(\"p\"), o); s0 = RDFStore({t(1), t(2)});");
    check("s0 // SPARQLInsertData({t(2), t(3)}) // First // Length", "3");
    check("s0 // SPARQLDeleteData(t(1))", //
        "RDFStore({RDFTriple(URL(http://ex.org/s),URL(http://ex.org/p),2)})");
    check("(s0 // SPARQLDeleteInsert(t(v(\"o\")), t(v(\"o\")+10), t(v(\"o\"))))[[1,All,3]]"
        + " // Head", "Part");
    check("s0 // SPARQLDelete(t(v(\"o\")) /; v(\"o\")>1 -> t(v(\"o\")))", //
        "RDFStore({RDFTriple(URL(http://ex.org/s),URL(http://ex.org/p),1)})");
    check("(s0 // SPARQLInsertData(SPARQLGraph(ex(\"g\"), t(5))) // SPARQLClear(\"Default\"))", //
        "RDFStore({},<|URL(http://ex.org/g)->"
            + "{RDFTriple(URL(http://ex.org/s),URL(http://ex.org/p),5)}|>)");
    check("(s0 // SPARQLUpdate(\"DELETE { ?s ?p 1 } INSERT { ?s ?p 9 } WHERE { ?s ?p 1 }\"))"
        + "[[1,All,3]] // Sort", "{2,9}");
  }

  @Test
  public void testNamedGraphs() {
    evaluator.eval("t(o_) := RDFTriple(ex(\"s\"), ex(\"p\"), o); x = t(v(\"o\")); "
        + "n = RDFStore({t(1)}, <|ex(\"g\")->{t(2)}|>);");
    check("n // SPARQLSelect(x)", "{<|o->1|>}");
    check("n // SPARQLSelect(SPARQLGraph(ex(\"g\"), x))", "{<|o->2|>}");
    check("n // SPARQLQuery(SPARQLSelect(x), \"From\"->ex(\"g\"))", "{<|o->2|>}");
  }

  /** The default graph and the named graphs are separate, also for a triple which is in both. */
  @Test
  public void testUpdatesOfSeparateGraphs() {
    evaluator.eval("t(o_) := RDFTriple(ex(\"s\"), ex(\"p\"), o); "
        + "n = RDFStore({t(1)}, <|ex(\"g\")->{t(1)}|>);"
        + "px = \"PREFIX ex: <http://ex.org/> \";");
    check("SPARQLUpdate(px<>\"DELETE DATA { ex:s ex:p 1 }\")[n] === "
        + "RDFStore({}, <|ex(\"g\")->{t(1)}|>)", "True");
    check("SPARQLUpdate(px<>\"DELETE DATA { GRAPH ex:g { ex:s ex:p 1 } }\")[n] === "
        + "RDFStore({t(1)})", "True");
    // the second operation sees the graph which the first one creates
    check("SPARQLUpdate(px<>\"INSERT { GRAPH ex:h { ?s ?p 5 } } WHERE { ?s ?p 1 } ; "
        + "INSERT { ?s ?p 6 } WHERE { GRAPH ex:h { ?s ?p 5 } }\")[n] === "
        + "RDFStore({t(1), t(6)}, <|ex(\"g\")->{t(1)}, ex(\"h\")->{t(5)}|>)", "True");
  }

  @Test
  public void testFromInText() {
    evaluator.eval("t(o_) := RDFTriple(ex(\"s\"), ex(\"p\"), o); "
        + "n = RDFStore({t(1)}, <|ex(\"g\")->{t(2)}|>);");
    check("n // SPARQLQuery(\"SELECT ?o FROM <http://ex.org/g> { ?s ?p ?o }\")", "{<|o->2|>}");
  }

  /** An error leaves a variable without a value and makes a condition false. */
  @Test
  public void testErrorsInExpressions() {
    check("g // SPARQLQuery(\"SELECT (1/0 AS ?x) (1 AS ?y) {}\")", "{<|y->1|>}");
    check("Length(g // SPARQLQuery(\"SELECT ?h { ?t <http://ex.org/height> ?h "
        + "FILTER(?h > 28 || 1/0 = 1) }\"))", "1");
  }

  @Test
  public void testTextFormats() {
    check("ImportString(\"ASK { ?s ?p 1 }\", \"SPARQLQuery\")", "SPARQLQuery(ASK { ?s ?p 1 })");
    check("ImportString(\"CLEAR DEFAULT\", \"SPARQLUpdate\")", "SPARQLUpdate(CLEAR DEFAULT)");
    check("ImportString(\"DELETE DATA { ?s <http://e/p> 1 }\", \"SPARQLUpdate\")", "$Failed");
  }

  @Test
  public void testTimeLimit() {
    StringBuilder query = new StringBuilder("SELECT * WHERE { ");
    StringBuilder sum = new StringBuilder("0");
    for (char c = 'a'; c <= 'i'; c++) {
      query.append("VALUES ?").append(c).append(" {1 2 3 4 5 6 7 8 9} ");
      sum.append("+?").append(c);
    }
    query.append("FILTER(").append(sum).append(" < 0) }");
    check("TimeConstrained(SPARQLQuery(\"" + query + "\")[g], 0.2)", "$Aborted");
  }

  @Test
  public void testRemoteAccessIsRefused() {
    boolean isFileSystemEnabled = org.matheclipse.core.basic.Config.FILESYSTEM_ENABLED;
    org.matheclipse.core.basic.Config.FILESYSTEM_ENABLED = false;
    try {
      String service = "SELECT * WHERE { SERVICE <http://localhost:1/x> { ?s ?p ?o } }";
      check("Head(SPARQLQuery(\"" + service + "\")[g]) === SPARQLQuery(\"" + service + "\")", //
          "True");
      check("Head(Head(SPARQLUpdate(\"LOAD <file:///etc/hosts>\")[g]))", "SPARQLUpdate");
      check("SPARQLExecute(\"http://localhost:1/x\", \"ASK { ?s ?p ?o }\")", "$Failed");
    } finally {
      org.matheclipse.core.basic.Config.FILESYSTEM_ENABLED = isFileSystemEnabled;
    }
  }

  @Test
  public void testKindOfText() {
    // the first keyword counts, not one of a subquery, a string or a prefix
    check("Head(ImportString(\"INSERT { ?s <http://ex.org/q> 1 } WHERE "
        + "{ { SELECT ?s { ?s <http://ex.org/p> 1 } } }\", \"SPARQLUpdate\"))", "SPARQLUpdate");
    check("Head(ImportString(\"# insert\nPREFIX ask: <http://ex.org/> SELECT ?s { ?s ask:p 1 }\", "
        + "\"SPARQLQuery\"))", "SPARQLQuery");
    check("Length(First(SPARQLExecute(RDFStore({}), "
        + "\"INSERT DATA { <http://ex.org/s> <http://ex.org/p> \\\"select\\\" }\")))", "1");
  }

  @Test
  public void testInvalidEscape() {
    check("ImportString(\"SELECT ?s (CO\\\\UNT(?s) AS ?c) { }\", \"SPARQLQuery\")", "$Failed");
  }

  @Test
  public void testEntailmentStaysInTheGraph() {
    evaluator.eval("named=RDFStore({}, <|URL(\"http://ex.org/g\")->"
        + "{RDFTriple(URL(\"http://ex.org/s\"), URL(\"http://ex.org/p\"), 1)}|>)");
    for (String regime : new String[] {"RDF", "RDFS"}) {
      String option = "\", \"SPARQLEntailmentRegime\"->\"" + regime + "\")[named]";
      check("SPARQLQuery(\"ASK { <http://ex.org/p> a ?t }" + option, "False");
      check("SPARQLQuery(\"ASK { GRAPH ?g { <http://ex.org/p> a ?t } }" + option, "True");
    }
  }

  @Test
  public void testAggregateOptions() {
    evaluator.eval("t(s_):=RDFTriple(URL(\"http://ex.org/\"<>s), URL(\"http://ex.org/p\"), 1)");
    evaluator.eval("counted1(opts___):=(SPARQLSelect(RDFTriple(SPARQLVariable(\"s\"), "
        + "URL(\"http://ex.org/p\"), SPARQLVariable(\"o\"))) /* SPARQLAggregate("
        + "\"n\"->SPARQLEvaluation(\"COUNT\", opts)[SPARQLVariable(\"o\")]))"
        + "[RDFStore({t(\"a\"), t(\"b\")})]");
    check("{counted1(), counted1(\"Distinct\"->True)}", "{{<|n->2|>},{<|n->1|>}}");
    // an option which is not known is no solution
    check("MatchQ(counted1(\"Unique\"->True), {__Association})", "False");
  }

  @Test
  public void testInsertedCollectionsStaySeparate() {
    evaluator.eval("add(s_, l_):=SPARQLInsertData(RDFTriple(URL(\"http://ex.org/\"<>s), "
        + "URL(\"http://ex.org/p\"), RDFCollection(l)))");
    check("Length(First(add(\"b\", {3, 4})[add(\"a\", {1, 2})[RDFStore({})]]))", "10");
  }

  /** A condition belongs to its pattern, not to the ones after it. */
  @Test
  public void testConditionInAList() {
    evaluator.eval("unbound=Not(SPARQLEvaluation(\"BOUND\")[SPARQLVariable(\"n\")]); "
        + "yew=RDFTriple(ex(\"yew\"), ex(\"height\"), v(\"h\")); "
        + "name=SPARQLOptional(RDFTriple(ex(\"yew\"), ex(\"name\"), v(\"n\")));");
    check("Length(g // SPARQLSelect({yew /; unbound, name}))", "1");
    check("Length(g // SPARQLSelect({{yew /; unbound}, name}))", "1");
    check("Length(g // SPARQLSelect({yew, name} /; unbound))", "0");
    // no group if it makes no difference
    assertEquals("ASK { ?t <http://ex.org/height> ?h . FILTER((?h > "
        + "\"24\"^^<http://www.w3.org/2001/XMLSchema#integer>)) "
        + "?t <http://ex.org/in> ?p . }",
        text("ExportString(SPARQLAsk({RDFTriple(v(\"t\"), ex(\"height\"), v(\"h\")) /; "
            + "v(\"h\")>24, RDFTriple(v(\"t\"), ex(\"in\"), v(\"p\"))}), \"SPARQLQuery\")"));
  }

  @Test
  public void testDivision() {
    evaluator.eval("two=RDFStore({RDFTriple(ex(\"s\"), ex(\"a\"), 3), "
        + "RDFTriple(ex(\"s\"), ex(\"b\"), 3)}); pair={RDFTriple(ex(\"s\"), ex(\"a\"), v(\"a\")), "
        + "RDFTriple(ex(\"s\"), ex(\"b\"), v(\"b\"))};");
    check("Length(two // SPARQLSelect(pair /; v(\"a\")/v(\"b\")==1))", "1");
    check("Length(two // SPARQLSelect(pair /; v(\"a\")/3==1))", "1");
    check("Length(two // SPARQLSelect(pair /; -2*v(\"a\")^2/(9*v(\"b\"))==-2/3))", "1");
    check("Length(two // SPARQLSelect(pair /; 4*v(\"a\")^2/(9*v(\"b\")^2)*9==4))", "1");
  }

  @Test
  public void testOptions() {
    evaluator.eval("entails(o___):=SPARQLQuery(\"ASK { <http://ex.org/in> a ?t }\", o)[g];");
    check("{entails(), entails({\"SPARQLEntailmentRegime\"->\"RDF\"}), "
        + "entails({SPARQLEntailmentRegime->\"RDF\"})}", "{False,True,True}");
    check("BooleanQ(entails(\"Entailment\"->\"RDF\"))", "False");
    check("BooleanQ(entails(\"RDF\"))", "False");
    check("Head(Head(SPARQLUpdate(\"CLEAR ALL\", \"From\"->ex(\"g\"))[g]))", "SPARQLUpdate");
    check("SPARQLUpdate(\"INSERT DATA { <s> <p> 1 }\", {\"Base\"->\"http://ex.org/\"})"
        + "[RDFStore({})]", //
        "RDFStore({RDFTriple(URL(http://ex.org/s),URL(http://ex.org/p),1)})");
  }

  @Test
  public void testUpdateTextForAnEndpoint() throws IOException {
    List<String> requests = new CopyOnWriteArrayList<>();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      requests.add(exchange.getRequestMethod() + " "
          + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      exchange.sendResponseHeaders(204, -1);
      exchange.close();
    });
    server.start();
    boolean isFileSystemEnabled = Config.FILESYSTEM_ENABLED;
    Config.FILESYSTEM_ENABLED = true;
    try {
      String address = "\"http://127.0.0.1:" + server.getAddress().getPort() + "/\"";
      check("SPARQLExecute(" + address + ", \"DELETE WHERE { ?s ?p ?o }\")", "Null");
      check("Head(SPARQLExecute(" + address + ", \"DELETE WHER { ?s ?p ?o }\"))", "SPARQLExecute");
      assertEquals(List.of("POST DELETE WHERE { ?s ?p ?o }"), requests);
    } finally {
      Config.FILESYSTEM_ENABLED = isFileSystemEnabled;
      server.stop(0);
    }
  }
}
