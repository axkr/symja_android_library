package org.matheclipse.bio.structure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.matheclipse.bio.structure.Structure.AssemblyPart;
import org.matheclipse.bio.structure.Structure.Atom;
import org.matheclipse.bio.structure.Structure.Chain;
import org.matheclipse.bio.structure.Structure.ChainType;
import org.matheclipse.bio.structure.Structure.Model;
import org.matheclipse.bio.structure.Structure.Residue;

/**
 * Reads structures in the PDB and mmCIF formats. An atom with alternative locations gets the one
 * with the largest occupancy.
 */
public final class StructureReader {

  private static final Set<String> WATER = Set.of("HOH", "DOD", "WAT", "H2O");

  /** The elements whose symbols start like the name of a hydrogen atom. */
  private static final Set<String> HEAVY_ELEMENTS_WITH_H = Set.of("HE", "HF", "HG", "HO");

  /** An assembly has at most this many copies of the chains. */
  private static final int MAX_TRANSFORMATIONS = 10000;

  /** The one letter codes of the amino acids and of common modifications of them. */
  private static final Map<String, String> AMINO_ACIDS = codes(
      "ALA A ARG R ASN N ASP D CYS C GLN Q GLU E GLY G HIS H ILE I LEU L LYS K MET M PHE F PRO P "
          + "SER S THR T TRP W TYR Y VAL V SEC U PYL O ASX B GLX Z XLE J MSE M SEP S TPO T PTR Y "
          + "HYP P CSO C CME C CSD C OCS C MLY K M3L K ALY K LLP K KCX K PCA E CGU E TYS Y HIC H "
          + "UNK X");

  private static final Map<String, String> RNA_BASES =
      codes("A A C C G G U U I I N N PSU U 5MU U H2U U 5MC C OMC C 1MA A 2MG G 7MG G M2G G OMG G YYG G");

  private static final Map<String, String> DNA_BASES =
      codes("DA A DC C DG G DT T DU U DI I DN N 5CM C");

  private static Map<String, String> codes(String table) {
    String[] words = table.split(" ");
    Map<String, String> result = new HashMap<String, String>();
    for (int i = 0; i < words.length; i += 2) {
      result.put(words[i], words[i + 1]);
    }
    return result;
  }

  private StructureReader() {}

  /**
   * Read a structure in either format.
   *
   * @return <code>null</code> if <code>text</code> has no atoms in one of the formats
   */
  public static Structure parse(String text) {
    return text.contains("_atom_site.") ? parseMMCIF(text) : parsePDB(text);
  }

  /**
   * <code>true</code> for a CIF file without the atoms of a biomolecule, for example one of a small
   * crystal, whose names have no dot: <code>_atom_site_label</code>.
   */
  public static boolean isOtherCIF(String text) {
    if (text.contains("_atom_site.")) {
      return false;
    }
    String word = new Tokenizer(text).next();
    return word != null && word.regionMatches(true, 0, "data_", 0, 5);
  }

  // ---------------------------------------------------------------- building

  /** One line of a table of atoms. */
  private static class AtomRecord {
    Atom atom;
    String residueName;
    String authorId;
    /** <code>true</code> if the atom is marked as one of several alternative locations. */
    boolean alternative;
    /** The chain in the file. */
    String chain;
    /** <code>null</code> if the format doesn't number the residue. */
    Integer residueId;
  }

  /** The residues of a chain while they are read. */
  private static final class ChainBuilder {
    final String id;
    final String authorId;
    ChainType type;
    String sequence;
    final List<Residue> residues = new ArrayList<Residue>();
    private final Map<String, Integer> labels = new HashMap<String, Integer>();
    private String residueKey;

    ChainBuilder(String id, String authorId) {
      this.id = id;
      this.authorId = authorId;
    }

    void add(AtomRecord atom) {
      String key = atom.chain + "/" + atom.authorId + "/" + atom.residueId;
      // the same atom again without such a mark, as in waters with equal numbers
      if (!key.equals(residueKey) || !atom.alternative && labels.containsKey(atom.atom.label)) {
        residueKey = key;
        labels.clear();
        residues.add(new Residue(atom.residueName,
            atom.residueId == null ? residues.size() + 1 : atom.residueId, atom.authorId,
            new ArrayList<Atom>()));
      }
      Residue residue = residues.get(residues.size() - 1);
      if (!residue.name.equals(atom.residueName)) {
        // an alternative residue at the same position
        return;
      }
      Integer index = labels.putIfAbsent(atom.atom.label, residue.atoms.size());
      if (index == null) {
        residue.atoms.add(atom.atom);
      } else if (residue.atoms.get(index).occupancy < atom.atom.occupancy) {
        residue.atoms.set(index, atom.atom);
      }
    }

