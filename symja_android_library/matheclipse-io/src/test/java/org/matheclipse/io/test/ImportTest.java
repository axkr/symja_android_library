// code by jph
package org.matheclipse.io.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.io.Extension;
import org.matheclipse.io.IOInit;
import org.matheclipse.io.builtin.Import;
import org.matheclipse.io.convert.matlab.Mat5Symja;
import org.matheclipse.core.io.ImageFormat;
import org.matheclipse.external.fastutil.ints.IntArrayList;

@Isolated("sets Config.FILESYSTEM_ENABLED")
public class ImportTest {

  @BeforeAll
  public static void setUp() throws InterruptedException {
    // installs the Import evaluator for the tests that go through S.Import
    IOInit.init();
    F.await();
  }
  // @Test
  // public void testCsv() throws Exception {
  // File file = new File(ImportTest.class.getResource("/io/libreoffice_calc.csv").getFile());
  // IAST table = Import.of(file);
  // assertEquals(Dimensions.of(table), Arrays.asList(4, 2));
  // }

  @Test
  public void testPng() throws Exception {
    File file = new File(ImportTest.class.getResource("/io/rgba15x33.png").getFile());
    // IAST tensor = Import.of(file);
    IAST tensor = ImageFormat.from(ImageIO.read(file));
    System.out.println(tensor.toString());
    assertEquals(LinearAlgebraUtil.dimensions(tensor), Arrays.asList(33, 15, 4));
  }

  @Test
  public void testJpg() throws Exception {
    File file = new File(ImportTest.class.getResource("/io/rgb15x33.jpg").getFile());
    // IAST tensor = Import.of(file);
    IAST tensor = ImageFormat.from(ImageIO.read(file));
    assertEquals(LinearAlgebraUtil.dimensions(tensor), Arrays.asList(33, 15, 4));
    IExpr part = tensor.getPart(22, 4);
    // verified with gimp
    System.out.println(part.toString());
    assertEquals(F.List(F.ZZ(180), F.ZZ(46), F.ZZ(47), F.ZZ(255)), part);
  }

  @Test
  public void testRawJSON() throws Exception {
    File file = new File(ImportTest.class.getResource("/io/java_wikipedia.json").getFile());

    IExpr importResult =
        Import.importFromPath(F.stringx("dummy"), Extension.RAWJSON, file, EvalEngine.get());
    assertEquals(importResult.toString(), //
        "<|continue-><|plcontinue->15881|0|Android_application,continue->|||>,query-><|pages-><|15881-><|pageid->\n" //
            + "15881,ns->0,title->Java (programming language),links->{<|ns->0,title->\"Hello, world!\" program|>,<|ns->\n" //
            + "0,title->ALGOL|>,<|ns->0,title->APL (programming language)|>,<|ns->0,title->ARM architecture family|>,<|ns->\n" //
            + "0,title->Abstract Window Toolkit|>,<|ns->0,title->Acquisition of Sun Microsystems by Oracle Corporation|>,<|ns->\n" //
            + "0,title->Ada (programming language)|>,<|ns->0,title->Android (operating system)|>,<|ns->\n" //
            + "0,title->Android Runtime|>,<|ns->0,title->Android SDK|>}|>|>|>|>");
  }

  // @Test
  // public void testObject() throws ClassNotFoundException, DataFormatException, IOException {
  // // Export.object(UserHome.file("string.object"), "tensorlib.importtest");
  // File file = new File(ImportTest.class.getResource("/io/string.object").getFile());
  // String string = Import.object(file);
  // assertEquals(string, "tensorlib.importtest");
  // }

  // @Test
  // public void testUnknownFail() {
  // File file = new File(ImportTest.class.getResource("/io/extension.unknown").getFile());
  // try {
  // Import.of(file);
  // assertTrue(false);
  // } catch (Exception exception) {
  // // ---
  // }
  // }

  @Test
  public void testDenseRowColSparseMat() throws Exception {
    File file = new File(ImportTest.class.getResource("/io/mat/denseRowColSparse.mat").getFile());
    IExpr importResult =
        Import.importFromPath(F.stringx("dummy"), Extension.MAT, file, EvalEngine.get());
    if (importResult instanceof IAST && importResult.isPresent()) {
      System.out.println(importResult);
      IntArrayList dimensions = LinearAlgebraUtil.dimensions(((IAST) importResult));
      assertEquals(dimensions.toString(), "[8, 9]");
      return;
    }

    fail();
  }

