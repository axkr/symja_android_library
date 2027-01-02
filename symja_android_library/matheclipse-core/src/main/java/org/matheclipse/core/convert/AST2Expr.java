package org.matheclipse.core.convert;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import javax.annotation.concurrent.NotThreadSafe;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.NumStr;
import org.matheclipse.core.expression.RepeatedPattern;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.parser.client.ast.ASTNode;
import org.matheclipse.parser.client.ast.FloatNode;
import org.matheclipse.parser.client.ast.FractionNode;
import org.matheclipse.parser.client.ast.FunctionNode;
import org.matheclipse.parser.client.ast.IntegerNode;
import org.matheclipse.parser.client.ast.Pattern2Node;
import org.matheclipse.parser.client.ast.Pattern3Node;
import org.matheclipse.parser.client.ast.PatternNode;
import org.matheclipse.parser.client.ast.StringNode;
import org.matheclipse.parser.client.ast.SymbolNode;
import org.matheclipse.parser.client.eval.DoubleNode;
import org.matheclipse.parser.trie.SuggestTree;
import org.matheclipse.parser.trie.TrieMatch;

/**
 * Converts a parsed <code>org.matheclipse.parser.client.ast.ASTNode</code> expression into an IExpr
 * expression
 */
@NotThreadSafe
public class AST2Expr {

  public static final String[] UPPERCASE_SYMBOL_STRINGS = {"C", "D", "E", "I", "N", "O"};

  public static final String[] PHYSICAL_CONSTANTS_STRINGS =
      {"AvogadroConstant", "BohrRadius", "UniverseAge"};

  public static final String[] DOLLAR_STRINGS = {"$Aborted", "$Assumptions", "$BaseDirectory",
      "$Cancel", "$CharacterEncoding", "$Context", "$CreationDate", "$ContextPath",
      "$DisplayFunction", "$Failed", "$HistoryLength", "$HomeDirectory", //
      "$Input", "$InputFileName", "$IterationLimit", "$Line", "$MachineEpsilon",
      "$MachinePrecision", "$MaxMachineNumber", "$MessageList", "$MinMachineNumber", "$Notebooks",
      "$OperatingSystem", "$OutputSizeLimit", "$Packages", "$Path", "$PathnameSeparator",
      "$PerformanceGoal", "$PrePrint", "$PreRead", "$RecursionLimit", "$RootDirectory", "$Scaling",
      "$ScriptCommandLine", "$ScriptInputString", "$SystemCharacterEncoding", "$SystemMemory",
      "$TemporaryDirectory", "$UserBaseDirectory", "$UserName", "$Version"};

  public static final String[] SYMBOL_STRINGS = {"AlignmentPoint", "BaselinePosition",
      "ContentSelectable", "CoordinatesToolOptions", "FormatType", "FrameLabel", "FrameTicksStyle",
      "ImageMargins", "ImagePadding", "LabelStyle", "PlotRangeClipping", "PlotRegion",
      "PreserveImageOptions", "RotateLabel", //
      "AbsolutePointSize", "AbsoluteThickness", "AccuracyGoal", "All", "AllowedHeads",
      "AllowShortContext", "Algebraics", "Antisymmetric", "AspectRatio", "Automatic", "Axis",
      "Axes", "AxesEdge", "AxesLabel", "AxesOrigin", "AxesStyle", "Background", "BarOrigin",
      "BarSpacing", "BaseStyle", "BetweennessCentrality", "Black", "Blue", "Booleans", "Bottom",
      "Boxed", "BoxRatios", "Brown", "Byte", "Center", "Character", "CharacterEncoding",
      "ChartLabels", "ChartLegends", "ChartStyle", "ColorFunction", "ColorFunctionScaling",
      "CompilationOptions", "CompilationTarget", "ColorSpace", "ComplexInfinity", "Catalan",
      "CoefficientDomain", "Complexes", "ComplexityFunction", "Constant", "Constants", "Contours",
      "ContourShading", "ContourStyle", "Cyan", "Dashed", "DarkGray", "DataRange", "DefaultValue",
      "Degree", "DegreeLexicographic", "DegreeReverseLexicographic", "Delimiters", "DigitCharacter",
      "DirectedEdges", "DisplayFunction", "Disputed", "DistanceFunction", "DotDashed", "Dotted",
      "EdgeLabels", "EdgeShapeFunction", "EdgeStyle", "EliminationOrder", "EndOfFile", "EndOfLine",
      "EndOfString", "Epilog", "EulerGamma", "Expression", "Extension", "ExtentSize", "False",
      "Filling", "FillingStyle", "Flat", "Float", "FontColor", "FontFamily", "FontSize",
      "FourierParameters", "Frame", "FrameMargins", "FrameStyle", "FrameTicks", "Full",
      "GaussianIntegers", "General", "GenerateConditions", "GeneratedParameters", "Glaisher",
      "GoldenAngle", "GoldenRatio", "GraphLayout", "Gray", "Green", "GridLines", "GridLinesStyle",
      "Heads", "HexidecimalCharacter", "HoldAll", "HoldComplete", "HoldAllComplete", "HoldFirst",
      "HoldRest", "IgnoreCase", "Indeterminate", "Inherited", "Infinity", "InsertionFunction",
      "Inset", "Integer", "Integers", "InterpolationOrder", "Joined", "KeyAbsent", "Khinchin",
      "LabelingFunction", "LabelingSize", "Large", "Left", "Legended", "LetterCharacter",
      "Lexicographic", "Lighting", "LightBlue", "LightBrown", "LightCyan", "LightGray",
      "LightGreen", "LightMagenta", "LightOrange", "LightPink", "LightPurple", "LightRed",
      "LightYellow", "Listable", "Locked", "LongForm", "MachinePrecision", "Magenta", "Matrices",
      "MaxIterations", "MaxPlotPoints", "MaxPoints", "MaxRecursion", "MaxRoots", "Mesh", "Medium",
      "Method", "Modulus", "MonomialOrder", "NegativeDegreeLexicographic",
      "NegativeDegreeReverseLexicographic", "NegativeLexicographic", "NegativeIntegers",
      "NegativeRationals", "NegativeReals", "NHoldAll", "NHoldFirst", "NHoldRest", "None",
      "NonConstants", "NonNegativeIntegers", "NonNegativeRationals", "NonNegativeReals", "Nothing",
      "Nonexistent", "NotApplicable", "NotAvailable", "Now", "Null", "Number", "NumberString",
      "NumericFunction", "OneIdentity", "Orange", "Orderless", "Overlaps", "PerformanceGoal", "Pi",
      "Pink", "PlotLabel", "PlotLabels", "PlotLegends", "PlotPoints", "PlotRange",
      "PlotRangePadding", "PlotStyle", "PositiveIntegers", "PositiveRationals", "PositiveReals",
      "Parallelization", "PrecisionGoal", "Primes", "Prolog", "Protected", "Purple",
      "RationalFunctions", "Rationals", "ReadProtected", "Real", "Record", "RecordSeparators",
      "Red", "Reals", "Right", "RoundingRadius", "RuntimeAttributes", "RuntimeOptions", "SameTest",
      "ScalingFunctions", "Second", "SeriesTermGoal", "SequenceHold", "SetSystemOptions", "Small",
      "StereochemistryElements", "SystemOptions", "SlotAbsent", "SpanFromAbove", "SpanFromBoth",
      "SpanFromLeft", "SplineClosed", "SplineDegree", "SplineKnots", "SplineWeights",
      "StandardBlue", "StandardBrown", "StandardCyan", "StandardGray", "StandardGreen",
      "StandardMagenta", "StandardOrange", "StandardPink", "StandardPurple", "StandardRed",
      "StandardYellow", "StaticsVisible", "StartOfLine", "StartOfString", "Strict", "String",
      "Symbol", "TableAlignments", "TableDepth", "TableDirections", "TableHeadings", "TableSpacing",
      "TargetFunctions", "TestID", "Thick", "Thin", "Ticks", "Tiny", "TicksStyle", "Today",
      "Tolerance", "TooLarge", "Top", "Transparent", "Trig", "True", "Unknown", "UseTypeChecking",
      "Variable", "Vectors", "VertexLabels", "VertexShapeFunction", "VertexSize", "VertexStyle",
      "ViewPoint", "White", "Whitespace", "WhitespaceCharacter", "WignerD", "Word", "WordCharacter",
      "WordSeparators", "WorkingPrecision", "Yellow", "ZeroSymmetric", "ZeroTest"};

  // START_FUNCTION_SYMBOLS

