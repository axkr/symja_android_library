package org.matheclipse.bio.builtin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.biojava.nbio.core.exceptions.CompoundNotFoundException;
import org.matheclipse.bio.convert.GeneticCodeTables;
import org.matheclipse.bio.expression.data.BioSequenceExpr;
import org.matheclipse.bio.expression.data.BioSequenceType;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.graphics.CurvePrimitives;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Tier 1 of the <code>matheclipse-bio</code> module: construction and transformation of
 * biomolecular sequences, backed by <code>biojava-core</code>.
 */
public class BioSequenceFunctions {

  /** Default cap on generated sequence lists. */
  private static final int DEFAULT_MAX_ITEMS = 10000;

  /** Cap on the length of a sequence of wildcard letters, <code>BioSequence(type, n)</code>. */
  private static final int MAX_WILDCARD_LENGTH = 10000000;

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.BioSequence.setEvaluator(new BioSequence());
      S.BioSequenceQ.setEvaluator(new BioSequenceQ());
      S.RandomInstance.setEvaluator(new RandomInstance());
      S.BioSequenceComplement.setEvaluator(new BioSequenceComplement());
      S.BioSequenceReverseComplement.setEvaluator(new BioSequenceReverseComplement());
      S.BioSequenceTranscribe.setEvaluator(new BioSequenceTranscribe());
      S.BioSequenceTranslate.setEvaluator(new BioSequenceTranslate());
      S.BioSequenceBackTranslateList.setEvaluator(new BioSequenceBackTranslateList());
      S.BioSequenceInstances.setEvaluator(new BioSequenceInstances());
      S.BioSequenceModify.setEvaluator(new BioSequenceModify());
    }
  }

  /** The IUPAC ambiguity letters, mapped to the unambiguous letters each one stands for. */
  private static final String[][] DNA_AMBIGUITY = { //
      {"A", "A"}, {"C", "C"}, {"G", "G"}, {"T", "T"}, //
      {"R", "AG"}, {"Y", "CT"}, {"S", "CG"}, {"W", "AT"}, {"K", "GT"}, {"M", "AC"}, //
      {"B", "CGT"}, {"D", "AGT"}, {"H", "ACT"}, {"V", "ACG"}, {"N", "ACGT"}};

  private static final String[][] RNA_AMBIGUITY = { //
      {"A", "A"}, {"C", "C"}, {"G", "G"}, {"U", "U"}, //
      {"R", "AG"}, {"Y", "CU"}, {"S", "CG"}, {"W", "AU"}, {"K", "GU"}, {"M", "AC"}, //
      {"B", "CGU"}, {"D", "AGU"}, {"H", "ACU"}, {"V", "ACG"}, {"N", "ACGU"}};

  /** The amino acid letters; the wildcard <code>X</code> stands for all of them. */
  private static final String[][] PEPTIDE_AMBIGUITY = peptideAmbiguity();

  private static String[][] peptideAmbiguity() {
    String standard = "ACDEFGHIKLMNPQRSTVWY";
    List<String[]> table = new ArrayList<String[]>();
    for (String letter : (standard + "UO.").split("")) {
      table.add(new String[] {letter, letter});
    }
    table.add(new String[] {"B", "DN"});
    table.add(new String[] {"J", "IL"});
    table.add(new String[] {"Z", "EQ"});
    table.add(new String[] {"X", "ACDEFGHIKLMNOPQRSTUVWY"});
    return table.toArray(new String[0][]);
  }

  /**
   * <code>BioSequence("letters")</code> infers the type;
   * <code>BioSequence("type", "letters")</code> builds the named type and
   * <code>BioSequence("type", "letters", {bonds})</code> a sequence with bonds.
   */
  private static class BioSequence extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr arg1 = ast.arg1();
        if (arg1 instanceof BioSequenceExpr) {
          return arg1;
        }
        if (arg1.isString()) {
          BioSequenceExpr result =
              BioSequenceExpr.inferSequence(arg1.toString());
          if (result != null) {
            return result;
          }
          return Errors.printMessage(ast.topHead(), "bioseq", F.List(arg1), engine);
        }
        return F.NIL;
      }
      if (ast.isAST3() && !ast.arg3().isList()) {
        return invalidBonds(ast.arg3(), engine);
      }
      if (ast.arg1().isString()
          && (ast.arg2().isString() || ast.arg2().isInteger())) {
        String typeStr = ast.arg1().toString();
        BioSequenceType type = BioSequenceType.of(typeStr);
        if (type == null) {
          return Errors.printMessage(ast.topHead(), "biotype", F.List(ast.arg1()), engine);
        }
        String sequenceStr = letters(type, ast.arg2());
        if (sequenceStr == null) {
          return F.NIL;
        }
        try {
          BioSequenceExpr sequence = BioSequenceExpr.newSequence(type, sequenceStr);
          return ast.isAST3() ? withBonds(sequence, (IAST) ast.arg3(), engine) : sequence;
        } catch (CompoundNotFoundException e) {
          return Errors.printMessage(ast.topHead(), "bioseq", F.List(ast.arg2()), engine);
        }
      }
      return F.NIL;
    }

    /**
     * The letters of a sequence of <code>type</code>; a length <code>n</code> stands for
     * <code>n</code> wildcard letters.
     *
     * @return <code>null</code> for a length which is negative or too large
     */
    private static String letters(BioSequenceType type, IExpr letters) {
      if (letters.isInteger()) {
        int n = letters.toIntDefault();
        if (n < 0 || n > Math.min(Config.MAX_AST_SIZE, MAX_WILDCARD_LENGTH)) {
          return null;
        }
        return (type == BioSequenceType.PEPTIDE ? "X" : "N").repeat(n);
      }
      return letters.toString();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  private static class BioSequenceQ extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.booleSymbol(ast.arg1() instanceof BioSequenceExpr);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>BioSequenceComplement(seq)</code> — the base-paired complement, same 5'->3' order. */
  private static class BioSequenceComplement extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      BioSequenceExpr seq = nucleotideArg(ast, 1, engine);
      if (seq == null) {
        return F.NIL;
      }
      String complement = complementOf(seq.getSequenceAsString(), seq.getType());
      return rebuild(ast, seq.getType(), complement, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>BioSequenceReverseComplement(seq)</code> — the complement, read 3'->5'. */
  private static class BioSequenceReverseComplement extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      BioSequenceExpr seq = nucleotideArg(ast, 1, engine);
      if (seq == null) {
        return F.NIL;
      }
      String complement = complementOf(seq.getSequenceAsString(), seq.getType());
      String reversed = new StringBuilder(complement).reverse().toString();
      return rebuild(ast, seq.getType(), reversed, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /** <code>BioSequenceTranscribe(seq)</code> — DNA to RNA and back. */
  private static class BioSequenceTranscribe extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      BioSequenceExpr seq = nucleotideArg(ast, 1, engine);
      if (seq == null) {
        return F.NIL;
      }
      BioSequenceType type = seq.getType();
      String letters = seq.getSequenceAsString();
      if (type.toLinear() == BioSequenceType.RNA) {
        // reverse transcription: RNA -> DNA
        BioSequenceType target =
            type.isCircular() ? BioSequenceType.CIRCULAR_DNA : BioSequenceType.DNA;
        return rebuild(ast, target, letters.replace('U', 'T').replace('u', 't'), engine);
      }
      BioSequenceType target =
          type.isCircular() ? BioSequenceType.CIRCULAR_RNA : BioSequenceType.RNA;
      return rebuild(ast, target, letters.replace('T', 'U').replace('t', 'u'), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>BioSequenceTranslate(seq)</code> and <code>BioSequenceTranslate(seq, gtt)</code> — codons
   * to amino acids, using the NCBI translation table <code>gtt</code> (number or name).
   */
  private static class BioSequenceTranslate extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      BioSequenceExpr seq = nucleotideArg(ast, 1, engine);
      if (seq == null) {
        return F.NIL;
      }
      Map<String, String> table = GeneticCodeTables.codonTable(S.Automatic);
      if (ast.isAST2()) {
        table = GeneticCodeTables.codonTable(ast.arg2());
        if (table == null) {
          return Errors.printMessage(ast.topHead(), "biogtt", F.List(ast.arg2()), engine);
        }
      }
      try {
        return BioSequenceExpr.newPeptideSequence(translate(ast, seq, table, engine));
      } catch (CompoundNotFoundException e) {
        return Errors.printMessage(ast.topHead(), "bioseq", F.List(ast.arg1()), engine);
      }
    }

    /**
     * The amino acids of the complete codons, <code>*</code> for a stop codon. A codon with
     * degenerate letters stands for several codons: if all of them code for the same amino acid,
     * it is that one, otherwise the letter which covers them, or <code>X</code> with a message. A
     * codon which is missing in the table gives <code>X</code>, too.
     */
    private static String translate(IAST ast, BioSequenceExpr seq, Map<String, String> table,
        EvalEngine engine) {
      Map<String, String> aminoAcids = new HashMap<String, String>(table);
      String sequence = seq.getSequenceAsString();
      String letters = sequence.replace('T', 'U');
      int complete = letters.length() - letters.length() % 3;
      StringBuilder buf = new StringBuilder(complete / 3);
      for (int i = 0; i < complete; i += 3) {
        String codon = letters.substring(i, i + 3);
        String aminoAcid = aminoAcids.get(codon);
        if (aminoAcid == null) {
          aminoAcid = translateDegenerate(codon, aminoAcids);
          aminoAcids.put(codon, aminoAcid);
          if (aminoAcid.equals("X") && !codon.matches("[ACGU]*")) {
            Errors.printMessage(ast.topHead(), "LossyGeneralization",
                F.List(F.stringx(sequence.substring(i, i + 3))), engine);
          }
        }
        buf.append(aminoAcid);
      }
      if (complete < letters.length()) {
        Errors.printMessage(ast.topHead(), "DroppedBases",
            F.List(F.stringx(sequence.substring(complete))), engine);
      }
      return buf.toString();
    }

    private static String translateDegenerate(String codon, Map<String, String> aminoAcids) {
      Set<String> found = new TreeSet<String>();
      for (String instance : instances(codon.split(""), RNA_AMBIGUITY)) {
        found.add(aminoAcids.getOrDefault(instance, "X"));
      }
      if (found.size() == 1) {
        return found.iterator().next();
      }
      for (String[] entry : PEPTIDE_AMBIGUITY) {
        if (!found.isEmpty() && !entry[0].equals("X")
            && found.stream().allMatch(letter -> entry[1].contains(letter))) {
          return entry[0];
        }
      }
      return "X";
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <code>BioSequenceBackTranslateList(peptide)</code> — the DNA sequences which translate to the
   * given peptide, the first ones up to the <code>MaxItems</code> option. The codons of an amino
   * acid are written with as few degenerate codons as possible, so the sequences together stand for
   * every DNA sequence of the peptide exactly once.
   */
  private static class BioSequenceBackTranslateList extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      BioSequenceExpr seq = toBioSequence(arg1);
      if (seq == null) {
        return F.NIL;
      }
      if (seq.getType() != BioSequenceType.PEPTIDE) {
        return Errors.printMessage(ast.topHead(), "biopept", F.List(arg1), engine);
      }
      Map<String, String> table = GeneticCodeTables.codonTable(S.Automatic);
      int lastPositionalArg = 1;
      if (ast.argSize() >= 2 && !ast.arg2().isRule()) {
        table = GeneticCodeTables.codonTable(ast.arg2());
        if (table == null) {
          return Errors.printMessage(ast.topHead(), "biogtt", F.List(ast.arg2()), engine);
        }
        lastPositionalArg = 2;
      }

      int maxItems = maxItemsOption(ast, lastPositionalArg, engine);
      if (maxItems < 0) {
        return F.NIL;
      }

      Map<String, List<String>> codonMap = GeneticCodeTables.aminoAcidToCodons(table);
      List<String> letters = seq.toLetters();

      if (maxItems == 0) {
        return F.CEmptyList;
      }

      // the first sequences only need the first ones of every shorter prefix
      Map<String, List<String>> degenerateCodons = new HashMap<String, List<String>>();
      long limit = Math.min(maxItems, Config.MAX_AST_SIZE);
      List<String> combinations = List.of("");
      for (String letter : letters) {
        engine.checkTimeLimit();
        List<String> codons = degenerateCodons.computeIfAbsent(letter,
            aminoAcid -> degenerateCodons(codonsOf(aminoAcid, codonMap)));
        if (codons.isEmpty()) {
          return Errors.printMessage(ast.topHead(), "bioaa", F.List(F.stringx(letter)), engine);
        }
        long total = (long) combinations.size() * codons.size();
        if (total > limit && limit < maxItems) {
          return Errors.printMessage(ast.topHead(), "biomax",
              F.List(F.ZZ(limit), F.stringx("MaxItems")), engine);
        }
        List<String> next = new ArrayList<String>((int) Math.min(total, limit));
        for (int i = 0; i < combinations.size() && next.size() < limit; i++) {
          for (int k = 0; k < codons.size() && next.size() < limit; k++) {
            next.add(combinations.get(i) + codons.get(k));
          }
        }
        combinations = next;
      }

      IASTAppendable result = F.ListAlloc(combinations.size());
      for (String combination : combinations) {
        try {
          result.append(BioSequenceExpr.newSequence(BioSequenceType.DNA, combination));
        } catch (CompoundNotFoundException e) {
          return Errors.printMessage(ast.topHead(), "bioseq", F.List(arg1), engine);
        }
      }
      return result;
    }

    /**
     * Write a set of RNA codons with degenerate DNA codons which don't overlap: always the one which
     * stands for the most of the remaining codons, and the first in the alphabet among those.
     */
    private static List<String> degenerateCodons(List<String> codons) {
      long remaining = 0L;
      for (String codon : codons) {
        remaining |= codonSet(codon.replace('U', 'T'));
      }
      List<String> result = new ArrayList<String>();
      while (remaining != 0L) {
        String best = null;
        long bestSet = 0L;
        for (String[] first : DNA_AMBIGUITY) {
          for (String[] second : DNA_AMBIGUITY) {
            for (String[] third : DNA_AMBIGUITY) {
              long set = codonSet(first[1], second[1], third[1]);
              int more = Long.compare(Long.bitCount(set), Long.bitCount(bestSet));
              if ((set & ~remaining) == 0L && more >= 0) {
                String codon = first[0] + second[0] + third[0];
                if (more > 0 || codon.compareTo(best) < 0) {
                  best = codon;
                  bestSet = set;
                }
              }
            }
          }
        }
        result.add(best);
        remaining &= ~bestSet;
      }
      return result;
    }

    private static long codonSet(String codon) {
      return codonSet(codon.substring(0, 1), codon.substring(1, 2), codon.substring(2));
    }

    /** One bit for each codon with a base of each of the three strings. */
    private static long codonSet(String first, String second, String third) {
      long set = 0L;
      for (int i = 0; i < first.length(); i++) {
        for (int j = 0; j < second.length(); j++) {
          for (int k = 0; k < third.length(); k++) {
            set |= 1L << (16 * "ACGT".indexOf(first.charAt(i))
                + 4 * "ACGT".indexOf(second.charAt(j)) + "ACGT".indexOf(third.charAt(k)));
          }
        }
      }
      return set;
    }

    /** The codons of an amino acid, of all those a degenerate letter covers, or of the stop. */
    private static List<String> codonsOf(String letter, Map<String, List<String>> codonMap) {
      List<String> codons = codonMap.get(".".equals(letter) ? "*" : letter);
      if (codons != null) {
        return codons;
      }
      codons = new ArrayList<String>();
      String residues = expand(PEPTIDE_AMBIGUITY, letter);
      if (residues != null) {
        for (String residue : residues.split("")) {
          codons.addAll(codonMap.getOrDefault(residue, List.of()));
        }
      }
      return codons;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.MaxItems, F.ZZ(DEFAULT_MAX_ITEMS))));
    }
  }

  /**
   * <code>BioSequenceInstances(seq)</code> — every unambiguous sequence the (possibly degenerate)
   * argument stands for.
   */
  private static class BioSequenceInstances extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      BioSequenceExpr seq = toBioSequence(ast.arg1());
      if (seq == null) {
        return F.NIL;
      }
      int maxItems = maxItemsOption(ast, 1, engine);
      if (maxItems < 0) {
        return F.NIL;
      }
      String[][] ambiguity = ambiguityOf(seq.getType());
      List<String> letters = seq.toLetters();

      long total = 1;
      for (String letter : letters) {
        String expansion = expand(ambiguity, letter);
        if (expansion == null) {
          return Errors.printMessage(ast.topHead(), "bioaa", F.List(F.stringx(letter)), engine);
        }
        total = total * expansion.length();
        if (total > maxItems) {
          return Errors.printMessage(ast.topHead(), "biomax",
              F.List(F.ZZ(maxItems), F.stringx("MaxItems")), engine);
        }
      }

      List<String> instances = instances(letters.toArray(new String[0]), ambiguity);
      IASTAppendable result = F.ListAlloc(instances.size());
      for (String instance : instances) {
        try {
          result.append(BioSequenceExpr.newSequence(seq.getType(), instance));
        } catch (CompoundNotFoundException e) {
          return Errors.printMessage(ast.topHead(), "bioseq", F.List(ast.arg1()), engine);
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.MaxItems, F.ZZ(DEFAULT_MAX_ITEMS))));
    }
  }

  /** <code>BioSequenceModify("op", seq)</code> — structural edits of a sequence. */
  private static class BioSequenceModify extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isString()) {
        return F.NIL;
      }
      String operation = ast.arg1().toString();
      BioSequenceExpr seq = toBioSequence(ast.arg2());
      if (seq == null) {
        return F.NIL;
      }

      if ("MakeCircular".equals(operation)) {
        BioSequenceType circular = seq.getType().toCircular();
        if (circular == null) {
          return Errors.printMessage(ast.topHead(), "biocirc", F.List(ast.arg2()), engine);
        }
        return seq.withType(circular);
      }
      if ("MakeLinear".equals(operation)) {
        return seq.withType(seq.getType().toLinear());
      }
      if ("DropToStartCodon".equals(operation)) {
        return dropToStartCodon(ast, seq, engine);
      }
      if ("AddBond".equals(operation)) {
        if (ast.argSize() < 3) {
          return F.NIL;
        }
        return withBonds(seq, addBond(seq, ast.arg3()), engine);
      }
      if ("DeleteBond".equals(operation)) {
        if (ast.argSize() < 3) {
          return F.NIL;
        }
        return withBonds(seq, deleteBond(seq, ast.arg3()), engine);
      }
      return Errors.printMessage(ast.topHead(), "bioop", F.List(ast.arg1()), engine);
    }

    private static IExpr dropToStartCodon(IAST ast, BioSequenceExpr seq, EvalEngine engine) {
      if (!seq.getType().isNucleotide()) {
        return Errors.printMessage(ast.topHead(), "bionuc", F.List(ast.arg2()), engine);
      }
      String letters = seq.getSequenceAsString();
      String start = seq.getType().toLinear() == BioSequenceType.RNA ? "AUG" : "ATG";
      int index = letters.toUpperCase().indexOf(start);
      if (index < 0) {
        return Errors.printMessage(ast.topHead(), "biostart", F.List(ast.arg2()), engine);
      }
      try {
        return BioSequenceExpr.newSequence(seq.getType(), letters.substring(index));
      } catch (CompoundNotFoundException e) {
        return F.NIL;
      }
    }

    private static IAST addBond(BioSequenceExpr seq, IExpr bond) {
      IExpr existing = seq.getBonds();
      IASTAppendable bonds =
          existing.isList() ? ((IAST) existing).copyAppendable() : F.ListAlloc(1);
      if (!bonds.contains(bond)) {
        bonds.append(bond);
      }
      return bonds;
    }

    private static IAST deleteBond(BioSequenceExpr seq, IExpr bond) {
      IExpr existing = seq.getBonds();
      if (!existing.isList()) {
        return F.CEmptyList;
      }
      IAST list = (IAST) existing;
      IASTAppendable bonds = F.ListAlloc(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        if (!list.get(i).equals(bond)) {
          bonds.append(list.get(i));
        }
      }
      return bonds;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>RandomInstance(sequence)</code> — the sequence with each degenerate letter replaced by one
   * of the letters it stands for, all of them equally likely, and
   * <code>RandomInstance(sequence, n)</code> for a list of <code>n</code> of them.
   */
  private static class RandomInstance extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof BioSequenceExpr)) {
        return F.NIL;
      }
      BioSequenceExpr seq = (BioSequenceExpr) ast.arg1();
      int argSize = ast.argSize();
      Random random = engine.getRandom();
      if (argSize > 1 && ast.last().isRuleAST()) {
        IExpr seed = CurvePrimitives.optionByName(ast, "RandomSeeding");
        if (seed.isNIL()) {
          return F.NIL;
        }
        if (seed.isInteger() || seed.isString()) {
          random = new Random(seed.hashCode());
        } else if (seed != S.Automatic && !seed.toString().equalsIgnoreCase("Inherited")) {
          return F.NIL;
        }
        argSize--;
      }
      if (argSize == 1) {
        return instance(ast, seq, random, engine);
      }
      int n = argSize == 2 ? ast.arg2().toIntDefault() : -1;
      if (n < 0) {
        return F.NIL;
      }
      if (n > Config.MAX_AST_SIZE) {
        ASTElementLimitExceeded.throwIt(n);
      }
      IASTAppendable result = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        IExpr instance = instance(ast, seq, random, engine);
        if (instance.isNIL()) {
          return F.NIL;
        }
        result.append(instance);
      }
      return result;
    }

    private static @AllowNIL IExpr instance(IAST ast, BioSequenceExpr seq, Random random,
        EvalEngine engine) {
      String[][] ambiguity = ambiguityOf(seq.getType());
      StringBuilder buf = new StringBuilder(seq.length());
      for (String letter : seq.toLetters()) {
        String letters = expand(ambiguity, letter);
        if (letters == null) {
          return Errors.printMessage(ast.topHead(), "bioaa", F.List(F.stringx(letter)), engine);
        }
        buf.append(letters.charAt(random.nextInt(letters.length())));
      }
      IExpr instance = rebuild(ast, seq.getType(), buf.toString(), engine);
      return instance instanceof BioSequenceExpr && seq.getBonds().isPresent()
          ? withBonds((BioSequenceExpr) instance, seq.getBonds(), engine)
          : instance;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public int status() {
      // only biomolecular sequences are supported
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  // ---------------------------------------------------------------- helpers

  private static String[][] ambiguityOf(BioSequenceType type) {
    switch (type.toLinear()) {
      case PEPTIDE:
        return PEPTIDE_AMBIGUITY;
      case RNA:
        return RNA_AMBIGUITY;
      default:
        return DNA_AMBIGUITY;
    }
  }

  /** The sequence with other bonds, or {@link F#NIL} with a message if they are not valid. */
  private static @AllowNIL IExpr withBonds(BioSequenceExpr seq, IAST bonds, EvalEngine engine) {
    BioSequenceExpr result = seq.withBonds(bonds);
    return result == null ? invalidBonds(bonds, engine) : result;
  }

  private static @AllowNIL IExpr invalidBonds(IExpr bonds, EvalEngine engine) {
    return Errors.printMessage(S.BioSequence, "InvalidBondAndOptionSpecification", F.List(bonds),
        engine);
  }

  /** The letters <code>letter</code> stands for, or <code>null</code>. */
  private static String expand(String[][] ambiguity, String letter) {
    for (int i = 0; i < ambiguity.length; i++) {
      if (ambiguity[i][0].equals(letter)) {
        return ambiguity[i][1];
      }
    }
    return null;
  }

  /**
   * The unambiguous strings which <code>letters</code> stand for; none if a letter is not in the
   * alphabet.
   */
  private static List<String> instances(String[] letters, String[][] ambiguity) {
    List<String> result = List.of("");
    for (String letter : letters) {
      String expansion = expand(ambiguity, letter);
      if (expansion == null) {
        return List.of();
      }
      List<String> next = new ArrayList<String>(result.size() * expansion.length());
      for (String prefix : result) {
        for (int i = 0; i < expansion.length(); i++) {
          next.add(prefix + expansion.charAt(i));
        }
      }
      result = next;
    }
    return result;
  }

  /** The argument at <code>position</code> as a nucleotide sequence, or <code>null</code>. */
  private static BioSequenceExpr nucleotideArg(IAST ast, int position, EvalEngine engine) {
    BioSequenceExpr seq = toBioSequence(ast.get(position));
    if (seq == null) {
      return null;
    }
    if (!seq.getType().isNucleotide()) {
      Errors.printMessage(ast.topHead(), "bionuc", F.List(ast.get(position)), engine);
      return null;
    }
    return seq;
  }

  /**
   * Accept either a {@link BioSequenceExpr} or a plain string, so <code>BioSequenceComplement(
   * "ACGT")</code> works.
   */
  private static BioSequenceExpr toBioSequence(IExpr expr) {
    if (expr instanceof BioSequenceExpr) {
      return (BioSequenceExpr) expr;
    }
    if (expr.isString()) {
      return BioSequenceExpr.inferSequence(expr.toString());
    }
    return null;
  }

  private static IExpr rebuild(IAST ast, BioSequenceType type, String letters, EvalEngine engine) {
    try {
      return BioSequenceExpr.newSequence(type, letters);
    } catch (CompoundNotFoundException e) {
      return Errors.printMessage(ast.topHead(), "bioseq", F.List(ast.arg1()), engine);
    }
  }

  /**
   * @return the <code>MaxItems</code> option as a non-negative int, or <code>-1</code> when it is
   *         not a usable value
   */
  private static int maxItemsOption(IAST ast, int lastPositionalArg, EvalEngine engine) {
    if (ast.argSize() <= lastPositionalArg) {
      return DEFAULT_MAX_ITEMS;
    }
    final OptionArgs options = new OptionArgs(ast.topHead(), ast, lastPositionalArg + 1, engine);
    if (options.isUnknownOption()) {
      return -1;
    }
    IExpr option = options.getOption(S.MaxItems);
    if (!option.isPresent()) {
      return DEFAULT_MAX_ITEMS;
    }
    if (option.isInfinity() || option == S.All) {
      return Integer.MAX_VALUE;
    }
    int value = option.toIntDefault();
    return value == Integer.MIN_VALUE || value < 0 ? -1 : value;
  }

  /** Base-pair complement, preserving the alphabet of <code>type</code>. */
  private static String complementOf(String letters, BioSequenceType type) {
    boolean rna = type.toLinear() == BioSequenceType.RNA;
    StringBuilder buf = new StringBuilder(letters.length());
    for (int i = 0; i < letters.length(); i++) {
      buf.append(complementOf(letters.charAt(i), rna));
    }
    return buf.toString();
  }

  private static char complementOf(char ch, boolean rna) {
    switch (Character.toUpperCase(ch)) {
      case 'A':
        return rna ? 'U' : 'T';
      case 'T':
      case 'U':
        return 'A';
      case 'C':
        return 'G';
      case 'G':
        return 'C';
      // IUPAC ambiguity letters complement pairwise
      case 'R':
        return 'Y';
      case 'Y':
        return 'R';
      case 'S':
        return 'S';
      case 'W':
        return 'W';
      case 'K':
        return 'M';
      case 'M':
        return 'K';
      case 'B':
        return 'V';
      case 'V':
        return 'B';
      case 'D':
        return 'H';
      case 'H':
        return 'D';
      case 'N':
        return 'N';
      default:
        return ch;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private BioSequenceFunctions() {}
}
