package org.matheclipse.dataset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;

/**
 * Reading a workbook with the <code>Import</code> of <code>matheclipse-core</code>, which the
 * console uses: <code>matheclipse-io</code> isn't on the classpath of this module.
 */
public class XlsxImportTest {

  @TempDir
  Path directory;

  @BeforeEach
  public void setUp() throws Exception {
    Config.FILESYSTEM_ENABLED = true;
    F.initSymja();
    DatasetInit.init();
    F.await();
  }

  private static String eval(String input) {
    return EvalEngine.get().evaluate(input).toString();
  }

  private static String name(Path file) {
    return "\"" + file.toString().replace("\\", "/") + "\"";
  }

  private Path workbook() throws IOException {
    Path file = directory.resolve("towns.xlsx");
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        OutputStream out = Files.newOutputStream(file)) {
      XSSFSheet sheet = workbook.createSheet("towns");
      XSSFRow header = sheet.createRow(0);
      header.createCell(0).setCellValue("town");
      header.createCell(1).setCellValue("height");
      XSSFRow row = sheet.createRow(1);
      row.createCell(0).setCellValue("Alm");
      row.createCell(1).setCellValue(1210.5);
      row = sheet.createRow(2);
      row.createCell(0).setCellValue("See");
      row.createCell(1).setCellValue(430.25);
      workbook.write(out);
    }
    return file;
  }

  @Test
  public void testImportWorkbook() throws IOException {
    String file = name(workbook());
    String rows = "{<|town->Alm,height->1210.5|>,<|town->See,height->430.25|>}";
    assertEquals(rows, eval("Normal(Import(" + file + "))"));
    assertEquals(rows, eval("Normal(Import(" + file + ", \"XLSX\"))"));
    assertEquals(rows, eval("Normal(Import(" + file + ", \"Dataset\"))"));
    assertEquals(rows, eval("Normal(SemanticImport(" + file + "))"));
  }

  @Test
  public void testFileIsNoWorkbook() throws IOException {
    Path file = directory.resolve("broken.xlsx");
    Files.writeString(file, "no workbook");
    assertEquals("$Failed", eval("Import(" + name(file) + ")"));
  }
}
