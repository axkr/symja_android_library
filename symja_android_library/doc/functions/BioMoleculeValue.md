## BioMoleculeValue

```
BioMoleculeValue(biomolecule, "prop")
```

> gives the property `"prop"` of the first model of the structure `biomolecule`.

```
BioMoleculeValue(biomolecule[part], "prop")
```

> gives the property of a part. `part` is an association with some of the keys `"Model"` (a number), `"Chains"` (an id or a list of ids), `"Residues"` (positions in the chain) and `"Atoms"` (labels or positions in the residue). Positions are a number, a list of numbers or a span `i;;j`, and negative ones count from the end.

```
BioMoleculeValue(biomolecule, {"prop1", "prop2", ...})
```

> gives a list of properties.

Properties of the structure: `"Name"`, `"BioSequence"` (if there is one polymer), `"ModelCount"`, `"Models"`, `"AssemblyCount"`, `"AssemblyData"`, `"Assemblies"`, `"CrystallographicSpaceGroup"`, `"ComputedStructureQ"`, `"PDBString"`, `"MMCIFString"`.

Properties of a model: `"ChainCount"`, `"ChainIDs"`, `"PolymerChainCount"`, `"PolymerChainLabels"`, `"ResidueCount"`.

Properties of the chains, given as an association with the ids of the chains as keys: `"ResidueCounts"`, `"AtomCounts"`, `"AuthorChainIDs"`, `"ChainTypes"`, `"BioSequences"`, `"BackboneCoordinates"`, `"ResidueDistanceMatrix"`, `"PeptideTorsionAngles"` (a list `{phi, psi, omega}` for each residue), `"RamachandranAngles"` (`{phi, psi}` for the residues which have both).

Properties of the residues, lists in such an association: `"ResidueAbbreviations"`, `"ResidueIDs"`, `"AuthorResidueIDs"`, `"AtomicSymbols"`, `"AtomLabels"`, `"AtomCoordinates"`, `"AtomCoordinateValues"` (without the unit).

`"Properties"` gives the list of all names. Coordinates and distances are in angstroms. The backbone consists of the `CA` atoms of a peptide and of the `O3'` atoms of a nucleic acid.

The function is part of the `matheclipse-bio` module.

### Examples

```
>> m = BioMolecule("ATOM      1  CA  GLY A   1       1.000   2.000   3.000\nATOM      2  CA  SER A   2       4.000   6.000   3.000\n");

>> BioMoleculeValue(m, "BioSequences")
<|A->BioSequence[Type: Peptide, Content: GS (2 letters)]|>

>> BioMoleculeValue(m[<|"Residues" -> 2|>], "AtomCoordinateValues")
<|A->{{{4.0,6.0,3.0}}}|>
```

### Related terms
[BioMolecule](BioMolecule.md), [BioMoleculeAlign](BioMoleculeAlign.md), [BioMoleculeQ](BioMoleculeQ.md), [BioSequence](BioSequence.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BioMoleculeValue](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-bio/src/main/java/org/matheclipse/bio/builtin/BioMoleculeFunctions.java#L204)
