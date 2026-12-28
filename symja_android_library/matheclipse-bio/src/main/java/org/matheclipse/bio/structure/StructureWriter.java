package org.matheclipse.bio.structure;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.matheclipse.bio.structure.Structure.AssemblyPart;
import org.matheclipse.bio.structure.Structure.Atom;
import org.matheclipse.bio.structure.Structure.Chain;
import org.matheclipse.bio.structure.Structure.ChainType;
import org.matheclipse.bio.structure.Structure.Model;
import org.matheclipse.bio.structure.Structure.Residue;

/** Writes structures in the PDB and mmCIF formats. */
public final class StructureWriter {

  /** The residues which are written as <code>ATOM</code> in a polymer. */
  private static final List<String> STANDARD_RESIDUES =
      List.of(("ALA ARG ASN ASP CYS GLN GLU GLY HIS ILE LEU LYS MET PHE PRO SER THR TRP TYR VAL "
          + "A C G U DA DC DG DT").split(" "));

  private static final String[] THREE_LETTER_CODES =
      ("A ALA R ARG N ASN D ASP C CYS Q GLN E GLU G GLY H HIS I ILE L LEU K LYS M MET F PHE P PRO "
          + "S SER T THR W TRP Y TYR V VAL U SEC O PYL B ASX Z GLX J XLE").split(" ");

  private StructureWriter() {}

  private static boolean isStandard(Chain chain, Residue residue) {
    return chain.type.isPolymer() && STANDARD_RESIDUES.contains(residue.name);
  }

  // ---------------------------------------------------------------- PDB

  /**
   * The title, the sequences and the atoms in the PDB format. The format has the space group only
   * together with the unit cell, so it is left out.
   *
   * @return <code>null</code> if the structure doesn't fit into the columns of the format, which has
   *         one letter for a chain, 4 digits for a residue and the length of a sequence, 5 digits for
   *         an atom, 8 characters for a coordinate and 6 for the occupancy and the temperature
   */
  public static String toPDB(Structure structure) {
    StringBuilder buf = new StringBuilder();
    String title = structure.name;
    for (int line = 1; !title.isEmpty() && line < 100; line++) {
      int width = line == 1 ? 70 : 69;
      int end = title.length() <= width ? title.length() : title.lastIndexOf(' ', width);
      end = end <= 0 ? width : end;
      buf.append(line == 1 ? "TITLE     " : String.format(Locale.ROOT, "TITLE   %2d ", line))
          .append(title, 0, end).append('\n');
      title = title.substring(end).trim();
    }
    if (structure.computed) {
      buf.append("EXPDTA    THEORETICAL MODEL\n");
    }
    for (Chain chain : structure.models.get(0).chains.values()) {
      if (chain.type.isPolymer() && chain.sequence.length() > 9999) {
        return null;
      }
      for (int k = 0; chain.type.isPolymer() && k < chain.sequence.length(); k++) {
        if (k % 13 == 0) {
          buf.append(String.format(Locale.ROOT, "%sSEQRES %3d %s %4d ", k == 0 ? "" : "\n",
              k / 13 + 1, chain.id, chain.sequence.length()));
        }
        buf.append(String.format(Locale.ROOT, " %3s",
            compound(chain.sequence.substring(k, k + 1), chain.type)));
      }
      if (chain.type.isPolymer() && !chain.sequence.isEmpty()) {
        buf.append('\n');
      }
    }
    for (int m = 0; m < structure.models.size(); m++) {
      if (structure.models.size() > 1) {
        buf.append(String.format(Locale.ROOT, "MODEL     %4d\n", m + 1));
      }
      int serial = 1;
      for (Chain chain : structure.models.get(m).chains.values()) {
        if (chain.id.length() != 1) {
          return null;
        }
        for (Residue residue : chain.residues) {
          String number = residue.authorId.isEmpty() ? Integer.toString(residue.id)
              : residue.authorId;
          boolean insertion = !Character.isDigit(number.charAt(number.length() - 1));
          String digits = insertion ? number.substring(0, number.length() - 1) : number;
          if (digits.length() > 4 || residue.name.length() > 3) {
            return null;
          }
          for (Atom atom : residue.atoms) {
            String label = atom.label.length() < 4 && atom.element.length() < 2 ? " " + atom.label
                : atom.label;
            // a number can get another digit when it is rounded
            String position =
                String.format(Locale.ROOT, "%8.3f%8.3f%8.3f", atom.x, atom.y, atom.z);
            String weights =
                String.format(Locale.ROOT, "%6.2f%6.2f", atom.occupancy, atom.temperature);
            if (serial > 99999 || label.length() > 4 || position.length() > 24
                || weights.length() > 12) {
              return null;
            }
            buf.append(String.format(Locale.ROOT, "%-6s%5d %-4s %3s %s%4s%s   %s%s          %2s\n",
                isStandard(chain, residue) ? "ATOM" : "HETATM", serial++, label, residue.name,
                chain.id, digits, insertion ? number.substring(number.length() - 1) : " ", position,
                weights, atom.element.toUpperCase(Locale.ROOT)));
          }
        }
        if (chain.type.isPolymer() && !chain.residues.isEmpty()) {
          Residue last = chain.residues.get(chain.residues.size() - 1);
          if (serial > 99999) {
            return null;
          }
          buf.append(
              String.format(Locale.ROOT, "TER   %5d      %3s %s\n", serial++, last.name, chain.id));
        }
      }
      if (structure.models.size() > 1) {
        buf.append("ENDMDL\n");
      }
    }
    return buf.append("END\n").toString();
  }

