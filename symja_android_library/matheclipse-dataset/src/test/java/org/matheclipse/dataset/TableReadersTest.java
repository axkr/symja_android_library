package org.matheclipse.dataset;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import tech.tablesaw.api.Table;

/** The table readers and writers are registered without a scan of the classpath. */
public class TableReadersTest {

  @Test
  public void testReadersAreRegistered() {
    for (String extension : new String[] {"csv", "html", "json", "xlsx"}) {
      assertTrue(Table.defaultReaderRegistry.getReaderForExtension(extension).isPresent(),
          extension);
    }
  }

  @Test
  public void testWritersAreRegistered() {
    for (String extension : new String[] {"csv", "html", "json"}) {
      assertNotNull(Table.defaultWriterRegistry.getWriterForExtension(extension), extension);
    }
  }
}
