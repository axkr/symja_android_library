package org.matheclipse.core.fuzz;

import static org.junit.jupiter.api.Assertions.fail;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.FlowControlException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.form.tex.TeXFormFactory;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.parser.client.Parser;
import org.matheclipse.parser.client.SyntaxError;
import org.matheclipse.parser.client.ast.ASTNode;
import org.matheclipse.parser.client.operator.ASTNodeFactory;
import org.matheclipse.parser.client.operator.Precedence;

/**
 * Converts the expressions of <code>data/harvest.sym</code>, each with one or two arguments replaced by
 * a random value, to TeX. A conversion must not throw an unexpected exception.
 */
@Tag("slow")
@Isolated("sets Config.UNPROTECT_ALLOWED")
public class TeXFuzzTest {

  /** A fixed seed, so that a failure can be repeated. */
  private static final long SEED = 42L;

  private static final int ROUNDS = 5;

  private static List<ASTNode> parseFileToList() throws IOException {
    File file = new File("../data/harvest.sym");
    final BufferedReader f = new BufferedReader(new FileReader(file));
    final StringBuffer buff = new StringBuffer(1024);
    String line;
    while ((line = f.readLine()) != null) {
      buff.append(line);
      buff.append('\n');
      // Insert newlines to let the parser see that a new rule starts
      buff.append('\n');
      buff.append('\n');
    }
    f.close();
    String inputString = buff.toString();
    Parser p = new Parser(ASTNodeFactory.RELAXED_STYLE_FACTORY, true, true);
    return p.parseScript(inputString);
  }

  @Test
  public void testSmartFuzz() throws IOException {
    boolean quietMode = true;
    EvalEngine engine = EvalEngine.get();
    List<ASTNode> node = parseFileToList();
    IExpr temp;
    TeXFormFactory fTeXFactory = new TeXFormFactory();
    OutputFormFactory fInputFactory = OutputFormFactory.get(true, false, 5, 7);
    fInputFactory.setInputForm(true);
    AST2Expr ast2Expr = new AST2Expr(engine.isRelaxedSyntax(), engine);
    IAST seedList = F.List( //
        F.complex(-0.5, 0.5), //
        F.complex(0.0, 0.5), //
        F.complex(0.0, -1.0), //
        F.complex(0.0, 1.0), //
        F.num(-0.5), //
        F.num(0.5), //
        F.num(Math.PI * (-0.5)), //
        F.num(Math.PI * 0.5), //
        F.num(-Math.PI), //
        F.num(Math.PI), //
        F.num(-Math.E), //
        F.num(Math.E), //
        S.True, //
        S.False, //
        F.assoc(F.CEmptyList), //
        F.assoc(F.List(F.Rule(F.x, F.y))), //
        F.CEmptyList, //
        F.List(F.Rule(F.C1, F.C0)), //
        F.List(F.Rule(F.x, F.CN1)), //
        F.C0, //
        F.C1, //
        F.CN1, //
        F.C2, //
        F.CN2, //
        F.CN10, //
        F.CN1D2, //
        F.C1D2, //
        F.CNI, //
        F.CI, //
        // F.ZZ(Integer.MIN_VALUE), //
        F.CInfinity, //
        F.CNInfinity, //
        F.Null, //
        F.Power(F.x, F.C2), //
        // F.Indeterminate, //
        F.ComplexInfinity, //
        F.x_, //
        F.y_, //
        F.C1DSqrt5, //
        F.Slot1, //
        F.stringx(""), //
        F.stringx("\uffff"), //
        F.Subtract(F.C1, F.C1));
    Random random = new Random(SEED);
    for (int j = 0; j < ROUNDS; j++) {
      int i = 0;
      while (i < node.size()) {
        temp = ast2Expr.convert(node.get(i++));
        if (temp.isAST() && temp.size() > 1) {
          final StringBuilder buf = new StringBuilder();
          int seedIndex = random.nextInt(1, seedList.size());
          IExpr seed = seedList.get(seedIndex);

          IASTMutable mutant = ((IAST) temp).copy();
          int randomIndex = random.nextInt(1, mutant.size());
          mutant.set(randomIndex, seed);

          for (int k = 0; k < 1; k++) {
            seedIndex = random.nextInt(1, seedList.size());
            seed = seedList.get(seedIndex);
            randomIndex = random.nextInt(1, mutant.size());
            mutant.set(randomIndex, seed);
          }

          engine.init();
          engine.setQuietMode(quietMode);
          engine.setRecursionLimit(256);
          engine.setIterationLimit(1000);
          final String mutantStr = fInputFactory.toString(mutant);
          try {
            fTeXFactory.convert(buf, mutant, Precedence.NO_PRECEDENCE);
          } catch (FlowControlException | SyntaxError ex) {
            // allowed for a malformed expression
          } catch (StackOverflowError soe) {
            // allowed for a deeply nested expression
          } catch (RuntimeException | Error ex) {
            fail("TeXForm of " + mutantStr, ex);
          }
        }
      }
    }
  }

  @BeforeEach
  public void setUp() throws Exception {
    // Config.FUZZ_TESTING = true;
    Config.UNPROTECT_ALLOWED = false;
    // wait for initializing of Integrate() rules:
    F.await();
  }
}
