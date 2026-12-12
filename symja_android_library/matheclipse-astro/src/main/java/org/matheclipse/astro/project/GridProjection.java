package org.matheclipse.astro.project;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hipparchus.util.FastMath;

/**
 * The map projections of <code>GeoGridPosition</code>: the coordinates <code>{x, y}</code> of a
 * position in a projection centred at latitude and longitude 0, and back.
 *
 * <p>
 * <code>"Equirectangular"</code> and <code>"Mercator"</code> are the projections of the sphere of
 * radius <code>180/pi</code>, so that the equirectangular coordinates are the longitude and the
 * latitude in degrees. The other projections of {@link MapProjection} are those of the unit
 * sphere. <code>"UTMZone<i>n</i>"</code> is the transverse Mercator projection of zone
 * <code>n</code> (central meridian <code>6n - 183</code> degrees, scale 0.9996, false easting
 * 500000 meters) on the WGS84 ellipsoid, in meters.
 */
public abstract class GridProjection {

  /**
   * The coordinates of a position.
   *
   * @param latitude in degrees
   * @param longitude in degrees
   * @return <code>{x, y}</code>, or <code>null</code> if the position has none
   */
  public abstract double[] forward(double latitude, double longitude);

  /**
   * The position of coordinates.
   *
   * @return <code>{latitude, longitude}</code> in degrees, the longitude in
   *         <code>-180 &lt; lon &lt;= 180</code>, or <code>null</code> off the map
   */
  public abstract double[] inverse(double x, double y);

  private static final Pattern UTM_ZONE = Pattern.compile("utmzone(\\d{1,2})");

  /**
   * The projection of a name, case insensitive.
   *
   * @return <code>null</code> if there is none of that name
   */
  public static GridProjection of(String name) {
    String key = name.toLowerCase(Locale.US).replace(" ", "");
    Matcher utm = UTM_ZONE.matcher(key);
    if (utm.matches()) {
      int zone = Integer.parseInt(utm.group(1));
      return zone >= 1 && zone <= 60 ? new TransverseMercator(6.0 * zone - 183.0) : null;
    }
    switch (key) {
      case "equirectangular":
        return new Equirectangular();
      case "mercator":
        return new Mercator();
      default:
        MapProjection projection = MapProjection.of(name, 0.0, 0.0);
        return projection == null ? null : new UnitSphere(projection);
    }
  }

  /** <code>degrees</code> in <code>-180 &lt; x &lt;= 180</code>. */
  static double wrap(double degrees) {
    double x = Math.IEEEremainder(degrees, 360.0);
    return x <= -180.0 ? x + 360.0 : x;
  }

  /** Longitude and latitude in degrees as x and y. */
  private static final class Equirectangular extends GridProjection {

    @Override
    public double[] forward(double latitude, double longitude) {
      return new double[] {wrap(longitude), latitude};
    }

    @Override
    public double[] inverse(double x, double y) {
      return Math.abs(y) > 90.0 ? null : new double[] {y, wrap(x)};
    }
  }

  /** The Mercator projection of the sphere of radius <code>180/pi</code>; poles excluded. */
  private static final class Mercator extends GridProjection {

    @Override
    public double[] forward(double latitude, double longitude) {
      if (Math.abs(latitude) >= 90.0) {
        return null;
      }
      double phi = FastMath.toRadians(latitude);
      return new double[] {wrap(longitude),
          FastMath.toDegrees(FastMath.log(FastMath.tan(FastMath.PI / 4.0 + phi / 2.0)))};
    }

    @Override
    public double[] inverse(double x, double y) {
      double phi = 2.0 * FastMath.atan(FastMath.exp(FastMath.toRadians(y))) - FastMath.PI / 2.0;
      return new double[] {FastMath.toDegrees(phi), wrap(x)};
    }
  }

  /** A projection of {@link MapProjection} of the unit sphere centred at 0, 0. */
  private static final class UnitSphere extends GridProjection {
    private final MapProjection projection;

    UnitSphere(MapProjection projection) {
      this.projection = projection;
    }

    @Override
    public double[] forward(double latitude, double longitude) {
      return projection.project(FastMath.toRadians(longitude), FastMath.toRadians(latitude));
    }

    @Override
    public double[] inverse(double x, double y) {
      double[] direction = projection.inverse(x, y);
      return direction == null ? null
          : new double[] {FastMath.toDegrees(direction[1]),
              wrap(FastMath.toDegrees(direction[0]))};
    }
  }

  /**
   * The transverse Mercator projection of the WGS84 ellipsoid by Krüger's series to the sixth
   * order in the third flattening, as given by Karney (2011).
   */
  private static final class TransverseMercator extends GridProjection {
    private static final double A = 6378137.0;
    private static final double F = 1.0 / 298.257223563;
    private static final double K0 = 0.9996;
    private static final double FALSE_EASTING = 500000.0;
    private static final double N = F / (2.0 - F);
    private static final double E = FastMath.sqrt(F * (2.0 - F));
    private static final double E2 = F * (2.0 - F);

    /** The rectifying radius. */
    private static final double RECTIFYING;

    /** The coefficients of the forward and the inverse series. */
    private static final double[] ALPHA;
    private static final double[] BETA;

