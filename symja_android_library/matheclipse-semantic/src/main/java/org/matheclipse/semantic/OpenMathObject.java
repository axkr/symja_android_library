package org.matheclipse.semantic;

import java.math.BigInteger;
import java.util.List;

/**
 * An OpenMath object, as defined by the OpenMath standard 2.0. Attributions are left out on
 * reading, because they carry no part of the value.
 */
sealed interface OpenMathObject {

  /** The base address of the official content dictionaries. */
  String CD_BASE = "http://www.openmath.org/cd";

  /**
   * The base address of the content dictionary <code>symja</code> with the functions which have no
   * symbol in an official dictionary.
   */
  String SYMJA_CD_BASE = "https://matheclipse.org/cd";

  String SYMJA_CD = "symja";

  /** <code>OMI</code> */
  record Int(BigInteger value) implements OpenMathObject {
  }

  /** <code>OMF</code> */
  record Real(double value) implements OpenMathObject {
  }

  /** <code>OMSTR</code> */
  record Str(String value) implements OpenMathObject {
  }

  /** <code>OMV</code> */
  record Variable(String name) implements OpenMathObject {
  }

  /** <code>OMS</code> */
  record Symbol(String cdBase, String cd, String name) implements OpenMathObject {

    /** The symbol of an official dictionary. */
    static Symbol of(String cd, String name) {
      return new Symbol(cd.equals(SYMJA_CD) ? SYMJA_CD_BASE : CD_BASE, cd, name);
    }

    /** The symbol of an address <code>cdbase/cd#name</code>, or <code>null</code>. */
    static Symbol ofAddress(String address) {
      int hash = address.indexOf('#');
      int slash = address.lastIndexOf('/', hash < 0 ? 0 : hash);
      return slash <= 0 || slash + 1 >= hash || hash + 1 >= address.length() ? null
          : new Symbol(address.substring(0, slash), address.substring(slash + 1, hash),
              address.substring(hash + 1));
    }

    /** The IRI of the symbol. */
    String address() {
      return cdBase + "/" + cd + "#" + name;
    }

    /** <code>cd.name</code> for a symbol of an official dictionary, else its address. */
    String key() {
      return cdBase.equals(CD_BASE) ? cd + "." + name : address();
    }
  }

  /** <code>OMA</code> */
  record Application(OpenMathObject head, List<OpenMathObject> args) implements OpenMathObject {
  }

  /** <code>OMBIND</code> */
  record Binding(OpenMathObject binder, List<String> variables, OpenMathObject body)
      implements OpenMathObject {
  }

  static OpenMathObject apply(OpenMathObject head, OpenMathObject... args) {
    return new Application(head, List.of(args));
  }

  static OpenMathObject apply(String cd, String name, OpenMathObject... args) {
    return apply(Symbol.of(cd, name), args);
  }
}
