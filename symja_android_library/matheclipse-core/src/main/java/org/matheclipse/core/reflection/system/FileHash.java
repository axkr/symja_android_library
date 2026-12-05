package org.matheclipse.core.reflection.system;

import java.io.IOException;
import java.math.BigInteger;
import java.security.NoSuchAlgorithmException;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.FileExpr;
import org.matheclipse.core.expression.data.InputStreamExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;

public class FileHash extends AbstractFunctionEvaluator {

  public FileHash() {}

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    if (!Config.FILESYSTEM_ENABLED) {
      // The operation `1` is not allowed in sandbox mode.
      return Errors.printMessage(S.FileHash, "sandbox", F.List(S.FileHash));
    }
    IExpr arg1 = ast.arg1();
    String algorithm = "MD5";
    if (ast.isAST2()) {
      IExpr arg2 = ast.arg2();
      if (arg2 instanceof IStringX) {
        algorithm = arg2.toString();
      } else {
        return F.NIL;
      }
    }
    if (!(arg1 instanceof FileExpr) && !(arg1 instanceof InputStreamExpr)) {
      return F.NIL;
    }
    try {
      BigInteger hashValue = arg1 instanceof FileExpr ? Hash.hash((FileExpr) arg1, algorithm)
          : Hash.hash((InputStreamExpr) arg1, algorithm);
      return hashValue == null ? F.NIL : F.ZZ(hashValue);
    } catch (NoSuchAlgorithmException nsae) {
      // `1` is not a known type of hash.
      return Errors.printMessage(S.FileHash, "hshtype", F.List(F.$str(algorithm)), engine);
    } catch (IOException ioe) {
      return Errors.printMessage(S.FileHash, ioe, engine);
    }
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

}
