package org.matheclipse.core.eval.exception;

import java.io.IOException;
import java.math.BigInteger;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.IntegerSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.Scanner;

/**
 * Static methods to be called at the start of the built-in <code>IFunctionEvaluator#evaluate()
 * </code> methods to verify correct arguments and state.
 */
public final class Validate {

  /** Check the argument, if it's a Java {@code int} value in the range [0, Integer.MAX_VALUE] */
  public static int checkIntType(IAST ast, int pos) {
    return checkIntType(ast, pos, 0);
  }

  /**
   * Check the argument, if it's an {@code IAST} of {@code long} values in the range [{@code
   * startValue}, Long.MAX_VALUE]
   *
   * @param ast
   * @param arg
   * @param startValue
   * @param quiet suppress error message output
   * @param engine
   * @return <code>null</code> if the conversion isn't possible
   */
  public static long[] checkListOfLongs(IAST ast, IExpr arg, long startValue, boolean quiet,
      EvalEngine engine) {
    if (arg.isList()) {
      IAST list = (IAST) arg;
      if (list.argSize() > 0) {
        long[] result = new long[list.argSize()];
        long longValue = 0;
        try {
          IExpr expr;
          for (int i = 1; i < list.size(); i++) {
            expr = list.get(i);
            // the following may throw an ArithmeticException
            if (expr instanceof IInteger) {
              longValue = ((IInteger) expr).toLong();
            } else if (expr instanceof INum) {
              longValue = ((INum) expr).toLong();
            }
            if (startValue > longValue) {
              if (!quiet) {
                // List of Java long numbers expected in `1`.
                Errors.printMessage(ast.topHead(), "listoflongs", F.list(arg), engine);
              }
              return null;
            }
            result[i - 1] = longValue;
          }
          return result;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          //
        }
      }
    }
    if (!quiet) {
      // List of Java long numbers expected in `1`.
      Errors.printMessage(ast.topHead(), "listoflongs", F.list(arg), engine);
    }
    return null;
  }

  /**
   * @param ast
   * @param arg
   * @param nonNegative
   * @param engine
   * @return <code>null</code> if the conversion isn't possible
   */
  public static BigInteger[] checkListOfBigIntegers(IAST ast, IExpr arg, boolean nonNegative,
      EvalEngine engine) {
    if (arg.isNonEmptyList()) {
      IAST list = (IAST) arg;
      if (list.argSize() > 0) {
        BigInteger[] result = new BigInteger[list.argSize()];

        try {
          IExpr expr;
          for (int i = 1; i < list.size(); i++) {
            BigInteger longValue = null;
            expr = list.get(i);
            // the following may throw an ArithmeticException
            if (expr instanceof IInteger) {
              longValue = ((IInteger) expr).toBigNumerator();
            } else if (expr instanceof INum) {
              longValue = BigInteger.valueOf(((INum) expr).toLong());
            }
            if ((longValue == null) || (nonNegative && longValue.signum() <= 0)) {
              // The first argument `1` of `2` should be a non-empty list of positive integers.
              Errors.printMessage(ast.topHead(), "coef", F.list(arg, ast.topHead()), engine);
              return null;
            }
            result[i - 1] = longValue;
          }
          return result;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          Errors.printMessage(ast.topHead(), rex, engine);
        }
      }
    }
    // The first argument `1` of `2` should be a non-empty list of positive integers.
    Errors.printMessage(ast.topHead(), "coef", F.list(arg, ast.topHead()), engine);
    return null;
  }

  /**
   * Check the argument, if it's an {@code IAST} of {@code int} values in the range
   * [Integer.MIN_VALUE+1, Integer.MAX_VALUE]
   *
   * @param ast
   * @param arg the non-empty list of integer values
   * @param nonNegative chek if all values are greater or equal 0
   * @param quiet print no error message
   * @param engine
   * @return <code>null</code> if the conversion isn't possible
   */
  public static int[] checkListOfInts(IAST ast, IExpr arg, boolean nonNegative, boolean quiet,
      EvalEngine engine) {
    if (arg.isNonEmptyList()) {
      IAST list = (IAST) arg;
      if (list.argSize() > 0) {
        int[] result = new int[list.argSize()];

        try {
          IExpr expr;
          for (int i = 1; i < list.size(); i++) {
            expr = list.get(i);
            int intValue = expr.toIntDefault();
            if (F.isNotPresent(intValue)) {
              if (!quiet) {
                // The first argument `1` of `2` should be a non-empty list of positive integers.
                Errors.printMessage(ast.topHead(), "coef", F.list(arg, ast.topHead()), engine);
              }
              return null;
            }
            if (nonNegative && intValue < 0) {
              if (!quiet) {
                // The first argument `1` of `2` should be a non-empty list of positive integers.
                Errors.printMessage(ast.topHead(), "coef", F.list(arg, ast.topHead()), engine);
              }
              return null;
            }
            result[i - 1] = intValue;
          }
          return result;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          // `1`.
          Errors.printMessage(ast.topHead(), "error",
              F.List("RuntimeException in Validate#checkListOfInts()."));
        }
      }
    }
    if (!quiet) {
      // The first argument `1` of `2` should be a non-empty list of positive integers.
      Errors.printMessage(ast.topHead(), "coef", F.list(arg, ast.topHead()), engine);
    }
    return null;
  }

