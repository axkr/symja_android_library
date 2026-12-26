package org.matheclipse.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** <code>RDFStore</code> and the formats for graphs. */
public class RdfStoreTest extends AbstractSemanticTest {

  private static final String EX = "@prefix ex: <http://ex.org/> . ";

  private void turtle(String variable, String triples) {
    String text = (EX + triples).replace("\\", "\\\\").replace("\"", "\\\"");
    evaluator.eval(variable + " = ImportString(\"" + text + "\", \"Turtle\");");
  }

  @Test
  public void testNodes() {
    turtle("g", "ex:s ex:p ex:o , 7 , 2.5 , 1e3 , true , \"text\" , \"Wort\"@de , _:n .");
    check("g[[1, All, 3]]", //
        "{URL(http://ex.org/o),7,2.5,1000.0,True,text,RDFString(Wort,de),RDFBlankNode(n)}");
  }

  @Test
  public void testDates() {
    turtle("g", "@prefix xsd: <http://www.w3.org/2001/XMLSchema#> . "
        + "ex:s ex:p \"2021-03-04\"^^xsd:date , \"2021-03-04T05:06:07\"^^xsd:dateTime .");
    check("g[[1, 1, 3]] === DateObject({2021,3,4})", "True");
    assertTrue(text("ExportString(g, \"NTriples\")").contains("\"2021-03-04T05:06:07\"^^"));
  }

  @Test
  public void testUnknownDatatypeStaysALiteral() {
    turtle("g", "ex:s ex:p \"x\"^^ex:type , \"no number\"^^"
        + "<http://www.w3.org/2001/XMLSchema#integer> .");
    check("g[[1, All, 3]]", //
        "{RDFLiteral(x,http://ex.org/type),"
            + "RDFLiteral(no number,http://www.w3.org/2001/XMLSchema#integer)}");
  }

  @Test
  public void testDecimalKeepsItsDigits() {
    turtle("g", "ex:s ex:p 0.12345678901234567890123 .");
    assertTrue(text("ExportString(g, \"NTriples\")").contains("\"0.12345678901234567890123\""));
  }

  @Test
  public void testBlankNodes() {
    turtle("g", "[ ex:p [ ex:q 1 ] ] .");
    check("Cases(g, RDFBlankNode(x_)->x, Infinity)", "{b1,b2,b2}");
    check("RDFBlankNode()===RDFBlankNode()", "False");
  }

  @Test
  public void testCollections() {
    turtle("g", "ex:s ex:p (1 2) .");
    check("s = URL(\"http://ex.org/s\"); p = URL(\"http://ex.org/p\");"
        + "IsomorphicStoreQ(g, RDFStore({RDFTriple(s, p, RDFCollection({1,2}))}))", "True");
    check("IsomorphicStoreQ(g, RDFStore({RDFTriple(s, p, RDFCollection({2,1}))}))", "False");
  }

  @Test
  public void testTurtleExport() {
    turtle("g", "ex:s ex:p ex:o ; ex:q (1 2) , [ ex:r \"x\" ] .");
    assertEquals("@prefix ex: <http://ex.org/> . "
        + "ex:s ex:p ex:o; ex:q (1 2), [ ex:r \"x\" ] .", //
        text("ExportString(g, \"Turtle\", \"Prefixes\"-><|\"ex\"->\"http://ex.org/\"|>)"));
  }

  @Test
  public void testRoundTrips() {
    turtle("g", "ex:s ex:p 1 , 2.5 , \"a\\nb\"@en , [ ex:q true ] ; ex:l (ex:a \"b\") .");
    for (String format : new String[] {"Turtle", "NTriples", "RDFXML", "JSONLD", "TriG",
        "NQuads"}) {
      check("IsomorphicStoreQ(g, ImportString(ExportString(g, \"" + format + "\"), \"" + format
          + "\"))", "True");
    }
  }

  @Test
  public void testNamedGraphs() {
    check(
        "h = ImportString(\"<http://ex.org/s> <http://ex.org/p> 1 ."
            + " <http://ex.org/g> { <http://ex.org/s> <http://ex.org/p> 2 }\", \"TriG\")", //
        "RDFStore({RDFTriple(URL(http://ex.org/s),URL(http://ex.org/p),1)},"
            + "<|URL(http://ex.org/g)->"
            + "{RDFTriple(URL(http://ex.org/s),URL(http://ex.org/p),2)}|>)");
    // a format without named graphs
    check("Head(ExportString(h, \"Turtle\"))", "ExportString");
  }

