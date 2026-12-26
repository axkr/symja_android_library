package org.matheclipse.semantic;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.rdf4j.query.impl.TupleQueryResultBuilder;
import org.eclipse.rdf4j.query.resultio.helpers.QueryResultCollector;
import org.eclipse.rdf4j.query.resultio.sparqljson.SPARQLBooleanJSONParser;
import org.eclipse.rdf4j.query.resultio.sparqljson.SPARQLResultsJSONParser;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.io.WebFetch;

/** Sends queries and updates to a SPARQL endpoint, by the SPARQL 1.1 protocol. */
final class SparqlEndpoint {

  /** The longest query which is sent as a part of the address. */
  private static final int MAX_GET_LENGTH = 4000;

  /** A part of the declarations and comments before a query or an update. */
  private static final Pattern PROLOGUE = Pattern.compile(
      "\\s+|#[^\\n\\r]*|<[^<>\\s]*>|(BASE|PREFIX)\\b(?!:)|[\\p{L}\\p{N}_.-]*:",
      Pattern.CASE_INSENSITIVE);

  /** The keyword which tells the kind of a query. */
  private static final Pattern KEYWORD =
      Pattern.compile("(SELECT|ASK|CONSTRUCT|DESCRIBE)\\b", Pattern.CASE_INSENSITIVE);

  private SparqlEndpoint() {}

  /** The kind of a query in capital letters, or <code>null</code> if the text is no query. */
  static String kind(String sparql) {
    int start = 0;
    Matcher prologue = PROLOGUE.matcher(sparql);
    while (prologue.region(start, sparql.length()).lookingAt()) {
      start = prologue.end();
    }
    Matcher keyword = KEYWORD.matcher(sparql).region(start, sparql.length());
    return keyword.lookingAt() ? keyword.group(1).toUpperCase(Locale.ROOT) : null;
  }

  static IExpr query(String address, String sparql, EvalEngine engine) throws IOException {
    String kind = kind(sparql);
    if (kind == null) {
      throw new SemanticException("sparqlsyn", sparql);
    }
    boolean isGraph = kind.equals("CONSTRUCT") || kind.equals("DESCRIBE");
    String[] accept =
        {"Accept", isGraph ? "application/n-triples" : "application/sparql-results+json"};
    byte[] answer;
    if (sparql.length() <= MAX_GET_LENGTH) {
      String query = "query=" + URLEncoder.encode(sparql, StandardCharsets.UTF_8);
      answer = send("GET", address + (address.indexOf('?') < 0 ? "?" : "&") + query,
          List.<String[]>of(accept), null, engine);
    } else {
      answer = send("POST", address,
          List.of(accept, new String[] {"Content-Type", "application/sparql-query"}),
          sparql.getBytes(StandardCharsets.UTF_8), engine);
    }
    if (isGraph) {
      return RdfGraphs.fromModel(
          RdfGraphs.parse(new String(answer, StandardCharsets.UTF_8), RDFFormat.NTRIPLES));
    }
    ByteArrayInputStream in = new ByteArrayInputStream(answer);
    if (kind.equals("ASK")) {
      SPARQLBooleanJSONParser parser = new SPARQLBooleanJSONParser();
      QueryResultCollector collector = new QueryResultCollector();
      parser.setQueryResultHandler(collector);
      parser.parseQueryResult(in);
      return F.booleSymbol(collector.getBoolean());
    }
    SPARQLResultsJSONParser parser = new SPARQLResultsJSONParser();
    TupleQueryResultBuilder builder = new TupleQueryResultBuilder();
    parser.setQueryResultHandler(builder);
    parser.parseQueryResult(in);
    return SparqlEngine.solutions(builder.getQueryResult(), engine);
  }

  static IExpr update(String address, String sparql, EvalEngine engine) throws IOException {
    send("POST", address, List.<String[]>of(
        new String[] {"Content-Type", "application/sparql-update"}),
        sparql.getBytes(StandardCharsets.UTF_8), engine);
    return S.Null;
  }

  private static byte[] send(String method, String address, List<String[]> headers, byte[] body,
      EvalEngine engine) throws IOException {
    WebFetch.Exchange exchange = WebFetch.request(method, address, headers, body, engine);
    if (exchange.status >= 400) {
      throw new IOException("the endpoint answered " + exchange.status);
    }
    return exchange.body;
  }
}
