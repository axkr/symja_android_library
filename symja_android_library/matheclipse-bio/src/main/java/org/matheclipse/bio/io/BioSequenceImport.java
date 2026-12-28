package org.matheclipse.bio.io;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.biojava.nbio.core.exceptions.CompoundNotFoundException;
import org.biojava.nbio.core.sequence.DNASequence;
import org.biojava.nbio.core.sequence.ProteinSequence;
import org.biojava.nbio.core.sequence.compound.AmbiguityDNACompoundSet;
import org.biojava.nbio.core.sequence.compound.AminoAcidCompound;
import org.biojava.nbio.core.sequence.compound.AminoAcidCompoundSet;
import org.biojava.nbio.core.sequence.compound.NucleotideCompound;
import org.biojava.nbio.core.sequence.io.DNASequenceCreator;
import org.biojava.nbio.core.sequence.io.GenbankReader;
import org.biojava.nbio.core.sequence.io.GenericGenbankHeaderParser;
import org.biojava.nbio.core.sequence.io.ProteinSequenceCreator;
import org.biojava.nbio.core.sequence.template.Sequence;
import org.matheclipse.bio.expression.data.BioSequenceExpr;
import org.matheclipse.bio.expression.data.BioSequenceType;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.io.BioSequenceFormat;

/**
 * FASTA and GenBank readers and writers, so <code>Import</code> and <code>Export</code> can handle
 * biomolecular sequence files. This is the only place the <code>matheclipse-io</code> module reaches
 * into <code>matheclipse-bio</code> for file formats.
 */
public class BioSequenceImport {

  /** The number of letters in a line of an exported FASTA file. */
  private static final int FASTA_LINE_LENGTH = 70;

  /** The letters of a nucleotide sequence, the degenerate ones and the gap included. */
  private static final String NUCLEOTIDE_LETTERS = "ACGTURYSWKMBDHVNX-";

  /** The letters of a sequence with gaps and stops. */
  private static final Pattern LETTERS = Pattern.compile("[A-Za-z.*-]*");

  /** The first line of a GenBank record of a protein gives its length in amino acids. */
  private static final Pattern PROTEIN_LOCUS =
      Pattern.compile("^LOCUS\\s+\\S+\\s+\\d+\\s+aa\\b", Pattern.MULTILINE);

  /** The tags of the databases in an NCBI identifier. */
  private static final Set<String> DATABASES =
      Set.of("dbj", "emb", "gb", "gi", "gnl", "lcl", "pdb", "pir", "prf", "ref", "sp", "tr");

  /** One record of a FASTA file. */
  private static final class FastaRecord {
    final String header;
    final StringBuilder letters = new StringBuilder();
    /** The lines behind the header. */
    final StringBuilder plaintext = new StringBuilder();

    FastaRecord(String header) {
      this.header = header;
    }

    /**
     * The accession of an NCBI identifier like <code>sp|accession|name</code> or
     * <code>gi|number|gb|accession|locus</code> in the header, or else <code>None</code>.
     */
    IExpr accession() {
      String id = header.split("\\s+", 2)[0];
      String[] fields = id.split("\\|");
      int database = fields.length > 2 && "gi".equals(fields[0]) ? 2 : 0;
      if (fields.length <= database + 1 || !DATABASES.contains(fields[database])) {
        return S.None;
      }
      // the accession of "pir" and "prf" is empty, and "gnl" names the database first
      boolean skip = fields[database + 1].isEmpty() || "gnl".equals(fields[database]);
      int index = database + (skip ? 2 : 1);
      return index < fields.length ? F.stringx(fields[index]) : S.None;
    }
  }

  /**
   * Read a FASTA file.
   *
   * @param file the file to read
   * @param element the element to import or <code>""</code>
   * @return see {@link #importFASTA(String, String)}
   */
  public static @AllowNIL IExpr importFASTA(File file, String element) throws IOException {
    return importFASTA(read(file), element);
  }

  /**
   * Read the records of a FASTA file. The sequences of a file are DNA or RNA if nearly all of its
   * letters are nucleotides, and peptides otherwise.
   *
   * @param text the content of the file
   * @param element an element of the format, <code>"Elements"</code> for their list, or
   *        <code>""</code> for <code>"Sequence"</code>
   * @return {@link F#NIL} if <code>text</code> has no records or a letter is in no alphabet
   */
  public static @AllowNIL IExpr importFASTA(String text, String element) {
    if (element.equals("Elements")) {
      List<String> elements = BioSequenceFormat.FASTA_ELEMENTS;
      return F.mapRange(0, elements.size(), i -> F.stringx(elements.get(i)));
    }
    List<FastaRecord> records = parseFASTA(text);
    if (records == null) {
      return F.NIL;
    }
    if (element.equals("Data")) {
      return F.list(importFASTA(text, "Header"), importFASTA(text, "Sequence"));
    }
    boolean nucleotides = isNucleotideFile(records);
    IASTAppendable result = F.ListAlloc(records.size());
    try {
      for (FastaRecord record : records) {
        String letters = record.letters.toString().toUpperCase(Locale.ROOT);
        switch (element) {
          case "Accession":
            result.append(record.accession());
            break;
          case "BioSequence":
            result.append(sequence(letters, nucleotides));
            break;
          case "Header":
            result.append(F.stringx(record.header));
            break;
          case "LabeledData":
            result.append(F.Rule(F.stringx(record.header), F.stringx(letters)));
            break;
          case "Length":
            result.append(F.ZZ(letters.length()));
            break;
          case "Plaintext":
            result.append(F.stringx(record.plaintext.toString()));
            break;
          case "":
          case "Sequence":
            result.append(F.stringx(letters));
            break;
          default:
            return F.NIL;
        }
      }
    } catch (CompoundNotFoundException e) {
      return F.NIL;
    }
    return result;
  }

