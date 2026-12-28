package org.matheclipse.core.reflection.system;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import javax.imageio.ImageIO;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.graphics.SVGGraphics;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.WL;
import org.matheclipse.core.io.FileSandbox;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IGraphExpr;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.Extension;
import org.matheclipse.core.io.ImageFormatIO;
import org.matheclipse.core.io.ImageFormat;
import org.matheclipse.core.io.SemanticFormat;
import org.matheclipse.core.io.SystemModelFormat;
import org.matheclipse.core.io.TableFormatIO;

/** Export some data from file system. */
public class Export extends AbstractEvaluator {

  public Export() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (Config.isFileSystemEnabled(engine)) {
      if (!(ast.arg1() instanceof IStringX)) {
        return F.NIL;
      }
      IStringX arg1 = (IStringX) ast.arg1();
      File outFile = FileSandbox.resolveWrite(S.Export, arg1.toString(), engine);
      if (outFile == null) {
        return F.NIL;
      }
      String filename = outFile.getPath();
      Extension format = Extension.exportFilename(arg1.toString());
      if (ast.size() == 4) {
        if (!(ast.arg3() instanceof IStringX)) {
          return F.NIL;
        }
        // format = ((IStringX) ast.arg3()).toString();
        format = Extension.exportExtension(ast.arg3().toString());
      }

      IExpr arg2 = ast.arg2();

      if (format.equals(Extension.DAT)) {
        String formatName =
            ast.size() == 4 ? ast.arg3().toString() : Extension.ofFilename(arg1.toString());
        if (!isTextData(formatName, arg2)) {
          // DAT stands for every name without a format of its own. The text of an expression is no
          // file of the format asked for here, so nothing is written.
          // Cannot export data as `1` format.
          Errors.printMessage(S.Export, "expfmt", F.list(F.stringx(formatName)), engine);
          return S.$Failed;
        }
      }

      if (format.equals(Extension.STRING) || format.equals(Extension.TXT)
          || format.equals(Extension.JSON) || format.equals(Extension.RAWJSON)
          || format.equals(Extension.EXPRESSIONJSON) || format.equals(Extension.CSV)
          || format.equals(Extension.TSV) || format.equals(Extension.TABLE)
          || format.equals(Extension.MTX)) {
        // The text formats go through ExportString, which knows them, and the file is written only
        // once there is something to write: the writer below opens the file first and would leave
        // an empty one behind for a format it then finds no handler for.
        IExpr text = ExportString.exportText(
            F.binaryAST2(S.ExportString, arg2, F.stringx(format.toString())), engine);
        if (!text.isString()) {
          return text == S.$Failed ? text : F.NIL;
        }
        try {
          Files.writeString(Path.of(filename), text.toString(), StandardCharsets.UTF_8);
          return arg1;
        } catch (IOException ioe) {
          return Errors.printMessage(S.Export, ioe, engine);
        }
      }

      if (format.equals(Extension.PDB) || format.equals(Extension.MMCIF)) {
        String structure = ExportString.structureText(arg2, format, S.Export, engine);
        if (structure == null) {
          return S.$Failed;
        }
        try {
          Files.writeString(Path.of(filename), structure, StandardCharsets.UTF_8);
          return arg1;
        } catch (IOException ioe) {
          return Errors.printMessage(S.Export, ioe, engine);
        }
      }

      if (format.equals(Extension.XLSX)) {
        String formatName =
            ast.size() == 4 ? ast.arg3().toString() : Extension.ofFilename(arg1.toString());
        return exportWorkbook(arg1, Path.of(filename), arg2, formatName, engine);
      }

      if (SemanticFormat.isSemanticFormat(format)) {
        // a string is the text of the graph already
        String text = arg2.isString() && SemanticFormat.isGraphFormat(format) ? arg2.toString()
            : SemanticFormat.write(arg2, format, F.CEmptyList, engine);
        if (text == null) {
          // Cannot export data as `1` format.
          Errors.printMessage(S.Export, "expfmt", F.list(F.stringx(SemanticFormat.name(format))),
              engine);
          return S.$Failed;
        }
        try {
          Files.writeString(Path.of(filename), text, StandardCharsets.UTF_8);
          return arg1;
        } catch (IOException ioe) {
          return Errors.printMessage(S.Export, ioe, engine);
        }
      }

      if (format.equals(Extension.MO)) {
        Path file = Path.of(filename);
        String source =
            SystemModelFormat.write(arg2, file.getFileName().toString(), engine);
        if (source == null && arg2.isString()) {
          // source code is its own content
          source = arg2.toString();
        }
        if (source == null) {
          // Cannot export data as `1` format.
          Errors.printMessage(S.Export, "expfmt", F.list(F.stringx("MO")), engine);
          return S.$Failed;
        }
        try {
          Files.writeString(file, source, StandardCharsets.UTF_8);
          return arg1;
        } catch (IOException ioe) {
          return Errors.printMessage(S.Export, ioe, engine);
        }
      }

      ImageFormatIO imageFormatIO = ImageFormatIO.get();
      if (imageFormatIO != null && imageFormatIO.canExport(format)) {
        // matheclipse-image is on the classpath, so Export writes whatever javax.imageio has a
        // writer for and accepts an Image object rather than only a matrix of pixel values
        try (OutputStream outputStream = new FileOutputStream(filename)) {
          if (imageFormatIO.exportImage(outputStream, arg2, format)) {
            return arg1;
          }
        } catch (IOException ioe) {
          return Errors.printMessage(S.Export, ioe, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(S.Export, rex, engine);
        }
        // an image format never falls through to the text writer below, which would truncate the
        // file that was just written
        return F.NIL;
      } else if (format.equals(Extension.GIF) || format.equals(Extension.PNG)) {
        // core on its own can still write a matrix of pixel values
        try {
          if (arg2.isAST() && exportImage(filename, (IAST) arg2, format)) {
            return arg1;
          }
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          if (Config.SHOW_STACKTRACE) {
            rex.printStackTrace();
          }
        }
      }

      if (format.equals(Extension.SVG)) {
        // Written here rather than through the text writer below: without this branch the
        // writer creates the file, finds no handler for SVG and leaves it empty.
        String svgString = SVGGraphics.svgDocument(arg2);
        if (svgString == null) {
          // Not a graphic: stay unevaluated, and in particular do not fall through to the
          // text writer, which would leave an empty .svg file behind.
          return F.NIL;
        }
        try (FileWriter writer = new FileWriter(filename)) {
          writer.write(svgString);
          return arg1;
        } catch (IOException ioe) {
          return Errors.printMessage(S.Export, ioe, engine);
        }
      }

      try {
        // each branch opens the file only when it has something to write: an expression which can't
        // be written in the format must not empty a file which exists already
        if (arg2 instanceof IGraphExpr) {
          StringWriter writer = new StringWriter();
          ((IGraphExpr) arg2).graphExport(writer, format);
          Files.writeString(Path.of(filename), writer.toString(), Charset.defaultCharset());
          return arg1;
        }

        if (format.equals(Extension.FASTA)) {
          org.matheclipse.core.io.BioSequenceFormat bio =
              org.matheclipse.core.io.BioSequenceFormat.get();
          if (bio != null) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            if (bio.exportFASTA(out, arg2)) {
              Files.write(Path.of(filename), out.toByteArray());
              return arg1;
            }
          }
        } else if (format.equals(Extension.DAT)) {
          Files.writeString(Path.of(filename), arg2.toString(), Charset.defaultCharset());
          return arg1;
        } else if (format.equals(Extension.MAT)) {
          //
        } else if (format.equals(Extension.WXF)) {
          byte[] bArray = WL.serialize(arg2);
          Files.write(Path.of(filename), bArray);
          return arg1;
        }
      } catch (FileNotFoundException ex) {
        Errors.printMessage(S.Export, ex, engine);
      } catch (IOException ioe) {
        Errors.printMessage(S.Export, ioe, engine);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.Export, rex, engine);
      }
    }
    return F.NIL;
  }

  /**
   * Write an XLSX workbook with the writer <code>matheclipse-dataset</code> installs. The file is
   * written once the workbook is complete, so a failure leaves an existing file as it is.
   *
   * @param formatName the format as it was asked for; the older binary format <code>"XLS"</code> has
   *        no writer
   * @return <code>name</code>, or <code>$Failed</code> with a message
   */
  private static IExpr exportWorkbook(IExpr name, Path file, IExpr data, String formatName,
      EvalEngine engine) {
    try {
      TableFormatIO tableFormatIO = TableFormatIO.get();
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      if (tableFormatIO != null && !formatName.equalsIgnoreCase("XLS")
          && tableFormatIO.exportTable(out, data, Extension.XLSX)) {
        Files.write(file, out.toByteArray());
        return name;
      }
      // Cannot export data as `1` format.
      Errors.printMessage(S.Export, "expfmt", F.list(F.stringx(formatName)), engine);
    } catch (IOException ex) {
      Errors.printMessage(S.Export, ex, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      Errors.printMessage(S.Export, rex, engine);
    }
    return S.$Failed;
  }

  /**
   * Whether the text of <code>data</code> can stand for a file of a format Symja has no writer for.
   * It can't for a picture, unless the file is a plain data file, and never for <code>"PDF"</code>.
   */
  private static boolean isTextData(String formatName, IExpr data) {
    String name = formatName.toUpperCase(Locale.US);
    if (name.equals("PDF")) {
      return false;
    }
    if (name.isEmpty() || name.equals("DAT") || name.equals("DATA")) {
      return true;
    }
    ISymbol head = data.topHead();
    return head != S.Graphics && head != S.Graphics3D && head != S.Image && head != S.Legended;
  }

  /**
   * Write the rows of <code>matrix</code> as lines of cells separated by a tab, without a newline
   * after the last row.
   *
   * @param writer the target
   * @param matrix a matrix
   * @param dims the dimensions of <code>matrix</code>
   */
  static void writeTable(Writer writer, IExpr matrix, int[] dims) throws IOException {
    for (int j = 0; j < dims[0]; j++) {
      if (j > 0) {
        writer.append('\n');
      }
      IAST rowList = (IAST) matrix.getAt(j + 1);
      for (int i = 1; i <= dims[1]; i++) {
        if (i > 1) {
          writer.append('\t');
        }
        writer.append(rowList.get(i).toString());
      }
    }
  }


  public static boolean exportImage(String filename, IAST matrix, Extension format) {
    try (OutputStream outputStream = new FileOutputStream(filename)) {
      return exportImage(outputStream, matrix, format);
    } catch (IOException e) {
      // e.printStackTrace();
    }
    return false;
  }

  public static boolean exportImage(OutputStream outputStream, IAST matrix, Extension format)
      throws IOException {
    BufferedImage intARGB = ImageFormat.toIntARGB(matrix);
    if (intARGB != null) {
      ImageIO.write(intARGB, format.name(), outputStream);
      return true;
    }
    return false;
  }



  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_3;
  }


  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
