package org.matheclipse.core.io;

import java.util.List;
import java.util.Locale;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.interfaces.IExpr;

/**
 * File extensions format.
 *
 * <p>
 * See Symja's <code>Import()</code> and <code>Export()</code> functions.
 */
public enum Extension {
  /** Base64 encoding, decoding */
  BASE64,
  /** uncompressed loss-less image format, no alpha channel */
  BMP, //
  /** Windows icon image format */
  ICO, //
  /** table */
  CSV, //
  /** Data */
  DAT, //
  /** graph (theory) format */
  DOT, //
  /** ExpressionJSON */
  EXPRESSIONJSON, //
  /** FASTA biomolecular sequence format */
  FASTA, //
  /** GenBank biomolecular sequence format */
  GENBANK, //
  /** animation format */
  GIF, //
  /** graph (theory) format */
  GRAPHML, //
  /** undirected graphs as printable ASCII adjacency bit vectors, one graph per line */
  GRAPH6, //
  /** compressed version of another format, for instance csv.gz */
  GZ, //
  /** compressed, lossy image format */
  JPEG, //
  /** JSON */
  JSON, //
  /** RDF graph as JSON for linked data */
  JSONLD, //
  /** Mathematica *.m file */
  M, //
  /** MATLAB *.mat file */
  MAT, //
  /** The atoms of a biomolecule in space, macromolecular crystallographic information file */
  MMCIF, //
  /** Modelica model */
  MO, //
  /** Matrix Market exchange format of sparse and dense matrices */
  MTX, //
  /** RDF dataset, one quad per line */
  NQUADS, //
  /** RDF graph, one triple per line */
  NTRIPLES, //
  /** OpenMath object in the XML encoding */
  OPENMATH, //
  /** The atoms of a biomolecule in space, protein data bank */
  PDB, //
  /** Portable Any/Bit/Gray/Pixmap image formats */
  PNM, //
  /** compressed image format with alpha channel */
  PNG, //
  /** Adobe Photoshop image format */
  PSD, //
  /** RawJSON */
  RAWJSON, //
  /** RDF graph in the XML syntax, also the usual form of an OWL ontology */
  RDFXML, //
  /** text of a SPARQL query or update */
  SPARQLQUERY, //
  /** text format */
  STRING,
  /** structured vector graphics format */
  SVG,
  /** table format */
  TABLE,
  /** Truevision TGA image format */
  TGA, //
  /** loss-less image format with several compression schemes */
  TIFF, //
  /** RDF dataset with named graphs in the Turtle syntax */
  TRIG, //
  /** Tab-Separated Values */
  TSV, //
  /** RDF graph in the Turtle syntax */
  TURTLE, //
  /** plain text format */
  TXT,
  /** compressed image format from Google */
  WEBP, //
  /** WXF format */
  WXF,
  /** XML text, imported as symbolic XML */
  XML,
  /**
   * Excel workbook. Read only - the vendored Tablesaw fork in <code>matheclipse-dataset</code> has
   * an <code>XlsxReader</code> but no writer.
   */
  XLSX, //
  /** ZIP archive: several files in one, which is how a paclet is shipped */
  ZIP;

  /** Whether a file with this extension, or with an alias such as <code>ttl</code>, can be read. */
  public static boolean isAllowedExtension(String extensionString) {
    try {
      importAliasOrValueOf(extensionString.toUpperCase(Locale.US));
      return true;
    } catch (IllegalArgumentException unknown) {
      return false;
    }
  }

  /**
   * The format of an upper case extension: the common aliases <code>JPG, TIF, PBM, PGM, PPM, CIF,
   * ENT, XLS, TTL, NT, NQ, RDF, OWL, OM, RQ, RU</code> map to their format, every other name to the
   * constant of the same name.
   *
   * @param ucExtension the upper case extension
   * @return the format
   * @throws IllegalArgumentException if there is no format of this name
   */
  private static Extension aliasOrValueOf(String ucExtension) {
    switch (ucExtension) {
      case "JPG":
        return JPEG;
      case "TIF":
        return TIFF;
      case "PBM":
      case "PGM":
      case "PPM":
        return PNM;
      case "CIF":
        return MMCIF;
      case "ENT":
        return PDB;
      case "XLS":
        return XLSX;
      case "MATRIXMARKET":
        return MTX;
      case "TTL":
        return TURTLE;
      case "NT":
        return NTRIPLES;
      case "NQ":
        return NQUADS;
      case "RDF":
      case "OWL":
        return RDFXML;
      case "OM":
        return OPENMATH;
      case "RQ":
      case "RU":
      case "SPARQLUPDATE":
        return SPARQLQUERY;
      default:
        return valueOf(ucExtension);
    }
  }

  /**
   * The format to import an upper case extension with: {@link #aliasOrValueOf(String)}, and
   * <code>WL</code> source files are read like <code>M</code> files. This alias is for import only,
   * because <code>Export</code> has no writer for source files.
   */
  private static Extension importAliasOrValueOf(String ucExtension) {
    return ucExtension.equals("WL") ? M : aliasOrValueOf(ucExtension);
  }

