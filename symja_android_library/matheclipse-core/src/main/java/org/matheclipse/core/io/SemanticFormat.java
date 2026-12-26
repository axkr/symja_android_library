package org.matheclipse.core.io;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The reader and writer <code>Import</code>, <code>ImportString</code>, <code>Export</code> and
 * <code>ExportString</code> use for RDF graphs, SPARQL queries and OpenMath objects.
 *
 * <p>
 * <code>matheclipse-core</code> must not depend on <code>matheclipse-semantic</code>, so the
 * dependency is inverted: <code>SemanticInit.init()</code> installs an implementation here. While
 * none is installed, the formats can't be read or written.
 */
public interface SemanticFormat {

  /**
   * Read the text of a graph or an object.
   *
   * @return {@link F#NIL} if there is no reader for the format
   * @throws java.io.IOException if the text can't be read in the format; the message says why
   */
  @AllowNIL
  IExpr importText(String text, Extension format, EvalEngine engine) throws java.io.IOException;

  /**
   * The text of an expression in the format.
   *
   * @param options a list of rules
   * @return <code>null</code> if <code>expr</code> can't be written in the format
   */
  String exportText(IExpr expr, Extension format, IAST options, EvalEngine engine);

  /** Whether the format is one which the installed implementation reads or writes. */
  static boolean isSemanticFormat(Extension format) {
    return name(format) != null;
  }

  /** The name of the format as it is written in <code>Import</code>, or <code>null</code>. */
  static String name(Extension format) {
    switch (format) {
      case JSONLD:
        return "JSONLD";
      case NQUADS:
        return "NQuads";
      case NTRIPLES:
        return "NTriples";
      case OPENMATH:
        return "OpenMath";
      case RDFXML:
        return "RDFXML";
      case SPARQLQUERY:
        return "SPARQLQuery";
      case TRIG:
        return "TriG";
      case TURTLE:
        return "Turtle";
      default:
        return null;
    }
  }

  /** Whether the format is one for RDF graphs. */
  static boolean isGraphFormat(Extension format) {
    return isSemanticFormat(format) && format != Extension.OPENMATH
        && format != Extension.SPARQLQUERY;
  }

  /** Install the reader and writer. Called from the init class of the module. */
  static void install(SemanticFormat format) {
    SemanticFormatHolder.instance = format;
  }

  /**
   * {@link #importText(String, Extension, EvalEngine)} of the installed implementation.
   *
   * @param caller the function which reports a failure
   * @return <code>$Failed</code>, after a message, if the text can't be read
   */
  static IExpr read(ISymbol caller, String text, Extension format, EvalEngine engine) {
    SemanticFormat installed = SemanticFormatHolder.instance;
    if (installed != null) {
      try {
        IExpr result = installed.importText(text, format, engine);
        if (result.isPresent()) {
          return result;
        }
      } catch (java.io.IOException ex) {
        // Cannot read the data as `1` format: `2`
        Errors.printMessage(caller, "fmtpars",
            F.list(F.stringx(name(format)), F.stringx(String.valueOf(ex.getMessage()))), engine);
        return S.$Failed;
      }
    }
    // Cannot import data as `1` format.
    Errors.printMessage(caller, "fmterr", F.list(F.stringx(name(format))), engine);
    return S.$Failed;
  }

  /** Read the bytes of a file, see {@link #read(ISymbol, String, Extension, EvalEngine)}. */
  static IExpr read(ISymbol caller, byte[] bytes, Extension format, EvalEngine engine) {
    String text;
    try {
      text = decode(bytes, format);
    } catch (java.io.IOException | IllegalArgumentException ex) {
      // Cannot read the data as `1` format: `2`
      Errors.printMessage(caller, "fmtpars",
          F.list(F.stringx(name(format)), F.stringx(String.valueOf(ex.getMessage()))), engine);
      return S.$Failed;
    }
    return read(caller, text, format, engine);
  }

  /**
   * The text of a file: UTF-8, or for a format in XML the encoding which its first bytes or its
   * declaration name.
   *
   * @throws IllegalArgumentException if the encoding isn't known
   */
  private static String decode(byte[] bytes, Extension format)
      throws java.nio.charset.CharacterCodingException {
    Charset charset = StandardCharsets.UTF_8;
    if (format == Extension.RDFXML || format == Extension.OPENMATH) {
      int first = bytes.length < 2 ? 0 : (bytes[0] & 0xFF) << 8 | bytes[1] & 0xFF;
      if (first == 0xFEFF || first == '<') {
        charset = StandardCharsets.UTF_16BE;
      } else if (first == 0xFFFE || first == '<' << 8) {
        charset = StandardCharsets.UTF_16LE;
      } else {
        Matcher declaration = SemanticFormatHolder.XML_ENCODING.matcher(
            new String(bytes, 0, Math.min(bytes.length, 200), StandardCharsets.ISO_8859_1));
        // a declaration which can be read like this isn't in UTF-16
        if (declaration.lookingAt()
            && !declaration.group(1).toUpperCase(Locale.ROOT).startsWith("UTF-16")) {
          charset = Charset.forName(declaration.group(1));
        }
      }
    }
    return charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
  }

  /** {@link #exportText(IExpr, Extension, IAST, EvalEngine)} of the installed implementation. */
  static String write(IExpr expr, Extension format, IAST options, EvalEngine engine) {
    SemanticFormat installed = SemanticFormatHolder.instance;
    return installed == null ? null : installed.exportText(expr, format, options, engine);
  }
}


/** The installed format, <code>null</code> without <code>matheclipse-semantic</code>. */
final class SemanticFormatHolder {
  static volatile SemanticFormat instance;

  /** The encoding in the declaration of an XML text. */
  static final Pattern XML_ENCODING =
      Pattern.compile("<\\?xml\\s[^>]*?\\sencoding\\s*=\\s*[\"']([^\"']+)[\"']");

  private SemanticFormatHolder() {}
}
