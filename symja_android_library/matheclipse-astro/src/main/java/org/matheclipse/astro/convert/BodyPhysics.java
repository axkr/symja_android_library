package org.matheclipse.astro.convert;

import java.util.Locale;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.orekit.bodies.CelestialBodyFactory;
import org.orekit.bodies.IAUPole;
import org.orekit.bodies.JPLEphemeridesLoader.EphemerisType;
import org.orekit.bodies.PredefinedIAUPoles;
import org.orekit.data.DataContext;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.ExtendedPositionProvider;

/**
 * The physical constants of the Sun, the Moon and the major planets: size and shape, mass, and the
 * rotation of the body.
 *
 * <p>
 * Every value comes from Orekit, so that they follow its sources:
 * <ul>
 * <li>radii are the IAU 2015 nominal equatorial and polar radii of the WGCCRE report (the Moon and
 * Pluto are treated as spheres);</li>
 * <li>gravitational parameters are the JPL solar system dynamics values. From Mars outwards JPL
 * gives the parameter of the planet together with its satellites, which puts the masses of the
 * giant planets a few parts in ten thousand high; for Pluto, where Charon alone is an eighth of the
 * system, no mass is given at all;</li>
 * <li>rotation and orientation are the WGCCRE 2015 models of {@link PredefinedIAUPoles}.</li>
 * </ul>
 *
 * <p>
 * All values are SI: meters, kilograms, seconds and radians.
 */
public final class BodyPhysics {

  /** The Newtonian constant of gravitation, CODATA 2018, in m^3/(kg s^2). */
  public static final double GRAVITATIONAL_CONSTANT = 6.67430e-11;

  /** The span over which the mean rotation rate is measured, in seconds: one Julian century. */
  private static final double RATE_SPAN = 36525.0 * Constants.JULIAN_DAY;

  /**
   * The step of the central difference that gives an orbital velocity from positions, in seconds.
   */
  private static final double VELOCITY_STEP = 3600.0;

  /** The obliquity of the ecliptic at J2000 (IAU 2006, 84381.406 arc seconds), in radians. */
  private static final double J2000_OBLIQUITY = FastMath.toRadians(84381.406 / 3600.0);

  /** The north pole of the J2000 ecliptic in the GCRF. */
  private static final Vector3D ECLIPTIC_POLE =
      new Vector3D(0.0, -FastMath.sin(J2000_OBLIQUITY), FastMath.cos(J2000_OBLIQUITY));

  /** The radius of Pluto in the WGCCRE 2015 report, in meters. */
  private static final double PLUTO_RADIUS = 1188.3e3;

  private final String orekitName;

  private final double equatorialRadius;

  private final double polarRadius;

  /** The gravitational parameter in m^3/s^2, or {@link Double#NaN} when it is not known. */
  private final double gm;

  private BodyPhysics(String orekitName, double equatorialRadius, double polarRadius, double gm) {
    this.orekitName = orekitName;
    this.equatorialRadius = equatorialRadius;
    this.polarRadius = polarRadius;
    this.gm = gm;
  }