  // ---------------------------------------------------------------- mmCIF

  /** The structure in the mmCIF format, from which {@link StructureReader} builds an equal one. */
  public static String toMMCIF(Structure structure) {
    StringBuilder buf = new StringBuilder("data_structure\n#\n");
    buf.append("_struct.title ").append(word(structure.name)).append('\n');
    if (structure.spaceGroup != null) {
      buf.append("_symmetry.space_group_name_H-M ").append(word(structure.spaceGroup))
          .append('\n');
    }
    if (structure.computed) {
      buf.append("_exptl.method 'THEORETICAL MODEL'\n");
    }
    // every chain is an entity of its own; a chain may be missing in the first model
    Map<String, Chain> chains = structure.models.stream()
        .flatMap(model -> model.chains.values().stream()).collect(Collectors.toMap(c -> c.id,
            c -> c, (first, second) -> first, java.util.LinkedHashMap::new));
    List<String> ids = List.copyOf(chains.keySet());
    buf.append("#\nloop_\n_entity.id\n_entity.type\n");
    for (Chain chain : chains.values()) {
      buf.append(ids.indexOf(chain.id) + 1).append(chain.type.isPolymer() ? " polymer\n"
          : chain.type == ChainType.WATER ? " water\n" : " non-polymer\n");
    }
    if (chains.values().stream().anyMatch(chain -> chain.type.isPolymer())) {
      buf.append("#\nloop_\n_entity_poly.entity_id\n_entity_poly.type\n");
      for (Chain chain : chains.values()) {
        if (chain.type.isPolymer()) {
          buf.append(ids.indexOf(chain.id) + 1).append(' ').append(polymerType(chain.type))
              .append('\n');
        }
      }
      buf.append("#\nloop_\n_entity_poly_seq.entity_id\n_entity_poly_seq.num\n"
          + "_entity_poly_seq.mon_id\n");
      for (Chain chain : chains.values()) {
        for (int k = 0; chain.type.isPolymer() && k < chain.sequence.length(); k++) {
          buf.append(ids.indexOf(chain.id) + 1).append(' ').append(k + 1).append(' ')
              .append(compound(chain.sequence.substring(k, k + 1), chain.type)).append('\n');
        }
      }
    }
    writeAssemblies(structure.assemblies, buf);
    buf.append("#\nloop_\n");
    for (String column : "group_PDB id type_symbol label_atom_id label_comp_id label_asym_id "
        .concat("label_entity_id label_seq_id Cartn_x Cartn_y Cartn_z occupancy B_iso_or_equiv ")
        .concat("auth_seq_id auth_asym_id pdbx_PDB_ins_code pdbx_PDB_model_num").split(" ")) {
      buf.append("_atom_site.").append(column).append('\n');
    }
    int serial = 1;
    for (int m = 0; m < structure.models.size(); m++) {
      Model model = structure.models.get(m);
      for (Chain chain : model.chains.values()) {
        String entity = Integer.toString(ids.indexOf(chain.id) + 1);
        for (Residue residue : chain.residues) {
          String number = residue.authorId;
          boolean insertion =
              !number.isEmpty() && !Character.isDigit(number.charAt(number.length() - 1));
          for (Atom atom : residue.atoms) {
            buf.append(isStandard(chain, residue) ? "ATOM " : "HETATM ").append(serial++)
                .append(' ').append(word(atom.element)).append(' ').append(word(atom.label))
                .append(' ').append(word(residue.name)).append(' ').append(word(chain.id))
                .append(' ').append(entity).append(' ').append(residue.id).append(' ')
                .append(number(atom.x)).append(' ').append(number(atom.y)).append(' ')
                .append(number(atom.z)).append(' ').append(number(atom.occupancy)).append(' ')
                .append(number(atom.temperature)).append(' ')
                .append(word(insertion ? number.substring(0, number.length() - 1) : number))
                .append(' ').append(word(chain.authorId)).append(' ')
                .append(insertion ? word(number.substring(number.length() - 1)) : "?").append(' ')
                .append(m + 1).append('\n');
          }
        }
      }
    }
    return buf.append("#\n").toString();
  }

