package org.matheclipse.semantic;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.SKOS;
import org.matheclipse.core.convert.AST2Expr;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.semantic.OpenMathObject.Symbol;

/**
 * The functions of the system and their symbols in the OpenMath content dictionaries, from the
 * graph {@link Ontologies#FUNCTIONS}.
 */
final class SymbolOntology {

  private static final String PRIVATE_PREFIX =
      OpenMathObject.SYMJA_CD_BASE + "/" + OpenMathObject.SYMJA_CD + "#";

  private static final Lazy<SymbolOntology> INSTANCE =
      new Lazy<>(() -> new SymbolOntology(Ontologies.FUNCTIONS.model()));

  private final Map<ISymbol, Symbol> toOpenMath = new HashMap<>();

  private final Map<Symbol, IBuiltInSymbol> fromOpenMath = new HashMap<>();

  private SymbolOntology(Model graph) {
    for (Statement type : graph.filter(null, RDF.TYPE, null)) {
      String address = type.getSubject().stringValue();
      if (!address.startsWith(PRIVATE_PREFIX)) {
        continue;
      }
      IBuiltInSymbol symbol = system(address.substring(PRIVATE_PREFIX.length()));
      if (symbol == null) {
        throw new IllegalStateException("no function for " + address);
      }
      Symbol own = Symbol.ofAddress(address);
      fromOpenMath.put(own, symbol);
      for (Statement match : graph.filter(type.getSubject(), SKOS.EXACT_MATCH, null)) {
        String target = match.getObject().stringValue();
        if (target.startsWith(OpenMathObject.CD_BASE)) {
          Symbol openMath = Symbol.ofAddress(target);
          fromOpenMath.put(openMath, symbol);
          // the first one is written
          toOpenMath.putIfAbsent(symbol, openMath);
        }
      }
    }
  }

  static SymbolOntology get() {
    return INSTANCE.get();
  }

  /** The symbol of the system with exactly this name, or <code>null</code>. */
  private static IBuiltInSymbol system(String name) {
    String key = name.toLowerCase(Locale.ENGLISH);
    ISymbol symbol = Context.PREDEFINED_SYMBOLS_MAP.get(name);
    if (symbol == null) {
      symbol = Context.PREDEFINED_SYMBOLS_MAP.get(key);
    }
    return symbol instanceof IBuiltInSymbol
        && name.equals(AST2Expr.PREDEFINED_SYMBOLS_MAP.getOrDefault(key, name))
            ? (IBuiltInSymbol) symbol
            : null;
  }

  private static String name(IBuiltInSymbol symbol) {
    // the symbol itself may have its name in lower case
    String name = symbol.getSymbolName();
    return AST2Expr.PREDEFINED_SYMBOLS_MAP.getOrDefault(name.toLowerCase(Locale.ENGLISH), name);
  }

  /** The OpenMath symbol of a function, one of the dictionary of Symja if no other has it. */
  Symbol openMath(IBuiltInSymbol symbol) {
    Symbol openMath = toOpenMath.get(symbol);
    return openMath != null ? openMath
        : Symbol.of(OpenMathObject.SYMJA_CD, name(symbol));
  }

  /**
   * The function for an OpenMath symbol, or <code>null</code>.
   *
   * <p>
   * An object is data from elsewhere, and its expression is evaluated. A function without an entry
   * in the graph is therefore only taken for a mathematical function or a constant, and not for
   * one which reads files or defines values.
   */
  ISymbol symbol(Symbol openMath) {
    IBuiltInSymbol symbol = fromOpenMath.get(openMath);
    if (symbol != null) {
      return symbol;
    }
    if (openMath.address().startsWith(PRIVATE_PREFIX)) {
      symbol = system(openMath.name());
      if (symbol != null
          && (symbol.hasNumericFunctionAttribute() || symbol.isConstantAttribute())) {
        return symbol;
      }
    }
    return null;
  }
}
