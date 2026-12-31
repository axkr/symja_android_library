## BioMolecule

```
BioMolecule(File("path"))
```

> reads the structure of a biomolecule, the positions of its atoms, from a file in the PDB or mmCIF format.

```
BioMolecule("text")
```

> reads the structure from the content of such a file.

```
BioMolecule(biomolecule[<|"Model" -> m, "Chains" -> {id1, id2, ...}|>])
```

> gives the structure of a model or of some of the chains.

```
BioMolecule(biomolecule[<|"AssemblyNumber" -> n|>])
```

> builds the `n`-th biological assembly of the structure. The first copy of a chain keeps its id, the next ones are called `A-2`, `A-3`, ...

A structure has one or more models, a model has chains, a chain has residues, and a residue has atoms. A chain is a polymer (a peptide or a nucleic acid), a ligand, or the water. In a PDB file the ligands and the water get the next free letters as ids. An atom with alternative locations is read at the location with the largest occupancy.

`biomolecule["prop"]` gives a property as described in [BioMoleculeValue](BioMoleculeValue.md).

Structures are not downloaded and not predicted: `BioMolecule` of an `ExternalIdentifier` or of a peptide sequence stays unevaluated with a message.

The function is part of the `matheclipse-bio` module.

### Examples

```
>> BioMolecule("ATOM      1  CA  GLY A   1       1.000   2.000   3.000\nATOM      2  CA  SER A   2       4.000   6.000   3.000\n")
BioMolecule[Name: , Chains: 1, Atoms: 2]
```

### Related terms
[BioMoleculeAlign](BioMoleculeAlign.md), [BioMoleculeQ](BioMoleculeQ.md), [BioMoleculeValue](BioMoleculeValue.md), [BioSequence](BioSequence.md), [Import](Import.md), [ImportString](ImportString.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BioMolecule](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-bio/src/main/java/org/matheclipse/bio/builtin/BioMoleculeFunctions.java#L77)
