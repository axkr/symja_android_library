package org.matheclipse.io.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.form.Documentation;
import org.matheclipse.parser.client.ParserConfig;

/**
 * Tests the {@link MMAConsole} app. The symbol table is built once per JVM, so this class runs in a
 * JVM of its own, see the <code>pom.xml</code> of this module.
 */
public class MMAConsoleMathematicaSyntaxTest {

  static {
    ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = false;
  }

  private MMAConsole console;

  private final int builtinProtected = Config.BUILTIN_PROTECTED;
  private final boolean javaUnsafe = Config.JAVA_UNSAFE;
  private final int shortenStringLength = Config.SHORTEN_STRING_LENGTH;
  private final boolean filesystemEnabled = Config.FILESYSTEM_ENABLED;
  private final boolean compile = ToggleFeature.COMPILE;
  private final boolean compilePrint = ToggleFeature.COMPILE_PRINT;
  private final java.util.function.Consumer<org.matheclipse.core.interfaces.IExpr> printOut = Config.PRINT_OUT;
  private final java.util.Locale locale = java.util.Locale.getDefault();

  private void check(String[] args, String result) {
    StringWriter out = new StringWriter();
    StringWriter err = new StringWriter();
    MMAConsole.runConsole(args, new PrintWriter(out, true), new PrintWriter(err, true));
    assertEquals(result, out.toString());
    assertEquals("", err.toString());
  }

  @BeforeEach
  public void setUp() {
    F.initSymja();
    console = new MMAConsole();
  }

  /**
   * {@link MMAConsole#main(String[])} changes global settings, and the writers of the console stay
   * those of the last test.
   */
  @AfterEach
  public void tearDown() {
    Config.BUILTIN_PROTECTED = builtinProtected;
    Config.JAVA_UNSAFE = javaUnsafe;
    Config.SHORTEN_STRING_LENGTH = shortenStringLength;
    Config.FILESYSTEM_ENABLED = filesystemEnabled;
    ToggleFeature.COMPILE = compile;
    ToggleFeature.COMPILE_PRINT = compilePrint;
    Config.PRINT_OUT = printOut;
    java.util.Locale.setDefault(locale);
    MMAConsole.resetWriters();
  }

  @Test
  public void test001() {
    String[] args = new String[] {"-c", "D[Sin[x]^3,x]"};
    check(args, "3*Cos[x]*Sin[x]^2");
  }

  @Test
  public void test002() {
    String[] args = new String[] {"-f", "Factorial", "-a", "20"};
    check(args, "2432902008176640000");
  }

  @Test
  public void test003() {
    String[] args = new String[] {"-c", "f[x_,y_]:={x,y}; f[a,b]"};
    check(args, "{a,b}");
  }

  @Test
  public void test004() {
    String[] args = new String[] {"-c", "Integrate[Sin[x]^2,x]"};
    check(args, "x/2-1/2*Cos[x]*Sin[x]");
  }

  @Test
  public void test005() {
    String[] args = new String[] {"-c", "FullSimplify[Cosh[x]+Sinh[x]]"};
    check(args, "E^x");
  }

  @Test
  public void testInput() {
    assertEquals("f[x]", console.interpreter("f[x]"));
    assertEquals("x/2-1/2*Cos[x]*Sin[x]", console.interpreter("Integrate[Sin[x]^2,x]"));
  }

  /** The lookup behind the input <code>Sinh&lt;TAB&gt;&lt;RETURN&gt;</code>. */
  @Test
  public void testDoc() {
    assertEquals("Sinh, SinhIntegral\n", Documentation.findDocumentation("?Sinh*").toString());
  }

  @Test
  public void testMissingDoc() {
    assertEquals("Missing[UnknownSymbol,?Qwzx*]",
        Documentation.findDocumentation("?Qwzx*").toString());
  }
}
