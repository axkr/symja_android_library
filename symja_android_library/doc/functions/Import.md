## Import

```
Import("path-to-filename", "WXF")
```
 
> if the file system is enabled, import an expression in WXF format from the "path-to-filename" file.


``` 
Import("path-to-filename", "Table")
```
 
> if the file system is enabled, import an expression in table format from the "path-to-filename" file. The cells of a row are separated by tabs, as `Export` writes them, or by commas if more lines use commas than tabs. A comma or tab inside the brackets of a cell, like in `f(a,b)`, belongs to the cell. Blank lines are skipped.


``` 
Import("path-to-filename", "GraphML")

or

Import("path-to-filename", "DOT")
```
 
> if the file system is enabled, import a graph in `GraphML` or `DOT` format from the "path-to-filename" file.


``` 
Import("path-to-filename", "MAT")

or

Import("path-to-filename", {"MAT", element})

or

Import("path-to-filename.mat", element)
```
 
> if the file system is enabled, import the numeric and logical arrays of a MATLAB `.mat` file (MAT 5 format). Without an element the result is the array if the file holds one, otherwise the list of all arrays in file order, so a file with one three-dimensional array and a file with several matrices can give results of the same structure. The element `"Data"` always gives the list of arrays, `"Labels"` the list of variable names and `"LabeledData"` a list of rules `"name" -> array`. Character arrays, structs and cells are skipped. A file that is not a MAT 5 file gives `$Failed`.

```
Import("path-to-filename", "FASTA")

or

Import("path-to-filename", {"FASTA", element})
```

> if the file system is enabled, import the biomolecular sequences of a FASTA file as a list of strings, or another element of them like `"BioSequence"` or `"Header"` as in [ImportString](ImportString.md).

```
Import("path-to-filename", "PDB")

or

Import("path-to-filename", "MMCIF")
```

> if the file system is enabled, import the structure of a biomolecule as a [BioMolecule](BioMolecule.md). Files with the extensions `pdb`, `ent`, `mmcif` and `cif` are recognized without the format. A CIF file without a biomolecule, for example of a small crystal, is imported as a string.


### Examples

Import a graph: 

```
>> Export("dotgraph.graphml", Graph({1 -> 2, 2 -> 3, 3 -> 1}), "GraphML")
dotgraph.graphml

>> Import("dotgraph.graphml", "GraphML")
Graph({1,2,3},{1->2,2->3,3->1})
```

### Related terms 
[BinaryDeserialize](BinaryDeserialize.md), [BinarySerialize](BinarySerialize.md), [ByteArray](ByteArray.md), [ByteArrayQ](ByteArrayQ.md), [Export](Export.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Import](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-io/src/main/java/org/matheclipse/io/builtin/Import.java#L50)
