package org.matheclipse.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.util.Models;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/** The graphs of the module, and the functions which use them. */
public class OntologyTest extends AbstractSemanticTest {

  private static final Model QUANTITIES = Ontologies.QUANTITY_KINDS.model();

  private static final IRI DIMENSIONS =
      RdfTerms.VALUES.createIRI("http://qudt.org/schema/qudt/hasDimensionVector");

  /** The exponents of A, E, L, I, M, H and T. */
  private static final Pattern VECTOR =
      Pattern.compile("A(-?\\d+)E(-?\\d+)L(-?\\d+)I(-?\\d+)M(-?\\d+)H(-?\\d+)T(-?\\d+)D[01]");

  private static final List<String> UNIT_DIMENSIONS = List.of("AmountUnit", "ElectricCurrentUnit",
      "LengthUnit", "LuminousIntensityUnit", "MassUnit", "TemperatureUnit", "TimeUnit");

  /** The dimension vector of a physical quantity in QUDT, or null. */
  private static double[] vector(String quantity) {
    IRI subject =
        RdfTerms.VALUES.createIRI("https://matheclipse.org/ontology/quantity/", quantity);
    IRI vector =
        Models.objectIRI(QUANTITIES.filter(subject, DIMENSIONS, null)).orElse(null);
    if (vector == null) {
      return null;
    }
    Matcher matcher = VECTOR.matcher(vector.getLocalName());
    assertTrue(matcher.matches(), vector.toString());
    double[] exponents = new double[7];
    for (int i = 0; i < 7; i++) {
      exponents[i] = Double.parseDouble(matcher.group(i + 1));
    }
    return exponents;
  }

  /** The dimension vector which the units of Symja give. */
  private double[] unitVector(String input) {
    double[] exponents = new double[7];
    IExpr dimensions = evaluator.eval(input);
    assertTrue(dimensions.isList(), dimensions.toString());
    for (IExpr dimension : (IAST) dimensions) {
      String name = dimension.first().toString();
      int index = UNIT_DIMENSIONS.indexOf(name);
      // an angle, an amount of money or of information has no dimension in the SI
      if (index >= 0) {
        exponents[index] = dimension.second().evalf();
      } else {
        assertTrue(List.of("AngleUnit", "SolidAngleUnit", "MoneyUnit", "InformationUnit")
            .contains(name), name);
      }
    }
    return exponents;
  }

  @Test
  public void testDimensionsOfTheQuantities() {
    int count = 0;
    for (Resource quantity : QUANTITIES
        .filter(null, RDF.TYPE, Ontologies.term("PhysicalQuantity")).subjects()) {
      String name = ((IRI) quantity).getLocalName();
      double[] expected = vector(name);
      if (expected != null) {
        assertEquals(Arrays.toString(expected),
            Arrays.toString(unitVector(
                "QuantityVariableDimensions(QuantityVariable(\"x\", \"" + name + "\"))")),
            name);
        count++;
      }
    }
    assertTrue(count > 80);
  }

  @Test
  public void testDimensionsOfTheFormulas() {
    FormulaOntology formulas = new FormulaOntology();
    assertTrue(formulas.names().size() > 50);
    for (String name : formulas.names()) {
      IAST equation = formulas.equation(name);
      assertTrue(equation.isEqual() && equation.isAST2(), name);
      assertEquals(Arrays.toString(dimensions(equation.arg1(), name)),
          Arrays.toString(dimensions(equation.arg2(), name)), name);
    }
  }

  private double[] dimensions(IExpr expr, String formula) {
    if (expr.isAST(S.QuantityVariable, 3)) {
      double[] vector = vector(expr.second().toString());
      assertNotNull(vector, formula + ": " + expr);
      return vector;
    }
    if (expr.isAST(S.Quantity)) {
      return unitVector("UnitDimensions(\"" + expr.second() + "\")");
    }
    if (expr.isNumericFunction(true)) {
      return new double[7];
    }
    IAST ast = (IAST) expr;
    if (ast.head() == S.Times || ast.head() == S.Divide) {
      double[] product = new double[7];
      for (int i = 1; i < ast.size(); i++) {
        double[] factor = dimensions(ast.get(i), formula);
        int sign = ast.head() == S.Divide && i == 2 ? -1 : 1;
        Arrays.setAll(product, k -> product[k] + sign * factor[k]);
      }
      return product;
    }
    if (ast.head() == S.Power) {
      double exponent = ast.exponent().evalf();
      double[] base = dimensions(ast.base(), formula);
      Arrays.setAll(base, k -> exponent * base[k] + 0.0);
      return base;
    }
    double[] first = dimensions(ast.arg1(), formula);
    if (ast.head() == S.Plus || ast.head() == S.Subtract || ast.head() == S.Minus) {
      for (IExpr term : ast) {
        assertEquals(Arrays.toString(first), Arrays.toString(dimensions(term, formula)), formula);
      }
      return first;
    }
    // the argument of Sin or Exp has no dimension
    assertEquals(Arrays.toString(new double[7]), Arrays.toString(first), formula);
    return new double[7];
  }