  @Test
  public void testMultiDimMatrixMat() throws Exception {
    File file = new File(ImportTest.class.getResource("/io/mat/multiDimMatrix.mat").getFile());
    IExpr importResult =
        Import.importFromPath(F.stringx("dummy"), Extension.MAT, file, EvalEngine.get());
    if (importResult instanceof IAST && importResult.isPresent()) {
      System.out.println(importResult);
      IntArrayList dimensions = LinearAlgebraUtil.dimensions(((IAST) importResult));
      assertEquals(dimensions.toString(), "[2, 3, 4, 5, 6]");
      return;
    }

    fail();
  }

  @Test
  public void testLogicalMat() throws Exception {
    File file = new File(ImportTest.class.getResource("/io/mat/logical.mat").getFile());
    IExpr importResult =
        Import.importFromPath(F.stringx("dummy"), Extension.MAT, file, EvalEngine.get());
    if (importResult instanceof IAST && importResult.isPresent()) {
      System.out.println(importResult);
      IntArrayList dimensions = LinearAlgebraUtil.dimensions(((IAST) importResult));
      assertEquals(dimensions.toString(), "[1, 2]");
      return;
    }

    fail();
  }

  private static String importMat(String resourceName) {
    File file = new File(ImportTest.class.getResource("/io/mat/" + resourceName).getFile());
    return Import.importFromPath(F.stringx("dummy"), Extension.MAT, file, EvalEngine.get())
        .toString();
  }

  /** A uint8 array that is not a MATLAB logical imports as integers, not as booleans. */
  @Test
  public void testUInt8Mat() {
    assertEquals("{{0,7,255}}", importMat("uint8.mat"));
  }

  /** Every MATLAB integer class imports as exact integers over its whole range. */
  @Test
  public void testIntegerTypesMat() {
    // [-5 2; 3 2147483647]
    assertEquals("{{-5,2},{3,2147483647}}", importMat("int32.mat"));
    assertEquals("{{-128,127}}", importMat("int8.mat"));
    assertEquals("{{-32768,32767}}", importMat("int16.mat"));
    assertEquals("{{-9223372036854775808,9223372036854775807}}", importMat("int64.mat"));
    assertEquals("{{0,65535}}", importMat("uint16.mat"));
    assertEquals("{{0,4294967295}}", importMat("uint32.mat"));
    assertEquals("{{0,18446744073709551615}}", importMat("uint64.mat"));
  }

  /**
   * A truncated MAT file or a file that is no MAT file is reported with the fmterr message and
   * imports as $Failed.
   */
  @Test
  public void testInvalidMat() {
    // the first 150 bytes of int32.mat: the header and part of the matrix
    assertEquals("$Failed", importMat("truncated.mat"));
    assertEquals("$Failed", importMat("notMat.mat"));
  }

  /** Complex arrays keep their imaginary parts, for double, single and integer classes. */
  @Test
  public void testComplexMat() {
    // [1+2i 3; -0.5i 4-1.5i]
    assertEquals("{{1.0+I*2.0,3.0},{I*(-0.5),4.0+I*(-1.5)}}", importMat("complexDouble.mat"));
    // single([0.5+0.25i -2])
    assertEquals("{{0.5+I*0.25,-2.0}}", importMat("complexSingle.mat"));
    // int16([3-4i 7])
    assertEquals("{{3-I*4,7}}", importMat("complexInt16.mat"));
    // 2x1x2: (1,1,1) = 1+i, (2,1,2) = 2-3i
    assertEquals("{{{1.0+I*1.0,0.0}},{{0.0,2.0+I*(-3.0)}}}", importMat("complex3D.mat"));
  }

  private static String importMat(String resourceName, String element) throws IOException {
    return importMatExpr(resourceName, element).toString();
  }

  private static IExpr importMatExpr(String resourceName, String element) throws IOException {
    try (InputStream inputStream =
        ImportTest.class.getResourceAsStream("/io/mat/" + resourceName)) {
      return Mat5Symja.importMAT(inputStream, resourceName, element);
    }
  }

  /** Import(path, format) through the evaluator, with the file system enabled. */
  private static String evalImport(String resourceName, IExpr format) {
    String path =
        new File(ImportTest.class.getResource("/io/mat/" + resourceName).getFile())
            .getAbsolutePath();
    boolean fileSystemEnabled = Config.FILESYSTEM_ENABLED;
    try {
      Config.FILESYSTEM_ENABLED = true;
      return S.Import.of(EvalEngine.get(), F.stringx(path), format).toString();
    } finally {
      Config.FILESYSTEM_ENABLED = fileSystemEnabled;
    }
  }

