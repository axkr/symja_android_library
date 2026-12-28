package org.matheclipse.bio.structure;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The atoms of a biomolecule in space. A structure has models, which are alternative measurements
 * of the same molecule, a model has chains, a chain residues, and a residue atoms. A structure is
 * not changed after it was built.
 */
public final class Structure {

  /** The type of a chain. */
  public enum ChainType {
    PEPTIDE("Peptide"), DNA("DNA"), RNA("RNA"), HYBRID("HybridStrand"), LIGAND("Ligand"),
    WATER("Water");

    private final String name;

    ChainType(String name) {
      this.name = name;
    }

    public String getName() {
      return name;
    }

    public boolean isPolymer() {
      return this != LIGAND && this != WATER;
    }

    public boolean isNucleic() {
      return this == DNA || this == RNA || this == HYBRID;
    }
  }

  public static final class Atom {
    /** The symbol of the element, for example <code>Fe</code>. */
    public final String element;
    /** The name of the atom in its residue, for example <code>CA</code>. */
    public final String label;
    /** The coordinates in angstroms. */
    public final double x;
    public final double y;
    public final double z;
    public final double occupancy;
    public final double temperature;

    public Atom(String element, String label, double x, double y, double z, double occupancy,
        double temperature) {
      this.element = element;
      this.label = label;
      this.x = x;
      this.y = y;
      this.z = z;
      this.occupancy = occupancy;
      this.temperature = temperature;
    }

    public double[] coordinates() {
      return new double[] {x, y, z};
    }

    double squaredDistance(Atom atom) {
      double dx = x - atom.x;
      double dy = y - atom.y;
      double dz = z - atom.z;
      return dx * dx + dy * dy + dz * dz;
    }
  }

  public static final class Residue {
    /** The abbreviation of the compound, for example <code>ALA</code>. */
    public final String name;
    /** The position in the chain, counted from 1. */
    public final int id;
    /** The number the authors of the structure use, with the insertion code behind it. */
    public final String authorId;
    public final List<Atom> atoms;

    public Residue(String name, int id, String authorId, List<Atom> atoms) {
      this.name = name;
      this.id = id;
      this.authorId = authorId;
      this.atoms = atoms;
    }

    /** The atom with this label or <code>null</code>. */
    public Atom atom(String label) {
      for (Atom atom : atoms) {
        if (atom.label.equals(label)) {
          return atom;
        }
      }
      return null;
    }

    /** The atom which stands for the residue in the backbone of a polymer, or <code>null</code>. */
    public Atom backboneAtom(ChainType type) {
      return type == ChainType.PEPTIDE ? atom("CA") : type.isNucleic() ? atom("O3'") : null;
    }
  }

  public static final class Chain {
    public final String id;
    /** The name the authors of the structure use for the chain. */
    public final String authorId;
    public final ChainType type;
    /**
     * The one letter codes of the polymer, including the residues without coordinates;
     * <code>null</code> if the chain is no polymer.
     */
    public final String sequence;
    public final List<Residue> residues;

    public Chain(String id, String authorId, ChainType type, String sequence,
        List<Residue> residues) {
      this.id = id;
      this.authorId = authorId;
      this.type = type;
      this.sequence = sequence;
      this.residues = residues;
    }

    public int atomCount() {
      int count = 0;
      for (Residue residue : residues) {
        count += residue.atoms.size();
      }
      return count;
    }
  }

  /** The chains of one measurement by their ids. */
  public static final class Model {
    public final Map<String, Chain> chains;

    public Model(Map<String, Chain> chains) {
      this.chains = chains;
    }

    public int atomCount() {
      return chains.values().stream().mapToInt(Chain::atomCount).sum();
    }
  }

  /** The copies of some chains, one for each transformation. */
  public static final class AssemblyPart {
    public final List<String> chains;
    public final List<Transformation> transformations;

    public AssemblyPart(List<String> chains, List<Transformation> transformations) {
      this.chains = chains;
      this.transformations = transformations;
    }
  }

  /** An assembly has at most this many atoms. */
  private static final int MAX_ASSEMBLY_ATOMS = 2_000_000;

