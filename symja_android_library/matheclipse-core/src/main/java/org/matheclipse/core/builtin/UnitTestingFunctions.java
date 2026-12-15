package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.util.List;
import java.util.function.Consumer;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.util.OptionTable;
import org.matheclipse.core.eval.util.PackageUtil;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.TestReportObjectExpr;
import org.matheclipse.core.expression.data.TestResultObjectExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.FileSandbox;
import org.matheclipse.parser.client.ast.ASTNode;

public class UnitTestingFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.TestReport.setEvaluator(new TestReport());
      S.VerificationTest.setEvaluator(new VerificationTest());
    }
  }

  private static class TestReport extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (Config.isFileSystemEnabled(engine)) {
        if (ast.arg1().isList()) {
          IAST listOfVerificationTest = (IAST) ast.arg1();
          if (listOfVerificationTest.forAll(x -> x.isAST(S.VerificationTest))) {
            IAssociation testResults = F.assoc(); // listOfVerificationTest.size());
            int testCounter = 1;
            for (int j = 1; j < listOfVerificationTest.size(); j++) {
              IAST verificationTest = (IAST) listOfVerificationTest.get(j);
              IExpr result = engine.evaluate(verificationTest);
              if (result instanceof TestResultObjectExpr) {
                testResults.appendRule(F.Rule(F.ZZ(testCounter++), result));
              }
            }
            IAssociation testReportObject = F.assoc();
            testReportObject.appendRule(F.Rule("TestResults", testResults));
            return TestReportObjectExpr.newInstance(testReportObject);
          }
          return F.NIL;
        }
        if (!(ast.arg1() instanceof IStringX)) {
          // String expected at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "string", ast, 1, engine);
        }
        String arg1 = ast.arg1().toString();
        if (arg1.startsWith("https://") || arg1.startsWith("http://")) {
          URL url;
          try {
            url = new URL(arg1);
            return getURL(url, ast, engine);
          } catch (MalformedURLException mue) {
            // Cannot open `1`.
            return Errors.printMessage(ast.topHead(), "noopen", F.list(ast.arg1()), engine);
          }
        }
        File file = FileSandbox.resolveRead(ast.topHead(), arg1, engine);
        if (file == null) {
          return F.NIL;
        }

        if (file.exists()) {
          return getFile(file, ast, engine);
        } else if (FileSandbox.isHostVisible(engine)) {
          // the directory the JVM was started in - which is the user's only in a kernel that is
          file = FileSystems.getDefault().getPath(arg1.toString()).toAbsolutePath().toFile();
          if (file.exists()) {
            return getFile(file, ast, engine);
          }
        }
        // Cannot open `1`.
        return Errors.printMessage(ast.topHead(), "noopen", F.list(ast.arg1()), engine);
      }
      return F.NIL;
    }

    private static IExpr getFile(File file, IAST ast, EvalEngine engine) {
      // boolean packageMode = engine.isPackageMode();
      try {
        // engine.setPackageMode(true);
        String str = Files.readString(file.toPath(), Charset.defaultCharset());
        return runTests(engine, str);
      } catch (IOException e) {
        // Cannot open `1`.
        return Errors.printMessage(ast.topHead(), "noopen", F.list(ast.arg1()), engine);
      } finally {
        // engine.setPackageMode(packageMode);
      }
    }

    private static IExpr getURL(URL url, IAST ast, EvalEngine engine) {
      // boolean packageMode = engine.isPackageMode();
      try (InputStream in = org.matheclipse.core.io.WebFetch.open(url.toString(), engine)) {
        // engine.setPackageMode(true);
        String str = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        return runTests(engine, str);
      } catch (IOException e) {
        // Cannot open `1`.
        return Errors.printMessage(ast.topHead(), "noopen", F.list(ast.arg1()), engine);
      } finally {
        // engine.setPackageMode(packageMode);
      }
    }

    private static IExpr runTests(EvalEngine engine, String str) {
      final List<ASTNode> node = PackageUtil.parseReader(str, engine);
      IAssociation testResults = evaluatePackage(node, engine);
      IAssociation testResultObject = F.assoc(); // node.size());
      testResultObject.appendRule(F.Rule("TestResults", testResults));
      return TestReportObjectExpr.newInstance(testResultObject);
    }

    public static IAssociation evaluatePackage(final List<ASTNode> node, final EvalEngine engine) {
      IExpr temp;
      int i = 0;
      AST2Expr ast2Expr = new AST2Expr(engine.isRelaxedSyntax(), engine);
      IExpr result = S.Null;
      IAssociation assoc = F.assoc(); // node.size());
      int testCounter = 1;
      while (i < node.size()) {
        temp = ast2Expr.convert(node.get(i++));
        if (temp.isAST(S.CompoundExpression)) {
          IAST compoundExpression = (IAST) temp;
          for (int j = 1; j < compoundExpression.size(); j++) {
            temp = compoundExpression.get(j);
            result = engine.evaluate(temp);
            if (result instanceof TestResultObjectExpr) {
              assoc.appendRule(F.Rule(F.ZZ(testCounter++), result));
            }
          }
        } else {
          result = engine.evaluate(temp);
          if (result instanceof TestResultObjectExpr) {
            assoc.appendRule(F.Rule(F.ZZ(testCounter++), result));
          }
        }
      }
      return assoc;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  private static class VerificationTest extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr sameTest = S.SameQ;
      IExpr testID = S.None;
      IExpr actualOutput = S.None;
      IExpr expectedOutput = S.True;
      // the options follow the expected output and messages. In the place of the expected output
      // a rule is an option only if it names one, so that a rule can be expected
      int size = ast.size();
      OptionTable table = OptionTable.of(ast.topHead());
      while (size > 3 && isOptions(ast.get(size - 1))) {
        size--;
      }
      if (size == 3 && isOptions(ast.arg2()) && table != null
          && optionNames(ast.arg2()).forAll(x -> table.contains(x))) {
        size--;
      }
      final OptionArgs options = new OptionArgs(ast.topHead(), ast, size, engine);
      if (options.isUnknownOption()) {
        return F.NIL;
      }
      IExpr option = options.getOption(S.SameTest);
      if (option.isPresent() && option != S.Inherited) {
        sameTest = option;
      }
      option = options.getOption(S.TestID);
      if (option.isPresent() && option != S.Automatic) {
        testID = engine.evaluate(option);
      }

      IExpr input = ast.arg1();
      Consumer<IExpr> out = Config.PRINT_OUT;
      try {
        out.accept(input);
        // TimeConstraint -> t: an evaluation which takes longer gives $Aborted
        IExpr timeConstraint = engine.evaluate(options.getOption(S.TimeConstraint));
        actualOutput = timeConstraint.isReal() && timeConstraint.isPositive()
            ? engine.evaluate(F.TimeConstrained(input, timeConstraint))
            : engine.evaluate(input);

      } catch (Exception ex) {
        Errors.rethrowsInterruptException(ex);
        actualOutput = S.None;
      }

      if (size > 2) {
        expectedOutput = ast.arg2();
      }

      try {
        IExpr tempActualOutput = engine.evaluate(actualOutput);
        IExpr tempExpectedOutput = engine.evaluate(expectedOutput);
        IExpr result =
            engine.evaluate(F.binaryAST2(sameTest, tempActualOutput, tempExpectedOutput));

        IAssociation assoc = F.assoc();
        if (result.isTrue()) {
          success(assoc);
        } else {
          if (sameTest == S.SameQ) {
            String actualOutputFullForm = tempActualOutput.fullFormString();
            String expectedOutputFullForm = expectedOutput.fullFormString();
            if (actualOutputFullForm.equals(expectedOutputFullForm)) {
              success(assoc);
            } else {
              boolean test = tempActualOutput.equals(tempExpectedOutput);
              if (!test) {
                failure(assoc);
              } else {
                success(assoc);
              }
            }
          } else {
            failure(assoc);
          }
        }
        assoc.appendRule(F.Rule("Input", F.HoldForm(input)));
        assoc.appendRule(F.Rule("ExpectedOutput", F.HoldForm(expectedOutput)));
        assoc.appendRule(F.Rule("ActualOutput", F.HoldForm(actualOutput)));
        assoc.appendRule(F.Rule("TestID", testID));
        return TestResultObjectExpr.newInstance(assoc);
      } catch (Exception ex) {
        Errors.rethrowsInterruptException(ex);
      }
      return F.NIL;
    }

    /** Whether an argument is a rule or a list of rules. */
    private static boolean isOptions(IExpr arg) {
      return arg.isRuleAST() || (arg.isList() && arg.argSize() > 0 && arg.isListOfRules(false));
    }

    /** The names of the rules in a rule or a list of rules. */
    private static IAST optionNames(IExpr arg) {
      return arg.isRuleAST() ? F.list(arg.first()) : ((IAST) arg).map(x -> x.first());
    }

    private static void failure(IAssociation assoc) {
      assoc.appendRule(F.Rule("Outcome", "Failure"));
    }

    private static void success(IAssociation assoc) {
      assoc.appendRule(F.Rule("Outcome", "Success"));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALLCOMPLETE);
      setOptions(newSymbol,
          F.List(F.Rule(S.MetaInformation, S.None), F.Rule(S.SameTest, S.Inherited),
              F.Rule(S.TestID, S.Automatic), F.Rule(S.TimeConstraint, S.Inherited)));
    }
  }

  public static IAST readFile(EvalEngine engine, String str) {
    final List<ASTNode> node = PackageUtil.parseReader(str, engine);
    AST2Expr ast2Expr = new AST2Expr(engine.isRelaxedSyntax(), engine);
    return F.mapRange(0, node.size(), i -> ast2Expr.convert(node.get(i)));
  }

  public static void initialize() {
    Initializer.init();
  }

  private UnitTestingFunctions() {}
}
