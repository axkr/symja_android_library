package org.matheclipse.io.others;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalHistory;
import org.matheclipse.core.expression.F;

public class LastCalculationsHistoryTest {

  @Test
  public void testSystem001() {
    EvalHistory history = new EvalHistory((short) 3);

    assertEquals("NIL", history.getOut(-1).toString());
    assertEquals("NIL", history.getOut(9).toString());
    history.addInOut(F.ZZ(1), F.ZZ(1));
    history.addInOut(F.ZZ(2), F.ZZ(2));
    history.addInOut(F.ZZ(3), F.ZZ(3));

    assertEquals("{Out(1)=1,Out(2)=2,Out(3)=3}", history.definitionOut().toString());
    assertEquals("NIL", history.getIn(0).toString());
    assertEquals("3", history.getIn(-1).toString());
    assertEquals("3", history.getIn(3).toString());
    assertEquals("NIL", history.getIn(4).toString());
    assertEquals("NIL", history.getIn(-4).toString());

    history.addInOut(F.ZZ(4), F.ZZ(4));

    assertEquals("{Out(2)=2,Out(3)=3,Out(4)=4}", history.definitionOut().toString());
    assertEquals("NIL", history.getIn(0).toString());
    assertEquals("4", history.getIn(-1).toString());
    assertEquals("3", history.getIn(3).toString());
    assertEquals("4", history.getIn(4).toString());
    assertEquals("NIL", history.getIn(-4).toString());
  }

  @Test
  public void testSystem002() {
    EvalHistory history = new EvalHistory((short) 10);

    assertEquals(F.NIL, history.getOut(-1));
    assertEquals(F.NIL, history.getOut(9));
    history.addInOut(F.ZZ(1), F.ZZ(1));
    history.addInOut(F.ZZ(2), F.ZZ(2));
    history.addInOut(F.ZZ(3), F.ZZ(3));

    assertEquals(F.NIL, history.getIn(0));
    assertEquals("3", history.getIn(-1).toString());
    assertEquals("3", history.getIn(3).toString());
    assertEquals(F.NIL, history.getIn(12));
    assertEquals(F.NIL, history.getIn(-12));

    assertEquals(F.NIL, history.getOut(0));
    assertEquals("3", history.getOut(-1).toString());
    assertEquals("3", history.getOut(3).toString());
    assertEquals(F.NIL, history.getOut(12));
    assertEquals(F.NIL, history.getOut(-12));

    history.addInOut(F.ZZ(4), F.ZZ(4));
    history.addInOut(F.ZZ(5), F.ZZ(5));
    history.addInOut(F.ZZ(6), F.ZZ(6));
    history.addInOut(F.ZZ(7), F.ZZ(7));
    history.addInOut(F.ZZ(8), F.ZZ(8));
    history.addInOut(F.ZZ(9), F.ZZ(9));
    history.addInOut(F.ZZ(10), F.ZZ(10));

    assertEquals("10", history.getIn(-1).toString());
    assertEquals("10", history.getIn(10).toString());

    assertEquals("10", history.getOut(-1).toString());
    assertEquals("10", history.getOut(10).toString());

    history.addInOut(F.ZZ(11), F.ZZ(11));

    assertEquals("11", history.getIn(-1).toString());
    assertEquals("11", history.getIn(11).toString());
    assertEquals("10", history.getIn(-2).toString());
    assertEquals("10", history.getIn(10).toString());
    assertEquals("7", history.getIn(-5).toString());
    assertEquals("5", history.getIn(5).toString());

    assertEquals("11", history.getOut(-1).toString());
    assertEquals("11", history.getOut(11).toString());
    assertEquals("10", history.getOut(-2).toString());
    assertEquals("10", history.getOut(10).toString());
    assertEquals("7", history.getOut(-5).toString());
    assertEquals("5", history.getOut(5).toString());
    history.addInOut(F.ZZ(12), F.ZZ(12));
    history.addInOut(F.ZZ(13), F.ZZ(13));
    history.addInOut(F.ZZ(14), F.ZZ(14));
    history.addInOut(F.ZZ(15), F.ZZ(15));
    history.addInOut(F.ZZ(16), F.ZZ(16));
    history.addInOut(F.ZZ(17), F.ZZ(17));

    assertEquals("17", history.getIn(-1).toString());
    assertEquals("11", history.getIn(11).toString());

    assertEquals("17", history.getOut(-1).toString());
    assertEquals("11", history.getOut(11).toString());

    history.addInOut(F.ZZ(18), F.ZZ(18));
    history.addInOut(F.ZZ(19), F.ZZ(19));
    history.addInOut(F.ZZ(20), F.ZZ(20));

    assertEquals("20", history.getIn(-1).toString());
    assertEquals("11", history.getIn(11).toString());
    assertEquals(F.NIL, history.getIn(10));

    assertEquals("20", history.getOut(-1).toString());
    assertEquals("11", history.getOut(11).toString());
    assertEquals(F.NIL, history.getOut(10));

    history.addInOut(F.ZZ(21), F.ZZ(21));

    assertEquals("18", history.getIn(-4).toString());
    assertEquals(F.NIL, history.getIn(11));
    assertEquals(F.NIL, history.getIn(10));

    assertEquals("18", history.getOut(-4).toString());
    assertEquals(F.NIL, history.getOut(11));
    assertEquals(F.NIL, history.getOut(10));

    history.addInOut(F.ZZ(22), F.ZZ(22));

    assertEquals(F.NIL, history.getIn(Integer.MAX_VALUE));
    assertEquals(F.NIL, history.getIn(Integer.MIN_VALUE));

    assertEquals(F.NIL, history.getOut(Integer.MAX_VALUE));
    assertEquals(F.NIL, history.getOut(Integer.MIN_VALUE));
  }
}