  /**
   * The constants of the body with the given Orekit name, or <code>null</code> for a body which has
   * none here, such as a barycenter.
   */
  public static BodyPhysics of(String orekitName) {
    if (orekitName == null) {
      return null;
    }
    switch (orekitName) {
      case CelestialBodyFactory.SUN:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_SOLAR_RADIUS,
            Constants.IAU_2015_NOMINAL_SOLAR_RADIUS, Constants.JPL_SSD_SUN_GM);
      case CelestialBodyFactory.MOON:
        return new BodyPhysics(orekitName, Constants.MOON_EQUATORIAL_RADIUS,
            Constants.MOON_EQUATORIAL_RADIUS, Constants.JPL_SSD_MOON_GM);
      case CelestialBodyFactory.MERCURY:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_MERCURY_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_MERCURY_POLAR_RADIUS, Constants.JPL_SSD_MERCURY_GM);
      case CelestialBodyFactory.VENUS:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_VENUS_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_VENUS_POLAR_RADIUS, Constants.JPL_SSD_VENUS_GM);
      case CelestialBodyFactory.EARTH:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_EARTH_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_EARTH_POLAR_RADIUS, Constants.JPL_SSD_EARTH_GM);
      case CelestialBodyFactory.MARS:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_MARS_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_MARS_POLAR_RADIUS, Constants.JPL_SSD_MARS_SYSTEM_GM);
      case CelestialBodyFactory.JUPITER:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_JUPITER_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_JUPITER_POLAR_RADIUS, Constants.JPL_SSD_JUPITER_SYSTEM_GM);
      case CelestialBodyFactory.SATURN:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_SATURN_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_SATURN_POLAR_RADIUS, Constants.JPL_SSD_SATURN_SYSTEM_GM);
      case CelestialBodyFactory.URANUS:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_URANUS_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_URANUS_POLAR_RADIUS, Constants.JPL_SSD_URANUS_SYSTEM_GM);
      case CelestialBodyFactory.NEPTUNE:
        return new BodyPhysics(orekitName, Constants.IAU_2015_NOMINAL_NEPTUNE_EQUATORIAL_RADIUS,
            Constants.IAU_2015_NOMINAL_NEPTUNE_POLAR_RADIUS, Constants.JPL_SSD_NEPTUNE_SYSTEM_GM);
      case CelestialBodyFactory.PLUTO:
        return new BodyPhysics(orekitName, PLUTO_RADIUS, PLUTO_RADIUS, Double.NaN);
      default:
        return null;
    }
  }

  public double equatorialRadius() {
    return equatorialRadius;
  }

  public double polarRadius() {
    return polarRadius;
  }

  /** The radius of the sphere with the volume of the body's ellipsoid. */
  public double meanRadius() {
    return FastMath.cbrt(equatorialRadius * equatorialRadius * polarRadius);
  }

  /** The flattening <code>(a - c) / a</code> of the body's ellipsoid. */
  public double flattening() {
    return (equatorialRadius - polarRadius) / equatorialRadius;
  }

  /** Whether the mass, and everything derived from it, is known. */
  public boolean hasMass() {
    return !Double.isNaN(gm);
  }

  /** The gravitational parameter in m^3/s^2. */
  public double gm() {
    return gm;
  }

  /** The mass in kilograms. */
  public double mass() {
    return gm / GRAVITATIONAL_CONSTANT;
  }

  /** The mean density in kg/m^3: the mass over the volume of the ellipsoid. */
  public double density() {
    return mass()
        / (4.0 / 3.0 * FastMath.PI * equatorialRadius * equatorialRadius * polarRadius);
  }

  /** The gravitational acceleration at the equator in m/s^2, without the centrifugal part. */
  public double equatorialGravity() {
    return gm / (equatorialRadius * equatorialRadius);
  }

  /** The escape velocity from the equator in m/s. */
  public double escapeVelocity() {
    return FastMath.sqrt(2.0 * gm / equatorialRadius);
  }

  /** The WGCCRE 2015 rotation model of the body. */
  private IAUPole pole() {
    EphemerisType type = EphemerisType.valueOf(orekitName.toUpperCase(Locale.US));
    return PredefinedIAUPoles.getIAUPole(type, DataContext.getDefault().getTimeScales());
  }

  /**
   * The rate in radians per second at which the prime meridian of the rotation model turns about
   * the model's pole. The model's pole is the north pole of the invariable plane for a planet and the
   * positive (right hand) pole for a dwarf planet, so the sign of this rate alone does not tell
   * whether the body turns retrograde.
   *
   * <p>
   * The rate is the mean over a century centred on J2000, so the periodic terms of the Moon's
   * libration in the model average out. The model's prime meridian angle is a linear function of
   * time plus small periodic terms and is not reduced to one turn, so the difference of two values
   * is the whole angle turned.
   */
  private double modelRotationRate(IAUPole pole) {
    AbsoluteDate start = AbsoluteDate.J2000_EPOCH.shiftedBy(-0.5 * RATE_SPAN);
    AbsoluteDate end = AbsoluteDate.J2000_EPOCH.shiftedBy(0.5 * RATE_SPAN);
    return (pole.getPrimeMeridianAngle(end) - pole.getPrimeMeridianAngle(start)) / RATE_SPAN;
  }

  /**
   * The sidereal rotation period in seconds: the time the prime meridian takes to turn once against
   * the stars, negative for a body which turns retrograde (Venus, Uranus, Pluto), i.e. whose spin
   * axis points to the south side of the ecliptic.
   *
   * <p>
   * All orbits of the bodies here lie within 18 degrees of the ecliptic, and no spin axis lies that
   * close to it, so the side of the ecliptic decides the sense of rotation against the orbit.
   */
  public double rotationPeriod() {
    IAUPole pole = pole();
    double period = 2.0 * FastMath.PI / FastMath.abs(modelRotationRate(pole));
    return Vector3D.dotProduct(spinAxis(pole, AbsoluteDate.J2000_EPOCH), ECLIPTIC_POLE) < 0.0
        ? -period
        : period;
  }

  /**
   * The direction of the body's spin axis at {@code date} in the GCRF, following the right hand
   * rule: where the model's prime meridian turns backwards this is the opposite of the model's pole.
   */
  public Vector3D spinAxis(AbsoluteDate date) {
    return spinAxis(pole(), date);
  }

  private Vector3D spinAxis(IAUPole pole, AbsoluteDate date) {
    Vector3D north = pole.getPole(date);
    return modelRotationRate(pole) < 0.0 ? north.negate() : north;
  }

  /**
   * The obliquity at {@code date}: the angle in radians between the body's spin axis and the normal
   * of its orbit, between 0 and pi. The orbit is the heliocentric one for a planet and the
   * geocentric one for the Moon; the Sun has none, and gives {@link Double#NaN}.
   *
   * @param position where the body is, from the ephemerides
   * @param primary where the body it orbits is, from the same ephemerides
   */
  public double obliquity(AbsoluteDate date, ExtendedPositionProvider position,
      ExtendedPositionProvider primary) {
    if (CelestialBodyFactory.SUN.equals(orekitName)) {
      return Double.NaN;
    }
    Frame gcrf = FramesFactory.getGCRF();
    Vector3D r = relative(position, primary, date, gcrf);
    Vector3D before = relative(position, primary, date.shiftedBy(-VELOCITY_STEP), gcrf);
    Vector3D after = relative(position, primary, date.shiftedBy(VELOCITY_STEP), gcrf);
    Vector3D v = after.subtract(before);
    Vector3D orbitNormal = Vector3D.crossProduct(r, v);
    return Vector3D.angle(spinAxis(date), orbitNormal);
  }

  private static Vector3D relative(ExtendedPositionProvider position,
      ExtendedPositionProvider primary, AbsoluteDate date, Frame frame) {
    return position.getPosition(date, frame).subtract(primary.getPosition(date, frame));
  }
}
