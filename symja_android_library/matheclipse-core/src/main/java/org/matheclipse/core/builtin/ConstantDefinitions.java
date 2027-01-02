package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Times;
import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatContext;
import org.apfloat.Apint;
import org.apfloat.Aprational;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.matheclipse.external.apfloat.ApfloatConstantMath;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.data.GeoLocations;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.EvalHistory;
import org.matheclipse.core.eval.interfaces.AbstractSymbolEvaluator;
import org.matheclipse.core.eval.interfaces.IRealConstant;
import org.matheclipse.core.eval.interfaces.ISetEvaluator;
import org.matheclipse.core.eval.interfaces.ISetValueEvaluator;
import org.matheclipse.core.eval.util.SymjaDirectories;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.ContextPath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateGranularity;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IExpr.COMPARE_TERNARY;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.FileSandbox;
import org.matheclipse.parser.client.ParserConfig;

public class ConstantDefinitions {

  public static String TIMESTAMP = "";
  private static int YEAR = Calendar.getInstance().get(Calendar.YEAR);
  private static int MONTH = Calendar.getInstance().get(Calendar.MONTH);
  private static int DAY = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
  private static int HOUR = Calendar.getInstance().get(Calendar.HOUR);
  private static int MINUTE = Calendar.getInstance().get(Calendar.MINUTE);
  private static int SECOND = Calendar.getInstance().get(Calendar.SECOND);

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {

      String versionString = Config.getVersion();
      if (versionString != null) {
        Config.VERSION = versionString;
      }
      // Properties properties = ResourceData.properties("/version.txt");
      // String timestamp = properties.getProperty("timestamp");
      // if (timestamp != null && timestamp.charAt(0) != '$') {
      // TIMESTAMP = timestamp;
      // try {
      // YEAR = Integer.parseInt(TIMESTAMP.substring(0, 4));
      // MONTH = Integer.parseInt(TIMESTAMP.substring(4, 6));
      // DAY = Integer.parseInt(TIMESTAMP.substring(6, 8));
      // HOUR = Integer.parseInt(TIMESTAMP.substring(8, 10));
      // MINUTE = Integer.parseInt(TIMESTAMP.substring(10, 12));
      // SECOND = Integer.parseInt(TIMESTAMP.substring(12, 14));
      // } catch (NumberFormatException nfe) {
      // }
      // }

      S.$Assumptions.setEvaluator(new $Assumptions());
      S.$MessageList.setEvaluator(new $MessageList());
      S.$Messages.setEvaluator(new $Messages());
      S.$Output.setEvaluator(new $Output());
      S.$ProgressReporting.setEvaluator(new $ProgressReporting());
      S.$BaseDirectory.setEvaluator(new $BaseDirectory());
      S.$Context.setEvaluator(new $Context());
      S.$ContextPath.setEvaluator(new $ContextPath());
      S.$ContextAliases.setEvaluator(new $ContextAliases());
      S.$CreationDate.setEvaluator(new $CreationDate());
      S.$GeoLocation.setEvaluator(new $GeoLocation());
      S.$GeoLocationSource.setEvaluator(new $GeoLocationSource());
      S.$HistoryLength.setEvaluator(new $HistoryLength());
      S.$HomeDirectory.setEvaluator(new $HomeDirectory());
      S.$Input.setEvaluator(new $Input());
      S.$InputFileName.setEvaluator(new $InputFileName());
      S.$IterationLimit.setEvaluator(new $IterationLimit());
      S.$Line.setEvaluator(new $Line());
      S.$MachineEpsilon.setEvaluator(new $MachineEpsilon());
      S.$MachinePrecision.setEvaluator(new $MachinePrecision());
      S.$MaxMachineNumber.setEvaluator(new $MaxMachineNumber());
      S.$MinMachineNumber.setEvaluator(new $MinMachineNumber());
      S.$Notebooks.setEvaluator(new $Notebooks());
      S.$OperatingSystem.setEvaluator(new $OperatingSystem());
      S.$OutputSizeLimit.setEvaluator(new $OutputSizeLimit());
      S.$Packages.setEvaluator(new $Packages());
      S.$Path.setEvaluator(new $Path());
      S.$PathnameSeparator.setEvaluator(new $PathnameSeparator());

      S.$UserName.setEvaluator(new $UserName());
      S.$RecursionLimit.setEvaluator(new $RecursionLimit());
      S.$MaxExtraPrecision.setEvaluator(new $MaxExtraPrecision());
      S.$MinPrecision.setEvaluator(new PrecisionBound(F.C0));
      S.$MaxPrecision.setEvaluator(new PrecisionBound(F.CInfinity));
      S.$RootDirectory.setEvaluator(new $RootDirectory());
      S.$ScriptCommandLine.setEvaluator(new $ScriptCommandLine());
      S.$ScriptInputString.setEvaluator(new $ScriptInputString());
      S.$SystemCharacterEncoding.setEvaluator(new $SystemCharacterEncoding());
      S.$UnitSystem.setEvaluator(new $UnitSystem());
      S.$CharacterEncoding.setEvaluator(new $CharacterEncoding());
      S.$SystemMemory.setEvaluator(new $SystemMemory());
      S.$TemporaryDirectory.setEvaluator(new $TemporaryDirectory());
      S.$UserBaseDirectory.setEvaluator(new $UserBaseDirectory());
      S.$Version.setEvaluator(new $Version());
      S.$VersionNumber.setEvaluator(new $VersionNumber());
      S.$BoxForms.setEvaluator(new $BoxForms());
      S.$CommandLine.setEvaluator(new $CommandLine());
      S.$InstallationDirectory.setEvaluator(new $InstallationDirectory());
      S.$TopDirectory.setEvaluator(S.$InstallationDirectory.getEvaluator());
      S.$LaunchDirectory
          .setEvaluator(new HostDirectory($InstallationDirectory::launchDirectory));
      S.$InitialDirectory.setEvaluator(new HostDirectory(SymjaDirectories::initialDirectory));
      // the add-on directories are the base directories
      S.$AddOnsDirectory.setEvaluator(new HostDirectory(SymjaDirectories::baseDirectory));
      S.$UserAddOnsDirectory.setEvaluator(new HostDirectory(SymjaDirectories::userBaseDirectory));
      S.$BasePacletsDirectory
          .setEvaluator(new HostDirectory(SymjaDirectories::basePacletsDirectory));
      S.$UserBasePacletsDirectory
          .setEvaluator(new HostDirectory(SymjaDirectories::userBasePacletsDirectory));
      S.$CacheBaseDirectory.setEvaluator(new HostDirectory(SymjaDirectories::cacheBaseDirectory));
      S.$MachineName.setEvaluator(new $MachineName());
      S.$ProcessID.setEvaluator(new $ProcessID());
      S.$SystemID.setEvaluator(new $SystemID());
      S.$UserDocumentsDirectory.setEvaluator(new $UserDocumentsDirectory());


      S.Catalan.setEvaluator(new Catalan());
      S.ComplexInfinity.setEvaluator(new ComplexInfinity());
      S.Degree.setEvaluator(new Degree());
      S.E.setEvaluator(new E());
      S.EulerGamma.setEvaluator(new EulerGamma());
      S.Glaisher.setEvaluator(new Glaisher());
      S.GoldenAngle.setEvaluator(new GoldenAngle());
      S.GoldenRatio.setEvaluator(new GoldenRatio());
      S.I.setEvaluator(new I());
      S.Infinity.setEvaluator(new Infinity());
      S.Khinchin.setEvaluator(new Khinchin());
      S.MachinePrecision.setEvaluator(new MachinePrecision());
      S.Pi.setEvaluator(new Pi());

      S.Now.setEvaluator(new Now());
      S.Today.setEvaluator(new Today());

      S.False.setEvaluator(NILEvaluator.CONST);
      S.True.setEvaluator(NILEvaluator.CONST);
      S.Null.setEvaluator(NILEvaluator.CONST);
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private ConstantDefinitions() {}

  private static class MachinePrecision extends AbstractSymbolEvaluator implements IRealConstant {

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(ParserConfig.MACHINE_PRECISION_DOUBLE);
    }

    @Override
    public double evalReal() {
      return ParserConfig.MACHINE_PRECISION_DOUBLE;
    }

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.NIL;
    }
  }

  private static class NILEvaluator extends AbstractSymbolEvaluator {
    static final NILEvaluator CONST = new NILEvaluator();

    @Override
    public @AllowNIL IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set CONSTANT attribute !
    }
  }

  /**
   * <code>$ContextAliases</code> - the short names contexts may be written under, as an association
   * <code>&lt;|"a`" -&gt; "Actual`", ...|&gt;</code>.
   *
   * <p>
   * <code>$ContextAliases["a`"] = "Actual`"</code> adds one - the way the WLJS notebook declares
   * <code>Graphics3D`</code>, <code>Offload`</code> and its other short contexts - and
   * <code>$ContextAliases = &lt;|...|&gt;</code> replaces them all. An alias applies to the names
   * read after it, so <code>Graphics3D`Materials["Glass"]</code> in a notebook cell is the
   * <code>CoffeeLiqueur`Extensions`Graphics3D`Tools`Materials</code> the module defines. Without
   * this evaluator both assignments were stored as rules nothing read back, and such a name stayed
   * a symbol of its own.
   */
  private static class $ContextAliases extends AbstractSymbolEvaluator
      implements ISetValueEvaluator, ISetEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      IASTAppendable association = F.ast(S.Association);
      for (java.util.Map.Entry<String, String> alias : engine.getContextPath().contextAliases()
          .entrySet()) {
        association.append(F.Rule(F.stringx(alias.getKey()), F.stringx(alias.getValue())));
      }
      return engine.evaluate(association);
    }

    /**
     * <code>$ContextAliases["a`"]</code> - the context an alias stands for, as in an association.
     */
    @Override
    public @AllowNIL IExpr evaluate(final org.matheclipse.core.interfaces.IAST ast, EvalEngine engine) {
      if (ast.argSize() == 1) {
        IExpr key = ast.arg1();
        if (key.isString()) {
          String context = engine.getContextPath().contextAliases().get(key.toString());
          return context != null ? F.stringx(context)
              : F.binaryAST2(S.Missing, F.stringx("KeyAbsent"), key);
        }
      }
      return F.NIL;
    }

    /** <code>$ContextAliases = &lt;|"a`" -&gt; "Actual`", ...|&gt;</code> or a list of rules. */
    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      IExpr rules = engine.evaluate(F.Normal(rightHandSide));
      if (!rules.isList()) {
        return rightHandSide;
      }
      java.util.Map<String, String> aliases = new java.util.LinkedHashMap<>();
      for (IExpr rule : (org.matheclipse.core.interfaces.IAST) rules) {
        if (rule.isRuleAST() && rule.first().isString() && rule.second().isString()) {
          String alias = rule.first().toString();
          aliases.put(alias.endsWith("`") ? alias : alias + "`", rule.second().toString());
        }
      }
      engine.getContextPath().setContextAliases(aliases);
      return rightHandSide;
    }

    /** <code>$ContextAliases["a`"] = "Actual`"</code> */
    @Override
    public @AllowNIL IExpr evaluateSet(final IExpr leftHandSide, IExpr rightHandSide,
        org.matheclipse.core.interfaces.IBuiltInSymbol builtinSymbol, final EvalEngine engine) {
      if (leftHandSide.isAST(S.$ContextAliases, 2)) {
        IExpr alias = engine.evaluate(leftHandSide.first());
        IExpr context = engine.evaluate(rightHandSide);
        if (alias.isString() && context.isString()) {
          engine.getContextPath().setContextAlias(alias.toString(), context.toString());
          return context;
        }
      }
      return F.NIL;
    }
  }

  /**
   * <code>$MessageList</code> - the names of the messages generated while it holds a list, as in
   * <code>Block[{$MessageList = {}}, ...]</code>; <code>{}</code> when nothing was assigned.
   */
  private static class $MessageList extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      // the value belongs to the engine
      IExpr value = engine.getDollarValue(S.$MessageList);
      return value.isPresent() ? value : F.CEmptyList;
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      engine.engineStateChanged();
      engine.setDollarValue(S.$MessageList, rightHandSide);
      return rightHandSide;
    }
  }

  private static class $Assumptions extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      // IAssumptions assumptions = engine.getAssumptions();
      // if (assumptions == null) {
      // return F.True;
      // }
      IExpr assume = S.$Assumptions.assignedValue();
      if (assume != null) {
        return assume;
      }
      return F.True;
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      S.$Assumptions.assignValue(rightHandSide, setDelayed);
      return rightHandSide;
    }
  }

  /**
   * <code>$Output</code> - the list of streams a <code>Print</code> goes to, and
   * <code>$Messages</code> - the list a message goes to.
   *
   * <p>
   * Both start out naming no stream, which is what keeps a console, a servlet and a kernel driven
   * over a link printing where each of them printed before. A front end which wants the output
   * elsewhere puts a stream of its own there - see
   * {@link org.matheclipse.core.io.OutputStreamMethods}.
   *
   * <p>
   * The evaluator is what makes the variable assignable at all: a built-in symbol without one
   * stores what is assigned to it as a rule it never reads back, so <code>$Output = {stream}</code>
   * would be accepted and then do nothing.
   */
  private static class $Output extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      IExpr streams = symbol.assignedValue();
      return streams == null ? F.CEmptyList : streams;
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      S.$Output.assignValue(rightHandSide, setDelayed);
      return rightHandSide;
    }
  }

  private static class $Messages extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      IExpr streams = symbol.assignedValue();
      return streams == null ? F.CEmptyList : streams;
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      S.$Messages.assignValue(rightHandSide, setDelayed);
      return rightHandSide;
    }
  }

  /**
   * <code>$ProgressReporting</code> - the default of the option <code>ProgressReporting</code>. No
   * function of Symja shows its progress.
   */
  private static class $ProgressReporting extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      IExpr value = symbol.assignedValue();
      return value == null ? S.True : value;
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      S.$ProgressReporting.assignValue(rightHandSide, setDelayed);
      return rightHandSide;
    }

    @Override
    public int status() {
      // no function shows its progress
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static class $BaseDirectory extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      Path path = SymjaDirectories.baseDirectory();
      return path == null ? F.CEmptyString : F.stringx(path.toString());
    }
  }

  private static class $CharacterEncoding extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      AbstractSymbolEvaluator evaluator =
          (AbstractSymbolEvaluator) S.$SystemCharacterEncoding.getEvaluator();
      IExpr systemCharacterEncoding = evaluator.evaluate(symbol, engine);
      final String characterEncoding;
      if (systemCharacterEncoding.isString()) {
        characterEncoding = systemCharacterEncoding.toString();
      } else {
        characterEncoding = Config.SYSTEM_CHARACTER_ENCODING;
      }
      return F.stringx(characterEncoding);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (rightHandSide.isString()) {
        S.$CharacterEncoding.assignValue(rightHandSide, setDelayed);
      }
      return rightHandSide;
    }
  }

  private static class $Context extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return EvalEngine.get().getContextPath().currentCompleteContextName();
    }

    /** <code>$Context = "ctx`"</code> makes <code>ctx`</code> the context new symbols go to. */
    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (!isContextName(rightHandSide)) {
        // `1` is not a valid context name.
        return Errors.printMessage(S.$Context, "cxt", F.list(rightHandSide), engine);
      }
      ContextPath contextPath = engine.getContextPath();
      String name = ContextPath.resolveContextName(rightHandSide.toString(), engine);
      contextPath.setCurrentContext(contextPath.getContext(name));
      EvalEngine.incEpoch(engine.getOwnEpochs());
      return rightHandSide;
    }
  }

  /** A string which names a context: not empty and ending in a backtick. */
  private static boolean isContextName(IExpr expr) {
    if (!expr.isString()) {
      return false;
    }
    String name = expr.toString();
    return name.length() > 1 && name.endsWith("`");
  }

  private static class $ContextPath extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return EvalEngine.get().getContextPath().pathAsStrings();
    }

    /**
     * <code>$ContextPath = {"A`", "B`", ...}</code> replaces the contexts a name is searched in, as
     * <code>AppendTo[$ContextPath, "Pkg`Package`"]</code> does for packages.
     */
    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (!rightHandSide.isList()
          || !((IAST) rightHandSide).forAll(ConstantDefinitions::isContextName)) {
        // `1` is not a list of valid context names.
        return Errors.printMessage(S.$ContextPath, "cxlist", F.list(rightHandSide), engine);
      }
      ContextPath contextPath = engine.getContextPath();
      IAST names = (IAST) rightHandSide;
      List<Context> contexts = new ArrayList<>(names.argSize());
      for (int i = 1; i < names.size(); i++) {
        String name = ContextPath.resolveContextName(names.get(i).toString(), engine);
        Context context = contextPath.getContext(name);
        if (!contexts.contains(context)) {
          contexts.add(context);
        }
      }
      contextPath.setPath(contexts);
      EvalEngine.incEpoch(engine.getOwnEpochs());
      return rightHandSide;
    }
  }

  private static class $CreationDate extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.listOfObjects(F.ZZ(YEAR), F.ZZ(MONTH), F.ZZ(DAY), F.ZZ(HOUR), F.ZZ(MINUTE),
          F.ZZ(SECOND));
    }
  }

  /**
   * The observer's position on Earth, for the functions which need somewhere to stand.
   *
   * <p>
   * An assigned value always wins. Unassigned, a kernel on the user's own machine falls back on the
   * configured location or the time zone estimate of {@link GeoLocations#automatic(EvalEngine)},
   * and <code>$GeoLocationSource</code> says which. Anywhere else it evaluates to itself rather
   * than to a default: guessing would silently give a sunrise time or a sky chart for the wrong
   * place, and on a server the host's time zone says nothing about its user.
   */
  private static class $GeoLocation extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      IExpr location = S.$GeoLocation.assignedValue();
      if (location != null) {
        return location;
      }
      GeoLocations.Estimate estimate = GeoLocations.automatic(engine);
      return estimate == null ? F.NIL : GeoLocations.toGeoPosition(estimate);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      S.$GeoLocation.assignValue(rightHandSide, setDelayed);
      return rightHandSide;
    }
  }

  /**
   * Where the value of <code>$GeoLocation</code> comes from: <code>"User"</code> for an assigned
   * value, <code>"Configuration"</code> for the <code>symja.geolocation</code> setting,
   * <code>"TimeZone"</code> for the estimate from the time zone, and <code>None</code> when there is
   * no location.
   */
  private static class $GeoLocationSource extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (S.$GeoLocation.assignedValue() != null) {
        return F.stringx(GeoLocations.SOURCE_USER);
      }
      GeoLocations.Estimate estimate = GeoLocations.automatic(engine);
      return estimate == null ? S.None : F.stringx(estimate.source);
    }
  }

  private static class $HistoryLength extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      EvalHistory history = engine.getEvalHistory();
      if (history == null) {
        return F.C0;
      }
      short historyLength = history.getHistoryLength();
      if (historyLength == Short.MAX_VALUE) {
        return F.CInfinity;
      }
      return F.ZZ(historyLength);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      int iValue = rightHandSide.toIntDefault();
      short historyLength;
      if (iValue < 0) {
        if (rightHandSide.isInfinity()) {
          historyLength = Short.MAX_VALUE;
        } else {
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.$HistoryLength, "intpm", F.Set(S.$HistoryLength,
              rightHandSide), 2, engine);
        }
      } else if (iValue < Short.MAX_VALUE) {
        historyLength = (short) iValue;
      } else {
        historyLength = Short.MAX_VALUE;
      }
      IInteger value = F.ZZ(historyLength);
      S.$HistoryLength.assignValue(value, setDelayed);
      EvalHistory history = engine.getEvalHistory();
      if (history == null) {
        history = new EvalHistory(historyLength);
        engine.setOutListDisabled(history);
      } else {
        history.setHistoryLength(historyLength);
      }
      return value;
    }
  }

  private static class $HomeDirectory extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      String userHome = System.getProperty("user.home");
      if (userHome == null) {
        return F.CEmptyString;
      }
      Path path = Paths.get(userHome);
      return F.stringx(path.toString());
    }
  }

  private static class $Input extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.stringx(EvalEngine.get().get$Input());
    }
  }

  private static class $InputFileName extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.stringx(EvalEngine.get().get$InputFileName());
    }
  }

  private static class $IterationLimit extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      int iterationLimit = engine.getIterationLimit();
      IExpr value = symbol.hasAssignedSymbolValue() ? symbol.assignedValue() : null;
      if (value != null) {
        iterationLimit = value.toIntDefault();
        engine.setIterationLimit(iterationLimit);
      }
      // -1 is how the engine stores an infinite limit
      return iterationLimit < 0 ? F.CInfinity : F.ZZ(iterationLimit);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (rightHandSide.isInfinity()) {
        S.$IterationLimit.assignValue(F.CN1, false);
        engine.setIterationLimit(-1);
        return rightHandSide;
      }
      int iterationLimit = rightHandSide.toIntDefault();
      if (iterationLimit < 20) {
        // Cannot set `2` to `1`; value must be Infinity or an integer at least 20.
        Errors.printMessage(S.$IterationLimit, "limset", F.list(rightHandSide, S.$IterationLimit),
            engine);
        return rightHandSide;
      }
      S.$IterationLimit.assignValue(F.ZZ(iterationLimit), setDelayed);
      engine.setIterationLimit(iterationLimit);
      return F.ZZ(iterationLimit);
    }
  }

  private static class $Line extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      EvalHistory history = engine.getEvalHistory();
      if (history == null) {
        return F.C0;
      }
      int line = history.getLineCounter();
      return F.ZZ(line);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      int line = rightHandSide.toIntDefault();
      IInteger value = F.ZZ(line);
      S.$Line.assignValue(value, setDelayed);
      EvalHistory history = engine.getEvalHistory();
      if (history == null) {
        history = new EvalHistory((short) 100);
        engine.setOutListDisabled(history);
      }
      history.resetLineCounter(line);
      return value;
    }
  }

  private static class $MachineEpsilon extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.num(Config.MACHINE_EPSILON);
    }
  }

  private static class $MachinePrecision extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.num(ParserConfig.MACHINE_PRECISION_DOUBLE);
    }
  }

  private static class $MaxMachineNumber extends AbstractSymbolEvaluator {
    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.num(Double.MAX_VALUE);
    }
  }

  private static class $MinMachineNumber extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.num(Double.MIN_NORMAL);
    }
  }

  private static class $Notebooks extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.False;
    }
  }

  private static class $OperatingSystem extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      String operatingSystem = System.getProperty("os.name", "Unknown").toLowerCase(Locale.ENGLISH);
      if (operatingSystem == null) {
        return F.stringx("Unknown");
      }
      operatingSystem = operatingSystem.toLowerCase(Locale.US);
      if (operatingSystem.contains("mac") //
          || operatingSystem.contains("os2") //
          || operatingSystem.contains("darwin")) {
        return F.stringx("MacOSX");
      }
      if (operatingSystem.contains("win")) {
        return F.stringx("Windows");
      }
      if (operatingSystem.contains("six") || operatingSystem.contains("nix")
          || operatingSystem.contains("nux") || operatingSystem.contains("aix")) {
        return F.stringx("Unix");
      }
      return F.stringx("Unknown");
    }
  }

  private static class $OutputSizeLimit extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      int outputSizeLimit = engine.getOutputSizeLimit();
      IExpr value = symbol.hasAssignedSymbolValue() ? symbol.assignedValue() : null;
      if (value != null) {
        outputSizeLimit = value.toIntDefault();
        engine.setOutputSizeLimit(outputSizeLimit);
      }

      return F.ZZ(outputSizeLimit);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      int outputSizeLimit = rightHandSide.toIntDefault();
      if (outputSizeLimit < 0) {
        // Positive machine-sized integer expected at position `2` in `1`.
        return Errors.printPositionMessage(S.$OutputSizeLimit, "intpm", F.Set(S.$OutputSizeLimit,
            rightHandSide), 2, engine);
      }
      engine.setOutputSizeLimit(outputSizeLimit);
      IInteger value = F.ZZ(outputSizeLimit);
      S.$OutputSizeLimit.assignValue(value, setDelayed);
      return value;
    }
  }

  private static class $Packages extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return engine.getContextPath().getContexts();
    }
  }

  private static class $Path extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      IExpr assigned = symbol.assignedValue();
      if (assigned != null && assigned.isList()) {
        // AppendTo[$Path, dir] is how a program adds a package directory - the WLJS kernel adds
        // the notebook's shared directory that way at every launch
        return assigned;
      }
      // The directories Get and Needs search for a package, a list of directories. This used to
      // return the operating system's PATH variable, which
      // is the search path for executables and has nothing to do with packages.
      // through FileSandbox, so that a sandboxed session reports the directory it can actually
      // read rather than the host's home directory
      if (!Config.isFileSystemEnabled(engine)) {
        // nothing is read from a directory, and the host's directories are not to be named
        return F.CEmptyList;
      }
      List<java.nio.file.Path> searchPath = FileSandbox.searchPath(engine);
      IASTAppendable list = F.ListAlloc(searchPath.size());
      for (java.nio.file.Path directory : searchPath) {
        list.append(F.stringx(directory.toString()));
      }
      return list;
    }

    @Override
    public @AllowNIL IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (!rightHandSide.isList()) {
        return F.NIL;
      }
      S.$Path.assignValue(rightHandSide, setDelayed);
      return rightHandSide;
    }
  }

  private static class $PathnameSeparator extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.stringx(File.separator);
    }
  }

  /**
   * The digits <code>N</code> may add beyond the requested precision when an evaluation loses
   * digits, read by {@link EvalEngine#maxExtraPrecision()}. A <code>Block</code> sets it for one
   * evaluation.
   */
  private static class $MaxExtraPrecision extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      final IExpr value = symbol.assignedValue();
      return value != null && value.isPresent() ? value : F.num(Config.MAX_EXTRA_PRECISION);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      // a delayed value is checked with what it evaluates to now
      final IExpr value = setDelayed ? engine.evaluate(rightHandSide) : rightHandSide;
      if (value.isInfinity() || (value.isReal() && !value.isNegative())) {
        S.$MaxExtraPrecision.assignValue(rightHandSide, setDelayed);
        return setDelayed ? S.Null : rightHandSide;
      }
      // Cannot set $MaxExtraPrecision to `1`; value must be a non-negative number or Infinity.
      Errors.printMessage(S.$MaxExtraPrecision, "precset", F.list(rightHandSide), engine);
      // the value is kept, the assignment gives what was assigned
      return rightHandSide;
    }
  }

  /**
   * <code>$MinPrecision</code> and <code>$MaxPrecision</code>: the bounds of the precision of
   * arbitrary-precision arithmetic results, read by {@link EvalEngine#boundedPrecision(double)}. A
   * <code>Block</code> sets them for one evaluation.
   */
  private static class PrecisionBound extends AbstractSymbolEvaluator {
    private final IExpr defaultValue;

    PrecisionBound(IExpr defaultValue) {
      this.defaultValue = defaultValue;
    }

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      final IExpr value = symbol.assignedValue();
      return value != null && value.isPresent() ? value : defaultValue;
    }
  }

  private static class $RecursionLimit extends AbstractSymbolEvaluator
      implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      int recursionLimit = engine.getRecursionLimit();
      IExpr value = symbol.hasAssignedSymbolValue() ? symbol.assignedValue() : null;
      if (value != null) {
        recursionLimit = value.toIntDefault();
        engine.setRecursionLimit(recursionLimit);
      }
      // -1 is how the engine stores an infinite limit
      return recursionLimit < 0 ? F.CInfinity : F.ZZ(recursionLimit);
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (rightHandSide.isInfinity()) {
        S.$RecursionLimit.assignValue(F.CN1, false);
        engine.setRecursionLimit(-1);
        return rightHandSide;
      }
      int recursionLimit = rightHandSide.toIntDefault();
      if (recursionLimit < 20) {
        // Cannot set `2` to `1`; value must be Infinity or an integer at least 20.
        Errors.printMessage(S.$RecursionLimit, "limset", F.list(rightHandSide, S.$RecursionLimit),
            engine);
        return rightHandSide;
      }
      S.$RecursionLimit.assignValue(F.ZZ(recursionLimit), setDelayed);
      engine.setRecursionLimit(recursionLimit);
      return F.ZZ(recursionLimit);
    }
  }

  private static class $RootDirectory extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      Path root = Paths.get(System.getProperty("user.dir")).getFileSystem().getRootDirectories()
          .iterator().next();
      if (root == null) {
        return F.stringx("/");
      }
      return F.stringx(root.toString());
    }
  }

  private static class $ScriptCommandLine extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return Config.SCRIPT_COMMAND_LINE == null ? F.CEmptyList : Config.SCRIPT_COMMAND_LINE;
    }
  }

  /**
   * The line of standard input a <code>-linewise</code> script is running for.
   *
   * <p>
   * The evaluator is also what makes the symbol usable at all: a <code>$</code> built-in without
   * one keeps an assigned value but never reads it back, so <code>$ScriptInputString = "x"</code>
   * would leave <code>$ScriptInputString</code> evaluating to itself.
   */
  private static class $ScriptInputString extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return Config.SCRIPT_INPUT_STRING == null ? S.None : Config.SCRIPT_INPUT_STRING;
    }
  }

  private static class $SystemCharacterEncoding extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      String characterEncoding = Config.SYSTEM_CHARACTER_ENCODING;
      return F.stringx(characterEncoding);
    }
  }

  /**
   * $UnitSystem - the unit system to assume for returned quantities, {@code "Metric"} or
   * {@code "Imperial"}.
   *
   * <p>
   * WMA seeds this from the geodetic location of the machine at the start of a session. Symja has
   * no such location, so it starts at {@code "Metric"}; assigning to the symbol changes it for the
   * session.
   */
  private static class $UnitSystem extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      // read the assigned value directly: hasAssignedSymbolValue() first calls ensureRulesLoaded(),
      // which on this built-in symbol reports no value even right after evaluateSet stored one
      IExpr assigned = symbol.assignedValue();
      return assigned != null && assigned.isPresent() ? assigned : F.stringx("Metric");
    }

    @Override
    public IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (rightHandSide.isString("Metric") || rightHandSide.isString("Imperial")) {
        S.$UnitSystem.assignValue(rightHandSide, setDelayed);
        return rightHandSide;
      }
      // Cannot set `1` to `2`; value must be "Metric" or "Imperial".
      return Errors.printMessage(S.$UnitSystem, "unitsys", F.list(S.$UnitSystem, rightHandSide),
          engine);
    }
  }

  private static class $SystemMemory extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      long totalMemory = Runtime.getRuntime().maxMemory();
      return F.ZZ(totalMemory);
    }
  }

  private static class $TemporaryDirectory extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      String tempDirectory = System.getProperty("java.io.tmpdir");
      if (tempDirectory == null) {
        return F.CEmptyString;
      }
      return F.stringx(tempDirectory);
    }
  }

  private static class $UserBaseDirectory extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      // Deliberately not the same directory as $BaseDirectory: the user directory is read
      // after it, so a user can override an installation-wide setting.
      Path path = SymjaDirectories.userBaseDirectory();
      return path == null ? F.CEmptyString : F.stringx(path.toString());
    }
  }

  private static class $UserName extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      String userName = System.getProperty("user.name");
      if (userName == null) {
        return F.stringx("");
      }
      return F.stringx(userName);
    }
  }

  /**
   * The forms an expression can be printed in, which a package that adds one of its own appends to:
   * <code>$BoxForms = Append[$BoxForms, MyForm]</code>. Without a value that assignment refers to
   * itself, and reading it afterwards never ends.
   */
  private static class $BoxForms extends AbstractSymbolEvaluator implements ISetValueEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      IExpr assigned = symbol.assignedValue();
      return assigned != null && assigned.isPresent() ? assigned
          : F.list(S.StandardForm, S.TraditionalForm);
    }

    @Override
    public @AllowNIL IExpr evaluateSet(IExpr rightHandSide, boolean setDelayed, final EvalEngine engine) {
      if (rightHandSide.isList()) {
        S.$BoxForms.assignValue(rightHandSide, setDelayed);
        return rightHandSide;
      }
      return F.NIL;
    }
  }

  private static class $CommandLine extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return Config.COMMAND_LINE == null ? F.CEmptyList : Config.COMMAND_LINE;
    }
  }

  /**
   * A directory of the host: its path, the empty string if it is not known, and no value in a
   * sandboxed kernel.
   */
  private static class HostDirectory extends AbstractSymbolEvaluator {
    private final java.util.function.Supplier<Path> directory;

    HostDirectory(java.util.function.Supplier<Path> directory) {
      this.directory = directory;
    }

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      Path path = directory.get();
      return path == null ? F.CEmptyString : F.stringx(path.toString());
    }
  }

  private static class $InstallationDirectory extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      String property = System.getProperty("symja.installation.directory");
      if (property != null && !property.isEmpty()) {
        return F.stringx(property);
      }
      Path directory = installationDirectory();
      return directory == null ? F.CEmptyString : F.stringx(directory.toString());
    }

    /**
     * The directory Symja was started from: the directory of the jar holding the engine, the
     * directory of the executable for a native image, and the working directory when neither can be
     * determined.
     */
    static Path launchDirectory() {
      try {
        java.security.CodeSource codeSource =
            ConstantDefinitions.class.getProtectionDomain().getCodeSource();
        if (codeSource != null && codeSource.getLocation() != null) {
          Path parent = Paths.get(codeSource.getLocation().toURI()).getParent();
          if (parent != null) {
            return parent;
          }
        }
      } catch (RuntimeException | java.net.URISyntaxException ex) {
        // a native image has no code source, and a security manager may refuse it
      }
      if (Config.RELAUNCH_COMMAND != null && !Config.RELAUNCH_COMMAND.isEmpty()) {
        Path parent = Paths.get(Config.RELAUNCH_COMMAND.get(0)).toAbsolutePath().getParent();
        if (parent != null) {
          return parent;
        }
      }
      return SymjaDirectories.initialDirectory();
    }

    /**
     * The directory the running Symja was installed into: the parent of the <code>lib</code>
     * directory a distribution puts its jar in, the directory of the executable for a native image,
     * and the working directory when neither can be determined.
     */
    private static Path installationDirectory() {
      try {
        java.security.CodeSource codeSource =
            ConstantDefinitions.class.getProtectionDomain().getCodeSource();
        if (codeSource != null && codeSource.getLocation() != null) {
          Path location = Paths.get(codeSource.getLocation().toURI());
          Path parent = location.getParent();
          if (parent != null) {
            // <install>/lib/symjascript.jar - the installation is one level above the jar
            Path parentName = parent.getFileName();
            if (parentName != null && "lib".equals(parentName.toString())
                && parent.getParent() != null) {
              return parent.getParent();
            }
            return parent;
          }
        }
      } catch (RuntimeException | java.net.URISyntaxException ex) {
        // a native image has no code source, and a security manager may refuse it
      }
      if (Config.RELAUNCH_COMMAND != null && !Config.RELAUNCH_COMMAND.isEmpty()) {
        Path executable = Paths.get(Config.RELAUNCH_COMMAND.get(0)).toAbsolutePath();
        Path parent = executable.getParent();
        if (parent != null) {
          return parent;
        }
      }
      String userDirectory = System.getProperty("user.dir");
      return userDirectory == null ? null : Paths.get(userDirectory);
    }
  }

  private static class $MachineName extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      String name = System.getenv("HOSTNAME");
      if (name == null || name.isEmpty()) {
        name = System.getenv("COMPUTERNAME");
      }
      if (name == null || name.isEmpty()) {
        try {
          // last resort: this may hit the name service, so it is not the first thing tried
          name = java.net.InetAddress.getLocalHost().getHostName();
        } catch (java.io.IOException | RuntimeException ex) {
          name = "";
        }
      }
      // WMA reports the host name without its domain
      int dotPosition = name.indexOf('.');
      if (dotPosition > 0) {
        name = name.substring(0, dotPosition);
      }
      return F.stringx(name);
    }
  }

  private static class $ProcessID extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      return F.ZZ(ProcessHandle.current().pid());
    }
  }

  private static class $SystemID extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.stringx(systemID());
    }

    /**
     * The platform in the spelling <code>wolframscript</code> uses, for example
     * <code>MacOSX-ARM64</code> or <code>Linux-x86-64</code>. Scripts use it to pick the directory
     * a platform-specific resource lives in, so the spelling has to match.
     */
    static String systemID() {
      String operatingSystem = System.getProperty("os.name", "Unknown").toLowerCase(Locale.ENGLISH);
      String architecture = System.getProperty("os.arch", "").toLowerCase(Locale.ENGLISH);
      String system;
      if (operatingSystem.contains("mac") || operatingSystem.contains("darwin")) {
        system = "MacOSX";
      } else if (operatingSystem.contains("win")) {
        system = "Windows";
      } else if (operatingSystem.contains("nix") || operatingSystem.contains("nux")
          || operatingSystem.contains("aix")) {
        system = "Linux";
      } else {
        return "Unknown";
      }
      String processor;
      if (architecture.equals("aarch64") || architecture.equals("arm64")) {
        processor = "ARM64";
      } else if (architecture.contains("64")) {
        processor = "x86-64";
      } else {
        processor = "x86";
      }
      if ("Windows".equals(system)) {
        // Windows-x86-64 has no ARM spelling in wolframscript
        return "x86".equals(processor) ? "Windows" : "Windows-x86-64";
      }
      return system + "-" + processor;
    }
  }

  private static class $UserDocumentsDirectory extends AbstractSymbolEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (!FileSandbox.isHostVisible(engine)) {
        // a sandboxed kernel says nothing about the host
        return F.NIL;
      }
      String home = System.getProperty("user.home");
      if (home == null || home.isEmpty()) {
        return F.CEmptyString;
      }
      String xdgDocuments = System.getenv("XDG_DOCUMENTS_DIR");
      if (xdgDocuments != null && !xdgDocuments.isEmpty()) {
        return F.stringx(xdgDocuments);
      }
      return F.stringx(Paths.get(home, "Documents").toString());
    }
  }

  private static class $VersionNumber extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      if (Config.WOLFRAMSCRIPT_COMPAT) {
        // A script gates its features on this number, so in a wolframscript-compatible run it has
        // to name the WMA version Symja follows. $Version still says Symja.
        return F.num(Config.WOLFRAM_LANGUAGE_VERSION);
      }
      return F.num(symjaVersionNumber());
    }

    /** Symja's own version as <code>major.minor</code>, or <code>0.0</code> if unknown. */
    private static double symjaVersionNumber() {
      String version = Config.VERSION;
      if (version == null) {
        return 0.0;
      }
      java.util.regex.Matcher matcher =
          java.util.regex.Pattern.compile("(\\d+)(?:\\.(\\d+))?").matcher(version);
      if (!matcher.lookingAt()) {
        return 0.0;
      }
      String minor = matcher.group(2);
      try {
        return Double.parseDouble(matcher.group(1) + "." + (minor == null ? "0" : minor));
      } catch (NumberFormatException nfe) {
        return 0.0;
      }
    }
  }

  private static class $Version extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.stringx(versionBanner());
    }

    /**
     * The banner shows as <code>$Version</code>, naming Symja rather than a WMA kernel. A script
     * that has to know what it is really talking to reads this - in
     * {@link Config#WOLFRAMSCRIPT_COMPAT} mode <code>$VersionNumber</code> deliberately reports the
     * WMA version instead, so the name is the only thing left that tells the truth.
     */
    public static String versionBanner() {
      String version = Config.VERSION;
      if (version == null || version.isEmpty() || "?".equals(version)) {
        version = Config.getVersion();
        if (version == null) {
          version = "?";
        }
      }
      String architecture = System.getProperty("os.arch", "");
      String bits = architecture.contains("64") || architecture.equals("aarch64") //
          ? "(64-bit)"
          : "(32-bit)";
      return "Symja " + version + " for " + $SystemID.systemID() + " " + bits;
    }
  }

  /**
   *
   *
   * <blockquote>
   *
   * <p>
   * Catalan's constant
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Catalan%27s_constant">Wikipedia - Catalan's
   * constant</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; N(Catalan)
   * 0.915965594177219
   *
   * &gt;&gt; PolyGamma(1,1/4)
   * 8*Catalan+Pi^2
   * </pre>
   */
  private static class Catalan extends AbstractSymbolEvaluator implements IRealConstant {
    public static final double CATALAN = 0.91596559417721901505460351493238411077414937428167;

    @Override
    public COMPARE_TERNARY isIrrational() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isAlgebraic() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isTranscendental() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(CATALAN);
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      return F.num(ApfloatConstantMath.catalan(engine.apfloatHelper().precision(),
          ApfloatContext.getContext().getDefaultRadix()));
    }

    @Override
    public double evalReal() {
      return CATALAN;
    }
  }

  /**
   *
   *
   * <pre>
   * ComplexInfinity
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents an infinite complex quantity of undetermined direction.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; 1 / ComplexInfinity
   * 0
   *
   * &gt;&gt; ComplexInfinity + ComplexInfinity
   * ComplexInfinity
   *
   * &gt;&gt; ComplexInfinity * Infinity
   * ComplexInfinity
   *
   * &gt;&gt; FullForm(ComplexInfinity)
   * DirectedInfinity()
   * </pre>
   */
  private static class ComplexInfinity extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.CComplexInfinity;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set CONSTANT attribute !
    }
  }

  /**
   *
   *
   * <pre>
   * Degree
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the constant <code>Degree</code> converts angles from degree to <code>Pi/180</code> radians.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Degree_(angle)">Wikipedia - Degree (angle)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Sin(30*Degree)
   * 1/2
   * </pre>
   *
   * <p>
   * Degree has the value of Pi / 180
   *
   * <pre>
   * &gt;&gt; Degree == Pi / 180
   * True
   *
   * &gt;&gt; Cos(Degree(x))
   * Cos(Degree(x))
   *
   * &gt;&gt; N(Degree)
   * 0.017453292519943295
   * </pre>
   */
  private static class Degree extends AbstractSymbolEvaluator implements IRealConstant {
    public static final double DEGREE = 0.017453292519943295769236907684886127134428718885417;

    @Override
    public COMPARE_TERNARY isIrrational() {
      return COMPARE_TERNARY.FALSE;
    }

    @Override
    public COMPARE_TERNARY isAlgebraic() {
      return COMPARE_TERNARY.FALSE;
    }

    @Override
    public COMPARE_TERNARY isTranscendental() {
      return COMPARE_TERNARY.FALSE;
    }

    /** Constant Degree converted to Pi/180 */
    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return Times(S.Pi, Power(F.ZZ(180), F.CN1));
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      // Pi / 180
      Apfloat pi = engine.apfloatHelper().pi();
      return F.num(pi.divide(new Apint(180)));
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(DEGREE);
    }

    @Override
    public double evalReal() {
      return DEGREE;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }
  }

  /** A real, irrational and transcendental constant with attribute <code>Constant</code>. */
  private abstract static class TranscendentalConstant extends AbstractSymbolEvaluator
      implements IRealConstant {
    @Override
    public COMPARE_TERNARY isIrrational() {
      return COMPARE_TERNARY.TRUE;
    }

    @Override
    public COMPARE_TERNARY isAlgebraic() {
      return COMPARE_TERNARY.FALSE;
    }

    @Override
    public COMPARE_TERNARY isTranscendental() {
      return COMPARE_TERNARY.TRUE;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }
  }

  /**
   *
   *
   * <blockquote>
   *
   * <p>
   * Euler's constant E
   *
   * </blockquote>
   *
   * <p>
   * <strong>Note</strong>: the upper case identifier <code>E</code> is different from the lower
   * case identifier <code>e</code>.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Exp(1)
   * E
   *
   * &gt;&gt; N(E)
   * 2.718281828459045
   * </pre>
   */
  private static class E extends TranscendentalConstant {
    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(Math.E);
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      return F.num(EvalEngine.getApfloat(engine).exp(Apfloat.ONE));
    }

    @Override
    public double evalReal() {
      return Math.E;
    }
  }

  /**
   * Euler gamma constant
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Euler–Mascheroni_constant">Euler– Mascheroni
   * constant</a>
   */
  private static class EulerGamma extends AbstractSymbolEvaluator implements IRealConstant {
    @Override
    public COMPARE_TERNARY isIrrational() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isAlgebraic() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isTranscendental() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(INum.EULER_GAMMA);
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      return F.num(engine.apfloatHelper().euler());
    }

    @Override
    public double evalReal() {
      return INum.EULER_GAMMA;
    }
  }

  /**
   *
   *
   * <blockquote>
   *
   * <p>
   * Glaisher constant.
   *
   * </blockquote>
   *
   * <p>
   * The <code>Glaisher</code> constant is named after mathematicians James Whitbread Lee Glaisher
   * and Hermann Kinkelin. Its approximate value is: <code>1.2824271291...</code>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Glaisher-Kinkelin_constant">Wikipedia -
   * Glaisher-Kinkelin constant</a>
   * </ul>
   */
  private static class Glaisher extends AbstractSymbolEvaluator implements IRealConstant {
    public static final double GLAISHER = 1.2824271291006226368753425688697917277676889273250;

    @Override
    public COMPARE_TERNARY isIrrational() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isAlgebraic() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isTranscendental() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(GLAISHER);
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      return F.num(engine.apfloatHelper().glaisher());
    }

    @Override
    public double evalReal() {
      return GLAISHER;
    }
  }

  private static class GoldenAngle extends TranscendentalConstant {
    public static final double GOLDEN_ANGLE = 2.3999632297286533222315555066336138531249990110581;

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      // (3-Sqrt(5))*Pi
      // return F.Times(F.Subtract(F.C3, F.Sqrt(F.C5)), F.Pi);
      return F.NIL;
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      // (3-Sqrt(5)) * Pi
      FixedPrecisionApfloatHelper h = EvalEngine.getApfloat(engine);
      return F.num(h.multiply(h.subtract(new Apfloat(3), h.sqrt(new Apfloat(5))), h.pi()));
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(GOLDEN_ANGLE);
    }

    @Override
    public double evalReal() {
      return GOLDEN_ANGLE;
    }
  }

  /**
   *
   *
   * <pre>
   * GoldenRatio
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the golden ratio.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Golden_ratio">Wikipedia: Golden ratio</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; N(GoldenRatio)
   * 1.618033988749895
   * </pre>
   */
  private static class GoldenRatio extends AbstractSymbolEvaluator implements IRealConstant {
    public static final double GOLDEN_RATIO = 1.6180339887498948482045868343656381177203091798058;

    @Override
    public COMPARE_TERNARY isIrrational() {
      return COMPARE_TERNARY.TRUE;
    }

    @Override
    public COMPARE_TERNARY isAlgebraic() {
      return COMPARE_TERNARY.TRUE;
    }

    @Override
    public COMPARE_TERNARY isTranscendental() {
      return COMPARE_TERNARY.FALSE;
    }

    @Override
    public @AllowNIL IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      // 1/2*(1+5^(1/2))
      // return F.Times(F.C1D2, F.Plus(F.C1, F.Power(F.integer(5), F.C1D2)));
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      // (1/2)*(1+Sqrt(5))
      FixedPrecisionApfloatHelper h = EvalEngine.getApfloat(engine);
      return F.num(h.multiply(h.add(h.sqrt(new Apfloat(5)), Apfloat.ONE), new Aprational("1/2")));
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(GOLDEN_RATIO);
    }

    @Override
    public double evalReal() {
      return GOLDEN_RATIO;
    }
  }

  /**
   *
   *
   * <pre>
   * I
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Imaginary unit - internally converted to the complex number <code>0+1*i</code>. <code>I
   * </code> represents the imaginary number <code>Sqrt(-1)</code>. <code>I^2</code> will be
   * evaluated to <code>-1</code>.
   *
   * </blockquote>
   *
   * <p>
   * <strong>Note</strong>: the upper case identifier <code>I</code> is different from the lower
   * case identifier <code>i</code>.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; I^2
   * -1
   *
   * &gt;&gt; (3+I)*(3-I)
   * 10
   * </pre>
   */
  private static class I extends AbstractSymbolEvaluator {

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.complexNum(0.0, 1.0);
    }

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.CI;
    }
  }

  /**
   *
   *
   * <pre>
   * Infinity
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * represents an infinite real quantity.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; 1 / Infinity
   * 0
   *
   * &gt;&gt; Infinity + 100
   * Infinity
   * </pre>
   *
   * <p>
   * Use <code>Infinity</code> in sum and limit calculations:
   *
   * <pre>
   * &gt;&gt; Sum(1/x^2, {x, 1, Infinity})
   * Pi ^ 2 / 6
   *
   * &gt;&gt; FullForm(Infinity)
   * DirectedInfinity(1)
   *
   * &gt;&gt; (2 + 3.5*I) / Infinity
   * 0.0"
   *
   * &gt;&gt; Infinity + Infinity
   * Infinity
   * </pre>
   *
   * <p>
   * Indeterminate expression <code>0</code> Infinity encountered.
   *
   * <pre>
   * &gt;&gt; Infinity / Infinity
   * Indeterminate
   * </pre>
   */
  private static class Infinity extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return F.CInfinity; // unaryAST1(F.DirectedInfinity, F.C1);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set CONSTANT attribute !
    }
  }

  private static class Now extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return DateObjectExpr.newInstance(LocalDateTime.now(), DateGranularity.INSTANT);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set CONSTANT attribute !
    }
  }

  private static class Today extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      LocalDateTime now = LocalDateTime.now();
      return DateObjectExpr.newInstance(
          LocalDateTime.of(now.getYear(), now.getMonth(), now.getDayOfMonth(), 0, 0),
          DateGranularity.DAY);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set CONSTANT attribute !
    }
  }

  /**
   *
   *
   * <pre>
   * Khinchin
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Khinchin's constant
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Khinchin%27s_constant">Wikipedia:Khinchin's
   * constant</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; N(Khinchin)
   * 2.6854520010653062
   * </pre>
   */
  private static class Khinchin extends AbstractSymbolEvaluator implements IRealConstant {
    public static final double KHINCHIN = 2.6854520010653064453097148354817956938203822939945;

    @Override
    public COMPARE_TERNARY isIrrational() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isAlgebraic() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public COMPARE_TERNARY isTranscendental() {
      return COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.CONSTANT);
    }

    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(KHINCHIN);
    }

    @Override
    public double evalReal() {
      return KHINCHIN;
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      return F.num(engine.apfloatHelper().khinchin());
    }
  }

  /**
   *
   *
   * <pre>
   * Pi
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the constant <code>Pi</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; N(Pi)
   * 3.141592653589793
   * </pre>
   */
  private static class Pi extends TranscendentalConstant {
    @Override
    public IExpr numericEval(final ISymbol symbol, EvalEngine engine) {
      return F.num(Math.PI);
    }

    @Override
    public IExpr apfloatEval(ISymbol symbol, EvalEngine engine) {
      return F.num(engine.apfloatHelper().pi());
    }

    @Override
    public double evalReal() {
      return Math.PI;
    }
  }
}