    Chain build(Map<String, String> modified) {
      ChainType chainType = type == null ? typeOf(residues) : type;
      String letters = null;
      if (chainType.isPolymer()) {
        letters = sequence;
        if (letters == null) {
          List<String> names = new ArrayList<String>(residues.size());
          residues.forEach(residue -> names.add(residue.name));
          letters = letters(names, chainType, modified);
        }
      }
      return new Chain(id, authorId, chainType, letters, residues);
    }
  }

  private static String letters(List<String> names, ChainType type, Map<String, String> modified) {
    StringBuilder buf = new StringBuilder(names.size());
    for (String name : names) {
      String letter = letter(name, type);
      if (letter == null && modified.containsKey(name)) {
        letter = letter(modified.get(name), type);
      }
      buf.append(letter != null ? letter : type == ChainType.PEPTIDE ? "X" : "N");
    }
    return buf.toString();
  }

  /** The one letter code of a residue, <code>X</code> or <code>N</code> for an unknown one. */
  static String oneLetterCode(String name, ChainType type) {
    return letters(List.of(name), type, Map.of());
  }

  private static String letter(String name, ChainType type) {
    if (type == ChainType.PEPTIDE) {
      return AMINO_ACIDS.get(name);
    }
    String letter = type == ChainType.RNA ? RNA_BASES.get(name) : DNA_BASES.get(name);
    if (letter == null) {
      letter = type == ChainType.RNA ? DNA_BASES.get(name) : RNA_BASES.get(name);
    }
    if (letter == null || letter.equals("I")) {
      return letter == null ? null : "N";
    }
    return type == ChainType.RNA ? letter.replace('T', 'U')
        : type == ChainType.DNA ? letter.replace('U', 'T') : letter;
  }

  /**
   * The type of a chain without other information: the one most of its residues have. A nucleic acid
   * with both kinds of sugar is a hybrid strand.
   */
  private static ChainType typeOf(List<Residue> residues) {
    int peptide = 0;
    int dna = 0;
    int rna = 0;
    int water = 0;
    for (Residue residue : residues) {
      if (WATER.contains(residue.name)) {
        water++;
      } else if (residue.atom("CA") != null && !residue.atom("CA").element.equals("Ca")) {
        peptide++;
      } else if (residue.atom("C3'") != null) {
        if (residue.atom("O2'") != null) {
          rna++;
        } else {
          dna++;
        }
      }
    }
    int half = residues.size() / 2;
    if (water > half) {
      return ChainType.WATER;
    }
    if (peptide > half) {
      return ChainType.PEPTIDE;
    }
    if (dna + rna > half) {
      return dna == 0 ? ChainType.RNA : rna == 0 ? ChainType.DNA : ChainType.HYBRID;
    }
    return ChainType.LIGAND;
  }

  /** The symbol of an element with only its first letter in upper case. */
  private static String elementSymbol(String str) {
    return str.isEmpty() ? str
        : str.substring(0, 1).toUpperCase(Locale.ROOT) + str.substring(1).toLowerCase(Locale.ROOT);
  }

  private static double number(String str, double defaultValue) {
    try {
      double value = Double.parseDouble(str.trim());
      return Double.isFinite(value) ? value : defaultValue;
    } catch (NumberFormatException e) {
      return defaultValue;
    }
  }

  // ---------------------------------------------------------------- PDB

  /** The columns <code>from</code> to <code>to</code> of a line, counted from 1. */
  private static String columns(String line, int from, int to) {
    return from > line.length() ? "" : line.substring(from - 1, Math.min(to, line.length())).trim();
  }

