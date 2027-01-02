package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.FileOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.io.link.KernelLinkServer;
import org.matheclipse.parser.client.ParserConfig;

/** <code>ParallelEvaluate</code> and <code>DistributeDefinitions</code> with kernels in processes. */
@ResourceLock(TestResources.OS_ACCESS)
public class ParallelEvaluateTest extends ExprEvaluatorTestCase {

  /** A kernel which is driven over its standard input and output. */
  public static final class KernelMain {
    public static void main(String[] args) throws InterruptedException {
      final PrintStream out = new PrintStream(new FileOutputStream(FileDescriptor.out), true);
      System.setOut(System.err);
      F.await();
      final EvalEngine engine = new EvalEngine(ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS);
      EvalEngine.set(engine);
      engine.init();
      KernelLinkServer.serve(System.in, out, engine);
      System.exit(0);
    }
  }

  private List<String> relaunch;
  private boolean osAccess;

  @BeforeEach
  public void startSettings() {
    relaunch = Config.RELAUNCH_COMMAND;
    osAccess = Config.OS_ACCESS_ENABLED;
    Config.OS_ACCESS_ENABLED = true;
    Config.RELAUNCH_COMMAND =
        Arrays.asList(System.getProperty("java.home") + File.separator + "bin" + File.separator
            + "java", "-cp", System.getProperty("java.class.path"), KernelMain.class.getName());
  }

  @AfterEach
  public void endSettings() {
    check("CloseKernels();Kernels()", "{}");
    Config.RELAUNCH_COMMAND = relaunch;
    Config.OS_ACCESS_ENABLED = osAccess;
  }

