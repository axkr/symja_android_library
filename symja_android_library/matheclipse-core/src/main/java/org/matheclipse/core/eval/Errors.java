package org.matheclipse.core.eval;

import org.matheclipse.core.annotation.AllowNIL;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.apache.commons.io.output.StringBuilderWriter;
import org.apache.commons.lang3.Strings;
import org.apfloat.ApfloatInterruptedException;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.ExitException;
import org.matheclipse.core.eval.exception.ThrowException;
import org.matheclipse.core.eval.exception.TimeoutException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IDataExpr;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.parser.client.math.MathException;
import edu.jas.kern.PreemptingException;
import edu.umd.cs.findbugs.annotations.NonNull;
import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.cache.PebbleCache;
import io.pebbletemplates.pebble.node.BodyNode;
import io.pebbletemplates.pebble.node.PrintNode;
import io.pebbletemplates.pebble.node.RenderableNode;
import io.pebbletemplates.pebble.node.RootNode;
import io.pebbletemplates.pebble.node.TextNode;
import io.pebbletemplates.pebble.node.expression.ContextVariableExpression;
import io.pebbletemplates.pebble.node.expression.Expression;
import io.pebbletemplates.pebble.template.PebbleTemplate;
import io.pebbletemplates.pebble.template.PebbleTemplateImpl;

public class Errors {

  /**
   * Holder for the lazily created Pebble template engine.
   *
   * <p>
   * {@link #initGeneralMessages()} is called from the {@link F} class initializer, so the
   * {@link Errors} class is initialized during start-up. Building the engine eagerly would load the
   * complete Pebble template engine there, although templates are only needed when a message with a
   * template has to be rendered.
   */
  private static final class PebbleHolder {
    static final PebbleEngine PEBBLE_ENGINE = new PebbleEngine.Builder().build();
  }

  private final static Errors ERRORS_INSTANCE = new Errors();

  private Errors() {}

  /**
   * The template of a message shortcut in the {@link #MESSAGES} array, for a built-in symbol which
   * prints that text under another tag of its own.
   *
   * @param messageShortcut the shortcut in the {@link #MESSAGES} array
   * @return the template, or <code>null</code> if there is none
   */
  public static String template(String messageShortcut) {
    for (int i = 0; i < MESSAGES.length; i += 2) {
      if (MESSAGES[i].equals(messageShortcut)) {
        return MESSAGES[i + 1];
      }
    }
    return null;
  }

  /**
   * The template of <code>messageShortcut</code> which {@link #printMessage(ISymbol, String, IAST,
   * EvalEngine)} prints for <code>head</code>: the head's own message if it defines one, else the
   * General message.
   */
  public static String template(ISymbol head, String messageShortcut) {
    if (head != null) {
      IExpr own = head.evalMessage(messageShortcut);
      if (own.isPresent()) {
        return own.toString();
      }
    }
    return template(messageShortcut);
  }

  public static void initGeneralMessages() {
    for (int i = 0; i < Errors.MESSAGES.length; i += 2) {
      S.General.putMessage(IPatternMatcher.SET, Errors.MESSAGES[i],
          F.stringx(Errors.MESSAGES[i + 1]));
    }
  }

  /**
   * The template of <code>DiscreteRiccatiSolve::nosol</code>; the <code>General::nosol</code> of
   * {@link #MESSAGES} has another text.
   */
  public static final String DISCRETE_RICCATI_NOSOL =
      "The matrix equation has no stabilizing solution.";

  /**
   * The template of <code>NDSolve::accg</code>; the <code>General::accg</code> of {@link #MESSAGES}
   * has another text.
   */
  public static final String NDSOLVE_ACCG =
      "The value of the option `1` is not Automatic, Infinity or a machine-sized real or integer.";

  /**
   * The template of <code>NIntegrate::reg</code>; the <code>General::reg</code> of
   * {@link #MESSAGES} has another text.
   */
  public static final String NINTEGRATE_REG =
      "The region `1` cannot be integrated over in the variables `2`.";

  /** The template of <code>Covariance::vctmat</code> and of <code>Correlation::vctmat</code>. */
  public static final String COVARIANCE_VCTMAT =
      "The arguments to `1` are not a pair of vectors or a pair of matrices of equal length.";

  /** The template of <code>DayPlus::nint</code>. */
  public static final String DAYPLUS_NINT =
      "Invalid day increment specification `1`; value must be an integer.";

  /** The template of <code>RotationMatrix::inpf</code>. */
  public static final String ROTATIONMATRIX_INPF =
      "`1` is not a scalar or a list of two vectors.";

  /** The template of <code>Circumsphere::spec</code>. */
  public static final String CIRCUMSPHERE_SPEC =
      "`1` is not a valid Circumsphere specification.";

  /** The template of <code>BaseDecode::decfail</code>. */
  public static final String BASEDECODE_DECFAIL =
      "Failed to decode `1` as `2`.";

  /** The template of <code>LogicalExpand::elist</code>. */
  public static final String LOGICALEXPAND_ELIST =
      "List encountered during logical expansion of `1`.";

  /** The template of <code>SequenceReplace::reps</code>. */
  public static final String SEQUENCEREPLACE_REPS =
      "`1` is neither a rule nor a list of replacement rules, and so cannot be used for replacing.";

  /** The template of <code>SequenceReplace::lstpat</code>. */
  public static final String SEQUENCEREPLACE_LSTPAT =
      "List or pattern matching a list expected for the left-hand side of the rules.";

