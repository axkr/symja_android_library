package org.matheclipse.dataset.io;

import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IReal;
import tech.tablesaw.api.Table;
import tech.tablesaw.columns.Column;

/**
 * Writes a table into the only sheet of a new XLSX workbook.
 *
 * <p>
 * Real numbers, strings, <code>True</code>, <code>False</code> and dates become cells of the same
 * kind. A missing value is an empty cell, and every other expression is written as its text.
 */
final class XlsxTableWriter {

  private static final String SHEET_NAME = "Sheet1";

  /** A cell holds a double: an integer beyond this limit would lose digits. */
  private static final long MAX_EXACT_INTEGER = 1L << 53;

  /** Column widths in characters. */
  private static final int DATE_WIDTH = 12;

  private static final int DATE_TIME_WIDTH = 20;

  private final XSSFWorkbook workbook;

  private final Sheet sheet;

  private final CellStyle dateStyle;

  private final CellStyle dateTimeStyle;

  private XlsxTableWriter(XSSFWorkbook workbook) {
    this.workbook = workbook;
    this.sheet = workbook.createSheet(SHEET_NAME);
    this.dateStyle = style("yyyy-mm-dd");
    this.dateTimeStyle = style("yyyy-mm-dd hh:mm:ss");
  }

  /** Write the rows of <code>table</code> below a row with the column names. */
  static void write(Table table, OutputStream out) throws IOException {
    try (XSSFWorkbook workbook = new XSSFWorkbook()) {
      new XlsxTableWriter(workbook).table(table);
      workbook.write(out);
    }
  }

  /** Write each element of <code>rows</code> as a row. An element which is no list is one cell. */
  static void write(IAST rows, OutputStream out) throws IOException {
    try (XSSFWorkbook workbook = new XSSFWorkbook()) {
      new XlsxTableWriter(workbook).rows(rows);
      workbook.write(out);
    }
  }

  private CellStyle style(String format) {
    CellStyle style = workbook.createCellStyle();
    style.setDataFormat(workbook.createDataFormat().getFormat(format));
    return style;
  }

  private void table(Table table) {
    EvalEngine engine = EvalEngine.get();
    Row header = sheet.createRow(0);
    for (int c = 0; c < table.columnCount(); c++) {
      header.createCell(c).setCellValue(table.column(c).name());
    }
    for (int r = 0; r < table.rowCount(); r++) {
      engine.checkTimeLimit();
      // a row of missing values is left out of the sheet: an empty one would end the table
      Row row = null;
      for (int c = 0; c < table.columnCount(); c++) {
        Column<?> column = table.column(c);
        if (!column.isMissing(r) && !isMissing(column.get(r))) {
          if (row == null) {
            row = sheet.createRow(r + 1);
          }
          setValue(row, c, column.get(r));
        }
      }
    }
  }

  private void rows(IAST rows) {
    EvalEngine engine = EvalEngine.get();
    for (int r = 1; r < rows.size(); r++) {
      engine.checkTimeLimit();
      Row row = sheet.createRow(r - 1);
      IExpr element = rows.get(r);
      if (element.isList()) {
        IAST cells = (IAST) element;
        for (int c = 1; c < cells.size(); c++) {
          setExpr(row, c - 1, cells.get(c));
        }
      } else {
        setExpr(row, 0, element);
      }
    }
  }

  private static boolean isMissing(Object value) {
    return value == S.Null || value instanceof IExpr && ((IExpr) value).isAST(S.Missing);
  }

  /** Write the value of a typed column. */
  private void setValue(Row row, int c, Object value) {
    if (value instanceof IExpr) {
      setExpr(row, c, (IExpr) value);
    } else if (value instanceof Boolean) {
      row.createCell(c).setCellValue((Boolean) value);
    } else if (value instanceof Long) {
      setInteger(row, c, (Long) value);
    } else if (value instanceof Float) {
      // by its digits: 0.1f is the number 0.1, not 0.10000000149011612
      row.createCell(c).setCellValue(Double.parseDouble(value.toString()));
    } else if (value instanceof Number) {
      setReal(row, c, ((Number) value).doubleValue(), value);
    } else if (value instanceof LocalDate) {
      setDate(row, c, ((LocalDate) value).atStartOfDay(), value);
    } else if (value instanceof LocalDateTime) {
      setDate(row, c, (LocalDateTime) value, value);
    } else if (value instanceof Instant) {
      setDate(row, c, LocalDateTime.ofInstant((Instant) value, ZoneOffset.UTC), value);
    } else {
      setText(row, c, value);
    }
  }

  private void setExpr(Row row, int c, IExpr value) {
    if (isMissing(value)) {
      return;
    }
    if (value.isTrue() || value.isFalse()) {
      row.createCell(c).setCellValue(value.isTrue());
    } else if (value.isInteger()) {
      long n = value.toLongDefault();
      if (n == Config.INVALID_LONG) {
        setText(row, c, value);
      } else {
        setInteger(row, c, n);
      }
    } else if (value instanceof IReal) {
      setReal(row, c, ((IReal) value).doubleValue(), value);
    } else if (value instanceof DateObjectExpr) {
      setDate(row, c, ((DateObjectExpr) value).toData(), value);
    } else {
      setText(row, c, value);
    }
  }

  private void setInteger(Row row, int c, long value) {
    if (Math.abs(value) <= MAX_EXACT_INTEGER) {
      row.createCell(c).setCellValue(value);
    } else {
      setText(row, c, value);
    }
  }

  private void setReal(Row row, int c, double value, Object original) {
    if (Double.isFinite(value)) {
      row.createCell(c).setCellValue(value);
    } else {
      setText(row, c, original);
    }
  }

  /** Write a date. The calendar of a workbook begins in 1900, an earlier date is written as text. */
  private void setDate(Row row, int c, LocalDateTime date, Object original) {
    if (date.getYear() < 1900 || !DateUtil.isValidExcelDate(DateUtil.getExcelDate(date))) {
      setText(row, c, original);
      return;
    }
    Cell cell = row.createCell(c);
    cell.setCellValue(date);
    boolean isDay = date.toLocalTime().equals(LocalTime.MIDNIGHT);
    cell.setCellStyle(isDay ? dateStyle : dateTimeStyle);
    // a date which doesn't fit is shown as ####; autoSizeColumn would need the fonts of AWT
    int width = (isDay ? DATE_WIDTH : DATE_TIME_WIDTH) * 256;
    if (sheet.getColumnWidth(c) < width) {
      sheet.setColumnWidth(c, width);
    }
  }

  private static void setText(Row row, int c, Object value) {
    row.createCell(c).setCellValue(value.toString());
  }
}
