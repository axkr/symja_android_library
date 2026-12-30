package org.matheclipse.core.builtin;

import java.util.ArrayDeque;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.exception.ConfirmationException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFastFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Structured error handling: <code>Enclose</code> and the <code>Confirm</code> functions, and the
 * property access of the <code>Failure(tag, assoc)</code> and <code>Success(tag, assoc)</code>
 * objects.
 *
 * <p>
 * A <code>Confirm...</code> function which isn't satisfied throws a
 * {@link ConfirmationException} carrying a <code>Failure("ConfirmationFailed", &lt;|...|&gt;)</code>
 * object. The nearest enclosing <code>Enclose</code> with the same tag returns it, or applies its
 * handler to it. A failed <code>Confirm...</code> without an enclosing <code>Enclose</code> with
 * its tag prints <code>::confirmnotag</code> and returns a <code>Failure("confirmnotag", ...)</code>
 * object; a satisfied one returns its value.
 */
public final class ConfirmFunctions {

  private static final IExpr CONFIRMATION_FAILED = F.stringx("ConfirmationFailed");

  /**
   * The tags of the <code>Enclose</code> calls which are evaluating on this thread, innermost
   * first. An untagged <code>Enclose</code> is {@link S#None}.
   */
  private static final ThreadLocal<ArrayDeque<IExpr>> ENCLOSE_TAGS =
      ThreadLocal.withInitial(ArrayDeque::new);

  private static class Initializer {

    private static void init() {
      S.Enclose.setEvaluator(new Enclose());
      S.Confirm.setEvaluator(new Confirm(S.Confirm, "Confirm"));
      S.ConfirmBy.setEvaluator(new Confirm(S.ConfirmBy, "ConfirmBy"));
      S.ConfirmMatch.setEvaluator(new Confirm(S.ConfirmMatch, "ConfirmMatch"));
      S.ConfirmAssert.setEvaluator(new Confirm(S.ConfirmAssert, "ConfirmAssert"));
      S.ConfirmQuiet.setEvaluator(new Confirm(S.ConfirmQuiet, "ConfirmQuiet"));
      S.Failure.setEvaluator(new FailureObject(S.Failure));
      S.Success.setEvaluator(new FailureObject(S.Success));
      S.Exception.setEvaluator(new ExceptionObject());
      S.ExceptionQ.setEvaluator(new ExceptionQ());
      S.ExceptionTypes.setEvaluator(new ExceptionTypes());
      S.ExceptionTypeRegisteredQ.setEvaluator(new ExceptionTypeRegisteredQ());
    }
  }

  private static final IExpr EXCEPTION_VALIDATED = F.stringx("ExceptionValidated");

  private static final IExpr EXCEPTION_API_VERSION = F.stringx("ExceptionAPIVersion");

  private static final IExpr EXCEPTION_FAILURE_TAG = F.stringx("ExceptionFailureTag");

  /**
   * Keys the system sets, which given exception data must not contain; besides these
   * <code>"ExceptionValidated"</code> is dropped without a message.
   */
  private static final IExpr[] RESERVED_KEYS = {EXCEPTION_API_VERSION,
      F.stringx("ExceptionTag"), F.stringx("ExceptionTagList")};

  /**
   * The properties every exception has; <code>exc("Properties")</code> adds the keys of
   * <code>exc("ExceptionData")</code>.
   */
  private static final String[] EXCEPTION_PROPERTIES = {"Message", "ExceptionTag",
      "ExceptionTagList", "ExceptionData", "ExceptionAPIVersion", "ExceptionFailure"};

