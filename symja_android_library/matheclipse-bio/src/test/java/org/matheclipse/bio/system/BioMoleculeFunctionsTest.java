package org.matheclipse.bio.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.matheclipse.bio.expression.data.BioMoleculeExpr;
import org.matheclipse.bio.structure.Structure;
import org.matheclipse.bio.structure.StructureAligner;
import org.matheclipse.bio.structure.StructureReader;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;

/** <code>BioMolecule</code>, <code>BioMoleculeValue</code> and <code>BioMoleculeAlign</code>. */
public class BioMoleculeFunctionsTest extends AbstractTestCase {

  private static String atom(String record, int serial, String label, String alternative,
      String residue, String chain, int number, double x, double y, double z, double occupancy,
      String element) {
    return String.format(Locale.ROOT,
        "%-6s%5d %-4s%1s%3s %s%4d    %8.3f%8.3f%8.3f%6.2f%6.2f          %2s\n", record, serial,
        label, alternative, residue, chain, number, x, y, z, occupancy, 10.0, element);
  }

  /** A peptide with a modified and a missing residue, a DNA strand, an ion and two waters. */
  private static final String PDB = "HEADER    TEST                                    "
      + "23-DEC-26   9XYZ\n" //
      + "TITLE     A SMALL MADE UP\nTITLE    2 COMPLEX\n" //
      + "REMARK 350 BIOMOLECULE: 1\n" //
      + "REMARK 350 APPLY THE FOLLOWING TO CHAINS: A\n" //
      + "REMARK 350   BIOMT1   1  1.000000  0.000000  0.000000        0.00000\n" //
      + "REMARK 350   BIOMT2   1  0.000000  1.000000  0.000000        0.00000\n" //
      + "REMARK 350   BIOMT3   1  0.000000  0.000000  1.000000        0.00000\n" //
      + "REMARK 350   BIOMT1   2 -1.000000  0.000000  0.000000       10.00000\n" //
      + "REMARK 350   BIOMT2   2  0.000000 -1.000000  0.000000        0.00000\n" //
      + "REMARK 350   BIOMT3   2  0.000000  0.000000  1.000000        5.00000\n" //
      + "SEQRES   1 A    4  ALA MSE GLY LYS\nSEQRES   1 B    2   DA  DC\n" //
      + "CRYST1   20.000   30.000   40.000  90.00  90.00  90.00 P 21 21 21    4\n" //
      + atom("ATOM", 1, " N", " ", "ALA", "A", 5, 0, 0, 0, 1, "N")
      + atom("ATOM", 2, " CA", "A", "ALA", "A", 5, 1.5, 0, 0, 0.3, "C")
      + atom("ATOM", 3, " CA", "B", "ALA", "A", 5, 1.5, 0.5, 0, 0.7, "C")
      + atom("HETATM", 4, " CA", " ", "MSE", "A", 6, 4.5, 4.5, 0, 1, "C")
      + atom("HETATM", 5, "SE", " ", "MSE", "A", 6, 5.5, 4.5, 1, 1, "SE")
      + atom("ATOM", 6, " CA", " ", "GLY", "A", 7, 4.5, 4.5, 3, 1, "C") //
      + "TER       7      GLY A   7\n" //
      + atom("ATOM", 8, " C3'", " ", " DA", "B", 1, 20, 0, 0, 1, "C")
      + atom("ATOM", 9, " O3'", " ", " DA", "B", 1, 21, 0, 0, 1, "O")
      + atom("ATOM", 10, " C3'", " ", " DC", "B", 2, 26, 0, 0, 1, "C") //
      + "TER      11       DC B   2\n" //
      + atom("HETATM", 12, "ZN", " ", " ZN", "A", 101, 9, 9, 9, 1, "ZN")
      + atom("HETATM", 13, " O", " ", "HOH", "A", 201, 8, 8, 8, 1, "O")
      + atom("HETATM", 14, " O", " ", "HOH", "B", 201, 7, 7, 7, 1, "O") + "END\n";

