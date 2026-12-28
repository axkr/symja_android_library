package org.matheclipse.bio.builtin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.biojava.nbio.core.exceptions.CompoundNotFoundException;
import org.matheclipse.bio.expression.data.BioMoleculeExpr;
import org.matheclipse.bio.expression.data.BioSequenceExpr;
import org.matheclipse.bio.expression.data.BioSequenceType;
import org.matheclipse.bio.structure.Structure;
import org.matheclipse.bio.structure.Structure.AssemblyPart;
import org.matheclipse.bio.structure.Structure.Atom;
import org.matheclipse.bio.structure.Structure.Chain;
import org.matheclipse.bio.structure.Structure.ChainType;
import org.matheclipse.bio.structure.Structure.Residue;
import org.matheclipse.bio.structure.StructureAligner;
import org.matheclipse.bio.structure.StructureReader;
import org.matheclipse.bio.structure.StructureWriter;
import org.matheclipse.bio.structure.Transformation;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.FileExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.io.BioSequenceFormat;
import org.matheclipse.core.io.FileSandbox;

/** Structures of biomolecules in space. */
public class BioMoleculeFunctions {

  private static class Initializer {

    private static void init() {
      S.BioMolecule.setEvaluator(new BioMolecule());
      S.BioMoleculeAlign.setEvaluator(new BioMoleculeAlign());
      S.BioMoleculeQ.setEvaluator(new BioMoleculeQ());
      S.BioMoleculeValue.setEvaluator(new BioMoleculeValue());
    }
  }

  /**
   * The largest product of the lengths of two structures which are aligned. The tables take 17 bytes
   * for each pair of residues, so about 100 MB.
   */
  private static final long MAX_ALIGNMENT_CELLS = 6_000_000L;

  /** A peptide bond is about 1.33 angstroms long; above this distance the chain is broken. */
  private static final double MAX_PEPTIDE_BOND = 2.0;

  // ---------------------------------------------------------------- BioMolecule