  /**
   * Contains pairwise an error or warning messages shortcut and the corresponding message template
   * printed for that shortcut.
   */
  private static final String[] MESSAGES = { //
      "accbd", "Requested accuracy `1` is not a real number within the allowable range.", //
      "accg", "Value of option `1` is not Automatic or a machine-sized integer.", //
      "affind", "`1` should be a list of `2` or more affinely independent points.", //
      "aord", "Approximation order specification `1` should be a positive integer.", //
      "agpginf",
      "Both Accuracy and Precision goals are sufficiently large to allow effectively zero tolerance. The numerical algorithm cannot solve the problem exactly.", //
      "aggspec", "`1` is not a known aggregator.", //
      "arity", "Invalid arity specification `1`.", //
      "arities", "Invalid list of arity specifications `1`.", //
      "ohp",
      "Overhang parameters in `1` must be nonzero machine-sized integers or lists of nonzero machine-sized integers.", //
      "seqtake",
      "Not all elements were found when attempting to take the sequence `1` from `2`, which has length `3`.", //
      "argillegal", "Illegal arguments: \"`1`\" in `2`", //
      "argl",
      "`1` should be a real number or a list of non-negative numbers that has the same length as `2`.", //
      "argb", "`1` called with `2` arguments; between `3` and `4` arguments are expected.", //
      "argct", "`1` called with `2` arguments. `3`", //
      "argctu", "`1` called with 1 argument.", //
      "argm", "`1` called with `2` arguments; `3` or more arguments are expected.", //
      "argr", "`1` called with 1 argument; `2` arguments are expected.", //
      "argrx", "`1` called with `2` arguments; `3` arguments are expected.", //
      "argx", "`1` called with `2` arguments; 1 argument is expected.", //
      "sysname", "`1` is not a known SystemOption.", //
      "args", "`1` called with invalid parameters.", //
      "arg3", "The third argument to `1` should be a list of three elements or a rule.", //
      "argt", "`1` called with `2` arguments; `3` or `4` arguments are expected.", //
      "array",
      "The array dimensions `1` given in position 2 of `2` should be a list of non-negative "
          + "machine-sized integers giving the dimensions for the result.", //
      "arrayerr", "`1` must be a valid array.", //
      "arr", "First argument `1` to `2` should be an array.", //
      "adimsp",
      "The specified array dimension `1` should be a positive machine integer, Inherited or a "
          + "list of such elements.", //
      "argtu", "`1` called with 1 argument; `2` or `3` arguments are expected.", //
      "argmu", "`1` called with 1 argument; `2` or more arguments are expected.", //
      "argbu", "`1` called with 1 argument; between `2` and `3` arguments are expected.", //
      "argtype",
      "Arguments `1` and `2` of `3` should be either non-negative integers or one-character strings.", //
      "arg1", "The first argument `1` is expected to be `2`.", //
      "arg2", "Cannot divide sides of an equation or inequality by 0.", //
      "arg2frac",
      "The second argument `1` is expected to be a non-negative number less than 0.5 or a list of two non-negative numbers that sum to less than 1.", //
      "asm", "The sum of angles `1` and `2` should be less than `3`.", //
      "achn",
      "The channel specification should be a machine-sized integer between 1 and `1`, a list of such numbers or All instead of `2`.", //
      "audio", "Expecting an audio object instead of `1`.", //
      "audioin",
      "The specified argument `1` should be an array of rank 1 or 2 with machine-sized numbers, or a Sound or Audio object.", //
      "audiofmt",
      "\"`1`\" is not an available format. Possible formats include \"List\", \"Association\" and \"RuleList\".", //
      "audiomprop", "`1` is not a known audio measurement property.", //
      "audiotest", "`1` is not a valid test.", //
      "audiotrime", "Trim specification `1` corresponds to empty audio.", //
      "astrobody", "`1` is not a supported celestial body in `2`.", //
      "astrocenter", "Value of option `1` -> `2` is not a position, a body name or Automatic.", //
      "astrocsys", "`1` is not a supported celestial system in `2`.", //
      "astrodms", "`1` in `2` is not a sexagesimal angle.", //
      "astroevent", "`1` is not a supported astronomical event in `2`.", //
      "astrofallback",
      "The date `1` is outside the range of the Orekit ephemerides; the lower accuracy algorithms of Meeus were used.", //
      "astroframe", "Value of option `1` -> `2` is not a usable reference frame.", //
      "astroloc", "`1` in `2` needs an observer location.", //
      "astromethod", "`1` is not a supported computation method in `2`.", //
      "astronotimpl", "`1` is not implemented.", //
      "astrophase", "`1` in `2` is not a supported Moon phase specification.", //
      "astroproj", "`1` is not a supported projection in `2`.", //
      "astroprop", "`1` is not a supported property in `2`.", //
      "astrostar", "`1` in `2` is not a star in the bundled catalogue.", //
      "astrostarprop", "`1` needs data which is not bundled: `2`.", //
      "astrorange", "Value of option `1` -> `2` is not an angle or Automatic.", //
      "astrorefalt",
      "Value of option ReferenceAltitude -> `1` in `2` is not Automatic, an angle, {angle,limb}, \"Civil\", \"Nautical\" or \"Astronomical\".", //
      "astrotimesys", "`1` is not a supported time system in `2`.", //
      "astrotle", "`1` is not a valid two-line element set: `2`", //
      "astrotimetype", "`1` is not a supported sidereal time type in `2`.", //
      "astrotimezone", "`1` in `2` is not a time zone offset or an IANA time zone name.", //
      "attnf", "`1` is not a known attribute.", //
      "bass", "`1` is not a well-formed assumption.", //
      "base", "Requested base `1` in `2` should be between 2 and `3`.", //
      "badmtd", "`1` is not a known value of the option Method.", //
      "reg", "`1` is not a correctly specified region.", //
      "dupv", "Duplicate variable `1` found in `2`.", //
      "moptxn", "The option `1` of the method `2` is not one of `3`.", //
      "nprf", "The PerformanceGoal option specification `1` is not supported.", //
      "nsr", "`1` is not a valid specification of an integration strategy or rule.", //
      "bbrac",
      "`1` is only applicable to univariate real functions and requires two real starting values that bracket the root.", //
      "bdmtd",
      "Value of option `1` is not Automatic, SymbolDefinitionsPresent, OwnValuesPresent or TrialEvaluation.", //
      "nup", "`1` is not a univariate polynomial.", //
      "nuniv", "`1` and `2` are not univariate polynomials in the same variable.", //
      "nprimemod", "Modulus `1` is not prime.", //
      "polyx", "`1` is not a polynomial with exact coefficients.", //
      "novars", "No variables specified in `1`.", //
      "bform", "`1` is not a valid Boolean expression form specification.", //
      "bddom", "Value `1` of the domain argument should be `2` or `3`.", //
      "ngran", "`1` is not a recognized date granularity specification.", //
      "dtype", "Unrecognized day type specification `1`.", //
      "ntsprt",
      "One or more data points are not in support of the process or distribution `1`.", //
      "insffdt",
      "There is insufficient data to proceed with the computation. The data must contain at least `1` elements.", //
      "ntdist", "The value `1` is not a recognized distribution.", //
      "bdmap", "`1` does not define a coordinate mapping in `2` dimensions.", //
      "nocoord", "`1` is not a nonempty list of valid variables.", //
      "repvars", "Domain variables `1` and target variables `2` cannot have common names.", //
      "ndimt", "`1` has dimensions `2` and is therefore not a tensor in `3`-dimensional space.", //
      "bdmtrc", "`1` does not define a metric in `2` dimensions.", //
      "bdsmtd", "Method `1` for solution stage `2` is not one of `3`.", //
      "bioaa", "`1` is not a letter of the sequence alphabet.", //
      "biocirc", "A sequence of type `1` cannot be made circular.", //
      "biogap", "`1` is not a valid GapPenalty value.", //
      "biogtt", "`1` is not a known genetic code translation table.", //
      "biojoin", "Matching types are needed for `1` but received `2`.", //
      "biomatrix", "`1` is not a known similarity matrix.", //
      "biomax", "The result has more than `1` elements; increase the option `2`.", //
      "biomethod", "`1` is not a known alignment Method.", //
      "bionuc", "`1` is not a nucleotide sequence.", //
      "bioop", "`1` is not a known BioSequenceModify operation.", //
      "biopept", "`1` is not a peptide sequence.", //
      "biorules", "`1` is not a valid SimilarityRules value.", //
      "biomap", "`1` is no mapping between the polymer chains of two biomolecules.", //
      "biopart", "`1` is not a part of the biomolecule.", //
      "bioprop", "`1` is not a known property of a biomolecule.", //
      "bioseq", "`1` is not a valid biomolecular sequence.", //
      "biostart", "The sequence `1` contains no start codon.", //
      "biotype", "`1` is not a known BioSequence type.", //
      "noalign", "The biomolecules have no polymer chains of the same kind to align.", //
      "nofold", "The structure of `1` cannot be predicted.", //
      "nostruct", "The structure `1` is not available; use File to read it from a PDB or mmCIF file.", //
      "pdblimit", "The biomolecule does not fit into the PDB format; use MMCIFString instead.", //
      "strucfmt", "The text is not a structure in the PDB or mmCIF format.", //
      "DroppedBases", "The incomplete codon `1` at the end is not translated.", //
      "InvalidBondAndOptionSpecification",
      "`1` is not a list of bonds {i,j} between two positions of the sequence.", //
      "LossyGeneralization",
      "The codon `1` codes for several amino acids and is translated to X; use BioSequenceInstances for exact results.", //
      "chem3d", "Cannot generate 3D coordinates for `1`.", //
      "chembal", "Cannot balance the reaction `1`.", //
      "chemfmt", "`1` is not a known chemical format.", //
      "chemmod", "`1` is not a known MoleculeModify operation.", //
      "chemsmarts", "`1` is not a valid SMARTS pattern.", //
      "chtype", "`1` is not a valid file or URL specification.", //
      "elemdent", "`1` does not name a chemical element or a class of elements.", //
      "elemdprop", "`1` is not a known ElementData property.", //
      "elmntav", "\"`1`\" is not an available property.", //
      "elmntavl", "\"`1`\" is not an available element. Possible elements include `2`.", //
      "elmntavs", "\"`1`\" is not an available property. Did you mean \"`2`\" instead?", //
      "elemdrepl", "The ElementData property `1` was replaced by `2`.", //
      "bdpt", "Evaluation point `1` is not a valid set of polar or hyperspherical coordinates.", //
      "bdlag",
      "The lag specification `1` should be a symbol, an integer with magnitude less than the length of the data or a range specification indicating such integers.", //
      "bdmdl", "`1` is not a valid model specification. Models can be specified through color directive patterns.", //
      "bdrad", "`1` is not a valid neighborhood range specification.", //
      "bset",
      "The second argument `1` of Element should be one of: Primes, Integers, Rationals, Algebraics, Reals, Complexes or Booleans.", //
      "bfun", "`1` is not a boolean-valued pure function.", //
      "bldim", "The arguments `1` and `2` do not have compatible dimensions.", //
      "bdeg", "The degree `1` should be an integer between 1 and $MaxRootDegree.", //
      "blnotn", "The value of the argument `1` in position `2` is not a number.", //
      "bins", "The bin specification `1` is invalid for the given data.", //
      "bnadis", "The function `1` does not currently support traversal of NumericArray objects. "
          + "Consider using Normal to convert NumericArray objects to normal expressions.", //
      "bmod", "Modulus `1` must be an integer or an irreducible univariate polynomial.", //
      "cadop", "`1` is not a valid CylindricalDecomposition output specification.", //
      "newls",
      "The function `1` does not give a list of the same length when applied to list `2`.", //
      "nrtpi",
      "`1` is not a logical formula consisting of polynomial equations and inequalities in `2` with rational number coefficients.", //
      "nsinv", "Expecting a non-negative real number or Automatic instead of `1`.", //
      "facim", "Factoring noninteger polynomials with respect to a modulus is not implemented.", //
      "mext", "Conflicting option setting. If Modulus is not 0, then Extension should be None.", //
      "boxfmt", "`1` in `2` is not a box formatting type. A box formatting type is any member of $BoxForms.", //
      "bprm",
      "The parameters of distribution `1` are not valid. Use DistributionParameterAssumptions to obtain the parameter assumptions.", //
      "bdomv", "Warning: `1` is not a valid domain specification. Assuming it is a variable to eliminate.", //
      "cdelay",
      "The method currently implemented for delay differential equations does not support delays that depend directly on the time variable or dependent variables.", //
      "avars", "Warning: assumptions that involve the variables `1` are ignored.", //
      "bvnc", "The boundary value problem could not be solved by shooting from `1`.", //
      "bvls",
      "Unable to resolve the conditions derived from the given boundary conditions. It is possible there is no solution for the given boundary value problem.", //
      "bspec", "`1` is not a valid `2` specification.", //
      "bvfail", "For some branches of the general solution, unable to solve for the conditions", //
      "boolf", "`1` must be a Boolean function.", //
      "bvnul",
      "For some branches of the general solution, the given boundary conditions lead to an empty solution.", //
      "cas", "Warning: contradictory assumption(s) `1` encountered.", //
      "fas", "Warning: one or more assumptions evaluated to False.", //
      "cfco",
      "Value of option CompilationOptions -> `1` should be Automatic, a rule or a list of rules.", //
      "cfct", "The number of arguments `1` does not match the length `2` of the argument template.", //
      "cfn", "Numerical error encountered, proceeding with uncompiled evaluation.", //
      "cfnv", "CompiledFunction object is invalid and cannot be used.", //
      "cfrec", "The compiled function `1` calls itself; the call is not expanded.", //
      "cfro",
      "Value of option RuntimeOptions -> `1` should be Automatic, \"Speed\", \"Quality\", a rule or a list of rules.", //
      "cfsa", "Argument `1` at position `2` should be a machine-size `3`.", //
      "cfta", "Argument `1` at position `2` should be a rank `3` tensor of machine-size `4`.", //
      "cfdrop", "`1` cannot be applied to one sample by `2` and was ignored.", //
      "cfeval", "The ColorFunction of `1` did not evaluate to a color; using the default coloring.", //
      "cfname", "`1` is not a known color gradient for `2`; using the default coloring.", //
      "cfshade", "`1` is not a known shading scheme for `2`; using Automatic.", //
      "cfun",
      "The value of the option ColorFunction -> `1` is not a valid color function or a gradient ColorData entity.", //
      "coeff",
      "Expecting a pair of nonempty vectors with the first element of the first vector being nonzero or a discrete TransferFunctionModel object instead of `1`.", //
      "winsize", "The window size `1` and filter length `2` do not match.", //
      "shrpnscale",
      "The sharpness scale `1` has to be smaller than or equal to the first scale parameter `2`.", //
      "thrshscale",
      "The threshold scale `1` has to be smaller than or equal to the first scale parameter `2`.", //
      "factor",
      "`1` is not a positive machine integer or a vector of such numbers of length `2`.", //
      "phase",
      "`1` is not a positive machine integer not larger than a corresponding factor or a vector of such numbers of length `2`.", //
      "valarr", "`1` is not a machine-sized real number.", //
      "arrdata",
      "Expecting an image, a sound, audio or a nonempty array instead of `1`.", //
      "scale", "The scale `1` at position `2` should be a non-negative real number.", //
      "minpts",
      "The \"Point\" scheme requires at least two samples per dimension.", //
      "cntd",
      "Cannot compute the response of a continuous-time system `1` to a discrete input sequence `2`. Either discretize the system or construct a continuous signal.", //
      "method",
      "The method `1` is not \"ZeroOrderHold\", \"FirstOrderHold\", \"ForwardRectangularRule\", \"BackwardRectangularRule\", \"BilinearTransform\", \"ZeroPoleMapping\" or Automatic.", //
      "spec", "`1` is not a valid filter specification.", //
      "coef", "The first argument `1` of `2` should be a non-empty list of positive integers.", //
      "colconv", "`1` should be one of RGBColor, Hue, CMYKColor or GrayLevel.", //
      "color", "`1` is not a valid color or gray-level specification.", //
      "comp", "`1` and `2` in Composition have incompatible dimensions.", //
      "compat", "`1` and `2` are incompatible units", //
      "condp", "Pattern `1` appears on the right-hand-side of condition `2`.", //
      "corrupt", "Compressed data `1` is corrupt and does not represent an expression.", //
      "crs",
      "Warning: the column element `1` and row element `2` at positions `3` and `4` are not the same. Using column element.", //
      "cxlist", "`1` is not a list of valid context names.", //
      "cxt", "`1` is not a valid context name.", //
      "ctnc", "The constraint `1` is not convex.", //
      "cvmit", "Failed to converge to the requested accuracy or precision within `1` iterations.", //
      "jsing",
      "Encountered a singular Jacobian at the point `1` = `2`. Try perturbing the initial point(s).", //
      "lstol",
      "The line search decreased the step size to within the tolerance but was unable to find a sufficient decrease in the residual.", //
      "date", "Expression `1` cannot be interpreted as a date specification.", //
      "datum", "No direct transformation between datums `1` and `2` is available.", //
      "decfail", "The key does not decrypt the encrypted object.", //
      "delaysm",
      "The system contains time delays. An exact simulation is not possible; try simulating over a time span.", //
      "der", "The derivative of `1` with respect to the variable `2` is zero.", //
      "deg", "`1` has fewer than `2` root(s) as a polynomial in `3`.", //
      "depth",
      "The array depth of the expression at position `1` of `2` must be at least equal to the specified rank `3`.", //
      "depthratios", "Requested ratios `1` exceeds the array depth `2`, of the input.", //
      "fracspec", "The fraction specification `1` should be a number between 0 and 1.", //
      "depthdiff", "Requested differences `1` exceeds the array depth, `2`, of the input.", //
      "deqn", "Equation or list of equations expected instead of `1` in the first argument `2`.", //
      "degden",
      "The function `1` has a pole of order `2` at `3` that is greater than the requested degree "
          + "of the denominator.", //
      "degnum",
      "The function `1` has a zero of order `2` at `3` that is greater than the requested degree "
          + "of the numerator.", //
      "dimb", "Dimension specification `1` should be a positive integer.", //
      "dimm",
      "A map between `1` and `2` requires a dimension specification or an evaluation point.", //
      "dimss", "`1` is not a valid dimension specification for `2`.", //
      "regdims",
      "Boolean operations involving regions `1` and `2` with different embedding dimensions are not well defined.", //
      "dims",
      "The dimension `1` of the first argument is not the same as the number of binning specifications `2`.", //
      "diagnl",
      "Level rearrangement `1` would require collapsing dimensions of unequal lengths.", //
      "div", "Sum does not converge.", //
      "divz", "The argument `1` in `2` should be nonzero.", //
      "digit", "Digit at position `1` in `2` is too large to be used in base `3`.", //
      "dlim", "The limit point `1` in `2` should be Infinity or -Infinity.", //
      "dmtch", "The dimensions of `1` and `2` do not match.", //
      "dmval",
      "Input value `1` lies outside the range of data in the interpolating function. Extrapolation will be used.",
      "dotdim",
      "Dot contraction of `1` and `2` is invalid because dimensions `3` and `4` are incompatible.",
      "dotsh", "Tensors `1` and `2` have incompatible shapes.", //
      "dpvar", "The variable `1` has been specified more than once.", //
      "domss", "`1` is not a valid domain specification for `2`.", //
      "drop", "Cannot drop positions `1` through `2` in `3`.", //
      "dsdelim", "The delimiter specification is not valid.", //
      "dspar", "`1` cannot be used as a parameter.", //
      "dsvar", "`1` cannot be used as a variable.", //
      "dsdims", "The data has dimensions `1` which `2` does not allow.", //
      "dstype", "`1` is not a known type of data structure.", //
      "dstlms",
      "The requested number of elements `1` is greater than the number of distinct elements `2`. Only `2` elements will be returned.", //
      "dup", "Duplicate local variable `1` found in local variable specification `2`.", //
      "durinv", "Expecting an audio or sound object instead of `1`.", //
      "dvar",
      "Multiple derivative specifier `1` does not have the form {variable, n} where n is a symbolic expression or a non-negative integer.", //
      "dvnoarg", "The function `1` appears with no arguments.", //
      "effect", "`1` is not a known image effect.", //
      "empt", "Argument `1` should be a non-empty list.", //
      "eqf", "`1` is not a well-formed equation.", //
      "eqin", "`1` should be an equation or inequality.", //
      "eqineq",
      "Constraints in `1` are not all equality or inequality constraints. Constraints with Unequal(!=) are not supported.", //
      "eqn", "`1` is not an equation.", //
      "error", "`1`", // without terminating '.'
      "estmd", "Unable to estimate a reference distribution from the data.", //
      "exact", "Argument `1` is not an exact number.", //
      "exdims", "The dimensions cannot be determined from the position `1`.", //
      "experimental", "Experimental implementation (search in Github issues for identifier `1`).",
      "fdimc",
      "When parameter values satisfy the condition `1`, the solution set contains a"
          + " full-dimensional component; use Reduce for complete solution information.", //
      "fulldim",
      "The solution set contains a full-dimensional component; use Reduce for complete solution"
          + " information.", //
      "fdup", "Duplicate parameter `1` found in `2`.", //
      "fdguess", "Form of start specification `1` supports only one start value for a variable.",
      "fdss", "Search specification `1` should be a list with 1 to 3 elements.", //
      "fdssnv", "Search specification `1` without variables should be a list with 1 to 5 elements.", //
      "femdmval", "Input value `1` lies outside the range of data in the interpolating function.", //
      "fftl", "Argument `1` is not a non-empty list or rectangular array of numeric quantities.", //
      "filetype",
      "`1` is not a known file dialog type. Use \"Open\", \"OpenList\", \"Save\" or \"Directory\".", //
      "fnand", "The function `1` is not analytic or defined at `2`.", //
      "fnumx", "The value `1` did not evaluate to a sufficiently precise finite number.", //
      "fname", "`1` is not a valid file name.", //
      "nvenv", "`1` is not a valid environment variable specification.", //
      "noent", "`1` is not an entity.", //
      "noin", "Permutation `1` does not belong to the group.", //
      "dirne", "Directory `1` is not empty.", //
      "eexist", "`1` already exists.", //
      "stmrng",
      "Cannot set the position of stream `1` to `2`: the stream has fewer characters.", //
      "nvintv", "First argument `1` is not a valid specification of a time interval.", //
      "nfprserr", "The XML text cannot be parsed: `1`", //
      "fmterr", "Cannot import data as `1` format.", //
      "fmtpars", "Cannot read the data as `1` format: `2`", //
      "omform", "`1` has no OpenMath form.", //
      "rdfnode", "`1` is not a valid node of an RDF graph.", //
      "rdfstore", "`1` is not a valid RDF store.", //
      "rdfwrite", "The graph cannot be written: `1`", //
      "sparqlform", "`1` has no SPARQL form.", //
      "sparqlsyn", "The SPARQL text cannot be parsed: `1`", //
      "sparqlerr", "The query cannot be evaluated: `1`", //
      "expfmt", "Cannot export data as `1` format.", //
      "fsandbox", "Cannot open `1`: the path is outside this session's directory.", //
      "cdir", "Cannot set current directory to `1`.", //
      "dtop", "Directory stack is empty.", //
      "filex", "Cannot overwrite existing file `1`.", //
      "nffil", "File not found during `1`.", //
      "fdnfnd", "Directory or file `1` not found.", //
      "badfile", "The specified argument, `1`, should be a valid string or File object.", //
      "nodir", "Directory `1` not found.", //
      "fitc", "The number of coordinates (`1`) is not equal to the number of variables (`2`).", //
      "fitm",
      "Unable to solve for the fit parameters; the design matrix or the response vector `1` is nonrectangular or non-numerical.", //
      "flpar", "Parameter specification `1` in `2` should be a symbol or a list of symbols.", //
      "flrl",
      "Level `1` specified in `2` exceeds the levels, `3`, which can be flattened together in `4`.", //
      "fttype", "The transform type `1` should be 1, 2, 3 or 4.", //
      "gcomb", "Could not combine the graphics objects in `1`.", //
      "fpct", "Too many parameters in `1` to be filled from `2`.", //
      "fdin",
      "The form of start specification `1` in `2` is inconsistent with other start specifications.", //
      "fnsym", "First argument in `1` is not a symbol or a string naming a symbol.", //
      "geoell", "`1` is not a known reference ellipsoid.", //
      "geonear1",
      "`1` is not a valid entity type pattern, a valid list of locations or a valid list of rules.", //
      "geoprop", "`1` is not a known property of the reference ellipsoid `2`.", //
      "gpts1", "Data value `1` must be a list of at least 3 points in 3D.", //
      "grp", "`1` is not a valid group.", //
      "gtype", "`1` is not a type of graphics.", //
      "gmeth2",
      "The value of the option Method -> `1` should be Automatic, \"Buchberger\" or \"GroebnerWalk\".", //
      "jdtp", "Argument `1` is not a recognized Julian date variant.", //
      "juliantype", "`1` is not a known Julian date type.", //
      "hbins",
      "The bin specification `1` cannot be used to determine either how many or which bins to use.", //
      "hdiv", "`1` does not exist. Arguments  are not consistent.", //
      "hspec",
      "The height specification `1` is not one of the named height functions or a function that can be used to compute the heights for each bin.", //
      "ilevels", "`1` is not a valid contour specification.", //
      "eigcnv", "The iteration for the eigenvalues of the matrix `1` did not converge.", //
      "eitr", "The iterator `1` should correspond to a nonempty set of numbers.", //
      "hdmpow2", "The order `1` in `2` is restricted to a power of 2.", //
      "heads", "Heads `1` and `2` at positions `3` and `4` are expected to be the same.", //
      "heads2", "Heads `1` and `2` at positions `3` and `4` are expected to be the same.", //
      "herm", "The matrix `1` is not hermitian or real and symmetric.", //
      "fac",
      "In `1` there are at least 21 distinct elements in the input list, and the requested permutation lengths include one that is at least 21. The result cannot be computed because it has length at least 21 factorial, which is not a machine integer.", //
      "len",
      "`1` cannot be computed because its length is `2`, which is not a machine integer.", //
      "toobig", "Insufficient memory available to evaluate `1`.", //
      "initn",
      "The initial condition specification `1` should be of the form aspec, {aspec, bspec} or {{{aspec1, off1}, {aspec2, off2},... {aspecn, offn}}, bspec} (n > 0). Each aspec must be a nonempty rank `3` array whose elements at level `3` are integers i in the range 0 <= i <= `2`.", //
      "invn",
      "Value `1` of key \"Neighborhood\" should be an array of non-negative machine integers, \"Moore\", \"VonNeumann\" or a size of a \"Moore\" or \"VonNeumann\" neighborhood.", //
      "keytm",
      "Expecting only one of the keys \"RuleNumber\", \"TotalisticCode\", \"OuterTotalisticCode\", \"GrowthCases\", \"GrowthSurvivalCases\", or \"GrowthDecayCases\" in rule specification `1`.", //
      "invgc",
      "Value `1` of key `2` should be an empty list or a list of distinct non-negative integers.", //
      "invgsc",
      "Value `1` of key `2` should be a list of two elements, with each element an empty list or a list of distinct non-negative integers. The second element can also be All.", //
      "nbrsize",
      "Value `1` of key `2` should be a list of distinct positive integers smaller than or equal to `3`.", //
      "rsize",
      "The specified rule number `1` is greater than the largest possible rule number (`2`).", //
      "npdef", "The matrix `1` is not positive definite.", //
      "rmeth",
      "The value of the option Method -> `1` should be Cholesky, Multifrontal, Krylov, CofactorExpansion, OneStepRowReduction, DivisionFreeRowReduction, Direct, IterativeRefinement, Banded or Automatic.", //
      "bdnmt",
      "The method \"Banded\" accepts only matrices with elements that are machine-real or machine-complex numbers.", //
      "bdom", "Domain specification `1` should be Reals or Complexes.", //
      "invloc", "`1` is not a valid location specification.", //
      "invprp",
      "The argument `1` is not a valid property. Specify \"Properties\" to obtain a list of valid properties.", //
      "hshtype", "`1` is not a known type of hash.", //
      "invdtm", "Unknown geodetic datum `1`.", //
      "invd", "The arguments `1` and `2` in `3` have incompatible dimensions.", //
      "invhash", "`1` is not a valid Hash specification.", //
      "ibase", "Base `1` is not an integer greater than `2`.", //
      "imxrds",
      "The mixed radix specification `1` must contain a list of positive machine integers.", //
      "idim", "`1` and `2` must have the same length.", //
      "idir", "Direction vector `1` has zero magnitude.", //
      "idiv", "Integral of `1` does not converge on `2`.", //
      "incs", "The set of solutions may not be complete: only the real solutions are proved.", //
      "incr",
      "The set of solutions may not be complete: a bounded part of the real line was searched.", //
      "ifun", "Inverse functions are being used. Values may be lost for multivalued inverses.", //
      "ilsmn",
      "Single or list of non-negative machine-sized integers expected at position `1` of `2`.", //
      "iseq", "Invalid sequence specification `1` for an expression of length `2`.", //
      "ilsmp",
      "Single or list of positive machine-sized integers expected at position `1` of `2`.", //
      "ilsmp2", "Single or list of machine-sized integers expected at position `1` of `2`.", //
      "ilsnn", "Single or list of non-negative integers expected at position `1`.", //
      "imginv", "Expecting an image or graphics instead of `1`.", //
      "incmp", "The arguments `1` and `2` in `3` are incompatible.", //
      "inex",
      "Reduce was unable to solve the system with inexact coefficients or the system obtained by direct rationalization of inexact numbers present in the system. Since many of the methods used by Reduce require exact input, providing Reduce with an exact version of the system may help.", //
      "incom",
      "Length `1` of dimension `2` in `3` is incommensurate with length `4` of dimension `5` in `6`.", //
      "ilim", "Invalid integration variable or limit(s) in `1`.", //
      "imgcs", "`1` is not a valid setting for ColorSpace.", //
      "imgcsc", "ColorSpace -> `1` cannot read image data with `2` channels.", //
      "imgarray",
      "The specified argument `1` should be an array of rank 3 or 4 with machine-sized numbers or a list of images of consistent dimension and color space.", //
      "imgtype", "`1` is not a valid image type; Bit, Byte, Bit16, Real32 or Real64 expected.", //
      "inclen",
      "The start and end positions and the spacing between riffled elements given in `1` cannot be satisfied for the input list of length `2`.", //
      "inc", "`1` is not a recognized calendar increment specification for DatePlus.", //
      "incomp", "Expressions `1` and `2` have incompatible shapes.", //
      "incompCF", "Warning: `1` terminated before `2` terms.", //
      "incpt", "incompatible elements in `1` cannot be joined.", //
      "indet", "Indeterminate expression `1` encountered.", //
      "ind", "The index `1` is not a nonzero integer.", //
      "indep", "`1` does not exist for `2`.", //
      "indp", "There are duplicated abscissa points in `1`.", //
      "infeas",
      "There are no values of `1` for which the constraints `2` are satisfied and the objective function `3` is real valued.", //
      "ineq",
      "`1` called with `2` arguments; the number of arguments is expected to be an odd number >= 3.", //
      "infy", "Infinite expression `1` encountered.", //
      "inhr", "Requested order is too high; order has been reduced to `1`.", //
      "innf", "Non-negative integer or Infinity expected at position `1` in `2`.", //
      "innfup",
      "Non-negative integer, Infinity or valid UpTo specification expected instead of `1`.", //
      "inpf", "`1` is not a list of length 2 vectors.", //
      "ins", "Cannot insert at position `1` in `2`.", //
      "insuff", "Cannot take `1` element(s) from a list of length `2`.", //
      "int", "Integer expected at position `2` in `1`.", //
      "intg", "Integer greater than `1` expected at position `2` in `3`.", //
      "intjava", "Java int value greater equal `1` expected instead of `2`.", //
      "intlevel", "Level specification value greater equal `1` expected instead of `2`.", //
      "intnn", "Non-negative integer expected.", //
      "intnm", "Non-negative machine-sized integer expected at position `2` in `1`.", //
      "ipdup", "The abscissas are not distinct.", //
      "invans", "The provided answer is not supported by the comparison method of the assessment function.", //
      "incseqlen", "Length of sequence provided to port \"`1`\" is inconsistent with length of sequence provided to port \"`2`\".", //
      "ipnfm", "Positive machine-sized integer or Infinity expected at position `1` in `2`.", //
      "intm", "Machine-sized integer expected at position `2` in `1`.", //
      "intp", "Positive integer expected at position `2` in `1`.", //
      "invarg", "Expecting a real-valued numeric or Boolean vector or matrix instead of `1`.", //
      "data", "`1` is `2`.", //
      "freq", "`1` should be a non-negative real number or a vector of such numbers.", //
      "stdone", "Cannot compute the standard deviation of one element.", //
      "dtlnth", "The argument `1` at position `2` is expected to have length at least `3`.", //
      "zrvr", "The input data has zero variance. The statistic cannot be computed.", //
      "rctneqln", "The arguments to `1` are not a pair of vectors or matrices of equal length.", //
      "insffnt", "There is insufficient data to proceed with the computation.", //
      "intpm", "Positive machine-sized integer expected at position `2` in `1`.", //
      "filterlen", "A filter of length `1` is too long for `2` values.", //
      "intpoint", "`1` is expected to contain a list of lists of integers.", //
      "intpp", "Positive integer argument expected in `1`.", //
      "intrange", "Integer expected in range `1` to `2`.", //
      "intype", "Interpreter type specification `1` is invalid.", //
      "inumr",
      "The integrand `1` has evaluated to non-numerical values for all sampling points in the region with boundaries `2`.", //
      "exvar",
      "The system contains a nonconstant expression `1` independent of variables `2`.", //
      "rangedims",
      "The first argument `1` and the third argument `2` should be lists of equal length.", //
      "inv", "The argument `2`  in  `1`  is not a valid parameter.", //
      "nplanar", "`1` is not a planar graph.", //
      "ngen", "The generalized `1` is not implemented.", //
      "invvtx", "The argument `2` in `1` is not a valid vertex.", //
      "invcpts",
      "`1` should be a rectangular array of machine-sized real numbers of any depth, whose dimensions are greater than 1.", //
      "inv02", "The argument `2`  in  `1`  is not valid. 0 or 2 arguments expected.", //
      "datl", "Insufficient data length to perform wavelet decomposition using `1`.", //
      "exwave", "Exact computation is not supported for the wavelet `1`.", //
      "invcspec", "`1` is not a valid cost specification.", //
      "cwtsize",
      "The transform of `1` values in `2` scales has more than `3` coefficients.", //
      "vecdata", "`1` is not the wavelet data of a vector.", //
      "invcwd", "`1` is not a valid ContinuousWaveletData object.", //
      "invov", "`1` is not a valid octave and voice specification.", //
      "invdwd", "`1` is not a valid DiscreteWaveletData object.", //
      "invpad", "`1` is not a valid Padding setting.", //
      "invr", "The refinement level `1` is not a positive integer or too large for the data.", //
      "invtrans", "The data should come from a wavelet packet transform.", //
      "invtspec", "`1` is not a valid threshold specification.", //
      "invw", "`1` is not a valid wavelet.", //
      "invwind", "`1` is not a valid wavelet index specification.", //
      "mrank", "`1` is not the wavelet data of a matrix.", //
      "maxl",
      "The refinement specification `1` exceeds maximum allowable decomposition level `2`.", //
      "refine",
      "The refinement specification `1` must be Automatic, Full or a nonzero positive machine integer.", //
      "sfun",
      "An invalid function argument `1` was specified. The function argument must be of the form func[coeff,wind] and should return an array of the same dimension as the input array.", //
      "wconv", "Refinement equation failed to converge.", //
      "wlist", "Argument `1` should be a rectangular array of numbers of rank 1 or 2.", //
      "wlength2",
      "The partition size `1` should be smaller than or equal to the length of the input data.", //
      "invak", "The argument `1` is not a valid Association.", //
      "invcolor", "`1` is an invalid color specification.", //
      "invdt", "The argument is not a rule or a list of rules.", //
      "invdt2", "The argument `1` is not a rule or a list of rules.", //
      "invidx2", "Index `1` should be a machine sized integer between `2` and `3`.", //
      "invl", "The argument `1` is not a list.", //
      "invrl", "The argument `1` is not a valid Association or a list of rules.", //
      "invss", "`1` is not a valid StateSpaceModel object.", //
      "invsys", "`1` is not a valid TransferFunctionModel, StateSpaceModel, AffineStateSpaceModel or NonlinearStateSpaceModel.", //
      "invsys4", "`1` is not a valid TransferFunctionModel, StateSpaceModel, AffineStateSpaceModel or NonlinearStateSpaceModel.", //
      "invhttp", "`1`", //
      "invreq", "`1` is not a valid URL or HTTPRequest object.", //
      "invmeth", "The request method `1` cannot be sent.", //
      "iurl", "Could not connect to `1`.", //
      "exanexb",
      "The factorized exact matrix may generate an incorrect result for an inexact right-hand side. Either use the two-argument form of LinearSolve or use an approximate matrix in the one-argument form.", //
      "nocal", "`1` is not a recognized CalendarType specification.", //
      "nordol", "`1` and `2` cannot be compared because they are overlapping.", //
      "wsizei", "The parameter `1` does not match the value `2` inferred from the input.", //
      "checkcp",
      "Contract parameter specification `1` does not match that of the contract `2`.", //
      "checknumeric", "Parameters `1` cannot have non-numeric values.", //
      "checkretparam", "Check return parameters: `1`.", //
      "iopnf", "Value of option `1` should be a non-negative integer or Infinity.", //
      "ihist",
      "Conditions given at `1` = `2` will be interpreted as initial history functions for `1`/;`1`<=`2`.", //
      "iopnm",
      "The value of the option `1` -> `2` should be a non-negative machine-sized integer.", //
      "ioppf", "The value of the option `1` should be a positive integer or Infinity.", //
      "ioppfa",
      "The value of the option MaxIterations -> `1` should be a positive integer, Infinity or Automatic.", //
      "ipnf", "Positive integer or Infinity expected at position `1` in `2`.", //
      "iseqs", "Cannot take list `1` of sequence specifications at level `2` of `3`.", //
      "iterb", "Iterator `1` does not have appropriate bounds.", //
      "itform", "Argument `1` at position `2` does not have the correct form for an iterator.", //
      "itlim", "Iteration limit of `1` exceeded for `2`.", //
      "itlimpartial", "Iteration limit of `1` exceeded. Returning partial results.", //
      "itendless", "Endless iteration detected in `1` in evaluation loop.", //
      "intnz", "Nonzero integer expected at position `1` in `2`.", //
      "itraw", "Raw object `1` cannot be used as an iterator.", //
      "input",
      "Argument `1` at position `2` is not a 2 x 2 or larger numerical matrix of real values.", //
      "ivar", "`1` is not a valid variable.", //
      "jointype", "`1` is not a known join type. Use \"Inner\", \"Left\", \"Right\" or \"Outer\".", //
      "kval", "The value for the key `1` does not exist.", //
      "ldata", "`1` is not a valid dataset or a list of datasets.", //
      "ldir",
      "Value of `1` should be a number, Reals, Complexes, FromAbove, FromBelow, TwoSided or a list of these.", //
      "lend",
      "The argument at position `1` in `2` should be a vector of unsigned byte values or a Base64 encoded string.", //
      "length", "The vectors `1` and `2` have different lengths.", //
      "level", "Level specification `1` is not of the form n, {n} or {m, n}.", //
      "libload", "The function `1` was not loaded from the file `2`.", //
      "lim", "Limit specification `1` is not of the form x->x0.", //
      "precset",
      "Cannot set $MaxExtraPrecision to `1`; value must be a non-negative number or Infinity.", //
      "limset",
      "Cannot set `2` to `1`; value must be Infinity or an integer at least 20.", //
      "linobj",
      "The objective function `1` is not a numeric valued linear function of the variables `2`.", //
      "list", "List expected at position `1` in `2`.", //
      "list1", "The argument `1` is not a valid list of Associations or rules or lists of rules.", //
      "listofbigints", "List of Java BigInteger numbers expected in `1`.", //
      "listofints", "List of Java int numbers expected in `1`.", //
      "listoflongs", "List of Java long numbers expected in `1`.", //
      "listrp", "List or SparseArray or structured array expected at position `1` in `2`.", //
      "loc", "The location function `1` evaluated to a list.", //
      "loc2",
      "The location function `1` evaluated to a list for one or more of the columns.", //
      "locked", "Symbol `1` is locked.", //
      "lss", "Parameter `1` at position `2` in `3` is expected to be less than `4`.", //
      "lowlen", "Required length `1` is smaller than maximum `2` of support of `3`.", //
      "lrank", "Rank `1` is incompatible with group of order `2`.", //
      "lpbb", "The search for an integer solution stopped after `1` subproblems.", //
      "lpdom", "`1` is not a valid domain specification; Reals is used instead.", //
      "lpn", "`1` is not a list of numbers or pairs of numbers.", //
      "lpipp",
      "Warning: Method -> InteriorPoint specified for non-machine-precision problem. A machine-precision result will be given. If a non-machine-precision result is needed, set the option to Method -> Simplex.", //
      "lpsnf", "No solution can be found that satisfies the constraints.", //
      "lpsub", "This problem is unbounded.", //
      "lrgexp", "Exponent is out of bounds for function `1`.", //
      "lrwl", "The items for choice `1` should be a nonempty list or a rule weights -> choices.", //
      "lsa", "List or association expected instead of `1`.", //
      "lslc", "Coefficient matrix and target vector or matrix do not have the same dimensions.", //
      "lstpat", "List or pattern matching a list expected at position `1` in `2`.", //
      "ltype", "Legendre type `1` is expected to be 1, 2 or 3.", //
      "lvlist", "Local variable specification `1` is not a List.", //
      "lvws", "Variable `1` in local variable specification `2` requires assigning a value", //
      "lvset",
      "Local variable specification `1` contains `2`, which is an assignment to `3`; only assignments to symbols are allowed.", //
      "lvsym",
      "Local variable specification `1` contains `2` which is not a symbol or an assignment to a symbol.", //
      "matrix", "Argument `1` at position `2` is not a non-empty rectangular matrix.", //
      "matsq", "Argument `1` at position `2` is not a non-empty square matrix.", //
      "maxrts", "The value `1` of the `2` options is not a positive integer, Infinity or Automatic", //
      "maxorder", "The order `1` is larger than the largest order `2` that is computed.", //
      "maxp",
      "The integral failed to converge after `1` integrand evaluations. NIntegrate obtained `2` "
          + "and `3` for the integral and error estimates.", //
      "memlimit",
      "This computation has exceeded the memeory limit settings of this evaluation engines instance.", //
      "meprec", "Internal precision limit `1` reached while evaluating `2`.", //
      "mindet", "Input matrix contains an indeterminate entry.", //
      "mkinv",
      "Expecting either an image or graphics with dimensions `1` or a list of positions to specify markers instead of `2`.", //
      "minv", "The two arguments to `1` must be ordinary or Gaussian integers.", //
      "model", "Improper model specification.", //
      "moddata",
      "When interpolating data with a prime modulus p, values must be exact and valid modulo p.", //
      "modelrng", "Calculations for `1` are only valid between the years `2` and `3`.", //
      "modn", "The value of the option Modulus -> `1` should be an integer.", //
      "modp", "The value of the option `1` should be a prime number or zero.", //
      "mptd", "Object `1` at position {2,`2`} in `3` has only `4` of required `5` dimensions.", //
      "mseqs",
      "Sequence specification or a list of sequence specifications expected at position `1` in `2`.", //
      "nalph", "The alphabet `1` is not known or not available.", //
      "nargmp", "The argument `1` should be a matrix pair in the form {m, a}.", //
      "nargmp1",
      "The argument `1` should be a matrix pair in the form {m, a} or a matrix triple in the form {m, a, b}.", //
      "nas", "The argument `1` is not a string.", //
      "natt", "The `1` is not attained at any point satisfying the constraints.", //
      "ncsol", "Cannot compute a stabilizing solution to the matrix equation.", //
      "neard",
      "The default distance function does not give a real numeric distance when applied to the point pair `1` and `2`.", //
      "near1", "`1` is neither a list of real points nor a valid list of rules.", //
      "needsjdk",
      "For compiling functions, Symja needs to be executed on a Java Development Kit with javax.tools.JavaCompiler installed.", //
      "nconvss",
      "The argument `1` cannot be converted to a NumericArray of type `2` using method `3`", //
      "ncvb",
      "NIntegrate failed to converge to prescribed accuracy after `1` recursive bisections in `2` "
          + "near `3` = `4`. NIntegrate obtained `5` and `6` for the integral and error estimates.", //
      "ncvi", "NIntegrate failed to converge after `1` refinements in `2` in the region `3`.", //
      "nddc",
      "The system `1` contains a nonreal constant `2`. With the domain `3` specified, all constants should be real.", //
      "ndimv", "There is no `1`-dimensional `2` for the `3`-dimensional vector `4`.", //
      "ndims", "The arguments `1` and `2` have incorrect dimensions.", //
      "ndnco",
      "The number of constraints (`1`) (initial conditions) is not equal to the total differential order of the system plus the number of discrete variables (`2`).", //
      "ndnum", "Encountered non-numerical value for a derivative at `1` == `2`.", //
      "ndsolve",
      "The equations could not be solved for the highest derivatives of `1`.", //
      "ndsss",
      "Value of StartingStepSize -> `1` is not a positive real number or Automatic.", //
      "ndsvb",
      "There are multiple solution branches for the equations, but `1` will return only one. Use `2` to get all of the solution branches.", //
      "ntdvdae",
      "Cannot solve to find an explicit formula for the derivatives. `1` will try solving the system as differential-algebraic equations.", //
      "ndsz",
      "At `1` == `2`, step size is effectively zero; singularity or stiff system suspected.", //
      "nlim", "`1` = `2` is not a valid limit of integration.", //
      "nlpde",
      "Solution requested to a nonlinear partial differential equation. Trying to build a "
          + "complete integral.", //
      "neql", "Lists `1` and `2` have different lengths.", //
      "nint", "Argument `1` should be an integer value for `2`.", //
      "nlen", "The end conditions cannot be satisfied. A zero-length list will be returned.", //
      "nliter", "Non-list iterator `1` at position `2` does not evaluate to a real numeric value.", //
      "nlst", "The argument `1` is not an integer or a list of integers.", //
      "nninfseq", "Position `1` of `2` must be All, Infinity, nmax, {nmin}, {nmin, nmax} or {nmin, nmax, dn}, where nmin is a non-negative integer, nmax is a non-negative integer or Infinity, and dn is a nonzero integer.", //
      "nlnmt2",
      "The first argument is not a number or a vector, or the second argument is not a norm function that always returns a non-negative real number for any numeric argument.", // ",
      "nil", "unexpected NIL expression encountered.", //
      "ninv", "`1` is not invertible modulo `2`.", //
      "nmet", "Unable to find the domain with the available methods.", //
      "nmint", "`1` is not a machine-sized integer.", //
      "nmod", "`1` is not valid modulo `2`.", //
      "nmthd",
      "Warning: the value of the option Method -> `1` is not valid; use Method -> Automatic instead.", //
      "nmtx", "The first two levels of `1` cannot be transposed.", //
      "newdims", "Level rearrangement `1` does not specify destination for level `2`.", //
      "njnum", "The Jacobian is not a matrix of numbers at `1` = `2`.", //
      "nnegprm", "Parameter `1` at position `2` in `3` is expected to be non-negative.", //
      "intprm", "Parameter `1` at position `2` in `3` is expected to be an integer.", //
      "nnintprm",
      "Parameter `1` at position `2` in `3` is expected to be a non-negative integer.", //
      "nnum", "The function value `1` is not a number at `2` = `3`.", //
      "nlnum", "The function value `1` is not a list of numbers with dimensions `2` at `3` = `4`.", //
      "nnumeq",
      "`1` is expected to be a polynomial equation in the variable `2` with numeric coefficients.", //
      "nocrit", "Argument `1` is not a valid criterion.", //
      "nocatch", "Uncaught `1` returned to top level.", //
      "confirmnotag", "`1` has no tag or surrounding Enclose.", //
      "untagged",
      "The construction of the untagged exception from general expression `1` is not supported. Please provide some exception tag.", //
      "rsrvd",
      "Warning: the user-provided exception data with keys `1` will be ignored / overridden by the system.", //
      "invpars",
      "Symbol, string, or a (mixed) list of symbols and strings expected as the second (optional) argument, instead got `1`.", //
      "invargs",
      "Invalid arguments types. The first argument must be one of: All, a valid exception tag (string or symbol), or a list of valid tags, and the second optional argument must be a string, if present. The passed arguments were `1`.", //
      "invas", "The argument `1` is not a valid Association or rule.", //
      "asrtf", "Assertion `1` failed.", //
      "nolabel", "Label `1` not found.", //
      "tree", "Tree expected at position `1` in `2`.", //
      "struct",
      "`1` is not a valid expression structure. Valid structures include \"HeadTrees\", \"Heads\", \"Subexpressions\" and \"Atoms\".", //
      "nupi",
      "`1` is not a univariate polynomial function with integer coefficients of degree greater than 1.", //
      "nodim", "Invalid dimension specification `1`.", //
      "naqs", "`1` is not a quantified system of equations and inequalities.", //
      "nofirst", "`1` has zero length and no first element.", //
      "nofunc", "Function `1` not found enclosing `2`.", //
      "nofwd", "No enclosing For, While or Do found for `1`.", //
      "nopid", "No process with the process ID `1` was found.", //
      "noneg", "Argument `1` should be a real non-negative number.", //
      "nonegs", "Surd is not defined for even roots of negative values.", //
      "nolast", "`1` has zero length and no last element.", //
      "nomost", "Cannot take Most of expression `1` with length zero.", //
      "nomem",
      "The current computation was aborted because there was insufficient memory available to complete the computation.", //
      "nomthd", "There is no method `1` for `2` objects.", //
      "nojoin", "The datasets have no column in common to join on.", //
      "nonn1",
      "The arguments are expected to be vectors of equal length, and the number of arguments is expected to be 1 less than their length.", //
      "nonwkst", "The process is not weakly stationary.", //
      "nonunate",
      "The Boolean expression `1` is not positive unate. Use UnateQ to test if a Boolean expression is unate.", //
      "nonopt",
      "Options expected (instead of `1`) beyond position `2` in `3`. An option must be a rule or a list of rules.", //
      "negdom", "The lower domain boundary of `1` is negative.", //
      "nocont", "Context `1` was not created when Needs was evaluated.", //
      "noawt",
      "`1` needs AWT, which this runtime does not provide (a native image on macOS has none); use SVG output instead.", //
      "noopen", "Cannot open `1`.", //
      "readf", "`1` is not a valid format specification.", //
      "noopmon",
      "The optimization was solved by an algorithm that does not provide monitoring information. Choose a specific iterative method if this information is necessary.", //
      "nalg", "`1` is not an explicit algebraic number.", //
      "nnfel", "`1` does not belong to the algebraic number field generated by `2`.", //
      "noprime", "There are no primes in the specified interval.", //
      "noterms",
      "`1` does not have a terminating or periodic continued fraction expansion; specify an explicit number of terms to generate.", //
      "noprop", "`1` is not a valid property.", //
      "notprop",
      "`1` is not a known property or size specification for `2`. Use `2`(\"Properties\") for a list of properties.", //
      "nrom", "String `1` does not represent a valid roman numeral.", //
      "nord", "Invalid comparison with `1` attempted.", //
      "nord2", "Comparison of `1` and `2` is invalid.", //
      "ppts", "The value of the option PlotPoints -> `1` is not an integer >= 2.", //
      "nordq", "Invalid comparison of quantities `1` and `2` with incompatible units.", //
      "ltmat",
      "The matrix m = `1` is not a lower triangular matrix or cannot be converted to one. Use LowerTriangularMatrix(LowerTriangularize(m)) to just use the lower triangular entries.", //
      "maxiter",
      "Maximum number of iterations reached. Point may not actually be in the Mandelbrot set, but just extremely close.", //
      "npolys",
      "`1` and `2` should be polynomials with exact coefficients and the degree of `1` in `3` should not be less than the degree of `2` in `3`.", //
      "nform", "Argument `1` is not \"AllWords\", \"FirstWord\", \"LongWords\" or \"TitleCase\".", //
      "norel", "Expressions `1` and `2` cannot be related by a permutation.", //
      "norep", "Assignment on `2` for `1` not found.", //
      "norest", "Cannot take Rest of expression `1` with length zero.", //
      "normal", "Nonatomic expression expected at position `1` in `2`.", //
      "nosmat", "A structured diagonal matrix could not be constructed from `1`.", //
      "nosol", "Linear equation encountered that has no solution.", //
      "nostr", "`1` is not a string.", //
      "utmat",
      "The matrix m = `1` is not an upper triangular matrix or cannot be converted to one. Use UpperTriangularMatrix(UpperTriangularize(m)) to just use the upper triangular entries.", //
      "notinenc",
      "The character '`1`' (code point `2`) cannot be represented in character encoding `3`.", //
      "notstr", "The format type `1` is valid only for string input.", //
      "notstrbox",
      "`1` is not a string or a box. ToExpression can only interpret strings or boxes as input.", //
      "nosym", "`1` does not contain a symbol to attach a rule to.", //
      "notdata",
      "The first argument is not a vector or matrix or a list containing a design matrix and response vector.", //
      "notent",
      "`1` is not a known entity, class or tag for `2`. Use `2`[] for a list of entities.", //
      "notfound", "Specified terminator not found.", //
      "notunicode",
      "A character unicode, which should be a non-negative integer less than 1114112, is expected at position `2` in `1`.", //
      "noval", "Symbol `1` in part assignment does not have an immediate value.", //
      "npa", "The angle `1` should be a positive number less than `2`.", //
      "nplim", "Limit of product `1` is not a number.", //
      "npoly", "`1` is not a polynomial in `2`.", //
      "nps", "The triangle side `1` should be a positive number.", //
      "nquan",
      "The Quantile specification `1` should be a number or a list of numbers between `2` and `3`.",
      "notlm",
      "The objective function for the method LevenbergMarquardt must be in a least-squares form: Sum(f(i)[x]^2,{i,1,n}) or Sum(w(i)*f(i)[x]^2,{i,1,n}) with positive w(i).", //
      "nrlnum", "The function value `1` is not a list of real numbers with dimensions `2`.", //
      "nrnum", "The Function value `1` is not a real number at `2`=`3`.", //
      "nsol", "There are no points that satisfy the constraints `1`.", //
      "nresbc",
      "The integrand `1` does not appear to be analytic on the contour of radius `2` around `3`; a branch cut seems to cross it and the result is unreliable.", //
      "nrescnv",
      "Failed to converge to the requested accuracy on the contour of radius `1` around `2` after `3` sample points; the result may be inaccurate.", //
      "nresnum", "The integrand `1` could not be evaluated to a number on the contour around `2`.", //
      "nres", "Insufficient results generated to return the `1` term in `2`.", //
      "nresopt", "Value of option `1` -> `2` is not valid; the default value is used.", //
      "nslim", "Limit of summation `1` is not a number.", //
      "nser", "A simple series expansion for `1` could not be found.", //
      "nsmet", "The system cannot be solved with the methods available to `1`.", //
      "mineq", "Cannot use inequalities with option setting `1`.", //
      "nspecnl",
      "Rule specification `1` should be an integer, a List, a pure Boolean function, a String or an Association.", //
      "nsolc", "There are no points that satisfy the constraints.", //
      "nunipf", "`1` is not a univariate pure function.", //
      "nupr", "`1` is not a univariate polynomial with rational number coefficients.", //
      "nvarl", "`1` is not list of variables.", //
      "nvld", "The expression `1` is not a valid interval.", //
      "nvm", "The first Norm argument should be a scalar, vector or matrix.", //
      "nwargs",
      "Argument `2` in `1` is not of the form n, {m, n}, {n, Infinity} or All, where m and n are non-negative machine-sized integers.", //
      "obs", "`1` is obsolete. Switching to `2`.", //
      "oidiv",
      "The odd integrand `1` is being considered as zero over the specified region but may actually be divergent.", //
      "openx", "`1` is not open.", //
      "optb", "Optional object `1` in `2` is not a single blank.", //
      "optnf", "Option name `2` not found in defaults for `1`.", //
      "opttf", "Value of option `1` -> `2` should be True or False.", //
      "opttfa", "Value of option `1` -> `2` should be True, False or Automatic.", //
      "minmax", "MinRecursion (`1`) is greater than MaxRecursion (`2`).", //
      "moptx", "Method option `1` in `2` is not one of `3`.", //
      "measdur", "The total duration of beats `1` exceeds the allowed number of beats per measure `2`.", //
      "music", "Expecting a valid music object instead of `1`.", //
      "optx", "Unknown option `1` in `2`.", //
      "opsym", "Second argument in `1` should be a symbol or a list of symbols.", //
      "passc", "`1` is not a valid property association.", //
      "orekitdata", "The external Orekit data files are not available: `1`", //
      "overdet", "The system is overdetermined .", //
      "ovfl", "Overflow occurred in computation.", //
      "munfl",
      "`1` is too small to represent as a normalized machine number; precision may be lost.", //
      "ovls", "The value of the option `1` -> `2` must be True, False or All.", //
      "pad1", "Padding `1` for `2` is not a non-negative machine integer.", //
      "padlevel",
      "The padding specification `1` involves `2` levels; the list `3` has only `4` level.", //
      "pair", "Argument `1` is expected to be a pair, a list of pairs or an Interval object.", //
      "pairs", "The first argument `1` of `2` is not a list of pairs.", //
      "par", "Inappropriate parameter: `1`.", //
      "perfgoal", "Value of option PerformanceGoal -> `1` is not Automatic, \"Speed\" or \"Size\".", //
      "parinv", "Invalid image effect parameters given in `1`.", //
      "parmthd",
      "Value of option `1` -> `2` is not Automatic, \"CoarsestGrained\", \"FinestGrained\", \"EvaluationsPerKernel\" -> e or \"ItemsPerEvaluation\" -> m.", //
      "partd", "Part specification `1` is longer than depth of object.", //
      "partw", "Part `1` of `2` does not exist.", //
      "pcmiss", "The column part specification `1` includes columns that are not in the column keys.", //
      "rlist", "Data `1` cannot be converted to a Tabular object since it is not a list of rows that are all associations or lists of the same length.", //
      "patop", "Pattern `1` contains inappropriate optional object.", //
      "patvar", "First element in `1` is not a valid pattern name.", //
      "pcontr", "Contraction level `1` must be positive. ", //
      "ctdims", "Contraction levels `1` have different dimensions `2`.", //
      "lvrep", "Contraction `1` contains repeated levels.", //
      "lvreps", "Contractions `1` contain repeated levels.", //
      "lvrank", "Cannot contract level `1` because rank is `2`.", //
      "polym", "Modulus `1` is not a positive integer.", //
      "match",
      "`1` fails the matching condition for ArrayFlatten: the blocks at the same position `2` must have the same size in dimension `3`.", //
      "perm", "`1` is not a valid permutation.", //
      "perm2", "Entry `1` in `2` is out of bounds for a permutation of length `3`.", //
      "permlist", "Invalid permutation list `1`.", //
      "permspec", "Invalid permutation specification found at position `1` in `2`.", //
      "phy", "`1` is not physical.", //
      "pilist",
      "The arguments to `1` must be two lists of integers of identical length, with the second list only containing positive integers.", //
      "pint", "The value `1` in position `2` must be a non-negative machine sized integer.", //
      "pintprm", "Parameter `1` at position `2` in `3` is expected to be a positive integer.", //
      "plen", "`1` and `2` should have the same length.", //
      "svars", "Equations may not give solutions for all \"solve\" variables.", //
      "htdrng", "The `1` test is only valid for sample sizes between `2` and `3`.", //
      "plld", "Endpoints for `1` in `2` must have distinct machine-precision numerical values.", //
      "plldc",
      "Corners for `1` in `2` must have distinct machine-precision real and imaginary parts.", //
      "pllim", "Range specification `1` is not of the form {x, xmin, xmax}.", //
      "plln", "Limiting value `1` in `2` is not a machine-size real number.", //
      "playr",
      "The value of PlayRange -> `1` is not a list of two machine-sized real numbers.", //
      "pkspec1", "The expression `1` cannot be used as a part specification.", //
      "pmod",
      "The base and modulus arguments in `1` must be Gaussian integers and the power must be an integer or rational.", //
      "poly", "`1` is not a polynomial.", //
      "polyi", "`1` is not valid input for `2`.", //
      "polynomial", "Polynomial expected at position `1` in `2`.", //
      "posdefprm",
      "The value `1` at position `2` in `3` is expected to be a symmetric positive definite matrix", //
      "posdim",
      "The dimension parameter `1` is expected to be a positive integer or a list of positive integers.", //
      "pospoint", "`1` contains integers that are not positive.", //
      "posprm", "Parameter `1` at position `2` in `3` is expected to be positive.", //
      "posd",
      "The left-hand side of `1` in `2` is not a position or a pattern that will match the position of an element in an array with dimensions `3`.", //
      "posr", "The left hand side of `2` in `1` doesn't match an int-array of depth `3`.", //
      "post", "The threshold `1` should be positive.", //
      "ppnt", "The value `1` of argument `2`  must be a positive integer.", //
      "probprm",
      "Parameter `1` at position `2` in `3` is expected to be between 0 and 1 inclusive.", //
      "preal", "The parameter `1` should be real-valued.", //
      "precbd", "Requested precision `1` is not a machine-sized real number.", //
      "preclg",
      "Requested precision `1` is larger than $MaxPrecision. Using current $MaxPrecision of `2` instead. $MaxPrecision = Infinity specifies that any precision should be allowed.", //
      "precsm", "Requested precision `1` is smaller than `2`.", //
      "precg",
      "The value of the option `1` is not Automatic, Infinity or a positive machine-sized integer or real.", //
      "precw",
      "The precision of the argument function (`1`) is less than WorkingPrecision (`2`).", //
      "stop", "Further output of `1` will be suppressed during this calculation.", //
      "precgt", "Requested precision `1` is greater than `2`.", //
      "prng",
      "Value of option `1` is not All, Full, Automatic, a positive machine number, or an appropriate list of range specifications.",
      "psl",
      "Position specification `1` in `2` is not a machine sized integer or a list of machine-sized integers.", //
      "psl1", "Position specification `1` in `2` is not applicable.", //
      "pspec", "Part specification `1` is neither an integer nor a list of integer.", //
      "psv", "`1` is not a list of nonincreasing positive numbers.", //
      "pts", "`1` should be a nonempty list of points.", //
      "pvdim", "PrincipalValue can be used for one-dimensional integrals only.", //
      "pvrng",
      "Singular points must be specified in the integration range in order to use PrincipalValue.", //
      "mcell", "`1` is not a valid mesh cell specification.", //
      "ptype",
      "The second argument of Norm, `1`, should be a symbol, Infinity, or a number greater equal 1 for p-norms, or \"Frobenius\" for matrix norms.",
      "parm",
      "The parameters `1` in `2` should be given as a 2x2 matrix of real numbers {{a,b},{c,d}} or as a pair of real plot point parameters {a,b}.", //
      "range", "Range specification in `1` does not have appropriate bounds.", //
      "rapp", "Root approximation `1` is not a number.", //
      "invrt", "`1` is not equal to a root of `2`.", //
      "trsp", "Nonpolynomial root specification `1` is not a list with two elements.", //
      "ratnz",
      "`1` was unable to solve the system with inexact coefficients. The answer was obtained by solving a corresponding exact system and numericizing the result.", //
      "rbase", "Base `1` is not a real number greater than 1.", //
      "rank", "The rank `1` is not an integer between `2` and  `3`.", //
      "rankl", "The list `1` of dimensions `3` must have length `2`.", //
      "symm", "Invalid symmetry specification `1`.", //
      "symmval0", "The value of rule `1` must be zero by symmetry.", //
      "symmcomp", "Symmetry specification `1` is incompatible with expression `2`.", //
      "rctndm1",
      "The argument `1` at position `2` should be a rectangular array of real numbers with length greater than the dimension of the array or two such arrays with of equal dimension.",
      "rctndmln",
      "The argument `1` at position `2` should be a list containing two rectangular arrays of real numbers where each array has length greater than its dimension.", //
      "realnl", "`1` should be a real-valued point or list of points in dimension `2`.", //
      "realprm", "Parameter `1` at position `2` in `3` is expected to be real.", //
      "readn", "Invalid real number found when reading from `1`.", //
      "realx", "The value `1` is not a real number.", //
      "reclim2", "Recursion depth of `1` exceeded during evaluation of `2`.", //
      "rlpec", "`1` is expected to be a polynomial; an integer n > 1; a pair {n, taps}; or a triple {n, taps, f}.", //
      "rect", "Nonrectangular tensor encountered", //
      "rectn", "A rectangular array of real numbers is expected at position `1` in `2`.", //
      "rectt", "Rectangular array expected at position `1` in `2`.", //
      "reged",
      "The point `1` is at the edge of the search region `2` in coordinate `3` and the computed search direction points outside the region.", //
      "regp", "A correctly specified region expected at position `1` of `2`.", //
      "reppoint", "`1` contains repeated integers.", //
      "reps",
      "(`1`) is neither a list of replacement rules nor a valid dispatch table and cannot be used for replacing.", //
      "reqsigz",
      "Requested number precision is lower than number of digits shown; padding with zeros.", //
      "rnum", "`1` is not a valid root number.", //
      "rneg", "The specified rule number `1` should be non-negative.", //
      "rnkz", "A rank decomposition does not exist for a rank 0 matrix.", "root",
      "Unable to determine the appropriate root for the periodic continued fraction.", //
      "root2", "The equation `1` has no integer solutions.", //
      "rrlim", "Exiting after `1` scanned `2` times.", //
      "rspec",
      "Rotation specification `1` should be a machine-sized integer or list of machine-sized integers.", //
      "row", "Expecting images of the same height in one row.", //
      "rtnc",
      "The number of constraints or initial conditions given, `1`, should be the same as the total order of the system, `2`.", //
      "rvalue", "`1` is not a variable with a value, so its value cannot be changed.", //
      "rvec", "Input `1` is not a vector of reals or integers.", //
      "rvec2", "Input `1` is not a real-valued vector.", //
      "rubiendless",
      "Endless iteration detected in `1` (rule number `2`) for Rubi pattern-matching rules.", //
      "sandbox", "The operation `1` is not allowed in sandbox mode.", //
      "sarg", "The argument `1` in `2` is not a string.", //
      "schurf", "`1` has received a matrix with infinite precision.", //
      "schurn", "`1` has received a matrix with non-numeric elements.", //
      "scl", "The scale function `1` evaluated to a list or zero.", //
      "scl2",
      "The scale function `1` evaluated to a list or zero for one or more of the columns.", //
      "sclr", "The scalar expression `1` does not have a `2`.", //
      "scmp", "The constant term of series `1` does not match the expansion point of `2`.", //
      "sdatc", "Coefficient specification `1` in `2` is not a list.", //
      "sdatd",
      "Power denominator specification `1` in `2` is not a positive machine-sized integer.", //
      "sdatv", "First argument `1` is not a valid variable.", //
      "sdmint",
      "The number of subdivisions given in position `1` of `2` should be a positive machine-sized integer.", //
      "seedm", "The method `1` is not one of \"Congruential\", \"Legacy\" or \"MersenneTwister\".", //
      "seq", //
      "Position `1` of `2` must be All, None an integer, or a list of 1,2 or 3 integers, with the third (if present) nonzero.", //
      "seqs", //
      "Sequence specification (+n,-n,{+n},{-n},{m,n} or {m,n,s}) expected at position `2` in `1`.", //
      "seqso", "Sequence specification (+n,-n,{+n},{-n} or {m,n}) expected at position `2` in `1`.", //
      "serlim", "Series order specification `1` is not a machine-sized integer.", //
      "setp", "Part assignment to `1` could not be made", //
      "setraw", "Cannot assign to raw object `1`.", //
      "setps", "`1` in the part assignment is not a symbol.", //
      "sfr", "Item `1` requested in `2` out of range. `3` itms available.", //
      "shape", "Lists `1` and `2` are not the same shape.", //
      "shapespec", "Shape specification `1` is invalid.", //
      "slice",
      "Slice specification `1` should be a named slice, equation, surface or volume region or list of slices.", //
      "slota", "Named slot `1` in `2` cannot be filled from `3`.", //
      "slotn", "Slot number `1` in `2` cannot be filled from `3`.", //
      "slots", "SlotSequence[`1`] in `2` cannot be filled from `3`.", //
      "slwcon",
      "Numerical integration converging too slowly; suspect one of the following: singularity, "
          + "value of the integration is 0, highly oscillatory integrand, or WorkingPrecision too "
          + "small.", //
      "smplen", "The elements of `1` are not compatible with the sample size `2`.", //
      "shlen", "The argument `1` should have at least `2` elements.", //
      "sing", "Matrix `1` is singular.", //
      "sing1", "The matrix `1` is singular; a factorization will not be saved.", //
      "span", "`1` is not a valid Span specification.", //
      "ssdn", "Attempt to evaluate a series at the number `1`. Returning Indeterminate.", //
      "srect", "Value `1` in search specification `2` is not a number or array of numbers.", //
      "ssle", "Symbol, string or HoldPattern(symbol) expected at position `2` in `1`.", //
      "step", "The step size `1` is expected to be positive", //
      "stream", "`1` is not string, InputStream[], or OutputStream[].", //
      "steps", "Evaluation steps are switched off in this build (ToggleFeature#SHOW_STEPS).", //
      "sympatt", "Symbol or symbol pattern expected at position `1` in `2`.", //
      "string", "String expected at position `1` in `2`.", //
      "stringnz", "String of non-zero length expected at position `1` in `2`.", //
      "strse", "String or list of strings expected at position `1` in `2`.", //
      "str", "`1` cannot be interpreted as a degree-minute-second string specification.", //
      "ang", "`1` cannot be interpreted as a degree-minute-second angle specification.", //
      "bvar", "`1` is not a valid Boolean variable.", //
      "symname",
      "The string `1` cannot be used for a symbol name. A symbol name must start with a letter followed by letters and numbers.", //
      "sym", "Argument `1` at position `2` is expected to be a symbol.", //
      "symm0", "Symmetry specification `1` is only compatible with the zero tensor.", //
      "tag", "Rule for `1` can only be attached to `2`.", //
      "tagnf", "Tag `1` not found in `2`.", //
      "tagpos", "Tag `1` in `2` is too deep for an assigned rule to be found.", //
      "utf8",
      "The byte sequence `1` could not be interpreted as a character in the UTF-8 character encoding.", //
      "take", "Cannot take positions `1` through `2` in `3`.", //
      "takeeigen", "Cannot take eigenvalues `1` through `2` out of the total of `3` eigenvalues.", //
      "targ", "Argument `1` at position `2` is not List or SparseArray.", //
      "toomany", "The length of the output of `1` should be a machine integer.", //
      "tbnval",
      "Values `1` produced by the function `2` cannot be used for numerical sorting because they are not all real.", //
      "tmplexpr", "The template expression `1` cannot be read.", //
      "tdlen", "Objects of unequal length in `1` cannot be combined.", //
      "usym", "`1` is not a symbol or a valid symbol name.", //
      "tllen", "Lists of unequal length in `1` cannot be added.", //
      "tpos", "Cannot thread over positions `1` through `2` in `3`.", //
      "timesys", "`1` is not a known time system.", //
      "timspc", "`1` is not a valid time specification.", //
      "toggle", "ToggleFeature `1` is disabled.", //
      "tol", "The value of the option `1` is not a non-negative real number or Automatic.", //
      "tolnn", "Tolerance specification `1` must be a non-negative number.", //
      "tri", "`1` is not triangular.", //
      "trng", "The argument `1` is not a valid pair of strictly increasing time points.", //
      "tswndt", "The window `1` contains no values of the series.", //
      "bdtmn",
      "The left point of the window specification `1` is expected to be a valid date or a numeric expression.", //
      "bdtmx",
      "The right point of the window specification `1` is expected to be a valid date or a numeric expression.", //
      "invldd",
      "The input data `1` should be a vector or a matrix of real numbers or a valid TemporalData object.", //
      "ubnd", "The problem is unbounded.", //
      "udist", "The specification `1` is not a random distribution recognized by the system.", //
      "udeg",
      "Interpolation on unstructured grids is currently only supported for InterpolationOrder->1 or InterpolationOrder->All. Order will be reduced to 1.",
      "umprec",
      "Interpolation on unstructured grids is currently only supported for machine numbers. The data will be coerced to machine precision.",
      "umesh", "Unable to find a mesh from the points `1` for interpolation.", //
      "underdet", "The system is underdetermined.", //
      "unfl", "Underflow occurred in computation.", //
      "unifr", "The bounds of `1` are expected to be real numbers.", //
      "unitsys", "Cannot set `1` to `2`; value must be \"Metric\" or \"Imperial\".", //
      "unkds",
      "Warning: the set of discontinuities may be incomplete due to missing domain and discontinuity information for some of the functions involved.", //
      "bbox", "Invalid bounding box specification `1`.", //
      "bound", "Invalid bounds specification `1`.", //
      "clorpoly",
      "Argument `1` is neither a non-empty list of coefficients nor an explicit polynomial in a given variable.", //
      "offs", "Invalid offset specification `1`.", //
      "orbop", "`1` is not a valid value for the Method option.", //
      "ornex",
      "The option Method -> `1` cannot be used with exact precision vectors. It is replaced with Method -> GramSchmidt.", //
      "plspecc",
      "Specification `1` for placement of coefficients must be Top, Bottom, Left or Right.", //
      "uform", "Invalid hash format `1`.", //
      "unkunit", "Unable to interpret unit specification `1`.", //
      "unsdst", "The first argument `1` is not a valid distribution.", //
      "unsupported", "`1` currently not supported in `2`.", //
      "ulen", "List `1` of coefficients cannot be longer than list `2` of units.", //
      "usraw", "Cannot unset object `1`.", //
      "vctnln",
      "The argument `1` at position `2` should be a vector of real numbers with length greater than `3`.", //
      "vctnln3",
      "The argument `1` at position `2` should be a vector of real numbers with length equal to the vector given at position `3`.", //
      "vloc",
      "The variable `1` cannot be localized so that it can be assigned to numerical values.", //
      "vecmat1", "Argument `1` is neither a nonempty vector nor a nonempty matrix.", //
      "vedim", "The number of variables `1` should match the region embedding dimension `2`.", //
      "vector", "Argument `1` at position `2` is not a non-empty vector.", //
      "vpow2", "Argument `1` is restricted to vectors with a length of power of 2.", //
      "vrule", "Cannot set `1` to `2`, which is not a valid list of replacement rules.", //
      "wghtv",
      "The weights given on the left-hand side of `1` should be a list of positive numerical quantities having the same length as the list given on the right-hand side.", //
      "wghtvl",
      "The weights given on the left-hand side of `1` should have the same length as the data given on the right-hand side.", //
      "wksol",
      "Warning: there is no `1` in the region in which the objective function is defined and the constraints are satisfied; a result on the boundary will be returned.", //
      "wprec",
      "The value of the option WorkingPrecision -> `1` is not a positive machine-sized real or integer.", //
      "write", "Tag `1` in `2` is Protected.", //
      "wrsym", "Symbol `1` is Protected.", //
      "wtmsg", "The argument `1` is not a valid weight specification.", //
      "spsym", "Special symbol `1` cannot be cleared.", //
      "wtspec",
      "The weight specification at position `1` of rule specification `2` should be `3` or an array of non-negative machine integers with dimensions `4`.", //
      "ucdec", "An invalid unicode sequence was encountered and ignored.", //
      "barray", "`1` is not a ByteArray object.", //
      "invbase", "Expecting \"Base16\", \"Base64\" or \"Base85ASCII\" instead of `1`.", //
      "strx", "String expected instead of `1`.", //
      "boolv", "`1` is not Boolean valued at `2`.", //
      "vecmat",
      "Argument `1` at position `2` is neither a nonempty vector nor a nonempty matrix.", //
      "v3d",
      "`1` is not a vector of length 3.", //
      "notre",
      "The first argument `1` must be a non-complex number or a list of non-complex numbers.", //
      // Symja special
      "zzdivzero", "Division by zero `1`.", //
      "zzmaxast", "Maximum AST limit `1` exceeded.", //
      "zznotimpl", "Function `1` not implemented.", //
      "zznotimpl2", "Function `1` not implemented for `2`.", //
      "zzonlyimpl", "Function `1` only implemented for `2` list arguments.", //
      "zzprime", "Maximum Prime limit `1` exceeded.", //
      "zzregex", "Regex expression `1` error message: `2`.", //
      "zzapfloatcld", "Complete loss of accurate digits (apfloat).", //
      "zzdsex", "Non deserialized expression `1`." //
  };