  @Test
  public void testWithoutKernels() {
    // an interpreter which can't start kernels
    Config.RELAUNCH_COMMAND = null;
    check("ParallelEvaluate(1+1)", "{}");
    check("ParallelEvaluate(1+1,99)", "$Failed");
    check("ParallelEvaluate(1+1,\"Foo\"->1)", "ParallelEvaluate(1+1,Foo->1)");
    check("DistributeDefinitions(undefinedSymbol)", "{}");
    check("base=7;shifted(x_):=x+base;DistributeDefinitions(shifted)", "{shifted,base}");
    // only new definitions are distributed
    check("DistributeDefinitions(shifted)", "{}");
    check("base=8;DistributeDefinitions(shifted)", "{base}");
    check("DistributeDefinitions(Hold(base*other))", "{}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testKernels() {
    // definitions of kernels which are started later
    check("addend=7;SetAttributes(shift,Listable);shift(x_):=x+addend;"
        + "DistributeDefinitions(shift)", "{shift,addend}");
    check("ids=First/@LaunchKernels(2);Length(ids)", "2");
    check("ParallelEvaluate(shift({1,2}),DistributedContexts->None)", "{{8,9},{8,9}}");
    check("ParallelEvaluate(2^10,First(ids))", "1024");
    check("ParallelEvaluate(2^10,{Last(ids)})", "{1024}");
    check("ParallelEvaluate(2^10,ids,Plus)", "2048");
    check("ParallelEvaluate(2^10,Kernels())", "{1024,1024}");
    // the state of a kernel is its own
    check("ParallelEvaluate(state=5,First(ids));ParallelEvaluate(ValueQ(state))", "{True,False}");
    // definitions of the current context are distributed
    check("multiplier=3;ParallelEvaluate(multiplier*addend)", "{21,21}");
    check("multiplier=4;ParallelEvaluate(multiplier*addend,DistributedContexts->None)", "{21,21}");
    check("ParallelEvaluate(multiplier*addend)", "{28,28}");
    // a removed definition is removed in the kernels
    check("Clear(multiplier);DistributeDefinitions(multiplier)", "{multiplier}");
    check("ParallelEvaluate(multiplier,DistributedContexts->None)", "{multiplier,multiplier}");
    // all symbols of a context
    check("Tools`twice(x_):=2*x;Tools`total=11;Length(DistributeDefinitions(\"Tools`\"))", "2");
    check("ParallelEvaluate(Tools`twice(Tools`total),DistributedContexts->None)", "{22,22}");
    // attributes, up values and a protected symbol
    check("box/:size(box(x_)):=x^2;Protect(box);DistributeDefinitions(box)", "{box}");
    check("ParallelEvaluate({size(box(3)),Attributes(box)},DistributedContexts->None)",
        "{{9,{Protected}},{9,{Protected}}}");
  }

  @Test
  public void testSymbolsInPatterns() {
    check("isa(_):=True;fa(x:(_?isa)):=x;DistributeDefinitions(fa)", "{fa,isa}");
    check("isb(_):=True;fb(x:{__?isb}):=x;DistributeDefinitions(fb)", "{fb,isb}");
    check("isc(_):=True;fc(x:(a_/;isc(a))):=x;DistributeDefinitions(fc)", "{fc,isc}");
    check("isd(_):=True;fd(x:g(_?isd)):=x;DistributeDefinitions(fd)", "{fd,isd}");
    check("width5=4;sparse5=SparseArray({{2,2}->mult5(3)});mult5(k_):=k*width5;"
        + "DistributeDefinitions(sparse5)", "{sparse5,mult5,width5}");
  }

  @Test
  public void testDefinitionsBelongToSession() {
    check("own=5;DistributeDefinitions(own)", "{own}");
    final EvalEngine engine = EvalEngine.get();
    try {
      final ExprEvaluator other = new ExprEvaluator(true, (short) 100);
      EvalEngine.set(other.getEvalEngine());
      assertEquals("{own}", other.eval("own=5;DistributeDefinitions(own)").toString());
    } finally {
      EvalEngine.set(engine);
    }
    check("DistributeDefinitions(own)", "{}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAnswersAfterTimeLimit() {
    check("Length(LaunchKernels(2))", "2");
    check("TimeConstrained(ParallelEvaluate(Pause(2);111),1,limited)", "limited");
    check("ParallelEvaluate(2+2)", "{4,4}");
    check("TimeConstrained(WaitAll({ParallelSubmit(Pause(2);5),ParallelSubmit(6)}),1,limited)",
        "limited");
    check("WaitAll({ParallelSubmit(8),ParallelSubmit(9),ParallelSubmit(10)})", "{8,9,10}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testAutomaticLaunch() {
    check("ParallelEvaluate(3^2,{})", "{}");
    check("Kernels()", "{}");
    check("own=3;ParallelEvaluate(own^2)", "{9,9,9,9}");
    check("Length(Kernels())", "4");
    check("ParallelEvaluate(own+1)", "{4,4,4,4}");
    check("Length(Kernels())", "4");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testUncaughtThrow() {
    check("Length(LaunchKernels(1))", "1");
    check("ParallelEvaluate(Throw(3))", "{Hold(Throw(3))}");
    check("ParallelEvaluate(Catch(Throw(3)))", "{3}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInterruptAfterTimeLimit() {
    check("Length(LaunchKernels(1))", "1");
    check("TimeConstrained(ParallelEvaluate(Pause(60);1),1,limited)", "limited");
    // the kernel doesn't wait for the end of the minute, and has still got the definitions
    check("late=8;First(AbsoluteTiming(res=ParallelEvaluate(late)))<30", "True");
    check("res", "{8}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testKernelsOfTwoSessions() {
    check("Length(LaunchKernels(1))", "1");
    check("fs(x_):=x+1;ParallelEvaluate(fs(2))", "{3}");
    final EvalEngine engine = EvalEngine.get();
    try {
      final ExprEvaluator other = new ExprEvaluator(true, (short) 100);
      EvalEngine.set(other.getEvalEngine());
      assertEquals("{fs(2)}", other.eval("ParallelEvaluate(fs(2))").toString());
      assertEquals("{12}", other.eval("fs(x_):=x+10;ParallelEvaluate(fs(2))").toString());
    } finally {
      EvalEngine.set(engine);
    }
    check("ParallelEvaluate(fs(2))", "{3}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInterruptOfAllExpressions() {
    check("ks=LaunchKernels(1);Length(ks)", "1");
    check("TimeConstrained(WaitAll(Table(ParallelSubmit(i=0;While(True,i++)),{3})),1,limited)",
        "limited");
    check("TimeConstrained(ParallelEvaluate(2+3),20,limited)", "{5}");
    check("TimeConstrained(ParallelEvaluate(i=0;While(True,i++),Join(ks,ks)),1,limited)",
        "limited");
    check("TimeConstrained(ParallelEvaluate(3+4),20,limited)", "{7}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInterruptDuringStart() {
    // the kernel still loads when the time limit is reached, and gets the definition nevertheless
    check("early=5;Length(LaunchKernels(1))", "1");
    check("TimeConstrained(ParallelEvaluate(early;i=0;While(True,i++)),0.05,limited)", "limited");
    check("TimeConstrained(ParallelEvaluate(early+1),30,limited)", "{6}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testCloseBusyKernel() throws InterruptedException {
    final Set<ProcessHandle> before =
        ProcessHandle.current().children().collect(Collectors.toSet());
    check("ks=LaunchKernels(1);ParallelEvaluate(1+1)", "{2}");
    final List<ProcessHandle> started = ProcessHandle.current().children()
        .filter(process -> !before.contains(process)).collect(Collectors.toList());
    assertEquals(1, started.size());
    check("TimeConstrained(ParallelEvaluate(AbortProtect(i=0;While(True,i++))),0.5,limited)",
        "limited");
    check("CloseKernels();Kernels()", "{}");
    for (int i = 0; i < 100 && started.get(0).isAlive(); i++) {
      Thread.sleep(100);
    }
    assertEquals(false, started.get(0).isAlive());
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNested() {
    check("Length(LaunchKernels(1))", "1");
    check("ParallelEvaluate({ParallelEvaluate(2+3),ParallelEvaluate(2+3,All,Plus),Kernels()})",
        "{{{5},5,{}}}");
  }
}
