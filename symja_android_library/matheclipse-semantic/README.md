# matheclipse-semantic

RDF graphs, SPARQL, OpenMath and open ontologies for Symja. The module depends on `matheclipse-core` and on
[Eclipse RDF4J](https://rdf4j.org/) 5. `SemanticInit.init()` registers the functions, the formats and the
formula catalogue; `IOInit.init()` in `matheclipse-io` calls it. The browser notebook (`matheclipse-web`) is built
without this module.

## What exists

| Part | Functions |
| --- | --- |
| Formats of `Import`, `Export`, `ImportString`, `ExportString` | `"Turtle"`, `"TriG"`, `"NTriples"`, `"NQuads"`, `"RDFXML"` (also OWL files), `"JSONLD"`, `"SPARQLQuery"`, `"SPARQLUpdate"` (import only), `"OpenMath"` (XML; `ExportString` also takes `"Syntax"->"Popcorn"`) |
| Queries in `` GraphStore` `` | `SPARQLSelect`, `SPARQLAsk`, `SPARQLConstruct`, `SPARQLQuery`, `SPARQLAggregate`, `SPARQLDistinct`, `SPARQLLimit`, `SPARQLOrderBy`, `SPARQLProject`, `SPARQLExecute` |
| Updates in `` GraphStore` `` | `SPARQLInsertData`, `SPARQLDeleteData`, `SPARQLInsert`, `SPARQLDelete`, `SPARQLDeleteInsert`, `SPARQLClear`, `SPARQLUpdate` |
| `` Semantic` `` | `OntologyData`, `OpenMathSymbol`, `MergeStores`, `IsomorphicStoreQ` |
| System | `FormulaData` and `FormulaLookup` with 51 formulas instead of the 11 of `matheclipse-core` |

```
Needs("GraphStore`")
trees = ImportString("@prefix ex: <http://ex.org/> . ex:oak ex:height 30 . ex:elm ex:height 25 .", "Turtle")
trees // SPARQLSelect(RDFTriple(SPARQLVariable("t"), URL("http://ex.org/height"), SPARQLVariable("h")) /; SPARQLVariable("h")>28 -> "h")
trees // SPARQLQuery("SELECT (SUM(?h) AS ?sum) { ?t <http://ex.org/height> ?h }")

ExportString(Sin(x)/2, "OpenMath", "Syntax"->"Popcorn")
FormulaData("HookesLaw", {"F"->Quantity(2, "Newtons"), "x"->Quantity(4, "Centimeters")})
```

The functions of `` GraphStore` `` and `` Semantic` `` have no entries in the symbol tables of
`matheclipse-core`. Before `Needs` they are only known with their context.

## The ontologies

`OntologyData("Formulas")`, `OntologyData("QuantityKinds")` and `OntologyData("Functions")` give the graphs of
the module as an `RDFStore`, so they can be queried. They are Turtle files in
`src/main/resources/org/matheclipse/semantic`:

- `formulas.ttl`: physical formulas. An equation is an OpenMath object, its variables are linked to the
  quantities of the next file, the formula to its item in Wikidata. To add a formula, add it to this file;
  `OntologyTest` checks the dimensions of both sides.
- `quantitykinds.ttl`: the physical quantities of Symja with their dimensions and the same quantities in
  QUDT and Wikidata. Written by `tools/generate_quantitykinds.py`.
- `functions.ttl`: the functions of Symja with their symbols in the OpenMath content dictionaries, their
  items in Wikidata and their sections in the DLMF.

The addresses which start with `https://matheclipse.org/ontology` and `https://matheclipse.org/cd` are names.
Nothing is published there yet.

## The classes

- `RdfTerms`, `RdfGraphs`: nodes and graphs between Symja expressions and RDF4J, and the formats.
- `SparqlWriter`, `SelectQuery`: SPARQL text from the functions of `` GraphStore` ``. All queries run as text.
- `SparqlEngine`: queries, updates and entailment in a store in the main memory. `LateErrorStrategyFactory`
  and `CurrentGraphs` correct RDF4J: an error in a constant such as `1/0`, and graphs which an update creates.
- `SparqlEndpoint`: queries of an endpoint on the internet, through `WebFetch` of the core.
- `OpenMathObject`, `OpenMathXml`, `Popcorn`, `OpenMathTerms`: OpenMath objects, their two texts, and the
  conversion from and to expressions. `SymbolOntology` finds the symbol of a function.
- `Ontologies`, `FormulaOntology`: the graphs, and the implementation of `FormulaCatalogue`.

## Untrusted input

- `SERVICE`, `LOAD` and `SPARQLExecute` need a session which may use the network (`FileSandbox`).
- A context of JSON-LD on another computer, an external XML entity and an external OpenMath reference are never
  loaded.
- A variable of an OpenMath object is always a symbol in `` Global` ``. A symbol of the dictionary `symja` is
  only accepted for a mathematical function; everything else becomes `URL(address)[arguments]`.
- A query stops at the time limit of the session.

## Limits

- A list which the graph of a JSON-LD text refers to from another graph is not written correctly by the
  library. Use `"TriG"` for such stores.
- A number is stored as its value: `"01"^^xsd:integer` is `1`, and `1.50` is `1.5`. An `xsd:decimal` is a
  number with a precision of at least 18 digits, a machine number is an `xsd:double`.
- `Export` writes a string to a file for a graph (`.ttl`, `.nt`, `.rdf`, ...) as it is.
- An OpenMath variable has no context, so `ExportString` refuses a symbol outside of `` Global` ``.
- RDF4J takes the graph of `GRAPH ?g { ... }` only from triple patterns, not from `VALUES`, an empty pattern or
  a subquery inside of it. `HAVING` takes one condition. `xsd:boolean` of a double is always false.
- The Turtle reader of RDF4J accepts some malformed escapes.

`W3cRdfTest` in the SymjaTests repository runs the test suites of the W3C and lists every deviation.

## Not done

- `MathematicalFunctionData` needs a new symbol in the tables of the core. Its data can come from
  `functions.ttl`.
- Rules generated from the properties in the content dictionaries.
- A choice of the solver by an ontology of algorithms.
- RDF-star (quoted triples).

## Tests

```bash
mvn -o test -pl matheclipse-semantic -am -Dtest='RdfStoreTest,SparqlTest,OpenMathTest,OntologyTest' -Dsurefire.failIfNoSpecifiedTests=false
```

The large end-to-end tests are in the SymjaTests repository, package `org.matheclipse.junit.semantic`:
`W3cRdfTest` (1990 tests of the W3C), `OpenMathDictionariesTest` (345 objects of the official content
dictionaries) and `QudtTest` (conversion factors of the QUDT units). Each one needs a checkout of the data,
see the comment of the class.