  public static @AllowNIL IExpr message(ISymbol symbol, String messageShortcut, final IAST list,
      int maximumLength) {
    IExpr temp = symbol.evalMessage(messageShortcut);
    String message = null;
    if (temp.isPresent()) {
      message = temp.toString();
    } else {
      temp = S.General.evalMessage(messageShortcut);
      if (temp.isPresent()) {
        message = temp.toString();
      }
    }
    if (message != null) {
      message = rawMessage(list, message, maximumLength);
      return F.stringx(symbol.toString() + ": " + message);
    }
    return F.NIL;
  }

  /**
   * argr, argx, argrx, argt, argb, argm messages, and argtu, argbu, argmu for a single argument
   *
   * <p>
   * <b>Example:</b> &quot;`1` called with 1 argument; `2` arguments are expected.&quot;
   *
   * @param ast
   * @param expected
   * @param engine
   * @return
   */
  public static IAST printArgMessage(IAST ast, int[] expected, EvalEngine engine) {
    IExpr head = ast.head();
    final ISymbol topHead = ast.topHead();
    int argSize = ast.argSize();
    if (expected[0] == expected[1]) {
      if (expected[0] == 1) {
        // `1` called with `2` arguments; 1 argument is expected.
        return printMessage(topHead, "argx", F.list(head, F.ZZ(argSize), F.ZZ(expected[0])),
            engine);
      }
      if (argSize == 1) {
        // `1` called with 1 argument; `2` arguments are expected.
        return printMessage(topHead, "argr", F.list(head, F.ZZ(expected[0])), engine);
      }
      // `1` called with `2` arguments; `3` arguments are expected.
      return printMessage(topHead, "argrx", F.list(head, F.ZZ(argSize), F.ZZ(expected[0])), engine);
    }
    if (argSize == 1) {
      if (expected[1] == Integer.MAX_VALUE) {
        // `1` called with 1 argument; `2` or more arguments are expected.
        return printMessage(topHead, "argmu", F.list(head, F.ZZ(expected[0])), engine);
      }
      // `1` called with 1 argument; `2` or `3` arguments are expected.
      // `1` called with 1 argument; between `2` and `3` arguments are expected.
      return printMessage(topHead, expected[1] == expected[0] + 1 ? "argtu" : "argbu",
          F.list(head, F.ZZ(expected[0]), F.ZZ(expected[1])), engine);
    }
    if (expected[1] == Integer.MAX_VALUE) {
      // `1` called with `2` arguments; `3` or more arguments are expected.
      return printMessage(topHead, "argm", F.list(head, F.ZZ(argSize), F.ZZ(expected[0])), engine);
    }
    if (expected[1] == expected[0] + 1) {
      // `1` called with `2` arguments; `3` or `4` arguments are expected.
      return printMessage(topHead, "argt",
          F.List(head, F.ZZ(argSize), F.ZZ(expected[0]), F.ZZ(expected[1])), engine);
    }
    // "or" only reads correctly for two adjacent counts. For a wider range it names two of the
    // several that are allowed and silently excludes the rest - "3 or 6 arguments are expected"
    // for a function taking 3 to 6.
    // `1` called with `2` arguments; between `3` and `4` arguments are expected.
    return printMessage(topHead, "argb",
        F.List(head, F.ZZ(argSize), F.ZZ(expected[0]), F.ZZ(expected[1])), engine);
  }

