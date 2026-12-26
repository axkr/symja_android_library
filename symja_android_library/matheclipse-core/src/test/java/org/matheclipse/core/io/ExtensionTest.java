package org.matheclipse.core.io;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

/** The file types which the upload of the web front end takes. */
public class ExtensionTest {

  @Test
  public void testAliasesAreAllowed() {
    for (String extension : new String[] {"ttl", "nt", "nq", "rdf", "owl", "om", "rq", "ru", "TTL",
        "trig", "jpg", "csv"}) {
      assertTrue(Extension.isAllowedExtension(extension), extension);
    }
    assertFalse(Extension.isAllowedExtension("exe"));
    assertFalse(Extension.isAllowedExtension(""));
  }
}