  /**
   * Determine <code>Extension</code> format from the filename's extension. If no <code>Extension
   * </code> can be determined return <code>DAT</code>.
   *
   * @param filename
   * @return
   */
  public static Extension exportFilename(String filename) {
    try {
      int pos = filename.lastIndexOf('.');
      if (pos >= 1) {
        String ucExtension = filename.substring(pos + 1).toUpperCase(Locale.US);
        if (ucExtension.equals("DATA")) {
          return DAT;
        }
        return aliasOrValueOf(ucExtension);
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return DAT;
  }

  /**
   * Determine <code>Extension</code> format from the extension string. If no <code>Extension</code>
   * can be determined return <code>DAT</code>.
   *
   * @param extensionString
   * @return
   */
  public static Extension exportExtension(String extensionString) {
    try {
      if (extensionString.equals("ExpressionJSON")) {
        return EXPRESSIONJSON;
      }
      String ucExtension = extensionString.toUpperCase(Locale.US);
      if (ucExtension.equals("DATA")) {
        return DAT;
      }
      if (ucExtension.equals("TEXT")) {
        // "Text" is what the script language calls this format; TXT is the file name it uses
        return TXT;
      }
      return aliasOrValueOf(ucExtension);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return DAT;
  }

  /**
   * Determine <code>Extension</code> format from the filename's extension. If no <code>Extension
   * </code> can be determined return <code>STRING</code>.
   *
   * @param filename
   * @return
   */
  public static Extension importFilename(String filename) {
    try {
      int pos = filename.lastIndexOf('.');
      if (pos >= 1) {
        String extensionString = filename.substring(pos + 1).toUpperCase(Locale.US);
        if (extensionString.equals("TEXT")) {
          return TXT;
        }
        if (extensionString.equals("JSON")) {
          return JSON;
        }
        if (extensionString.equals("G6")) {
          return GRAPH6;
        }
        return importAliasOrValueOf(extensionString);
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return STRING;
  }

  /** The elements of <code>Import(file, {"MAT", element})</code>. */
  public static final List<String> MAT_ELEMENTS = List.of("Data", "LabeledData", "Labels");

  /**
   * <code>true</code> if <code>format</code> has an element <code>name</code>, so that
   * <code>Import(file, name)</code> imports that element of a file in this format.
   */
  public static boolean hasElement(Extension format, String name) {
    switch (format) {
      case GRAPH6:
        return Graph6Format.isElement(name);
      case MAT:
        return MAT_ELEMENTS.contains(name);
      case FASTA:
        return name.equals("Elements") || BioSequenceFormat.FASTA_ELEMENTS.contains(name);
      case MMCIF:
      case PDB:
        return name.equals("Elements") || BioSequenceFormat.STRUCTURE_ELEMENTS.contains(name);
      default:
        return false;
    }
  }

  /** The extension of a file name without the dot, <code>""</code> if it has none. */
  public static String ofFilename(String filename) {
    int pos = filename.lastIndexOf('.');
    return pos >= 1 && filename.indexOf('/', pos) < 0 && filename.indexOf('\\', pos) < 0
        ? filename.substring(pos + 1)
        : "";
  }

  /**
   * Whether the format argument of <code>Import</code> asks for the <code>Dataset</code> of a file:
   * <code>"Dataset"</code> or <code>{"format", "Dataset"}</code>.
   */
  public static boolean isDatasetElement(IExpr formatArg) {
    IExpr element = formatArg.isList2() ? formatArg.second() : formatArg;
    return element.isString() && element.toString().equals("Dataset");
  }

  /**
   * The format to read a file with, if a format argument with {@link #isDatasetElement(IExpr)} is
   * given: the format named there or else the one of the file name.
   */
  public static Extension importDatasetFormat(IExpr formatArg, String filename) {
    Extension format = formatArg.isList2() ? importExtension(formatArg.first().toString())
        : importFilename(filename);
    // the rows of a dataset are associations, which the RawJSON reader gives
    return format == JSON ? RAWJSON : format;
  }

  /** A format argument of <code>Import</code> or <code>ImportString</code>. */
  public static final class ImportSpec {
    public final Extension format;

    /** The element of the format to import, <code>""</code> for its default element. */
    public final String element;

    private ImportSpec(Extension format, String element) {
      this.format = format;
      this.element = element;
    }
  }

  /**
   * The format and the element of a format argument <code>"format"</code> or
   * <code>{"format", "element"}</code> of <code>Import</code> or <code>ImportString</code>.
   *
   * @return <code>null</code> if the argument has another form or the format has no elements
   */
  public static ImportSpec importSpec(IExpr formatArg) {
    String element = "";
    if (formatArg.isList2() && formatArg.first().isString() && formatArg.second().isString()) {
      element = formatArg.second().toString();
      formatArg = formatArg.first();
    }
    if (!formatArg.isString()) {
      return null;
    }
    Extension format = importExtension(formatArg.toString());
    if (!element.isEmpty() && format != GRAPH6 && format != MAT && format != FASTA
        && format != MMCIF && format != PDB) {
      // the other formats have no elements
      return null;
    }
    return new ImportSpec(format, element);
  }

  /**
   * Determine <code>Extension</code> format from the extension string. If no <code>Extension</code>
   * can be determined return <code>STRING</code>.
   *
   * @param extensionString
   * @return
   */
  public static Extension importExtension(String extensionString) {
    try {
      String ucExtension = extensionString.toUpperCase(Locale.US);
      if (ucExtension.equals("G6")) {
        return GRAPH6;
      }
      return importAliasOrValueOf(ucExtension);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    if (extensionString.equals("Text")) {
      return TXT;
    }
    if (extensionString.equals("JPG")) {
      return JPEG;
    }
    return STRING;
  }

  /**
   * @param string
   * @return
   * @throws IllegalArgumentException if given string does not match any known file types
   */
  public static Extension of(String string) {
    return valueOf(string.toUpperCase(Locale.US));
  }
}
