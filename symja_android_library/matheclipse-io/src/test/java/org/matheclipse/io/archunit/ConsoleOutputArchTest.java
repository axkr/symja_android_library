package org.matheclipse.io.archunit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import java.util.ArrayList;
import java.util.List;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaFieldAccess;
import com.tngtech.archunit.core.domain.JavaFieldAccess.AccessType;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/**
 * The engine writes its output to the streams of the <code>EvalEngine</code> and its messages with
 * <code>Errors</code>, so that a server or a notebook receives them instead of the console of the
 * process.
 */
@ArchTag("slow")
@AnalyzeClasses(packages = "org.matheclipse", importOptions = ImportOption.DoNotIncludeTests.class)
public class ConsoleOutputArchTest {

  private static final String CONFIG = "org.matheclipse.core.basic.Config";

  /**
   * The code units which may use <code>System.out</code> and <code>System.err</code>, as the name of
   * the class, or of the class and the method, and why.
   */
  private static final String[][] PROCESS_STREAM_USERS = { //
      // its constructors and stream getters fall back to the streams of the process
      {"org.matheclipse.core.eval.EvalEngine"},
      // standardOutput() is the standard output of the process, for a kernel link
      {"org.matheclipse.core.expression.data.OutputStreamExpr$StandardOutputStream"},
      // these run while the configuration is read, before an engine or a logger may be used
      {CONFIG, "getVersion"}, //
      {"org.matheclipse.core.basic.MachineProfile", "report"}};

  /**
   * No class in <code>org.matheclipse.core</code> uses <code>System.out</code> or
   * <code>System.err</code>, except the <code>main</code> methods of command line tools and the
   * code units in {@link #PROCESS_STREAM_USERS}. <code>printStackTrace()</code> is called only after reading
   * <code>Config.SHOW_STACKTRACE</code> in the same method, as in
   * <code>if (Config.SHOW_STACKTRACE) { e.printStackTrace(); }</code>; the rule checks that the
   * flag is read in a line before the call.
   */
  @ArchTest
  public static final ArchRule coreDoesNotWriteToTheConsole = classes().that() //
      .resideInAPackage("org.matheclipse.core..") //
      .should(new ArchCondition<JavaClass>(
          "not use the standard streams, and print stack traces only if Config.SHOW_STACKTRACE is set") {
        @Override
        public void check(JavaClass javaClass, ConditionEvents events) {
          for (JavaCodeUnit codeUnit : javaClass.getCodeUnits()) {
            checkCodeUnit(codeUnit, events);
          }
        }
      }) //
      .because("output belongs to the streams of the EvalEngine, and errors to Errors");

  private static void checkCodeUnit(JavaCodeUnit codeUnit, ConditionEvents events) {
    List<Integer> guardLines = new ArrayList<Integer>();
    for (JavaFieldAccess access : codeUnit.getFieldAccesses()) {
      if (access.getAccessType() == AccessType.GET
          && access.getTargetOwner().getName().equals(CONFIG)
          && access.getTarget().getName().equals("SHOW_STACKTRACE")) {
        guardLines.add(access.getLineNumber());
      }
    }
    if (!isMainMethod(codeUnit) && !isProcessStreamUser(codeUnit)) {
      for (JavaFieldAccess access : codeUnit.getFieldAccesses()) {
        if (access.getTargetOwner().isEquivalentTo(System.class)
            && (access.getTarget().getName().equals("out")
                || access.getTarget().getName().equals("err"))) {
          events.add(SimpleConditionEvent.violated(access, access.getDescription()));
        }
      }
    }
    for (JavaMethodCall call : codeUnit.getMethodCallsFromSelf()) {
      if (call.getTarget().getName().equals("printStackTrace")
          && call.getTarget().getRawParameterTypes().isEmpty()
          && call.getTargetOwner().isAssignableTo(Throwable.class)
          && guardLines.stream().noneMatch(line -> line <= call.getLineNumber())) {
        events.add(SimpleConditionEvent.violated(call,
            call.getDescription() + " without reading Config.SHOW_STACKTRACE before"));
      }
    }
  }

  private static boolean isProcessStreamUser(JavaCodeUnit codeUnit) {
    for (String[] user : PROCESS_STREAM_USERS) {
      if (codeUnit.getOwner().getName().equals(user[0])
          && (user.length == 1 || codeUnit.getName().equals(user[1]))) {
        return true;
      }
    }
    return false;
  }

  /** A command line tool owns the console. */
  private static boolean isMainMethod(JavaCodeUnit codeUnit) {
    return codeUnit.getName().equals("main") //
        && codeUnit.getModifiers().contains(JavaModifier.STATIC) //
        && codeUnit.getRawParameterTypes().size() == 1 //
        && codeUnit.getRawParameterTypes().get(0).isEquivalentTo(String[].class);
  }
}