  /**
   * Print the Symja {@link MathException#getMessage()} into the error log
   * 
   * @param symbol
   * @param mex
   * @param engine
   * @return
   */
  public static IExpr printMessage(@NonNull ISymbol symbol, final MathException mex,
      EvalEngine engine) {
    rethrowThrowOrAbort(mex);
    if (Config.SHOW_STACKTRACE) {
      mex.printStackTrace();
    }
    return printMessage(symbol, "error", F.List(mex.getMessage()), engine);
  }

  /**
   * Print the exception into the default error log.
   * 
   * @param symbol
   * @param mex
   * @param engine
   * @return
   */
  public static IAST printMessage(ISymbol symbol, final Throwable exception) {
    return printMessage(symbol, exception, EvalEngine.get());
  }

  /**
   * Print the exception into the default error log.
   * 
   * @param symbol
   * @param mex
   * @param engine
   * @return
   */
  public static IAST printMessage(ISymbol symbol, final Throwable exception, EvalEngine engine) {
    rethrowThrowOrAbort(exception);
    if (Config.SHOW_STACKTRACE) {
      exception.printStackTrace();
    }
    String message = exception.getMessage();
    if (message == null) {
      return printMessage(symbol, "error", F.List(exception.toString()), engine);
    }
    return printMessage(symbol, "error", F.List(message), engine);
  }

