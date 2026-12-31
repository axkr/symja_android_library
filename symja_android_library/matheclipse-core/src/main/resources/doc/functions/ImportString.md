## ImportString

```
ImportString(string, import-format)
```
 
> import the `string` from `import-format`.

**Supported formats:** Base64, ExpressionJSON, FASTA, GenBank, JSON, MMCIF, MTX (Matrix Market), PDB, Table, XML and the picture formats BMP, GIF, JPEG, PNG, TIFF; with the module `matheclipse-semantic` also Turtle, TriG, NTriples, NQuads, RDFXML, JSONLD, SPARQLQuery, OpenMath

The string of a picture format holds one character for each byte of the picture file. `"Base64"` gives an `Image` if the decoded bytes are a picture, otherwise the text.

For the FASTA format `import-format` can be `{"FASTA", element}` with the element `"Accession"`, `"BioSequence"`, `"Data"`, `"Header"`, `"LabeledData"`, `"Length"`, `"Plaintext"` or `"Sequence"`; `"Elements"` gives this list. Without an element the result is the `"Sequence"` element, a list of strings.

The formats PDB and MMCIF give a [BioMolecule](BioMolecule.md), the atoms of a biomolecule in space. Other elements are `"BioSequences"`, `"ChainIDs"`, `"Name"`, `"ResidueAbbreviations"`, `"AtomicSymbols"`, `"AtomCoordinates"` and `"AtomLabels"`.
 
### Examples

Import a string from base 64 format: 

```
>> ImportString("SGVsbG8gd29ybGQ=", "Base64")
Hello world
```

Read a picture from the string of its PNG file:

```
>> ImageDimensions(ImportString(ExportString(Image({{0.0,0.5,1.0},{1.0,0.5,0.0}}), "PNG"), "PNG"))
{3,2}
```

Import biomolecular sequences:

```
>> ImportString(">r1 first\nACGT\n>r2\nGGCC", "FASTA")
{ACGT,GGCC}

>> ImportString(">r1 first\nACGT\n>r2\nGGCC", {"FASTA", "BioSequence"})
{BioSequence[Type: DNA, Content: ACGT (4 letters)],BioSequence[Type: DNA, Content: GGCC (4 letters)]}

>> ImportString(">r1 first\nACGT\n>r2\nGGCC", {"FASTA", "Header"})
{r1 first,r2}
```

### Related terms 
[Export](Export.md), [Import](Import.md), [ExportString](ExportString.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ImportString](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ImportString.java#L33)
