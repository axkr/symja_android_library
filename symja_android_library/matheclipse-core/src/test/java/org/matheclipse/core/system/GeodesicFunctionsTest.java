package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Positions on the Earth and the geodesics of the GRS80 ellipsoid between them. */
public class GeodesicFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testLatitudeLongitude() {
    // the coordinates of a list stay exact
    check("{Latitude({48,11}), Longitude(GeoPosition({48.1,11.6}))}", //
        "{Quantity(48,\"AngularDegrees\"),Quantity(11.6,\"AngularDegrees\")}");
    check("LatitudeLongitude({-33.9,151.2})", //
        "{Quantity(-33.9,\"AngularDegrees\"),Quantity(151.2,\"AngularDegrees\")}");
    // the altitude is no part of it
    check("LatitudeLongitude(GeoPosition({-21.5,47.25,350}))", //
        "{Quantity(-21.5,\"AngularDegrees\"),Quantity(47.25,\"AngularDegrees\")}");
    // a list of positions gives a list
    check("{Latitude({{48,11},{52,13}}), Longitude(GeoPosition({{48,11},{52,13}}))}", //
        "{{Quantity(48,\"AngularDegrees\"),Quantity(52,\"AngularDegrees\")},"
            + "{Quantity(11,\"AngularDegrees\"),Quantity(13,\"AngularDegrees\")}}");
    check("Latitude(x)", //
        "Latitude(x)");
    check("Longitude({95,10})", //
        "Longitude({95,10})");
  }

  @Test
  public void testGeoAntipode() {
    // the longitude turned by 180 degrees into -180 < lon <= 180
    check("{GeoAntipode({48,11}), GeoAntipode({-12,-170}), GeoAntipode({1/2,90})}", //
        "{{-48,-169},{12,10},{-1/2,-90}}");
    check("GeoAntipode(GeoPosition({48.5,11.5}))", //
        "GeoPosition({-48.5,-168.5,0.0})");
    check("GeoAntipode(GeoPosition({48.5,11.5,300}))", //
        "GeoPosition({-48.5,-168.5,300.0})");
  }

  @Test
  public void testGeoBounds() {
    // a list of plain pairs is no location
    check("GeoBounds({{48,11},{52.5,13.4},{50.1,8.7}})", //
        "GeoBounds({{48,11},{52.5,13.4},{50.1,8.7}})");
    check("GeoBounds({GeoPosition({48,11}),GeoPosition({52.5,13.4}),GeoPosition({50.1,8.7})})", //
        "{{48.0,52.5},{8.7,13.4}}");
    check("GeoBounds(GeoPosition({48,11}))", //
        "{{48.0,48.0},{11.0,11.0}}");
    check("GeoBounds(GeoPath({{0,0},{10,-5}}))", //
        "{{0.0,10.0},{-5.0,0.0}}");
    // the geodesic along the 48th parallel bends to the north between its ends
    check("GeoBounds(GeoPath({{48,0},{48,60}}))", //
        "{{48.0,52.0652},{0.0,60.0}}");
    check("GeoBounds(GeoDisk({0,0},Quantity(100,\"Kilometers\")))", //
        "{{-0.904369,0.904369},{-0.898315,0.898315}}");
    // farther from the equator the disk is wider in degrees of longitude
    check("GeoBounds(GeoCircle({50,10},Quantity(300,\"Kilometers\")))", //
        "{{47.30223,52.69651},{5.81346,14.18654}}");
    check("GeoBounds({GeoPosition({30,40}),GeoDisk({0,0},Quantity(100,\"Kilometers\"))})", //
        "{{-0.904369,30.0},{-0.898315,40.0}}");
  }

  @Test
  public void testGeoDirectionDestination() {
    check("GeoDirection({48,11},{52.5,13.4})", //
        "Quantity(17.96289,\"AngularDegrees\")");
    // bearings in -180 < az <= 180; 180 for equal positions
    check("{GeoDirection({0,0},{10,0}), GeoDirection({10,0},{0,0}), GeoDirection({0,10},{0,0}), "
        + "GeoDirection({48,11},{48,11})}", //
        "{Quantity(0.0,\"AngularDegrees\"),Quantity(180.0,\"AngularDegrees\"),"
            + "Quantity(-90.0,\"AngularDegrees\"),Quantity(180.0,\"AngularDegrees\")}");
    check("GeoDestination({48,11},{50000,0})", //
        "GeoPosition({48.44966174476553,11.0,0.0})");
    // a degree of longitude on the equator is 111.32 km
    check("GeoDestination({0,0},{Quantity(111.32,\"Kilometers\"),Quantity(90,\"AngularDegrees\")})", //
        "GeoPosition({0.0,1.0000045742818509,0.0})");
    check("GeoDestination({48,11},{0,30})", //
        "GeoPosition({48.0,11.0,0.0})");
  }

  @Test
  public void testGeoDistanceLength() {
    // in miles
    check("{GeoLength(GeoPath({{48,11},{52.5,13.4}})), GeoLength(GeoPath({{48,11},{48,11.01}}))}", //
        "{Quantity(328.6639,\"Miles\"),Quantity(0.4637,\"Miles\")}");
    check("GeoLength(GeoPath({{0,0},{0,1},{1,1}}))", //
        "Quantity(137.8785,\"Miles\")");
    // GeoDistance is the geodesic GeoLength measures
    check("{GeoDistance({48,11},{52.5,13.4}), GeoDistance({40,-100},{34,-118})}", //
        "{Quantity(328.6639,\"Miles\"),Quantity(1075.603,\"Miles\")}");
    check("UnitConvert(GeoDistance({0,0},{0,1}),\"Meters\")", //
        "Quantity(111319.5,\"Meters\")");
    check("GeoDistance({{48,11},{52.5,13.4},{50.1,8.7}})", //
        "Quantity(591.2761,\"Miles\")");
    check("GeoDistance(GeoPosition({48.1,11.6}),GeoPosition({48.1,11.6})) < Quantity(1,\"Meters\")", //
        "True");
    // the rhumb line is a little longer than the geodesic
    check("GeoLength(GeoPath({{48,11},{52.5,13.4}},\"Rhumb\"))", //
        "Quantity(328.6781,\"Miles\")");
    // along the equator both are the same line
    check("{GeoLength(GeoPath({{0,0},{0,10}},\"Rhumb\")), GeoLength(GeoPath({{0,0},{0,10}}))}", //
        "{Quantity(691.7072,\"Miles\"),Quantity(691.7072,\"Miles\")}");
  }

  @Test
  public void testGeoNearest() {
    // plain pairs are no locations
    check("GeoNearest({{48,11},{52.5,13.4},{50.1,8.7}},{51,9})", //
        "GeoNearest({{48,11},{52.5,13.4},{50.1,8.7}},{51,9})");
    check("GeoNearest({GeoPosition({48,11}),GeoPosition({52.5,13.4})},GeoPosition({51,9}))", //
        "{GeoPosition({52.5,13.4,0.0})}");
    check("GeoNearest({GeoPosition({48,11}),GeoPosition({52.5,13.4}),GeoPosition({50.1,8.7})},"
        + "{51,9},2)", //
        "{GeoPosition({50.1,8.7,0.0}),GeoPosition({52.5,13.4,0.0})}");
    // a rule gives its value
    check("GeoNearest({GeoPosition({48,11})->\"a\",{52.5,13.4}->\"b\",GeoPosition({50.1,8.7})->\"c\"},"
        + "{51,9},2)", //
        "{c,b}");
  }

  /** The iteration for the inverse problem doesn't converge for nearly antipodal points. */
  @Test
  public void testNearlyAntipodalPoints() {
    // half of the circumference through the poles, whatever the latitude is
    check("Map(Round(QuantityMagnitude(GeoDistance({#, 20}, {-#, -160}), \"Meters\"), 1/100)&, "
        + "{0, 10, 45, 89}) == ConstantArray(2000393146/100, 4)", //
        "True");
    check("GeoDirection({0, 0}, {0, 180})", //
        "Quantity(0.0,\"AngularDegrees\")");
    // the direct problem leads to the second point
    check("With({p = {30, 0}, q = {-29.9, 179.8}}, QuantityMagnitude(GeoDistance(q, "
        + "GeoDestination(p, {GeoDistance(p, q), GeoDirection(p, q)})), \"Meters\") < 10^-3)", //
        "True");
    check("With({d1 = GeoDistance({0.3, 0}, {-0.2, 179.6}), d2 = GeoDistance({-0.2, 179.6}, {0.3, 0})}, "
        + "Abs(QuantityMagnitude(d1 - d2, \"Meters\")) < 10^-6)", //
        "True");
    // along the equator as far as it is the shortest way
    check("Abs(QuantityMagnitude(GeoDistance({0, 0}, {0, 179.3}), \"Meters\") "
        + "- 6378137*179.3*Pi/180) < 10^-6", //
        "True");
  }

  /** Two longitudes which differ in their last bit are no antipodal points. */
  @Test
  public void testGeoDistanceOfNeighborsOnTheEquator() {
    check("GeoDistance(GeoPosition({0.0,-15.66163252410294}),GeoPosition({0.0,-15.661632524102942}))", //
        "Quantity(0.0,\"Miles\")");
    check("With({p=GeoPosition({0.0,-61.74344661929381})},QuantityMagnitude(GeoDistance(p,GeoPosition(GeoPositionXYZ(p))),\"Meters\")<10^(-6))", //
        "True");
    check("GeoDistance({0,0},{0,179})", //
        "Quantity(12381.56,\"Miles\")");
  }

  /** Positions which differ only in the last bits of the longitude. */
  @Test
  public void testGeoDirectionOfNeighbors() {
    check("GeoDirection(GeoPosition({0.0,-15.66163252410294}),GeoPosition({0.0,-15.661632524102942}))", //
        "Quantity(-90.0,\"AngularDegrees\")");
    check("GeoDirection(GeoPosition({0.0,-15.661632524102942}),GeoPosition({0.0,-15.66163252410294}))", //
        "Quantity(90.0,\"AngularDegrees\")");
  }
}