  /**
   * Check the argument, if it's an {@code IAST} of {@code int} values in the range {@code minValue}
   * (inclusive), {@code maxValue} (inclusive).
   *
   * @param ast
   * @param arg
   * @param minValue
   * @param maxValue
   * @param engine
   * @return <code>null</code> if the conversion isn't possible
   */
  public static int[] checkListOfInts(IAST ast, IExpr arg, int minValue, int maxValue,
      EvalEngine engine) {
    // CPD-OFF range test and message differ per validator
    if (arg.isList()) {
      IAST list = (IAST) arg;
      if (list.argSize() > 0) {
        int[] result = new int[list.argSize()];
        int intValue = 0;
        try {
          for (int i = 1; i < list.size(); i++) {
            intValue = list.get(i).toIntDefault();
            if (intValue == Config.INVALID_INT) {
            // CPD-ON
              // List of Java int numbers expected in `1`.
              Errors.printMessage(ast.topHead(), "listofints", F.list(arg), engine);
              return null;
            }
            if (minValue > intValue || intValue > maxValue) {
              // List of Java int numbers expected in `1`.
              Errors.printMessage(ast.topHead(), "listofints", F.list(arg), engine);
              return null;
            }
            result[i - 1] = intValue;
          }
          return result;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          //
        }
      }
    }
    Errors.printMessage(ast.topHead(), "listofints", F.list(arg), engine);
    return null;
  }

  /**
   * @param ast
   * @param arg
   * @param position
   * @param stringLength
   * @param minValue
   * @param maxValue
   * @param engine
   * @return <code>null</code> if the conversion isn't possible
   */
  public static int[][] checkListOfSequenceSpec(IAST ast, IExpr arg, int position, int stringLength,
      int minValue, int maxValue, EvalEngine engine) {
    if (arg.isList()) {
      IAST list = (IAST) arg;
      if (list.argSize() > 0) {
        int[][] result = new int[list.argSize()][2];
        int intValue = 0;
        try {
          IExpr expr;
          for (int i = 1; i < list.size(); i++) {
            expr = list.get(i);
            if (expr.isList2()) {
              intValue = expr.first().toIntDefault();
              if (F.isNotPresent(intValue)) {
                // Sequence specification or a list of sequence specifications expected at position
                // `1` in `2`.
                Errors.printPositionMessage(ast.topHead(), "mseqs", ast, position, engine);
                return null;
              }
              result[i - 1][0] = intValue;

              intValue = expr.second().toIntDefault();
              if (F.isNotPresent(intValue)) {
                // Sequence specification or a list of sequence specifications expected at position
                // `1` in `2`.
                Errors.printPositionMessage(ast.topHead(), "mseqs", ast, position, engine);
                return null;
              }
              result[i - 1][0] = intValue;
            } else {
              intValue = expr.toIntDefault();
              if (F.isNotPresent(intValue)) {
                // List of Java int numbers expected in `1`.
                Errors.printMessage(ast.topHead(), "listofints", F.list(arg), engine);
                return null;
              }
              if (minValue > intValue || intValue > maxValue) {
                // List of Java int numbers expected in `1`.
                Errors.printMessage(ast.topHead(), "listofints", F.list(arg), engine);
                return null;
              }
              if (intValue >= 0) {
                result[i - 1][0] = 1;
                result[i - 1][1] = intValue;
              } else {
                result[i - 1][0] = stringLength + intValue;
                result[i - 1][1] = stringLength;
              }
            }
          }
          return result;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          //
        }
      }
    }
    Errors.printMessage(ast.topHead(), "listofints", F.list(arg), engine);
    return null;
  }

  public static IAST checkListOfStrings(IAST ast, int position, ISymbol head, EvalEngine engine) {
    if (ast.get(position).isList()) {
      IAST strs = (IAST) ast.get(position);
      for (int i = 1; i < strs.size(); i++) {
        if (!strs.get(i).isString()) {
          // String or list of strings expected at position `1` in `2`.
          return Errors.printMessage(head, "strse", F.List(F.ZZ(position), ast), engine);
        }
      }
      return strs;
    } else {
      if (!ast.get(position).isString()) {
        // String or list of strings expected at position `1` in `2`.
        return Errors.printMessage(head, "strse", F.List(F.ZZ(position), ast), engine);
      }
      return ast.get(position).makeList();
    }
  }

  /**
   * Get a dimension parameter. <code>arg</code> is expected to be a positive integer or a list of
   * positive integers.
   *
   * @param ast
   * @param arg
   * @param engine
   * @return <code>null</code> if the conversion isn't possible
   */
  public static int[] checkDimension(IAST ast, IExpr arg, EvalEngine engine) {
    if (arg.isInteger()) {
      int n = arg.toIntDefault();
      if (n > 0) {
        return new int[] {n};
      }
    // CPD-OFF range test and message differ per validator
    } else if (arg.isList()) {
      IAST list = (IAST) arg;
      if (list.argSize() > 0) {
        int[] result = new int[list.argSize()];
        int intValue = 0;
        try {
          for (int i = 1; i < list.size(); i++) {
            intValue = list.get(i).toIntDefault();
            if (intValue <= 0) {
            // CPD-ON
              // The dimension parameter `1` is expected to be a positive integer or a list of
              // positive integers
              Errors.printMessage(ast.topHead(), "posdim", F.list(arg), engine);
              return null;
            }
            result[i - 1] = intValue;
          }
          return result;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          //
        }
      }
    }
    // The dimension parameter `1` is expected to be a positive integer or a list of positive
    // integers
    Errors.printMessage(ast.topHead(), "posdim", F.list(arg), engine);
    return null;
  }

