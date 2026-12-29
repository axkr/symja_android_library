package org.matheclipse.core.io;

import java.io.IOException;
import java.nio.file.Path;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The Modelica reader and writer <code>Import</code>, <code>ImportString</code>,
 * <code>Export</code> and <code>ExportString</code> use for the format <code>"MO"</code>, and the
 * removal of a model by <code>DeleteObject</code>.
 *
 * <p>
 * <code>matheclipse-core</code> must not depend on <code>matheclipse-model</code>, so the
 * dependency is inverted: <code>ModelInit.init()</code> installs an implementation here, as
 * <code>matheclipse-bio</code> does for {@link BioSequenceFormat}. While none is installed, the
 * format can't be read or written.
 */
public interface SystemModelFormat {

  /**
   * Load the model in the source text of a <code>.mo</code> file.
   *
   * @return the <code>SystemModel(name)</code> object, or
   *         {@link org.matheclipse.core.expression.F#NIL} if the text holds no model
   */
  @AllowNIL
  IExpr importModel(String source, EvalEngine engine);

  /**
   * Load the model in a <code>.mo</code> file. The file <code>package.mo</code> stands for the whole
   * folder it is in, with the packages in folders below it.
   *
   * @return the <code>SystemModel(name)</code> object, or
   *         {@link org.matheclipse.core.expression.F#NIL} if the file holds no model
   */
  @AllowNIL
  IExpr importFile(Path file, EvalEngine engine) throws IOException;

  /**
   * The source text of a model.
   *
   * @param fileName the name of the file the text is written to, <code>""</code> for a string. A
   *        model whose name was generated gets the name of its file.
   * @return <code>null</code> if <code>expr</code> is no loaded model
   */
  String exportModel(IExpr expr, String fileName, EvalEngine engine);

  /** Whether <code>expr</code> was a loaded model, which is removed now. */
  boolean deleteModel(IExpr expr, EvalEngine engine);

  /** Install the reader and writer. Called from <code>org.matheclipse.model.ModelInit</code>. */
  static void install(SystemModelFormat format) {
    SystemModelFormatHolder.instance = format;
  }

  /** @return the installed implementation, or <code>null</code> */
  static SystemModelFormat get() {
    return SystemModelFormatHolder.instance;
  }

  /** {@link #importModel(String, EvalEngine)} of the installed implementation. */
  static @AllowNIL IExpr read(String source, EvalEngine engine) {
    SystemModelFormat format = get();
    return format == null ? org.matheclipse.core.expression.F.NIL
        : format.importModel(source, engine);
  }

  /** {@link #importFile(Path, EvalEngine)} of the installed implementation. */
  static @AllowNIL IExpr read(Path file, EvalEngine engine) throws IOException {
    SystemModelFormat format = get();
    return format == null ? org.matheclipse.core.expression.F.NIL
        : format.importFile(file, engine);
  }

  /** {@link #exportModel(IExpr, String, EvalEngine)} of the installed implementation. */
  static String write(IExpr expr, String fileName, EvalEngine engine) {
    SystemModelFormat format = get();
    return format == null ? null : format.exportModel(expr, fileName, engine);
  }
}

/** The installed format, or <code>null</code> if <code>matheclipse-model</code> isn't present. */
final class SystemModelFormatHolder {
  static volatile SystemModelFormat instance;

  private SystemModelFormatHolder() {}
}
