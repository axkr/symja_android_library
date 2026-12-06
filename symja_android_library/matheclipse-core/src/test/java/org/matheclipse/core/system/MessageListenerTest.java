package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;

public class MessageListenerTest extends ExprEvaluatorTestCase {
  private static final List<String> UNDERFLOW_LIMIT =
      List.of("General::munfl", "General::munfl", "General::munfl", "General::stop");

  private List<String> notifications(String input, String expected) {
    EvalEngine engine = evaluator.getEvalEngine();
    EvalEngine.MessageListener oldListener = engine.getMessageListener();
    PrintStream oldStream = engine.getErrorPrintStream();
    List<String> messages = new ArrayList<>();
    try (PrintStream stream = new PrintStream(new ByteArrayOutputStream())) {
      engine.setErrorPrintStream(stream);
      engine.setMessageListener((symbol, tag) -> messages.add(symbol + "::" + tag));
      check(input, expected);
    } finally {
      engine.setMessageListener(oldListener);
      engine.setErrorPrintStream(oldStream);
    }
    return messages;
  }

  @Test
  public void underflowNotificationsFollowThePrintingLimit() {
    assertEquals(UNDERFLOW_LIMIT,
        notifications("Total(Table(Exp(-1000.-i),{i,1,20}))", "0.0"));
    assertEquals(List.of("General::munfl"), notifications("Exp(-1001.)", "0.0"));
  }

  @Test
  public void suppressedMessagesStillTriggerCheck() {
    assertEquals(UNDERFLOW_LIMIT,
        notifications("Total(Table(Check(Exp(-1000.-i),1),{i,1,6}))", "6"));
  }

  @Test
  public void quietAndOffSuppressNotifications() {
    assertEquals(List.of(), notifications("Quiet(Exp(-1001.))", "0.0"));
    assertEquals(List.of(), notifications("Quiet(Check(Exp(-1002.),failed))", "failed"));
    assertEquals(List.of(), notifications("Check(Quiet(Exp(-1003.)),failed)", "0.0"));
    try {
      assertEquals(List.of(), notifications("Off(General::munfl);Exp(-1004.)", "0.0"));
    } finally {
      evaluator.eval("On(General::munfl)");
    }
    try {
      // without General::stop nothing stops the messages
      assertEquals(Collections.nCopies(6, "General::munfl"),
          notifications("Off(General::stop);Total(Table(Exp(-1000.-i),{i,1,6}))", "0.0"));
    } finally {
      evaluator.eval("On(General::stop)");
    }
  }

  @Test
  public void messageFunctionNotifies() {
    assertEquals(List.of("g::nope"),
        notifications("g::nope=\"not here: `1`\"; Message(g::nope, 7); 1", "1"));
    // a tag without a text is still a message
    assertEquals(List.of("g::notext"), notifications("Message(g::notext); 2", "2"));
    assertEquals(List.of(), notifications("Quiet(Message(g::nope, 8)); 3", "3"));
    try {
      assertEquals(List.of(), notifications("Off(g::nope); Message(g::nope, 9); 4", "4"));
    } finally {
      evaluator.eval("On(g::nope)");
    }
  }

  @Test
  public void duplicateMessagesNotifyOnlyWhenPrinted() {
    assertEquals(List.of("Part::partw"),
        notifications("Do(Part({1},2),{10})", ""));
  }
}
