package org.matheclipse.compile.typed;

/** Thrown inside the typed compiler if it has no typed code for an expression. */
final class NotCompilableException extends RuntimeException {

  private static final long serialVersionUID = 4185530837469612604L;

  NotCompilableException(String message) {
    super(message, null, false, false);
  }
}
