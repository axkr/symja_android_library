package org.matheclipse.model;

import org.junit.jupiter.api.Test;

/** The random number generators of the Modelica Standard Library. */
public class SystemModelNoiseTest extends ModelicaTestCase {

  /** The expected values come from the published algorithms of the generators. */
  @Test
  public void testGenerators() {
    load("""
        model Dice64
          Real r; discrete Integer s[2](start = {3, 7}, each fixed = true);
        equation
          when sample(1, 1) then
            (r, s) = Modelica.Math.Random.Generators.Xorshift64star.random(pre(s));
          end when;
        end Dice64;
        """);
    checkValues("Dice64", "r,s[1],s[2]", "3/2", "0.819490460944295, 600051895, 1372201081");
    checkValues("Dice64", "r,s[1],s[2]", "5/2", "0.865092751757238, -841878829, 1568061428");
    load("""
        model Dice128
          Real r; discrete Integer s[4](start = {1, 2, 3, 4}, each fixed = true);
        equation
          when sample(1, 1) then
            (r, s) = Modelica.Math.Random.Generators.Xorshift128plus.random(pre(s));
          end when;
        end Dice128;
        """);
    checkValues("Dice128", "r", "3/2", "0.503906282131087");
    checkValues("Dice128", "r", "5/2", "0.515625124856812");
  }

  /** The same seeds give the same numbers, and other ones other numbers. */
  @Test
  public void testSeeds() {
    load("""
        model Seeds
          parameter Integer a[33] =
            Modelica.Math.Random.Generators.Xorshift1024star.initialState(5, 8);
          parameter Integer b[33] =
            Modelica.Math.Random.Generators.Xorshift1024star.initialState(5, 8);
          parameter Integer c[33] =
            Modelica.Math.Random.Generators.Xorshift1024star.initialState(6, 8);
          Real r = Modelica.Math.Random.Generators.Xorshift1024star.random(a);
          Boolean same = a[3] == b[3]; Boolean other = a[3] <> c[3];
          Boolean inside = r > 0 and r <= 1;
        end Seeds;
        """);
    checkValues("Seeds", "same,other,inside", "1", "True, True, True");
  }

  /** <code>SeedRandom</code> also determines the seed which a model chooses for itself. */
  @Test
  public void testAutomaticSeed() {
    load("""
        model Automatic
          parameter Integer seed = Modelica.Math.Random.Utilities.automaticGlobalSeed();
          Real y = seed;
        end Automatic;
        """);
    check("seeds = Table(SeedRandom(k); SystemModelSimulate(\"Automatic\", 1)[\"y\", 1/2], {k, {5, 5, 6}}); "
        + "{seeds[[1]] == seeds[[2]], seeds[[1]] == seeds[[3]], seeds[[1]] > 0}",
        "{True,False,True}");
  }
}
