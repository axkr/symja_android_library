package org.matheclipse.astro.convert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Test;
import org.matheclipse.astro.data.AstroDataContext;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;

/**
 * The mean Earth frame of the Moon from the DE libration angles against the WGCCRE rotation model,
 * which is a fit to the same frame.
 */
public class MoonOrientationTest {

  private static final double ARC_SECOND = FastMath.PI / 648000.0;

  private static AbsoluteDate utc(String date) {
    AstroDataContext.initialize();
    return new AbsoluteDate(date, TimeScalesFactory.getUTC());
  }

  /** The two frames differ by the fit error of the rotation model, some arc seconds. */
  @Test
  public void testLibrationFrameAgreesWithRotationModel() {
    for (String date : new String[] {"1992-04-12T00:00:00", "2000-01-01T12:00:00",
        "2013-07-20T06:00:00", "2026-12-09T00:00:00", "2041-03-01T18:00:00"}) {
      AbsoluteDate d = utc(date);
      Rotation de = MoonOrientation.gcrfToMeanEarth(d);
      Rotation iau = MoonOrientation.iauGcrfToMeanEarth(d);
      double difference = Rotation.distance(de, iau) / ARC_SECOND;
      assertTrue(difference < 20.0, date + ": " + difference + " arc seconds");
    }
  }

  /** The optical libration seen from the geocentre, pinned to a hundredth of a degree. */
  @Test
  public void testLibrationValue() {
    double[] libration = MoonOrientation.libration(utc("2026-12-09T00:00:00"));
    assertEquals(2.2745, FastMath.toDegrees(libration[0]), 0.01);
    assertEquals(6.0654, FastMath.toDegrees(libration[1]), 0.01);
  }
}
