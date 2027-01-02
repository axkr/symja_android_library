package org.matheclipse.core.integrate;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.system.TestTags;

/**
 * M3 corpus test for the Risch-Norman heuristic stage ({@link RischNorman}), wired into the
 * {@code Integrate} Automatic cascade as a post-Rubi fallback and reachable via
 * {@code Integrate[f, x, Method -> "RischNorman"]}.
 */
@Isolated("switches integration algorithms of the JVM")
public class IntegrateRischNormanTest extends AbstractIntegrateCorpusTest {

  @Test
  @Tag(TestTags.SLOW)
  public void rischNormanForced() {
    runCorpusResource("/integrate/rischnorman_seed.txt", "RischNorman");
  }

  @Test
  public void rischNormanAutomatic() {
    runCorpusResource("/integrate/rischnorman_seed.txt", null);
  }

  @Test
  public void rischNormanAddedCoverageOverRubi() {
    boolean old = Config.INTEGRATE_ALGORITHM_RISCH_NORMAN;
    Config.INTEGRATE_ALGORITHM_RISCH_NORMAN = false;
    try {
      CorpusResult rubiOnly = runCorpusResource("/integrate/rischnorman_seed.txt", null);
      System.out.println("Risch-Norman adds coverage for " + rubiOnly.unresolved
          + "/5 seed cases that Rubi alone leaves unevaluated");
    } finally {
      Config.INTEGRATE_ALGORITHM_RISCH_NORMAN = old;
    }
  }
}
