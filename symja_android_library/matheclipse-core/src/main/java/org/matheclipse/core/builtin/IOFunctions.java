package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.OutputStreamExpr;
import org.matheclipse.core.form.Documentation;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.parser.client.ParserConfig;

public class IOFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      // S.General.setEvaluator(new General());
      S.Echo.setEvaluator(new Echo());
      S.EchoLabel.setEvaluator(new EchoLabel());
      S.EchoFunction.setEvaluator(new EchoFunction());
      S.EchoTiming.setEvaluator(new EchoTiming());
      S.Message.setEvaluator(new Message());
      S.Messages.setEvaluator(new Messages());
      S.Names.setEvaluator(new Names());
      S.Print.setEvaluator(new Print());
      S.Short.setEvaluator(new Short());
      S.StyleForm.setEvaluator(new StyleForm());
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Echo(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints the <code>expr</code> to the default output stream and returns <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Echo(expr, label)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints <code>label</code> before printing <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Echo(expr, label, head)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints <code>label</code> before printing <code>head(expr)</code> and returns <code>expr
   * </code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; {Echo(f(x,y)), Print(g(a,b))}
   * {f(x,y),Null}
   * </code>
   * </pre>
   *
   * <p>
   * prints
   *
   * <pre>
   * <code>f(x,y)
   * g(a,b)
   * </code>
   * </pre>
   *
   * <p>
   * and returns
   *
   * <pre>
   * <code>{f(x,y),Null}
   * </code>
   * </pre>
   */
  private static class Echo extends Print implements IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final PrintStream stream = engine.getOutPrintStream();
      final StringBuilder buf = new StringBuilder();
      OutputFormFactory out = OutputFormFactory.get(engine.isRelaxedSyntax());
      boolean[] convert = new boolean[] {true};
      IExpr arg1 = ast.arg1();
      IExpr result = engine.evaluate(arg1);
      if (ast.argSize() >= 2) {
        IExpr arg2 = engine.evaluate(ast.arg2());
        printExpression(arg2, out, buf, convert, engine);
        if (ast.isAST3()) {
          IExpr arg3 = engine.evaluate(F.unaryAST1(ast.arg3(), arg1));
          printExpression(arg3, out, buf, convert, engine);
        } else {
          printExpression(result, out, buf, convert, engine);
        }
      } else {
        printExpression(result, out, buf, convert, engine);
      }
      printLine(stream, buf.toString(), engine);
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * <code>EchoTiming(expr)</code> - print the seconds the evaluation of <code>expr</code> takes and
   * return the result; <code>EchoTiming(expr, label)</code> - print the label in front of them. The
   * option <code>Method</code> is a function which gives <code>{time, result}</code> for the
   * unevaluated <code>expr</code>, <code>AbsoluteTiming</code> by default.
   */
  private static final class EchoTiming extends Print implements IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int argSize = ast.argSize();
      IExpr method = S.AbsoluteTiming;
      if (argSize >= 2 && ast.get(argSize).isRuleAST()
          && ast.get(argSize).first() == S.Method) {
        method = ast.get(argSize).second();
        argSize--;
      }
      if (argSize < 1 || argSize > 2) {
        return Errors.printArgMessage(ast, ARGS_1_2, engine);
      }
      final IExpr timing = engine.evaluate(F.unaryAST1(method, ast.arg1()));
      if (!timing.isList2()) {
        return F.NIL;
      }
      final StringBuilder buf = new StringBuilder();
      final OutputFormFactory out = OutputFormFactory.get(engine.isRelaxedSyntax());
      final boolean[] convert = new boolean[] {true};
      if (argSize == 2) {
        printExpression(engine.evaluate(ast.arg2()), out, buf, convert, engine);
        buf.append(' ');
      }
      printExpression(timing.first(), out, buf, convert, engine);
      printLine(engine.getOutPrintStream(), buf.toString(), engine);
      return timing.second();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST, Attribute.SEQUENCEHOLD);
      setOptions(newSymbol, F.list(F.Rule(S.Method, S.AbsoluteTiming)));
    }
  }

  /**
   *
   *
   * <pre>
   * <code>EchoFunction()[expr]
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * operator form of the <code>Echo</code>function. Print the <code>expr</code> to the default
   * output stream and return <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>EchoFunction(head)[expr]
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints <code>head(expr)</code> and returns <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>EchoFunction(label, head)[expr]
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * prints <code>label</code> before printing <code>head(expr)</code> and returns <code>expr
   * </code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; {EchoFunction()[f(x,y)], Print(g(a,b))}
   * {f(x,y),Null}
   * </code>
   * </pre>
   *
   * <p>
   * prints
   *
   * <pre>
   * <code>f(x,y)
   * g(a,b)
   * </code>
   * </pre>
   *
   * <p>
   * and returns
   *
   * <pre>
   * <code>{f(x,y),Null}
   * </code>
   * </pre>
   */
  /**
   * <code>EchoLabel(label)[expr]</code> - print <code>expr</code> with a label in front of it and
   * return it.
   *
   * <p>
   * The same as <code>Echo(expr, label)</code>, which is what it is answered with. A notebook uses
   * it to say where a line of output came from - WLJS labels what the evaluation kernel prints with
   * <code>EchoLabel["KernelPrint"]</code> before showing it - and left unevaluated it takes the
   * message with it.
   */
  private static final class EchoLabel extends Print {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST1() && ast.head().isAST1()) {
        return F.binaryAST2(S.Echo, ast.arg1(), ast.head().first());
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the third element is what lets the head be EchoLabel[label] rather than the symbol itself
      return ARGS_0_1_0;
    }
  }

  private static final class EchoFunction extends Print {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {

      if (ast.isAST1() && ast.head().isAST()) {
        final int size = ast.head().size();
        switch (size) {
          case 1:
            return F.Echo(ast.arg1());
          case 2:
            return echo(ast.arg1(), ast.head().first(), engine);
          case 3:
            return F.ternaryAST3(S.Echo, ast.arg1(), ast.head().first(), ast.head().second());
          default:
        }
      }
      return F.NIL;
    }

    private static IExpr echo(final IExpr arg1, IExpr headFirst, EvalEngine engine) {
      final PrintStream stream = engine.getOutPrintStream();
      final StringBuilder buf = new StringBuilder();
      OutputFormFactory out = OutputFormFactory.get(engine.isRelaxedSyntax());
      boolean[] convert = new boolean[] {true};
      IExpr result = engine.evaluate(arg1);
      IExpr arg3 = engine.evaluate(F.unaryAST1(headFirst, arg1));
      printExpression(arg3, out, buf, convert, engine);
      stream.println(buf.toString());
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2_0;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Message(symbol::msg, expr1, expr2, ...)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * displays the specified message, replacing placeholders in the message text with the
   * corresponding expressions.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; a::b = &quot;Hello world!&quot;
   * Hello world!
   *
   * &gt;&gt; Message(a::b)
   * a: Hello world!
   *
   * &gt;&gt; a::c := &quot;Hello `1`, Mr 00`2`!&quot;
   *
   * &gt;&gt; Message(a::c, &quot;you&quot;, 3 + 4)
   * a: Hello you, Mr 007!
   * </code>
   * </pre>
   */
  private static class Message extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() > 1) {
        if (ast.arg1().isString()) {
          String message = ast.arg1().toString();
          for (int i = 2; i < ast.size(); i++) {
            message = message.replaceAll("`" + (i - 1) + "`", ast.get(i).toString());
          }
          return F.stringx(": " + message);
        }
        if (ast.arg1().isAST(S.MessageName, 3)) {
          IAST messageName = (IAST) ast.arg1();
          String messageShortcut = messageName.arg2().toString();
          if (messageName.arg1().isSymbol()) {
            ISymbol symbol = (ISymbol) messageName.arg1();
            if (engine.isMessageDisabled(symbol.toString(), messageShortcut)) {
              // Off(symbol::tag) - neither printed nor seen by Check
              return S.Null;
            }
            IExpr temp = Errors.message(symbol, messageShortcut, ast, engine.getOutputSizeLimit());
            if (temp.isNIL()) {
              // a tag without a text is still a message; its arguments follow in parentheses
              StringBuilder buf = new StringBuilder(symbol.toString());
              buf.append(": -- Message text not found --");
              for (int i = 2; i < ast.size(); i++) {
                buf.append(" (").append(ast.get(i).toString()).append(')');
              }
              temp = F.stringx(buf.toString());
            }
            // a generated message, which an enclosing Check sees
            Errors.noteMessage(symbol, messageShortcut, engine);
            if (!Errors.isSilenced(engine, symbol, messageShortcut)) {
              // a kernel driven over a link sends the message on, as for a built-in message
              Errors.notifyMessage(symbol, messageShortcut, engine);
              engine.getErrorPrintStream().append(temp.toString() + "\n");
            }
            return temp;
          }
          return Errors.message(S.General, messageShortcut, ast, engine.getOutputSizeLimit());
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  private static class Messages extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = Validate.checkIsVariable(ast, 1, engine);
      if (arg1.isSymbol()) {
        ISymbol symbol = (ISymbol) arg1;
        RulesData rulesData = symbol.getRulesData();
        if (rulesData != null) {
          Map<String, IStringX> map = rulesData.getMessages();
          if (map != null) {
            IASTAppendable result = F.ListAlloc(map.size());
            for (Map.Entry<String, IStringX> entry : map.entrySet()) {
              result.append(F.RuleDelayed(F.HoldPattern(F.MessageName(symbol, entry.getKey())),
                  entry.getValue()));
            }
            return result;
          }
        }
        return F.CEmptyList;
      }
      return F.NIL;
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

  /**
   * <code>Short[expr]</code> and <code>Short[expr, n]</code> are display wrappers: they stay as
   * they are - <code>InputForm</code> and <code>FullForm</code> write the wrapper and the whole
   * expression - and the printer decides what to show. Where the output has no page width
   * (<code>ToString</code>) that is the whole expression; where it has one (a console, a printed
   * result) the elements that do not fit into about <code>n</code> lines are replaced by
   * <code>Skeleton[k]</code>, written <code>&lt;&lt;k&gt;&gt;</code>.
   */
  private static class Short extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static class StyleForm extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.StyleForm) {
        return ast.apply(S.Style);
      }
      return F.NIL;
    }
  }

  private static final class Names extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return Documentation.getAllNames();
      }

      IExpr arg1 = ast.arg1();
      boolean ignoreCase = ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS;
      boolean resolveAliases = true;
      if (ast.size() > 2) {
        final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine, true);
        if (options.isUnknownOption()) {
          return F.NIL;
        }
        if (options.isTrue(S.SpellingCorrection)) {
          // `1` currently not supported in `2`.
          return Errors.printMessage(S.Names, "unsupported",
              F.List(F.Rule(S.SpellingCorrection, S.True), S.Names), engine);
        }
        IExpr option = options.getOption(S.IgnoreCase);
        if (option.isTrue()) {
          ignoreCase = true;
        }
        resolveAliases = !options.getOption(S.ResolveContextAliases).isFalse();
      }
      if (arg1.isString() && resolveAliases) {
        // a pattern may name a context by its $ContextAliases alias
        arg1 = F.$str(engine.getContextPath().expandAlias(arg1.toString()));
      }
      return sortedNames(Documentation.getContextNamesByPattern(arg1, ignoreCase, ast, engine));
    }

    /** The contexts are hash tables; give the names in a fixed order. */
    private static IAST sortedNames(IAST names) {
      if (names.isList() && names.argSize() > 1) {
        IASTMutable sorted = names.copy();
        EvalAttributes.sort(sorted);
        return sorted;
      }
      return names;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.IgnoreCase, S.False),
          F.Rule(S.ResolveContextAliases, S.True), F.Rule(S.SpellingCorrection, S.False)));
    }
  }

  private static class Print extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final PrintStream stream = engine.getOutPrintStream();
      final StringBuilder buf = new StringBuilder();
      OutputFormFactory out = OutputFormFactory.get(engine.isRelaxedSyntax());
      boolean[] convert = new boolean[] {true};
      ast.forEach(x -> {
        IExpr temp = engine.evaluate(x);
        printExpression(temp, out, buf, convert, engine);
      });
      if (!convert[0]) {
        printLine(stream, "ERROR-IN-OUTPUTFORM", engine);
        return S.Null;
      }
      printLine(stream, buf.toString(), engine);
      return S.Null;
    }

    /**
     * Write one line of output where <code>$Output</code> says it goes.
     *
     * <p>
     * <code>$Output</code> is the list of streams a print goes to. Where it names none - which is
     * how a session starts - the engine's own print stream is used, so a console, a servlet and a
     * kernel driven over a link each keep the output they had. Where it names some, a package has
     * said where its output belongs: the WLJS notebook puts a stream there whose writes send what
     * the kernel prints to the cell it is printing from.
     */
    protected static void printLine(PrintStream stream, String line, EvalEngine engine) {
      IExpr output = S.$Output.assignedValue();
      if (output != null) {
        output = engine.evaluate(output);
        if (output.isList() && !output.isEmpty()) {
          IAST streams = (IAST) output;
          boolean written = false;
          for (int i = 1; i < streams.size(); i++) {
            IExpr each = streams.get(i);
            if (each instanceof OutputStreamExpr) {
              write((OutputStreamExpr) each, line);
              written = true;
            }
          }
          if (written) {
            return;
          }
        }
      }
      stream.println(line);
    }

    /** The line and a newline, flushed - a print is a whole line, and the stream is told so. */
    private static void write(OutputStreamExpr stream, String line) {
      try {
        OutputStream out = stream.toData();
        out.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
      } catch (IOException ioe) {
        Errors.printMessage(S.Print, ioe);
      }
    }

    protected static void printExpression(IExpr x, OutputFormFactory out, final StringBuilder buf,
        boolean[] convert, EvalEngine engine) {
      if (x instanceof IStringX) {
        buf.append(x.toString());
      } else {
        if (x.isASTSizeGE(S.Style, 2)) {
          printExpression(x.first(), out, buf, convert, engine);
        } else if (convert[0] && !out.convert(buf, x)) {
          convert[0] = false;
        }
      }
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private IOFunctions() {}

}