  public static IAST printMessage(ISymbol symbol, final String errorMessage) {
    return printMessage(symbol, "error", F.List(errorMessage), EvalEngine.get());
  }

  /**
   * Print message <code>experimental</code> -
   * <code>Experimental implementation (search in Github issues for identifier `1`).</code>
   *
   * @param symbol
   * @return
   */
  public static @AllowNIL IAST printExperimental(IBuiltInSymbol symbol) {
    EvalEngine engine = EvalEngine.get();
    if (!engine.containsExperimental(symbol)) {
      // Experimental implementation (search in Github issues for identifier `1`).
      printMessage(symbol, "experimental", F.list(symbol), EvalEngine.get());
      engine.incExperimentalCounter(symbol);
    }
    return F.NIL;
  }

  /**
   * Print: 'Inverse functions are being used. Values may be lost for multi-valued inverses.'
   */
  public static void printIfunMessage(ISymbol symbol) {
    // Inverse functions are being used. Values may be lost for multivalued inverses.
    printMessage(symbol, "ifun", F.CEmptyList, EvalEngine.get());
  }

  /**
   * Test if a symbolic inverse function may be applied, and warn about the branches it may lose.
   *
   * <p>
   * This is the gate of the {@link S#InverseFunctions} option: it returns <code>false</code> for
   * {@link S#False}, so that the caller falls back on a method which doesn't need an inverse, and
   * it prints the &quot;values may be lost&quot; message only for {@link S#Automatic} - a caller
   * which asked for {@link S#True} knows what it requested.
   *
   * @param symbol the symbol which reports the message
   * @param engine the evaluation engine
   * @return <code>false</code> if the inverse function must not be applied
   */
  public static boolean allowInverseFunctions(ISymbol symbol, EvalEngine engine) {
    if (!engine.isUseInverseFunctions()) {
      return false;
    }
    if (engine.isWarnInverseFunctions()) {
      printMessage(symbol, "ifun", F.CEmptyList, engine);
    }
    return true;
  }

