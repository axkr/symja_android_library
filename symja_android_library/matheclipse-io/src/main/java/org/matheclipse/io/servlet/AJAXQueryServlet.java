package org.matheclipse.io.servlet;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.commons.io.output.StringBuilderWriter;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.eval.GraphicsUtil;
import org.matheclipse.core.eval.MathMLUtilities;
import org.matheclipse.core.eval.TeXUtilities;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.FailedException;
import org.matheclipse.core.eval.steps.StepsTree;
import org.matheclipse.core.eval.util.WriterOutputStream;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.ClassifierMeasurementsObjectExpr;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.graphics.WebGLGraphics3D;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IGraphExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.io.Extension;
import org.matheclipse.core.io.ImageFormatIO;
import org.matheclipse.core.io.TableFormatIO;
import org.matheclipse.core.manipulate.Dynamics;
import org.matheclipse.core.manipulate.ManipulateSpec;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.core.parser.ExprParserFactory;
import org.matheclipse.graphtheory.graphics.GraphGraphics;
import org.matheclipse.image.expression.data.Image3DExpr;
import org.matheclipse.image.expression.data.ImageExpr;
import org.matheclipse.io.IOInit;
import org.matheclipse.logging.ThreadLocalNotifyingAppender.ThreadLocalNotifierClosable;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.parser.client.SyntaxError;
import org.matheclipse.parser.client.math.MathException;
import com.google.common.util.concurrent.MoreExecutors;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

public class AJAXQueryServlet extends HttpServlet {
  private static final long serialVersionUID = 6265703737413093134L;

  /**
   * What one browser session holds on this instance: its engine, and the lock that serializes
   * evaluations against it.
   *
   * <p>
   * The two are one object because they have to be evicted as one. They used to be two maps, and an
   * eviction from the lock map alone would have handed the next request a fresh lock for an engine
   * another thread was already inside - two evaluations in one engine, which is exactly what the
   * lock exists to prevent. Paired, an eviction gives the next request a new engine <em>and</em> a
   * new lock, and the evaluation still running keeps the pair it started with.
   *
   * <p>
   * The lock is deliberately NOT the engine itself: {@link EvalEngine#copy()} is synchronized, and
   * an evaluation under a time budget - which is how Integrate runs its Rubi rules - copies the
   * engine from its worker thread. Locking the engine here would leave that worker waiting for a
   * monitor this thread holds until the request times out.
   */
  static final class SessionState {
    final EvalEngine engine;
    final Object lock = new Object();

    /**
     * Whatever a deployment needs to remember about this session for as long as this instance holds
     * its engine, and no longer.
     *
     * <p>
     * It lives here rather than in a map of the deployment's own so that the two cannot fall out of
     * step: a note about an engine that has been evicted is worse than no note, because the next
     * request builds a new engine and the stale note describes the old one. Written and read only
     * while {@link #lock} is held, which every caller of {@link #beforeEvaluation} and
     * {@link #afterEvaluation} does.
     */
    Object attachment;

    SessionState(EvalEngine engine) {
      this.engine = engine;
    }
  }

  /**
   * The sessions this instance is holding state for, most recently used last, bounded.
   *
   * <p>
   * See {@link SessionRegistry} for why a bound is needed at all rather than relying on
   * {@link SymjaSessionListener} to prune this.
   */
  static final Map<String, SessionState> SESSIONS =
      java.util.Collections.synchronizedMap(SessionRegistry.bySession("engines"));

  /** Release the engine and the evaluation lock of a session that has ended. */
  static void removeSession(String sessionID) {
    SESSIONS.remove(sessionID);
  }

  /** The engine of a session, or <code>null</code> if this instance is not holding one. */
  static EvalEngine engineOf(String sessionID) {
    SessionState state = SESSIONS.get(sessionID);
    return state == null ? null : state.engine;
  }

  /**
   * The engine and evaluation lock of a session, or <code>null</code> if this instance is not
   * holding them.
   *
   * <p>
   * Callers that both evaluate and lock must take the pair from here once, rather than asking for
   * the engine and the lock separately: between two lookups the entry can be evicted, and they
   * would then be locking something that does not guard the engine they hold.
   */
  static SessionState stateOf(String sessionID) {
    return SESSIONS.get(sessionID);
  }

  protected static final String HTML_IFRAME = //
      "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" + "\n" + "<!DOCTYPE html PUBLIC\n"
          + "  \"-//W3C//DTD XHTML 1.1 plus MathML 2.0 plus SVG 1.1//EN\"\n"
          + "  \"http://www.w3.org/2002/04/xhtml-math-svg/xhtml-math-svg.dtd\">\n" + "\n"
          + "<html xmlns=\"http://www.w3.org/1999/xhtml\" style=\"width: 100%; height: 100%; margin: 0; padding: 0\">\n"
          + "<head>\n" + "<meta charset=\"utf-8\">\n" + "<title>HTML</title>\n" + "</head>\n"
          + "<body>\n" + "`1`\n" + "</body>\n" + "</html>";

  private static final Logger LOGGER = LogManager.getLogger(AJAXQueryServlet.class);

  public static volatile boolean INITIALIZED = false;

