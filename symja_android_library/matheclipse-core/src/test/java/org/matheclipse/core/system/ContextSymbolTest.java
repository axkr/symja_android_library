package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;

/**
 * Contexts as they are written in script source: <code>Foo`Bar</code>, and the relative
 * <code>`x</code> / <code>`Private`x</code> that every package uses after
 * <code>Begin["`Private`"]</code>.
 *
 * <p>
 * The file path is what matters here. <code>Get</code> and the console's <code>-file</code> read a
 * package through {@code Parser}/{@code AST2Expr} rather than through the interactive
 * {@code ExprParser}, and that is where the context used to be dropped: every
 * <code>Internal`Kernel`x</code> in a package became a bare <code>x</code> in whatever context
 * happened to be current.
 */
@Isolated("switches the file access of the JVM on")
public class ContextSymbolTest extends ExprEvaluatorTestCase {

  @Test
  public void testModuleLocalsSurviveNameAndWXFLookup() {
    check("retained = Module({local = 42}, Hold(local)); "
        + "localName = retained /. Hold(s_Symbol) :> SymbolName(Unevaluated(s)); "
        + "{ReleaseHold(retained), ToExpression(localName), "
        + "ReleaseHold(BinaryDeserialize(BinarySerialize(retained)))}", //
        "{42,42,42}");
    check("retained /. Hold(s_Symbol) :> Attributes(s)", "{Temporary}");
    check("Length(Names(localName))", "1");
    check("Module({ModuleLookup`Private`code}, ModuleLookup`Private`code=73; "
        + "retainedPrivate=Hold(ModuleLookup`Private`code)); "
        + "privateName=StringTake(ToString(retainedPrivate,InputForm),{6,-2}); "
        + "{ToExpression(privateName), "
        + "ReleaseHold(BinaryDeserialize(BinarySerialize(retainedPrivate)))}", //
        "{73,73}");
    check("retainedPrivate /. Hold(s_Symbol) :> Context(HoldPattern(s))", //
        "ModuleLookup`Private`");
    check("callbacks=Module({counter=0}, {Function(Null,++counter),Hold(counter)}); "
        + "counterName=callbacks[[2]] /. Hold(s_Symbol) :> SymbolName(Unevaluated(s)); "
        + "{callbacks[[1]][],ToExpression(counterName),callbacks[[1]][],ToExpression(counterName)}", //
        "{1,1,2,2}");
    check("retained /. Hold(s_Symbol) :> ClearAttributes(s,Temporary); "
        + "{ToExpression(localName), retained /. Hold(s_Symbol) :> Attributes(s)}", //
        "{42,{}}");
  }

  @Test
  public void testModuleLocalsAreNotListedByWildcards() {
    check("Module({unlistedlocal}, unlistedlocal = 1); Names(\"Global`unlistedlocal*\")", //
        "{unlistedlocal}");
  }

  @Test
  public void testModuleLocalNamedLikeBuiltInStaysOutOfSystem() {
    // System` is shared by all engines of a JVM
    check("heldBuiltIn = Module({Sum = 17}, Hold(Sum)); "
        + "builtInName = heldBuiltIn /. Hold(s_Symbol) :> SymbolName(Unevaluated(s)); "
        + "{heldBuiltIn /. Hold(s_Symbol) :> Context(HoldPattern(s)), "
        + "Length(Names(\"System`\" <> builtInName)), Length(Names(builtInName)), "
        + "ReleaseHold(heldBuiltIn), ToExpression(builtInName)}", //
        "{Global`,0,1,17,17}");
  }

  @Test
  public void testLeadingBacktickIsTheCurrentContext() {
    check("BeginPackage(\"Foo`\")", //
        "");
    check("Begin(\"`Private`\")", //
        "Foo`Private`");
    check("`x = 41", //
        "41");
    check("Context(`x)", //
        "Foo`Private`");
    // the same symbol under its full name
    check("Foo`Private`x", //
        "41");
    check("End()", //
        "Foo`Private`");
    // back in Foo`, the longer relative spelling names it
    check("`Private`x", //
        "41");
    check("EndPackage()", //
        "");
    check("Foo`Private`x", //
        "41");
  }