  @Test
  public void testMergeStores() {
    turtle("a", "_:x ex:p 1 .");
    turtle("b", "_:x ex:p 2 .");
    check("Union(Cases(MergeStores(a, b), RDFBlankNode(x_)->x, Infinity))", "{x,x_1}");
  }

  @Test
  public void testMalformedText() {
    check("ImportString(\"<http://ex.org/s> <http://ex.org/p>\", \"Turtle\")", "$Failed");
    // a relative address without a base
    check("ImportString(\"<s> <p> <o> .\", \"Turtle\")", "$Failed");
    check("Head(ExportString(RDFStore({RDFTriple(1, 2, 3)}), \"Turtle\"))", "ExportString");
  }

  @Test
  public void testNothingElseIsRead() {
    String rdf = "<rdf:RDF xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#' "
        + "xmlns:e='http://ex.org/'><rdf:Description rdf:about='http://ex.org/s'>"
        + "<e:p>[&x;]</e:p></rdf:Description></rdf:RDF>";
    check("ImportString(\"<!DOCTYPE r [<!ENTITY x SYSTEM 'file:///etc/hosts'>]>" + rdf
        + "\", \"RDFXML\")[[1, 1, 3]]", "[]");
    check("ImportString(\"{\\\"@context\\\":\\\"http://localhost:1/c\\\",\\\"a\\\":1}\", "
        + "\"JSONLD\")", "$Failed");
  }

  @Test
  public void testStatementsAreASet() {
    turtle("g", "ex:s ex:p 1 . ex:s ex:p 1 .");
    check("Length(First(g))", "1");
  }

  @Test
  public void testByteOrderMark() {
    check("Length(First(ImportString(FromCharacterCode(65279)<>"
        + "\"<http://ex.org/s> <http://ex.org/p> 1 .\", \"Turtle\")))", "1");
  }

  @Test
  public void testNestedBlankNodes() {
    // a cycle, and a node which is used in two graphs
    turtle("cycle", "_:x ex:p _:y . _:y ex:p _:x .");
    check("IsomorphicStoreQ(cycle, ImportString(ExportString(cycle, \"Turtle\"), \"Turtle\"))",
        "True");
    evaluator.eval("t(o_):=RDFTriple(RDFBlankNode(\"x\"), URL(\"http://ex.org/p\"), o)");
    evaluator.eval("two=RDFStore({t(1)}, <|URL(\"http://ex.org/g\")->{t(2)}|>)");
    check("IsomorphicStoreQ(two, ImportString(ExportString(two, \"TriG\"), \"TriG\"))", "True");
  }

  @Test
  public void testLongCollection() {
    evaluator.eval("long=RDFStore({RDFTriple(URL(\"http://ex.org/s\"), URL(\"http://ex.org/p\"), "
        + "RDFCollection(Range(2000)))})");
    check("IsomorphicStoreQ(long, ImportString(ExportString(long, \"Turtle\"), \"Turtle\"))",
        "True");
  }

  @Test
  public void testLabelsStayDifferent() {
    evaluator.eval("t(id_, o_):=RDFTriple(RDFBlankNode(id), URL(\"http://ex.org/p\"), o)");
    evaluator.eval("g=RDFStore({t(\"a b\", 1), t(\"a20b\", 2), t(\"ab\", 3)})");
    check("IsomorphicStoreQ(g, ImportString(ExportString(g, #), #))& /@ "
        + "{\"NTriples\", \"Turtle\", \"RDFXML\", \"JSONLD\"}", "{True,True,True,True}");
  }

  @Test
  public void testIsomorphismOfConnectedNodes() {
    evaluator.eval("k(s_):=RDFStore(Flatten(Table(If(i==j, {}, "
        + "RDFTriple(RDFBlankNode(s<>ToString(i)), URL(\"http://ex.org/p\"), "
        + "RDFBlankNode(s<>ToString(j)))), {i, 10}, {j, 10})))");
    check("TimeConstrained(IsomorphicStoreQ(k(\"a\"), k(\"b\")), 10)", "True");
  }

