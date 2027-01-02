package org.matheclipse.io.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;

/**
 * The functions of <code>matheclipse-semantic</code> are registered through
 * {@link org.matheclipse.io.IOInit#init()}, and <code>Import</code> and <code>Export</code> read
 * and write its formats.
 */
@Isolated("sets Config.FILESYSTEM_ENABLED")
public class SemanticAvailabilityTest extends AbstractTestCase {

  @TempDir
  Path directory;

  private boolean isFileSystemEnabled;

  @BeforeEach
  public void enableFileSystem() {
    isFileSystemEnabled = Config.FILESYSTEM_ENABLED;
    Config.FILESYSTEM_ENABLED = true;
  }

  @AfterEach
  public void restoreFileSystem() {
    Config.FILESYSTEM_ENABLED = isFileSystemEnabled;
  }

  private String quoted(String fileName) {
    return '"' + directory.resolve(fileName).toString().replace("\\", "\\\\") + '"';
  }

  @Test
  public void testGraph() throws Exception {
    Files.writeString(directory.resolve("trees.ttl"),
        "@prefix ex: <http://ex.org/> . ex:oak ex:height 30 . ex:elm ex:height 25 .");
    check("Needs(\"GraphStore`\"); g = Import(" + quoted("trees.ttl") + "); Length(First(g))", //
        "2");
    check("g // SPARQLQuery(\"SELECT (SUM(?h) AS ?s) { ?t <http://ex.org/height> ?h }\")", //
        "{<|s->55|>}");
    check("Export(" + quoted("trees.nt") + ", g) === " + quoted("trees.nt"), //
        "True");
    assertTrue(Files.readString(directory.resolve("trees.nt"))
        .contains("<http://ex.org/oak> <http://ex.org/height> \"30\"^^"));
    check("Import(" + quoted("trees.nt") + ") === g", //
        "True");
  }

  @Test
  public void testOpenMath() {
    check("Export(" + quoted("sine.om") + ", Sin(x)/2, \"OpenMath\"); " //
        + "Import(" + quoted("sine.om") + ", \"OpenMath\")", //
        "Sin(x)/2");
  }

  @Test
  public void testFailedImportAndExport() throws Exception {
    Files.writeString(directory.resolve("bad.ttl"), "no graph");
    check("Import(" + quoted("bad.ttl") + ")", //
        "$Failed");
    check("Export(" + quoted("sum.ttl") + ", x+y)", //
        "$Failed");
    assertFalse(Files.exists(directory.resolve("sum.ttl")));
  }

  @Test
  public void testFormulas() {
    check("FormulaData(\"CentripetalForce\", {\"m\"->Quantity(2, \"Kilograms\"), "
        + "\"v\"->Quantity(3, \"Meters\"/\"Seconds\"), \"r\"->Quantity(6, \"Meters\")})", //
        "QuantityVariable(F,Force)==Quantity(3,\"Newtons\")");
  }

  @Test
  public void testExportOfText() throws Exception {
    // the text of a graph is written as it is
    check("Export(" + quoted("note.ttl") + ", \"# a text\") === " + quoted("note.ttl"), //
        "True");
    assertEquals("# a text", Files.readString(directory.resolve("note.ttl")));
  }

  @Test
  public void testGraphWithoutAFormInXml() {
    // no Java exception for the property, which can't be the name of an element
    check("Needs(\"GraphStore`\"); Export(" + quoted("digit.rdf")
        + ", RDFStore({RDFTriple(URL(\"http://ex.org/s\"), URL(\"http://ex.org/1\"), 1)}))", //
        "$Failed");
    assertFalse(Files.exists(directory.resolve("digit.rdf")));
  }

  @Test
  public void testEncodingOfXml() throws Exception {
    String rdf = "?><rdf:RDF xmlns:rdf='http://www.w3.org/1999/02/22-rdf-syntax-ns#' "
        + "xmlns:e='http://ex.org/'><rdf:Description rdf:about='http://ex.org/s'>"
        + "<e:p>Z\u00fcrich</e:p></rdf:Description></rdf:RDF>";
    for (String encoding : new String[] {"ISO-8859-1", "windows-1252", "UTF-8", "UTF-16"}) {
      Files.write(directory.resolve("city.rdf"),
          ("<?xml version=\"1.0\" encoding=\"" + encoding + "\"" + rdf).getBytes(encoding));
      check("ToCharacterCode(Import(" + quoted("city.rdf") + ")[[1,1,3]])[[2]]", //
          "252");
    }
    Files.writeString(directory.resolve("city.rdf"),
        "<?xml version=\"1.0\" encoding=\"no-such-encoding\"" + rdf);
    check("Import(" + quoted("city.rdf") + ")", //
        "$Failed");
    Files.write(directory.resolve("name.om"),
        "<?xml version='1.0' encoding='ISO-8859-1'?><OMOBJ><OMSTR>\u00e9</OMSTR></OMOBJ>"
            .getBytes("ISO-8859-1"));
    check("ToCharacterCode(Import(" + quoted("name.om") + ", \"OpenMath\"))", //
        "{233}");
  }
}