  /** A relative name is resolved against the complete name of the context open now. */
  @Test
  public void testNestedRelativeContexts() {
    check("Begin(\"`rel`\")", //
        "Global`rel`");
    check("End()", //
        "Global`rel`");
    check("BeginPackage(\"Pk`\")", //
        "");
    check("Begin(\"`A`\")", //
        "Pk`A`");
    check("Begin(\"`B`\")", //
        "Pk`A`B`");
    check("`bx = 7; Context(`bx)", //
        "Pk`A`B`");
    check("End(); End(); EndPackage()", //
        "");
    check("Pk`A`B`bx", //
        "7");
  }

  /** <code>$ContextPath</code> and <code>$Context</code> can be assigned, as packages do. */
  @Test
  public void testContextPathAndContextAssignment() {
    check("Ctx1`zz = 3", //
        "3");
    check("AppendTo($ContextPath, \"Ctx1`\"); Last($ContextPath)", //
        "Ctx1`");
    // the symbol of the appended context is found by its short name
    check("zz", //
        "3");
    check("$ContextPath = DeleteCases($ContextPath, \"Ctx1`\"); MemberQ($ContextPath, \"Ctx1`\")", //
        "False");
    check("$ContextPath = {1, 2}", //
        "$ContextPath={1,2}");
    check("$Context = \"Ctx2`\"; ww = 1; $Context = \"Global`\"; Context(Ctx2`ww)", //
        "Ctx2`");
  }

  /** <code>$Context</code> is searched before <code>$ContextPath</code>. */
  @Test
  public void testCurrentContextHidesThePath() {
    // separate inputs: the names of one input are all read before any of it is evaluated
    check("BeginPackage(\"Sh`\")", //
        "");
    check("shv = 1", //
        "1");
    check("Begin(\"`Private`\")", //
        "Sh`Private`");
    check("Sh`Private`shv = 2", //
        "2");
    check("{shv, Context(shv)}", //
        "{2,Sh`Private`}");
    check("End(); EndPackage()", //
        "");
    check("{shv, Context(shv)}", //
        "{1,Sh`}");
  }

  @Test
  public void testContextIsPartOfTheName() {
    check("Context(Foo`Bar`Baz)", //
        "Foo`Bar`");
    check("Head(Foo`Bar`Baz)", //
        "Symbol");
    // two contexts, two symbols
    check("A`x === B`x", //
        "False");
  }

  @Test
  public void testExplicitSystemContextNamesTheBuiltIn() {
    check("System`Plus === Plus", //
        "True");
    check("Context(System`Plus)", //
        "System`");
  }

  @Test
  public void testContextWithNoSymbolAfterItIsASyntaxError() {
    // it used to build a symbol with an empty name in that context, which then matched nothing
    check("Global`", //
        "Syntax error in line: 1 - Symbol name expected after the context \"Global`\"\n" //
            + "Global`\n" //
            + "      ^");
    check("a`b`", //
        "Syntax error in line: 1 - Symbol name expected after the context \"a`b`\"\n" //
            + "a`b`\n" //
            + "   ^");
  }

  /**
   * A symbol name given as a string, as <code>Attributes</code>, <code>Clear</code> and
   * <code>Context</code> take it, means the symbol the same name means in an input.
   */
  @Test
  public void testSymbolNamesAsStrings() {
    // Ctx`x is x in that context, also where another context on $ContextPath has an x
    check("strx = 1; Begin(\"StrCtx`\"); End(); Context(\"StrCtx`strx\")", //
        "StrCtx`");
    check("Context(\"strx\")", //
        "Global`");
    check("Context(\"`strx\")", //
        "Global`");
    check("SetAttributes(StrCtx`strx, Listable); Attributes(\"StrCtx`strx\")", //
        "{Listable}");
    check("Attributes(strx)", //
        "{}");
    // a System` name is a built-in or nothing: the shared context gets no new symbol
    check("Attributes(\"System`Plus\")", //
        "{Flat,Listable,NumericFunction,OneIdentity,Orderless,Protected}");
    check("Attributes(\"System`strnosuchname\")", //
        "Attributes(System`strnosuchname)");
    check("Names(\"System`strnosuchname\")", //
        "{}");
    // neither a number nor a context name nor a doubled ` is a symbol name
    check("Attributes(\"2x\")", //
        "Attributes(2x)");
    check("Attributes(\"StrCtx`\")", //
        "Attributes(StrCtx`)");
    check("Attributes(\"a``b\")", //
        "Attributes(a``b)");
  }

