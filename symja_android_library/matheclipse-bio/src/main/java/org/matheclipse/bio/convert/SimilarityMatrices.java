package org.matheclipse.bio.convert;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.biojava.nbio.core.alignment.matrices.SubstitutionMatrixHelper;
import org.biojava.nbio.core.alignment.template.SubstitutionMatrix;
import org.biojava.nbio.core.sequence.template.Compound;

/**
 * Wraps the substitution matrices shipped in <code>biojava-core</code> so they can be looked up by
 * the <code>SimilarityRules</code> name and scored by plain letters.
 */
public class SimilarityMatrices {

  /** A matrix looked up by letter rather than by BioJava compound. */
  public static class Lookup {

    private final SubstitutionMatrix<? extends Compound> fMatrix;

    /** Whether the letters are nucleotides, and amino acids otherwise. */
    private final boolean fNucleotides;

    /** Whether the matrix scores a gap, with its row for the stop *. */
    private final boolean fGaps;

    Lookup(SubstitutionMatrix<? extends Compound> matrix, boolean nucleotides) {
      this(matrix, nucleotides, !nucleotides);
    }

    Lookup(SubstitutionMatrix<? extends Compound> matrix, boolean nucleotides, boolean gaps) {
      fGaps = gaps;
      fMatrix = matrix;
      fNucleotides = nucleotides;
    }

    /** The matrices of nucleotides are written for DNA, those of amino acids with the stop *. */
    private Compound compound(String letter) {
      if (letter.isEmpty() ? !fGaps : !letter.equals(letter.toUpperCase(Locale.ROOT))) {
        return null;
      }
      String key = letter.isEmpty() ? "*"
          : fNucleotides ? letter.replace('U', 'T') : letter.replace('.', '*');
      return fMatrix.getCompoundSet().getCompoundForString(key);
    }

    /**
     * @return the substitution score of the two letters in upper case, where an empty string stands
     *         for a gap, or <code>NaN</code> when either of them is not in this matrix
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public double score(String a, String b) {
      try {
        Compound first = compound(a);
        Compound second = compound(b);
        if (first == null || second == null) {
          return Double.NaN;
        }
        if (a.isEmpty() != b.isEmpty() && first.equals(second)) {
          // a stop beside a gap is no match of two stops
          return Double.NaN;
        }
        return ((SubstitutionMatrix) fMatrix).getValue(first, second);
      } catch (RuntimeException e) {
        return Double.NaN;
      }
    }
  }

  /**
   * Resolve a matrix name. Names are compared ignoring case and non-alphanumeric characters, so
   * <code>"NUC.4.4"</code>, <code>"NUC44"</code> and <code>"nuc_4_4"</code> all resolve.
   *
   * @return <code>null</code> if no matrix has that name
   */
  public static Lookup byName(String name) {
    String key = normalize(name);
    if ("BLOSUM30".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum30(), false);
    }
    if ("BLOSUM35".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum35(), false);
    }
    if ("BLOSUM40".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum40(), false);
    }
    if ("BLOSUM45".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum45(), false);
    }
    if ("BLOSUM50".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum50(), false);
    }
    if ("BLOSUM55".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum55(), false);
    }
    if ("BLOSUM60".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum60(), false);
    }
    if ("BLOSUM62".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum62(), false);
    }
    if ("BLOSUM65".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum65(), false);
    }
    if ("BLOSUM70".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum70(), false);
    }
    if ("BLOSUM75".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum75(), false);
    }
    if ("BLOSUM80".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum80(), false);
    }
    if ("BLOSUM85".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum85(), false);
    }
    if ("BLOSUM90".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum90(), false);
    }
    if ("BLOSUM100".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getBlosum100(), false);
    }
    if ("PAM250".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getPAM250(), false);
    }
    if ("GONNET250".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getGonnet250(), false);
    }
    if ("IDENTITY".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getIdentity(), false, false);
    }
    if ("NUC42".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getNuc4_2(), true);
    }
    if ("NUC44".equals(key)) {
      return new Lookup(SubstitutionMatrixHelper.getNuc4_4(), true);
    }
    return null;
  }

  /** The names {@link #byName(String)} accepts. */
  public static List<String> names() {
    List<String> names = new ArrayList<String>();
    names.add("BLOSUM30");
    names.add("BLOSUM35");
    names.add("BLOSUM40");
    names.add("BLOSUM45");
    names.add("BLOSUM50");
    names.add("BLOSUM55");
    names.add("BLOSUM60");
    names.add("BLOSUM62");
    names.add("BLOSUM65");
    names.add("BLOSUM70");
    names.add("BLOSUM75");
    names.add("BLOSUM80");
    names.add("BLOSUM85");
    names.add("BLOSUM90");
    names.add("BLOSUM100");
    names.add("PAM250");
    names.add("GONNET250");
    names.add("Identity");
    names.add("NUC.4.2");
    names.add("NUC.4.4");
    return names;
  }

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

  private SimilarityMatrices() {}
}
