package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.tasks.EventLoop;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.link.LinkEntry;
import org.matheclipse.core.io.link.LinkRegistry;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * Parallel kernels: separate processes of this interpreter, started with <code>-wstp</code> and
 * driven over a link, as a notebook drives its evaluation kernel.
 *
 * <ul>
 * <li><code>LaunchKernels[n]</code> starts <code>n</code> kernels and gives their
 * <code>KernelObject[id, "local"]</code>; <code>Kernels[]</code> lists the running ones and
 * <code>CloseKernels[]</code> ends them.</li>
 * <li><code>ParallelSubmit[expr]</code> gives an <code>EvaluationObject[id, HoldForm[expr]]</code>
 * without evaluating <code>expr</code>; <code>ParallelSubmit[{x, y}, expr]</code> puts the current
 * values of <code>x</code> and <code>y</code> into it first.</li>
 * <li><code>WaitAll[e]</code> evaluates every evaluation object in <code>e</code> on the kernels,
 * spread over them in turn, and replaces each by its result.</li>
 * <li><code>ParallelEvaluate[expr]</code> evaluates <code>expr</code> on every kernel, and starts
 * some if there is none.</li>
 * <li><code>DistributeDefinitions[s1, s2, ...]</code> gives the kernels, also those which are
 * started later, the definitions of the symbols and of the symbols these depend on.</li>
 * </ul>
 *
 * A kernel is a fresh interpreter: it doesn't see the definitions of the kernel which started it,
 * only the expression it is sent and the distributed definitions. Without any kernel, an evaluation
 * object is evaluated by the kernel which waits for it.
 */
public class ParallelKernelFunctions {

  private static class Initializer {

    private static void init() {
      if (!Config.FUZZY_PARSER) {
        S.DistributeDefinitions.setEvaluator(new DistributeDefinitions());
        S.ParallelEvaluate.setEvaluator(new ParallelEvaluate());
        S.LaunchKernels.setEvaluator(new LaunchKernels());
        S.Kernels.setEvaluator(new Kernels());
        S.CloseKernels.setEvaluator(new CloseKernels());
        S.ParallelSubmit.setEvaluator(new ParallelSubmit());
        S.WaitAll.setEvaluator(new WaitAll());
      }
    }
  }

  /** How long one wait for a kernel's answer lasts before the loop looks again. */
  private static final long POLL_MILLIS = 5L;

  /** The kernels <code>LaunchKernels[]</code> starts when it is not told how many. */
  private static final int DEFAULT_KERNELS = 4;

  /**
   * A running parallel kernel. It answers every expression with one <code>ReturnPacket</code>, in
   * the order in which they were sent.
   */
  private static final class Kernel {
    final int id;
    final LinkEntry link;
    /** The distributed definitions which the kernel has. */
    final Map<ISymbol, IExpr> definitions = new LinkedHashMap<ISymbol, IExpr>();
    /**
     * The answers which someone waits for, by the number of the expression; <code>null</code> until
     * they arrive. An answer which nobody waits for any more isn't in it and is dropped.
     */
    private final Map<Long, IExpr> answers = new HashMap<Long, IExpr>();
    private long written = 0L;
    private long read = 0L;

    Kernel(int id, LinkEntry link) {
      this.id = id;
      this.link = link;
    }

    IAST object() {
      return F.binaryAST2(S.KernelObject, F.ZZ(id), F.stringx("local"));
    }

    /**
     * Send an expression for evaluation.
     *
     * @return the number of the expression, or <code>-1</code> if the link is broken
     */
    synchronized long write(IExpr expr) {
      try {
        link.write(F.unaryAST1(S.EvaluatePacket, expr));
      } catch (IOException ioe) {
        return -1L;
      }
      answers.put(++written, null);
      return written;
    }

    /**
     * Nobody waits for the answer to the expression with this number, but the kernel has to evaluate
     * it, before anything it is sent later.
     */
    synchronized void keepSilent(long number) {
      answers.remove(number);
    }

    /**
     * Nobody waits for the answer to the expression with this number any more. If there is no answer
     * yet, the kernel stops its evaluation or doesn't begin it.
     */
    synchronized void forget(long number) {
      final boolean unanswered = answers.containsKey(number) && answers.remove(number) == null;
      if (unanswered && !link.isClosed()) {
        try {
          link.interrupt(number);
        } catch (IOException ioe) {
          // the kernel has ended
        }
      }
    }