  /**
   * Import(file, {"MAT", element}) and Import(file, element) reach the MAT reader with the
   * element; a bare element that is no MAT element is still read as a format name.
   */
  @Test
  public void testMatElementThroughImport() {
    assertEquals("{alpha,beta}",
        evalImport("multiVar.mat", F.List(F.stringx("MAT"), F.stringx("Labels"))));
    assertEquals("{alpha,beta}", evalImport("multiVar.mat", F.stringx("Labels")));
    assertEquals("{alpha->{{1.5,2.0}},beta->{{3},{-4}}}",
        evalImport("multiVar.mat", F.stringx("LabeledData")));
    assertEquals("{{{1.5,2.0}},{{3},{-4}}}", evalImport("multiVar.mat", F.stringx("MAT")));
  }

  /**
   * A file with several variables imports all numeric arrays in file order; the character array
   * between them is skipped.
   */
  @Test
  public void testMultiVariableMat() throws IOException {
    // alpha = [1.5 2]; note = 'hi'; beta = int32([3; -4])
    assertEquals("{{{1.5,2.0}},{{3},{-4}}}", importMat("multiVar.mat"));
    assertEquals("{{{1.5,2.0}},{{3},{-4}}}", importMat("multiVar.mat", "Data"));
    assertEquals("{alpha,beta}", importMat("multiVar.mat", "Labels"));
    // OutputForm prints strings without quotes: check they are strings, not symbols
    IAST labels = (IAST) importMatExpr("multiVar.mat", "Labels");
    assertTrue(labels.forAll((IExpr x) -> x.isString()), labels.fullFormString());
    IAST rules = (IAST) importMatExpr("multiVar.mat", "LabeledData");
    assertTrue(rules.forAll((IExpr rule) -> rule.isRuleAST() && rule.first().isString()),
        rules.fullFormString());
    assertEquals("{alpha->{{1.5,2.0}},beta->{{3},{-4}}}",
        importMat("multiVar.mat", "LabeledData"));
    assertEquals("NIL", importMat("multiVar.mat", "Comments"));
  }

  /** With one variable the default element is the array itself, "Data" is still a list. */
  @Test
  public void testSingleVariableMatElements() throws IOException {
    assertEquals("{{0,7,255}}", importMat("uint8.mat", ""));
    assertEquals("{{{0,7,255}}}", importMat("uint8.mat", "Data"));
    assertEquals("{u8->{{0,7,255}}}", importMat("uint8.mat", "LabeledData"));
  }

  /** A file without a numeric array has no default import, but empty lists for the elements. */
  @Test
  public void testNoMatrixMat() throws IOException {
    assertEquals("NIL", importMat("noMatrix.mat"));
    assertEquals("{}", importMat("noMatrix.mat", "Data"));
    assertEquals("{}", importMat("noMatrix.mat", "LabeledData"));
  }

  /** Empty double arrays import as empty lists instead of failing the whole file. */
  @Test
  public void testEmptyMat() throws IOException {
    // e = zeros(0, 0); z = zeros(2, 0)
    assertEquals("{e->{},z->{{},{}}}", importMat("emptyDouble.mat", "LabeledData"));
  }

  /** Import(file, {"MAT", element}) is accepted. */
  @Test
  public void testMatImportSpec() {
    Extension.ImportSpec spec = Extension.importSpec(F.List(F.stringx("MAT"), F.stringx("Labels")));
    assertNotNull(spec);
    assertEquals(Extension.MAT, spec.format);
    assertEquals("Labels", spec.element);
  }

  /**
   * The JSON formats read the file the name was resolved to. They used to open the name as a URL,
   * which could not read a plain file name and, given a <code>file:</code> address, read past the
   * directory a session is confined to.
   */
  @Test
  public void testJSONStaysInsideTheSandbox(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root)
      throws Exception {
    java.nio.file.Path confined = root.resolve("session");
    java.nio.file.Files.createDirectories(confined);
    java.nio.file.Files.writeString(confined.resolve("inside.json"), "{\"where\": \"inside\"}");
    java.nio.file.Path outside = root.resolve("outside.json");
    java.nio.file.Files.writeString(outside, "{\"where\": \"outside\"}");

    EvalEngine previous = EvalEngine.get();
    EvalEngine engine = new EvalEngine(false);
    engine.setFileSandboxRoot(confined);
    engine.setFileSystemEnabled(true);
    EvalEngine.set(engine);
    try {
      IExpr inside =
          Import.importFromPath(F.stringx("inside.json"), Extension.JSON, null, engine);
      assertEquals("{where->inside}", inside.toString());
      for (Extension format : new Extension[] {Extension.JSON, Extension.RAWJSON,
          Extension.EXPRESSIONJSON}) {
        IExpr escaped = Import.importFromPath(F.stringx(outside.toUri().toString()), format, null,
            engine);
        assertEquals(false, String.valueOf(escaped).contains("outside"), format + ": " + escaped);
      }
    } finally {
      EvalEngine.set(previous);
    }
  }
}
