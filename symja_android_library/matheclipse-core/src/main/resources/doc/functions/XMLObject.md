## XMLObject

```
XMLObject("Document")[prolog, root, epilog]
XMLObject("Declaration")["Version" -> v, ...]
XMLObject("Comment")[text]
XMLObject("ProcessingInstruction")[target, data]
XMLObject("Doctype")[name, "InternalSubset" -> text]
```

> is the symbolic form of the parts of an XML document which are not elements. `ImportString(text, "XML")` and `Import("file.xml")` return an `XMLObject("Document")`; text which is not well formed XML gives `$Failed`. Comments and processing instructions are kept before and after the root element. Entities declared in the document are expanded; external entities and external DTDs are not read.

`XMLObject` has no evaluation of its own.

### Examples

```
>> ImportString("<?xml version=\"1.0\"?><z><!-- note --><![CDATA[a&b]]></z>", "XML")
XMLObject(Document)[{XMLObject(Declaration)[Version->1.0]},XMLElement(z,{},{a&b}),{}]

>> ImportString("<!-- before --><r>  one   two  </r><!-- after -->", "XML")
XMLObject(Document)[{XMLObject(Comment)[ before ]},XMLElement(r,{},{one two}),{XMLObject(Comment)[ after ]}]
```

### Related terms 
[XMLElement](XMLElement.md), [ImportString](ImportString.md), [Import](Import.md)