  private static final String MMCIF = "data_9ABC\n# a comment\n_entry.id 9ABC\n" //
      + "_struct.title\n;A title\non two lines\n;\n" //
      + "_symmetry.space_group_name_H-M 'P 1'\n" //
      + "loop_\n_entity.id\n_entity.type\n_entity.pdbx_description\n" //
      + "1 polymer 'it''s # a \"chain\"'\n2 water .\n" //
      + "loop_\n_entity_poly.entity_id\n_entity_poly.type\n1 'polypeptide(L)'\n" //
      + "loop_\n_entity_poly_seq.entity_id\n_entity_poly_seq.num\n_entity_poly_seq.mon_id\n" //
      + "1 1 TRP\n1 2 GLY\n1 3 SER\n" //
      + "loop_\n_pdbx_struct_assembly_gen.assembly_id\n"
      + "_pdbx_struct_assembly_gen.oper_expression\n_pdbx_struct_assembly_gen.asym_id_list\n"
      + "1 1 Aa,W\n2 '(1,3)(2-3)' Aa\n" //
      + "loop_\n_pdbx_struct_oper_list.id\n" + operationColumns() //
      + "1 1 0 0 0 0 1 0 0 0 0 1 0\n2 1 0 0 10 0 1 0 0 0 0 1 0\n3 0 -1 0 0 1 0 0 0 0 0 1 0\n" //
      + "loop_\n_atom_site.group_PDB\n_atom_site.id\n_atom_site.type_symbol\n"
      + "_atom_site.label_atom_id\n_atom_site.label_comp_id\n_atom_site.label_asym_id\n"
      + "_atom_site.label_entity_id\n_atom_site.label_seq_id\n_atom_site.pdbx_PDB_ins_code\n"
      + "_atom_site.Cartn_x\n_atom_site.Cartn_y\n_atom_site.Cartn_z\n_atom_site.auth_seq_id\n"
      + "_atom_site.auth_asym_id\n_atom_site.pdbx_PDB_model_num\n" //
      + "HETATM 9 O O HOH W 2 . ? 5 5 5 301 X 1\n" //
      + "ATOM 1 C CA GLY Aa 1 2 ? 1 2 3 40 X 1\nATOM 2 C CA SER Aa 1 3 B 1 2 6.5 40 X 1\n" //
      + "ATOM 3 C CA GLY Aa 1 2 ? 1 2 4 40 X 2\nATOM 4 C CA SER Aa 1 3 B 1 2 7.5 40 X 2\n";

  private static String operationColumns() {
    StringBuilder buf = new StringBuilder();
    for (int i = 1; i <= 3; i++) {
      for (int j = 1; j <= 3; j++) {
        buf.append("_pdbx_struct_oper_list.matrix[" + i + "][" + j + "]\n");
      }
      buf.append("_pdbx_struct_oper_list.vector[" + i + "]\n");
    }
    return buf.toString();
  }

  private void define(String name, String text) {
    evalString(name + "=BioMolecule(\""
        + text.replace("\"", "\\\"").replace("\n", "\\n") + "\")");
  }

  @Test
  public void testPDB() {
    define("m", PDB);
    check("m", //
        "BioMolecule[Name: A SMALL MADE UP COMPLEX, Chains: 4, Atoms: 11]");
    check("BioMoleculeValue(m, {\"Name\",\"ModelCount\",\"ChainCount\",\"PolymerChainCount\","
        + "\"ResidueCount\",\"CrystallographicSpaceGroup\",\"ComputedStructureQ\"})", //
        "{A SMALL MADE UP COMPLEX,1,4,2,8,P 21 21 21,False}");
    // the ligands and the waters get the next free letters
    check("m[\"ChainTypes\"]", //
        "<|A->Peptide,B->DNA,C->Ligand,D->Water|>");
    check("m[\"AuthorChainIDs\"]", //
        "<|A->A,B->B,C->A,D->D|>");
    check("m[\"PolymerChainLabels\"]", //
        "{A,B}");
    // with the lysine which has no coordinates
    check("m[\"BioSequences\"]", //
        "<|A->BioSequence[Type: Peptide, Content: AMGK (4 letters)],"
            + "B->BioSequence[Type: DNA, Content: AC (2 letters)]|>");
    check("m[\"BioSequence\"]", //
        "Missing(NotAvailable)");
    check("m[\"ResidueAbbreviations\"]", //
        "<|A->{ALA,MSE,GLY},B->{DA,DC},C->{ZN},D->{HOH,HOH}|>");
    check("m[\"ResidueIDs\"]", //
        "<|A->{1,2,3},B->{1,2},C->{1},D->{1,2}|>");
    check("m[\"AuthorResidueIDs\"]", //
        "<|A->{5,6,7},B->{1,2},C->{101},D->{201,201}|>");
    check("m[\"AtomLabels\"]", //
        "<|A->{{N,CA},{CA,SE},{CA}},B->{{C3',O3'},{C3'}},C->{{ZN}},D->{{O},{O}}|>");
    check("m[\"AtomicSymbols\"]", //
        "<|A->{{N,C},{C,Se},{C}},B->{{C,O},{C}},C->{{Zn}},D->{{O},{O}}|>");
  }