  @Test
  public void testFormulasOfTheCoreAreTheSame() {
    check("FormulaData(\"KineticEnergy\")", //
        "QuantityVariable(E,Energy)==1/2*QuantityVariable(m,Mass)*QuantityVariable(v,Speed)^2");
  }

  @Test
  public void testFormulaProperties() {
    check("FormulaData(\"SnellsLaw\", \"Name\")", "Snell's law");
    check("FormulaData(\"SnellsLaw\", \"Subject\")", "optics");
    check("FormulaData(\"SnellsLaw\", \"ExternalIdentifiers\")", //
        "{ExternalIdentifier(WikidataID,Q208391)}");
    check("FormulaData(\"HookesLaw\", \"QuantityVariableDescriptions\")", //
        "<|F->force,k->spring constant,x->extension|>");
    check("ImportString(FormulaData(\"MassDensity\", \"OpenMath\"), \"OpenMath\")", "rho==m/V");
    check("FormulaLookup(\"optics\")", "{SnellsLaw,ThinLensEquation}");
  }

  @Test
  public void testFormulasWithConstants() {
    check("FormulaData(\"MassEnergyEquivalence\", \"m\"->Quantity(1, \"Grams\"))", //
        "QuantityVariable(E,Energy)==Quantity(89875517873681764/1000,\"Joules\")"
            .replace("89875517873681764/1000", "22468879468420441/250"));
    check("FormulaData(\"SimplePendulumPeriod\", \"T\"->Quantity(2, \"Seconds\")) // Quiet", //
        "QuantityVariable(L,Length)==Quantity(196133/(20000*Pi^2),\"Meters\")");
    // the only solution which isn't negative
    check("FormulaData(\"LorentzFactor\", \"gamma\"->2)", //
        "QuantityVariable(v,Speed)==Quantity(149896229*Sqrt(3),\"Meters\"/\"Seconds\")");
  }

  @Test
  public void testFunctions() {
    assertTrue(Ontologies.FUNCTIONS.model().size() > 500);
    check("OpenMathSymbol(Sin)", "URL(http://www.openmath.org/cd/transc1#sin)");
    check("OpenMathSymbol(URL(\"http://www.openmath.org/cd/integer2#euler\"))", "EulerPhi");
    check("OpenMathSymbol(Zeta)", "URL(https://matheclipse.org/cd/symja#Zeta)");
    check("Head(OpenMathSymbol(x))", "OpenMathSymbol");
  }

  @Test
  public void testOntologyData() {
    check("OntologyData()", "{Formulas,Functions,QuantityKinds}");
    evaluator.eval("smo(x_) := URL(\"https://matheclipse.org/ontology#\"<>x); "
        + "name = URL(\"http://www.w3.org/2000/01/rdf-schema#label\"); "
        + "v(x_) := SPARQLVariable(x);");
    // the formulas with a refractive index and the like
    check("OntologyData(\"Formulas\") // SPARQLSelect({RDFTriple(v(\"f\"), name, v(\"n\")), "
        + "SPARQLPropertyPath(v(\"f\"), {smo(\"variable\"), smo(\"quantity\")}, "
        + "URL(\"https://matheclipse.org/ontology/quantity/SpringConstant\"))} -> \"n\", "
        + "\"OrderBy\"->\"n\") // Map(#[\"n\"][[1]]&, #)&", //
        "{Hooke's law,energy of a spring,period of a mass on a spring}");
  }

  /** The formulas name their quantities and the items they are about in other vocabularies. */
  @Test
  public void testLinks() {
    Model formulas = Ontologies.FORMULAS.model();
    for (Map.Entry<String, String> link : Map
        .of("quantity", "https://matheclipse.org/ontology/quantity/").entrySet()) {
      formulas.filter(null, Ontologies.term(link.getKey()), null).objects().forEach(
          target -> assertTrue(QUANTITIES.contains((Resource) target, RDF.TYPE,
              Ontologies.term("PhysicalQuantity")), target.toString()));
    }
  }

  @Test
  public void testRadiusOfAPipe() {
    check("FormulaData(\"HagenPoiseuilleEquation\", {\"P\"->Quantity(2, \"Pascals\"), "
        + "\"eta\"->Quantity(2, \"Pascals\"*\"Seconds\"), \"L\"->Quantity(2, \"Meters\"), "
        + "\"Q\"->Quantity(2, \"Meters\"^3/\"Seconds\")})", //
        "QuantityVariable(r,Radius)==Quantity(2*(2/Pi)^(1/4),\"Meters\")");
  }
}