    /** End the kernel, also if it is evaluating something. */
    void close() {
      LinkRegistry.close(link.uuid());
    }

    /**
     * Read the next packet, if one has arrived. What the kernel prints for an expression is printed
     * here, unless its answer is dropped.
     *
     * @return <code>false</code> if there is no packet
     */
    synchronized boolean readPacket(EvalEngine engine) {
      final IExpr packet = link.poll();
      if (packet == null) {
        return false;
      }
      if (packet.isAST(S.ReturnPacket, 2)) {
        answers.replace(++read, packet.first());
      } else if (packet.isAST(S.TextPacket, 2) && answers.containsKey(read + 1)) {
        final String text = packet.first().toString();
        if (text.endsWith("\n")) {
          engine.getOutPrintStream().print(text);
        } else {
          engine.getOutPrintStream().println(text);
        }
      }
      // a MessagePacket names a message whose text came as a TextPacket already
      return true;
    }

    /** The answer to the expression with this number, <code>null</code> if it isn't there yet. */
    synchronized IExpr answer(long number) {
      return answers.get(number);
    }
  }

  /** A submitted evaluation and, once it has come back, its result. */
  private static final class Job {
    final IExpr expr;
    IExpr result;

    Job(IExpr expr) {
      this.expr = expr;
    }
  }

  private static final List<Kernel> KERNELS = new ArrayList<Kernel>();
  private static final Map<Integer, Job> JOBS = new HashMap<Integer, Job>();
  private static int nextKernelId = 1;
  private static int nextJobId = 1;
  /** The kernel the next evaluation goes to, by its position in {@link #KERNELS}. */
  private static int nextKernel = 0;

  /** The definitions which a session has distributed, see {@link DistributeDefinitions}. */
  private static final class DistributedDefinitions {
    final Map<ISymbol, IExpr> definitions = new LinkedHashMap<ISymbol, IExpr>();

    static DistributedDefinitions of(EvalEngine engine) {
      return engine.sessionObject(DistributedDefinitions.class, DistributedDefinitions::new);
    }

    synchronized IExpr get(ISymbol symbol) {
      return definitions.get(symbol);
    }

    synchronized void put(ISymbol symbol, IExpr definition) {
      definitions.put(symbol, definition);
    }

    synchronized Map<ISymbol, IExpr> copy() {
      return new LinkedHashMap<ISymbol, IExpr>(definitions);
    }
  }

  /**
   * Give the kernels the distributed definitions of this session which they don't have, as a kernel
   * which was just started or one which another session has used, and remove those of other
   * sessions.
   */
  private static void sendDefinitions(List<Kernel> kernels, EvalEngine engine) {
    final Map<ISymbol, IExpr> definitions = DistributedDefinitions.of(engine).copy();
    for (Kernel kernel : kernels) {
      final IASTAppendable steps = F.ast(S.CompoundExpression);
      synchronized (kernel) {
        for (ISymbol symbol : kernel.definitions.keySet()) {
          if (!definitions.containsKey(symbol)) {
            steps.append(F.unaryAST1(S.Unprotect, symbol));
            steps.append(F.unaryAST1(S.ClearAll, symbol));
          }
        }
        for (Map.Entry<ISymbol, IExpr> entry : definitions.entrySet()) {
          if (!entry.getValue().equals(kernel.definitions.get(entry.getKey()))) {
            steps.append(entry.getValue());
          }
        }
        if (steps.isAST0()) {
          continue;
        }
        steps.append(S.Null);
        final long number = kernel.write(steps);
        if (number >= 0L) {
          kernel.keepSilent(number);
          kernel.definitions.clear();
          kernel.definitions.putAll(definitions);
        }
      }
    }
  }

  private static synchronized List<Kernel> runningKernels() {
    KERNELS.removeIf(kernel -> {
      if (!kernel.link.isClosed()) {
        return false;
      }
      kernel.close();
      return true;
    });
    return new ArrayList<Kernel>(KERNELS);
  }

  private static IExpr sandbox(IAST ast, EvalEngine engine) {
    // The operation `1` is not allowed in sandbox mode.
    return Errors.printMessage(ast.topHead(), "sandbox", F.List(ast.topHead()), engine);
  }

