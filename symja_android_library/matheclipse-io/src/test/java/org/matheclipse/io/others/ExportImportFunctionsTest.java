package org.matheclipse.io.others;

import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.io.system.AbstractTestCase;

/** Tests for string functions */
@Isolated("sets Config.FILESYSTEM_ENABLED")
public class ExportImportFunctionsTest extends AbstractTestCase {


  /**
   * A temporary directory to write into. These tests used to be pinned to <code>c:\temp</code>
   * behind an <code>os.name</code> check, so they only ever ran on Windows - and, because the
   * lifecycle annotation was missing, not even there.
   */
  @TempDir
  Path directory;

  /** The path as a Symja string literal: forward slashes work on every platform Java runs on. */
  private String file(String name) {
    return directory.resolve(name).toString().replace('\\', '/');
  }

  @Test
  public void testImportExport() {
    String csv = file("testgraph.csv");
    check("Export(\"" + csv + "\",Graph({1 \\[DirectedEdge] 2, 2 \\[DirectedEdge] 3, 3 \\[DirectedEdge] 1}))", //
        csv);

    String dot = file("dotgraph.dot");
    check("Export(\"" + dot + "\",Graph({1 \\[DirectedEdge] 2, 2 \\[DirectedEdge] 3, 3 \\[DirectedEdge] 1}))", //
        dot);
    check("Import(\"" + dot + "\")", //
        "Graph({1,2,3},{1->2,2->3,3->1})");

    String graphml = file("dotgraph.graphml");
    check("Export(\"" + graphml + "\",Graph({1 \\[DirectedEdge] 2, 2 \\[DirectedEdge] 3, 3 \\[DirectedEdge] 1}),\"GraphML\")", //
        graphml);
    check("Import(\"" + graphml + "\", \"GraphML\")", //
        "Graph({1,2,3},{1->2,2->3,3->1})");

    String wxf = file("out.wxf");
    check("Export(\"" + wxf + "\", {{5.7, 4.3}, {-1.2, 7.8}, {a, f(x)}}, \"WXF\")", //
        wxf);
    check("Import(\"" + wxf + "\", \"WXF\")", //
        "{{5.7,4.3},{-1.2,7.8},{a,f(x)}}");

    String data = file("data.txt");
    check("Export(\"" + data + "\", Integrate(sin(x)^10,x), \"Data\")", //
        data);
    check("Import(\"" + data + "\", \"String\") - Integrate(sin(x)^10,x)", //
        "0");
    // the file holds the expression in input form, not in full form
    check("StringContainsQ(Import(\"" + data + "\", \"Text\"), \"Plus\")", //
        "False");
  }

  @Test
  public void testMatrixMarket() throws java.io.IOException {
    String mtx = file("matrix.mtx");
    check("Export(\"" + mtx + "\", SparseArray({{1,3}->2.5, {4,2}->-3.0}, {4,5}))", //
        mtx);
    check("Import(\"" + mtx + "\") // Normal", //
        "{{0.0,0.0,2.5,0.0,0.0},{0.0,0.0,0.0,0.0,0.0},{0.0,0.0,0.0,0.0,0.0},{0.0,-3.0,0.0,0.0,0.0}}");
    check("Export(\"" + mtx + "\", {{1,p}}, \"MTX\")", //
        "$Failed");
    // the file is as it was
    check("Head(Import(\"" + mtx + "\", \"MatrixMarket\"))", //
        "SparseArray");
  }

  @Test
  public void testMatrixMarketOfGraph() throws java.io.IOException {
    // the adjacency matrix
    String mtx = file("graph.mtx");
    check("Export(\"" + mtx + "\", Graph({1->2,2->3,3->1,1->3}))", //
        mtx);
    check("Import(\"" + mtx + "\") // Normal", //
        "{{0,1,1},{0,0,1},{1,0,0}}");
    check("ExportString(Graph({1<->2}), \"MTX\")", //
        "%%MatrixMarket matrix coordinate integer general\n2 2 2\n1 2 1\n2 1 1\n");
  }

  @Test
  public void testImportGraph6() throws java.io.IOException {
    Path g6 = directory.resolve("graphs.g6");
    java.nio.file.Files.writeString(g6, "Cs\nB_\n");
    String name = file("graphs.g6");
    check("EdgeList /@ Import(\"" + name + "\")", //
        "{{1<->2,1<->3,1<->4},{1<->2}}");
    check("Import(\"" + name + "\", {\"Graph6\", \"VertexCount\"})", //
        "{4,3}");
  }

  @Test
  public void testImportExportTable() {
    String table = file("out.dat");
    check("Export(\"" + table + "\", {{5.7, 4.3}, {-1.2, 7.8}, {a, f(x)}}, \"Table\")", //
        table);
    check("Import(\"" + table + "\", \"Table\")", //
        "{{5.7,4.3},{-1.2,7.8},{a,f(x)}}");
  }

  @Test
  public void testExportRows() {
    String csv = file("rows.csv");
    check("Export(\"" + csv + "\", {{7, 8}, {9, \"u,v\"}})", //
        csv);
    check("Import(\"" + csv + "\", \"Text\") // InputForm", //
        "\"\\\"7\\\",\\\"8\\\"\\n\\\"9\\\",\\\"u,v\\\"\\n\"");
    // an expression which is no table leaves the file as it is
    check("Head(Export(\"" + csv + "\", u+v))", //
        "Export");
    check("FileByteCount(\"" + csv + "\") > 0", //
        "True");
    check("Export(\"" + file("rows.tsv") + "\", {{7, 8}, {9, 6}}); "
        + "StringCount(Import(\"" + file("rows.tsv") + "\", \"Text\"), \"\\t\")", //
        "2");
  }