  /**
   * Read the PDB format. Every polymer is a chain with the id the file gives it, or with the next
   * free letter if it has none or the same one as a polymer before it. The ligands follow as chains
   * with the next free letters, and the water molecules are the last chain.
   *
   * @return <code>null</code> if <code>text</code> has no atoms, or an atom without coordinates
   */
  public static Structure parsePDB(String text) {
    String id = "";
    StringBuilder title = new StringBuilder();
    String spaceGroup = null;
    boolean computed = false;
    Map<String, List<String>> sequences = new HashMap<String, List<String>>();
    Map<String, String> modified = new HashMap<String, String>();
    List<List<AtomLine>> models = new ArrayList<List<AtomLine>>();
    List<String> remarks = new ArrayList<String>();
    List<AtomLine> atoms = null;
    // the atoms of each chain of the file since its last TER, and the number of these records
    Map<String, List<AtomLine>> open = new HashMap<String, List<AtomLine>>();
    Map<String, Integer> terminated = new HashMap<String, Integer>();
    for (String line : text.split("\\R")) {
      switch (columns(line, 1, 6)) {
        case "HEADER":
          id = columns(line, 63, 66);
          break;
        case "TITLE":
          title.append(title.length() == 0 ? "" : " ").append(columns(line, 11, 80));
          break;
        case "EXPDTA":
          computed |= line.contains("THEORETICAL MODEL");
          break;
        case "CRYST1":
          spaceGroup = columns(line, 56, 66);
          break;
        case "SEQRES":
          sequences.computeIfAbsent(columns(line, 12, 12), k -> new ArrayList<String>())
              .addAll(Arrays.asList(columns(line, 20, 70).split("\\s+")));
          break;
        case "MODRES":
          modified.put(columns(line, 13, 15), columns(line, 25, 27));
          break;
        case "REMARK":
          if (columns(line, 8, 10).equals("350")) {
            remarks.add(columns(line, 12, 80));
          }
          break;
        case "MODEL":
        case "ENDMDL":
          atoms = null;
          open.clear();
          terminated.clear();
          break;
        case "TER":
          if (atoms != null) {
            String ended = columns(line, 22, 22);
            if (ended.isEmpty()) {
              // some files have only the keyword
              ended = atoms.get(atoms.size() - 1).chain;
            }
            boolean inPolymer = !terminated.containsKey(ended);
            for (AtomLine atom : open.getOrDefault(ended, List.of())) {
              // a modified residue in the polymer; the ligands of the polymer before it can stand in
              // front of a second one
              inPolymer |= atom.polymer;
              atom.polymer = inPolymer && !WATER.contains(atom.residueName);
            }
            open.remove(ended);
            terminated.merge(ended, 1, Integer::sum);
          }
          break;
        case "ATOM":
        case "HETATM":
          if (atoms == null) {
            atoms = new ArrayList<AtomLine>();
            models.add(atoms);
          }
          AtomLine atom = new AtomLine(line);
          if (Double.isNaN(atom.atom.x + atom.atom.y + atom.atom.z)) {
            return null;
          }
          atom.segment = terminated.getOrDefault(atom.chain, 0);
          atom.polymer = (line.startsWith("ATOM") || atom.segment == 0
              && sequences.getOrDefault(atom.chain, List.of()).contains(atom.residueName))
              && !WATER.contains(atom.residueName);
          atoms.add(atom);
          open.computeIfAbsent(atom.chain, k -> new ArrayList<AtomLine>()).add(atom);
          break;
        default:
      }
    }
    if (models.isEmpty()) {
      return null;
    }
    computed |= title.toString().toUpperCase(Locale.ROOT).startsWith("ALPHAFOLD");
    // the chains of the first model which belong to each chain of the file
    Map<String, List<String>> members = new LinkedHashMap<String, List<String>>();
    List<Model> result = new ArrayList<Model>(models.size());
    for (List<AtomLine> model : models) {
      result.add(new Model(pdbChains(model, sequences, modified, members)));
    }
    return new Structure(title.length() == 0 ? id : title.toString(),
        spaceGroup == null || spaceGroup.isEmpty() ? null : spaceGroup, computed, result,
        pdbAssemblies(remarks, members));
  }

  private static final class AtomLine extends AtomRecord {
    boolean polymer;
    /** The number of TER records of the same chain before the atom. */
    int segment;

    AtomLine(String line) {
      String label = columns(line, 13, 16).replace('*', '\'');
      String element = columns(line, 77, 78);
      if (element.isEmpty() || !Character.isLetter(element.charAt(0))) {
        // the element ends in column 14
        element = columns(line, 13, 14).replaceAll("[^A-Za-z]", "");
        if (line.length() > 12 && line.charAt(12) == 'H'
            && !isIon(label, columns(line, 18, 20))) {
          // a hydrogen with a name of four characters
          element = "H";
        }
      }
      alternative = !columns(line, 17, 17).isEmpty();
      chain = columns(line, 22, 22);
      residueName = columns(line, 18, 20);
      authorId = columns(line, 23, 27).replace(" ", "");
      atom = new Atom(elementSymbol(element), label, number(columns(line, 31, 38), Double.NaN),
          number(columns(line, 39, 46), Double.NaN), number(columns(line, 47, 54), Double.NaN),
          number(columns(line, 55, 60), 1.0), number(columns(line, 61, 66), 0.0));
    }
  }

