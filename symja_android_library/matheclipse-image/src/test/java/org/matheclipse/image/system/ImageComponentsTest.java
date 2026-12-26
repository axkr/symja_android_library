package org.matheclipse.image.system;

import org.junit.jupiter.api.Test;

/** Components of an image, hat and skeleton transforms, and the filters of the block of a pixel. */
public class ImageComponentsTest extends AbstractTestCase {

  @Test
  public void selectComponents() {
    check("SelectComponents({{1, 1, 0}, {0, 0, 2}}, #Count > 1 &)", //
        "{{1,1,0},\n" + " {0,0,0}}");
    check("SelectComponents({{1, 1, 0}, {0, 0, 2}}, \"Count\", # < 2 &)", //
        "{{0,0,0},\n" + " {0,0,2}}");
    check("SelectComponents({{1, 1, 0}, {0, 0, 2}}, {\"Count\", \"Label\"}, #1 == 1 && #2 == 2 &)", //
        "{{0,0,0},\n" + " {0,0,2}}");
    // the largest and the smallest ones; of 2 and 3 with equal counts the first
    check("m = {{1, 1, 1, 0}, {2, 0, 3, 0}, {2, 0, 3, 4}}; "
        + "{SelectComponents(m, \"Count\", 2), SelectComponents(m, \"Count\", -1)}", //
        "{\n{{1,1,1,0},\n" + " {2,0,0,0},\n" + " {2,0,0,0}},\n"
            + "{{0,0,0,0},\n" + " {0,0,0,0},\n" + " {0,0,0,4}}}");
    check("i = SelectComponents(Image({{1, 1, 0, 1}}, \"Bit\"), \"Area\", 1); "
        + "{ImageData(i), ImageType(i)}", //
        "{{{1,1,0,0}},Bit}");
    // the diagonal pair falls apart
    check("ImageData(SelectComponents(Image({{1, 0}, {0, 1}}), #Label == 1 &, "
        + "CornerNeighbors -> False))", //
        "{{1.0,0.0},\n" + " {0.0,0.0}}");
    check("SelectComponents({{1, 2}}, \"Colour\", 1)", //
        "SelectComponents(\n{{1,2}},Colour,1)");
  }

  @Test
  public void deleteBorderComponents() {
    check("DeleteBorderComponents({{1, 0, 0, 0}, {0, 2, 1, 0}, {0, 0, 0, 0}})", //
        "{{0,0,0,0},\n" + " {0,2,0,0},\n" + " {0,0,0,0}}");
    check("i = Image({{1, 0, 0, 0}, {0, 0.7, 0, 0}, {0, 0, 0, 0}}); "
        + "{ImageData(DeleteBorderComponents(i))[[2]], "
        + "ImageData(DeleteBorderComponents(i, CornerNeighbors -> False))[[2]]}", //
        "{{0.0,0.0,0.0,0.0},{0.0,0.7,0.0,0.0}}");
    check("DeleteBorderComponents(x)", //
        "DeleteBorderComponents(x)");
  }

  @Test
  public void componentPositions() {
    check("ComponentMeasurements({{1, 1, 0}, {0, 0, 2}}, {\"Centroid\", \"BoundingBox\"})", //
        "{1->{{1.0,1.5},{{0.0,1.0},{2.0,2.0}}},2->{{2.5,0.5},{{2.0,0.0},{3.0,1.0}}}}");
    check("ComponentMeasurements({{{1, 1}, {0, 2}}}, \"Count\")", //
        "{1->2,2->1}");
    // an array of rank 3 has no position in the plane
    check("ComponentMeasurements({{{1, 1}, {0, 2}}}, \"Centroid\")", //
        "ComponentMeasurements({{{1,1},{0,2}}},Centroid)");
  }

  @Test
  public void hatTransforms() {
    check("ImageData(TopHatTransform(Image({{0.25, 0.75, 0.25, 0.25, 0.25}}), 1))", //
        "{{0.0,0.5,0.0,0.0,0.0}}");
    check("ImageData(BottomHatTransform(Image({{0.75, 0.25, 0.75, 0.75, 0.75}}), 1))", //
        "{{0.0,0.5,0.0,0.0,0.0}}");
    check("TopHatTransform({1, 5, 1, 1, 1}, 1)", //
        "{0,4,0,0,0}");
    check("BottomHatTransform({{3, 3, 3}, {3, 0, 3}, {3, 3, 3}}, 1)", //
        "{{0,0,0},{0,3,0},{0,0,0}}");
    // the opening and closing themselves are unchanged
    check("{Opening({1, 5, 1, 1, 1}, 1), Closing({3, 0, 3, 3}, 1)}", //
        "{{1,1,1,1,1},{3,3,3,3}}");
  }

  @Test
  public void skeletonTransform() {
    check("i = Image(ArrayPad(ConstantArray(1, {3, 5}), 1)); "
        + "s = ImageData(SkeletonTransform(i)); {Max(s), Union(Flatten(s[[{1, 2, 4, 5}]]))}", //
        "{2.0,{0.0}}");
    check("ImageData(SkeletonTransform(Image({{0, 0.4, 0}}), 0.5))", //
        "{{0.0,0.0,0.0}}");
  }

  @Test
  public void blockFilters() {
    check("ImageData(RangeFilter(Image({{0.25, 0.75, 0.5}}), 1))", //
        "{{0.5,0.5,0.25}}");
    check("i = RangeFilter(Image({{0, 1, 0, 0}}, \"Bit\"), 1); {ImageData(i), ImageType(i)}", //
        "{{{1,1,1,0}},Bit}");
    check("e = ImageData(EntropyFilter(Image({{0.25, 0.25, 0.5}}), 1)); "
        + "{e[[1, 1]], Abs(e[[1, 3]] - Log(2)) < 10^-12}", //
        "{0.0,True}");
  }

  @Test
  public void jointChannelFilters() {
    // the colors differ in every channel, so each pixel keeps its own
    check("ImageData(MeanShiftFilter(Image({{{0.5, 0, 0}, {0, 0.5, 0}}}), 1, 0.6))", //
        "{{{0.5,0.0,0.0},{0.0,0.5,0.0}}}");
    check("ImageData(MeanShiftFilter(Image({{{0.5, 0, 0}, {0, 0.5, 0}}}), 1, 0.75))", //
        "{{{0.25,0.25,0.0},{0.25,0.25,0.0}}}");
    check("Max(Abs(ImageData(BilateralFilter(Image({{0.0, 0.0, 1.0, 1.0}}), 2, 0.05)) "
        + "- {{0, 0, 1, 1}})) < 10^-12", //
        "True");
  }

  @Test
  public void derivativeFilters() {
    check("i = LaplacianGaussianFilter(Image({{0.1, 0.2, 0.4}, {0.3, 0.9, 0.5}}), 1); "
        + "{ImageType(i), Max(Abs(ImageData(i) - "
        + "LaplacianGaussianFilter({{0.1, 0.2, 0.4}, {0.3, 0.9, 0.5}}, 1))) < 10^-6}", //
        "{Real32,True}");
    // one channel for the three of a color image
    check("i = GradientOrientationFilter(Image({{{0, 0, 0}, {1, 0.5, 0}}, {{0, 0, 0}, {1, 0.5, 0}}}), 1); "
        + "{ImageChannels(i), ImageData(i)}", //
        "{1,\n{{0.0,0.0},\n" + " {0.0,0.0}}}");
  }
}