  @Test
  public void testAlternativeLocation() {
    define("m", PDB);
    // the location with the larger occupancy
    check("BioMoleculeValue(m[<|\"Chains\"->\"A\",\"Residues\"->1|>],\"AtomCoordinateValues\")", //
        "<|A->{{{0.0,0.0,0.0},{1.5,0.5,0.0}}}|>");
  }

  @Test
  public void testParts() {
    define("m", PDB);
    check("BioMoleculeValue(m[<|\"Chains\"->{\"B\",\"A\"},\"Residues\"->-1|>],"
        + "\"ResidueAbbreviations\")", //
        "<|B->{DC},A->{GLY}|>");
    check("BioMoleculeValue(m[<|\"Residues\"->1;;2,\"Atoms\"->\"CA\"|>],\"AtomCounts\")", //
        "<|A->2,B->0,C->0,D->0|>");
    check("BioMolecule(m[<|\"Chains\"->\"B\"|>])", //
        "BioMolecule[Name: A SMALL MADE UP COMPLEX, Chains: 1, Atoms: 3]");
    check("BioMolecule(m[<|\"Chains\"->\"B\"|>])[\"BioSequence\"]", //
        "BioSequence[Type: DNA, Content: AC (2 letters)]");
    check("BioMoleculeValue(m[<|\"Chains\"->\"Q\"|>],\"AtomCounts\")//Head", //
        "BioMoleculeValue");
    check("BioMoleculeValue(m,\"NoSuchProperty\")//Head", //
        "BioMoleculeValue");
  }

  @Test
  public void testDistances() {
    define("m", PDB);
    check("BioMoleculeValue(m[<|\"Chains\"->\"A\"|>],\"BackboneCoordinates\")", //
        "<|A->QuantityArray({{1.5,0.5,0.0},{4.5,4.5,0.0},{4.5,4.5,3.0}},\"Angstroms\")|>");
    check("BioMoleculeValue(m[<|\"Chains\"->\"A\",\"Residues\"->{1,2}|>],"
        + "\"ResidueDistanceMatrix\")", //
        "<|A->QuantityArray({{0.0,5.0},{5.0,0.0}},\"Angstroms\")|>");
  }

  @Test
  public void testAssembly() {
    define("m", PDB);
    check("m[\"AssemblyCount\"]", //
        "1");
    // the ion belongs to the chain A of the file, and one water does
    check("BioMolecule(m[<|\"AssemblyNumber\"->1|>])[\"ChainIDs\"]", //
        "{A,C,D,A-2,C-2,D-2}");
    check("BioMoleculeValue(BioMolecule(m[<|\"AssemblyNumber\"->1|>])[<|\"Chains\"->\"C-2\"|>],"
        + "\"AtomCoordinateValues\")", //
        "<|C-2->{{{1.0,-9.0,14.0}}}|>");
    check("BioMolecule(m[<|\"AssemblyNumber\"->2|>])//Head", //
        "BioMolecule");
  }

  @Test
  public void testMMCIF() {
    define("c", MMCIF);
    check("BioMoleculeValue(c, {\"Name\",\"ModelCount\",\"ChainIDs\",\"AssemblyCount\","
        + "\"CrystallographicSpaceGroup\"})", //
        "{A title on two lines,2,{Aa,W},2,P 1}");
    check("{c[\"ResidueIDs\"],c[\"AuthorResidueIDs\"],c[\"AuthorChainIDs\"]}", //
        "{<|Aa->{2,3},W->{1}|>,<|Aa->{40,40B},W->{301}|>,<|Aa->X,W->X|>}");
    check("c[\"BioSequence\"]", //
        "BioSequence[Type: Peptide, Content: WGS (3 letters)]");
    check("BioMoleculeValue(c[<|\"Model\"->2,\"Residues\"->1|>],\"AtomCoordinateValues\")", //
        "<|Aa->{{{1.0,2.0,4.0}}}|>");
    // operation 1 or 3 after the operations 2 and 3
    check("BioMolecule(c[<|\"AssemblyNumber\"->2|>])[\"AtomCoordinateValues\"][[All,1,1]]", //
        "<|Aa->{11.0,2.0,3.0},Aa-2->{-2.0,11.0,3.0},Aa-3->{-2.0,1.0,3.0},"
            + "Aa-4->{-1.0,-2.0,3.0}|>");
  }