  /**
   * <code>true</code> for the only atom of a residue like <code>HG</code> or <code>HO3</code>, which
   * has the name of the element: mercury, holmium, hafnium or helium.
   */
  private static boolean isIon(String label, String residueName) {
    return HEAVY_ELEMENTS_WITH_H.contains(label)
        && residueName.matches(label + "\\d?");
  }

  /**
   * The polymers by the chain of the file and the number of TER records before them. Atoms which are
   * written like those of a second polymer but form none, as the ions and lipids of a simulation,
   * become ligands.
   */
  private static Map<String, List<AtomLine>> pdbPolymers(List<AtomLine> atoms) {
    Map<String, List<AtomLine>> polymers = new LinkedHashMap<String, List<AtomLine>>();
    for (AtomLine atom : atoms) {
      if (atom.polymer) {
        polymers.computeIfAbsent(atom.chain + "/" + atom.segment, k -> new ArrayList<AtomLine>())
            .add(atom);
      }
    }
    polymers.values().removeIf(polymer -> {
      if (polymer.get(0).segment == 0) {
        return false;
      }
      ChainBuilder builder = new ChainBuilder("", "");
      polymer.forEach(builder::add);
      if (typeOf(builder.residues).isPolymer()) {
        return false;
      }
      polymer.forEach(atom -> atom.polymer = false);
      return true;
    });
    return polymers;
  }

  private static Map<String, Chain> pdbChains(List<AtomLine> atoms,
      Map<String, List<String>> sequences, Map<String, String> modified,
      Map<String, List<String>> members) {
    Map<String, ChainBuilder> polymers = new LinkedHashMap<String, ChainBuilder>();
    Map<String, ChainBuilder> ligands = new LinkedHashMap<String, ChainBuilder>();
    ChainBuilder water = null;
    Set<String> waterChains = new HashSet<String>();
    Set<String> used = new HashSet<String>();
    // the chains of the file each chain comes from
    Map<String, Set<String>> fileChains = new LinkedHashMap<String, Set<String>>();
    Collection<List<AtomLine>> polymerAtoms = pdbPolymers(atoms).values();
    // the ids of the file come first, a polymer without an id of its own gets a free one
    polymerAtoms.stream().map(polymer -> polymer.get(0))
        .filter(first -> first.segment == 0 && !first.chain.isEmpty())
        .forEach(first -> used.add(first.chain));
    Map<String, List<String>> polymerSequences = new HashMap<String, List<String>>();
    for (List<AtomLine> polymer : polymerAtoms) {
      AtomLine first = polymer.get(0);
      String id = first.segment == 0 && !first.chain.isEmpty() ? first.chain : freeId(used);
      ChainBuilder builder = new ChainBuilder(id, first.chain.isEmpty() ? id : first.chain);
      polymer.forEach(builder::add);
      polymers.put(id, builder);
      fileChains.put(id, Set.of(first.chain));
      if (first.segment == 0 && sequences.containsKey(first.chain)) {
        polymerSequences.put(id, sequences.get(first.chain));
      }
    }
    for (AtomLine atom : atoms) {
      if (atom.polymer) {
        continue;
      }
      if (WATER.contains(atom.residueName)) {
        waterChains.add(atom.chain);
        continue;
      }
      ChainBuilder ligand =
          ligands.get(atom.chain + "/" + atom.authorId + "/" + atom.residueName);
      if (ligand == null) {
        String id = freeId(used);
        ligand = new ChainBuilder(id, atom.chain.isEmpty() ? id : atom.chain);
        fileChains.put(id, Set.of(atom.chain));
        ligand.type = ChainType.LIGAND;
        ligands.put(atom.chain + "/" + atom.authorId + "/" + atom.residueName, ligand);
      }
      ligand.add(atom);
    }
    if (!waterChains.isEmpty()) {
      String id = freeId(used);
      String fileChain = waterChains.iterator().next();
      water =
          new ChainBuilder(id, waterChains.size() == 1 && !fileChain.isEmpty() ? fileChain : id);
      fileChains.put(id, waterChains);
      water.type = ChainType.WATER;
      for (AtomLine atom : atoms) {
        if (!atom.polymer && WATER.contains(atom.residueName)) {
          water.add(atom);
        }
      }
    }
    Map<String, Chain> result = new LinkedHashMap<String, Chain>();
    for (ChainBuilder polymer : polymers.values()) {
      List<String> sequence = polymerSequences.get(polymer.id);
      polymer.type = typeOf(polymer.residues);
      if (sequence != null && polymer.type.isPolymer()) {
        polymer.sequence = letters(sequence, polymer.type, modified);
      }
      result.put(polymer.id, polymer.build(modified));
    }
    ligands.values().forEach(ligand -> result.put(ligand.id, ligand.build(modified)));
    if (water != null) {
      result.put(water.id, water.build(modified));
    }
    if (members.isEmpty()) {
      fileChains.forEach((id, chains) -> chains.forEach(
          chain -> members.computeIfAbsent(chain, k -> new ArrayList<String>()).add(id)));
    }
    return result;
  }

