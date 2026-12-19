package org.matheclipse.dataset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;

/** <code>Export</code> of a table as an XLSX workbook, checked by reading the file. */
public class XlsxExportTest {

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

  private String name(String file) {
    return "\"" + directory.resolve(file).toString().replace("\\", "/") + "\"";
  }

  @Test
  public void testDataset() {
    String file = name("towns.xlsx");
    String rows = "{<|\"town\"->\"Alm\",\"height\"->1210,\"lake\"->False|>," //
        + "<|\"town\"->\"See\",\"height\"->430,\"lake\"->True|>}";
    assertEquals(eval(file), eval("Export(" + file + ", Dataset(" + rows + "))"));
    assertEquals(eval(rows), eval("Normal(Import(" + file + ")) /. x_Real :> Round(x)"));
  }

  @Test
  public void testCellTypes() throws IOException {
    eval("Export(" + name("cells.xlsx") + ", {{7, 2.5, 3/4, \"=A1\", True, Sin(1), Missing(\"NotAvailable\")}," //
        + "{DateObject({2024,2,29}), DateObject({2024,2,29,13,30,15}), DateObject({1850,1,1}), 2^70}," //
        + "5})");
    try (InputStream in = Files.newInputStream(directory.resolve("cells.xlsx"));
        XSSFWorkbook workbook = new XSSFWorkbook(in)) {
      XSSFSheet sheet = workbook.getSheetAt(0);
      XSSFRow row = sheet.getRow(0);
      assertEquals(7.0, row.getCell(0).getNumericCellValue());
      assertEquals(2.5, row.getCell(1).getNumericCellValue());
      assertEquals(0.75, row.getCell(2).getNumericCellValue());
      // a string stays a string and doesn't become a formula
      assertEquals(CellType.STRING, row.getCell(3).getCellType());
      assertEquals("=A1", row.getCell(3).getStringCellValue());
      assertTrue(row.getCell(4).getBooleanCellValue());
      assertEquals("Sin(1)", row.getCell(5).getStringCellValue());
      assertNull(row.getCell(6));

      row = sheet.getRow(1);
      assertTrue(DateUtil.isCellDateFormatted(row.getCell(0)));
      assertEquals(LocalDateTime.of(2024, 2, 29, 0, 0), row.getCell(0).getLocalDateTimeCellValue());
      assertEquals("yyyy-mm-dd", row.getCell(0).getCellStyle().getDataFormatString());
      assertEquals(LocalDateTime.of(2024, 2, 29, 13, 30, 15),
          row.getCell(1).getLocalDateTimeCellValue());
      // wide enough to show the dates
      assertEquals(12 * 256, sheet.getColumnWidth(0));
      assertEquals(20 * 256, sheet.getColumnWidth(1));
      // the calendar of a workbook begins in 1900, and a number has 53 bits
      assertEquals(CellType.STRING, row.getCell(2).getCellType());
      assertEquals("1180591620717411303424", row.getCell(3).getStringCellValue());

      assertEquals(5.0, sheet.getRow(2).getCell(0).getNumericCellValue());
    }
  }

  @Test
  public void testZeroAndFalseAreNoBlankCells() {
    String file = name("zeros.xlsx");
    eval("Export(" + file + ", {{1,0},{0,0},{0,1}})");
    assertEquals("{{1,0},{0,0},{0,1}}", eval("Round(Values(Normal(Import(" + file + "))))"));
    eval("Export(" + file + ", {{\"a\",\"b\"},{1,True},{0,False},{2,True}})");
    assertEquals("{1,0,2}", eval("Round(Normal(Import(" + file + ")[All, \"a\"]))"));
  }

  @Test
  public void testDatesComeBack() {
    String file = name("dates.xlsx");
    eval("Export(" + file + ", Dataset({<|\"day\"->DateObject({2025,7,14})|>}))");
    assertEquals("{{2025,7,14}}",
        eval("Map(Take(DateList(#),3)&, Normal(Import(" + file + ")[All, \"day\"]))"));
  }

  @Test
  public void testRowsWithMissingValues() {
    String file = name("gaps.xlsx");
    eval("Export(" + file + ", Dataset({<|\"a\"->1,\"b\"->\"u\"|>," //
        + "<|\"a\"->Missing(\"NotAvailable\"),\"b\"->Missing(\"NotAvailable\")|>," //
        + "<|\"a\"->Missing(\"NotAvailable\"),\"b\"->\"v\"|>,<|\"a\"->4,\"b\"->\"w\"|>}))");
    assertEquals("{1,Missing(NotAvailable),Missing(NotAvailable),4}",
        eval("Normal(Import(" + file + ")[All, \"a\"])"));
    assertEquals("{u,Missing(NotAvailable),v,w}",
        eval("Normal(Import(" + file + ")[All, \"b\"])"));
  }

  @Test
  public void testRowNames() {
    String file = name("named.xlsx");
    eval("Export(" + file + ", Dataset(<|\"r\"-><|\"p\"->1,\"q\"->2|>,\"s\"-><|\"p\"->3,\"q\"->4|>|>))");
    assertEquals("<|r-><|p->1,q->2|>,s-><|p->3,q->4|>|>", eval("Normal(Import(" + file + "))"));
  }

  @Test
  public void testListOfAssociations() {
    String file = name("rows.xlsx");
    eval("Export(" + file + ", {<|\"a\"->1,\"b\"->2|>,<|\"a\"->3,\"b\"->4|>})");
    assertEquals("{<|a->1,b->2|>,<|a->3,b->4|>}", eval("Normal(Import(" + file + "))"));
  }

  @Test
  public void testNothingIsWritten() throws IOException {
    Path file = directory.resolve("keep.xlsx");
    Files.writeString(file, "keep");
    assertEquals("$Failed", eval("Export(" + name("keep.xlsx") + ", f(x))"));
    assertEquals("keep", Files.readString(file));
    // the older binary format has no writer
    assertEquals("$Failed", eval("Export(" + name("old.xls") + ", {{1,2}})"));
    assertFalse(Files.exists(directory.resolve("old.xls")));
  }
}
