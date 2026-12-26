package org.matheclipse.semantic;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/** An input a function of this module can't work with, and the message which says so. */
final class SemanticException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  private final String tag;

  private final transient IExpr argument;

  /**
   * @param tag the name of a general message with one argument
   * @param argument the argument of the message
   */
  SemanticException(String tag, IExpr argument) {
    super(tag, null, false, false);
    this.tag = tag;
    this.argument = argument;
  }

  SemanticException(String tag, String argument) {
    this(tag, F.stringx(argument));
  }

  /** <code>`1` is not a valid node of an RDF graph.</code> */
  static SemanticException node(IExpr expr) {
    return new SemanticException("rdfnode", expr);
  }

  /** <code>`1` has no SPARQL form.</code> */
  static SemanticException form(IExpr expr) {
    return new SemanticException("sparqlform", expr);
  }

  /** Print the message for <code>symbol</code>. */
  @AllowNIL
  IExpr print(ISymbol symbol, EvalEngine engine) {
    return Errors.printMessage(symbol, tag, F.list(argument), engine);
  }

  @Override
  public String getMessage() {
    return argument.isString() ? argument.toString() : tag + ": " + argument;
  }
}