  /** Whether this interpreter can start copies of itself. */
  private static boolean canLaunch(EvalEngine engine) {
    return Config.isOSAccessEnabled(engine) && Config.RELAUNCH_COMMAND != null
        && !Config.RELAUNCH_COMMAND.isEmpty();
  }

  /** Start up to <code>count</code> kernels and give them the distributed definitions. */
  private static List<Kernel> launch(int count, EvalEngine engine) {
    final List<String> command = new ArrayList<String>(Config.RELAUNCH_COMMAND);
    command.add("-wstp");
    final List<Kernel> started = new ArrayList<Kernel>();
    for (int i = 0; i < count; i++) {
      final LinkEntry link = LinkRegistry.launch(command, true);
      if (link == null) {
        break;
      }
      synchronized (ParallelKernelFunctions.class) {
        final Kernel kernel = new Kernel(nextKernelId++, link);
        KERNELS.add(kernel);
        started.add(kernel);
      }
    }
    sendDefinitions(started, engine);
    return started;
  }

  /** <code>LaunchKernels[]</code>, <code>LaunchKernels[n]</code>. */
  private static final class LaunchKernels extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!Config.isOSAccessEnabled(engine)) {
        return sandbox(ast, engine);
      }
      if (!canLaunch(engine)) {
        // no command which starts another copy of this interpreter: Symja runs embedded
        return Errors.printMessage(S.LaunchKernels,
            "This interpreter cannot start other kernels.");
      }
      int count = DEFAULT_KERNELS;
      if (ast.isAST1()) {
        count = ast.arg1().toIntDefault();
        if (count < 0) {
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.LaunchKernels, "intpm", ast, 1, engine);
        }
      }
      final List<Kernel> started = launch(count, engine);
      return F.mapRange(0, started.size(), i -> started.get(i).object());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }
  }

  /** <code>Kernels[]</code>: the running parallel kernels. */
  private static final class Kernels extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      List<Kernel> running = runningKernels();
      IASTAppendable list = F.ListAlloc(running.size());
      running.forEach(kernel -> list.append(kernel.object()));
      return list;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }
  }

  /** <code>CloseKernels[]</code>, <code>CloseKernels[kernel]</code>, <code>CloseKernels[{...}]</code>. */
  private static final class CloseKernels extends AbstractEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      List<Kernel> running = runningKernels();
      List<Kernel> toClose = new ArrayList<Kernel>();
      if (ast.isAST0()) {
        toClose.addAll(running);
      } else {
        for (IExpr object : ast.arg1().makeList()) {
          Kernel kernel = kernelOf(object, running);
          if (kernel != null) {
            toClose.add(kernel);
          }
        }
      }
      IASTAppendable closed = F.ListAlloc(toClose.size());
      for (Kernel kernel : toClose) {
        kernel.close();
        synchronized (ParallelKernelFunctions.class) {
          KERNELS.remove(kernel);
        }
        closed.append(kernel.object());
      }
      return closed;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }
  }

  /** The kernel of a <code>KernelObject</code> or its ID, or <code>null</code>. */
  private static Kernel kernelOf(IExpr object, List<Kernel> kernels) {
    for (Kernel kernel : kernels) {
      if (object.equals(kernel.object()) || object.equals(F.ZZ(kernel.id))) {
        return kernel;
      }
    }
    return null;
  }

  /** Evaluate the expression on the kernels at the same time and give their results. */
  private static IAST evaluateOnKernels(IExpr expr, List<Kernel> kernels, EvalEngine engine) {
    final long[] numbers = new long[kernels.size()];
    Arrays.fill(numbers, -1L);
    try {
      for (int i = 0; i < numbers.length; i++) {
        numbers[i] = kernels.get(i).write(expr);
      }
      return F.mapRange(0, numbers.length, i -> readResult(kernels.get(i), numbers[i], engine));
    } finally {
      for (int i = 0; i < numbers.length; i++) {
        kernels.get(i).forget(numbers[i]);
      }
    }
  }

  /**
   * <code>ParallelEvaluate[expr]</code>, <code>ParallelEvaluate[expr, kernels]</code>,
   * <code>ParallelEvaluate[expr, kernels, h]</code>: the list of the results of <code>expr</code>
   * on all kernels or on the given ones, or <code>h[r1, r2, ...]</code>. For a single kernel which
   * isn't in a list it is the result itself. If no kernel runs and none is given, some are started,
   * where this is possible. A parallel kernel starts none, but evaluates <code>expr</code> itself.
   * The option <code>DistributedContexts</code> tells the
   * contexts of the symbols in <code>expr</code> whose definitions are distributed before; by
   * default it is the current context.
   */
  private static final class ParallelEvaluate extends AbstractCoreFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int argSize = ast.argSize();
      IExpr contexts = S.Automatic;
      if (argSize >= 2 && ast.get(argSize).isRuleAST()) {
        final IExpr option = ast.get(argSize);
        if (option.first() != S.DistributedContexts) {
          return Errors.printUnknownOption(S.ParallelEvaluate, option.first(), ast, engine);
        }
        contexts = engine.evaluate(option.second());
        argSize--;
      }
      if (argSize < 1 || argSize > 3) {
        return Errors.printArgMessage(ast, ARGS_1_3, engine);
      }
      final List<Kernel> running = runningKernels();
      List<Kernel> kernels = running;
      boolean single = false;
      if (argSize >= 2) {
        final IExpr arg2 = engine.evaluate(ast.arg2());
        if (arg2 != S.All && arg2 != S.Automatic) {
          single = !arg2.isList();
          kernels = new ArrayList<Kernel>();
          for (IExpr object : arg2.makeList()) {
            final Kernel kernel = kernelOf(object, running);
            if (kernel == null) {
              // `1` is not a running kernel.
              Errors.printMessage(S.ParallelEvaluate, "nokern", F.list(object), engine);
              return S.$Failed;
            }
            kernels.add(kernel);
          }
        }
      }
      if (kernels == running && running.isEmpty()) {
        final LinkEntry parent = LinkFunctions.parentLink();
        if (parent != null && parent.isParallelKernel()) {
          // A parallel kernel starts no other kernels and evaluates `1` itself.
          Errors.printMessage(S.ParallelEvaluate, "nested", F.list(ast.arg1()), engine);
          final IExpr head = argSize == 3 ? engine.evaluate(ast.arg3()) : S.List;
          return F.unaryAST1(head, engine.evaluate(ast.arg1()));
        }
        if (canLaunch(engine)) {
          kernels = launch(DEFAULT_KERNELS, engine);
        }
      }
      if (!kernels.isEmpty() && contexts != S.None) {
        final Set<String> names = new HashSet<String>();
        final boolean all = contexts == S.All;
        if (contexts == S.Automatic) {
          names.add(engine.getContextPath().currentContext().completeContextName());
        } else if (!all) {
          contexts.makeList().forEach(x -> names.add(x.toString()));
        }
        distribute(F.list(ast.arg1()),
            symbol -> all || names.contains(symbol.getContext().completeContextName()), engine);
      }
      sendDefinitions(kernels, engine);
      final IAST results = evaluateOnKernels(ast.arg1(), kernels, engine);
      if (argSize == 3) {
        return results.setAtCopy(0, engine.evaluate(ast.arg3()));
      }
      return single ? results.arg1() : results;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST, Attribute.SEQUENCEHOLD);
      setOptions(newSymbol, F.list(F.Rule(S.DistributedContexts, S.Automatic)));
      newSymbol.putMessage(IPatternMatcher.SET, "nokern",
          F.stringx("`1` is not a running kernel."));
      newSymbol.putMessage(IPatternMatcher.SET, "nested",
          F.stringx("A parallel kernel starts no other kernels and evaluates `1` itself."));
    }
  }

  /**
   * <code>DistributeDefinitions[s1, s2, ...]</code>: give all kernels the definitions of the
   * symbols and of the symbols which occur in them. A string is the name of a context, whose
   * symbols are distributed, and of any other expression all its symbols are. The result is the
   * list of the symbols whose definitions weren't distributed before in this form.
   */
  private static final class DistributeDefinitions extends AbstractCoreFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IASTAppendable symbols = F.ListAlloc();
      for (IExpr arg : ast) {
        if (arg.isString()) {
          final Context context = engine.getContextPath().findContext(arg.toString());
          if (context != null) {
            new ArrayList<Map.Entry<String, ISymbol>>(context.entrySet())
                .forEach(entry -> symbols.append(entry.getValue()));
          }
        } else {
          symbols.append(arg);
        }
      }
      return distribute(symbols, symbol -> true, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * Send the kernels the definitions of the symbols in <code>expr</code> which pass the filter, and
   * of those which occur in these definitions.
   *
   * @return the list of the symbols with a new definition, each in a <code>HoldForm</code>
   */
  private static IAST distribute(IExpr expr, Predicate<ISymbol> filter, EvalEngine engine) {
    final Set<ISymbol> seen = new HashSet<ISymbol>();
    final Deque<ISymbol> open = new ArrayDeque<ISymbol>();
    collectSymbols(expr, seen, open);
    final DistributedDefinitions distributed = DistributedDefinitions.of(engine);
    final IASTAppendable result = F.ListAlloc();
    while (!open.isEmpty()) {
      engine.checkTimeLimit();
      final ISymbol symbol = open.poll();
      if (symbol.isBuiltInSymbol() || symbol.getContext() == Context.SYSTEM
          || !filter.test(symbol)) {
        continue;
      }
      final IExpr values =
          engine.evaluate(F.unaryAST1(S.ExtendedFullDefinition, symbol));
      if (!values.isList1() || !(values.first().second() instanceof IAssociation)) {
        continue;
      }
      final IAssociation parts = (IAssociation) values.first().second();
      collectSymbols(parts, seen, open);
      final IExpr definition = definition(symbol, values, parts);
      final IExpr earlier = distributed.get(symbol);
      if (definition.equals(earlier) || (isUndefined(parts) && earlier == null)) {
        continue;
      }
      distributed.put(symbol, definition);
      result.append(F.HoldForm(symbol));
    }
    sendDefinitions(runningKernels(), engine);
    return result;
  }

  private static boolean isUndefined(IAssociation parts) {
    for (int i = 1; i < parts.size(); i++) {
      if (!parts.getRule(i).second().isEmptyList()) {
        return false;
      }
    }
    return true;
  }

  /** The expression which defines the symbol in another kernel. */
  private static IExpr definition(ISymbol symbol, IExpr values, IAssociation parts) {
    final IASTAppendable steps = F.ast(S.CompoundExpression);
    steps.append(F.unaryAST1(S.Unprotect, symbol));
    steps.append(F.unaryAST1(S.ClearAll, symbol));
    final IExpr attributes = parts.getValue(F.stringx("Attributes"));
    if (symbol.hasProtectedAttribute() && attributes.isList()) {
      final IAssociation open = parts.copy();
      open.appendRule(F.Rule(F.stringx("Attributes"),
          ((IAST) attributes).remove(x -> x == S.Protected || x == S.Locked)));
      steps.append(F.Set(F.unaryAST1(S.ExtendedFullDefinition, symbol),
          F.list(F.Rule(F.HoldForm(symbol), open))));
      steps.append(F.unaryAST1(S.Protect, symbol));
    } else {
      steps.append(F.Set(F.unaryAST1(S.ExtendedFullDefinition, symbol), values));
    }
    steps.append(S.Null);
    return steps;
  }

  private static void collectSymbols(IExpr expr, Set<ISymbol> seen, Deque<ISymbol> open) {
    if (expr instanceof IPatternObject) {
      // the name of a pattern isn't a symbol the pattern depends on
      final IAST pattern = ((IPatternObject) expr).toFullFormAST();
      for (int i = pattern.isAST(S.Pattern) ? 2 : 1; i < pattern.size(); i++) {
        collectSymbols(pattern.get(i), seen, open);
      }
      return;
    }
    if (expr.isSymbol()) {
      if (seen.add((ISymbol) expr)) {
        open.add((ISymbol) expr);
      }
    } else if (expr instanceof IAssociation) {
      final IAssociation association = (IAssociation) expr;
      for (int i = 1; i < association.size(); i++) {
        collectSymbols(association.getRule(i), seen, open);
      }
    } else if (expr.isSparseArray()) {
      // with the rule for the default value
      collectSymbols(((ISparseArray) expr).arrayRules(), seen, open);
    } else if (expr.isAST()) {
      collectSymbols(expr.head(), seen, open);
      for (IExpr arg : (IAST) expr) {
        collectSymbols(arg, seen, open);
      }
    }
  }

  /** <code>ParallelSubmit[expr]</code>, <code>ParallelSubmit[{x, ...}, expr]</code>. */
  private static final class ParallelSubmit extends AbstractCoreFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr expr = ast.arg1();
      if (ast.isAST2()) {
        if (!ast.arg1().isList()) {
          return F.NIL;
        }
        // the current values of the variables, so the kernel needn't know them
        Map<IExpr, IExpr> values = new HashMap<IExpr, IExpr>();
        for (IExpr variable : (IAST) ast.arg1()) {
          if (variable.isSymbol()) {
            values.put(variable, engine.evaluate(variable));
          }
        }
        expr = ast.arg2().replaceAll(x -> values.containsKey(x) ? values.get(x) : F.NIL)
            .orElse(ast.arg2());
      }
      int id;
      synchronized (ParallelKernelFunctions.class) {
        id = nextJobId++;
        JOBS.put(id, new Job(expr));
      }
      return F.binaryAST2(S.EvaluationObject, F.ZZ(id), F.HoldForm(expr));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * <code>WaitAll[e]</code>: the results of the evaluation objects in <code>e</code>. An expression
   * with no evaluation object in it is left to other definitions of <code>WaitAll</code>, as
   * packages make them for their own objects.
   */
  private static final class WaitAll extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.isAST1()) {
        return F.NIL;
      }
      IExpr arg1 = ast.arg1();
      List<Integer> ids = new ArrayList<Integer>();
      collectJobs(arg1, ids);
      if (ids.isEmpty()) {
        return F.NIL;
      }
      run(ids, engine);
      return arg1.replaceAll(x -> {
        if (isEvaluationObject(x)) {
          Job job;
          synchronized (ParallelKernelFunctions.class) {
            job = JOBS.get(x.first().toIntDefault());
          }
          return job != null && job.result != null ? job.result : S.$Failed;
        }
        return F.NIL;
      }).orElse(arg1);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static boolean isEvaluationObject(IExpr x) {
    return x.isAST(S.EvaluationObject, 3) && x.first().isInteger();
  }

  private static void collectJobs(IExpr expr, List<Integer> ids) {
    if (isEvaluationObject(expr)) {
      ids.add(expr.first().toIntDefault());
      return;
    }
    if (expr.isASTOrAssociation()) {
      for (IExpr arg : (IAST) expr) {
        collectJobs(arg, ids);
      }
    }
  }

  /**
   * Evaluate the jobs which have no result yet. Every kernel is sent its share first, in turn, so
   * that they work at the same time; then the answers are read, a kernel's in the order it was
   * sent them.
   */
  private static void run(List<Integer> ids, EvalEngine engine) {
    List<Kernel> kernels = runningKernels();
    sendDefinitions(kernels, engine);
    Map<Job, Kernel> sent = new LinkedHashMap<Job, Kernel>();
    Map<Job, Long> numbers = new HashMap<Job, Long>();
    try {
      send(ids, kernels, sent, numbers, engine);
      sent.forEach((job, kernel) -> job.result = readResult(kernel, numbers.get(job), engine));
    } finally {
      sent.forEach((job, kernel) -> kernel.forget(numbers.get(job)));
    }
  }

  private static void send(List<Integer> ids, List<Kernel> kernels, Map<Job, Kernel> sent,
      Map<Job, Long> numbers, EvalEngine engine) {
    for (int id : ids) {
      Job job;
      synchronized (ParallelKernelFunctions.class) {
        job = JOBS.get(id);
      }
      if (job == null || job.result != null || sent.containsKey(job)) {
        continue;
      }
      if (kernels.isEmpty()) {
        job.result = engine.evaluate(job.expr);
        continue;
      }
      Kernel kernel;
      synchronized (ParallelKernelFunctions.class) {
        kernel = kernels.get(nextKernel++ % kernels.size());
      }
      numbers.put(job, kernel.write(job.expr));
      sent.put(job, kernel);
    }
  }

  /**
   * The answer of a kernel to the expression with this number.
   *
   * @return <code>$Failed</code> if the kernel has ended or the number is negative, because the
   *         expression couldn't be sent
   */
  private static IExpr readResult(Kernel kernel, long number, EvalEngine engine) {
    while (number >= 0L) {
      final IExpr answer = kernel.answer(number);
      if (answer != null) {
        return answer;
      }
      if (kernel.readPacket(engine)) {
        continue;
      }
      if (kernel.link.isClosed()) {
        break;
      }
      engine.checkTimeLimit();
      EventLoop.INSTANCE.pump(engine);
      EventLoop.INSTANCE.awaitEvent(POLL_MILLIS);
    }
    return S.$Failed;
  }

  public static void initialize() {
    Initializer.init();
  }

  private ParallelKernelFunctions() {}
}
