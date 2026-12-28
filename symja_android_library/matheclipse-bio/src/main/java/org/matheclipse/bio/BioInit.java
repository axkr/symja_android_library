package org.matheclipse.bio;

import java.io.OutputStream;
import java.util.function.ToDoubleBiFunction;
import org.matheclipse.bio.builtin.BioMoleculeFunctions;
import org.matheclipse.bio.builtin.BioPropertyFunctions;
import org.matheclipse.bio.builtin.BioSequenceFunctions;
import org.matheclipse.bio.convert.SimilarityMatrices;
import org.matheclipse.bio.io.BioSequenceImport;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.BioSequenceFormat;

/**
 * Registers the bioinformatics functions of the <code>matheclipse-bio</code> module with the
 * evaluation engine. Call this after <code>F.initSymja()</code>;
 * <code>org.matheclipse.io.IOInit</code> already does so for the servlets and the consoles.
 */
public class BioInit {

  public static void init() {
    BioSequenceFunctions.initialize();
    BioPropertyFunctions.initialize();
    BioMoleculeFunctions.initialize();
    // invert the dependency for the file formats and the alignment functions of matheclipse-core
    BioSequenceFormat.install(new BioSequenceFormat() {
      @Override
      public boolean exportFASTA(OutputStream out, IExpr expr) {
        return BioSequenceImport.exportFASTA(out, expr);
      }

      @Override
      public @AllowNIL IExpr importFASTA(String text, String element) {
        return BioSequenceImport.importFASTA(text, element);
      }

      @Override
      public @AllowNIL IExpr importGenBank(String text) {
        return BioSequenceImport.importGenBank(text);
      }

      @Override
      public @AllowNIL IExpr importStructure(String text, boolean pdb, String element,
          ISymbol symbol, EvalEngine engine) {
        return BioMoleculeFunctions.importStructure(text, pdb, element, symbol, engine);
      }

      @Override
      public String exportStructure(IExpr expr, boolean pdb, ISymbol symbol, EvalEngine engine) {
        return BioMoleculeFunctions.exportStructure(expr, pdb, symbol, engine);
      }

      @Override
      public ToDoubleBiFunction<String, String> similarityMatrix(String name) {
        SimilarityMatrices.Lookup matrix = SimilarityMatrices.byName(name);
        return matrix == null ? null : matrix::score;
      }

      @Override
      public @AllowNIL IExpr peptideProperty(IAST ast, EvalEngine engine) {
        return BioPropertyFunctions.peptideProperty(ast, engine);
      }
    });
  }

  private BioInit() {}
}