  /**
   * Check the {@code ast}s argument, if it's a Java {@code int} value in the range [ {@code
   * startValue}, Integer.MAX_VALUE]
   *
   * @param ast
   * @param position the arguments position in the {@code ast}
   * @param startValue
   */
  public static int checkIntType(IAST ast, int position, int startValue)
      throws ArgumentTypeException {
    final IExpr arg = ast.get(position);
    if (arg instanceof IntegerSym) {
      // IntegerSym always fits into an int number
      int result = ((IntegerSym) arg).toInt();
      if (startValue > result) {
        // Machine-sized integer expected at position `2` in `1`.
        String str = Errors.getMessage("intm",
            Errors.positionMessageArguments("intm", ast, position), EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      return result;
    }
    if (arg.isReal() || arg.isRational()) {
      int result = arg.toIntDefault();
      if (F.isNotPresent(result) || startValue > result) {
        // Machine-sized integer expected at position `2` in `1`.
        String str = Errors.getMessage("intm",
            Errors.positionMessageArguments("intm", ast, position), EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      return result;
    }
    // Machine-sized integer expected at position `2` in `1`.
    String str = Errors.getMessage("intm",
        Errors.positionMessageArguments("intm", ast, position), EvalEngine.get());
    throw new ArgumentTypeException(str);
  }

  public static int checkNonNegativeIntType(IAST ast, int pos) {
    if (ast.get(pos).isReal()) {
      int result = ast.get(pos).toIntDefault();
      if (F.isNotPresent(result) || 0 > result) {
        // Non-negative machine-sized integer expected at position `2` in `1`.
        String str = Errors.getMessage("intnm",
            Errors.positionMessageArguments("intnm", ast, pos), EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      return result;
    }
    // Non-negative machine-sized integer expected at position `2` in `1`.
    String str = Errors.getMessage("intnm",
        Errors.positionMessageArguments("intnm", ast, pos), EvalEngine.get());
    throw new ArgumentTypeException(str);
  }

  public static int checkPositiveIntType(IAST ast, int pos) {
    if (ast.get(pos).isReal()) {
      int result = ast.get(pos).toIntDefault();
      if (F.isNotPresent(result) || 0 >= result) {
        // Positive machine-sized integer expected at position `2` in `1`.
        String str = Errors.getMessage("intpm", Errors.positionMessageArguments("intpm", ast, pos),
            EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      return result;
    }
    // Positive machine-sized integer expected at position `2` in `1`.
    String str = Errors.getMessage("intpm", Errors.positionMessageArguments("intpm", ast, pos),
            EvalEngine.get());
    throw new ArgumentTypeException(str);
  }

  /** Check the expression, if it's a Java {@code int} value in the range [0 , Integer.MAX_VALUE] */
  public static int checkIntLevelType(IExpr expr) {
    return checkIntLevelType(expr, 0);
  }

  /**
   * Check the expression, if it's a Java {@code int} value in the range [ {@code startValue},
   * Integer.MAX_VALUE]
   *
   * @param expr a real number or {@link F#CInfinity}, {@link F#CNInfinity} will be converted to a
   *        Java <code>int</code> if possible, otherwise throw a <code>ArgumentTypeException</code>
   *        exception.
   * @throws ArgumentTypeException
   */
  public static int checkIntLevelType(IExpr expr, int startValue) {
    if (expr.isInfinity()) {
      // maximum possible level in Symja
      return Integer.MAX_VALUE;
    }
    if (expr.isReal()) {
      int result = expr.toIntDefault();
      if (F.isNotPresent(result) || startValue > result) {
        // Level specification value greater equal `1` expected instead of `2`.
        String str =
            Errors.getMessage("intlevel", F.list(F.ZZ(startValue), expr), EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      return result;
    }
    if (expr.isNegativeInfinity()) {
      // minimum possible level in Symja
      int result = Config.INVALID_INT;
      if (startValue > result) {
        // Level specification value greater equal `1` expected instead of `2`.
        String str =
            Errors.getMessage("intlevel", F.list(F.ZZ(startValue), F.CNInfinity), EvalEngine.get());
        throw new ArgumentTypeException(str);
      }
      return result;
    }
    // Level specification value greater equal `1` expected instead of `2`.
    String str = Errors.getMessage("intlevel", F.list(F.ZZ(startValue), expr), EvalEngine.get());
    throw new ArgumentTypeException(str);
  }

  /**
   * Check the expression, if it's a Java {@code int} value in the range [ {@code startValue},
   * Integer.MAX_VALUE]
   *
   * @param expr a signed number which will be converted to a Java <code>int</code> if possible,
   *        otherwise return {@link Config#INVALID_INT}
   * @return {@link Config#INVALID_INT} if a <code>Java int</code> value couldn't be determined.
   */
  public static int checkIntType(ISymbol head, IExpr expr, int startValue, EvalEngine engine) {
    int result = expr.toIntDefault();
    if (F.isNotPresent(result) || startValue > result) {
      // Java int value greater equal `1` expected instead of `2`.
      Errors.printMessage(head, "intjava", F.list(F.ZZ(startValue), expr), engine);
      return Config.INVALID_INT;
    }
    return result;
  }

  /**
   * Check the argument, if it's a Java {@code int} value in the range [ {@code startValue},
   * Integer.MAX_VALUE].
   *
   * @param expr
   * @param startValue
   * @param engine
   * @throws ArgumentTypeException if it's not a Java int value in the range.
   */
  public static int throwIntType(IExpr expr, int startValue, EvalEngine engine) {
    int result = expr.toIntDefault();
    if (F.isNotPresent(result) || startValue > result) {
      // Java int value greater equal `1` expected instead of `2`.
      String str = Errors.getMessage("intjava", F.list(F.ZZ(startValue), expr), engine);
      throw new ArgumentTypeException(str);
    }
    return result;
  }

  /**
   * Check if the argument at the given position is a <code>List()</code> (i.e. <code>{...}</code>)
   * object.
   *
   * @param position the position which has to be a list.
   * @param engine the evaluation engine
   * @return <code>F.NIL</code> if the check failed
   */
  public static IAST checkListType(IAST ast, int position, EvalEngine engine) {
    if (ast.get(position).isList()) {
      return (IAST) ast.get(position);
    }
    // List expected at position `1` in `2`.
    return Errors.printPositionMessage(ast.topHead(), "list", ast, position, engine);
  }

  /**
   * Check if the argument at the given position is a <code>IStringX</code> string object.
   *
   * @param position the position which has to be a string.
   * @param engine the evaluation engine
   * @return <code>F.NIL</code>
   */
  public static IExpr checkStringType(IAST ast, int position, EvalEngine engine) {
    if (ast.get(position) instanceof IStringX) {
      return ast.get(position);
    }
    // String expected at position `1` in `2`
    return Errors.printPositionMessage(ast.topHead(), "string", ast, position, engine);
  }

  /**
   * Are the parts of a context name between its backquotes symbol names, such as
   * <code>A`b1`</code> or <code>`Private`</code>, which may start with one backquote?
   */
  private static boolean validContextParts(String contextName) {
    String name = contextName.startsWith("`") ? contextName.substring(1) : contextName;
    if (name.length() < 2) {
      // the bare backquote "`" names no context
      return false;
    }
    String[] parts = name.substring(0, name.length() - 1).split("`", -1);
    for (String part : parts) {
      if (part.isEmpty() || !(Character.isLetter(part.charAt(0)) || part.charAt(0) == '$')) {
        return false;
      }
      for (int i = 1; i < part.length(); i++) {
        char c = part.charAt(i);
        if (!Character.isLetterOrDigit(c) && c != '$') {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Check if the argument at the given position is a <code>IStringX</code> string object.
   *
   * @param position the position which has to be a string.
   * @throws ArgumentTypeException if it's not a symbol.
   */
  public static String checkContextName(IAST ast, int position) {
    if (ast.get(position).isString()) {
      IStringX strX = (IStringX) ast.get(position);
      String contextName = strX.toString();
      if (contextName.length() > 0) {
        if (contextName.charAt(contextName.length() - 1) != '`'
            || !validContextParts(contextName)) {
          // `1` is not a valid context name.
          String str = Errors.getMessage("cxt", F.list(strX), EvalEngine.get());
          throw new ArgumentTypeException(str);
        }
        return contextName;
      }
    }
    // `1` is not a valid context name.
    String str = Errors.getMessage("cxt", F.list(ast.get(position)), EvalEngine.get());
    throw new ArgumentTypeException(str);
  }

  /**
   * Check if the argument at the given position is a single symbol or a list of symbols.
   *
   * @param ast
   * @param position the position which has to be a symbol or list.
   * @param engine the evaluation engine
   * @return a list of symbols defined at <code>ast.get(position)</code> or otherwise <code>F.NIL
   *     </code>
   */
  public static IAST checkSymbolOrSymbolList(IAST ast, int position, EvalEngine engine) {
    if (ast.get(position).isList()) {
      IAST listOfSymbols = (IAST) ast.get(position);
      for (int i = 1; i < listOfSymbols.size(); i++) {
        if (Validate.checkSymbolType(listOfSymbols, i, engine).isNIL()) {
          return F.NIL;
        }
      }
      return listOfSymbols;
    } else {
      IExpr temp = Validate.checkSymbolType(ast, position, engine);
      if (temp.isPresent()) {
        return F.list(temp);
      }
    }
    return F.NIL;
  }

  /**
   * Check if the argument at the given position is a list of symbols or <code>Set</code> and
   * <code>SefDelayed</code> definitions from a local variable definition.
   *
   * @param ast
   * @param position the position which has to be a list of symbols
   * @param engine the evaluation engine
   * @return a list of symbols defined at <code>ast.get(position)</code> or otherwise <code>F.NIL
   */
  public static IAST checkLocalVariableList(IAST ast, int position, EvalEngine engine) {
    if (ast.get(position).isList()) {
      IAST listOfSymbols = (IAST) ast.get(position);
      listOfSymbols = F.flattenSequence(listOfSymbols).orElse(listOfSymbols);
      IASTMutable normalized = F.NIL;
      for (int i = 1; i < listOfSymbols.size(); i++) {
        IExpr arg = listOfSymbols.get(i);
        if (arg.isSymbol()) {
          continue;
        }
        if (arg.isASTSizeGE(S.Set, 2) || arg.isASTSizeGE(S.SetDelayed, 2)) {
          if (arg.first().isSymbol()) {
            if (arg.size() != 3) {
              // {x = o} for a pattern variable o___ which matched no or several elements: the
              // value is the sequence of them
              IAST assignment = (IAST) arg;
              IASTAppendable values = F.ast(S.Sequence, assignment.size());
              values.appendAll(assignment, 2, assignment.size());
              if (normalized.isNIL()) {
                normalized = listOfSymbols.copy();
              }
              normalized.set(i, F.binaryAST2(assignment.head(), assignment.arg1(), values));
            }
            continue;
          }
          // Local variable specification `1` contains `2`, which is an assignment to `3`; only
          // assignments to symbols are allowed.
          return Errors.printMessage(ast.topHead(), "lvset",
              F.list(ast.get(position), arg, arg.first()), engine);
        }
        // Local variable specification `1` contains `2` which is not a symbol or an assignment to
        // a symbol.
        return Errors.printMessage(ast.topHead(), "lvsym", F.list(ast.get(position), arg), engine);
      }
      return normalized.isPresent() ? normalized : listOfSymbols;
    }
    // Local variable specification `1` is not a List.
    return Errors.printMessage(ast.topHead(), "lvlist", F.list(ast.get(position)), engine);
  }

  /**
   * Check if the argument at the given position is a single variable or a list of variables.
   * Otherwise print message <code>ivar</code>.
   *
   * @param ast
   * @param position the position which has to be a variable or list of variables.
   * @param engine engine to print a message if the expression is no variable
   * @return a list of symbols defined at <code>ast.get(position)</code> or <code>F.NIL</code>
   *         otherwise.
   */
  public static IAST checkIsVariableOrVariableList(IAST ast, int position, ISymbol head,
      EvalEngine engine) {
    IAST vars = null;
    IExpr temp = null;
    if (ast.get(position).isList()) {
      vars = (IAST) ast.get(position);
      for (int i = 1; i < vars.size(); i++) {
        temp = Validate.checkIsVariable(vars, i, head, engine);
        if (temp.isNIL()) {
          return F.NIL;
        }
      }
      return vars;
    } else {
      temp = Validate.checkIsVariable(ast, position, head, engine);
      if (temp.isNIL()) {
        return F.NIL;
      }
      return F.list(temp);
    }
  }

  public static IAST checkIsAlgebraicVariableOrAlgebraicVariableList(IAST ast, int position,
      ISymbol head, EvalEngine engine) {
    IAST vars = null;
    IExpr temp = null;
    if (ast.get(position).isList()) {
      vars = (IAST) ast.get(position);
      for (int i = 1; i < vars.size(); i++) {
        temp = Validate.checkIsAlgebraicVariable(vars, i, head, engine);
        if (temp.isNIL()) {
          return F.NIL;
        }
      }
      return vars;
    } else {
      temp = Validate.checkIsAlgebraicVariable(ast, position, head, engine);
      if (temp.isNIL()) {
        return F.NIL;
      }
      return F.list(temp);
    }
  }

  /**
   * Check if the argument at the given position is a symbol.
   *
   * @param ast the ast which should be evaluated
   * @param position the position which has to be a symbol.
   * @param engine evaluatioin engine
   * @return <code>F.NIL</code> if the argument at the given position is not a symbol.
   */
  public static IExpr checkSymbolType(IAST ast, int position, EvalEngine engine) {
    IExpr arg = ast.get(position);
    if (arg.isSymbol()) {
      return arg;
    }
    // Argument `1` at position `2` is expected to be a symbol.
    return Errors.printMessage(ast.topHead(), "sym", F.list(arg, F.ZZ(position)), engine);
  }

  /**
   * Check if the argument at the given position is a variable, i.e. a symbol which doesnt't have
   * the <code>Constant</code> attribute set.
   *
   * @param position the position which has to be a variable.
   * @return <code>F.NIL</code> if the argument is not a variable
   */
  public static IExpr checkIsVariable(IAST ast, int position, EvalEngine engine) {
    return checkIsVariable(ast, position, ast.topHead(), engine);
  }

  /**
   * Check if the argument at the given position is a variable, i.e. a symbol which doesnt't have
   * the <code>Constant</code> attribute set. Otherwise print message <code>ivar</code>.
   *
   * @param ast
   * @param position
   * @param head
   * @param engine
   */
  public static IExpr checkIsVariable(IAST ast, int position, ISymbol head, EvalEngine engine) {
    IExpr arg = ast.get(position);
    if (arg.isVariable()) {
      return arg;
    }
    // `1` is not a valid variable.
    return Errors.printMessage(head, "ivar", F.list(arg), engine);
  }

  public static IExpr checkIsAlgebraicVariable(IAST ast, int position, ISymbol head,
      EvalEngine engine) {
    IExpr arg = ast.get(position);
    if (arg.isVariable()) {
      return arg;
    }
    IAST[] derivative = arg.isDerivative();
    if (derivative != null) {
      return arg;
    }
    // `1` is not a valid variable.
    return Errors.printMessage(head, "ivar", F.list(arg), engine);
  }

  /**
   * Check if the argument is an AST, otherwise throw an <code>ArgumentTypeException</code> with
   * message &quot;Cannot assign to raw object `1`.&quot;
   * 
   * @param setOperator TODO
   *
   * @throws ArgumentTypeException if it's not an AST.
   */
  public static IAST checkASTUpRuleType(IExpr expr, IBuiltInSymbol setOperator) {
    if (expr.isAST()) {
      return (IAST) expr;
    }
    // Cannot assign to raw object `1`.
    Errors.printMessage(setOperator, "setraw", F.list(expr), EvalEngine.get());
    throw new FailedException();
  }

  public static IAST checkASTTagRuleType(IExpr expr, IBuiltInSymbol setOperator) {
    if (expr.isAST()) {
      return (IAST) expr;
    }
    // Cannot assign to raw object `1`.
    String str = Errors.getMessage("setraw", F.list(expr));
    throw new ArgumentTypeException(str);
  }

  /**
   * Check if the expression is an {@link IAST} object, otherwise print an error message.
   *
   * @param ast the AST which should be evaluated
   * @param position
   * @param engine
   * @return <code>F.NIL</code> if the expression is no <code>IAST</code> object.
   */
  public static IAST checkASTType(IAST ast, IExpr arg1, int position, EvalEngine engine) {
    if (arg1.isAST()) {
      return (IAST) arg1;
    }
    // Nonatomic expression expected.
    return Errors.printPositionMessage(ast.topHead(), "normal", ast, position, engine);
  }

  /**
   * Check if the expression is an {@link IAST} or {@link IAssociation} object, otherwise print an
   * error message.
   *
   * @param ast the AST which should be evaluated
   * @param position
   * @param engine
   * @return <code>F.NIL</code> if the expression is no <code>IAST</code> object.
   */
  public static IAST checkASTOrAssociationType(IAST ast, IExpr arg1, int position,
      EvalEngine engine) {
    if (arg1.isASTOrAssociation()) {
      return (IAST) arg1;
    }
    // Nonatomic expression expected.
    return Errors.printPositionMessage(ast.topHead(), "normal", ast, position, engine);
  }

  private Validate() {}

  /**
   * Check if the argument at the given <code>ast</code> position is an equation (i.e. <code>
   * Equal(a,b)</code>) or a list of equations or a boolean <code>And()</code> expression of
   * equations and return a list of expanded expressions, which should be equal to <code>0</code>.
   *
   * @param ast
   * @param position the position of the equations argument in the <code>ast</code> expression.
   */
  public static IASTAppendable checkEquations(final IAST ast, int position) {
    IExpr expr = ast.get(position);
    int size = expr.size();
    IASTAppendable termsEqualNumberList = F.ListAlloc(size > 0 ? size : 1);
    if (expr.isList() || expr.isAnd()) {
      IAST listOrAndAST = (IAST) expr;
      for (int i = 1; i < size; i++) {
        checkEquation(listOrAndAST.get(i), termsEqualNumberList);
      }
      return termsEqualNumberList;
    }
    checkEquation(expr, termsEqualNumberList);
    return termsEqualNumberList;
  }

  /**
   * Check if the argument at the given <code>ast</code> position is an equation or inequation (i.e.
   * <code>Equal(a,b)</code>) or a list of equations or inequations or a boolean <code>And()</code>
   * expression of equations and return a list of expanded expressions, which should be equal to
   * <code>0</code>.
   *
   * @param ast
   * @param position the position of the equations argument in the <code>ast</code> expression.
   */
  public static IASTAppendable checkEquationsAndInequations(final IAST ast, int position) {
    return checkEquationsAndInequations(ast, position, false);
  }

  /**
   * Like {@link #checkEquationsAndInequations(IAST, int)}, but a term which isn't a relation can be
   * read as the equation <code>expr == 0</code>.
   *
   * <p>
   * That reading belongs to the numerical polynomial solvers <code>NSolve</code> and
   * <code>NSolveValues</code>, which take a polynomial system, and not to <code>Solve</code>, which
   * requires a quantified system of equations and inequalities.
   *
   * @param ast
   * @param position the position of the equations argument in the <code>ast</code> expression
   * @param bareExpressionsAreEquations if <code>true</code> read a term which isn't a relation as
   *        the equation <code>expr == 0</code>
   */
  public static IASTAppendable checkEquationsAndInequations(final IAST ast, int position,
      boolean bareExpressionsAreEquations) {
    return checkEquationsAndInequations(ast, position, bareExpressionsAreEquations, false);
  }

  /**
   * Like {@link #checkEquationsAndInequations(IAST, int, boolean)}, but a term with the head
   * <code>Not</code>, <code>Xor</code> or <code>Implies</code> can be kept as a single boolean
   * term, like a disjunction is.
   *
   * @param ast
   * @param position the position of the equations argument in the <code>ast</code> expression
   * @param bareExpressionsAreEquations if <code>true</code> read a term which isn't a relation as
   *        the equation <code>expr == 0</code>
   * @param booleanCombinations if <code>true</code> keep <code>Not, Xor, Implies</code> terms
   */
  public static IASTAppendable checkEquationsAndInequations(final IAST ast, int position,
      boolean bareExpressionsAreEquations, boolean booleanCombinations) {
    IExpr expr = ast.get(position);
    IASTAppendable termsEqualZeroList;
    if (expr.isList() || expr.isAnd()) {
      // a list or a boolean And() expression of equations / inequations
      IAST eqns = (IAST) expr;
      termsEqualZeroList = F.ListAlloc(eqns.size());
      for (int i = 1; i < eqns.size(); i++) {
        addEquationOrInequation(eqns.get(i), termsEqualZeroList, bareExpressionsAreEquations,
            booleanCombinations);
      }
    } else {
      termsEqualZeroList = F.ListAlloc();
      addEquationOrInequation(expr, termsEqualZeroList, bareExpressionsAreEquations,
          booleanCombinations);
    }
    return termsEqualZeroList;
  }

  /**
   * Append a single equation / inequation argument to <code>termsEqualZeroList</code>. Nested
   * <code>And(...)</code> expressions (conjunctions) are flattened recursively,
   * <code>Or(...)</code> expressions (disjunctions) are kept as a single boolean term, and n-ary
   * (chained) relations like <code>Less(a, b, c)</code> are split into their consecutive binary
   * relations.
   *
   * @param arg the equation / inequation / boolean combination
   * @param termsEqualZeroList the collector for the resulting equations / inequations
   * @param bareExpressionsAreEquations if <code>true</code> read a term which isn't a relation as
   *        the equation <code>expr == 0</code>
   * @param booleanCombinations if <code>true</code> keep <code>Not, Xor, Implies</code> terms
   */
  private static void addEquationOrInequation(IExpr arg, IASTAppendable termsEqualZeroList,
      boolean bareExpressionsAreEquations, boolean booleanCombinations) {
    if (arg.isAnd()) {
      // flatten a conjunction of equations / inequations
      IAST and = (IAST) arg;
      for (int j = 1; j < and.size(); j++) {
        addEquationOrInequation(and.get(j), termsEqualZeroList, bareExpressionsAreEquations,
            booleanCombinations);
      }
      return;
    }
    if (arg.isOr()) {
      // keep a disjunction as a single boolean constraint
      termsEqualZeroList.append(arg);
      return;
    }
    if (booleanCombinations && (arg.isNot() || arg.isAST(S.Xor) || arg.isAST(S.Implies, 3))) {
      termsEqualZeroList.append(arg);
      return;
    }
    if (arg.isAST(S.Inequality) && arg.size() >= 6 && (arg.size() % 2) == 0) {
      // a chain with mixed relations, such as `0 <= x < 30`, is the conjunction of its links
      IAST inequality = (IAST) arg;
      for (int j = 2; j < inequality.size(); j += 2) {
        IExpr operator = inequality.get(j);
        if (!(operator instanceof IBuiltInSymbol)) {
          termsEqualZeroList.append(arg);
          return;
        }
        termsEqualZeroList
            .append(F.binaryAST2(operator, inequality.get(j - 1), inequality.get(j + 1)));
      }
      return;
    }
    if (arg.size() > 3 //
        && (arg.isAST(S.Less) //
            || arg.isAST(S.LessEqual) //
            || arg.isAST(S.Greater) //
            || arg.isAST(S.GreaterEqual))) {
      // split an n-ary (chained) relation into its consecutive binary relations
      IAST function = (IAST) arg;
      IBuiltInSymbol head = (IBuiltInSymbol) function.head();
      IExpr lastArg = function.arg1();
      for (int j = 2; j < function.size(); j++) {
        IExpr fj = function.get(j);
        termsEqualZeroList.append(F.binaryAST2(head, lastArg, fj));
        lastArg = fj;
      }
      return;
    }
    if (arg.isAST2() || arg.isTrue() || arg.isFalse()) {
      checkEquationAndInequation(arg, termsEqualZeroList, bareExpressionsAreEquations);
      return;
    }
    if (bareExpressionsAreEquations && isEquationCandidate(arg)) {
      // a bare expression is the equation expr == 0
      subtractListRecursive(arg, termsEqualZeroList);
      return;
    }
    // not an equation or inequation
    throw new ArgumentTypeException(
        "binary equation or inequation expression expected instead of " + arg.toString());
  }

  /**
   * Test if a term which isn't a relation can be read as the equation <code>expr == 0</code>.
   *
   * <p>
   * <code>NSolve({x+y-3, x-y-1}, {x,y})</code> asks for the solutions of
   * <code>x+y-3 == 0 &amp;&amp; x-y-1 == 0</code>, the same way it reads a bare expression of a
   * polynomial system. A string, a list or a rule has no reading as an equation.
   *
   * @param expr a term of the equation list
   * @return <code>true</code> if <code>expr</code> can be read as <code>expr == 0</code>
   */
  private static boolean isEquationCandidate(IExpr expr) {
    return !expr.isList() && !expr.isString() && !expr.isRuleAST() && !expr.isPatternExpr();
  }


  private static void checkEquationAndInequation(IExpr eq, IASTAppendable termsEqualZeroList,
      boolean bareExpressionsAreEquations) {
    if (eq.isEqual()) {
      IAST equal = (IAST) eq;
      IExpr subtract = EvalEngine.get().evaluate(F.Subtract(equal.arg1(), equal.arg2()));
      subtractListRecursive(subtract, termsEqualZeroList);
      return;
    }
    if (eq.isAST2()) {
      IAST equal = (IAST) eq;
      IExpr head = equal.head();
      if (head == S.Equal || head == S.Unequal || head == S.Greater || head == S.GreaterEqual
          || head == S.Less || head == S.LessEqual) {
        final IExpr[] arr = new IExpr[] {F.expandAll(equal.arg1(), true, true),
            F.expandAll(equal.arg2(), true, true)};
        termsEqualZeroList.append(F.ast(arr, head));
        return;
      }
    } else if (eq.isTrue()) {
      termsEqualZeroList.append(S.True);
      return;
    } else if (eq.isFalse()) {
      termsEqualZeroList.append(S.False);
      return;
    }
    if (bareExpressionsAreEquations && isEquationCandidate(eq)) {
      // a bare expression is the equation expr == 0
      subtractListRecursive(eq, termsEqualZeroList);
      return;
    }
    // not an equation or inequation
    throw new ArgumentTypeException(
        "binary equation or inequation expression expected instead of " + eq.toString());
  }

  private static void subtractListRecursive(IExpr subtract, IASTAppendable termsEqualZeroList) {
    IASTAppendable components = F.ListAlloc(subtract.isList() ? subtract.size() : 1);
    appendListComponents(subtract, components);
    for (int i = 1; i < components.size(); i++) {
      IExpr component = components.get(i);
      termsEqualZeroList
          .append(F.Equal(component.isTimes() ? component : F.evalExpandAll(component), F.C0));
    }
  }

  /**
   * Split a relation between two equal length lists into its componentwise relations, e.g.
   * <code>{x,y} == {1,2}</code> into <code>{x == 1, y == 2}</code>. Nested lists are split
   * recursively, so <code>{{x,y},{z,w}} == {{1,2},{3,4}}</code> yields four relations.
   *
   * <p>
   * A relation between two lists holds componentwise, so every solver has to take it apart before
   * it can treat its arguments as scalar equations. This is the one place which knows how.
   *
   * @param relation a binary relation, for example an {@link S#Equal} or {@link S#Unequal}
   * @return the list of componentwise relations, or {@link F#NIL} if <code>relation</code> isn't
   *         list valued on both sides or the two lists have different lengths
   */
  public static IAST splitListRelation(IAST relation) {
    if (!relation.isAST2() || !relation.arg1().isList() || !relation.arg2().isList()) {
      return F.NIL;
    }
    IAST lhs = (IAST) relation.arg1();
    IAST rhs = (IAST) relation.arg2();
    if (lhs.size() != rhs.size()) {
      // relations between lists of different lengths aren't componentwise
      return F.NIL;
    }
    IASTAppendable components = F.ListAlloc(lhs.argSize());
    for (int i = 1; i < lhs.size(); i++) {
      IAST component = F.binaryAST2(relation.head(), lhs.get(i), rhs.get(i));
      IAST nested = splitListRelation(component);
      if (nested.isPresent()) {
        components.appendArgs(nested);
      } else {
        components.append(component);
      }
    }
    return components;
  }

  /**
   * Append the scalar components of a (possibly nested) list valued expression to
   * <code>components</code>.
   *
   * <p>
   * A relation between two lists holds componentwise, so the difference of the two sides of
   * <code>{x,y} == {1,2}</code> contributes the two terms <code>x-1</code> and <code>y-2</code>
   * rather than the single list <code>{x-1, y-2}</code> - a solver expects one scalar term per
   * equation.
   *
   * @param expr the difference of the two sides of a relation
   * @param components the collector for the scalar components
   */
  private static void appendListComponents(IExpr expr, IASTAppendable components) {
    if (expr.isList()) {
      IAST list = (IAST) expr;
      for (int i = 1; i < list.size(); i++) {
        appendListComponents(list.get(i), components);
      }
      return;
    }
    components.append(expr);
  }

  /**
   * Check if the given expression is an equation (i.e. <code>Equal(a,b)</code>)
   *
   * @param expr the expression which should be an equation
   */
  /**
   * Append the expanded differences <code>a - last</code> of the equation
   * <code>Equal(a, ..., last)</code> to <code>terms</code>. A relation between two lists holds
   * componentwise, so <code>{x,y} == {1,2}</code> contributes one term per component instead of the
   * single list <code>{x-1, y-2}</code>.
   *
   * @param equal an <code>Equal</code> with at least two arguments
   * @param terms the expressions which must be <code>0</code>
   */
  public static void appendEqualDifferences(IAST equal, IASTAppendable terms) {
    IExpr last = equal.last();
    for (int i = 1; i < equal.argSize(); i++) {
      IExpr temp = F.evalExpandAll(F.Subtract(equal.get(i), last));
      appendListComponents(temp, terms);
    }
  }

  private static void checkEquation(IExpr expr, IASTAppendable termsEqualNumberList) {
    if (expr.isASTSizeGE(S.Equal, 3)) {
      appendEqualDifferences((IAST) expr, termsEqualNumberList);

    } else if (expr.isTrue()) {
      termsEqualNumberList.append(S.True);
      // return S.True;
    } else if (expr.isFalse()) {
      termsEqualNumberList.append(S.False);
      // return S.False;
    } else {
      // not an equation
      throw new ArgumentTypeException(
          "Equal[] expression (a==b) expected instead of " + expr.toString());
    }
  }

  public static void printException(final Appendable buf, final Throwable e) {
    String msg = e.getMessage();
    try {
      if (msg != null) {
        buf.append("\n" + e.getClass().getName() + ": " + msg);
      } else {
        buf.append("\n" + e.getClass().getName());
      }
    } catch (IOException e1) {
      // ignore
    }
  }

  /**
   * Test if a non-negative integer or Infinity is defined in <code>upToAST.arg1()</code>.
   *
   * @param upToAST
   * @param engine
   */
  public static int checkUpTo(IAST upToAST, EvalEngine engine) {
    int upTo = Config.INVALID_INT;
    if (upToAST.arg1().isInfinity()) {
      upTo = Integer.MAX_VALUE;
    } else {
      upTo = upToAST.arg1().toIntDefault();
    }
    if (upTo < 0) {
      // Non-negative integer or Infinity expected at position `1` in `2`.
      Errors.printPositionMessage(S.UpTo, "innf", upToAST, 1, engine);
      return Config.INVALID_INT;
    }
    return upTo;
  }

  /**
   * The symbol a name such as <code>"x"</code>, <code>"Global`x"</code> or <code>"`x"</code>
   * stands for, resolved as the parser resolves the same name in an input. A symbol which doesn't
   * exist yet is created, except in the <code>System`</code> context.
   *
   * @param identifier the symbol name, possibly with its context
   * @param engine the evaluation engine
   * @return <code>null</code> if <code>identifier</code> is not a symbol name
   */
  public static ISymbol symbolOfIdentifier(String identifier, EvalEngine engine) {
    return symbolOfIdentifier(identifier, true, engine);
  }

  /**
   * The symbol a name such as <code>"x"</code>, <code>"Global`x"</code> or <code>"`x"</code>
   * stands for, resolved as the parser resolves the same name in an input.
   *
   * <p>
   * The <code>System`</code> context is shared by all engines, so a name in it is only looked up:
   * <code>"System`foo"</code> is a symbol only if <code>System`foo</code> exists already.
   *
   * @param identifier the symbol name, possibly with its context
   * @param create create a symbol which doesn't exist yet
   * @param engine the evaluation engine
   * @return <code>null</code> if <code>identifier</code> is not a symbol name, or names no
   *         existing symbol and <code>create</code> is <code>false</code>
   */
  public static ISymbol symbolOfIdentifier(String identifier, boolean create, EvalEngine engine) {
    // `x names x in a context relative to $Context
    boolean relative = identifier.length() > 1 && identifier.charAt(0) == '`';
    if (!Scanner.isIdentifier(relative ? identifier.substring(1) : identifier)) {
      return null;
    }
    final boolean relaxedSyntax = engine.isRelaxedSyntax();
    int indx = identifier.lastIndexOf('`');
    if (indx < 0) {
      return create ? F.symbol(identifier, engine)
          : engine.getContextPath().findSymbol(identifier, relaxedSyntax);
    }
    String shortName = identifier.substring(indx + 1);
    String contextStr = identifier.substring(0, indx + 1);
    String contextName = ContextPath.resolveContextName(contextStr, engine);
    if (Context.SYSTEM_CONTEXT_NAME.equals(contextName)) {
      return ContextPath.findSymbol(shortName, Context.SYSTEM, relaxedSyntax);
    }
    if (create) {
      return F.symbol(shortName, contextStr, null, engine);
    }
    IBuiltInSymbol alias = ContextPath.systemAlias(contextName, shortName);
    if (alias != null) {
      return alias;
    }
    Context context = engine.getContextPath().findContext(contextName);
    return context == null ? null : ContextPath.findSymbol(shortName, context, relaxedSyntax);
  }

  public static IExpr checkIdentifierHoldPattern(final IExpr expr, IAST ast, EvalEngine engine) {
    ISymbol sym = null;
    if (expr.isString()) {
      sym = symbolOfIdentifier(expr.toString(), engine);
      if (sym == null) {
        // Argument `1` at position `2` is expected to be a symbol.
        return Errors.printMessage(ast.topHead(), "sym", F.list(expr, F.C1), engine);
      }
    } else if (expr.isSymbol()) {
      sym = (ISymbol) expr;
    } else if (expr.isAST(S.HoldPattern, 2) && expr.first().isSymbol()) {
      sym = (ISymbol) expr.first();
    } else {
      // Symbol, string or HoldPattern(symbol) expected at position `2` in `1`.
      return Errors.printMessage(ast.topHead(), "ssle", F.list(expr, F.C1), engine);
    }
    return sym;
  }

  /**
   * Test if <code>expr</code> is a symbol or a string which can be converted into a MessageName
   * tag.
   *
   * @param expr
   * @param ast
   * @param engine
   * @return <code>null</code> if <code>expr</code> cannot be converted into a symbol
   */
  public static String checkMessageNameTag(final IExpr expr, IAST ast, EvalEngine engine) {
    if (expr.isString() || expr.isSymbol()) {
      return expr.toString();
    } else {
      // Argument `1` at position `2` is expected to be a symbol.
      Errors.printMessage(ast.topHead(), "sym", F.list(expr, F.C1), engine);
    }
    return null;
  }
}
