package org.matheclipse.astro.builtin;

import java.util.Arrays;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.matheclipse.astro.convert.AstroBodies;
import org.matheclipse.astro.convert.AstroConvert;
import org.matheclipse.astro.convert.BodyPhysics;
import org.matheclipse.astro.convert.MeeusBodyProvider;
import org.matheclipse.astro.convert.MoonOrientation;
import org.matheclipse.astro.data.AstroDataContext;
import org.matheclipse.astro.meeus.MeeusBody;
import org.matheclipse.astro.meeus.PlanetPhotometry;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.data.Entities;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.orekit.bodies.CelestialBodyFactory;
import org.orekit.errors.OrekitException;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.StaticTransform;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.IERSConventions;

/**
 * Properties of the solar system bodies: <code>AstronomicalData</code> and <code>PlanetData</code>.
 *
 * <p>
 * <code>AstronomicalData</code> is superseded by <code>PlanetData</code> and <code>StarData</code>,
 * so both spellings are here: the older one because that is what the Demonstrations call -
 * <code>AstronomicalData(n)</code> names the <code>n</code>th major body counting outwards from the
 * Sun, so that <code>AstronomicalData(AstronomicalData(k), {"Position",
 * t})</code> composes - and <code>PlanetData</code> because that is what is written now.
 *
 * <p>
 * They differ in what they cover and in what they answer with. <code>AstronomicalData</code> takes
 * the Sun, the Moon and Pluto as well, and gives a position in meters; <code>PlanetData</code> is
 * the eight planets, and gives <code>HelioCoordinates</code> as a <code>Quantity</code> in
 * astronomical units. Both read the same ephemerides.
 *
 * <p>
 * The position is heliocentric and referred to the mean ecliptic and equinox <em>of the date asked
 * for</em> - measured 2026-09-18, where its <code>HelioCoordinates</code> for Mars agrees with this
 * to 1.5e-6 astronomical units, about 150 km. It comes from the bundled DE ephemerides rather than
 * from a two body approximation, which is what {@link AstroOrbitFunctions} would give.
 *
 * <p>
 * The observed properties - distances, phase angle, illuminated fraction, magnitude and angular
 * diameter - take their geometry from the same ephemerides and their magnitude and size formulas
 * from {@link PlanetPhotometry}, ported from Night Vision.
 *
 * <p>
 * The physical properties - radii, flattening, mass, density, gravity, escape velocity, rotation
 * period and obliquity - come from {@link BodyPhysics}: the IAU 2015 radii, the JPL gravitational
 * parameters and the WGCCRE 2015 rotation models that Orekit carries.
 */
public class SolarSystemDataFunctions {

  /**
   * The major bodies in the order <code>AstronomicalData(n)</code> counts them, outwards from the
   * Sun.
   *
   * <p>
   * Pluto is the ninth: this is the classic list the pre-Entity convention was written for, and
   * dropping it would renumber nothing else but would make <code>AstronomicalData(9)</code> a hole.
   */
  private static final String[] MAJOR_BODIES =
      {"Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune", "Pluto"};

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  /** The entity type the planets belong to. */
  private static final String PLANET = "Planet";

  /** The planets, as <code>PlanetData()</code> counts them: the eight, without Pluto. */
  private static final String[] PLANETS =
      {"Mercury", "Venus", "Earth", "Mars", "Jupiter", "Saturn", "Uranus", "Neptune"};

  /**
   * The properties which depend on where the body is seen from: computed from the geocentric
   * positions of the body and the Sun, with the magnitude and size formulas of Meeus.
   */
  private static final String[] OBSERVED_PROPERTIES = {"AngularDiameter", "ApparentMagnitude",
      "DistanceFromEarth", "DistanceFromSun", "IlluminationFraction", "PhaseAngle"};

  /**
   * The properties of the body itself - size, shape, mass and rotation - from {@link BodyPhysics}.
   * Only the obliquity depends on the date, and only slowly.
   */
  private static final String[] PHYSICAL_PROPERTIES = {"Density", "EquatorialRadius",
      "EscapeVelocity", "Gravity", "Mass", "Oblateness", "Obliquity", "PolarRadius", "Radius",
      "RotationPeriod"};

  /** What <code>PlanetData("Properties")</code> lists. */
  private static final String[] PLANET_PROPERTIES = {"AngularDiameter", "Apoapsis",
      "ApparentMagnitude", "Density", "DistanceFromEarth", "DistanceFromSun", "Eccentricity",
      "EquatorialRadius", "EscapeVelocity", "Gravity", "HelioCoordinates", "IlluminationFraction",
      "Mass", "Oblateness", "Obliquity", "OrbitPeriod", "Periapsis", "PhaseAngle", "PolarRadius",
      "Radius", "RotationPeriod", "SemimajorAxis"};

