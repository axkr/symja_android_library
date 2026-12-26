package org.matheclipse.semantic;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.model.Statement;
import org.eclipse.rdf4j.model.impl.LinkedHashModel;
import org.eclipse.rdf4j.rio.RDFFormat;

/** The graphs this module comes with. */
enum Ontologies {
  /** Physical formulas. */
  FORMULAS("Formulas", "formulas.ttl"),

  /** Functions and their symbols in the OpenMath content dictionaries. */
  FUNCTIONS("Functions", "functions.ttl"),

  /** Physical quantities and their dimensions. */
  QUANTITY_KINDS("QuantityKinds", "quantitykinds.ttl");

  /** The vocabulary of the graphs. */
  static final String NAMESPACE = "https://matheclipse.org/ontology#";

  /** The name in <code>OntologyData</code>. */
  final String title;

  private final String resource;

  private final Lazy<Model> model = new Lazy<>(this::read);

  Ontologies(String title, String resource) {
    this.title = title;
    this.resource = resource;
  }

  static IRI term(String name) {
    return RdfTerms.VALUES.createIRI(NAMESPACE, name);
  }

  /** The graph, read on first use. It must not be changed. */
  Model model() {
    return model.get();
  }

  private Model read() {
    try (InputStream in = Ontologies.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("missing resource " + resource);
      }
      Collection<Statement> statements = RdfGraphs
          .parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), RDFFormat.TURTLE);
      return new LinkedHashModel(statements).unmodifiable();
    } catch (IOException ex) {
      throw new IllegalStateException("cannot read " + resource, ex);
    }
  }
}