  public static final String[] FUNCTION_STRINGS = {"$AddOnsDirectory", "$BasePacletsDirectory",
      "$BoxForms", "$ByteOrdering", "$CacheBaseDirectory", "$CharacterEncodings", "$CommandLine",
      "$ContextAliases", "$DateStringFormat", "$DefaultFont", "$Echo", "$ExportFormats",
      "$GeoLocation", "$GeoLocationSource", "$ImportFormats", "$InitialDirectory",
      "$InstallationDirectory", "$Language", "$LaunchDirectory", "$MachineName",
      "$MaxExtraPrecision", "$MaxPrecision", "$Messages", "$MinPrecision", "$ModuleNumber",
      "$Output", "$OutputForms", "$ParentLink", "$ParentProcessID", "$Post", "$Pre", "$PrintForms",
      "$ProcessID", "$ProcessorType", "$ProgressReporting", "$SessionID", "$StandardOutputStream",
      "$SyntaxHandler", "$SystemID", "$SystemTimeZone", "$SystemWordLength", "$TimedOut",
      "$TimeUnit", "$TimeZone", "$TopDirectory", "$UnitSystem", "$UserAddOnsDirectory",
      "$UserBasePacletsDirectory", "$UserDocumentsDirectory", "$VersionNumber", "AASTriangle",
      "AbelianGroup", "Abort", "AbortProtect", "Above", "Abs", "AbsArg", "AbsArgPlot",
      "AbsoluteCorrelationFunction", "AbsoluteDashing", "AbsoluteCorrelation", "AbsoluteFileName",
      "AbsoluteOptions", "AbsoluteTime", "AbsoluteTiming", "AccountingForm", "Accumulate",
      "Accuracy", "ActionMenu", "Activate", "AcyclicGraphQ", "AddSides", "AddTo", "AddToClassPath",
      "AdjacencyGraph", "AdjacencyList", "AdjacencyMatrix", "Adjugate", "AdjustmentBox",
      "AffineStateSpaceModel", "AffineTransform", "After", "AggregateBy", "AiryAi", "AiryAiPrime",
      "AiryAiZero", "AiryBi", "AiryBiPrime", "AiryBiZero", "AlgebraicIntegerQ", "AlgebraicNumber",
      "AlgebraicNumberDenominator", "AlgebraicNumberNorm", "AlgebraicNumberPolynomial",
      "AlgebraicNumberQ", "AlgebraicNumberTrace", "AlgebraicUnitQ", "Alignment", "AllMatch",
      "AllowedDimensions", "AllPoints", "AllSameBy", "AllTrue", "Alpha", "Alphabet",
      "AlphabeticOrder", "AlphabeticSort", "AlphaChannel", "AlternatingFactorial",
      "AlternatingGroup", "AlternatingHarmonicNumber", "AlternativeHypothesis", "Alternatives",
      "AltitudeMethod", "AmbientLight", "And", "AndersonDarlingTest", "AngerJ", "AngleBisector",
      "AngleBracket", "AnglePath", "AnglePath3D", "AngleVector", "AngularGauge", "Animate",
      "AnimationDirection", "AnimationRate", "AnimationRepetitions", "AnimationRunning", "Animator",
      "Annotation", "AnnotationDelete", "AnnotationKeys", "AnnotationRules", "AnnotationValue",
      "Annuity", "AnnuityDue", "Annulus", "Antialiasing", "Antihermitian", "AntihermitianMatrixQ",
      "AntisymmetricMatrixQ", "AnyMatch", "AnyOrder", "AnyTrue", "Apart", "ApartSquareFree",
      "Appearance", "AppearanceElements", "AppellF1", "AppellF2", "AppellF3", "AppellF4", "Append",
      "AppendTo", "Apply", "ApplySides", "ApplyTo", "ArcCos", "ArcCosDegrees", "ArcCosh", "ArcCot",
      "ArcCotDegrees", "ArcCoth", "ArcCsc", "ArcCscDegrees", "ArcCsch", "ArcCurvature", "ArcLength",
      "ArcSec", "ArcSecDegrees", "ArcSech", "ArcSin", "ArcSinDegrees", "ArcSinDistribution",
      "ArcSinh", "ArcTan", "ArcTanDegrees", "ArcTanh", "Area", "Arg", "ArgMax", "ArgMin",
      "ARIMAProcess", "ArithmeticGeometricMean", "ARMAProcess", "Around", "AroundReplace",
      "ARProcess", "Array", "ArrayComponents", "ArrayDepth", "ArrayDot", "ArrayExpand",
      "ArrayFilter", "ArrayFlatten", "ArrayMesh", "ArrayPad", "ArrayPlot", "ArrayQ", "ArrayReduce",
      "ArrayResample", "ArrayReshape", "ArrayRules", "ArraySimplify", "ArraySymbol", "Arrays",
      "Arrow", "Arrow3DBox", "ArrowBox", "Arrowheads", "ASATriangle", "Assert",
      "AssessmentFunction", "AssessmentResultObject", "AssociateTo", "Association",
      "AssociationComap", "AssociationFormat", "AssociationMap", "AssociationQ",
      "AssociationThread", "Assuming", "Assumptions", "AstroAngularSeparation", "AstroBackground",
      "AstroCenter", "AstroDistance", "AstroGraphics", "AstroGridLines", "AstroGridLinesStyle",
      "AstronomicalData", "AstroPosition", "AstroProjection", "AstroRange", "AstroRangePadding",
      "AstroReferenceFrame", "AstroRiseSet", "AstroStyling", "AstroSubpoint", "AstroZoomLevel",
      "Asymptotic", "AsymptoticEqual", "AsymptoticEquivalent", "AsymptoticGreater",
      "AsymptoticGreaterEqual", "AsymptoticLess", "AsymptoticLessEqual", "AsymptoticSolve",
      "AsymptoticDSolveValue", "AsymptoticIntegrate", "AsymptoticRSolveValue", "Atom", "AtomCount",
      "AtomDiagramCoordinates", "AtomList", "AtomQ", "Attributes", "Audio", "AudioAmplify",
      "AudioCapture", "AudioChannelCombine", "AudioChannels", "AudioChannelSeparate", "AudioData",
      "AudioIntervals", "AudioJoin", "AudioLength", "AudioLocalMeasurements", "AudioMeasurements",
      "AudioNormalize", "AudioOverlay", "AudioPad", "AudioPitchShift", "AudioPlot", "AudioQ",
      "AudioReverse", "AudioSampleRate", "AudioTrim", "AudioType", "AugmentedSymmetricPolynomial",
      "AutoAction", "AutoDelete", "AutoRemove", "AutorunSequencing", "AxisObject", "Backslash",
      "Backsubstitution", "Ball", "Band", "BandpassFilter", "BandstopFilter",
      "BarabasiAlbertGraphDistribution", "BarChart", "BarChart3D", "BarLegend", "BarnesG",
      "BartlettHannWindow", "BartlettWindow", "BaseDecode", "BaseEncode", "BaseForm", "Baseline",
      "BatesDistribution", "BattleLemarieWavelet", "Because", "BeckmannDistribution", "Beep",
      "Before", "Begin", "BeginPackage", "BeginTestSection", "BellB", "BellY", "Below",
      "BenfordDistribution", "BeniniDistribution", "BenktanderGibratDistribution",
      "BenktanderWeibullDistribution", "BernoulliB", "BernoulliDistribution",
      "BernoulliGraphDistribution", "BernoulliProcess", "BernsteinBasis", "BesselFilterModel",
      "BesselI", "BesselJ", "BesselJZero", "BesselK", "BesselY", "BesselYZero", "Beta",
      "BetaBinomialDistribution", "BetaDistribution", "BetaNegativeBinomialDistribution",
      "BetaPrimeDistribution", "BetaRegularized", "Between", "BezierCurve", "BezierCurveBox",
      "BezierFunction", "BilateralFilter", "Binarize", "BinaryDeserialize", "BinaryDistance",
      "BinaryFormat", "BinaryImageQ", "BinaryRead", "BinaryReadList", "BinarySerialize",
      "BinaryWrite", "BinCounts", "BinLists", "Binomial", "BinomialDistribution", "BinomialProcess",
      "BinormalDistribution", "BioMolecule", "BioMoleculeAlign", "BioMoleculeQ", "BioMoleculeValue",
      "BiorthogonalSplineWavelet", "BioSequence", "BioSequenceBackTranslateList",
      "BioSequenceComplement", "BioSequenceInstances", "BioSequenceModify", "BioSequenceQ",
      "BioSequenceReverseComplement", "BioSequenceTranscribe", "BioSequenceTranslate",
      "BipartiteGraphQ", "BirnbaumImportance", "BirnbaumSaundersDistribution", "BitAnd", "BitClear",
      "BitFlip", "BitGet", "BitLength", "BitNot", "BitOr", "BitSet", "BitShiftLeft",
      "BitShiftRight", "BitXor", "BiweightMidvariance", "BlackmanHarrisWindow",
      "BlackmanNuttallWindow", "BlackmanWindow", "Blank", "BlankNullSequence", "BlankSequence",
      "Blend", "Block", "BlockDiagonalMatrix", "BlockMap", "BlockRandom", "BlomqvistBeta", "Blur",
      "BodePlot", "BohmanWindow", "Bold", "Bond", "BondCount", "BondList", "BondQ", "Bookmarks",
      "Boole", "BooleanConvert", "BooleanCountingFunction", "BooleanFunction", "BooleanMaxterms",
      "BooleanMinimize", "BooleanMinterms", "BooleanQ", "BooleanRegion", "BooleanStrings",
      "BooleanTable", "BooleanVariables", "BorelTannerDistribution", "BottomHatTransform",
      "BoundaryMeshRegion", "BoundaryMeshRegionQ", "BoundaryStyle", "BoundedRegionQ",
      "BoundingRegion", "BoxData", "BoxMatrix", "BoxStyle", "BoxWhiskerChart", "Bra",
      "BracketingBar", "BrayCurtisDistance", "Break", "BrownianBridgeProcess", "BSplineBasis",
      "BSplineCurve", "BSplineFunction", "BSplineSurface", "BubbleChart", "BubbleChart3D",
      "BubbleHistogram", "BubbleSizes", "BulletGauge", "ButterflyGraph", "ButterworthFilterModel",
      "Button", "ButtonBar", "ButtonBox", "ByteArray", "ByteArrayQ", "ByteArrayToString",
      "ByteCount", "ByteOrdering", "CachedValue", "CalendarConvert", "CalendarType",
      "CalibratedSystemModel", "Callout", "CalloutMarker", "CanberraDistance", "Cancel",
      "CancelButton", "CandlestickChart", "CanonicalGraph", "CanonicalName", "CantorMesh",
      "CantorStaircase", "Cap", "CapForm", "CapitalDifferentialD", "Capitalize", "CapsuleShape",
      "CaputoD", "CardinalBSplineBasis", "CarlsonRC", "CarlsonRD", "CarlsonRE", "CarlsonRF",
      "CarlsonRG", "CarlsonRJ", "CarmichaelLambda", "CartesianProduct", "Cases", "Cashflow",
      "Casoratian", "CatalanNumber", "Catch", "CategoricalDistribution", "Catenate",
      "CauchyDistribution", "CauchyMatrix", "CauchyWindow", "CayleyGraph", "CDF", "CDFWavelet",
      "Ceiling", "CelestialSystem", "Cell", "CellBaseline", "CellGroupData", "Cells",
      "CellularAutomaton", "CensoredDistribution", "CenterArray", "CenterDot", "CenteredInterval",
      "CentralFeature", "CentralMoment", "CentralMomentGeneratingFunction", "Cepstrogram",
      "CepstrumArray", "CForm", "ChampernowneNumber", "CharacterCounts", "CharacteristicFunction",
      "CharacteristicPolynomial", "CharacterName", "CharacterNormalize", "CharacterRange",
      "Characters", "ChartBaseStyle", "ChartElementData", "ChartElementFunction", "ChartElements",
      "ChartLayout", "Chebyshev1FilterModel", "Chebyshev2FilterModel", "ChebyshevT", "ChebyshevU",
      "Check", "CheckAbort", "CheckArguments", "Checkbox", "CheckboxBar", "ChemicalConvert",
      "ChemicalData", "ChemicalFormula", "ChemicalReaction", "ChessboardDistance",
      "ChiDistribution", "ChineseRemainder", "ChiSquareDistribution", "CholeskyDecomposition",
      "Chop", "ChromaticPolynomial", "Circle", "CircleBox", "CircleDot", "CircleMinus",
      "CirclePlus", "CirclePoints", "CircleThrough", "CircleTimes", "CirculantGraph",
      "CircularArcThrough", "CircumscribedBall", "Circumsphere", "CityData", "ClassifierFunction",
      "ClassifierMeasurements", "ClassifierMeasurementsObject", "Classify", "Clear", "ClearAll",
      "ClearAttributes", "ClearSystemCache", "ClebschGordan", "ClickPane", "Clip", "ClippingStyle",
      "ClipPlanes", "ClipPlanesStyle", "Clock", "ClockGauge", "Close", "CloseKernels",
      "ClosenessCentrality", "Closing", "CloudExport", "ClusterClassify", "ClusteringComponents",
      "ClusteringTree", "CMYKColor", "Coarse", "CodeConcreteParse", "CodeParse", "CodeTokenize",
      "Coefficient", "CoefficientArrays", "CoefficientList", "CoefficientRules", "Cofactor",
      "CoifletWavelet", "Collect", "CollinearPoints", "Colon", "ColorBalance", "ColorCombine",
      "ColorConvert", "ColorData", "ColorDataFunction", "ColorDistance", "Colorize", "ColorNegate",
      "ColorOutput", "ColorProfileData", "ColorQ", "ColorQuantize", "ColorReplace", "ColorRules",
      "ColorSeparate", "ColorSetter", "ColorSlider", "Column", "ColumnAlignments", "ColumnForm",
      "ColumnKeys", "ColumnSpacings", "ColumnWidths", "Comap", "ComapApply", "CombinerFunction",
      "Commonest", "CommonestFilter", "CommonUnits", "CommunityGraphPlot", "CompanionMatrix",
      "CompatibleUnitQ", "Compile", "CompiledFunction", "CompilePrint", "Complement",
      "CompleteGraph", "CompleteGraphQ", "CompleteKaryTree", "Complex", "ComplexArrayPlot",
      "ComplexContourPlot", "ComplexExpand", "ComplexListPlot", "ComplexPlot", "ComplexPlot3D",
      "ComplexRegionPlot", "ComplexStreamPlot", "ComplexVectorPlot", "ComponentExpand",
      "ComponentMeasurements", "ComposeList", "ComposeSeries", "CompositeQ", "Composition",
      "CompoundExpression", "CompoundPoissonDistribution", "Compress", "CompressedData",
      "CompressionLevel", "Condition", "ConditionalExpression", "Conditioned", "Cone",
      "ConfidenceLevel", "Confirm", "ConfirmAssert", "ConfirmBy", "ConfirmMatch", "ConfirmQuiet",
      "Congruent", "ConicHullRegion", "Conjugate", "ConjugateTranspose", "Conjunction",
      "ConnectedComponents", "ConnectedGraphComponents", "ConnectedGraphQ",
      "ConnectedMeshComponents", "ConnectedMoleculeComponents", "ConnectedMoleculeQ",
      "ConnectSystemModelComponents", "ConnectSystemModelController", "ConnesWindow",
      "ConstantArray", "ConstantImage", "ConstantRegionQ", "Construct", "ContainsAll",
      "ContainsAny", "ContainsExactly", "ContainsNone", "ContainsOnly", "ContentSize", "Context",
      "Contexts", "Continue", "ContinuedFraction", "ContinuedFractionK", "ContinuousAction",
      "ContinuousWaveletData", "ContinuousWaveletTransform", "ContourIntegrate", "ContourLabels",
      "ContourLines", "ContourPlot", "ContourPlot3D", "ContraharmonicMean", "Control",
      "ControlActive", "ControllabilityGramian", "ControllabilityMatrix",
      "ControllableDecomposition", "ControllableModelQ", "ControllerLinking",
      "ControllerManipulate", "ControllerMethod", "ControllerPath", "ControlPlacement",
      "ControlType", "Convergents", "ConvexHull", "ConvexHullMesh", "ConvexHullRegion",
      "ConvexPolygonQ", "ConvexPolyhedronQ", "ConvexRegionQ", "Convolve", "CoordinateBoundingBox",
      "CoordinateBoundingBoxArray", "CoordinateBounds", "CoordinateBoundsArray",
      "CoordinateTransform", "CoordinateTransformData", "CoplanarPoints", "CoprimeQ", "Coproduct",
      "CopyDirectory", "CopyFile", "CornerFilter", "CornerNeighbors", "Correlation",
      "CorrelationDistance", "CorrelationFunction", "Cos", "CosDegrees", "Cosh", "CoshIntegral",
      "CosineDistance", "CosineWindow", "CosIntegral", "Cot", "CotDegrees", "Coth", "CoulombF",
      "CoulombG", "CoulombH1", "CoulombH2", "Count", "CountDistinct", "CountDistinctBy",
      "CountRoots", "CountryData", "Counts", "CountsBy", "Covariance", "CovarianceFunction",
      "CoxianDistribution", "CramerVonMisesTest", "CreateArchive", "CreateDataStructure",
      "CreateDataSystemModel", "CreateDirectory", "CreateFile", "CreateIntermediateDirectories",
      "CreateSystemModel", "CreateTemporary", "CreateUUID", "CreateWindow", "CriterionFunction",
      "Cross", "CrossingDetect", "CrossMatrix", "Csc", "CscDegrees", "Csch", "Cube", "CubeRoot",
      "Cubics", "Cuboid", "Cumulant", "CumulantGeneratingFunction", "Cup", "CupCap", "Curl",
      "CurrencyConvert", "CurrentValue", "Curry", "CurryApplied", "CurveClosed", "CycleGraph",
      "CycleIndexPolynomial", "Cycles", "CyclicGroup", "Cyclotomic", "Cylinder",
      "CylindricalDecomposition", "DagumDistribution", "DamerauLevenshteinDistance", "Darker",
      "Dashing", "DataDistribution", "DataReversed", "Dataset", "DatasetDisplayFormat",
      "DatasetTheme", "DataStructure", "DataStructureQ", "Date", "DateBounds", "Dated",
      "DateDifference", "DatedUnit", "DateFormat", "DateGranularity", "DateInterval", "DateList",
      "DateListLogPlot", "DateListPlot", "DateListStepPlot", "DateObject", "DateObjectQ",
      "DateOverlapsQ", "DatePattern", "DatePlus", "DateRange", "DateSelect", "DateString",
      "DateValue", "DateWithinQ", "DaubechiesWavelet", "DavisDistribution", "DawsonF", "DayCount",
      "DayHemisphere", "DaylightQ", "DayMatchQ", "DayName", "DayNightTerminator", "DayPlus",
      "DayRange", "DayRound", "DeBruijnGraph", "DeBruijnSequence", "Decapitalize", "DecimalForm",
      "DeclarePackage", "Decrement", "Decompose", "Decrypt", "DedekindEta", "DedekindNumber",
      "Default", "DefaultBaseStyle", "DefaultButton", "DefaultDuration", "DefaultLabelStyle",
      "DefaultPrintPrecision", "DefaultValues", "Defer", "DefineOutputStreamMethod", "Definition",
      "DegreeCentrality", "DegreeGraphDistribution", "Deinitialization", "Del", "DelaunayMesh",
      "Delete", "DeleteAdjacentDuplicates", "DeleteBorderComponents", "DeleteCases",
      "DeleteContents", "DeleteDirectory", "DeleteDuplicates", "DeleteDuplicatesBy",
      "DeleteElements", "DeleteFile", "DeleteMissing", "DeleteObject", "DeleteSmallComponents",
      "DeleteStopwords", "DeleteWithContents", "DelimitedSequence", "Delimiter", "Dendrogram",
      "Denominator", "DensityHistogram", "DensityPlot", "DensityPlot3D", "DependentVariables",
      "Deploy", "Deployed", "Depth", "Derivative", "DerivativeFilter", "DesignMatrix", "Det",
      "DGaussianWavelet", "Diagonal", "DiagonalizableMatrixQ", "DiagonalMatrix", "DiagonalMatrixQ",
      "Dialog", "DialogInput", "DialogNotebook", "DialogReturn", "Diamond", "DiamondMatrix",
      "DiceDissimilarity", "DictionaryLookup", "DictionaryWordQ", "DifferenceDelta",
      "DifferenceQuotient", "DifferenceRoot", "Differences", "DifferentialD", "DiffusionPDETerm",
      "DigitalSignature", "DigitBlock", "DigitCount", "DigitQ", "DigitSum", "DihedralAngle",
      "DihedralGroup", "Dilation", "DimensionalCombinations", "DimensionReduce",
      "DimensionReducerFunction", "DimensionReduction", "Dimensions", "DiracComb", "DiracDelta",
      "DirectedEdge", "DirectedGraph", "DirectedGraphQ", "DirectedInfinity", "Direction",
      "DirectionalLight", "Directive", "Directory", "DirectoryName", "DirectoryQ", "DirectoryStack",
      "DirichletBeta", "DirichletCharacter", "DirichletCondition", "DirichletConvolve",
      "DirichletDistribution", "DirichletEta", "DirichletL", "DirichletLambda", "DirichletWindow",
      "Discard", "DiscreteAsymptotic", "DiscreteConvolve", "DiscreteDelta",
      "DiscreteHadamardTransform", "DiscreteHilbertTransform", "DiscreteIndicator",
      "DiscreteInputOutputModel", "DiscreteLimit", "DiscreteLQEstimatorGains",
      "DiscreteLQRegulatorGains", "DiscreteLyapunovSolve", "DiscreteMarkovProcess", "DiscretePlot",
      "DiscretePlot3D", "DiscreteRatio", "DiscreteRiccatiSolve", "DiscreteShift",
      "DiscreteUniformDistribution", "DiscreteVariables", "DiscreteWaveletData",
      "DiscreteWaveletPacketTransform", "DiscreteWaveletTransform", "DiscretizeGraphics",
      "DiscretizeRegion", "Discriminant", "Disjunction", "DiskBox", "DiskMatrix", "DisjointQ",
      "Disk", "DiskSegment", "Dispatch", "DisplayAllSteps", "DisplayForm", "DistanceMatrix",
      "DistanceTransform", "Distribute", "Distributed", "DistributedContexts",
      "DistributeDefinitions", "DistributionChart", "DistributionDomain", "DistributionFitTest",
      "DistributionParameterAssumptions", "DistributionParameterQ", "Dithering", "Div", "Divide",
      "DivideBy", "Dividers", "Divides", "DivideSides", "Divisible", "Divisors", "DivisorSigma",
      "DivisorSum", "DMSList", "DMSString", "Do", "Dodecahedron", "DominantColors", "Dot",
      "DotEqual", "DoubleBracketingBar", "DoubleDownArrow", "DoubleLeftArrow",
      "DoubleLeftRightArrow", "DoubleLeftTee", "DoubleLongLeftArrow", "DoubleLongLeftRightArrow",
      "DoubleLongRightArrow", "DoubleRightArrow", "DoubleRightTee", "DoubleUpArrow",
      "DoubleUpDownArrow", "DoubleVerticalBar", "DownArrow", "DownArrowBar", "DownArrowUpArrow",
      "DownLeftRightVector", "DownLeftTeeVector", "DownLeftVector", "DownLeftVectorBar",
      "DownRightTeeVector", "DownRightVector", "DownRightVectorBar", "Downsample", "DownTee",
      "DownTeeArrow", "DownValues", "DrazinInverse", "Drop", "DropShadowing", "DSolve",
      "DSolveValue", "Dt", "DualLinearProgramming", "DualPlanarGraph", "DuplicateFreeQ", "Duration",
      "DwarfPlanetData", "Dynamic", "DynamicLibraryExtension", "DynamicModule", "DynamicModuleBox",
      "DynamicWrapper", "EasterSunday", "EccentricityCentrality", "ECharts", "Echo", "EchoFunction",
      "EchoLabel", "EchoTiming", "EclipseType", "EdgeAdd", "EdgeBetweennessCentrality",
      "EdgeCapacity", "EdgeChromaticNumber", "EdgeConnectivity", "EdgeCount", "EdgeContract",
      "EdgeCoverQ", "EdgeDelete", "EdgeDetect", "EdgeForm", "EdgeIndex", "EdgeLabelStyle",
      "EdgeList", "EdgeQ", "EdgeRenderingFunction", "EdgeRules", "EdgeTaggedGraph",
      "EdgeTaggedGraphQ", "EdgeTags", "EdgeWeight", "EdgeWeightedGraphQ", "Editable",
      "EditDistance", "EffectiveInterest", "Eigensystem", "Eigenvalues", "EigenvectorCentrality",
      "Eigenvectors", "Element", "ElementData", "ElidedForms", "Eliminate", "Ellipsoid",
      "EllipticE", "EllipticExp", "EllipticF", "EllipticFilterModel", "EllipticK", "EllipticLog",
      "EllipticNomeQ", "EllipticPi", "EllipticTheta", "EllipticThetaPrime", "EmitSound",
      "Empirical", "EmpiricalDistribution", "EmptyGraphQ", "EmptyRegion", "Enabled", "Enclose",
      "Encrypt", "EncryptedObject", "End", "EndOfBuffer", "EndPackage", "EndTestSection",
      "EngineeringForm", "EnterExpressionPacket", "EnterTextPacket", "Entity", "EntityClass",
      "EntityClassList", "EntityInstance", "EntityList", "EntityProperties", "EntityProperty",
      "EntityRegister", "EntityStore", "EntityStores", "EntityUnregister", "EntityValue", "Entropy",
      "EntropyFilter", "Environment", "Equal", "EqualTilde", "EqualTo", "EquatedTo", "Equilibrium",
      "EquirippleFilterKernel", "Equivalent", "Erf", "Erfc", "Erfi", "ErlangB", "ErlangC",
      "ErlangDistribution", "Erosion", "EstimatedDistribution", "EstimatorGains",
      "EstimatorRegulator", "EuclideanDistance", "EulerAngles", "EulerE", "EulerEquations",
      "EulerianGraphQ", "EulerMatrix", "EulerPhi", "Evaluate", "Evaluated", "EvaluatePacket",
      "EvaluationData", "EvaluationMonitor", "EvaluationNotebook", "EvaluationObject", "Evaluator",
      "EvenQ", "EventHandler", "EventSeries", "EventSeriesAccumulate", "EventSeriesLookup",
      "EventSeriesQ", "ExactBlackmanWindow", "ExactNumberQ", "ExampleData", "Except", "Exception",
      "ExceptionQ", "ExceptionTypeRegisteredQ", "ExceptionTypes", "ExcludedForms", "ExcludedLines",
      "Exclusions", "ExclusionsStyle", "Exists", "Exit", "Exp", "Expand", "ExpandAll",
      "ExpandDenominator", "ExpandFileName", "ExpandNumerator", "Expectation",
      "ExpGammaDistribution", "ExpIntegralE", "ExpIntegralEi", "Exponent", "ExponentFunction",
      "ExponentialDistribution", "ExponentialFamily", "ExponentialGeneratingFunction",
      "ExponentialMovingAverage", "ExponentialPowerDistribution", "ExponentStep", "Export",
      "ExportByteArray", "ExportForm", "ExportString", "ExpressionCell", "ExpressionGraph",
      "ExpressionTree", "ExpToTrig", "ExtendedFullDefinition", "ExtendedGCD",
      "ExtentElementFunction", "ExtentMarkers", "ExternalIdentifier", "Extract", "ExtractArchive",
      "ExtractPacletArchive", "ExtremeValueDistribution", "FaceForm", "FaceGrids", "FaceGridsStyle",
      "Factor", "Factorial", "Factorial2", "FactorialMomentGeneratingFunction", "FactorList",
      "FactorialMoment", "FactorialPower", "FactorInteger", "FactorSquareFree",
      "FactorSquareFreeList", "FactorTerms", "FactorTermsList", "Failure", "FailureDistribution",
      "FailureQ", "FareySequence", "Fibonacci", "Fibonorial", "FileBaseName", "FileByteCount",
      "FileDate", "FileExistsQ", "FileExtension", "FileInformation", "FileNameDepth",
      "FileNameSetter", "FileNameSplit", "FileSize", "FileTemplate", "FileType", "FilledCurve",
      "FilledCurveBox", "FilledPolarCurve", "FilledTorus", "FillingTransform", "FinancialBond",
      "FinancialDerivative", "Find", "FindArgMax", "FindArgMin", "FindAstroEvent", "FindClique",
      "FindCurvePath", "FindDistributionParameters", "FindDivisions", "FindEdgeCut", "FindFile",
      "FindFundamentalCycles", "FindGeometricTransform", "FindHamiltonianPath",
      "FindIntegerNullVector", "FindKClan", "FindKClique", "FindKClub", "FindKPlex",
      "FindMaximumFlow", "FindMaxValue", "FindMinimumCut", "FindMinValue",
      "FindMoleculeSubstructure", "FindPath", "FindPeaks", "FindPlanarColoring", "FindPostmanTour",
      "FindRepeat", "FindSolarEclipse", "FindSystemModelEquilibrium", "FindThreshold",
      "FindTransientRepeat", "FindVertexCut", "Fine", "FinishDynamic", "FiniteGroupCount",
      "FiniteAbelianGroupCount", "File", "FileFormat", "FileHash", "FileNameDrop", "FileNameJoin",
      "FileNames", "FileNameTake", "FilePrint", "FilterRules", "FindClusters", "FindCycle",
      "FindEdgeColoring", "FindEdgeCover", "FindEulerianCycle", "FindFit", "FindFormula",
      "FindGeneratingFunction", "FindGeoLocation", "FindGraphCommunities", "FindGraphIsomorphism",
      "FindHamiltonianCycle", "FindIndependentEdgeSet", "FindIndependentVertexSet", "FindInstance",
      "FindLinearRecurrence", "FindList", "FindMaximum", "FindMinimum", "FindMinimumCostFlow",
      "FindPermutation", "FindRoot", "FindSequenceFunction", "FindShortestCurve",
      "FindShortestPath", "FindShortestTour", "FindSpanningTree", "FindVertexColoring",
      "FindVertexCover", "First", "FirstCase", "FirstPassageTimeDistribution", "FirstPosition",
      "FisherRatioTest", "FisherZDistribution", "Fit", "FitRegularization", "FittedModel",
      "FiveNum", "FixedPoint", "FixedPointList", "Flatten", "FlattenAt", "FlatTopWindow",
      "FlipView", "Floor", "Fold", "FoldList", "FoldPair", "FoldPairList", "FoldWhile",
      "FoldWhileList", "FontSlant", "FontTracking", "FontWeight", "For", "ForAll", "Format",
      "FormatValues", "FormBox", "FormulaData", "FormulaLookup", "FortranForm", "ForwardBackward",
      "Fourier", "FourierCoefficient", "FourierCosCoefficient", "FourierCosSeries",
      "FourierCosTransform", "FourierDCT", "FourierDCTMatrix", "FourierDST", "FourierDSTMatrix",
      "FourierMatrix", "FourierSequenceTransform", "FourierSeries", "FourierSinCoefficient",
      "FourierSinSeries", "FourierSinTransform", "FourierTransform", "FourierTrigSeries",
      "FractionalD", "FractionalPart", "FractionBox", "FrameBox", "Framed", "FrameListVideo",
      "FrameRate", "FRatioDistribution", "FrechetDistribution", "FreeQ", "FrenetSerretSystem",
      "FrequencySamplingFilterKernel", "FresnelC", "FresnelF", "FresnelG", "FresnelS", "Friday",
      "FrobeniusNumber", "FrobeniusReduce", "FrobeniusSolve", "FromAbsoluteTime",
      "FromCharacterCode", "FromCoefficientRules", "FromContinuedFraction", "FromDataset",
      "FromDateString", "FromDigits", "FromDMS", "FromJulianDate", "FromLetterNumber",
      "FromLunationNumber", "FromPolarCoordinates", "FromRomanNumeral", "FromSphericalCoordinates",
      "FromUnixTime", "FullDefinition", "FullForm", "FullGraphics", "FullMoon", "FullRegion",
      "FullSimplify", "Function", "FunctionCompileExportLibrary", "FunctionContinuous",
      "FunctionConvexity", "FunctionDiscontinuities", "FunctionDomain", "FunctionExpand",
      "FunctionInterpolation", "FunctionMonotonicity", "FunctionPeriod", "FunctionRange",
      "FunctionSingularities", "FunctionURL", "GaborFilter", "GaborMatrix", "GaborWavelet",
      "GainMargins", "GainPhaseMargins", "Gamma", "GammaDistribution", "GammaRegularized",
      "GapPenalty", "Gather", "GatherBy", "GaugeLabels", "GaugeStyle", "GaussianFilter",
      "GaussianMatrix", "GaussianOrthogonalMatrixDistribution", "GaussianUnitaryMatrixDistribution",
      "GaussianWindow", "GCD", "GegenbauerC", "GeneralizedLinearModelFit",
      "GenerateAsymmetricKeyPair", "GeneratedAssetFormat", "GeneratedAssetLocation",
      "GenerateDigitalSignature", "GeneratedQuantityMagnitudes", "GenerateSymmetricKey",
      "GeneratingFunction", "GeoAntipode", "GeoBackground", "GeoBounds", "GeoCenter", "GeoCircle",
      "GeoDestination", "GeodesyData", "GeoDirection", "GeoDisk", "GeoDistance", "GeoGraphics",
      "GeogravityModelData", "GeoGridLines", "GeoGridPosition", "GeoHistogram", "GeoLength",
      "GeomagneticModelData", "GeoMarker", "GeometricBrownianMotionProcess",
      "GeometricDistribution", "GeometricMean", "GeometricMeanFilter", "GeometricScene",
      "GeometricTest", "GeometricTransformation", "GeoNearest", "GeoPath", "GeoPolygon",
      "GeoPosition", "GeoPositionENU", "GeoPositionXYZ", "GeoProjection", "GeoRange",
      "GeoRegionValuePlot", "GeoStyling", "Get", "GetEnvironment", "GlobalClusteringCoefficient",
      "Glow", "GoldbachList", "GompertzMakehamDistribution", "GoodmanKruskalGamma", "Goto", "Grad",
      "Gradient", "GradientFilter", "GradientOrientationFilter", "Graph", "Graph3D",
      "GraphAssortativity", "GraphAutomorphismGroup", "GraphCenter", "GraphComplement", "GraphData",
      "GraphDensity", "GraphDiameter", "GraphDifference", "GraphDisjointUnion", "GraphDistance",
      "GraphDistanceMatrix", "GraphEmbedding", "GraphHighlight", "GraphHighlightStyle", "GraphHub",
      "Graphics", "Graphics3DBox", "GraphicsArray", "GraphicsBox", "GraphicsGrid", "Graphics3D",
      "Graphics3DJSON", "GraphicsColumn", "GraphicsComplex", "GraphicsGroup", "GraphicsRow",
      "GraphicsJSON", "GraphIntersection", "GraphLinkEfficiency", "GraphPeriphery", "GraphPlot",
      "GraphPlot3D", "GraphPower", "GraphPropertyDistribution", "GraphQ", "GraphRadius",
      "GraphReciprocity", "GraphStyle", "GraphTriangleCount", "GraphUnion", "GrayLevel", "Greater",
      "GreaterEqual", "GreaterEqualLess", "GreaterEqualThan", "GreaterFullEqual", "GreaterGreater",
      "GreaterLess", "GreaterSlantEqual", "GreaterThan", "GreaterTilde", "GreenFunction", "Grid",
      "GridBox", "GridGraph", "GroebnerBasis", "GroupBy", "GroupElementPosition", "GroupElementQ",
      "GroupElements", "GroupGenerators", "Groupings", "GroupMultiplicationTable", "GroupOrbits",
      "GroupOrder", "GroupStabilizer", "GroupSupport", "Gudermannian", "GumbelDistribution",
      "HaarWavelet", "HadamardMatrix", "HalfLine", "HalfNormalDistribution", "HalfPlane",
      "HalfSpace", "Haloing", "HamiltonianGraphQ", "HammingDistance", "HammingWindow",
      "HandlerFunctions", "HankelH1", "HankelH2", "HankelMatrix", "HannPoissonWindow", "HannWindow",
      "HararyGraph", "HarmonicMean", "HarmonicNumber", "Hash", "HatchFilling", "Haversine",
      "HazardFunction", "Head", "HeaderAlignment", "HeaderBackground", "HeaderDisplayFunction",
      "HeaderLines", "HeaderSize", "HeaderStyle", "HeavisideLambda", "HeavisidePi",
      "HeavisideTheta", "HermiteDecomposition", "HermiteH", "Hermitian", "HermitianMatrixQ",
      "HessenbergDecomposition", "HessianMatrix", "HexadecimalCharacter", "Hexahedron",
      "HiddenItems", "Highlighted", "HighlightGraph", "HighlightImage", "HighlightMesh",
      "HighpassFilter", "HilbertCurve", "HilbertMatrix", "Histogram", "Histogram3D",
      "HistogramDistribution", "HistogramList", "HistogramTransform", "HITSCentrality", "HodgeDual",
      "HoeffdingD", "Hold", "HoldCompleteForm", "HoldForm", "HoldPattern", "HorizontalGauge",
      "Horner", "HornerForm", "HotellingTSquareDistribution", "HoytDistribution", "HTTPRequest",
      "HTTPResponse", "Hue", "HumpDownHump", "HumpEqual", "HurwitzLerchPhi", "HurwitzZeta",
      "HyperbolicDistribution", "HypercubeGraph", "HyperexponentialDistribution", "Hyperfactorial",
      "Hypergeometric0F1", "Hypergeometric0F1Regularized", "Hypergeometric1F1",
      "Hypergeometric1F1Regularized", "Hypergeometric2F1", "Hypergeometric2F1Regularized",
      "HypergeometricDistribution", "HypergeometricPFQ", "HypergeometricPFQRegularized",
      "HypergeometricU", "HyperHarmonicNumber", "Hyperlink", "Hyperplane",
      "HypoexponentialDistribution", "HypothesisTestData", "Iconize", "Icosahedron", "Identity",
      "IdentityMatrix", "If", "IgnoreDiacritics", "Im", "Image", "Image3D", "Image3DSlices",
      "ImageAdd", "ImageAdjust", "ImageApply", "ImageAspectRatio", "ImageAssemble", "ImageChannels",
      "ImageClip", "ImageCollage", "ImageColorSpace", "ImageCompose", "ImageConvolve",
      "ImageCorners", "ImageCorrelate", "ImageCrop", "ImageData", "ImageDeconvolve",
      "ImageDifference", "ImageDimensions", "ImageDivide", "ImageEffect", "ImageFilter",
      "ImageForwardTransformation", "ImageHistogram", "ImageKeypoints", "ImageLevels", "ImageLines",
      "ImageMarker", "ImageMeasurements", "ImageMultiply", "ImagePad", "ImagePartition",
      "ImagePeriodogram", "ImagePerspectiveTransformation", "ImageQ", "ImageReflect", "ImageResize",
      "ImageResolution", "ImageRotate", "ImageScaled", "ImageScan", "ImageSegmentationComponents",
      "ImageSize", "ImageSizeAction", "ImageSizeRaw", "ImageSubtract", "ImageTake",
      "ImageTransformation", "ImageTrim", "ImageType", "ImageValue", "ImageValuePositions",
      "ImplicitD", "ImplicitRegion", "Implies", "Import", "ImportByteArray", "ImportString", "In",
      "Inactivate", "Inactive", "IncidenceGraph", "IncidenceList", "IncidenceMatrix",
      "IncludeAromaticBonds", "IncludeConstantBasis", "IncludeHydrogens", "IncludeMetaInformation",
      "IncludeOuterFace", "IncludeQuantities", "IncludeSingularTerm", "Increment",
      "IndefiniteMatrixQ", "IndependentEdgeSetQ", "IndependentPhysicalQuantity", "IndependentUnit",
      "IndependentUnitDimension", "IndependentVertexSetQ", "Indexed", "IndexGraph", "Inequality",
      "InexactNumberQ", "InfiniteLine", "InfinitePlane", "Infix", "InflationAdjust", "Information",
      "Initialization", "Inner", "Inpaint", "Input", "InputField", "InputForm", "InputNamePacket",
      "InputStream", "InputString", "Insert", "InsertLinebreaks", "InsetBox", "Insphere",
      "InstallJava", "InstanceOf", "IntegerDigits", "IntegerExponent", "IntegerLength",
      "IntegerName", "IntegerPart", "IntegerPartitions", "IntegerQ", "IntegerReverse",
      "IntegerString", "Integrate", "Interleaving", "InternallyBalancedDecomposition",
      "InterpolatingFunction", "InterpolatingFunctionCoordinates", "InterpolatingFunctionGrid",
      "InterpolatingFunctionValuesOnGrid", "InterpolatingPolynomial", "Interpolation",
      "Interpretation", "InterpretationBox", "Interpreter", "InterquartileRange", "Interrupt",
      "IntersectingQ", "Intersection", "Interval", "IntervalComplement", "IntervalData",
      "IntervalIntersection", "IntervalMarkers", "IntervalMarkersStyle", "IntervalMemberQ",
      "IntervalSlider", "IntervalUnion", "Into", "Inverse", "InverseBetaRegularized", "InverseCDF",
      "InverseChiSquareDistribution", "InverseContinuousWaveletTransform", "InverseEllipticNomeQ",
      "InverseErf", "InverseErfc", "InverseFourier", "InverseFourierCosTransform",
      "InverseFourierSinTransform", "InverseFourierTransform", "InverseFunction",
      "InverseFunctions", "InverseGammaDistribution", "InverseGammaRegularized",
      "InverseGaussianDistribution", "InverseGudermannian", "InverseHaversine", "InverseJacobiCD",
      "InverseJacobiCN", "InverseJacobiCS", "InverseJacobiDC", "InverseJacobiDN", "InverseJacobiDS",
      "InverseJacobiNC", "InverseJacobiND", "InverseJacobiNS", "InverseJacobiSC", "InverseJacobiSD",
      "InverseJacobiSN", "InverseLaplaceTransform", "InverseMellinTransform", "InversePermutation",
      "InverseSeries", "InverseShortTimeFourier", "InverseSurvivalFunction",
      "InverseWaveletTransform", "InverseWeierstrassP", "InverseZTransform", "Invisible",
      "InvisiblePostfixScriptBase", "InvisiblePrefixScriptBase", "IPAddress",
      "IrreduciblePolynomialQ", "IsolatingInterval", "IsomorphicGraphQ", "IsotopeData", "Italic",
      "Item", "ItemAspectRatio", "ItemDisplayFunction", "ItemSize", "ItemStyle",
      "JaccardDissimilarity", "JacobiAmplitude", "JacobiCD", "JacobiCN", "JacobiCS", "JacobiDC",
      "JacobiDN", "JacobiDS", "JacobiEpsilon", "JacobiMatrix", "JacobiNC", "JacobiND", "JacobiNS",
      "JacobiP", "JacobiSC", "JacobiSD", "JacobiSN", "JacobiSymbol", "JacobiZeta", "JavaClass",
      "JavaForm", "JavaNew", "JavaObject", "JavaObjectQ", "JavaShow", "JohnsonDistribution", "Join",
      "JoinAcross", "JoinedCurve", "JoinForm", "JordanDecomposition", "JordanModelDecomposition",
      "JordanReduce", "JSForm", "JSFormData", "JSXGraph", "JulianDate", "JuliaSetPlot", "KagiChart",
      "KaiserBesselWindow", "KaiserWindow", "KalmanEstimator", "KaryTree", "KatzCentrality",
      "KCoreComponents", "KDistribution", "KelvinBei", "KelvinBer", "KelvinKei", "KelvinKer",
      "KendallTau", "KendallTauTest", "KernelMixtureDistribution", "KernelObject", "Kernels", "Ket",
      "Key", "KeyCollisionFunction", "KeyDrop", "KeyDropFrom", "KeyExistsQ", "KeyFreeQ",
      "KeyComplement", "KeyIntersection", "KeyMap", "KeyMemberQ", "Keys", "KeySelect", "KeySort",
      "KeySortBy", "KeyTake", "KeyUnion", "KeyValueMap", "KeyValuePattern", "KillProcess",
      "KirchhoffGraph", "KirchhoffMatrix", "KleinInvariantJ", "KnapsackSolve", "KnightTourGraph",
      "KnotData", "KnownUnitQ", "KochCurve", "KolmogorovSmirnovTest", "KOrderlessPartitions",
      "KPartitions", "KroneckerDelta", "KroneckerProduct", "KroneckerSymbol", "KuiperTest",
      "KumaraswamyDistribution", "Kurtosis", "LABColor", "Label", "Labeled", "LaguerreL",
      "LambdaComponents", "LambertW", "LanczosWindow", "LandauDistribution", "Language",
      "LaplaceDistribution", "LaplaceTransform", "Laplacian", "LaplacianFilter",
      "LaplacianGaussianFilter", "LaplacianPDETerm", "Larger", "Last", "Latitude",
      "LatitudeLongitude", "LatticeData", "LatticeReduce", "LaunchKernels", "LayeredGraphPlot",
      "LayerSizeFunction", "LCHColor", "LCM", "LDLDecomposition", "LeafCount", "LeapYearQ",
      "LearnDistribution", "LearnedDistribution", "LeastSquares", "LeastSquaresFilterKernel",
      "LeftArrow", "LeftArrowBar", "LeftArrowRightArrow", "LeftDownTeeVector", "LeftDownVector",
      "LeftDownVectorBar", "LeftRightArrow", "LeftRightVector", "LeftTee", "LeftTeeArrow",
      "LeftTeeVector", "LeftTriangle", "LeftTriangleBar", "LeftTriangleEqual", "LeftUpDownVector",
      "LeftUpTeeVector", "LeftUpVector", "LeftUpVectorBar", "LeftVector", "LeftVectorBar",
      "LegendAppearance", "LegendFunction", "LegendLabel", "LegendLayout", "LegendMargins",
      "LegendMarkers", "LegendMarkerSize", "LegendreP", "LegendreQ", "Length", "LengthWhile",
      "LerchPhi", "Less", "LessEqual", "LessEqualGreater", "LessEqualThan", "LessFullEqual",
      "LessGreater", "LessLess", "LessSlantEqual", "LessThan", "LessTilde", "LetterCounts",
      "LetterNumber", "LetterQ", "Level", "LevelQ", "LeviCivitaTensor", "LevyDistribution",
      "LexicographicOrder", "LexicographicSort", "LibraryDataType", "LibraryFunctionLoad",
      "LibraryLoad", "LiftingFilterData", "LiftingWaveletTransform", "LightDarkSwitched", "Lighter",
      "LightingAngle", "Likelihood", "Limit", "LindleyDistribution", "Line", "Line3DBox",
      "LinearFractionalTransform", "LinearGradientFilling", "LinearModelFit", "LinearOptimization",
      "LinearProgramming", "LinearRecurrence", "LinearSolve", "LinearSolveFunction", "LineBox",
      "LineBreakChart", "LineGraph", "LineIndent", "LineIntegralConvolutionPlot", "LineLegend",
      "LinkActivate", "LinkClose", "LinkConnect", "LinkCreate", "LinkInterrupt", "LinkLaunch",
      "LinkObject", "LinkProtocol", "LinkRead", "LinkReadyQ", "Links", "LinkWrite",
      "LiouvilleLambda", "List", "ListAnimate", "ListContourPlot", "ListContourPlot3D",
      "ListConvolve", "ListCorrelate", "ListCurvePathPlot", "ListDeconvolve", "ListDensityPlot",
      "ListFitPlot", "ListFormat", "ListFourierSequenceTransform", "ListInterpolation",
      "ListLineIntegralConvolutionPlot", "ListLinePlot", "ListLinePlot3D", "ListLogLinearPlot",
      "ListLogLogPlot", "ListLogPlot", "ListPlay", "ListPlot", "ListPlot3D", "ListPointPlot3D",
      "ListPolarPlot", "ListQ", "ListStepPlot", "ListStreamDensityPlot", "ListStreamPlot",
      "ListSurfacePlot3D", "ListVectorDensityPlot", "ListVectorPlot", "ListVectorPlot3D",
      "ListZTransform", "Literal", "LLMFunction", "LoadJavaClass", "LoadWolframLanguageCode",
      "LocalAdaptiveBinarize", "LocalClusteringCoefficient", "LocalizeVariables", "LocalObject",
      "LocalTime", "LocationTest", "Locator", "LocatorAutoCreate", "LocatorPane", "Log", "Log10",
      "Log2", "LogBarnesG", "LogGamma", "LogGammaDistribution", "LogicalExpand", "LogIntegral",
      "LogisticDistribution", "LogisticSigmoid", "LogitModelFit", "LogLikelihood", "LogLinearPlot",
      "LogLogisticDistribution", "LogLogPlot", "LogNormalDistribution", "LogPlot",
      "LogSeriesDistribution", "Longest", "LongestCommonSequence", "LongestCommonSequencePositions",
      "LongestCommonSubsequence", "LongestCommonSubsequencePositions", "LongestOrderedSequence",
      "Longitude", "LongLeftArrow", "LongLeftRightArrow", "LongRightArrow", "Lookup",
      "LoopFreeGraphQ", "LowerCaseQ", "LowerLeftArrow", "LowerRightArrow", "LowerTriangularize",
      "LowerTriangularMatrix", "LowerTriangularMatrixQ", "LowpassFilter", "LQEstimatorGains",
      "LQGRegulator", "LQOutputRegulatorGains", "LQRegulatorGains", "LucasL",
      "LuccioSamiComponents", "LUDecomposition", "LunarEclipse", "LunationNumber", "LUVColor",
      "LyapunovSolve", "MachineNumberQ", "Magnification", "Magnify", "Majority", "MakeBoxes",
      "MakeExpression", "MandelbrotSetIterationCount", "MandelbrotSetMemberQ", "MangoldtLambda",
      "ManhattanDistance", "Manipulate", "Manipulator", "MannWhitneyTest", "MantissaExponent",
      "Map", "MapAll", "MapApply", "MapAt", "MapIndexed", "MAProcess", "MapThread",
      "MarchenkoPasturDistribution", "MarcumQ", "MarginalDistribution", "Masking",
      "MatchingDissimilarity", "MatchQ", "MathCell", "MathieuC", "MathieuCharacteristicA",
      "MathieuCharacteristicB", "MathieuCharacteristicExponent", "MathieuCPrime", "MathieuGroupM11",
      "MathieuGroupM12", "MathieuGroupM22", "MathieuGroupM23", "MathieuGroupM24", "MathieuS",
      "MathieuSPrime", "MathMLForm", "MatrixExp", "MatrixForm", "MatrixFunction", "MatrixLog",
      "MatrixMinimalPolynomial", "MatrixPlot", "MatrixPower", "MatrixPropertyDistribution",
      "MatrixQ", "MatrixRank", "MatrixSymbol", "Max", "MaxCellMeasure", "MaxDate", "MaxDetect",
      "MaxExtraConditions", "MaxFeatures", "MaxFilter", "Maximize", "MaximalBy", "MaxItems",
      "MaxLimit", "MaxMemoryUsed", "MaxStableDistribution", "MaxSteps", "MaxStepSize", "MaxValue",
      "MaxwellDistribution", "Mean", "MeanAround", "MeanClusteringCoefficient",
      "MeanDegreeConnectivity", "MeanDeviation", "MeanFilter", "MeanGraphDistance",
      "MeanNeighborDegree", "MeanShiftFilter", "Median", "MedianDeviation", "MedianFilter",
      "MeijerG", "MeijerGReduce", "MeixnerDistribution", "MellinTransform", "MemberQ",
      "MemoryAvailable", "MemoryConstrained", "MemoryInUse", "MenuView", "Merge",
      "MergeDifferences", "MersennePrimeExponent", "MersennePrimeExponentQ", "MeshCellCount",
      "MeshCellHighlight", "MeshCellLabel", "MeshCellMarker", "MeshCells", "MeshCellShapeFunction",
      "MeshCellStyle", "MeshCoordinates", "MeshFunctions", "MeshPrimitives", "MeshRange",
      "MeshRegion", "MeshRegionQ", "MeshShading", "MeshStyle", "Message", "MessageList",
      "MessageName", "MessagePacket", "Messages", "MetaCharacters", "MetaInformation",
      "MexicanHatWavelet", "MeyerWavelet", "MidDate", "Midpoint", "Min", "MinDate", "MinDetect",
      "MinFilter", "MinimalPolynomial", "MinimalBy", "MinimalStateSpaceModel", "Minimize",
      "MinkowskiQuestionMark", "MinLimit", "MinMax", "Minor", "MinorPlanetData", "Minors",
      "MinStableDistribution", "Minus", "MinusPlus", "MinValue", "Missing", "MissingBehavior",
      "MissingQ", "MissingString", "MissingValuePattern", "MittagLefflerE", "MixedFractionParts",
      "MixedGraphQ", "MixedMagnitude", "MixedRadix", "MixedRadixQuantity", "MixedUnit",
      "MixtureDistribution", "Mod", "ModularInverse", "ModularLambda", "Module", "MoebiusMu",
      "Molecule", "MoleculeAlign", "MoleculeAlignment", "MoleculeContainsQ", "MoleculeDraw",
      "MoleculeEquivalentQ", "MoleculeFreeQ", "MoleculeGraph", "MoleculeMatchQ",
      "MoleculeMaximumCommonSubstructure", "MoleculeModify", "MoleculeName", "MoleculePattern",
      "MoleculePlot", "MoleculePlot3D", "MoleculeProperty", "MoleculeQ",
      "MoleculeSubstructureCount", "MoleculeValue", "Moment", "MomentEvaluate",
      "MomentGeneratingFunction", "MomentOfInertia", "Monday", "Monitor", "MonomialList",
      "MoonPhase", "MoonPhaseDate", "MoonPosition", "MorletWavelet", "MorphologicalBinarize",
      "MorphologicalComponents", "MorphologicalEulerNumber", "MorphologicalGraph",
      "MorphologicalPerimeter", "MorphologicalTransform", "Most", "MouseAppearance", "Mouseover",
      "MousePosition", "MovingAverage", "MovingMap", "MovingMedian", "MoyalDistribution",
      "MultiaxisArrangement", "Multicolumn", "MultigraphQ", "MultilineFunction", "Multinomial",
      "MultinomialDistribution", "MultinormalDistribution", "MultipleHarmonicNumber",
      "MultiplicativeOrder", "Multiplicity", "MultiplySides",
      "MultivariateHypergeometricDistribution", "MultivariatePoissonDistribution",
      "MultivariateTDistribution", "MusicChord", "MusicDuration", "MusicInterval",
      "MusicKeySignature", "MusicMeasure", "MusicNote", "MusicObjectQ", "MusicPitch", "MusicPlot",
      "MusicRest", "MusicScale", "MusicScore", "MusicTempo", "MusicTimeSignature", "MusicVoice",
      "NakagamiDistribution", "NameQ", "Names", "Nand", "NArgMax", "NArgMin", "NCache", "ND",
      "NDEigensystem", "NDEigenvalues", "NDSolve", "NDSolveValue", "Nearest", "NearestFunction",
      "NearestNeighborGraph", "NearestTo", "NeedlemanWunschSimilarity", "Needs", "Negative",
      "NegativeBinomialDistribution", "NegativeDefiniteMatrixQ", "NegativeMultinomialDistribution",
      "NegativeSemidefiniteMatrixQ", "NeighborhoodGraph", "Nest", "NestedGreaterGreater",
      "NestedLessLess", "NestList", "NestWhile", "NestWhileList", "NetChain", "NetEncoder",
      "NetGraph", "NeumannValue", "NevilleThetaC", "NevilleThetaD", "NevilleThetaN",
      "NevilleThetaS", "NewMoon", "NExpectation", "NextDate", "NextPrime", "NFourierTransform",
      "NicholsPlot", "NightHemisphere", "NIntegrate", "NMaximize", "NMaxValue", "NMinimize",
      "NMinValue", "NonAssociative", "NoncentralBetaDistribution",
      "NoncentralChiSquareDistribution", "NoncentralFRatioDistribution",
      "NoncentralStudentTDistribution", "NonCommutativeMultiply", "NondimensionalizationTransform",
      "NoneTrue", "NonlinearModelFit", "NonlinearStateSpaceModel", "NonNegative", "NonPositive",
      "NonPositiveReals", "NonThreadable", "Nor", "NorlundB", "Norm", "Normal",
      "NormalDistribution", "Normalize", "Normalized", "NormalizedSquaredEuclideanDistance",
      "NormalMatrixQ", "NormalsFunction", "NormFunction", "Not", "NotCongruent", "NotCupCap",
      "NotDoubleVerticalBar", "Notebook", "NotebookClose", "NotebookDirectory", "NotebookFileName",
      "NotebookGet", "NotElement", "NotEqualTilde", "NotExists", "NotGreater", "NotGreaterEqual",
      "NotGreaterFullEqual", "NotGreaterGreater", "NotGreaterLess", "NotGreaterSlantEqual",
      "NotGreaterTilde", "NotHumpDownHump", "NotHumpEqual", "NotLeftTriangle", "NotLeftTriangleBar",
      "NotLeftTriangleEqual", "NotLess", "NotLessEqual", "NotLessFullEqual", "NotLessGreater",
      "NotLessLess", "NotLessSlantEqual", "NotLessTilde", "NotListQ", "NotNestedGreaterGreater",
      "NotNestedLessLess", "NotPrecedes", "NotPrecedesEqual", "NotPrecedesSlantEqual",
      "NotPrecedesTilde", "NotReverseElement", "NotRightTriangle", "NotRightTriangleBar",
      "NotRightTriangleEqual", "NotSquareSubset", "NotSquareSubsetEqual", "NotSquareSuperset",
      "NotSquareSupersetEqual", "NotSubset", "NotSubsetEqual", "NotSucceeds", "NotSucceedsEqual",
      "NotSucceedsSlantEqual", "NotSucceedsTilde", "NotSuperset", "NotSupersetEqual", "NotTilde",
      "NotTildeEqual", "NotTildeFullEqual", "NotTildeTilde", "NotVerticalBar", "NProbability",
      "NProduct", "NResidue", "NRoots", "NSolve", "NSolveValues", "NSum", "NullRecords",
      "NullSpace", "NullWords", "NumberCompose", "NumberDecompose", "NumberDigit", "NumberExpand",
      "NumberFieldClassNumber", "NumberFieldDiscriminant", "NumberFieldFundamentalUnits",
      "NumberFieldIntegralBasis", "NumberFieldRegulator", "NumberFieldRootsOfUnity",
      "NumberFieldSignature", "NumberForm", "NumberFormat", "NumberLinePlot", "NumberMarks",
      "NumberMultiplier", "NumberPadding", "NumberPoint", "NumberQ", "NumberSeparator",
      "NumberSigns", "Numerator", "NumeratorDenominator", "NumericalOrder", "NumericalSort",
      "NumericArray", "NumericArrayQ", "NumericArrayType", "NumericQ", "NuttallWindow", "NValues",
      "NyquistPlot", "ObservabilityGramian", "ObservabilityMatrix", "ObservableDecomposition",
      "ObservableModelQ", "Octahedron", "OddQ", "Off", "Offset", "On", "Once", "Opacity",
      "OpenAppend", "Opener", "OpenerView", "Opening", "OpenRead", "OpenWrite", "Operate",
      "OperatorApplied", "OptimizeExpression", "Optional", "OptionQ", "Options", "OptionsPattern",
      "OptionValue", "Or", "OrbitalElements", "Order", "OrderDistribution", "OrderedQ", "Ordering",
      "OrderingBy", "OrderlessPatternSequence", "OrnsteinUhlenbeckProcess", "Orthogonalize",
      "OrthogonalMatrixQ", "Out", "Outer", "OutputForm", "OutputNamePacket", "OutputResponse",
      "OutputStream", "OverBar", "OverDot", "Overflow", "OverHat", "Overlay", "Overscript",
      "OverscriptBox", "OverTilde", "OverVector", "OverwriteTarget", "OwenT", "OwnValues",
      "Package", "Paclet", "PacletDirectoryLoad", "PacletDirectoryUnload", "PacletFind",
      "PacletInstall", "PacletObject", "PacletUninstall", "PaddedForm", "Padding",
      "PadeApproximant", "PadLeft", "PadRight", "PageRankCentrality", "PageWidth", "PairedBarChart",
      "PairedHistogram", "PairedSmoothHistogram", "PalindromeQ", "Pane", "PaneBox", "Panel",
      "Paneled", "PaneSelector", "ParabolicCylinderD", "ParallelArray", "ParallelCases",
      "ParallelDo", "ParallelEvaluate", "Parallelize", "ParallelMap", "Parallelepiped",
      "Parallelogram", "ParallelProduct", "ParallelSelect", "ParallelSubmit", "ParallelSum",
      "ParallelTable", "Parameter", "ParameterMixtureDistribution", "ParametricFunction",
      "ParametricNDSolve", "ParametricNDSolveValue", "ParametricPlot", "ParametricPlot3D",
      "ParametricRegion", "ParentDirectory", "Parenthesis", "ParetoDistribution", "Part",
      "PartialCorrelationFunction", "PartialD", "Partition", "PartitionsP", "PartitionsQ",
      "ParzenWindow", "PascalBinomial", "PascalDistribution", "PassEventsUp", "Path", "PathGraph",
      "PathGraphQ", "Pattern", "PatternOrder", "PatternSequence", "PatternTest", "PauliMatrix",
      "PaulWavelet", "Pause", "PDF", "PeakDetect", "PeanoCurve", "PearsonChiSquareTest",
      "PearsonCorrelationTest", "PearsonDistribution", "PercentForm", "PerfectNumber",
      "PerfectNumberQ", "Perimeter", "PeriodicTablePlot", "Periodogram", "PeriodogramArray",
      "Permanent", "PermutationCycles", "PermutationCyclesQ", "PermutationGroup",
      "PermutationLength", "PermutationList", "PermutationListQ", "PermutationMatrix",
      "PermutationMax", "PermutationMin", "PermutationOrder", "PermutationPower",
      "PermutationProduct", "PermutationReplace", "Permutations", "PermutationSupport", "Permute",
      "Perpendicular", "PerpendicularBisector", "PERTDistribution", "PetersenGraph", "PfaffianDet",
      "PhaseMargins", "Pick", "PIDData", "PIDTune", "Piecewise", "PiecewiseExpand", "PieChart",
      "PieChart3D", "Pivoting", "PixelValue", "PixelValuePositions", "Placed", "Placeholder",
      "Plain", "PlanarAngle", "PlanarFaceList", "PlanarGraph", "PlanarGraphQ", "PlanetaryMoonData",
      "PlanetData", "Play", "PlayRange", "Plot", "Plot3D", "PlotFit", "PlotFitElements", "PlotGrid",
      "PlotHighlighting", "PlotLayout", "PlotMarkers", "PlotTheme", "Plus", "PlusMinus",
      "Pochhammer", "Point", "Point3DBox", "PointBox", "PointFigureChart", "PointLegend",
      "PointLight", "PointSize", "PoissonConsulDistribution", "PoissonDistribution",
      "PoissonProcess", "PoissonWindow", "PolarAxes", "PolarAxesOrigin", "PolarCurve",
      "PolarGridLines", "PolarPlot", "PolarTicks", "PoleZeroMarkers", "PolyaAeppliDistribution",
      "PolyGamma", "Polygon", "Polygon3DBox", "PolygonalNumber", "PolygonAngle", "PolygonBox",
      "PolygonCoordinates", "Polyhedron", "PolyhedronData", "PolyLog", "PolynomialExtendedGCD",
      "PolynomialGCD", "PolynomialLCM", "PolynomialMod", "PolynomialQ", "PolynomialQuotient",
      "PolynomialQuotientRemainder", "PolynomialReduce", "PolynomialRemainder", "PopupMenu",
      "PopupView", "Position", "PositionIndex", "PositionLargest", "PositionSmallest", "Positive",
      "PositiveDefiniteMatrixQ", "PositiveSemidefiniteMatrixQ", "PossibleZeroQ", "Postfix", "Power",
      "PowerDistribution", "PowerExpand", "PowerMod", "PowerModList", "PowerRange",
      "PowersRepresentations", "PowerSymmetricPolynomial", "Precedence", "PrecedenceForm",
      "Precedes", "PrecedesEqual", "PrecedesSlantEqual", "PrecedesTilde", "Precision",
      "PreDecrement", "Predict", "PredictorFunction", "PreemptProtect", "Prefix", "PreIncrement",
      "Prepend", "PrependTo", "PreviousDate", "PriceGraphDistribution", "Prime", "PrimeNu",
      "PrimeOmega", "PrimePi", "PrimePowerQ", "PrimeQ", "PrimeZetaP", "PrimitivePolynomialQ",
      "PrimitiveRoot", "PrimitiveRootList", "PrincipalComponents", "PrincipalValue", "Print",
      "PrintableASCIIQ", "PrintTemporary", "Prism", "PrivateKey", "Probability",
      "ProbabilityDistribution", "ProbabilityPlot", "ProbabilityScalePlot", "ProbitModelFit",
      "ProcessConnection", "ProcessDirectory", "ProcessEnvironment", "ProcessInformation",
      "ProcessObject", "ProcessStatus", "Product", "ProductDistribution", "ProductLog",
      "ProgressIndicator", "ProgressReporting", "Projection", "PropagateAborts", "Properties",
      "PropertyList", "PropertyValue", "Proportion", "Proportional", "Protect", "ProteinData",
      "Pruning", "PseudoInverse", "PublicKey", "PunctuationCharacter", "Put", "PutAppend",
      "Pyramid", "QBinomial", "QFactorial", "QGamma", "QPochhammer", "QRDecomposition",
      "QuadraticIrrationalQ", "Quantile", "QuantilePlot", "Quantity", "QuantityArray",
      "QuantityDistribution", "QuantityForm", "QuantityMagnitude", "QuantityQ", "QuantityUnit",
      "QuantityVariable", "QuantityVariableCanonicalUnit", "QuantityVariableDimensions",
      "QuantityVariableIdentifier", "QuantityVariablePhysicalQuantity", "Quartics", "QuarticSolve",
      "QuartileDeviation", "Quartiles", "QuartileSkewness", "Query", "QuestionObject", "Quiet",
      "Quit", "Quotient", "QuotientRemainder", "RadialityCentrality", "RadicalBox", "RadioButton",
      "RadioButtonBar", "Radius", "RamanujanTau", "RamanujanTauL", "RamanujanTauTheta",
      "RamanujanTauZ", "Ramp", "RamseyNumber", "Random", "RandomChoice", "RandomColor",
      "RandomComplex", "RandomDate", "RandomFunction", "RandomGraph", "RandomImage",
      "RandomInstance", "RandomInteger", "RandomPermutation", "RandomPoint", "RandomPrime",
      "RandomReal", "RandomSample", "RandomTime", "RandomVariate", "Range", "RangeFilter",
      "RangeSpace", "RankDecomposition", "RankedMax", "RankedMin", "Raster", "Raster3D",
      "RasterBox", "Rasterize", "RasterSize", "Rational", "Rationalize", "Ratios", "RawArray",
      "RawBackquote", "RawBoxes", "RawCompress", "RawUncompress", "RayleighDistribution", "Re",
      "ReactionBalance", "ReactionBalancedQ", "Read", "ReadByteArray", "ReadLine", "ReadList",
      "ReadString", "RealAbs", "RealDigits", "RealExponent", "RealSign", "RealValuedNumberQ",
      "RealValuedNumericQ", "Reap", "RecordLists", "Rectangle", "RectangleBox", "RectangleChart",
      "RectangleChart3D", "RecurrenceFilter", "RecurrenceTable", "Reduce", "ReferenceAltitude",
      "Refine", "ReflectionMatrix", "ReflectionTransform", "Refresh", "RefreshRate", "Region",
      "RegionBoundary", "RegionBoundaryStyle", "RegionBounds", "RegionCentroid", "RegionConvert",
      "RegionDifference", "RegionDimension", "RegionDisjoint", "RegionDistance",
      "RegionEmbeddingDimension", "RegionEqual", "RegionFunction", "RegionIntersection",
      "RegionMeasure", "RegionMember", "RegionMemberFunction", "RegionMoment", "RegionNearest",
      "RegionNearestFunction", "RegionPlot", "RegionPlot3D", "RegionProduct", "RegionQ",
      "RegionSymmetricDifference", "RegionUnion", "RegionWithin", "RegularExpression",
      "Regularization", "RegularlySampledQ", "RegularPolygon", "ReIm", "ReImPlot", "RelationGraph",
      "Release", "ReleaseHold", "ReliabilityDistribution", "ReliefImage", "ReliefPlot", "Remove",
      "RemoveAlphaChannel", "RemoveBackground", "RemoveDiacritics", "RemoveEmptyQueries",
      "RenameDirectory", "RenameFile", "RenkoChart", "Repeated", "RepeatedNull", "RepeatedTiming",
      "Replace", "ReplaceAll", "ReplaceAt", "ReplaceList", "ReplacePart", "ReplaceRepeated",
      "Resampling", "ResamplingMethod", "Rescale", "RescalingTransform", "ResetDirectory",
      "Residue", "Resolve", "ResolveContextAliases", "ResourceData", "ResourceFunction", "Rest",
      "Resultant", "Return", "ReturnExpressionPacket", "ReturnPacket", "ReturnTextPacket",
      "Reverse", "ReverseApplied", "ReverseBiorthogonalSplineWavelet", "ReverseElement",
      "ReverseEquilibrium", "ReverseGraph", "ReverseSort", "ReverseSortBy", "ReverseUpEquilibrium",
      "RevolutionAxis", "RevolutionPlot3D", "RGBColor", "RiccatiSolve", "RiceDistribution",
      "RidgeFilter", "RiemannR", "RiemannSiegelTheta", "RiemannSiegelZ", "Riffle", "RightArrow",
      "RightArrowBar", "RightArrowLeftArrow", "RightComposition", "RightDownTeeVector",
      "RightDownVector", "RightDownVectorBar", "RightTee", "RightTeeArrow", "RightTeeVector",
      "RightTriangle", "RightTriangleBar", "RightTriangleEqual", "RightUpDownVector",
      "RightUpTeeVector", "RightUpVector", "RightUpVectorBar", "RightVector", "RightVectorBar",
      "RogersTanimotoDissimilarity", "RollPitchYawMatrix", "RomanNumeral", "Root",
      "RootApproximant", "RootIntervals", "RootLocusPlot", "RootMeanSquare", "RootOf",
      "RootOfUnityQ", "RootReduce", "Roots", "RootSum", "RootTree", "Rotate", "RotateLeft",
      "RotateRight", "RotationAction", "RotationMatrix", "RotationTransform", "Round",
      "RoundImplies", "Row", "RowBox", "RowLines", "RowReduce", "RowSpacings", "RSolve",
      "RSolveValue", "RudinShapiro", "Rule", "RuleDelayed", "RulePlot", "Run", "RunProcess",
      "RunThrough", "RussellRaoDissimilarity", "SameObjectQ", "SameQ", "SampledSoundFunction",
      "SampledSoundList", "SampleRate", "SamplingPeriod", "SARIMAProcess", "SARMAProcess",
      "SASTriangle", "SatelliteData", "SatisfiabilityCount", "SatisfiabilityInstances",
      "SatisfiableQ", "Saturday", "Save", "SaveDefinitions", "SavitzkyGolayMatrix", "SawtoothWave",
      "Scale", "Scaled", "ScaleDivisions", "ScaleRanges", "ScalingMatrix", "ScalingTransform",
      "Scan", "ScheduledTask", "SchurDecomposition", "ScientificForm",
      "ScientificNotationThreshold", "ScorerGi", "ScorerHi", "ScriptBaselineShifts",
      "ScriptMinSize", "ScriptSizeMultipliers", "Sec", "SecDegrees", "Sech", "SechDistribution",
      "SectorChart", "SectorChart3D", "SectorOrigin", "SectorSpacing", "SeedRandom", "Segmented",
      "Select", "Selectable", "SelectComponents", "SelectedNotebook", "SelectFirst",
      "SelectionMove", "SelectWithContents", "SelfLoopStyle", "SemanticImport",
      "SemanticImportString", "SeparateBoundaries", "Sequence", "SequenceAlignment",
      "SequenceCount", "SequenceCases", "SequenceFold", "SequenceFoldList", "SequenceForm",
      "SequencePosition", "SequenceReplace", "SequenceSplit", "Series", "SeriesCoefficient",
      "SeriesData", "SessionSubmit", "SessionTime", "Set", "SetAccuracy", "SetAlphaChannel",
      "SetAttributes", "SetDelayed", "SetDirectory", "SetEnvironment", "SetFileDate", "SetOptions",
      "SetPrecision", "SetProperty", "SetSharedFunction", "SetStreamPosition", "SetSystemModel",
      "Setter", "SetterBar", "Setting", "Shallow", "ShannonWavelet", "Share", "Sharpen",
      "Sharpening", "ShearingMatrix", "ShearingTransform", "ShiftRegisterSequence", "Short",
      "ShortDownArrow", "Shortest", "ShortestCurveDistance", "ShortLeftArrow", "ShortRightArrow",
      "ShortTimeFourier", "ShortTimeFourierData", "ShortUpArrow", "Show", "ShowSpecialCharacters",
      "ShowStringCharacters", "ShrinkingDelay", "SiderealTime", "SiegelTheta", "SierpinskiCurve",
      "Sign", "Signature", "SignCmp", "SignedRegionDistance", "SignificanceLevel", "SignPadding",
      "SimilarityRules", "SimpleGraph", "SimpleGraphQ", "SimplePolygonQ", "Simplex", "Simplify",
      "Sin", "Sinc", "SinDegrees", "SinghMaddalaDistribution", "SingularValueDecomposition",
      "SingularValueList", "SingularValuePlot", "Sinh", "SinhIntegral", "SinIntegral", "SixJSymbol",
      "Skeleton", "SkeletonTransform", "SkellamDistribution", "Skewness", "SkewNormalDistribution",
      "Skip", "SliceContourPlot3D", "SliceDensityPlot3D", "SliceDistribution", "Slider", "Slider2D",
      "SlideView", "Slot", "SlotNumber", "SlotSequence", "SlotSequenceNumber", "SmallCircle",
      "Smaller", "SmithDecomposition", "SmithWatermanSimilarity", "SmoothDensityHistogram",
      "SmoothHistogram", "SmoothHistogram3D", "SmoothKernelDistribution", "Snippet",
      "SocketConnect", "SocketListen", "SocketListener", "SocketObject", "SocketOpen",
      "SocketReadMessage", "SocketReadyQ", "Sockets", "SocketWaitAll", "SocketWaitNext",
      "SokalSneathDissimilarity", "SolarEclipse", "SolarTime", "SolidAngle", "Solve", "SolveAlways",
      "SolveValues", "Sort", "SortBy", "SortQueries", "Sound", "SoundNote", "SoundVolume", "Source",
      "SourceConvention", "Sow", "Spacer", "Spacings", "Span", "SparseArray", "SparseArrayQ",
      "SpatialGraphDistribution", "SpearmanRho", "SpecialsFreeQ", "Spectrogram", "Specularity",
      "SpectrogramArray", "SpellingCorrection", "Sphere", "SphereBox", "SpherePoints",
      "SphericalBesselJ", "SphericalBesselY", "SphericalHankelH1", "SphericalHankelH2",
      "SphericalHarmonicY", "SphericalPlot3D", "SphericalRegion", "SphericalShell", "Splice",
      "SplicedDistribution", "Split", "SplitBy", "SpotLight", "Sqrt", "SqrtBox", "Square",
      "SquaredEuclideanDistance", "SquareFreeQ", "SquareIntersection", "SquareMatrixQ", "SquaresR",
      "SquareSubset", "SquareSubsetEqual", "SquareSuperset", "SquareSupersetEqual", "SquareUnion",
      "SquareWave", "SSSTriangle", "StabilityMargins", "StableDistribution", "Stack", "StackBegin",
      "StackedDateListPlot", "StackedListPlot", "StadiumShape", "StandardDeviation",
      "StandardDeviationFilter", "StandardForm", "Standardize", "Standardized",
      "StandbyDistribution", "Star", "StarData", "StarGraph", "StartProcess", "StateFeedbackGains",
      "StateOutputEstimator", "StateResponse", "StateSpaceModel", "StateSpaceTransform",
      "StationaryDistribution", "StationaryWaveletPacketTransform", "StationaryWaveletTransform",
      "StatusArea", "StepMonitor", "StieltjesGamma", "StirlingS1", "StirlingS2",
      "StreamColorFunction", "StreamColorFunctionScaling", "StreamDensityPlot", "StreamPlot",
      "StreamPlot3D", "StreamPoints", "StreamPosition", "Streams", "StreamScale", "StreamStyle",
      "StrictInequalities", "StringCases", "StringContainsQ", "StringCount", "StringDelete",
      "StringDrop", "StringEndsQ", "StringExpression", "StringExtract", "StringForm",
      "StringFormat", "StringFreeQ", "StringInsert", "StringJoin", "StringLength", "StringMatchQ",
      "StringPadLeft", "StringPadRight", "StringPart", "StringPartition", "StringPosition",
      "StringQ", "StringRepeat", "StringReplace", "StringReplaceList", "StringReplacePart",
      "StringReverse", "StringRiffle", "StringRotateLeft", "StringRotateRight", "StringSkeleton",
      "StringSplit", "StringStartsQ", "StringTake", "StringTakeDrop", "StringTemplate",
      "StringToByteArray", "StringToStream", "StringTrim", "StripOnInput", "StripWrapperBoxes",
      "StructuralImportance", "Structure", "StruveH", "StruveL", "StudentTDistribution", "Style",
      "StyleBox", "StyleData", "StyleForm", "Subdivide", "Subfactorial", "Subgraph", "SubMinus",
      "SubPlus", "SubresultantPolynomialRemainders", "SubresultantPolynomials", "Subresultants",
      "Subscript", "SubscriptBox", "Subsequences", "Subset", "SubsetCases", "SubsetCount",
      "SubsetEqual", "SubsetMap", "SubsetPosition", "SubsetQ", "SubsetReplace", "Subsets",
      "SubStar", "SubstitutionSystem", "Subsuperscript", "SubsuperscriptBox", "Subtract",
      "SubtractFrom", "SubtractSides", "SubValues", "Succeeds", "SucceedsEqual",
      "SucceedsSlantEqual", "SucceedsTilde", "Success", "SuchThat", "SudokuSolve", "Sum",
      "SumConvergence", "Summary", "Sunday", "SunPosition", "Sunrise", "Sunset", "SuperDagger",
      "SuperMinus", "SuperPlus", "Superscript", "SuperscriptBox", "Superset", "SupersetEqual",
      "SuperStar", "Surd", "SurfaceArea", "SurfaceGraphics", "SurvivalFunction",
      "SuzukiDistribution", "SwatchLegend", "Switch", "SymbolicDeltaProductArray",
      "SymbolicIdentityArray", "SymbolicOnesArray", "SymbolicZerosArray", "SymbolName", "SymbolQ",
      "SymletWavelet", "Symmetric", "SymmetricDifference", "SymmetricGroup", "SymmetricKey",
      "SymmetricMatrixQ", "SymmetricPolynomial", "SymmetricReduction", "Symmetrize",
      "SymmetrizedArray", "SynchronousInitialization", "SynchronousUpdating", "Syntax",
      "SyntaxForm", "SyntaxInformation", "SyntaxLength", "SyntaxQ", "SystemColor",
      "SystemDialogInput", "SystemModel", "SystemModelAlways", "SystemModelCalibrate",
      "SystemModelDelay", "SystemModeler", "SystemModelEventually", "SystemModelExamples",
      "SystemModelLinearize", "SystemModelMeasurements", "SystemModelParametricSimulate",
      "SystemModelPlot", "SystemModelProgressReporting", "SystemModelReliability", "SystemModels",
      "SystemModelSimulate", "SystemModelSimulateSensitivity", "SystemModelSimulationData",
      "SystemModelSurrogate", "SystemModelSurrogateTrain", "SystemModelSustain",
      "SystemModelUncertaintyPlot", "SystemModelUntil", "SystemModelValidate",
      "SystemModelValidationData", "SystemsModelControllerData", "SystemsModelDelay",
      "SystemsModelDelete", "SystemsModelDimensions", "SystemsModelExtract",
      "SystemsModelFeedbackConnect", "SystemsModelLabels", "SystemsModelOrder",
      "SystemsModelParallelConnect", "SystemsModelSeriesConnect", "SystemsModelSimplify",
      "SystemsModelStateFeedbackConnect", "Table", "TableForm", "TableView", "Tabular",
      "TabularColumn", "TabularRow", "TabView", "TagBox", "TaggingRules", "TagSet", "TagSetDelayed",
      "TagUnset", "Take", "TakeDrop", "TakeLargest", "TakeLargestBy", "TakeList", "TakeSmallest",
      "TakeSmallestBy", "TakeWhile", "Tally", "Tan", "TanDegrees", "Tanh", "TargetStructure",
      "TargetUnits", "TaskExecute", "TaskObject", "TaskRemove", "Tasks", "TautologyQ", "Taylor",
      "TemplateApply", "TemplateBox", "TemplateExpression", "TemplateIf", "TemplateObject",
      "TemplateSequence", "TemplateSlot", "TemporalData", "Temporary", "TensorContract",
      "TensorDimensions", "TensorExpand", "TensorProduct", "TensorRank", "TensorSymmetry",
      "TensorTranspose", "TensorWedge", "TernaryListPlot", "TestReport", "TestReportObject",
      "TestResultObject", "Tetrahedron", "TeXForm", "Text", "TextCases", "TextCell", "TextData",
      "TextElement", "TextGrid", "TextPacket", "TextRecognize", "TextSentences", "TextString",
      "TextStructure", "Texture", "TextureCoordinateFunction", "TextureCoordinateScaling",
      "TextWords", "ThemeColor", "Therefore", "ThermometerGauge", "Thickness", "Thinning", "Thread",
      "Threaded", "ThreeJSymbol", "Threshold", "Through", "Throw", "ThueMorse", "Thumbnail",
      "Thursday", "TickLabels", "Tilde", "TildeEqual", "TildeFullEqual", "TildeTilde",
      "TimeConstrained", "TimeConstraint", "TimeDirection", "TimelinePlot", "TimeObject",
      "TimeRemaining", "Times", "TimesBy", "TimeSeries", "TimeSeriesInsert", "TimeSeriesMap",
      "TimeSeriesResample", "TimeSeriesRescale", "TimeSeriesShift", "TimeSeriesThread",
      "TimeSeriesWindow", "TimeSystem", "TimeSystemConvert", "TimeUsed", "TimeValue", "TimeZone",
      "TimeZoneConvert", "TimeZoneOffset", "Timing", "ToBoxes", "ToCharacterCode", "ToColor",
      "ToContinuousTimeModel", "ToDataset", "ToDiscreteTimeModel", "ToeplitzMatrix", "ToExpression",
      "ToFileName", "Together", "Toggler", "TogglerBar", "ToIntervalData", "ToLowerCase",
      "Tomorrow", "ToNumberField", "Tooltip", "TooltipBox", "TopHatTransform", "ToPolarCoordinates",
      "TopologicalSort", "ToRadicals", "TortoiseShellBracket", "ToRules", "Torus", "TorusGraph",
      "ToSphericalCoordinates", "ToString", "ToTabular", "Total", "TotalLayer",
      "TotalVariationFilter", "TotalWidth", "TouchscreenAutoZoom", "ToUnicode", "ToUpperCase", "Tr",
      "Trace", "TraceDepth", "TraceDialog", "TraceForm", "TracePrint", "TraceScan",
      "TrackedSymbols", "TrackingFunction", "TradingChart", "TraditionalForm",
      "TransferFunctionCancel", "TransferFunctionExpand", "TransferFunctionFactor",
      "TransferFunctionModel", "TransferFunctionPoles", "TransferFunctionZeros",
      "TransformationClass", "TransformationFunction", "TransformationMatrix",
      "TransformedDistribution", "TransformedField", "TransformedRegion", "TransitionDuration",
      "TransitiveClosure", "TransitiveClosureGraph", "TransitiveReductionGraph", "Translate",
      "TranslationTransform", "Transliterate", "Transpose", "Tree", "TreeCases", "TreeChildren",
      "TreeCount", "TreeData", "TreeDelete", "TreeDepth", "TreeExpression", "TreeExtract",
      "TreeFold", "TreeForm", "TreeGraph", "TreeGraphQ", "TreeInsert", "TreeLayout",
      "TreeLeafCount", "TreeLeafQ", "TreeLeaves", "TreeLevel", "TreeMap", "TreePlot",
      "TreePosition", "TreeQ", "TreeReplacePart", "TreeRules", "TreeScan", "TreeSelect", "TreeSize",
      "Triangle", "TriangleCenter", "TriangleConstruct", "TriangleMeasurement", "TriangleWave",
      "TriangularDistribution", "TriangulateMesh", "TrigExpand", "TrigFactor", "Trigger",
      "TrigReduce", "TrigSimplifyFu", "TrigToExp", "TrimmedMean", "TrimmedVariance", "TrueQ",
      "TruncatedDistribution", "TsallisQGaussianDistribution", "TTest", "Tube", "Tuesday",
      "TukeyLambdaDistribution", "TukeyWindow", "Tuples", "TuranGraph", "TuringMachine",
      "TuttePolynomial", "TwoWayRule", "UnaryMinusPlus", "UnaryPlus", "UnaryPlusMinus", "UnateQ",
      "Uncompress", "Undefined", "UnderBar", "Underflow", "Underlined", "Underoverscript",
      "UnderoverscriptBox", "Underscript", "UnderscriptBox", "UndirectedEdge", "UndirectedGraph",
      "UndirectedGraphQ", "UndoTrackedVariables", "Unequal", "UnequalTo", "Unevaluated",
      "UniformDistribution", "UniformGraphDistribution", "UniformPolyhedron",
      "UniformSumDistribution", "Union", "UnionPlus", "Unique", "UniqueElements", "UnitaryMatrixQ",
      "UnitBox", "UnitConvert", "UnitDimensions", "Unitize", "UnitSimplify", "UnitStep",
      "UnitSystem", "UnitTriangle", "UnitVector", "UnityDimensions", "UnixTime", "Unprotect",
      "UnsameQ", "UnsavedVariables", "Unset", "Until", "UntrackedVariables", "UpArrow",
      "UpArrowBar", "UpArrowDownArrow", "Update", "UpdateInterval", "UpDownArrow", "UpEquilibrium",
      "UpperCaseQ", "UpperLeftArrow", "UpperRightArrow", "UpperTriangularize",
      "UpperTriangularMatrix", "UpperTriangularMatrixQ", "Upsample", "UpSet", "UpSetDelayed",
      "UpTee", "UpTeeArrow", "UpTo", "UpValues", "URL", "URLBuild", "URLDecode", "URLDownload",
      "URLEncode", "URLExecute", "URLFetch", "URLParse", "URLQueryDecode", "URLQueryEncode",
      "URLRead", "URLSave", "Using", "ValenceErrorHandling", "ValidationSet", "ValueDimensions",
      "ValueFunction", "ValueQ", "Values", "VandermondeMatrix", "Variables", "Variance",
      "VarianceEquivalenceTest", "VarianceEstimatorFunction", "VarianceGammaDistribution",
      "VariationalD", "VectorAngle", "VectorAround", "VectorAspectRatio", "VectorColorFunction",
      "VectorColorFunctionScaling", "VectorDensityPlot", "VectorGreater", "VectorGreaterEqual",
      "VectorLess", "VectorLessEqual", "VectorMarkers", "VectorPlot", "VectorPlot3D",
      "VectorPoints", "VectorQ", "VectorScale", "VectorScaling", "VectorSizes", "VectorStyle",
      "VectorSymbol", "Vee", "Verbatim", "VerificationTest", "VerifyConvergence",
      "VerifyDigitalSignature", "VerifySolutions", "VerifyTestAssumptions", "VertexAdd",
      "VertexCapacity", "VertexChromaticNumber", "VertexColors", "VertexComponent",
      "VertexConnectivity", "VertexContract", "VertexCoordinateRules", "VertexCoverQ",
      "VertexDelete", "VertexCoordinates", "VertexCount", "VertexDegree", "VertexEccentricity",
      "VertexInComponent", "VertexInDegree", "VertexIndex", "VertexLabeling", "VertexLabelStyle",
      "VertexOutComponent", "VertexOutDegree", "VertexList", "VertexNormals", "VertexQ",
      "VertexRenderingFunction", "VertexReplace", "VertexShape", "VertexTextureCoordinates",
      "VertexWeight", "VertexWeightedGraphQ", "VerticalBar", "VerticalGauge", "VerticalSeparator",
      "VerticalSlider", "VerticalTilde", "ViewAngle", "ViewCenter", "ViewMatrix", "ViewProjection",
      "ViewRange", "ViewVector", "ViewVertical", "Visible", "Volume", "VonMisesDistribution",
      "VoronoiMesh", "WaitAll", "WakebyDistribution", "WaringYuleDistribution",
      "WarpingCorrespondence", "WarpingDistance", "WatershedComponents", "WatsonUSquareTest",
      "WattsStrogatzGraphDistribution", "WaveletBestBasis", "WaveletFilterCoefficients",
      "WaveletImagePlot", "WaveletListPlot", "WaveletMapIndexed", "WaveletMatrixPlot", "WaveletPhi",
      "WaveletPsi", "WaveletScalogram", "WaveletThreshold", "WeaklyConnectedComponents",
      "WeaklyConnectedGraphQ", "WeakStationarity", "WebAudioSearch", "WeberE", "WebImageSearch",
      "WebSearch", "Wedge", "Wednesday", "Weekend", "WeibullDistribution", "WeierstrassHalfPeriods",
      "WeierstrassInvariants", "WeierstrassP", "WeierstrassPPrime", "WeierstrassSigma",
      "WeierstrassZeta", "WeightedAdjacencyGraph", "WeightedAdjacencyMatrix", "WeightedData",
      "WeightedGraphQ", "Weights", "WelchWindow", "WheelGraph", "WhenEvent", "Which", "While",
      "WhiteCornerBracket", "WhiteNoiseProcess", "WhittakerM", "WhittakerW", "WienerFilter",
      "WienerProcess", "WignerSemicircleDistribution", "WikidataData", "WindowSize",
      "WinsorizedMean", "WinsorizedVariance", "WishartMatrixDistribution", "With", "WordBoundary",
      "WordCloud", "WordCount", "WordCounts", "WordFrequency", "WordOrientation",
      "WordSelectionFunction", "WordSpacings", "Write", "WriteLine", "WriteString", "Wronskian",
      "XMLElement", "XMLObject", "XMLTemplate", "Xnor", "Xor", "XYZColor", "Yesterday",
      "YuleDissimilarity", "ZernikeR", "Zeta", "ZetaZero", "ZipfDistribution", "ZTest", "ZTransform"};