  private static String polymerType(ChainType type) {
    switch (type) {
      case DNA:
        return "polydeoxyribonucleotide";
      case RNA:
        return "polyribonucleotide";
      case HYBRID:
        return "'polydeoxyribonucleotide/polyribonucleotide hybrid'";
      default:
        return "'polypeptide(L)'";
    }
  }

  private static String compound(String letter, ChainType type) {
    if (type == ChainType.PEPTIDE) {
      for (int k = 0; k < THREE_LETTER_CODES.length; k += 2) {
        if (THREE_LETTER_CODES[k].equals(letter)) {
          return THREE_LETTER_CODES[k + 1];
        }
      }
      return "UNK";
    }
    return type == ChainType.DNA ? "D" + letter
        : type == ChainType.HYBRID && letter.equals("T") ? "DT" : letter;
  }

  private static void writeAssemblies(List<List<AssemblyPart>> assemblies, StringBuilder buf) {
    if (assemblies.isEmpty()) {
      return;
    }
    StringBuilder operations = new StringBuilder("#\nloop_\n_pdbx_struct_oper_list.id\n");
    for (int i = 1; i <= 3; i++) {
      for (int j = 1; j <= 3; j++) {
        operations.append("_pdbx_struct_oper_list.matrix[" + i + "][" + j + "]\n");
      }
      operations.append("_pdbx_struct_oper_list.vector[" + i + "]\n");
    }
    buf.append("#\nloop_\n_pdbx_struct_assembly_gen.assembly_id\n"
        + "_pdbx_struct_assembly_gen.oper_expression\n_pdbx_struct_assembly_gen.asym_id_list\n");
    int id = 1;
    for (int a = 0; a < assemblies.size(); a++) {
      for (AssemblyPart part : assemblies.get(a)) {
        int first = id;
        for (Transformation t : part.transformations) {
          operations.append(id++);
          for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 4; j++) {
              operations.append(' ').append(number(t.get(i, j)));
            }
          }
          operations.append('\n');
        }
        buf.append(a + 1).append(" (").append(first).append('-').append(id - 1).append(") ")
            .append(word(String.join(",", part.chains))).append('\n');
      }
    }
    buf.append(operations);
  }

  private static String number(double value) {
    if (value == Math.rint(value) && Math.abs(value) < 1.0e9) {
      return Long.toString((long) value);
    }
    return Double.toString(value);
  }

  /** The string as one word of the format. */
  private static String word(String str) {
    if (str.isEmpty()) {
      return "?";
    }
    if (str.matches("[A-Za-z0-9+][A-Za-z0-9_.,:+'*-]*")
        && !str.toLowerCase(Locale.ROOT).matches("(data|loop|save|stop|global)_.*")) {
      return str;
    }
    if (!str.contains("\n") && !str.contains("' ")) {
      return "'" + str + "'";
    }
    return !str.contains("\n") && !str.contains("\" ") ? "\"" + str + "\""
        : "\n;" + str.replace("\n;", "\n ;") + "\n;\n";
  }
}
