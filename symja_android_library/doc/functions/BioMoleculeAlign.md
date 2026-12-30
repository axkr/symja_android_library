## BioMoleculeAlign

```
BioMoleculeAlign(ref, biomolecule)
```

> moves the structure `biomolecule` in space so that its polymer chains lie as well as possible on the chains of the structure `ref`.

```
BioMoleculeAlign(ref, biomolecule, {r1, r2, ...} -> {b1, b2, ...})
```

> aligns the chain `b1` with the chain `r1` of the reference, `b2` with `r2` and so on. With `Automatic` the chains are chosen by their shape and position.

```
BioMoleculeAlign(ref, biomolecule, mapping, "prop")
```

> gives a property of the alignment: `"BioMolecule"` (the moved structure, the default), `"Transformation"` (a `TransformationFunction`), `"RMSError"` (of the aligned residues), `"TMScore"`, `"AlignedResidueCount"`, `"SequenceIdentity"` or `"SequenceCharacterAlignment"`. `All` gives an association with all of them.

The alignment looks only at the positions of the residues, not at their names, with the method of TM-align. The TM-score is between `0` and `1`; it is divided by the number of residues of the reference, so it changes if the two arguments are exchanged. Structures with the same fold usually have a score above `0.5`.

In the `"SequenceCharacterAlignment"` a `:` stands between residues with a distance below 5 angstroms, and a `.` between the other aligned ones.

See:
* [Wikipedia - Structural alignment](https://en.wikipedia.org/wiki/Structural_alignment)
* [Wikipedia - Template modeling score](https://en.wikipedia.org/wiki/Template_modeling_score)

The function is part of the `matheclipse-bio` module.

### Examples

```
>> h = BioMolecule(File("4hhb.cif"));

>> BioMoleculeAlign(h, h, "A" -> "B", "AlignedResidueCount")
139
```

### Related terms
[BioMolecule](BioMolecule.md), [BioMoleculeQ](BioMoleculeQ.md), [BioMoleculeValue](BioMoleculeValue.md), [SequenceAlignment](SequenceAlignment.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BioMoleculeAlign](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-bio/src/main/java/org/matheclipse/bio/builtin/BioMoleculeFunctions.java#L723)