    static {
      double n = N;
      double n2 = n * n;
      double n3 = n2 * n;
      double n4 = n3 * n;
      double n5 = n4 * n;
      double n6 = n5 * n;
      RECTIFYING = A / (1.0 + n) * (1.0 + n2 / 4.0 + n4 / 64.0 + n6 / 256.0);
      ALPHA = new double[] {
          n / 2.0 - 2.0 * n2 / 3.0 + 5.0 * n3 / 16.0 + 41.0 * n4 / 180.0 - 127.0 * n5 / 288.0
              + 7891.0 * n6 / 37800.0,
          13.0 * n2 / 48.0 - 3.0 * n3 / 5.0 + 557.0 * n4 / 1440.0 + 281.0 * n5 / 630.0
              - 1983433.0 * n6 / 1935360.0,
          61.0 * n3 / 240.0 - 103.0 * n4 / 140.0 + 15061.0 * n5 / 26880.0
              + 167603.0 * n6 / 181440.0,
          49561.0 * n4 / 161280.0 - 179.0 * n5 / 168.0 + 6601661.0 * n6 / 7257600.0,
          34729.0 * n5 / 80640.0 - 3418889.0 * n6 / 1995840.0, //
          212378941.0 * n6 / 319334400.0};
      BETA = new double[] {
          n / 2.0 - 2.0 * n2 / 3.0 + 37.0 * n3 / 96.0 - n4 / 360.0 - 81.0 * n5 / 512.0
              + 96199.0 * n6 / 604800.0,
          n2 / 48.0 + n3 / 15.0 - 437.0 * n4 / 1440.0 + 46.0 * n5 / 105.0
              - 1118711.0 * n6 / 3870720.0,
          17.0 * n3 / 480.0 - 37.0 * n4 / 840.0 - 209.0 * n5 / 4480.0 + 5569.0 * n6 / 90720.0,
          4397.0 * n4 / 161280.0 - 11.0 * n5 / 504.0 - 830251.0 * n6 / 7257600.0,
          4583.0 * n5 / 161280.0 - 108847.0 * n6 / 3991680.0, //
          20648693.0 * n6 / 638668800.0};
    }

    /** The central meridian in degrees. */
    private final double centralMeridian;

    TransverseMercator(double centralMeridian) {
      this.centralMeridian = centralMeridian;
    }

    @Override
    public double[] forward(double latitude, double longitude) {
      double lambda = FastMath.toRadians(wrap(longitude - centralMeridian));
      if (Math.abs(lambda) >= FastMath.PI / 2.0 || Math.abs(latitude) > 90.0) {
        return null;
      }
      double sin = FastMath.sin(FastMath.toRadians(latitude));
      // the tangent of the conformal latitude
      double t = FastMath.sinh(FastMath.atanh(sin) - E * FastMath.atanh(E * sin));
      double xiPrime = FastMath.atan2(t, FastMath.cos(lambda));
      double etaPrime = FastMath.atanh(FastMath.sin(lambda) / FastMath.sqrt(1.0 + t * t));
      double xi = xiPrime;
      double eta = etaPrime;
      for (int j = 1; j <= 6; j++) {
        xi += ALPHA[j - 1] * FastMath.sin(2 * j * xiPrime) * FastMath.cosh(2 * j * etaPrime);
        eta += ALPHA[j - 1] * FastMath.cos(2 * j * xiPrime) * FastMath.sinh(2 * j * etaPrime);
      }
      return new double[] {FALSE_EASTING + K0 * RECTIFYING * eta, K0 * RECTIFYING * xi};
    }

    @Override
    public double[] inverse(double x, double y) {
      double xi = y / (K0 * RECTIFYING);
      double eta = (x - FALSE_EASTING) / (K0 * RECTIFYING);
      if (!Double.isFinite(xi) || !Double.isFinite(eta) || Math.abs(xi) > FastMath.PI / 2.0) {
        return null;
      }
      double xiPrime = xi;
      double etaPrime = eta;
      for (int j = 1; j <= 6; j++) {
        xiPrime -= BETA[j - 1] * FastMath.sin(2 * j * xi) * FastMath.cosh(2 * j * eta);
        etaPrime -= BETA[j - 1] * FastMath.cos(2 * j * xi) * FastMath.sinh(2 * j * eta);
      }
      double sinhEta = FastMath.sinh(etaPrime);
      double cosXi = FastMath.cos(xiPrime);
      double tauPrime = FastMath.sin(xiPrime) / FastMath.hypot(sinhEta, cosXi);
      double lambda = FastMath.atan2(sinhEta, cosXi);
      // the tangent of the geodetic latitude from that of the conformal latitude, by Newton
      double tau = tauPrime;
      for (int i = 0; i < 10; i++) {
        double sqrtTau = FastMath.sqrt(1.0 + tau * tau);
        double sigma = FastMath.sinh(E * FastMath.atanh(E * tau / sqrtTau));
        double tauI = tau * FastMath.sqrt(1.0 + sigma * sigma) - sigma * sqrtTau;
        double step = (tauPrime - tauI) / FastMath.sqrt(1.0 + tauI * tauI)
            * (1.0 + (1.0 - E2) * tau * tau) / ((1.0 - E2) * sqrtTau);
        tau += step;
        if (Math.abs(step) < 1.0e-15 * Math.max(1.0, Math.abs(tau))) {
          break;
        }
      }
      return new double[] {FastMath.toDegrees(FastMath.atan(tau)),
          wrap(centralMeridian + FastMath.toDegrees(lambda))};
    }
  }
}
