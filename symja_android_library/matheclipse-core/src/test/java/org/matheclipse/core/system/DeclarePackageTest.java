package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.matheclipse.core.eval.EvalEngine;

/** DeclarePackage and EchoTiming. */
public class DeclarePackageTest extends ExprEvaluatorTestCase {

  @TempDir
  Path directory;

  @Test
  public void testPackageIsLoadedAtFirstUse() throws IOException {
    final Path file = directory.resolve("lateload.m");
    Files.write(file, ("BeginPackage(\"lateload`\");\n" //
        + "twice::usage=\"twice(x)\";\n" //
        + "loaded::usage=\"loaded\";\n" //
        + "Begin(\"`Private`\");\n" //
        + "twice(x_):=2*x;\n" //
        + "loaded=11;\n" //
        + "End();\n" //
        + "EndPackage()\n").getBytes(StandardCharsets.UTF_8));
    EvalEngine.get().setFileSystemEnabled(true);
    check("AppendTo($Path,\"" + directory.toString().replace("\\", "\\\\") + "\"); "
        + "DeclarePackage(\"lateload`\",{\"twice\",\"loaded\"})", //
        "lateload`");
    check("First($ContextPath)", //
        "lateload`");
    check("{twice(4),loaded+1}", //
        "{8,12}");
  }

  @Test
  public void testInvalidArguments() {
    check("DeclarePackage(\"lateload`\",{1,2})", //
        "DeclarePackage(lateload`,{1,2})");
  }

  @Test
  public void testEchoTiming() {
    check("Attributes({EchoTiming,ParallelEvaluate})", //
        "{{HoldFirst,Protected,SequenceHold},{HoldFirst,Protected,SequenceHold}}");
    check("{EchoTiming(3+4),EchoTiming(x^2,\"square\")}", //
        "{7,x^2}");
    final String output = evalString("StringLength(ToString(EchoTiming(Total({1,2,3}))))");
    assertTrue("1".equals(output), output);
  }

  @Test
  public void testStoppedPackageIsLoadedAgain() throws IOException {
    Files.write(directory.resolve("stopload.m"), ("BeginPackage(\"stopload`\");\n" //
        + "If(!TrueQ(Global`isready),Abort());\n" //
        + "stopf(x_):=3*x;\n" //
        + "EndPackage()\n").getBytes(StandardCharsets.UTF_8));
    EvalEngine.get().setFileSystemEnabled(true);
    check("AppendTo($Path,\"" + directory.toString().replace("\\", "\\\\") + "\"); "
        + "DeclarePackage(\"stopload`\",{\"stopf\"})", //
        "stopload`");
    check("CheckAbort(stopf(2),aborted)", //
        "aborted");
    // the contexts are as before, and the package isn't a loaded one
    check("{$Context,MemberQ($Packages,\"stopload`\")}", //
        "{Global`,False}");
    check("isready=True;stopf(2)", //
        "6");
  }

  @Test
  public void testMissingPackageIsSearchedAgain() throws IOException {
    EvalEngine.get().setFileSystemEnabled(true);
    check("DeclarePackage(\"missload`\",{\"missf\"})", //
        "missload`");
    check("missf(2)", //
        "missf(2)");
    Files.write(directory.resolve("missload.m"), ("BeginPackage(\"missload`\");\n" //
        + "missf(x_):=5*x;\n" //
        + "EndPackage()\n").getBytes(StandardCharsets.UTF_8));
    check("AppendTo($Path,\"" + directory.toString().replace("\\", "\\\\") + "\"); 1", //
        "1");
    check("missf(2)", //
        "10");
  }
}