  // END_FUNCTION_SYMBOLS

  public static Map<String, Integer> RUBI_STATISTICS_MAP;

  /** Map the lower case identifier name to the upper case MMA language function name. */
  public static final Map<String, String> PREDEFINED_SYMBOLS_MAP =
      ParserConfig.TRIE_STRING2STRING_BUILDER.withMatch(TrieMatch.EXACT).build(); // Tries.forStrings();

  /** The alias name of some functions */
  private static final String[] ALIASES_STRINGS =
      {"ACos", "ACsc", "ASin", "ASec", "ATan", "ACosh", "ACsch", "ASinh", "ASech", "ATanh",
          "Divergence", "Diff", "EvalF", "Int", "Ln", "Trunc", "NthRoot"};

  /** The implemented function names for the alias function names. */
  private static final String[] ALIASES_SUBSTITUTES =
      {"ArcCos", "ArcCsc", "ArcSin", "ArcSec", "ArcTan", "ArcCosh", "ArcCsch", "ArcSinh", "ArcSech",
          "ArcTanh", "Div", "D", "N", "Integrate", "Log", "IntegerPart", "Surd"};

  /** Aliases which are mapped to the standard function symbols. */
  public static final Map<String, String> PREDEFINED_ALIASES_MAP =
      ParserConfig.TRIE_STRING2STRING_BUILDER.withMatch(TrieMatch.EXACT).build(); // Tries.forStrings();