  /**
   * The orbital elements of the planets in the order of {@link #PLANETS}: the semi major axis in
   * astronomical units, the eccentricity and the orbital period, in days for the inner planets
   * and in Julian years from Mars on.
   */
  private static final double[][] ORBITAL_ELEMENTS = {
      {0.3870989299767116, 0.20563069, 87.969257175}, //
      {0.7233319899564834, 0.00677323, 224.700799215}, //
      {1.0000001099398387, 0.01671022, 365.25635535}, //
      {1.5236623099083345, 0.09341233, 1.8808476}, //
      {5.203363009686959, 0.04839266, 11.862615}, //
      {9.537070319426238, 0.0541506, 29.447498}, //
      {19.19126392884543, 0.04716771, 84.016846}, //
      {30.068963478191013, 0.00858587, 164.79132}};

  /** The entity type the minor planets belong to. */
  private static final String MINOR_PLANET = "MinorPlanet";

  /**
   * A minor planet and its orbital elements, laid out as a row of {@link #ORBITAL_ELEMENTS}: the
   * semi major axis in astronomical units, the eccentricity and the orbital period in Julian years.
   */
  private record MinorPlanet(String name, double[] elements) {}

  /** The minor planets <code>MinorPlanetData()</code> knows. */
  private static final MinorPlanet[] MINOR_PLANETS =
      {new MinorPlanet("Ceres",
          new double[] {2.7666197369118376, 0.07918392349982492, 4.60184947119036})};

  /** What <code>MinorPlanetData("Properties")</code> lists. */
  private static final String[] MINOR_PLANET_PROPERTIES =
      {"Apoapsis", "Eccentricity", "OrbitPeriod", "Periapsis", "SemimajorAxis"};

  /** The entity type of the dwarf planets. */
  private static final String DWARF_PLANET = "DwarfPlanet";

  /**
   * The dwarf planets <code>DwarfPlanetData()</code> knows: Pluto with ephemerides and a rotation
   * model, Ceres with its orbital elements only.
   */
  private static final String[] DWARF_PLANETS = {"Ceres", "Pluto"};

  /**
   * Pluto's elements, laid out as a row of {@link #ORBITAL_ELEMENTS}: the J2000 semi major axis and
   * eccentricity of JPL's approximate elements, and the sidereal period of 90560 days in Julian
   * years.
   */
  private static final double[] PLUTO_ELEMENTS = {39.48211675, 0.2488273, 247.9398};

  /** The entity type of the planetary moons. */
  private static final String PLANETARY_MOON = "PlanetaryMoon";

  /** The moons <code>PlanetaryMoonData()</code> knows. */
  private static final String[] PLANETARY_MOONS = {"Moon"};

  /**
   * The Moon's mean orbit: the semi major axis in kilometers, the eccentricity and the sidereal
   * period in days.
   */
  private static final double[] MOON_ELEMENTS = {384399.0, 0.0549, 27.321661};

  /** What <code>PlanetaryMoonData("Properties")</code> lists. */
  private static final String[] PLANETARY_MOON_PROPERTIES = {"AngularDiameter", "Apoapsis",
      "Density", "DistanceFromEarth", "DistanceFromSun", "Eccentricity", "EquatorialRadius",
      "EscapeVelocity", "Gravity", "IlluminationFraction", "LibrationLatitude",
      "LibrationLongitude", "Mass", "Oblateness", "Obliquity", "OrbitPeriod", "ParentPlanet",
      "Periapsis", "PhaseAngle", "PolarRadius", "Radius", "RotationPeriod", "SemimajorAxis"};

  /** The planets up to this index give their orbital period in days. */
  private static final int LAST_PERIOD_IN_DAYS = 2;

  /** The meters in an international mile. */
  private static final double METERS_PER_MILE = 1609.344;

  /** The visual magnitude of the Sun at one astronomical unit. */
  private static final double SUN_MAGNITUDE = -26.74;

  private static class Initializer {

    private static void init() {
      S.AstronomicalData.setEvaluator(new AstronomicalData());
      S.PlanetData.setEvaluator(new PlanetData());
      Entities.register(PLANET, S.PlanetData);
      S.MinorPlanetData.setEvaluator(new MinorPlanetData());
      Entities.register(MINOR_PLANET, S.MinorPlanetData);
      S.DwarfPlanetData.setEvaluator(new DwarfPlanetData());
      Entities.register(DWARF_PLANET, S.DwarfPlanetData);
      S.PlanetaryMoonData.setEvaluator(new PlanetaryMoonData());
      Entities.register(PLANETARY_MOON, S.PlanetaryMoonData);
    }
  }