  @Test
  public void testPrecisionMarksAreNotContexts() {
    // the backtick of a precision mark must not start a context
    check("1`30", //
        "1");
    check("1.5``20", //
        "1.5");
    check("2.5*^3", //
        "2500.0");
    check("2^^101", //
        "5");
  }

  @Test
  public void testPackageReadFromAFileKeepsItsContexts(@TempDir Path directory) throws IOException {
    Path file = directory.resolve("Pkg.m");
    Files.write(file, ("BeginPackage(\"Pkg`\")\n" //
        + "Begin(\"`Private`\")\n" //
        + "helper(x_) := x^2\n" //
        + "exported(x_) := helper(x) + Internal`Kernel`Offset\n" //
        + "End()\n" //
        + "EndPackage()\n").getBytes(StandardCharsets.UTF_8));

    boolean fileSystem = Config.FILESYSTEM_ENABLED;
    Config.FILESYSTEM_ENABLED = true;
    try {
      check("Get(\"" + file.toString().replace("\\", "\\\\") + "\")", //
          "");
      check("Pkg`Private`helper(3)", //
          "9");
      check("Context(Pkg`Private`helper)", //
          "Pkg`Private`");
      // the qualified symbol in the body stayed in its own context
      // (the name is lower-cased because this suite runs in relaxed syntax; the context is not)
      assertTrue(
          String.valueOf(evaluator.eval("Pkg`Private`exported(3)")).contains("Internal`Kernel`"));
    } finally {
      Config.FILESYSTEM_ENABLED = fileSystem;
    }
  }

  @Test
  public void testNamesOfAContextLeavesOutItsSubContexts() {
    check("nmctx`view = 1; nmctx`private`hidden = 2;", //
        "");
    check("Names(\"nmctx`*\")", //
        "{nmctx`view}");
    check("Names(\"nmctx`*`*\")", //
        "{nmctx`private`hidden}");
    // a wildcard in the context part also matches sub contexts
    check("Names(\"nmct*`hidden\")", //
        "{nmctx`private`hidden}");
  }

  @Test
  public void testNamesAreShortForContextsOnTheContextPath() {
    check("nmpath`nmshown = 1; nmpath`private`hidden = 2;", //
        "");
    check("Block({$ContextPath = Prepend($ContextPath, \"nmpath`\")}, Names(\"nmpath`*\"))", //
        "{nmshown}");
    check("Block({$ContextPath = Prepend($ContextPath, \"nmpath`\")}, Names(\"nmshow*\"))", //
        "{nmshown}");
    check("Names(\"nmpath`*\")", //
        "{nmpath`nmshown}");
  }

  @Test
  public void testBlockRestoresTheContextVariables() {
    check("Block({$ContextPath = {\"blkpath`\", \"System`\"}}, $ContextPath)", //
        "{blkpath`,System`}");
    check("$ContextPath", //
        "{System`,Global`}");
    check("Block({$ContextPath}, AppendTo($ContextPath, \"blkpath`\"); $ContextPath)", //
        "{System`,Global`,blkpath`}");
    check("$ContextPath", //
        "{System`,Global`}");
    check("Block({$Context = \"blkcontext`\"}, $Context)", //
        "blkcontext`");
    check("$Context", //
        "Global`");
    check("Block({$ContextAliases = <|\"blk`\" -> \"blkpath`\"|>}, $ContextAliases(\"blk`\"))", //
        "blkpath`");
    check("Length($ContextAliases)", //
        "0");
  }
}