  public static final String TIMES_STRING =
      ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS ? "times" : "Times";
  public static final String TRUE_STRING = "true"; // : "True";

  /** SuggestTree for all <code>DOLLAR_STRINGS, SYMBOL_STRINGS, FUNCTION_STRINGS</code> */
  private static SuggestTree SUGGEST_TREE = new SuggestTree(10000);

  public static SuggestTree getSuggestTree() {

    synchronized (AST2Expr.class) {
      if (SUGGEST_TREE.size() == 0) {
        synchronized (SUGGEST_TREE) {
          for (String str : FUNCTION_STRINGS) {
            if (str.length() > 1) {
              SUGGEST_TREE.put(str.toLowerCase(Locale.US), 2);
            }
          }
          for (String str : SYMBOL_STRINGS) {
            if (str.length() > 1) {
              SUGGEST_TREE.put(str.toLowerCase(Locale.US), 1);
            }
          }
          for (String str : DOLLAR_STRINGS) {
            if (str.length() > 1) {
              SUGGEST_TREE.put(str.toLowerCase(Locale.US), 1);
            }
          }
          for (String str : PHYSICAL_CONSTANTS_STRINGS) {
            if (str.length() > 1) {
              SUGGEST_TREE.put(str.toLowerCase(Locale.US), 1);
            }
          }
        }
      }
      return SUGGEST_TREE;
    }
  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      for (String str : UPPERCASE_SYMBOL_STRINGS) {
        // these constants must be written in upper case characters
        PREDEFINED_SYMBOLS_MAP.put(str, str);
      }
      for (String str : DOLLAR_STRINGS) {
        PREDEFINED_SYMBOLS_MAP.put(str.toLowerCase(Locale.ENGLISH), str);
      }
      for (String str : SYMBOL_STRINGS) {
        PREDEFINED_SYMBOLS_MAP.put(str.toLowerCase(Locale.ENGLISH), str);
      }
      for (String str : PHYSICAL_CONSTANTS_STRINGS) {
        PREDEFINED_SYMBOLS_MAP.put(str.toLowerCase(Locale.ENGLISH), str);
      }
      for (String str : FUNCTION_STRINGS) {
        PREDEFINED_SYMBOLS_MAP.put(str.toLowerCase(Locale.ENGLISH), str);
      }
      if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
        for (int i = 0; i < ALIASES_STRINGS.length; i++) {
          PREDEFINED_ALIASES_MAP.put(ALIASES_STRINGS[i].toLowerCase(Locale.ENGLISH),
              ALIASES_SUBSTITUTES[i]); // YMBOLS[i]);
        }
      }
      if (Config.RUBI_CONVERT_SYMBOLS) {
        for (int i = 0; i < ALIASES_STRINGS.length; i++) {
          PREDEFINED_SYMBOLS_MAP.put(ALIASES_STRINGS[i].toLowerCase(Locale.ENGLISH),
              ALIASES_STRINGS[i]);
        }
      }
      if (Config.RUBI_CONVERT_SYMBOLS) {
        RUBI_STATISTICS_MAP = new TreeMap<String, Integer>();
      }
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private long fPrecision;

