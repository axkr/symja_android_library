package org.matheclipse.dataset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;

/** <code>ToTabular</code> and <code>Tabular</code> of a <code>Dataset</code>. */
public class TabularDatasetTest {

  @BeforeEach
  public void setUp() throws Exception {
    // the Dataset evaluators are installed only with the file system enabled
    Config.FILESYSTEM_ENABLED = true;
    F.initSymja();
    DatasetInit.init();
    F.await();
  }

  @Test
  public void testToTabularOfDataset() {
    EvalEngine engine = EvalEngine.get();
    assertEquals("Tabular(<|k->{5,6},w->{u,v}|>)", engine
        .evaluate("ToTabular(Dataset({<|\"k\" -> 5, \"w\" -> \"u\"|>, <|\"k\" -> 6, \"w\" -> \"v\"|>}))")
        .toString());
    assertEquals("{<|k->7|>,<|k->8|>}",
        engine.evaluate("Normal(Tabular(Dataset({<|\"k\" -> 7|>, <|\"k\" -> 8|>})))").toString());
  }

  @Test
  public void testTakeLargestRows() {
    assertEquals("{<|k->9|>}", EvalEngine.get()
        .evaluate("Normal(TakeLargest(Dataset({<|\"k\" -> 4|>, <|\"k\" -> 9|>, <|\"k\" -> 6|>}), 1))")
        .toString());
  }
}