  @Test
  public void testRoundTrip() {
    define("m", PDB);
    define("c", MMCIF);
    check("{BioMolecule(m[\"MMCIFString\"])===m,BioMolecule(c[\"MMCIFString\"])===c,m===c}", //
        "{True,True,False}");
    check("p=BioMolecule(m[\"PDBString\"]);Table(p[k]===m[k],{k,{\"BioSequences\",\"ChainTypes\","
        + "\"AtomLabels\",\"AtomicSymbols\",\"AuthorResidueIDs\",\"AtomCoordinateValues\"}})", //
        "{True,True,True,True,True,True}");
    // the ids of the chains have one letter in the PDB format
    check("c[\"PDBString\"]//Head", //
        "BioMolecule[Name: A title on two lines, Chains: 2, Atoms: 3]");
  }

  @Test
  public void testSerialization() throws Exception {
    BioMoleculeExpr molecule = BioMoleculeExpr.newInstance(StructureReader.parse(PDB));
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
      out.writeObject(molecule);
    }
    try (ObjectInputStream in =
        new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
      assertEquals(molecule, in.readObject());
    }
  }

  @Test
  public void testImportString() {
    String text = PDB.replace("\n", "\\n");
    check("ImportString(\"" + text + "\",\"PDB\")", //
        "BioMolecule[Name: A SMALL MADE UP COMPLEX, Chains: 4, Atoms: 11]");
    check("ImportString(\"" + text + "\",{\"PDB\",\"ChainIDs\"})", //
        "{A,B,C,D}");
  }

  @Test
  public void testNoStructure() {
    check("BioMolecule(\"no structure\")", //
        "BioMolecule(no structure)");
    check("BioMolecule(BioSequence(\"Peptide\",\"GAW\"))", //
        "BioMolecule(BioSequence[Type: Peptide, Content: GAW (3 letters)])");
    check("{BioMoleculeQ(\"GAW\"),BioMoleculeQ(BioMolecule(3))}", //
        "{False,False}");
    define("m", PDB);
    check("BioMoleculeQ(m)", //
        "True");
  }

  // ---------------------------------------------------------------- a peptide with known angles

  /** The torsion angles phi and psi at the residue k. */
  private static double phi(int k) {
    return k < 14 ? -60 : k < 20 ? -120 + 11 * (k - 14) : -110;
  }

  private static double psi(int k) {
    return k < 14 ? -45 : k < 20 ? 130 - 23 * (k - 14) : 125;
  }

  /** The point with this distance from c, angle at c and torsion angle around the axis b-c. */
  private static double[] next(double[] a, double[] b, double[] c, double distance, double angle,
      double torsion) {
    double[] bc = unit(minus(c, b));
    double[] normal = unit(cross(minus(b, a), bc));
    double[] m = cross(normal, bc);
    double x = -distance * Math.cos(Math.toRadians(angle));
    double y = distance * Math.sin(Math.toRadians(angle)) * Math.cos(Math.toRadians(torsion));
    double z = distance * Math.sin(Math.toRadians(angle)) * Math.sin(Math.toRadians(torsion));
    double[] result = new double[3];
    for (int i = 0; i < 3; i++) {
      result[i] = c[i] + x * bc[i] + y * m[i] + z * normal[i];
    }
    return result;
  }

  private static double[] minus(double[] a, double[] b) {
    return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
  }

  private static double[] cross(double[] a, double[] b) {
    return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]};
  }

  private static double[] unit(double[] a) {
    double length = Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]);
    return new double[] {a[0] / length, a[1] / length, a[2] / length};
  }

  /**
   * A peptide of 40 residues, a helix and a strand. With <code>moved</code> it is turned by 90
   * degrees around the z axis and shifted, and the residues 21 to 25 are missing.
   */
  private static String peptide(boolean moved) {
    StringBuilder buf = new StringBuilder();
    double[][] p = {{0, 0, 0}, {1.458, 0, 0}, {2.0, 1.42, 0}};
    int serial = 1;
    for (int k = 0; k < 40; k++) {
      if (k > 0) {
        double[] n = next(p[0], p[1], p[2], 1.329, 116.6, psi(k - 1));
        double[] ca = next(p[1], p[2], n, 1.458, 121.7, 180);
        double[] c = next(p[2], n, ca, 1.525, 111.0, phi(k));
        p = new double[][] {n, ca, c};
      }
      if (moved && k >= 20 && k < 25) {
        continue;
      }
      String residue = k % 3 == 0 ? "ALA" : k % 3 == 1 ? "LEU" : "SER";
      String[] labels = {" N", " CA", " C"};
      for (int i = 0; i < 3; i++) {
        double[] q = moved ? new double[] {7 - p[i][1], p[i][0] - 3, p[i][2] + 11} : p[i];
        buf.append(atom("ATOM", serial++, labels[i], " ", residue, "A", k + 1, q[0], q[1], q[2], 1,
            labels[i].substring(1, 2)));
      }
    }
    return buf.toString();
  }

  @Test
  public void testTorsionAngles() {
    define("r", peptide(false));
    check("Round(QuantityMagnitude(r[\"RamachandranAngles\"][\"A\"][[{1,14,15,38}]]))", //
        "{{-60,-45},{-120,130},{-109,107},{-110,125}}");
    // the first residue has no angle phi, and the last one only phi
    check("r[\"PeptideTorsionAngles\"][\"A\"][[1,1]]", //
        "Missing(NotAvailable)");
    check("r[\"PeptideTorsionAngles\"][\"A\"][[40,{2,3}]]", //
        "{Missing(NotAvailable),Missing(NotAvailable)}");
    check("Round(Abs(QuantityMagnitude(r[\"PeptideTorsionAngles\"][\"A\"][[5,3]])))", //
        "180");
    // no angle across the gap in the chain
    define("s", peptide(true));
    check("{Length(r[\"RamachandranAngles\"][\"A\"]),Length(s[\"RamachandranAngles\"][\"A\"])}", //
        "{38,31}");
  }

  @Test
  public void testAlign() {
    define("r", peptide(false));
    define("s", peptide(true));
    check("a=BioMoleculeAlign(r,s,Automatic,All);Keys(a)", //
        "{BioMolecule,Transformation,RMSError,TMScore,AlignedResidueCount,SequenceIdentity,"
            + "SequenceCharacterAlignment}");
    check("{a[\"AlignedResidueCount\"],a[\"SequenceIdentity\"]}", //
        "{35,1.0}");
    // 35 of the 40 residues of the reference
    check("{Round(a[\"TMScore\"],0.001),QuantityMagnitude(a[\"RMSError\"])<0.002}", //
        "{0.875,True}");
    check("Round(a[\"Transformation\"][{7,-3,11}],0.01)", //
        "{0.0,0.0,0.0}");
    check("a[\"SequenceCharacterAlignment\"]", //
        "ALSALSALSALSALSALSALSALSALSALSALSALSALSA\n"
            + "::::::::::::::::::::     :::::::::::::::\n"
            + "ALSALSALSALSALSALSAL-----LSALSALSALSALSA");
    // the moved structure lies on the reference
    check("d=BioMoleculeAlign(r,s)[\"AtomCoordinateValues\"][\"A\"][[-1]]-"
        + "r[\"AtomCoordinateValues\"][\"A\"][[-1]];Max(Abs(d))<0.005", //
        "True");
    // the other way round all residues are aligned
    check("Round(BioMoleculeAlign(s,r,\"A\"->\"A\",\"TMScore\"),0.001)", //
        "1.0");
  }

  @Test
  public void testAlignMirrorImage() {
    // a mirror image is no rotated copy
    define("r", peptide(false));
    define("t", mirrored(peptide(false)));
    check("BioMoleculeAlign(r,t,Automatic,\"TMScore\")<0.8", //
        "True");
  }

  private static String mirrored(String pdb) {
    StringBuilder buf = new StringBuilder();
    for (String line : pdb.split("\n")) {
      double z = Double.parseDouble(line.substring(46, 54).trim());
      buf.append(line, 0, 46).append(String.format(Locale.ROOT, "%8.3f", -z))
          .append(line.substring(54)).append('\n');
    }
    return buf.toString();
  }

  @Test
  public void testAlignInvalid() {
    define("m", PDB);
    define("r", peptide(false));
    // too few residues
    check("BioMoleculeAlign(m,r,\"B\"->\"A\")//Head", //
        "BioMoleculeAlign");
    check("BioMoleculeAlign(r,r,\"A\"->\"C\")//Head", //
        "BioMoleculeAlign");
    check("BioMoleculeAlign(r,r,Automatic,\"NoSuchProperty\")//Head", //
        "BioMoleculeAlign");
  }

  // ---------------------------------------------------------------- unusual files

  /** The residues 1 to <code>count</code> with their CA atoms, and a TER record. */
  private static String chain(String record, String chain, int count, double x) {
    StringBuilder buf = new StringBuilder();
    for (int k = 1; k <= count; k++) {
      buf.append(atom(record, k, " CA", " ", k % 2 == 0 ? "GLY" : "SER", chain, k, x, 3.8 * k, 0, 1,
          "C"));
    }
    return buf + "TER\n";
  }

  @Test
  public void testPolymersWithoutChainIds() {
    define("m", chain("ATOM", " ", 3, 0) + chain("ATOM", " ", 4, 9)
        + atom("ATOM", 8, "NA", " ", " NA", " ", 1, 1, 1, 1, 1, "NA")
        + atom("ATOM", 9, "NA", " ", " NA", " ", 2, 2, 1, 1, 1, "NA") + "TER\nEND\n");
    check("{m[\"ChainTypes\"],m[\"ResidueCounts\"]}", //
        "{<|A->Peptide,B->Peptide,C->Ligand,D->Ligand|>,<|A->3,B->4,C->1,D->1|>}");
    check("m[\"BioSequences\"][\"B\"]", //
        "BioSequence[Type: Peptide, Content: SGSG (4 letters)]");
  }

  @Test
  public void testLigandsAfterTheirChain() {
    // the second TER belongs to the ligand, which stays one
    define("m", chain("ATOM", "K", 3, 0)
        + atom("HETATM", 5, " C1", " ", "XYL", "K", 50, 1, 1, 1, 1, "C") + "TER\nEND\n");
    check("{m[\"ChainTypes\"],m[\"AuthorChainIDs\"]}", //
        "{<|K->Peptide,A->Ligand|>,<|K->K,A->K|>}");
  }

  @Test
  public void testBlankChainBesideChainA() {
    define("m", chain("ATOM", "A", 3, 0) + chain("ATOM", " ", 5, 9) + "END\n");
    check("m[\"ResidueCounts\"]", //
        "<|A->3,B->5|>");
    define("m", chain("ATOM", " ", 5, 9) + chain("ATOM", "A", 3, 0) + "END\n");
    check("m[\"ResidueCounts\"]", //
        "<|B->5,A->3|>");
  }

  @Test
  public void testElementsWithoutTheirColumns() {
    String ion = atom("HETATM", 1, "HG", " ", " HG", "A", 1, 1, 1, 1, 1, "").stripTrailing();
    String holmium = atom("HETATM", 2, "HO", " ", "HO3", "A", 2, 5, 1, 1, 1, "").stripTrailing();
    String hydrogen = atom("HETATM", 3, "HG11", " ", "VAL", "A", 3, 9, 1, 1, 1, "").stripTrailing();
    define("m", ion + "\n" + holmium + "\n" + hydrogen + "\nEND\n");
    check("m[\"AtomicSymbols\"]", //
        "<|A->{{Hg}},B->{{Ho}},C->{{H}}|>");
  }

  /** An mmCIF file with one chain of glycines with these coordinates and temperature factors. */
  private static String mmcif(double scale, String temperature) {
    StringBuilder buf = new StringBuilder("data_t\nloop_\n");
    for (String column : ("group_PDB id type_symbol label_atom_id label_comp_id label_asym_id "
        + "label_seq_id Cartn_x Cartn_y Cartn_z B_iso_or_equiv").split(" ")) {
      buf.append("_atom_site.").append(column).append('\n');
    }
    for (int k = 1; k <= 8; k++) {
      buf.append("ATOM " + k + " C CA GLY A " + k + " " + scale * k + " " + scale * (k * k % 5)
          + " " + scale * (k % 3) + " " + temperature + "\n");
    }
    return buf.toString();
  }

  @Test
  public void testNumbersTooWideForPDB() {
    define("m", mmcif(1, "1000.5"));
    check("m[\"PDBString\"]//Head", //
        "BioMolecule[Name: , Chains: 1, Atoms: 8]");
    // -999.9996 has nine characters when it is rounded
    define("m", mmcif(-124.99995, "10"));
    check("m[\"PDBString\"]//Head", //
        "BioMolecule[Name: , Chains: 1, Atoms: 8]");
    define("m", mmcif(1000, "999.99"));
    check("BioMolecule(m[\"PDBString\"])[\"AtomCoordinateValues\"]===m[\"AtomCoordinateValues\"]", //
        "True");
  }

  @Test
  public void testAlignFarAwayAtoms() {
    // the distances are too large for a step of 0.5 angstroms, or for a double
    assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
      Structure near = StructureReader.parse(mmcif(3, "10"));
      for (double scale : new double[] {1.0e9, 1.0e25, 1.0e200}) {
        Structure far = StructureReader.parse(mmcif(scale, "10"));
        StructureAligner.Alignment alignment = StructureAligner.align(trace(near), trace(far), () -> {
        });
        assertEquals(scale > 1.0e30, alignment == null);
      }
    });
  }

  private static StructureAligner.Trace trace(Structure structure) {
    return new StructureAligner.Trace(List.copyOf(structure.models.get(0).chains.values()));
  }

  // ---------------------------------------------------------------- parts and order

  @Test
  public void testSymbolAsKeyOfPart() {
    // only without the relaxed syntax the symbol keeps its upper case letter
    EvalEngine engine = EvalEngine.get();
    boolean relaxed = engine.isRelaxedSyntax();
    engine.setRelaxedSyntax(false);
    try {
      IExpr molecule = BioMoleculeExpr.newInstance(StructureReader.parse(PDB));
      IAssociation part = F.assoc(F.list(F.Rule(F.symbol("Chains"), F.stringx("B"))));
      IExpr selected = F.unaryAST1(molecule, part);
      assertEquals("<|B->2|>", engine.evaluate(
          F.binaryAST2(S.BioMoleculeValue, selected, F.stringx("ResidueCounts"))).toString());
      assertEquals("BioMolecule[Name: A SMALL MADE UP COMPLEX, Chains: 1, Atoms: 3]",
          engine.evaluate(F.unaryAST1(S.BioMolecule, selected)).toString());
    } finally {
      engine.setRelaxedSyntax(relaxed);
    }
  }

  @Test
  public void testNoChains() {
    define("m", PDB);
    check("BioMolecule(m[<|\"Chains\"->{}|>])//Head", //
        "BioMolecule");
    check("BioMoleculeQ(BioMolecule(m[<|\"Chains\"->{}|>]))", //
        "False");
  }

  @Test
  public void testUnionOfMolecules() {
    define("m", PDB);
    define("c", MMCIF);
    // two molecules with the same name
    define("p", chain("ATOM", "A", 3, 0));
    define("q", chain("ATOM", "A", 4, 0));
    check("Length(Union({m,c,p,m,q,p}))", //
        "4");
    check("{Length(Intersection({p,q},{q})),Intersection({p,q},{q})==={q},Sort({m,c})===Sort({c,m})}", //
        "{1,True,True}");
  }

  // ---------------------------------------------------------------- files

  @Test
  public void testExportString() {
    define("m", PDB);
    check("ExportString(m,\"PDB\")===m[\"PDBString\"]", //
        "True");
    check("BioMolecule(ExportString(m,\"MMCIF\"))===m", //
        "True");
    check("ExportString(\"the text\",\"PDB\")", //
        "the text");
    check("ExportString({1,2},\"MMCIF\")", //
        "$Failed");
    // the ids of the chains are too long
    define("c", MMCIF);
    check("ExportString(c,\"PDB\")", //
        "$Failed");
  }

  @Test
  public void testImportWithoutStructure() {
    String crystal = "data_salt\\n_cell_length_a 5.64\\nloop_\\n_atom_site_label\\nNa1\\n";
    check("StringLength(ImportString(\"" + crystal + "\",\"CIF\"))", //
        "57");
    check("ImportString(\"" + crystal + "\",{\"CIF\",\"ChainIDs\"})", //
        "$Failed");
    check("ImportString(\"no structure\",\"MMCIF\")", //
        "$Failed");
    check("ImportString(\"no structure\",\"PDB\")", //
        "$Failed");
  }
}