  public final String name;
  /** The Hermann-Mauguin symbol of the space group of a crystal, or <code>null</code>. */
  public final String spaceGroup;
  /** <code>true</code> for a predicted structure, which was not measured. */
  public final boolean computed;
  public final List<Model> models;
  public final List<List<AssemblyPart>> assemblies;

  public Structure(String name, String spaceGroup, boolean computed, List<Model> models,
      List<List<AssemblyPart>> assemblies) {
    this.name = name;
    this.spaceGroup = spaceGroup;
    this.computed = computed;
    this.models = models;
    this.assemblies = assemblies;
  }

  /**
   * The structure with one of its models.
   *
   * @param model counted from 1
   * @param chains the ids of the chains to keep, or <code>null</code> for all of them
   */
  public Structure part(int model, List<String> chains) {
    Model source = models.get(model - 1);
    if (chains == null) {
      return models.size() == 1 ? this
          : new Structure(name, spaceGroup, computed, List.of(source), assemblies);
    }
    Map<String, Chain> part = new LinkedHashMap<String, Chain>();
    for (String id : chains) {
      part.put(id, source.chains.get(id));
    }
    // the assemblies are made of all chains
    return new Structure(name, spaceGroup, computed, List.of(new Model(part)), List.of());
  }

  /**
   * Build an assembly. The first copy of a chain keeps its id, the <code>k</code>-th one gets
   * <code>-k</code> behind it.
   *
   * @param assembly counted from 1
   * @return <code>null</code> if the assembly is too large
   */
  public Structure assembly(int assembly) {
    List<Model> result = new ArrayList<Model>(models.size());
    long atoms = 0;
    for (Model model : models) {
      Map<String, Chain> copies = new LinkedHashMap<String, Chain>();
      for (AssemblyPart part : assemblies.get(assembly - 1)) {
        for (Transformation transformation : part.transformations) {
          for (String id : part.chains) {
            Chain chain = model.chains.get(id);
            if (chain == null) {
              continue;
            }
            atoms += chain.atomCount();
            if (atoms > MAX_ASSEMBLY_ATOMS) {
              return null;
            }
            String copy = id;
            for (int k = 2; copies.containsKey(copy); k++) {
              copy = id + "-" + k;
            }
            copies.put(copy, transformation.apply(chain, copy));
          }
        }
      }
      result.add(new Model(copies));
    }
    return new Structure(name, spaceGroup, computed, result, List.of());
  }

  /** The structure with all of its atoms moved. The assemblies move with it. */
  public Structure transform(Transformation transformation) {
    List<Model> result = new ArrayList<Model>(models.size());
    for (Model model : models) {
      Map<String, Chain> chains = new LinkedHashMap<String, Chain>();
      model.chains.forEach((id, chain) -> chains.put(id, transformation.apply(chain, id)));
      result.add(new Model(chains));
    }
    Transformation inverse = transformation.inverse();
    List<List<AssemblyPart>> moved = new ArrayList<List<AssemblyPart>>(assemblies.size());
    for (List<AssemblyPart> assembly : assemblies) {
      List<AssemblyPart> parts = new ArrayList<AssemblyPart>(assembly.size());
      for (AssemblyPart part : assembly) {
        List<Transformation> transformations = new ArrayList<Transformation>();
        for (Transformation t : part.transformations) {
          transformations.add(t.isIdentity() ? t : transformation.after(t).after(inverse));
        }
        parts.add(new AssemblyPart(part.chains, transformations));
      }
      moved.add(parts);
    }
    return new Structure(name, spaceGroup, computed, result, moved);
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (!(obj instanceof Structure)) {
      return false;
    }
    Structure other = (Structure) obj;
    return hashCode() == other.hashCode()
        && StructureWriter.toMMCIF(this).equals(StructureWriter.toMMCIF(other));
  }

  @Override
  public int hashCode() {
    int hash = 31 * String.valueOf(name).hashCode() + models.size();
    return 31 * hash + (models.isEmpty() ? 0 : models.get(0).chains.keySet().hashCode());
  }
}