  /** The order of the two arguments of a message which names a position in a call. */
  private enum PositionOrder {
    /** <code>... expected at position `2` in `1`</code>: the call, then the position */
    CALL_POSITION,
    /** <code>... expected at position `1` in `2`</code>: the position, then the call */
    POSITION_CALL,
    /** <code>Argument `1` at position `2` ...</code>: the argument, then the position */
    ARGUMENT_POSITION
  }

  /** The argument orders of the position messages, read from their templates when first used. */
  private static final Map<String, PositionOrder> POSITION_ORDERS = new ConcurrentHashMap<>();

  /**
   * The order of the arguments of the template <code>text</code>.
   *
   * @return <code>null</code> if the template takes other arguments than a call or an argument and
   *         a position
   */
  private static PositionOrder positionOrderOf(String text) {
    if (text == null || text.contains("`3`")) {
      return null;
    }
    if (text.contains("position `2` in `1`") || text.contains("position `2` of `1`")) {
      return PositionOrder.CALL_POSITION;
    }
    if (text.contains("position `1` in `2`") || text.contains("position `1` of `2`")) {
      return PositionOrder.POSITION_CALL;
    }
    if (text.contains("`1` at position `2`") || text.contains("`1` in position `2`")) {
      return PositionOrder.ARGUMENT_POSITION;
    }
    return null;
  }

  /**
   * Whether <code>messageShortcut</code> names a message whose template takes a call, or an
   * argument of it, and a position: <code>intpm</code>, <code>string</code>, <code>matsq</code>
   * and the others of that form.
   */
  public static boolean isPositionMessage(String messageShortcut) {
    return positionOrderOf(template(messageShortcut)) != null;
  }

  /**
   * The arguments of a message which names a position in a call, in the order of the template of
   * <code>messageShortcut</code>. A template like <code>Argument `1` at position `2`</code> shows
   * the argument at that position of the call.
   *
   * @param messageShortcut a shortcut for which {@link #isPositionMessage(String)} is
   *        <code>true</code>
   * @param call the call which holds the argument
   * @param position the position of the argument in <code>call</code>
   * @throws IllegalArgumentException if the template takes other arguments, or if it shows the
   *         argument and <code>call</code> has none at <code>position</code>
   */
  public static IAST positionMessageArguments(String messageShortcut, IExpr call, int position) {
    PositionOrder order = POSITION_ORDERS.get(messageShortcut);
    if (order == null) {
      order = positionOrderOf(template(messageShortcut));
      if (order == null) {
        throw new IllegalArgumentException(messageShortcut);
      }
      POSITION_ORDERS.put(messageShortcut, order);
    }
    return positionArguments(order, messageShortcut, call, position);
  }

  private static IAST positionArguments(PositionOrder order, String messageShortcut, IExpr call,
      int position) {
    switch (order) {
      case CALL_POSITION:
        return F.list(call, F.ZZ(position));
      case POSITION_CALL:
        return F.list(F.ZZ(position), call);
      default:
        if (call instanceof IAST ast && position > 0 && position < ast.size()) {
          return F.list(ast.get(position), F.ZZ(position));
        }
        throw new IllegalArgumentException(messageShortcut + " " + position);
    }
  }

  /**
   * Print a message which names a position in a call, as <code>intpm</code>: Positive
   * machine-sized integer expected at position `2` in `1`. The templates of these messages take
   * the call and the position in different orders, which this method knows.
   *
   * @param head the function which owns the message
   * @param messageShortcut a shortcut for which {@link #isPositionMessage(String)} is
   *        <code>true</code>
   * @param call the call which holds the argument
   * @param position the position of the argument in <code>call</code>
   * @return always {@link F#NIL}
   */
  public static @AllowNIL IAST printPositionMessage(ISymbol head, String messageShortcut,
      IExpr call, int position, EvalEngine engine) {
    IExpr own = head.evalMessage(messageShortcut);
    if (own.isPresent()) {
      // the head's own template decides the order
      PositionOrder order = positionOrderOf(own.toString());
      if (order == null) {
        throw new IllegalArgumentException(head + "::" + messageShortcut);
      }
      return printMessage(head, messageShortcut,
          positionArguments(order, messageShortcut, call, position), engine);
    }
    return printMessage(head, messageShortcut,
        positionMessageArguments(messageShortcut, call, position), engine);
  }

  /**
   * Print the message <code>nonopt</code> for an argument which stands where only options may
   * follow: Options expected (instead of `1`) beyond position `2` in `3`. An option must be a rule
   * or a list of rules.
   *
   * @param head the function which owns the message
   * @param ast the call
   * @param position the position in <code>ast</code> of the argument which is no option
   * @param lastArgument the position of the last argument which is no option by its place
   * @return always {@link F#NIL}
   */
  public static @AllowNIL IAST printNonOption(ISymbol head, IAST ast, int position,
      int lastArgument, EvalEngine engine) {
    return printMessage(head, "nonopt", F.list(ast.get(position), F.ZZ(lastArgument), ast),
        engine);
  }

  /**
   * The arguments of a message about the value of an option, in the form its template shows the
   * setting: <code>`1` -&gt; `2`</code> takes the name and the value,
   * <code>Name -&gt; `1`</code> the value alone, and <code>option `1`</code> the rule.
   *
   * @param messageShortcut the shortcut of the message
   * @param name the name of the option
   * @param value the value which is not valid
   * @throws IllegalArgumentException if the template shows the setting in none of these forms
   */
  public static IAST optionValueArguments(String messageShortcut, IExpr name, IExpr value) {
    return optionValueArguments(null, messageShortcut, name, value);
  }

  /**
   * The arguments of a message about the value of an option, in the form the template which
   * <code>head</code> prints shows the setting.
   *
   * @see #optionValueArguments(String, IExpr, IExpr)
   * @see #template(ISymbol, String)
   */
  public static IAST optionValueArguments(ISymbol head, String messageShortcut, IExpr name,
      IExpr value) {
    String text = template(head, messageShortcut);
    if (text != null && !text.contains("`3`")) {
      if (text.contains("`1` -> `2`")) {
        return F.list(name, value);
      }
      if (!text.contains("`2`")) {
        if (text.contains("-> `1`")) {
          return F.list(value);
        }
        if (text.contains("option `1`")) {
          return F.list(F.Rule(name, value));
        }
      }
    }
    throw new IllegalArgumentException(messageShortcut);
  }

  /**
   * Print a message about a value of an option which the function doesn't accept, as
   * <code>opttf</code>: Value of option `1` -&gt; `2` should be True or False.
   *
   * @param head the function which owns the message
   * @param messageShortcut the shortcut of the message
   * @param name the name of the option
   * @param value the value which is not valid
   * @return always {@link F#NIL}
   * @see #optionValueArguments(String, IExpr, IExpr)
   */
  public static @AllowNIL IAST printOptionValue(ISymbol head, String messageShortcut, IExpr name,
      IExpr value, EvalEngine engine) {
    return printMessage(head, messageShortcut,
        optionValueArguments(head, messageShortcut, name, value), engine);
  }

