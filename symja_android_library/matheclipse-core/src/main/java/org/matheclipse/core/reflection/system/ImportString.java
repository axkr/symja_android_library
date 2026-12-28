package org.matheclipse.core.reflection.system;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.convert.ExpressionJSONConvert;
import org.matheclipse.core.convert.JSONConvert;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.PackageUtil;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.io.BioSequenceFormat;
import org.matheclipse.core.io.Extension;
import org.matheclipse.core.io.Graph6Format;
import org.matheclipse.core.io.ImageFormatIO;
import org.matheclipse.core.io.MatrixMarketFormat;
import org.matheclipse.core.io.SemanticFormat;
import org.matheclipse.core.io.SystemModelFormat;
import org.matheclipse.core.io.TableFormatIO;
import org.matheclipse.core.io.TextEncoding;
import org.matheclipse.parser.client.SyntaxError;

/** Import some data from a given string. */
public class ImportString extends AbstractEvaluator {

  public ImportString() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (!(ast.arg1() instanceof IStringX)) {
      return F.NIL;
    }

    String str1 = ast.arg1().toString();
    Extension format = Extension.TXT;
    String element = "";

    if (ast.size() > 2) {
      Extension.ImportSpec spec = Extension.importSpec(ast.arg2());
      if (spec == null) {
        return F.NIL;
      }
      format = spec.format;
      element = spec.element;
    }
    if (ExportString.isByteText(format)) {
      // a text format is read as the bytes of its file, a character for each: what ExportString
      // gives
      str1 = TextEncoding.fromByteCharacters(str1);
    }
    return importString(str1, format, element, engine);
  }

  /**
   * The first argument of <code>ImportString[data, format]</code> for a <code>text</code>: the
   * text itself, or for a format which is read as bytes the bytes of its UTF-8 encoding, a
   * character for each.
   */
  public static IStringX argument(String text, IExpr format) {
    Extension.ImportSpec spec = Extension.importSpec(format);
    return F.stringx(
        spec != null && ExportString.isByteText(spec.format) ? TextEncoding.toByteCharacters(text)
            : text);
  }

  /**
   * Import data from a string.
   *
   * @param str1 the data
   * @param format the format of the data
   * @param element the element of the format to import, or <code>""</code> for its default
   * @param engine
   * @return {@link F#NIL} if the data cannot be imported in this format
   */
  public static IExpr importString(String str1, Extension format, String element,
      EvalEngine engine) {
    try {
      if (SemanticFormat.isSemanticFormat(format)) {
        return SemanticFormat.read(S.ImportString, str1, format, engine);
      }
      switch (format) {
        case M:
          // Convert and evaluate statements one at a time: Begin/BeginPackage can change the
          // context in which symbols in subsequent statements must be created.
          return PackageUtil.evaluatePackage(PackageUtil.parseReader(str1, engine), engine);
        case GRAPH6:
          return Graph6Format.importString(str1, element.isEmpty() ? "Graph" : element, engine);
        case MTX:
          return MatrixMarketFormat.importString(str1, S.ImportString, engine);
        case BASE64:
          return ofBytes(Base64.getDecoder().decode(str1));
        case JSON:
          return JSONConvert.importJSON(str1, false);
        case EXPRESSIONJSON:
          return ExpressionJSONConvert.importExpressionJSON(str1);
        case CSV:
        case TSV:
          // a Dataset when matheclipse-dataset is on the classpath, and nothing at all without it -
          // ImportString never handled CSV before, so there is no older shape to fall back to. Note
          // that TABLE below deliberately stays a nested list.
          TableFormatIO tableFormatIO = TableFormatIO.get();
          if (tableFormatIO != null && tableFormatIO.canImport(format)) {
            return tableFormatIO.importTable(str1, format, F.NIL);
          }
          return F.NIL;
        case TABLE:
          return Convert.fromTable(new StringReader(str1));
        case RAWJSON:
          return JSONConvert.importJSON(str1, true);
        case MO:
          IExpr model = SystemModelFormat.read(str1, engine);
          if (model.isPresent()) {
            return model;
          }
          // Cannot import data as `1` format.
          Errors.printMessage(S.ImportString, "fmterr", F.list(F.stringx("MO")), engine);
          return S.$Failed;
        case FASTA:
        case GENBANK:
        case MMCIF:
        case PDB:
          // read by matheclipse-bio, if it is on the classpath
          BioSequenceFormat bio = BioSequenceFormat.get();
          if (bio == null) {
            return F.NIL;
          }
          return format == Extension.FASTA ? bio.importFASTA(str1, element)
              : format == Extension.GENBANK ? bio.importGenBank(str1)
                  : bio.importStructure(str1, format == Extension.PDB, element, S.ImportString,
                      engine);
        case XML:
          return org.matheclipse.core.convert.XMLConvert.importXML(str1);
        case STRING:
          // the characters as they are
          return F.stringx(str1);
        case TXT:
          return ofText(str1, engine);
        default:
          if (ImageFormatIO.isImportFormat(format)) {
            // the string holds the picture file, a character for each byte
            IExpr picture =
                ImageFormatIO.fromBytes(str1.getBytes(StandardCharsets.ISO_8859_1), format);
            if (picture.isPresent()) {
              return picture;
            }
            // Cannot import data as `1` format.
            Errors.printMessage(S.ImportString, "fmterr", F.list(F.stringx(format.toString())),
                engine);
            return S.$Failed;
          }
      }

    } catch (SyntaxError se) {
      Errors.printMessage(S.ImportString, se, engine);
    } catch (IOException jpe) {
      Errors.printMessage(S.ImportString, jpe, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      Errors.printMessage(S.ImportString, rex, engine);
    }
    return F.NIL;
  }

  /** The content of a file without a format: the picture its first bytes announce, or its text. */
  private static IExpr ofBytes(byte[] bytes) {
    Extension pictureFormat = ImageFormatIO.formatOf(bytes);
    if (pictureFormat != null) {
      IExpr picture = ImageFormatIO.fromBytes(bytes, pictureFormat);
      if (picture.isPresent()) {
        return picture;
      }
    }
    return F.stringx(new String(bytes, StandardCharsets.UTF_8));
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_2;
  }

  /**
   * Get plain text from file
   *
   * @param str
   * @param engine
   * @return
   */
  public static IExpr ofText(String str, EvalEngine engine) {
    return F.stringx(str);
  }
}
