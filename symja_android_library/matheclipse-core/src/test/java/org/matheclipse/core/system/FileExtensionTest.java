package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.io.Extension;

/** The names of the file formats. */
public class FileExtensionTest {

  /** A file which <code>Import</code> can read may be uploaded under each name of its format. */
  @Test
  public void testAllowedExtensions() {
    for (String name : new String[] {"csv", "jpg", "JPEG", "tif", "xls", "cif", "ENT", "pdb", "ppm"}) {
      assertTrue(Extension.isAllowedExtension(name), name);
    }
    for (String name : new String[] {"", "exe", "sh", "jar"}) {
      assertFalse(Extension.isAllowedExtension(name), name);
    }
  }
}