  @Test
  public void testEmptyNamedGraphs() {
    check("StringContainsQ(ExportString(RDFStore({RDFTriple(URL(\"http://ex.org/s\"), "
        + "URL(\"http://ex.org/p\"), 1)}, <||>), \"Turtle\"), \"/p> 1 .\")", "True");
  }

  @Test
  public void testUnlimitedInput() {
    check("ImportString(\"<http://ex.org/s> <http://ex.org/p> ( . ) .\", \"Turtle\")", "$Failed");
    check("Head(ExportString(RDFStore({RDFTriple(URL(\"http://ex.org/s\"), "
        + "URL(\"http://ex.org/p\"), N(10^20, 30)^(10^6))}), \"NTriples\"))", "ExportString");
  }

  @Test
  public void testDecimalsStayDecimals() {
    turtle("g", "ex:s ex:p 0.1 , 1.0 , 0.0 , 100.0 .");
    assertEquals("ex:s ex:p 0.1, 1.0, 0.0, 100.0 .", text(
        "ExportString(g, \"Turtle\", \"Prefixes\"-><|\"ex\"->\"http://ex.org/\"|>)")
            .replace("@prefix ex: <http://ex.org/> . ", ""));
    // a machine number is a double
    check("StringContainsQ(ExportString(RDFStore({RDFTriple(URL(\"http://ex.org/s\"), "
        + "URL(\"http://ex.org/p\"), 0.1)}), \"NTriples\"), \"#double>\")", "True");
    check("SPARQLQuery(\"ASK { ?s <http://ex.org/p> 0.1 }\")[g]", "True");
  }

  @Test
  public void testTinyDecimal() {
    evaluator.eval("tinytext=\"0.\"<>StringRepeat(\"0\", 330)<>\"1\"; "
        + "g=ImportString(\"<http://ex.org/s> <http://ex.org/p> \"<>tinytext<>\" .\", "
        + "\"Turtle\")");
    check("g[[1, 1, 3]] > 0", "True");
    check("StringContainsQ(ExportString(g, \"NTriples\"), \"\\\"\"<>tinytext<>\"\\\"^^\")",
        "True");
  }

  private String date(String dateObject) {
    return text("ExportString(RDFStore({RDFTriple(URL(\"http://ex.org/s\"), "
        + "URL(\"http://ex.org/p\"), " + dateObject + ")}), \"NTriples\")");
  }

  @Test
  public void testYearsAfter9999() {
    assertTrue(date("DateObject({12000, 1, 1})").contains("\"12000-01-01\"^^"));
    assertTrue(date("DateObject({12000, 1, 1, 3, 4, 5}, TimeZone->2)")
        .contains("\"12000-01-01T03:04:05+02:00\"^^"));
    turtle("g", "ex:s ex:p \"12000-01-01\"^^<http://www.w3.org/2001/XMLSchema#date> .");
    check("g[[1, 1, 3]] === DateObject({12000, 1, 1})", "True");
  }

  @Test
  public void testTimeZoneInEveryLocale() {
    Locale locale = Locale.getDefault();
    // a locale with digits of its own
    Locale.setDefault(Locale.forLanguageTag("ar-EG-u-nu-arab"));
    try {
      assertTrue(date("DateObject({2021, 3, 4, 5, 6, 7}, TimeZone->2)")
          .contains("\"2021-03-04T05:06:07+02:00\"^^"));
    } finally {
      Locale.setDefault(locale);
    }
  }

  @Test
  public void testGraphsWithoutAFormInXml() {
    evaluator.eval("t(p_, o_):=RDFStore({RDFTriple(URL(\"http://ex.org/s\"), "
        + "URL(\"http://ex.org/\"<>p), o)})");
    check("Head(ExportString(t(\"p\", \"a\"<>FromCharacterCode(1)<>\"b\"), \"RDFXML\"))",
        "ExportString");
    // a property is the name of an element, which doesn't start with a digit
    check("Head(ExportString(t(\"1\", 1), \"RDFXML\"))", "ExportString");
    check("Head(ExportString(t(\"1\", 1), \"Turtle\"))", "String");
  }

  @Test
  public void testSequenceIsSpliced() {
    turtle("g", "ex:s ex:p 1 .");
    check("two:=Sequence(g, g); IsomorphicStoreQ(two)", "True");
    check("one:=Sequence(g); SPARQLQuery(\"ASK { ?s ?p 1 }\")[one]", "True");
  }
}