  /**
   * <code>Exception(tag)</code>, <code>Exception({tag1, tag2, ...})</code>,
   * <code>Exception(tags, payload)</code>, <code>Exception(tags, assoc)</code>: an exception
   * object. The tags are strings or symbols; the object is <code>Exception({tags...},
   * &lt;|"ExceptionPayload" -&gt; payload, "ExceptionValidated" -&gt; True, "ExceptionAPIVersion"
   * -&gt; "1"|&gt;)</code>. An association as second argument is the data of the exception, which
   * gets the two keys <code>"ExceptionValidated"</code> and <code>"ExceptionAPIVersion"</code>. An
   * exception object as only argument is that object.
   *
   * <p>
   * <code>exc("key")</code> is a value of its association, <code>exc("Tag")</code> and
   * <code>exc("ExceptionTagList")</code> the list of tags, <code>exc("ExceptionTag")</code> the
   * first tag, <code>exc("Message")</code> the text of its message,
   * <code>exc("ExceptionData")</code>, <code>exc("ExceptionFailure")</code> its data as an
   * association and as a <code>Failure</code>, and <code>exc({"key1", ...})</code> the list of
   * values. A single argument which is not a tag, or an empty list of tags, gives an
   * <code>"ErrorHandlingException"</code> and the message <code>Exception::untagged</code>; with a
   * second argument the call stays unevaluated. The key <code>"ExceptionAPIVersion"</code> in the
   * given data is dropped, as are <code>"ExceptionTag"</code> and <code>"ExceptionTagList"</code>,
   * with the message <code>Exception::rsrvd</code>.
   */
  private static final class ExceptionObject extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr head = ast.head();
      if (head.isAST(S.Exception)) {
        if (isException(head) && ast.isAST1()) {
          IExpr spec = ast.arg1();
          if (spec.isList() && ((IAST) spec).forAll(x -> x.isString())) {
            return F.mapList((IAST) spec, key -> exceptionProperty((IAST) head, key));
          }
          if (spec.isString()) {
            return exceptionProperty((IAST) head, spec);
          }
        }
        return F.NIL;
      }
      if (ast.argSize() < 1 || ast.argSize() > 2 || isException(ast) || containsPattern(ast)) {
        // a pattern like Exception(t_, a_) stays as it is
        return F.NIL;
      }
      IExpr spec = ast.arg1();
      if (isException(spec)) {
        // an exception object is itself; with another argument the call stays unevaluated
        return ast.isAST1() ? spec : F.NIL;
      }
      IAST tags = spec.isList() ? (IAST) spec : F.list(spec);
      if (tags.isEmpty() || !tags.forAll(t -> t.isString() || t.isSymbol())) {
        if (ast.isAST2()) {
          return F.NIL;
        }
        // The construction of the untagged exception from general expression `1` is not
        // supported. Please provide some exception tag.
        Errors.printMessage(S.Exception, "untagged", F.list(spec), engine);
        IASTAppendable rules = F.ListAlloc(8);
        rules.append(F.Rule(F.stringx("ErrorType"), F.stringx("UnttaggedExceptionPayload")));
        rules.append(F.Rule(F.stringx("ExceptionFailureTag"), F.stringx("ErrorHandlingError")));
        rules.append(F.Rule(F.stringx("FailingFunction"), S.Exception));
        rules.append(F.Rule(F.stringx("FailingPayload"), spec));
        rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
            F.binaryAST2(S.MessageName, S.Exception, F.stringx("untagged"))));
        rules.append(F.Rule(F.stringx("MessageParameters"), F.list(spec)));
        return exception(F.list(F.stringx("ErrorHandlingException")), rules);
      }
      IASTAppendable rules = F.ListAlloc(3);
      if (ast.isAST2()) {
        if (ast.arg2().isAssociation()) {
          // the data of the exception; the system keys are set below
          IAssociation given = (IAssociation) ast.arg2();
          IASTAppendable reserved = F.ListAlloc(RESERVED_KEYS.length);
          for (IExpr rule : given.normal(false)) {
            for (IExpr key : RESERVED_KEYS) {
              if (rule.first().equals(key)) {
                reserved.append(key);
              }
            }
          }
          if (reserved.argSize() > 0) {
            // Warning: the user-provided exception data with keys `1` will be ignored /
            // overridden by the system.
            Errors.printMessage(S.Exception, "rsrvd", F.list(reserved), engine);
          }
          IExpr[] dropped = new IExpr[RESERVED_KEYS.length + 1];
          dropped[0] = EXCEPTION_VALIDATED;
          System.arraycopy(RESERVED_KEYS, 0, dropped, 1, RESERVED_KEYS.length);
          rules.appendArgs(rulesWithout(given, dropped));
        } else {
          rules.append(F.Rule(F.stringx("ExceptionPayload"), ast.arg2()));
        }
      }
      return exception(tags, rules);
    }

    /**
   * Test if an argument of <code>ast</code> holds a pattern object such as <code>x_</code> or
   * <code>__</code>. Pattern constructs without one, such as <code>a|b</code>, are data here.
   *
   * @param ast an <code>Exception(...)</code> call
   * @return <code>true</code> if the call is a pattern
   */
  private static boolean containsPattern(IAST ast) {
    return !ast.isFree(x -> x instanceof IPatternObject, false);
  }

  private static IAST exception(IAST tags, IASTAppendable rules) {
      IAssociation data = F.assoc(rules);
      data.appendRule(F.Rule(EXCEPTION_VALIDATED, S.True));
      data.appendRule(F.Rule(EXCEPTION_API_VERSION, F.stringx("1")));
      return F.binaryAST2(S.Exception, tags, data);
    }

  /**
   * The rules of an association, in order, without those for the given keys.
   *
   * @param assoc the association
   * @param keys the keys to leave out
   * @return a new list of rules
   */
  private static IASTAppendable rulesWithout(IAssociation assoc, IExpr... keys) {
    IAST normal = assoc.normal(false);
    IASTAppendable rules = F.ListAlloc(normal.argSize());
    for (IExpr rule : normal) {
      boolean drop = false;
      for (IExpr key : keys) {
        if (rule.first().equals(key)) {
          drop = true;
          break;
        }
      }
      if (!drop) {
        rules.append(rule);
      }
    }
    return rules;
  }

    /**
     * A property of an exception object: <code>"Tag"</code>, <code>"Message"</code>,
     * <code>"Properties"</code>, one of the derived properties or a key of its association, else
     * <code>Missing("NotAvailable", key)</code>.
     */
    private static IExpr exceptionProperty(IAST exception, IExpr key) {
      IAssociation data = (IAssociation) exception.second();
      IAST tags = (IAST) exception.first();
      switch (key.toString()) {
        case "Tag":
        case "ExceptionTagList":
          return tags;
        case "ExceptionTag":
          return tags.first();
        case "ExceptionFailureTag":
          return failureTag(exception);
        case "ExceptionData":
          return exceptionData(exception);
        case "ExceptionFailure": {
          // the data without the failure tag, which becomes the tag of the Failure
          IASTAppendable rules =
              rulesWithout(data, EXCEPTION_VALIDATED, EXCEPTION_FAILURE_TAG);
          rules.append(F.Rule(F.stringx("ExceptionTagList"), tags));
          return F.binaryAST2(S.Failure, failureTag(exception), F.assoc(rules));
        }
        case "Message":
          if (data.getRule(F.stringx("MessageTemplate")).isPresent()) {
            return F.stringx(message(data));
          }
          return F.stringx("An unknown exception occurred.");
        case "Properties": {
          IASTAppendable list = F.ListAlloc(EXCEPTION_PROPERTIES.length + data.argSize() + 3);
          for (String name : EXCEPTION_PROPERTIES) {
            list.append(F.stringx(name));
          }
          for (IExpr rule : exceptionData(exception).normal(false)) {
            IExpr name = rule.first();
            if (list.indexOf(name) < 0) {
              list.append(name);
            }
          }
          return list;
        }
        default:
          return data.getValue(key, () -> F.Missing(S.NotAvailable, key));
      }
    }

    /**
     * The tag of the failure an exception describes: its <code>"ExceptionFailureTag"</code> key, or
     * else its first tag.
     */
    private static IExpr failureTag(IAST exception) {
      IAssociation data = (IAssociation) exception.second();
      IAST rule = data.getRule(EXCEPTION_FAILURE_TAG);
      return rule.isPresent() ? rule.second() : ((IAST) exception.first()).first();
    }

    /**
     * The data of an exception without <code>"ExceptionValidated"</code>, with the keys
     * <code>"ExceptionTag"</code>, <code>"ExceptionTagList"</code> and
     * <code>"ExceptionFailureTag"</code>.
     */
    private static IAssociation exceptionData(IAST exception) {
      IAssociation data = (IAssociation) exception.second();
      IAST tags = (IAST) exception.first();
      IAssociation result = F.assoc(rulesWithout(data, EXCEPTION_VALIDATED));
      result.appendRule(F.Rule(F.stringx("ExceptionTag"), tags.first()));
      result.appendRule(F.Rule(F.stringx("ExceptionTagList"), tags));
      result.appendRule(F.Rule(EXCEPTION_FAILURE_TAG, failureTag(exception)));
      return result;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * Whether the expression is a constructed exception object <code>Exception({tags...},
   * &lt;|..., "ExceptionValidated" -&gt; True, ...|&gt;)</code> with at least one tag.
   */
  private static boolean isException(IExpr expr) {
    return expr.isAST(S.Exception, 3) && expr.first().isList() && expr.first().argSize() > 0
        && expr.second().isAssociation()
        && ((IAssociation) expr.second()).getValue(EXCEPTION_VALIDATED, () -> F.NIL).isTrue();
  }

  /**
   * Whether <code>ast.arg2()</code> is a tag or a non-empty list of tags (strings or symbols); if
   * not, print the message <code>invpars</code> for the head of <code>ast</code>.
   */
  private static boolean isTagSpecification(IAST ast, EvalEngine engine) {
    IExpr spec = ast.arg2();
    if (spec.isString() || spec.isSymbol() || (spec.isList() && ((IAST) spec).argSize() > 0
        && ((IAST) spec).forAll(t -> t.isString() || t.isSymbol()))) {
      return true;
    }
    // Symbol, string, or a (mixed) list of symbols and strings expected as the second
    // (optional) argument, instead got `1`.
    Errors.printMessage(ast.topHead(), "invpars", F.list(spec), engine);
    return false;
  }

  /**
   * <code>ExceptionQ(expr)</code>, <code>ExceptionQ(expr, tag)</code>,
   * <code>ExceptionQ(expr, {tag1, ...})</code>: whether <code>expr</code> is an exception object,
   * and one with the tag or with one of the tags of the list. A second argument which is not a tag
   * or a non-empty list of tags prints <code>ExceptionQ::invpars</code>; the call stays
   * unevaluated.
   */
  private static final class ExceptionQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && !isTagSpecification(ast, engine)) {
        return F.NIL;
      }
      IExpr expr = ast.arg1();
      if (!isException(expr)) {
        return S.False;
      }
      if (ast.isAST1()) {
        return S.True;
      }
      IAST tags = (IAST) expr.first();
      IExpr tag = ast.arg2();
      if (tag.isList()) {
        // one of the tags of the list
        return F.booleSymbol(((IAST) tag).exists(t -> tags.indexOf(t) > 0));
      }
      return F.booleSymbol(tags.indexOf(tag) > 0);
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
   * <code>ExceptionTypes()</code>, <code>ExceptionTypes(type)</code>: the registered exception
   * types. Symja has no way to register one, so the list is empty. Other arguments give a
   * <code>Failure("ErrorHandlingError", ...)</code> without printing a message.
   */
  private static final class ExceptionTypes extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.CEmptyList;
      }
      if (ast.isAST1()) {
        IExpr type = ast.arg1();
        if (type.isString() || type.isSymbol()
            || (type.isList() && ((IAST) type).forAll(t -> t.isString() || t.isSymbol()))) {
          return F.CEmptyList;
        }
      }
      IAST payload = ast.apply(S.List);
      IASTAppendable rules = F.ListAlloc(7);
      rules.append(F.Rule(F.stringx("ErrorType"), F.stringx("InvalidFunctionArguments")));
      rules.append(F.Rule(F.stringx("FailingFunction"), S.ExceptionTypes));
      rules.append(F.Rule(F.stringx("FailingPayload"), payload));
      rules.append(F.Rule(EXCEPTION_API_VERSION, F.stringx("1")));
      rules.append(F.Rule(F.stringx("ExceptionTagList"),
          F.list(F.stringx("ErrorHandlingException"))));
      rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
          F.binaryAST2(S.MessageName, S.ExceptionTypes, F.stringx("invargs"))));
      rules.append(F.Rule(F.stringx("MessageParameters"), F.list(payload)));
      return F.binaryAST2(S.Failure, F.stringx("ErrorHandlingError"), F.assoc(rules));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  /**
   * <code>ExceptionTypeRegisteredQ(type)</code>, <code>ExceptionTypeRegisteredQ(type, tags)</code>:
   * whether the exception type is registered; no type is. A second argument which is not a tag or a
   * non-empty list of tags prints <code>ExceptionTypeRegisteredQ::invpars</code>; the call stays
   * unevaluated.
   */
  private static final class ExceptionTypeRegisteredQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST2() && !isTagSpecification(ast, engine)) {
        return F.NIL;
      }
      return S.False;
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
   * <code>Enclose(expr)</code>, <code>Enclose(expr, f)</code>, <code>Enclose(expr, f, tag)</code>
   * - evaluate <code>expr</code>; a failed confirmation inside it gives its <code>Failure</code>
   * object, or <code>f</code> applied to it. A string <code>f</code> names a property of the
   * failure.
   */
  private static final class Enclose extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize();
      if (argSize < 1 || argSize > 3) {
        return engine.checkBuiltinArgsSize(ast, this);
      }
      final IExpr tag = argSize == 3 ? engine.evaluate(ast.arg3()) : S.None;
      ArrayDeque<IExpr> tags = ENCLOSE_TAGS.get();
      IExpr failure;
      tags.push(tag);
      try {
        return engine.evaluate(ast.arg1());
      } catch (ConfirmationException ce) {
        if (!ce.getTag().equals(tag)) {
          throw ce;
        }
        failure = ce.getFailure();
      } finally {
        tags.pop();
      }
      if (argSize == 1) {
        return failure;
      }
      IExpr handler = engine.evaluate(ast.arg2());
      if (handler.isString()) {
        if (!hasProperty(failure, handler.toString())) {
          // `1` is not a valid property.
          Errors.printMessage(S.Enclose, "noprop", F.list(handler), engine);
          return failure;
        }
        return property(failure, handler);
      }
      return engine.evaluate(F.unaryAST1(handler, failure));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  /**
   * <code>Confirm(expr, info, tag)</code>, <code>ConfirmBy(expr, f, info, tag)</code>,
   * <code>ConfirmMatch(expr, form, info, tag)</code>, <code>ConfirmAssert(test, info, tag)</code>
   * and <code>ConfirmQuiet(expr, info, tag)</code>. The <code>info</code> and <code>tag</code>
   * arguments are optional.
   */
  private static final class Confirm extends AbstractCoreFunctionEvaluator
      implements IFastFunctionEvaluator {
    private final IBuiltInSymbol kind;

    /** The name of the function, for the <code>"ConfirmationType"</code> of a failure. */
    private final String name;

    /** The number of arguments before the optional <code>info</code> argument. */
    private final int fixed;

    Confirm(IBuiltInSymbol kind, String name) {
      this.kind = kind;
      this.name = name;
      this.fixed = (kind == S.ConfirmBy || kind == S.ConfirmMatch) ? 2 : 1;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize();
      if (argSize < fixed || argSize > fixed + 2) {
        return engine.checkBuiltinArgsSize(ast, this);
      }
      final IExpr information =
          argSize >= fixed + 1 ? engine.evaluate(ast.get(fixed + 1)) : S.Null;
      final IExpr tag = argSize == fixed + 2 ? engine.evaluate(ast.get(fixed + 2)) : S.None;
      if (!ENCLOSE_TAGS.get().contains(tag)) {
        // `1` has no tag or surrounding Enclose.
        Errors.printMessage(kind, "confirmnotag", F.list(kind), engine);
        IASTAppendable rules = F.ListAlloc(3);
        rules.append(F.RuleDelayed(F.stringx("MessageTemplate"),
            F.binaryAST2(S.MessageName, kind, F.stringx("confirmnotag"))));
        rules.append(F.RuleDelayed(F.stringx("MessageParameters"), F.list(kind)));
        rules.append(F.Rule(F.stringx("HeldInput"), F.Hold(ast)));
        return F.binaryAST2(S.Failure, F.stringx("confirmnotag"), F.assoc(rules));
      }
      final IAST failure;
      final IExpr value;
      if (kind == S.ConfirmQuiet) {
        final boolean quiet = engine.isQuietMode();
        final int messagesBefore = engine.lineMessages().argSize();
        final Errors.CheckScope scope = Errors.enterCheck(true, null);
        try {
          engine.setQuietMode(false);
          value = engine.evaluate(ast.arg1());
        } finally {
          engine.setQuietMode(quiet);
          Errors.exitCheck(scope);
        }
        if (!scope.isFired()) {
          return value;
        }
        // the first message generated by the expression
        IAST messages = engine.lineMessages();
        IExpr messageName = messages.argSize() > messagesBefore
            ? F.Hold(messages.get(messagesBefore + 1).first())
            : F.Hold(F.Missing(S.NotAvailable));
        failure = confirmationFailure("`` produced a message on evaluation.",
            F.list(F.HoldForm(ast.arg1())), F.Hold(ast.arg1()), information,
            F.Rule(F.stringx("HeldExpression"), F.Hold(ast.arg1())),
            F.Rule(F.stringx("HeldMessageName"), messageName));
      } else if (kind == S.ConfirmAssert) {
        value = engine.evaluate(ast.arg1());
        if (value.isTrue()) {
          return value;
        }
        failure = confirmationFailure("Assertion `` failed.", F.list(F.HoldForm(ast.arg1())),
            value, information, F.RuleDelayed(F.stringx("Test"), value),
            F.Rule(F.stringx("HeldTest"), F.Hold(ast.arg1())));
      } else {
        value = engine.evaluate(ast.arg1());
        if (kind == S.Confirm) {
          if (!isFailure(value)) {
            return value;
          }
          failure = information.isPresent() && information != S.Null
              ? confirmationFailure(information.toString(), F.CEmptyList, value, information,
                  F.NIL, F.NIL)
              : confirmationFailure("`` encountered.", F.list(value), value, information, F.NIL,
                  F.NIL);
        } else if (kind == S.ConfirmBy) {
          IExpr f = engine.evaluate(ast.arg2());
          if (engine.evaluate(F.unaryAST1(f, value)).isTrue()) {
            return value;
          }
          failure = confirmationFailure("``[``] did not return True.", F.list(f, value), value,
              information, F.Rule(F.stringx("Function"), f), F.NIL);
        } else {
          IExpr form = ast.arg2();
          if (engine.evalPatternMatcher(form).test(value, engine)) {
            return value;
          }
          failure = confirmationFailure("`` does not match ``.", F.list(value, form), value,
              information, F.Rule(F.stringx("Pattern"), form), F.NIL);
        }
      }
      throw new ConfirmationException(failure, tag);
    }

    /**
     * The <code>Failure("ConfirmationFailed", &lt;|...|&gt;)</code> object of a failed
     * confirmation.
     *
     * @param extra1 an additional rule, or <code>F.NIL</code>
     * @param extra2 an additional rule, or <code>F.NIL</code>
     */
    private IAST confirmationFailure(String template, IAST parameters, IExpr expression,
        IExpr information, IExpr extra1, IExpr extra2) {
      IASTAppendable rules = F.ListAlloc(7);
      rules.append(F.Rule(F.stringx("MessageTemplate"), F.stringx(template)));
      // a delayed rule keeps the parameters and the expression from being evaluated again; an
      // empty list of parameters is an ordinary rule
      rules.append(parameters.isEmpty() ? F.Rule(F.stringx("MessageParameters"), parameters)
          : F.RuleDelayed(F.stringx("MessageParameters"), parameters));
      rules.append(F.Rule(F.stringx("ConfirmationType"), F.stringx(name)));
      rules.append(F.RuleDelayed(F.stringx("Expression"), expression));
      rules.append(F.Rule(F.stringx("Information"), information));
      if (extra1.isPresent()) {
        rules.append(extra1);
      }
      if (extra2.isPresent()) {
        rules.append(extra2);
      }
      return F.binaryAST2(S.Failure, CONFIRMATION_FAILED, F.assoc(rules));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return fixed == 2 ? ARGS_2_4 : ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * The inert objects <code>Failure(tag, assoc)</code> and <code>Success(tag, assoc)</code> and
   * their properties <code>obj("prop")</code>.
   */
  private static final class FailureObject extends AbstractEvaluator {
    private final IBuiltInSymbol head;

    FailureObject(IBuiltInSymbol head) {
      this.head = head;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr object = ast.head();
      if (object.isAST(head, 3) && object.second().isAssociation() && ast.isAST1()) {
        return property(object, ast.arg1());
      }
      return F.NIL;
    }
  }

  /**
   * Whether a <code>Failure</code> object has the property: <code>"Tag"</code>,
   * <code>"Message"</code> or a key of its association.
   */
  private static boolean hasProperty(IExpr object, String name) {
    if (name.equals("Tag") || name.equals("Message")) {
      return true;
    }
    if (!object.isAST(S.Failure, 3) || !object.second().isAssociation()) {
      return false;
    }
    return ((IAssociation) object.second()).getValue(F.stringx(name), () -> F.NIL).isPresent();
  }

  /** Is <code>value</code> one of the values <code>Confirm</code> treats as a failure? */
  private static boolean isFailure(IExpr value) {
    return value == S.$Failed || value == S.$Aborted || value.isAST(S.Failure)
        || value.isAST(S.Missing) || isException(value);
  }

  /**
   * A property of a <code>Failure(tag, assoc)</code> or <code>Success(tag, assoc)</code> object:
   * <code>"Tag"</code>, <code>"Message"</code>, <code>"Properties"</code> or a key of its
   * association. For anything else the object itself.
   */
  private static IExpr property(IExpr object, IExpr property) {
    if (!object.isAST(S.Failure, 3) && !object.isAST(S.Success, 3)
        || !object.second().isAssociation() || !property.isString()) {
      return object;
    }
    IAssociation assoc = (IAssociation) object.second();
    String name = property.toString();
    switch (name) {
      case "Tag":
        return object.first();
      case "Message":
        return F.stringx(message(assoc));
      case "Properties": {
        java.util.TreeSet<String> names = new java.util.TreeSet<String>();
        names.add("Message");
        names.add("Tag");
        for (int i = 1; i < assoc.size(); i++) {
          IExpr key = assoc.getRule(i).first();
          if (key.isString()) {
            names.add(key.toString());
          }
        }
        IASTAppendable list = F.ListAlloc(names.size());
        for (String n : names) {
          list.append(F.stringx(n));
        }
        return list;
      }
      default:
        return assoc.getValue(property, () -> F.Missing(S.NotAvailable, property));
    }
  }

  /**
   * The <code>"MessageTemplate"</code> of the association with its <code>"MessageParameters"</code>
   * filled in: <code>``</code> takes the next parameter, <code>`n`</code> the n-th one and
   * <code>`name`</code> the one with this key, if the parameters are an association. A parameter
   * which doesn't exist leaves no text. A template given as <code>symbol::tag</code> is the text of
   * that message, or of <code>General::tag</code>.
   */
  private static String message(IAssociation assoc) {
    IExpr template = assoc.getValue(F.stringx("MessageTemplate"), () -> F.NIL);
    if (template.isAST(S.MessageName, 3) && template.first().isSymbol()
        && template.second().isString()) {
      String tag = template.second().toString();
      IExpr text = ((ISymbol) template.first()).evalMessage(tag);
      if (!text.isString()) {
        text = S.General.evalMessage(tag);
      }
      if (text.isString()) {
        template = text;
      }
    }
    if (!template.isString()) {
      return template.isPresent() ? template.toString() : "";
    }
    IExpr parameters = assoc.getValue(F.stringx("MessageParameters"), () -> F.NIL);
    String text = template.toString();
    StringBuilder buf = new StringBuilder();
    int next = 1;
    int i = 0;
    while (i < text.length()) {
      char c = text.charAt(i);
      if (c == '`') {
        int end = text.indexOf('`', i + 1);
        if (end > i) {
          String inner = text.substring(i + 1, end);
          int index = next;
          if (!inner.isEmpty()) {
            try {
              index = Integer.parseInt(inner.trim());
            } catch (NumberFormatException nfe) {
              index = -1;
            }
          } else {
            next++;
          }
          IExpr p = parameter(parameters, index, inner);
          if (p.isPresent()) {
            buf.append(p.isAST(S.HoldForm, 2) ? p.first().toString() : p.toString());
          }
          i = end + 1;
          continue;
        }
      }
      buf.append(c);
      i++;
    }
    return buf.toString();
  }

  /**
   * The message parameter of a slot.
   *
   * @param parameters a list, or an association with the names or numbers of the slots as keys
   * @param index the number of the slot, or <code>-1</code> if it has a name
   * @param name the text of the slot
   * @return {@link F#NIL} if there is no such parameter
   */
  private static @AllowNIL IExpr parameter(IExpr parameters, int index, String name) {
    if (parameters.isAssociation()) {
      return ((IAssociation) parameters).getValue(index >= 1 ? F.ZZ(index) : F.stringx(name),
          () -> F.NIL);
    }
    if (parameters.isList() && index >= 1 && index < ((IAST) parameters).size()) {
      return ((IAST) parameters).get(index);
    }
    return F.NIL;
  }

  public static void initialize() {
    Initializer.init();
  }

  private ConfirmFunctions() {}
}