  @Test
  public void testExportPictureWithoutWriter() {
    // Export: Cannot export data as pdf format.
    check("Export(\"" + file("curve.pdf") + "\", Plot(x^2, {x, 0, 1}))", //
        "$Failed");
    check("FileExistsQ(\"" + file("curve.pdf") + "\")", //
        "False");
    check("Export(\"" + file("curve.xyz") + "\", u+v) === \"" + file("curve.xyz") + "\"", //
        "True");
  }

  @Test
  public void testImportExportStructure() throws java.io.IOException {
    String pdb = file("model.pdb");
    check("m=BioMolecule(\"ATOM      1  CA  GLY A   1       1.000   2.000   3.000\\n"
        + "ATOM      2  CA  SER A   2       4.000   6.000   3.000\\n\");Export(\"" + pdb + "\", m)", //
        pdb);
    check("Import(\"" + pdb + "\")", //
        "BioMolecule[Name: , Chains: 1, Atoms: 2]");
    // the text of a file
    check("Export(\"" + pdb + "\", m[\"PDBString\"]);Import(\"" + pdb + "\", \"ChainIDs\")", //
        "{A}");
    String cif = file("model.cif");
    check("Export(\"" + cif + "\", m);Import(\"" + cif + "\")===m", //
        "True");
    // an expression which is no biomolecule leaves the file as it is
    check("Export(\"" + cif + "\", u+v)", //
        "$Failed");
    check("Import(\"" + cif + "\")===m", //
        "True");
  }

  @Test
  public void testImportCrystal() throws java.io.IOException {
    // a CIF file without a biomolecule is a text
    java.nio.file.Files.writeString(directory.resolve("salt.cif"),
        "data_salt\n_cell_length_a 5.64\nloop_\n_atom_site_label\nNa1\n");
    check("StringTake(Import(\"" + file("salt.cif") + "\"), 9)", //
        "data_salt");
    java.nio.file.Files.writeString(directory.resolve("empty.pdb"), "HEADER\n");
    check("Import(\"" + file("empty.pdb") + "\")", //
        "$Failed");
  }

  @Test
  public void testExportStringList() {
    check("ExportString[{1, 2, 3}, \"ExpressionJSON\"]", //
        "[\"List\",1,2,3]");
  }

  @Test
  public void testExportStringTrue() {
    check("ExportString[ True ,\"ExpressionJSON\"]", //
        "true");
  }

  @Test
  public void testExportStringComplex() {
    check("ExportString({2.1+I*3.4}, \"ExpressionJSON\")", //
        "[\"List\",[\"Complex\",2.1,3.4]]");
  }

  @Test
  public void testExportStringAssociation() {
    // These three numbers were recorded from a run rather than from Mathematica, after the guard
    // that had kept this test from ever executing was removed. The values the expectation used to
    // carry were older and less accurate - 3.1415926535897927 for Pi where the nearest double is
    // 3.141592653589793 - so they are stale rather than a regression. Two caveats remain: the last
    // digit of a product like 6.626070040*10^-34 can differ between aarch64 and x86-64 (see the
    // comment on checkNumeric in ExprEvaluatorTestCase), and N[Pi, 20] loses its extra digits
    // because ExpressionJSON encodes every real as a double.
    check(
        "ExportString(<|\"PlanckConstant\" -> 6.626070040*10^-34, \"AvogadroConstant\" -> 6.02214*10^23, \"Pi\" -> N[Pi, 20]|>, \"ExpressionJSON\")", //
        "[\"Association\",[\"Rule\",\"'PlanckConstant'\",6.626070040000001E-34],[\"Rule\",\"'AvogadroConstant'\",6.02214E23],[\"Rule\",\"'Pi'\",3.141592653589793]]");
    check("ExportString(<|\"x\" -> 1, \"y\" -> 2, \"z\" -> 3|>, \"ExpressionJSON\")", //
        "[\"Association\",[\"Rule\",\"'x'\",1],[\"Rule\",\"'y'\",2],[\"Rule\",\"'z'\",3]]");
  }

  @Test
  public void testExportStringLine() {

    check("l=Graphics3D(Line({{1, 1, -1}, {2, 2, 1}, {3, 3, -1}, {4, 4, 1}}))", //
        "Graphics3D(Line({{1,1,-1},{2,2,1},{3,3,-1},{4,4,1}}))");

    check("ExportString(l//N, \"ExpressionJSON\")", //
        "[\"Graphics3D\",[\"Line\",[\"List\",[\"List\",1.0,1.0,-1.0],[\"List\",2.0,2.0,1.0],[\"List\",3.0,3.0,-1.0],[\"List\",4.0,4.0,1.0]]]]");
  }

  @Test
  public void testExportStringBase64() {
    check(
        "ExportString(\"Hello world\", \"Base64\")", //
        "SGVsbG8gd29ybGQ=");
  }

  /** The JUnit setup method */
  // @BeforeEach as well as @Override: JUnit 5 does not carry a lifecycle annotation onto
  // an overriding method, so without it neither this method nor the one it overrides runs
  @Override
  @BeforeEach
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = 1000000;
    Config.FILESYSTEM_ENABLED = true;
    EvalEngine.get().setIterationLimit(50000);
  }

  @AfterEach
  public void tearDown() throws Exception {
    Config.SHORTEN_STRING_LENGTH = 80;
    Config.FILESYSTEM_ENABLED = false;
  }
}
