## ExportString

```
ExportString(string, export-format)
```
 
> export the `string` in `export-format`.
 
**Supported formats:** Base64, ExpressionJSON, FASTA, JSON, MMCIF, MTX (Matrix Market), PDB, Table and the picture formats BMP, GIF, JPEG, PNG, TIFF; with the module `matheclipse-semantic` also Turtle, TriG, NTriples, NQuads, RDFXML, JSONLD, SPARQLQuery, OpenMath

The string of a picture format holds one character for each byte of the picture file.

The formats PDB and MMCIF write a [BioMolecule](BioMolecule.md).

### Examples

Export a string in base 64 format:

```
>> ExportString("Hello world", "Base64")
SGVsbG8gd29ybGQ=

>> ExportString({2.1+I*3.4}, "ExpressionJSON") 
["List",["Complex",2.1,3.4]]
```

The first characters of a PNG file:

```
>> ToCharacterCode(StringTake(ExportString(Image({{0.0,0.5},{1.0,0.5}}), "PNG"), 4))
{137,80,78,71}
```

### Related terms 
[Export](Export.md), [Import](Import.md), [ImportString](ImportString.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ExportString](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/ExportString.java#L37)
