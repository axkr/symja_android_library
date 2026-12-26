package org.matheclipse.io.archunit;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import org.matheclipse.core.builtin.GraphicsFunctions;
import org.matheclipse.core.builtin.graphics.RasterPlots;
import org.matheclipse.core.builtin.graphics3d.BarChart3D;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.form.mathml.MathMLFormFactory;
import org.matheclipse.core.io.ImageFormat;
import org.matheclipse.core.numbertheory.AlgebraicNumberField;
import org.matheclipse.core.numbertheory.LLL;
import org.matheclipse.core.numbertheory.MaximalOrder;
import org.matheclipse.core.polynomials.AlgebraicNumberUtils;
import org.matheclipse.core.reflection.system.Beep;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The directions in which the modules and the packages of <code>matheclipse-core</code> may depend
 * on each other.
 *
 * <p>
 * There is no "free of cycles" rule for the core packages: <code>eval</code>,
 * <code>expression</code>, <code>builtin</code> and most others form one large cycle by design. The
 * rules here hold the directions which are clean.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class LayeringArchTest {

  /** The packages of core which the built-in functions are implemented with. */
  private static final String[] BELOW_THE_BUILT_INS = { //
      "org.matheclipse.core.annotation..", //
      "org.matheclipse.core.combinatoric..", //
      "org.matheclipse.core.convert..", //
      "org.matheclipse.core.form..", //
      "org.matheclipse.core.interfaces..", //
      "org.matheclipse.core.numbertheory..", //
      "org.matheclipse.core.numerics..", //
      "org.matheclipse.core.parser..", //
      "org.matheclipse.core.patternmatching..", //
      "org.matheclipse.core.polynomials..", //
      "org.matheclipse.core.reduce..", //
      "org.matheclipse.core.series..", //
      "org.matheclipse.core.units..", //
      "org.matheclipse.core.visit.."};

  @ArchTest
  public static final ArchRule parserDoesNotDependOnOtherModules = noClasses().that() //
      .resideInAPackage("org.matheclipse.parser..") //
      .should().dependOnClassesThat().resideInAPackage("org.matheclipse.core..") //
      .because("matheclipse-parser knows nothing about IExpr; "
          + "org.matheclipse.core.parser converts its result");

  @ArchTest
  public static final ArchRule externalDoesNotDependOnOtherModules = noClasses().that() //
      .resideInAPackage("org.matheclipse.external..") //
      .should().dependOnClassesThat() //
      .resideInAnyPackage("org.matheclipse.core..", "org.matheclipse.parser..") //
      .because("matheclipse-external is the first module of the build");

  @ArchTest
  public static final ArchRule coreDoesNotDependOnLaterModules = noClasses().that() //
      .resideInAPackage("org.matheclipse.core..") //
      .should().dependOnClassesThat().resideInAnyPackage( //
          "org.matheclipse.api..", //
          "org.matheclipse.astro..", //
          "org.matheclipse.audio..", //
          "org.matheclipse.bio..", //
          "org.matheclipse.chem..", //
          "org.matheclipse.compile..", //
          "org.matheclipse.dataset..", //
          "org.matheclipse.gpl..", //
          "org.matheclipse.graphtheory..", //
          "org.matheclipse.image..", //
          "org.matheclipse.internal..", //
          "org.matheclipse.io..", //
          "org.matheclipse.jsgraphics..", //
          "org.matheclipse.model..", //
          "org.matheclipse.nlp..", //
          "org.matheclipse.script..", //
          "org.matheclipse.semantic..") //
      .because("the modules after matheclipse-core register their evaluators with it");

  @ArchTest
  public static final ArchRule builtInsAreOnTop = noClasses().that() //
      .resideInAnyPackage(BELOW_THE_BUILT_INS) //
      .and(not( //
          // these convert to the Root(...) form
          belongToAnyOf(AlgebraicNumberField.class, AlgebraicNumberUtils.class, //
              // these use the Hermite normal form of HermiteDecomposition
              LLL.class, MaximalOrder.class))) //
      .should().dependOnClassesThat() //
      .resideInAnyPackage("org.matheclipse.core.builtin..", "org.matheclipse.core.reflection..") //
      .because("code which a built-in and one of these packages need belongs into the package");

  @ArchTest
  public static final ArchRule awtOnlyForGraphics = noClasses().that() //
      .resideInAPackage("org.matheclipse.core..") //
      .and().resideOutsideOfPackages("org.matheclipse.core.graphics..",
          "org.matheclipse.core.bridge..") //
      .and(not( //
          belongToAnyOf(BarChart3D.class, Beep.class, F.class, GraphicsFunctions.class,
              ImageFormat.class, MathMLFormFactory.class, RasterPlots.class))) //
      .should().dependOnClassesThat().resideInAnyPackage("java.awt..", "javax.swing..") //
      .because("evaluating an expression must not need the java.desktop classes");

  @ArchTest
  public static final ArchRule noInputOutputInTheMatcher = noClasses().that() //
      .resideInAnyPackage("org.matheclipse.core.patternmatching..", "org.matheclipse.core.visit..",
          "org.matheclipse.core.interfaces..") //
      .should().dependOnClassesThat().resideInAnyPackage("java.net..", "java.nio.file..") //
      .orShould().dependOnClassesThat().haveNameMatching(
          "java\\.io\\.(File|FileInputStream|FileOutputStream|FileReader|FileWriter|RandomAccessFile)") //
      .because("matching and traversing an expression is the hot path of the evaluator");
}
