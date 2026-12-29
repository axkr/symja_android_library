package org.matheclipse.core.io;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

public class MatrixMarketFormatTest extends ExprEvaluatorTestCase {

  private void checkImport(String text, String expected) {
    check("Normal(ImportString(\"" + text.replace("\n", "\\n") + "\", \"MTX\"))", //
        expected);
  }

  @Test
  public void testCoordinate() {
    checkImport("%%MatrixMarket matrix coordinate real general\n% note\n\n2 3 2\n1 3 1.5\n2 1 -2e1\n", //
        "{{0.0,0.0,1.5},{-20.0,0.0,0.0}}");
    checkImport("%%MatrixMarket matrix coordinate pattern symmetric\n3 3 2\n3 1\n2 2\n", //
        "{{0,0,1},{0,1,0},{1,0,0}}");
    checkImport("%%MatrixMarket matrix coordinate complex hermitian\n2 2 1\n2 1 5 -2\n", //
        "{{0.0,5.0+I*2.0},{5.0+I*(-2.0),0.0}}");
    // the first entry at a position counts
    checkImport("%%MatrixMarket matrix coordinate integer general\n1 2 2\n1 2 3\n1 2 4\n", //
        "{{0,3}}");
  }

  @Test
  public void testArray() {
    checkImport("%%MatrixMarket matrix array integer general\n2 3\n1\n2\n3\n4\n5\n6\n", //
        "{{1,3,5},{2,4,6}}");
    checkImport("%%MatrixMarket matrix array integer skew-symmetric\n3 3\n4\n5\n6\n", //
        "{{0,-4,-5},{4,0,-6},{5,6,0}}");
  }

  @Test
  public void testMalformed() {
    checkImport("1 1 1\n", //
        "$Failed");
    // an entry is missing, a position is outside, an entry is left over
    checkImport("%%MatrixMarket matrix coordinate real general\n2 2 2\n1 1 1\n", //
        "$Failed");
    checkImport("%%MatrixMarket matrix coordinate real general\n2 2 1\n3 1 1\n", //
        "$Failed");
    checkImport("%%MatrixMarket matrix array real general\n1 1\n1\n2\n", //
        "$Failed");
  }

  @Test
  public void testNoRowsOrColumns() {
    checkImport("%%MatrixMarket matrix coordinate real general\n3 0 0\n", //
        "{{},{},{}}");
    checkImport("%%MatrixMarket matrix array integer general\n0 2\n", //
        "{}");
    checkImport("%%MatrixMarket matrix coordinate real general\n0 2 1\n1 1 3\n", //
        "$Failed");
  }

  @Test
  public void testExport() {
    check("ExportString(SparseArray({{2,1}->7},{2,2}), \"MTX\")", //
        "%%MatrixMarket matrix coordinate integer general\n2 2 1\n2 1 7\n");
    check("ExportString({{1,1/4},{0,3}}, \"MTX\")", //
        "%%MatrixMarket matrix array real general\n2 2\n1.0\n0.0\n0.25\n3.0\n");
    check("ExportString({{1,q}}, \"MTX\")", //
        "$Failed");
  }
}
