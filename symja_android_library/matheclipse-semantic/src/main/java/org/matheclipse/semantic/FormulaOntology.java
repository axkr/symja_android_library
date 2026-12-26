package org.matheclipse.semantic;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Resource;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.util.Models;
import org.eclipse.rdf4j.model.vocabulary.DCTERMS;
import org.eclipse.rdf4j.model.vocabulary.RDF;
import org.eclipse.rdf4j.model.vocabulary.RDFS;
import org.eclipse.rdf4j.model.vocabulary.SKOS;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.data.FormulaCatalogue;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/** The formulas of the graph {@link Ontologies#FORMULAS} for <code>FormulaData</code>. */
final class FormulaOntology implements FormulaCatalogue {

  private static final String WIKIDATA = "http://www.wikidata.org/entity/";

  private static final Set<String> PROPERTIES = Set.of("Description", "ExternalIdentifiers",
      "Name", "OpenMath", "QuantityVariableDescriptions", "Subject");

  /** The graph and the names of its formulas, read when the first formula is needed. */
  private static final Lazy<Formulas> FORMULAS = new Lazy<>(Formulas::new);

  private static final Map<String, IAST> EQUATIONS = new HashMap<>();

  private static final class Formulas {
    final Model graph = Ontologies.FORMULAS.model();

    final Map<String, IRI> byName =
        graph.filter(null, RDF.TYPE, Ontologies.term("Formula")).subjects().stream()
            .map(IRI.class::cast)
            .collect(Collectors.toMap(IRI::getLocalName, x -> x, (a, b) -> a, TreeMap::new));
  }

  @Override
  public Set<String> names() {
    return FORMULAS.get().byName.keySet();
  }

  @Override
  public IAST equation(String name) {
    IRI formula = FORMULAS.get().byName.get(name);
    if (formula == null) {
      return null;
    }
    synchronized (EQUATIONS) {
      return EQUATIONS.computeIfAbsent(name, x -> buildEquation(formula));
    }
  }

  private static IAST buildEquation(IRI formula) {
    Map<String, IExpr> variables = new HashMap<>();
    for (Resource variable : variables(formula)) {
      String identifier = string(variable, Ontologies.term("identifier"));
      IRI quantity =
          Models.objectIRI(FORMULAS.get().graph.filter(variable, Ontologies.term("quantity"), null))
              .orElseThrow();
      variables.put(identifier, F.binaryAST2(S.QuantityVariable, F.stringx(identifier),
          F.stringx(quantity.getLocalName())));
    }
    OpenMathObject object = object(formula);
    return (IAST) OpenMathTerms.toExpr(object, variables, EvalEngine.get());
  }

  private static OpenMathObject object(IRI formula) {
    try {
      return Popcorn.read(string(formula, Ontologies.term("equation")));
    } catch (IOException ex) {
      throw new IllegalStateException(formula + ": " + ex.getMessage(), ex);
    }
  }

  private static List<Resource> variables(IRI formula) {
    return FORMULAS.get().graph.filter(formula, Ontologies.term("variable"), null).objects()
        .stream()
        .map(Resource.class::cast).collect(Collectors.toList());
  }

  private static String string(Resource subject, IRI predicate) {
    Optional<Literal> literal =
        Models.objectLiteral(FORMULAS.get().graph.filter(subject, predicate, null));
    return literal.map(Value::stringValue).orElse("");
  }

  @Override
  public String keywords(String name) {
    IRI formula = FORMULAS.get().byName.get(name);
    return formula == null ? ""
        : string(formula, RDFS.LABEL) + ' ' + string(formula, DCTERMS.SUBJECT);
  }

  @Override
  public Set<String> properties() {
    return PROPERTIES;
  }

  @Override
  public @AllowNIL IExpr property(String name, String property) {
    IRI formula = FORMULAS.get().byName.get(name);
    if (formula == null) {
      return F.NIL;
    }
    switch (property) {
      case "Name":
        return F.stringx(string(formula, RDFS.LABEL));
      case "Description":
        return F.stringx(string(formula, RDFS.COMMENT));
      case "Subject":
        return F.stringx(string(formula, DCTERMS.SUBJECT));
      case "OpenMath":
        return F.stringx(OpenMathXml.write(object(formula)));
      case "QuantityVariableDescriptions": {
        IASTAppendable rules = F.ListAlloc();
        for (Resource variable : variables(formula)) {
          rules.append(F.Rule(F.stringx(string(variable, Ontologies.term("identifier"))),
              F.stringx(string(variable, RDFS.LABEL))));
        }
        return F.assoc(rules);
      }
      case "ExternalIdentifiers": {
        IASTAppendable identifiers = F.ListAlloc();
        for (Value item : FORMULAS.get().graph.filter(formula, SKOS.EXACT_MATCH, null).objects()) {
          if (item.stringValue().startsWith(WIKIDATA)) {
            identifiers.append(F.binaryAST2(S.ExternalIdentifier, F.stringx("WikidataID"),
                F.stringx(item.stringValue().substring(WIKIDATA.length()))));
          }
        }
        return identifiers;
      }
      default:
        return F.NIL;
    }
  }
}
