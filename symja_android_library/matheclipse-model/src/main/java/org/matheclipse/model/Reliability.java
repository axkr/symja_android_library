package org.matheclipse.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.model.SystemModel.Declaration;

/**
 * The distribution of the lifetime of a model. The model stores it in a vendor annotation as the
 * text of an expression: a distribution, or a condition such as <code>"a" && "b"</code> which tells
 * the components that have to work.
 *
 * <p>
 * The text may come from a file, therefore it isn't evaluated before it is known that it contains
 * nothing but distributions, numbers and conditions.
 */
final class Reliability {

  /** The key of the distribution of the model itself; no component has this name. */
  static final String MODEL = "";

  private static final int MAX_LENGTH = 10_000;

  private static final int MAX_DEPTH = 50;

  private static final Pattern TEXT = Pattern.compile("[\\w\\s\\[\\]{},.+\\-*/^&|!\"()]*");

  private static final Pattern NAME = Pattern.compile("\\w+");

  private static final Set<String> HEADS = Set.of("And", "Or", "Not", "List", "Distributed", "Plus",
      "Times", "Power", "Rational", "BooleanCountingFunction");

  private static final Set<String> CONSTANTS =
      Set.of("E", "Pi", "Infinity", "DirectedInfinity", "True", "False");

  private final SystemModelRegistry registry;
  private final EvalEngine engine;

  Reliability(SystemModelRegistry registry, EvalEngine engine) {
    this.registry = registry;
    this.engine = engine;
  }

  // ------------------------------------------------------------------------------- the text

  /**
   * The text which stores a distribution or a condition.
   *
   * @param isComponent whether it is the lifetime of a component, which can't be a condition
   */
  static String text(IExpr value, boolean isComponent, EvalEngine engine) {
    check(value, value);
    if (isComponent && !isDistribution(value)) {
      throw new ArgumentTypeException("not a distribution of the lifetime: " + value);
    }
    StringBuilder text = new StringBuilder();
    write(value, text);
    parse(text.toString(), engine);
    return text.toString();
  }

  /** Write the full form, which doesn't depend on the syntax of the session. */
  private static void write(IExpr value, StringBuilder text) {
    if (value instanceof IAST ast) {
      text.append(ast.head()).append('[');
      for (int i = 1; i < ast.size(); i++) {
        text.append(i == 1 ? "" : ", ");
        write(ast.get(i), text);
      }
      text.append(']');
    } else if (value.isString()) {
      text.append('"').append(value).append('"');
    } else if (value instanceof ISymbol symbol) {
      text.append(symbol.toString());
    } else if (value instanceof IRational rational) {
      text.append(rational.isInteger() ? rational.numerator().toString()
          : "Rational[" + rational.numerator() + ", " + rational.denominator() + "]");
    } else {
      String digits = new BigDecimal(value.evalf()).round(MathContext.DECIMAL64).toPlainString();
      text.append(digits).append(digits.indexOf('.') < 0 ? "." : "");
    }
  }

  /** The expression of a text, which isn't evaluated. */
  private static IExpr parse(String text, EvalEngine engine) {
    if (text.length() > MAX_LENGTH || !TEXT.matcher(text).matches()) {
      throw new ArgumentTypeException("not a distribution of the lifetime: " + text);
    }
    IExpr value;
    try {
      value = new ExprParser(engine, false).parse(text);
    } catch (RuntimeException e) {
      throw new ArgumentTypeException("not a distribution of the lifetime: " + text);
    }
    check(value, value);
    return value;
  }

  private static boolean isDistribution(IExpr value) {
    return value.isAST() && value.head().toString().endsWith("Distribution");
  }

  private static void check(IExpr part, IExpr whole) {
    boolean isAllowed =
        part.isReal() || part.isString() && NAME.matcher(part.toString()).matches();
    if (part instanceof IAST ast) {
      isAllowed = ast.head() instanceof ISymbol head && head.isBuiltInSymbol()
          && (HEADS.contains(head.toString())
              || head.toString().endsWith("Distribution") || part.isInfinity());
      ast.forEach(x -> check(x, whole));
    } else if (part instanceof ISymbol symbol) {
      isAllowed = !symbol.isBuiltInSymbol() || CONSTANTS.contains(symbol.toString());
    }
    if (!isAllowed) {
      throw new ArgumentTypeException("not a distribution of the lifetime: " + whole);
    }
  }

  // --------------------------------------------------------------------------- the lifetime

  /** The distribution of the lifetime, {@link F#NIL} if the model has none. */
  @AllowNIL
  IExpr distribution(SystemModel model) {
    return distribution(model, 0);
  }

  @AllowNIL
  private IExpr distribution(SystemModel model, int depth) {
    if (depth > MAX_DEPTH) {
      throw new ArgumentTypeException("the model " + model.name() + " contains itself");
    }
    String text = model.reliability().get(MODEL);
    if (text == null) {
      return F.NIL;
    }
    IExpr value = parse(text, engine);
    if (isDistribution(value)) {
      return engine.evaluate(value);
    }
    // the condition stands for the components which work
    Map<String, IExpr> lifetimes = components(model, depth);
    Map<String, IExpr> used = new LinkedHashMap<>();
    IExpr[] missing = {F.NIL};
    IExpr condition = F.subst(value, x -> {
      if (!x.isString() && !(x.isSymbol() && !((ISymbol) x).isBuiltInSymbol())) {
        return F.NIL;
      }
      String name = Simulation.nameOf(x, lifetimes.keySet(), engine);
      if (name == null) {
        missing[0] = x;
        return F.NIL;
      }
      return used.computeIfAbsent(name, registry::symbolFor);
    });
    if (missing[0].isPresent()) {
      throw new ArgumentTypeException("the component " + missing[0] + " of " + model.name()
          + " has no distribution of the lifetime");
    }
    if (used.isEmpty()) {
      throw new ArgumentTypeException("not a distribution of the lifetime: " + value);
    }
    IASTAppendable distributions = F.ListAlloc();
    used.forEach((name, symbol) -> distributions.append(F.List(symbol, lifetimes.get(name))));
    return engine.evaluate(F.binaryAST2(S.ReliabilityDistribution, condition, distributions));
  }

  /** The distributions of the components which have one. */
  Map<String, IExpr> components(SystemModel model) {
    return components(model, 0);
  }

  private Map<String, IExpr> components(SystemModel model, int depth) {
    Map<String, IExpr> result = new LinkedHashMap<>();
    for (Declaration component : model.components()) {
      String own = model.reliability().get(component.name());
      IExpr lifetime = F.NIL;
      if (own != null) {
        IExpr value = parse(own, engine);
        if (!isDistribution(value)) {
          throw new ArgumentTypeException("the lifetime of the component " + component.name()
              + " of " + model.name() + " isn't a distribution: " + value);
        }
        lifetime = engine.evaluate(value);
      } else {
        SystemModel type = registry.find(component.type(), model);
        if (type != null) {
          lifetime = distribution(type, depth + 1);
        }
      }
      if (lifetime.isPresent()) {
        result.put(component.name(), lifetime);
      }
    }
    return result;
  }
}
