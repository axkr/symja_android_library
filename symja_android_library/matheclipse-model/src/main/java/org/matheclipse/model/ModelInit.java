package org.matheclipse.model;

import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.io.SystemModelFormat;

/**
 * Initializes the <code>matheclipse-model</code> module: registers <code>CreateSystemModel</code>,
 * <code>SystemModel</code> and the related functions, and installs the reader and writer of the
 * format <code>"MO"</code>. Call {@link #init()} once after <code>F.initSymja()</code>;
 * <code>org.matheclipse.io.IOInit</code> does so for the servlets and the consoles.
 */
public final class ModelInit {

  public static void init() {
    SystemModelFunctions.initialize();
    SimulationFunctions.initialize();
    AnalysisFunctions.initialize();
    DesignFunctions.initialize();
    SystemModelFormat.install(new ModelicaFormat());
  }

  private static final class ModelicaFormat implements SystemModelFormat {
    @Override
    public @AllowNIL IExpr importModel(String source, EvalEngine engine) {
      List<SystemModel> models = ModelicaParser.parseModels(source);
      if (models.isEmpty()) {
        return F.NIL;
      }
      IASTAppendable references = F.ListAlloc(models.size());
      for (SystemModel model : models) {
        SystemModelRegistry.of(engine).put(model);
        references.append(SystemModelProperties.reference(model));
      }
      return models.size() == 1 ? references.arg1() : references;
    }

    @Override
    public String exportModel(IExpr expr, String fileName, EvalEngine engine) {
      SystemModel model = expr.isString() ? null : SystemModelFunctions.find(expr, engine);
      if (model == null) {
        return null;
      }
      int dot = fileName.lastIndexOf('.');
      String baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
      if (SystemModelRegistry.of(engine).isGenerated(model.name())
          && baseName.matches("[A-Za-z_]\\w*") && !ModelicaNames.isReserved(baseName)) {
        // a file has to have the name of its model
        model = SystemModelRegistry.of(engine).copy(model.name(), model, baseName);
      }
      return model.toModelica();
    }

    @Override
    public boolean deleteModel(IExpr expr, EvalEngine engine) {
      return expr.isAST(S.SystemModel, 2)
          && expr.first().isString()
          && SystemModelRegistry.of(engine).remove(expr.first().toString());
    }
  }

  private ModelInit() {}
}