  /**
   * <code>ExportForm(expr, "fmt")</code> is the reference's way of saying that the result of a cell
   * is to be delivered as a file rather than displayed. Here that means: serialize it into the
   * session's sandbox directory and return a link to {@link AJAXDownloadServlet}.
   *
   * <p>
   * Deliberately not the same thing as <code>Export</code>, which writes a file on the kernel side
   * and now writes it inside the sandbox. One is storage, the other is delivery.
   *
   * @return the HTML link, or <code>null</code> if the expression cannot be written in that format
   */
  private static String exportFormLink(EvalEngine engine, IAST exportForm) {
    IExpr expr = exportForm.arg1();
    IExpr formatArg = exportForm.arg2();
    if (formatArg.isList() && formatArg.size() > 1) {
      formatArg = formatArg.first();
    }
    if (!formatArg.isString()) {
      return null;
    }
    Extension format = Extension.exportExtension(formatArg.toString());
    byte[] bytes = null;
    TableFormatIO tableFormatIO = TableFormatIO.get();
    if (tableFormatIO != null && tableFormatIO.canExport(format) && expr.isDataset()) {
      StringBuilderWriter writer = new StringBuilderWriter();
      if (tableFormatIO.exportTable(writer, expr, format, F.NIL)) {
        bytes = writer.toString().getBytes(StandardCharsets.UTF_8);
      }
    }
    if (bytes == null) {
      ImageFormatIO imageFormatIO = ImageFormatIO.get();
      if (imageFormatIO != null && imageFormatIO.canExport(format)) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
          if (imageFormatIO.exportImage(out, expr, format)) {
            bytes = out.toByteArray();
          }
        } catch (IOException ioe) {
          LOGGER.debug("ExportForm failed", ioe);
        }
      }
    }
    if (bytes == null) {
      // everything else goes out the way ExportString would render it
      IExpr exported = org.matheclipse.core.reflection.system.ExportString.exportText(
          F.binaryAST2(S.ExportString, expr, F.$str(formatArg.toString())), engine);
      if (!exported.isString()) {
        return null;
      }
      bytes = exported.toString().getBytes(StandardCharsets.UTF_8);
    }

    // named by the content, so that re-evaluating a cell reuses the file rather than filling the
    // session's quota with copies, and so that the session id never reaches the page
    String name = SessionSandbox.safeName("export-" + Integer.toHexString(Arrays.hashCode(bytes))
        + "." + formatArg.toString().toLowerCase(Locale.US), formatArg.toString());
    if (name == null || SessionSandbox.store(engine.getSessionID(), name, bytes) == null) {
      return null;
    }
    return "<a href=\"/ajax/download/?name=" + name + "\" download=\"" + name + "\">" + name + " ("
        + bytes.length + " bytes)</a>";
  }

  protected boolean isRelaxedSyntax() {
    return true;
  }

  @Override
  public void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
    doPost(req, res);
  }

  @Override
  protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
    res.setContentType("text/html; charset=UTF-8");
    res.setCharacterEncoding("UTF-8");
    res.setHeader("Cache-Control", "no-cache");
    PrintWriter out = res.getWriter();
    try {
      if (req == null) {
        out.println(JSONBuilder.createJSONErrorString("No input expression posted!"));
        return;
      }
      String name = "query";
      String value = req.getParameter(name);
      if (value == null) {
        out.println(JSONBuilder.createJSONErrorString("No input expression posted!"));
        return;
      }

      String numericModeValue = req.getParameter("mode");
      if (numericModeValue == null) {
        numericModeValue = "";
      }

      String functionValue = req.getParameter("function");
      if (functionValue == null) {
        functionValue = "";
      }
      value = value.trim();
      // if (value.length() > Short.MAX_VALUE) {
      // out.println(JSONBuilder.createJSONErrorString("Input expression to large!"));
      // return;
      // }

      String result = evaluate(req, value, numericModeValue, functionValue, 0);
      out.println(result);
    } catch (Exception e) {
      LOGGER.error("{}.doPost() failed", AJAXQueryServlet.class.getSimpleName(), e);
      String msg = e.getMessage();
      if (msg != null) {
        out.println(JSONBuilder.createJSONErrorString("Exception: " + msg));
        return;
      }
      out.println(JSONBuilder.createJSONErrorString("Exception: " + e.getClass().getSimpleName()));
      return;
    }
  }

  /**
   * Evaluate the source of one cell in the session of a request, for a front end other than the
   * notebook page - one that holds the source itself rather than receiving it from the browser.
   *
   * <p>
   * The cell is treated exactly as one posted to this servlet: same session engine, same lock, same
   * time limit, and a <code>Manipulate</code> or <code>Dynamic</code> result is registered with the
   * session so that the <code>/ajax/manipulate/</code> and <code>/ajax/dynamic/</code> endpoints
   * answer for it.
   *
   * @param source one or more expressions, as a notebook cell holds them
   * @return the JSON a notebook cell would have received
   */
  public String evaluateCell(HttpServletRequest request, String source) {
    return evaluate(request, source == null ? "" : source.trim(), "", "", 0);
  }

  /**
   * Forget what the session of a request has evaluated so far: its definitions, its
   * <code>Manipulate</code> widgets and its live <code>Dynamic</code> cells. The next cell of that
   * session is evaluated in a new engine. The files in the session's sandbox directory stay.
   *
   * <p>
   * For a front end that evaluates a whole document again from the top - without this every run
   * would add another set of widgets to the session until it reaches its limit, and a definition
   * removed from the document would still be in force.
   */
  public static void resetSession(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    if (session == null) {
      return;
    }
    String sessionID = session.getId();
    SessionState state = stateOf(sessionID);
    if (state == null) {
      return;
    }
    synchronized (state.lock) {
      // the widgets are released first: their Deinitialization code still needs the engine
      ManipulateSession.remove(state.engine, sessionID);
      DynamicSession.remove(sessionID);
      removeSession(sessionID);
    }
  }

  private String evaluate(HttpServletRequest request, String expression, String numericMode,
      String function, int counter) {
    return evaluate(request, request.getSession().getId(), expression, numericMode, function);
  }

  /**
   * @param request the request the cell came in with, or <code>null</code> for a session that is
   *        not a browser's - see {@link DocumentSession}; the hooks of a deployment are then not
   *        called, as they are handed the request
   */
  String evaluate(HttpServletRequest request, String sessionID, String expression,
      String numericMode, String function) {
    if (expression == null || expression.length() == 0) {
      return JSONBuilder.createJSONErrorString("No input expression posted!");
    }
    if (expression.trim().length() == 0) {
      return JSONBuilder.createJSONErrorString("No input expression posted!");
      // } else if (expression.length() >= Short.MAX_VALUE) {
      // return JSONBuilder.createJSONErrorString(
      // "Input expression greater than: " + Short.MAX_VALUE + " characters!");
    }

    String[] result = null;
    LOGGER.warn("({}) In::{}", sessionID, expression);
    final StringBuilderWriter outWriter = new StringBuilderWriter();
    WriterOutputStream wouts = new WriterOutputStream(outWriter);
    final StringBuilderWriter errorWriter = new StringBuilderWriter();
    WriterOutputStream werrors = new WriterOutputStream(errorWriter);
    try (PrintStream outs = new PrintStream(wouts);
        PrintStream errors = new PrintStream(werrors);
        ThreadLocalNotifierClosable c = ServletLogging.setLogEventNotifier(outs, errors);) {

      SessionState state;
      boolean freshEngine = false;
      synchronized (SESSIONS) {
        state = SESSIONS.get(sessionID);
        if (state == null) {
          freshEngine = true;
          EvalEngine fresh = new EvalEngine(sessionID, Config.DEFAULT_RECURSION_LIMIT,
              Config.DEFAULT_ITERATION_LIMIT, outs, errors, isRelaxedSyntax());
          fresh.setOutListDisabled(false, (short) 100);
          fresh.setPackageMode(false);
          // the file system permission is per session here, not the global Config switch, and it
          // comes with the directory every user supplied file name is resolved inside
          Path sandboxRoot = SessionSandbox.rootFor(sessionID);
          if (sandboxRoot != null) {
            fresh.setFileSandboxRoot(sandboxRoot);
            fresh.setFileSystemEnabled(true);
          }
          state = new SessionState(fresh);
          SESSIONS.put(sessionID, state);
        }
      }
      EvalEngine engine = state.engine;
      engine.setOutPrintStream(outs);
      engine.setErrorPrintStream(errors);
      // One evaluation per session at a time. The engine carries the whole session state, and a
      // Manipulate widget can post while a query is still running; letting two evaluations into it
      // at once corrupts that state.
      synchronized (state.lock) {
        // an engine this request built has nothing in it yet, which is the only moment stored
        // state can be restored into it without overwriting something newer
        if (request != null) {
          beforeEvaluation(request, engine, freshEngine);
        }
        // before evaluating, not after: the notice goes into the same response as the result, and
        // the evaluation the caller just sent runs against a context that is within its limit
        int dropped = SessionRegistry.enforceDataLimit(engine);
        if (dropped > 0) {
          errors.println("This session had " + dropped + " definitions, more than the "
              + SessionRegistry.MAX_SYMBOLS_PER_SESSION
              + " a session may keep here, and has been reset.");
        }
        result = calculateString(engine, expression, numericMode, function, outWriter, errorWriter);
        if (request != null && result != null && result.length > 1) {
          result[1] = afterEvaluation(request, engine, result[1]);
        }
      }
    } finally {
      // tear down associated ThreadLocal from EvalEngine
      EvalEngine.remove();
    }
    if (result == null) {
      return JSONBuilder.createJSONError("Calculation result is undefined")[1];
    }
    return result[1].toString();
  }

  private String[] calculateString(EvalEngine engine, final String inputString,
      final String numericMode, final String function, StringBuilderWriter outWriter,
      StringBuilderWriter errorWriter) {
    // The engine belongs to the session and outlives this request. If the previous request timed
    // out, its stop flag may still be set - the flag is cleared by the evaluation loop that acts
    // on it, and an evaluation abandoned on a thread that has already ended never reaches that
    // loop. Clearing here means a leftover abort cannot take out the next thing the user types.
    engine.clearStopRequest();
    Callable<String[]> work = () -> {
      String[] temp;
      try {
        temp = evaluateString(engine, inputString, numericMode, function, outWriter, errorWriter);
      } catch (RuntimeException rex) {
        if (Config.SHOW_STACKTRACE) {
          rex.printStackTrace();
        }
        temp = JSONBuilder.createJSONError("RuntimeException: " + rex.getMessage());
      }
      return temp;
    };
    if (Config.CHEEPRJ) {
      // in the browser a Future cannot time out; see CallingThreadLimit
      try {
        return CallingThreadLimit.call(engine, work,
            JSONBuilder.createJSONError("Timeout exceeded. Calculation aborted!"));
      } catch (Exception ex) {
        return JSONBuilder.createJSONError("Timeout exceeded. Calculation aborted!");
      }
    }
    ExecutorService executor = Executors.newSingleThreadExecutor();

    Future<String[]> task = executor.submit(work);

    try {
      return task.get(Config.SERVER_REQUEST_TIMEOUT_SECONDS * 1000, TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      if (Config.SHOW_STACKTRACE) {
        e.printStackTrace();
      }
      engine.stopRequest();
      Thread.currentThread().interrupt();
      return JSONBuilder.createJSONError("Timeout exceeded. Calculation interrupted!");
    } catch (ExecutionException | TimeoutException e) {
      if (Config.SHOW_STACKTRACE) {
        e.printStackTrace();
      }
      // task.cancel(true) below interrupts the worker, but a Symja evaluation does not watch the
      // thread's interrupt status - it watches this flag. Without it the abandoned evaluation
      // keeps burning a core on an instance that is still answering everyone else.
      engine.stopRequest();
      return JSONBuilder.createJSONError("Timeout exceeded. Calculation aborted!");
    } finally {
      if (!task.isDone() && !task.cancel(true)) {
        LOGGER.warn("task.cancel() failed!");
      }
      if (!MoreExecutors.shutdownAndAwaitTermination(executor, 1, TimeUnit.SECONDS)) {
        LOGGER.warn("MoreExecutors.shutdownAndAwaitTermination() failed!");
      }
    }
  }

  String[] evaluateString(EvalEngine engine, final String inputString,
      final String numericMode, final String function, StringBuilderWriter outWriter,
      StringBuilderWriter errorWriter) {
    String input = inputString.trim();
    try {
      EvalEngine.setReset(engine);
      // Read the input as a script: a cell may hold several expressions written one per line, the
      // way a notebook cell does. Without this a newline is whitespace, so two definitions on two
      // lines silently join into one expression through implicit multiplication, and the second one
      // is never defined.
      ExprParser parser = new ExprParser(engine, ExprParserFactory.MMA_STYLE_FACTORY,
          isRelaxedSyntax(), true, ParserConfig.EXPLICIT_TIMES_OPERATOR);
      // throws SyntaxError exception, if syntax isn't valid
      parser.beginScript(input);
      IExpr inExpr = parser.nextScriptExpression();
      if (inExpr.isPresent()) {
        StringBuilderWriter outBuffer = null;
        IExpr outExpr = null;
        // ?f or ??f, which is shown as a box if it is the last expression of the cell
        IAST information = null;
        // Every expression is evaluated, in the order it was written, and only the last result is
        // shown - as a notebook cell does. They are parsed one at a time so that a `Begin` in one
        // line is in force while the next line is parsed.
        while (inExpr.isPresent()) {
          if (information != null) {
            // not the last expression: its information is printed
            outBuffer = new StringBuilderWriter();
            outExpr = evalTopLevel(engine, outBuffer, information);
            information = null;
          }
          long numberOfLeaves = inExpr.leafCount();
          if (numberOfLeaves > Config.MAX_INPUT_LEAVES) {
            return JSONBuilder.createJSONError("Input expression too big!");
          }
          if (numericMode.equals("N")) {
            inExpr = F.N(inExpr);
          }
          if (TraceDialogSession.isTraceDialog(inExpr)) {
            // stepping through an evaluation outlives a request by far: it is handed to a dialog
            // of its own rather than evaluated here under the request timeout
            return TraceDialogSession.begin(engine, isRelaxedSyntax(), (IAST) inExpr);
          }
          outBuffer = new StringBuilderWriter();
          information = InformationBox.informationCall(inExpr);
          if (information != null) {
            // the definitions before ?f are made first: f(x_):=x^2; ?f
            if (information != inExpr) {
              outExpr = evalTopLevel(engine, outBuffer, ((IAST) inExpr).most());
            }
          } else {
            outExpr = evalTopLevel(engine, outBuffer, inExpr);
          }
          inExpr = parser.nextScriptExpression();
        }
        if (information != null) {
          String html = InformationBox.toHTML(information, engine);
          if (html != null) {
            // evaluated as any input is, for In and Out, but the box replaces its printed text
            PrintStream out = engine.getOutPrintStream();
            try (PrintStream discard = new PrintStream(OutputStream.nullOutputStream())) {
              engine.setOutPrintStream(discard);
              evalTopLevel(engine, new StringBuilderWriter(), information);
            } finally {
              engine.setOutPrintStream(out);
            }
            return JSONBuilder.createJSONHTML(engine, html, outWriter, errorWriter);
          }
          outBuffer = new StringBuilderWriter();
          outExpr = evalTopLevel(engine, outBuffer, information);
        }
        if (outExpr != null) {
          return renderCell(engine, outExpr, outWriter, errorWriter);
        }
        return createOutput(outBuffer, null, engine, function);

      } else {
        return JSONBuilder.createJSONError("Input string parsed to null");
      }
    } catch (AbortException se) {
      return JSONBuilder.createJSONResult(engine, S.$Aborted, outWriter, errorWriter);
    } catch (FailedException se) {
      return JSONBuilder.createJSONResult(engine, S.$Failed, outWriter, errorWriter);
    } catch (SyntaxError se) {
      return JSONBuilder.createJSONSyntaxError(se.getMessage());
    } catch (MathException se) {
      return JSONBuilder.createJSONError(se.getMessage());
    } catch (IOException e) {
      String msg = e.getMessage();
      if (msg != null) {
        return JSONBuilder.createJSONError("IOException occured: " + msg);
      }
      return JSONBuilder.createJSONError("IOException occured");
    } catch (Exception e) {
      // error message
      LOGGER.error("{}.evaluateString() failed", AJAXQueryServlet.class.getSimpleName(), e);
      String msg = e.getMessage();
      if (msg != null) {
        return JSONBuilder.createJSONError("Error in evaluateString: " + msg);
      }
      return JSONBuilder
          .createJSONError("Error in evaluateString: " + e.getClass().getSimpleName());
    }
  }

  /**
   * Turn the result of a cell into the JSON the browser renders. Three kinds of result are more
   * than a rendering and are kept by the session: a <code>Manipulate</code>, a live
   * <code>Dynamic</code> cell, and - made of those and of plain results - a <code>TabView</code>.
   */
  static String[] renderCell(EvalEngine engine, IExpr outExpr,
      StringBuilderWriter outWriter, StringBuilderWriter errorWriter) throws IOException {
    // an interactive widget: keep the expression, hand the browser its controls
    ManipulateSpec manipulateSpec = ManipulateSpec.parse(outExpr, engine);
    if (manipulateSpec != null) {
      return ManipulateSession.create(engine, manipulateSpec, outWriter, errorWriter);
    }
    // a live cell: a Dynamic outside a Manipulate follows the symbols of the session
    // itself, so a control in one cell can change what another cell shows
    if (DynamicSession.isDynamicResult(outExpr)) {
      return DynamicSession.create(engine, outExpr, outWriter, errorWriter);
    }
    if (outExpr.isAST(S.TabView)) {
      String[] tabs = renderTabView(engine, (IAST) outExpr, outWriter, errorWriter);
      if (tabs != null) {
        return tabs;
      }
    }
    return renderResult(engine, outExpr, outWriter, errorWriter);
  }

  /**
   * A <code>TabView</code> that is the result of a cell: every pane is rendered, as it would be
   * were it a cell of its own, and the browser switches between them without asking again.
   *
   * <p>
   * One whose selector is a <code>Dynamic</code> never gets here - it is a live cell, which shows
   * the pane its variable picks and follows that variable.
   *
   * @return <code>null</code> if the expression is no <code>TabView</code> of panes
   */
  private static String[] renderTabView(EvalEngine engine, IAST tabView,
      StringBuilderWriter outWriter, StringBuilderWriter errorWriter) throws IOException {
    int selected = Dynamics.selectedTab(tabView, engine);
    if (selected < 1) {
      return null;
    }
    int size = ((IAST) tabView.arg1()).argSize();
    String[] labels = new String[size];
    String[] bodies = new String[size];
    for (int i = 1; i <= size; i++) {
      // a pane given as key -> {label, contents} is that whichever way the view was selected
      IExpr pane = ((IAST) tabView.arg1()).get(i);
      boolean keyed = pane.isRuleAST() && ((IAST) pane).arg2().isList()
          && ((IAST) pane).arg2().argSize() == 2 && tabView.argSize() >= 2
          && !tabView.arg2().isRuleAST();
      IExpr[] labelAndContents = Dynamics.tabPane(tabView, i, keyed);
      labels[i - 1] = labelAndContents[0].toString();
      // what was printed while the cell was evaluated belongs to the cell, not to each pane
      bodies[i - 1] = renderCell(engine, labelAndContents[1], new StringBuilderWriter(),
          new StringBuilderWriter())[1];
    }
    return JSONBuilder.createJSONTabView(labels, bodies, selected - 1, outWriter, errorWriter);
  }

  /**
   * Turn an evaluated result into the JSON the browser renders: a graphic, a piece of 3D geometry,
   * an image, a dataset, an iframe or - for everything else - the MathML of the expression.
   *
   * <p>
   * Shared with {@link AJAXManipulateServlet}, so the body of a <code>Manipulate</code> is shown
   * the same way a plain result is and every kind of body works.
   */
  static String[] renderResult(EvalEngine engine, IExpr outExpr, StringBuilderWriter outWriter,
      StringBuilderWriter errorWriter) throws IOException {
    if (outExpr instanceof IGraphExpr) {
      GraphGraphics graphGraphics = new GraphGraphics(outExpr);
      IAST graphics = graphGraphics.toGraphics();
      if (graphics.isPresent()) {
        outExpr = graphics;
      }
    }
    if (outExpr.isAST(S.TabView)) {
      // the pane the tab strip has selected is what is shown, drawn as it would be on its own:
      // a 3D pane keeps its interactive view
      int selected = Dynamics.selectedTab((IAST) outExpr, engine);
      if (selected > 0) {
        boolean keyed = Dynamics.isKeyedTab((IAST) outExpr, selected, engine);
        outExpr = Dynamics.tabPane((IAST) outExpr, selected, keyed)[1];
      }
    }
    if (org.matheclipse.core.builtin.MeshFunctions.isBoundaryMeshRegion(outExpr)) {
      // a mesh region is shown as its picture, as the reference shows it - without Show
      IAST graphics =
          org.matheclipse.core.builtin.MeshFunctions.meshToGraphics((IAST) outExpr, engine);
      if (graphics.isPresent()) {
        outExpr = graphics;
      }
    }
    if (outExpr.isGraphicsObject()) {
      StringBuilder buf = new StringBuilder();
      // the converter emits its own <svg> root, sized from the ImageSize option; wrapping it
      // in a second fixed size root here would override that
      if (GraphicsUtil.renderGraphics2DSVG(buf, (IAST) outExpr, true, engine)) {
        return JSONBuilder.createJSONJavaScript(buf.toString());
      }
    } else if (WebGLGraphics3D.isRenderable(outExpr)) {
      String webglSnippet = WebGLGraphics3D.generateHTMLSnippet((IAST) outExpr);
      // Return as a JSON JavaScript result (which creates a line in the output UI)
      return JSONBuilder.createJSONJavaScript(webglSnippet);
    }
    if (outExpr.isASTSizeGE(S.Show, 2)) {
      IAST show = (IAST) outExpr;
      return JSONBuilder.createJSONShow(engine, show);
    } else if (outExpr instanceof ImageExpr) {
      ImageExpr imageExpr = (ImageExpr) outExpr;
      // BufferedImage bImage = imageExpr.getBufferedImage();
      byte[] data = imageExpr.toData();
      if (data != null) {
        // An image is inert content and needs no document of its own. Delivering it in an
        // iframe gave it a fixed height, so a picture taller than that scrolled inside the
        // frame instead of being shown; sent as an img it scales with the output column.
        return JSONBuilder.createJSONJavaScript(
            "<img alt=\"image\" style=\"max-width: 100%; height: auto;\" src=\"data:image/png;base64,"
                + imageExpr.toBase64EncodedString() + "\"/>");
      }
    } else if (outExpr instanceof Image3DExpr) {
      // a volume is shown as the picture of its brightest voxels
      String picture = ((Image3DExpr) outExpr).toBase64EncodedString();
      if (!picture.isEmpty()) {
        return JSONBuilder.createJSONJavaScript(
            "<img alt=\"image3d\" style=\"max-width: 100%; height: auto;\" src=\"data:image/png;base64,"
                + picture + "\"/>");
      }
    } else if (outExpr instanceof ClassifierMeasurementsObjectExpr) {
      // a panel of the main measurements and the confusion matrix
      return JSONBuilder.createJSONHTML(engine,
          ClassifierMeasurementsPanel.html((ClassifierMeasurementsObjectExpr) outExpr, engine),
          outWriter, errorWriter);
    } else if (outExpr.isAST(S.ExportForm, 3)) {
      String link = exportFormLink(engine, (IAST) outExpr);
      if (link != null) {
        return JSONBuilder.createJSONHTML(engine, link, outWriter, errorWriter);
      }
    } else if (outExpr.isDataset()) {
      // through the IASTDataset interface in matheclipse-core, so that the servlet needs no
      // compile time knowledge of matheclipse-dataset
      String javaScriptStr = ((IASTDataset) outExpr).datasetToJSForm();
      if (javaScriptStr != null) {
        String htmlSnippet = javaScriptStr.trim();
        return JSONBuilder.createJSONHTML(engine, htmlSnippet, outWriter, errorWriter);
      }
    } else if (outExpr.isAST(S.JSFormData, 3)) {
      IAST jsFormData = (IAST) outExpr;
      // a sandboxed iframe loading the library from its CDN, built by matheclipse-jsgraphics;
      // without that module the result is shown as text
      try {
        String[] iframe =
            JSONBuilder.createJSIFrame(jsFormData.arg2().toString(), jsFormData.arg1().toString());
        if (iframe != null) {
          return iframe;
        }
      } catch (Exception ex) {
        LOGGER.debug("{}.evaluateString() failed", AJAXQueryServlet.class.getSimpleName(), ex);
      }
    } else if (StepsTree.isTraceForm(outExpr)) {
      // a derivation: the steps travel as their own tree so the page can lay them out
      return JSONBuilder.createJSONSteps(engine, (IAST) outExpr, outWriter, errorWriter);
    } else if (outExpr.isString()) {
      IStringX str = (IStringX) outExpr;
      if (str.getMimeType() == IStringX.TEXT_HTML) {
        String htmlSnippet = str.toString();
        String htmlPage = HTML_IFRAME;
        htmlPage = htmlPage.replace("`1`", htmlSnippet);
        // The page is the value of an attribute, so what would end the attribute is escaped -
        // it used to be pasted in as it was, and the first quote of the page ended it. And the
        // frame is sandboxed without "allow-same-origin": a script in the page runs, but as a
        // stranger to the page around it, which it could otherwise read and drive.
        String attribute = htmlPage.replace("&", "&amp;").replace("\"", "&quot;");
        return JSONBuilder.createJSONJavaScript("<iframe sandbox=\"allow-scripts\" srcdoc=\""
            + attribute
            + "\" style=\"display: block; width: 100%; height: 100%; border: none;\" ></iframe>");
      }
    }
    return JSONBuilder.createJSONResult(engine, outExpr, outWriter, errorWriter);
  }

  private static IExpr evalTopLevel(EvalEngine engine, final StringBuilderWriter buf,
      final IExpr parsedExpression) {
    IExpr result;
    EvalEngine[] engineRef = new EvalEngine[] {engine};
    result = ExprEvaluator.evalTopLevel(parsedExpression, engineRef);
    engine = engineRef[0];
    if ((result != null) && result != S.Null) {
      OutputFormFactory.get(engine.isRelaxedSyntax()).convert(buf, result);
    }
    return result;
  }

  private static String[] listUserVariables(String userId) {
    StringBuilder bldr = new StringBuilder();
    // boolean rest = false;
    bldr.append("{");
    // QueryResultIterable<UserSymbolEntity> qri = UserSymbolService.getAll(userId);
    // for (UserSymbolEntity userSymbolEntity : qri) {
    // if (rest) {
    // bldr.append(", ");
    // } else {
    // rest = true;
    // }
    // bldr.append(userSymbolEntity.getSymbolName());
    // }
    bldr.append("}");
    return new String[] {"expr", bldr.toString()};
  }

  private static String[] createOutput(StringBuilderWriter buffer, IExpr rhsExpr, EvalEngine engine,
      String function) {

    boolean textEval = true;
    // if (rhsExpr != null && rhsExpr instanceof IAST &&
    // rhsExpr.isAST(F.Show,
    // 2)) {
    // IAST ast = (IAST) rhsExpr;
    // if (ast.size() == 2 && ast.get(0).toString().equals("Show")) {
    // StringBufferWriter outBuffer = new StringBufferWriter();
    // outBuffer = new StringBufferWriter();
    // StringBufferWriter graphicBuf = new StringBufferWriter();
    // IExpr result = (IExpr) ast.get(1);
    // graphicBuf.setIgnoreNewLine(true);
    // OutputFormFactory outputFormFactory = OutputFormFactory.get();
    // outputFormFactory.convert(graphicBuf, result);
    // createJavaView(outBuffer, graphicBuf.toString());
    // textEval = false;
    // return new String[] { "applet", outBuffer.toString() };
    // }
    // }

    if (textEval) {
      String res = buffer.toString();
      if (function.length() > 0 && function.equals("$mathml")) {
        MathMLUtilities mathMLUtil = new MathMLUtilities(engine, false, true);
        StringBuilderWriter stw = new StringBuilderWriter();
        if (!mathMLUtil.toMathML(res, stw, true)) {
          return new String[] {"error", "Max. output size exceeded " + Config.MAX_OUTPUT_SIZE};
        }
        return new String[] {"mathml", stw.toString()};
      } else if (function.length() > 0 && function.equals("$tex")) {
        TeXUtilities texUtil = new TeXUtilities(engine, true);
        StringBuilderWriter stw = new StringBuilderWriter();
        if (!texUtil.toTeX(res, stw, false)) {
          return new String[] {"error", "Max. output size exceeded " + Config.MAX_OUTPUT_SIZE};
        }
        return new String[] {"tex", stw.toString()};
      } else {
        return new String[] {"expr", res};
      }
    }
    return new String[] {"error", "Error in createOutput"};
  }

  /**
   * Try to read an older evaluation from the Memcache
   *
   * @return null if there is no suitable evaluation stored in the memcache
   */
  // private static IExpr getFromMemcache(IExpr lhsExpr) {
  // try {
  // ArrayList list = new ArrayList<IExpr>();// F.ast(null);
  // Map<IExpr, IExpr> map = new HashMap<IExpr, IExpr>();
  // lhsExpr = lhsExpr.variables2Slots(map, list);
  // if (lhsExpr != null) {
  // String lhsString = lhsExpr.toString();
  // IExpr expr = (IExpr) cache.get(lhsString);
  // if (expr != null) {
  // if (list.size() > 0) {
  // IAST l=F.List();
  // l.addAll(list);
  // expr = Function.replaceSlots(expr, l);
  // }
  // return expr;
  // }
  //
  // }
  // } catch (Exception e) {
  // LOGGER.debug("{}.getFromMemcache() failed", AJAXQueryServlet.class.getSimpleName(), e);
  // }
  // return null;
  // }

  /**
   * Save an evaluation in the memcache.
   *
   * @return false if the lhsExpr or rhsExpr expressions contain $-variables or patterns
   */
  // private static boolean putToMemcache(IExpr lhsExpr, IExpr rhsExpr) {
  // try {
  // ArrayList<IExpr> list = new ArrayList<IExpr>();
  // Map<IExpr, IExpr> map = new HashMap<IExpr, IExpr>();
  // lhsExpr = lhsExpr.variables2Slots(map, list);
  // rhsExpr = rhsExpr.variables2Slots(map, list);
  // if (lhsExpr != null && rhsExpr != null) {
  // String lhsString = lhsExpr.toString();
  // int lhsHash = lhsExpr.hashCode();
  // cache.put(lhsString, rhsExpr);
  // return true;
  // }
  // } catch (Exception e) {
  // LOGGER.debug("{}.putToMemcache() failed", AJAXQueryServlet.class.getSimpleName(), e);
  // }
  // return false;
  // }

  public static String toHTML(String res) {
    if (res != null) {
      StringBuffer sbuf = new StringBuffer(res.length() + 50);

      char ch;
      for (int i = 0; i < res.length(); i++) {
        ch = res.charAt(i);
        switch (ch) {
          case '>':
            sbuf.append("&gt;");
            break;
          case '<':
            sbuf.append("&lt;");
            break;
          case '&':
            sbuf.append("&amp;");
            break;
          case '"':
            sbuf.append("&quot;");
            break;
          default:
            sbuf.append(res.charAt(i));
        }
      }
      return sbuf.toString();
    }
    return "";
  }

  public static String toHTMLNL(String res) {
    if (res != null) {
      StringBuffer sbuf = new StringBuffer(res.length() + 50);

      char ch;
      for (int i = 0; i < res.length(); i++) {
        ch = res.charAt(i);
        switch (ch) {
          case '>':
            sbuf.append("&gt;");
            break;
          case '<':
            sbuf.append("&lt;");
            break;
          case '&':
            sbuf.append("&amp;");
            break;
          case '"':
            sbuf.append("&quot;");
            break;
          case '\n':
            sbuf.append("<br/>");
            break;
          case ' ':
            sbuf.append("&nbsp;");
            break;
          default:
            sbuf.append(res.charAt(i));
        }
      }
      return sbuf.toString();
    }
    return "";
  }

  /**
   * The note this deployment last left about the session of <code>request</code>, or
   * <code>null</code> if there is none.
   *
   * <p>
   * A place for {@link #beforeEvaluation} to leave something that {@link #afterEvaluation} needs,
   * and that the next request of the same session needs after that - what was last persisted, for
   * instance. It is discarded at the same moment as the session's engine, so a note can never
   * outlive and then misdescribe the engine it was about.
   */
  protected final Object sessionAttachment(HttpServletRequest request) {
    SessionState state = stateForRequest(request);
    return state == null ? null : state.attachment;
  }

  /** Leave a note about the session of <code>request</code>; see {@link #sessionAttachment}. */
  protected final void setSessionAttachment(HttpServletRequest request, Object attachment) {
    SessionState state = stateForRequest(request);
    if (state != null) {
      state.attachment = attachment;
    }
  }

  private static SessionState stateForRequest(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    return session == null ? null : SESSIONS.get(session.getId());
  }

  /**
   * Called with a session's engine immediately before an evaluation, holding that session's
   * evaluation lock.
   *
   * <p>
   * The engine of a session lives in this instance's memory and nowhere else, which is fine for a
   * server that sees every request of a session and is not fine behind a load balancer that does
   * not, or once {@link SessionRegistry} evicts it. A deployment that can store session state
   * somewhere durable restores it here. Nothing in this module can do that - where "durable" is
   * depends entirely on where the application runs - so the base implementation does nothing.
   *
   * @param freshEngine <code>true</code> when this request built the engine, which is the only
   *        moment at which restoring into it cannot overwrite newer state
   */
  protected void beforeEvaluation(HttpServletRequest request, EvalEngine engine,
      boolean freshEngine) {
    // nothing to do; see the javadoc
  }

  /**
   * Called after an evaluation, holding the same lock, with the JSON about to be sent.
   *
   * <p>
   * The counterpart of {@link #beforeEvaluation}: a deployment that restores state there persists
   * it here, and may add a notice to the response saying so.
   *
   * @param resultJSON the response as built so far
   * @return the response to send, which may be <code>resultJSON</code> unchanged
   */
  protected String afterEvaluation(HttpServletRequest request, EvalEngine engine,
      String resultJSON) {
    return resultJSON;
  }

  @Override
  public void init() throws ServletException {
    super.init();
    initialization();
  }

  protected void initialization() {
    // the lock is on the class, not the instance: a container is free to build more than one
    // servlet instance, and two instances synchronizing on themselves do not exclude each other.
    // INITIALIZED is set at the end for the same reason - it used to be set first, so a second
    // caller returned at once while F.initSymja() was still running and evaluated against a half
    // built symbol table. Setting it last also means a failed initialization is retried rather
    // than remembered as done.
    synchronized (AJAXQueryServlet.class) {
      if (INITIALIZED) {
        return;
      }
      ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
      ToggleFeature.COMPILE = true;
      ToggleFeature.COMPILE_PRINT = true;
      Config.UNPROTECT_ALLOWED = false;
      // disable threads for JAS only on google appengine - and in the browser kernel (CheerpJ),
      // whose threads all share the page's one thread: there it keeps the value the kernel set
      // before this ran, instead of switching JAS's thread pool back on
      if (!Config.CHEEPRJ) {
        Config.JAS_NO_THREADS = false;
      }
      Config.JAVA_UNSAFE = true;
      // Config.THREAD_FACTORY =
      // com.google.appengine.api.ThreadManager.currentRequestThreadFactory();
      Config.MATHML_TRIG_LOWERCASE = false;
      // Config.MAX_AST_SIZE = ((int) Short.MAX_VALUE) * 8;
      // Config.MAX_OUTPUT_SIZE = Short.MAX_VALUE;
      // Config.MAX_BIT_LENGTH = ((int) Short.MAX_VALUE) * 8;
      // Config.MAX_INPUT_LEAVES = 1000L;
      // Config.MAX_MATRIX_DIMENSION_SIZE = 100;
      // Config.MAX_POLYNOMIAL_DEGREE = 100;
      Config.DEFAULT_ITERATION_LIMIT = 10_000;
      Config.DEFAULT_RECURSION_LIMIT = 1_024;

      EvalEngine engine = new EvalEngine(isRelaxedSyntax());
      EvalEngine.set(engine);
      // A few modules decide at registration time whether to install an evaluator at all - Dataset,
      // SemanticImport and the Swing functions - so the switch has to be on while IOInit runs. It
      // is
      // turned back off immediately: from here on the permission is per session, granted on the
      // engine together with that session's sandbox directory.
      Config.FILESYSTEM_ENABLED = true;
      F.initSymja();
      IOInit.init();
      Config.FILESYSTEM_ENABLED = false;
      SessionSandbox.sweepOrphans();
      engine.setRecursionLimit(Config.DEFAULT_RECURSION_LIMIT);
      engine.setIterationLimit(Config.DEFAULT_ITERATION_LIMIT);

      // Config.JAS_NO_THREADS = true;
      // AJAXQueryServlet.log.info(servlet + " initialized");
      // last: creating the built-in symbols needs an engine which isn't locked
      Config.SHARED_JVM = true;
      INITIALIZED = true;
      System.out.println("Symja version " + Config.VERSION + " initialized");
    }
  }
}