  /** The next id of <code>A, B, ..., Z, AA, BA, ...</code> which is not used. */
  private static String freeId(Set<String> used) {
    for (int n = 0;; n++) {
      StringBuilder buf = new StringBuilder();
      for (int k = n; k >= 0; k = k / 26 - 1) {
        buf.append((char) ('A' + k % 26));
      }
      if (used.add(buf.toString())) {
        return buf.toString();
      }
    }
  }

  /** The assemblies of the remark 350. */
  private static List<List<AssemblyPart>> pdbAssemblies(List<String> remarks,
      Map<String, List<String>> members) {
    List<List<AssemblyPart>> result = new ArrayList<List<AssemblyPart>>();
    List<String> chains = new ArrayList<String>();
    List<Transformation> transformations = new ArrayList<Transformation>();
    double[][] rows = new double[3][];
    boolean inChains = false;
    for (String remark : remarks) {
      if (remark.startsWith("BIOMOLECULE:")) {
        addPart(result, chains, transformations);
        chains = new ArrayList<String>();
        transformations = new ArrayList<Transformation>();
        result.add(new ArrayList<AssemblyPart>());
        inChains = false;
      } else if (remark.startsWith("APPLY THE FOLLOWING TO CHAINS:")) {
        addPart(result, chains, transformations);
        chains = new ArrayList<String>();
        transformations = new ArrayList<Transformation>();
        addChains(remark.substring(remark.indexOf(':') + 1), chains, members);
        inChains = true;
      } else if (inChains && remark.startsWith("AND CHAINS:")) {
        addChains(remark.substring(remark.indexOf(':') + 1), chains, members);
      } else if (remark.startsWith("BIOMT") && remark.length() > 5) {
        inChains = false;
        String[] fields = remark.trim().split("\\s+");
        int row = remark.charAt(5) - '1';
        if (fields.length == 6 && row >= 0 && row < 3) {
          rows[row] = new double[4];
          for (int k = 0; k < 4; k++) {
            rows[row][k] = number(fields[k + 2], 0.0);
          }
          if (row == 2 && rows[0] != null && rows[1] != null) {
            transformations.add(new Transformation(rows));
            rows = new double[3][];
          }
        }
      }
    }
    addPart(result, chains, transformations);
    result.removeIf(List::isEmpty);
    return result;
  }

  private static void addChains(String str, List<String> chains,
      Map<String, List<String>> members) {
    for (String chain : str.split("[,\\s]+")) {
      for (String id : members.getOrDefault(chain, List.of())) {
        if (!chains.contains(id)) {
          chains.add(id);
        }
      }
    }
  }

  private static void addPart(List<List<AssemblyPart>> assemblies, List<String> chains,
      List<Transformation> transformations) {
    if (!assemblies.isEmpty() && !chains.isEmpty() && !transformations.isEmpty()) {
      assemblies.get(assemblies.size() - 1).add(new AssemblyPart(chains, transformations));
    }
  }

  // ---------------------------------------------------------------- mmCIF

  /** A table of an mmCIF file. */
  private static final class Table {
    final List<String> columns = new ArrayList<String>();
    final List<String[]> rows = new ArrayList<String[]>();

    /** The value in a row, <code>null</code> if it is missing or unknown. */
    String get(String[] row, String column) {
      int index = columns.indexOf(column);
      return index < 0 || row[index] == null ? null : row[index];
    }
  }

  private static final Set<String> TABLES = Set.of("_entry", "_struct", "_exptl", "_symmetry",
      "_space_group", "_entity", "_entity_poly", "_entity_poly_seq", "_struct_asym", "_atom_site",
      "_pdbx_struct_assembly_gen", "_pdbx_struct_oper_list", "_pdbx_struct_mod_residue",
      "_ma_model_list");

  /** Splits an mmCIF file into its words. */
  private static final class Tokenizer {
    final String text;
    int pos;
    /** <code>true</code> if the last word was in quotes, and so is no keyword. */
    boolean quoted;

    Tokenizer(String text) {
      this.text = text;
    }

