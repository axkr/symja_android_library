## Export

```
Export("path-to-filename", expression, "WXF")
```
 
> if the file system is enabled, export the `expression` in WXF format to the "path-to-filename" file.
 

```
Export("path-to-filename", expression, "Table")
```
 
> if the file system is enabled, export the `expression` in table format to the "path-to-filename" file.

```
Export("path-to-filename", table, "CSV")

or

Export("path-to-filename", table, "TSV")
```

> if the file system is enabled, export a `Dataset` or a list of rows to the "path-to-filename" file, with cells separated by commas or tabs.

```
Export("path-to-filename", table, "XLSX")
```

> if the file system is enabled, export a `Dataset`, a list of associations or a list of rows as an Excel workbook with one sheet. The columns of a `Dataset` or of associations are written below a row with their names. Real numbers, strings, `True`, `False` and dates since 1900 become cells of the same kind, a missing value is an empty cell and every other expression is written as text. An integer above `2^53` is written as text, because a cell can't hold all of its digits.

```
Export("path-to-filename", graph, "GraphML")

or

Export("path-to-filename", graph, "DOT")
```
 
> if the file system is enabled, export the `graph` in `GraphML` or `DOT` format to the "path-to-filename" file.

```
Export("path-to-filename.mo", model, "MO")
```

> if the file system is enabled, export the Modelica source code of a [SystemModel](SystemModel.md). A model whose name was generated gets the name of the file. A string is written as it is.

```
Export("path-to-filename", biomolecule, "PDB")

or

Export("path-to-filename", biomolecule, "MMCIF")
```

> if the file system is enabled, export a [BioMolecule](BioMolecule.md), or a string with the text of the file, in the PDB or mmCIF format. Files with the extensions `pdb`, `ent`, `mmcif` and `cif` are recognized without the format.

### Examples

Export a graph: 

```
>> Export("dotgraph.dot", Graph({1 -> 2, 2 -> 3, 3 -> 1}))
dotgraph.dot
```

### Related terms 
[BinaryDeserialize](BinaryDeserialize.md), [BinarySerialize](BinarySerialize.md), [ByteArray](ByteArray.md), [ByteArrayQ](ByteArrayQ.md), [Import](Import.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Export](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Export.java#L46)
