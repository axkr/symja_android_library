package org.matheclipse.core.io;

import java.io.OutputStream;
import java.util.List;
import java.util.function.ToDoubleBiFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The parts of <code>matheclipse-bio</code> which functions of <code>matheclipse-core</code> use:
 * the <code>FASTA</code>, <code>GENBANK</code>, <code>PDB</code> and <code>MMCIF</code> formats of
 * <code>ImportString</code>, <code>Export</code> and <code>ExportString</code>, and the substitution matrices of the sequence
 * alignment functions; and the properties of a peptide sequence for the <code>ProteinData</code> of
 * <code>matheclipse-chem</code>.
 *
 * <p>
 * Core must not depend on <code>matheclipse-bio</code>, so the dependency is inverted:
 * <code>BioInit.init()</code> installs an implementation here and core calls it through this
 * interface. Exactly the pattern <code>IOInit</code> already uses for
 * <code>Config.PRIME_FACTORS</code>.
 *
 * <p>
 * While no implementation is installed, those formats and the named matrices are unsupported.
 */
public interface BioSequenceFormat {

  /** The elements of <code>Import(file, {"PDB", element})</code>, and the same for "MMCIF". */
  List<String> STRUCTURE_ELEMENTS = List.of("BioMolecule", "BioSequences", "ChainIDs", "Name",
      "ResidueAbbreviations", "AtomicSymbols", "AtomCoordinates", "AtomLabels");

  /**
   * The elements of <code>Import(file, {"FASTA", element})</code>, and <code>"Elements"</code> for
   * their list. Without an element the result is <code>"Sequence"</code>, a list of strings.
   */
  List<String> FASTA_ELEMENTS = List.of("Accession", "BioSequence", "Data", "Header",
      "LabeledData", "Length", "Plaintext", "Sequence");

  /**
   * Write <code>expr</code> - a biomolecular sequence, a list of them or a list of rules
   * <code>header -&gt; sequence</code> - in FASTA format.
   *
   * @return <code>false</code> if <code>expr</code> is not a sequence, or writing failed
   */
  boolean exportFASTA(OutputStream out, IExpr expr);

  /**
   * Read the records of a FASTA file.
   *
   * @param text the content of the file
   * @param element one of {@link #FASTA_ELEMENTS} or <code>""</code>
   * @return {@link org.matheclipse.core.expression.F#NIL} if <code>text</code> is no FASTA file
   */
  @AllowNIL
  IExpr importFASTA(String text, String element);

  /**
   * Read the records of a GenBank file as a list of rules <code>accession -&gt; sequence</code>.
   *
   * @param text the content of the file
   * @return {@link org.matheclipse.core.expression.F#NIL} if <code>text</code> can't be read
   */
  @AllowNIL
  IExpr importGenBank(String text);

  /**
   * Read the structure of a biomolecule.
   *
   * @param text the content of the file
   * @param pdb <code>true</code> for the PDB and <code>false</code> for the mmCIF format
   * @param element one of {@link #STRUCTURE_ELEMENTS}, <code>"Elements"</code> or <code>""</code>
   * @param symbol the function which prints the messages
   * @return <code>$Failed</code> with a message if <code>text</code> can't be read
   */
  @AllowNIL
  IExpr importStructure(String text, boolean pdb, String element, ISymbol symbol,
      EvalEngine engine);

  /**
   * The text of a file with the structure of a biomolecule.
   *
   * @param pdb <code>true</code> for the PDB and <code>false</code> for the mmCIF format
   * @param symbol the function which prints the messages
   * @return <code>null</code> with a message if <code>expr</code> can't be written in the format
   */
  String exportStructure(IExpr expr, boolean pdb, ISymbol symbol, EvalEngine engine);

  /**
   * The substitution matrix with this name, for example <code>"BLOSUM62"</code>.
   *
   * @return the score of two letters in upper case, where <code>""</code> stands for a gap,
   *         <code>NaN</code> for a letter without a score, or
   *         <code>null</code> if there is no such matrix
   */
  ToDoubleBiFunction<String, String> similarityMatrix(String name);

  /**
   * Evaluate <code>ProteinData(sequence)</code> or <code>ProteinData(sequence, property)</code> for
   * a biomolecular sequence.
   *
   * @return {@link org.matheclipse.core.expression.F#NIL} if the call stays unevaluated
   */
  @AllowNIL
  IExpr peptideProperty(IAST ast, EvalEngine engine);

  /** Install the implementation. Called from <code>org.matheclipse.bio.BioInit</code>. */
  static void install(BioSequenceFormat format) {
    BioSequenceFormatHolder.instance = format;
  }

  /** @return the installed implementation, or <code>null</code> */
  static BioSequenceFormat get() {
    return BioSequenceFormatHolder.instance;
  }
}

/** The implementation, or <code>null</code> when <code>matheclipse-bio</code> is not present. */
final class BioSequenceFormatHolder {
  static volatile BioSequenceFormat instance;

  private BioSequenceFormatHolder() {}
}