  private boolean fLowercaseEnabled;

  private EvalEngine fEngine;

  /**
   * @param sType
   * @param tType
   * @deprecated
   */
  @Deprecated
  public AST2Expr(final Class<ASTNode> sType, final Class<IExpr> tType) {
    this(false, EvalEngine.get());
  }

  public AST2Expr() {
    this(false, EvalEngine.get());
  }

  public AST2Expr(EvalEngine engine) {
    this(false, engine);
  }

  public AST2Expr(boolean lowercaseEnabled, EvalEngine engine) {
    super();
    fLowercaseEnabled = lowercaseEnabled;
    fEngine = engine;
  }

  /**
   * Converts a parsed FunctionNode expression into an IAST expression.
   *
   * @param functionNode the parsed elements which should be added to the <code>IAST</code>
   * @param ast the empty <code>IAST</code> instance without any elements
   * @return the <code>ast</code>with the added elements
   */
  public IAST convert(FunctionNode functionNode, IASTAppendable ast) {
    ast.set(0, convertNode(functionNode.get(0)));
    for (int i = 1; i < functionNode.size(); i++) {
      ast.append(convertNode(functionNode.get(i)));
    }
    return ast;
  }

  public IExpr convert(ASTNode node) {
    fPrecision = fEngine.getNumericPrecision();
    return convertNode(node);
  }