  /**
   * Print the message <code>optx</code> for an option which the function doesn't have: Unknown
   * option `1` in `2`.
   *
   * @param head the function which owns the message
   * @param option the rule <code>name -&gt; value</code> with the unknown name, or the name; the
   *        message shows the name
   * @param ast the call which holds the option
   * @return always {@link F#NIL}
   */
  public static @AllowNIL IAST printUnknownOption(ISymbol head, IExpr option, IAST ast,
      EvalEngine engine) {
    IExpr name = option.isRuleAST() ? option.first() : option;
    // Unknown option `1` in `2`.
    return printMessage(head, "optx", F.list(name, ast), engine);
  }

  /**
   * Print the message <code>optx</code> for a setting of an option which the function doesn't
   * have, as a method which is named in a <code>Method</code> option: Unknown option `1` in `2`.
   *
   * @param head the function which owns the message
   * @param setting the rule <code>name -&gt; value</code>, or the entry of a list of settings; the
   *        message shows it as a whole
   * @param ast the call which holds the setting
   * @return always {@link F#NIL}
   */
  public static @AllowNIL IAST printUnknownOptionSetting(ISymbol head, IExpr setting, IAST ast,
      EvalEngine engine) {
    // Unknown option `1` in `2`.
    return printMessage(head, "optx", F.list(setting, ast), engine);
  }

  /**
   * Format a message according to the shortcut from the {@link #MESSAGES} array and print it to the
   * error stream with the <code>engine.printMessage()</code>method.
   *
   * <p>
   * Usage pattern:
   *
   * <pre>
   *    // corresponding long text of "&lt;message-shortcut&gt;" stored in the MESSAGES array
   *    printMessage(S.&lt;builtin-symbol&gt;, "&lt;message-shortcut&gt;", F.list(&lt;param1&gt;, &lt;param2&gt;, ...), engine);
   * </pre>
   *
   * @param symbol
   * @param messageShortcut the message shortcut defined in the {@link #MESSAGES} array
   * @param listOfParameters a list of arguments which should be inserted into the message shortcuts
   *        placeholder
   * @return always <code>F.NIL</code>
   */
  public static IAST printMessage(ISymbol symbol, String messageShortcut,
      final IAST listOfParameters) {
    return printMessage(symbol, messageShortcut, listOfParameters, EvalEngine.get());
  }

  public static IAST printMessage(String messageShortcut, final IAST listOfParameters) {
    return printMessage(messageShortcut, listOfParameters, EvalEngine.get());
  }

  /**
   * Format a message according to the shortcut from the {@link #MESSAGES} array and print it to the
   * error stream with the help of the {@link EvalEngine#getErrorPrintStream()} method.
   *
   * <p>
   * Usage pattern:
   *
   * <pre>
   *    // corresponding long text of "&lt;message-shortcut&gt;" stored in the MESSAGES array
   *    printMessage(S.&lt;builtin-symbol&gt;, "&lt;message-shortcut&gt;", F.list(&lt;param1&gt;, &lt;param2&gt;, ...), engine);
   * </pre>
   *
   * @param symbol
   * @param messageShortcut the message shortcut defined in the {@link #MESSAGES} array
   * @param listOfParameters a list of arguments which should be inserted into the message shortcuts
   *        placeholder
   * @param engine
   * @return always {@link F#NIL}
   */
  public static @AllowNIL IAST printMessage(@NonNull ISymbol symbol, @NonNull String messageShortcut,
      final IAST listOfParameters, EvalEngine engine) {
    if (engine == null) {
      engine = EvalEngine.get();
    }
    if (engine.isMessageDisabled(symbol.toString(), messageShortcut)) {
      // Off[Symbol::tag] - the message is not printed, and everything else about the evaluation
      // stays as it was. Check doesn't see it either.
      engine.setMessageShortcut(messageShortcut);
      return F.NIL;
    }
    final List<Runnable> deferred =
        deferredMessages(engine, symbol.toString() + "::" + messageShortcut, messageShortcut);
    if (deferred != null) {
      // a Check inside the evaluation hears it at once
      noteMessage(symbol, messageShortcut, engine);
      final EvalEngine owner = engine;
      deferred.add(() -> printMessage(symbol, messageShortcut, listOfParameters, owner));
      return F.NIL;
    }
    IExpr temp = symbol.evalMessage(messageShortcut);
    String message = null;
    if (temp.isPresent()) {
      message = temp.toString();
    } else {
      temp = S.General.evalMessage(messageShortcut);
      if (temp.isPresent()) {
        message = temp.toString();
      }
    }
    if (message == null) {
      message = "Undefined message shortcut: " + messageShortcut;
      noteMessage(symbol, messageShortcut, engine);
      notifyMessage(symbol, messageShortcut, engine);
      logMessage(symbol, messageShortcut, message, engine);
    } else {
      try {
        final IAST cacheKey = F.List(symbol, F.stringx(messageShortcut), listOfParameters);
        Object value = engine.getObjectCache(cacheKey);
        if (value instanceof Errors) {
          // printed once already in this evaluation, but generated again
          noteMessage(symbol, messageShortcut, engine);
          return F.NIL;
        }
        Writer writer = new StringBuilderWriter();
        Map<String, Object> context = new HashMap<String, Object>();
        if (listOfParameters != null) {
          for (int i = 1; i < listOfParameters.size(); i++) {
            context.put(Integer.toString(i), shorten(listOfParameters.get(i), 256));
          }
        }

        templateApply(message, writer, context);
        noteMessage(symbol, messageShortcut, engine);
        if (isSilenced(engine, symbol, messageShortcut)) {
          // not printed - so not remembered as printed either, or the same message generated
          // later outside quiet mode would never be shown
          return F.NIL;
        }
        if (MachineUnderflow.isMessage(symbol, messageShortcut)) {
          if (!engine.machineUnderflow().print(writer.toString())) {
            return F.NIL;
          }
        } else {
          notifyMessage(symbol, messageShortcut, engine);
          logMessage(symbol.toString(), writer.toString(), engine);
        }

        engine.putObjectCache(cacheKey, ERRORS_INSTANCE);
      } catch (IOException e) {
        // LOGGER.error("IOFunctions.printMessage() failed", e);
      }
    }
    return F.NIL;
  }

  public static IAST printMessage(@NonNull String messageShortcut, final IAST listOfParameters,
      EvalEngine engine) {
    Deque<IExpr> stack = engine.getStack();
    final ISymbol symbol;
    if (stack == null || stack.isEmpty()) {
      symbol = S.General;
    } else {
      symbol = engine.getStack().peek().topHead();
    }
    return printMessage(symbol, messageShortcut, listOfParameters, engine);
  }

  /** Notify a kernel link only after the message passes its printing/suppression checks. */
  public static void notifyMessage(ISymbol symbol, String tag, EvalEngine engine) {
    if (engine.getMessageListener() != null && !isSilenced(engine, symbol, tag)
        && !engine.isMessageDisabled(symbol.toString(), tag)) {
      engine.getMessageListener().message(symbol, tag);
    }
  }

  public static void logMessage(ISymbol symbol, String str, EvalEngine engine) {
    logMessage(symbol.toString(), str, engine);
  }

  /**
   * Print the text <code>str</code> of the message <code>symbol::tag</code>, unless it is
   * silenced, also by a <code>Quiet(expr, symbol::tag)</code>.
   */
  public static void logMessage(ISymbol symbol, String tag, String str, EvalEngine engine) {
    final List<Runnable> deferred =
        deferredMessages(engine, symbol.toString() + "::" + tag, tag);
    if (deferred != null) {
      deferred.add(() -> logMessage(symbol, tag, str, engine));
    } else if (!isSilenced(engine, symbol, tag)) {
      engine.getErrorPrintStream().append(symbol.toString() + ": " + str + "\n");
    }
  }

  /**
   * An enclosing <code>Check(expr, failexpr, messages)</code>. It records whether a message it
   * listens to was generated while <code>expr</code> was evaluated.
   */
  public static final class CheckScope {
    /**
     * The Check was entered inside <code>Quiet</code>. It sees the messages of its own expression,
     * but they are not printed, and an enclosing Check outside the <code>Quiet</code> doesn't see
     * them.
     */
    private final boolean silent;

    /** The <code>symbol::tag</code> names this Check listens to, or <code>null</code> for all. */
    private final Set<String> messageNames;

    /**
     * Not a Check but a <code>Quiet(expr, {s::tag, ...})</code>: the <code>symbol::tag</code> names
     * it suppresses. A Check inside it sees these messages, a Check outside it doesn't.
     */
    private final Set<String> quietNames;

    /**
     * An internal evaluation listens: its messages are neither printed nor listed in
     * <code>MessageList</code> and <code>$MessageList</code>.
     */
    private final boolean internal;

    /** Set by the thread which evaluates, also a worker thread of <code>TimeConstrained</code>. */
    private volatile boolean fired = false;

    /** Gets the messages of {@link Errors#deferMessages}, otherwise <code>null</code>. */
    private List<Runnable> deferred = null;

    private CheckScope(boolean silent, Set<String> messageNames, Set<String> quietNames,
        boolean internal) {
      this.silent = silent || internal;
      this.messageNames = messageNames;
      this.quietNames = quietNames;
      this.internal = internal;
    }

    /**
     * Whether this <code>Quiet</code> suppresses the message <code>messageName</code>;
     * <code>General::tag</code> suppresses the message <code>tag</code> of every symbol.
     */
    private boolean suppresses(String messageName, String tag) {
      return quietNames.contains(messageName) || quietNames.contains("General::" + tag);
    }

    /** Whether a message this Check listens to was generated. */
    public boolean isFired() {
      return fired;
    }
  }

  /**
   * The Check scopes of the current thread, innermost first. An evaluation engine belongs to one
   * thread, and a parallel kernel runs on a thread of its own.
   */
  private static final ThreadLocal<ArrayDeque<CheckScope>> CHECK_SCOPES =
      ThreadLocal.withInitial(ArrayDeque::new);

  /**
   * Open the scope of a <code>Check</code>. It must be closed with {@link #exitCheck(CheckScope)}
   * in a <code>finally</code> block.
   *
   * @param silent the Check was entered inside <code>Quiet</code>
   * @param messageNames the <code>symbol::tag</code> names the Check listens to, or
   *        <code>null</code> for all messages
   */
  public static CheckScope enterCheck(boolean silent, Set<String> messageNames) {
    CheckScope scope = new CheckScope(silent, messageNames, null, false);
    CHECK_SCOPES.get().push(scope);
    return scope;
  }

  /**
   * Open the scope of a <code>Quiet(expr, {s::tag, ...})</code>, which suppresses only the named
   * messages. It must be closed with {@link #exitCheck(CheckScope)} in a <code>finally</code>
   * block.
   *
   * @param quietNames the <code>symbol::tag</code> names which are not printed
   */
  public static CheckScope enterQuiet(Set<String> quietNames) {
    CheckScope scope = new CheckScope(false, null, quietNames, false);
    CHECK_SCOPES.get().push(scope);
    return scope;
  }

  /**
   * Whether evaluating <code>supplier</code> generated one of the messages
   * <code>messageNames</code>, as <code>symbol::tag</code>. The messages of the evaluation are
   * not printed and not listed in <code>MessageList</code> or <code>$MessageList</code>; as for
   * <code>Check</code>, those of the internal speculative evaluations below it in quiet mode are not
   * heard.
   *
   * @param messages receives at index <code>0</code> whether one of the messages was generated
   * @return the value of <code>supplier</code>
   */
  public static <T> T listenQuietly(EvalEngine engine, Set<String> messageNames,
      boolean[] messages, Supplier<T> supplier) {
    final boolean quiet = engine.isQuietMode();
    final CheckScope scope = new CheckScope(true, messageNames, null, true);
    CHECK_SCOPES.get().push(scope);
    try {
      engine.setQuietMode(false);
      return supplier.get();
    } finally {
      engine.setQuietMode(quiet);
      exitCheck(scope);
      messages[0] = scope.isFired();
    }
  }

  /**
   * Evaluate <code>supplier</code> and keep its messages back: the caller may first look for
   * another way to the result, and then print them, or forget them.
   *
   * @param messages gets the messages; each one is printed, listed and seen by an enclosing
   *        <code>Check</code> when it is run
   * @return the value of <code>supplier</code>
   */
  public static <T> T deferMessages(List<Runnable> messages, Supplier<T> supplier) {
    final CheckScope scope = new CheckScope(true, null, null, true);
    // TimeConstrained evaluates on a thread of its own
    scope.deferred = Collections.synchronizedList(messages);
    CHECK_SCOPES.get().push(scope);
    try {
      return supplier.get();
    } finally {
      exitCheck(scope);
    }
  }

  /**
   * The list of {@link #deferMessages} which gets a message generated now, or <code>null</code> if
   * the message is printed or suppressed.
   *
   * @param messageName <code>symbol::tag</code>
   */
  private static List<Runnable> deferredMessages(EvalEngine engine, String messageName,
      String tag) {
    if (engine.isQuietMode()) {
      return null;
    }
    for (CheckScope scope : CHECK_SCOPES.get()) {
      if (scope.quietNames != null) {
        if (scope.suppresses(messageName, tag)) {
          return null;
        }
      } else if (scope.deferred != null) {
        return scope.deferred;
      } else if (scope.silent) {
        return null;
      }
    }
    return null;
  }

  public static void exitCheck(CheckScope scope) {
    ArrayDeque<CheckScope> scopes = CHECK_SCOPES.get();
    if (scopes.peek() == scope) {
      scopes.pop();
    } else {
      scopes.remove(scope);
    }
  }

  /**
   * The Check scopes of the current thread, to hand to a worker thread which evaluates on its
   * behalf with {@link #inheritCheckScopes(Object)}: <code>TimeConstrained</code> evaluates its
   * expression on a thread of its own, and <code>Check(TimeConstrained(1/0, 5), bad)</code> is
   * <code>bad</code>.
   *
   * @return an opaque snapshot of the scopes
   */
  public static Object checkScopes() {
    return new ArrayDeque<CheckScope>(CHECK_SCOPES.get());
  }

  /**
   * Make the scopes of {@link #checkScopes()} the scopes of the current (worker) thread. It must be
   * undone with {@link #clearCheckScopes()} in a <code>finally</code> block, the threads are
   * pooled.
   */
  @SuppressWarnings("unchecked")
  public static void inheritCheckScopes(Object scopes) {
    CHECK_SCOPES.set(new ArrayDeque<CheckScope>((ArrayDeque<CheckScope>) scopes));
  }

  public static void clearCheckScopes() {
    CHECK_SCOPES.remove();
  }

  /**
   * Record that the message <code>symbol::tag</code> was generated, for the enclosing
   * <code>Check</code>s.
   *
   * <p>
   * A message generated in quiet mode - inside <code>Quiet</code>, or in an internal speculative
   * evaluation like the ones <code>Limit</code> makes - is invisible to every Check, i.e.
   * <code>Check(Limit(Sin(x)/x,x->0),bad)</code> gives <code>1</code>. Otherwise each enclosing
   * Check which listens to the message sees it, up to the first one entered inside
   * <code>Quiet</code>: the Checks outside that <code>Quiet</code> don't.
   */
  public static void noteMessage(ISymbol symbol, String tag, EvalEngine engine) {
    engine.setMessageShortcut(tag);
    if (engine.isQuietMode()) {
      return;
    }
    boolean quieted = false;
    ArrayDeque<CheckScope> scopes = CHECK_SCOPES.get();
    if (!scopes.isEmpty()) {
      String messageName = symbol.toString() + "::" + tag;
      for (CheckScope scope : scopes) {
        if (scope.quietNames != null) {
          if (scope.suppresses(messageName, tag)) {
            // the Checks outside this Quiet don't see the message
            quieted = true;
            break;
          }
          continue;
        }
        if (scope.messageNames == null || scope.messageNames.contains(messageName)) {
          scope.fired = true;
        }
        if (scope.silent) {
          break;
        }
      }
    }
    if (quieted) {
      // a message suppressed by Quiet(expr, symbol::tag) isn't listed, like one in Quiet(expr)
      return;
    }
    if (!isInternal(scopes)) {
      recordMessage(symbol, tag, engine);
    }
  }

