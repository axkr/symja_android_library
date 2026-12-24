package org.matheclipse.core.eval.exception;

public class AbortException extends FlowControlException {

  private static final long serialVersionUID = 7641731563890805624L;

  /** Ends an evaluation which cannot go on, such as one of malformed data or of an internal error. */
  public static final AbortException ABORTED = new AbortException(false);

  /** Ends an evaluation because <code>Abort()</code> or the user asked for it. */
  public static final AbortException REQUESTED = new AbortException(true);

  private final boolean requested;

  public AbortException() {
    this(false);
  }

  private AbortException(boolean requested) {
    this.requested = requested;
  }

  /** Whether <code>Abort()</code> or the user asked for the abort, so that no step may take it. */
  public boolean isRequested() {
    return requested;
  }
}
