package org.matheclipse.discord;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.numbertheory.Primality;
import org.matheclipse.parser.client.ParserConfig;

import discord4j.core.spec.MessageCreateSpec;
import discord4j.gateway.intent.Intent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class SymjaBotTest {

  @BeforeEach
  public void setUp() throws Exception {
    Locale.setDefault(Locale.US);
    ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
    ToggleFeature.COMPILE = false;
    ToggleFeature.COMPILE_PRINT = true;
    Config.JAVA_UNSAFE = true;
    Config.SHORTEN_STRING_LENGTH = 512;
    Config.FILESYSTEM_ENABLED = false;
    Config.FUZZY_PARSER = true;
    Config.UNPROTECT_ALLOWED = false;
    Config.JAS_NO_THREADS = true;
    Config.MATHML_TRIG_LOWERCASE = false;
    Config.MAX_AST_SIZE = 20000;
    Config.MAX_OUTPUT_SIZE = 10000;
    Config.MAX_BIT_LENGTH = 200000;
    Config.MAX_POLYNOMIAL_DEGREE = 100;
    Config.MAX_INPUT_LEAVES = 100L;
    Config.MAX_MATRIX_DIMENSION_SIZE = 100;
    Config.PRIME_FACTORS = new Primality();
    EvalEngine.get().setPackageMode(true);
    F.initSymja();
  }

  @Test
  public void testIntents() {
    // without this intent Discord delivers the messages with an empty text
    assertTrue(SymjaBot.INTENTS.contains(Intent.MESSAGE_CONTENT));
    assertTrue(SymjaBot.INTENTS.contains(Intent.GUILD_MESSAGES));
    assertTrue(SymjaBot.INTENTS.contains(Intent.DIRECT_MESSAGES));
  }

  @Test
  public void testTextMessage() throws Exception {
    MessageCreateSpec spec = SymjaBot.textMessage("\n" + "x".repeat(2000) + "\n");
    assertEquals("x".repeat(2000), spec.content().get());
    assertTrue(spec.files().isEmpty());

    // Discord rejects an empty message
    assertEquals("No result", SymjaBot.textMessage(" \n").content().get());

    // and one with more than 2000 characters
    spec = SymjaBot.textMessage("\u03c0".repeat(2001));
    assertTrue(spec.content().isAbsent());
    assertEquals(1, spec.files().size());
    assertEquals("\u03c0".repeat(2001),
        new String(spec.files().get(0).inputStream().readAllBytes(), StandardCharsets.UTF_8));
  }

  /** Everyone on the server can send input, so it must not reach the environment with the token. */
  @Test
  public void testEnvironmentIsNotReadable() {
    String path = System.getenv("PATH");
    for (String input : new String[] {"GetEnvironment(\"PATH\")", "GetEnvironment()",
        "Environment(\"PATH\")", "RunProcess({\"/usr/bin/env\"})", "$CommandLine"}) {
      String result = SymjaBot.interpreter(input, 30).toString();
      assertFalse(result.contains(path), input);
    }
  }

  @Test
  public void testInlineInterpreter001() throws Exception {
    String result = SymjaBot.inlineInterpreter("Test differentiation of `Cos` with\n" //
        + "```mma\n" //
        + "D[Cos[x],x]\n" //
        + "```\n" //
        + "and integration of `Cos` with\n" //
        + "```mma\n" //
        + "Integrate[Cos[x],x]\n" //
        + "```"); //
    assertEquals("Test differentiation of `Cos` with\n" //
        + "Input:\n" //
        + "```mma\n" //
        + "D[Cos[x],x]\n" //
        + "```\n" //
        + "Output:\n" //
        + "```mma\n" //
        + "-Sin(x)\n" //
        + "```\n" //
        + "\n" //
        + "and integration of `Cos` with\n" //
        + "Input:\n" //
        + "```mma\n" //
        + "Integrate[Cos[x],x]\n" //
        + "```\n" //
        + "Output:\n" //
        + "```mma\n" //
        + "Sin(x)\n" //
        + "```\n" //
        + "", result);
  }

  @Test
  public void testInlineInterpreter002() throws Exception {
    String result = SymjaBot.inlineInterpreter("`TeXForm` determines the TeX formula\n" //
        + "```mma\n" //
        + "TeXForm(Expand((x + y)^3))\n" //
        + "```\n" //
        + "which could be rendered with other discord bots."); //
    assertEquals("`TeXForm` determines the TeX formula\n" //
        + "Input:\n" //
        + "```mma\n" //
        + "TeXForm(Expand((x + y)^3))\n" //
        + "```\n" //
        + "Output:\n" //
        + "```LaTeX\n" //
        + "{x}^{3}+3 \\cdot {x}^{2} \\cdot y+3 \\cdot x \\cdot {y}^{2} + {y}^{3}\n" //
        + "```\n" //
        + "\n" //
        + "which could be rendered with other discord bots.", result);
  }

}
