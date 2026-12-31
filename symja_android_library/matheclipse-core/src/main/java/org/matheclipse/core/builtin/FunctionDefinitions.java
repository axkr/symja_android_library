package org.matheclipse.core.builtin;

import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.reflection.system.rules.AutomaticRules;
import org.matheclipse.core.reflection.system.steps.QuarticSolve;

public final class FunctionDefinitions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.QuarticSolve.setEvaluator(new QuarticSolve());

      S.Activate.setEvaluator(new org.matheclipse.core.reflection.system.Activate());
      S.ArrayPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ArrayPlot());
      S.ArcLength.setEvaluator(new org.matheclipse.core.reflection.system.ArcLength());
      S.Area.setEvaluator(new org.matheclipse.core.reflection.system.Area());
      S.ArrayDot.setEvaluator(new org.matheclipse.core.reflection.system.ArrayDot());
      // the serialized form only; matheclipse-compile registers its own evaluator over this one
      S.CompiledFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.CompiledFunctionForm());
      S.AlgebraicIntegerQ
          .setEvaluator(new org.matheclipse.core.reflection.system.AlgebraicIntegerQ());
      S.AlgebraicNumberQ
          .setEvaluator(new org.matheclipse.core.reflection.system.AlgebraicNumberQ());
      S.AlgebraicNumber.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.AlgebraicNumber());
      S.AlgebraicNumberDenominator.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.AlgebraicNumberDenominator());
      S.AlgebraicNumberPolynomial.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.AlgebraicNumberPolynomial());
      S.ToNumberField.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.ToNumberField());
      S.AlgebraicNumberNorm.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.AlgebraicNumberNorm());
      S.AlgebraicNumberTrace.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.AlgebraicNumberTrace());
      S.AlgebraicUnitQ.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.AlgebraicUnitQ());
      S.ArraySymbol.setEvaluator(new org.matheclipse.core.reflection.system.ArraySymbol());
      S.Asymptotic.setEvaluator(new org.matheclipse.core.reflection.system.Asymptotic());
      S.AsymptoticDSolveValue
          .setEvaluator(new org.matheclipse.core.reflection.system.AsymptoticDSolveValue());
      S.AsymptoticIntegrate
          .setEvaluator(new org.matheclipse.core.reflection.system.AsymptoticIntegrate());
      S.AsymptoticRSolveValue
          .setEvaluator(new org.matheclipse.core.reflection.system.AsymptoticRSolveValue());
      S.AsymptoticSolve.setEvaluator(new org.matheclipse.core.reflection.system.AsymptoticSolve());
      S.DiscreteAsymptotic
          .setEvaluator(new org.matheclipse.core.reflection.system.DiscreteAsymptotic());
      S.BarnesG.setEvaluator(new org.matheclipse.core.reflection.system.BarnesG());
      S.DawsonF.setEvaluator(new org.matheclipse.core.reflection.system.DawsonF());
      S.MatrixSymbol.setEvaluator(new org.matheclipse.core.reflection.system.MatrixSymbol());
      S.VectorSymbol.setEvaluator(new org.matheclipse.core.reflection.system.VectorSymbol());
      S.Volume.setEvaluator(new org.matheclipse.core.reflection.system.Volume());
      S.BarChart.setEvaluator(new org.matheclipse.core.builtin.graphics.BarChart());
      S.BoxWhiskerChart.setEvaluator(new org.matheclipse.core.builtin.graphics.BoxWhiskerChart());
      S.BubbleChart.setEvaluator(new org.matheclipse.core.builtin.graphics.BubbleChart());
      S.ComplexListPlot
          .setEvaluator(new org.matheclipse.core.builtin.graphics.ComplexListPlot());
      S.DistributionChart
          .setEvaluator(new org.matheclipse.core.builtin.graphics.DistributionChart());
      S.BulletGauge.setEvaluator(new org.matheclipse.core.builtin.graphics.BulletGauge());
      S.Beep.setEvaluator(new org.matheclipse.core.reflection.system.Beep());
      S.BellY.setEvaluator(new org.matheclipse.core.reflection.system.BellY());
      S.BezierFunction.setEvaluator(new org.matheclipse.core.reflection.system.BezierFunction());
      S.BSplineFunction.setEvaluator(new org.matheclipse.core.reflection.system.BSplineFunction());
      S.BSplineBasis.setEvaluator(new org.matheclipse.core.reflection.system.BSplineBasis());
      S.BinLists.setEvaluator(new org.matheclipse.core.reflection.system.BinLists());
      S.BoundingRegion.setEvaluator(new org.matheclipse.core.reflection.system.BoundingRegion());
      S.BoxMatrix.setEvaluator(new org.matheclipse.core.reflection.system.BoxMatrix());
      S.CellularAutomaton
          .setEvaluator(new org.matheclipse.core.reflection.system.CellularAutomaton());
      S.TuringMachine.setEvaluator(new org.matheclipse.core.reflection.system.TuringMachine());
      S.CirclePoints.setEvaluator(new org.matheclipse.core.reflection.system.CirclePoints());
      S.SpherePoints.setEvaluator(new org.matheclipse.core.reflection.system.SpherePoints());
      S.CentralFeature.setEvaluator(new org.matheclipse.core.reflection.system.CentralFeature());
      S.ColorData.setEvaluator(new org.matheclipse.core.reflection.system.ColorData());
      S.ColorDataFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.ColorDataFunction());
      S.ComplexExpand.setEvaluator(new org.matheclipse.core.reflection.system.ComplexExpand());
      S.Convolve.setEvaluator(new org.matheclipse.core.reflection.system.Convolve());
      S.CountsBy.setEvaluator(new org.matheclipse.core.reflection.system.CountsBy());
      S.CenterArray.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.CenterArray());
      S.DeleteAdjacentDuplicates.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.DeleteAdjacentDuplicates());
      S.BiweightMidvariance
          .setEvaluator(new org.matheclipse.core.reflection.system.BiweightMidvariance());
      S.DiracComb.setEvaluator(new org.matheclipse.core.reflection.system.DiracComb());
      S.DistanceMatrix.setEvaluator(new org.matheclipse.core.reflection.system.DistanceMatrix());
      S.DMSString.setEvaluator(new org.matheclipse.core.reflection.system.DMSString());
      S.FindDivisions.setEvaluator(new org.matheclipse.core.reflection.system.FindDivisions());
      S.FindPeaks
          .setEvaluator(new org.matheclipse.core.reflection.system.PeakFunctions.FindPeaks());
      S.PeakDetect
          .setEvaluator(new org.matheclipse.core.reflection.system.PeakFunctions.PeakDetect());
      S.FourierDCT.setEvaluator(
          new org.matheclipse.core.reflection.system.FourierCosineSineTransforms.FourierDCT());
      S.FourierDST.setEvaluator(
          new org.matheclipse.core.reflection.system.FourierCosineSineTransforms.FourierDST());
      S.FoldPair
          .setEvaluator(new org.matheclipse.core.reflection.system.SequenceOperators.FoldPair());
      S.FoldWhile
          .setEvaluator(new org.matheclipse.core.reflection.system.SequenceOperators.FoldWhile());
      S.LexicographicSort.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.LexicographicSort());
      S.FoldWhileList.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.FoldWhileList());
      S.SequenceFold.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.SequenceFold(false));
      S.SequenceFoldList.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.SequenceFold(true));
      S.LexicographicOrder.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.LexicographicOrder());
      S.NumberDecompose.setEvaluator(new org.matheclipse.core.reflection.system.NumberDecompose());
      S.ReverseApplied.setEvaluator(
          new org.matheclipse.core.reflection.system.SequenceOperators.ReverseApplied());
      S.CrossMatrix.setEvaluator(new org.matheclipse.core.reflection.system.CrossMatrix());

      S.CylindricalDecomposition
          .setEvaluator(new org.matheclipse.core.reflection.system.CylindricalDecomposition());
      S.D.setEvaluator(new org.matheclipse.core.reflection.system.D());
      S.Dt.setEvaluator(new org.matheclipse.core.reflection.system.Dt());
      S.ImplicitD.setEvaluator(new org.matheclipse.core.reflection.system.ImplicitD());
      S.DeBruijnSequence
          .setEvaluator(new org.matheclipse.core.reflection.system.DeBruijnSequence());
      S.Decompose.setEvaluator(new org.matheclipse.core.reflection.system.Decompose());
      S.Derivative.setEvaluator(new org.matheclipse.core.reflection.system.Derivative());
      S.DiamondMatrix.setEvaluator(new org.matheclipse.core.reflection.system.DiamondMatrix());
      S.DifferenceDelta.setEvaluator(new org.matheclipse.core.reflection.system.DifferenceDelta());
      S.DifferenceQuotient
          .setEvaluator(new org.matheclipse.core.reflection.system.DifferenceQuotient());
      S.DifferenceRoot.setEvaluator(new org.matheclipse.core.reflection.system.DifferenceRoot());
      S.DigitSum.setEvaluator(new org.matheclipse.core.reflection.system.DigitSum());
      S.DiscreteLimit.setEvaluator(new org.matheclipse.core.reflection.system.DiscreteLimit());
      S.DiscreteRiccatiSolve
          .setEvaluator(new org.matheclipse.core.reflection.system.DiscreteRiccatiSolve());
      S.DiscretePlot.setEvaluator(new org.matheclipse.core.builtin.graphics.DiscretePlot());
      S.DiscreteRatio.setEvaluator(new org.matheclipse.core.reflection.system.DiscreteRatio());
      S.DiscreteShift.setEvaluator(new org.matheclipse.core.reflection.system.DiscreteShift());
      S.DiskMatrix.setEvaluator(new org.matheclipse.core.reflection.system.DiskMatrix());
      S.Divisors.setEvaluator(new org.matheclipse.core.reflection.system.Divisors());
      S.DSolve.setEvaluator(new org.matheclipse.core.reflection.system.DSolve());
      S.DSolveValue.setEvaluator(new org.matheclipse.core.reflection.system.DSolveValue());
      S.Casoratian.setEvaluator(new org.matheclipse.core.reflection.system.Casoratian());
      S.GreenFunction.setEvaluator(new org.matheclipse.core.reflection.system.GreenFunction());
      S.Wronskian.setEvaluator(new org.matheclipse.core.reflection.system.Wronskian());
      S.HaarWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily());
      S.MorletWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily());
      S.CoifletWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C2));
      S.DaubechiesWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C2));
      S.DGaussianWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C2));
      S.SymletWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C4));
      S.PaulWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C4));
      S.MexicanHatWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C1));
      S.GaborWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.ZZ(6)));
      S.ShannonWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C10));
      S.BattleLemarieWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C3, F.C10));
      S.MeyerWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C3, F.C10));
      S.BiorthogonalSplineWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C4, F.C2));
      S.ReverseBiorthogonalSplineWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.C4, F.C2));
      S.CDFWavelet.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFamily(F.stringx("9/7")));
      S.WaveletPhi
          .setEvaluator(new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletPhi());
      S.WaveletPsi
          .setEvaluator(new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletPsi());
      S.WaveletFilterCoefficients.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletFunctions.WaveletFilterCoefficients());
      S.DiscreteWaveletData.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.DiscreteWaveletData());
      S.DiscreteWaveletTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.DiscreteWaveletTransform());
      S.StationaryWaveletTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.StationaryWaveletTransform());
      S.DiscreteWaveletPacketTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.DiscreteWaveletPacketTransform());
      S.StationaryWaveletPacketTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.StationaryWaveletPacketTransform());
      S.LiftingWaveletTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.LiftingWaveletTransform());
      S.LiftingFilterData.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.LiftingFilterData());
      S.InverseWaveletTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.InverseWaveletTransform());
      S.WaveletThreshold.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.WaveletThreshold());
      S.WaveletMapIndexed.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.WaveletMapIndexed());
      S.ContinuousWaveletData.setEvaluator(
          new org.matheclipse.core.reflection.system.ContinuousWavelets.ContinuousWaveletData());
      S.ContinuousWaveletTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.ContinuousWavelets.ContinuousWaveletTransform());
      S.InverseContinuousWaveletTransform.setEvaluator(
          new org.matheclipse.core.reflection.system.ContinuousWavelets.InverseContinuousWaveletTransform());
      S.Periodogram.setEvaluator(
          new org.matheclipse.core.reflection.system.SpectralFunctions.Periodogram());
      S.ShortTimeFourier.setEvaluator(
          new org.matheclipse.core.reflection.system.SpectralFunctions.ShortTimeFourier());
      S.InverseShortTimeFourier.setEvaluator(
          new org.matheclipse.core.reflection.system.SpectralFunctions.InverseShortTimeFourier());
      S.ShortTimeFourierData.setEvaluator(
          new org.matheclipse.core.reflection.system.SpectralFunctions.ShortTimeFourierData());
      S.Spectrogram.setEvaluator(
          new org.matheclipse.core.reflection.system.SpectralFunctions.Spectrogram());
      S.Cepstrogram.setEvaluator(
          new org.matheclipse.core.reflection.system.SpectralFunctions.Cepstrogram());
      S.CepstrumArray.setEvaluator(
          new org.matheclipse.core.reflection.system.SpectralFunctions.CepstrumArray());
      S.WaveletScalogram.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletPlots.WaveletScalogram());
      S.WaveletListPlot.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletPlots.WaveletListPlot());
      S.WaveletMatrixPlot.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletPlots.WaveletMatrixPlot());
      S.WaveletImagePlot.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletPlots.WaveletImagePlot());
      S.WaveletBestBasis.setEvaluator(
          new org.matheclipse.core.reflection.system.WaveletTransforms.WaveletBestBasis());
      S.EasterSunday.setEvaluator(new org.matheclipse.core.reflection.system.EasterSunday());
      S.CityData.setEvaluator(new org.matheclipse.core.data.CityData());
      S.ElementData.setEvaluator(new org.matheclipse.core.data.ElementData());
      org.matheclipse.core.data.Entities.register("Element", S.ElementData);
      S.LatticeData.setEvaluator(new org.matheclipse.core.data.LatticeData());
      S.Eliminate.setEvaluator(new org.matheclipse.core.reflection.system.Eliminate());
      S.EntityList.setEvaluator(new org.matheclipse.core.reflection.system.EntityList());
      S.EntityValue.setEvaluator(new org.matheclipse.core.reflection.system.EntityValue());
      S.Interpreter.setEvaluator(new org.matheclipse.core.reflection.system.Interpreter());
      S.ExponentialGeneratingFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.ExponentialGeneratingFunction());
      S.ExportString.setEvaluator(new org.matheclipse.core.reflection.system.ExportString());
      S.ExpToTrig.setEvaluator(new org.matheclipse.core.reflection.system.ExpToTrig());
      S.Extract.setEvaluator(new org.matheclipse.core.reflection.system.Extract());
      S.FactorList.setEvaluator(new org.matheclipse.core.reflection.system.FactorList());
      S.FindFormula.setEvaluator(new org.matheclipse.core.reflection.system.FindFormula());
      S.FindGeneratingFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.FindGeneratingFunction());
      S.FindInstance.setEvaluator(new org.matheclipse.core.reflection.system.FindInstance());
      S.FindMaximum.setEvaluator(new org.matheclipse.core.reflection.system.FindMaximum());
      S.FindMinimum.setEvaluator(new org.matheclipse.core.reflection.system.FindMinimum());
      S.FindRoot.setEvaluator(new org.matheclipse.core.reflection.system.FindRoot());
      S.FindSequenceFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.FindSequenceFunction());
      S.FindCurvePath.setEvaluator(new org.matheclipse.core.reflection.system.FindCurvePath());
      S.FindShortestCurve
          .setEvaluator(new org.matheclipse.core.reflection.system.FindShortestCurve());
      S.FiniteGroupCount
          .setEvaluator(new org.matheclipse.core.reflection.system.FiniteGroupCount());
      S.FiniteAbelianGroupCount
          .setEvaluator(new org.matheclipse.core.reflection.system.FiniteAbelianGroupCount());
      S.FittedModel.setEvaluator(new org.matheclipse.core.reflection.system.FittedModel());
      S.Fourier.setEvaluator(new org.matheclipse.core.reflection.system.Fourier());
      S.FourierCosTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.FourierCosTransform());
      S.FourierDCTMatrix
          .setEvaluator(new org.matheclipse.core.reflection.system.FourierDCTMatrix());
      S.FourierDSTMatrix
          .setEvaluator(new org.matheclipse.core.reflection.system.FourierDSTMatrix());
      S.FourierSequenceTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.FourierSequenceTransform());
      S.FourierSinTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.FourierSinTransform());
      S.FrobeniusSolve.setEvaluator(new org.matheclipse.core.reflection.system.FrobeniusSolve());
      S.FunctionExpand.setEvaluator(new org.matheclipse.core.reflection.system.FunctionExpand());
      S.FunctionRange.setEvaluator(new org.matheclipse.core.reflection.system.FunctionRange());
      S.GeneratingFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.GeneratingFunction());
      S.Groupings.setEvaluator(new org.matheclipse.core.reflection.system.Groupings());
      S.HeavisideLambda.setEvaluator(new org.matheclipse.core.reflection.system.HeavisideLambda());
      S.HeavisidePi.setEvaluator(new org.matheclipse.core.reflection.system.HeavisidePi());
      S.HeavisideTheta.setEvaluator(new org.matheclipse.core.reflection.system.HeavisideTheta());
      S.HermiteDecomposition
          .setEvaluator(new org.matheclipse.core.reflection.system.HermiteDecomposition());
      S.SmithDecomposition
          .setEvaluator(new org.matheclipse.core.reflection.system.SmithDecomposition());
      // the deprecated Horner function stays available next to HornerForm
      @SuppressWarnings("deprecation")
      IFunctionEvaluator horner = new org.matheclipse.core.reflection.system.Horner();
      S.Horner.setEvaluator(horner);
      S.HurwitzZeta.setEvaluator(new org.matheclipse.core.reflection.system.HurwitzZeta());

      S.ImportString.setEvaluator(new org.matheclipse.core.reflection.system.ImportString());
      S.In.setEvaluator(new org.matheclipse.core.reflection.system.In());
      S.Inactivate.setEvaluator(new org.matheclipse.core.reflection.system.Inactivate());
      S.IntegerPartitions
          .setEvaluator(new org.matheclipse.core.reflection.system.IntegerPartitions());
      S.InterpolatingFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.InterpolatingFunction());
      S.InterpolatingFunctionCoordinates.setEvaluator(
          new org.matheclipse.core.reflection.system.InterpolatingFunctionGridProperty(
              "Coordinates"));
      S.InterpolatingFunctionGrid.setEvaluator(
          new org.matheclipse.core.reflection.system.InterpolatingFunctionGridProperty("Grid"));
      S.InterpolatingFunctionValuesOnGrid.setEvaluator(
          new org.matheclipse.core.reflection.system.InterpolatingFunctionGridProperty(
              "ValuesOnGrid"));
      S.InterpolatingPolynomial
          .setEvaluator(new org.matheclipse.core.reflection.system.InterpolatingPolynomial());
      S.Interpolation.setEvaluator(new org.matheclipse.core.reflection.system.Interpolation());
      S.FunctionInterpolation
          .setEvaluator(new org.matheclipse.core.reflection.system.FunctionInterpolation());
      S.ListInterpolation
          .setEvaluator(new org.matheclipse.core.reflection.system.ListInterpolation());
      S.InverseFourier.setEvaluator(new org.matheclipse.core.reflection.system.InverseFourier());
      S.InverseFunction.setEvaluator(new org.matheclipse.core.reflection.system.InverseFunction());
      S.InverseLaplaceTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.InverseLaplaceTransform());
      S.InverseZTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.InverseZTransform());
      S.IrreduciblePolynomialQ
          .setEvaluator(new org.matheclipse.core.reflection.system.IrreduciblePolynomialQ());

      S.JacobiEpsilon.setEvaluator(new org.matheclipse.core.reflection.system.JacobiEpsilon());
      S.JordanDecomposition
          .setEvaluator(new org.matheclipse.core.reflection.system.JordanDecomposition());

      S.KeyComplement.setEvaluator(new org.matheclipse.core.reflection.system.KeyComplement());
      S.KeyFreeQ.setEvaluator(new org.matheclipse.core.reflection.system.KeyFreeQ());
      S.KeyIntersection.setEvaluator(new org.matheclipse.core.reflection.system.KeyIntersection());
      S.KeyMap.setEvaluator(new org.matheclipse.core.reflection.system.KeyMap());
      S.KeyMemberQ.setEvaluator(new org.matheclipse.core.reflection.system.KeyMemberQ());
      S.KeySortBy.setEvaluator(new org.matheclipse.core.reflection.system.KeySortBy());
      S.KeyUnion.setEvaluator(new org.matheclipse.core.reflection.system.KeyUnion());

      S.LaplaceTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.LaplaceTransform());
      S.LatticeReduce.setEvaluator(new org.matheclipse.core.reflection.system.LatticeReduce());
      S.FindIntegerNullVector
          .setEvaluator(new org.matheclipse.core.reflection.system.FindIntegerNullVector());
      S.Limit.setEvaluator(new org.matheclipse.core.reflection.system.Limit());
      S.DualLinearProgramming
          .setEvaluator(new org.matheclipse.core.reflection.system.DualLinearProgramming());
      S.LinearOptimization
          .setEvaluator(new org.matheclipse.core.reflection.system.LinearOptimization());
      S.LinearProgramming
          .setEvaluator(new org.matheclipse.core.reflection.system.LinearProgramming());
      S.LogBarnesG.setEvaluator(new org.matheclipse.core.reflection.system.LogBarnesG());
      S.LogicalExpand.setEvaluator(new org.matheclipse.core.reflection.system.LogicalExpand());

      S.MarginalDistribution
          .setEvaluator(new org.matheclipse.core.reflection.system.MarginalDistribution());
      S.MatrixExp.setEvaluator(new org.matheclipse.core.reflection.system.MatrixExp());
      S.MatrixFunction.setEvaluator(new org.matheclipse.core.reflection.system.MatrixFunction());
      S.MatrixLog.setEvaluator(new org.matheclipse.core.reflection.system.MatrixLog());
      S.MaximalBy.setEvaluator(new org.matheclipse.core.reflection.system.MaximalBy());
      S.Maximize.setEvaluator(new org.matheclipse.core.reflection.system.Maximize());
      S.Minimize.setEvaluator(new org.matheclipse.core.reflection.system.Minimize());
      S.MovingAverage.setEvaluator(new org.matheclipse.core.reflection.system.MovingAverage());
      S.MovingMedian.setEvaluator(new org.matheclipse.core.reflection.system.MovingMedian());
      S.Multicolumn.setEvaluator(new org.matheclipse.core.reflection.system.Multicolumn());
      S.MultivariateTDistribution
          .setEvaluator(new org.matheclipse.core.reflection.system.MultivariateTDistribution());

      S.MeijerG.setEvaluator(new org.matheclipse.core.reflection.system.MeijerG());
      S.MeijerGReduce.setEvaluator(new org.matheclipse.core.reflection.system.MeijerGReduce());
      S.MinimalBy.setEvaluator(new org.matheclipse.core.reflection.system.MinimalBy());
      S.MinimalPolynomial
          .setEvaluator(new org.matheclipse.core.reflection.system.MinimalPolynomial());
      S.N.setEvaluator(new org.matheclipse.core.reflection.system.N());
      S.NCache.setEvaluator(new org.matheclipse.core.reflection.system.NCache());
      S.SetAccuracy.setEvaluator(new org.matheclipse.core.reflection.system.SetAccuracy());
      S.SetPrecision.setEvaluator(new org.matheclipse.core.reflection.system.SetPrecision());
      S.ND.setEvaluator(new org.matheclipse.core.reflection.system.ND());
      S.NDEigensystem
          .setEvaluator(new org.matheclipse.core.reflection.system.NDEigensystem(true));
      S.NDEigenvalues
          .setEvaluator(new org.matheclipse.core.reflection.system.NDEigensystem(false));
      S.NDSolve.setEvaluator(new org.matheclipse.core.reflection.system.NDSolve());
      S.NDSolveValue.setEvaluator(new org.matheclipse.core.reflection.system.NDSolveValue());
      S.ParametricNDSolveValue
          .setEvaluator(new org.matheclipse.core.reflection.system.ParametricNDSolveValue());
      S.WhenEvent.setEvaluator(new org.matheclipse.core.reflection.system.NDSolve.WhenEvent());
      S.NFourierTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.NFourierTransform());
      S.NIntegrate.setEvaluator(new org.matheclipse.core.reflection.system.NIntegrate());
      S.NResidue.setEvaluator(new org.matheclipse.core.reflection.system.NResidue());
      S.ContourIntegrate
          .setEvaluator(new org.matheclipse.core.reflection.system.ContourIntegrate());
      S.NonCommutativeMultiply
          .setEvaluator(new org.matheclipse.core.reflection.system.NonCommutativeMultiply());
      S.Normal.setEvaluator(new org.matheclipse.core.reflection.system.Normal());
      S.NSolve.setEvaluator(new org.matheclipse.core.reflection.system.NSolve());
      S.NSolveValues.setEvaluator(new org.matheclipse.core.reflection.system.NSolveValues());
      S.NProduct.setEvaluator(new org.matheclipse.core.reflection.system.NProduct());
      S.IntegerReverse.setEvaluator(new org.matheclipse.core.reflection.system.IntegerReverse());
      S.MinValue.setEvaluator(new org.matheclipse.core.reflection.system.MinValue(false));
      S.MaxValue.setEvaluator(new org.matheclipse.core.reflection.system.MinValue(true));
      S.EulerEquations
          .setEvaluator(new org.matheclipse.core.reflection.system.EulerEquations(true));
      S.VariationalD
          .setEvaluator(new org.matheclipse.core.reflection.system.EulerEquations(false));
      S.RecurrenceTable
          .setEvaluator(new org.matheclipse.core.reflection.system.RecurrenceTable());
      S.CountRoots.setEvaluator(new org.matheclipse.core.reflection.system.CountRoots());
      S.IsolatingInterval
          .setEvaluator(new org.matheclipse.core.reflection.system.IsolatingInterval());
      S.FunctionMonotonicity
          .setEvaluator(new org.matheclipse.core.reflection.system.FunctionMonotonicity(false));
      S.FunctionConvexity
          .setEvaluator(new org.matheclipse.core.reflection.system.FunctionMonotonicity(true));
      S.FourierSeries.setEvaluator(new org.matheclipse.core.reflection.system.FourierSeries(
          org.matheclipse.core.reflection.system.FourierSeries.SERIES));
      S.FourierTrigSeries.setEvaluator(new org.matheclipse.core.reflection.system.FourierSeries(
          org.matheclipse.core.reflection.system.FourierSeries.TRIG_SERIES));
      S.FourierCoefficient.setEvaluator(new org.matheclipse.core.reflection.system.FourierSeries(
          org.matheclipse.core.reflection.system.FourierSeries.COEFFICIENT));
      S.FourierSinSeries.setEvaluator(new org.matheclipse.core.reflection.system.FourierSeries(
          org.matheclipse.core.reflection.system.FourierSeries.SIN_SERIES));
      S.FourierCosSeries.setEvaluator(new org.matheclipse.core.reflection.system.FourierSeries(
          org.matheclipse.core.reflection.system.FourierSeries.COS_SERIES));
      S.FourierSinCoefficient
          .setEvaluator(new org.matheclipse.core.reflection.system.FourierSeries(
              org.matheclipse.core.reflection.system.FourierSeries.SIN_COEFFICIENT));
      S.FourierCosCoefficient
          .setEvaluator(new org.matheclipse.core.reflection.system.FourierSeries(
              org.matheclipse.core.reflection.system.FourierSeries.COS_COEFFICIENT));
      S.NSum.setEvaluator(new org.matheclipse.core.reflection.system.NSum());
      S.NumberLinePlot.setEvaluator(new org.matheclipse.core.builtin.graphics.NumberLinePlot());

      S.OptimizeExpression
          .setEvaluator(new org.matheclipse.core.reflection.system.OptimizeExpression());
      S.NumberFieldClassNumber.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.NumberFieldClassNumber());
      S.NumberFieldDiscriminant.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.NumberFieldDiscriminant());
      S.NumberFieldFundamentalUnits.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.NumberFieldFundamentalUnits());
      S.NumberFieldIntegralBasis.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.NumberFieldIntegralBasis());
      S.NumberFieldRegulator.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.NumberFieldRegulator());
      S.NumberFieldRootsOfUnity.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.NumberFieldRootsOfUnity());
      S.NumberFieldSignature.setEvaluator(
          new org.matheclipse.core.reflection.system.NumberFieldFunctions.NumberFieldSignature());
      S.Out.setEvaluator(new org.matheclipse.core.reflection.system.Out());
      S.Outer.setEvaluator(new org.matheclipse.core.reflection.system.Outer());

      S.ParallelTable.setEvaluator(new org.matheclipse.core.reflection.system.ParallelTable());
      S.Part.setEvaluator(new org.matheclipse.core.reflection.system.Part());
      S.Partition.setEvaluator(new org.matheclipse.core.reflection.system.Partition());
      S.Perimeter.setEvaluator(new org.matheclipse.core.reflection.system.Perimeter());
      S.ParametricRegion
          .setEvaluator(new org.matheclipse.core.reflection.system.ParametricRegion());
      S.PeriodogramArray
          .setEvaluator(new org.matheclipse.core.reflection.system.PeriodogramArray());
      S.Permanent.setEvaluator(new org.matheclipse.core.reflection.system.Permanent());
      S.PermutationProduct
          .setEvaluator(new org.matheclipse.core.reflection.system.PermutationProduct());
      S.Permutations.setEvaluator(new org.matheclipse.core.reflection.system.Permutations());
      S.PiecewiseExpand.setEvaluator(new org.matheclipse.core.reflection.system.PiecewiseExpand());
      S.PolygonAngle.setEvaluator(new org.matheclipse.core.reflection.system.PolygonAngle());
      S.PolygonCoordinates
          .setEvaluator(new org.matheclipse.core.reflection.system.PolygonCoordinates());
      S.PolynomialReduce
          .setEvaluator(new org.matheclipse.core.reflection.system.PolynomialReduce());
      S.PositionIndex.setEvaluator(new org.matheclipse.core.reflection.system.PositionIndex());
      S.PowerRange.setEvaluator(new org.matheclipse.core.reflection.system.PowerRange());
      S.PrimeNu.setEvaluator(new org.matheclipse.core.reflection.system.PrimeNu());
      S.PrimePi.setEvaluator(new org.matheclipse.core.reflection.system.PrimePi());
      S.PrimeZetaP.setEvaluator(new org.matheclipse.core.reflection.system.PrimeZetaP());
      S.PrimitivePolynomialQ
          .setEvaluator(new org.matheclipse.core.reflection.system.PrimitivePolynomialQ());
      S.Product.setEvaluator(new org.matheclipse.core.reflection.system.Product());

      S.QPochhammer.setEvaluator(new org.matheclipse.core.reflection.system.QPochhammer());

      S.RandomPoint.setEvaluator(new org.matheclipse.core.reflection.system.RandomPoint());
      S.RankDecomposition
          .setEvaluator(new org.matheclipse.core.reflection.system.RankDecomposition());
      S.RangeSpace.setEvaluator(new org.matheclipse.core.reflection.system.RangeSpace());
      S.Ratios.setEvaluator(new org.matheclipse.core.reflection.system.Ratios());
      S.Reduce.setEvaluator(new org.matheclipse.core.reflection.system.Reduce());
      S.BoundedRegionQ.setEvaluator(new org.matheclipse.core.reflection.system.BoundedRegionQ());
      S.MomentOfInertia.setEvaluator(new org.matheclipse.core.reflection.system.MomentOfInertia());
      S.PlanarAngle.setEvaluator(new org.matheclipse.core.reflection.system.PlanarAngle());
      S.RegionEqual.setEvaluator(new org.matheclipse.core.reflection.system.RegionEqual());
      S.RegionMoment.setEvaluator(new org.matheclipse.core.reflection.system.RegionMoment());
      S.RegionQ.setEvaluator(new org.matheclipse.core.reflection.system.RegionQ());
      S.RegionBounds.setEvaluator(new org.matheclipse.core.reflection.system.RegionBounds());
      S.RegionCentroid.setEvaluator(new org.matheclipse.core.reflection.system.RegionCentroid());
      S.RegionDimension.setEvaluator(new org.matheclipse.core.reflection.system.RegionDimension());
      S.RegionEmbeddingDimension
          .setEvaluator(new org.matheclipse.core.reflection.system.RegionEmbeddingDimension());
      S.RegionDistance.setEvaluator(new org.matheclipse.core.reflection.system.RegionDistance());
      S.RegionMeasure.setEvaluator(new org.matheclipse.core.reflection.system.RegionMeasure());
      S.ConstantRegionQ.setEvaluator(new org.matheclipse.core.reflection.system.ConstantRegionQ());
      S.RegionIntersection
          .setEvaluator(new org.matheclipse.core.reflection.system.RegionIntersection());
      S.RegionUnion.setEvaluator(new org.matheclipse.core.reflection.system.RegionUnion());
      S.RegionDifference
          .setEvaluator(new org.matheclipse.core.reflection.system.RegionDifference());
      S.RegionSymmetricDifference
          .setEvaluator(new org.matheclipse.core.reflection.system.RegionSymmetricDifference());
      S.RegionMember.setEvaluator(new org.matheclipse.core.reflection.system.RegionMember());
      S.RegionMemberFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.RegionMemberFunction());
      S.RegionNearest.setEvaluator(new org.matheclipse.core.reflection.system.RegionNearest());
      S.RegionNearestFunction
          .setEvaluator(new org.matheclipse.core.reflection.system.RegionNearestFunction());
      S.RegionWithin.setEvaluator(new org.matheclipse.core.reflection.system.RegionWithin());
      S.Resolve.setEvaluator(new org.matheclipse.core.reflection.system.Resolve());
      S.Root.setEvaluator(new org.matheclipse.core.reflection.system.Root());
      S.RootApproximant
          .setEvaluator(new org.matheclipse.core.reflection.system.RootApproximant());
      S.RootReduce.setEvaluator(new org.matheclipse.core.reflection.system.RootReduce());
      S.RootSum.setEvaluator(new org.matheclipse.core.reflection.system.RootSum());
      S.RSolve.setEvaluator(new org.matheclipse.core.reflection.system.RSolve());
      S.RSolveValue.setEvaluator(new org.matheclipse.core.reflection.system.RSolveValue());

      S.Solve.setEvaluator(new org.matheclipse.core.reflection.system.Solve());
      S.SolveValues.setEvaluator(new org.matheclipse.core.reflection.system.SolveValues());
      S.SolveAlways.setEvaluator(new org.matheclipse.core.reflection.system.SolveAlways());
      S.SpearmanRho.setEvaluator(new org.matheclipse.core.reflection.system.SpearmanRho());
      S.SpectrogramArray
          .setEvaluator(new org.matheclipse.core.reflection.system.SpectrogramArray());
      S.SurfaceArea.setEvaluator(new org.matheclipse.core.reflection.system.SurfaceArea());
      S.Subsets.setEvaluator(new org.matheclipse.core.reflection.system.Subsets());
      S.SudokuSolve.setEvaluator(new org.matheclipse.core.reflection.system.SudokuSolve());
      S.Sum.setEvaluator(new org.matheclipse.core.reflection.system.Sum());
      S.SymmetricPolynomial
          .setEvaluator(new org.matheclipse.core.reflection.system.SymmetricPolynomial());
      S.SymmetricReduction
          .setEvaluator(new org.matheclipse.core.reflection.system.SymmetricReduction());
      S.Symmetrize.setEvaluator(new org.matheclipse.core.reflection.system.Symmetrize());

      S.Taylor.setEvaluator(new org.matheclipse.core.reflection.system.Taylor());
      S.ToRules.setEvaluator(new org.matheclipse.core.reflection.system.ToRules());
      S.TreeForm.setEvaluator(new org.matheclipse.core.reflection.system.TreeForm());
      S.TriangleCenter.setEvaluator(new org.matheclipse.core.reflection.system.TriangleCenter());
      S.TriangleConstruct
          .setEvaluator(new org.matheclipse.core.reflection.system.TriangleConstruct());
      S.TriangleMeasurement
          .setEvaluator(new org.matheclipse.core.reflection.system.TriangleMeasurement());
      S.TrigExpand.setEvaluator(new org.matheclipse.core.reflection.system.TrigExpand());
      S.TrigFactor.setEvaluator(new org.matheclipse.core.reflection.system.TrigFactor());
      S.TrigReduce.setEvaluator(new org.matheclipse.core.reflection.system.TrigReduce());
      S.TrigSimplifyFu.setEvaluator(new org.matheclipse.core.reflection.system.TrigSimplifyFu());
      S.TrigToExp.setEvaluator(new org.matheclipse.core.reflection.system.TrigToExp());
      S.ZTransform.setEvaluator(new org.matheclipse.core.reflection.system.ZTransform());

      S.Hash.setEvaluator(new org.matheclipse.core.reflection.system.Hash());
      S.FileHash.setEvaluator(new org.matheclipse.core.reflection.system.FileHash());
      S.RiemannSiegelTheta
          .setEvaluator(new org.matheclipse.core.reflection.system.RiemannSiegelTheta());

      S.ShortestCurveDistance
          .setEvaluator(new org.matheclipse.core.reflection.system.ShortestCurveDistance());
      S.SignedRegionDistance
          .setEvaluator(new org.matheclipse.core.reflection.system.SignedRegionDistance());
      S.ShiftRegisterSequence
          .setEvaluator(new org.matheclipse.core.reflection.system.ShiftRegisterSequence());
      S.TensorContract.setEvaluator(new org.matheclipse.core.reflection.system.TensorContract());
      S.TensorProduct.setEvaluator(new org.matheclipse.core.reflection.system.TensorProduct());
      S.TensorTranspose.setEvaluator(new org.matheclipse.core.reflection.system.TensorTranspose());
      S.ToRadicals.setEvaluator(new org.matheclipse.core.reflection.system.ToRadicals());
      S.ApartSquareFree.setEvaluator(new org.matheclipse.core.reflection.system.ApartSquareFree());
      S.ListFourierSequenceTransform
          .setEvaluator(new org.matheclipse.core.reflection.system.ListFourierSequenceTransform());
      S.MultipleHarmonicNumber
          .setEvaluator(new org.matheclipse.core.reflection.system.MultipleHarmonicNumber());
      S.Zeta.setEvaluator(new org.matheclipse.core.reflection.system.Zeta());
      S.ZetaZero.setEvaluator(new org.matheclipse.core.reflection.system.ZetaZero());

      // Graphics
      S.ComplexPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ComplexPlot());
      S.AbsArgPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComplexFunctionPlots.AbsArgPlot());
      S.ReImPlot
          .setEvaluator(new org.matheclipse.core.builtin.graphics.ComplexFunctionPlots.ReImPlot());
      S.ComplexContourPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComplexFunctionPlots.ComplexContourPlot());
      S.LineIntegralConvolutionPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.LineIntegralConvolutionPlot());
      S.ContourPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ContourPlot());
      S.DensityHistogram.setEvaluator(new org.matheclipse.core.builtin.graphics.DensityHistogram());
      S.DensityPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.DensityPlot());
      S.SmoothDensityHistogram
          .setEvaluator(new org.matheclipse.core.builtin.graphics.SmoothDensityHistogram());
      S.Histogram.setEvaluator(new org.matheclipse.core.builtin.graphics.Histogram());
      S.ListContourPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListContourPlot());
      S.ListDensityPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListDensityPlot());
      S.ListLinePlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListLinePlot());
      S.RegionPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.RegionPlot());
      S.DateListPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.DateListPlot());
      S.ListCurvePathPlot
          .setEvaluator(new org.matheclipse.core.builtin.graphics.ListCurvePathPlot());
      S.ListPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListPlot());
      S.QuantilePlot.setEvaluator(new org.matheclipse.core.builtin.graphics.QuantilePlot());
      S.ProbabilityPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ProbabilityPlot());
      S.ProbabilityScalePlot
          .setEvaluator(new org.matheclipse.core.builtin.graphics.ProbabilityScalePlot());
      S.ListLogPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListLogPlot());
      S.ListLogLogPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListLogLogPlot());
      S.ListLogLinearPlot
          .setEvaluator(new org.matheclipse.core.builtin.graphics.ListLogLinearPlot());
      S.ListPolarPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListPolarPlot());
      S.ListStepPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListStepPlot());
      S.LogPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.LogPlot());
      S.LogLinearPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.LogLinearPlot());
      S.LogLogPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.LogLogPlot());
      S.MatrixPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.MatrixPlot());
      S.ParametricPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ParametricPlot());
      S.VectorDensityPlot
          .setEvaluator(new org.matheclipse.core.builtin.graphics.VectorDensityPlot());
      S.VectorPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.VectorPlot(2));
      S.VectorPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics.VectorPlot(3));
      S.ListVectorPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.ListVectorPlot(2));
      S.ListVectorPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics.ListVectorPlot(3));
      S.StreamPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.StreamPlot());
      S.PieChart.setEvaluator(new org.matheclipse.core.builtin.graphics.PieChart());
      S.SectorChart.setEvaluator(new org.matheclipse.core.builtin.graphics.SectorChart());
      S.RectangleChart.setEvaluator(new org.matheclipse.core.builtin.graphics.RectangleChart());
      S.PairedBarChart
          .setEvaluator(new org.matheclipse.core.builtin.graphics.DataCharts.PairedChart(false));
      S.PairedHistogram
          .setEvaluator(new org.matheclipse.core.builtin.graphics.DataCharts.PairedChart(true));
      S.PairedSmoothHistogram.setEvaluator(
          new org.matheclipse.core.builtin.graphics.DataCharts.PairedSmoothHistogram());
      S.Histogram3D.setEvaluator(new org.matheclipse.core.builtin.graphics.DataCharts.Histogram3D());
      S.SmoothHistogram
          .setEvaluator(new org.matheclipse.core.builtin.graphics.DataCharts.SmoothHistogram());
      S.SmoothHistogram3D
          .setEvaluator(new org.matheclipse.core.builtin.graphics.DataCharts.SmoothHistogram3D());
      S.ClockGauge.setEvaluator(new org.matheclipse.core.builtin.graphics.DataCharts.ClockGauge());
      S.RectangleChart3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.RectangleChart3D());
      S.BarChart3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.BarChart3D());
      S.BubbleChart3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.BubbleChart3D());
      S.Plot.setEvaluator(new org.matheclipse.core.builtin.graphics.Plot());
      S.AngularGauge.setEvaluator(new org.matheclipse.core.builtin.graphics.Gauges.AngularGauge());
      S.HorizontalGauge.setEvaluator(new org.matheclipse.core.builtin.graphics.Gauges.HorizontalGauge());
      S.ThermometerGauge.setEvaluator(new org.matheclipse.core.builtin.graphics.Gauges.ThermometerGauge());
      S.AnglePath3D.setEvaluator(new org.matheclipse.core.builtin.graphics.CurvePlots.AnglePath3D());
      S.KochCurve.setEvaluator(new org.matheclipse.core.builtin.graphics.CurvePlots.KochCurve());
      S.HilbertCurve.setEvaluator(new org.matheclipse.core.builtin.graphics.CurvePlots.HilbertCurve());
      S.PeanoCurve.setEvaluator(new org.matheclipse.core.builtin.graphics.CurvePlots.PeanoCurve());
      S.SierpinskiCurve.setEvaluator(new org.matheclipse.core.builtin.graphics.CurvePlots.SierpinskiCurve());
      S.RulePlot.setEvaluator(new org.matheclipse.core.builtin.graphics.CurvePlots.RulePlot());
      S.CandlestickChart.setEvaluator(new org.matheclipse.core.builtin.graphics.ChartExtras.CandlestickChart());
      S.PieChart3D.setEvaluator(new org.matheclipse.core.builtin.graphics.ChartExtras.PieChart3D());
      S.BubbleHistogram.setEvaluator(new org.matheclipse.core.builtin.graphics.ChartExtras.BubbleHistogram());
      S.Dendrogram.setEvaluator(new org.matheclipse.core.builtin.graphics.ChartExtras.Dendrogram());
      S.ChartElementData.setEvaluator(new org.matheclipse.core.builtin.graphics.ChartExtras.ChartElementData());
      S.StreamDensityPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.StreamDensityPlot());
      S.ListStreamPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.ListStreamPlot());
      S.ComplexRegionPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.ComplexRegionPlot());
      S.DateListLogPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.DateListLogPlot());
      S.StackedListPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.StackedPlot(S.ListLinePlot));
      S.StackedDateListPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.StackedPlot(S.DateListPlot));
      S.ListFitPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.ListFitPlot());
      S.PlotGrid.setEvaluator(
          new org.matheclipse.core.builtin.graphics.ComposedPlots.PlotGrid());
      S.ReliefPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.RasterPlots.ReliefPlot());
      S.JuliaSetPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.RasterPlots.JuliaSetPlot());
      S.TernaryListPlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.SpecialAxesPlots.TernaryListPlot());
      S.TimelinePlot.setEvaluator(
          new org.matheclipse.core.builtin.graphics.SpecialAxesPlots.TimelinePlot());
      S.WordCloud.setEvaluator(new org.matheclipse.core.builtin.graphics.WordCloud());

      // Graphics3D
      S.ContourPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.ContourPlot3D());
      S.DensityPlot3D
          .setEvaluator(new org.matheclipse.core.builtin.graphics3d.VolumePlots.DensityPlot3D());
      S.SliceDensityPlot3D.setEvaluator(
          new org.matheclipse.core.builtin.graphics3d.VolumePlots.SliceDensityPlot3D());
      S.SliceContourPlot3D.setEvaluator(
          new org.matheclipse.core.builtin.graphics3d.VolumePlots.SliceContourPlot3D());
      S.ListContourPlot3D
          .setEvaluator(new org.matheclipse.core.builtin.graphics3d.ListContourPlot3D());
      S.StreamPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.StreamPlot3D());
      S.RegionPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.RegionPlot3D());
      S.ComplexPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.ComplexPlot3D());
      S.DiscretePlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.DiscretePlot3D());
      S.ListLinePlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.ListLinePlot3D());
      S.ListPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.ListPlot3D());
      S.ListSurfacePlot3D
          .setEvaluator(new org.matheclipse.core.builtin.graphics3d.ListSurfacePlot3D());
      S.ListPointPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.ListPointPlot3D());
      S.SectorChart3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.SectorChart3D());
      S.Plot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.Plot3D());
      S.ParametricPlot3D
          .setEvaluator(new org.matheclipse.core.builtin.graphics3d.ParametricPlot3D());
      S.PolarPlot.setEvaluator(new org.matheclipse.core.builtin.graphics.PolarPlot());
      S.RevolutionPlot3D
          .setEvaluator(new org.matheclipse.core.builtin.graphics3d.RevolutionPlot3D());
      S.SphericalPlot3D.setEvaluator(new org.matheclipse.core.builtin.graphics3d.SphericalPlot3D());

      if (!Config.FUZZY_PARSER) {
        S.Export.setEvaluator(new org.matheclipse.core.reflection.system.Export());
        S.Share.setEvaluator(new org.matheclipse.core.reflection.system.Share());
      }
    }
  }

  private FunctionDefinitions() {}

  public static boolean builtinFunctionInitializer() {

    Arithmetic.initialize();
    PredicateQ.initialize();
    AttributeFunctions.initialize();

    ConstantDefinitions.initialize();
    Initializer.init();
    S.Integrate.setEvaluator(org.matheclipse.core.reflection.system.Integrate.CONST);
    IOFunctions.initialize();
    Programming.initialize();
    ConfirmFunctions.initialize();
    AssessmentFunctions.initialize();
    ListOperatorFunctions.initialize();
    EvaluationControlFunctions.initialize();
    ArrayFilterFunctions.initialize();
    TreeFunctions.initialize();
    StringUtilityFunctions.initialize();
    AlignmentFunctions.initialize();
    NotationFunctions.initialize();
    GraphicsDirectiveFunctions.initialize();
    NumberSequenceFunctions.initialize();
    FractalNumberFunctions.initialize();
    LFunctions.initialize();
    ClassicalSpecialFunctions.initialize();
    IntegralTransformFunctions.initialize();
    AsymptoticComparisonFunctions.initialize();
    AlgebraLogicFunctions.initialize();
    MatrixDecompositionFunctions.initialize();
    MatrixConstructionFunctions.initialize();
    GeometricRegionFunctions.initialize();
    PatternMatching.initialize();
    DefinitionFunctions.initialize();
    FileFunctions.initialize();
    FileSystemFunctions.initialize();
    PacletFunctions.initialize();
    ArchiveFunctions.initialize();
    SocketFunctions.initialize();
    HTTPFunctions.initialize();
    DataStructureFunctions.initialize();
    CompileFunctions.initialize();
    LinkFunctions.initialize();
    ParallelKernelFunctions.initialize();
    ProcessFunctions.initialize();
    TaskFunctions.initialize();
    CodeParserFunctions.initialize();
    Algebra.initialize();
    SimplifyFunctions.initialize();
    StructureFunctions.initialize();
    ExpTrigsFunctions.initialize();
    DegreeTrigFunctions.initialize();
    NumberTheory.initialize();
    BooleanFunctions.initialize();
    LinearAlgebra.initialize();
    TensorFunctions.initialize();
    SymbolicArrayFunctions.initialize();
    ListFunctions.initialize();
    SubsetFunctions.initialize();
    SequenceFunctions.initialize();
    Combinatoric.initialize();
    PermutationGroupFunctions.initialize();
    IntegerFunctions.initialize();
    IntegerSequenceFunctions.initialize();
    BesselFunctions.initialize();
    DirichletFunctions.initialize();
    SpecialFunctions.initialize();
    StringFunctions.initialize();
    OutputFunctions.initialize();
    RandomFunctions.initialize();
    StatisticsFunctions.initialize();
    StatisticsContinousDistribution.initialize();
    StatisticsDiscreteDistributions.initialize();
    StatisticsDerivedDistributions.initialize();
    ClosedFormDistributions.initialize();
    SystemDistributions.initialize();
    ProcessDistributions.initialize();
    DescriptiveStatisticsFunctions.initialize();
    HypothesisTestFunctions.initialize();
    WarpingFunctions.initialize();
    SignalFunctions.initialize();
    StatisticsNumericDistributions.initialize();
    StatisticalMomentFunctions.initialize();
    HypergeometricFunctions.initialize();
    EllipticIntegrals.initialize();
    PolynomialFunctions.initialize();
    RootsFunctions.initialize();
    SeriesFunctions.initialize();
    AssumptionFunctions.initialize();
    ContainsFunctions.initialize();
    CurveFitterFunctions.initialize();
    VectorAnalysisFunctions.initialize();
    AroundFunctions.initialize();
    FormulaDataFunctions.initialize();
    QuantityFunctions.initialize();
    DateTimeFunctions.initialize();
    IntervalFunctions.initialize();
    FinancialFunctions.initialize();
    WXFFunctions.initialize();
    WindowFunctions.initialize();
    MinMaxFunctions.initialize();
    AssociationFunctions.initialize();
    GeodesyFunctions.initialize();
    GeodesicFunctions.initialize();
    ManipulateFunction.initialize();
    FilterFunctions.initialize();
    LocalFilterFunctions.initialize();
    EntityFunctions.initialize();
    TabularFunctions.initialize();
    ClusteringFunctions.initialize();
    SourceCodeFunctions.initialize();
    SparseArrayFunctions.initialize();
    UnitTestingFunctions.initialize();
    BoxesFunctions.initialize();
    NumericArrayFunctions.initialize();
    GraphicsFunctions.initialize();
    // Compile / CompiledFunction / CompilePrint live in the matheclipse-compile module and
    // are registered by org.matheclipse.compile.CompileInit#init(); only the serialized form of
    // CompiledFunction is evaluated without it, see CompiledFunctionForm.
    JavaFunctions.initialize();
    SidesFunctions.initialize();
    MeshFunctions.initialize();
    ComputationalGeometryFunctions.initialize();
    ControlSystems.initialize();
    CryptographyFunctions.initialize();
    PiecewiseFunctions.initialize();
    QuantumPhysicsFunctions.initialize();
    ConstantPhysicsDefinitions.initialize();

    AutomaticRules.initialize();
    return true;
  }
}