  /**
   * Converts a parsed ASTNode expression into a Symja IExpr expression
   *
   * @param node the parsed ASTNode
   * @return the Symja expression
   */
  private IExpr convertNode(ASTNode node) {
    if (node == null) {
      return null;
    }

    if (node instanceof FunctionNode) {
      final FunctionNode functionNode = (FunctionNode) node;
      int size = functionNode.size();
      IAST ast;
      switch (size) {
        case 1:
          ast = F.headAST0(convertNode(functionNode.get(0)));
          break;
        case 2:
          ast = F.unaryAST1(convertNode(functionNode.get(0)), convertNode(functionNode.get(1)));
          break;
        case 3:
          ast = F.binaryAST2(convertNode(functionNode.get(0)), convertNode(functionNode.get(1)),
              convertNode(functionNode.get(2)));
          break;
        case 4:
          ast = F.ternaryAST3(convertNode(functionNode.get(0)), convertNode(functionNode.get(1)),
              convertNode(functionNode.get(2)), convertNode(functionNode.get(3)));
          break;
        default:
          ast = F.mapRange(convertNode(functionNode.get(0)), 1, functionNode.size(), i -> {
            return convertNode(functionNode.get(i));
          });
      }

      int functionID = ast.headID();
      if (functionID > ID.UNKNOWN) {
        IExpr temp = evaluateOnInput(functionID, ast, functionNode);
        if (temp.isPresent()) {
          return temp;
        }
      }
      return ast;
    }
    if (node instanceof SymbolNode) {
      SymbolNode symbolNode = (SymbolNode) node;
      String nodeStr = symbolNode.getString();
      String context = symbolNode.context();
      if (context.length() > 0) {
        // Foo`Bar, Internal`Kernel`x, `Private`x: the context was written in the source and decides
        // which symbol this is, so the search through $ContextPath that convertSymbol does must not
        // happen
        return F.symbol(nodeStr, context, null, fEngine);
      }
      return convertSymbol(nodeStr);
    }
    // because of inheritance: check Pattern3Node before Pattern2Node before
    // PatternNode
    if (node instanceof Pattern3Node) {
      final Pattern3Node p3n = (Pattern3Node) node;
      SymbolNode sn = p3n.getSymbol();
      return F.$ps((ISymbol) convertNode(sn), convertNode(p3n.getConstraint()), p3n.isDefault(),
          true);
    }
    if (node instanceof Pattern2Node) {
      final Pattern2Node p2n = (Pattern2Node) node;
      SymbolNode sn = p2n.getSymbol();
      return F.$ps((ISymbol) convertNode(sn), convertNode(p2n.getConstraint()), p2n.isDefault(),
          false);
    }
    if (node instanceof PatternNode) {
      final PatternNode pn = (PatternNode) node;
      SymbolNode sn = pn.getSymbol();
      if (sn == null) {
        return F.$b(convertNode(pn.getConstraint()), pn.isDefault());
      }
      ASTNode defaultValue = pn.getDefaultValue();
      if (defaultValue != null) {
        return F.Optional(
            F.$p((ISymbol) convertNode(pn.getSymbol()), convertNode(pn.getConstraint())),
            convertNode(defaultValue));
      }
      return F.$p((ISymbol) convertNode(pn.getSymbol()), convertNode(pn.getConstraint()),
          pn.isDefault());
    }

    if (node instanceof IntegerNode) {
      final IntegerNode integerNode = (IntegerNode) node;
      final String iStr = integerNode.getString();
      if (iStr != null) {
        return F.ZZ(iStr, integerNode.getNumberFormat());
      }
      return F.ZZ(integerNode.getIntValue());
    }
    if (node instanceof FractionNode) {
      FractionNode fr = (FractionNode) node;
      IInteger numerator = (IInteger) convertNode(fr.getNumerator());
      IInteger denominator = (IInteger) convertNode(fr.getDenominator());
      if (denominator.isZero()) {
        return F.Rational(fr.isSign() ? numerator.negate() : numerator, denominator);
      }
      if (denominator.isOne()) {
        return fr.isSign() ? numerator.negate() : numerator;
      }
      // return F.Rational(fr.isSign() ? numerator.negate() : numerator, denominator);
      return F.fraction(fr.isSign() ? numerator.negate() : numerator, denominator);
    }
    if (node instanceof StringNode) {
      return F.$str(node.getString());
    }
    if (node instanceof FloatNode) {
      String nStr = node.getString();
      // The parser writes a precision suffix into the node string - 1.2`30, or 1.5E3`20 once an
      // exponent has been folded in. Neither Double#parseDouble nor Apfloat accepts the backtick,
      // so it has to come off here, and the number keeps the precision it was written with rather
      // than whatever the engine happens to be set to.
      double numberPrecision = -1;
      // x``a is written with the accuracy a, the number of digits behind the decimal point
      boolean accuracyMark = false;
      int tickIndex = nStr.indexOf('`');
      if (tickIndex > 0) {
        String precisionPart = nStr.substring(tickIndex + 1);
        if (precisionPart.startsWith("`")) {
          accuracyMark = true;
          precisionPart = precisionPart.substring(1);
        }
        nStr = nStr.substring(0, tickIndex);
        if (precisionPart.length() > 0) {
          try {
            numberPrecision = Double.parseDouble(precisionPart);
          } catch (NumberFormatException nfe) {
            numberPrecision = -1;
          }
        }
      }
      String floatStr = nStr;
      int index = nStr.indexOf("*^");
      // 2.*^1 has the exponent 1 too
      final boolean hasExponent = index > 0;
      int exponent = 0;
      if (hasExponent) {
        floatStr = nStr.substring(0, index);
        exponent = Integer.parseInt(nStr.substring(index + 2));
      }
      if (numberPrecision > 0 || (accuracyMark && numberPrecision >= 0)) {
        // the precision (or accuracy) is a real number: 1.5`20.3
        String numberStr = hasExponent ? floatStr + "e" + exponent : floatStr;
        return accuracyMark ? F.numAccuracy(numberStr, numberPrecision)
            : F.num(numberStr, numberPrecision);
      }
      if (EvalEngine.isApfloat(fPrecision)) {
        Apfloat apfloatValue = new Apfloat(floatStr, fPrecision);
        if (hasExponent) {
          // value * 10 ^ exponent; an exact power of 10 with a negative exponent has no finite
          // precision
          return F.num(ApfloatMath.scale(apfloatValue, exponent));
        }
        return F.num(apfloatValue);
      }
      NumStr literal = new NumStr(floatStr, exponent);
      if (literal.precision() > ParserConfig.MACHINE_PRECISION) {
        // a literal of more digits than a machine number has the precision of its digits
        return Double.isInfinite(literal.doubleValue()) ? literal.promoted() : literal;
      }
      double doubleValue = Double.parseDouble(floatStr);
      if (hasExponent) {
        // value * 10 ^ exponent, rounded once: 1.*^-17 is the double nearest to 10^-17
        double value = Double.parseDouble(floatStr + "e" + exponent);
        if (Double.isInfinite(value) && Double.isFinite(doubleValue)) {
          // 1.*^400 is an arbitrary precision number of machine precision
          return ApfloatNum.promotedLiteral(floatStr, exponent, ParserConfig.MACHINE_PRECISION);
        }
        return F.num(value);
      }
      return F.num(doubleValue);
    }
    if (node instanceof DoubleNode) {

      return F.num(((DoubleNode) node).doubleValue());
    }

    return F.symbol(node.toString());
  }