  /**
   * Whether the message <code>symbol::tag</code> generated now would be printed or seen by an
   * enclosing <code>Check</code>: not in quiet mode, nor suppressed by an enclosing
   * <code>Quiet(expr, {..., symbol::tag, ...})</code>, nor inside a silent scope which doesn't
   * listen to it, like the evaluation of {@link #listenQuietly} for other messages. Work done only
   * to generate a message can be skipped if it isn't heard.
   */
  public static boolean isHeard(ISymbol symbol, String tag, EvalEngine engine) {
    if (engine.isQuietMode()) {
      return false;
    }
    final String messageName = symbol.toString() + "::" + tag;
    for (CheckScope scope : CHECK_SCOPES.get()) {
      if (scope.quietNames != null) {
        if (scope.suppresses(messageName, tag)) {
          return false;
        }
        continue;
      }
      if (scope.messageNames == null || scope.messageNames.contains(messageName)) {
        return true;
      }
      if (scope.silent) {
        return false;
      }
    }
    return true;
  }

  /** Whether a scope of an internal evaluation is inside the first silent scope. */
  private static boolean isInternal(ArrayDeque<CheckScope> scopes) {
    for (CheckScope scope : scopes) {
      if (scope.internal) {
        return true;
      }
      if (scope.silent) {
        return false;
      }
    }
    return false;
  }

  /** List the message in <code>MessageList</code> and <code>$MessageList</code>. */
  private static void recordMessage(ISymbol symbol, String tag, EvalEngine engine) {
    final IAST messageEntry = F.HoldForm(F.binaryAST2(S.MessageName, symbol, F.stringx(tag)));
    // MessageList(n) lists the messages of the line n
    engine.addLineMessage(messageEntry);
    // the value of $MessageList belongs to this engine
    final IExpr messageList = engine.getDollarValue(S.$MessageList);
    if (messageList.isList()) {
      // Block[{$MessageList = {}}, ...] collects the names of the messages generated inside;
      // a changed value invalidates what was cached for the old one
      engine.engineStateChanged();
      engine.setDollarValue(S.$MessageList, ((IAST) messageList).appendClone(messageEntry));
    }
  }

  /**
   * Whether an enclosing <code>Quiet(expr, {..., symbol::tag, ...})</code> suppresses the message
   * <code>symbol::tag</code>. Unlike {@link #isSilenced(EvalEngine, ISymbol, String)} this ignores
   * an unnamed <code>Quiet(expr)</code>.
   */
  public static boolean isQuietedByName(ISymbol symbol, String tag) {
    String messageName = null;
    for (CheckScope scope : CHECK_SCOPES.get()) {
      if (scope.quietNames != null) {
        if (messageName == null) {
          messageName = symbol.toString() + "::" + tag;
        }
        if (scope.suppresses(messageName, tag)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Whether the message <code>symbol::tag</code> must not be printed: in quiet mode, inside a
   * <code>Check</code> which was entered inside <code>Quiet</code>, or inside a
   * <code>Quiet(expr, {..., symbol::tag, ...})</code>.
   */
  public static boolean isSilenced(EvalEngine engine, ISymbol symbol, String tag) {
    return isSilenced(engine) || isQuietedByName(symbol, tag);
  }

  /**
   * Whether messages must not be printed: in quiet mode, or inside a <code>Check</code> which was
   * entered inside <code>Quiet</code>.
   */
  public static boolean isSilenced(EvalEngine engine) {
    if (engine.isQuietMode()) {
      return true;
    }
    for (CheckScope scope : CHECK_SCOPES.get()) {
      if (scope.silent) {
        return true;
      }
    }
    return false;
  }

  public static void logMessage(String symbol, String str, EvalEngine engine) {
    final List<Runnable> deferred = deferredMessages(engine, symbol, "");
    if (deferred != null) {
      deferred.add(() -> logMessage(symbol, str, engine));
    } else if (isSilenced(engine)) {
      // LOGGER.log(engine.getLogLevel(), "{}: {}", symbol, str);
    } else {
      engine.getErrorPrintStream().append(symbol + ": " + str + "\n");
    }
  }

  public static @AllowNIL IAST printRuntimeException(ISymbol symbol, RuntimeException exception,
      EvalEngine engine) {
    try (StringBuilderWriter writer = new StringBuilderWriter()) {
      String message = exception.getMessage();
      writer.append(message);
      logMessage(symbol, writer.toString(), engine);
    }
    return F.NIL;
  }

  public static String getMessage(String messageShortcut, final IAST listOfArgs) {
    return getMessage(messageShortcut, listOfArgs, EvalEngine.get());
  }

  public static String getMessage(String messageShortcut, final IAST listOfArgs,
      EvalEngine engine) {
    IExpr temp = S.General.evalMessage(messageShortcut);
    String message = null;
    if (temp.isPresent()) {
      message = temp.toString();
    }
    if (message == null) {
      message = "Undefined message shortcut: " + messageShortcut;
      engine.setMessageShortcut(messageShortcut);
      return message;
    }
    for (int i = 1; i < listOfArgs.size(); i++) {
      message = Strings.CS.replace(message, "`" + (i) + "`",
          shorten(listOfArgs.get(i), engine.getOutputSizeLimit()));
    }
    engine.setMessageShortcut(messageShortcut);
    return message;
  }

  private static String rawMessage(final IAST list, String message, int maximumLength) {
    for (int i = 2; i < list.size(); i++) {
      message =
          Strings.CS.replace(message, "`" + (i - 1) + "`", shorten(list.get(i), maximumLength));
    }
    return message;
  }

  /**
   * Shorten the output string generated from <code>expr</code> to a maximum length of
   * {@link Config#SHORTEN_STRING_LENGTH} characters. Insert <code>&lt;&lt;SHORT&gt;&gt;</code> as
   * substitute in the middle of the expression if necessary.
   *
   * @param expr
   * @return
   */
  /**
   * Maximum number of nodes {@link #shorten(IExpr, int)} walks before it gives up on rendering an
   * expression and describes it structurally instead.
   */
  private static final int MAX_SHORTEN_NODES = 10000;

  public static String shorten(IExpr expr) {
    return shorten(expr, Config.SHORTEN_STRING_LENGTH);
  }

  /**
   * Shorten the output string generated from <code>expr</code> to a maximum length of <code>
   * maximuLength</code> characters. Insert <code>&lt;&lt;SHORT&gt;&gt;</code> as substitute of the
   * middle in the expression if necessary.
   *
   * @param expr
   * @param maximumLength the maximum length of the result string.
   * @return
   */
  public static String shorten(IExpr expr, int maximumLength) {
    if (isOversized(expr, MAX_SHORTEN_NODES)) {
      // Rendering first and trimming afterwards cannot bound anything: nested toString() calls
      // re-render shared sub-expressions, so the string can grow exponentially in the number of
      // nodes and a message can end up costing far more than the evaluation it reports on. Such an
      // expression cannot fit into maximumLength anyway, so name it structurally instead.
      IExpr head = expr.head();
      return (head.isSymbol() ? head.toString() : "") + "[<<SHORT>>]";
    }
    return shorten(expr.toString(), maximumLength);
  }

  /**
   * Walk <code>expr</code> and stop as soon as more than <code>maximumNodes</code> nodes have been
   * visited. Shared sub-expressions are visited once per occurrence, so the number of visits
   * estimates what rendering the expression would cost, not how many distinct nodes it has.
   *
   * @param expr
   * @param maximumNodes the number of nodes after which the walk gives up
   * @return <code>true</code> if the walk was stopped by <code>maximumNodes</code>
   */
  private static boolean isOversized(IExpr expr, int maximumNodes) {
    ArrayDeque<IExpr> stack = new ArrayDeque<IExpr>();
    stack.push(expr);
    int visited = 0;
    while (!stack.isEmpty()) {
      if (++visited > maximumNodes) {
        return true;
      }
      IExpr current = stack.pop();
      if (current.isAST()) {
        IAST ast = (IAST) current;
        for (int i = 0; i < ast.size(); i++) {
          stack.push(ast.get(i));
        }
      } else if (current instanceof IDataExpr) {
        // DataExpr#toString() renders the wrapped expression, so it has to be walked as well
        Object data = ((IDataExpr<?>) current).toData();
        if (data instanceof IExpr) {
          stack.push((IExpr) data);
        }
      }
    }
    return false;
  }

  /**
   * Shorten the output string to a maximum length of <code>
   * maximuLength</code> characters. Insert <code>&lt;&lt;SHORT&gt;&gt;</code> as substitute in the
   * middle of the expression if necessary.
   *
   * @param str
   * @param maximumLength
   * @return
   */
  public static String shorten(String str, int maximumLength) {
    if (str.length() > maximumLength) {
      StringBuilder buf = new StringBuilder(maximumLength);
      int halfLength = (maximumLength / 2) - 14;
      buf.append(str.substring(0, halfLength));
      buf.append("<<SHORT>>");
      buf.append(str.substring(str.length() - halfLength));
      return buf.toString();
    }
    return str;
  }

  /**
   * Compile the template into an object hierarchy representation for the
   * <a href="https://github.com/PebbleTemplates/pebble">Pebble template engine</a>.
   *
   * @param templateStr
   * @return
   */
  private static PebbleTemplate templateCompile(String templateStr) {
    List<RenderableNode> nodes = new ArrayList<>();
    final int length = templateStr.length();
    int currentPosition = 0;
    int counter = 1;
    int lastLineNumber = 0;
    int lineNumber = 0;
    int lastPosition = 0;
    while (currentPosition < length) {
      char ch = templateStr.charAt(currentPosition++);
      if (ch == '\n') {
        lineNumber++;
        continue;
      }
      if (ch == '`') {
        if (lastPosition < currentPosition - 1) {
          nodes.add(new TextNode(templateStr.substring(lastPosition, currentPosition - 1),
              lastLineNumber));
          lastPosition = currentPosition;
          lastLineNumber = lineNumber;
        }

        int j = currentPosition;
        StringBuilder nameBuf = new StringBuilder();
        while (j < length) {
          char nextCh = templateStr.charAt(j++);
          if (nextCh == '`') {
            if (j == currentPosition + 1) {
              nameBuf.append(counter++);
            }
            currentPosition = j;
            break;
          }
          nameBuf.append(nextCh);
        }
        Expression<?> expression = new ContextVariableExpression(nameBuf.toString(), lineNumber);
        nodes.add(new PrintNode(expression, lineNumber));
        lastPosition = currentPosition;
        lastLineNumber = lineNumber;
      }
    }
    if (lastPosition < length) {
      nodes.add(new TextNode(templateStr.substring(lastPosition, length), lineNumber));
      lastPosition = currentPosition;
    }
    BodyNode body = new BodyNode(0, nodes);
    RootNode rootNode = new RootNode(body);
    return new PebbleTemplateImpl(PebbleHolder.PEBBLE_ENGINE, rootNode, templateStr);
  }

  /**
   * Render the template with the assigned context variable strings.
   *
   * @param templateString the template which should be rendered
   * @param outputWriter use {@link Writer#toString()} to get the rendered result
   * @param context the assigned variables which should be rendered in the template
   * @throws IOException
   */
  private static void templateApply(String templateString, Writer outputWriter,
      Map<String, Object> context) throws IOException {
    PebbleCache<Object, PebbleTemplate> cache = PebbleHolder.PEBBLE_ENGINE.getTemplateCache();
    PebbleTemplate template =
        cache.computeIfAbsent(templateString, x -> templateCompile(templateString));

    template.evaluate(outputWriter, context);
  }

  /**
   * Render the template string with the <code>args</code> parameters. Typically the <code>args
   * </code> are a <code>List</code> or an <code>Association</code> expressiosn, otherwise the
   * <code>args</code> parameter will be ignored.
   *
   * @param templateStr
   * @param args a <code>List</code> or an <code>Association</code> expression
   * @return the rendered template as an {@link IStringX} expression
   */
  public static IStringX templateApply(String templateStr, IExpr args) {
    String str = templateRender(templateStr, args);
    return F.stringx(str);
  }

  /**
   * Render the template string with the <code>args</code> parameters. Typically the <code>args
   * </code> are a <code>List</code> or an <code>Association</code> expression, otherwise the <code>
   * args</code> parameter will be ignored.
   *
   * @param templateStr
   * @param args
   * @return the rendered template as a {@link String} expression
   */
  public static String templateRender(String templateStr, IExpr args) {
    try {
      Map<String, Object> context = new HashMap<>();
      if (args.isListOrAssociation()) {

        if (args.isList()) {
          IAST list = (IAST) args;
          for (int i = 1; i < list.size(); i++) {
            context.put(Integer.toString(i), list.get(i).toString());
          }
        } else if (args.isAssociation()) {
          IAssociation assoc = (IAssociation) args;
          for (int i = 1; i < assoc.size(); i++) {
            IAST rule = assoc.getRule(i);
            IExpr lhs = rule.arg1();
            IExpr rhs = rule.arg2();
            context.put(lhs.toString(), rhs.toString());
          }
        }
      } else if (args.isPresent()) {
        // one parameter which is not a list fills the first slot, so that
        // `StringTemplate["<script src=\"``\"></script>"][path]` is the script tag for that path
        context.put("1", args.toString());
      }
      Writer writer = new StringBuilderWriter();
      templateApply(templateStr, writer, context);
      return writer.toString();
    } catch (IOException e) {
      // LOGGER.error("IOFunctions.templateRender()", e);
    }
    return templateStr;
  }

  /**
   * Render the template string with the <code>args</code> string parameters.
   *
   * @param templateStr
   * @param args
   * @return
   */
  public static String templateRender(String templateStr, String[] args) {
    try {
      Map<String, Object> context = new HashMap<>();
      int i = 1;
      for (String str : args) {
        context.put(Integer.toString(i++), str);
      }
      Writer writer = new StringBuilderWriter();
      templateApply(templateStr, writer, context);
      return writer.toString();
    } catch (IOException e) {
      // LOGGER.error("IOFunctions.templateRender() failed", e);
    }
    return templateStr;
  }


  /**
   * A <code>Throw[]</code> or <code>Abort[]</code> which was evaluated inside a built-in function
   * (for example in a user supplied test or ordering function) must reach the enclosing
   * <code>Catch[]</code> or <code>CheckAbort[]</code> and is never reported as an error of that
   * built-in function.
   *
   * @param exception
   */
  private static void rethrowThrowOrAbort(Throwable exception) {
    if (exception instanceof ThrowException) {
      throw (ThrowException) exception;
    }
    if (exception instanceof AbortException) {
      throw (AbortException) exception;
    }
  }

  /**
   * Rethrow an exception which no evaluation step may swallow: an interrupt, a time or memory
   * limit, <code>Exit</code>, and the control flow of the user's program, <code>Throw</code> and
   * <code>Abort</code>. To be called first in a <code>catch (RuntimeException rex)</code> which
   * takes any other failure for "no value". An evaluation which was aborted because of an internal
   * failure is such a failure too.
   */
  public static void rethrowsInterruptException(Exception e) {
    if (e instanceof ThrowException
        || (e instanceof AbortException && ((AbortException) e).isRequested())) {
      throw (RuntimeException) e;
    }
    if (e instanceof ApfloatInterruptedException || e instanceof PreemptingException
        || e instanceof TimeoutException || MemoryLimits.isExceeded(e)) {
      throw (RuntimeException) e;
    }
    if (e instanceof ExitException) {
      // Exit[] / Quit[] end the whole process, so no evaluation may swallow them
      throw (ExitException) e;
    }
    if (e instanceof RuntimeException && e.getCause() instanceof InterruptedException) {
      throw (RuntimeException) e;
    }
  }
}
