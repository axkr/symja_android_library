package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

/** <code>Block</code> with the constants of <code>System`</code>, which all engines share. */
@Isolated("changes the value of a symbol which the JVM shares")
public class BlockBuiltinConstantsTest extends ExprEvaluatorTestCase {

  @Test
  public void testBlockBuiltinConstants() {
    // a built-in constant is an ordinary variable inside Block and gets its value back afterwards
    check("Block({Pi = 5}, Pi + 2)", //
        "7");
    check("Block({E}, E = 3; E^2)", //
        "9");
    check("Block({E = 4}, E); E", //
        "E");
    check("{Block({Pi = 2}, Pi), Pi}", //
        "{2,Pi}");
  }
}
