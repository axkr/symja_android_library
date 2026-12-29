package org.matheclipse.model;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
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
    /** The file with the package a folder stands for. */
    private static final String PACKAGE = "package.mo";

    @Override
    public @AllowNIL IExpr importModel(String source, EvalEngine engine) {
      List<SystemModel> models = ModelicaParser.parseModels(source);
      SystemModelRegistry.of(engine).putAll(models);
      return references(models);
    }

    private static @AllowNIL IExpr references(List<SystemModel> models) {
      if (models.isEmpty()) {
        return F.NIL;
      }
      IASTAppendable references = F.ListAlloc(models.size());
      for (SystemModel model : models) {
        references.append(SystemModelProperties.reference(model));
      }
      return models.size() == 1 ? references.arg1() : references;
    }

    @Override
    public @AllowNIL IExpr importFile(Path file, EvalEngine engine) throws IOException {
      if (!isPackage(file)) {
        return importModel(read(file), engine);
      }
      List<Path> files = new ArrayList<>();
      addFiles(file.toAbsolutePath().getParent(), files);
      List<SystemModel> top = parse(file);
      Map<String, List<SystemModel>> others = new LinkedHashMap<>();
      // nothing is loaded if one of the files can't be read
      for (Path other : files) {
        engine.checkTimeLimit();
        for (SystemModel model : parse(other)) {
          others.computeIfAbsent(SystemModel.enclosing(model.name()), x -> new ArrayList<>())
              .add(model);
        }
      }
      List<SystemModel> models = new ArrayList<>();
      top.forEach(model -> models.add(withOtherFiles(model, others)));
      // a file may belong to a package which isn't in the folder
      while (!others.isEmpty()) {
        String first = others.keySet().iterator().next();
        others.remove(first).forEach(model -> models.add(withOtherFiles(model, others)));
      }
      SystemModelRegistry.of(engine).putAll(models);
      return references(top);
    }

    /**
     * A package with the classes in it which were read from other files.
     *
     * @param others the classes in the other files by the names of the packages around them; the ones
     *        which are used are removed
     */
    private static SystemModel withOtherFiles(SystemModel model,
        Map<String, List<SystemModel>> others) {
      Map<String, SystemModel> changes = new HashMap<>();
      for (SystemModel inner : model.classes()) {
        SystemModel changed = withOtherFiles(inner, others);
        if (changed != inner) {
          changes.put(inner.name(), changed);
        }
      }
      SystemModel result = changes.isEmpty() ? model : model.withClasses(model.name(), changes);
      List<SystemModel> classes = others.remove(model.name());
      return classes == null ? result
          : result.withOtherFiles(
              classes.stream().map(inner -> withOtherFiles(inner, others)).toList());
    }

    private static String read(Path file) throws IOException {
      try {
        return Files.readString(file, StandardCharsets.UTF_8);
      } catch (CharacterCodingException ex) {
        throw new ArgumentTypeException(file.getFileName() + ": the text isn't encoded in UTF-8");
      }
    }

    private static boolean isPackage(Path file) {
      return file.getFileName().toString().equals(PACKAGE);
    }

    /**
     * The other files of the package in a folder. A folder without a file <code>package.mo</code>
     * isn't a part of it.
     */
    private static void addFiles(Path folder, List<Path> files) throws IOException {
      List<Path> entries;
      try (Stream<Path> stream = Files.list(folder)) {
        entries = stream.sorted().toList();
      }
      for (Path entry : entries) {
        if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
          Path inner = entry.resolve(PACKAGE);
          if (Files.isRegularFile(inner)) {
            files.add(inner);
            addFiles(entry, files);
          }
        } else if (entry.getFileName().toString().endsWith(".mo") && !isPackage(entry)) {
          files.add(entry);
        }
      }
    }

    private static List<SystemModel> parse(Path file) throws IOException {
      String source = read(file);
      try {
        return ModelicaParser.readModels(source);
      } catch (ArgumentTypeException ex) {
        throw new ArgumentTypeException(file.getFileName() + ": " + ex.getMessage());
      }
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
