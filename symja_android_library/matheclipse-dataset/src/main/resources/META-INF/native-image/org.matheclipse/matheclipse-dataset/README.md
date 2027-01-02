# GraalVM reachability metadata for matheclipse-dataset

## resources

* **`org/matheclipse/dataset/geo/*.tsv.gz`** - the country and city tables of `CountryData` and
  `CityData`. `CountryTable` opens them by a computed name, which native-image can't discover.
* **`*.xsb`** - the compiled schemas XMLBeans loads by name when Apache POI opens or
  creates an XLSX workbook.

## reflection

* **The XMLBeans classes of a workbook.** XMLBeans creates every element of a workbook by
  reflection: the constructor `(SchemaType)` of the `...Impl` classes, the field `table` of the
  `$Enum` classes and the field `typeSystem` of the `TypeSystemHolder` classes. All of these
  classes in `poi-ooxml-lite` are listed, also those of the drawing packages: a workbook saved by
  Excel contains a theme, which POI reads as soon as it opens the file.

  The class names can change with a new version of POI. If `Import["file.xlsx"]` fails in a native
  image after an upgrade, list the classes of `poi-ooxml-lite` again.

## native-image.properties

* **`-H:+AddAllCharsets`** - POI asks for the charset `CP1252` as soon as it opens a file. Without
  this option an image built on macOS or Linux lacks it, and opening a workbook ends with an
  `UnsupportedCharsetException`.