  /**
   * <code>BioMolecule(File("path"))</code> reads a structure from a file in the PDB or mmCIF format,
   * and <code>BioMolecule("text")</code> from the content of such a file.
   * <code>BioMolecule(biomolecule(&lt;|"Model" -&gt; m, "Chains" -&gt; c|&gt;))</code> gives the
   * structure of a part, and <code>BioMolecule(biomolecule(&lt;|"AssemblyNumber" -&gt; n|&gt;))</code>
   * an assembly.
   */
  private static class BioMolecule extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1 instanceof BioMoleculeExpr) {
        return arg1;
      }
      if (arg1.isAST1() && arg1.head() instanceof BioMoleculeExpr) {
        return arg1.first().isAssociation()
            ? part((Structure) ((BioMoleculeExpr) arg1.head()).toData(),
                (IAssociation) arg1.first(), engine)
            : F.NIL;
      }
      if (arg1 instanceof BioSequenceExpr) {
        // The structure of `1` can't be predicted.
        return Errors.printMessage(S.BioMolecule, "nofold", F.List(arg1), engine);
      }
      if (arg1.isAST(S.ExternalIdentifier) || arg1.isAST(S.Entity)) {
        // The structure `1` is not available. A structure can be read from a PDB or mmCIF file.
        return Errors.printMessage(S.BioMolecule, "nostruct", F.List(arg1), engine);
      }
      String text;
      if (arg1.isString()) {
        text = arg1.toString();
      } else {
        String fileName = arg1 instanceof FileExpr ? ((FileExpr) arg1).toData().getPath()
            : arg1.isAST(S.File, 2) && arg1.first().isString() ? arg1.first().toString() : null;
        if (fileName == null) {
          return F.NIL;
        }
        File file = FileSandbox.resolveRead(S.BioMolecule, fileName, engine);
        if (file == null) {
          return F.NIL;
        }
        try {
          text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
          // Cannot open `1`.
          return Errors.printMessage(S.BioMolecule, "noopen", F.List(F.stringx(fileName)), engine);
        }
      }
      Structure structure = StructureReader.parse(text);
      if (structure == null) {
        // The text is no structure in the PDB or mmCIF format.
        return Errors.printMessage(S.BioMolecule, "strucfmt", F.CEmptyList, engine);
      }
      return BioMoleculeExpr.newInstance(structure);
    }

    private static @AllowNIL IExpr part(Structure structure, IAssociation part,
        EvalEngine engine) {
      IExpr assembly = value(part, "AssemblyNumber");
      if (assembly.isPresent()) {
        int number = assembly.toIntDefault();
        if (part.argSize() != 1 || number < 1 || number > structure.assemblies.size()) {
          return invalidPart(S.BioMolecule, part, engine);
        }
        IExpr result = assembly(structure, number);
        // the file can name chains it has no atoms of
        return ((BioMoleculeExpr) result).toData().models.get(0).chains.isEmpty()
            ? invalidPart(S.BioMolecule, part, engine)
            : result;
      }
      Part selection = Part.of(structure, part, false);
      if (selection == null) {
        return invalidPart(S.BioMolecule, part, engine);
      }
      return BioMoleculeExpr.newInstance(
          structure.part(selection.model, value(part, "Chains").isNIL() ? null : selection.chains));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static IExpr assembly(Structure structure, int number) {
    Structure result = structure.assembly(number);
    if (result == null) {
      ASTElementLimitExceeded.throwIt(Config.MAX_AST_SIZE + 1L);
    }
    return BioMoleculeExpr.newInstance(result);
  }

  private static @AllowNIL IExpr invalidPart(ISymbol symbol, IExpr part, EvalEngine engine) {
    // `1` is not a part of the biomolecule.
    return Errors.printMessage(symbol, "biopart", F.List(part), engine);
  }

  /** The value of a key, a string or a symbol with that name, or {@link F#NIL}. */
  private static @AllowNIL IExpr value(IAssociation association, String key) {
    for (int i = 1; i < association.size(); i++) {
      if (association.getRule(i).first().toString().equals(key)) {
        return association.getRule(i).second();
      }
    }
    return F.NIL;
  }

  private static class BioMoleculeQ extends AbstractEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.booleSymbol(ast.arg1() instanceof BioMoleculeExpr);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  // ---------------------------------------------------------------- BioMoleculeValue

  /**
   * <code>BioMoleculeValue(biomolecule, "property")</code> and
   * <code>BioMoleculeValue(biomolecule(part), "property")</code>, where the part is an association
   * with the keys <code>"Model"</code>, <code>"Chains"</code>, <code>"Residues"</code> and
   * <code>"Atoms"</code>.
   */
  private static class BioMoleculeValue extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr molecule = ast.arg1();
      IAssociation part = F.assoc();
      if (molecule.isAST1() && molecule.first().isAssociation()) {
        part = (IAssociation) molecule.first();
        molecule = molecule.head();
      }
      if (!(molecule instanceof BioMoleculeExpr)) {
        return F.NIL;
      }
      final Structure structure = ((BioMoleculeExpr) molecule).toData();
      if (ast.arg2().isList() && ((IAST) ast.arg2()).forAll(x -> x.isString())) {
        return ast.arg2().mapThread(ast, 2);
      }
      return ast.arg2().isString()
          ? property(structure, part, ast.arg2().toString(), engine)
          : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /** The part of a structure a property is asked for. */
  private static final class Part {
    /** Counted from 1. */
    int model = 1;
    List<String> chains;
    /** The positions of the residues in their chain, counted from 1; <code>null</code> for all. */
    IExpr residues = S.All;
    /** The labels or the positions of the atoms in their residue. */
    IExpr atoms = S.All;

    /**
     * @param inChain <code>true</code> if the keys <code>"Residues"</code> and
     *        <code>"Atoms"</code> are allowed
     * @return <code>null</code> if the association is no part of the structure
     */
    static Part of(Structure structure, IAssociation association, boolean inChain) {
      Part part = new Part();
      for (int i = 1; i < association.size(); i++) {
        IExpr value = association.getRule(i).second();
        switch (association.getRule(i).first().toString()) {
          case "Model":
            part.model = value.toIntDefault();
            if (part.model < 1 || part.model > structure.models.size()) {
              return null;
            }
            break;
          case "Chains":
            break;
          case "Residues":
            part.residues = value;
            if (!inChain || !isSelection(value, false)) {
              return null;
            }
            break;
          case "Atoms":
            part.atoms = value;
            if (!inChain || !isSelection(value, true)) {
              return null;
            }
            break;
          default:
            return null;
        }
      }
      Map<String, Chain> all = structure.models.get(part.model - 1).chains;
      IExpr chains = value(association, "Chains");
      if (chains.isNIL() || chains == S.All) {
        part.chains = new ArrayList<String>(all.keySet());
        return part;
      }
      Set<String> ids = new LinkedHashSet<String>();
      for (IExpr id : chains.isList() ? (IAST) chains : F.List(chains)) {
        if (!id.isString() || !all.containsKey(id.toString())) {
          return null;
        }
        ids.add(id.toString());
      }
      if (ids.isEmpty()) {
        return null;
      }
      part.chains = new ArrayList<String>(ids);
      return part;
    }

    /** <code>All</code>, a position, a span <code>i;;j</code>, or a list of positions. */
    private static boolean isSelection(IExpr value, boolean labels) {
      if (value == S.All || value.isInteger() || labels && value.isString()) {
        return true;
      }
      if (value.isAST(S.Span, 3)) {
        return (value.first().isInteger() || value.first() == S.All)
            && (value.second().isInteger() || value.second() == S.All);
      }
      return value.isList()
          && ((IAST) value).forAll(x -> x.isInteger() || labels && x.isString());
    }

    /** The selected ones of <code>size</code> elements, counted from 0. */
    private static List<Integer> select(IExpr selection, int size,
        Function<Integer, String> label) {
      List<Integer> result = new ArrayList<Integer>();
      if (selection == S.All) {
        for (int k = 0; k < size; k++) {
          result.add(k);
        }
      } else if (selection.isAST(S.Span, 3)) {
        int from = selection.first() == S.All ? 1 : position(selection.first(), size);
        int to = selection.second() == S.All ? size : position(selection.second(), size);
        for (int k = Math.max(1, from); k <= Math.min(size, to); k++) {
          result.add(k - 1);
        }
      } else {
        for (IExpr element : selection.isList() ? (IAST) selection : F.List(selection)) {
          if (element.isString()) {
            for (int k = 0; k < size; k++) {
              if (element.toString().equals(label.apply(k))) {
                result.add(k);
              }
            }
          } else {
            int k = position(element, size);
            if (k >= 1 && k <= size) {
              result.add(k - 1);
            }
          }
        }
      }
      return result;
    }

    /** A negative position counts from the end. */
    private static int position(IExpr position, int size) {
      int k = position.toIntDefault(0);
      return k < 0 ? size + 1 + k : k;
    }

    List<Integer> residues(Chain chain) {
      return select(residues, chain.residues.size(), k -> null);
    }

    List<Atom> atoms(Residue residue) {
      if (atoms == S.All) {
        return residue.atoms;
      }
      List<Atom> result = new ArrayList<Atom>();
      for (int k : select(atoms, residue.atoms.size(), k -> residue.atoms.get(k).label)) {
        result.add(residue.atoms.get(k));
      }
      return result;
    }
  }

  private static final String[] PROPERTIES = {"AssemblyCount", "AssemblyData", "Assemblies",
      "AtomCoordinates", "AtomCoordinateValues", "AtomCounts", "AtomicSymbols", "AtomLabels",
      "AuthorChainIDs", "AuthorResidueIDs", "BackboneCoordinates", "BioSequence", "BioSequences",
      "ChainCount", "ChainIDs", "ChainTypes", "ComputedStructureQ", "CrystallographicSpaceGroup",
      "MMCIFString", "ModelCount", "Models", "Name", "PDBString", "PeptideTorsionAngles",
      "PolymerChainCount", "PolymerChainLabels", "RamachandranAngles", "ResidueAbbreviations",
      "ResidueCount", "ResidueCounts", "ResidueDistanceMatrix", "ResidueIDs"};

  /**
   * A property of a part of a structure. The properties of the chains are associations with the ids
   * of the chains as keys, and the properties of the residues lists in them.
   *
   * @return {@link F#NIL} with a message if the structure has no such part or property
   */
  public static @AllowNIL IExpr property(Structure structure, IAssociation association,
      String property, EvalEngine engine) {
    final Part part = Part.of(structure, association, true);
    if (part == null) {
      return invalidPart(S.BioMoleculeValue, association, engine);
    }
    switch (property) {
      case "Properties":
        return F.mapRange(0, PROPERTIES.length, i -> F.stringx(PROPERTIES[i]));
      case "AssemblyCount":
        return F.ZZ(structure.assemblies.size());
      case "AssemblyData":
        return F.mapRange(0, structure.assemblies.size(),
            i -> assemblyData(structure.assemblies.get(i)));
      case "Assemblies":
        return F.mapRange(1, structure.assemblies.size() + 1, i -> assembly(structure, i));
      case "BioSequence": {
        List<Chain> polymers = polymers(structure, part);
        return polymers.size() == 1 ? sequence(polymers.get(0)) : notAvailable();
      }
      case "ComputedStructureQ":
        return F.booleSymbol(structure.computed);
      case "CrystallographicSpaceGroup":
        return structure.spaceGroup == null ? notAvailable() : F.stringx(structure.spaceGroup);
      case "MMCIFString":
        return F.stringx(StructureWriter.toMMCIF(selected(structure, association, part)));
      case "ModelCount":
        return F.ZZ(structure.models.size());
      case "Models":
        return F.mapRange(1, structure.models.size() + 1,
            i -> BioMoleculeExpr.newInstance(structure.part(i, null)));
      case "Name":
        return F.stringx(structure.name);
      case "PDBString": {
        String pdb = StructureWriter.toPDB(selected(structure, association, part));
        // The structure doesn't fit into the PDB format.
        return pdb == null
            ? Errors.printMessage(S.BioMoleculeValue, "pdblimit", F.CEmptyList, engine)
            : F.stringx(pdb);
      }
      case "ChainCount":
        return F.ZZ(part.chains.size());
      case "ChainIDs":
        return F.mapRange(0, part.chains.size(), i -> F.stringx(part.chains.get(i)));
      case "PolymerChainCount":
        return F.ZZ(polymers(structure, part).size());
      case "PolymerChainLabels": {
        List<Chain> polymers = polymers(structure, part);
        return F.mapRange(0, polymers.size(), i -> F.stringx(polymers.get(i).id));
      }
      case "ResidueCount": {
        int count = 0;
        for (Chain chain : chains(structure, part)) {
          count += part.residues(chain).size();
        }
        return F.ZZ(count);
      }
      case "ResidueCounts":
        return ofChains(structure, part, chain -> F.ZZ(part.residues(chain).size()));
      case "ResidueAbbreviations":
        return ofResidues(structure, part, residue -> F.stringx(residue.name));
      case "ResidueIDs":
        return ofResidues(structure, part, residue -> F.ZZ(residue.id));
      case "AuthorResidueIDs":
        return ofResidues(structure, part,
            residue -> residue.authorId.matches("-?\\d{1,9}")
                ? F.ZZ(Integer.parseInt(residue.authorId))
                : F.stringx(residue.authorId));
      case "AtomCounts":
        return ofChains(structure, part, chain -> {
          int count = 0;
          for (int k : part.residues(chain)) {
            count += part.atoms(chain.residues.get(k)).size();
          }
          return F.ZZ(count);
        });
      case "AuthorChainIDs":
        return ofChains(structure, part, chain -> F.stringx(chain.authorId));
      case "ChainTypes":
        return ofChains(structure, part, chain -> F.stringx(chain.type.getName()));
      case "BioSequences":
        return ofPolymers(structure, part, BioMoleculeFunctions::sequence);
      case "BackboneCoordinates":
        return ofPolymers(structure, part, chain -> angstroms(backbone(chain, part)));
      case "ResidueDistanceMatrix":
        return ofPolymers(structure, part, chain -> angstroms(distances(chain, part, engine)));
      case "PeptideTorsionAngles":
        return ofPeptides(structure, part, chain -> {
          IASTAppendable result = F.ListAlloc(chain.residues.size());
          for (int k : part.residues(chain)) {
            result.append(F.List(angle(phi(chain, k)), angle(psi(chain, k)),
                angle(omega(chain, k))));
          }
          return result;
        });
      case "RamachandranAngles":
        return ofPeptides(structure, part, chain -> {
          IASTAppendable result = F.ListAlloc(chain.residues.size());
          for (int k : part.residues(chain)) {
            double phi = phi(chain, k);
            double psi = psi(chain, k);
            if (!Double.isNaN(phi) && !Double.isNaN(psi)) {
              result.append(F.List(angle(phi), angle(psi)));
            }
          }
          return result;
        });
      case "AtomicSymbols":
        return ofAtoms(structure, part, atom -> F.stringx(atom.element), false);
      case "AtomLabels":
        return ofAtoms(structure, part, atom -> F.stringx(atom.label), false);
      case "AtomCoordinates":
        return ofAtoms(structure, part, atom -> vector(atom.coordinates()), true);
      case "AtomCoordinateValues":
        return ofAtoms(structure, part, atom -> vector(atom.coordinates()), false);
      default:
        // `1` is not a known property for `2`.
        return Errors.printMessage(S.BioMoleculeValue, "bioprop", F.List(F.stringx(property)),
            engine);
    }
  }

  private static IExpr notAvailable() {
    return F.Missing(F.stringx("NotAvailable"));
  }

  /** The atoms of a part as a structure of its own. */
  private static Structure selected(Structure structure, IAssociation association, Part part) {
    if (association.argSize() == 0) {
      return structure;
    }
    Map<String, Chain> chains = new LinkedHashMap<String, Chain>();
    for (Chain chain : chains(structure, part)) {
      List<Residue> residues = new ArrayList<Residue>();
      for (int k : part.residues(chain)) {
        Residue residue = chain.residues.get(k);
        residues
            .add(new Residue(residue.name, residue.id, residue.authorId, part.atoms(residue)));
      }
      chains.put(chain.id,
          new Chain(chain.id, chain.authorId, chain.type, chain.sequence, residues));
    }
    return new Structure(structure.name, structure.spaceGroup, structure.computed,
        List.of(new Structure.Model(chains)), List.of());
  }

  private static List<Chain> chains(Structure structure, Part part) {
    List<Chain> result = new ArrayList<Chain>(part.chains.size());
    part.chains
        .forEach(id -> result.add(structure.models.get(part.model - 1).chains.get(id)));
    return result;
  }

  private static List<Chain> polymers(Structure structure, Part part) {
    List<Chain> result = chains(structure, part);
    result.removeIf(chain -> !chain.type.isPolymer());
    return result;
  }

  private static IExpr association(List<Chain> chains, Function<Chain, IExpr> function) {
    IASTAppendable rules = F.ListAlloc(chains.size());
    chains.forEach(chain -> rules.append(F.Rule(F.stringx(chain.id), function.apply(chain))));
    return F.assoc(rules);
  }

  private static IExpr ofChains(Structure structure, Part part, Function<Chain, IExpr> function) {
    return association(chains(structure, part), function);
  }

  private static IExpr ofPolymers(Structure structure, Part part,
      Function<Chain, IExpr> function) {
    return association(polymers(structure, part), function);
  }

  private static IExpr ofPeptides(Structure structure, Part part,
      Function<Chain, IExpr> function) {
    List<Chain> peptides = chains(structure, part);
    peptides.removeIf(chain -> chain.type != ChainType.PEPTIDE);
    return association(peptides, function);
  }

  private static IExpr ofResidues(Structure structure, Part part,
      Function<Residue, IExpr> function) {
    return ofChains(structure, part, chain -> {
      IASTAppendable result = F.ListAlloc(chain.residues.size());
      part.residues(chain).forEach(k -> result.append(function.apply(chain.residues.get(k))));
      return result;
    });
  }

  private static IExpr ofAtoms(Structure structure, Part part, Function<Atom, IExpr> function,
      boolean angstroms) {
    return ofResidues(structure, part, residue -> {
      List<Atom> atoms = part.atoms(residue);
      IAST result = F.mapRange(0, atoms.size(), i -> function.apply(atoms.get(i)));
      return angstroms ? angstroms(result) : result;
    });
  }

  private static IAST vector(double[] v) {
    return F.List(F.num(v[0]), F.num(v[1]), F.num(v[2]));
  }

  private static IExpr angstroms(IExpr values) {
    return F.binaryAST2(S.QuantityArray, values, F.stringx("Angstroms"));
  }

  private static IExpr sequence(Chain chain) {
    BioSequenceType type = BioSequenceType.of(chain.type.getName());
    try {
      return BioSequenceExpr.newSequence(type, chain.sequence);
    } catch (CompoundNotFoundException e) {
      return notAvailable();
    }
  }

  private static List<Atom> backboneAtoms(Chain chain, Part part) {
    List<Atom> result = new ArrayList<Atom>();
    for (int k : part.residues(chain)) {
      Atom atom = chain.residues.get(k).backboneAtom(chain.type);
      if (atom != null) {
        result.add(atom);
      }
    }
    return result;
  }

  private static IAST backbone(Chain chain, Part part) {
    List<Atom> atoms = backboneAtoms(chain, part);
    return F.mapRange(0, atoms.size(), i -> vector(atoms.get(i).coordinates()));
  }

  private static IAST distances(Chain chain, Part part, EvalEngine engine) {
    List<Atom> atoms = backboneAtoms(chain, part);
    final int n = atoms.size();
    if ((long) n * n > Config.MAX_AST_SIZE) {
      ASTElementLimitExceeded.throwIt((long) n * n);
    }
    engine.checkTimeLimit();
    return F.mapRange(0, n, i -> F.mapRange(0, n, j -> {
      Atom a = atoms.get(i);
      Atom b = atoms.get(j);
      return F.num(length(minus(a.coordinates(), b.coordinates())));
    }));
  }

  private static IAST assemblyData(List<AssemblyPart> assembly) {
    IASTAppendable result = F.ListAlloc(assembly.size());
    for (AssemblyPart part : assembly) {
      IASTAppendable rules = F.ListAlloc(2);
      rules.append(F.Rule(F.stringx("Chains"),
          F.mapRange(0, part.chains.size(), i -> F.stringx(part.chains.get(i)))));
      rules.append(F.Rule(F.stringx("Transformations"), F.mapRange(0, part.transformations.size(),
          i -> transformationFunction(part.transformations.get(i)))));
      result.append(F.assoc(rules));
    }
    return result;
  }

  private static IAST transformationFunction(Transformation t) {
    IASTAppendable matrix = F.ListAlloc(4);
    for (int i = 0; i < 3; i++) {
      final int row = i;
      matrix.append(F.mapRange(0, 4, j -> F.num(t.get(row, j))));
    }
    matrix.append(F.List(F.CD0, F.CD0, F.CD0, F.CD1));
    return F.unaryAST1(S.TransformationFunction, matrix);
  }

  // ---------------------------------------------------------------- torsion angles

  private static double[] minus(double[] a, double[] b) {
    return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]};
  }

  private static double[] cross(double[] a, double[] b) {
    return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]};
  }

  private static double dot(double[] a, double[] b) {
    return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
  }

  private static double length(double[] a) {
    return Math.sqrt(dot(a, a));
  }

  /** The torsion angle phi at the residue <code>k</code> in degrees, <code>NaN</code> if missing. */
  private static double phi(Chain chain, int k) {
    return isBonded(chain, k - 1)
        ? torsion(atom(chain, k - 1, "C"), atom(chain, k, "N"), atom(chain, k, "CA"),
            atom(chain, k, "C"))
        : Double.NaN;
  }

  private static double psi(Chain chain, int k) {
    return isBonded(chain, k)
        ? torsion(atom(chain, k, "N"), atom(chain, k, "CA"), atom(chain, k, "C"),
            atom(chain, k + 1, "N"))
        : Double.NaN;
  }

  private static double omega(Chain chain, int k) {
    return isBonded(chain, k)
        ? torsion(atom(chain, k, "CA"), atom(chain, k, "C"), atom(chain, k + 1, "N"),
            atom(chain, k + 1, "CA"))
        : Double.NaN;
  }

  private static double[] atom(Chain chain, int k, String label) {
    Atom atom = k < 0 || k >= chain.residues.size() ? null : chain.residues.get(k).atom(label);
    return atom == null ? null : atom.coordinates();
  }

  /** <code>true</code> if there is a peptide bond between the residues k and k+1. */
  private static boolean isBonded(Chain chain, int k) {
    double[] c = atom(chain, k, "C");
    double[] n = atom(chain, k + 1, "N");
    return c != null && n != null && length(minus(c, n)) < MAX_PEPTIDE_BOND;
  }

  private static double torsion(double[] a, double[] b, double[] c, double[] d) {
    if (a == null || b == null || c == null || d == null) {
      return Double.NaN;
    }
    double[] axis = minus(c, b);
    double[] n1 = cross(minus(b, a), axis);
    double[] n2 = cross(axis, minus(d, c));
    return Math.toDegrees(Math.atan2(dot(cross(n1, n2), axis) / length(axis), dot(n1, n2)));
  }

  private static IExpr angle(double degrees) {
    return Double.isNaN(degrees) ? notAvailable()
        : F.Quantity(F.num(degrees), F.stringx("AngularDegrees"));
  }

  // ---------------------------------------------------------------- BioMoleculeAlign

  /**
   * <code>BioMoleculeAlign(ref, biomolecule)</code> moves a structure onto a reference, see
   * {@link StructureAligner}. The third argument <code>{a1, a2, ...} -&gt; {b1, b2, ...}</code>
   * aligns the chains <code>bi</code> with the chains <code>ai</code> of the reference, and the
   * fourth argument is a property of the alignment.
   */
  private static class BioMoleculeAlign extends AbstractEvaluator {

    private static final List<String> ALIGNMENT_PROPERTIES =
        List.of("BioMolecule", "Transformation", "RMSError", "TMScore", "AlignedResidueCount",
            "SequenceIdentity", "SequenceCharacterAlignment");

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof BioMoleculeExpr) || !(ast.arg2() instanceof BioMoleculeExpr)) {
        return F.NIL;
      }
      IExpr property = ast.argSize() == 4 ? ast.arg4() : F.stringx("BioMolecule");
      if (property != S.All && !ALIGNMENT_PROPERTIES.contains(property.toString())) {
        return Errors.printMessage(S.BioMoleculeAlign, "bioprop", F.List(property), engine);
      }
      final Structure reference = ((BioMoleculeExpr) ast.arg1()).toData();
      final Structure other = ((BioMoleculeExpr) ast.arg2()).toData();
      List<Chain> referenceChains = new ArrayList<Chain>();
      List<Chain> otherChains = new ArrayList<Chain>();
      IExpr mapping = ast.argSize() >= 3 ? ast.arg3() : S.Automatic;
      if (mapping == S.Automatic) {
        pairChains(reference, other, referenceChains, otherChains, engine);
      } else if (!mapping.isRuleAST() || !addChains(reference, mapping.first(), referenceChains)
          || !addChains(other, mapping.second(), otherChains)
          || referenceChains.size() != otherChains.size()) {
        // `1` is no mapping between polymer chains.
        return Errors.printMessage(S.BioMoleculeAlign, "biomap", F.List(mapping), engine);
      }
      StructureAligner.Alignment alignment = align(referenceChains, otherChains, engine);
      if (alignment == null) {
        // The structures have no polymer chains of the same kind which can be aligned.
        return Errors.printMessage(S.BioMoleculeAlign, "noalign", F.CEmptyList, engine);
      }
      if (property != S.All) {
        return property(alignment, other, property.toString());
      }
      IASTAppendable rules = F.ListAlloc(ALIGNMENT_PROPERTIES.size());
      ALIGNMENT_PROPERTIES.forEach(
          name -> rules.append(F.Rule(F.stringx(name), property(alignment, other, name))));
      return F.assoc(rules);
    }

    private static IExpr property(StructureAligner.Alignment alignment, Structure other,
        String property) {
      switch (property) {
        case "Transformation":
          return transformationFunction(alignment.transformation);
        case "RMSError":
          return F.Quantity(F.num(alignment.rmsError), F.stringx("Angstroms"));
        case "TMScore":
          return F.num(alignment.score);
        case "AlignedResidueCount":
          return F.ZZ(alignment.other.length);
        case "SequenceIdentity":
          return F.num(alignment.sequenceIdentity());
        case "SequenceCharacterAlignment":
          return F.stringx(alignment.sequences());
        default:
          return BioMoleculeExpr.newInstance(other.transform(alignment.transformation));
      }
    }

    private static boolean addChains(Structure structure, IExpr ids, List<Chain> chains) {
      Map<String, Chain> all = structure.models.get(0).chains;
      for (IExpr id : ids.isList() ? (IAST) ids : F.List(ids)) {
        Chain chain = id.isString() ? all.get(id.toString()) : null;
        if (chain == null || !chain.type.isPolymer() || chains.contains(chain)
            || !chains.isEmpty() && chains.get(0).type.isNucleic() != chain.type.isNucleic()) {
          return false;
        }
        chains.add(chain);
      }
      return !chains.isEmpty();
    }

    /** @return <code>null</code> if the chains can't be aligned */
    private static StructureAligner.Alignment align(List<Chain> reference, List<Chain> other,
        EvalEngine engine) {
      StructureAligner.Trace y = new StructureAligner.Trace(reference);
      StructureAligner.Trace x = new StructureAligner.Trace(other);
      if ((long) x.length() * y.length() > MAX_ALIGNMENT_CELLS) {
        ASTElementLimitExceeded.throwIt((long) x.length() * y.length());
      }
      return StructureAligner.align(y, x, engine::checkTimeLimit);
    }

    /**
     * Choose the chains which belong together: the first polymer of the reference and the one it is
     * most similar to, and then, with the second structure moved onto the reference by them, always
     * the two chains whose centers are nearest to each other.
     */
    private static void pairChains(Structure reference, Structure other,
        List<Chain> referenceChains, List<Chain> otherChains, EvalEngine engine) {
      List<Chain> ys = polymers(reference, Part.of(reference, F.assoc(), false));
      List<Chain> xs = polymers(other, Part.of(other, F.assoc(), false));
      Transformation best = null;
      double score = -1.0;
      for (Chain y : ys) {
        for (Chain x : xs) {
          StructureAligner.Alignment alignment = align(List.of(y), List.of(x), engine);
          if (alignment != null && alignment.score > score) {
            score = alignment.score;
            best = alignment.transformation;
          }
        }
        if (best != null) {
          ys.removeIf(chain -> chain.type.isNucleic() != y.type.isNucleic());
          xs.removeIf(chain -> chain.type.isNucleic() != y.type.isNucleic());
          break;
        }
      }
      if (best == null) {
        return;
      }
      while (!xs.isEmpty() && !ys.isEmpty()) {
        Chain nearestX = null;
        Chain nearestY = null;
        double least = Double.POSITIVE_INFINITY;
        for (Chain y : ys) {
          double[] center = center(y);
          for (Chain x : xs) {
            double distance = length(minus(best.apply(center(x)), center));
            if (distance < least) {
              least = distance;
              nearestX = x;
              nearestY = y;
            }
          }
        }
        if (nearestX == null) {
          return;
        }
        referenceChains.add(nearestY);
        otherChains.add(nearestX);
        ys.remove(nearestY);
        xs.remove(nearestX);
      }
    }

    private static double[] center(Chain chain) {
      double[] sum = new double[3];
      int count = 0;
      for (Residue residue : chain.residues) {
        for (Atom atom : residue.atoms) {
          sum[0] += atom.x;
          sum[1] += atom.y;
          sum[2] += atom.z;
          count++;
        }
      }
      return new double[] {sum[0] / count, sum[1] / count, sum[2] / count};
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }
  }

  // ---------------------------------------------------------------- Import

  /**
   * Read a structure for <code>Import</code> and <code>ImportString</code>.
   *
   * @param pdb <code>true</code> for the PDB and <code>false</code> for the mmCIF format
   * @param element <code>"BioMolecule"</code> or <code>""</code> for the structure, a property of it
   *        or <code>"Elements"</code>
   * @param symbol the function which prints the message
   * @return <code>$Failed</code> with a message if the text has no structure. A CIF file without a
   *         table of the atoms of a biomolecule, as the files of small crystals, is only a text.
   */
  public static @AllowNIL IExpr importStructure(String text, boolean pdb, String element,
      ISymbol symbol, EvalEngine engine) {
    if (element.equals("Elements")) {
      return F.mapRange(0, BioSequenceFormat.STRUCTURE_ELEMENTS.size(),
          i -> F.stringx(BioSequenceFormat.STRUCTURE_ELEMENTS.get(i)));
    }
    Structure structure =
        pdb ? StructureReader.parsePDB(text) : StructureReader.parseMMCIF(text);
    if (structure == null) {
      if (!pdb && element.isEmpty() && StructureReader.isOtherCIF(text)) {
        return F.stringx(text);
      }
      // Cannot import data as `1` format.
      Errors.printMessage(symbol, "fmterr", F.List(F.stringx(pdb ? "PDB" : "MMCIF")), engine);
      return S.$Failed;
    }
    return element.isEmpty() || element.equals("BioMolecule")
        ? BioMoleculeExpr.newInstance(structure)
        : property(structure, F.assoc(), element, engine);
  }

  /**
   * The text of a file with a structure for <code>Export</code> and <code>ExportString</code>.
   *
   * @param pdb <code>true</code> for the PDB and <code>false</code> for the mmCIF format
   * @param symbol the function which prints the message
   * @return <code>null</code> with a message if <code>expr</code> is no biomolecule, or doesn't fit
   *         into the PDB format
   */
  public static String exportStructure(IExpr expr, boolean pdb, ISymbol symbol,
      EvalEngine engine) {
    if (!(expr instanceof BioMoleculeExpr)) {
      // Cannot export data as `1` format.
      Errors.printMessage(symbol, "expfmt", F.List(F.stringx(pdb ? "PDB" : "MMCIF")), engine);
      return null;
    }
    Structure structure = ((BioMoleculeExpr) expr).toData();
    if (!pdb) {
      return StructureWriter.toMMCIF(structure);
    }
    String text = StructureWriter.toPDB(structure);
    if (text == null) {
      // The biomolecule does not fit into the PDB format.
      Errors.printMessage(symbol, "pdblimit", F.CEmptyList, engine);
    }
    return text;
  }

  public static void initialize() {
    Initializer.init();
  }

  private BioMoleculeFunctions() {}
}
