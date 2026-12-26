package org.matheclipse.semantic;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.eclipse.rdf4j.common.exception.RDF4JException;
import org.eclipse.rdf4j.model.Model;
import org.eclipse.rdf4j.rio.RDFFormat;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.data.FormulaCatalogue;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.io.Extension;
import org.matheclipse.core.io.SemanticFormat;

/**
 * Initializes the <code>matheclipse-semantic</code> module: registers the functions of the contexts
 * <code>GraphStore`</code> and <code>Semantic`</code>, and installs the RDF and OpenMath formats
 * and the formula ontology. Call {@link #init()} once after <code>F.initSymja()</code>;
 * <code>org.matheclipse.io.IOInit</code> does so for the servlets and the consoles.
 */
public final class SemanticInit {

  public static void init() {
    GraphStore.initialize();
    SemanticFunctions.initialize();
    SemanticFormat.install(new Formats());
    FormulaCatalogue.install(new FormulaOntology());
  }

  private static final class Formats implements SemanticFormat {
    /** A declaration, a comment, or an element of OpenMath with or without a prefix. */
    private static final Pattern XML_START = Pattern.compile("<([?!]|(\\w+:)?OM)");

    @Override
    public @AllowNIL IExpr importText(String source, Extension format, EvalEngine engine)
        throws IOException {
      // some editors write a mark for the byte order, which is no part of the text
      String text = source.startsWith("\uFEFF") ? source.substring(1) : source;
      try {
        switch (format) {
          case SPARQLQUERY:
            SparqlEngine.checkSyntax(text);
            return F.unaryAST1(SparqlEndpoint.kind(text) == null ? GraphStore.SPARQLUpdate
                : GraphStore.SPARQLQuery, F.stringx(text));
          case OPENMATH: {
            String object = text.strip();
            return OpenMathTerms.toExpr(
                XML_START.matcher(object).lookingAt() ? OpenMathXml.read(object)
                    : Popcorn.read(object),
                engine);
          }
          default:
            RDFFormat rdfFormat = rdfFormat(format);
            return rdfFormat == null ? F.NIL
                : RdfGraphs.fromModel(RdfGraphs.parse(text, rdfFormat));
        }
      } catch (SemanticException ex) {
        throw new IOException(ex.getMessage(), ex);
      }
    }

    @Override
    public String exportText(IExpr expr, Extension format, IAST optionList, EvalEngine engine) {
      IASTAppendable options = F.ListAlloc();
      optionList.forEach((IExpr option) -> options.appendArgs(option.makeList()));
      try {
        if (format == Extension.SPARQLQUERY) {
          return GraphStore.text(expr);
        }
        if (format == Extension.OPENMATH) {
          OpenMathObject object = OpenMathTerms.toObject(expr);
          return isPopcorn(options) ? Popcorn.write(object) : OpenMathXml.write(object);
        }
        RDFFormat rdfFormat = rdfFormat(format);
        if (rdfFormat == null || !RdfGraphs.isStore(expr)) {
          return null;
        }
        Model model = RdfGraphs.toModel(expr);
        if (!rdfFormat.supportsContexts() && model.contexts().stream().anyMatch(Objects::nonNull)) {
          return null;
        }
        return RdfGraphs.write(model, rdfFormat, prefixes(options));
      } catch (SemanticException ex) {
        ex.print(S.ExportString, engine);
        return null;
      } catch (RDF4JException ex) {
        // The graph cannot be written: `1`
        Errors.printMessage(S.ExportString, "rdfwrite",
            F.list(F.stringx(String.valueOf(ex.getMessage()))), engine);
        return null;
      }
    }

    /** The option <code>"Syntax" -&gt; "Popcorn"</code> instead of <code>"XML"</code>. */
    private static boolean isPopcorn(IAST options) {
      for (IExpr option : options) {
        if (option.isRuleAST() && option.first().isString("Syntax")) {
          if (option.second().isString("Popcorn")) {
            return true;
          }
          if (!option.second().isString("XML")) {
            throw new SemanticException("omform", option);
          }
        }
      }
      return false;
    }

    private static RDFFormat rdfFormat(Extension format) {
      switch (format) {
        case JSONLD:
          return RDFFormat.JSONLD;
        case NQUADS:
          return RDFFormat.NQUADS;
        case NTRIPLES:
          return RDFFormat.NTRIPLES;
        case RDFXML:
          return RDFFormat.RDFXML;
        case TRIG:
          return RDFFormat.TRIG;
        case TURTLE:
          return RDFFormat.TURTLE;
        default:
          return null;
      }
    }

    /** The option <code>"Prefixes" -&gt; &lt;|"name" -&gt; "iri", ...|&gt;</code>. */
    private static Map<String, String> prefixes(IAST options) {
      Map<String, String> prefixes = new LinkedHashMap<>();
      for (IExpr option : options) {
        if (option.isRuleAST() && option.first().isString("Prefixes")) {
          for (IExpr rule : RdfTerms.rules(option.second()).orElse(F.CEmptyList)) {
            IExpr iri = rule.second();
            prefixes.put(rule.first().toString(),
                RdfTerms.toValue(iri.isString() ? F.unaryAST1(S.URL, iri) : iri).stringValue());
          }
        }
      }
      return prefixes;
    }
  }

  private SemanticInit() {}
}