  /**
   * Try some &quot;evaluations&quot; for special expressions directly from the &quot;input
   * form&quot;.
   *
   * @param functionID an id <code>&gt; ID.UNKNOWN</code> i.e. a built-in function ID
   * @param ast
   * @param functionNode
   * @return
   */
  private IExpr evaluateOnInput(int functionID, IAST ast, final FunctionNode functionNode) {
    try {
      IExpr expr;
      switch (functionID) {
        case ID.Association:
          if (ast.isAST1() && ast.arg1().isList()) {
            // the rules stay unevaluated here: the evaluation of the keys may give other keys
            IExpr arg1 = ast.arg1();
            if (arg1.isList1() && !arg1.isListOfRules(true)) {
              arg1 = arg1.first();
            }
            if (arg1.isListOfRules(true)) {
              final Set<IExpr> keys = new HashSet<IExpr>();
              if (((IAST) arg1).forAll(x -> x.isRuleAST()
                  && (x.first().isString() || x.first().isNumber()) && keys.add(x.first()))) {
                // different literal keys stay as they are
                return F.assoc((IAST) arg1);
              }
              return ((IAST) arg1).setAtCopy(0, S.Association);
            }
          }
          break;
        // Get["file"] and Import["file"] are converted as they are written. Running them here would
        // load the file while the input is read - also inside Hold, Unevaluated, a delayed
        // definition or a packet that LinkWrite sends to another kernel
        case ID.Times:
          if (ast.isAST2() && ast.arg1().isMinusOne() && ast.arg2().isNumber()) {
            // a - 4 is read as a + (-4), also where it is never evaluated, as in the pattern of
            // f(d_Symbol - 4) /; test :> rhs
            return ((INumber) ast.arg2()).negate();
          }
          break;
        case ID.Sqrt:
          if (ast.isAST1()) {
            // rewrite from input: Sqrt(x) => Power(x, 1/2)
            return F.Power(ast.getUnevaluated(1), F.C1D2);
          }
          break;
        case ID.Exp:
          if (ast.isAST1()) {
            // rewrite from input: Exp(x) => E^x
            return F.Power(S.E, ast.getUnevaluated(1));
          }
          break;
        case ID.Power:
          if (ast.isPower() && ast.base().isPower() && ast.exponent().isMinusOne()) {
            IAST arg1Power = (IAST) ast.base();
            if (org.matheclipse.core.parser.ExprParserFactory.isReciprocalRewritable(arg1Power)) {
              // Division operator
              // rewrite from input: Power(Power(x, <number>),-1) =>
              // Power(x, - <number>)
              return F.Power(arg1Power.getUnevaluated(1),
                  ((INumber) arg1Power.getUnevaluated(2)).negate());
            }
          }
          break;
        case ID.Blank:
          expr = S.Blank.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.BlankSequence:
          expr = S.BlankSequence.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.BlankNullSequence:
          expr = S.BlankNullSequence.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.Pattern:
          if (!ast.isAST2() || !ast.arg1().isSymbol()) {
            // Pattern[#, _] in the body of a function becomes a pattern only when the slot has
            // been filled in; read as it stands, it is just an expression
            break;
          }
          if (ast.arg2().isAST() && ast.arg2().isFreeOfPatterns()) {
            // x:(Alternatives @@ heads) - the pattern is computed when the expression is evaluated,
            // not while it is read
            break;
          }
          expr = S.Pattern.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.Optional:
          expr = S.Optional.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.OptionsPattern:
          // a pattern from the start, like x_: HoldPattern[f[x_, OptionsPattern[]]] has to match
          // f[a] although nothing inside HoldPattern is evaluated
          expr = S.OptionsPattern.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.Repeated:
          expr = RepeatedPattern.whileParsing(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.Complex:
          if (!ast.isAST2() || !ast.arg1().isNumber() || !ast.arg2().isNumber()) {
            // HoldPattern[Complex[b__]] matches the complex numbers; only two numbers make one
            break;
          }
          expr = S.Complex.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
        case ID.Rational:
          expr = S.Rational.getEvaluator().evaluate(ast, fEngine);
          if (expr.isPresent()) {
            return expr;
          }
          break;
      }
    } catch (ValidateException ve) {
      Errors.printMessage(S.General, ve, fEngine);
    }
    return F.NIL;
  }

  public IExpr convertSymbol(final String nodeStr) {
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      if (nodeStr.length() == 1) {
        if (nodeStr.equals("I")) {
          // special - convert on input
          return F.CI;
        }
        return F.symbol(nodeStr, fEngine);
      }
      String lowercaseStr = nodeStr.toLowerCase(Locale.ENGLISH);
      if (lowercaseStr.equals("infinity")) {
        // special - convert on input
        return F.CInfinity;
      } else if (lowercaseStr.equals("complexinfinity")) {
        // special - convert on input
        return F.CComplexInfinity;
      }
      String temp = PREDEFINED_ALIASES_MAP.get(lowercaseStr);
      if (temp != null) {
        return F.symbol(temp, fEngine);
      }
      return F.symbol(lowercaseStr, fEngine);
    } else {
      String lowercaseStr = nodeStr;
      if (fLowercaseEnabled) {
        lowercaseStr = nodeStr.toLowerCase(Locale.ENGLISH);
        String temp = PREDEFINED_SYMBOLS_MAP.get(lowercaseStr);
        if (temp != null) {
          lowercaseStr = temp;
        }
      }

      if (Config.RUBI_CONVERT_SYMBOLS) {
        Integer num = RUBI_STATISTICS_MAP.get(lowercaseStr);
        if (num == null) {
          RUBI_STATISTICS_MAP.put(lowercaseStr, 1);
        } else {
          RUBI_STATISTICS_MAP.put(lowercaseStr, num + 1);
        }
      }

      if (lowercaseStr.equals("I")) {
        // special - convert on input
        return F.CI;
      } else if (lowercaseStr.equals("Infinity")) {
        // special - convert on input
        return F.CInfinity;
      }
      return F.symbol(lowercaseStr, fEngine);
    }
  }
}
