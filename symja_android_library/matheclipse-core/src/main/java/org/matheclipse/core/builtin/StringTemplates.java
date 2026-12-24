package org.matheclipse.core.builtin;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.parser.client.SyntaxError;

/**
 * The templates of <code>StringTemplate</code>, <code>XMLTemplate</code>,
 * <code>TemplateObject</code> and <code>TemplateApply</code>.
 *
 * <p>
 * A template text is read into the list of its parts: strings, <code>TemplateSlot(key)</code> for a
 * slot between two backquotes and <code>TemplateExpression(expr)</code> for an expression between
 * <code>&lt;*</code> and <code>*&gt;</code>. The list is the body of a <code>TemplateObject</code>.
 * To apply a template, the slots of the body are filled, the body is evaluated and the
 * <code>CombinerFunction</code> is applied to it.
 */
final class StringTemplates {

  private StringTemplates() {}

  /** The options of a template, in the order in which the missing ones are appended. */
  private static final ISymbol[] OPTIONS =
      {S.CombinerFunction, S.InsertionFunction, S.MetaInformation};

  static boolean isTemplateOption(IExpr expr) {
    if (expr.isRuleAST()) {
      for (ISymbol option : OPTIONS) {
        if (expr.first().equals(option)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The <code>TemplateObject</code> of the template <code>head(text, arguments, options)</code>.
   *
   * @param text the text of the template
   * @param ast the call; its arguments from the second one on are taken over
   * @param insertion the default of the option <code>InsertionFunction</code>
   * @return <code>$Failed</code> if an expression in the text can't be read
   */
  static IExpr templateObject(String text, IAST ast, IExpr insertion, EvalEngine engine) {
    IAST parts = parts(text, ast.topHead(), engine);
    if (parts.isNIL()) {
      return S.$Failed;
    }
    IASTAppendable template = F.ast(S.TemplateObject, ast.argSize() + OPTIONS.length);
    template.append(parts);
    template.appendAll(ast, 2, ast.size());
    final IExpr[] defaults = {S.StringJoin, insertion, F.assoc()};
    for (int i = 0; i < OPTIONS.length; i++) {
      final ISymbol option = OPTIONS[i];
      if (!ast.exists(x -> x.isRuleAST() && x.first().equals(option))) {
        template.append(F.Rule(option, defaults[i]));
      }
    }
    return template;
  }

  /**
   * The parts of the template <code>text</code>. Two parts which aren't strings have an empty string
   * between them.
   *
   * @return {@link F#NIL} if an expression in the text can't be read
   */
  private static @AllowNIL IAST parts(String text, ISymbol head, EvalEngine engine) {
    IASTAppendable parts = F.ListAlloc();
    int slots = 0;
    int position = 0;
    int from = 0;
    while (from < text.length()) {
      final IExpr part;
      final int end;
      if (text.charAt(from) == '`') {
        int close = text.indexOf('`', from + 1);
        if (close < 0) {
          break;
        }
        slots++;
        part = F.TemplateSlot(slotKey(text.substring(from + 1, close), slots));
        end = close + 1;
      } else if (text.startsWith("<*", from)) {
        int close = text.indexOf("*>", from + 2);
        if (close < 0) {
          from++;
          continue;
        }
        IExpr expression = expression(text.substring(from + 2, close), engine);
        if (expression.isNIL()) {
          // The template expression `1` cannot be read.
          Errors.printMessage(head, "tmplexpr",
              F.list(F.stringx(text.substring(from, close + 2))), engine);
          return F.NIL;
        }
        part = F.unaryAST1(S.TemplateExpression, expression);
        end = close + 2;
      } else {
        from++;
        continue;
      }
      if (from > position || !parts.isEmpty()) {
        parts.append(F.stringx(text.substring(position, from)));
      }
      parts.append(part);
      position = end;
      from = end;
    }
    if (position < text.length() || parts.isEmpty()) {
      parts.append(F.stringx(text.substring(position)));
    }
    return parts;
  }

  /** A name, a position, or the number of the slot in the text for an empty name. */
  private static IExpr slotKey(String name, int number) {
    if (name.isBlank()) {
      return F.ZZ(number);
    }
    return name.matches("\\d{1,9}") ? F.ZZ(Integer.parseInt(name)) : F.stringx(name);
  }

  /** The unevaluated expression, with template slots in place of <code>#</code> and <code>#name</code>. */
  private static @AllowNIL IExpr expression(String source, EvalEngine engine) {
    if (source.isBlank()) {
      return F.NIL;
    }
    // the parser raises the precision of the engine to the one of its input
    final long precision = engine.getNumericPrecision();
    try {
      ExprParser parser = new ExprParser(engine);
      parser.setRunContextStatements(false);
      return withTemplateSlots(parser.parse(source));
    } catch (SyntaxError syntaxError) {
      return F.NIL;
    } finally {
      engine.setNumericPrecision(precision);
    }
  }

  private static @AllowNIL IExpr withTemplateSlots(IExpr expr) {
    if (expr.isAST(S.Slot, 2)) {
      return F.TemplateSlot(expr.first());
    }
    if (!expr.isAST() || expr.isFunction()) {
      // the slots of a pure function are its own
      return expr;
    }
    return F.subst(expr, x -> x != expr && (x.isAST(S.Slot, 2) || x.isFunction())
        ? withTemplateSlots(x)
        : F.NIL);
  }

  /** The values which fill the slots of a template and the function which is applied to them. */
  private static final class Filling {
    /** The arguments by position. */
    private final IAST arguments;
    /** The only argument is an association, whose keys may be the positions. */
    private final boolean keyed;
    /** The associations in which a name is looked up, in this order. */
    private final List<IAssociation> associations = new ArrayList<IAssociation>();
    /** Applied to each inserted value, or {@link F#NIL}. */
    private final IExpr insertion;
    private final EvalEngine engine;

    Filling(IAST defaults, IAST arguments, IExpr insertion, EvalEngine engine) {
      this.keyed = defaults.isNIL() && arguments.isAssociation();
      final IAST values = arguments.isAssociation() ? F.list(arguments) : arguments;
      this.arguments = defaults.isPresent() ? defaults : values;
      addAssociations(defaults);
      addAssociations(values);
      this.insertion = insertionFunction(insertion);
      this.engine = engine;
    }

    /** The names of the text formats stand for <code>ToString</code>. */
    private static @AllowNIL IExpr insertionFunction(IExpr insertion) {
      return insertion.isString() ? S.ToString : insertion;
    }

    private Filling(Filling filling, IExpr insertion) {
      this.arguments = filling.arguments;
      this.keyed = filling.keyed;
      this.associations.addAll(filling.associations);
      this.insertion = insertion;
      this.engine = filling.engine;
    }

    private void addAssociations(IAST list) {
      if (list.isPresent()) {
        list.forEach(x -> {
          if (x.isAssociation()) {
            associations.add((IAssociation) x);
          }
        });
      }
    }

    private @AllowNIL IExpr value(IExpr key) {
      int position = key.toIntDefault();
      if (key.isZero()) {
        return arguments.head();
      }
      if (position > 0 && !(keyed && associations.get(0).isKey(key))) {
        return position < arguments.size() ? arguments.get(position) : F.NIL;
      }
      for (IAssociation association : associations) {
        if (association.isKey(key)) {
          return association.getValue(key);
        }
      }
      return F.NIL;
    }

    private IExpr slot(IAST slot) {
      IExpr value = value(slot.arg1());
      IExpr function = insertion;
      if (slot.argSize() > 1) {
        final OptionArgs options = new OptionArgs(S.TemplateSlot, slot, 2, engine, true);
        if (value.isNIL()) {
          value = options.getOption(S.DefaultValue);
        }
        IExpr slotInsertion = options.getOption(S.InsertionFunction);
        if (slotInsertion.isPresent()) {
          function = insertionFunction(slotInsertion);
        }
      }
      if (value.isNIL() && function == S.ToString) {
        // an XML template leaves out what has no value
        return F.CEmptyString;
      }
      return insert(value.orElseGet(() -> F.Missing(F.stringx("SlotAbsent"), slot.arg1())),
          function);
    }

    private static IExpr insert(IExpr value, IExpr function) {
      return function.isPresent() ? F.unaryAST1(function, value) : value;
    }

    IExpr fill(IExpr expr) {
      return F.subst(expr, this::replacement);
    }

    /** The parts of a template which are tested or evaluated get the plain values. */
    private @AllowNIL IExpr fillPlain(IExpr expr) {
      return insertion.isNIL() ? fill(expr) : new Filling(this, F.NIL).fill(expr);
    }

    private @AllowNIL IExpr replacement(IExpr expr) {
      if (expr.isASTSizeGE(S.TemplateIf, 3)) {
        IAST templateIf = (IAST) expr;
        if (engine.evalTrue(fillPlain(templateIf.arg1()))) {
          return fill(templateIf.arg2());
        }
        return templateIf.argSize() > 2 ? fill(templateIf.arg3()) : F.CEmptySequence;
      }
      if (expr.isASTSizeGE(S.TemplateSlot, 2)) {
        return slot((IAST) expr);
      }
      if (expr.isAST(S.TemplateExpression, 2)) {
        return insert(engine.evaluate(fillPlain(expr.first())), insertion);
      }
      if (expr.isAST(S.TemplateSequence, 3) || expr.isAST(S.TemplateSequence, 4)) {
        // the template applied to each element, with the separator between them
        IExpr elements = engine.evaluate(fillPlain(expr.second()));
        if (!elements.isList()) {
          return F.NIL;
        }
        IASTAppendable sequence = F.ast(S.Sequence, 2 * elements.argSize());
        for (int i = 1; i < elements.size(); i++) {
          if (i > 1 && expr.argSize() == 3) {
            sequence.append(((IAST) expr).arg3());
          }
          IExpr element = ((IAST) elements).get(i);
          sequence.append(new Filling(F.NIL, valuesOf(element), insertion, engine)
              .fill(templateBody(expr.first())));
        }
        return sequence;
      }
      return F.NIL;
    }
  }

  /** The values given by an association are looked up by key, those of a list by position. */
  static IAST valuesOf(IExpr arguments) {
    return arguments.isAssociation() ? (IAST) arguments : arguments.makeList();
  }

  private static IExpr templateBody(IExpr template) {
    return template.isAST(S.TemplateObject) && template.argSize() >= 1 ? template.first()
        : template;
  }

  /**
   * Apply a template.
   *
   * @param template a <code>TemplateObject</code> or an expression with template slots
   * @param arguments a list of the values for the slots by position; the names are looked up in the
   *        associations among them. Or one association, in which the positions are looked up too
   * @param options the rules of the call; the options of the template itself take precedence
   */
  static @AllowNIL IExpr apply(IExpr template, IAST arguments, IAST options, EvalEngine engine) {
    IExpr body = template;
    IAST defaults = F.NIL;
    IExpr combiner = F.NIL;
    IExpr insertion = F.NIL;
    if (template.isAST(S.TemplateObject) && template.argSize() >= 1) {
      IAST object = (IAST) template;
      body = object.arg1();
      int first = 2;
      if (object.argSize() >= 2 && !isTemplateOption(object.arg2())) {
        IExpr values = engine.evaluate(object.arg2());
        defaults = values.isList() ? (IAST) values : F.list(values);
        first = 3;
      }
      for (int i = first; i < object.size(); i++) {
        if (!object.get(i).isRuleAST()) {
          return S.$Failed;
        }
      }
      combiner = option(object, first, S.CombinerFunction)
          .orElseGet(() -> option(options, 1, S.CombinerFunction));
      insertion = option(object, first, S.InsertionFunction);
    }
    if (insertion.isNIL()) {
      insertion = option(options, 1, S.InsertionFunction);
    }
    IExpr filled =
        engine.evaluate(new Filling(defaults, arguments, insertion, engine).fill(body));
    return combiner.isPresent() ? engine.evaluate(F.unaryAST1(combiner, filled)) : filled;
  }

  private static @AllowNIL IExpr option(IAST rules, int from, ISymbol name) {
    for (int i = from; i < rules.size(); i++) {
      IExpr rule = rules.get(i);
      if (rule.isRuleAST() && rule.first().equals(name) && !rule.second().isAutomatic()
          && rule.second() != S.Inherited) {
        return rule.second();
      }
    }
    return F.NIL;
  }
}
