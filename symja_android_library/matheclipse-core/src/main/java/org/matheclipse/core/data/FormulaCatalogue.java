package org.matheclipse.core.data;

import java.util.Set;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The formulas a feature module adds to those <code>FormulaData</code> and
 * <code>FormulaLookup</code> know by themselves.
 */
public interface FormulaCatalogue {

  /** The names of the formulas. */
  Set<String> names();

  /**
   * The equation of a formula between <code>QuantityVariable</code> expressions, or
   * <code>null</code> if there is no formula of this name.
   */
  IAST equation(String name);

  /** Words <code>FormulaLookup</code> finds the formula by besides its name, may be empty. */
  String keywords(String name);

  /** The properties {@link #property(String, String)} has values for. */
  Set<String> properties();

  /** The value of a property, or {@link org.matheclipse.core.expression.F#NIL}. */
  @AllowNIL
  IExpr property(String name, String property);

  /** Install the catalogue. Called from the init class of the module. */
  static void install(FormulaCatalogue catalogue) {
    FormulaCatalogueHolder.instance = catalogue;
  }

  /** @return the installed catalogue, or <code>null</code> */
  static FormulaCatalogue get() {
    return FormulaCatalogueHolder.instance;
  }
}


/** The installed catalogue, or <code>null</code>. */
final class FormulaCatalogueHolder {
  static volatile FormulaCatalogue instance;

  private FormulaCatalogueHolder() {}
}