    String next() {
      final int n = text.length();
      while (pos < n) {
        char ch = text.charAt(pos);
        if (ch == '#') {
          pos = endOfLine(pos);
        } else if (Character.isWhitespace(ch)) {
          pos++;
        } else {
          break;
        }
      }
      if (pos >= n) {
        return null;
      }
      final char ch = text.charAt(pos);
      quoted = true;
      if (ch == ';' && (pos == 0 || text.charAt(pos - 1) == '\n')) {
        int end = text.indexOf("\n;", pos);
        end = end < 0 ? n : end;
        String word = text.substring(pos + 1, end).replace("\r", "");
        pos = Math.min(n, end + 2);
        return word;
      }
      if (ch == '\'' || ch == '"') {
        // a quote ends the word only in front of a space
        for (int end = pos + 1; end < n && text.charAt(end) != '\n'; end++) {
          if (text.charAt(end) == ch
              && (end + 1 == n || Character.isWhitespace(text.charAt(end + 1)))) {
            String word = text.substring(pos + 1, end);
            pos = end + 1;
            return word;
          }
        }
      }
      quoted = false;
      int start = pos;
      while (pos < n && !Character.isWhitespace(text.charAt(pos))) {
        pos++;
      }
      return text.substring(start, pos);
    }

    private int endOfLine(int from) {
      int end = text.indexOf('\n', from);
      return end < 0 ? text.length() : end;
    }

    boolean isKeyword(String word) {
      return !quoted && (word.startsWith("_") || word.equalsIgnoreCase("loop_")
          || word.regionMatches(true, 0, "data_", 0, 5)
          || word.regionMatches(true, 0, "save_", 0, 5));
    }

    String value(String word) {
      return !quoted && (word.equals("?") || word.equals(".")) ? null : word;
    }
  }

  /** The tables of the first data block. */
  private static Map<String, Table> tables(String text) {
    Map<String, Table> tables = new HashMap<String, Table>();
    Tokenizer in = new Tokenizer(text);
    boolean started = false;
    String word = in.next();
    while (word != null) {
      if (!in.isKeyword(word)) {
        word = in.next();
      } else if (word.equalsIgnoreCase("loop_")) {
        List<String> names = new ArrayList<String>();
        word = in.next();
        while (word != null && !in.quoted && word.startsWith("_")) {
          names.add(word);
          word = in.next();
        }
        Table table = names.isEmpty() ? null : table(tables, names.get(0));
        if (table != null) {
          table.columns.clear();
          table.rows.clear();
          names.forEach(name -> table.columns.add(column(name)));
        }
        String[] row = new String[names.size()];
        int k = 0;
        while (word != null && !in.isKeyword(word)) {
          if (table != null) {
            row[k++] = in.value(word);
            if (k == row.length) {
              table.rows.add(row);
              row = new String[row.length];
              k = 0;
            }
          }
          word = in.next();
        }
      } else if (word.startsWith("_")) {
        String name = word;
        word = in.next();
        if (word != null && !in.isKeyword(word)) {
          Table table = table(tables, name);
          if (table != null) {
            table.columns.add(column(name));
            String[] old = table.rows.isEmpty() ? new String[0] : table.rows.get(0);
            String[] row = Arrays.copyOf(old, table.columns.size());
            row[row.length - 1] = in.value(word);
            table.rows.clear();
            table.rows.add(row);
          }
          word = in.next();
        }
      } else {
        if (started && word.regionMatches(true, 0, "data_", 0, 5)) {
          break;
        }
        started = true;
        word = in.next();
      }
    }
    return tables;
  }

  private static Table table(Map<String, Table> tables, String name) {
    String category = name.contains(".") ? name.substring(0, name.indexOf('.')) : name;
    return TABLES.contains(category) ? tables.computeIfAbsent(category, k -> new Table()) : null;
  }

  private static String column(String name) {
    return name.substring(name.indexOf('.') + 1);
  }

  private static String first(Map<String, Table> tables, String category, String column) {
    Table table = tables.get(category);
    return table == null || table.rows.isEmpty() ? null : table.get(table.rows.get(0), column);
  }

