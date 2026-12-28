package org.matheclipse.bio.convert;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.biojava.nbio.core.sequence.compound.AminoAcidCompoundSet;
import org.biojava.nbio.core.sequence.compound.RNACompoundSet;
import org.biojava.nbio.core.sequence.io.IUPACParser;
import org.biojava.nbio.core.sequence.io.IUPACParser.IUPACTable;
import org.biojava.nbio.core.sequence.transcription.Table;
import org.biojava.nbio.core.sequence.transcription.Table.Codon;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Resolves genetic-code specifications onto BioJava's {@link IUPACTable}s, and inverts a table for
 * back-translation.
 */
public class GeneticCodeTables {

  /** The NCBI "Standard" translation table, id 1. */
  private static final int STANDARD_TABLE_ID = 1;

  /** The bases in the order of the NCBI tables. */
  private static final String BASES = "UCAG";

  private static final Pattern CODON = Pattern.compile("[ACGU]{3}");

  private static final Pattern AMINO_ACID = Pattern.compile("[A-Z*]");

  /**
   * Genetic-code names which do not match BioJava's, mapped onto the BioJava name. BioJava ships
   * table 1 as <code>UNIVERSAL</code>; NCBI calls it <code>Standard</code>. Everything else lines
   * up once case and underscores are ignored, see {@link #normalize(String)}.
   */
  private static final String[][] NAME_ALIASES = { //
      {"STANDARD", "UNIVERSAL"}, //
      {"STANDARDCODE", "UNIVERSAL"}, //
      {"EUBACTERIAL", "BACTERIAL"}, //
      {"BACTERIALANDPLANTPLASTID", "BACTERIAL"}, //
      {"MOLDPROTOZOANANDCOELENTERATEMITOCHONDRIAL", "MOLD_MITOCHONDRIAL"}};

  /**
   * Resolve a genetic-code specification: an NCBI table number, or a table name such as
   * <code>"Standard"</code> or <code>"VertebrateMitochondrial"</code>.
   *
   * @return the table, or <code>null</code> if <code>spec</code> matches none
   */
  private static IUPACTable resolve(IExpr spec) {
    IUPACParser parser = IUPACParser.getInstance();
    if (spec.isInteger()) {
      int id = spec.toIntDefault();
      if (id != Integer.MIN_VALUE) {
        for (IUPACTable table : parser.getTables()) {
          if (table.getId() != null && table.getId().intValue() == id) {
            return table;
          }
        }
      }
      return null;
    }
    if (spec.isString()) {
      String name = normalize(spec.toString());
      for (int i = 0; i < NAME_ALIASES.length; i++) {
        if (NAME_ALIASES[i][0].equals(name)) {
          name = normalize(NAME_ALIASES[i][1]);
          break;
        }
      }
      for (IUPACTable table : parser.getTables()) {
        if (table.getName() != null && normalize(table.getName()).equals(name)) {
          return table;
        }
      }
    }
    return null;
  }

  /**
   * BioJava's table names use underscores and upper case (<code>"VERTEBRATE_MITOCHONDRIAL"</code>),
   * Symja uses camel case (<code>"VertebrateMitochondrial"</code>). Strip case and non-alphanumeric
   * characters so both spellings resolve to the same key.
   */
  private static String normalize(String s) {
    StringBuilder buf = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char ch = s.charAt(i);
      if (Character.isLetterOrDigit(ch)) {
        buf.append(Character.toUpperCase(ch));
      }
    }
    return buf.toString();
  }

  /**
   * The amino acid of each codon in a genetic code.
   *
   * @param spec
   *        <ul>
   *        <li><code>Automatic</code>, the standard code
   *        <li>the number or the name of a table, also as
   *        <code>Entity("GeneticTranslationTable", name)</code>
   *        <li>a string with the 64 amino acids of the codons in the order <code>TTT</code>,
   *        <code>TTC</code>, <code>TTA</code>, <code>TTG</code>, <code>TCT</code>, ..., in which the
   *        NCBI prints its tables
   *        <li>an association <code>&lt;|codon -&gt; amino acid, ...|&gt;</code>
   *        </ul>
   * @return the RNA codons with the letters of their amino acids, <code>*</code> for a stop codon, or
   *         <code>null</code> if <code>spec</code> is no genetic code
   */
  public static Map<String, String> codonTable(IExpr spec) {
    if (spec == S.Automatic) {
      return codonTable(IUPACParser.getInstance().getTable(STANDARD_TABLE_ID));
    }
    if (spec.isAST(S.Entity, 3) && spec.first().isString()
        && spec.first().toString().equals("GeneticTranslationTable")) {
      return spec.second().isString() ? codonTable(spec.second()) : null;
    }
    if (spec.isAssociation()) {
      Map<String, String> result = new LinkedHashMap<String, String>();
      IAssociation association = (IAssociation) spec;
      for (int i = 1; i < association.size(); i++) {
        IAST rule = association.getRule(i);
        if (!rule.first().isString() || !rule.second().isString()) {
          return null;
        }
        String codon = rule.first().toString().toUpperCase(Locale.ROOT).replace('T', 'U');
        String aminoAcid = rule.second().toString().toUpperCase(Locale.ROOT).replace('.', '*');
        if (!CODON.matcher(codon).matches() || !AMINO_ACID.matcher(aminoAcid).matches()) {
          return null;
        }
        result.put(codon, aminoAcid);
      }
      return result.isEmpty() ? null : result;
    }
    if (spec.isString() && spec.toString().length() == 64) {
      String aminoAcids = spec.toString().toUpperCase(Locale.ROOT).replace('.', '*');
      Map<String, String> result = new LinkedHashMap<String, String>();
      for (int i = 0; i < 64; i++) {
        String aminoAcid = aminoAcids.substring(i, i + 1);
        if (!AMINO_ACID.matcher(aminoAcid).matches()) {
          return null;
        }
        result.put("" + BASES.charAt(i / 16) + BASES.charAt(i / 4 % 4) + BASES.charAt(i % 4),
            aminoAcid);
      }
      return result;
    }
    IUPACTable table = resolve(spec);
    return table == null ? null : codonTable(table);
  }

  private static Map<String, String> codonTable(Table table) {
    Map<String, String> result = new LinkedHashMap<String, String>();
    for (Codon codon : table.getCodons(RNACompoundSet.getRNACompoundSet(),
        AminoAcidCompoundSet.getAminoAcidCompoundSet())) {
      result.put(codon.getTriplet().toString(),
          codon.isStop() ? "*" : codon.getAminoAcid().getShortName());
    }
    return result;
  }

  /**
   * Invert a genetic code: amino acid letter to the RNA codons which encode it, in the order of the
   * table. The stop codons are collected under <code>"*"</code>.
   */
  public static Map<String, List<String>> aminoAcidToCodons(Map<String, String> codonTable) {
    Map<String, List<String>> result = new LinkedHashMap<String, List<String>>();
    codonTable.forEach((codon, aminoAcid) -> result
        .computeIfAbsent(aminoAcid, x -> new ArrayList<String>()).add(codon));
    return result;
  }

  private GeneticCodeTables() {}
}
