package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataOutput;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.Reader;
import java.io.Writer;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractSymbolEvaluator;
import org.matheclipse.core.eval.util.PackageUtil;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.WMACompress;
import org.matheclipse.core.expression.data.ByteArrayExpr;
import org.matheclipse.core.expression.data.FileExpr;
import org.matheclipse.core.expression.data.InputStreamExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr.RangeException;
import org.matheclipse.core.expression.data.NumericArrayExpr.TypeException;
import org.matheclipse.core.expression.data.OutputStreamExpr;
import org.matheclipse.core.form.Documentation;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.Extension;
import org.matheclipse.core.io.FileSandbox;
import org.matheclipse.core.io.OutputStreamMethods;
import org.matheclipse.core.io.WebFetch;
import org.matheclipse.core.io.net.SocketEntry;
import org.matheclipse.core.io.paclet.PackageResolver;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.core.reflection.system.ImportString;
import org.matheclipse.parser.client.SyntaxError;
import org.matheclipse.parser.client.ast.ASTNode;
import org.matheclipse.parser.client.math.MathException;

public class FileFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      if (!Config.FUZZY_PARSER) {

        S.BeginPackage.setEvaluator(new BeginPackage());
        S.BinaryRead.setEvaluator(new BinaryRead());
        S.BinaryWrite.setEvaluator(new BinaryWrite());
        S.EndPackage.setEvaluator(new EndPackage());
        S.Begin.setEvaluator(new Begin());
        S.Close.setEvaluator(new Close());
        S.Compress.setEvaluator(new Compress());
        S.CreateDirectory.setEvaluator(new CreateDirectory());
        S.CreateFile.setEvaluator(new CreateFile());
        S.End.setEvaluator(new End());
        S.File.setEvaluator(new FileEvaluator());
        S.FileFormat.setEvaluator(new FileFormat());
        S.FilePrint.setEvaluator(new FilePrint());
        S.FindList.setEvaluator(new FindList());
        S.Get.setEvaluator(new Get());
        S.InputStream.setEvaluator(new InputStream());
        S.Needs.setEvaluator(new Needs());
        S.OpenAppend.setEvaluator(new OpenAppend());
        S.OpenRead.setEvaluator(new OpenRead());
        S.DeclarePackage.setEvaluator(new DeclarePackage());
        ContextPath.registerSystemAlias("Internal`DeclarePackageLoad",
            DeclarePackage.DECLARE_PACKAGE_LOAD);
        S.DefineOutputStreamMethod.setEvaluator(new DefineOutputStreamMethod());
        S.OpenWrite.setEvaluator(new OpenWrite());
        S.OutputStream.setEvaluator(new OutputStream());
        S.Put.setEvaluator(new Put(false));
        S.PutAppend.setEvaluator(new Put(true));
        S.SetStreamPosition.setEvaluator(new SetStreamPosition());
        S.Skip.setEvaluator(new Skip());
        S.Streams.setEvaluator(new Streams());
        S.Read.setEvaluator(new Read());
        S.ReadLine.setEvaluator(new ReadLine());
        S.ReadList.setEvaluator(new ReadList());
        S.ReadByteArray.setEvaluator(new ReadByteArray());
        S.ReadString.setEvaluator(new ReadString());
        S.Save.setEvaluator(new Save());
        S.StreamPosition.setEvaluator(new StreamPosition());
        S.StringToStream.setEvaluator(new StringToStream());
        S.Uncompress.setEvaluator(new Uncompress());
        S.URLDecode.setEvaluator(new URLDecode());
        S.URLEncode.setEvaluator(new URLEncode());
        S.URLExecute.setEvaluator(new URLExecute());
        S.URLParse.setEvaluator(new URLParse());
        S.URLQueryEncode.setEvaluator(new URLQueryEncode());
        S.URLBuild.setEvaluator(new URLBuild());
        S.URLQueryDecode.setEvaluator(new URLQueryDecode());
        S.URLFetch.setEvaluator(new URLFetch());
        S.Write.setEvaluator(new Write());
        S.WriteString.setEvaluator(new WriteString());
        S.$StandardOutputStream.setEvaluator(new $StandardOutputStream());
      }
    }
  }

  private static final class Begin extends AbstractCoreFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      String contextName = Validate.checkContextName(ast, 1);
      // Begin["`Private`"] names a context under the one open now; Begin["Foo`Bar`"] names that
      // context and no other. Hanging the second kind under the current one made a file which
      // begins Begin["CoffeeLiqueur`Notebook`Views`"] land in a different context depending on
      // where it was read from - and its own symbols, written out in full, then meant nothing.
      // The relative name is resolved against the complete name of the current context, so
      // Begin["`A`"] and then Begin["`B`"] inside Pkg` is Pkg`A`B`, and under Global` it is
      // Global`A` - keeping only the relative name and one parent lost every level but the last.
      String completeName =
          org.matheclipse.core.expression.ContextPath.resolveContextName(contextName, engine);
      org.matheclipse.core.expression.Context context = engine.begin(completeName, null);
      return F.stringx(context.completeContextName());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class BeginPackage extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {

      String contextName = Validate.checkContextName(ast, 1);
      engine.beginPackage(contextName);
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (arg2.isList()) {
          return arg2.mapThread(F.Needs(F.Slot1), 1).eval(engine);
        }
        return engine.evaluate(F.Needs(arg2));
      }

      if (Config.isFileSystemEnabled(engine)) {
        for (int j = 2; j < ast.size(); j++) {
          File packageFile = FileSandbox.resolveRead(S.BeginPackage, ast.get(j).toString(), engine);
          if (packageFile == null) {
            continue;
          }
          try (FileInputStream fis = new FileInputStream(packageFile);
              Reader r = new InputStreamReader(fis, StandardCharsets.UTF_8);
              BufferedReader reader =
                  new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8));) {
            PackageUtil.loadPackage(engine, reader);
          } catch (IOException e) {
            Errors.printMessage(S.BeginPackage, e);
          }
        }
      }
      return S.Null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>DeclarePackage("context`", {"name1", "name2", ...})</code> - call
   * <code>Needs("context`")</code> as soon as one of the symbols with these names in the context is
   * evaluated. The context is put on the <code>$ContextPath</code>.
   *
   * <p>
   * Until then the value of each symbol is a call of <code>Internal`DeclarePackageLoad</code>,
   * which removes all these values of the context, loads the package and gives the symbol back. If
   * the package can't be loaded, the symbols which are still undefined get their values back, and
   * the next input which uses one of them tries it again.
   */
  private static final class DeclarePackage extends AbstractFunctionEvaluator {

    static final IBuiltInSymbol DECLARE_PACKAGE_LOAD =
        F.contextFunction(new Context("Internal`"), "DeclarePackageLoad", ISymbol.HOLDALL,
            new AbstractCoreFunctionEvaluator() {
              @Override
              public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
                if (!ast.isAST2() || !ast.arg1().isString() || !ast.arg2().isSymbol()) {
                  return F.NIL;
                }
                // before the package is read, which defines its own symbols
                final Map<ISymbol, IExpr> calls = removeCalls(ast.arg1(), engine);
                boolean completed = false;
                try {
                  if (engine.evaluate(F.Needs(ast.arg1())) != S.Null) {
                    // later, because the symbol is evaluated again now
                    engine.afterInput(() -> restoreCalls(calls));
                  }
                  completed = true;
                } finally {
                  if (!completed) {
                    restoreCalls(calls);
                  }
                }
                return ast.arg2();
              }
            });

    private static boolean isUndefined(ISymbol symbol) {
      return symbol.assignedValue() == null && !symbol.hasProtectedAttribute()
          && (symbol.getRulesData() == null || (symbol.getRulesData().downValues().isEmpty()
              && symbol.getRulesData().upValues().isEmpty()));
    }

    private static void restoreCalls(Map<ISymbol, IExpr> calls) {
      calls.forEach((symbol, call) -> {
        if (isUndefined(symbol)) {
          symbol.assignValue(call, true);
        }
      });
    }

    /** Remove the values which load the package and give the symbols with these values. */
    private static Map<ISymbol, IExpr> removeCalls(IExpr contextName, EvalEngine engine) {
      final Map<ISymbol, IExpr> calls = new LinkedHashMap<ISymbol, IExpr>();
      for (Context context : new ArrayList<>(engine.getContextPath().getContextMap().values())) {
        for (java.util.Map.Entry<String, ISymbol> entry : new ArrayList<>(context.entrySet())) {
          final IExpr value = entry.getValue().assignedValue();
          if (value != null && value.isAST(DECLARE_PACKAGE_LOAD, 3)
              && value.first().equals(contextName)) {
            calls.put(entry.getValue(), value);
            entry.getValue().clearValue();
          }
        }
      }
      return calls;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final String contextName = Validate.checkContextName(ast, 1);
      final IAST names = ast.arg2().makeList();
      if (names.isEmpty() || !names.forAll(x -> x.isString() && x.toString().length() > 0)) {
        // String or list of strings expected at position `1` in `2`.
        return Errors.printMessage(S.DeclarePackage, "strse", F.list(F.C2, ast), engine);
      }
      final ContextPath path = engine.getContextPath();
      final Context context = path.getContext(contextName);
      path.remove(context);
      path.add(0, context);
      for (IExpr name : names) {
        final ISymbol symbol =
            ContextPath.getSymbol(name.toString(), context, engine.isRelaxedSyntax());
        if (isUndefined(symbol)) {
          symbol.assignValue(F.binaryAST2(DECLARE_PACKAGE_LOAD, ast.arg1(), symbol), true);
        }
      }
      return ast.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static final class BinaryRead extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        try {
          final DataInput reader = getDataInput(ast.arg1(), engine);
          if (reader != null) {
            if (ast.isAST2()) {
              IExpr typeExpr = ast.arg2();
              if (typeExpr.isList()) {
                return F.mapList((IAST) typeExpr, t -> readType(reader, t.toString()));
              }
            }
            String typeStr = ast.isAST2() ? ast.arg2().toString() : "UnsignedInteger8";
            return readType(reader, typeStr);
          }
        } catch (EOFException ex) {
          return S.EndOfFile;
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.BinaryRead, ex);
          return S.$Failed;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class BinaryWrite extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      SocketEntry socketTarget = SocketFunctions.entryOf(ast.arg1());
      if (socketTarget != null) {
        return SocketFunctions.write(socketTarget, toBytes(ast.arg2()), S.BinaryWrite, engine);
      }
      if (Config.isFileSystemEnabled(engine)) {
        try {
          IExpr arg1 = ast.arg1();
          DataOutput dataOutput = null;
          if (arg1 instanceof FileExpr) {
            File file = ((FileExpr) arg1).toData();
            OutputStreamExpr out =
                OutputStreamExpr.newInstance(file, false, streamName(file, engine));
            dataOutput = out.getDataOutput();
          }
          if (arg1 instanceof OutputStreamExpr) {
            dataOutput = ((OutputStreamExpr) arg1).getDataOutput();
          }
          if (dataOutput != null) {
            IExpr arg2 = ast.arg2();
            String typeStr = ast.isAST3() ? ast.arg3().toString() : "UnsignedInteger8";
            if (typeStr.equals("Byte")) {
              typeStr = "UnsignedInteger8";
            }
            byte typeByte = NumericArrayExpr.toType(typeStr);
            if (typeByte == NumericArrayExpr.UNDEFINED) {
              return S.$Failed;
            }
            if (arg2.isList()) {
              IAST list = (IAST) arg2;
              for (int i = 1; i < list.size(); i++) {

                if (!writeType(dataOutput, list.get(i), typeByte)) {
                  return S.$Failed;
                }
              }
              return S.Null;
            }
            writeType(dataOutput, arg2, typeByte);
            return S.Null;
          }
        } catch (RuntimeException | RangeException | TypeException | IOException ex) {
          Errors.rethrowsInterruptException(ex);
          Errors.printMessage(S.BinaryWrite, ex);
          return F.$Failed;
        }
      }
      return F.NIL;
    }

    private static boolean writeType(DataOutput outputChannel, IExpr arg, byte typeByte)
        throws RangeException, TypeException, IllegalArgumentException, IOException {
      switch (typeByte) {
        case NumericArrayExpr.Integer8:
          outputChannel.writeByte(NumericArrayExpr.getByte(arg));
          return true;
        case NumericArrayExpr.UnsignedInteger8:
          outputChannel.writeByte(NumericArrayExpr.getUnsignedByte(arg));
          return true;
      }
      return false;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  private static final class Close extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr arg1 = ast.arg1();
        SocketEntry socket = SocketFunctions.entryOf(arg1);
        if (socket != null) {
          return SocketFunctions.close(socket);
        }
        if (arg1 instanceof OutputStreamExpr) {
          OutputStreamExpr out = (OutputStreamExpr) arg1;
          closed(out, engine);
          out.close();
          return F.stringx(out.getStreamName());
        }
        if (arg1 instanceof InputStreamExpr) {
          InputStreamExpr in = (InputStreamExpr) arg1;
          closed(in, engine);
          in.close();
          return F.stringx(in.getStreamName());
        }
      } catch (IOException | RuntimeException ex) {
        Errors.printMessage(S.Close, ex);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class Compress extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr expr = ast.arg1();

      String compressed = WMACompress.compress(expr);
      if (compressed != null) {
        return F.stringx(compressed);
      }

      // an expression the format has no token for is written the way Symja always wrote it:
      // gzipped InputForm, which only Uncompress reads back
      String inputForm = IStringX.inputForm(expr);
      if (inputForm == null) {
        // inputForm() answers null when the output converter declines the expression, having
        // reported why itself. Compressing that is a NullPointerException out of the built-in.
        return F.NIL;
      }
      try (ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream()) {
        try (GZIPOutputStream gzipOutputStream = new GZIPOutputStream(byteArrayOutputStream)) {
          gzipOutputStream.write(inputForm.getBytes(StandardCharsets.UTF_8));
        }
        byte[] compressedBytes = byteArrayOutputStream.toByteArray();
        return F.stringx(Base64.getEncoder().encodeToString(compressedBytes));
      } catch (IOException e) {
        throw new RuntimeException("Compression failed", e);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /** Create a default temporary directory */
  private static class CreateDirectory extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        try {
          if (ast.isAST0()) {
            // a session confined to a directory gets its temporary directory there, named
            // relative to it: the host's own is neither its to fill nor its to learn the name of
            Path root = engine.getFileSandboxRoot();
            if (root != null) {
              return F.stringx(root.relativize(Files.createTempDirectory(root, "")).toString());
            }
            Path tempDir = Files.createTempDirectory("");
            return F.stringx(tempDir.toString());
          } else if (ast.isAST1() && ast.arg1() instanceof IStringX) {
            Path path =
                FileSandbox.resolveWritePath(S.CreateDirectory, ast.arg1().toString(), engine);
            if (path == null) {
              return F.NIL;
            }
            if (!Files.exists(path)) {
              Files.createDirectory(path);
            }
            return F.stringx(FileSandbox.displayName(path, path.toString(), engine));
          }
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.CreateDirectory, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }
  }

  /** Create a default temporary directory */
  private static class CreateFile extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        try {
          if (ast.isAST0()) {
            // as CreateDirectory: inside the directory of a confined session
            Path root = engine.getFileSandboxRoot();
            if (root != null) {
              return F.stringx(root.relativize(Files.createTempFile(root, null, null)).toString());
            }
            Path tempFile = Files.createTempFile(null, null);
            return F.stringx(tempFile.toString());
          } else if (ast.isAST1() && ast.arg1() instanceof IStringX) {
          }
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.CreateFile, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }
  /**
   *
   *
   * <pre>
   * <code>End( )
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * end a context definition started with <code>Begin</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Begin(&quot;mytest`&quot;)
   *
   * &gt;&gt; Context()
   * mytest`
   *
   * &gt;&gt; $ContextPath
   * {System`,Global`}
   *
   * &gt;&gt; End()
   * mytest`
   *
   * &gt;&gt; Context()
   * Global`
   *
   * &gt;&gt; $ContextPath
   * {System`,Global`}
   *
   * </code>
   * </pre>
   */
  private static final class End extends AbstractCoreFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      org.matheclipse.core.expression.Context context = engine.end();
      if (context == null) {
        return F.NIL;
      }
      return F.stringx(context.completeContextName());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>EndPackage( )
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * end a package definition
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; BeginPackage(&quot;Test`&quot;)
   *
   * &gt;&gt; $ContextPath
   * {Test`,System`}
   *
   * &gt;&gt; EndPackage( )
   *
   * &gt;&gt; $ContextPath
   * {Test`,System`,Global`}
   * </code>
   * </pre>
   */
  private static final class EndPackage extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      engine.endPackage();
      return S.Null;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class FileEvaluator extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        try {
          IExpr arg1 = ast.arg1();
          if (arg1.isString()) {
            File file = FileSandbox.resolveRead(S.File, arg1.toString(), engine);
            return file == null ? F.NIL : FileExpr.newInstance(file);
          }
        } catch (RuntimeException ex) {
          Errors.rethrowsInterruptException(ex);
          Errors.printMessage(S.File, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class FileFormat extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof IStringX)) {
        if (!FileSystemFunctions.isFileName(ast.arg1())) {
          // `1` is not a valid file or URL specification.
          return Errors.printMessage(S.FileFormat, "chtype", F.list(ast.arg1()), engine);
        }
        return F.NIL;
      }

      IStringX arg1 = (IStringX) ast.arg1();
      Extension format = Extension.importFilename(arg1.toString());
      if (format.equals(Extension.STRING)) {
        // no format was suitable
        return S.None;
      }
      return F.stringx(format.toString());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static final class FilePrint extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!FileSystemFunctions.isFileName(ast.arg1())) {
        // The specified argument, `1`, should be a valid string or File object.
        return Errors.printMessage(S.FilePrint, "badfile", F.list(ast.arg1()), engine);
      }
      if (Config.isFileSystemEnabled(engine)) {
        IExpr arg1 = ast.arg1();

        if (arg1.isString()) {
          File printFile = FileSandbox.resolveRead(S.FilePrint, arg1.toString(), engine);
          if (printFile == null) {
            return F.NIL;
          }
          try (BufferedReader br = new BufferedReader(new FileReader(printFile))) {
            final PrintStream stream = engine.getOutPrintStream();
            String line;
            int numberOfLines = Integer.MAX_VALUE;
            if (ast.isAST2()) {
              numberOfLines = ast.arg2().toMachineInt();
              if (F.isNotPresent(numberOfLines)) {
                return F.NIL;
              }
            }
            if (numberOfLines < 0) {
              numberOfLines = -numberOfLines;
              String[] lastLines = new String[numberOfLines];
              int i = 0;
              while ((line = br.readLine()) != null && i < numberOfLines) {
                lastLines[i++] = line;
              }
              while ((line = br.readLine()) != null) {
                System.arraycopy(lastLines, 1, lastLines, 0, numberOfLines - 1);
                lastLines[numberOfLines - 1] = line;
              }
              i = 0;
              while (i < lastLines.length && lastLines[i] != null) {
                stream.println(lastLines[i++]);
              }
            } else {
              while ((line = br.readLine()) != null && numberOfLines-- > 0) {
                stream.println(line);
              }
            }
            return S.Null;

          } catch (IOException | RuntimeException ex) {
            Errors.printMessage(S.FilePrint, ex);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class FindList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        InputStreamExpr opened = null;
        try {
          IAST searchStrings = Validate.checkListOfStrings(ast, 2, S.FindList, engine);
          if (searchStrings.isNIL()) {
            return F.NIL;
          }
          if (searchStrings.isEmpty()) {
            return F.CEmptyList;
          }

          opened = openUnlessOpen(ast.arg1(), engine);
          final DataInput reader =
              opened != null ? opened.getDataInput() : getDataInput(ast.arg1(), engine);
          if (reader != null) {
            int n = Integer.MAX_VALUE;
            if (ast.isAST3()) {
              n = ast.arg3().toMachineInt();
              if (n <= 0) {
                // Non-negative machine-sized integer expected at position `2` in `1`
                return Errors.printPositionMessage(S.FindList, "intnm", ast, 3, engine);
              }
            }

            IASTAppendable result = F.ListAlloc();
            int counter = 0;
            try {
              do {
                String line = reader.readLine();
                if (line == null) {
                  break;
                }
                for (int i = 1; i < searchStrings.size(); i++) {
                  String searchText = searchStrings.get(i).toString();
                  if (line.indexOf(searchText) >= 0) {
                    result.append(F.stringx(line));
                    counter++;
                    break;
                  }
                }

                if (counter >= n) {
                  break;
                }
              } while (true);
            } catch (IOException e) {
              //
            }
            if (result.isPresent()) {
              return result;
            }
          }
        } catch (EOFException ex) {
          return S.EndOfFile;
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.FindList, ex);
          return S.$Failed;
        } finally {
          closeQuietly(opened);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /** Get[{&lt;file name&gt;}} */
  public static class Get extends AbstractFunctionEvaluator {

    /**
     * Load a package from the given reader
     *
     * @param engine
     * @param is
     * @return the last evaluated expression result
     */
    protected static IExpr loadPackage(final EvalEngine engine, final String is) {
      final int openContexts = engine.openContexts();
      final Set<String> loadedPackages = new HashSet<String>();
      engine.getContextPath().getContexts().forEach(x -> loadedPackages.add(x.toString()));
      boolean completed = false;
      try {
        final List<ASTNode> node = PackageUtil.parseReader(is, engine);
        final IExpr result = PackageUtil.evaluatePackage(node, engine);
        completed = true;
        return result;
      } catch (final RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.Get, rex, engine);
      } finally {
        if (!completed) {
          engine.abandonContexts(openContexts, loadedPackages::contains);
        }
      }
      return S.Null;
    }

    /**
     * Look for a package in the directories of <code>$Path</code>.
     *
     * @return the first readable match, or <code>null</code>
     */
    private static Path searchPath(String fileName, EvalEngine engine) {
      if (FileSandbox.isAbsolutePath(fileName)) {
        return null;
      }
      for (Path directory : FileSandbox.searchPath(engine)) {
        Path candidate = directory.resolve(fileName);
        if (!Files.isRegularFile(candidate)) {
          continue;
        }
        // Go back through the sandbox: a $Path entry must not become a way around it.
        Path allowed =
            FileSandbox.resolveReadPath(S.Get, candidate.toAbsolutePath().toString(), engine);
        if (allowed != null && Files.isRegularFile(allowed)) {
          return allowed;
        }
      }
      return null;
    }

    private static IExpr getFile(Path file, IAST ast, String arg1Str, EvalEngine engine) {
      boolean packageMode = engine.isPackageMode();
      String input = engine.get$Input();
      String inputFileName = engine.get$InputFileName();
      try {
        // a package may change built-ins, but not those of the other users of a JVM
        engine.setPackageMode(!Config.SHARED_JVM);
        engine.set$Input(arg1Str);
        engine.set$InputFileName(
            FileSandbox.displayName(file, file.toAbsolutePath().toString(), engine));
        String str = Files.readString(file, Charset.defaultCharset());
        return Get.loadPackage(engine, str);
      } catch (IOException e) {
        // Cannot open `1`.
        return Errors.printMessage(S.Get, "noopen", F.list(ast.arg1()), engine);
      } finally {
        engine.setPackageMode(packageMode);
        engine.set$Input(input);
        engine.set$InputFileName(inputFileName);
      }
    }

    private static IExpr getURL(URL url, IAST ast, String arg1Str, EvalEngine engine) {
      boolean packageMode = engine.isPackageMode();
      String input = engine.get$Input();
      String inputFileName = engine.get$InputFileName();
      try (java.io.InputStream in = org.matheclipse.core.io.WebFetch.open(arg1Str, engine)) {
        // a package may change built-ins, but not those of the other users of a JVM
        engine.setPackageMode(!Config.SHARED_JVM);
        engine.set$Input(arg1Str);
        engine.set$InputFileName(url.getPath());
        String str = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        return loadPackage(engine, str);
      } catch (IOException e) {
        // Cannot open `1`.
        return Errors.printMessage(S.Get, "noopen", F.list(ast.arg1()), engine);
      } finally {
        engine.setPackageMode(packageMode);
        engine.set$Input(input);
        engine.set$InputFileName(inputFileName);
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        try {
          if (!(ast.arg1() instanceof IStringX)) {
            // String expected at position `1` in `2`.
            return Errors.printPositionMessage(S.Get, "string", ast, 1, engine);
          }
          String arg1Str = ast.arg1().toString();
          if (arg1Str.startsWith("https://") || arg1Str.startsWith("http://")) {
            URL url = new URL(arg1Str);
            return getURL(url, ast, arg1Str, engine);
          }
          Path file = FileSandbox.resolveReadPath(S.Get, arg1Str, engine);
          if (file == null) {
            return F.NIL;
          }
          if (Files.isRegularFile(file)) {
            return getFile(file, ast, arg1Str, engine);
          } else {
            file = file.toAbsolutePath();
            if (Files.isRegularFile(file)) {
              return getFile(file, ast, arg1Str, engine);
            }
          }
          // Not found where it was named, so look through the directories of a Path option and
          // then through $Path. Only a relative name is searched: an
          // absolute path that does not exist is a mistake, not an invitation to load some other
          // file of the same name.
          List<Path> pathOption = pathOption(S.Get, ast, engine);
          if (!FileSandbox.isAbsolutePath(arg1Str)) {
            for (Path directory : pathOption) {
              Path candidate = directory.resolve(arg1Str);
              if (Files.isRegularFile(candidate)) {
                return getFile(candidate, ast, arg1Str, engine);
              }
            }
          }
          Path onSearchPath = searchPath(arg1Str, engine);
          if (onSearchPath != null) {
            return getFile(onSearchPath, ast, arg1Str, engine);
          }
          if (arg1Str.endsWith("`")) {
            // a context, not a file name: a paclet says where it lives, and failing that the
            // usual conventions are tried in the Path option's directories and in $Path
            Path context = PackageResolver.resolve(arg1Str, pathOption, engine);
            if (context != null) {
              return getFile(context, ast, arg1Str, engine);
            }
          }
        } catch (ValidateException ve) {
          Errors.printMessage(S.Get, ve, engine);
          return S.$Failed;
        } catch (MalformedURLException e) {
          Errors.printMessage(S.Get, e, engine);
          return S.$Failed;
        }
        // Cannot open `1`.
        Errors.printMessage(S.Get, "noopen", F.list(ast.arg1()), engine);
        // ...and the caller can see that it failed: `start.wls` tests FailureQ[Get[...]]
        return S.$Failed;
      }
      return F.NIL;
    }

    /** The directories of a <code>Path -&gt; {…}</code> option, or an empty list. */
    static List<Path> pathOption(ISymbol symbol, IAST ast, EvalEngine engine) {
      List<Path> directories = new ArrayList<Path>();
      for (int i = 2; i < ast.size(); i++) {
        IExpr argument = ast.get(i);
        if (argument.isRuleAST() && argument.first().toString().equalsIgnoreCase("Path")) {
          IExpr value = argument.second();
          IAST names = value.isList() ? (IAST) value : F.list(value);
          for (int j = 1; j < names.size(); j++) {
            if (names.get(j).isString()) {
              Path directory = FileSandbox.resolveReadPath(symbol, names.get(j).toString(), engine);
              if (directory != null) {
                directories.add(directory);
              }
            }
          }
        }
      }
      return directories;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class InputStream extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        try {
          IExpr arg1 = ast.arg1();
          if (arg1.isString()) {
            File file = FileSandbox.resolveRead(S.InputStream, arg1.toString(), engine);
            return file == null ? F.NIL
                : opened(InputStreamExpr.newInstance(file, "String"), engine);
          }
        } catch (FileNotFoundException | RuntimeException ex) {
          Errors.printMessage(S.InputStream, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class OpenAppend extends OpenWrite {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return opened(openOutputStream(ast, true, engine), engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }
  }

  /**
   * The file name a stream-opening call names.
   *
   * <p>
   * <code>OpenWrite["f.txt", DOSTextFormat -> False]</code> is what a package writes: the options
   * after the name say how the stream behaves, and one which is not implemented here says nothing
   * this can act on - but it must not stop the file from being opened.
   *
   * @return the name, or {@link F#NIL} when the call names none
   */
  /**
   * <code>DefineOutputStreamMethod(name, {"ConstructorFunction" -> …, "WriteFunction" -> …, …})</code>
   * - name a kind of output stream whose behaviour is written in the script language.
   *
   * <p>
   * <code>OpenWrite(Method -> name)</code> then opens one. See
   * {@link org.matheclipse.core.io.OutputStreamMethods}.
   */
  private static final class DefineOutputStreamMethod extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr name = ast.arg1();
      if (!name.isString()) {
        // String expected at position `1` in `2`.
        return Errors.printPositionMessage(S.DefineOutputStreamMethod, "string", ast, 1, engine);
      }
      IExpr definitions = ast.arg2();
      if (!definitions.isList()) {
        // List expected at position `1` in `2`.
        return Errors.printPositionMessage(S.DefineOutputStreamMethod, "list", ast, 2, engine);
      }
      OutputStreamMethods.define(name.toString(), (IAST) definitions);
      return name;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /** The <code>Method</code> option of a stream-opening call, or {@link F#NIL}. */
  private static @AllowNIL IExpr streamMethod(final IAST ast) {
    for (int i = 1; i < ast.size(); i++) {
      IExpr argument = ast.get(i);
      if (argument.isRuleAST() && argument.first() == S.Method && argument.second().isString()) {
        return argument.second();
      }
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr streamName(final IAST ast) {
    for (int i = 1; i < ast.size(); i++) {
      IExpr argument = ast.get(i);
      if (argument.isRuleAST()) {
        continue;
      }
      return argument.isString() ? argument : F.NIL;
    }
    return F.NIL;
  }

  private static final class OpenRead extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(EvalEngine.get())) {
        try {
          IExpr name = streamName(ast);
          if (name.isPresent()) {
            File file = FileSandbox.resolveRead(S.OpenRead, name.toString(), engine);
            return file == null ? F.NIL : InputStreamExpr.newInstance(file, "String");
          }
        } catch (FileNotFoundException | RuntimeException ex) {
          Errors.printMessage(S.OpenRead, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }
  }

  private static class OpenWrite extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return opened(openOutputStream(ast, false, engine), engine);
    }

    /**
     * @param ast
     * @param append if <code>true</code>, then bytes will be written to the end of the file rather
     *        than the beginning
     * @param engine
     * @return
     */
    protected @AllowNIL IExpr openOutputStream(final IAST ast, boolean append, EvalEngine engine) {
      if (ast.isAST1()) {
        OutputStreamExpr standard = standardStream(ast.arg1(), engine);
        if (standard != null) {
          return standard;
        }
      }
      IExpr method = streamMethod(ast);
      if (method.isPresent()) {
        // a stream of a kind somebody defined: where its bytes go is that definition's business,
        // and no file is opened, so this is outside the file system's gate
        IExpr name = streamName(ast);
        OutputStreamMethods.MethodOutputStream stream = OutputStreamMethods.MethodOutputStream.open(
            method.toString(), name.isPresent() ? name : F.CEmptyString, append,
            append ? S.OpenAppend : S.OpenWrite, F.List(), engine);
        if (stream == null) {
          // Cannot open `1`.
          return Errors.printMessage(append ? S.OpenAppend : S.OpenWrite, "noopen", F.list(method),
              engine);
        }
        return OutputStreamExpr.newInstance(stream, method.toString());
      }
      if (Config.isFileSystemEnabled(engine)) {
        try {
          IExpr name = streamName(ast);
          if (name.isNIL()) {
            if (!ast.isAST0()) {
              return F.NIL;
            }
            // the unnamed stream of a confined session is a file of that session's directory
            Path root = engine.getFileSandboxRoot();
            if (root == null) {
              return OutputStreamExpr.newInstance();
            }
            File unnamed = Files.createTempFile(root, "symja", "").toFile();
            return OutputStreamExpr.newInstance(unnamed, false, streamName(unnamed, engine));
          }
          File file = FileSandbox.resolveWrite(append ? S.OpenAppend : S.OpenWrite, name.toString(),
              engine);
          return file == null ? F.NIL
              : OutputStreamExpr.newInstance(file, append, streamName(file, engine));
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.OpenWrite, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }
  }

  private static final class OutputStream extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        try {
          IExpr arg1 = ast.arg1();
          if (arg1.isString()) {
            File file = FileSandbox.resolveWrite(S.OutputStream, arg1.toString(), engine);
            return file == null ? F.NIL
                : OutputStreamExpr.newInstance(file, false, streamName(file, engine));
          }
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.OutputStream, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class Needs extends Get {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = engine.evaluate(ast.arg1());
      String alias = null;
      // Needs["A`" -> "a`"] and Needs["A`" -> None] read A` without putting it on $ContextPath -
      // the alias (or nothing) is the only way to reach its symbols afterwards.
      boolean aliasForm = false;
      if (arg1.isRuleAST()) {
        // Needs["A`" -> "a`"] reads A` and then lets its symbols be written as a`x;
        // Needs["A`" -> None] reads it and adds no alias
        IExpr target = arg1.second();
        alias = target.isString() ? target.toString() : null;
        arg1 = arg1.first();
        aliasForm = true;
      }
      if (!arg1.isString()) {
        // String expected at position `1` in `2`.
        return Errors.printPositionMessage(S.Needs, "string", ast, 1, engine);
      }
      String contextName = arg1.toString();
      if (!contextName.endsWith("`")) {
        // `1` is not a valid context name.
        Errors.printMessage(S.Needs, "cxt", F.list(arg1), engine);
        return S.$Failed;
      }

      if (PackageResolver.isStandardContext(contextName)
          || PackageResolver.isBuiltinPackage(contextName)) {
        // the system provides it; there is nothing to read, and nothing that needs a file system.
        // A built-in package still has to bring its names into being before its context can be
        // searched for them.
        PackageResolver.loadBuiltinPackage(contextName, engine);
        engine.getContextPath().addPackage(contextName);
        ContextPath contextPathOfBuiltin = engine.getContextPath();
        Context builtinContext = contextPathOfBuiltin.getContext(contextName);
        if (!aliasForm && !contextPathOfBuiltin.contains(builtinContext)) {
          contextPathOfBuiltin.add(builtinContext);
        }
        if (alias != null) {
          engine.getContextPath().setContextAlias(alias, contextName);
        }
        return S.Null;
      }

      if (!Config.isFileSystemEnabled(engine)) {
        return F.NIL;
      }

      // reading the package runs its own EndPackage[], which prepends the context to $ContextPath.
      // The alias form has to undo that, so remember whether the context was there beforehand.
      ContextPath pathBeforeReading = engine.getContextPath();
      boolean wasOnContextPath =
          pathBeforeReading.contains(pathBeforeReading.getContext(contextName));

      IExpr fileName = ast.size() > 2 ? engine.evaluate(ast.arg2()) : F.NIL;
      if (!isLoadedInThisSession(contextName, engine)
          && !(fileName.isNIL() && wasReadFromAFile(contextName, engine))) {
        IExpr result;
        if (fileName.isString()) {
          // Needs["A`", "file.wl"] says where the context is - and the name is usually built with
          // FileNameJoin, which Needs holds until here
          result = engine.evaluate(F.Get(fileName));
        } else {
          result = super.evaluate(F.Get(F.stringx(contextName)), engine);
        }
        if (result.isPresent() && result.equals(S.$Failed)) {
          // Context `1` was not created when Needs was evaluated.
          Errors.printMessage(S.Needs, "nocont", F.list(F.stringx(contextName)), engine);
          return S.$Failed;
        }
        engine.getContextPath().addPackage(contextName);
      }
      // the context is on $ContextPath afterwards however it got loaded, so that
      // BeginPackage["B`", {"A`"}] can see it - but only for the plain form. Needs["A`" -> "a`"]
      // keeps A` off the path on purpose, so that a bare name written afterwards still belongs to
      // the reading package and not to A`.
      ContextPath contextPath = engine.getContextPath();
      Context context = contextPath.getContext(contextName);
      if (aliasForm) {
        if (!wasOnContextPath) {
          for (int i = contextPath.size() - 1; i >= 0; i--) {
            if (contextPath.get(i) == context) {
              contextPath.remove(i);
            }
          }
        }
      } else if (!contextPath.contains(context)) {
        contextPath.add(context);
      }
      if (alias != null) {
        engine.getContextPath().setContextAlias(alias, contextName);
      }
      return S.Null;
    }

    /**
     * Has this session already read the package?
     *
     * <p>
     * The list of loaded packages is process-global while contexts and their symbols belong to one
     * evaluation engine, so "already loaded" has to mean "loaded and its symbols are here". A
     * second engine that only consulted the global list would skip the read and then find nothing
     * defined.
     */
    private static boolean isLoadedInThisSession(String contextName, EvalEngine engine) {
      if (!engine.getContextPath().isPackage(contextName)) {
        return false;
      }
      Context context = engine.getContextPath().getContextMap().get(contextName);
      return context != null && context.size() > 0;
    }

    /**
     * Was the package read from a file this session, even though its context holds no symbols?
     *
     * <p>
     * A package which only declares <code>System`</code> symbols (WLJS's
     * <code>CoffeeLiqueur`Extensions`FrontendObject`</code> does) puts nothing into its own
     * context, so {@link #isLoadedInThisSession(String, EvalEngine)} counts it as unread. Reading
     * it again by name then fails, because it was read from a file and no package path leads to it.
     * When the name leads nowhere but the package has already begun in this engine, there is
     * nothing left to read.
     */
    private static boolean wasReadFromAFile(String contextName, EvalEngine engine) {
      if (!engine.getContextPath().isPackage(contextName)
          || engine.getContextPath().getContextMap().get(contextName) == null) {
        return false;
      }
      return PackageResolver.resolve(contextName, java.util.Collections.emptyList(),
          engine) == null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // Needs["A`"], Needs["A`" -> "a`"] and Needs["A`", "file.wl"]
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * <code>Put(expr1, expr2, ..., "file")</code> - write the expressions to a file, replacing its
   * contents; <code>PutAppend</code> adds them at the end of the file.
   */
  private static final class Put extends AbstractFunctionEvaluator {
    private final boolean append;

    Put(boolean append) {
      this.append = append;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        final ISymbol symbol = append ? S.PutAppend : S.Put;

        final int argSize = ast.argSize();
        if (!(ast.last() instanceof IStringX)) {
          // String expected at position `1` in `2`.
          return Errors.printPositionMessage(symbol, "string", ast, argSize, engine);
        }
        IStringX fileName = (IStringX) ast.last();

        final StringBuilder buf = new StringBuilder();
        for (int i = 1; i < argSize; i++) {
          IExpr temp = engine.evaluate(ast.get(i));
          if (!OutputFormFactory.get().convert(buf, temp)) {
            Errors.printMessage(symbol, "error",
                F.List("File " + fileName + " ERROR-IN_OUTPUTFORM."));
            return F.NIL;
          }
          // one line for each expression
          buf.append('\n');
        }
        File outFile = FileSandbox.resolveWrite(symbol, fileName.toString(), engine);
        if (outFile == null) {
          return F.NIL;
        }
        try (FileWriter writer = new FileWriter(outFile, append)) {
          writer.write(buf.toString());
        } catch (IOException ex) {
          Errors.printMessage(symbol, ex);
          return F.NIL;
        }
        return S.Null;
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }

  /**
   * <code>true</code> if <code>stream</code> can be read: any stream when the file system is
   * enabled, and a stream over a string always.
   */
  private static boolean isReadable(IExpr stream, EvalEngine engine) {
    return Config.isFileSystemEnabled(engine)
        || (stream instanceof InputStreamExpr && ((InputStreamExpr) stream).isInMemory());
  }

  /**
   * How the text reads split a stream into records and words: the separators, and whether two
   * separators in a row have an empty record or word between them.
   */
  private static final class ReadOptions {
    /** The line breaks which end a line of text. */
    static final String[] LINE_BREAKS = {"\r\n", "\n", "\r"};

    final IExpr stream;
    String[] recordSeparators;
    String[] wordSeparators;
    boolean nullRecords;
    boolean nullWords;
    boolean recordLists;
    /** The separators of a word: it ends at the end of its record too. */
    private String[] wordAndRecordSeparators;

    private ReadOptions(IExpr stream) {
      this.stream = stream;
    }

    private static String[] separators(IExpr value) {
      if (value.isString()) {
        return value.toString().isEmpty() ? new String[0] : new String[] {value.toString()};
      }
      if (value.isList() && ((IAST) value).forAll(x -> x.isString())) {
        IAST list = (IAST) value;
        java.util.List<String> result = new java.util.ArrayList<String>();
        for (int i = 1; i < list.size(); i++) {
          if (!list.get(i).toString().isEmpty()) {
            result.add(list.get(i).toString());
          }
        }
        return result.toArray(new String[0]);
      }
      return null;
    }

    /**
     * The options of <code>ast</code>, which are the rules from the position <code>first</code>
     * on. Without them a record ends at a line break and a word at a space or a tab.
     *
     * @return <code>null</code> if an argument is no option of the text reads
     */
    static ReadOptions of(IExpr stream, IAST ast, int first, EvalEngine engine) {
      ReadOptions options = new ReadOptions(stream);
      options.recordSeparators = LINE_BREAKS;
      options.wordSeparators = new String[] {" ", "\t"};
      for (int i = first; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          return null;
        }
        final IExpr name = option.first();
        final IExpr value = option.second();
        if (name == S.RecordSeparators) {
          options.recordSeparators = separators(value);
        } else if (name == S.WordSeparators) {
          options.wordSeparators = separators(value);
        } else if (name == S.NullRecords) {
          options.nullRecords = value.isTrue();
        } else if (name == S.NullWords) {
          options.nullWords = value.isTrue();
        } else if (name == S.RecordLists) {
          options.recordLists = value.isTrue();
        } else if (!isOption(name, "TokenWords") || !value.isEmptyList()) {
          return null;
        }
      }
      if (options.recordSeparators == null || options.wordSeparators == null) {
        return null;
      }
      return options;
    }

    private static boolean isOption(IExpr name, String optionName) {
      return name.isSymbol() && optionName.equalsIgnoreCase(((ISymbol) name).getSymbolName());
    }

    String[] wordAndRecordSeparators() {
      if (wordAndRecordSeparators == null) {
        wordAndRecordSeparators =
            java.util.Arrays.copyOf(wordSeparators, wordSeparators.length + recordSeparators.length);
        System.arraycopy(recordSeparators, 0, wordAndRecordSeparators, wordSeparators.length,
            recordSeparators.length);
      }
      return wordAndRecordSeparators;
    }
  }

  /**
   * How a message names a stream: a stream over a string as <code>StringToStream[text]</code>,
   * any other as itself.
   */
  private static IExpr streamInMessage(IExpr stream) {
    if (stream instanceof InputStreamExpr) {
      String text = ((InputStreamExpr) stream).getSourceText();
      if (text != null) {
        return F.unaryAST1(S.StringToStream, F.stringx(text));
      }
    }
    return stream;
  }

  /** The stream of <code>arg1</code> as a text reader, <code>null</code> if it is no stream. */
  private static Reader textReader(IExpr arg1, EvalEngine engine) throws IOException {
    if (arg1 instanceof FileExpr) {
      return InputStreamExpr.getFromFile((FileExpr) arg1, "String", engine).getReader();
    }
    if (arg1 instanceof InputStreamExpr) {
      return ((InputStreamExpr) arg1).getReader();
    }
    return null;
  }

  private static final class Read extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isReadable(ast.arg1(), engine)) {
        try {
          IExpr arg1 = ast.arg1();
          Reader reader = textReader(arg1, engine);
          if (reader != null) {
            if (ast.isAST1()) {
              // one expression, like Read[stream, Expression]
              return readExpression(reader, engine);
            }
            ReadOptions options = ReadOptions.of(arg1, ast, 3, engine);
            if (options == null) {
              return F.NIL;
            }
            return readTypes(ast.arg2(), reader, options, engine);
          }
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.Read, ex);
          return S.$Failed;
        }
      }
      return F.NIL;
    }

    /**
     * Read an object of the type <code>typeExpr</code>, or of each type of a list of types. The
     * list is <code>EndOfFile</code> if its first object finds the end of the input, and
     * <code>$Failed</code> if one of its objects cannot be read.
     */
    static IExpr readTypes(IExpr typeExpr, Reader reader, ReadOptions options, EvalEngine engine)
        throws IOException {
      if (typeExpr.isList()) {
        IAST list = (IAST) typeExpr;
        IASTAppendable result = F.ListAlloc(list.size());
        for (int i = 1; i < list.size(); i++) {
          IExpr temp = readTypes(list.get(i), reader, options, engine);
          if (temp == S.$Failed || (i == 1 && temp == S.EndOfFile)) {
            return temp;
          }
          result.append(temp);
        }
        return result;
      }
      return readTypeOrHold(typeExpr, reader, options, engine);
    }

    /**
     * Read one expression: everything up to a line break which ends a complete expression. A line
     * break inside a comment, a string or a bracket does not end it. A comment with no expression
     * before the line break or the end of the input which ends it is the statement
     * <code>Null</code>, as an empty statement is, and so is a line of white space; empty lines
     * are skipped. When the input ends with nothing but white space left, the result is
     * <code>EndOfFile</code>.
     */
    private static IExpr readExpression(Reader reader, EvalEngine engine) throws IOException {
      StringBuilder buf = new StringBuilder();
      int commentDepth = 0;
      int bracketDepth = 0;
      boolean inString = false;
      boolean content = false;
      boolean comment = false;
      boolean blank = false;
      boolean pendingParen = false;
      boolean pendingStar = false;
      while (true) {
        int c = reader.read();
        if (c < 0) {
          break;
        }
        buf.append((char) c);
        if (inString) {
          if (c == '\\') {
            int escaped = reader.read();
            if (escaped >= 0) {
              buf.append((char) escaped);
            }
          } else if (c == '"') {
            inString = false;
          }
          continue;
        }
        if (commentDepth > 0) {
          if (pendingStar && c == ')') {
            commentDepth--;
            comment = true;
            pendingStar = false;
          } else if (pendingParen && c == '*') {
            commentDepth++;
            pendingParen = false;
          } else {
            pendingStar = c == '*';
            pendingParen = c == '(';
          }
          continue;
        }
        if (pendingParen) {
          pendingParen = false;
          if (c == '*') {
            commentDepth = 1;
            continue;
          }
          // the '(' was an opening bracket after all
          bracketDepth++;
          content = true;
        }
        switch (c) {
          case '(':
            pendingParen = true;
            continue;
          case '"':
            inString = true;
            content = true;
            continue;
          case '[':
          case '{':
            bracketDepth++;
            content = true;
            continue;
          case ')':
          case ']':
          case '}':
            bracketDepth--;
            content = true;
            continue;
          case '\n':
          case '\r':
            if (content && bracketDepth <= 0) {
              try {
                return new ExprParser(engine).parse(buf.toString());
              } catch (SyntaxError se) {
                // not complete yet, e.g. a line which ends with an operator
              }
            } else if (!content && (comment || blank) && bracketDepth <= 0) {
              return S.Null;
            }
            continue;
          default:
            if (!Character.isWhitespace(c)) {
              content = true;
            } else if (!content) {
              // a line of white space only
              blank = true;
            }
        }
      }
      if (pendingParen) {
        content = true;
      }
      if (!content) {
        return comment && commentDepth == 0 ? S.Null : S.EndOfFile;
      }
      try {
        return new ExprParser(engine).parse(buf.toString());
      } catch (SyntaxError se) {
        return S.$Failed;
      }
    }

    /**
     * The format symbol a string names, <code>"Word"</code> is <code>Word</code>, or the argument
     * itself.
     */
    static IExpr formatSymbol(IExpr arg) {
      if (arg.isString()) {
        switch (arg.toString()) {
          case "Byte":
            return S.Byte;
          case "Character":
            return S.Character;
          case "Expression":
            return S.Expression;
          case "Number":
            return S.Number;
          case "Real":
            return S.Real;
          case "Record":
            return S.Record;
          case "String":
            return S.String;
          case "Word":
            return S.Word;
          default:
        }
      } else if (arg.isAST(S.Hold, 2)) {
        IExpr held = formatSymbol(arg.first());
        return held != arg.first() ? F.Hold(held) : arg;
      }
      return arg;
    }

    /**
     * Test if <code>format</code> is a valid format of <code>Read</code> or <code>ReadList</code>:
     * a format symbol or its name, held or not, or a list of them.
     *
     * @return <code>null</code> if it is valid, else the first invalid part
     */
    static IExpr invalidFormat(IExpr format) {
      if (format.isList()) {
        for (IExpr element : (IAST) format) {
          IExpr invalid = invalidFormat(element);
          if (invalid != null) {
            return invalid;
          }
        }
        return null;
      }
      IExpr symbol = formatSymbol(format);
      if (symbol.isAST(S.Hold, 2)) {
        symbol = symbol.first();
      }
      switch (symbol.isBuiltInSymbol() ? ((IBuiltInSymbol) symbol).ordinal() : -1) {
        case ID.Byte:
        case ID.Character:
        case ID.Expression:
        case ID.Number:
        case ID.Real:
        case ID.Record:
        case ID.String:
        case ID.Word:
          return null;
        default:
          return format;
      }
    }

    static IExpr readTypeOrHold(IExpr arg, Reader reader, ReadOptions options, EvalEngine engine)
        throws IOException {
      arg = formatSymbol(arg);
      if (arg.isAST(S.Hold, 2)) {
        IExpr holdArg = arg.first();
        if (!holdArg.isBuiltInSymbol()) {
          return F.$Failed;
        }
        IExpr temp = readType((IBuiltInSymbol) holdArg, reader, options, engine);
        if (temp == S.EndOfFile || temp == S.$Failed) {
          // the end of the input is EndOfFile, not Hold[EndOfFile]: a loop which reads until
          // EndOfFile never saw it
          return temp;
        }
        if (temp.isPresent()) {
          return F.Hold(temp);
        }
      } else if (!arg.isBuiltInSymbol()) {
        return F.$Failed;
      }
      return readType((IBuiltInSymbol) arg, reader, options, engine);
    }

    private static IExpr readType(IBuiltInSymbol arg2, Reader reader, ReadOptions options,
        EvalEngine engine) throws IOException {
      int headID = arg2.ordinal();
      if (headID > 0) {

        switch (headID) {
          case ID.Byte:
          case ID.Character:
            int character = reader.read();
            if (character < 0) {
              return S.EndOfFile;
            }
            return headID == ID.Byte ? F.ZZ(character) : F.$str((char) character);
          case ID.Expression:
            return readExpression(reader, engine);
          case ID.Number:
          case ID.Real:
            IExpr number = readNumber(reader);
            if (number == S.$Failed) {
              // Invalid real number found when reading from `1`.
              Errors.printMessage(S.Read, "readn", F.list(streamInMessage(options.stream)),
                  engine);
            } else if (headID == ID.Real && number.isInteger()) {
              return F.num(number.evalf());
            }
            return number;
          case ID.Record:
            return token(readToken(reader, options.recordSeparators, options.nullRecords));
          case ID.String:
            // the next line which is not empty, with the line break which ends it
            String line = readToken(reader, ReadOptions.LINE_BREAKS, false);
            if (line != null) {
              reader.skip(separatorLength(reader, ReadOptions.LINE_BREAKS));
            }
            return token(line);
          case ID.Word:
            return token(
                readToken(reader, options.wordAndRecordSeparators(), options.nullWords,
                    options.wordSeparators));
          default:
            break;
        }
      }
      return F.$Failed;
    }

    private static IExpr token(String token) {
      return token == null ? S.EndOfFile : F.$str(token);
    }

    /**
     * The length of the longest of the <code>separators</code> which the next characters of the
     * stream are, <code>0</code> if the stream does not stand at a separator. The stream is left
     * where it is.
     */
    static int separatorLength(Reader reader, String[] separators) throws IOException {
      String separator = matchedSeparator(reader, separators);
      return separator == null ? 0 : separator.length();
    }

    /**
     * The longest of the <code>separators</code> which the next characters of the stream are,
     * <code>null</code> if the stream does not stand at a separator. The stream is left where it
     * is.
     */
    private static String matchedSeparator(Reader reader, String[] separators) throws IOException {
      int maxLength = 0;
      for (String separator : separators) {
        maxLength = Math.max(maxLength, separator.length());
      }
      if (maxLength == 0) {
        return null;
      }
      reader.mark(maxLength);
      char[] ahead = new char[maxLength];
      int size = 0;
      while (size < maxLength) {
        int n = reader.read(ahead, size, maxLength - size);
        if (n <= 0) {
          break;
        }
        size += n;
      }
      reader.reset();
      String matched = null;
      for (String separator : separators) {
        // an empty separator separates nothing
        if (separator.length() > 0
            && (matched == null || separator.length() > matched.length())
            && separator.length() <= size
            && separator.contentEquals(java.nio.CharBuffer.wrap(ahead, 0, separator.length()))) {
          matched = separator;
        }
      }
      return matched;
    }

    /**
     * Read the characters up to the next separator, which stays in the stream. The separators the
     * stream stands at are skipped first: all of them, or with <code>nullTokens</code> only one,
     * so that two separators in a row have an empty token between them.
     *
     * @return <code>null</code> if the stream has nothing but separators left
     */
    static String readToken(Reader reader, String[] separators, boolean nullTokens)
        throws IOException {
      return readToken(reader, separators, nullTokens, null);
    }

    /**
     * {@link #readToken(Reader, String[], boolean)} where a separator of
     * <code>closingSeparators</code> at the very end of the input, skipped with
     * <code>nullTokens</code>, is followed by one more empty token: in <code>"a:"</code> the
     * separator <code>":"</code> stands between <code>"a"</code> and an empty word.
     */
    static String readToken(Reader reader, String[] separators, boolean nullTokens,
        String[] closingSeparators) throws IOException {
      String skipped = null;
      String separator = matchedSeparator(reader, separators);
      while (separator != null) {
        reader.skip(separator.length());
        skipped = separator;
        separator = nullTokens ? null : matchedSeparator(reader, separators);
      }
      reader.mark(1);
      if (reader.read() < 0) {
        if (nullTokens && skipped != null && closingSeparators != null
            && java.util.Arrays.asList(closingSeparators).contains(skipped)) {
          return "";
        }
        return null;
      }
      reader.reset();
      StringBuilder token = new StringBuilder();
      while (separatorLength(reader, separators) == 0) {
        int c = reader.read();
        if (c < 0) {
          break;
        }
        token.append((char) c);
      }
      return token.toString();
    }

    /**
     * Read a number written like <code>12</code>, <code>-3.5</code>, <code>2.5e-3</code> or
     * <code>2.5*^-3</code> after leading white space.
     *
     * @return the integer or real number, <code>EndOfFile</code> if only white space was left and
     *         <code>$Failed</code> if the next characters are no number (they stay in the stream)
     */
    private static IExpr readNumber(Reader reader) throws IOException {
      int c;
      do {
        reader.mark(1);
        c = reader.read();
      } while (c >= 0 && Character.isWhitespace(c));
      if (c < 0) {
        return S.EndOfFile;
      }
      reader.reset();
      // the stream goes back to the start of the number and then forward over the characters
      // which belong to it, so that a read which finds no number leaves the stream unchanged
      reader.mark(4096);
      final StringBuilder digits = new StringBuilder();
      // the length of the longest prefix of the characters read which is a number
      int numberLength = 0;
      int consumed = 0;
      int numberConsumed = 0;
      boolean real = false;
      boolean realNumber = false;
      int state = 0; // 0 sign, 1 mantissa, 2 exponent sign, 3 exponent
      while (consumed < 4000) {
        c = reader.read();
        if (c < 0) {
          break;
        }
        consumed++;
        if ((state == 0 || state == 2) && (c == '+' || c == '-')) {
          digits.append((char) c);
          state++;
          continue;
        }
        if (Character.isDigit(c)) {
          digits.append((char) c);
          state = state <= 1 ? 1 : 3;
        } else if (state <= 1 && c == '.' && !real) {
          digits.append('.');
          real = true;
          if (state == 0) {
            // ".5" has its digits still to come
            continue;
          }
        } else if (state == 1 && (c == 'e' || c == 'E')) {
          digits.append('e');
          real = true;
          state = 2;
          continue;
        } else if (state == 1 && c == '*' && reader.read() == '^') {
          consumed++;
          digits.append('e');
          real = true;
          state = 2;
          continue;
        } else {
          break;
        }
        if (state == 1 || state == 3) {
          // "3" and "3." and "2.5e-3" are numbers, "2.5e" and "-" are not
          numberLength = digits.length();
          numberConsumed = consumed;
          realNumber = real;
        }
      }
      reader.reset();
      if (numberLength == 0) {
        return S.$Failed;
      }
      reader.skip(numberConsumed);
      final String number = digits.substring(0, numberLength);
      try {
        return realNumber ? F.num(Double.parseDouble(number))
            : F.ZZ(new java.math.BigInteger(number));
      } catch (NumberFormatException nfe) {
        return S.$Failed;
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private static final class ReadLine extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isReadable(ast.arg1(), engine)) {
        try {
          // ReadLine[stream, TimeConstraint -> 10] is how a package reads a file it may have to
          // give up on. There is no waiting here - a stream over a file answers at once - so the
          // options say nothing this can act on, but they must not stop the line from being read.
          final Reader reader = textReader(ast.arg1(), engine);
          if (reader != null) {
            // the next line which is not empty; the line break which ends it stays in the stream.
            // There is nothing more to read: EndOfFile, which is what a loop reading a file line
            // by line stops on
            String line = Read.readToken(reader, ReadOptions.LINE_BREAKS, false);
            return line == null ? S.EndOfFile : F.stringx(line);
          }
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.ReadLine, ex);
          return S.$Failed;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /**
   * <code>StreamPosition[stream]</code>: the number of characters read from the stream so far.
   */
  private static final class StreamPosition extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1() instanceof InputStreamExpr && isReadable(ast.arg1(), engine)) {
        try {
          long position = ((InputStreamExpr) ast.arg1()).getStreamPosition();
          return position < 0 ? F.NIL : F.ZZ(position);
        } catch (IOException ex) {
          return Errors.printMessage(S.StreamPosition, ex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>SetStreamPosition(stream, n)</code> - continue reading a text stream after its first
   * <code>n</code> characters; <code>n = Infinity</code> moves to the end. Returns the new
   * position.
   */
  private static final class SetStreamPosition extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1() instanceof InputStreamExpr && isReadable(ast.arg1(), engine)) {
        InputStreamExpr stream = (InputStreamExpr) ast.arg1();
        try {
          long length = stream.textLength();
          if (length < 0) {
            return F.NIL;
          }
          long position;
          if (ast.arg2().isInfinity()) {
            position = length;
          } else {
            position = ast.arg2().toLongDefault();
            if (position == Long.MIN_VALUE) {
              // Non-negative machine-sized integer expected at position `2` in `1`
              return Errors.printPositionMessage(S.SetStreamPosition, "intnm", ast, 2, engine);
            }
            if (position < 0) {
              // a negative position counts from the end
              position += length;
            }
            if (position < 0 || position > length) {
              // the position stays where it was
              Errors.printMessage(S.SetStreamPosition, "stmrng", F.List(stream, ast.arg2()),
                  engine);
              return F.ZZ(stream.getStreamPosition());
            }
          }
          long newPosition = stream.setStreamPosition(position);
          return newPosition < 0 ? F.NIL : F.ZZ(newPosition);
        } catch (IOException ex) {
          return Errors.printMessage(S.SetStreamPosition, ex, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * <code>Skip(stream, type)</code> - read one object of the type from the stream and drop it;
   * <code>Skip(stream, type, n)</code> - drop <code>n</code> objects. Returns <code>Null</code>, or
   * <code>EndOfFile</code> if the stream ended first.
   */
  private static final class Skip extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof InputStreamExpr) || !isReadable(ast.arg1(), engine)) {
        return F.NIL;
      }
      int n = 1;
      if (ast.isAST3()) {
        n = ast.arg3().toIntDefault();
        if (n < 0) {
          // Non-negative machine-sized integer expected at position `2` in `1`
          return Errors.printPositionMessage(S.Skip, "intnm", ast, 3, engine);
        }
      }
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        IExpr read = engine.evaluate(F.binaryAST2(S.Read, ast.arg1(), ast.arg2()));
        if (read == S.EndOfFile) {
          return S.EndOfFile;
        }
        if (read.isAST(S.Read) || read == S.$Failed) {
          return S.$Failed;
        }
      }
      return S.Null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /** The key of the list of open streams in the engine's remember map. */
  private static final Object OPEN_STREAMS_KEY = new Object();

  private static IAST openStreams(EvalEngine engine) {
    IExpr streams = engine.getRemember(OPEN_STREAMS_KEY);
    return streams == null ? F.CEmptyList : (IAST) streams;
  }

  /** Record a stream which was opened in this session, so that <code>Streams()</code> lists it. */
  private static IExpr opened(IExpr stream, EvalEngine engine) {
    if ((stream instanceof InputStreamExpr || stream instanceof OutputStreamExpr)
        && stream != OutputStreamExpr.standardOutput()) {
      IASTAppendable streams = openStreams(engine).copyAppendable();
      streams.append(stream);
      engine.putRememberMap(OPEN_STREAMS_KEY, streams);
    }
    return stream;
  }

  /** Forget a stream which is closed. */
  private static void closed(IExpr stream, EvalEngine engine) {
    IAST streams = openStreams(engine);
    IASTAppendable kept = F.ListAlloc(streams.argSize());
    for (IExpr each : streams) {
      if (each != stream) {
        kept.append(each);
      }
    }
    engine.putRememberMap(OPEN_STREAMS_KEY, kept);
  }

  /**
   * <code>Streams()</code> - the standard output stream and every stream opened in this session
   * which is not closed yet; <code>Streams("name")</code> - those with the name.
   */
  private static final class Streams extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IASTAppendable result = F.ListAlloc();
      result.append(OutputStreamExpr.standardOutput());
      result.append(standardStream(F.stringx("stderr"), engine));
      result.appendArgs(openStreams(engine));
      if (ast.isAST0()) {
        return result;
      }
      if (!ast.arg1().isString()) {
        // String expected at position `1` in `2`.
        return Errors.printPositionMessage(S.Streams, "string", ast, 1, engine);
      }
      String name = ast.arg1().toString();
      return result.select(stream -> name.equals(streamName(stream)));
    }

    private static String streamName(IExpr stream) {
      if (stream instanceof InputStreamExpr) {
        return ((InputStreamExpr) stream).getStreamName();
      }
      if (stream instanceof OutputStreamExpr) {
        return ((OutputStreamExpr) stream).getStreamName();
      }
      return null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }
  }

  private static final class ReadList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr source = ast.arg1();
      if (!source.isString() && !(source instanceof InputStreamExpr)
          && !(source instanceof FileExpr) && SocketFunctions.entryOf(source) == null) {
        // `1` is not string, InputStream[], or OutputStream[].
        return Errors.printMessage(S.ReadList, "stream", F.list(source), engine);
      }
      if (ast.argSize() >= 2 && !ast.arg2().isRuleAST()
          && (source.isString() || source instanceof InputStreamExpr)) {
        // a File or a socket also reads a list of binary types like "Integer8"
        final IExpr invalid = Read.invalidFormat(ast.arg2());
        if (invalid != null) {
          // `1` is not a valid format specification.
          return Errors.printMessage(S.ReadList, "readf", F.list(invalid), engine);
        }
      }
      if (source.isString() && Config.isFileSystemEnabled(engine)) {
        // the name is resolved like any other one the user gives: against the session directory
        // of a sandbox, which refuses one outside of it
        final File file = FileSandbox.resolveRead(S.ReadList, source.toString(), engine);
        if (file == null || !file.exists()) {
          // Cannot open `1`.
          Errors.printMessage(S.ReadList, "noopen", F.list(source), engine);
          return S.$Failed;
        }
      }
      if (source instanceof InputStreamExpr && isReadable(source, engine)) {
        return readListFromStream((InputStreamExpr) source, ast, engine);
      }
      if (Config.isFileSystemEnabled(engine)) {
        InputStreamExpr opened = null;
        try {
          opened = openUnlessOpen(ast.arg1(), engine);
          final DataInput reader =
              opened != null ? opened.getDataInput() : getDataInput(ast.arg1(), engine);
          if (reader != null) {
            if (ast.argSize() >= 2) {
              IExpr typeExpr = ast.arg2();
              if (typeExpr.isList()) {
                return F.mapList((IAST) typeExpr, t -> readType(reader, t.toString()));
              }
            }
            int n = Integer.MAX_VALUE;
            if (ast.isAST3()) {
              n = ast.arg3().toMachineInt();
              if (n <= 0) {
                // Non-negative machine-sized integer expected at position `2` in `1`
                return Errors.printPositionMessage(S.ReadList, "intnm", ast, 3, engine);
              }
            }
            // "String" is String
            IExpr type = ast.isAST2() ? Read.formatSymbol(ast.arg2()) : S.Expression;
            if (type == S.Expression || type == S.String) {
              IASTAppendable result = F.ListAlloc();
              int counter = 0;
              try {
                do {
                  String line = reader.readLine();
                  if (line == null) {
                    break;
                  }
                  if (line.trim().length() == 0) {
                    continue;
                  }
                  if (type == S.String) {
                    result.append(F.stringx(line));
                    counter++;
                  } else {
                    IExpr toExpr = S.ToExpression.ofNIL(engine, F.stringx(line));
                    if (toExpr.isPresent() && toExpr != S.$Failed) {
                      result.append(toExpr);
                      counter++;
                    }
                  }
                  if (counter >= n) {
                    break;
                  }
                } while (true);
              } catch (IOException e) {
                //
              }
              if (result.isPresent()) {
                return result;
              }
            }
          }
        } catch (EOFException ex) {
          return S.EndOfFile;
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.ReadList, ex);
          return S.$Failed;
        } finally {
          closeQuietly(opened);
        }
      }
      return F.NIL;
    }

    /**
     * <code>ReadList[stream, type, RecordLists -> True]</code>: the elements of each line of the
     * stream in a list of their own; empty lines are left out.
     */
    private static @AllowNIL IExpr readRecordLists(InputStreamExpr stream, IAST ast, ReadOptions options,
        EvalEngine engine) {
      if (ast.argSize() > 2) {
        return F.NIL;
      }
      final IExpr type = ast.argSize() >= 2 ? ast.arg2() : S.Expression;
      final IASTAppendable result = F.ListAlloc();
      try {
        final Reader reader = stream.getReader();
        StringBuilder line = new StringBuilder();
        boolean end = false;
        while (!end) {
          int c = reader.read();
          if (c >= 0 && c != '\n') {
            line.append((char) c);
            continue;
          }
          end = c < 0;
          engine.checkTimeLimit();
          if (line.toString().trim().isEmpty()) {
            line.setLength(0);
            continue;
          }
          final Reader lineReader = new java.io.StringReader(line.toString());
          line.setLength(0);
          final IASTAppendable record = F.ListAlloc();
          while (true) {
            IExpr element = Read.readTypeOrHold(type, lineReader, options, engine);
            if (element == S.EndOfFile) {
              break;
            }
            if (element == S.$Failed) {
              return S.$Failed;
            }
            record.append(element);
          }
          result.append(record);
        }
      } catch (IOException ex) {
        return Errors.printMessage(S.ReadList, ex, engine);
      }
      return result;
    }

    /**
     * <code>ReadList[stream, type, n]</code> on an open stream: <code>Read[stream, type]</code>
     * repeated until <code>EndOfFile</code>, at most <code>n</code> times. An expression may run
     * over several lines. An object which cannot be read ends the list as <code>$Failed</code>.
     */
    private static @AllowNIL IExpr readListFromStream(InputStreamExpr stream, IAST ast, EvalEngine engine) {
      int optionsStart = ast.size();
      while (optionsStart > 2 && ast.get(optionsStart - 1).isRuleAST()) {
        optionsStart--;
      }
      ReadOptions options = ReadOptions.of(stream, ast, optionsStart, engine);
      if (options == null) {
        // an unknown option
        return F.NIL;
      }
      ast = ast.copyUntil(optionsStart);
      if (options.recordLists) {
        return readRecordLists(stream, ast, options, engine);
      }
      int n = Integer.MAX_VALUE;
      if (ast.isAST3()) {
        n = ast.arg3().toMachineInt();
        if (n < 0) {
          // Non-negative machine-sized integer expected at position `2` in `1`
          return Errors.printPositionMessage(S.ReadList, "intnm", ast, 3, engine);
        }
      }
      final IExpr type = ast.argSize() >= 2 ? ast.arg2() : S.Expression;
      final IASTAppendable result = F.ListAlloc();
      try {
        final Reader reader = stream.getReader();
        while (result.argSize() < n) {
          IExpr element = Read.readTypes(type, reader, options, engine);
          if (element == S.EndOfFile) {
            break;
          }
          engine.checkTimeLimit();
          result.append(element);
          if (element == S.$Failed) {
            break;
          }
        }
      } catch (IOException ex) {
        return Errors.printMessage(S.ReadList, ex, engine);
      }
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /**
   * <code>ReadByteArray["file"]</code>: the whole file as a <code>ByteArray</code>.
   *
   * <p>
   * A file with nothing in it answers <code>EndOfFile</code>, as reading anything at the end of a
   * file does. This is how a web server reads what it is about to send, so the answer has to be a
   * byte array whether the file is text or not.
   */
  private static final class ReadByteArray extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      byte[] bytes = null;
      if (arg1 instanceof ByteArrayExpr) {
        bytes = ((ByteArrayExpr) arg1).toData();
      } else {
        SocketEntry socket = SocketFunctions.entryOf(arg1);
        if (socket != null) {
          bytes = socket.take(-1);
          if (bytes.length == 0 && (socket.isEndOfStream() || socket.isClosed())) {
            return S.EndOfFile;
          }
        }
      }
      if (bytes == null) {
        if (!Config.isFileSystemEnabled(engine)) {
          return F.NIL;
        }
        String fileName = arg1 instanceof FileExpr ? ((FileExpr) arg1).toData().toString()
            : arg1.isString() ? arg1.toString() : null;
        if (fileName == null) {
          return F.NIL;
        }
        Path file = FileSandbox.resolveReadPath(S.ReadByteArray, fileName, engine);
        if (file == null) {
          return F.NIL;
        }
        if (!Files.isRegularFile(file)) {
          // Cannot open `1`.
          Errors.printMessage(S.ReadByteArray, "noopen", F.list(F.stringx(fileName)), engine);
          return S.$Failed;
        }
        try {
          bytes = Files.readAllBytes(file);
        } catch (IOException ioe) {
          Errors.printMessage(S.ReadByteArray, ioe);
          return S.$Failed;
        }
      }
      if (bytes.length == 0) {
        return S.EndOfFile;
      }
      return ByteArrayExpr.newInstance(bytes);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * The text of a terminator made of strings only, as <code>"--"</code> or <code>"-" ~~ "-"</code>;
   * <code>null</code> for any other pattern.
   */
  private static String literalTerminator(IExpr terminator) {
    if (terminator.isString()) {
      return terminator.toString();
    }
    if (terminator.isAST(S.StringExpression) && ((IAST) terminator).forAll(x -> x.isString())) {
      StringBuilder buf = new StringBuilder();
      ((IAST) terminator).forEach(x -> buf.append(x.toString()));
      return buf.toString();
    }
    return null;
  }

  /**
   * <code>ReadString[stream]</code> and <code>ReadString[stream, terminator]</code>.
   *
   * <p>
   * With a terminator the stream is read up to the first place it matches, and the text before it
   * is the answer. A literal terminator (a string, or strings joined by <code>~~</code>) stays in
   * the stream, and a read which starts at one skips it first, so <code>"a b c"</code> is read as
   * <code>"a"</code>, <code>"b"</code>, <code>"c"</code> and a character read in between finds the
   * separator. Any other string pattern is consumed with the text before it: a file written in
   * sections is read back that way - a notebook is a run of cells separated by lines of dashes,
   * which are matched by patterns.
   *
   * @return the text read, or <code>EndOfFile</code> when the stream had nothing left
   */
  private static @AllowNIL IExpr readFromStream(InputStreamExpr stream, IAST ast, EvalEngine engine) {
    IExpr terminator = F.NIL;
    for (int i = 2; i < ast.size(); i++) {
      IExpr argument = ast.get(i);
      if (argument.isRuleAST()) {
        // TimeConstraint and the like: there is no waiting on a stream over a file
        continue;
      }
      terminator = argument;
      break;
    }
    String rest;
    try {
      Reader reader = stream.getReader();
      StringBuilder buffer = new StringBuilder();
      char[] chunk = new char[8192];
      int read;
      while ((read = reader.read(chunk)) > 0) {
        buffer.append(chunk, 0, read);
      }
      rest = buffer.toString();
    } catch (IOException ioe) {
      return Errors.printMessage(S.ReadString, ioe, engine);
    }
    if (rest.isEmpty()) {
      stream.pushBack("");
      return S.EndOfFile;
    }
    if (terminator.isNIL() || terminator == S.EndOfFile) {
      stream.pushBack("");
      return F.stringx(rest);
    }
    final String literal = literalTerminator(terminator);
    if (literal != null && !literal.isEmpty()) {
      if (rest.startsWith(literal)) {
        rest = rest.substring(literal.length());
        if (rest.isEmpty()) {
          stream.pushBack("");
          return S.EndOfFile;
        }
      }
      int index = rest.indexOf(literal);
      if (index >= 0) {
        stream.pushBack(rest.substring(index));
        return F.stringx(rest.substring(0, index));
      }
      stream.pushBack("");
      return F.stringx(rest);
    }
    String regex = IStringX.toRegexString(terminator, false, ast, IStringX.REGEX_LONGEST,
        new java.util.HashMap<ISymbol, String>(), engine);
    if (regex == null) {
      stream.pushBack(rest);
      return F.NIL;
    }
    try {
      java.util.regex.Matcher matcher =
          java.util.regex.Pattern.compile(regex, java.util.regex.Pattern.MULTILINE).matcher(rest);
      // a terminator which starts with ___ or __ matches somewhere only if it matches from the
      // first character on, so one anchored attempt answers it. find() would try again from every
      // position, each attempt running to the end: quadratic, and a WLJS notebook in the older
      // format - 4 MB without the %Notebook% header its reader looks for - never finished loading
      boolean leadingAnything = regex.startsWith("[\\s\\S]*") || regex.startsWith("[\\s\\S]+");
      if (leadingAnything ? matcher.lookingAt() : matcher.find()) {
        stream.pushBack(rest.substring(matcher.end()));
        return F.stringx(rest.substring(0, matcher.start()));
      }
    } catch (java.util.regex.PatternSyntaxException pse) {
      stream.pushBack(rest);
      return F.NIL;
    }
    if (!terminator.isString()) {
      // a pattern which never matches is reported, and - everything
      // which is left is still the answer. The WLJS notebook reader then rejects its older file
      // format at the header check that follows. Specified terminator not found.
      Errors.printMessage(S.ReadString, "notfound", F.List(), engine);
    }
    // a terminator which never comes: everything which is left is the answer
    stream.pushBack("");
    return F.stringx(rest);
  }

  private static final class ReadString extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1() instanceof InputStreamExpr) {
        return readFromStream((InputStreamExpr) ast.arg1(), ast, engine);
      }
      SocketEntry socket = SocketFunctions.entryOf(ast.arg1());
      if (socket != null) {
        byte[] bytes = socket.take(-1);
        if (bytes.length == 0 && (socket.isEndOfStream() || socket.isClosed())) {
          return S.EndOfFile;
        }
        return F.stringx(new String(bytes, StandardCharsets.UTF_8));
      }
      if (Config.isFileSystemEnabled(engine)) {
        if (!(ast.arg1() instanceof IStringX)) {
          return Errors.printPositionMessage(ast.topHead(), "string", ast, 1, engine);
        }
        String arg1 = ast.arg1().toString();
        if (arg1.startsWith("https://") || arg1.startsWith("http://")) {
          try (java.io.InputStream in = org.matheclipse.core.io.WebFetch.open(arg1, engine)) {
            String str = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return F.stringx(str);
          } catch (IOException ex) {
            return Errors.printMessage(S.ReadString, ex);
          }
        }
        Path file = FileSandbox.resolveReadPath(S.ReadString, arg1, engine);
        if (file == null) {
          return F.NIL;
        }
        if (Files.isRegularFile(file)) {
          try {
            String str = Files.readString(file, Charset.defaultCharset());
            return F.stringx(str);
          } catch (IOException ex) {
            Errors.printMessage(S.ReadString, ex);
          }
          return S.Null;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  /**
   * <pre>
   * <code>Save(&quot;path-to-filename&quot;, expression)
   * </code>
   * </pre>
   * 
   * <p>
   * if the file system is enabled, export the <code>FullDefinition</code> of the
   * <code>expression</code> to the &quot;path-to-filename&quot; file. The saved file can be
   * imported with <code>Get</code>.
   * </p>
   * 
   * <pre>
   * <code>Save(&quot;path-to-filename&quot;, &quot;Global`*&quot;)
   * </code>
   * </pre>
   * 
   * <p>
   * if the file system is enabled, export the <code>FullDefinition</code> of all symbols in the
   * <code>&quot;Global</code>*&quot;` context to the &quot;path-to-filename&quot; file.
   * </p>
   * 
   * <h3>Examples</h3>
   * <p>
   * Save a definition with dependent symbol definitions into temporary file
   * </p>
   * 
   * <pre>
   * <code>&gt;&gt; g(x_) := x^3;
   * 
   * &gt;&gt; g(x_,y_) := f(x,y); 
   * 
   * &gt;&gt; SetAttributes(f, Listable); 
   * 
   * &gt;&gt; f(x_) := g(x^2); 
   * 
   * &gt;&gt; temp = FileNameJoin({$TemporaryDirectory, \&quot;savedlist.txt\&quot;});Print(temp); 
   * 
   * &gt;&gt; Save(temp, {f,g}) 
   *  
   * &gt;&gt; ClearAll(f,g) 
   *   
   * &gt;&gt; &quot;Attributes(f)  
   * 
   * &gt;&gt; {f(2),g(7)}
   * 
   * &gt;&gt; Get(temp) 
   *      
   * &gt;&gt; {f(2),g(7)} 
   * {64,343}
   * 
   * &gt;&gt; Attributes(f) 
   * {Listable}
   * </code>
   * </pre>
   * 
   * <h3>Related terms</h3>
   * <p>
   * <a href="BinaryDeserialize.md">BinaryDeserialize</a>,
   * <a href="BinarySerialize.md">BinarySerialize</a>, <a href="ByteArray.md">ByteArray</a>,
   * <a href="ByteArrayQ.md">ByteArrayQ</a>, <a href="Export.md">Export</a>,
   * <a href="Import.md">Import</a>
   * </p>
   */
  private static final class Save extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {

        if (!(ast.arg1() instanceof IStringX)) {
          // String expected at position `1` in `2`.
          return Errors.printPositionMessage(S.Save, "string", ast, 1, engine);
        }
        IStringX fileName = (IStringX) ast.arg1();
        IExpr arg2 = ast.arg2();

        IAST symbolsList = F.NIL;
        if (arg2.isSymbol()) {
          symbolsList = arg2.makeList();
        } else if (arg2.isListOf(S.Symbol)) {
          symbolsList = (IAST) arg2;
        } else if (arg2.isString()) {
          boolean ignoreCase = false;
          symbolsList = Documentation.getSymbolsByPattern(arg2, ignoreCase, ast, engine);
        }
        if (symbolsList.isPresent()) {
          // written to be read back with Get: keep \[FormalK] a formal symbol
          String str = ISymbol.fullDefinitionListToString(symbolsList, false);
          File outFile = FileSandbox.resolveWrite(S.Save, fileName.toString(), engine);
          if (outFile == null) {
            return F.NIL;
          }
          try (FileWriter writer = new FileWriter(outFile)) {
            writer.write(str);
          } catch (IOException ex) {
            return Errors.printMessage(S.Save, ex);
          }
          return S.Null;
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDREST);
    }
  }

  private static final class StringToStream extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a stream over a string reads no file, so it needs no file system access
      if (ast.isAST1()) {
        IExpr arg1 = ast.arg1();
        if (arg1.isString()) {
          return opened(InputStreamExpr.ofString(arg1.toString()), engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }
  }


  /**
   * What a stream to a file answers to <code>Streams</code> and prints as: the file's path, or in a
   * session confined to a directory its name there.
   */
  private static String streamName(File file, EvalEngine engine) throws IOException {
    return FileSandbox.displayName(file.toPath(), file.getCanonicalPath(), engine);
  }

  private static final class Uncompress extends AbstractFunctionEvaluator {

    /** The most characters a compressed string may inflate to. */
    private static final int MAX_UNCOMPRESSED_CHARS = 64 * 1024 * 1024;

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!(arg1 instanceof IStringX)) {
        return F.NIL;
      }
      String compressedString = ast.arg1().toString();

      // the wire format: "1:" and a zlib-compressed token stream
      IExpr wolframLanguage = WMACompress.uncompress(compressedString, engine);
      if (wolframLanguage != null) {
        return wrapUncompressed(ast, wolframLanguage);
      }

      try {
        // Decode Base64
        byte[] compressedBytes = Base64.getDecoder().decode(compressedString);

        // Decompress GZIP
        try (ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(compressedBytes);
            GZIPInputStream gzipInputStream = new GZIPInputStream(byteArrayInputStream);
            InputStreamReader reader =
                new InputStreamReader(gzipInputStream, StandardCharsets.UTF_8);
            BufferedReader buffered = new BufferedReader(reader)) {

          StringBuilder output = new StringBuilder();
          String line;
          while ((line = buffered.readLine()) != null) {
            output.append(line);
            if (output.length() > MAX_UNCOMPRESSED_CHARS) {
              // a compressed string is input of a user, and a short one can stand for gigabytes
              throw new IOException(
                  "the string inflates to more than " + MAX_UNCOMPRESSED_CHARS + " characters");
            }
          }

          String inputFormStr = output.toString();
          // Parse string in InputForm back to IExpr
          IExpr parsed = engine.parse(inputFormStr);
          return ast.isAST2() ? wrapUncompressed(ast, parsed) : engine.evaluate(parsed);
        }
      } catch (IOException e) {
        Errors.printMessage(S.Uncompress, e, engine);
      } catch (MathException e) {
        Errors.printMessage(S.Uncompress, e, engine);
      } catch (IllegalArgumentException iae) {
        // Compressed data `1` is corrupt and does not represent an expression.
        Errors.printMessage(S.Uncompress, "corrupt", F.List(ast.arg1()), engine);
      }
      return F.NIL;
    }

    /**
     * <code>Uncompress(s, h)</code> wraps the expression in <code>h</code> before it is evaluated,
     * so that a head like <code>Hold</code> keeps it unevaluated.
     */
    private static IExpr wrapUncompressed(final IAST ast, IExpr expr) {
      return ast.isAST2() ? F.unaryAST1(ast.arg2(), expr) : expr;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   * <code>URLParse["url"]</code>: a URL taken apart into its pieces.
   *
   * <p>
   * The answer is an association of <code>"Scheme"</code>, <code>"User"</code>,
   * <code>"Domain"</code>, <code>"Port"</code>, <code>"Path"</code>, <code>"Query"</code> and
   * <code>"Fragment"</code>. A piece the URL does not carry is <code>None</code>; the path is the
   * list of its segments, so an absolute path begins with an empty one; the query is a list of
   * rules, and a key written without a value has the value <code>None</code>. Percent escapes in
   * the path and the query are decoded, which is what makes the answer usable for routing.
   *
   * <p>
   * With a second argument only that part is answered, and with a list of them a list.
   */
  private static final class URLParse extends AbstractFunctionEvaluator {

    /** scheme, user, domain, port, path, query, fragment */
    private static final java.util.regex.Pattern URL = java.util.regex.Pattern
        .compile("\\A(?:([A-Za-z][A-Za-z0-9+.-]*):)?(?://(?:([^@/?#]*)@)?([^:/?#]*)(?::([0-9]+))?)?"
            + "([^?#]*)(?:\\?([^#]*))?(?:#(.*))?\\z");

    private static final String[] PART_NAMES =
        {"Scheme", "User", "Domain", "Port", "Path", "Query", "Fragment"};

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isString()) {
        return F.NIL;
      }
      IAssociation parsed = parse(ast.arg1().toString());
      if (parsed == null) {
        return F.NIL;
      }
      if (ast.isAST1()) {
        return parsed;
      }
      IExpr spec = ast.arg2();
      if (spec.isList()) {
        return F.mapList((IAST) spec, part -> partOf(parsed, part));
      }
      return partOf(parsed, spec);
    }

    private static IExpr partOf(IAssociation parsed, IExpr part) {
      IExpr value = parsed.getValue(part.isString() ? part : F.stringx(part.toString()));
      return value == null ? S.Missing : value;
    }

    private static IAssociation parse(String url) {
      java.util.regex.Matcher matcher = URL.matcher(url);
      if (!matcher.matches()) {
        return null;
      }
      IASTAppendable rules = F.ListAlloc(PART_NAMES.length);
      rules.append(F.Rule(F.stringx("Scheme"), stringOrNone(matcher.group(1))));
      rules.append(F.Rule(F.stringx("User"), stringOrNone(matcher.group(2))));
      rules.append(F.Rule(F.stringx("Domain"), stringOrNone(matcher.group(3))));
      String port = matcher.group(4);
      rules.append(F.Rule(F.stringx("Port"), port == null ? S.None : F.ZZ(Integer.parseInt(port))));
      rules.append(F.Rule(F.stringx("Path"), pathSegments(matcher.group(5))));
      rules.append(F.Rule(F.stringx("Query"), queryRules(matcher.group(6))));
      rules.append(F.Rule(F.stringx("Fragment"), stringOrNone(matcher.group(7))));
      return F.assoc(rules);
    }

    private static IExpr stringOrNone(String part) {
      return part == null || part.isEmpty() ? S.None : F.stringx(part);
    }

    private static IAST pathSegments(String path) {
      if (path == null || path.isEmpty()) {
        return F.CEmptyList;
      }
      String[] segments = path.split("/", -1);
      IASTAppendable result = F.ListAlloc(segments.length);
      for (String segment : segments) {
        result.append(F.stringx(decode(segment)));
      }
      return result;
    }

    private static IAST queryRules(String query) {
      if (query == null || query.isEmpty()) {
        return F.CEmptyList;
      }
      String[] pairs = query.split("&");
      IASTAppendable result = F.ListAlloc(pairs.length);
      for (String pair : pairs) {
        if (pair.isEmpty()) {
          continue;
        }
        int equals = pair.indexOf('=');
        if (equals < 0) {
          result.append(F.Rule(F.stringx(decode(pair)), S.None));
        } else {
          result.append(F.Rule(F.stringx(decode(pair.substring(0, equals))),
              F.stringx(decode(pair.substring(equals + 1)))));
        }
      }
      return result;
    }

    private static String decode(String text) {
      try {
        return URLDecoder.decode(text, StandardCharsets.UTF_8);
      } catch (IllegalArgumentException iae) {
        // a percent which does not introduce two hex digits is not an escape
        return text;
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>URLBuild[{segments}]</code>, <code>URLBuild[assoc]</code>,
   * <code>URLBuild[…, query]</code>: a URL put back together.
   *
   * <p>
   * The inverse of {@link URLParse}: a list of path segments joins with <code>/</code>, an
   * association is assembled from the parts it carries, and a query given as rules is appended
   * with its keys and values percent-escaped in the <code>CharacterEncoding</code> of the options.
   */
  private static final class URLBuild extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isAST(S.URL, 2) && arg1.first().isString()) {
        arg1 = arg1.first();
      }
      if (!(arg1 instanceof IAssociation || arg1.isString() || arg1.isList())) {
        return F.NIL;
      }
      Charset charset = urlCharset(ast);
      if (charset == null) {
        return F.NIL;
      }
      int argSize = isCharacterEncoding(ast.last()) ? ast.argSize() - 1 : ast.argSize();
      // the options "SortQueries" and "RemoveEmptyQueries"
      boolean sort = false;
      boolean removeEmpty = false;
      while (argSize > 1 && ast.get(argSize).isRuleAST()
          && isQueryOption(ast.get(argSize).first())) {
        IExpr option = ast.get(argSize);
        if (isOption(option.first(), S.SortQueries, "SortQueries")) {
          sort = option.second().isTrue();
        } else {
          removeEmpty = option.second().isTrue();
        }
        argSize--;
      }
      if (argSize > 2) {
        return F.NIL;
      }
      StringBuilder url = new StringBuilder();
      IExpr query = argSize == 2 ? ast.arg2() : F.NIL;
      if (arg1.isString() && (sort || removeEmpty || query.isPresent())) {
        // a query in the URL string is joined with the new one
        String base = arg1.toString();
        int questionMark = base.indexOf('?');
        int hash = base.indexOf('#');
        String fragment = hash >= 0 ? base.substring(hash) : "";
        if (hash >= 0) {
          base = base.substring(0, hash);
        }
        List<String> parts = new ArrayList<String>();
        if (questionMark >= 0 && questionMark < base.length()) {
          for (String part : base.substring(questionMark + 1).split("&")) {
            if (!part.isEmpty()) {
              parts.add(part);
            }
          }
          base = base.substring(0, questionMark);
        }
        if (query.isString()) {
          parts.add(query.toString());
        } else if (query.isPresent()) {
          IAST rules = queryRules(query);
          if (rules.isNIL()) {
            return F.NIL;
          }
          if (removeEmpty) {
            rules = removeEmptyQueries(rules);
          }
          String encoded = encodeQuery(rules, charset);
          if (!encoded.isEmpty()) {
            parts.add(encoded);
          }
        }
        if (sort) {
          List<String> single = new ArrayList<String>();
          for (String part : parts) {
            single.addAll(java.util.Arrays.asList(part.split("&")));
          }
          single.sort((x, y) -> queryKey(x).compareTo(queryKey(y)));
          parts = single;
        }
        url.append(base);
        if (!parts.isEmpty()) {
          url.append('?').append(String.join("&", parts));
        }
        url.append(fragment);
        return F.stringx(url.toString());
      }
      if (arg1 instanceof IAssociation) {
        IAssociation parts = (IAssociation) arg1;
        IExpr scheme = parts.getValue(F.stringx("Scheme"));
        if (scheme != null && scheme.isString()) {
          url.append(scheme.toString()).append(':');
        }
        IExpr domain = parts.getValue(F.stringx("Domain"));
        if (domain != null && domain.isString()) {
          url.append("//");
          IExpr user = parts.getValue(F.stringx("User"));
          if (user != null && user.isString()) {
            url.append(user.toString()).append('@');
          }
          url.append(domain.toString());
          IExpr port = parts.getValue(F.stringx("Port"));
          if (port != null && (port.isInteger() || port.isString())) {
            url.append(':').append(port.toString());
          }
        }
        IExpr path = parts.getValue(F.stringx("Path"));
        if (path != null) {
          String pathText = pathString(path);
          if (domain != null && domain.isString() && !pathText.isEmpty()
              && !pathText.startsWith("/")) {
            // the path of an absolute URL starts with a slash
            url.append('/');
          }
          url.append(pathText);
        }
        if (query.isNIL()) {
          IExpr parsedQuery = parts.getValue(F.stringx("Query"));
          if (parsedQuery != null) {
            query = parsedQuery;
          }
        }
        String queryString = queryString(query, charset);
        if (!queryString.isEmpty()) {
          url.append('?').append(queryString);
        }
        IExpr fragment = parts.getValue(F.stringx("Fragment"));
        if (fragment != null && fragment.isString()) {
          url.append('#').append(fragment.toString());
        }
        return F.stringx(url.toString());
      }
      url.append(pathString(arg1));
      String queryString = queryString(query, charset);
      if (!queryString.isEmpty()) {
        url.append('?').append(queryString);
      }
      return F.stringx(url.toString());
    }

    private static String pathString(IExpr path) {
      if (path.isString()) {
        return path.toString();
      }
      if (!path.isList()) {
        return "";
      }
      IAST segments = (IAST) path;
      StringBuilder result = new StringBuilder();
      for (int i = 1; i < segments.size(); i++) {
        if (i > 1) {
          result.append('/');
        }
        result.append(
            segments.get(i).isString() ? segments.get(i).toString() : segments.get(i).toString());
      }
      return result.toString();
    }

    private static String queryString(IExpr query, Charset charset) {
      if (query.isNIL() || query.isEmptyList()) {
        return "";
      }
      if (query.isString()) {
        return query.toString();
      }
      IAST rules = queryRules(query);
      return rules.isPresent() ? encodeQuery(rules, charset) : "";
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_5;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /** <code>name</code> is the option symbol or its name as a string. */
  private static boolean isOption(IExpr name, IExpr symbol, String text) {
    return name == symbol || name.isString(text);
  }

  /** The option names <code>"SortQueries"</code> and <code>"RemoveEmptyQueries"</code>. */
  private static boolean isQueryOption(IExpr name) {
    return isOption(name, S.SortQueries, "SortQueries")
        || isOption(name, S.RemoveEmptyQueries, "RemoveEmptyQueries");
  }

  /** The key of an encoded query part <code>key=value</code>. */
  private static String queryKey(String part) {
    int equal = part.indexOf('=');
    return equal >= 0 ? part.substring(0, equal) : part;
  }

  /** A query value which is written without <code>=value</code>. */
  private static boolean isEmptyQueryValue(IExpr value) {
    return value == S.None || value == S.Missing || value.isAST(S.Missing);
  }

  /** The rules without the ones whose value is empty, <code>None</code> or missing. */
  private static IAST removeEmptyQueries(IAST rules) {
    return rules.select(x -> !(x.isRuleAST() && (isEmptyQueryValue(x.second())
        || (x.second().isString() && x.second().toString().isEmpty()))));
  }

  /** The rule which sets the option <code>CharacterEncoding</code>, as a last argument. */
  private static boolean isCharacterEncoding(IExpr arg) {
    return arg.isRuleAST() && arg.first() == S.CharacterEncoding;
  }

  /**
   * The character set of a URL function, given by a <code>CharacterEncoding</code> rule as last
   * argument of <code>ast</code>; UTF-8 without one.
   *
   * @return <code>null</code> if no character set of this name is known
   */
  private static Charset urlCharset(IAST ast) {
    if (ast.argSize() < 2 || !isCharacterEncoding(ast.last())) {
      return StandardCharsets.UTF_8;
    }
    IExpr encoding = ast.last().second();
    if (!encoding.isString()) {
      return encoding.isAutomatic() ? StandardCharsets.UTF_8 : null;
    }
    switch (encoding.toString()) {
      case "UTF8":
      case "UTF-8":
        return StandardCharsets.UTF_8;
      case "ASCII":
        return StandardCharsets.US_ASCII;
      case "ISOLatin1":
      case "ISO8859-1":
        return StandardCharsets.ISO_8859_1;
      case "MacintoshRoman":
        return Charset.isSupported("x-MacRoman") ? Charset.forName("x-MacRoman") : null;
      case "WindowsANSI":
        return Charset.isSupported("windows-1252") ? Charset.forName("windows-1252") : null;
      default:
        return null;
    }
  }

  /**
   * The rules of a URL query, written as an association or a list.
   *
   * @return {@link F#NIL} if <code>query</code> is none of them
   */
  private static IAST queryRules(IExpr query) {
    return query instanceof IAssociation ? ((IAssociation) query).normal(false)
        : query.isList() ? (IAST) query : F.NIL;
  }

  /** The rules of a query as <code>key=value&amp;...</code>, percent-escaped. */
  private static String encodeQuery(IAST rules, Charset charset) {
    StringBuilder result = new StringBuilder();
    for (int i = 1; i < rules.size(); i++) {
      IExpr rule = rules.get(i);
      if (!rule.isRuleAST()) {
        continue;
      }
      if (result.length() > 0) {
        result.append('&');
      }
      IExpr value = rule.second();
      if (value.isList()) {
        // a list of values repeats the key
        IAST values = (IAST) value;
        for (int j = 1; j < values.size(); j++) {
          if (j > 1) {
            result.append('&');
          }
          appendQueryPart(result, rule.first(), values.get(j), charset);
        }
        continue;
      }
      appendQueryPart(result, rule.first(), value, charset);
    }
    return result.toString();
  }

  private static void appendQueryPart(StringBuilder result, IExpr key, IExpr value,
      Charset charset) {
    result.append(encodeQueryPart(key, charset));
    if (!isEmptyQueryValue(value)) {
      result.append('=').append(encodeQueryPart(value, charset));
    }
  }

  /** A key or value of a query: a space is a <code>+</code>, only <code>-_.~</code> stay. */
  private static String encodeQueryPart(IExpr part, Charset charset) {
    if (part.isAST(S.URL, 2) && part.first().isString()) {
      part = part.first();
    }
    String text = part.isTrue() ? "true" : part.isFalse() ? "false" : part.toString();
    return URLEncoder.encode(text, charset).replace("*", "%2A").replace("%7E", "~");
  }

  /**
   * <code>URLQueryEncode(rules)</code> - a query string from an association or a list of rules. A
   * space becomes <code>+</code> and the other reserved characters are percent-escaped. With
   * <code>SortQueries -&gt; True</code> the keys are sorted and with
   * <code>RemoveEmptyQueries -&gt; True</code> the rules with an empty value are dropped.
   */
  private static final class URLQueryEncode extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST rules = queryRules(ast.arg1());
      if (rules.isNIL()) {
        return F.NIL;
      }
      Charset charset = urlCharset(ast);
      if (charset == null || !rules.forAll(x -> x.isRuleAST())) {
        return F.NIL;
      }
      boolean sort = false;
      boolean removeEmpty = false;
      int size = isCharacterEncoding(ast.last()) ? ast.size() - 1 : ast.size();
      for (int i = 2; i < size; i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          return F.NIL;
        }
        // the options are named by strings; the symbols of these names work too
        IExpr name = option.first();
        if (name == S.SortQueries || name.equals(F.stringx("SortQueries"))) {
          sort = option.second().isTrue();
        } else if (name == S.RemoveEmptyQueries || name.equals(F.stringx("RemoveEmptyQueries"))) {
          removeEmpty = option.second().isTrue();
        } else {
          return F.NIL;
        }
      }
      if (removeEmpty) {
        rules = removeEmptyQueries(rules);
      }
      if (sort) {
        IASTMutable sorted = rules.copy();
        sorted.sortInplace((x, y) -> x.first().toString().compareTo(y.first().toString()));
        rules = sorted;
      }
      return F.stringx(encodeQuery(rules, charset));
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.CharacterEncoding, F.stringx("UTF-8")),
          F.Rule(F.stringx("RemoveEmptyQueries"), S.False),
          F.Rule(F.stringx("SortQueries"), S.False)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>URLQueryDecode("k1=v1&amp;k2=v2...")</code> - the list of rules <code>{k1 -> v1, ...}</code>
   * of a query string, with the keys and values decoded. A part without <code>=</code> has the value
   * <code>None</code>. With <code>"SortQueries" -> True</code> the rules are sorted by their keys.
   */
  private static final class URLQueryDecode extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1() == S.None) {
        return F.CEmptyList;
      }
      if (!ast.arg1().isString()) {
        return F.NIL;
      }
      Charset charset = urlCharset(ast);
      if (charset == null) {
        return F.NIL;
      }
      boolean sort = false;
      for (int i = 2; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (!option.isRuleAST()) {
          return F.NIL;
        }
        if (isOption(option.first(), S.SortQueries, "SortQueries")) {
          sort = option.second().isTrue();
        }
      }
      String query = ast.arg1().toString();
      if (query.startsWith("?")) {
        query = query.substring(1);
      }
      List<String> parts = new ArrayList<String>();
      for (String part : query.split("&")) {
        if (!part.isEmpty()) {
          parts.add(part);
        }
      }
      if (sort) {
        parts.sort((x, y) -> queryKey(x).compareTo(queryKey(y)));
      }
      IASTAppendable result = F.ListAlloc(parts.size());
      try {
        for (String part : parts) {
          int equal = part.indexOf('=');
          if (equal < 0) {
            result.append(F.Rule(F.stringx(URLDecoder.decode(part, charset)), S.None));
          } else {
            result.append(F.Rule(F.stringx(URLDecoder.decode(part.substring(0, equal), charset)),
                F.stringx(URLDecoder.decode(part.substring(equal + 1), charset))));
          }
        }
      } catch (IllegalArgumentException iae) {
        return F.NIL;
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private static final class URLDecode extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      Charset charset = urlCharset(ast);
      if (!(arg1 instanceof IStringX) || charset == null) {
        return F.NIL;
      }
      String inputString = ast.arg1().toString();
      try {
        return F.stringx(URLDecoder.decode(inputString, charset));
      } catch (IllegalArgumentException iae) {
        // a percent that does not introduce two hex digits is not an escape at all, and
        // URLDecoder throws over it. There is nothing to decode, so the string stands as written;
        // Mathematica answers URLDecode["%s"] with "%s".
        return F.stringx(inputString);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  private static final class URLEncode extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        // encode each element with the same options
        return ((IAST) arg1).mapThread(x -> ast.setAtCopy(1, x));
      }
      if (arg1.isInteger() || (arg1.isReal() && arg1.isInexactNumber())) {
        return F.stringx(arg1.toString());
      }
      if (!(arg1 instanceof IStringX)) {
        if (arg1.isTrue()) {
          return F.stringx("true");
        }
        if (arg1.isFalse()) {
          return F.stringx("false");
        }
        if (arg1 == S.Null || arg1.isAST(S.Missing) || arg1 == S.Missing || arg1.isNone()) {
          return F.CEmptyString;
        }
        return F.NIL;
      }
      Charset charset = urlCharset(ast);
      if (charset == null) {
        return F.NIL;
      }
      String inputString = ast.arg1().toString();

      String encoded = URLEncoder.encode(inputString, charset);
      // MMA style
      encoded = encoded.replace("+", "%20");
      return F.stringx(encoded);

    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   * <code>URLExecute(url)</code>, <code>URLExecute(url, parameters)</code> and
   * <code>URLExecute(url, parameters, format)</code>: read a web address and import what it answers
   * with.
   *
   * <p>
   * Without a format the <code>Content-Type</code> of the answer decides: JSON is imported as
   * nested lists of rules, anything else is returned as a string.
   */
  private static final class URLExecute extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof IStringX)) {
        // String expected at position `1` in `2`.
        return Errors.printPositionMessage(S.URLExecute, "string", ast, 1, engine);
      }
      String address = ast.arg1().toString();
      if (ast.argSize() >= 2) {
        IExpr parameters = ast.arg2();
        if (!parameters.isAssociation()
            && !(parameters.isList() && ((IAST) parameters).forAll((IExpr x) -> x.isRuleAST()))) {
          // (`1`) is neither a list of replacement rules nor a valid dispatch table and cannot be
          // used for replacing.
          return Errors.printMessage(S.URLExecute, "reps", F.list(parameters), engine);
        }
        IAST rules = parameters.isAssociation() ? ((IAssociation) parameters).normal(false)
            : (IAST) parameters;
        address = withQuery(address, queryString(rules));
      }
      Extension.ImportSpec spec = null;
      if (ast.argSize() == 3) {
        spec = Extension.importSpec(ast.arg3());
        if (spec == null || !isDataFormat(spec.format)) {
          // Cannot import data as `1` format.
          return Errors.printMessage(S.URLExecute, "fmterr", F.list(ast.arg3()), engine);
        }
      }
      if (!address.startsWith("https://") && !address.startsWith("http://")) {
        // Cannot open `1`.
        return Errors.printMessage(S.URLExecute, "noopen", F.list(F.stringx(address)), engine);
      }

      String text;
      String contentType;
      try {
        WebFetch.Response response = WebFetch.connect(address, engine);
        contentType = response.contentType;
        try (java.io.InputStream in = response.in) {
          text = new String(WebFetch.readAll(in, engine), charset(contentType));
        }
      } catch (IOException ex) {
        // Cannot open `1`.
        return Errors.printMessage(S.URLExecute, "noopen", F.list(F.stringx(address)), engine);
      }

      Extension format;
      String element = "";
      if (spec != null) {
        format = spec.format;
        element = spec.element;
      } else {
        format = isJSON(contentType) ? Extension.JSON : Extension.TXT;
      }
      IExpr result = ImportString.importString(text, format, element, engine);
      if (result.isNIL()) {
        IExpr formatName = spec != null ? ast.arg3() : F.stringx("JSON");
        // Cannot import data as `1` format.
        return Errors.printMessage(S.URLExecute, "fmterr", F.list(formatName), engine);
      }
      return result;
    }

    /**
     * Whether <code>format</code> imports an answer as data only. The others make expressions of
     * it, which would then be evaluated, and a server must not be able to run code here: String,
     * ExpressionJSON, Table, and CSV and TSV, whose dataset columns parse and evaluate their cells.
     * STRING is also what an unknown format name ends up as.
     */
    private static boolean isDataFormat(Extension format) {
      switch (format) {
        case JSON:
        case RAWJSON:
        case TXT:
        case BASE64:
        case GRAPH6:
        case MTX:
        case XML:
          return true;
        default:
          return false;
      }
    }

    /** The rules <code>{"key" -> value, ...}</code> as a query <code>key=value&amp;...</code>. */
    private static String queryString(IAST rules) {
      StringBuilder query = new StringBuilder();
      for (int i = 1; i < rules.size(); i++) {
        IExpr rule = rules.get(i);
        if (query.length() > 0) {
          query.append('&');
        }
        query.append(encode(rule.first())).append('=').append(encode(rule.second()));
      }
      return query.toString();
    }

    private static String encode(IExpr expr) {
      // a string without its quotes, anything else in the form it prints in
      return URLEncoder.encode(expr.toString(), StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** The address with the query appended to the one it may already have, before a fragment. */
    private static String withQuery(String address, String query) {
      if (query.isEmpty()) {
        return address;
      }
      String fragment = "";
      int hash = address.indexOf('#');
      if (hash >= 0) {
        fragment = address.substring(hash);
        address = address.substring(0, hash);
      }
      String separator;
      if (address.indexOf('?') < 0) {
        separator = "?";
      } else if (address.endsWith("?") || address.endsWith("&")) {
        separator = "";
      } else {
        separator = "&";
      }
      return address + separator + query + fragment;
    }

    /** The media type of a <code>Content-Type</code>, lower case and without its parameters. */
    private static String mediaType(String contentType) {
      int semicolon = contentType.indexOf(';');
      String mediaType = semicolon < 0 ? contentType : contentType.substring(0, semicolon);
      return mediaType.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean isJSON(String contentType) {
      if (contentType == null) {
        return false;
      }
      String mediaType = mediaType(contentType);
      return mediaType.equals("application/json") || mediaType.equals("text/json")
          || mediaType.endsWith("+json");
    }

    /**
     * The <code>charset</code> parameter of a <code>Content-Type</code>, UTF-8 if there is none.
     */
    private static Charset charset(String contentType) {
      if (contentType != null) {
        for (String parameter : contentType.split(";")) {
          int equals = parameter.indexOf('=');
          if (equals > 0 && parameter.substring(0, equals).trim().equalsIgnoreCase("charset")) {
            String name = parameter.substring(equals + 1).trim().replace("\"", "");
            try {
              return Charset.forName(name);
            } catch (IllegalArgumentException iae) {
              // an unknown or malformed name
              break;
            }
          }
        }
      }
      return StandardCharsets.UTF_8;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }


  private static final class URLFetch extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof IStringX)) {
        return Errors.printPositionMessage(ast.topHead(), "string", ast, 1, engine);
      }
      String arg1Str = ast.arg1().toString();
      if (arg1Str.startsWith("https://") || arg1Str.startsWith("http://")) {
        try (java.io.InputStream in = org.matheclipse.core.io.WebFetch.open(arg1Str, engine)) {
          String str = new String(in.readAllBytes(), StandardCharsets.UTF_8);
          return F.$s(str);
        } catch (IOException ex) {
          // Cannot open `1`.
          return Errors.printMessage(S.URLFetch, "noopen", F.list(ast.arg1()), engine);
        }
      }
      // Cannot open `1`.
      return Errors.printMessage(S.URLFetch, "noopen", F.list(ast.arg1()), engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  private static final class Write extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      OutputStreamExpr standard = standardStream(ast.arg1(), engine);
      if (standard != null) {
        return writeToStream(standard, writeLine(ast), engine);
      }
      if (Config.isFileSystemEnabled(engine)) {
        try {
          IExpr arg1 = ast.arg1();

          Writer writer = null;
          if (arg1 instanceof FileExpr) {
            File file = ((FileExpr) arg1).toData();
            OutputStreamExpr out =
                OutputStreamExpr.newInstance(file, false, streamName(file, engine));
            writer = out.getWriter();;
          }
          if (arg1 instanceof OutputStreamExpr) {
            writer = ((OutputStreamExpr) arg1).getWriter();;
          }
          if (writer != null) {
            writer.write(writeLine(ast));
            writer.flush();
            return S.Null;
          }
        } catch (IOException | RuntimeException ex) {
          Errors.printMessage(S.Write, ex);
        }
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    /**
     * The expressions after the stream, each in input form, one after the other on a line of their
     * own.
     */
    private static String writeLine(IAST ast) {
      StringBuilder line = new StringBuilder();
      for (int i = 2; i < ast.size(); i++) {
        line.append(IStringX.inputForm(ast.get(i)));
      }
      return line.append('\n').toString();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }


  /**
   * The stream for the names <code>"stdout"</code> and <code>"stderr"</code>: the output and the
   * message stream of the evaluation, never a file of that name.
   *
   * @return <code>null</code> for any other expression
   */
  private static OutputStreamExpr standardStream(IExpr name, EvalEngine engine) {
    if (name.isString("stdout")) {
      return OutputStreamExpr.printStream(engine.getOutPrintStream(), "stdout");
    }
    if (name.isString("stderr")) {
      return OutputStreamExpr.printStream(engine.getErrorPrintStream(), "stderr");
    }
    return null;
  }

  /** Put one string into an open stream, and answer Null the way <code>WriteString</code> does. */
  private static IExpr writeToStream(OutputStreamExpr stream, String text, EvalEngine engine) {
    try {
      Writer writer = stream.getWriter();
      writer.write(text);
      writer.flush();
    } catch (IOException ex) {
      return Errors.printMessage(S.WriteString, ex, engine);
    }
    return S.Null;
  }

  /**
   * <code>$StandardOutputStream</code>: the process's own output, as a stream.
   *
   * <p>
   * A program which has something to say to whatever started it - the WLJS Notebook writes the port
   * it came up on for the app around it to read - writes it here rather than to a file.
   */
  private static final class $StandardOutputStream extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return OutputStreamExpr.standardOutput();
    }
  }

  /**
   * <code>WriteString(stream, expr1, expr2, ...)</code> writes the characters of the expressions one
   * after the other, without a line break at the end. An expression which isn't a string is written
   * in output form.
   */
  private static final class WriteString extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      SocketEntry socket = SocketFunctions.entryOf(ast.arg1());
      if (socket != null) {
        // writing to a socket is not a file operation, so it is not behind the file switch
        return SocketFunctions.write(socket,
            text(ast, engine).getBytes(StandardCharsets.UTF_8), S.WriteString, engine);
      }
      OutputStreamExpr standard = standardStream(ast.arg1(), engine);
      if (standard != null) {
        return writeToStream(standard, text(ast, engine), engine);
      }
      if (ast.arg1() instanceof OutputStreamExpr) {
        // a stream which is already open is written to as it stands - opening it was the step
        // that had to be allowed
        return writeToStream((OutputStreamExpr) ast.arg1(), text(ast, engine), engine);
      }
      if (Config.isFileSystemEnabled(engine)) {
        if (!(ast.arg1().isString())) {
          // String expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "string", ast, 1, engine);
        }
        IStringX fileName = (IStringX) ast.arg1();
        File outFile = FileSandbox.resolveWrite(S.WriteString, fileName.toString(), engine);
        if (outFile == null) {
          return F.NIL;
        }
        try (FileWriter writer = new FileWriter(outFile)) {
          writer.write(text(ast, engine));
        } catch (IOException ex) {
          return Errors.printMessage(S.WriteString, ex);
        }
        return S.Null;
      }
      return F.NIL;
    }

    /** The characters of the expressions after the stream. */
    private static String text(IAST ast, EvalEngine engine) {
      final StringBuilder text = new StringBuilder();
      for (int i = 2; i < ast.size(); i++) {
        final IExpr x = ast.get(i);
        text.append(x.isString() ? x : engine.evaluate(F.unaryAST1(S.ToString, x)));
      }
      return text.toString();
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

  }

  /** The bytes an expression stands for: a <code>ByteArray</code>, a list of them, or a string. */
  private static byte[] toBytes(IExpr expr) {
    if (expr instanceof ByteArrayExpr) {
      return ((ByteArrayExpr) expr).toData();
    }
    if (expr.isString()) {
      return expr.toString().getBytes(StandardCharsets.UTF_8);
    }
    if (expr.isList()) {
      IAST list = (IAST) expr;
      byte[] bytes = new byte[list.argSize()];
      for (int i = 1; i < list.size(); i++) {
        bytes[i - 1] = (byte) list.get(i).toIntDefault(0);
      }
      return bytes;
    }
    return new byte[0];
  }

  /**
   * A new stream on the file of a <code>File(...)</code> argument that is not open yet, which the
   * caller reads to the end and closes. A file that is already open is read from its open stream
   * and stays open.
   *
   * @return <code>null</code> if the argument is not a <code>File(...)</code> or its file is open
   */
  private static InputStreamExpr openUnlessOpen(IExpr source, EvalEngine engine)
      throws FileNotFoundException {
    if (source instanceof FileExpr) {
      File file = ((FileExpr) source).toData();
      if (!(engine.getRemember(file) instanceof InputStreamExpr)) {
        return InputStreamExpr.newInstance(file, "String");
      }
    }
    return null;
  }

  private static void closeQuietly(InputStreamExpr stream) {
    if (stream != null) {
      try {
        stream.close();
      } catch (IOException e) {
        //
      }
    }
  }

  private static DataInput getDataInput(IExpr readerExpr, EvalEngine engine)
      throws FileNotFoundException, IOException {
    if (readerExpr instanceof FileExpr) {
      InputStreamExpr stream = InputStreamExpr.getFromFile((FileExpr) readerExpr, "String", engine);
      return stream.getDataInput();
    } else if (readerExpr instanceof InputStreamExpr) {
      return ((InputStreamExpr) readerExpr).getDataInput();
    }
    return null;
  }

  private static IExpr readType(DataInput reader, String typeStr) {
    try {
      if (typeStr.equals("Byte")) {
        typeStr = "UnsignedInteger8";
      }
      byte typeByte = NumericArrayExpr.toType(typeStr);
      if (typeByte == NumericArrayExpr.UNDEFINED) {
        if (typeStr.equals("Character8")) {
          int uInt = Byte.toUnsignedInt(reader.readByte());
          char ch = (char) uInt;
          return F.stringx(ch);
        }
        return S.$Failed;
      }
      switch (typeByte) {
        case NumericArrayExpr.Integer8:
          byte sByte = reader.readByte();
          return F.ZZ(sByte);
        case NumericArrayExpr.UnsignedInteger8:
          byte uByte = reader.readByte();
          return F.ZZ(Byte.toUnsignedInt(uByte));
      }
    } catch (EOFException ex) {
      return S.EndOfFile;
    } catch (IOException e) {
    }
    return S.$Failed;
  }

  public static void initialize() {
    Initializer.init();
  }

  private FileFunctions() {}
}