  /**
   * Read the mmCIF format. The chains and residues have the ids of the columns
   * <code>label_asym_id</code> and <code>label_seq_id</code>.
   *
   * @return <code>null</code> if <code>text</code> has no atoms, or an atom without coordinates
   */
  public static Structure parseMMCIF(String text) {
    Map<String, Table> tables = tables(text);
    Table atoms = tables.get("_atom_site");
    if (atoms == null || atoms.rows.isEmpty()) {
      return null;
    }
    Map<String, String> modified = new HashMap<String, String>();
    Table mods = tables.get("_pdbx_struct_mod_residue");
    if (mods != null) {
      for (String[] row : mods.rows) {
        String parent = mods.get(row, "parent_comp_id");
        if (parent != null) {
          modified.put(mods.get(row, "label_comp_id"), parent);
        }
      }
    }
    // the type and the sequence of each entity
    Map<String, ChainType> types = new HashMap<String, ChainType>();
    Table entities = tables.get("_entity");
    if (entities != null) {
      for (String[] row : entities.rows) {
        String type = String.valueOf(entities.get(row, "type"));
        if (type.equals("water")) {
          types.put(entities.get(row, "id"), ChainType.WATER);
        } else if (!type.equals("polymer") && !type.equals("null")) {
          types.put(entities.get(row, "id"), ChainType.LIGAND);
        }
      }
    }
    Map<String, List<String>> sequences = new HashMap<String, List<String>>();
    Table polySeq = tables.get("_entity_poly_seq");
    if (polySeq != null) {
      String last = null;
      for (String[] row : polySeq.rows) {
        String key = polySeq.get(row, "entity_id");
        String position = key + "/" + polySeq.get(row, "num");
        if (!position.equals(last)) {
          sequences.computeIfAbsent(key, k -> new ArrayList<String>())
              .add(String.valueOf(polySeq.get(row, "mon_id")));
        }
        last = position;
      }
    }
    Table poly = tables.get("_entity_poly");
    if (poly != null) {
      for (String[] row : poly.rows) {
        String type = String.valueOf(poly.get(row, "type")).toLowerCase(Locale.ROOT);
        boolean dna = type.contains("polydeoxyribonucleotide");
        boolean rna = type.contains("polyribonucleotide");
        if (type.startsWith("polypeptide") || dna || rna) {
          types.put(poly.get(row, "entity_id"), !dna && !rna ? ChainType.PEPTIDE
              : dna && rna ? ChainType.HYBRID : dna ? ChainType.DNA : ChainType.RNA);
        }
      }
    }

    final int element = atoms.columns.indexOf("type_symbol");
    final int label = atoms.columns.indexOf("label_atom_id");
    final int residueName = atoms.columns.indexOf("label_comp_id");
    final int chainId = atoms.columns.indexOf("label_asym_id");
    final int entityId = atoms.columns.indexOf("label_entity_id");
    final int residueId = atoms.columns.indexOf("label_seq_id");
    final int insertion = atoms.columns.indexOf("pdbx_PDB_ins_code");
    final int authorResidue = atoms.columns.indexOf("auth_seq_id");
    final int authorChain = atoms.columns.indexOf("auth_asym_id");
    final int modelNumber = atoms.columns.indexOf("pdbx_PDB_model_num");
    final int alternative = atoms.columns.indexOf("label_alt_id");
    final int occupancy = atoms.columns.indexOf("occupancy");
    final int temperature = atoms.columns.indexOf("B_iso_or_equiv");
    final int cx = atoms.columns.indexOf("Cartn_x");
    final int cy = atoms.columns.indexOf("Cartn_y");
    final int cz = atoms.columns.indexOf("Cartn_z");
    if (label < 0 || residueName < 0 || chainId < 0 || cx < 0 || cy < 0 || cz < 0) {
      return null;
    }
    Map<String, Map<String, ChainBuilder>> models =
        new LinkedHashMap<String, Map<String, ChainBuilder>>();
    for (String[] row : atoms.rows) {
      double x = number(cell(row, cx, ""), Double.NaN);
      double y = number(cell(row, cy, ""), Double.NaN);
      double z = number(cell(row, cz, ""), Double.NaN);
      if (Double.isNaN(x + y + z)) {
        return null;
      }
      AtomRecord atom = new AtomRecord();
      atom.alternative = cell(row, alternative, null) != null;
      atom.residueName = cell(row, residueName, "UNK");
      String position = cell(row, residueId, null);
      atom.residueId = position == null || !position.matches("-?\\d{1,9}") ? null
          : Integer.valueOf(position);
      atom.authorId = cell(row, authorResidue, position == null ? "" : position)
          + cell(row, insertion, "");
      atom.atom = new Atom(elementSymbol(cell(row, element, "")), cell(row, label, ""), x, y, z,
          number(cell(row, occupancy, ""), 1.0), number(cell(row, temperature, ""), 0.0));
      String id = cell(row, chainId, "A");
      atom.chain = id;
      ChainBuilder chain = models
          .computeIfAbsent(cell(row, modelNumber, "1"),
              k -> new LinkedHashMap<String, ChainBuilder>())
          .computeIfAbsent(id, k -> new ChainBuilder(id, cell(row, authorChain, id)));
      if (chain.residues.isEmpty()) {
        String entity = cell(row, entityId, "");
        chain.type = types.get(entity);
        if (chain.type != null && chain.type.isPolymer() && sequences.containsKey(entity)) {
          chain.sequence = letters(sequences.get(entity), chain.type, modified);
        }
      }
      chain.add(atom);
    }
    List<Model> result = new ArrayList<Model>(models.size());
    for (Map<String, ChainBuilder> model : models.values()) {
      Map<String, Chain> chains = new LinkedHashMap<String, Chain>();
      // the waters are the last chains
      for (boolean water : new boolean[] {false, true}) {
        model.values().forEach(builder -> {
          Chain chain = builder.build(modified);
          if ((chain.type == ChainType.WATER) == water) {
            chains.put(chain.id, chain);
          }
        });
      }
      result.add(new Model(chains));
    }
    String name = first(tables, "_struct", "title");
    if (name == null) {
      name = first(tables, "_entry", "id");
    }
    String spaceGroup = first(tables, "_symmetry", "space_group_name_H-M");
    if (spaceGroup == null) {
      spaceGroup = first(tables, "_space_group", "name_H-M_alt");
    }
    String method = first(tables, "_exptl", "method");
    boolean computed = tables.containsKey("_ma_model_list")
        || method != null && method.toUpperCase(Locale.ROOT).contains("THEORETICAL MODEL");
    return new Structure(name == null ? "" : name.replaceAll("\\s+", " ").trim(), spaceGroup,
        computed, result, assemblies(tables));
  }

