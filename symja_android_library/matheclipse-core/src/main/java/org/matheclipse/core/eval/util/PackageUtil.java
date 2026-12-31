package org.matheclipse.core.eval.util;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileReader;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.List;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.parser.client.Parser;
import org.matheclipse.parser.client.SyntaxError;
import org.matheclipse.parser.client.ast.ASTNode;
import org.matheclipse.parser.client.ast.FunctionNode;

public class PackageUtil {

  public static IExpr evaluatePackage(final List<ASTNode> node, final EvalEngine engine) {
    AST2Expr ast2Expr = new AST2Expr(engine.isRelaxedSyntax(), engine);
    String compoundExpression =
        engine.isRelaxedSyntax() ? "compoundexpression" : "CompoundExpression";
    return evaluatePackageRecursive(node, 0, compoundExpression, ast2Expr, engine);
  }

  private static IExpr evaluatePackageRecursive(final List<ASTNode> node, int i,
      String compoundExpression, AST2Expr ast2Expr, final EvalEngine engine) {
    IExpr temp;
    IExpr result = S.Null;
    while (i < node.size()) {
      ASTNode astNode = node.get(i);
      if (astNode instanceof FunctionNode && //
          ((FunctionNode) astNode).get(0).getString().equals(compoundExpression)) {
        result = evaluatePackageRecursive(((FunctionNode) astNode), 1, compoundExpression, ast2Expr,
            engine);
      } else {
        try {
          temp = ast2Expr.convert(astNode);
          engine.setDeterminePrecision(temp, true);
          result = engine.evaluate(temp);
        } catch (final RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          if (rex instanceof AbortException) {
            throw rex;
          }
          result = S.Null;
          Errors.printMessage(S.Get, rex, engine);
        } finally {
          engine.inputEvaluated();
        }
      }
      i++;
    }
    return result;
  }

  /**
   * Load a package from the given reader
   *
   * @param engine
   * @param is
   * @return the last evaluated expression result
   */
  public static IExpr loadPackage(final EvalEngine engine, final BufferedReader is) {
    try (final BufferedReader r = is) {
      final List<ASTNode> node = parseReader(r, engine);

      return evaluatePackage(node, engine);
    } catch (final Exception e) {
      Errors.rethrowsInterruptException(e);
      Errors.printMessage(S.Get, e, engine);
    }
    return S.Null;
  }

  /**
   * Load a package from the given file
   *
   * @param engine
   * @param file
   * @return the last evaluated expression result
   * @throws FileNotFoundException
   * @throws UnsupportedEncodingException
   */
  public static IExpr loadPackage(final EvalEngine engine, final File file)
      throws FileNotFoundException {
    BufferedReader reader = new BufferedReader(new FileReader(file));
    return loadPackage(engine, reader);
  }

  /**
   * Parse the <code>reader</code> input.
   *
   * <p>
   * This method ignores the first line of the script if it starts with the <code>#!</code>
   * characters (i.e. Unix Script Executables)
   *
   * <p>
   * <b>Note</b>: uses the <code>ASTNode</code> parser and not the <code>ExprParser</code>, because
   * otherwise the symbols couldn't be assigned to the contexts.
   *
   * @param reader
   * @param engine
   * @return
   * @throws IOException
   */
  public static List<ASTNode> parseReader(final BufferedReader reader, final EvalEngine engine)
      throws IOException {
    String record;
    StringBuilder builder = new StringBuilder(2048);
    if ((record = reader.readLine()) != null) {
      // ignore the first line of the script if it starts with the #!
      // characters (i.e. Unix Script Executables)
      if (!record.startsWith("#!")) {
        builder.append(record);
        builder.append('\n');
      }
    }
    while ((record = reader.readLine()) != null) {
      builder.append(record);
      builder.append('\n');
    }

    return parseScript(builder.toString(), engine);
  }

  /**
   * Parse the <code>reader</code> input.
   *
   * <p>
   * This method ignores the first line of the script if it starts with the <code>#!</code>
   * characters (i.e. Unix Script Executables)
   *
   * <p>
   * <b>Note</b>: uses the <code>ASTNode</code> parser and not the <code>ExprParser</code>, because
   * otherwise the symbols couldn't be assigned to the contexts.
   *
   * @param reader
   * @param engine
   * @return
   */
  public static List<ASTNode> parseReader(final String reader, final EvalEngine engine) {
    return parseScript(withoutShebang(reader), engine);
  }

  /**
   * Parse a script and go on after a syntax error, as <code>Get</code> does: each error is printed
   * and the statements before and after it are kept.
   */
  private static List<ASTNode> parseScript(final String source, final EvalEngine engine) {
    final Parser parser = new Parser(engine.isRelaxedSyntax(), true);
    return parser.parseScript(source,
        syntaxError -> Errors.printMessage(S.Get, syntaxError, engine));
  }

  /**
   * Parse a script which must be free of syntax errors: the first one is thrown. The
   * <code>#!</code> line of a Unix script executable is ignored.
   *
   * @throws SyntaxError at the first syntax error
   */
  public static List<ASTNode> parseReaderStrict(final String source, final EvalEngine engine) {
    final Parser parser = new Parser(engine.isRelaxedSyntax(), true);
    return parser.parseScript(withoutShebang(source));
  }

  /**
   * The source without a leading <code>#!</code> line, which a Unix script executable starts with
   * and which is not script code.
   */
  public static String withoutShebang(final String source) {
    if (!source.startsWith("#!")) {
      return source;
    }
    int lineEnd = source.indexOf('\n');
    // keep the newline, so that positions in a syntax error still name the right line
    return lineEnd < 0 ? "" : source.substring(lineEnd);
  }

  private PackageUtil() {
    // private constructor to avoid instantiation
  }
}
