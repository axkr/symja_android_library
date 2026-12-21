package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.builtin.RandomFunctions;
import org.matheclipse.core.eval.EvalEngine;

/**
 * <code>SeedRandom</code> and {@link EvalEngine#setSeed(long)} with a generator installed by
 * {@link EvalEngine#setRandom(Random)} that cannot be reseeded.
 */
public class SeedRandomUnseedableGeneratorTest extends ExprEvaluatorTestCase {

  @Test
  public void testSeedRandomThreadLocalRandom() {
    check("SeedRandom(31); r = RandomInteger(1000, 6); Length(r)", //
        "6");
    EvalEngine.get().setRandom(ThreadLocalRandom.current());
    check("SeedRandom(31)", //
        "31");
    // the replacement draws what the default generator draws for the same seed
    check("RandomInteger(1000, 6) == r", //
        "True");
  }

  @Test
  public void testSeedRandomEmptyOptionsRandomFrom() {
    check("SeedRandom(77, {}); s = RandomReal(1, 4); Length(s)", //
        "4");
    EvalEngine.get().setRandom(Random.from(new SplittableRandom(5)));
    check("SeedRandom(77, {})", //
        "77");
    check("RandomReal(1, 4) == s", //
        "True");
  }

  @Test
  public void testSeedRandomUnknownMethodThreadLocalRandom() {
    EvalEngine.get().setRandom(ThreadLocalRandom.current());
    check("SeedRandom(12, Method -> \"ExtendedCA\")", //
        "12");
  }

  @Test
  public void testSetSeed() {
    EvalEngine engine = EvalEngine.get();
    Random unseedable = ThreadLocalRandom.current();
    engine.setRandom(unseedable);
    engine.setSeed(2024L);
    assertEquals(2024L, engine.getSeed());
    assertNotSame(unseedable, engine.getRandom());
    assertEquals(new Random(2024L).nextLong(), engine.getRandom().nextLong());

    // a seedable generator is kept and reseeded
    Random seedable = new Random(1L);
    engine.setRandom(seedable);
    engine.setSeed(99L);
    assertSame(seedable, engine.getRandom());
    assertEquals(new Random(99L).nextLong(), engine.getRandom().nextLong());
  }

  @Test
  public void testSeedRandomSetsEngineSeed() {
    check("SeedRandom(4321)", //
        "4321");
    assertEquals(4321L, EvalEngine.get().getSeed());
  }

  /** <code>BlockRandom</code> and <code>ParallelTable</code> copy the generator in its state. */
  @Test
  public void testCopyGenerator() {
    check("SeedRandom(19, Method -> \"MersenneTwister\")", //
        "19");
    Random random = EvalEngine.get().getRandom();
    Random copy = RandomFunctions.copyGenerator(random);
    assertNotSame(random, copy);
    assertSame(random.getClass(), copy.getClass());
    assertEquals(random.nextLong(), copy.nextLong());
    assertEquals(random.nextDouble(), copy.nextDouble());
  }

  @Test
  public void testSetRandomNull() {
    assertThrows(NullPointerException.class, () -> EvalEngine.get().setRandom(null));
  }
}