  private static String cell(String[] row, int column, String defaultValue) {
    return column < 0 || row[column] == null ? defaultValue : row[column];
  }

  private static List<List<AssemblyPart>> assemblies(Map<String, Table> tables) {
    Table operations = tables.get("_pdbx_struct_oper_list");
    Table generators = tables.get("_pdbx_struct_assembly_gen");
    if (operations == null || generators == null) {
      return List.of();
    }
    Map<String, Transformation> transformations = new HashMap<String, Transformation>();
    for (String[] row : operations.rows) {
      double[][] m = new double[3][4];
      for (int i = 0; i < 3; i++) {
        for (int j = 0; j < 4; j++) {
          String column = j == 3 ? "vector[" + (i + 1) + "]" : "matrix[" + (i + 1) + "][" + (j + 1) + "]";
          m[i][j] = number(String.valueOf(operations.get(row, column)), Double.NaN);
        }
      }
      if (Arrays.stream(m).flatMapToDouble(Arrays::stream).noneMatch(Double::isNaN)) {
        transformations.put(operations.get(row, "id"), new Transformation(m));
      }
    }
    Map<String, List<AssemblyPart>> result = new LinkedHashMap<String, List<AssemblyPart>>();
    for (String[] row : generators.rows) {
      List<Transformation> list =
          operations(String.valueOf(generators.get(row, "oper_expression")), transformations);
      String chains = generators.get(row, "asym_id_list");
      if (list != null && !list.isEmpty() && chains != null) {
        result.computeIfAbsent(generators.get(row, "assembly_id"),
            k -> new ArrayList<AssemblyPart>())
            .add(new AssemblyPart(List.of(chains.trim().split("[,\\s]+")), list));
      }
    }
    return new ArrayList<List<AssemblyPart>>(result.values());
  }

  /**
   * The transformations of an expression like <code>1,2</code>, <code>(1-60)</code> or
   * <code>(1-60)(61-88)</code>; the last factor of a product is applied first.
   */
  private static List<Transformation> operations(String expression,
      Map<String, Transformation> transformations) {
    List<Transformation> result = List.of(Transformation.IDENTITY);
    String str = expression.replaceAll("\\s+", "");
    for (String factor : str.startsWith("(") ? str.substring(1).split("\\)?\\(|\\)")
        : new String[] {str}) {
      if (factor.isEmpty()) {
        continue;
      }
      List<Transformation> product = new ArrayList<Transformation>();
      for (String id : ids(factor)) {
        Transformation transformation = transformations.get(id);
        if (transformation == null
            || (long) product.size() + result.size() > MAX_TRANSFORMATIONS) {
          return null;
        }
        for (Transformation left : result) {
          product.add(left.after(transformation));
        }
      }
      result = product;
    }
    return result;
  }

  private static List<String> ids(String str) {
    List<String> result = new ArrayList<String>();
    for (String item : str.split(",")) {
      if (item.matches("\\d{1,6}-\\d{1,6}")) {
        int from = Integer.parseInt(item.substring(0, item.indexOf('-')));
        int to = Integer.parseInt(item.substring(item.indexOf('-') + 1));
        for (int k = from; k <= to; k++) {
          result.add(Integer.toString(k));
        }
      } else {
        result.add(item);
      }
    }
    return result;
  }
}
