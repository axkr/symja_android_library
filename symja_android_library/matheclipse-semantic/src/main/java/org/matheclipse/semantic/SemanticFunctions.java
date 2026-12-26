package org.matheclipse.semantic;

import java.util.EnumMap;
import java.util.Map;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.Context;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.io.paclet.PackageResolver;
import org.matheclipse.semantic.OpenMathObject.Symbol;

/** The functions of the context <code>Semantic`</code>. */
final class SemanticFunctions {

  private static final Context CONTEXT = new Context("Semantic`");

  private SemanticFunctions() {}

  static void initialize() {
    GraphStore.define(CONTEXT, "IsomorphicStoreQ", new IsomorphicStoreQ());
    GraphStore.define(CONTEXT, "MergeStores", new MergeStores());
    GraphStore.define(CONTEXT, "OntologyData", new OntologyData());
    GraphStore.define(CONTEXT, "OpenMathSymbol", new OpenMathSymbol());
    PackageResolver.registerBuiltinPackage(CONTEXT.completeContextName());
  }

  /**
   * <code>OntologyData()</code> gives the names of the graphs of this module,
   * <code>OntologyData(name)</code> the graph as an <code>RDFStore</code>.
   */
  private static final class OntologyData extends SemanticFunction {
    private static final Map<Ontologies, IExpr> STORES = new EnumMap<>(Ontologies.class);

    OntologyData() {
      super(0, 1);
    }

    @Override
    protected @AllowNIL IExpr evaluateArgs(IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        IASTAppendable names = F.ListAlloc(Ontologies.values().length);
        for (Ontologies ontology : Ontologies.values()) {
          names.append(F.stringx(ontology.title));
        }
        return names;
      }
      for (Ontologies ontology : Ontologies.values()) {
        if (ast.arg1().isString(ontology.title)) {
          synchronized (STORES) {
            return STORES.computeIfAbsent(ontology, x -> RdfGraphs.fromModel(x.model()));
          }
        }
      }
      return F.NIL;
    }
  }

  /**
   * <code>OpenMathSymbol(f)</code> gives the address of a function in the OpenMath content
   * dictionaries, <code>OpenMathSymbol(URL(address))</code> the function.
   */
  private static final class OpenMathSymbol extends SemanticFunction {
    OpenMathSymbol() {
      super(1, 1);
    }

    @Override
    protected @AllowNIL IExpr evaluateArgs(IAST ast, EvalEngine engine) {
      IExpr arg = ast.arg1();
      if (arg.isBuiltInSymbol() && ((IBuiltInSymbol) arg).getContext().isSystem()) {
        return RdfTerms.url(SymbolOntology.get().openMath((IBuiltInSymbol) arg).address());
      }
      if (RdfTerms.isURL(arg)) {
        Symbol symbol = Symbol.ofAddress(arg.first().toString());
        IExpr function = symbol == null ? null : SymbolOntology.get().symbol(symbol);
        return function == null ? F.NIL : function;
      }
      return F.NIL;
    }
  }

  /** Are two graphs the same apart from the names of their blank nodes? */
  private static final class IsomorphicStoreQ extends SemanticFunction {
    IsomorphicStoreQ() {
      super(2, 2);
    }

    @Override
    protected IExpr evaluateArgs(IAST ast, EvalEngine engine) {
      return F.booleSymbol(GraphIsomorphism.isIsomorphic(RdfGraphs.toModel(ast.arg1()),
          RdfGraphs.toModel(ast.arg2()), engine));
    }
  }

  /**
   * The union of graphs. The blank nodes of different graphs stay different, also those with the
   * same name.
   */
  private static final class MergeStores extends SemanticFunction {
    MergeStores() {
      super(1, Integer.MAX_VALUE);
    }

    @Override
    protected IExpr evaluateArgs(IAST ast, EvalEngine engine) {
      Model merged = new LinkedHashModel();
      for (int i = 1; i < ast.size(); i++) {
        merged.addAll(RdfGraphs.disjoint(RdfGraphs.toModel(ast.get(i)), merged));
      }
      return RdfGraphs.fromModel(merged);
    }
  }
}
