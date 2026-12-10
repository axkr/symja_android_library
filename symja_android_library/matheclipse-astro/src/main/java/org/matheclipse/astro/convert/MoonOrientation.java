package org.matheclipse.astro.convert;

import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.RotationOrder;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.orekit.bodies.IAUPole;
import org.orekit.bodies.JPLEphemeridesLoader;
import org.orekit.bodies.JPLEphemeridesLoader.EphemerisType;
import org.orekit.bodies.JPLLibration;
import org.orekit.bodies.PredefinedIAUPoles;
import org.orekit.data.DataContext;
import org.orekit.errors.LocalizedException;
import org.orekit.frames.FramesFactory;
import org.orekit.time.AbsoluteDate;

/**
 * The orientation of the Moon's body, and the libration it makes visible from the Earth.
 *
 * <p>
 * Selenographic coordinates are referred to the mean Earth frame: the prime meridian points at the
 * mean direction of the Earth, the z axis along the mean spin axis. Within the range of the bundled
 * DE440 ephemerides the orientation comes from the lunar libration angles stored there (the three
 * Euler angles of the principal axes frame), turned into the mean Earth frame by the fixed
 * principal axes to mean Earth rotation. Outside that range the WGCCRE 2015 rotation model of the
 * Moon is used, which follows the DE orientation to a few hundredths of a degree.
 */
public final class MoonOrientation {

  /** One arc second in radians. */
  private static final double ARC_SECOND = FastMath.PI / (180.0 * 3600.0);

  /**
   * The fixed rotation from the principal axes frame to the mean Earth frame: frame rotations of
   * -67.92, -78.56 and -0.30 arc seconds about z, y and x (Williams et al. 2008, DE421; later
   * ephemerides differ from these by less than an arc second).
   */
  private static final Rotation PRINCIPAL_AXES_TO_MEAN_EARTH =
      new Rotation(RotationOrder.ZYX, RotationConvention.FRAME_TRANSFORM, -67.92 * ARC_SECOND,
          -78.56 * ARC_SECOND, -0.30 * ARC_SECOND);

  /** Lazily loaded libration angles of the default data context. */
  private static final class Holder {
    static final JPLLibration LIBRATION =
        new JPLEphemeridesLoader(JPLEphemeridesLoader.DEFAULT_DE_SUPPORTED_NAMES,
            EphemerisType.LIBRATION).loadLibration();
  }

  private MoonOrientation() {}

  /**
   * The rotation from the GCRF axes to the Moon's mean Earth axes at {@code date}: applied to a
   * vector given in GCRF it yields the same vector in selenographic axes.
   */
  public static Rotation gcrfToMeanEarth(AbsoluteDate date) {
    try {
      Vector3D angles = Holder.LIBRATION.getLibration(date);
      Rotation principalAxes = new Rotation(RotationOrder.ZXZ, RotationConvention.FRAME_TRANSFORM,
          angles.getX(), angles.getY(), angles.getZ());
      // first into the principal axes, then the fixed offset about those body axes
      return principalAxes.compose(PRINCIPAL_AXES_TO_MEAN_EARTH,
          RotationConvention.FRAME_TRANSFORM);
    } catch (RuntimeException rex) {
      // missing data, a date outside the file, or the cache failure Orekit reports on the next try
      if (!(rex instanceof LocalizedException)) {
        throw rex;
      }
      return iauGcrfToMeanEarth(date);
    } catch (LinkageError err) {
      // the loader could not be set up at all
      return iauGcrfToMeanEarth(date);
    }
  }

  /** The same rotation from the WGCCRE 2015 model, which needs no data files. */
  static Rotation iauGcrfToMeanEarth(AbsoluteDate date) {
    IAUPole pole = PredefinedIAUPoles.getIAUPole(EphemerisType.MOON,
        DataContext.getDefault().getTimeScales());
    Vector3D z = pole.getPole(date);
    Vector3D node = Vector3D.crossProduct(Vector3D.PLUS_K, z).normalize();
    Vector3D q = Vector3D.crossProduct(z, node);
    double w = pole.getPrimeMeridianAngle(date);
    Vector3D x = new Vector3D(FastMath.cos(w), node, FastMath.sin(w), q);
    // the rotation which takes the selenographic axes x, z onto the GCRF axes i, k
    return new Rotation(x, z, Vector3D.PLUS_I, Vector3D.PLUS_K);
  }

  /**
   * The libration in longitude and latitude at {@code date}, in radians: the selenographic
   * longitude and latitude of the centre of the Earth, which is where the centre of the Moon's
   * visible disk lies. It combines the optical libration, from the Moon's orbit, with the much
   * smaller physical libration of its body.
   */
  public static double[] libration(AbsoluteDate date) {
    Vector3D earth = AstroBodies.moon().getPosition(date, FramesFactory.getGCRF()).negate();
    Vector3D selenographic = gcrfToMeanEarth(date).applyTo(earth);
    return new double[] {selenographic.getAlpha(), selenographic.getDelta()};
  }
}
