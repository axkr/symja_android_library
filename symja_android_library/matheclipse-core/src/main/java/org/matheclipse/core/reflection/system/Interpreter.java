package org.matheclipse.core.reflection.system;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Pattern;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <code>Interpreter(type)(string)</code> - read a string as a value of a type; a string which is
 * not one gives a <code>Failure("InterpretationFailure", &lt;|...|&gt;)</code>. A list of strings
 * gives a list of values.
 *
 * <p>
 * The types are <code>"Integer"</code>, <code>"Number"</code> (an integer or a decimal number),
 * <code>"Real"</code>, <code>"Boolean"</code>, <code>"String"</code>, <code>"Date"</code> and
 * <code>"Expression"</code>. Alternatives of types <code>type1 | type2</code> try them in turn. A
 * list of strings <code>{choice1, choice2, ...}</code> accepts exactly one of these strings, with
 * the same case and without surrounding blanks.
 */
public class Interpreter extends AbstractFunctionEvaluator {

  private static final Pattern INTEGER = Pattern.compile("[+-]?\\d+");

  private static final Pattern REAL =
      Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");

  public Interpreter() {}

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (!ast.head().isAST(S.Interpreter, 2) || !ast.isAST1()) {
      return F.NIL;
    }
    IExpr type = ast.head().first();
    if (!isType(type) && !isChoices(type)) {
      return F.NIL;
    }
    IExpr input = ast.arg1();
    if (input.isList()) {
      IASTAppendable values = F.ListAlloc(input.argSize());
      for (IExpr each : (IAST) input) {
        values.append(interpret(type, each, engine));
      }
      return values;
    }
    return interpret(type, input, engine);
  }

  private static boolean isType(IExpr type) {
    if (type.isAST(S.Alternatives) && type.argSize() > 0) {
      return ((IAST) type).forAll(Interpreter::isType);
    }
    if (!type.isString()) {
      return false;
    }
    switch (type.toString()) {
      case "Integer":
      case "Number":
      case "Real":
      case "Boolean":
      case "String":
      case "Date":
      case "Expression":
        return true;
      default:
        return false;
    }
  }

  private static boolean isChoices(IExpr type) {
    return type.isList() && type.argSize() > 0 && ((IAST) type).forAll(x -> x.isString());
  }

  private static IExpr interpret(IExpr type, IExpr input, EvalEngine engine) {
    if (type.isList()) {
      return choice((IAST) type, input);
    }
    if (type.isAST(S.Alternatives)) {
      // the first type which reads the input
      for (IExpr each : (IAST) type) {
        IExpr value = value(each.toString(), input, engine);
        if (value.isPresent()) {
          return value;
        }
      }
      return failure(type.first().toString(), input);
    }
    IExpr value = value(type.toString(), input, engine);
    return value.isPresent() ? value : failure(type.toString(), input);
  }

  /** The choice a string names, case sensitive, or a <code>"RestrictionFailure"</code>. */
  private static IExpr choice(IAST choices, IExpr input) {
    if (input.isString()) {
      String text = input.toString();
      for (IExpr choice : choices) {
        if (choice.toString().equals(text)) {
          return choice;
        }
      }
    }
    StringBuilder names = new StringBuilder();
    for (int i = 1; i <= choices.argSize(); i++) {
      if (i > 1) {
        names.append(i == choices.argSize() ? " or " : ", ");
      }
      names.append(choices.get(i).toString());
    }
    IASTAppendable parameters = F.ListAlloc(3);
    parameters.append(F.Rule(F.stringx("Choices"), F.stringx(names.toString())));
    parameters.append(F.Rule(F.stringx("Value"), input));
    parameters.append(F.Rule(F.stringx("Input"), input));
    IASTAppendable rules = F.ListAlloc(6);
    rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
        F.binaryAST2(S.MessageName, S.Interpreter, F.stringx("choice"))));
    rules.append(F.Rule(F.stringx("MessageParameters"), F.assoc(parameters)));
    rules.append(F.Rule(F.stringx("Choices"), choices));
    rules.append(F.Rule(F.stringx("Value"), input));
    rules.append(F.Rule(F.stringx("Input"), input));
    rules.append(F.Rule(F.stringx("Type"), F.stringx("Choices")));
    return F.binaryAST2(S.Failure, F.stringx("RestrictionFailure"), F.assoc(rules));
  }

  /** The value of <code>input</code> as a <code>type</code>, or {@link F#NIL}. */
  private static @AllowNIL IExpr value(String type, IExpr input, EvalEngine engine) {
    if (!input.isString()) {
      // an input which already is a value of the type is kept
      switch (type) {
        case "Integer":
          return input.isInteger() ? input : F.NIL;
        case "Number":
          return input.isNumber() && input.isReal() ? input : F.NIL;
        case "Real":
          return input.isReal() ? engine.evalN(input) : F.NIL;
        case "Boolean":
          return input.isTrue() || input.isFalse() ? input : F.NIL;
        case "Date":
          return input instanceof DateObjectExpr ? input : F.NIL;
        default:
          return F.NIL;
      }
    }
    String text = input.toString().trim();
    switch (type) {
      case "Integer":
        return INTEGER.matcher(text).matches() ? F.ZZ(new BigInteger(stripPlus(text))) : F.NIL;
      case "Number":
        if (INTEGER.matcher(text).matches()) {
          return F.ZZ(new BigInteger(stripPlus(text)));
        }
        return REAL.matcher(text).matches() ? F.num(Double.parseDouble(text)) : F.NIL;
      case "Real":
        return REAL.matcher(text).matches() ? F.num(Double.parseDouble(text)) : F.NIL;
      case "Boolean":
        switch (text.toLowerCase(Locale.ROOT)) {
          case "true":
          case "yes":
            return S.True;
          case "false":
          case "no":
            return S.False;
          default:
            return F.NIL;
        }
      case "String":
        return input;
      case "Date": {
        if (text.isEmpty()) {
          return F.NIL;
        }
        IExpr date = quiet(engine, F.unaryAST1(S.DateObject, F.stringx(text)));
        return date instanceof DateObjectExpr ? date : F.NIL;
      }
      case "Expression": {
        if (text.isEmpty()) {
          return F.NIL;
        }
        IExpr expr = quiet(engine, F.unaryAST1(S.ToExpression, F.stringx(text)));
        return expr == S.$Failed ? F.NIL : expr;
      }
      default:
        return F.NIL;
    }
  }

  /** Evaluate without printing the messages of an input which is not a value of the type. */
  private static IExpr quiet(EvalEngine engine, IExpr expr) {
    boolean quiet = engine.isQuietMode();
    engine.setQuietMode(true);
    try {
      return engine.evaluate(expr);
    } finally {
      engine.setQuietMode(quiet);
    }
  }

  private static String stripPlus(String text) {
    return text.startsWith("+") ? text.substring(1) : text;
  }

  /**
   * <code>Failure(tag, &lt;|"MessageTemplate" :&gt; Interpreter::name, "MessageParameters" -&gt;
   * &lt;|"Input" -&gt; input|&gt;, "Input" -&gt; input, "Type" -&gt; type|&gt;)</code>. A string which
   * is not an expression at all is a <code>"RestrictionFailure"</code>, any other input which is not
   * a value of the type an <code>"InterpretationFailure"</code>.
   */
  private static IExpr failure(String type, IExpr input) {
    String name;
    String tag = "InterpretationFailure";
    switch (type) {
      case "Integer":
        name = "numberwhole";
        break;
      case "Number":
      case "Real":
        name = "number";
        break;
      case "Boolean":
        name = "boolean";
        break;
      case "Date":
        return dateFailure(input);
      case "String":
        name = "invalid";
        break;
      default:
        name = "syntax";
        tag = "RestrictionFailure";
        break;
    }
    IASTAppendable rules = F.ListAlloc(4);
    rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
        F.binaryAST2(S.MessageName, S.Interpreter, F.stringx(name))));
    rules.append(F.Rule(F.stringx("MessageParameters"),
        F.assoc(F.List(F.Rule(F.stringx("Input"), input)))));
    rules.append(F.Rule(F.stringx("Input"), input));
    rules.append(F.Rule(F.stringx("Type"), F.stringx(type)));
    return F.binaryAST2(S.Failure, F.stringx(tag), F.assoc(rules));
  }

  /**
   * <code>Failure("InterpretationFailure", &lt;|"MessageTemplate" :&gt; Interpreter::semantictype,
   * "MessageParameters" -&gt; &lt;|"Type" -&gt; "date", "Input" -&gt; input|&gt;, "Type" -&gt; "Date",
   * "Input" -&gt; input|&gt;)</code>
   */
  private static IExpr dateFailure(IExpr input) {
    IASTAppendable parameters = F.ListAlloc(2);
    parameters.append(F.Rule(F.stringx("Type"), F.stringx("date")));
    parameters.append(F.Rule(F.stringx("Input"), input));
    IASTAppendable rules = F.ListAlloc(4);
    rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
        F.binaryAST2(S.MessageName, S.Interpreter, F.stringx("semantictype"))));
    rules.append(F.Rule(F.stringx("MessageParameters"), F.assoc(parameters)));
    rules.append(F.Rule(F.stringx("Type"), F.stringx("Date")));
    rules.append(F.Rule(F.stringx("Input"), input));
    return F.binaryAST2(S.Failure, F.stringx("InterpretationFailure"), F.assoc(rules));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ast.head().isAST() ? null : ARGS_1_1;
  }
}