  /** @return <code>null</code> if there are letters before the first header, or no header */
  private static List<FastaRecord> parseFASTA(String text) {
    List<FastaRecord> records = new ArrayList<FastaRecord>();
    FastaRecord record = null;
    for (String textLine : text.split("\\R")) {
      String line = textLine.trim();
      if (line.startsWith(">")) {
        record = new FastaRecord(line.substring(1).trim());
        records.add(record);
      } else if (!line.isEmpty() && !line.startsWith(";")) {
        if (record == null) {
          return null;
        }
        record.letters.append(line.replaceAll("\\s+", ""));
        record.plaintext.append(textLine).append('\n');
      }
    }
    return records.isEmpty() ? null : records;
  }

  /**
   * Every letter of the degenerate nucleotide alphabet but <code>U</code>, <code>B</code> and
   * <code>X</code> stands for an amino acid too, so the plain bases have to prevail.
   */
  private static boolean isNucleotideFile(List<FastaRecord> records) {
    long total = 0;
    long bases = 0;
    for (FastaRecord record : records) {
      for (int i = 0; i < record.letters.length(); i++) {
        char ch = Character.toUpperCase(record.letters.charAt(i));
        if (NUCLEOTIDE_LETTERS.indexOf(ch) < 0) {
          return false;
        }
        if (ch != '-') {
          total++;
          if ("ACGTUN".indexOf(ch) >= 0) {
            bases++;
          }
        }
      }
    }
    return 10 * bases >= 9 * total;
  }

  private static BioSequenceExpr sequence(String letters, boolean nucleotides)
      throws CompoundNotFoundException {
    BioSequenceType type = BioSequenceType.PEPTIDE;
    if (nucleotides) {
      type = letters.toUpperCase(Locale.ROOT).indexOf('U') >= 0 ? BioSequenceType.RNA
          : BioSequenceType.DNA;
    }
    return BioSequenceExpr.newSequence(type, letters);
  }

  /** Read a GenBank file, see {@link #importGenBank(String)}. */
  public static @AllowNIL IExpr importGenBank(File file) throws IOException {
    return importGenBank(read(file));
  }

  /**
   * Read the records of a GenBank or GenPept file.
   *
   * @return a list of <code>accession -&gt; BioSequence</code> rules, or {@link F#NIL} on failure
   */
  public static @AllowNIL IExpr importGenBank(String text) {
    ByteArrayInputStream in = new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    try {
      if (PROTEIN_LOCUS.matcher(text).find()) {
        return toRuleList(new GenbankReader<ProteinSequence, AminoAcidCompound>(in,
            new GenericGenbankHeaderParser<ProteinSequence, AminoAcidCompound>(),
            new ProteinSequenceCreator(AminoAcidCompoundSet.getAminoAcidCompoundSet())).process(),
            BioSequenceType.PEPTIDE);
      }
      return toRuleList(new GenbankReader<DNASequence, NucleotideCompound>(in,
          new GenericGenbankHeaderParser<DNASequence, NucleotideCompound>(),
          new DNASequenceCreator(AmbiguityDNACompoundSet.getDNACompoundSet())).process(),
          BioSequenceType.DNA);
    } catch (IOException | CompoundNotFoundException | RuntimeException e) {
      Errors.rethrowsInterruptException(e);
      return F.NIL;
    }
  }

  private static @AllowNIL IExpr toRuleList(Map<String, ? extends Sequence<?>> sequences,
      BioSequenceType type) throws CompoundNotFoundException {
    if (sequences == null || sequences.isEmpty()) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc(sequences.size());
    for (Map.Entry<String, ? extends Sequence<?>> entry : sequences.entrySet()) {
      result.append(F.Rule(F.stringx(entry.getKey()),
          BioSequenceExpr.newSequence(type, entry.getValue().getSequenceAsString())));
    }
    return result;
  }

  private static String read(File file) throws IOException {
    // the headers may hold any text, which must not stop the import
    return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
  }

  /**
   * Write one or more sequences as FASTA.
   *
   * @param expr a {@link BioSequenceExpr}, a string of letters, a rule
   *        <code>header -&gt; sequence</code> or a list of them
   * @return <code>true</code> when everything was written
   */
  public static boolean exportFASTA(OutputStream out, IExpr expr) {
    StringBuilder buf = new StringBuilder();
    if (expr.isList()) {
      IAST list = (IAST) expr;
      for (int i = 1; i < list.size(); i++) {
        if (!appendRecord(buf, list.get(i), i)) {
          return false;
        }
      }
    } else if (!appendRecord(buf, expr, 1)) {
      return false;
    }
    try {
      out.write(buf.toString().getBytes(StandardCharsets.UTF_8));
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  /** Append a record; without a header it is <code>Sequence n</code>. */
  private static boolean appendRecord(StringBuilder buf, IExpr expr, int number) {
    String header = "Sequence " + number;
    IExpr sequence = expr;
    if (expr.isRuleAST()) {
      if (!expr.first().isString()) {
        return false;
      }
      header = expr.first().toString().replaceAll("\\R", " ");
      sequence = expr.second();
    }
    String letters;
    if (sequence instanceof BioSequenceExpr) {
      letters = ((BioSequenceExpr) sequence).getSequenceAsString();
    } else if (sequence.isString() && LETTERS.matcher(sequence.toString()).matches()) {
      letters = sequence.toString();
    } else {
      return false;
    }
    buf.append('>').append(header).append('\n');
    for (int i = 0; i < letters.length(); i += FASTA_LINE_LENGTH) {
      buf.append(letters, i, Math.min(letters.length(), i + FASTA_LINE_LENGTH)).append('\n');
    }
    return true;
  }

  private BioSequenceImport() {}
}