  /**
   * <code>AstronomicalData(n)</code>, <code>AstronomicalData(body)</code> or
   * <code>AstronomicalData(body, {"Position", date})</code>.
   */
  private static final class AstronomicalData extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int index = arg1.toIntDefault();
      if (index != Config.INVALID_INT) {
        // AstronomicalData(n) is a name, which needs no ephemerides and no data files
        return ast.isAST1() && index >= 1 && index <= MAJOR_BODIES.length
            ? F.stringx(MAJOR_BODIES[index - 1])
            : F.NIL;
      }
      String bodyName = AstroBodies.nameOf(Entities.nameOf(arg1, PLANET));
      if (bodyName == null) {
        return Errors.printMessage(S.AstronomicalData, "astrobody", F.List(arg1, ast), engine);
      }
      if (ast.isAST1()) {
        // the body named as this function spells it, which is what the position form takes
        return F.stringx(bodyName);
      }
      IExpr property = ast.arg2();
      IExpr dateExpr = F.NIL;
      if (property.isList()) {
        IAST spec = (IAST) property;
        if (spec.argSize() < 1) {
          return Errors.printMessage(S.AstronomicalData, "astroprop", F.List(property, ast),
              engine);
        }
        property = spec.arg1();
        if (spec.argSize() >= 2) {
          dateExpr = spec.arg2();
        }
      }
      property = Entities.propertyOf(property, PLANET);
      if (isOneOf(property, PHYSICAL_PROPERTIES)) {
        return physicalProperty(bodyName, property.toString(), dateExpr, false,
            S.AstronomicalData, ast, engine);
      }
      boolean observed = isObservedProperty(property);
      if (!property.isString("Position") && !observed) {
        return Errors.printMessage(S.AstronomicalData, "astroprop", F.List(property, ast), engine);
      }
      if (!AstroDataContext.checkAvailable(S.AstronomicalData, engine)) {
        return F.NIL;
      }
      AbsoluteDate date = dateOf(dateExpr, S.AstronomicalData, ast, engine);
      if (date == null) {
        return F.NIL;
      }
      try {
        if (observed) {
          return observedProperty(bodyName, property.toString(), date);
        }
        Vector3D position = heliocentricEclipticPosition(bodyName, date);
        return F.List(F.num(position.getX()), F.num(position.getY()), F.num(position.getZ()));
      } catch (OrekitException oex) {
        return Errors.printMessage(S.AstronomicalData, "orekitdata",
            F.List(F.stringx(oex.getMessage())), engine);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>PlanetData()</code>, or <code>PlanetData(planet, "HelioCoordinates")</code> - the
   * spelling which replaced <code>AstronomicalData</code>.
   *
   * <p>
   * Only the eight planets answer to it, and the coordinates come back in astronomical units
   * (measured 2026-09-18).
   */
  private static final class PlanetData extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // the planets themselves, as the entities standing for them
        return entities(PLANET, PLANETS);
      }
      if (ast.isAST1() && ast.arg1().isString("Properties")) {
        return strings(PLANET_PROPERTIES);
      }
      String bodyName = planetNamed(ast.arg1());
      if (bodyName == null) {
        return Errors.printMessage(S.PlanetData, "astrobody", F.List(ast.arg1(), ast), engine);
      }
      if (ast.isAST1()) {
        // a lone planet is the entity that stands for it, as ElementData answers for an element
        return Entities.entity(PLANET, F.stringx(bodyName));
      }
      IExpr dateExpr = ast.arg2().isList() && ((IAST) ast.arg2()).argSize() >= 2
          ? ((IAST) ast.arg2()).arg2()
          : F.NIL;
      IExpr property = Entities.propertyOf(propertyOfSpec(ast.arg2()), PLANET);
      int index = Arrays.asList(PLANETS).indexOf(bodyName);
      IExpr element = orbitalElement(ORBITAL_ELEMENTS[index],
          index <= LAST_PERIOD_IN_DAYS ? "Days" : "JulianYears", property);
      if (element.isPresent()) {
        return element;
      }
      if (isOneOf(property, PHYSICAL_PROPERTIES)) {
        return physicalProperty(bodyName, property.toString(), dateExpr, true, S.PlanetData, ast,
            engine);
      }
      boolean observed = isObservedProperty(property);
      if (!property.isString("HelioCoordinates") && !observed) {
        return Errors.printMessage(S.PlanetData, "astroprop", F.List(property, ast), engine);
      }
      if (!AstroDataContext.checkAvailable(S.PlanetData, engine)) {
        return F.NIL;
      }
      AbsoluteDate date = dateOf(dateExpr, S.PlanetData, ast, engine);
      if (date == null) {
        return F.NIL;
      }
      try {
        if (observed) {
          return observedProperty(bodyName, property.toString(), date);
        }
        Vector3D position = heliocentricEclipticPosition(bodyName, date);
        return F.List(astronomicalUnits(position.getX()), astronomicalUnits(position.getY()),
            astronomicalUnits(position.getZ()));
      } catch (OrekitException oex) {
        return Errors.printMessage(S.PlanetData, "orekitdata", F.List(F.stringx(oex.getMessage())),
            engine);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /**
   * <code>MinorPlanetData()</code>, <code>MinorPlanetData("Properties")</code>,
   * <code>MinorPlanetData(body)</code> or <code>MinorPlanetData(body, property)</code> for the
   * orbital elements <code>"SemimajorAxis"</code>, <code>"Eccentricity"</code> and
   * <code>"OrbitPeriod"</code>.
   *
   * <p>
   * A separate type from the planets, so that <code>EntityList("Planet")</code> stays the eight
   * planets.
   */
  private static final class MinorPlanetData extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return entities(MINOR_PLANET,
            Arrays.stream(MINOR_PLANETS).map(MinorPlanet::name).toArray(String[]::new));
      }
      if (ast.isAST1() && ast.arg1().isString("Properties")) {
        return strings(MINOR_PLANET_PROPERTIES);
      }
      MinorPlanet body = minorPlanetNamed(ast.arg1());
      if (body == null) {
        return Errors.printMessage(S.MinorPlanetData, "astrobody", F.List(ast.arg1(), ast),
            engine);
      }
      if (ast.isAST1()) {
        return Entities.entity(MINOR_PLANET, F.stringx(body.name()));
      }
      // the elements do not change with a date, so a {property, date} spec reads the property
      IExpr property = Entities.propertyOf(propertyOfSpec(ast.arg2()), MINOR_PLANET);
      IExpr element = orbitalElement(body.elements(), "JulianYears", property);
      if (element.isPresent()) {
        return element;
      }
      return Errors.printMessage(S.MinorPlanetData, "astroprop", F.List(property, ast), engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /**
   * <code>DwarfPlanetData()</code>, <code>DwarfPlanetData("Properties")</code>,
   * <code>DwarfPlanetData(body)</code> or <code>DwarfPlanetData(body, property)</code> with the
   * properties of <code>PlanetData</code>.
   *
   * <p>
   * Pluto answers all of them from the ephemerides and the WGCCRE 2015 rotation model, except for
   * its mass: the gravitational parameter the ephemerides carry is the one of Pluto and Charon
   * together. Ceres answers its orbital elements; its other properties are
   * <code>Missing("NotAvailable")</code>.
   */
  private static final class DwarfPlanetData extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return entities(DWARF_PLANET, DWARF_PLANETS);
      }
      if (ast.isAST1() && ast.arg1().isString("Properties")) {
        return strings(PLANET_PROPERTIES);
      }
      String name = namedIn(Entities.nameOf(ast.arg1(), DWARF_PLANET), DWARF_PLANETS);
      if (name == null) {
        return Errors.printMessage(S.DwarfPlanetData, "astrobody", F.List(ast.arg1(), ast),
            engine);
      }
      if (ast.isAST1()) {
        return Entities.entity(DWARF_PLANET, F.stringx(name));
      }
      IExpr dateExpr = dateOfSpec(ast.arg2());
      IExpr property = Entities.propertyOf(propertyOfSpec(ast.arg2()), DWARF_PLANET);
      boolean isPluto = "Pluto".equals(name);
      double[] elements = isPluto ? PLUTO_ELEMENTS : minorPlanetNamed(F.stringx(name)).elements();
      IExpr element = orbitalElement(elements, "JulianYears", property);
      if (element.isPresent()) {
        return element;
      }
      if (!isOneOf(property, PLANET_PROPERTIES)) {
        return Errors.printMessage(S.DwarfPlanetData, "astroprop", F.List(property, ast), engine);
      }
      if (!isPluto) {
        return F.Missing(F.stringx("NotAvailable"));
      }
      return bodyProperty(CelestialBodyFactory.PLUTO, property.toString(), dateExpr,
          S.DwarfPlanetData, ast, engine);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /**
   * <code>PlanetaryMoonData()</code>, <code>PlanetaryMoonData("Properties")</code>,
   * <code>PlanetaryMoonData(moon)</code> or <code>PlanetaryMoonData(moon, property)</code> - for the
   * Moon, the one satellite with ephemerides and a rotation model here.
   *
   * <p>
   * Besides the physical, orbital and observed properties it gives the libration: the selenographic
   * longitude and latitude of the centre of the Earth, from the lunar libration angles of the DE440
   * ephemerides (see {@link MoonOrientation}).
   */
  private static final class PlanetaryMoonData extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return entities(PLANETARY_MOON, PLANETARY_MOONS);
      }
      if (ast.isAST1() && ast.arg1().isString("Properties")) {
        return strings(PLANETARY_MOON_PROPERTIES);
      }
      String name = namedIn(Entities.nameOf(ast.arg1(), PLANETARY_MOON), PLANETARY_MOONS);
      if (name == null) {
        return Errors.printMessage(S.PlanetaryMoonData, "astrobody", F.List(ast.arg1(), ast),
            engine);
      }
      if (ast.isAST1()) {
        return Entities.entity(PLANETARY_MOON, F.stringx(name));
      }
      IExpr dateExpr = dateOfSpec(ast.arg2());
      IExpr property = Entities.propertyOf(propertyOfSpec(ast.arg2()), PLANETARY_MOON);
      if (!isOneOf(property, PLANETARY_MOON_PROPERTIES)) {
        return Errors.printMessage(S.PlanetaryMoonData, "astroprop", F.List(property, ast),
            engine);
      }
      String propertyName = property.toString();
      switch (propertyName) {
        case "ParentPlanet":
          return Entities.entity(PLANET, F.stringx("Earth"));
        case "SemimajorAxis":
          return F.Quantity(F.num(MOON_ELEMENTS[0]), F.stringx("Kilometers"));
        case "Periapsis":
          return F.Quantity(F.num(MOON_ELEMENTS[0] * (1.0 - MOON_ELEMENTS[1])),
              F.stringx("Kilometers"));
        case "Apoapsis":
          return F.Quantity(F.num(MOON_ELEMENTS[0] * (1.0 + MOON_ELEMENTS[1])),
              F.stringx("Kilometers"));
        case "Eccentricity":
          return F.num(MOON_ELEMENTS[1]);
        case "OrbitPeriod":
          return F.Quantity(F.num(MOON_ELEMENTS[2]), F.stringx("Days"));
        case "LibrationLongitude":
        case "LibrationLatitude":
          return libration(propertyName, dateExpr, ast, engine);
        default:
          return bodyProperty(CelestialBodyFactory.MOON, propertyName, dateExpr,
              S.PlanetaryMoonData, ast, engine);
      }
    }

    /** The Moon's libration in longitude or latitude at the date asked for, in degrees. */
    @AllowNIL
    private static IExpr libration(String property, IExpr dateExpr, IAST ast, EvalEngine engine) {
      if (!AstroDataContext.checkAvailable(S.PlanetaryMoonData, engine)) {
        return F.NIL;
      }
      AbsoluteDate date = dateOf(dateExpr, S.PlanetaryMoonData, ast, engine);
      if (date == null) {
        return F.NIL;
      }
      try {
        double[] libration = MoonOrientation.libration(date);
        return AstroConvert
            .degrees("LibrationLongitude".equals(property) ? libration[0] : libration[1]);
      } catch (OrekitException oex) {
        return Errors.printMessage(S.PlanetaryMoonData, "orekitdata",
            F.List(F.stringx(oex.getMessage())), engine);
      }
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /** The one of {@code names} that {@code name} spells, ignoring case, or {@code null}. */
  private static String namedIn(IExpr name, String[] names) {
    if (name.isString()) {
      for (String candidate : names) {
        if (candidate.equalsIgnoreCase(name.toString())) {
          return candidate;
        }
      }
    }
    return null;
  }

  /** The date of a <code>{property, date}</code> specification, or {@link F#NIL}. */
  @AllowNIL
  private static IExpr dateOfSpec(IExpr spec) {
    return spec.isList() && ((IAST) spec).argSize() >= 2 ? ((IAST) spec).arg2() : F.NIL;
  }

  /**
   * A physical or observed property, or the heliocentric coordinates, of a body with ephemerides,
   * in the form <code>PlanetData</code> gives them.
   */
  @AllowNIL
  private static IExpr bodyProperty(String bodyName, String property, IExpr dateExpr,
      ISymbol symbol, IAST ast, EvalEngine engine) {
    if (isOneOf(F.stringx(property), PHYSICAL_PROPERTIES)) {
      return physicalProperty(bodyName, property, dateExpr, true, symbol, ast, engine);
    }
    if (!AstroDataContext.checkAvailable(symbol, engine)) {
      return F.NIL;
    }
    AbsoluteDate date = dateOf(dateExpr, symbol, ast, engine);
    if (date == null) {
      return F.NIL;
    }
    try {
      if (isObservedProperty(F.stringx(property))) {
        return observedProperty(bodyName, property, date);
      }
      Vector3D position = heliocentricEclipticPosition(bodyName, date);
      return F.List(astronomicalUnits(position.getX()), astronomicalUnits(position.getY()),
          astronomicalUnits(position.getZ()));
    } catch (OrekitException oex) {
      return Errors.printMessage(symbol, "orekitdata", F.List(F.stringx(oex.getMessage())),
          engine);
    }
  }

  /** The minor planet {@code expr} names, or {@code null}. */
  private static MinorPlanet minorPlanetNamed(IExpr expr) {
    IExpr name = Entities.nameOf(expr, MINOR_PLANET);
    if (name.isString()) {
      for (MinorPlanet body : MINOR_PLANETS) {
        if (body.name().equalsIgnoreCase(name.toString())) {
          return body;
        }
      }
    }
    return null;
  }

  /** The entities of {@code type} with the given names. */
  private static IAST entities(String type, String[] names) {
    IASTAppendable list = F.ListAlloc(names.length);
    for (String name : names) {
      list.append(Entities.entity(type, F.stringx(name)));
    }
    return list;
  }

  /** The names as a list of strings. */
  private static IAST strings(String[] names) {
    IASTAppendable list = F.ListAlloc(names.length);
    for (String name : names) {
      list.append(F.stringx(name));
    }
    return list;
  }

  /** The property of a <code>{property, date}</code> specification, or the specification itself. */
  private static IExpr propertyOfSpec(IExpr spec) {
    return spec.isList() && ((IAST) spec).argSize() >= 1 ? ((IAST) spec).arg1() : spec;
  }

  /**
   * The orbital element <code>"SemimajorAxis"</code>, <code>"Eccentricity"</code> or
   * <code>"OrbitPeriod"</code>, or the distance from the Sun at the ends of the major axis,
   * <code>"Periapsis"</code> <code>a (1 - e)</code> and <code>"Apoapsis"</code>
   * <code>a (1 + e)</code>. None of them needs the ephemerides.
   *
   * @param elements the semi major axis in astronomical units, the eccentricity and the period
   * @param periodUnit the unit the period is given in
   * @return {@link F#NIL} for another property
   */
  private static IExpr orbitalElement(double[] elements, String periodUnit, IExpr property) {
    if (!property.isString()) {
      return F.NIL;
    }
    switch (property.toString()) {
      case "SemimajorAxis":
        return F.Quantity(F.num(elements[0]), F.stringx("AstronomicalUnit"));
      case "Eccentricity":
        return F.num(elements[1]);
      case "Periapsis":
        return F.Quantity(F.num(elements[0] * (1.0 - elements[1])), F.stringx("AstronomicalUnit"));
      case "Apoapsis":
        return F.Quantity(F.num(elements[0] * (1.0 + elements[1])), F.stringx("AstronomicalUnit"));
      case "OrbitPeriod":
        return F.Quantity(F.num(elements[2]), F.stringx(periodUnit));
      default:
        return F.NIL;
    }
  }

  /** The name of the planet {@code expr} names, or {@code null} when it names something else. */
  private static String planetNamed(IExpr expr) {
    String name = AstroBodies.nameOf(Entities.nameOf(expr, PLANET));
    if (name != null) {
      for (String planet : PLANETS) {
        if (planet.equals(name)) {
          return planet;
        }
      }
    }
    return null;
  }

  /** A length in meters as a <code>Quantity</code> in astronomical units. */
  private static IExpr astronomicalUnits(double meters) {
    return F.Quantity(F.num(meters / Constants.IAU_2012_ASTRONOMICAL_UNIT),
        F.stringx("AstronomicalUnit"));
  }

  /**
   * The date a property specification asked for, defaulting to now; {@code null} when it is no date
   * at all, in which case the message is already reported.
   */
  private static AbsoluteDate dateOf(IExpr dateExpr, ISymbol symbol, IAST ast, EvalEngine engine) {
    if (!dateExpr.isPresent()) {
      return AstroConvert.nowUTC();
    }
    AbsoluteDate date = AstroConvert.toAbsoluteDate(dateExpr);
    if (date == null) {
      AstroConvert.reportUnreadableArgument(symbol, dateExpr, ast, engine);
    }
    return date;
  }

  /**
   * Where {@code bodyName} is at {@code date}, seen from the Sun, in metres along the axes of the
   * mean ecliptic and equinox of that same date.
   *
   * <p>
   * The ephemerides are read in the Earth centred GCRF and the Sun is subtracted there, since the
   * difference of two positions in one frame is the same vector whichever of them is the origin.
   * The ecliptic frame is then taken <em>at the date</em>: pinned at J2000 instead, the vector
   * stays turned by the precession since then - a quarter of a degree by 2026, which puts Mars
   * 0.014 astronomical units out. The price is that a body plotted over centuries carries the slow
   * turning of the frame with it, which is a property of the coordinates that were asked for rather
   * than of the body.
   */
  static Vector3D heliocentricEclipticPosition(String bodyName, AbsoluteDate date) {
    Frame gcrf = FramesFactory.getGCRF();
    Vector3D heliocentric = AstroBodies.provider(bodyName).getPosition(date, gcrf)
        .subtract(AstroBodies.sun().getPosition(date, gcrf));
    StaticTransform toEcliptic =
        gcrf.getStaticTransformTo(FramesFactory.getEcliptic(IERSConventions.IERS_2010), date);
    return toEcliptic.transformVector(heliocentric);
  }

  private static boolean isObservedProperty(IExpr property) {
    return isOneOf(property, OBSERVED_PROPERTIES);
  }

  /** Whether {@code property} is a string spelling one of the {@code names}. */
  private static boolean isOneOf(IExpr property, String[] names) {
    if (property.isString()) {
      String name = property.toString();
      for (String candidate : names) {
        if (candidate.equals(name)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * A property of {@link #PHYSICAL_PROPERTIES} for {@code bodyName}.
   *
   * <p>
   * With {@code withUnits} - for <code>PlanetData</code> - the value is a <code>Quantity</code>:
   * lengths in miles, the mass in kilograms, the density in grams per cubic centimeter, the
   * gravity in meters per second squared, the escape velocity in miles per second, the rotation
   * period in hours and the obliquity in degrees. Without - for <code>AstronomicalData</code>,
   * whose positions are plain meters as well - it is the plain SI number, with the obliquity in
   * degrees.
   *
   * @param dateExpr the date of the obliquity, or {@link F#NIL} for now; the other properties do
   *        not depend on the date
   * @return <code>Missing("NotAvailable")</code> for a mass which is not known, and
   *         <code>Missing("NotApplicable")</code> for the obliquity of the Sun; {@link F#NIL} with
   *         a message when the date cannot be read or the ephemerides are missing
   */
  @AllowNIL
  private static IExpr physicalProperty(String bodyName, String property, IExpr dateExpr,
      boolean withUnits, ISymbol symbol, IAST ast, EvalEngine engine) {
    BodyPhysics body = BodyPhysics.of(bodyName);
    if (body == null) {
      return notApplicable();
    }
    switch (property) {
      case "EquatorialRadius":
        return length(body.equatorialRadius(), withUnits);
      case "PolarRadius":
        return length(body.polarRadius(), withUnits);
      case "Radius":
        return length(body.meanRadius(), withUnits);
      case "Oblateness":
        return F.num(body.flattening());
      case "RotationPeriod":
        return withUnits
            ? F.Quantity(F.num(body.rotationPeriod() / 3600.0), F.stringx("Hours"))
            : F.num(body.rotationPeriod());
      case "Obliquity":
        return obliquity(bodyName, body, dateExpr, withUnits, symbol, ast, engine);
      default:
        break;
    }
    if (!body.hasMass()) {
      return F.Missing(F.stringx("NotAvailable"));
    }
    switch (property) {
      case "Mass":
        return withUnits ? F.Quantity(F.num(body.mass()), F.stringx("Kilograms"))
            : F.num(body.mass());
      case "Density":
        return withUnits
            ? F.Quantity(F.num(body.density() / 1000.0),
                F.Divide(F.stringx("Grams"), F.Power(F.stringx("Centimeters"), F.C3)))
            : F.num(body.density());
      case "Gravity":
        return withUnits
            ? F.Quantity(F.num(body.equatorialGravity()),
                F.Divide(F.stringx("Meters"), F.Power(F.stringx("Seconds"), F.C2)))
            : F.num(body.equatorialGravity());
      case "EscapeVelocity":
        return withUnits
            ? F.Quantity(F.num(body.escapeVelocity() / METERS_PER_MILE),
                F.Divide(F.stringx("Miles"), F.stringx("Seconds")))
            : F.num(body.escapeVelocity());
      default:
        return notApplicable();
    }
  }

  /** The angle between the spin axis and the orbit normal of the body at the date asked for. */
  @AllowNIL
  private static IExpr obliquity(String bodyName, BodyPhysics body, IExpr dateExpr,
      boolean withUnits, ISymbol symbol, IAST ast, EvalEngine engine) {
    if (CelestialBodyFactory.SUN.equals(bodyName)) {
      return notApplicable();
    }
    if (!AstroDataContext.checkAvailable(symbol, engine)) {
      return F.NIL;
    }
    AbsoluteDate date = dateOf(dateExpr, symbol, ast, engine);
    if (date == null) {
      return F.NIL;
    }
    try {
      double angle = body.obliquity(date, AstroBodies.provider(bodyName),
          AstroBodies.provider(AstroBodies.primaryOf(bodyName)));
      return withUnits ? AstroConvert.degrees(angle) : F.num(Math.toDegrees(angle));
    } catch (OrekitException oex) {
      return Errors.printMessage(symbol, "orekitdata", F.List(F.stringx(oex.getMessage())),
          engine);
    }
  }

  /** A length in meters, as a <code>Quantity</code> in miles or as the plain number of meters. */
  private static IExpr length(double meters, boolean withUnits) {
    return withUnits ? F.Quantity(F.num(meters / METERS_PER_MILE), F.stringx("Miles"))
        : F.num(meters);
  }

  /**
   * A property of {@link #OBSERVED_PROPERTIES} for {@code bodyName} at {@code date}.
   *
   * <p>
   * The geometry comes from the ephemerides (JPL, or Meeus outside their range); only the
   * magnitude and diameter formulas are Meeus's, from Night Vision. Positions are geometric, so a
   * planet's distance differs from the light-time corrected one Night Vision shows by a fraction of
   * the distance it travels in a few minutes, far below the precision of these formulas.
   *
   * @return the value, or <code>Missing("NotApplicable")</code> for a property which does not
   *         apply to the body, such as the phase angle of the Sun or the magnitude of the Moon
   */
  static IExpr observedProperty(String bodyName, String property, AbsoluteDate date) {
    MeeusBody body = MeeusBody.of(bodyName);
    if (body == null) {
      // the Earth, seen from the Earth
      if (!"DistanceFromSun".equals(property)) {
        return notApplicable();
      }
    }
    Frame gcrf = FramesFactory.getGCRF();
    double au = Constants.IAU_2012_ASTRONOMICAL_UNIT;
    Vector3D sun = AstroBodies.sun().getPosition(date, gcrf);
    Vector3D position =
        body == null ? Vector3D.ZERO : AstroBodies.provider(bodyName).getPosition(date, gcrf);
    double earthDistance = position.getNorm() / au;
    double sunDistance = position.subtract(sun).getNorm() / au;
    double earthSunDistance = sun.getNorm() / au;
    boolean isSun = body == MeeusBody.SUN;
    switch (property) {
      case "DistanceFromEarth":
        return F.Quantity(F.num(earthDistance), F.stringx("AstronomicalUnit"));
      case "DistanceFromSun":
        return isSun ? notApplicable()
            : F.Quantity(F.num(sunDistance), F.stringx("AstronomicalUnit"));
      case "AngularDiameter":
        return F.Quantity(F.num(PlanetPhotometry.angularDiameter(body, earthDistance)),
            F.stringx("Arcseconds"));
      default:
        break;
    }
    if (isSun) {
      if ("ApparentMagnitude".equals(property)) {
        return F.num(SUN_MAGNITUDE + 5 * Math.log10(earthSunDistance));
      }
      return notApplicable();
    }
    // the angle Sun - body - Earth
    double phaseAngle = Vector3D.angle(sun.subtract(position), position.negate());
    switch (property) {
      case "PhaseAngle":
        return AstroConvert.degrees(phaseAngle);
      case "IlluminationFraction":
        return F.num((1.0 + Math.cos(phaseAngle)) / 2.0);
      case "ApparentMagnitude":
        if (!body.isPlanet()) {
          // Night Vision has no magnitude formula for the Moon
          return notApplicable();
        }
        double lambda = 0.0;
        double beta = 0.0;
        if (body == MeeusBody.SATURN) {
          // the tilt of the rings needs the geocentric ecliptic coordinates of date
          Vector3D ecliptic = gcrf
              .getStaticTransformTo(FramesFactory.getEcliptic(IERSConventions.IERS_2010), date)
              .transformVector(position);
          lambda = ecliptic.getAlpha();
          beta = ecliptic.getDelta();
        }
        return F.num(PlanetPhotometry.magnitude(body, earthDistance, sunDistance,
            earthSunDistance, MeeusBodyProvider.julianEphemerisDay(date), lambda, beta));
      default:
        return notApplicable();
    }
  }

  private static IExpr notApplicable() {
    return F.Missing(F.stringx("NotApplicable"));
  }

  public static void initialize() {
    Initializer.init();
  }

  private SolarSystemDataFunctions() {}
}
